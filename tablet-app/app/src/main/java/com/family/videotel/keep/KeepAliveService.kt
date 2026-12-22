package com.family.videotel.keep

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.IBinder
import com.family.videotel.R
import com.family.videotel.data.LocalStore
import com.family.videotel.sync.Syncer
import com.family.videotel.util.AppLog
import com.family.videotel.util.EventBus
import com.family.videotel.util.NetworkChecker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 前台常驻服务（规则 §4）：START_STICKY，只负责保活与驱动同步轮询。
 * 轮询间隔 60s（详设 §7.6）——WorkManager 最小周期 15min 不满足，改用服务内协程循环；
 * 网络恢复时经 NetworkCallback 立即触发一次同步（规则 §7 双通道）。
 */
class KeepAliveService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var store: LocalStore
    private lateinit var syncer: Syncer
    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            AppLog.i("网络恢复，立即补拉")
            EventBus.emitNetworkChanged(true)
            scope.launch { syncer.syncOnce() }
        }

        override fun onLost(network: Network) {
            EventBus.emitNetworkChanged(NetworkChecker.isOnline(this@KeepAliveService))
        }
    }

    override fun onCreate() {
        super.onCreate()
        running = true
        store = LocalStore(this)
        syncer = Syncer(store, com.family.videotel.sync.PhotoCache(this, store), CommandExecutor(this, store))
        startForeground(NOTIF_ID, buildNotification())
        registerNetworkCallback()
        scope.launch { syncLoop() }
        AppLog.i("保活服务已启动")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int =
        START_STICKY

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        running = false
        unregisterNetworkCallback()
        super.onDestroy()
    }

    private suspend fun syncLoop() {
        while (true) {
            try {
                syncer.syncOnce()
            } catch (e: Exception) {
                AppLog.e("同步循环异常", e)
            }
            delay(POLL_INTERVAL_MS)
        }
    }

    private fun registerNetworkCallback() {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        runCatching {
            cm.registerDefaultNetworkCallback(networkCallback)
        }.onFailure { AppLog.e("注册网络回调失败", it) }
    }

    private fun unregisterNetworkCallback() {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        runCatching { cm.unregisterNetworkCallback(networkCallback) }
    }

    private fun buildNotification(): Notification {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, getString(R.string.keepalive_channel), NotificationManager.IMPORTANCE_MIN)
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_call_badge)
            .setContentTitle(getString(R.string.app_name))
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "keepalive"
        private const val NOTIF_ID = 1
        const val POLL_INTERVAL_MS = 60_000L
        var running = false
            private set
    }
}
