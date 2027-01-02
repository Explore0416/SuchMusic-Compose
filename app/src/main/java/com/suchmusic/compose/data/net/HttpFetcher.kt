package com.suchmusic.compose.data.net

/** HTTP 层非 2xx 或业务码非 200 时抛出。 */
class HttpException(val code: Int, message: String) : Exception(message)

/** 带响应 Cookie 的 POST 返回值（用于匿名会话注册）。 */
data class HttpResponse(
    val body: String,
    val setCookies: List<String> = emptyList(),
)

/**
 * 最小网络抽象：只暴露业务用到的动作，测试可整体替换成假实现。
 */
interface HttpFetcher {
    suspend fun get(url: String, headers: Map<String, String> = emptyMap()): String

    suspend fun postForm(
        url: String,
        form: Map<String, String>,
        headers: Map<String, String> = emptyMap(),
    ): String

    /** 发送表单并同时返回响应 `Set-Cookie`（默认回退到 [postForm] 以兼容单测假实现）。 */
    suspend fun postFormWithCookies(
        url: String,
        form: Map<String, String>,
        headers: Map<String, String> = emptyMap(),
    ): HttpResponse = HttpResponse(postForm(url, form, headers), emptyList())

    /** 读取 3xx 的 `Location`（不跟随跳转），用于网易云外链取直链。 */
    suspend fun resolveRedirect(url: String, headers: Map<String, String> = emptyMap()): String?

    /** 拉取图片等二进制；任何失败返回 null，不抛异常。 */
    suspend fun getBytes(url: String, headers: Map<String, String> = emptyMap()): ByteArray?
}
