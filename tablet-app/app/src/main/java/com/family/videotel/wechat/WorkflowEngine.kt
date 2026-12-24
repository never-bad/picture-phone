package com.family.videotel.wechat

import android.view.accessibility.AccessibilityNodeInfo
import com.family.videotel.util.AppLog
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * 工作流步骤驱动引擎（二期 A，详设：doc/wiki/拨打工作流/执行引擎.md）：
 * 按剧本逐步执行「找目标（L2 精确特征）→ 动作（click/input）→ 推进」。
 *
 * - L1 记忆档案仍是 CallEngine 的快速通道（引擎之前）；L3 模糊/L4 智能体属二期 B/C；
 * - 与 CallEngine 的关系：CallEngine 在 engineMode 下把窗口事件委托给本引擎，
 *   引擎跑完（或通话界面出现）后交还 CallEngine 的 RINGING 监测与收尾；
 * - 安全：本引擎只做 click / setText 两种动作，绝不点击「视频通话」以外的歧义目标——
 *   匹配必须满足全部给定特征（AND），含糊时宁可不命中（全败走上报回墙）。
 */
object WorkflowEngine {

    @Serializable
    data class Match(
        val viewId: String? = null,
        val text: String? = null,
        val desc: String? = null,
        val cls: String? = null,
        val clickable: Boolean = false,
    )

    @Serializable
    data class Step(
        val id: String = "",
        val goal: String = "",
        val match: Match = Match(),
        val action: String = "click",
        val inputText: String? = null,
        val timeoutMs: Int = 3500,
    )

    enum class Result { PROGRESS, DONE, WAIT, TIMEOUT, FAIL }

    private val json = Json { ignoreUnknownKeys = true }

    private var steps = emptyList<Step>()
    private var idx = 0
    private var contact = ""
    private var stepStartedAt = 0L
    private var lastLoggedStep = -1

    /** 剧本是否可用（灰度开关 + 本地缓存剧本解析成功） */
    val scriptReady: Boolean get() = steps.isNotEmpty()

    /** 引擎是否正在驱动一次拨打（CallEngine 据此委托窗口事件） */
    var running = false
        private set

    /**
     * 载入剧本（Syncer 每轮配置生效时调用）。容错：解析失败返回 false 并清空，
     * 引擎回退硬编码流程——坏剧本绝不拦拨打。
     */
    fun loadScript(raw: String?): Boolean {
        steps = emptyList()
        if (raw.isNullOrBlank()) return false
        return try {
            val obj = json.parseToJsonElement(raw).let { it as? kotlinx.serialization.json.JsonObject }
                ?: return false
            val arr = obj["steps"] as? kotlinx.serialization.json.JsonArray ?: return false
            steps = arr.mapNotNull { el ->
                runCatching { json.decodeFromJsonElement(Step.serializer(), el) }.getOrNull()
            }
            AppLog.i("拨打剧本已载入：${steps.size} 步")
            steps.isNotEmpty()
        } catch (e: Exception) {
            AppLog.e("拨打剧本解析失败，回退硬编码流程：${e.message}")
            false
        }
    }

    /** 开始一次步骤驱动的拨打；剧本不可用返回 false（CallEngine 走硬编码） */
    fun begin(contactName: String): Boolean {
        if (!scriptReady) return false
        contact = contactName
        idx = 0
        running = true
        stepStartedAt = System.currentTimeMillis()
        lastLoggedStep = -1
        AppLog.i("工作流引擎接管拨打：$contactName，共 ${steps.size} 步")
        return true
    }

    fun abort() {
        running = false
    }

    /** CallEngine 引擎分支的每步超时判断（毫秒） */
    fun currentStepTimeoutMs(): Long =
        steps.getOrNull(idx)?.timeoutMs?.toLong() ?: 3500L

    /**
     * 窗口事件驱动：尝试匹配并执行当前步。
     * @return PROGRESS 已点击并推进 / DONE 剧本跑完 / WAIT 等目标出现 / TIMEOUT 当前步超时 / FAIL 剧本异常
     */
    fun onWindowChanged(roots: List<AccessibilityNodeInfo>): Result {
        if (!running) return Result.FAIL
        val step = steps.getOrNull(idx) ?: run {
            running = false
            return Result.DONE
        }
        if (idx != lastLoggedStep) {
            AppLog.d("[WF] 等待步骤 ${idx + 1}/${steps.size}：${step.goal.ifBlank { step.id }}")
            lastLoggedStep = idx
        }
        if (System.currentTimeMillis() - stepStartedAt > step.timeoutMs) {
            return Result.TIMEOUT
        }
        val node = matchNode(roots, step.match) ?: return Result.WAIT
        val ok = when (step.action) {
            "input" -> {
                val text = step.inputText?.replace("{{contact}}", contact) ?: contact
                NodeMatcher.setText(node, text)
            }
            else -> NodeMatcher.click(node)
        }
        if (!ok) return Result.WAIT
        AppLog.i("[WF] 步骤 ${idx + 1}/${steps.size} 命中（L2）：${step.goal.ifBlank { step.id }}")
        idx++
        stepStartedAt = System.currentTimeMillis()
        lastLoggedStep = -1
        return if (idx >= steps.size) {
            running = false
            Result.DONE
        } else {
            Result.PROGRESS
        }
    }

    /**
     * L2 精确匹配：以最强可用特征（viewId > text > desc）定位候选，
     * 其余给定特征做 AND 校验；cls 为类名短名（如 EditText）。都不满足返回 null。
     */
    private fun matchNode(
        roots: List<AccessibilityNodeInfo>,
        m: Match,
    ): AccessibilityNodeInfo? {
        val candidates: List<AccessibilityNodeInfo> = when {
            !m.viewId.isNullOrBlank() -> roots.flatMap {
                it.findAccessibilityNodeInfosByViewId(m.viewId) ?: emptyList()
            }
            !m.text.isNullOrBlank() -> roots.flatMap {
                val found = it.findAccessibilityNodeInfosByText(m.text) ?: emptyList()
                found.filter { n -> n.text?.toString() == m.text }
            }
            !m.desc.isNullOrBlank() -> roots.flatMap { flatten(it).filter { n -> n.contentDescription?.toString() == m.desc } }
            else -> return null // 无可用特征：剧本损坏，宁可失败
        }
        return candidates.firstOrNull { n -> matchesAll(n, m) }
    }

    private fun matchesAll(n: AccessibilityNodeInfo, m: Match): Boolean {
        if (!m.viewId.isNullOrBlank() && n.viewIdResourceName != m.viewId) return false
        if (!m.text.isNullOrBlank() && n.text?.toString() != m.text) return false
        if (!m.desc.isNullOrBlank() && n.contentDescription?.toString() != m.desc) return false
        if (!m.cls.isNullOrBlank() && n.className?.toString()?.substringAfterLast('.') != m.cls) return false
        if (m.clickable && !n.isClickable && n.parent?.isClickable != true) return false
        return true
    }

    /** 广度优先展平节点树（深度受限，微信页面足够） */
    private fun flatten(root: AccessibilityNodeInfo): List<AccessibilityNodeInfo> {
        val out = mutableListOf<AccessibilityNodeInfo>()
        val queue = ArrayDeque<AccessibilityNodeInfo>().apply { add(root) }
        var depthGuard = 0
        while (queue.isNotEmpty() && depthGuard < 600) {
            val n = queue.removeFirst()
            out.add(n)
            for (i in 0 until n.childCount) {
                n.getChild(i)?.let { queue.add(it) }
            }
            depthGuard++
        }
        return out
    }
}
