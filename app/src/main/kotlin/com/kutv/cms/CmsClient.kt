package com.kutv.cms

import com.kutv.data.Site
import com.kutv.util.KutvHttp
import com.kutv.util.TextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.nio.charset.Charset
import java.util.Locale
import java.util.regex.Pattern

/**
 * 苹果 CMS V10 采集站客户端 (精简自原 CmsApiSpider, 不依赖 crawler/quickjs).
 *
 * 站点约定: api = 采集接口基址 (如 https://xxx/api.php/provide/vod),
 * ext 可选 {"detail":"https://xxx"} 指定详情页 HTML 降级根地址.
 *
 * - 搜索: ?ac=videolist&wd=<词>&pg=<页>, 读 pagecount 后补抓后续页 (最多 5 页, 10s 死线),
 *   归一化相关性过滤 + 精确命中优先排序;
 * - 详情: ?ac=videolist&ids=<vod_id>, 无直链时降级抓详情页 HTML 提取 m3u8, m3u8 线路优先;
 * - 播放: 生成 proxy://go=live&type=m3u8|media 地址, 由 [com.kutv.proxy.LocalProxy]
 *   重写 HLS 分片并透传源站 UA / Referer.
 */
object CmsClient {

    const val UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Safari/537.36"

    private const val SEARCH_TIMEOUT_MS = 8000L
    private const val DETAIL_TIMEOUT_MS = 10000L
    private const val SEARCH_DEADLINE_MS = 10000L
    private const val MAX_SEARCH_PAGES = 5
    private val M3U8_IN_HTML = Pattern.compile("\\$(https?://[^\"'\\s]+?\\.m3u8)")

    suspend fun search(site: Site, key: String, page: String = "1"): JSONObject =
        withContext(Dispatchers.IO) {
            val base = site.api.trim().trimEnd('/')
            val wd = key.trim()
            if (base.isEmpty() || wd.isEmpty() || wd.length > 100) {
                return@withContext JSONObject().put("list", JSONArray())
            }
            val startPage = page.toIntOrNull()?.coerceAtLeast(1) ?: 1
            val deadline = System.currentTimeMillis() + SEARCH_DEADLINE_MS
            val first = fetchJson("$base?ac=videolist&wd=${enc(wd)}&pg=$startPage", SEARCH_TIMEOUT_MS)
                ?: return@withContext JSONObject()
            val list = JSONArray()
            first.optJSONArray("list")?.let { appendAll(list, it) }
            val pagecount = first.optInt("pagecount", 1).coerceAtLeast(1)
            val lastPage = minOf(pagecount, MAX_SEARCH_PAGES, startPage + MAX_SEARCH_PAGES - 1)
            for (p in (startPage + 1)..lastPage) {
                if (System.currentTimeMillis() >= deadline || !isActive) break
                val more = fetchJson("$base?ac=videolist&wd=${enc(wd)}&pg=$p", SEARCH_TIMEOUT_MS)
                    ?: continue
                more.optJSONArray("list")?.let { appendAll(list, it) }
            }
            val normalizedQuery = TextCompat.normalizeTitle(wd)
            val exact = mutableListOf<JSONObject>()
            val rest = mutableListOf<JSONObject>()
            for (i in 0 until list.length()) {
                val vod = list.optJSONObject(i) ?: continue
                val name = vod.optString("vod_name", "")
                if (!isRelevant(name, normalizedQuery, wd)) continue
                if (TextCompat.normalizeTitle(name) == normalizedQuery) exact.add(vod) else rest.add(vod)
            }
            exact.sortBy { it.optString("vod_name", "") }
            rest.sortBy { it.optString("vod_name", "") }
            val sorted = JSONArray()
            exact.forEach { sorted.put(it) }
            rest.forEach { sorted.put(it) }
            JSONObject().put("list", sorted)
        }

    suspend fun detail(site: Site, id: String): JSONObject =
        withContext(Dispatchers.IO) {
            val base = site.api.trim().trimEnd('/')
            val vid = id.trim()
            if (base.isEmpty() || vid.isEmpty()) return@withContext JSONObject()
            val data = fetchJson("$base?ac=videolist&ids=${enc(vid)}", DETAIL_TIMEOUT_MS)
                ?: return@withContext JSONObject()
            val vod = data.optJSONArray("list")?.optJSONObject(0) ?: return@withContext JSONObject()
            val playUrl = vod.optString("vod_play_url", "")
            if (!hasHttpUrl(playUrl)) {
                val htmlRoot = detailRoot(site).ifEmpty { originOf(base) }
                if (htmlRoot.isNotEmpty()) {
                    val html = fetchText("$htmlRoot/index.php/vod/detail/id/$vid.html", DETAIL_TIMEOUT_MS)
                    val urls = extractM3u8(html.orEmpty())
                    if (urls.isNotEmpty()) {
                        vod.put("vod_play_from", "解析")
                        vod.put("vod_play_url", urls.joinToString("#") { "正片$it" })
                    }
                }
            }
            preferM3u8Group(vod)
            JSONObject().put("list", JSONArray().put(vod))
        }

    suspend fun play(site: Site, flag: String, id: String): JSONObject =
        withContext(Dispatchers.IO) {
            val base = site.api.trim().trimEnd('/')
            val origin = originOf(base)
            var url = id.trim()
            if (url.startsWith("video://")) url = url.removePrefix("video://")
            if (url.startsWith("//")) url = "https:$url"
            if (url.isNotEmpty() && !url.startsWith("http://") && !url.startsWith("https://")) {
                url = if (origin.isNotEmpty()) "$origin/${url.trimStart('/')}" else ""
            }
            if (!url.startsWith("http://") && !url.startsWith("https://")) {
                return@withContext JSONObject()
            }
            val referer = if (origin.isNotEmpty()) "$origin/" else ""
            val header = JSONObject().put("User-Agent", UA)
            if (referer.isNotEmpty()) header.put("Referer", referer)
            val path = url.substringBefore('?').lowercase(Locale.ROOT)
            val type = if (path.endsWith(".m3u8") || path.endsWith(".m3u")) "m3u8" else "media"
            val proxy = StringBuilder("proxy://go=live&type=").append(type)
                .append("&url=").append(enc(url))
            if (referer.isNotEmpty()) proxy.append("&referer=").append(enc(referer))
            proxy.append("&ua=").append(enc(UA))
            JSONObject()
                .put("header", header)
                .put("parse", 0)
                .put("url", proxy.toString())
        }

    fun originOf(api: String): String = try {
        val u = URI(api.trim().trimEnd('/'))
        if (!u.scheme.isNullOrEmpty() && !u.authority.isNullOrEmpty()) "${u.scheme}://${u.authority}" else ""
    } catch (_: Exception) {
        ""
    }

    private fun detailRoot(site: Site): String = try {
        val d = JSONObject(site.ext.ifEmpty { "{}" }).optString("detail", "")
        if (d.startsWith("http")) d.trim().trimEnd('/') else ""
    } catch (_: Exception) {
        ""
    }

    private suspend fun fetchJson(url: String, timeout: Long): JSONObject? {
        val text = fetchText(url, timeout) ?: return null
        return try {
            val t = text.trimStart('\uFEFF').trim()
            JSONObject(t.substring(t.indexOf('{'), t.lastIndexOf('}') + 1))
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun fetchText(url: String, timeout: Long): String? = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder().url(url)
                .header("User-Agent", UA)
                .header("Accept", "application/json, text/plain, */*")
                .build()
            val client = KutvHttp.player.newBuilder()
                .connectTimeout(timeout, java.util.concurrent.TimeUnit.MILLISECONDS)
                .readTimeout(timeout, java.util.concurrent.TimeUnit.MILLISECONDS)
                .callTimeout(timeout + 2000, java.util.concurrent.TimeUnit.MILLISECONDS)
                .build()
            client.newCall(request).execute().use { res ->
                if (!res.isSuccessful) return@withContext null
                val body = res.body ?: return@withContext null
                val ct = body.contentType()?.charset()?.name() ?: "UTF-8"
                String(body.bytes(), Charset.forName(ct))
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun appendAll(dst: JSONArray, src: JSONArray) {
        for (i in 0 until src.length()) dst.put(src.opt(i))
    }

    private fun hasHttpUrl(playUrl: String): Boolean {
        if (playUrl.isEmpty()) return false
        for (group in playUrl.split("$$$")) {
            for (ep in group.split('#')) {
                val u = ep.substringAfter('$', "")
                if (u.startsWith("http://") || u.startsWith("https://")) return true
            }
        }
        return false
    }

    /** 把第一个含 m3u8 直链的线路移到最前, 保留全部线路. */
    private fun preferM3u8Group(vod: JSONObject) {
        val flags = vod.optString("vod_play_from", "").split("$$$").toMutableList()
        val groups = vod.optString("vod_play_url", "").split("$$$").toMutableList()
        if (groups.size < 2) return
        val idx = groups.indexOfFirst { group ->
            group.split('#').any {
                val u = it.substringAfter('$', "")
                (u.startsWith("http://") || u.startsWith("https://")) &&
                    u.substringBefore('?').contains(".m3u8", true)
            }
        }
        if (idx > 0 && idx < groups.size) {
            val g = groups.removeAt(idx)
            groups.add(0, g)
            if (idx < flags.size) {
                val f = flags.removeAt(idx)
                flags.add(0, f)
            }
            vod.put("vod_play_from", flags.joinToString("$$$"))
            vod.put("vod_play_url", groups.joinToString("$$$"))
        }
    }

    private fun extractM3u8(html: String): List<String> {
        val m = M3U8_IN_HTML.matcher(html)
        val out = LinkedHashSet<String>()
        while (m.find()) {
            var u = m.group(1) ?: continue
            val p = u.indexOf('(')
            if (p > 0) u = u.substring(0, p)
            out.add(u)
        }
        return out.toList()
    }

    private fun isRelevant(name: String, normalizedQuery: String, rawQuery: String): Boolean {
        if (normalizedQuery.isEmpty()) return true
        val nName = TextCompat.normalizeTitle(name)
        if (nName.isEmpty()) return false
        if (includesKeyword(nName, normalizedQuery)) return true
        val tokens = rawQuery.split(' ').map { TextCompat.normalizeTitle(it) }.filter { it.isNotEmpty() }
        return tokens.size > 1 && tokens.all { includesKeyword(nName, it) }
    }

    private fun includesKeyword(title: String, keyword: String): Boolean {
        if (keyword.isEmpty() || keyword.length > title.length) return false
        val firstDigit = keyword.first().isAsciiDigit()
        val lastDigit = keyword.last().isAsciiDigit()
        var start = 0
        while (start <= title.length - keyword.length) {
            if (!title.regionMatches(start, keyword, 0, keyword.length)) {
                start++
                continue
            }
            val before = if (start > 0) title[start - 1] else ' '
            val after = if (start + keyword.length < title.length) title[start + keyword.length] else ' '
            if (firstDigit && before.isAsciiDigit()) {
                start++
                continue
            }
            if (lastDigit && after.isAsciiDigit()) {
                start++
                continue
            }
            return true
        }
        return false
    }

    private fun Char.isAsciiDigit(): Boolean = this in '0'..'9'
    private fun enc(s: String): String = TextCompat.urlEncode(s)
}
