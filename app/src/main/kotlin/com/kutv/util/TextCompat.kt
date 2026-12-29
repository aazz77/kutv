package com.kutv.util

import java.util.Locale

/** 弹幕匹配用的文本兼容工具 (替代旧爬虫模块的 Trans.t2s). */
object TextCompat {

    /** 大陆设备保持原样; 仅保留接口以兼容内置弹幕库的匹配流程. */
    fun t2s(text: String): String = text

    fun urlEncode(value: String): String =
        java.net.URLEncoder.encode(value, "UTF-8")

    fun urlDecode(value: String): String =
        java.net.URLDecoder.decode(value, "UTF-8")

    fun normalizeTitle(text: String): String {
        val sb = StringBuilder()
        for (c in text.lowercase(Locale.ROOT)) {
            if (!c.isWhitespace() && !isPunctOrSymbol(c)) sb.append(c)
        }
        return sb.toString()
    }

    private fun isPunctOrSymbol(c: Char): Boolean {
        if (c.code < 128) return c in '!'..'/' || c in ':'..'@' || c in '['..'`' || c in '{'..'~'
        val cp = c.code
        return cp in 0x00A1..0x00BF || cp in 0x2000..0x206F || cp in 0x3000..0x303F ||
            cp in 0xFE10..0xFE1F || cp in 0xFE30..0xFE4F || cp in 0xFF01..0xFF0F ||
            cp in 0xFF1A..0xFF20 || cp in 0xFF3B..0xFF40 || cp in 0xFF5B..0xFF65 ||
            cp in 0x2100..0x2BFF
    }
}
