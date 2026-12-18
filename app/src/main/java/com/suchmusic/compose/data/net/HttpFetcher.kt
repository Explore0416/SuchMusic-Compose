package com.suchmusic.compose.data.net

/** HTTP 层非 2xx 或业务码非 200 时抛出。 */
class HttpException(val code: Int, message: String) : Exception(message)

/**
 * 最小网络抽象：只暴露业务用到的 4 个动作，测试可整体替换成假实现。
 */
interface HttpFetcher {
    suspend fun get(url: String, headers: Map<String, String> = emptyMap()): String

    suspend fun postForm(
        url: String,
        form: Map<String, String>,
        headers: Map<String, String> = emptyMap(),
    ): String

    /** 读取 3xx 的 `Location`（不跟随跳转），用于网易云外链取直链。 */
    suspend fun resolveRedirect(url: String, headers: Map<String, String> = emptyMap()): String?

    /** 拉取图片等二进制；任何失败返回 null，不抛异常。 */
    suspend fun getBytes(url: String, headers: Map<String, String> = emptyMap()): ByteArray?
}
