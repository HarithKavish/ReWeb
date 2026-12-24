package com.reweb.browser.ui

import android.graphics.Outline
import android.graphics.drawable.GradientDrawable
import androidx.annotation.ColorInt

/** The background of a glass sheet, with round upper corners. */
class SheetGlass(@ColorInt color: Int, private val radius: Float) : GradientDrawable() {

    init {
        setColor(color)
        cornerRadii = floatArrayOf(radius, radius, radius, radius, 0f, 0f, 0f, 0f)
    }

    /** Android rounds the blur by the radius given here, and knows only one for all corners. */
    override fun getOutline(outline: Outline) = outline.setRoundRect(bounds, radius)
}
