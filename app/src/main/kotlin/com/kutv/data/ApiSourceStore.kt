package com.kutv.data

import com.kutv.data.Ctx.prefs
import com.kutv.proxy.LocalProxy
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * KuTV 唯一内容源配置: 采集站 JSON.
 *
 * 导入形如 https://f.166001.xyz/api_source.json 的 JSON 数组:
 *   [{"key":"...","name":"...","api":"https://.../api.php/provide/vod"}, ...]
 * 解析为 type=5 的 Site (key 加 "cms_" 前缀), 由 [com.kutv.cms.CmsClient] 处理
 * 搜索 / 详情 / 播放, 由 [com.kutv.proxy.LocalProxy] 处理 HLS 播放列表重写.
 *
 * 本地保存地址与已解析源列表快照, 重启后无需联网即可恢复; 仅受用户站源黑名单约束.
 */
object ApiSourceStore {

    const val TYPE_CMS = 5
    private const val KEY_PREFIX = "cms_"
    private const val PREF_URL = "apiSourceUrl"
    private const val PREF_SITES = "apiSourceSites"

    private val _url = MutableStateFlow("")
    val url: StateFlow<String> = _url.asStateFlow()

    private val _sites = MutableStateFlow<List<Site>>(emptyList())
    val sites: StateFlow<List<Site>> = _sites.asStateFlow()

    /** 启动时恢复地址与已解析源列表快照, 并拉起本机代理. */
    fun load() {
        _url.value = prefs.getString(PREF_URL, "") ?: ""
        _sites.value = parseSites(prefs.getString(PREF_SITES, "") ?: "")
        // 清理旧版本残留的采集站开关偏好 (现在采集站固定启用).
        if (prefs.contains("apiSourceEnabled")) prefs.edit().remove("apiSourceEnabled").apply()
        LocalProxy.ensureStarted()
    }

    /** 拉取 / 解析并应用采集站 JSON (支持远程 URL 或直接粘贴的 JSON 文本). */
    suspend fun applyInput(input: String): Pair<Boolean, String> {
        val raw = input.trim()
        if (raw.isEmpty()) {
            clear()
            return Pair(false, "采集站配置已清除")
        }
        val isPasted = raw.startsWith("[") || raw.startsWith("{")
        val target = if (isPasted) raw else normalizeUrl(raw)
        val text = if (isPasted) raw else {
            var body = Http.getText(target)
            if (body.isNullOrEmpty()) body = LocalProxy.getText(target)
            body ?: return Pair(false, "拉取采集站配置失败\n(网络错误或地址无效)")
        }
        val parsed = parseSites(text.trimStart('\uFEFF').trim())
        if (parsed.isEmpty()) return Pair(false, "采集站配置解析失败\n(需要包含 key/name/api 的 JSON 数组)")

        _url.value = target
        _sites.value = parsed
        prefs.edit().putString(PREF_URL, target).putString(PREF_SITES, sitesToJson(parsed)).apply()
        if (!isPasted) UrlHistory.record(UrlHistory.KIND_API, target)
        return Pair(true, "成功, 已加载 ${parsed.size} 个采集站")
    }

    suspend fun clear() {
        _url.value = ""
        _sites.value = emptyList()
        prefs.edit().remove(PREF_URL).remove(PREF_SITES).apply()
    }

    /** 当前可用的采集站 (已套用用户站源黑名单). */
    fun activeSites(): List<Site> = SiteFilter.apply(_sites.value)

    fun normalizeUrl(raw: String): String {
        val t = raw.trim()
        if (t.isEmpty()) return ""
        if (t.startsWith("http://") || t.startsWith("https://")) return t
        return "http://$t"
    }

    private fun parseSites(text: String): List<Site> {
        val arr = try {
            val obj = JSONObject(text)
            obj.optJSONArray("sources") ?: obj.optJSONArray("sites") ?: return emptyList()
        } catch (_: Exception) {
            try {
                JSONArray(text)
            } catch (_: Exception) {
                return emptyList()
            }
        }
        val out = mutableListOf<Site>()
        val seenKey = HashSet<String>()
        val seenApi = HashSet<String>()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val api = (JsonUtil.optStringOrNull(item, "api")
                ?: JsonUtil.optStringOrNull(item, "url") ?: "").trim().trimEnd('/')
            if (!api.startsWith("http://") && !api.startsWith("https://")) continue
            if (!seenApi.add(api)) continue
            var key = (JsonUtil.optStringOrNull(item, "key") ?: "").trim()
            if (key.isEmpty()) key = "api_$i"
            val fullKey = KEY_PREFIX + key
            if (!seenKey.add(fullKey)) continue
            val name = (JsonUtil.optStringOrNull(item, "name") ?: "").trim().ifEmpty { key }
            val detail = (JsonUtil.optStringOrNull(item, "detail") ?: "").trim()
            val ext = if (detail.startsWith("http")) JSONObject().put("detail", detail).toString() else ""
            out.add(Site(key = fullKey, name = name, type = TYPE_CMS, api = api, ext = ext, jar = ""))
        }
        return out
    }

    private fun sitesToJson(list: List<Site>): String {
        val arr = JSONArray()
        for (s in list) arr.put(s.toJson())
        return arr.toString()
    }
}
