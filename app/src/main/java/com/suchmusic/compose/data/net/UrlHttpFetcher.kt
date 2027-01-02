package com.suchmusic.compose.data.net

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 基于 `HttpURLConnection` 的 [HttpFetcher]：零第三方依赖。
 *
 * 连接 6s / 读取 12s；GET 幂等失败重试一次；二进制下载失败静默返回 null。
 */
class UrlHttpFetcher : HttpFetcher {

    override suspend fun get(url: String, headers: Map<String, String>): String = withContext(Dispatchers.IO) {
        retryOnce { requestText(url, "GET", null, headers) }
    }

    override suspend fun postForm(
        url: String,
        form: Map<String, String>,
        headers: Map<String, String>,
    ): String = postFormWithCookies(url, form, headers).body

    override suspend fun postFormWithCookies(
        url: String,
        form: Map<String, String>,
        headers: Map<String, String>,
    ): HttpResponse = withContext(Dispatchers.IO) {
        val body = form.entries.joinToString("&") { (k, v) -> "${encode(k)}=${encode(v)}" }.toByteArray()
        requestWithCookies(url, "POST", body, headers)
    }

    override suspend fun resolveRedirect(url: String, headers: Map<String, String>): String? =
        withContext(Dispatchers.IO) {
            var connection: HttpURLConnection? = null
            try {
                connection = open(url, headers, followRedirects = false).apply { requestMethod = "GET" }
                val code = connection.responseCode
                if (code in 300..399) connection.getHeaderField("Location") else null
            } catch (e: Exception) {
                null
            } finally {
                connection?.disconnect()
            }
        }

    override suspend fun getBytes(url: String, headers: Map<String, String>): ByteArray? =
        withContext(Dispatchers.IO) {
            var connection: HttpURLConnection? = null
            try {
                connection = open(url, headers, followRedirects = true).apply { requestMethod = "GET" }
                if (connection.responseCode !in 200..299) return@withContext null
                connection.inputStream.use { it.readAll() }
            } catch (e: Exception) {
                null
            } finally {
                connection?.disconnect()
            }
        }

    private fun open(
        url: String,
        headers: Map<String, String>,
        followRedirects: Boolean,
    ): HttpURLConnection = (URL(url).openConnection() as HttpURLConnection).apply {
        instanceFollowRedirects = followRedirects
        connectTimeout = CONNECT_TIMEOUT_MS
        readTimeout = READ_TIMEOUT_MS
        headers.forEach { (key, value) -> setRequestProperty(key, value) }
    }

    private fun requestText(
        url: String,
        method: String,
        body: ByteArray?,
        headers: Map<String, String>,
    ): String = requestWithCookies(url, method, body, headers).body

    private fun requestWithCookies(
        url: String,
        method: String,
        body: ByteArray?,
        headers: Map<String, String>,
    ): HttpResponse {
        var connection: HttpURLConnection? = null
        try {
            connection = open(url, headers, followRedirects = true).apply {
                requestMethod = method
                if (body != null) {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
                    outputStream.use { it.write(body) }
                }
            }
            val code = connection.responseCode
            val stream: InputStream? = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.use { it.readAll().toString(Charsets.UTF_8) }.orEmpty()
            if (code !in 200..299) throw HttpException(code, "请求失败（HTTP $code）")
            val setCookies = connection.headerFields
                .entries
                .filter { it.key.equals("Set-Cookie", ignoreCase = true) }
                .flatMap { it.value.orEmpty() }
            return HttpResponse(body = text, setCookies = setCookies)
        } finally {
            connection?.disconnect()
        }
    }

    private inline fun <T> retryOnce(block: () -> T): T = try {
        block()
    } catch (e: HttpException) {
        if (e.code in 400..499) throw e
        block()
    } catch (e: java.io.IOException) {
        block()
    }

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")

    private fun InputStream.readAll(): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        while (true) {
            val read = read(buffer)
            if (read <= 0) break
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    private companion object {
        const val CONNECT_TIMEOUT_MS = 6_000
        const val READ_TIMEOUT_MS = 12_000
    }
}
