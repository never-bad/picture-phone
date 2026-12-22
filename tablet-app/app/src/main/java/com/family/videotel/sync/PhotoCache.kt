package com.family.videotel.sync

import android.content.Context
import com.family.videotel.data.LocalStore
import com.family.videotel.data.PhotoDto
import com.family.videotel.data.PhotoDiff
import com.family.videotel.util.AppLog
import okhttp3.Request
import java.io.File

/**
 * 照片缓存（详设 §7.3）：files/photos/ 下按服务端 file_name 原名保存，
 * 按 etag 增量下载；配置中已移除的照片在同步成功后清理。
 */
class PhotoCache(context: Context, private val store: LocalStore) {

    val dir: File = File(context.filesDir, "photos").apply { mkdirs() }

    fun fileFor(fileName: String): File = File(dir, fileName)

    /** 增量下载：缺失/etag 变化的才拉；全部成功后返回 true（失败静默，下次轮询重试） */
    fun syncPhotos(photos: List<PhotoDto>, baseUrl: String): Boolean {
        val etags = store.cachedEtags.toMutableMap()
        var allOk = true
        // etag 变化 或 本地文件丢失（竞态/清理导致）都需要补拉，否则丢一张就永远缺
        val need = photos.filter { etags[it.fileName] != it.etag || !fileFor(it.fileName).exists() }
        for (p in need) {
            try {
                download(baseUrl, p.fileName)
                etags[p.fileName] = p.etag
            } catch (e: Exception) {
                allOk = false
                AppLog.e("照片下载失败 ${p.fileName}", e)
                break // 断网等场景直接放弃本轮，避免逐个超时
            }
        }
        // 清理孤儿文件（保留一个版本的策略简化为：同步成功即清，详设 §7.3）
        if (allOk) {
            val valid = photos.map { it.fileName }.toSet()
            PhotoDiff.orphans(photos, dir.list()?.toList() ?: emptyList())
                .filter { it !in valid }
                .forEach { fileFor(it).delete() }
        }
        store.cachedEtags = etags
        return allOk
    }

    private fun download(baseUrl: String, fileName: String) {
        val base = baseUrl.trimEnd('/')
        val req = Request.Builder().url("$base/media/$fileName").build()
        Net.mediaClient().newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
            val body = resp.body ?: throw IllegalStateException("空响应体")
            val tmp = File(dir, "$fileName.tmp")
            tmp.outputStream().use { out -> body.byteStream().copyTo(out) }
            val target = fileFor(fileName)
            if (target.exists()) target.delete()
            tmp.renameTo(target)
        }
    }
}
