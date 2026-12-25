package com.suchmusic.compose.recommend

/**
 * 本地推理库（libsuchllm.so，基于 llama.cpp）的 JNI 门面。
 *
 * - 原生库只打包了 arm64-v8a / armeabi-v7a；其他 ABI 上 [isAvailable] 为 false，
 *   上层自动退回确定性推荐策略，不会崩溃
 * - 同一个 handle 的 generate / classify 在 C++ 侧用互斥锁串行；调用方仍需保证单线程使用
 */
object LocalLlm {

    private val loaded: Boolean = runCatching { System.loadLibrary("suchllm") }.isSuccess

    val isAvailable: Boolean get() = loaded

    fun create(modelPath: String, nCtx: Int, threads: Int): Long {
        if (!loaded) return 0L
        return runCatching { nativeCreate(modelPath, nCtx, threads) }.getOrDefault(0L)
    }

    fun destroy(handle: Long) {
        if (!loaded || handle == 0L) return
        runCatching { nativeDestroy(handle) }
    }

    fun cancel(handle: Long) {
        if (!loaded || handle == 0L) return
        runCatching { nativeCancel(handle) }
    }

    fun generate(
        handle: Long,
        prompt: String,
        maxTokens: Int,
        temperature: Float = 0.3f,
        topP: Float = 0.9f,
        seed: Int = 42,
    ): String {
        if (!loaded || handle == 0L) return ""
        return runCatching { nativeGenerate(handle, prompt, maxTokens, temperature, topP, seed) }.getOrDefault("")
    }

    fun classify(handle: Long, prompt: String, candidates: List<String>): FloatArray {
        if (!loaded || handle == 0L || candidates.isEmpty()) return FloatArray(0)
        return runCatching { nativeClassify(handle, prompt, candidates.toTypedArray()) }.getOrDefault(FloatArray(0))
    }

    fun tokenCount(handle: Long, text: String): Int {
        if (!loaded || handle == 0L) return 0
        return runCatching { nativeTokenCount(handle, text) }.getOrDefault(0)
    }

    private external fun nativeCreate(modelPath: String, nCtx: Int, threads: Int): Long
    private external fun nativeDestroy(handle: Long)
    private external fun nativeCancel(handle: Long)
    private external fun nativeGenerate(
        handle: Long,
        prompt: String,
        maxTokens: Int,
        temperature: Float,
        topP: Float,
        seed: Int,
    ): String
    private external fun nativeClassify(handle: Long, prompt: String, candidates: Array<String>): FloatArray
    private external fun nativeTokenCount(handle: Long, text: String): Int
}
