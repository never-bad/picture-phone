package com.family.videotel.ui

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.AttributeSet
import android.view.Gravity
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
import kotlin.math.hypot

/**
 * 自由拼贴画布（替代 PhotoPager 网格翻页）：所有拨打照片平铺在一张画布上，
 * 长按拖动挪位置、双指捏合改大小、整理模式拖角把手改形状、点击仍拨打。
 *
 * 手势规则（老人防误触设计）：
 * - 单指点击 = 拨打（与原网格一致）；
 * - 单指长按 ≈1.5s 触发震动后进入拖动，拖动即移动照片（抬手落位并保存，绝不触发拨打）；
 * - 双指捏合 = 等比改大小（随时可用，双指本身即是明确意图）；
 * - 整理模式（长按空白处进入）：免长按直接拖动，拖照片右下角把手 = 任意改宽高形状；
 * - 未长按就滑动 = 视为无效触摸，不拨打不移动（防误触）。
 *
 * 渲染性能（防频闪）：手势全程只改 translationX/Y 与 scaleX/scaleY（属性动画通道，
 * 不触发测量布局），抬手才提交一次真实 LayoutParams——布局树在拖动/缩放期间零 churn。
 * 也不用 translationZ 阴影（MIUI 低端机阴影重绘会闪）。
 *
 * 布局持久化：本地 SharedPreferences 存归一化数据（cx/cy 中心点占画布宽高比例，
 * w/h 为宽高占画布宽高比例；旧版仅有等比倍率 s，读取时兼容换算），
 * 后端配置变更（version bump 重渲染）后仍可恢复；已删除的照片自动丢弃对应条目。
 *
 * 边界锁定：拖动/捏合/改形状全程钳制，照片任何时刻都完整落在画面可用区内
 * （不出屏幕、不压相册带），恢复旧布局时同样钳制。
 *
 * 默认排版：整理模式中可「设为默认」保存当前排版；「重置」恢复到该默认
 * （从未保存过默认时，重置 = 清空用户调整回到自动等分网格）。
 */
class PhotoCanvas @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : FrameLayout(context, attrs) {

    /** 单张照片的画布状态：cx/cy 中心占画布宽高比例；w/h 宽高占画布宽高比例；s 为旧版等比倍率（兼容读取） */
    @Serializable
    private data class Tile(
        val cx: Float,
        val cy: Float,
        val s: Float? = null,
        val w: Float? = null,
        val h: Float? = null,
    )

    private enum class GestureMode { NONE, DRAG, PINCH, RESIZE }

    /** 画布可用高度比例：拨打区只占屏幕上部（下部留给相册带），拖动不允许越界 */
    var usableHeightFraction: Float = 1f

    /**
     * 整理模式（类安卓桌面长按空白处）：长按画布空白处进入，所有照片免长按直接拖动/缩放，
     * 拖右下角把手改形状，点击照片不拨打；由宿主显示「完成」按钮退出。
     */
    var editMode = false
        set(value) {
            field = value
            tileHandles.forEach { it.visibility = if (value) VISIBLE else GONE }
            onEditModeChanged?.invoke(value)
        }
    var onEditModeChanged: ((Boolean) -> Unit)? = null

    private val json = Json { ignoreUnknownKeys = true }
    private val prefs = context.getSharedPreferences("photo_canvas_layout", Context.MODE_PRIVATE)
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val vibrator = context.getSystemService(Vibrator::class.java)
    private val handleZone = dp(56)   // 右下角形状把手热区
    private val handleSize = dp(40)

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
    private val tileHandles = mutableListOf<View>()
    private val tileViews = mutableMapOf<Int, FrameLayout>()

    /**
     * 重建画布：items 为全部拨打照片（后端 photoLayout.grid 按 page+sort 展平），
     * cellFactory 复用 PhotoWallRenderer 的拨打格子（自带图片加载、角标与拨打回调）。
     * 默认位置沿用等分网格排布；用户拖过/缩过的照片按保存的布局恢复。
     */
    fun setTiles(items: List<LayoutGridItem>, cellFactory: (LayoutGridItem) -> FrameLayout) {
        removeAllViews()
        tileHandles.clear()
        tileViews.clear()
        tiles.clear()
        gridDefaults.clear()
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
            val col = index % cols
            val row = index / cols
            // 归一化基准与 commitTile 一致：cy 相对整屏高 h。
            val defCx = ((col + 0.5f) * cellW + dp(8)) / w
            val defCy = ((row + 0.5f) * cellH + dp(8)) / h
            val baseW = (cellW - dp(8)).coerceAtLeast(minSide)
            val baseH = (cellH - dp(8)).coerceAtLeast(minSide)
            // 记录自动网格默认位：重置排版时没有保存记录的照片恢复到这里
            gridDefaults[item.photoId] = GridDefault(defCx, defCy, baseW, baseH)

            // 恢复尺寸与位置（统一走 resolvePlacement：含边界钳制，照片永远完整落在画面内）
            val p = resolvePlacement(tiles[item.photoId], defCx, defCy, baseW, baseH, w, h, usableH)

            val tile = cellFactory(item)
            tile.isClickable = true

            // 形状把手：右下角圆点，仅整理模式可见，拖动 = 任意改宽高
            val handle = View(context).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(0xB3FFFFFF.toInt())
                    setStroke(dp(2), 0xFF3C8B4E.toInt())
                }
                visibility = if (editMode) VISIBLE else GONE
            }
            tile.addView(
                handle,
                LayoutParams(handleSize, handleSize, Gravity.BOTTOM or Gravity.END)
                    .apply { setMargins(0, 0, dp(6), dp(6)) }
            )
            tileHandles.add(handle)

            attachTileGesture(tile, item.photoId, baseW, minSide, maxW, maxH)
            tile.layoutParams = LayoutParams(p.w, p.h)
            tile.translationX = p.tx
            tile.translationY = p.ty
            tileViews[item.photoId] = tile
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

    // ---------- 持久化 ----------

    /** 自动网格默认位（重置排版时，没有保存记录的照片恢复到这里） */
    private data class GridDefault(val cx: Float, val cy: Float, val baseW: Int, val baseH: Int)

    /** 解析后的最终落位：像素尺寸 + 左上角像素坐标（已钳制在画面内） */
    private data class Placement(val w: Int, val h: Int, val tx: Float, val ty: Float)

    private val gridDefaults = mutableMapOf<Int, GridDefault>()

    /**
     * 统一落位计算（恢复渲染 / 重置排版共用）：
     * 尺寸优先新版 w/h（任意形状），兼容旧版等比 s；
     * 位置按中心点换算后钳制在画面内（边界锁定：照片永远完整落在拨打区内）。
     */
    private fun resolvePlacement(
        saved: Tile?,
        defCx: Float,
        defCy: Float,
        baseW: Int,
        baseH: Int,
        w: Int,
        h: Int,
        usableH: Int,
    ): Placement {
        val minSide = dp(96)
        val maxW = (w * 0.95f).toInt()
        val maxH = (usableH * 0.95f).toInt()
        val nw = when {
            saved?.w != null -> (saved.w * w).toInt().coerceIn(minSide, maxW)
            saved?.s != null -> (baseW * saved.s).toInt().coerceIn(minSide, maxW)
            else -> baseW
        }
        val nh = when {
            saved?.h != null -> (saved.h * h).toInt().coerceIn(minSide, maxH)
            saved?.s != null -> (baseH * saved.s).toInt().coerceIn(minSide, maxH)
            else -> baseH
        }
        val tx = ((saved?.cx ?: defCx) * w - nw / 2f).coerceIn(0f, (w - nw).toFloat().coerceAtLeast(0f))
        val ty = ((saved?.cy ?: defCy) * h - nh / 2f).coerceIn(0f, (usableH - nh).toFloat().coerceAtLeast(0f))
        return Placement(nw, nh, tx, ty)
    }

    // ---------- 默认排版 ----------

    /**
     * 把当前排版保存为默认：之后点「重置」就恢复到这里。
     * 只保存用户动过的照片（tiles 语义与常规持久化一致），没动过的恢复时落回自动网格。
     */
    fun saveLayoutAsDefault() {
        val serializer = MapSerializer(Int.serializer(), Tile.serializer())
        prefs.edit { putString("default_tiles", json.encodeToString(serializer, tiles.toMap())) }
    }

    /**
     * 重置排版：恢复到「设为默认」保存过的布局；
     * 从未保存过默认排版时，清空用户记录回到自动等分网格。
     */
    fun resetToDefaultLayout() {
        tiles.clear()
        tiles.putAll(loadSavedTiles("default_tiles"))
        saveTiles()
        applyTiles()
    }

    /** 把 tiles 内存态实时套到已渲染的格子上（重置排版用，不必整墙重渲染） */
    private fun applyTiles() {
        val w = width.coerceAtLeast(1)
        val h = height.coerceAtLeast(1)
        val usableH = (h * usableHeightFraction).toInt().coerceAtLeast(1)
        for ((photoId, view) in tileViews) {
            val def = gridDefaults[photoId] ?: continue
            val p = resolvePlacement(tiles[photoId], def.cx, def.cy, def.baseW, def.baseH, w, h, usableH)
            view.pivotX = p.w / 2f
            view.pivotY = p.h / 2f
            view.scaleX = 1f
            view.scaleY = 1f
            view.layoutParams = LayoutParams(p.w, p.h)
            view.translationX = p.tx
            view.translationY = p.ty
        }
        requestLayout()
    }

    /** 把拖动/缩放/变形结果写回 tiles 并落盘（w/h 归一化到画布宽高） */
    private fun commitTile(photoId: Int, cx: Float, cy: Float, wNorm: Float, hNorm: Float) {
        tiles[photoId] = Tile(cx, cy, w = wNorm, h = hNorm)
        saveTiles()
    }

    private fun saveTiles() {
        val serializer = MapSerializer(Int.serializer(), Tile.serializer())
        prefs.edit { putString("tiles", json.encodeToString(serializer, tiles.toMap())) }
    }

    /**
     * 落位后自动防重叠：若与任何照片距离小于安全间距，就在画布里网格扫描
     * 「离落点最近的空位」把这张照片挪过去——只动被拖的照片，别的照片永不位移，
     * 无连锁反应无死锁。找不到空位（画布太挤）就保持原地不折腾。
     */
    private fun separateFromOthers(photoId: Int) {
        val view = tileViews[photoId] ?: return
        if (tileViews.size < 2) return
        val w = width.coerceAtLeast(1)
        val h = height.coerceAtLeast(1)
        val usableH = (h * usableHeightFraction).toInt()
        val spacing = dp(10)
        val step = dp(16)
        val vw = view.layoutParams.width
        val vh = view.layoutParams.height
        val desX = view.translationX
        val desY = view.translationY

        fun free(x: Float, y: Float): Boolean {
            if (x < 0 || y < 0 || x + vw > w || y + vh > usableH) return false
            for ((_, o) in tileViews) {
                if (o === view) continue
                val ol = o.translationX - spacing
                val ot = o.translationY - spacing
                val orr = o.translationX + o.layoutParams.width + spacing
                val ob = o.translationY + o.layoutParams.height + spacing
                if (x + vw > ol && x < orr && y + vh > ot && y < ob) return false
            }
            return true
        }

        // 落点本身合法（不压人不越界）就不折腾
        if (free(desX, desY)) return

        var bestX = 0f
        var bestY = 0f
        var bestDist = Float.MAX_VALUE
        var found = false
        var x = 0f
        while (x + vw <= w) {
            var y = 0f
            while (y + vh <= usableH) {
                if (free(x, y)) {
                    val d = (x - desX) * (x - desX) + (y - desY) * (y - desY)
                    if (d < bestDist) {
                        bestDist = d
                        bestX = x; bestY = y
                        found = true
                    }
                }
                y += step
            }
            x += step
        }
        if (found) {
            view.translationX = bestX
            view.translationY = bestY
            commitTile(
                photoId,
                (bestX + vw / 2f) / w,
                (bestY + vh / 2f) / h,
                vw.toFloat() / w,
                vh.toFloat() / h,
            )
        }
    }

    private fun loadSavedTiles(key: String = "tiles"): Map<Int, Tile> = runCatching {
        val raw = prefs.getString(key, null) ?: return emptyMap()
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
        var mode = GestureMode.NONE
        var downRawX = 0f
        var downRawY = 0f
        var downX = 0f
        var downY = 0f
        var startTx = 0f
        var startTy = 0f
        var startW = 0
        var startH = 0
        var longPressed = false
        var moved = false
        // 捏合：起点间距
        var pinchStartDist = 0f
        var pinchCenterX = 0f   // 捏合期间固定的中心（画布像素）
        var pinchCenterY = 0f
        var curW = 0            // 手势过程中的目标尺寸（真实像素）
        var curH = 0

        val engage = {
            longPressed = true
            mode = GestureMode.DRAG
            haptic()
            tile.bringToFront()
        }

        val haptic = Runnable { engage() }

        /** 手势结束时按几何结果提交真实布局（唯一一次 requestLayout），复位变换 */
        val finalize = {
            val w = width.coerceAtLeast(1)
            val h = height.coerceAtLeast(1)
            curW = curW.coerceIn(minSide, maxW)
            curH = curH.coerceIn(minSide, maxH)
            // 边界锁定：整张照片必须完整落在画面可用区内（不超出屏幕、不压相册带）
            val usableH = h * usableHeightFraction
            val tx = tile.translationX.coerceIn(0f, (w - curW).toFloat().coerceAtLeast(0f))
            val ty = tile.translationY.coerceIn(0f, (usableH - curH).coerceAtLeast(0f))
            val cx = (tx + curW / 2f) / w
            val cy = (ty + curH / 2f) / h
            tile.pivotX = tile.layoutParams.width / 2f
            tile.pivotY = tile.layoutParams.height / 2f
            tile.scaleX = 1f
            tile.scaleY = 1f
            tile.layoutParams = LayoutParams(curW, curH)
            tile.translationX = cx * w - curW / 2f
            tile.translationY = cy * h - curH / 2f
            tile.requestLayout()
            commitTile(photoId, cx, cy, curW.toFloat() / w, curH.toFloat() / h)
            // 落位后自动防重叠：与别的照片太近/压上就沿最短方向弹开再落盘
            separateFromOthers(photoId)
        }

        tile.setOnTouchListener { _, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = ev.x; downY = ev.y
                    downRawX = ev.rawX; downRawY = ev.rawY
                    startTx = tile.translationX; startTy = tile.translationY
                    startW = tile.layoutParams.width
                    startH = tile.layoutParams.height
                    curW = startW   // 所有手势都要带起始尺寸：拖动抬手提交时用，漏了会被钳成最小格
                    curH = startH
                    longPressed = false; moved = false
                    tile.pivotX = startW / 2f
                    tile.pivotY = startH / 2f
                    if (editMode && ev.x >= startW - handleZone && ev.y >= startH - handleZone) {
                        // 整理模式抓到形状把手：左上角锚定，拖动 = 任意改宽高
                        mode = GestureMode.RESIZE
                        tile.pivotX = 0f
                        tile.pivotY = 0f
                        tile.bringToFront()
                    } else if (editMode) {
                        // 整理模式：免长按，直接浮起进入拖动，松手落位
                        mode = GestureMode.DRAG
                        longPressed = true
                        tile.bringToFront()
                    } else {
                        mode = GestureMode.NONE
                        tile.postDelayed(haptic, 1500)
                    }
                }
                MotionEvent.ACTION_POINTER_DOWN -> {
                    if (ev.pointerCount >= 2) {
                        tile.removeCallbacks(haptic)
                        // 双指即明确意图：无论是否已长按，都进入等比缩放
                        mode = GestureMode.PINCH
                        longPressed = true
                        moved = false
                        tile.bringToFront()
                        pinchStartDist = pointerDist(ev)
                        // 缩放围绕当前中心进行（像素），中心点不动
                        pinchCenterX = tile.translationX + tile.layoutParams.width / 2f
                        pinchCenterY = tile.translationY + tile.layoutParams.height / 2f
                        curW = tile.layoutParams.width
                        curH = tile.layoutParams.height
                    }
                }
                MotionEvent.ACTION_MOVE -> {
                    when (mode) {
                        GestureMode.RESIZE -> {
                            // 拖角把手：宽高独立跟随手指（raw 坐标不受 scale 影响），
                            // 同时钳制在画面内：左上角锚定，宽高不得越过右/下边界
                            val dx = ev.rawX - downRawX
                            val dy = ev.rawY - downRawY
                            if (!moved && hypot(dx, dy) > touchSlop) moved = true
                            if (moved) {
                                val maxWNow = (width - tile.translationX).toInt().coerceAtLeast(minSide)
                                val maxHNow = (height * usableHeightFraction - tile.translationY)
                                    .toInt().coerceAtLeast(minSide)
                                curW = (startW + dx).toInt().coerceIn(minSide, maxW).coerceAtMost(maxWNow)
                                curH = (startH + dy).toInt().coerceIn(minSide, maxH).coerceAtMost(maxHNow)
                                // 预览走 scale 变换，零 requestLayout
                                tile.scaleX = curW.toFloat() / startW
                                tile.scaleY = curH.toFloat() / startH
                            }
                        }
                        GestureMode.PINCH -> {
                            val ratio = pointerDist(ev) / pinchStartDist.coerceAtLeast(1f)
                            curW = (startW * ratio).toInt().coerceIn(minSide, maxW)
                            curH = (startH * ratio).toInt().coerceIn(minSide, maxH)
                            tile.scaleX = curW.toFloat() / tile.layoutParams.width
                            tile.scaleY = curH.toFloat() / tile.layoutParams.height
                            // 缩放围绕中心，但中心实时钳制：放大后的照片不得越出画面（边界锁定）
                            val vw = tile.layoutParams.width.toFloat()
                            val vh = tile.layoutParams.height.toFloat()
                            val halfW = vw * tile.scaleX / 2f
                            val halfH = vh * tile.scaleY / 2f
                            val usableH = height * usableHeightFraction
                            val cx = tile.translationX + vw / 2f
                            val cy = tile.translationY + vh / 2f
                            tile.translationX =
                                cx.coerceIn(halfW, (width - halfW).coerceAtLeast(halfW)) - vw / 2f
                            tile.translationY =
                                cy.coerceIn(halfH, (usableH - halfH).coerceAtLeast(halfH)) - vh / 2f
                        }
                        GestureMode.DRAG -> {
                            // 必须用屏幕绝对坐标（raw）：ev.x 是视图本地坐标，而照片本身在移动，
                            // 本地坐标系跟着照片动会造成「追自己影子」的来回震荡（频闪）
                            val dx = ev.rawX - downRawX
                            val dy = ev.rawY - downRawY
                            if (!moved && hypot(dx, dy) > touchSlop) moved = true
                            if (moved) {
                                // 拖动全程钳制：整张照片完整落在画面可用区内（边界锁定，不压相册带）
                                val vw = tile.layoutParams.width.toFloat()
                                val vh = tile.layoutParams.height.toFloat()
                                val usableH = height * usableHeightFraction
                                tile.translationX =
                                    (startTx + dx).coerceIn(0f, (width - vw).coerceAtLeast(0f))
                                tile.translationY =
                                    (startTy + dy).coerceIn(0f, (usableH - vh).coerceAtLeast(0f))
                            }
                        }
                        GestureMode.NONE -> {
                            // 未长按就滑走：只要滑过就不再算「干净单击」——绝不因按压滑动而拨打。
                            // 注意不取消长按定时：老人按压时手指常漂移，一旦取消长按就永远进不了编辑，
                            // 1.5 秒后仍会震动进入拖动（按压满 1.5 秒本身就是明确的编辑意图）。
                            if (hypot(ev.x - downX, ev.y - downY) > touchSlop) moved = true
                        }
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    tile.removeCallbacks(haptic)
                    val isUp = ev.actionMasked == MotionEvent.ACTION_UP
                    when {
                        longPressed || mode == GestureMode.RESIZE -> finalize()
                        isUp && !moved && !editMode && mode == GestureMode.NONE ->
                            // 干净的单击 → 拨打（整理模式下点击一律不拨打）
                            tile.performClick()
                    }
                    mode = GestureMode.NONE
                    longPressed = false; moved = false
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
