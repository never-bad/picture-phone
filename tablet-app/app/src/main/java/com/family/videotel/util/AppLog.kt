package com.family.videotel.util

import android.util.Log
import com.family.videotel.BuildConfig

/**
 * 统一日志（规则 §9）：Logcat + 内存环形缓冲（最近 200 条），release 构建不输出 Logcat。
 * device_id 等敏感信息不写入（规则 §11），调用方负责。
 */
object AppLog {

    private const val TAG = "VideoTel"
    private const val MAX = 200
    private val buffer = ArrayDeque<String>()

    fun d(msg: String) = log("D", msg)
    fun i(msg: String) = log("I", msg)
    fun e(msg: String, tr: Throwable? = null) = log("E", msg + (tr?.let { ": ${it.message}" } ?: ""))

    private fun log(level: String, msg: String) {
        synchronized(buffer) {
            buffer.addLast("${ts()} $level $msg")
            while (buffer.size > MAX) buffer.removeFirst()
        }
        if (BuildConfig.DEBUG) {
            val priority = when (level) {
                "D" -> Log.DEBUG
                "I" -> Log.INFO
                "E" -> Log.ERROR
                else -> Log.INFO
            }
            Log.println(priority, TAG, msg)
        }
    }

    fun snapshot(): List<String> = synchronized(buffer) { buffer.toList() }

    private fun ts(): String =
        java.text.SimpleDateFormat("MM-dd HH:mm:ss", java.util.Locale.US)
            .format(java.util.Date())
}
