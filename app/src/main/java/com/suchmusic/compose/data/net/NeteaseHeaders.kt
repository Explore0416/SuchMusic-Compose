package com.suchmusic.compose.data.net

/**
 * 网易云接口公共请求头。
 *
 * `Cookie: os=pc; NMTID=1` 是实测关键：不带会大面积返回 `code = -462` 风控。
 */
object NeteaseHeaders {
    const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"

    val default: Map<String, String> = mapOf(
        "Referer" to "https://music.163.com/",
        "User-Agent" to USER_AGENT,
        "Accept" to "*/*",
        "Cookie" to "os=pc; NMTID=1",
    )
}
