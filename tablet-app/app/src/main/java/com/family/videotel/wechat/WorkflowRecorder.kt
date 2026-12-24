package com.family.videotel.wechat

import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.family.videotel.data.LocalStore
import com.family.videotel.util.AppLog
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * 拨打工作流录制器（二期 A）：
 * - 抓特征不抓坐标（viewId/text/desc/类名），坐标只作人工核对参考；
 * - 产出统一 WorkflowStep v2（详设：doc/wiki/拨打工作流/数据模型与API.md），
 *   录制产出即执行输入（WorkflowEngine 直接消费同一结构）；
 * - 录制期**暂停守护拉回 + 临时解锁**（一期实测：守护每 3s 拉回，家属根本进不了微信）；
 *   10min 硬超时自动结束；进程崩溃时 recording 标志随进程消失，守护自然恢复，
 *   解锁残留由 KeepAliveService 守护循环按 recordingUnlocked 标记回滚（安全态优先）。
 */
object WorkflowRecorder {

    /** 多重匹配特征：命中 = 各字段 AND，缺省字段跳过 */
    @Serializable
    data class Match(
        val viewId: String? = null,
        val text: String? = null,
        val desc: String? = null,
        val cls: String? = null,
        val clickable: Boolean = false,
    )

    /** 参考中心点（人工核对 / L3 距离排序用，回放不用） */
    @Serializable
    data class RefPoint(val cx: Int, val cy: Int)

    /** 统一步骤模型 v2：录制产出即执行输入 */
    @Serializable
    data class Step(
        val id: String,                    // s1/s2/...
        val goal: String,                  // 人读目标（上报/诊断用），家属可在后台改
        val match: Match,
        val refPoint: RefPoint? = null,
        val action: String = "click",      // click | input（input 支持 {{contact}} 占位符）
        val inputText: String? = null,
        val timeoutMs: Int = 3500,
        val onFail: String = "next_level",
        val capturedBy: String = "R1",     // R1=点击事件 / R2=页面快照（诊断用）
    )

    /** 10 分钟硬超时：家属忘点「结束录制」也能自动恢复锁定 */
    private const val RECORDING_TIMEOUT_MS = 10 * 60_000L

    private val handler = Handler(Looper.getMainLooper())
    private var startedAt = 0L
    private var lockWasEnabled = false
    /** 弱引用持有录制期间的 store（超时回调用；录制结束即释放，避免 object 长持上下文） */
    private var storeRef: java.lang.ref.WeakReference<LocalStore>? = null
    private val steps = mutableListOf<Step>()
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val timeoutRunnable = Runnable {
        val store = storeRef?.get() ?: return@Runnable
        AppLog.i("录制超过 10 分钟，自动结束并恢复锁定")
        stop(store)
    }

    /** 是否录制中（AutomatorService 事件分流 + KeepAliveService 守护暂停据此判断） */
    val active: Boolean get() = startedAt > 0L

    /** 步骤数（日志用） */
    val stepCount: Int get() = steps.size

    fun start(store: LocalStore) {
        if (active) return
        startedAt = System.currentTimeMillis()
        steps.clear()
        storeRef = java.lang.ref.WeakReference(store)
        // 临时解锁 + 暂停守护（guardLoop 读 active）；录制结束/超时恢复原状
        lockWasEnabled = store.lockEnabled
        if (lockWasEnabled) {
            store.lockEnabled = false
            store.recordingUnlocked = true
        }
        handler.removeCallbacks(timeoutRunnable)
        handler.postDelayed(timeoutRunnable, RECORDING_TIMEOUT_MS)
        AppLog.i("工作流录制开始：守护拉回已暂停、临时解锁，请在微信里点一遍拨打流程（10 分钟内）")
    }

    /**
     * 结束录制：恢复锁定 + 把 v2 剧本落进待上传队列。
     * @return 是否有步骤入库（空录制返回 false，让后台知道要切 R2 模式重录）
     */
    fun stop(store: LocalStore): Boolean {
        handler.removeCallbacks(timeoutRunnable)
        if (startedAt == 0L) return false
        startedAt = 0L
        storeRef = null
        // 恢复锁定：若前台已不在照片墙，守护下轮自然拉回后再锁（安全态优先）
        if (lockWasEnabled) {
            store.lockEnabled = true
            store.recordingUnlocked = false
        }
        val captured = steps.toList()
        if (captured.isEmpty()) {
            AppLog.i("工作流录制结束：没有捕捉到任何点击（R1 可能被微信屏蔽，需启用 R2 快照模式）")
            return false
        }
        val payload = buildJsonObject {
            put("version", 2)
            put("recordedAt", System.currentTimeMillis())
            put("source", "recorded")
            put("steps", JsonArray(captured.map { json.encodeToJsonElement(Step.serializer(), it) }))
        }
        store.pendingWorkflow = payload.toString()
        AppLog.i("工作流录制结束：共 ${captured.size} 步（v2），待上传服务端")
        return true
    }

    /** 崩溃/重启后的解锁残留回滚（KeepAliveService 启动时调用一次） */
    fun recoverIfCrashed(store: LocalStore) {
        if (active) return
        if (store.recordingUnlocked) {
            store.lockEnabled = true
            store.recordingUnlocked = false
            AppLog.i("检测到录制中断的解锁残留，已恢复专用机锁定")
        }
    }

    /** 无障碍事件入口：只关心微信内的点击（R1 链路） */
    fun onEvent(event: AccessibilityEvent?) {
        if (!active || event == null) return
        if (event.eventType != AccessibilityEvent.TYPE_VIEW_CLICKED) return
        if (event.packageName?.toString() != WeChatNodes.PACKAGE) return
        val node: AccessibilityNodeInfo? = runCatching { event.source }.getOrNull()
        val bounds = android.graphics.Rect()
        node?.getBoundsInScreen(bounds)
        val step = Step(
            id = "s${steps.size + 1}",
            goal = "步骤 ${steps.size + 1}",
            match = Match(
                viewId = node?.viewIdResourceName?.takeIf { it.isNotBlank() },
                text = (node?.text ?: event.text?.joinToString(" "))?.toString()?.takeIf { it.isNotBlank() },
                desc = (node?.contentDescription ?: event.contentDescription)?.toString()?.takeIf { it.isNotBlank() },
                cls = (node?.className ?: event.className)?.toString()?.substringAfterLast('.'),
                clickable = node?.isClickable ?: false,
            ),
            refPoint = if (bounds.isEmpty) null else RefPoint(bounds.centerX(), bounds.centerY()),
        )
        steps.add(step)
        AppLog.d("录制步骤 ${steps.size}：id=${step.match.viewId} text=${step.match.text} desc=${step.match.desc}")
    }
}
