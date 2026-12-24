package com.family.videotel

import android.app.AlarmManager
import android.app.Application
import android.app.PendingIntent
import android.content.Intent
import android.os.Bundle
import android.os.Process
import android.os.SystemClock
import com.family.videotel.data.LocalStore
import com.family.videotel.keep.KeepAliveService
import com.family.videotel.sync.PhotoCache
import com.family.videotel.util.AppLog
import java.io.File
import kotlin.system.exitProcess

/** 应用容器：单例持有共享对象（进程常驻，无需 DI 框架） */
class App : Application() {

    lateinit var store: LocalStore
        private set
    lateinit var photoCache: PhotoCache
        private set
    var engine: com.family.videotel.wechat.CallEngine? = null
        private set
    var monitor: com.family.videotel.wechat.AnswerMonitor? = null
        private set

    /** 照片墙是否在前台（KeepAliveService 守护巡检用） */
    var appVisible: Boolean = false
        private set

    override fun onCreate() {
        super.onCreate()
        store = LocalStore(this)
        photoCache = PhotoCache(this, store)
        engine = com.family.videotel.wechat.CallEngine(this, store)
        // 重启后从本地缓存载入拨打剧本（Syncer 下轮同步会刷新；空缓存 = 引擎回退硬编码）
        com.family.videotel.wechat.WorkflowEngine.loadScript(store.scriptJson)
        // 自动接听的通话结束后回照片墙：直接拉起自己的入口（默认桌面可能是 MIUI，HOME intent 不可靠）
        monitor = com.family.videotel.wechat.AnswerMonitor(this, store) {
            val launch = packageManager.getLaunchIntentForPackage(packageName)
                ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            runCatching { startActivity(launch) }
        }
        installCrashRecovery()
        installVisibilityTracker()
        AppLog.i("应用启动")

        // 前台服务保活（详设 §7.4）；未配置服务端也先跑起来，等待部署引导页
        if (KeepAliveService.running.not()) {
            startForegroundService(Intent(this, KeepAliveService::class.java))
        }
        // 未配置服务端 → 引导部署页（老人不触达，仅首次部署出现）
        if (store.serverUrl.isBlank()) {
            startActivity(
                Intent(this, com.family.videotel.keep.SetupActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    /**
     * 崩溃自愈（老人界面永不出现系统崩溃对话框）：
     * 崩溃栈落盘（adb 可拉取）→ 定时 0.8s 自启照片墙 → 立即杀进程（阻止系统崩溃弹窗）。
     */
    private fun installCrashRecovery() {
        Thread.setDefaultUncaughtExceptionHandler { _, e ->
            runCatching {
                AppLog.e("未捕获异常", e)
                val ts = System.currentTimeMillis()
                File(filesDir, "crash_last.txt").writeText(
                    "[$ts] ${e::class.java.name}: ${e.message}\n" +
                        e.stackTraceToString().take(8000)
                )
                val launch = packageManager.getLaunchIntentForPackage(packageName)?.apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                } ?: return@runCatching
                val pi = PendingIntent.getActivity(
                    this, 1001, launch,
                    PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val am = getSystemService(AlarmManager::class.java)
                am.setExactAndAllowWhileIdle(
                    AlarmManager.ELAPSED_REALTIME_WAKEUP,
                    SystemClock.elapsedRealtime() + 800, pi
                )
            }
            Process.killProcess(Process.myPid())
            exitProcess(10)
        }
    }

    private fun installVisibilityTracker() {
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            private var resumed = 0
            override fun onActivityStarted(a: android.app.Activity) { resumed++; appVisible = resumed > 0 }
            override fun onActivityStopped(a: android.app.Activity) { resumed = (resumed - 1).coerceAtLeast(0); appVisible = resumed > 0 }
            override fun onActivityCreated(a: android.app.Activity, b: Bundle?) = Unit
            override fun onActivityResumed(a: android.app.Activity) = Unit
            override fun onActivityPaused(a: android.app.Activity) = Unit
            override fun onActivitySaveInstanceState(a: android.app.Activity, b: Bundle) = Unit
            override fun onActivityDestroyed(a: android.app.Activity) = Unit
        })
    }
}
