package com.family.videotel

import android.annotation.SuppressLint
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.family.videotel.data.DeviceConfig
import com.family.videotel.data.LayoutAlbumItem
import com.family.videotel.data.LayoutGridItem
import com.family.videotel.data.PhotoLayout
import com.family.videotel.ui.AlbumViewerActivity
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
    private lateinit var pager: ViewPager2
    private lateinit var offlineDot: ImageView
    private var albumHolder: FrameLayout? = null
    private var layout: PhotoLayout? = null
    private var theme = "dark"

    // 变灰重拨：photoId → 覆盖层，10s 自动恢复（PRD REQ-VTEL-06）
    private val grayOverlays = mutableMapOf<Int, FrameLayout>()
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
        pager = ViewPager2(this)
        offlineDot = ImageView(this).apply {
            setImageResource(R.drawable.ic_offline_dot)
            visibility = View.GONE
        }
        root.addView(pager, FrameLayout.LayoutParams(-1, -1))
        root.addView(
            offlineDot,
            FrameLayout.LayoutParams(dp(40), dp(40), Gravity.TOP or Gravity.END).apply {
                setMargins(dp(16), dp(16), dp(16), dp(16))
            }
        )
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

        root.setBackgroundColor(r.bgColor())
        renderPages(r)
        renderAlbum(r)
        updateOfflineDot()
    }

    private fun renderPages(r: PhotoWallRenderer) {
        val gridPages = layout?.grid?.groupBy { it.page }?.toSortedMap() ?: sortedMapOf()
        val pages: List<List<LayoutGridItem>> =
            if (gridPages.isEmpty()) listOf(emptyList()) else gridPages.values.toList()
        // 上半区 62%：拨打网格（详设 §7.5）；宽高取具体像素供网格均分
        val pageWidth = root.width.coerceAtLeast(dp(400))
        val pageHeight = (root.height * 0.62f).toInt().coerceAtLeast(dp(200))
        pager.adapter = object : RecyclerView.Adapter<PageHolder>() {
            override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
                PageHolder(r.buildGridPage(pages[viewType], pageWidth, pageHeight))

            override fun getItemCount() = pages.size
            override fun getItemViewType(position: Int) = position
            override fun onBindViewHolder(holder: PageHolder, position: Int) = Unit
        }
    }

    private fun renderAlbum(r: PhotoWallRenderer) {
        albumHolder?.let { root.removeView(it) }
        val album = layout?.album ?: emptyList()
        val stripHeight = (root.height * 0.34f).toInt().coerceAtLeast(dp(120))
        val holder = FrameLayout(this).apply { setBackgroundColor(r.bgColor()) }
        holder.addView(r.buildAlbumStrip(album, stripHeight - dp(16)),
            FrameLayout.LayoutParams(-1, stripHeight, Gravity.BOTTOM))
        // 插在断网红点之下（offlineDot 是最后一个 child）
        root.addView(holder, (root.childCount - 1).coerceAtLeast(0),
            FrameLayout.LayoutParams(-1, -1))
        albumHolder = holder
    }

    private class PageHolder(val view: View) : RecyclerView.ViewHolder(view)

    // ---------- 交互回调 ----------

    override fun onDialPhotoClicked(item: LayoutGridItem, contactName: String) {
        val engine = (application as App).engine ?: return
        AppLog.i("点照片拨打：photo=${item.photoId} $contactName")
        engine.startCall(item.contactId ?: -1, contactName, item.photoId)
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
        for (i in 0 until pager.childCount) {
            val found = (pager.getChildAt(i) as? ViewGroup)?.findViewWithTag<View?>("photo_$photoId")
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
        // 锁定状态下误触返回不退出照片墙；仅远程 exit_lock 后临时解除（PRD REQ-VTEL-24）
        val app = application as App
        if (app.store.lockEnabled) {
            AppLog.d("锁定状态，返回键被拦截")
            return
        }
        moveTaskToBack(true)
    }

    private fun dp(v: Int): Int =
        (v * resources.displayMetrics.density).toInt()
}
