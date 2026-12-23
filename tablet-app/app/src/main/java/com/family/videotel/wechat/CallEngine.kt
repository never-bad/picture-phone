package com.family.videotel.wechat

import android.content.Context
import android.content.Intent
import com.family.videotel.data.CallEvent
import com.family.videotel.data.LocalStore
import com.family.videotel.util.AppLog
import com.family.videotel.util.EventBus
import com.family.videotel.util.NetworkChecker
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityNodeInfo

/**
 * 一键拨打引擎（详设 §7.1）：驱动 [CallStateMachine]，全局唯一实例，拨打期间互斥。
 *
 * 失败路径（PRD REQ-VTEL-06）：
 * - 进入聊天页之前失败（拉不起微信/搜索定位不到人）→ 回照片墙 + 照片变灰 10s；
 * - 已进聊天页但「+」「视频通话」点失败 → 停留在聊天页（家人可点摄像头图标），照片变灰。
 */
class CallEngine(
    private val appContext: Context,
    private val store: LocalStore,
) {

    private val fsm = CallStateMachine()
    private val handler = Handler(Looper.getMainLooper())

    private var contactName = ""
    private var dialingPhotoId = -1
    private var textInjected = false
    private var inCallSeen = false
    private var callGoneStreak = 0

    // 每步超时（规则 §6：5s）；整体超时只在进 RINGING 前兜底
    private val stepTimeoutMs = 5_000L
    private val overallTimeoutMs = 30_000L

    val isDialing: Boolean get() = fsm.isActive

    /** 点电话照片入口：断网直接失败态；拨打中忽略新请求（互斥） */
    fun startCall(contactId: Int, name: String, photoId: Int) {
        if (fsm.isActive) return
        if (!NetworkChecker.isOnline(appContext)) {
            fail(photoId, "dial_fail", contactName = name)
            goHome()
            return
        }
        contactName = name
        dialingPhotoId = photoId
        textInjected = false
        inCallSeen = false
        callGoneStreak = 0
        fsm.start()
        scheduleTimeouts()
        AppLog.i("拨打开始：$name")
        // 拉起微信（老人点照片后的全部后续由无障碍接管）
        // 显式 component 启动：MIUI/HyperOS 上 getLaunchIntentForPackage 的隐式 intent 会被静默拒
        val launch = Intent().setClassName(WeChatNodes.PACKAGE, WeChatNodes.LAUNCHER_ACTIVITY)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { appContext.startActivity(launch) }
            .onFailure { AppLog.e("拉起微信失败：${it.message}") }
    }

    /** 无障碍服务每收到一次窗口/内容事件回调这里；roots 为微信所有窗口根节点（平板分栏含多个） */
    fun onWindowChanged(roots: List<AccessibilityNodeInfo>) {
        if (!fsm.isActive || roots.isEmpty()) return
        when (fsm.state) {
            CallStateMachine.State.OPENING -> {
                // 点主界面搜索入口，进入搜索页（分栏时搜索入口可能在左半栏）
                val entry = NodeMatcher.byViewId(roots, WeChatNodes.searchEntryViewIds)
                    ?: NodeMatcher.byText(roots, listOf(WeChatNodes.SEARCH_ENTRY_TEXT))
                if (entry != null && NodeMatcher.click(entry)) {
                    fsm.handle(CallStateMachine.Event.WECHAT_OPENED)
                    rescheduleStepTimeout()
                }
            }
            CallStateMachine.State.SEARCHING -> onSearching(roots)
            CallStateMachine.State.PICKING -> {
                // 点击搜索结果后等待聊天页出现
                if (roots.any { isChatPage(it) }) {
                    fsm.handle(CallStateMachine.Event.ENTERED_CHAT)
                    rescheduleStepTimeout()
                }
            }
            CallStateMachine.State.PRESSING_PLUS -> {
                val plus = NodeMatcher.byViewId(roots, WeChatNodes.plusButtonViewIds)
                    ?: NodeMatcher.byText(roots, WeChatNodes.PLUS_CONTENT_DESCS)
                    ?: return
                if (NodeMatcher.click(plus)) {
                    fsm.handle(CallStateMachine.Event.PANEL_OPENED)
                    rescheduleStepTimeout()
                }
            }
            CallStateMachine.State.CHOOSING_VIDEO -> {
                val video = NodeMatcher.byViewId(roots, WeChatNodes.videoCallViewIds)
                    ?: NodeMatcher.byText(roots, listOf(WeChatNodes.VIDEO_CALL_TEXT))
                    ?: return
                if (NodeMatcher.click(video)) {
                    fsm.handle(CallStateMachine.Event.VIDEO_BUTTON_FOUND)
                    AppLog.i("已点出视频通话，等待接通")
                    cancelTimeouts()
                }
            }
            CallStateMachine.State.RINGING -> onRinging(roots)
            CallStateMachine.State.IDLE -> Unit
        }
    }

    private fun onSearching(roots: List<AccessibilityNodeInfo>) {
        if (!textInjected) {
            val input = NodeMatcher.byViewId(roots, listOf(WeChatNodes.SEARCH_INPUT_VIEW_ID))
                ?: NodeMatcher.byText(roots, WeChatNodes.SEARCH_INPUT_HINTS)
                ?: return
            if (NodeMatcher.setText(input, contactName)) {
                textInjected = true
                fsm.handle(CallStateMachine.Event.TEXT_SET)
                rescheduleStepTimeout()
            }
            return
        }
        // 注入后等待第一条含备注名的搜索结果并点击
        val result = NodeMatcher.byTextContains(roots, contactName) ?: return
        if (NodeMatcher.click(result)) {
            fsm.handle(CallStateMachine.Event.RESULT_FOUND)
            rescheduleStepTimeout()
        }
    }

    private fun onRinging(roots: List<AccessibilityNodeInfo>) {
        val inCall = roots.any { isCallScreen(it) }
        if (inCall) {
            inCallSeen = true
            callGoneStreak = 0
        } else if (inCallSeen) {
            // 连续两次窗口事件未见通话画面才认定挂断（防窗口切换抖动）
            callGoneStreak++
            if (callGoneStreak >= 2) {
                fsm.handle(CallStateMachine.Event.CALL_GONE)
                AppLog.i("通话结束，回照片墙")
                goHome()
            }
        }
    }

    private fun isChatPage(root: AccessibilityNodeInfo?): Boolean =
        findPlusButton(root) != null

    private fun findPlusButton(root: AccessibilityNodeInfo?): AccessibilityNodeInfo? =
        NodeMatcher.byViewId(root, WeChatNodes.plusButtonViewIds)
            ?: NodeMatcher.byText(root, listOf(WeChatNodes.PLUS_CONTENT_DESC))

    private fun findVideoCallItem(root: AccessibilityNodeInfo?): AccessibilityNodeInfo? =
        NodeMatcher.byViewId(root, WeChatNodes.videoCallViewIds)
            ?: NodeMatcher.byText(root, listOf(WeChatNodes.VIDEO_CALL_TEXT))

    private fun isCallScreen(root: AccessibilityNodeInfo?): Boolean =
        NodeMatcher.byViewId(root, WeChatNodes.inCallHangupViewIds) != null ||
            NodeMatcher.byText(root, listOf(WeChatNodes.IN_CALL_HANGUP_DESC)) != null

    // ---------- 超时与失败 ----------

    private fun scheduleTimeouts() {
        rescheduleStepTimeout()
        handler.postDelayed({ stepTimeout() }, overallTimeoutMs)
    }

    private fun rescheduleStepTimeout() {
        cancelStep()
        handler.postDelayed({ stepTimeout() }, STEP_TOKEN, stepTimeoutMs)
    }

    private fun cancelStep() {
        handler.removeCallbacksAndMessages(STEP_TOKEN)
    }

    private fun cancelTimeouts() {
        handler.removeCallbacksAndMessages(null)
    }

    private fun stepTimeout() {
        if (!fsm.isActive) return
        val failedState = fsm.state
        val enteredChat = failedState in setOf(
            CallStateMachine.State.PRESSING_PLUS, CallStateMachine.State.CHOOSING_VIDEO
        )
        fsm.handle(CallStateMachine.Event.STEP_TIMEOUT)
        val name = contactName
        if (enteredChat) {
            // PRD：自动点击中途失败停在聊天页，家人可引导手动点摄像头图标
            AppLog.e("拨打中途失败（停聊天页）：$name")
            fail(dialingPhotoId, "dial_timeout", contactName = name, goBackHome = false)
        } else {
            AppLog.e("拨打失败（$failedState）：$name")
            fail(dialingPhotoId, "dial_fail", contactName = name)
            goHome()
        }
    }

    private fun fail(photoId: Int, event: String, contactName: String, goBackHome: Boolean = true) {
        store.enqueueCallEvent(CallEvent(event, contactName, nowIso()))
        EventBus.emitDialFailed(photoId)
        if (goBackHome) goHome()
    }

    private fun goHome() {
        cancelTimeouts()
        // 我们就是 HOME launcher，拉起 Home 即回照片墙
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        appContext.startActivity(home)
        fsm.reset()
        contactName = ""
        dialingPhotoId = -1
    }

    private fun nowIso(): String =
        java.time.OffsetDateTime.now().toString()

    companion object {
        private val STEP_TOKEN = Any()
    }
}
