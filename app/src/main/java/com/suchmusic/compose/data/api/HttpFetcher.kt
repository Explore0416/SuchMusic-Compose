package com.suchmusic.compose.data.api

/**
 * 网络取数的抽象（便于单测注入 fake）。
 */
interface HttpFetcher {
    suspend fun get(url: String, headers: Map<String, String> = emptyMap()): String

    suspend fun postForm(
        url: String,
        form: Map<String, String>,
        headers: Map<String, String> = emptyMap(),
    ): String

    /** 不跟随重定向，直接取 302 的 Location；没有重定向时返回 null。 */
    suspend fun resolveRedirect(url: String, headers: Map<String, String> = emptyMap()): String?
}

/** 非 2xx 响应 / 业务错误码。 */
class HttpException(val code: Int, message: String) : Exception(message)
