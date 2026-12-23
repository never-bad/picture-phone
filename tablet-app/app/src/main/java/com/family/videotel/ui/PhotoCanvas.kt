package com.family.videotel.ui

import android.content.Context
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.core.content.edit
import com.family.videotel.data.LayoutGridItem
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlin.math.ceil
import kotlin.math.hypot

/**
 * 自由拼贴画布（替代 PhotoPager 网格翻页）：所有拨打照片平铺在一张画布上，
 * 长按拖动挪位置、双指捏合改大小、点击仍拨打。
 *
 * 手势规则（老人防误触设计）：
 * - 单指点击 = 拨打（与原网格一致）；
 * - 单指长按 ≈1.5s 触发震动后进入拖动，拖动即移动照片（抬手落位并保存，绝不触发拨打）；
 * - 双指捏合 = 修改照片大小（随时可用，双指本身即是明确意图）；
 * - 未长按就滑动 = 视为无效触摸，不拨打不移动（防误触）。
 *
 * 布局持久化：本地 SharedPreferences 存归一化坐标（cx/cy 为画布宽高比例、
 * scale 相对默认格子的倍率），后端配置变更（version bump 重渲染）后仍可恢复；
 * 已删除的照片自动丢弃对应条目。归一化存储保证换分辨率/旋转不跑位。
 */
class PhotoCanvas @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : FrameLayout(context, attrs) {

    /** 单张照片的画布状态：cx/cy 为中心点占画布宽/高的比例（0..1），s 为缩放倍率 */
    @Serializable
    private data class Tile(
        val cx: Float,
        val cy: Float,
        val s: Float = 1f,
    )

    /** 画布可用高度比例：拨打区只占屏幕上部（下部留给相册带），拖动不允许越界 */
    var usableHeightFraction: Float = 1f

    /**
     * 整理模式（类安卓桌面长按空白处）：长按画布空白处进入，所有照片免长按直接拖动/缩放，
     * 点击照片不拨打；由宿主显示「完成」按钮退出。
     */
    var editMode = false
        set(value) {
            field = value
            onEditModeChanged?.invoke(value)
        }
    var onEditModeChanged: ((Boolean) -> Unit)? = null

    private val json = Json { ignoreUnknownKeys = true }
    private val prefs = context.getSharedPreferences("photo_canvas_layout", Context.MODE_PRIVATE)
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val vibrator = context.getSystemService(Vibrator::class.java)

    /** 震动反馈：失败静默（缺权限/不支持时绝不能把长按流程炸成闪退） */
    private fun haptic() {
        try {
            vibrator?.vibrate(
                VibrationEffect.createOneShot(40, VibrationEffect.DEFAULT_AMPLITUDE)
            )
        } catch (_: Exception) {
        }
    }

    /** photoId → 当前归一化状态（内存态，落盘在 prefs） */
    private val tiles = mutableMapOf<Int, Tile>()

    /**
     * 重建画布：items 为全部拨打照片（后端 photoLayout.grid 按 page+sort 展平），
     * cellFactory 复用 PhotoWallRenderer 的拨打格子（自带图片加载、角标与拨打回调）。
     * 默认位置沿用等分网格排布；用户拖过/缩过的照片按保存的布局恢复。
     */
    fun setTiles(items: List<LayoutGridItem>, cellFactory: (LayoutGridItem) -> FrameLayout) {
        removeAllViews()
        tiles.clear()
        tiles.putAll(loadSavedTiles())

        val w = width.coerceAtLeast(1)
        val h = height.coerceAtLeast(1)
        val usableH = (h * usableHeightFraction).toInt().coerceAtLeast(1)
        val sorted = items.sortedWith(compareBy({ it.page }, { it.sort }))
        if (sorted.isEmpty()) return

        // 默认等分网格（与原 PhotoWallRenderer.buildGrid 同口径）
        val cols = ceilSqrt(sorted.size)
        val rows = (sorted.size + cols - 1) / cols
        val cellW = (w - dp(16)) / cols
        val cellH = (usableH - dp(16)) / rows
        val minSide = dp(96)  // 规则 §5：交互目标 ≥96dp，缩放下限
        val maxW = (w * 0.95f).toInt()
        val maxH = (usableH * 0.95f).toInt()

        sorted.forEachIndexed { index, item ->
            val saved = tiles[item.photoId]
            val col = index % cols
            val row = index / cols
            // 归一化基准必须与 layoutTile/commitTile 一致：一律相对整屏高度 h。
            // 之前用 usableH 归一化、摆放时乘 h，导致第二行照片整体下坠叠进相册带。
            val defCx = ((col + 0.5f) * cellW + dp(8)) / w
            val defCy = ((row + 0.5f) * cellH + dp(8)) / h
            val baseW = (cellW - dp(8)).coerceAtLeast(minSide)
            val baseH = (cellH - dp(8)).coerceAtLeast(minSide)

            val tile = cellFactory(item)
            tile.isClickable = true
            attachTileGesture(tile, item.photoId, baseW, minSide, maxW, maxH)
            layoutTile(tile, saved?.cx ?: defCx, saved?.cy ?: defCy, saved?.s ?: 1f, baseW, baseH)
            addView(tile)
        }
        // 空白处长按进入整理模式（照片格子消费自己的触摸，不会传到这里）
        isClickable = true
        isLongClickable = true
        setOnLongClickListener {
            if (!editMode) {
                haptic()
                editMode = true
                true
            } else {
                false
            }
        }
    }

    // ---------- 摆放 ----------

    /** 按归一化中心点 + 缩放摆放照片（缩放直接改布局尺寸，保证拨打热区跟着变大） */
    private fun layoutTile(tile: FrameLayout, cx: Float, cy: Float, scale: Float, baseW: Int, baseH: Int) {
        val w = width.coerceAtLeast(1)
        val h = height.coerceAtLeast(1)
        val newW = (baseW * scale).toInt().coerceAtLeast(dp(96))
        val newH = (baseH * scale).toInt().coerceAtLeast(dp(96))
        tile.layoutParams = LayoutParams(newW, newH)
        tile.translationX = cx * w - newW / 2f
        tile.translationY = cy * h - newH / 2f
        tile.requestLayout()
    }

    /** 把拖动/缩放结果写回 tiles 并落盘 */
    private fun commitTile(photoId: Int, cx: Float, cy: Float, scale: Float) {
        tiles[photoId] = Tile(cx, cy, scale)
        val serializer = MapSerializer(Int.serializer(), Tile.serializer())
        prefs.edit { putString("tiles", json.encodeToString(serializer, tiles.toMap())) }
    }

    private fun loadSavedTiles(): Map<Int, Tile> = runCatching {
        val raw = prefs.getString("tiles", null) ?: return emptyMap()
        val serializer = MapSerializer(Int.serializer(), Tile.serializer())
        json.decodeFromString(serializer, raw)
    }.getOrDefault(emptyMap())

    // ---------- 手势 ----------

    private fun attachTileGesture(
        tile: FrameLayout,
        photoId: Int,
        baseW: Int,
        minSide: Int,
        maxW: Int,
        maxH: Int,
    ) {
        var downX = 0f
        var downY = 0f
        var startTx = 0f
        var startTy = 0f
        var longPressed = false
        var moved = false
        // 捏合：起点间距 + 起点尺寸（以布局尺寸为基准，不叠加历史 scale）
        var pinchStartDist = 0f
        var pinchStartW = 0
        var pinchStartH = 0
        var pinched = false
        var scale = 1f  // 当前相对基础尺寸的倍率（与落盘 s 一致）

        val haptic = Runnable {
            longPressed = true
            haptic()
            // 进入编辑：提到最上层 + 阴影悬浮，避免拖动时被别的照片盖住/看不清
            tile.bringToFront()
            tile.translationZ = dp(8).toFloat()
        }

        tile.setOnTouchListener { _, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = ev.x; downY = ev.y
                    startTx = tile.translationX; startTy = tile.translationY
                    longPressed = false; moved = false; pinched = false
                    scale = tile.layoutParams.width.toFloat() / baseW
                    if (editMode) {
                        // 整理模式：免长按，直接浮起进入拖动，松手落位
                        longPressed = true
                        tile.bringToFront()
                        tile.translationZ = dp(8).toFloat()
                    } else {
                        tile.postDelayed(haptic, 1500)
                    }
                }
                MotionEvent.ACTION_POINTER_DOWN -> {
                    if (ev.pointerCount >= 2) {
                        tile.removeCallbacks(haptic)
                        // 双指即明确意图：无论是否已长按，都进入缩放
                        longPressed = true
                        pinched = true
                        tile.bringToFront()
                        tile.translationZ = dp(8).toFloat()
                        pinchStartDist = pointerDist(ev)
                        pinchStartW = tile.layoutParams.width
                        pinchStartH = tile.layoutParams.height
                    }
                }
                MotionEvent.ACTION_MOVE -> {
                    if (ev.pointerCount >= 2 && pinched) {
                        val ratio = pointerDist(ev) / pinchStartDist.coerceAtLeast(1f)
                        val newW = (pinchStartW * ratio).toInt().coerceIn(minSide, maxW)
                        val newH = (pinchStartH * ratio).toInt().coerceIn(minSide, maxH)
                        // 缩放围绕照片中心进行，中心点不动
                        val cx = (tile.translationX + tile.layoutParams.width / 2f) / width.coerceAtLeast(1)
                        val cy = (tile.translationY + tile.layoutParams.height / 2f) / height.coerceAtLeast(1)
                        tile.layoutParams = LayoutParams(newW, newH)
                        tile.translationX = cx * width - newW / 2f
                        tile.translationY = cy * height - newH / 2f
                        tile.requestLayout()
                        scale = newW.toFloat() / baseW
                    } else if (longPressed) {
                        val dx = ev.x - downX
                        val dy = ev.y - downY
                        if (!moved && hypot(dx, dy) > touchSlop) moved = true
                        if (moved) {
                            // 拖动夹在画布可用区内，不允许跑到相册带下面
                            val halfW = tile.layoutParams.width / 2f
                            val halfH = tile.layoutParams.height / 2f
                            val usableH = height * usableHeightFraction
                            val newTx = (startTx + dx).coerceIn(-halfW, width - halfW)
                            val newTy = (startTy + dy).coerceIn(-halfH, usableH - halfH)
                            tile.translationX = newTx
                            tile.translationY = newTy
                        }
                    } else if (hypot(ev.x - downX, ev.y - downY) > touchSlop) {
                        // 未长按就滑走：只要滑过就不再算「干净单击」——绝不因按压滑动而拨打。
                        // 注意不取消长按定时：老人按压时手指常漂移，一旦取消长按就永远进不了编辑，
                        // 1.5 秒后仍会震动进入拖动（按压满 1.5 秒本身就是明确的编辑意图）。
                        moved = true
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    tile.removeCallbacks(haptic)
                    if (longPressed) {
                        // 拖动/缩放结束：归一化落位并保存，取消悬浮
                        val cx = (tile.translationX + tile.layoutParams.width / 2f) / width.coerceAtLeast(1)
                        val cy = (tile.translationY + tile.layoutParams.height / 2f) / height.coerceAtLeast(1)
                        commitTile(photoId, cx, cy, scale)
                        tile.translationZ = 0f
                    } else if (ev.actionMasked == MotionEvent.ACTION_UP && !moved && !editMode) {
                        // 干净的单击 → 拨打（整理模式下点击一律不拨打）
                        tile.performClick()
                    }
                    longPressed = false; moved = false; pinched = false
                }
            }
            true
        }
    }

    private fun pointerDist(ev: MotionEvent): Float =
        hypot(ev.getX(0) - ev.getX(1), ev.getY(0) - ev.getY(1))

    private fun ceilSqrt(n: Int): Int {
        var c = 1
        while (c * c < n) c++
        return c
    }

    private fun dp(v: Int): Int =
        (v * resources.displayMetrics.density).toInt()
}
