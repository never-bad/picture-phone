package com.family.videotel.keep

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.family.videotel.util.AppLog

/** 开机自启（详设 §7.4）：拉起保活服务，launcher 角色自动回照片墙 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        AppLog.i("开机自启")
        context.startForegroundService(Intent(context, KeepAliveService::class.java))
    }
}
