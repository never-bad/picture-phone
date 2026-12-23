package com.family.videotel.wechat

import android.content.Context
import com.family.videotel.util.AppLog
import org.json.JSONObject
import java.io.File

/**
 * 每联系人拨打档案（快速通道工作流）：
 * - 全流程（搜索）拨打成功 → 标记该联系人 fast（聊天已留在最近列表，下次免搜索直达）；
 * - 快速通道尝试失败 → 撤销 fast，自动回退全流程（自愈，免人工校准）；
 * - 按联系人显示名（备注/昵称）索引：换账号、改备注自动失效，安全回退全流程。
 *
 * 档案只存「能不能走快速通道」，不存坐标——坐标类缓存受微信版本/横竖屏影响大，
 * 节点文本匹配（最近列表联系人条目）本身已足够稳。
 */
class DialProfileStore(context: Context) {

    private val file = File(context.filesDir, "dial_profiles.json")
    private val lock = Any()
    private var cache: JSONObject? = null

    /** 该联系人是否可走「最近列表直达」快速通道 */
    fun useFastPath(name: String): Boolean =
        synchronized(lock) { load().optJSONObject(name)?.optBoolean("fast", false) == true }

    /** 一次拨打成功（无论走哪条通道）→ 标记可走快速通道 */
    fun markSuccess(name: String, fastUsed: Boolean) {
        synchronized(lock) {
            val map = load()
            val p = map.optJSONObject(name) ?: JSONObject()
            p.put("fast", true)
            p.put("successCount", p.optInt("successCount", 0) + 1)
            p.put("lastFast", fastUsed)
            p.put("updatedAt", System.currentTimeMillis())
            map.put(name, p)
            persist(map)
        }
        AppLog.d("拨打档案更新：$name → fast")
    }

    /** 快速通道尝试失败 → 撤销，下次回退全流程 */
    fun markFastFailed(name: String) {
        synchronized(lock) {
            val map = load()
            val p = map.optJSONObject(name) ?: JSONObject()
            p.put("fast", false)
            p.put("updatedAt", System.currentTimeMillis())
            map.put(name, p)
            persist(map)
        }
        AppLog.d("拨打档案回退：$name → 全流程")
    }

    private fun load(): JSONObject {
        cache?.let { return it }
        val obj = runCatching {
            if (file.isFile) JSONObject(file.readText()) else JSONObject()
        }.getOrElse { JSONObject() }
        cache = obj
        return obj
    }

    private fun persist(map: JSONObject) {
        cache = map
        runCatching { file.writeText(map.toString()) }
            .onFailure { AppLog.e("拨打档案保存失败：${it.message}") }
    }
}
