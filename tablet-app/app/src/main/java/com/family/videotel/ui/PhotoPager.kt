package com.family.videotel.ui

import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import kotlin.math.abs

/**
 * 极简水平分页容器（替代 ViewPager2）：仅承载「当前页」一张视图，左右滑动切页。
 *
 * 背景：ViewPager2 内部 RecyclerView 在 attach 子 View 时强校验
 * "Pages must fill the whole ViewPager2 (use match_parent)"，
 * 在「切微信 → guard 拉回 → onResume 反复 render → notifyDataSetChanged」竞态下
 * 仍会偶发崩溃。本容器不依赖 RecyclerView 及该校验，从根上消除此类崩溃。
 *
 * 老人端零文字约束：无页码/指示器；横向滑动阈值识别后才拦截，避免误伤照片点击。
 */
class PhotoPager @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : FrameLayout(context, attrs) {

    /** 由外部提供指定页的视图（应为 MATCH_PARENT） */
    var pageFactory: ((Int) -> View)? = null

    var pageCount: Int = 1
        set(value) {
            field = value.coerceAtLeast(1)
            if (currentPage >= field) currentPage = field - 1
        }

    var currentPage: Int = 0
        private set

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private var downX = 0f
    private var downY = 0f
    private var swipeConsumed = false

    /** 重建并显示当前页（配置变更 / 首次渲染） */
    fun showCurrentPage() = showPage(currentPage)

    fun showPage(index: Int) {
        val target = index.coerceIn(0, pageCount - 1)
        currentPage = target
        removeAllViews()
        val view = pageFactory?.invoke(target) ?: return
        addView(view, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = ev.x
                downY = ev.y
                swipeConsumed = false
            }
            MotionEvent.ACTION_MOVE -> {
                if (!swipeConsumed && pageCount > 1) {
                    val dx = ev.x - downX
                    val dy = ev.y - downY
                    // 明显横向滑动才切页：纵向滚动/轻微抖动交还子 View 处理
                    if (abs(dx) > touchSlop * 2 && abs(dx) > abs(dy) * 1.5f) {
                        swipeConsumed = true
                        showPage(if (dx < 0) currentPage + 1 else currentPage - 1)
                        return true
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (swipeConsumed) {
                    swipeConsumed = false
                    return true
                }
            }
        }
        return super.dispatchTouchEvent(ev)
    }
}
