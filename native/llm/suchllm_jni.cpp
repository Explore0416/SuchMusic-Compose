#include "llm_engine.h"

#include <android/log.h>
#include <jni.h>

#include <string>
#include <vector>

namespace {

constexpr const char * TAG = "SuchLlm";

LlmEngine * from_handle(jlong handle) {
    return reinterpret_cast<LlmEngine *>(static_cast<intptr_t>(handle));
}

std::string to_string(JNIEnv * env, jstring value) {
    if (!value) return {};
    const char * chars = env->GetStringUTFChars(value, nullptr);
    if (!chars) return {};
    std::string result(chars);
    env->ReleaseStringUTFChars(value, chars);
    return result;
}

} // namespace

extern "C" {

JNIEXPORT jlong JNICALL
Java_com_suchmusic_compose_recommend_LocalLlm_nativeCreate(
        JNIEnv * env, jobject /*thiz*/, jstring model_path, jint n_ctx, jint n_threads) {
    const std::string path = to_string(env, model_path);
    LlmEngine * engine = llm_create(path.c_str(), n_ctx, n_threads);
    if (!engine) {
        __android_log_print(ANDROID_LOG_WARN, TAG, "load model failed: %s", path.c_str());
        return 0;
    }
    return static_cast<jlong>(reinterpret_cast<intptr_t>(engine));
}

JNIEXPORT void JNICALL
Java_com_suchmusic_compose_recommend_LocalLlm_nativeDestroy(JNIEnv * /*env*/, jobject /*thiz*/, jlong handle) {
    llm_destroy(from_handle(handle));
}

JNIEXPORT void JNICALL
Java_com_suchmusic_compose_recommend_LocalLlm_nativeCancel(JNIEnv * /*env*/, jobject /*thiz*/, jlong handle) {
    llm_cancel(from_handle(handle));
}

JNIEXPORT jstring JNICALL
Java_com_suchmusic_compose_recommend_LocalLlm_nativeGenerate(
        JNIEnv * env,
        jobject /*thiz*/,
        jlong handle,
        jstring prompt,
        jint max_tokens,
        jfloat temperature,
        jfloat top_p,
        jint seed) {
    const std::string text = to_string(env, prompt);
    const std::string out = llm_generate(
            from_handle(handle), text.c_str(), max_tokens, temperature, top_p, seed);
    return env->NewStringUTF(out.c_str());
}

JNIEXPORT jfloatArray JNICALL
Java_com_suchmusic_compose_recommend_LocalLlm_nativeClassify(
        JNIEnv * env,
        jobject /*thiz*/,
        jlong handle,
        jstring prompt,
        jobjectArray candidates) {
    const std::string text = to_string(env, prompt);
    std::vector<std::string> items;
    const jsize count = candidates ? env->GetArrayLength(candidates) : 0;
    items.reserve(static_cast<size_t>(count));
    for (jsize i = 0; i < count; ++i) {
        auto item = static_cast<jstring>(env->GetObjectArrayElement(candidates, i));
        items.push_back(to_string(env, item));
        env->DeleteLocalRef(item);
    }

    const std::vector<float> scores = llm_classify(from_handle(handle), text.c_str(), items);
    jfloatArray result = env->NewFloatArray(static_cast<jsize>(scores.size()));
    if (result && !scores.empty()) {
        env->SetFloatArrayRegion(result, 0, static_cast<jsize>(scores.size()), scores.data());
    }
    return result;
}

JNIEXPORT jint JNICALL
Java_com_suchmusic_compose_recommend_LocalLlm_nativeTokenCount(
        JNIEnv * env, jobject /*thiz*/, jlong handle, jstring text) {
    const std::string value = to_string(env, text);
    return llm_token_count(from_handle(handle), value.c_str());
}

} // extern "C"
