package com.family.videotel

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.family.videotel.data.DeviceConfig
import com.family.videotel.data.LayoutAlbumItem
import com.family.videotel.data.LayoutGridItem
import com.family.videotel.data.PhotoLayout
import com.family.videotel.ui.AlbumViewerActivity
import com.family.videotel.ui.PhotoCanvas
import com.family.videotel.ui.PhotoWallRenderer
import com.family.videotel.util.AppLog
import com.family.videotel.util.EventBus
import com.family.videotel.util.NetworkChecker
import kotlinx.serialization.json.Json
import java.util.Timer
import kotlin.concurrent.timerTask

/**
 * 照片墙（PRD REQ-VTEL-01）：上半部拨打网格（可翻页）+ 下半部相册带 + 右上角断网红点。
 * 兼作 HOME launcher；锁定状态下返回键不退出（详设 §7.4）。
 */
class MainActivity : AppCompatActivity(), EventBus.Listener, PhotoWallRenderer.Callbacks {

    private lateinit var root: FrameLayout
    private lateinit var canvas: PhotoCanvas
    private lateinit var offlineDot: ImageView
    private var albumHolder: FrameLayout? = null
    private var currentRenderer: PhotoWallRenderer? = null
    private var layout: PhotoLayout? = null
    private var theme = "dark"

    // 变灰重拨：photoId → 覆盖层，10s 自动恢复（PRD REQ-VTEL-06）
    private val grayOverlays = mutableMapOf<Int, FrameLayout>()

    // 误触中断由 CallEngine 的悬浮取消条承担；整理模式顶栏状态见下方 editBar
    private var grayTimer: Timer? = null

    private val json = Json { ignoreUnknownKeys = true }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_photo_wall)
        // 常亮保活（详设 §7.4）
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        root = findViewById(R.id.photoWallRoot)
        setupViews()
    }

    override fun onResume() {
        super.onResume()
        EventBus.register(this)
        // 首次进入时 root 尚未完成布局，等布局完成再量高度渲染
        root.post { render() }
    }

    override fun onPause() {
        EventBus.unregister(this)
        super.onPause()
    }

    // ---------- 视图骨架 ----------

    private fun setupViews() {
        canvas = PhotoCanvas(this)
        offlineDot = ImageView(this).apply {
            setImageResource(R.drawable.ic_offline_dot)
            visibility = View.GONE
        }
        root.addView(canvas, FrameLayout.LayoutParams(-1, -1))
        root.addView(
            offlineDot,
            FrameLayout.LayoutParams(dp(40), dp(40), Gravity.TOP or Gravity.END).apply {
                setMargins(dp(16), dp(16), dp(16), dp(16))
            }
        )
        setupExitGate()
        setupEditModeListener()
    }

    /** 隐藏调试出口：长按左上角 5s 进部署页（唯一人工退出通道，界面零提示零文字） */
    private fun setupExitGate() {
        val gate = View(this).apply { isClickable = true }
        val handler = Handler(mainLooper)
        val openSetup = Runnable {
            AppLog.i("调试出口触发，进入部署页")
            startActivity(
                Intent(this, com.family.videotel.keep.SetupActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            )
        }
        gate.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> handler.postDelayed(openSetup, 5_000)
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> handler.removeCallbacks(openSetup)
            }
            true
        }
        root.addView(gate, FrameLayout.LayoutParams(dp(150), dp(100)))
    }

    // ---------- 渲染 ----------

    private fun render() {
        val app = application as App
        val config = runCatching {
            json.decodeFromString(DeviceConfig.serializer(), app.store.lastConfig)
        }.getOrNull()

        layout = config?.photoLayout
        theme = config?.settings?.uiTheme ?: "dark"
        val contactNames = config?.contacts?.associate { it.contactId to it.name } ?: emptyMap()

        val r = PhotoWallRenderer(this, app.photoCache.dir, theme)
        r.callbacks = this
        r.contactNames = contactNames
        currentRenderer = r

        root.setBackgroundColor(r.bgColor())
        renderCanvas(r, contactNames)
        renderAlbum(r)
        updateOfflineDot()
    }

    /** 自由拼贴画布：全部拨打照片平铺，长按拖动挪位、双指捏合缩放、点击拨打（PhotoCanvas） */
    private fun renderCanvas(r: PhotoWallRenderer, contactNames: Map<Int, String>) {
        val items = layout?.grid
            ?.sortedWith(compareBy({ it.page }, { it.sort }))
            ?: emptyList()
        canvas.usableHeightFraction = 0.62f
        if (canvas.width <= 0) {
            // 首帧尚未完成布局：等布局好再量尺寸摆位
            canvas.post { renderCanvas(r, contactNames) }
            return
        }
        canvas.setTiles(items) { item ->
            r.buildDialCell(item, contactNames[item.contactId] ?: "")
        }
    }

    private fun renderAlbum(r: PhotoWallRenderer) {
        albumHolder?.let { root.removeView(it) }
        val album = layout?.album ?: emptyList()
        val stripHeight = (root.height * 0.34f).toInt().coerceAtLeast(dp(120))
        // 容器必须透明：它全屏叠在拨打网格之上，不透明会把照片墙整墙盖住
        val holder = FrameLayout(this)
        holder.addView(r.buildAlbumStrip(album, stripHeight - dp(16)),
            FrameLayout.LayoutParams(-1, stripHeight, Gravity.BOTTOM))
        // 插在断网红点之下（offlineDot 是最后一个 child）
        root.addView(holder, (root.childCount - 1).coerceAtLeast(0),
            FrameLayout.LayoutParams(-1, -1))
        albumHolder = holder
    }

    // ---------- 交互回调 ----------

    override fun onDialPhotoClicked(item: LayoutGridItem, contactName: String) {
        val engine = (application as App).engine ?: return
        // 整理模式下点击照片一律不拨打
        if (canvas.editMode) return
        AppLog.i("点照片拨打：photo=${item.photoId} $contactName")
        // 立即拨打；误触中断靠引擎的悬浮取消条（全程悬停，随时可点）
        engine.startCall(item.contactId ?: -1, contactName, item.photoId)
    }

    // ---------- 整理模式（长按画布空白处进入，类安卓桌面） ----------

    private var editBar: View? = null

    private fun setupEditModeListener() {
        canvas.onEditModeChanged = { active ->
            runOnUiThread { if (active) showEditBar() else hideEditBar() }
        }
    }

    /** 整理模式顶栏：提示文案 + 「设为默认」「重置」「完成」按钮 */
    private fun showEditBar() {
        hideEditBar()
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(0xE6263238.toInt())
            setPadding(dp(24), 0, dp(16), 0)
        }
        row.addView(
            TextView(this).apply {
                text = "整理模式：拖动挪位置 · 双指捏合改大小 · 拖角把手改形状"
                setTextColor(0xFFFFFFFF.toInt())
                textSize = 20f
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
            }
        )
        fun barButton(label: String, bg: Int, onClick: () -> Unit) =
            TextView(this).apply {
                text = label
                setTextColor(0xFFFFFFFF.toInt())
                textSize = 20f
                setTypeface(Typeface.DEFAULT_BOLD, Typeface.BOLD)
                gravity = Gravity.CENTER
                setBackgroundColor(bg)
                setPadding(dp(22), dp(10), dp(22), dp(10))
                layoutParams = LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(14) }
                setOnClickListener { onClick() }
            }
        // 设为默认：记住当前排版，之后「重置」就回到这里
        row.addView(barButton("设为默认", 0xFF1E88E5.toInt()) {
            canvas.saveLayoutAsDefault()
            Toast.makeText(this, "已保存为默认排版", Toast.LENGTH_SHORT).show()
        })
        // 重置：恢复到默认排版（没保存过默认则回到自动网格）
        row.addView(barButton("重置", 0xFFFB8C00.toInt()) {
            canvas.resetToDefaultLayout()
            Toast.makeText(this, "已恢复默认排版", Toast.LENGTH_SHORT).show()
        })
        row.addView(
            TextView(this).apply {
                text = "完成"
                setTextColor(0xFFFFFFFF.toInt())
                textSize = 22f
                setTypeface(Typeface.DEFAULT_BOLD, Typeface.BOLD)
                gravity = Gravity.CENTER
                setBackgroundColor(0xFF4CAF50.toInt())
                setPadding(dp(28), dp(10), dp(28), dp(10))
                setOnClickListener { canvas.editMode = false }
            }
        )
        editBar = row
        root.addView(row, FrameLayout.LayoutParams(-1, dp(72), Gravity.TOP))
    }

    private fun hideEditBar() {
        editBar?.let { root.removeView(it) }
        editBar = null
    }

    override fun onAlbumPhotoClicked(albumItems: List<LayoutAlbumItem>, index: Int) {
        AlbumViewerActivity.start(this, albumItems.map { it.file }, index)
    }

    override fun onConfigChanged() {
        runOnUiThread { root.post { render() } }
    }

    override fun onDialRequested(contactId: Int, contactName: String, photoId: Int) = Unit

    override fun onDialFailed(photoId: Int) {
        runOnUiThread { grayPhoto(photoId) }
    }

    override fun onNetworkChanged(online: Boolean) {
        runOnUiThread { updateOfflineDot() }
    }

    private fun updateOfflineDot() {
        offlineDot.visibility =
            if (NetworkChecker.isOnline(this)) View.GONE else View.VISIBLE
    }

    // ---------- 变灰重拨（PRD REQ-VTEL-06） ----------

    /** 拨打失败：对应照片加灰色覆盖层 + 重拨图标，10s 自动恢复 */
    private fun grayPhoto(photoId: Int) {
        if (photoId <= 0) return
        clearGray()
        val cell = findPhotoCell(photoId) ?: return
        val overlay = FrameLayout(this).apply {
            setBackgroundColor(0x8A6E6E6E.toInt())
        }
        val redial = ImageView(this).apply { setImageResource(R.drawable.ic_redial) }
        overlay.addView(redial, FrameLayout.LayoutParams(dp(120), dp(120), Gravity.CENTER))
        cell.addView(overlay, FrameLayout.LayoutParams(-1, -1))
        grayOverlays[photoId] = overlay
        grayTimer?.cancel()
        grayTimer = Timer()
        grayTimer?.schedule(timerTask { runOnUiThread { clearGray() } }, 10_000)
    }

    /** 在当前渲染树中找带 photoId 标记的照片格子 */
    private fun findPhotoCell(photoId: Int): FrameLayout? {
        for (i in 0 until canvas.childCount) {
            val found = (canvas.getChildAt(i) as? ViewGroup)?.findViewWithTag<View?>("photo_$photoId")
            if (found is FrameLayout) return found
        }
        return null
    }

    private fun clearGray() {
        grayOverlays.values.forEach { (it.parent as? FrameLayout)?.removeView(it) }
        grayOverlays.clear()
    }

    // ---------- 锁定（详设 §7.4） ----------

    @Deprecated("Deprecated in Java")
    @SuppressLint("MissingSuperCall")
    override fun onBackPressed() {
        // 照片墙永久拦截返回键（驻留平板）：唯一人工出口是左上角 5s 长按进部署页
        AppLog.d("返回键被拦截")
    }

    private fun dp(v: Int): Int =
        (v * resources.displayMetrics.density).toInt()
}
