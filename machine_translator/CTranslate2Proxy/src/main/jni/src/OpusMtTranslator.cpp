#include "jni.h"
#include <android/log.h>
#include <ctranslate2/translator.h>
#include <sentencepiece_processor.h>
#include <iostream>
#include <vector>
#include <string>
#include <stdexcept>

using namespace std;
using namespace sentencepiece;
using namespace ctranslate2;

extern TranslationOptions create_translation_options();
extern unique_ptr<Translator> create_translator (string model_path, bool multi_thread = true );
extern vector<vector<string>> tokenize_sentences(SentencePieceProcessor *tokenizer,
                                                 const vector<string> *sentences);
extern string decode(SentencePieceProcessor *tokenizer, const vector<TranslationResult> &results);
extern bool load_model(unique_ptr<SentencePieceProcessor> &sp_out, const string &spm_path,
                       unique_ptr<Translator> &translator_out, const string &model_path);

// (the java side calls in under its lock: one call at a time)
// Never destroyed (references to objects made with new): a game quits with exit() (the launcher's exitProcess,
// the engines' own), which runs the static destructors while a translation on a background thread may still
// be inside translate_batch - the model, its worker thread pool and the tokenizers were destroyed under it.
// release() still frees what they hold (reset).
static std::unique_ptr<ctranslate2::Translator> &translator = *new std::unique_ptr<ctranslate2::Translator>();
static std::unique_ptr<SentencePieceProcessor> &sp_source = *new std::unique_ptr<SentencePieceProcessor>();
static std::unique_ptr<SentencePieceProcessor> &sp_target = *new std::unique_ptr<SentencePieceProcessor>();

// Empty when not translated: no model, an error, nothing came out (the input was returned, and the app took it
// for the translation and saved it)
static std::string Translate (const string &input, const vector<string> *sentences){
    if (input.empty() || !translator || !sp_source || !sp_target) {
        return {};
    }

    try {
        auto tokenized = tokenize_sentences(sp_source.get(), sentences);
        auto results = translator->translate_batch(tokenized,
                                                   create_translation_options());

        return decode(sp_target.get(), results);
    }
    catch (...) {
        return {};
    }
}

extern "C" {
extern jstring toJString(JNIEnv *env, const std::string &str);
extern std::string jstringToStdString(JNIEnv *env, jstring jStr);
extern vector<string> toVectorString (JNIEnv* env, jobject sentences);

JNIEXPORT void JNICALL
Java_com_mobilerpgpack_ctranslate2proxy_OpusMtTranslator_initializeFromJni
        (JNIEnv *env, jobject thisObject, jstring pathToTranslationModel,
         jstring pathToSourceProcessor,
         jstring pathToTargetProcessor) {
    if (translator!= nullptr) {
        return;
    }

    // the target tokenizer first, then the source one with the model (kept only when all of them loaded)
    auto target = make_unique<SentencePieceProcessor>();
    const string targetPath = jstringToStdString(env, pathToTargetProcessor);
    try {
        const auto status = target->Load(targetPath);
        if (!status.ok()) {
            __android_log_print(ANDROID_LOG_ERROR, "CTranslate2Proxy", "sentencepiece %s: %s",
                                targetPath.c_str(), status.ToString().c_str());
            return;
        }
    } catch (...) {
        return;
    }
    if (load_model(sp_source, jstringToStdString(env, pathToSourceProcessor),
                   translator, jstringToStdString(env, pathToTranslationModel))) {
        sp_target = std::move(target);
    }
}

// null: not translated
JNIEXPORT jstring JNICALL Java_com_mobilerpgpack_ctranslate2proxy_OpusMtTranslator_translateFromJni
        (JNIEnv *env, jobject thisObject,jstring text, jobject sentences) {
    if (translator == nullptr){
        return nullptr;
    }
    vector<string> nativeSentences = toVectorString(env,sentences);
    const string translated = Translate(jstringToStdString(env, text), &nativeSentences);
    return translated.empty() ? nullptr : toJString(env, translated);
}

JNIEXPORT void JNICALL Java_com_mobilerpgpack_ctranslate2proxy_OpusMtTranslator_releaseFromJni
        (JNIEnv *env, jobject thisObject) {
    if (translator != nullptr) {
        translator->detach_models();
    }
    translator.reset();
    sp_target.reset();
    sp_source.reset();
}
}
