/*
 * Capsule MUSIC: thin JNI adapter for CTranslate2 and SentencePiece.
 * Original Capsule adapter, GPL-3.0. The inference and tokenization are
 * provided by the upstream libraries, not implemented here.
 */
#include <jni.h>
#include <algorithm>
#include <memory>
#include <stdexcept>
#include <string>
#include <vector>
#include "ctranslate2/translator.h"
#include "ctranslate2/logging.h"
#include "sentencepiece_processor.h"

namespace {
struct Engine {
    sentencepiece::SentencePieceProcessor source;
    sentencepiece::SentencePieceProcessor target;
    std::unique_ptr<ctranslate2::Translator> translator;
};

void fail(JNIEnv* env) {
    if (env->ExceptionCheck()) return;
    auto klass = env->FindClass("java/lang/IllegalStateException");
    if (klass) env->ThrowNew(klass, "Local translation engine failed");
}

std::string pathString(JNIEnv* env, jstring value) {
    if (!value) throw std::runtime_error("Missing model path");
    const char* chars = env->GetStringUTFChars(value, nullptr);
    if (!chars) throw std::runtime_error("Missing path");
    std::string result(chars);
    env->ReleaseStringUTFChars(value, chars);
    return result;
}
}
extern "C" {
JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM*, void*) {
    ctranslate2::set_log_level(ctranslate2::LogLevel::Off);
    return JNI_VERSION_1_6;
}

JNIEXPORT jlong JNICALL Java_com_nikhil_yt_lyrics_Ct2Native_nativeOpen(
    JNIEnv* env, jobject, jstring directory) {
    try {
        auto dir = pathString(env, directory);
        auto engine = std::make_unique<Engine>();
        if (!engine->source.Load(dir + "/source.spm").ok() ||
            !engine->target.Load(dir + "/target.spm").ok()) {
            throw std::runtime_error("Tokenizer load failed");
        }
        ctranslate2::ReplicaPoolConfig config;
        config.num_threads_per_replica = 1;
        config.max_queued_batches = 1;
        engine->translator = std::make_unique<ctranslate2::Translator>(
            dir, ctranslate2::Device::CPU, ctranslate2::ComputeType::INT8,
            std::vector<int>{0}, false, config);
        return reinterpret_cast<jlong>(engine.release());
    } catch (...) {
        fail(env);
        return 0;
    }
}

JNIEXPORT void JNICALL Java_com_nikhil_yt_lyrics_Ct2Native_nativeClose(
    JNIEnv*, jobject, jlong handle) {
    delete reinterpret_cast<Engine*>(handle);
}

JNIEXPORT jbyteArray JNICALL Java_com_nikhil_yt_lyrics_Ct2Native_nativeTranslate(
    JNIEnv* env, jobject, jlong handle, jbyteArray input) {
    try {
        auto* engine = reinterpret_cast<Engine*>(handle);
        if (!engine || !input) throw std::runtime_error("Missing input");
        const auto bytes = env->GetArrayLength(input);
        if (bytes < 1 || bytes > 2400) throw std::runtime_error("Input limit");
        std::string text(static_cast<size_t>(bytes), '\0');
        env->GetByteArrayRegion(input, 0, bytes, reinterpret_cast<jbyte*>(text.data()));
        if (env->ExceptionCheck()) return nullptr;

        std::vector<std::string> tokens;
        if (!engine->source.Encode(text, &tokens).ok() || tokens.empty() || tokens.size() > 192) {
            throw std::runtime_error("Invalid source tokens");
        }
        // This pinned Marian conversion has add_source_eos=false. Append
        // the same EOS that the original Hugging Face tokenizer supplies.
        tokens.push_back("</s>");
        ctranslate2::TranslationOptions options;
        options.beam_size = 2;
        options.max_input_length = 193;
        options.max_decoding_length = std::min<size_t>(192, std::max<size_t>(24, tokens.size() * 3 + 12));
        options.return_end_token = true;
        options.disable_unk = true;
        options.suppress_sequences = {{"<pad>"}};
        options.no_repeat_ngram_size = 4;
        auto result = engine->translator->translate_batch({tokens}, options, 1);
        if (result.size() != 1 || result.front().hypotheses.empty()) {
            throw std::runtime_error("No hypothesis");
        }
        auto pieces = result.front().output();
        // Never publish an unterminated generation as a complete translation.
        if (pieces.empty() || pieces.back() != "</s>") throw std::runtime_error("Truncated translation");
        pieces.pop_back();
        std::string translated;
        if (!engine->target.Decode(pieces, &translated).ok() ||
            translated.empty() || translated.size() > 8000) {
            throw std::runtime_error("Invalid target text");
        }
        auto output = env->NewByteArray(static_cast<jsize>(translated.size()));
        if (!output) return nullptr;
        env->SetByteArrayRegion(output, 0, static_cast<jsize>(translated.size()),
            reinterpret_cast<const jbyte*>(translated.data()));
        return output;
    } catch (...) {
        fail(env);
        return nullptr;
    }
}
}
