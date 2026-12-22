package com.family.videotel.keep

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.family.videotel.App
import com.family.videotel.R
import com.family.videotel.MainActivity
import com.family.videotel.util.AppLog

/**
 * 部署引导页（首次运行无服务端地址时出现）：
 * 填服务端地址 → 保存 → 回照片墙；老人日常不会见到本页（零文字约束只针对老人界面）。
 */
class SetupActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_setup)

        val app = application as App
        val input = findViewById<EditText>(R.id.serverUrlInput)
        val deviceIdView = findViewById<TextView>(R.id.deviceIdView)
        findViewById<Button>(R.id.saveBtn).setOnClickListener {
            val url = input.text.toString().trim()
            if (!url.startsWith("http://") && !url.startsWith("https://")) {
                Toast.makeText(this, R.string.setup_invalid_url, Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            app.store.serverUrl = url
            AppLog.i("服务端地址已保存：$url")
            // 保存后立即触发一次同步（注册 + 首次拉配置）
            android.os.Handler(mainLooper).postDelayed({
                startActivity(Intent(this, MainActivity::class.java))
                finish()
            }, 300)
        }
        // 设备编号展示（子女设备页排查用）
        app.store.deviceId?.let { deviceIdView.text = "${getString(R.string.setup_device_id)}：$it" }

        // 调试退出按钮（唯一合法退出通道；常驻守护会在退出后停掉）
        val exitBtn = Button(this)
        exitBtn.text = getString(R.string.setup_exit_app)
        exitBtn.setOnClickListener {
            AppLog.i("调试退出应用")
            com.family.videotel.keep.KeepAliveService.guardEnabled = false
            stopService(Intent(this, com.family.videotel.keep.KeepAliveService::class.java))
            finishAffinity()
            android.os.Process.killProcess(android.os.Process.myPid())
        }
        (findViewById<Button>(R.id.saveBtn).parent as android.view.ViewGroup).addView(exitBtn).let {
            exitBtn.layoutParams = android.widget.LinearLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                (56 * resources.displayMetrics.density).toInt()
            ).apply { topMargin = (12 * resources.displayMetrics.density).toInt() }
        }
    }

    // 引导页是唯一允许返回退出的场景（锁定状态不拦截）
    override fun onBackPressed() {
        super.onBackPressed()
    }
}
