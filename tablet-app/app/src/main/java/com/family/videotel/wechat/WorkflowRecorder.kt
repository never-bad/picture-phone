package com.family.videotel.wechat

import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.family.videotel.data.LocalStore
import com.family.videotel.util.AppLog
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * 拨打工作流录制器（可控工作流一期）：后台下发录制指令后，家属在平板上手动点一遍
 * 微信拨打流程，本对象通过无障碍事件抓取「被点的节点特征」——只记 viewId/text/desc/
 * 类名/是否可点击/参考中心点，绝不把坐标当作回放依据（页面变化时特征仍在，坐标必废）。
 *
 * 产出：steps JSON 存入 LocalStore.pendingWorkflow，由 Syncer 在下一轮同步时
 * 上传服务端（离线也不丢，上报成功后清除）。执行引擎接入属二期。
 */
object WorkflowRecorder {

    /** 单个录制步骤：被点击节点的多重特征 */
    @Serializable
    data class Step(
        val t: Long,                       // 相对录制开始的毫秒
        val viewId: String? = null,        // 资源 id（如 com.tencent.mm:id/jha）
        val text: String? = null,          // 显示文字
        val desc: String? = null,          // contentDescription
        val cls: String? = null,           // 类名（android.widget.Button 等）
        val clickable: Boolean = false,
        val cx: Int? = null,               // 参考中心点（仅人工核对用，不用于回放）
        val cy: Int? = null,
    )

    private var startedAt = 0L
    private val steps = mutableListOf<Step>()
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    /** 是否录制中（AutomatorService 事件入口据此分流） */
    val active: Boolean get() = startedAt > 0L

    /** 步骤数（后台状态查询/日志用） */
    val stepCount: Int get() = steps.size

    fun start() {
        startedAt = System.currentTimeMillis()
        steps.clear()
        AppLog.i("工作流录制开始：请在平板上手动点一遍拨打流程")
    }

    /**
     * 结束录制：把步骤落进待上传队列。
     * @return 是否有步骤入库（空录制返回 false，回报 failed 让后台知道）
     */
    fun stop(store: LocalStore): Boolean {
        if (startedAt == 0L) return false
        startedAt = 0L
        val captured = steps.toList()
        if (captured.isEmpty()) {
            AppLog.i("工作流录制结束：没有捕捉到任何点击（可能是节点树被微信屏蔽）")
            return false
        }
        val payload = json.encodeToString(
            ListSerializer(Step.serializer()), captured
        )
        store.pendingWorkflow = payload
        AppLog.i("工作流录制结束：共 ${captured.size} 步，待上传服务端")
        return true
    }

    /** 无障碍事件入口：只关心微信内的点击 */
    fun onEvent(event: AccessibilityEvent?) {
        if (!active || event == null) return
        if (event.eventType != AccessibilityEvent.TYPE_VIEW_CLICKED) return
        if (event.packageName?.toString() != WeChatNodes.PACKAGE) return
        val node: AccessibilityNodeInfo? = runCatching { event.source }.getOrNull()
        val bounds = android.graphics.Rect()
        node?.getBoundsInScreen(bounds)
        val step = Step(
            t = System.currentTimeMillis() - startedAt,
            viewId = node?.viewIdResourceName?.takeIf { it.isNotBlank() },
            text = (node?.text ?: event.text?.joinToString(" "))?.toString()
                ?.takeIf { it.isNotBlank() },
            desc = (node?.contentDescription ?: event.contentDescription)?.toString()
                ?.takeIf { it.isNotBlank() },
            cls = (node?.className ?: event.className)?.toString()?.substringAfterLast('.'),
            clickable = node?.isClickable ?: false,
            cx = if (bounds.isEmpty) null else bounds.centerX(),
            cy = if (bounds.isEmpty) null else bounds.centerY(),
        )
        steps.add(step)
        AppLog.d("录制步骤 ${steps.size}：id=${step.viewId} text=${step.text} desc=${step.desc}")
    }
}
