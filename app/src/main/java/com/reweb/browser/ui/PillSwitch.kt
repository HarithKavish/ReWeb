package com.reweb.browser.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import com.reweb.browser.R

/**
 * Two or three choices side by side in one pill, all the same width, with the chosen one on
 * a smaller pill that slides between them. Every choice stays in view, so changing one is a
 * single tap rather than a dialog.
 */
class PillSwitch @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : LinearLayout(context, attrs) {

    private val inset = 4 * resources.displayMetrics.density
    private val thumb = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Look.themeColor(context, androidx.appcompat.R.attr.colorPrimary)
    }
    private val ink = Look.themeColor(context, R.attr.rwInk)
    private val chosenInk = ContextCompat.getColor(context, R.color.on_primary)
    private val bounds = RectF()

    /** Where the small pill is, in choices from the start; between two while it slides. */
    private var at = 0f
    private var slide: ValueAnimator? = null

    var selectedIndex = 0
        private set

    init {
        orientation = HORIZONTAL
        setBackgroundResource(R.drawable.bg_url_field)
        setWillNotDraw(false)
    }

    /** [onSelected] is called when the pill has arrived, so that a redrawn screen does not cut it off. */
    fun setChoices(labels: List<String>, selected: Int, onSelected: (Int) -> Unit) {
        removeAllViews()
        selectedIndex = selected
        at = selected.toFloat()
        labels.forEachIndexed { index, label -> addView(choice(index, label, onSelected)) }
        colourLabels()
    }

    private fun choice(index: Int, label: String, onSelected: (Int) -> Unit) = TextView(context).apply {
        text = label
        gravity = Gravity.CENTER
        maxLines = 1
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        layoutParams = LayoutParams(0, LayoutParams.MATCH_PARENT, 1f)
        isFocusable = true
        setOnClickListener { if (selectedIndex != index) slideTo(index, onSelected) }
        // Read out as what it is: one of a set, chosen or not.
        accessibilityDelegate = object : View.AccessibilityDelegate() {
            override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfo) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                info.className = RadioButton::class.java.name
                info.isCheckable = true
                info.isChecked = selectedIndex == index
            }
        }
    }

    private fun slideTo(index: Int, onSelected: (Int) -> Unit) {
        selectedIndex = index
        slide?.cancel()
        slide = ValueAnimator.ofFloat(at, index.toFloat()).apply {
            duration = SLIDE_MS
            interpolator = AccelerateDecelerateInterpolator()
            addUpdateListener {
                at = it.animatedValue as Float
                colourLabels()
                invalidate()
            }
            start()
        }
        // Not the animation's own end: with animations turned off in the phone's settings
        // the time still passes, and a cancelled slide must not choose anything.
        postDelayed({ if (selectedIndex == index) onSelected(index) }, SLIDE_MS)
    }

    private fun colourLabels() {
        for (i in 0 until childCount) {
            val near = (1f - kotlin.math.abs(at - i)).coerceIn(0f, 1f)
            (getChildAt(i) as TextView).setTextColor(ColorUtils.blendARGB(ink, chosenInk, near))
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (childCount == 0) return
        // Between the two choices' own places, which also puts it right in right-to-left.
        val from = getChildAt(at.toInt().coerceIn(0, childCount - 1))
        val to = getChildAt((at.toInt() + 1).coerceAtMost(childCount - 1))
        val part = at - at.toInt()
        val left = from.left + (to.left - from.left) * part
        bounds.set(left + inset, inset, left + from.width - inset, height - inset)
        canvas.drawRoundRect(bounds, bounds.height() / 2, bounds.height() / 2, thumb)
    }

    private companion object {
        const val SLIDE_MS = 240L
    }
}
