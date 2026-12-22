package com.yearzero.app.core.network

import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.Proxy
import java.net.URL

class HttpStatusException(val code: Int, message: String) : IOException(message)

/**
 * Minimal blocking HTTP client (call it from Dispatchers.IO). Public traffic must be HTTPS; plain
 * HTTP is only allowed to a private address, which is how a local Ollama server is reached.
 */
object Http {
    private const val MAX_BYTES = 5_000_000
    private const val USER_AGENT = "YearZero/0.1 (personal learning app)"

    fun get(url: String, headers: Map<String, String> = emptyMap(), readTimeoutMillis: Int = 25_000): String =
        request("GET", url, null, headers, readTimeoutMillis)

    fun postJson(url: String, body: String, headers: Map<String, String> = emptyMap(), readTimeoutMillis: Int = 180_000): String =
        request("POST", url, body, headers, readTimeoutMillis)

    /** Local AI must not silently become a public HTTPS endpoint or pass through a proxy. */
    fun postLocalJson(url: String, body: String, readTimeoutMillis: Int = 240_000): String =
        request("POST", url, body, emptyMap(), readTimeoutMillis, localOnly = true)

    private fun request(method: String, url: String, body: String?, headers: Map<String, String>, readTimeoutMillis: Int, localOnly: Boolean = false): String {
        val target = URL(url)
        if (localOnly) requireLocalAiAddress(target) else requireAllowed(target)
        val connection = (if (localOnly) target.openConnection(Proxy.NO_PROXY) else target.openConnection()) as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.connectTimeout = 8_000
            connection.readTimeout = readTimeoutMillis
            // Never forward API keys to wherever a redirect points.
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("User-Agent", USER_AGENT)
            connection.setRequestProperty("Accept", "application/json")
            headers.forEach(connection::setRequestProperty)
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val code = connection.responseCode
            if (code !in 200..299) throw HttpStatusException(code, "HTTP $code from ${target.host}")
            return connection.inputStream.use(::readLimited)
        } finally {
            connection.disconnect()
        }
    }

    fun requireLocalAiAddress(url: URL) {
        val host = url.host.removePrefix("[").removeSuffix("]")
        // Require a numeric address so a hostname cannot be resolved to a different destination later.
        val numeric = host.matches(Regex("[0-9.]+")) || (':' in host && host.matches(Regex("[0-9a-fA-F:.]+")))
        if (url.protocol !in setOf("http", "https") || !numeric || url.userInfo != null ||
            !InetAddress.getAllByName(host).all { isPrivate(it) && !it.isAnyLocalAddress }) {
            throw IOException("Ollama requires a private numeric IP address on your own network.")
        }
    }

    private fun requireAllowed(url: URL) {
        when (url.protocol) {
            "https" -> Unit
            "http" -> if (!InetAddress.getAllByName(url.host).all(::isPrivate)) {
                throw IOException("Plain HTTP is only allowed on your own network.")
            }
            else -> throw IOException("Unsupported address: ${url.protocol}")
        }
    }

    fun isPrivate(address: InetAddress): Boolean =
        address.isLoopbackAddress || address.isSiteLocalAddress || address.isLinkLocalAddress

    private fun readLimited(input: InputStream): String {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            out.write(buffer, 0, n)
            if (out.size() > MAX_BYTES) throw IOException("Response is too large.")
        }
        return out.toString("UTF-8")
    }
}
