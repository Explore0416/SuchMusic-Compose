package com.suchmusic.compose.data

import com.suchmusic.compose.data.api.HttpFetcher

/**
 * 测试用 [HttpFetcher]：记录请求，按 lambda 返回固定 JSON。
 */
class FakeHttpFetcher : HttpFetcher {

    data class Request(
        val url: String,
        val headers: Map<String, String>,
        val form: Map<String, String>? = null,
    )

    val requests = mutableListOf<Request>()

    var onGet: (String) -> String = { url -> throw IllegalStateException("no GET handler for $url") }

    var onPost: (String, Map<String, String>) -> String = { url, _ ->
        throw IllegalStateException("no POST handler for $url")
    }

    var onRedirect: (String) -> String? = { null }

    override suspend fun get(url: String, headers: Map<String, String>): String {
        requests += Request(url, headers)
        return onGet(url)
    }

    override suspend fun postForm(
        url: String,
        form: Map<String, String>,
        headers: Map<String, String>,
    ): String {
        requests += Request(url, headers, form)
        return onPost(url, form)
    }

    override suspend fun resolveRedirect(url: String, headers: Map<String, String>): String? {
        requests += Request(url, headers)
        return onRedirect(url)
    }
}
