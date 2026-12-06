// SPDX-License-Identifier: GPL-3.0-only
// Original Capsule JNI bridge to upstream Apache-2.0 SentencePiece.
#include <jni.h>
#include <memory>
#include <stdexcept>
#include <string>
#include <vector>
#include "sentencepiece_processor.h"
namespace {
using Processor = sentencepiece::SentencePieceProcessor;
void fail(JNIEnv* env) {
    if (env->ExceptionCheck()) return;
    auto type = env->FindClass("java/lang/IllegalStateException");
    if (type) env->ThrowNew(type, "SentencePiece operation failed");
}
std::string input(JNIEnv* env, jbyteArray bytes, int limit) {
    if (!bytes) throw std::runtime_error("Missing input");
    auto n = env->GetArrayLength(bytes);
    if (n < 0 || n > limit) throw std::runtime_error("Input limit");
    std::string text(static_cast<size_t>(n), '\0');
    if (n) env->GetByteArrayRegion(bytes, 0, n, reinterpret_cast<jbyte*>(text.data()));
    if (env->ExceptionCheck()) throw std::runtime_error("JNI input");
    return text;
}
jbyteArray output(JNIEnv* env, const std::string& text) {
    if (text.size() > 16000) throw std::runtime_error("Output limit");
    auto result = env->NewByteArray(static_cast<jsize>(text.size()));
    if (result && !text.empty())
        env->SetByteArrayRegion(result, 0, static_cast<jsize>(text.size()), reinterpret_cast<const jbyte*>(text.data()));
    return result;
}
}
extern "C" {
JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM*, void*) { return JNI_VERSION_1_6; }
JNIEXPORT jlong JNICALL Java_com_nikhil_yt_lyrics_Ct2Native_nativeOpen(JNIEnv* env, jobject, jstring path) {
    try {
        if (!path) throw std::runtime_error("Missing model");
        auto chars = env->GetStringUTFChars(path, nullptr);
        if (!chars) return 0;
        std::string filename;
        try { filename = chars; } catch (...) { env->ReleaseStringUTFChars(path, chars); throw; }
        env->ReleaseStringUTFChars(path, chars);
        auto processor = std::make_unique<Processor>();
        if (!processor->Load(filename).ok()) throw std::runtime_error("Model load");
        return reinterpret_cast<jlong>(processor.release());
    } catch (...) { fail(env); return 0; }
}
JNIEXPORT void JNICALL Java_com_nikhil_yt_lyrics_Ct2Native_nativeClose(JNIEnv*, jobject, jlong handle) {
    delete reinterpret_cast<Processor*>(handle);
}
JNIEXPORT jbyteArray JNICALL Java_com_nikhil_yt_lyrics_Ct2Native_nativeEncode(JNIEnv* env, jobject, jlong handle, jbyteArray bytes) {
    try {
        auto* processor = reinterpret_cast<Processor*>(handle);
        if (!processor) throw std::runtime_error("No tokenizer");
        std::vector<std::string> pieces;
        if (!processor->Encode(input(env, bytes, 2400), &pieces).ok()) throw std::runtime_error("Encode");
        std::string joined;
        for (const auto& piece : pieces) {
            if (!joined.empty()) joined.push_back('\0');
            joined += piece;
        }
        return output(env, joined);
    } catch (...) { fail(env); return nullptr; }
}
JNIEXPORT jbyteArray JNICALL Java_com_nikhil_yt_lyrics_Ct2Native_nativeDecode(JNIEnv* env, jobject, jlong handle, jbyteArray bytes) {
    try {
        auto* processor = reinterpret_cast<Processor*>(handle);
        if (!processor) throw std::runtime_error("No tokenizer");
        auto text = input(env, bytes, 16000);
        std::vector<std::string> pieces;
        size_t start = 0;
        while (start < text.size()) {
            auto end = text.find('\0', start);
            pieces.push_back(text.substr(start, end == std::string::npos ? end : end - start));
            if (end == std::string::npos) break;
            start = end + 1;
        }
        std::string decoded;
        if (!processor->Decode(pieces, &decoded).ok()) throw std::runtime_error("Decode");
        return output(env, decoded);
    } catch (...) { fail(env); return nullptr; }
}
}
