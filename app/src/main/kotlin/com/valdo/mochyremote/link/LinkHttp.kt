package com.valdo.mochyremote.link

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLDecoder

// one answer from the computer: its status, its body as text and the headers that say why a call was turned away
class LinkReply(val code: Int, val body: String, private val headers: Map<String, String>) {
    fun header(name: String): String? = headers[name.lowercase()]
    val ok get() = code in 200..299
}

// plain http on the wi-fi, like the official app's link; each call is signed with the key from pairing when there is one
object LinkHttp {
    private const val ConnectTimeoutMs = 3_000
    private const val ReadTimeoutMs = 8_000

    fun baseUrl(host: String, port: Int) = "http://${if (host.contains(':')) "[$host]" else host}:$port"

    @Throws(IOException::class)
    fun call(url: String, auth: LinkCredentials?, json: String? = null, readTimeoutMs: Int = ReadTimeoutMs): LinkReply {
        val body = json?.toByteArray(Charsets.UTF_8)
        val method = if (body == null) "GET" else "POST"
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.connectTimeout = ConnectTimeoutMs
            connection.readTimeout = readTimeoutMs
            connection.useCaches = false
            connection.instanceFollowRedirects = false
            if (auth != null) {
                val uri = URI(url)
                val path = URLDecoder.decode(uri.rawPath.orEmpty(), "UTF-8")
                connection.setRequestProperty(LinkAuth.Header, LinkAuth.header(auth, method, path, LinkAuth.parseQuery(uri.rawQuery), body))
            }
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                connection.setFixedLengthStreamingMode(body.size)
                connection.outputStream.use { it.write(body) }
            }
            val code = connection.responseCode
            val stream = if (code >= 400) connection.errorStream else connection.inputStream
            val text = stream?.use { it.readBytes().toString(Charsets.UTF_8) }.orEmpty()
            val headers = connection.headerFields.orEmpty()
                .filterKeys { it != null }
                .mapKeys { it.key.lowercase() }
                .mapValues { it.value.firstOrNull().orEmpty() }
            return LinkReply(code, text, headers)
        } finally {
            connection.disconnect()
        }
    }
}
