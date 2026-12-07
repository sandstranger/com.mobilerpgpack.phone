#include <jni.h>
#include <string>
#include <vector>
#include <ctranslate2/translator.h>
#include "sentencepiece_processor.h"

using namespace std;
using namespace sentencepiece;
using namespace ctranslate2;

extern TranslationOptions create_translation_options();
extern unique_ptr<Translator> create_translator (string model_path, bool multi_thread = true );
extern vector<vector<string>> tokenize_sentences(SentencePieceProcessor *tokenizer,
                                                 const vector<string> *sentences);
extern void append_sentence(string &out, string decoded, const string &prefix);
extern bool load_model(unique_ptr<SentencePieceProcessor> &sp_out, const string &spm_path,
                       unique_ptr<Translator> &translator_out, const string &model_path);

// (the java side calls in under its lock: one call at a time)
// Never destroyed (references to objects made with new): a game quits with exit() (the launcher's exitProcess,
// the engines' own), which runs the static destructors while a translation on a background thread may still
// be inside translate_batch - the model, its worker thread pool and the tokenizers were destroyed under it.
// release() still frees what they hold (reset).
static unique_ptr<SentencePieceProcessor> &sp = *new unique_ptr<SentencePieceProcessor>();
static unique_ptr<ctranslate2::Translator> &translator = *new unique_ptr<ctranslate2::Translator>();

// Empty when not translated: no model, an error, nothing came out (the input was returned, and the app took it
// for the translation and saved it)
static string nllb_200_translate(const string &input, const vector<string> *sentences, const string *source_locale,
                                 const string *target_locale) {
    if (input.empty() || !translator || !sp) {
        return {};
    }

    try {
        const vector<vector<string>> target_prefixes(sentences->size(), vector<string>{*target_locale});

        auto tokenized_sentences = tokenize_sentences(sp.get(), sentences);

        for (auto& sentence : tokenized_sentences) {
            sentence.insert(sentence.begin(), *source_locale);
            sentence.insert(sentence.end(),"</s>");
        }

        auto translation_options = create_translation_options();
        auto results = translator->translate_batch(tokenized_sentences,
                                                   target_prefixes, translation_options);

        string full_output;
        for (const auto& result : results) {
            string decoded;
            sp->Decode(result.output(),&decoded);
            append_sentence(full_output, decoded, *target_locale);
        }
        return full_output;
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
Java_com_mobilerpgpack_ctranslate2proxy_NLLB200Translator_initializeFromJni
        (JNIEnv *env, jobject thisObject, jstring pathToTranslationModel,
         jstring pathToSourceProcessor) {
    if (translator!= nullptr) {
        return;
    }
    load_model(sp, jstringToStdString(env, pathToSourceProcessor),
               translator, jstringToStdString(env, pathToTranslationModel));
}

// null: not translated
JNIEXPORT jstring JNICALL Java_com_mobilerpgpack_ctranslate2proxy_NLLB200Translator_translateFromJni
        (JNIEnv *env, jobject thisObject, jstring text, jobject sentences, jstring sourceLocale,
         jstring targetLocale) {
    if (translator == nullptr){
        return nullptr;
    }

    string textString = jstringToStdString(env,text);
    string sourceLocaleString = jstringToStdString(env, sourceLocale);
    string targetLocaleString = jstringToStdString(env,targetLocale);
    auto native_sentences = toVectorString(env, sentences);

    const string translated = nllb_200_translate(textString, &native_sentences, &sourceLocaleString,
                                                 &targetLocaleString);
    return translated.empty() ? nullptr : toJString(env, translated);
}

JNIEXPORT void JNICALL Java_com_mobilerpgpack_ctranslate2proxy_NLLB200Translator_releaseFromJni
        (JNIEnv *env, jobject thisObject) {
    if (translator != nullptr) {
        translator->detach_models();
    }
    translator.reset();
    sp.reset();
}
}
