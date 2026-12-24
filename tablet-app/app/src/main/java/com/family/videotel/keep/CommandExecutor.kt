package com.family.videotel.keep

import android.content.Context
import android.content.Intent
import com.family.videotel.MainActivity
import com.family.videotel.data.LocalStore
import com.family.videotel.util.AppLog
import com.family.videotel.util.EventBus

/**
 * 远程指令执行（详设 §7.4）：restart_app / exit_lock / enter_lock / reset_photo_layout。
 * 只做指令落地，不碰微信自动化。
 */
class CommandExecutor(private val context: Context, private val store: LocalStore) {

    /** @return 是否执行成功（回报 executed/failed 的依据） */
    fun execute(action: String): Boolean = try {
        when (action) {
            "restart_app" -> {
                AppLog.i("指令执行：重启程序")
                val i = Intent(context, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                context.startActivity(i)
                // 延迟自杀，让 launcher 拉起新进程（launcher 常驻天然恢复照片墙）
                android.os.Handler(context.mainLooper).postDelayed({
                    Runtime.getRuntime().exit(0)
                }, 500)
                true
            }
            "exit_lock" -> {
                AppLog.i("指令执行：退出锁定")
                store.lockEnabled = false
                // 回到桌面（我们是 launcher，家人可再进其他 App；再次锁定或重启恢复拦截）
                val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(home)
                true
            }
            "enter_lock" -> {
                AppLog.i("指令执行：恢复锁定")
                store.lockEnabled = true
                val i = Intent(context, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                context.startActivity(i)
                true
            }
            "reset_photo_layout" -> {
                AppLog.i("指令执行：重置照片拼贴布局（清除本地拖动/缩放，恢复后台默认排列）")
                // 老人在平板上把照片拖乱了，家属后台一键还原：
                // 清掉 PhotoCanvas 的本地布局，再广播重渲染，按后台 (page,sort) 默认排布
                context.getSharedPreferences("photo_canvas_layout", Context.MODE_PRIVATE)
                    .edit().clear().apply()
                EventBus.emitConfigChanged()
                true
            }
            "start_workflow_recording" -> {
                AppLog.i("指令执行：开始录制拨打工作流（守护拉回暂停+临时解锁，10 分钟超时兜底）")
                com.family.videotel.wechat.WorkflowRecorder.start(store)
                true
            }
            "stop_workflow_recording" -> {
                AppLog.i("指令执行：结束录制并上传")
                com.family.videotel.wechat.WorkflowRecorder.stop(store)
            }
            else -> {
                AppLog.e("未知指令：$action")
                false
            }
        }
    } catch (e: Exception) {
        AppLog.e("指令执行异常：$action", e)
        false
    }
}
