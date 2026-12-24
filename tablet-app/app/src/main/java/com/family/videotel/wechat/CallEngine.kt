package com.family.videotel.wechat

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.TextView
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
    private val profiles = DialProfileStore(appContext)

    private var contactName = ""
    private var dialingPhotoId = -1
    private var textInjected = false
    private var inCallSeen = false
    private var callGoneStreak = 0
    private var lastVideoClickAt = 0L
    /** 平板版点「+」面板「视频通话」后会弹二级菜单（视频通话/语音通话/取消），需二次确认 */
    private var videoMenuOpened = false
    /** 快速通道：档案标记可直达时，跳过搜索环节直接点最近聊天列表条目 */
    private var useFastPath = false
    private var fastUsed = false
    private var fastDeadline = 0L
    /** 工作流引擎灰度（二期 A）：true 时窗口事件委托 WorkflowEngine，剧本跑完交还 RINGING */
    private var engineMode = false

    // 悬浮取消条（TYPE_APPLICATION_OVERLAY，悬浮在微信之上，整个拨打/通话期间可点）
    private val windowManager =
        appContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var cancelView: View? = null
    /** 已拨出后的取消请求：等窗口事件找到微信挂断键时点掉 */
    private var cancelRequested = false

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
        lastVideoClickAt = 0L
        videoMenuOpened = false
        fastUsed = false
        useFastPath = profiles.useFastPath(name)
        fastDeadline = System.currentTimeMillis() + FAST_PATH_WINDOW_MS
        // 工作流引擎灰度：设置开关开 + 剧本可用才接管；否则/不可用 → 100% 硬编码流程（可回退）
        engineMode = store.settings.workflowEngineEnabled && WorkflowEngine.begin(name)
        if (store.settings.workflowEngineEnabled && !engineMode) {
            AppLog.i("工作流剧本不可用，本次拨打回退硬编码流程")
        }
        fsm.start()
        scheduleTimeouts()
        cancelRequested = false
        showCancelOverlay(name)
        AppLog.i("拨打开始：$name${if (useFastPath) "（快速通道）" else ""}")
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
        // 工作流引擎分支：剧本步骤驱动（OPENING 起接管，跑完/通话界面出现交还 RINGING）
        if (engineMode) {
            if (roots.any { isCallScreen(it) }) {
                engineMode = false
                fsm.jumpToRing()
                rescheduleStepTimeout()
                return
            }
            when (WorkflowEngine.onWindowChanged(roots)) {
                WorkflowEngine.Result.PROGRESS -> rescheduleStepTimeout()
                WorkflowEngine.Result.DONE -> {
                    // 剧本最后一步（视频通话项）已点出：直接进入响铃监测
                    engineMode = false
                    fsm.jumpToRing()
                    rescheduleStepTimeout()
                }
                WorkflowEngine.Result.TIMEOUT, WorkflowEngine.Result.FAIL -> {
                    WorkflowEngine.abort()
                    engineMode = false
                    stepTimeout()
                }
                WorkflowEngine.Result.WAIT -> Unit
            }
            return
        }
        when (fsm.state) {
            CallStateMachine.State.OPENING -> {
                // 快速通道：微信主界面最近聊天列表直接点该联系人（免搜索，约省一半时间）
                if (useFastPath) {
                    val entry = NodeMatcher.byExactListItem(roots, contactName)
                    if (entry != null && NodeMatcher.click(entry)) {
                        fastUsed = true
                        AppLog.i("快速通道命中，直达聊天页")
                        fsm.handle(CallStateMachine.Event.ENTERED_CHAT)
                        rescheduleStepTimeout()
                        return
                    }
                    if (System.currentTimeMillis() < fastDeadline) return // 窗口期内继续等列表出现
                    AppLog.i("快速通道未命中，回退搜索流程")
                    profiles.markFastFailed(contactName)
                    useFastPath = false
                }
                // 常规路径：点主界面搜索入口，进入搜索页（分栏时搜索入口可能在左半栏）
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
                AppLog.d("找到+按钮，点击")
                if (NodeMatcher.click(plus)) {
                    fsm.handle(CallStateMachine.Event.PANEL_OPENED)
                    rescheduleStepTimeout()
                }
            }
            CallStateMachine.State.CHOOSING_VIDEO -> onChoosingVideo(roots)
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
        // 注入后只等"联系人"分组下的精确匹配结果（绝不回退 contains，否则会误点同名的群聊/小程序/聊天记录）
        val result = NodeMatcher.byExactResultText(roots, contactName) ?: return
        if (NodeMatcher.click(result)) {
            fsm.handle(CallStateMachine.Event.RESULT_FOUND)
            rescheduleStepTimeout()
        }
    }

    /**
     * 平板版微信「+」面板的「视频通话」是二级入口：
     * ① 点面板「视频通话」→ 弹「视频通话/语音通话/取消」菜单；
     * ② 点菜单里的「视频通话」→ 进入 VideoActivity 响铃。
     * 手机版无二级菜单，若一步就进了通话画面则直接完成。
     */
    private fun onChoosingVideo(roots: List<AccessibilityNodeInfo>) {
        // 点击后 1.2s 内不再重复点（主动探测 400ms 一次，防重复点击）
        if (System.currentTimeMillis() - lastVideoClickAt < 1_200L) return
        // 已进入通话画面：无需再点菜单
        if (roots.any { isCallScreen(it) }) {
            fsm.handle(CallStateMachine.Event.VIDEO_BUTTON_FOUND)
            onVideoDialOut()
            AppLog.i("已点出视频通话，等待接通")
            cancelTimeouts()
            return
        }
        if (videoMenuOpened) {
            // 二级菜单特征：「语音通话」「取消」出现；只点位于面板上方的菜单「视频通话」
            val hasMenu = NodeMatcher.byText(roots, listOf("语音通话", "取消")) != null
            if (!hasMenu) return // 菜单尚未弹出，继续等下一次探测
            // 二级菜单的「视频通话」坐标 y<1000（面板项在 y≈1067）
            val confirm = NodeMatcher.byExactTextTopMost(roots, WeChatNodes.VIDEO_CALL_TEXT)
                ?: return
            val cb = android.graphics.Rect(); confirm.getBoundsInScreen(cb)
            if (cb.top >= 1000) return // 还没拿到二级菜单项
            AppLog.d("点二级菜单视频通话 bounds=$cb")
            if (NodeMatcher.clickByGesture(confirm)) {
                lastVideoClickAt = System.currentTimeMillis()
                fsm.handle(CallStateMachine.Event.VIDEO_BUTTON_FOUND)
                onVideoDialOut()
                AppLog.i("已点出视频通话，等待接通")
                cancelTimeouts()
            }
        } else {
            val panelItem = NodeMatcher.byText(roots, listOf(WeChatNodes.VIDEO_CALL_TEXT)) ?: return
            val pb = android.graphics.Rect(); panelItem.getBoundsInScreen(pb)
            AppLog.d("点面板视频通话 bounds=$pb")
            if (NodeMatcher.clickByGesture(panelItem)) {
                lastVideoClickAt = System.currentTimeMillis()
                videoMenuOpened = true
                rescheduleStepTimeout()
            }
        }
    }

    private fun onRinging(roots: List<AccessibilityNodeInfo>) {
        // 用户点了悬浮取消条（已拨出阶段）：找到微信挂断键就点掉，通话结束自然走 CALL_GONE
        if (cancelRequested) {
            val hangup = NodeMatcher.byViewId(roots, WeChatNodes.inCallHangupViewIds)
                ?: NodeMatcher.byText(roots, listOf(WeChatNodes.IN_CALL_HANGUP_DESC))
            if (hangup != null && NodeMatcher.click(hangup)) {
                cancelRequested = false
                AppLog.i("已点挂断（用户取消通话）")
            }
            return
        }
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

    /** 成功拨出：记录档案，下次该联系人走快速通道 */
    private fun onVideoDialOut() {
        runCatching { profiles.markSuccess(contactName, fastUsed) }
    }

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
        removeCancelOverlay()
        // 直接拉起自己的照片墙：设备默认桌面可能仍是 MIUI（HOME intent 会回到系统桌面而不是照片墙）
        val home = appContext.packageManager.getLaunchIntentForPackage(appContext.packageName)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            ?: Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { appContext.startActivity(home) }
        fsm.reset()
        WorkflowEngine.abort()
        engineMode = false
        contactName = ""
        dialingPhotoId = -1
    }

    // ---------- 悬浮取消条（误触中断：全程悬停，点一下即中断） ----------

    /**
     * 拨打开始即悬浮在屏幕最上层（微信之上），页面该跳转跳转；
     * 拨打流程中点击 = 直接取消回照片墙；已拨出（响铃/通话中）点击 = 点微信挂断。
     * 需要悬浮窗权限（部署时 adb appops 授权一次），无权限则静默降级为无取消条。
     */
    private fun showCancelOverlay(name: String) {
        if (!Settings.canDrawOverlays(appContext)) return
        removeCancelOverlay()
        val bar = TextView(appContext).apply {
            text = "拨打 $name · 点此取消"
            setTextColor(Color.WHITE)
            textSize = 20f
            setTypeface(Typeface.DEFAULT_BOLD, Typeface.BOLD)
            gravity = Gravity.CENTER
            setBackgroundColor(0xE6C62828.toInt())
            setOnClickListener { cancelDial() }
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            (appContext.resources.displayMetrics.density * 64).toInt(),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = (appContext.resources.displayMetrics.density * 16).toInt()
        }
        runCatching { windowManager.addView(bar, params) }
            .onSuccess { cancelView = bar }
            .onFailure { AppLog.e("取消条悬浮失败：${it.message}") }
    }

    private fun removeCancelOverlay() {
        cancelView?.let { runCatching { windowManager.removeView(it) } }
        cancelView = null
    }

    /** 悬浮取消条被点击：拨打流程中随时中断；已拨出则等窗口事件点微信挂断键 */
    fun cancelDial() {
        if (!fsm.isActive || fsm.state == CallStateMachine.State.IDLE) {
            removeCancelOverlay()
            return
        }
        if (fsm.state == CallStateMachine.State.RINGING) {
            cancelRequested = true
            AppLog.i("用户取消：已拨出，待点挂断")
            return
        }
        store.enqueueCallEvent(CallEvent("dial_cancel", contactName, nowIso()))
        AppLog.i("用户取消拨打：$contactName")
        WorkflowEngine.abort()
        engineMode = false
        goHome()
    }

    private fun nowIso(): String =
        java.time.OffsetDateTime.now().toString()

    companion object {
        private val STEP_TOKEN = Any()
        /** 快速通道等待最近列表出现的时间窗；超窗未命中即回退全流程搜索 */
        private const val FAST_PATH_WINDOW_MS = 3_500L
    }
}
