package com.reweb.browser.ui

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.drawable.Drawable
import androidx.annotation.ColorInt

/**
 * A floating pill of the same glass as the window: the blurred wallpaper under a veil and a tint.
 *
 * Android blurs what is behind the window, never what the window itself has drawn. So the pill
 * cuts its shape out of the page beneath it, which lets the blurred wallpaper through there,
 * and then lays its [layers] on that. A plain see-through colour would show the page's sharp
 * text behind the pill's own instead.
 */
class GlassPill(@ColorInt private vararg val layers: Int, @ColorInt line: Int, private val lineWidth: Float) : Drawable() {

    private val cut = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = lineWidth
        color = line
    }
    private val box = RectF()

    override fun draw(canvas: Canvas) {
        box.set(bounds)
        pill(canvas, cut)
        for (layer in layers) pill(canvas, fill.apply { color = layer })
        box.inset(lineWidth / 2, lineWidth / 2)
        pill(canvas, edge)
    }

    private fun pill(canvas: Canvas, paint: Paint) =
        canvas.drawRoundRect(box, box.height() / 2, box.height() / 2, paint)

    override fun getOutline(outline: Outline) = outline.setRoundRect(bounds, bounds.height() / 2f)

    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(colorFilter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
