package com.suchmusic.compose.data.api

import android.util.Log
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * [HttpFetcher] 的 `HttpURLConnection` 实现。
 *
 * 连接 8s / 读取 12s 超时；GET 失败重试 1 次（ARCH §6.2）。
 */
class UrlConnectionFetcher : HttpFetcher {

    override suspend fun get(url: String, headers: Map<String, String>): String =
        withContext(Dispatchers.IO) {
            retryOnce { requestText(url, method = "GET", body = null, headers = headers) }
        }

    override suspend fun postForm(
        url: String,
        form: Map<String, String>,
        headers: Map<String, String>,
    ): String = withContext(Dispatchers.IO) {
        val body = encodeForm(form).toByteArray(Charsets.UTF_8)
        requestText(url, method = "POST", body = body, headers = headers)
    }

    override suspend fun resolveRedirect(url: String, headers: Map<String, String>): String? =
        withContext(Dispatchers.IO) {
            var connection: HttpURLConnection? = null
            try {
                connection = (URL(url).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    instanceFollowRedirects = false
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = READ_TIMEOUT_MS
                    headers.forEach { (key, value) -> setRequestProperty(key, value) }
                }
                val code = connection.responseCode
                if (code in 300..399) connection.getHeaderField("Location") else null
            } catch (e: Exception) {
                Log.w(TAG, "resolveRedirect failed: $url", e)
                null
            } finally {
                connection?.disconnect()
            }
        }

    /** 取二进制（封面图）。失败返回 null，不抛异常。 */
    suspend fun getBytes(url: String): ByteArray? = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = true
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("User-Agent", NeteaseHeaders.default.getValue("User-Agent"))
            }
            if (connection.responseCode !in 200..299) return@withContext null
            connection.inputStream.use { it.readBytesCompat() }
        } catch (e: Exception) {
            Log.w(TAG, "getBytes failed: $url", e)
            null
        } finally {
            connection?.disconnect()
        }
    }

    private fun requestText(
        url: String,
        method: String,
        body: ByteArray?,
        headers: Map<String, String>,
    ): String {
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                instanceFollowRedirects = true
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                headers.forEach { (key, value) -> setRequestProperty(key, value) }
                if (body != null) {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
                    outputStream.use { it.write(body) }
                }
            }
            val code = connection.responseCode
            val stream: InputStream? = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.use { it.readBytesCompat().toString(Charsets.UTF_8) }.orEmpty()
            if (code !in 200..299) throw HttpException(code, "HTTP $code ${text.take(120)}")
            return text
        } finally {
            connection?.disconnect()
        }
    }

    private inline fun <T> retryOnce(block: () -> T): T {
        return try {
            block()
        } catch (e: HttpException) {
            // 业务/HTTP 错误重试一次（GET 幂等）
            Log.w(TAG, "request failed, retrying once", e)
            block()
        }
    }

    private fun encodeForm(form: Map<String, String>): String =
        form.entries.joinToString("&") { (key, value) ->
            "${URLEncoder.encode(key, "UTF-8")}=${URLEncoder.encode(value, "UTF-8")}"
        }

    private fun InputStream.readBytesCompat(): ByteArray {
        val buffer = ByteArrayOutputStream()
        val chunk = ByteArray(8 * 1024)
        while (true) {
            val read = read(chunk)
            if (read <= 0) break
            buffer.write(chunk, 0, read)
        }
        return buffer.toByteArray()
    }

    private companion object {
        const val TAG = "SuchMusic"
        const val CONNECT_TIMEOUT_MS = 8_000
        const val READ_TIMEOUT_MS = 12_000
    }
}
