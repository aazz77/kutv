package com.kutv.proxy

import com.kutv.util.KutvHttp
import com.kutv.util.TextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.Charset
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * KuTV 内置轻量本机 HTTP 代理 (端口 51978).
 *
 * 只做采集站播放必需的一件事: 把 HLS 播放列表中的分片 / 子列表 / EXT-X-KEY 地址重写回本机,
 * 并在请求上游时透传源站 UA / Referer / Origin / Cookie / Range. 其余历史代理能力
 * (JS/Jar spider、SuperParse、文件服务) 均已随 crawler 模块移除.
 *
 * 入口: http://127.0.0.1:51978/proxy?go=live&type=m3u8|media|key&url=<encoded>&referer=...&ua=...
 */
object LocalProxy {

    const val PORT = 51978
    private const val BUFFER_SIZE = 32 * 1024

    private val uriAttr = Regex("URI=\"([^\"]+)\"")
    private val running = AtomicBoolean(false)
    private var server: ServerSocket? = null
    private val pool = Executors.newCachedThreadPool { r ->
        Thread(r, "kutv-proxy").apply { isDaemon = true }
    }

    /** 本机代理基址, 例如 http://127.0.0.1:51978/. */
    fun baseUrl(): String = "http://127.0.0.1:$PORT/"

    /** 幂等启动; 进程内复用同一个监听端口. */
    @Synchronized
    fun start() {
        if (running.get()) return
        try {
            val socket = ServerSocket(PORT, 64, InetAddress.getByName("127.0.0.1"))
            server = socket
            running.set(true)
            pool.execute {
                while (running.get()) {
                    try {
                        val client = socket.accept()
                        pool.execute { handle(client) }
                    } catch (_: Exception) {
                        if (!running.get()) break
                    }
                }
            }
        } catch (_: Exception) {
            running.set(false)
        }
    }

    fun stop() {
        running.set(false)
        try {
            server?.close()
        } catch (_: Exception) {
        }
        server = null
    }

    fun ensureStarted() {
        val alive = server?.let { !it.isClosed && it.isBound } == true
        if (alive) return
        synchronized(this) {
            val s = server
            if (s == null || s.isClosed || !s.isBound) start()
        }
    }

    /** 供播放链路生成经由本机代理的 m3u8 / media 地址. */
    fun proxyUrl(url: String, type: String, referer: String = "", ua: String = ""): String {
        ensureStarted()
        val sb = StringBuilder(baseUrl())
            .append("proxy?go=live&type=").append(type)
            .append("&url=").append(TextCompat.urlEncode(url))
        if (referer.isNotEmpty()) sb.append("&referer=").append(TextCompat.urlEncode(referer))
        if (ua.isNotEmpty()) sb.append("&ua=").append(TextCompat.urlEncode(ua))
        return sb.toString()
    }

    suspend fun getText(url: String, headers: Map<String, String> = emptyMap()): String? =
        withContext(Dispatchers.IO) {
            try {
                val req = buildRequest(url, headers)
                KutvHttp.cms.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@withContext null
                    val body = res.body ?: return@withContext null
                    val charset = body.contentType()?.charset()?.name() ?: "UTF-8"
                    String(body.bytes(), Charset.forName(charset))
                }
            } catch (_: Exception) {
                null
            }
        }

    private fun handle(client: Socket) {
        client.use { socket ->
            try {
                socket.soTimeout = 30_000
                val input = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.ISO_8859_1))
                val requestLine = input.readLine() ?: return
                val parts = requestLine.split(' ')
                if (parts.size < 2 || !parts[0].equals("GET", ignoreCase = true)) {
                    sendError(socket.getOutputStream(), 405, "Method Not Allowed")
                    return
                }
                // 读完请求头 (代理参数全在 query 中, 头部仅用于提取 Host 供投屏兜底)
                var host = ""
                var line: String?
                while (true) {
                    line = input.readLine() ?: break
                    if (line.isEmpty()) break
                    if (line.startsWith("Host:", ignoreCase = true)) host = line.substringAfter(':').trim()
                }
                val uri = URI(parts[1])
                if (uri.path != "/proxy") {
                    sendError(socket.getOutputStream(), 404, "Not Found")
                    return
                }
                val params = parseQuery(uri.rawQuery)
                val out = socket.getOutputStream()
                val result = serve(params, host)
                try {
                    if (result == null) {
                        sendError(out, 502, "Bad Gateway")
                    } else {
                        writeResponse(out, result)
                    }
                } finally {
                    result?.response?.close()
                }
            } catch (_: Exception) {
                try {
                    sendError(client.getOutputStream(), 500, "Internal Error")
                } catch (_: Exception) {
                }
            }
        }
    }

    private class ProxyResult(
        val code: Int,
        val contentType: String,
        val body: ByteArray? = null,
        val stream: java.io.InputStream? = null,
        val headers: Map<String, String> = emptyMap(),
        val response: okhttp3.Response? = null,
    )

    private fun serve(params: Map<String, String>, host: String): ProxyResult? {
        val raw = params["url"] ?: return null
        val url = try {
            URLDecoder.decode(raw, "UTF-8")
        } catch (_: Exception) {
            raw
        }
        if (!url.startsWith("http://") && !url.startsWith("https://")) return null
        val type = (params["type"] ?: "media").lowercase(Locale.ROOT)
        val request = buildRequest(url, params)
        val response = KutvHttp.player.newCall(request).execute()
        try {
            if (!response.isSuccessful) return null
            val upstream = response.body ?: return null
            if (type == "m3u8") {
                val finalUrl = response.request.url.toString()
                val text = upstream.string()
                val rewritten = rewriteM3u8(text, finalUrl, params, host)
                return ProxyResult(
                    code = 200,
                    contentType = "application/vnd.apple.mpegurl",
                    body = rewritten.toByteArray(Charsets.UTF_8),
                    headers = mapOf("Cache-Control" to "no-store"),
                    response = response,
                )
            }
            val respHeaders = HashMap<String, String>()
            for (name in listOf("Content-Range", "Accept-Ranges", "Content-Length", "Cache-Control")) {
                response.header(name)?.let { respHeaders[name] = it }
            }
            val mime = response.header("Content-Type").takeUnless { it.isNullOrEmpty() }
                ?: mimeOf(type, url)
            return ProxyResult(
                code = response.code,
                contentType = mime,
                stream = upstream.byteStream(),
                headers = respHeaders,
                response = response,
            )
        } catch (_: Exception) {
            response.close()
            return null
        }
    }

    private fun buildRequest(url: String, params: Map<String, String>): Request {
        val builder = Request.Builder().url(url)
        for ((key, name) in listOf(
            "ua" to "User-Agent", "user-agent" to "User-Agent",
            "referer" to "Referer", "origin" to "Origin",
            "cookie" to "Cookie", "range" to "Range", "accept" to "Accept",
        )) {
            val value = params[key] ?: params[name] ?: continue
            if (value.isNotEmpty()) builder.header(name, value)
        }
        return builder.build()
    }

    private fun rewriteM3u8(content: String, m3u8Url: String, params: Map<String, String>, host: String): String {
        if (content.isEmpty()) return ""
        var text = content
        if (text.startsWith('\uFEFF')) text = text.substring(1)
        val lines = text.replace("\r\n", "\n").replace('\r', '\n').split("\n")
        val sb = StringBuilder()
        var nextIsVariant = false
        for (line in lines) {
            val item = line.trim()
            if (item.isEmpty()) {
                sb.append(line).append('\n')
            } else if (item.startsWith("#")) {
                sb.append(rewriteUriAttributes(m3u8Url, item, params, host)).append('\n')
                nextIsVariant = item.startsWith("#EXT-X-STREAM-INF")
            } else {
                val type = if (nextIsVariant || isM3u8(item)) "m3u8" else "media"
                sb.append(joinProxyUrl(m3u8Url, item, type, params, host)).append('\n')
                nextIsVariant = false
            }
        }
        return sb.toString()
    }

    private fun rewriteUriAttributes(base: String, line: String, params: Map<String, String>, host: String): String =
        uriAttr.replace(line) { m ->
            val uri = m.groupValues[1]
            val upper = line.uppercase(Locale.ROOT)
            val type = when {
                upper.startsWith("#EXT-X-KEY") || upper.startsWith("#EXT-X-SESSION-KEY") -> "key"
                isM3u8(uri) || upper.startsWith("#EXT-X-I-FRAME-STREAM-INF") -> "m3u8"
                else -> "media"
            }
            "URI=\"" + joinProxyUrl(base, uri, type, params, host) + "\""
        }

    private fun isM3u8(url: String?): Boolean {
        if (url == null) return false
        var lower = url.lowercase(Locale.ROOT)
        val q = lower.indexOf('?')
        if (q >= 0) lower = lower.substring(0, q)
        return lower.endsWith(".m3u8") || lower.endsWith(".m3u")
    }

    /** 重写分片地址时, 投屏场景需要使用局域网 Host, 否则电视会拿 127.0.0.1 请求自己. */
    private fun proxyBase(params: Map<String, String>, host: String): String {
        val h = params["host"]?.trim().takeUnless { it.isNullOrEmpty() }
            ?: host.takeUnless { it.isEmpty() || it.startsWith("127.0.0.1") || it.startsWith("localhost") }
        return if (h != null && !h.contains('/') && !h.any { it.isWhitespace() }) "http://$h/" else baseUrl()
    }

    private fun joinProxyUrl(
        base: String,
        url: String,
        type: String,
        params: Map<String, String>,
        host: String,
    ): String? {
        val u = url.trim()
        if (u.startsWith("data:") || u.startsWith("blob:")) return u
        return try {
            val baseUri = URI(base)
            val resolved = when {
                u.startsWith("http://") || u.startsWith("https://") -> URI(u).toString()
                u.startsWith("://") -> URI(baseUri.scheme + u).toString()
                u.startsWith("//") -> URI(baseUri.scheme + ":" + u).toString()
                else -> baseUri.resolve(u).toString()
            }
            val sb = StringBuilder(proxyBase(params, host))
                .append("proxy?go=live&type=").append(type)
            for ((from, to) in listOf("ua" to "ua", "referer" to "referer", "origin" to "origin", "cookie" to "cookie")) {
                val value = params[from] ?: params[to] ?: continue
                if (value.isNotEmpty()) sb.append('&').append(to).append('=').append(TextCompat.urlEncode(value))
            }
            sb.append("&url=").append(TextCompat.urlEncode(resolved)).toString()
        } catch (_: Exception) {
            null
        }
    }

    private fun mimeOf(type: String, url: String): String {
        if (type == "key") return "application/octet-stream"
        var lower = url.lowercase(Locale.ROOT)
        val q = lower.indexOf('?')
        if (q >= 0) lower = lower.substring(0, q)
        return when {
            lower.endsWith(".m4s") || lower.endsWith(".mp4") || lower.endsWith(".m4v") -> "video/mp4"
            lower.endsWith(".aac") -> "audio/aac"
            lower.endsWith(".vtt") -> "text/vtt"
            else -> "video/mp2t"
        }
    }

    private fun parseQuery(raw: String?): Map<String, String> {
        if (raw.isNullOrEmpty()) return emptyMap()
        val out = HashMap<String, String>()
        for (part in raw.split('&')) {
            val eq = part.indexOf('=')
            if (eq <= 0) continue
            val k = runCatching { URLDecoder.decode(part.substring(0, eq), "UTF-8") }.getOrNull() ?: continue
            val v = runCatching { URLDecoder.decode(part.substring(eq + 1), "UTF-8") }.getOrNull() ?: continue
            out[k] = v
        }
        return out
    }

    private fun writeResponse(out: OutputStream, result: ProxyResult) {
        val body = result.body
        val length = body?.size?.toLong() ?: result.headers["Content-Length"]?.toLongOrNull()
        out.write("HTTP/1.1 ${result.code} OK\r\n".toByteArray(Charsets.ISO_8859_1))
        out.write("Content-Type: ${result.contentType}\r\n".toByteArray(Charsets.ISO_8859_1))
        if (length != null) out.write("Content-Length: $length\r\n".toByteArray(Charsets.ISO_8859_1))
        for ((k, v) in result.headers) {
            if (k.equals("Content-Length", ignoreCase = true)) continue
            out.write("$k: $v\r\n".toByteArray(Charsets.ISO_8859_1))
        }
        out.write("Connection: close\r\n\r\n".toByteArray(Charsets.ISO_8859_1))
        if (body != null) {
            out.write(body)
        } else {
            result.stream?.use { input ->
                val buf = ByteArray(BUFFER_SIZE)
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    out.write(buf, 0, n)
                }
            }
        }
        out.flush()
    }

    private fun sendError(out: OutputStream, code: Int, reason: String) {
        val text = "$code $reason"
        out.write("HTTP/1.1 $text\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray(Charsets.ISO_8859_1))
        out.flush()
    }
}
