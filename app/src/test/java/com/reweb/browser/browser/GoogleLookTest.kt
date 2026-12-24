package com.reweb.browser.browser

import android.content.Context
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class GoogleLookTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun `it covers Google's search pages in every country`() {
        listOf(
            "https://www.google.com/search?q=android",
            "https://google.com",
            "https://www.google.com/",
            "https://www.google.co.in/search?q=a/b#top",
            "https://www.google.de/webhp?hl=de",
            "https://www.google.com.au/search?q=x",
            "https://www.google.com?q=x"
        ).forEach { assertTrue(it, GoogleLook.covers(it)) }
    }

    @Test
    fun `it leaves every other site and Google's other services alone`() {
        listOf(
            null,
            "",
            "about:blank",
            "http://www.google.com/search?q=a",
            "https://www.google.com.evil.com/search?q=a",
            "https://google.evil.com/search",
            "https://notgoogle.com/search",
            "https://evil.com/www.google.com/search",
            "https://evil.com/?https://www.google.com/search",
            "https://www.google.com@evil.com/search",
            "https://accounts.google.com/",
            "https://mail.google.com/",
            "https://www.google.com/maps",
            "https://www.google.com/sorry/index",
            "https://www.google.com/searching",
            "https://duckduckgo.com/?q=google"
        ).forEach { assertFalse(it.orEmpty(), GoogleLook.covers(it)) }
    }

    @Test
    fun `a page counts as dressed only when the script says so`() {
        assertTrue(GoogleLook.isDressed("1"))
        listOf(null, "0", "null", "", "\"1\"").forEach { assertFalse(GoogleLook.isDressed(it)) }
    }

    @Test
    fun `every colour is filled in, and the other theme gets the thick veil`() {
        for (isDark in listOf(true, false)) for (isGlassy in listOf(true, false)) {
            val script = GoogleLook.scriptFor(context, isDark, isGlassy)
            assertFalse(script.contains("_COLOURS"))
            assertEquals(10, Regex("""'rgba\(\d+,\d+,\d+,[01]\.\d{3}\)'""").findAll(script).count())
            assertEquals(isGlassy, script.contains(",0.902)"))
        }
        assertTrue(GoogleLook.scriptFor(context, isDark = true, isGlassy = true).contains("244,249,251,0.902"))
        assertTrue(GoogleLook.scriptFor(context, isDark = false, isGlassy = true).contains("6,10,13,0.902"))
    }

    @Test
    fun `colours are written the same in every language`() {
        val colors = GoogleLook.Colors(Color.WHITE, Color.TRANSPARENT, 0x80010203.toInt(), Color.BLACK, Color.BLACK)
        val before = java.util.Locale.getDefault()
        try {
            java.util.Locale.setDefault(java.util.Locale("ar", "EG"))
            assertTrue(GoogleLook.script(colors, colors).contains("['rgba(255,255,255,1.000)','rgba(0,0,0,0.000)','rgba(1,2,3,0.502)',"))
        } finally {
            java.util.Locale.setDefault(before)
        }
    }
}
