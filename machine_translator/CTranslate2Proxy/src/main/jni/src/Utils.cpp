#include "jni.h"
#include <android/log.h>
#include <string>
#include <thread>
#include "ctranslate2/translator.h"
#include "sentencepiece_processor.h"

using namespace sentencepiece;
using namespace ctranslate2;
using namespace std;

vector<vector<string>> tokenize_sentences(SentencePieceProcessor *tokenizer,
                                          const vector<string> *sentences) {
    std::vector<std::vector<std::string>> tokenized;
    for (const auto &s: *sentences) {
        std::vector<std::string> tokens;
        tokenizer->Encode(s, &tokens);
        tokenized.push_back(tokens);
    }
    return tokenized;
}

// Adds a decoded sentence to the translation: its target language token (the model's output starts with it) taken
// off when it is there, spaces trimmed, sentences joined by one space. (The callers took a fixed 6 characters
// off - wrong for the 3 letter codes, "__ast__" - and then the first character of all.)
void append_sentence(string &out, string decoded, const string &prefix) {
    if (!prefix.empty() && decoded.compare(0, prefix.size(), prefix) == 0) {
        decoded.erase(0, prefix.size());
    }
    const auto start = decoded.find_first_not_of(' ');
    if (start == string::npos) {
        return;
    }
    decoded.erase(0, start);
    while (!decoded.empty() && decoded.back() == ' ') {
        decoded.pop_back();
    }
    if (!out.empty()) {
        out += ' ';
    }
    out += decoded;
}

string decode(SentencePieceProcessor *tokenizer, const vector<TranslationResult> &results) {
    // (no results: pop_back on the empty string was undefined)
    std::string full_output;
    for (const auto& result : results) {
        std::string output;
        tokenizer->Decode(result.output(), &output);
        append_sentence(full_output, output, "");
    }
    return full_output;
}

TranslationOptions create_translation_options(){
    ctranslate2::TranslationOptions options;
    options.beam_size = 5;
    options.length_penalty = 0.6f;
    options.sampling_temperature = 0.0f;
    options.repetition_penalty = 1.2f;
    return options;
}

unique_ptr<Translator> create_translator (string model_path, bool multi_thread = true ) {
    if (multi_thread) {
        unsigned int num_threads = std::thread::hardware_concurrency();

        if (num_threads == 0){
            num_threads = 1;
        }
        else if (num_threads >=3){
            num_threads = 3;
        }

        ReplicaPoolConfig config;
        config.num_threads_per_replica = num_threads;

        vector<int> vector = {0};

        return make_unique<Translator>(
                model_path,
                ctranslate2::Device::CPU, ctranslate2::ComputeType::INT8_FLOAT32, vector, false,
                config);
    }
    return make_unique<Translator>(
            model_path,
            ctranslate2::Device::CPU, ctranslate2::ComputeType::INT8_FLOAT32);
}

// Loads the tokenizer and the model. They are kept only when both loaded: a C++ exception (a model folder half
// unpacked, a file missing or broken: CTranslate2 throws) left the JNI call and ended the process
// (std::terminate). Then nothing is loaded, and the translations are reported not done.
bool load_model(unique_ptr<SentencePieceProcessor> &sp_out, const string &spm_path,
                unique_ptr<Translator> &translator_out, const string &model_path) {
    try {
        auto processor = make_unique<SentencePieceProcessor>();
        const auto status = processor->Load(spm_path);
        if (!status.ok()) {
            __android_log_print(ANDROID_LOG_ERROR, "CTranslate2Proxy", "sentencepiece %s: %s",
                                spm_path.c_str(), status.ToString().c_str());
            return false;
        }
        auto translator = create_translator(model_path, true);
        sp_out = std::move(processor);
        translator_out = std::move(translator);
        return true;
    } catch (const std::exception &e) {
        __android_log_print(ANDROID_LOG_ERROR, "CTranslate2Proxy", "model %s: %s", model_path.c_str(), e.what());
    } catch (...) {
        __android_log_print(ANDROID_LOG_ERROR, "CTranslate2Proxy", "model %s: unknown error", model_path.c_str());
    }
    return false;
}

extern "C" {
// UTF-8 both ways through java's own conversion: GetStringUTFChars and NewStringUTF use modified UTF-8, so a
// character outside the BMP (emoji, rare CJK) went to sentencepiece as two broken 3 byte sequences, and the
// model's 4 byte sequences came back mangled (an abort under CheckJNI).
// Null when no string could be made (a pending java exception is thrown on return).
jstring toJString(JNIEnv *env, const std::string &str) {
    jbyteArray bytes = env->NewByteArray(static_cast<jsize>(str.size()));
    if (bytes == nullptr) {
        return nullptr;
    }
    env->SetByteArrayRegion(bytes, 0, static_cast<jsize>(str.size()), reinterpret_cast<const jbyte *>(str.data()));
    jclass stringClass = env->FindClass("java/lang/String");
    jmethodID ctor = stringClass != nullptr ? env->GetMethodID(stringClass, "<init>", "([BLjava/lang/String;)V")
                                            : nullptr;
    jstring charset = env->NewStringUTF("UTF-8");
    jstring result = nullptr;
    if (ctor != nullptr && charset != nullptr) {
        result = static_cast<jstring>(env->NewObject(stringClass, ctor, bytes, charset));
    }
    env->DeleteLocalRef(charset);
    env->DeleteLocalRef(stringClass);
    env->DeleteLocalRef(bytes);
    return result;
}

// Empty for a null string or a failed conversion.
std::string jstringToStdString(JNIEnv *env, jstring jStr) {
    if (jStr == nullptr) {
        return {};
    }
    jclass stringClass = env->GetObjectClass(jStr);
    jmethodID getBytes = env->GetMethodID(stringClass, "getBytes", "(Ljava/lang/String;)[B");
    jstring charset = env->NewStringUTF("UTF-8");
    jbyteArray bytes = nullptr;
    if (getBytes != nullptr && charset != nullptr) {
        bytes = static_cast<jbyteArray>(env->CallObjectMethod(jStr, getBytes, charset));
    }
    std::string result;
    if (env->ExceptionCheck()) {
        env->ExceptionClear();
    } else if (bytes != nullptr) {
        const jsize length = env->GetArrayLength(bytes);
        result.resize(static_cast<size_t>(length));
        env->GetByteArrayRegion(bytes, 0, length, reinterpret_cast<jbyte *>(result.data()));
    }
    env->DeleteLocalRef(bytes);
    env->DeleteLocalRef(charset);
    env->DeleteLocalRef(stringClass);
    return result;
}

vector<std::string> toVectorString (JNIEnv* env, jobject sentences){
    std::vector<std::string> nativeSentences;
    if (sentences == nullptr) {
        return nativeSentences;
    }

    jclass listClass = env->GetObjectClass(sentences);
    jmethodID sizeMethod = env->GetMethodID(listClass, "size", "()I");
    jmethodID getMethod  = env->GetMethodID(listClass, "get", "(I)Ljava/lang/Object;");

    jint size = env->CallIntMethod(sentences, sizeMethod);

    for (jint i = 0; i < size; ++i) {
        jstring word = (jstring) env->CallObjectMethod(sentences, getMethod, i);
        nativeSentences.emplace_back(jstringToStdString(env, word));
        env->DeleteLocalRef(word);
    }
    env->DeleteLocalRef(listClass);
    return nativeSentences;
}
}
