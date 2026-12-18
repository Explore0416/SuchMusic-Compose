package com.suchmusic.compose.data.api

/**
 * 网易云接口公共请求头。
 *
 * 关键：`Cookie: os=pc; NMTID=1` 必须带 —— 本机实测不带会大面积返回
 * `{"code":-462,"message":"请完成验证操作"}`。
 */
object NeteaseHeaders {
    val default: Map<String, String> = mapOf(
        "Referer" to "https://music.163.com/",
        "User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36",
        "Accept" to "*/*",
        "Cookie" to "os=pc; NMTID=1",
    )
}
