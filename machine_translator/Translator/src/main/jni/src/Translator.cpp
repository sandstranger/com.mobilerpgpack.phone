#include "Translator.h"
#include <atomic>
#include <cstring>
#include <mutex>
#include <string>
#include <unordered_map>
#include <unordered_set>

#ifdef __cplusplus
extern "C" {
#endif

using namespace std;

// The java side's callbacks (JNA, TranslationManager). ints, not bools: JNA takes a java boolean as a 32 bit int
// both ways, and of a C bool only the low byte is defined on arm64.
typedef int (*is_translated_delegate)(const char *input, const int inputLength);
typedef void (*translate_delegate)(const char *input, const int inputLength, const int textFromDialog);
typedef const char *(*get_translation_delegate)(const char *input, const int inputLength);

// registered on the UI thread, called on the game's
static atomic<is_translated_delegate> is_translated_instance{nullptr};
static atomic<translate_delegate> translate_instance{nullptr};
static atomic<get_translation_delegate> get_translation_instance{nullptr};

// Never destroyed (made with new): the game's thread may still translate while exit() runs the static
// destructors. Entries are never erased: the strings handed to the game stay valid.
static mutex &cacheMutex = *new mutex;
static unordered_map<string, string> &translationCache = *new unordered_map<string, string>;
static unordered_set<string> &translatedEntries = *new unordered_set<string>;

void registerTranslateDelegate(translate_delegate instance) {
    translate_instance.store(instance, memory_order_release);
}

void registerIsTranslatedDelegate(is_translated_delegate instance) {
    is_translated_instance.store(instance, memory_order_release);
}

void registerGetTranslationDelegate(get_translation_delegate instance) {
    get_translation_instance.store(instance, memory_order_release);
}

const char *translate(const char *input, bool textFromDialog) {
    const auto isTranslatedFn = is_translated_instance.load(memory_order_acquire);
    const auto translateFn = translate_instance.load(memory_order_acquire);
    const auto getTranslationFn = get_translation_instance.load(memory_order_acquire);

    if (input == nullptr || isTranslatedFn == nullptr || translateFn == nullptr || getTranslationFn == nullptr) {
        return input;
    }

    // (one engine thread at a time: the maps were not safe for two)
    lock_guard<mutex> lock(cacheMutex);

    if (const auto cached = translationCache.find(input); cached != translationCache.end()) {
        return cached->second.c_str();
    }

    const int inputLength = static_cast<int>(strlen(input));
    const bool isTranslated = isTranslatedFn(input, inputLength) != 0;

    if (!isTranslated && translatedEntries.contains(input)) {
        return input;
    }

    if (!isTranslated) {
        translateFn(input, inputLength, textFromDialog ? 1 : 0);
        translatedEntries.insert(input);
        return input;
    }

    translatedEntries.erase(input);

    // null when the callback had nothing (or threw): a std::string made from it crashed
    const char *translation = getTranslationFn(input, inputLength);
    if (translation == nullptr || *translation == '\0') {
        return input;
    }

    auto &entry = translationCache[input];
    entry = translation;
    return entry.c_str();
}
#ifdef __cplusplus
}
#endif
