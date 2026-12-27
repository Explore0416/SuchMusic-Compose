package com.suchmusic.compose.kugou

import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class KugouHttpResponse(
    val code: Int,
    val body: ByteArray,
    val location: String? = null,
    val finalUrl: String = "",
)

fun interface KugouTransport {
    suspend fun execute(
        method: String,
        url: String,
        headers: Map<String, String>,
        body: ByteArray?,
        contentType: String?,
    ): KugouHttpResponse
}

/** 默认基于 HttpURLConnection 的传输：支持原始二进制 body（设备注册）与任意请求头。 */
class UrlKugouTransport : KugouTransport {

    override suspend fun execute(
        method: String,
        url: String,
        headers: Map<String, String>,
        body: ByteArray?,
        contentType: String?,
    ): KugouHttpResponse = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 15_000
                instanceFollowRedirects = true
                requestMethod = method.uppercase()
                headers.forEach { (k, v) -> setRequestProperty(k, v) }
                if (body != null) {
                    doOutput = true
                    contentType?.let { setRequestProperty("Content-Type", it) }
                }
            }
            if (body != null) conn.outputStream.use { it.write(body) }
            val code = conn.responseCode
            val stream = if (code in 200..399) conn.inputStream else (conn.errorStream ?: conn.inputStream)
            val bytes = ByteArrayOutputStream().also { out ->
                runCatching { stream.use { it.copyTo(out) } }
            }.toByteArray()
            KugouHttpResponse(
                code = code,
                body = bytes,
                location = conn.getHeaderField("Location"),
                finalUrl = conn.url?.toString().orEmpty(),
            )
        } finally {
            conn?.disconnect()
        }
    }

    companion object {
        fun buildUrl(base: String, params: Map<String, Any?>): String {
            val nonNull = params.filterValues { it != null }
            if (nonNull.isEmpty()) return base
            val query = nonNull.entries.joinToString("&") { (k, v) ->
                "${enc(k)}=${enc(valueString(v))}"
            }
            return base + (if ("?" in base) "&" else "?") + query
        }

        private fun valueString(v: Any?): String = when (v) {
            is Boolean -> v.toString()
            else -> v?.toString().orEmpty()
        }

        private fun enc(raw: String): String = URLEncoder.encode(raw, "UTF-8")
    }
}
