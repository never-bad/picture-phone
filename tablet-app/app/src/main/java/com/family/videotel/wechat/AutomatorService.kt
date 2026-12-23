package com.family.videotel.wechat

import android.accessibilityservice.AccessibilityService
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.family.videotel.App
import com.family.videotel.util.AppLog
import java.io.File

/**
 * 无障碍服务（规则 §4）：唯一的微信界面感知与点击执行者。
 * 所有窗口事件分流给 CallEngine（拨打）与 AnswerMonitor（接听），自身不做业务判断。
 *
 * 平板适配：微信在平板上是双栏多窗口（左会话/通讯录栏 + 右聊天栏），
 * rootInActiveWindow 只返回 focused 的那个窗口，故改为遍历 windows 收集所有
 * com.tencent.mm 窗口的 root，一并交给引擎跨窗口查找节点。
 */
class AutomatorService : AccessibilityService() {

    private var engine: CallEngine? = null
    private var monitor: AnswerMonitor? = null
    private val dumpHandler = Handler(Looper.getMainLooper())
    private var dumpPending = false
    private var lastEnhanceTryAt = 0L
    private val probeHandler = Handler(Looper.getMainLooper())
    private val probeRunnable = object : Runnable {
        override fun run() {
            // 拨打期间主动探测窗口：平板版微信展开「+」面板等静态界面不产生无障碍事件，
            // 仅靠事件驱动会让 CHOOSING_VIDEO 卡到超时；状态机 handle 同步改状态，重复探测安全。
            if (engine?.isDialing == true) {
                val roots = collectWeChatRoots()
                if (roots.isNotEmpty()) engine?.onWindowChanged(roots)
            }
            probeHandler.postDelayed(this, PROBE_INTERVAL_MS)
        }
    }

    companion object {
        /** 微信最近一次无障碍事件时间（守护巡检的「微信活动中」信号） */
        var lastWeChatEventAt: Long = 0L
        /** 调试开关文件存在时，把微信窗口节点树落盘到 files/wx_nodes.txt（真机校准用） */
        private const val DUMP_FLAG = "dump_wx_nodes"
        private const val DUMP_FILE = "wx_nodes.txt"
        private const val ENHANCE_THROTTLE_MS = 60_000L
        private const val PROBE_INTERVAL_MS = 400L
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        val app = applicationContext as App
        engine = app.engine
        monitor = app.monitor
        NodeMatcher.gestureTapper = { x, y -> tapByGesture(x, y) }
        monitor?.ensureTts()
        probeHandler.postDelayed(probeRunnable, PROBE_INTERVAL_MS)
        AppLog.i("无障碍服务已连接")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // 工作流录制：优先捕捉微信点击特征（与业务引擎互不干扰）
        if (WorkflowRecorder.active) WorkflowRecorder.onEvent(event)
        if (event?.packageName == WeChatNodes.PACKAGE) lastWeChatEventAt = SystemClock.elapsedRealtime()
        val roots = collectWeChatRoots()
        if (roots.isEmpty()) return
        if (roots.all { isWithheld(it) }) ensureWeChatNodesReadable()
        engine?.onWindowChanged(roots)
        monitor?.onWindowChanged(roots)
        maybeDumpNodes()
    }

    /** 微信 8.0.52+ 对第三方无障碍返回「空壳根」（无子节点、无尺寸、无类名） */
    private fun isWithheld(root: AccessibilityNodeInfo): Boolean = runCatching {
        root.childCount == 0 && root.className.isNullOrEmpty() &&
            android.graphics.Rect().also { root.getBoundsInScreen(it) }.isEmpty
    }.getOrDefault(false)

    /**
     * 小米/HyperOS 自愈：微信只向系统内置辅助服务开放节点树。
     * 若具备 WRITE_SECURE_SETTINGS（部署时 adb pm grant 一次），把
     * MiuiEnhanceTBService 追加进启用列表（只加不删，60s 节流），微信随即交出节点树。
     */
    private fun ensureWeChatNodesReadable() {
        val now = SystemClock.elapsedRealtime()
        if (now - lastEnhanceTryAt < ENHANCE_THROTTLE_MS) return
        lastEnhanceTryAt = now
        runCatching {
            val key = Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            val cur = Settings.Secure.getString(contentResolver, key).orEmpty()
            if (cur.contains(WeChatNodes.MIUI_ENHANCE_TB_SERVICE)) return
            val next = if (cur.isBlank()) WeChatNodes.MIUI_ENHANCE_TB_SERVICE
            else "$cur:${WeChatNodes.MIUI_ENHANCE_TB_SERVICE}"
            Settings.Secure.putString(contentResolver, key, next)
            AppLog.i("已追加 MIUI 增强无障碍服务以恢复微信节点树")
        }.onFailure {
            AppLog.d("无法自动启用 MIUI 增强服务（需 adb 授权 WRITE_SECURE_SETTINGS）")
        }
    }

    /** 用无障碍手势在屏幕坐标模拟一次真实点击（API 24+；performAction 失效时兜底） */
    private fun tapByGesture(x: Int, y: Int): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return false
        val path = android.graphics.Path().apply { moveTo(x.toFloat(), y.toFloat()) }
        val stroke = android.accessibilityservice.GestureDescription.StrokeDescription(path, 0, 60L)
        val gesture = android.accessibilityservice.GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGesture(gesture, null, null)
    }

    /** 收集微信所有窗口的根节点（兼容平板分栏 / 单窗口） */
    private fun collectWeChatRoots(): List<AccessibilityNodeInfo> {
        val roots = mutableListOf<AccessibilityNodeInfo>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            windows?.forEach { win ->
                if (win.root?.packageName?.toString() == WeChatNodes.PACKAGE) {
                    win.root?.let { roots.add(it) }
                }
            }
        }
        if (roots.isEmpty()) {
            rootInActiveWindow?.let { r ->
                if (r.packageName?.toString() == WeChatNodes.PACKAGE) roots.add(r)
            }
        }
        return roots
    }

    /** 调试落盘：files/dump_wx_nodes 存在时延迟导出节点树（等窗口渲染稳定），供校准 WeChatNodes */
    private fun maybeDumpNodes() {
        val dir = applicationContext.filesDir
        if (!File(dir, DUMP_FLAG).exists()) return
        if (dumpPending) return
        dumpPending = true
        File(dir, DUMP_FLAG).delete()
        dumpHandler.postDelayed({
            dumpPending = false
            val sb = StringBuilder()
            sb.append("=== dump at ${System.currentTimeMillis()} ===\n")
            val wins = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) windows else null
            sb.append("windows.size=${wins?.size} activePkg=${rootInActiveWindow?.packageName} activeChildren=${rootInActiveWindow?.childCount}\n")
            wins?.forEachIndexed { idx, w ->
                val r = w.root
                sb.append("win[$idx] title=${w.title} type=${w.type} focused=${w.isFocused} rootPkg=${r?.packageName} rootChildren=${r?.childCount}\n")
                if (r != null) dumpNode(r, sb, 0)
            }
            File(dir, DUMP_FILE).writeText(sb.toString())
            AppLog.i("微信节点树已落盘 $DUMP_FILE")
        }, 500)
    }

    private fun dumpNode(node: AccessibilityNodeInfo?, sb: StringBuilder, depth: Int) {
        if (node == null || depth > 25) return
        val pad = "  ".repeat(depth)
        val id = node.viewIdResourceName ?: ""
        val text = node.text?.toString()?.replace('\n', ' ') ?: ""
        val desc = node.contentDescription?.toString()?.replace('\n', ' ') ?: ""
        val b = android.graphics.Rect()
        node.getBoundsInScreen(b)
        sb.append("$pad[$depth] id=$id text='$text' desc='$desc' clickable=${node.isClickable} bounds=$b\n")
        for (i in 0 until node.childCount) {
            try {
                dumpNode(node.getChild(i), sb, depth + 1)
            } catch (_: Exception) {
                // 子节点失效，跳过
            }
        }
    }

    override fun onInterrupt() {
        AppLog.e("无障碍服务被中断")
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        monitor?.shutdown()
        AppLog.e("无障碍服务已断开（老人端将失去自动化能力）")
        return super.onUnbind(intent)
    }
}
