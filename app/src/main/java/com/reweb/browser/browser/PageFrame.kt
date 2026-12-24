package com.reweb.browser.browser

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import androidx.annotation.ColorInt
import com.reweb.browser.R
import kotlin.math.abs

/**
 * Lets a web page run behind the floating pills without anything on it becoming unreachable.
 *
 * The page fills the screen, and the pills lie over it. At its very top and bottom the whole
 * page slides clear by the height of the bar there, as if it had that much blank margin, so
 * its first and last lines can always be brought out. A WebView has no such margin of its own.
 *
 * A bar the site itself pins to an edge does not scroll out from under a pill. Such a page is
 * placed clear of that edge instead, and the strip round the pill takes the page's colour. So
 * is a page that does not scroll as a whole (a map, a chat), and any page until it is known.
 */
class PageFrame @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) :
    FrameLayout(context, attrs), ViewTreeObserver.OnScrollChangedListener {

    /** Kept with the page's own view, so that it survives a change of tab or of theme. */
    private class Fit {
        var clearTop = true
        var clearBottom = true
        var fresh = true
        var shift = 0f
        var scrollY = 0
        @ColorInt var topColor: Int? = null
        @ColorInt var bottomColor: Int? = null
    }

    /** Asks the owner to look at the page's edges and answer with [show]. */
    var onLookWanted: (() -> Unit)? = null

    val topColor: Int? get() = fit?.topColor
    val bottomColor: Int? get() = fit?.bottomColor

    private var page: View? = null
    private val fit: Fit? get() = page?.getTag(R.id.page_fit) as? Fit

    private var topBar = 0
    private var bottomBar = 0
    private var keyboardUp = false

    private val paint = Paint()
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private val minFling = ViewConfiguration.get(context).scaledMinimumFlingVelocity
    private var slide: ValueAnimator? = null
    private val look = Runnable { onLookWanted?.invoke() }

    init {
        setWillNotDraw(false)
    }

    fun setPage(view: View?) {
        if (view === page) return
        slide?.cancel()
        page?.let { removeView(it) }
        page = view
        if (view == null) return
        if (view.getTag(R.id.page_fit) == null) view.setTag(R.id.page_fit, Fit())
        addView(view, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        place(view, fit!!, keepContent = false)
    }

    /** How much of each edge the bars take. The bottom one is hidden while the keyboard is up. */
    fun setBars(top: Int, bottom: Int, keyboardUp: Boolean) {
        if (top == topBar && bottom == bottomBar && keyboardUp == this.keyboardUp) return
        topBar = top
        bottomBar = bottom
        this.keyboardUp = keyboardUp
        val view = page ?: return
        place(view, fit ?: return)
    }

    /** A new page is on its way, and nothing is known about it yet. */
    fun pageStarted() {
        val fit = fit ?: return
        fit.clearTop = true
        fit.clearBottom = true
        fit.fresh = true
        page?.let { place(it, fit) }
    }

    fun lookSoon(delayMs: Long = LOOK_DELAY_MS) {
        removeCallbacks(look)
        postDelayed(look, delayMs)
    }

    fun show(edges: PageEdges) {
        val view = page ?: return
        val fit = fit ?: return
        fit.topColor = edges.topColor
        fit.bottomColor = edges.bottomColor
        // Room needed so that filling the screen does not itself end the scrolling.
        val spare = if (fit.clearBottom) topBar + bottomBar else 0
        val scrolls = edges.overflowPermille / 1000f * view.height > spare
        val clearBottom = !scrolls || edges.pinnedBottom
        // Sliding down to clear the top would push what is pinned to the bottom off the screen.
        val clearTop = clearBottom || edges.pinnedTop
        // Headers that hide while scrolling would make the page change size over and over, so
        // room once given is only taken back at the top, where they show.
        val mayFill = fit.fresh || view.scrollY <= 0
        fit.fresh = false
        fit.clearTop = clearTop || (fit.clearTop && !mayFill)
        fit.clearBottom = clearBottom || (fit.clearBottom && !mayFill)
        place(view, fit)
        invalidate()
    }

    // --- Placing ---

    private fun clearsTop(fit: Fit) = fit.clearTop || keyboardUp
    private fun clearsBottom(fit: Fit) = fit.clearBottom || keyboardUp
    private fun maxShift(fit: Fit) = if (clearsTop(fit)) 0f else topBar.toFloat()
    private fun minShift(fit: Fit) = if (clearsBottom(fit)) 0f else -bottomBar.toFloat()

    /** Gives the page its place, and scrolls it so that what is being read does not move. */
    private fun place(view: View, fit: Fit, keepContent: Boolean = true) {
        slide?.cancel()
        val params = view.layoutParams as LayoutParams
        val top = if (clearsTop(fit)) topBar else 0
        val bottom = if (clearsBottom(fit)) bottomBar else 0
        val before = params.topMargin + fit.shift
        val moved = params.topMargin != top || params.bottomMargin != bottom
        if (moved) {
            params.topMargin = top
            params.bottomMargin = bottom
            view.layoutParams = params
        }
        val shift = when {
            view.scrollY <= 0 -> maxShift(fit)
            moved -> 0f
            else -> fit.shift.coerceIn(minShift(fit), maxShift(fit))
        }
        setShift(view, fit, shift)
        val drift = (top + shift - before).toInt()
        if (keepContent && moved && drift != 0 && view.scrollY > 0) {
            view.scrollBy(0, drift.coerceAtLeast(-view.scrollY))
        }
        fit.scrollY = view.scrollY
    }

    private fun setShift(view: View, fit: Fit, shift: Float) {
        fit.shift = shift
        if (view.translationY == shift) return
        view.translationY = shift
        invalidate()
    }

    private fun slideTo(target: Float) {
        val view = page ?: return
        val fit = fit ?: return
        slide?.cancel()
        if (fit.shift == target) return
        slide = ValueAnimator.ofFloat(fit.shift, target).apply {
            duration = SLIDE_MS
            addUpdateListener { setShift(view, fit, it.animatedValue as Float) }
            start()
        }
    }

    /** Only the strips the page leaves free: painting behind it would cost a screenful. */
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val view = page ?: return
        if (view.visibility != VISIBLE) return
        val top = view.top + view.translationY
        val bottom = view.bottom + view.translationY
        topColor?.let {
            paint.color = it
            if (top > 0) canvas.drawRect(0f, 0f, width.toFloat(), top, paint)
        }
        bottomColor?.let {
            paint.color = it
            if (bottom < height) canvas.drawRect(0f, bottom, width.toFloat(), height.toFloat(), paint)
        }
    }

    // --- Scrolling ---

    private var touching = false
    private var severalFingers = false
    private var sideways = false
    private var dragging = false
    private var takenOver = false
    private var downX = 0f
    private var downY = 0f
    private var lastY = 0f
    private var velocity: VelocityTracker? = null

    /**
     * The slide comes first when a drag starts at an edge of the page, and the page scrolls
     * with whatever is left. While the slide has the finger the page is told the touch is
     * over: it moves along with the finger, and would otherwise take the lift for a tap.
     */
    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        val view = page
        val fit = fit
        if (view == null || fit == null) return super.dispatchTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                slide?.cancel()
                touching = true
                severalFingers = false
                sideways = false
                dragging = false
                takenOver = false
                downX = event.x
                downY = event.y
                lastY = event.y
                velocity = VelocityTracker.obtain()
            }
            MotionEvent.ACTION_POINTER_DOWN -> severalFingers = true
            MotionEvent.ACTION_MOVE -> {
                velocity?.addMovement(event)
                val dy = event.y - lastY
                lastY = event.y
                if (!dragging && !sideways && !severalFingers) {
                    val across = abs(event.x - downX)
                    val along = abs(event.y - downY)
                    if (across > slop && across >= along) sideways = true else if (along > slop) dragging = true
                }
                if (dragging && !severalFingers) {
                    val used = slideBy(view, fit, dy)
                    if (used != 0f && !takenOver) {
                        takenOver = true
                        send(event, MotionEvent.ACTION_CANCEL)
                    }
                    if (takenOver) {
                        if (used == dy) return true
                        takenOver = false
                        send(event, MotionEvent.ACTION_DOWN)
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                touching = false
                val tracker = velocity
                velocity = null
                tracker?.computeCurrentVelocity(1000)
                val speed = tracker?.yVelocity ?: 0f
                tracker?.recycle()
                // What was opened or closed by the tap may have changed the page's edges.
                lookSoon()
                if (takenOver) {
                    if (abs(speed) > minFling) finishSlide(fit, down = speed > 0)
                    return true
                }
            }
        }
        if (takenOver) return true
        return super.dispatchTouchEvent(event)
    }

    private fun send(event: MotionEvent, action: Int) {
        val copy = MotionEvent.obtain(event)
        copy.action = action
        super.dispatchTouchEvent(copy)
        copy.recycle()
    }

    /** Moves the page by as much of [dy] as belongs to the margins, and returns that much. */
    private fun slideBy(view: View, fit: Fit, dy: Float): Float {
        val used = when {
            dy < 0 && fit.shift > 0 -> dy.coerceAtLeast(-fit.shift)
            dy > 0 && fit.shift < 0 -> dy.coerceAtMost(-fit.shift)
            dy < 0 && !view.canScrollVertically(1) -> dy.coerceAtLeast(minShift(fit) - fit.shift)
            dy > 0 && !view.canScrollVertically(-1) -> dy.coerceAtMost(maxShift(fit) - fit.shift)
            else -> 0f
        }
        if (used != 0f) setShift(view, fit, fit.shift + used)
        return used
    }

    private fun finishSlide(fit: Fit, down: Boolean) = slideTo(
        when {
            down -> if (fit.shift < 0) 0f else maxShift(fit)
            else -> if (fit.shift > 0) 0f else minShift(fit)
        }
    )

    /** A fling, a key or the page itself scrolled it. */
    override fun onScrollChanged() {
        val view = page ?: return
        val fit = fit ?: return
        if (view.scrollY == fit.scrollY) return
        fit.scrollY = view.scrollY
        lookSoon()
        if (touching) return
        slideTo(
            when {
                view.scrollY <= 0 -> maxShift(fit)
                !view.canScrollVertically(1) -> minShift(fit)
                else -> 0f
            }
        )
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        viewTreeObserver.addOnScrollChangedListener(this)
    }

    override fun onDetachedFromWindow() {
        viewTreeObserver.removeOnScrollChangedListener(this)
        removeCallbacks(look)
        slide?.cancel()
        super.onDetachedFromWindow()
    }

    private companion object {
        const val SLIDE_MS = 160L
        const val LOOK_DELAY_MS = 350L
    }
}
