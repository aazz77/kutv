package com.kutv.data

import com.kutv.proxy.LocalProxy
import org.json.JSONObject
import java.net.URLDecoder
import java.net.URLEncoder

/** 播放信息 (对照 Flutter 版 PlayInfo). */
class PlayInfo(
    val url: String,
    val headers: Map<String, String>,
    /** 爬虫 playerContent 自带的弹幕地址 (原版 info.optString("danmaku", "")). */
    val danmaku: String = "",
    /** 投屏判定用原始直链 (从本地代理还原); 空时回退到 [url]. */
    val castUrl: String = "",
    /** 原始直链对应的源站请求头 (供投屏判定是否需要自定义头). */
    val castHeaders: Map<String, String> = emptyMap(),
)

/**
 * 采集站播放地址解析: 调用 [CmsData.play] 并把 proxy:// 地址转为本机 [LocalProxy] 地址,
 * 同时还原投屏所需的原始直链与请求头.
 */
object PlayResolver {

    suspend fun resolve(site: Site, flag: String, id: String): PlayInfo? {
        return try {
            val json = CmsData.play(site.key, flag, id)
            var url = JsonUtil.optStringOrNull(json, "url") ?: ""
            val serverAddress = LocalProxy.baseUrl().trimEnd('/')
            LocalProxy.ensureStarted()

            // 兼容数组形式 ["清晰度","http://..."] 与 video:// 前缀
            val trimmed = url.trim()
            if (trimmed.startsWith("[") && trimmed.endsWith("]")) {
                url = firstUrlOfArray(trimmed, serverAddress)
            }
            if (url.startsWith("video://")) url = url.substring("video://".length)
            if (url.startsWith("//")) url = "http:$url"

            // proxy://go=live&type=... → http://127.0.0.1:51978/proxy?...
            if (url.startsWith("proxy://")) {
                url = "$serverAddress/proxy?${url.substring("proxy://".length)}"
            }

            if (!url.startsWith("http")) return null

            val headers = headerMap(json)
            if (!headers.keys.any { it.equals("User-Agent", ignoreCase = true) }) {
                headers["User-Agent"] = Http.DEFAULT_UA
            }
            // 投屏判定用原始直链: 本机始终走代理, 从代理参数还原源站地址与请求头,
            // 供 DlnaSender 判断能否把直链直接交给电视.
            val (castUrl, castHeaders) = unwrapProxy(url, headers)
            // 本机代理地址自带源站头参数, 不再把源站头重复发给 127.0.0.1 (避免覆盖 query 中的 Referer).
            val localHeaders = if (url.contains("/proxy?")) emptyMap() else headers
            PlayInfo(
                url = url,
                headers = localHeaders,
                danmaku = normalizeDanmaku(JsonUtil.optStringOrNull(json, "danmaku") ?: ""),
                castUrl = castUrl,
                castHeaders = castHeaders,
            )
        } catch (_: Exception) {
            null
        }
    }

    /**
     * 从本机代理地址还原原始直链与请求头, 供投屏直连使用.
     * 支持 go=live (m3u8 重写代理) 与 do=js (JS 源代理) 的 url/referer/ua/origin/cookie 查询参数;
     * 拆不出 http(s) 直链时原样返回, 由投屏侧兜底处理.
     */
    private fun unwrapProxy(url: String, headers: Map<String, String>): Pair<String, Map<String, String>> {
        val marker = "/proxy?"
        val q = url.indexOf(marker)
        if (q < 0) return url to headers
        val params = HashMap<String, String>()
        for (part in url.substring(q + marker.length).split('&')) {
            val eq = part.indexOf('=')
            if (eq <= 0) continue
            val k = runCatching { URLDecoder.decode(part.substring(0, eq), "UTF-8") }.getOrNull() ?: continue
            val v = runCatching { URLDecoder.decode(part.substring(eq + 1), "UTF-8") }.getOrNull() ?: continue
            params[k] = v
        }
        val raw = params["url"] ?: return url to headers
        if (!raw.startsWith("http://") && !raw.startsWith("https://")) return url to headers
        val merged = headers.toMutableMap()
        for ((key, name) in listOf("referer" to "Referer", "ua" to "User-Agent", "origin" to "Origin", "cookie" to "Cookie")) {
            val value = params[key]
            if (!value.isNullOrEmpty() && !merged.keys.any { it.equals(name, true) }) merged[name] = value
        }
        return raw to merged
    }

    /** 数组形式的 url: 逐项替换 proxy:// / video:// 后取第一个含 http 的地址. */
    private fun firstUrlOfArray(text: String, serverAddress: String): String {
        return try {
            val arr = org.json.JSONArray(text)
            for (i in 0 until arr.length()) {
                var item = arr.optString(i, "")
                if (item.startsWith("proxy://") && serverAddress.isNotEmpty()) {
                    item = "$serverAddress/proxy?${item.substring("proxy://".length)}"
                } else if (item.startsWith("video://")) {
                    item = item.substring("video://".length)
                }
                if (item.contains("http")) return item
            }
            ""
        } catch (_: Exception) {
            text
        }
    }

    /** 同时支持 "header" 与 "headers" 两种字段 (NovaTV getHeaders). */
    private fun headerMap(json: JSONObject): MutableMap<String, String> {
        val out = headerMapOf(json.opt("header"))
        out.putAll(headerMapOf(json.opt("headers")))
        return out
    }

    private fun headerMapOf(raw: Any?): MutableMap<String, String> {
        val out = mutableMapOf<String, String>()
        var header: Any? = raw
        if (header is String && header.isNotEmpty()) {
            val decoded = decodeJson(header)
            if (decoded != null) {
                header = decoded
            } else {
                // "k1=v1;k2=v2" blob
                for (pair in header.split(';')) {
                    val eq = pair.indexOf('=')
                    if (eq > 0) out[pair.substring(0, eq).trim()] = pair.substring(eq + 1).trim()
                }
                return out
            }
        }
        if (header is JSONObject) {
            for (k in header.keys()) {
                val v = header.opt(k)
                if (v is JSONObject && v.length() > 0) {
                    for (k2 in v.keys()) {
                        out[k2] = (v.opt(k2)?.toString() ?: "")
                    }
                } else {
                    out[k] = (v?.toString() ?: "")
                }
            }
        }
        return out
    }

    /**
     * playerContent 的 danmaku 字段可能是: 地址 / 内联 XML 字符串 (原版只支持这种),
     * 也可能是 [{"name":..,"url":..}] 数组或 {"url":..} 对象 (部分站源/新版规范).
     * 上游用 optString 取值, 数组/对象会变成一段 JSON 文本, 原样当弹幕源只会解析出 0 条;
     * 这里统一取出首个可用地址.
     */
    private fun normalizeDanmaku(raw: String): String {
        val t = raw.trim()
        if (t.isEmpty()) return ""
        return try {
            when {
                t.startsWith("[") -> {
                    val arr = org.json.JSONArray(t)
                    for (i in 0 until arr.length()) {
                        val u = when (val item = arr.opt(i)) {
                            is String -> item
                            is JSONObject -> item.optString("url").ifEmpty { item.optString("danmaku") }
                            else -> ""
                        }
                        if (u.isNotBlank()) return u.trim()
                    }
                    ""
                }
                t.startsWith("{") -> {
                    val o = JSONObject(t)
                    o.optString("url").ifEmpty { o.optString("danmaku") }.trim()
                }
                else -> t
            }
        } catch (_: Exception) {
            t
        }
    }

    private fun decodeJson(text: String): JSONObject? {
        val t = text.trim()
        val start = t.indexOf('{')
        val end = t.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        return try {
            JSONObject(t.substring(start, end + 1))
        } catch (_: Exception) {
            null
        }
    }
}
