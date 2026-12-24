package com.reweb.browser.browser

import android.app.Activity
import android.content.Context
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

/** Every line of a page can be brought out from behind the pills, and nothing jumps on the way. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [22, 33])
class PageFrameTest {

    /** Scrolls with the finger as a WebView does, and remembers what it was told. */
    private class Page(context: Context, val length: Int) : View(context) {
        var taps = 0
        private var last = 0f
        private var travelled = 0f
        override fun computeVerticalScrollRange() = length
        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> { last = event.y; travelled = 0f }
                MotionEvent.ACTION_MOVE -> {
                    val by = last - event.y
                    travelled += kotlin.math.abs(by)
                    if (travelled > ViewConfiguration.get(context).scaledTouchSlop) scrollTo(0, (scrollY + by.toInt()).coerceIn(0, maxOf(0, length - height)))
                    last = event.y
                }
                MotionEvent.ACTION_UP -> if (travelled < 10) taps++
            }
            return true
        }
        /** Where a line of the page is on the screen. */
        fun lineAt(y: Int) = top + translationY + y - scrollY
    }

    private lateinit var activity: Activity
    private lateinit var frame: PageFrame

    @Before
    fun setUp() {
        activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        frame = PageFrame(activity)
        activity.setContentView(frame, ViewGroup.LayoutParams(400, HEIGHT))
        frame.setBars(TOP, BOTTOM, keyboardUp = false)
        settle()
    }

    private fun settle() {
        ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS)
        frame.measure(
            View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(HEIGHT, View.MeasureSpec.EXACTLY)
        )
        frame.layout(0, 0, 400, HEIGHT)
    }

    private fun page(length: Int = 3000) = Page(activity, length).also { frame.setPage(it); settle() }

    private fun edges(top: Boolean = false, bottom: Boolean = false, overflow: Int = 2000) =
        PageEdges(top, bottom, overflow, WHITE, WHITE)

    private fun show(edges: PageEdges) { frame.show(edges); settle() }

    private fun drag(from: Float, to: Float) {
        val start = SystemClock.uptimeMillis()
        fun send(action: Int, y: Float, at: Long) =
            MotionEvent.obtain(start, start + at, action, 200f, y, 0).let { frame.dispatchTouchEvent(it); it.recycle() }
        send(MotionEvent.ACTION_DOWN, from, 0)
        val steps = 40
        for (i in 1..steps) send(MotionEvent.ACTION_MOVE, from + (to - from) * i / steps, i * 100L)
        // Held still before letting go, so that it is no fling.
        send(MotionEvent.ACTION_MOVE, to, 9000)
        send(MotionEvent.ACTION_UP, to, 9100)
        settle()
    }

    @Test
    fun `a page nothing is known about lies clear of both pills`() {
        val page = page()
        assertEquals(TOP, page.top)
        assertEquals(HEIGHT - BOTTOM, page.bottom)
    }

    @Test
    fun `a page that scrolls fills the screen, with its first line clear of the pill`() {
        val page = page()
        show(edges())
        assertEquals(HEIGHT, page.height)
        assertEquals(TOP.toFloat(), page.lineAt(0), 0f)
    }

    @Test
    fun `scrolling takes the page behind the top pill, and back`() {
        val page = page()
        show(edges())
        drag(600f, 300f)
        assertEquals(0f, page.translationY, 0f)
        assertTrue("scrolled by ${page.scrollY}", page.scrollY > 100)
        assertEquals("no tap was made of it", 0, page.taps)
        drag(200f, 700f)
        assertEquals(TOP.toFloat(), page.lineAt(0), 0f)
    }

    @Test
    fun `a short drag moves the page with the finger and is no tap`() {
        val page = page()
        show(edges())
        drag(600f, 560f)
        assertEquals(0, page.scrollY)
        assertTrue("moved to ${page.translationY}", page.translationY < TOP && page.translationY > 0)
        assertEquals(0, page.taps)
    }

    @Test
    fun `the last line can be brought out above the bottom pill`() {
        val page = page()
        show(edges())
        page.scrollTo(0, 3000 - HEIGHT)
        settle()
        drag(700f, 400f)
        assertEquals((HEIGHT - BOTTOM).toFloat(), page.lineAt(3000), 0f)
    }

    @Test
    fun `a site's own header or bottom bar is never left under a pill`() {
        val header = page()
        show(edges(top = true))
        assertEquals(TOP, header.top)
        assertEquals("the bottom may still be filled", HEIGHT, header.bottom)

        val chat = page()
        show(edges(bottom = true))
        assertEquals(TOP, chat.top)
        assertEquals(HEIGHT - BOTTOM, chat.bottom)
        drag(600f, 300f)
        assertEquals(0f, chat.translationY, 0f)
    }

    @Test
    fun `a page that does not scroll as a whole stays between the pills`() {
        val page = page(HEIGHT - TOP - BOTTOM)
        show(edges(overflow = 0))
        assertEquals(TOP, page.top)
        assertEquals(HEIGHT - BOTTOM, page.bottom)
    }

    @Test
    fun `what is being read stays where it is when the page is given another place`() {
        val page = page()
        show(edges())
        drag(600f, 300f)
        val before = page.lineAt(500)
        show(edges(bottom = true))
        assertEquals(before, page.lineAt(500), 1f)

        show(edges())
        assertEquals("and room is not taken back until the top", HEIGHT - BOTTOM, page.bottom)
        page.scrollTo(0, 0)
        show(edges())
        assertEquals(HEIGHT, page.bottom)
    }

    @Test
    fun `the keyboard gets a page that ends above it`() {
        val page = page()
        show(edges())
        frame.setBars(TOP, 0, keyboardUp = true)
        settle()
        assertEquals(HEIGHT, page.bottom)
        assertEquals(0f, page.translationY, 0f)
        assertEquals(TOP, page.top)
    }

    @Test
    fun `each page keeps its own place when tabs change`() {
        val first = page()
        show(edges())
        page()
        frame.setPage(first)
        settle()
        assertEquals(HEIGHT, first.height)
        assertEquals(TOP.toFloat(), first.lineAt(0), 0f)
    }

    @Test
    fun `only a well-formed answer from a page counts`() {
        assertEquals(PageEdges(true, false, 1500, WHITE, null), PageEdges.parse("\"1,0,1500,16777215,-1\""))
        listOf(null, "null", "\"\"", "\"1,0\"", "\"1,0,x,1,1\"", "{}").forEach { assertNull("$it", PageEdges.parse(it)) }
        assertFalse(PageEdges.parse("\"0,0,0,0,0\"")!!.pinnedTop)
    }

    private companion object {
        const val HEIGHT = 800
        const val TOP = 54
        const val BOTTOM = 60
        const val WHITE = 0xFFFFFFFF.toInt()
    }
}
