package com.family.videotel.util

/**
 * 免打扰时段判断（规则 §6：只用平板本地时间与配置窗口比较，可跨天）。
 * 纯逻辑，JUnit 覆盖。
 */
object Dnd {

    /** hh:mm → 当天分钟数；解析失败返回 null（配置缺省值合法，不抛异常） */
    fun parseMinutes(hhmm: String): Int? {
        val m = Regex("(\\d{1,2}):(\\d{2})").matchEntire(hhmm.trim()) ?: return null
        val h = m.groupValues[1].toInt()
        val mm = m.groupValues[2].toInt()
        if (h !in 0..23 || mm !in 0..59) return null
        return h * 60 + mm
    }

    /**
     * now 是否处于 [start, end) 窗口内；可跨天（如 21:00–07:00）。
     * start==end 视为全天覆盖；解析失败视为不在窗口（免打扰关闭）。
     */
    fun inWindow(start: String, end: String, nowMinutes: Int): Boolean {
        val s = parseMinutes(start) ?: return false
        val e = parseMinutes(end) ?: return false
        if (s == e) return true
        return if (s < e) nowMinutes in s until e else nowMinutes >= s || nowMinutes < e
    }
}
