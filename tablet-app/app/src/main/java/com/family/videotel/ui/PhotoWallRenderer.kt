package com.family.videotel.ui

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import coil.Coil
import coil.request.ImageRequest
import com.family.videotel.R
import com.family.videotel.data.LayoutAlbumItem
import com.family.videotel.data.LayoutGridItem
import java.io.File

/**
 * 照片墙渲染器（规则 §5）：数据源只有 photo_layout，零文字，交互目标 ≥96dp。
 * 纯视图构建，无状态；状态（变灰重拨）由 MainActivity 管理。
 */
class PhotoWallRenderer(
    private val context: Context,
    private val cacheDir: File,
    private val theme: String,
) {

    interface Callbacks {
        fun onDialPhotoClicked(item: LayoutGridItem, contactName: String)
        fun onAlbumPhotoClicked(albumItems: List<LayoutAlbumItem>, index: Int)
    }

    var callbacks: Callbacks? = null
    /** contactId → 备注名（拨打需要） */
    var contactNames: Map<Int, String> = emptyMap()

    // ---------- 配色 ----------

    fun bgColor(): Int = if (theme == "light") 0xFFF7F5F0.toInt() else 0xFF2B2018.toInt()

    // ---------- 拨打网格页 ----------

    /** 构建一个网格页：big 照片独占满页，否则等分网格（宽高为具体像素） */
    fun buildGridPage(items: List<LayoutGridItem>, pageWidth: Int, pageHeight: Int): LinearLayout {
        val page = buildEmptyGridPage()
        fillGridPage(page, items, pageWidth, pageHeight)
        return page
    }

    /** 空页骨架（ViewHolder 复用：创建一次，内容在 bind 时重建） */
    fun buildEmptyGridPage(): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        setBackgroundColor(bgColor())
    }

    /** 重建页内容（onBind 每次调用，保证页与位置一致） */
    fun fillGridPage(page: LinearLayout, items: List<LayoutGridItem>, pageWidth: Int, pageHeight: Int) {
        page.removeAllViews()
        val big = items.firstOrNull { it.big }
        if (big != null) {
            val cell = buildDialCell(big, contactNames[big.contactId] ?: "")
            page.addView(cell, LinearLayout.LayoutParams(pageWidth, pageHeight).apply {
                setMargins(dp(8), dp(8), dp(8), dp(8))
            })
        } else {
            page.addView(buildGrid(items, pageWidth, pageHeight))
        }
    }

    private fun buildGrid(items: List<LayoutGridItem>, w: Int, h: Int): GridLayout {
        val grid = GridLayout(context)
        if (items.isEmpty()) return grid  // 未配置时避免 rows=0 除零崩溃，渲染空页等 Setup/同步
        val sorted = items.sortedBy { it.sort }
        val cols = ceilSqrt(sorted.size)
        val rows = (sorted.size + cols - 1) / cols
        grid.apply {
            columnCount = cols
            rowCount = rows
        }
        val cellW = (w - dp(16)) / cols
        val cellH = (h - dp(16)) / rows
        for (item in sorted) {
            val lp = GridLayout.LayoutParams().apply {
                width = cellW - dp(8)
                height = cellH - dp(8)
                setMargins(dp(4), dp(4), dp(4), dp(4))
                columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1, 1f)
                rowSpec = GridLayout.spec(GridLayout.UNDEFINED, 1, 1f)
            }
            grid.addView(buildDialCell(item, contactNames[item.contactId] ?: ""), lp)
        }
        return grid
    }

    /** 拨打照片格子：图片 + 右上角绿色电话角标 + 底部联系人名条（点击即拨打）。网格页与自由画布（PhotoCanvas）共用 */
    fun buildDialCell(item: LayoutGridItem, contactName: String): FrameLayout {
        val cell = FrameLayout(context)
        // 图片加载完成前：格子半透明灰且【不可点击】——否则"看不见的照片"会在空白处被误触拨打
        var imageReady = false
        cell.setBackgroundColor(0x22888888)
        val img = ImageView(context).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            loadImage(File(cacheDir, item.file).absolutePath) { imageReady = true }
        }
        cell.addView(img, FrameLayout.LayoutParams(-1, -1))
        // 圆角白底（观感：照片卡片化）
        val badge = ImageView(context).apply {
            setImageResource(R.drawable.ic_call_badge)
        }
        cell.addView(
            badge,
            FrameLayout.LayoutParams(dp(64), dp(64), Gravity.TOP or Gravity.END).apply {
                setMargins(dp(6), dp(6), dp(6), dp(6))
            }
        )
        // 底部名字条：半透明黑底 + 白色粗体大字，点这张照片就是打给这个人；
        // 不同联系人用同一张图、或照片裁切看不清人像时，靠名字区分
        if (contactName.isNotBlank()) {
            val label = TextView(context).apply {
                text = contactName
                setTextColor(Color.WHITE)
                textSize = 22f
                setTypeface(Typeface.DEFAULT_BOLD, Typeface.BOLD)
                gravity = Gravity.CENTER
                includeFontPadding = false
                setBackgroundResource(R.drawable.dial_name_bar_bg)
            }
            cell.addView(label, FrameLayout.LayoutParams(-1, dp(52), Gravity.BOTTOM))
        }
        cell.minimumWidth = dp(96)
        cell.minimumHeight = dp(96)
        cell.tag = "photo_${item.photoId}"
        // 图片没加载出来（透明不可见）时点击一律忽略，杜绝空白处误触拨打
        cell.setOnClickListener { if (imageReady) callbacks?.onDialPhotoClicked(item, contactName) }
        return cell
    }

    // ---------- 相册带 ----------

    /** 相册带：全部相册照片按 (page, sort) 排列的横向条（点开全屏翻看） */
    fun buildAlbumStrip(album: List<LayoutAlbumItem>, heightPx: Int): HorizontalAlbumStrip {
        val strip = HorizontalAlbumStrip(context)
        strip.setBackgroundColor(bgColor())
        val sorted = album.sortedWith(compareBy({ it.page }, { it.sort }))
        for ((index, item) in sorted.withIndex()) {
            val img = ImageView(context).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                loadImage(File(cacheDir, item.file).absolutePath)
                background = GradientDrawable().apply {
                    cornerRadius = dp(12).toFloat()
                    setColor(0x22000000)
                }
            }
            img.setOnClickListener { callbacks?.onAlbumPhotoClicked(sorted, index) }
            strip.row.addView(
                img,
                LinearLayout.LayoutParams(heightPx, heightPx).apply {
                    setMargins(dp(6), dp(6), dp(6), dp(6))
                }
            )
        }
        return strip
    }

    // ---------- 工具 ----------

    private fun ImageView.loadImage(path: String, onLoaded: (() -> Unit)? = null) {
        val request = ImageRequest.Builder(context)
            .data(path)
            .crossfade(false)
            .target(this)
            .listener(
                onSuccess = { _, _ -> onLoaded?.invoke() },
                onError = { _, _ -> onLoaded?.invoke() },
            )
            .build()
        Coil.imageLoader(context).enqueue(request)
    }

    private fun dp(v: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), context.resources.displayMetrics).toInt()

    private fun ceilSqrt(n: Int): Int {
        var c = 1
        while (c * c < n) c++
        return c
    }

    /** 相册带容器（可横向滚动） */
    class HorizontalAlbumStrip(context: Context) : android.widget.HorizontalScrollView(context) {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp2(4), dp2(4), dp2(4), dp2(4))
        }

        init {
            addView(row, LayoutParams(-1, -2))
            isHorizontalScrollBarEnabled = false
        }

        private fun dp2(v: Int): Int =
            TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()
    }
}
