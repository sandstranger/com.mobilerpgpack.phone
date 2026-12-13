/*
 * ASTC LDR texture compression for the app's engines: see AstcTextures.h.
 *
 * Threads: one pool for the whole process (cores - 1, at most 7), never destroyed - the engines leave through exit(),
 * whose static destructors would free it under its waiting threads. An image is compressed by its caller (thread
 * index 0) and by pool threads that join it (indices 1..n): astcenc hands the blocks out one batch at a time, so a
 * helper that starts late finds nothing left and returns, and the caller never waits for a helper that has not
 * started (a helper that starts after the image is done does nothing, see Job).
 *
 * Contexts: astcenc's context is made for one configuration (footprint, profile, preset, flags) and holds about 10 MB
 * of tables, whatever the footprint. One per configuration, shared by the callers in turn (a mutex): one image at a
 * time on a configuration, every core on it. A context nobody used for a few seconds is freed by the pool (a level
 * loads, then the memory goes back), and ReleaseMemory frees the idle ones at once.
 */
#include "AstcTextures.h"

#include "astcenc.h"

#include <algorithm>
#include <atomic>
#include <chrono>
#include <cmath>
#include <condition_variable>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <deque>
#include <functional>
#include <memory>
#include <mutex>
#include <new>
#include <string>
#include <thread>
#include <vector>

#if defined(__ANDROID__)
#include <android/log.h>
#endif

#ifndef ASTCTEX_ISA_NAME
#define ASTCTEX_ISA_NAME "unknown ISA"
#endif

namespace astctex {

namespace {

// Bump when the same input gives other blocks (this file's choices: swizzles, flags, presets, the mip filter). It is
// part of EncoderRevision, which every engine's cache keys on.
const uint32_t WRAPPER_REVISION = 1;
// astc-encoder's release (the submodule's tag): part of EncoderRevision too
const uint32_t ASTCENC_VERSION = (5u << 16) | (7u << 8) | 1u;

const Footprint kFootprints[14] = {{4, 4},  {5, 4},  {5, 5},  {6, 5},   {6, 6},   {8, 5},   {8, 6},
                                   {8, 8},  {10, 5}, {10, 6}, {10, 8},  {10, 10}, {12, 10}, {12, 12}};
const uint32_t GL_RGBA_ASTC_4x4 = 0x93B0;            // GL_COMPRESSED_RGBA_ASTC_4x4_KHR, the others follow in order
const uint32_t GL_SRGB8_ALPHA8_ASTC_4x4 = 0x93D0;    // GL_COMPRESSED_SRGB8_ALPHA8_ASTC_4x4_KHR, the same

int FootprintIndex(int x, int y) {
    for (int i = 0; i < 14; i++) {
        if (kFootprints[i].x == x && kFootprints[i].y == y) {
            return i;
        }
    }
    return -1;
}

void Log(const char *message) {
#if defined(__ANDROID__)
    __android_log_print(ANDROID_LOG_INFO, "ASTC", "%s", message);
#else
    std::fprintf(stderr, "ASTC: %s\n", message);
#endif
}

// --- the launcher's settings, read once --------------------------------------------------------------------------------

struct Settings {
    Footprint world;
    int quality = 0;    // 0 fastest (the default), 1 fast, 2 medium, 3 thorough
};

const char *const kQualityNames[4] = {"fastest", "fast", "medium", "thorough"};
const float kQualityPresets[4] = {ASTCENC_PRE_FASTEST, ASTCENC_PRE_FAST, ASTCENC_PRE_MEDIUM, ASTCENC_PRE_THOROUGH};

const Settings &GetSettings() {
    static const Settings settings = [] {
        Settings s;
        if (const char *block = std::getenv("MOBILERPGPACK_ASTC_BLOCK")) {
            int x = 0, y = 0;
            if (std::sscanf(block, "%dx%d", &x, &y) == 2 && FootprintIndex(x, y) >= 0) {
                s.world = Footprint{x, y};
            }
        }
        if (const char *quality = std::getenv("MOBILERPGPACK_ASTC_QUALITY")) {
            for (int i = 0; i < 4; i++) {
                if (std::strcmp(quality, kQualityNames[i]) == 0) {
                    s.quality = i;
                }
            }
        }
        return s;
    }();
    return settings;
}

uint64_t NowNs() {
    return static_cast<uint64_t>(std::chrono::duration_cast<std::chrono::nanoseconds>(
            std::chrono::steady_clock::now().time_since_epoch()).count());
}

// --- the stats ------------------------------------------------------------------------------------------------------

struct Counters {
    std::atomic<uint32_t> images{0};
    std::atomic<uint64_t> texels{0};
    std::atomic<uint64_t> ns{0};
};
Counters &TheCounters() {
    static Counters *counters = new Counters;    // (never destroyed, see above)
    return *counters;
}

// --- contexts -----------------------------------------------------------------------------------------------------------

struct ContextKey {
    int x, y, content, quality;
    bool operator==(const ContextKey &o) const {
        return x == o.x && y == o.y && content == o.content && quality == o.quality;
    }
};

struct ContextSlot {
    ContextKey key;
    std::mutex use;                     // held while an image is compressed with it
    astcenc_context *context = nullptr; // null: not made yet, or freed while idle
    unsigned threads = 0;               // what it was made for
    uint64_t lastUseNs = 0;             // (slots' mutex)
};

struct Contexts {
    std::mutex mutex;                               // the list and each slot's lastUseNs
    std::vector<std::unique_ptr<ContextSlot>> slots;    // never shrinks: a slot stays, its context comes and goes
};
Contexts &TheContexts() {
    static Contexts *contexts = new Contexts;
    return *contexts;
}

ContextSlot &SlotFor(const ContextKey &key) {
    Contexts &all = TheContexts();
    std::lock_guard<std::mutex> lock(all.mutex);
    for (auto &slot : all.slots) {
        if (slot->key == key) {
            return *slot;
        }
    }
    all.slots.emplace_back(new ContextSlot);
    all.slots.back()->key = key;
    return *all.slots.back();
}

// The contexts idle for longer than idleNs freed (0: every idle one). Returns the bytes freed, about.
size_t FreeIdleContexts(uint64_t idleNs) {
    Contexts &all = TheContexts();
    const uint64_t now = NowNs();
    size_t freed = 0;
    std::lock_guard<std::mutex> lock(all.mutex);
    for (auto &slot : all.slots) {
        if (now - slot->lastUseNs < idleNs) {
            continue;
        }
        std::unique_lock<std::mutex> use(slot->use, std::try_to_lock);
        if (!use.owns_lock() || slot->context == nullptr) {
            continue;    // (in use right now, or nothing to free)
        }
        astcenc_context_free(slot->context);
        slot->context = nullptr;
        freed += 10u * 1024 * 1024 + slot->threads * 230u * 1024;    // (the tables and each thread's buffers)
    }
    return freed;
}

// --- the worker threads ------------------------------------------------------------------------------------------------

class Pool {
public:
    static Pool &Get() {
        static Pool *pool = new Pool;    // (never destroyed, see above)
        return *pool;
    }

    unsigned Threads() const { return threadCount; }

    void Submit(std::function<void()> task) {
        {
            std::lock_guard<std::mutex> lock(mutex);
            tasks.push_back(std::move(task));
        }
        cv.notify_one();
    }

private:
    Pool() {
        const unsigned cores = std::max(1u, std::thread::hardware_concurrency());
        threadCount = std::min(7u, cores > 1 ? cores - 1 : 1u);
        for (unsigned i = 0; i < threadCount; i++) {
            try {
                std::thread(&Pool::Run, this).detach();
            } catch (...) {
                threadCount = i;    // (fewer threads: the callers do more themselves)
                break;
            }
        }
    }

    void Run() {
        std::unique_lock<std::mutex> lock(mutex);
        for (;;) {
            if (!cv.wait_for(lock, std::chrono::seconds(2), [this] { return !tasks.empty(); })) {
                // idle: the contexts nobody used for 5 seconds go back (a level loaded)
                lock.unlock();
                FreeIdleContexts(5ull * 1000 * 1000 * 1000);
                lock.lock();
                continue;
            }
            std::function<void()> task = std::move(tasks.front());
            tasks.pop_front();
            lock.unlock();
            task();
            lock.lock();
        }
    }

    std::mutex mutex;
    std::condition_variable cv;
    std::deque<std::function<void()>> tasks;
    unsigned threadCount = 0;
};

// One image compressed by the caller and the helpers that join it in time
struct Job {
    astcenc_context *context = nullptr;
    astcenc_image *image = nullptr;
    astcenc_swizzle swizzle{};
    uint8_t *out = nullptr;
    size_t size = 0;
    std::mutex mutex;
    std::condition_variable cv;
    unsigned inside = 0;     // helpers in astcenc_compress_image now
    bool closed = false;     // the image is done: a helper that starts now does nothing
    bool failed = false;
};

void RunHelper(const std::shared_ptr<Job> &job, unsigned threadIndex) {
    {
        std::lock_guard<std::mutex> lock(job->mutex);
        if (job->closed) {
            return;
        }
        job->inside++;
    }
    const astcenc_error error = astcenc_compress_image(job->context, job->image, &job->swizzle, job->out, job->size,
                                                       threadIndex);
    std::lock_guard<std::mutex> lock(job->mutex);
    if (error != ASTCENC_SUCCESS) {
        job->failed = true;
    }
    if (--job->inside == 0) {
        job->cv.notify_all();
    }
}

astcenc_swizzle SwizzleFor(Order order, Content content, bool opaque) {
    const astcenc_swz r = order == Order::BGRA ? ASTCENC_SWZ_B : ASTCENC_SWZ_R;
    const astcenc_swz b = order == Order::BGRA ? ASTCENC_SWZ_R : ASTCENC_SWZ_B;
    if (content == Content::NormalXY) {
        // X as luminance, Y as alpha: the two channel layout astcenc's normal map mode codes best (.r / .a sampled)
        return astcenc_swizzle{r, r, r, ASTCENC_SWZ_G};
    }
    return astcenc_swizzle{r, ASTCENC_SWZ_G, b, opaque ? ASTCENC_SWZ_1 : ASTCENC_SWZ_A};
}

// The context of the configuration, made if it has none: slot.use held by the caller
bool EnsureContext(ContextSlot &slot, unsigned threads) {
    if (slot.context != nullptr && slot.threads >= threads) {
        return true;
    }
    if (slot.context != nullptr) {
        astcenc_context_free(slot.context);
        slot.context = nullptr;
    }
    const ContextKey &key = slot.key;
    const Content content = static_cast<Content>(key.content);
    unsigned flags = ASTCENC_FLG_SELF_DECOMPRESS_ONLY;    // (never asked to decompress)
    if (content == Content::NormalXY) {
        flags |= ASTCENC_FLG_MAP_NORMAL;
    }
    // (a linear format is decoded to FP16 by OpenGL ES unless EXT_texture_compression_astc_decode_mode says otherwise,
    // so no ASTCENC_FLG_USE_DECODE_UNORM8; the sRGB profile always codes for the 8 bit decode)
    const astcenc_profile profile = content == Content::ColorSRGB ? ASTCENC_PRF_LDR_SRGB : ASTCENC_PRF_LDR;
    astcenc_config config;
    if (astcenc_config_init(profile, static_cast<unsigned>(key.x), static_cast<unsigned>(key.y), 1,
                            kQualityPresets[key.quality], flags, &config) != ASTCENC_SUCCESS) {
        return false;
    }
    if (content == Content::ColorAlpha) {
        // (measured on Doom 64's textures with alpha, 4x4 "fastest": weight 1 missed by up to 186, 4 by up to 82 with no
        // texel crossing an alpha test of 0.2, 8 and 16 no better)
        config.cw_a_weight = 4.0f;
    }
    astcenc_context *context = nullptr;
    const astcenc_error error = astcenc_context_alloc(&config, threads, &context, nullptr);
    if (error != ASTCENC_SUCCESS) {
        char line[160];
        std::snprintf(line, sizeof(line), "astcenc_context_alloc %dx%d: %s", key.x, key.y,
                      astcenc_get_error_string(error));
        Log(line);
        return false;
    }
    slot.context = context;
    slot.threads = threads;
    return true;
}

// below this many blocks an image is compressed by its caller alone (starting helpers costs more than it saves)
const size_t MIN_BLOCKS_FOR_HELPERS = 256;
// blocks per helper: a helper per this many blocks, up to the pool's threads
const size_t BLOCKS_PER_HELPER = 128;

}  // namespace

// --- the GL side ------------------------------------------------------------------------------------------------------

bool IsFootprint(int x, int y) {
    return FootprintIndex(x, y) >= 0;
}

int FootprintIndex(Footprint f) {
    return FootprintIndex(f.x, f.y);
}

uint32_t GLFormat(Footprint f, bool srgb) {
    const int index = FootprintIndex(f.x, f.y);
    if (index < 0) {
        return 0;
    }
    return (srgb ? GL_SRGB8_ALPHA8_ASTC_4x4 : GL_RGBA_ASTC_4x4) + static_cast<uint32_t>(index);
}

bool FromGLFormat(uint32_t glFormat, Footprint *f, bool *srgb) {
    bool isSrgb;
    uint32_t index;
    if (glFormat >= GL_RGBA_ASTC_4x4 && glFormat < GL_RGBA_ASTC_4x4 + 14) {
        isSrgb = false;
        index = glFormat - GL_RGBA_ASTC_4x4;
    } else if (glFormat >= GL_SRGB8_ALPHA8_ASTC_4x4 && glFormat < GL_SRGB8_ALPHA8_ASTC_4x4 + 14) {
        isSrgb = true;
        index = glFormat - GL_SRGB8_ALPHA8_ASTC_4x4;
    } else {
        return false;
    }
    if (f != nullptr) {
        *f = kFootprints[index];
    }
    if (srgb != nullptr) {
        *srgb = isSrgb;
    }
    return true;
}

bool HasExtension(const char *list, const char *name) {
    if (list == nullptr || name == nullptr) {
        return false;
    }
    const size_t length = std::strlen(name);
    for (const char *at = std::strstr(list, name); at != nullptr; at = std::strstr(at + length, name)) {
        if ((at == list || at[-1] == ' ') && (at[length] == ' ' || at[length] == '\0')) {
            return true;
        }
    }
    return false;
}

bool ContextDecodesASTC(int esMajor, int esMinor, bool isES, const char *extensions) {
    if (isES && (esMajor > 3 || (esMajor == 3 && esMinor >= 2))) {
        return true;    // core in OpenGL ES 3.2 (the LDR profile)
    }
    return HasExtension(extensions, "GL_KHR_texture_compression_astc_ldr");
}

// --- sizes --------------------------------------------------------------------------------------------------------------

size_t LevelSize(int w, int h, Footprint f) {
    if (w <= 0 || h <= 0 || f.x <= 0 || f.y <= 0) {
        return 0;
    }
    return static_cast<size_t>((w + f.x - 1) / f.x) * static_cast<size_t>((h + f.y - 1) / f.y) * 16;
}

size_t ChainSize(int w, int h, int levels, Footprint f) {
    size_t size = 0;
    for (int level = 0; level < levels; level++) {
        size += LevelSize(w, h, f);
        w = std::max(1, w >> 1);
        h = std::max(1, h >> 1);
    }
    return size;
}

int FullMipLevels(int w, int h) {
    int levels = 1;
    while (w > 1 || h > 1) {
        w = std::max(1, w >> 1);
        h = std::max(1, h >> 1);
        levels++;
    }
    return levels;
}

// --- settings -----------------------------------------------------------------------------------------------------------

Footprint WorldFootprint() {
    return GetSettings().world;
}

int QualityLevel() {
    return GetSettings().quality;
}

const char *QualityName() {
    return kQualityNames[GetSettings().quality];
}

uint32_t EncoderRevision() {
    const Settings &s = GetSettings();
    uint32_t hash = 2166136261u;
    const uint32_t parts[] = {WRAPPER_REVISION, ASTCENC_VERSION, static_cast<uint32_t>(s.quality),
                              static_cast<uint32_t>(s.world.x), static_cast<uint32_t>(s.world.y)};
    for (uint32_t part : parts) {
        for (int i = 0; i < 4; i++) {
            hash ^= (part >> (i * 8)) & 0xFF;
            hash *= 16777619u;
        }
    }
    return hash;
}

const char *Describe() {
    static const std::string line = [] {
        const Settings &s = GetSettings();
        char text[256];
        std::snprintf(text, sizeof(text),
                      "ASTC LDR: astc-encoder 5.7.1 (%s), world textures %dx%d, interface and normal maps 4x4, "
                      "quality %s, %u worker threads",
                      ASTCTEX_ISA_NAME, s.world.x, s.world.y, kQualityNames[s.quality], Pool::Get().Threads());
        return std::string(text);
    }();
    return line.c_str();
}

// --- compression ----------------------------------------------------------------------------------------------------------

namespace {

// Encode with the preset given (0 fastest .. 3 thorough) instead of the launcher's
bool EncodeAtQuality(const uint8_t *pixels, int w, int h, size_t pitch, Order order, Footprint f, Content content,
                     bool opaque, int quality, uint8_t *out) {
    if (pixels == nullptr || out == nullptr || w <= 0 || h <= 0 || !IsFootprint(f.x, f.y) || quality < 0 ||
        quality > 3) {
        return false;
    }
    const uint64_t startNs = NowNs();
    const size_t rowBytes = static_cast<size_t>(w) * 4;
    if (pitch == 0) {
        pitch = rowBytes;
    }

    // astcenc reads tightly packed rows: a sub-rectangle of a larger image is copied out first
    std::vector<uint8_t> packed;
    const uint8_t *data = pixels;
    if (pitch != rowBytes) {
        try {
            packed.resize(rowBytes * static_cast<size_t>(h));
        } catch (const std::bad_alloc &) {
            return false;
        }
        for (int y = 0; y < h; y++) {
            std::memcpy(packed.data() + rowBytes * static_cast<size_t>(y), pixels + pitch * static_cast<size_t>(y),
                        rowBytes);
        }
        data = packed.data();
    }

    void *slice = const_cast<uint8_t *>(data);
    astcenc_image image;
    image.dim_x = static_cast<unsigned>(w);
    image.dim_y = static_cast<unsigned>(h);
    image.dim_z = 1;
    image.data_type = ASTCENC_TYPE_U8;
    image.data = &slice;
    const astcenc_swizzle swizzle = SwizzleFor(order, content, opaque);
    const size_t size = LevelSize(w, h, f);

    const ContextKey key{f.x, f.y, static_cast<int>(content), quality};
    ContextSlot &slot = SlotFor(key);
    Pool &pool = Pool::Get();
    const unsigned threads = pool.Threads() + 1;

    bool ok = false;
    {
        std::lock_guard<std::mutex> use(slot.use);
        if (!EnsureContext(slot, threads)) {
            return false;
        }
        const size_t blocks = size / 16;
        const unsigned helpers = blocks < MIN_BLOCKS_FOR_HELPERS ? 0u :
                static_cast<unsigned>(std::min<size_t>(pool.Threads(), blocks / BLOCKS_PER_HELPER - 1));
        if (helpers == 0) {
            ok = astcenc_compress_image(slot.context, &image, &swizzle, out, size, 0) == ASTCENC_SUCCESS;
        } else {
            std::shared_ptr<Job> job = std::make_shared<Job>();
            job->context = slot.context;
            job->image = &image;
            job->swizzle = swizzle;
            job->out = out;
            job->size = size;
            for (unsigned i = 1; i <= helpers; i++) {
                pool.Submit([job, i] { RunHelper(job, i); });
            }
            // the caller works too, and returns once every block is done (by anyone)
            ok = astcenc_compress_image(slot.context, &image, &swizzle, out, size, 0) == ASTCENC_SUCCESS;
            std::unique_lock<std::mutex> lock(job->mutex);
            job->closed = true;
            job->cv.wait(lock, [&job] { return job->inside == 0; });
            ok = ok && !job->failed;
        }
        astcenc_compress_reset(slot.context);
    }
    {
        std::lock_guard<std::mutex> lock(TheContexts().mutex);
        slot.lastUseNs = NowNs();
    }

    Counters &counters = TheCounters();
    counters.images++;
    counters.texels += static_cast<uint64_t>(w) * static_cast<uint64_t>(h);
    counters.ns += NowNs() - startNs;
    return ok;
}

// The largest difference between the alpha of the blocks at 'blocks' (Content::ColorAlpha, compressed at 'quality' with
// the context of that key) decoded and the source's; 256 when they cannot be decoded
int MaxAlphaError(const uint8_t *blocks, int w, int h, Footprint f, int quality, const uint8_t *pixels, size_t pitch,
                  int alphaFloor) {
    const size_t rowBytes = static_cast<size_t>(w) * 4;
    if (pitch == 0) {
        pitch = rowBytes;
    }
    std::vector<uint8_t> decoded;
    try {
        decoded.resize(rowBytes * static_cast<size_t>(h));
    } catch (const std::bad_alloc &) {
        return 256;
    }
    void *slice = decoded.data();
    astcenc_image image;
    image.dim_x = static_cast<unsigned>(w);
    image.dim_y = static_cast<unsigned>(h);
    image.dim_z = 1;
    image.data_type = ASTCENC_TYPE_U8;
    image.data = &slice;
    // (the alpha is the 4th byte in RGBA and BGRA alike: no swizzle needed to compare it)
    const astcenc_swizzle swizzle{ASTCENC_SWZ_R, ASTCENC_SWZ_G, ASTCENC_SWZ_B, ASTCENC_SWZ_A};

    const ContextKey key{f.x, f.y, static_cast<int>(Content::ColorAlpha), quality};
    ContextSlot &slot = SlotFor(key);
    bool ok;
    {
        // the context that compressed them (a self-decompress context decodes only its own blocks), one thread
        std::lock_guard<std::mutex> use(slot.use);
        if (!EnsureContext(slot, Pool::Get().Threads() + 1)) {
            return 256;
        }
        ok = astcenc_decompress_image(slot.context, blocks, LevelSize(w, h, f), &image, &swizzle, 0) ==
             ASTCENC_SUCCESS;
        astcenc_decompress_reset(slot.context);
    }
    if (!ok) {
        return 256;
    }
    int worst = 0;
    for (int y = 0; y < h; y++) {
        const uint8_t *src = pixels + pitch * static_cast<size_t>(y) + 3;
        const uint8_t *dec = decoded.data() + rowBytes * static_cast<size_t>(y) + 3;
        for (int x = 0; x < w; x++, src += 4, dec += 4) {
            const int error = std::abs(static_cast<int>(*src) - static_cast<int>(*dec));
            if (error > worst) {
                worst = error;
            }
            if (alphaFloor > 0 && *src == 0 && *dec >= alphaFloor) {
                return 256;    // (a transparent texel would come through the alpha test)
            }
        }
    }
    return worst;
}

// the preset of the second attempt of EncodeCheckedAlpha: "medium"
const int CHECKED_ALPHA_RETRY_QUALITY = 2;

}  // namespace

bool Encode(const uint8_t *pixels, int w, int h, size_t pitch, Order order, Footprint f, Content content, bool opaque,
            uint8_t *out) {
    return EncodeAtQuality(pixels, w, h, pitch, order, f, content, opaque, GetSettings().quality, out);
}

bool EncodeCheckedAlpha(const uint8_t *pixels, int w, int h, size_t pitch, Order order, Footprint f, int maxAlphaError,
                        uint8_t *out, int *alphaError, bool *retried, int alphaFloor) {
    if (retried != nullptr) {
        *retried = false;
    }
    int error = 256;
    const int quality = GetSettings().quality;
    if (EncodeAtQuality(pixels, w, h, pitch, order, f, Content::ColorAlpha, false, quality, out)) {
        error = MaxAlphaError(out, w, h, f, quality, pixels, pitch, alphaFloor);
    }
    if (error > maxAlphaError && quality < CHECKED_ALPHA_RETRY_QUALITY) {
        if (retried != nullptr) {
            *retried = true;
        }
        error = 256;
        if (EncodeAtQuality(pixels, w, h, pitch, order, f, Content::ColorAlpha, false, CHECKED_ALPHA_RETRY_QUALITY,
                            out)) {
            error = MaxAlphaError(out, w, h, f, CHECKED_ALPHA_RETRY_QUALITY, pixels, pitch, alphaFloor);
        }
    }
    if (alphaError != nullptr) {
        *alphaError = error;
    }
    return error <= maxAlphaError;
}

namespace {

// sRGB <-> linear for the sRGB chains' mip filter: averaging the encoded values darkens the levels
struct SRGBTables {
    float toLinear[256];
    uint8_t toSRGB[4096];    // linear * 4095
    SRGBTables() {
        for (int i = 0; i < 256; i++) {
            const float c = i / 255.0f;
            toLinear[i] = c <= 0.04045f ? c / 12.92f : std::pow((c + 0.055f) / 1.055f, 2.4f);
        }
        for (int i = 0; i < 4096; i++) {
            const float l = i / 4095.0f;
            const float c = l <= 0.0031308f ? l * 12.92f : 1.055f * std::pow(l, 1.0f / 2.4f) - 0.055f;
            toSRGB[i] = static_cast<uint8_t>(std::lround(std::min(1.0f, std::max(0.0f, c)) * 255.0f));
        }
    }
};
const SRGBTables &TheSRGBTables() {
    static const SRGBTables *tables = new SRGBTables;
    return *tables;
}

// the next level, 2x2 texels averaged (1x2 / 2x1 at an odd edge, whose last texel counts twice); colorChannels of each
// texel through the sRGB tables when srgb (alpha stays linear)
void DownsampleImpl(const uint8_t *src, int w, int h, size_t pitch, uint8_t *dst, bool srgb, int alphaChannel) {
    if (pitch == 0) {
        pitch = static_cast<size_t>(w) * 4;
    }
    const int nw = std::max(1, w >> 1), nh = std::max(1, h >> 1);
    const SRGBTables *tables = srgb ? &TheSRGBTables() : nullptr;
    for (int y = 0; y < nh; y++) {
        const int y0 = std::min(y * 2, h - 1), y1 = std::min(y * 2 + 1, h - 1);
        const uint8_t *row0 = src + pitch * static_cast<size_t>(y0);
        const uint8_t *row1 = src + pitch * static_cast<size_t>(y1);
        uint8_t *o = dst + static_cast<size_t>(y) * nw * 4;
        for (int x = 0; x < nw; x++, o += 4) {
            const int x0 = std::min(x * 2, w - 1), x1 = std::min(x * 2 + 1, w - 1);
            const uint8_t *a = row0 + x0 * 4, *b = row0 + x1 * 4, *c = row1 + x0 * 4, *d = row1 + x1 * 4;
            for (int i = 0; i < 4; i++) {
                if (tables != nullptr && i != alphaChannel) {
                    const float l = (tables->toLinear[a[i]] + tables->toLinear[b[i]] + tables->toLinear[c[i]] +
                                     tables->toLinear[d[i]]) * 0.25f;
                    o[i] = tables->toSRGB[static_cast<int>(l * 4095.0f + 0.5f)];
                } else {
                    o[i] = static_cast<uint8_t>((a[i] + b[i] + c[i] + d[i] + 2) >> 2);
                }
            }
        }
    }
}

}  // namespace

void Downsample(const uint8_t *src, int w, int h, size_t pitch, uint8_t *dst) {
    DownsampleImpl(src, w, h, pitch, dst, false, 3);
}

bool EncodeChain(const uint8_t *pixels, int w, int h, size_t pitch, Order order, int levels, Footprint f,
                 Content content, bool opaque, uint8_t *out, size_t *levelOffsets) {
    if (pixels == nullptr || out == nullptr || w <= 0 || h <= 0 || levels <= 0 || levels > FullMipLevels(w, h)) {
        return false;
    }
    std::vector<uint8_t> buffers[2];
    const uint8_t *level = pixels;
    size_t levelPitch = pitch != 0 ? pitch : static_cast<size_t>(w) * 4;
    size_t pos = 0;
    for (int i = 0; i < levels; i++) {
        if (levelOffsets != nullptr) {
            levelOffsets[i] = pos;
        }
        if (!Encode(level, w, h, levelPitch, order, f, content, opaque, out + pos)) {
            return false;
        }
        pos += LevelSize(w, h, f);
        if (i + 1 == levels) {
            break;
        }
        const int nw = std::max(1, w >> 1), nh = std::max(1, h >> 1);
        std::vector<uint8_t> &next = buffers[i & 1];
        try {
            next.resize(static_cast<size_t>(nw) * nh * 4);
        } catch (const std::bad_alloc &) {
            return false;
        }
        DownsampleImpl(level, w, h, levelPitch, next.data(), content == Content::ColorSRGB, 3);
        level = next.data();
        levelPitch = static_cast<size_t>(nw) * 4;
        w = nw;
        h = nh;
    }
    if (levelOffsets != nullptr) {
        levelOffsets[levels] = pos;
    }
    return true;
}

bool IsOpaque(const uint8_t *pixels, int w, int h, size_t pitch) {
    if (pixels == nullptr) {
        return false;
    }
    if (pitch == 0) {
        pitch = static_cast<size_t>(w) * 4;
    }
    for (int y = 0; y < h; y++) {
        const uint8_t *row = pixels + pitch * static_cast<size_t>(y) + 3;
        uint8_t all = 255;
        for (int x = 0; x < w; x++) {
            all &= row[x * 4];
        }
        if (all != 255) {
            return false;
        }
    }
    return true;
}

size_t ReleaseMemory() {
    return FreeIdleContexts(0);
}

Stats TakeStats() {
    Counters &counters = TheCounters();
    Stats stats;
    stats.images = counters.images.exchange(0);
    stats.texels = counters.texels.exchange(0);
    stats.ms = counters.ns.exchange(0) / 1e6;
    return stats;
}

}  // namespace astctex
