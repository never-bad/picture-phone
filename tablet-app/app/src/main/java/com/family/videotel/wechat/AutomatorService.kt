package com.family.videotel.wechat

import android.accessibilityservice.AccessibilityService
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import com.family.videotel.App
import com.family.videotel.util.AppLog

/**
 * 无障碍服务（规则 §4）：唯一的微信界面感知与点击执行者。
 * 所有窗口事件分流给 CallEngine（拨打）与 AnswerMonitor（接听），自身不做业务判断。
 */
class AutomatorService : AccessibilityService() {

    private var engine: CallEngine? = null
    private var monitor: AnswerMonitor? = null

    companion object {
        /** 微信最近一次无障碍事件时间（守护巡检的「微信活动中」信号） */
        var lastWeChatEventAt: Long = 0L
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        val app = applicationContext as App
        engine = app.engine
        monitor = app.monitor
        monitor?.ensureTts()
        AppLog.i("无障碍服务已连接")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // 记录微信最近活动时间：守护巡检凭它避开拨打/接听中的前台切换（KeepAliveService 用）
        if (event?.packageName == WeChatNodes.PACKAGE) lastWeChatEventAt = SystemClock.elapsedRealtime()
        // 微信事件驱动两个引擎；rootInActiveWindow 为空（后台）时引擎自行按超时收敛
        val root = rootInActiveWindow ?: return
        engine?.onWindowChanged(root)
        monitor?.onWindowChanged(root)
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
