package com.kutv.data

import org.json.JSONObject

/** 采集站站点 (KuTV 唯一内容源类型). */
class Site(
    val key: String,
    val name: String,
    val type: Int,
    val api: String,
    val ext: String,
    val jar: String = "",
) {
    val isRealSource: Boolean
        get() = type == ApiSourceStore.TYPE_CMS && api.startsWith("http")

    val displayName: String
        get() = if (name.isEmpty()) key else name

    fun toJson(): JSONObject = JSONObject().apply {
        put("key", key)
        put("name", displayName)
        put("type", type)
        put("api", api)
        put("ext", ext)
    }
}
