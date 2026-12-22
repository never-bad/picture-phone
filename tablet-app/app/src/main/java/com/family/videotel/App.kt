package com.family.videotel

import android.app.Application
import android.content.Intent
import com.family.videotel.data.LocalStore
import com.family.videotel.keep.KeepAliveService
import com.family.videotel.sync.PhotoCache
import com.family.videotel.util.AppLog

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

    override fun onCreate() {
        super.onCreate()
        store = LocalStore(this)
        photoCache = PhotoCache(this, store)
        engine = com.family.videotel.wechat.CallEngine(this, store)
        monitor = com.family.videotel.wechat.AnswerMonitor(this, store)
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
}
