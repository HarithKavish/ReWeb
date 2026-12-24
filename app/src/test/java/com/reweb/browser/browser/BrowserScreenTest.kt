package com.reweb.browser.browser

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.InsetDrawable
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.test.core.app.ApplicationProvider
import com.reweb.browser.R
import com.reweb.browser.ReWebApplication
import com.reweb.browser.settings.SettingsActivity
import com.reweb.browser.ui.Finish
import com.reweb.browser.ui.GlassPill
import com.reweb.browser.ui.Look
import com.reweb.browser.ui.PillSwitch
import com.reweb.browser.ui.SheetGlass
import com.reweb.browser.ui.ThemeMode
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowLooper

/**
 * The browser screen as it is used: changing the look must never cost anyone their tabs.
 * Run on Android 5.1 too, the version of the phone this app was first tried on.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [22, 33], qualifiers = "w393dp-h800dp-notnight")
class BrowserScreenTest {

    private val app: ReWebApplication get() = ApplicationProvider.getApplicationContext()
    private val screens = mutableListOf<ActivityController<*>>()

    private fun browser(url: String? = null): BrowserActivity {
        val intent = url?.let { Intent(Intent.ACTION_VIEW, Uri.parse(it)) }
        val controller = Robolectric.buildActivity(BrowserActivity::class.java, intent)
        screens += controller
        return controller.setup().get()
    }

    @After
    fun closeScreens() = screens.forEach { runCatching { it.pause().stop().destroy() } }

    private fun BrowserActivity.webView(): WebView? =
        findViewById<ViewGroup>(R.id.pageFrame).getChildAt(0) as? WebView

    private fun BrowserActivity.text(id: Int) = findViewById<TextView>(id).text.toString()

    private fun settle() = ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS)

    @Test
    fun `the start screen opens without a web engine`() {
        val screen = browser()
        assertNull(screen.webView())
        assertEquals(View.VISIBLE, screen.findViewById<View>(R.id.homeView).visibility)
        assertFalse(screen.findViewById<View>(R.id.backButton).isEnabled)
    }

    @Test
    fun `changing between light and dark keeps the open page as it is`() {
        val screen = browser("https://a.example/form")
        val page = screen.webView()
        assertNotNull(page)
        val bar = screen.findViewById<View>(R.id.bottomBar)

        app.settings.themeMode = ThemeMode.DARK
        app.applyThemeMode()
        settle()

        assertTrue(Look.isDark(screen))
        assertNotSame("the controls are made again", bar, screen.findViewById<View>(R.id.bottomBar))
        assertSame("the page is not", page, screen.webView())
        assertEquals("a.example/form", screen.text(R.id.urlBar))
        assertEquals("1", screen.text(R.id.tabCount))
    }

    @Test
    fun `changing the style keeps every tab, private ones too`() {
        val screen = browser("https://a.example/")
        screen.findViewById<View>(R.id.menuButton).performClick()
        ShadowDialog.getLatestDialog().findViewById<View>(R.id.menu_new_private_tab).performClick()
        settle()
        assertEquals("2", screen.text(R.id.tabCount))

        app.settings.finish = Finish.GLASSY
        @Suppress("UNCHECKED_CAST")
        val controller = screens.last() as ActivityController<BrowserActivity>
        controller.recreate()
        settle()

        val next = controller.get()
        assertNotSame(screen, next)
        assertEquals("2", next.text(R.id.tabCount))
        assertEquals(next.getString(R.string.url_bar_hint_private), next.findViewById<TextView>(R.id.urlBar).hint)
        assertEquals("a private tab is still never written down", listOf("https://a.example/"), app.settings.lastSessionUrls)
    }

    @Test
    fun `the page and the start screen fill the screen behind both pills`() {
        val screen = browser("https://a.example/")
        settle()
        val whole = screen.findViewById<View>(R.id.rootContainer).height
        val content = screen.findViewById<View>(R.id.contentContainer)
        assertEquals(whole, content.height)
        assertEquals(whole, screen.findViewById<View>(R.id.pageFrame).height)
        assertNull("nothing is painted round the address pill", screen.findViewById<View>(R.id.topBar).background)
        assertNull(screen.findViewById<View>(R.id.topChrome).background)

        val start = browser().also { settle() }.findViewById<View>(R.id.homeView)
        assertEquals(whole, start.height)
        assertEquals("its first line is clear of the pill", screen.findViewById<View>(R.id.topBar).height, start.paddingTop)
    }

    private fun WebView.answerPage(url: String, answer: String) {
        shadowOf(this).webViewClient.onPageFinished(this, url)
        shadowOf(this).lastEvaluatedJavascriptCallback?.onReceiveValue(answer)
    }

    private fun WebView.backdrop() = shadowOf(this).backgroundColor

    @Test
    fun `only a dressed Google page lets the glass through`() {
        app.settings.finish = Finish.GLASSY
        val google = "https://www.google.com/search?q=a"
        val page = browser(google).webView()!!
        assertEquals("never a white screen before the first page", Color.TRANSPARENT, page.backdrop())

        page.answerPage(google, "1")
        assertEquals(Color.TRANSPARENT, page.backdrop())
        page.answerPage(google, "0")
        assertEquals("a Google page that is no results page", Color.WHITE, page.backdrop())

        page.answerPage(google, "1")
        page.answerPage("https://a.example/", "1")
        assertEquals("any other site", Color.WHITE, page.backdrop())
        assertEquals("from the very start", Color.WHITE, browser("https://a.example/").webView()!!.backdrop())
    }

    @Test
    fun `a Google page is dressed as it starts, not once it is seen`() {
        val google = "https://www.google.com/search?q=a"
        val page = browser("https://a.example/").webView()!!
        shadowOf(page).webViewClient.onPageStarted(page, "https://b.example/", null)
        assertFalse(shadowOf(page).lastEvaluatedJavascript.orEmpty().contains("__reweb"))
        shadowOf(page).webViewClient.onPageStarted(page, google, null)
        assertTrue(shadowOf(page).lastEvaluatedJavascript.contains("__reweb"))
    }

    @Test
    fun `the menu is glass in Glassy only`() {
        for (finish in Finish.values()) {
            app.settings.finish = finish
            browser().findViewById<View>(R.id.menuButton).performClick()
            settle()
            val isGlass = ShadowDialog.getLatestDialog().window!!.decorView.background.let {
                it is SheetGlass || (it as? InsetDrawable)?.drawable is SheetGlass
            }
            assertEquals(finish.name, finish == Finish.GLASSY, isGlass)
        }
    }

    @Test
    fun `in the Default style Google lies on the plain page colour`() {
        app.settings.finish = Finish.DEFAULT
        val google = "https://www.google.com/search?q=a"
        val screen = browser(google)
        val page = screen.webView()!!
        page.answerPage(google, "1")
        assertEquals(ContextCompat.getColor(screen, R.color.page), page.backdrop())
    }

    @Test
    fun `the pills are glass in Glassy only, in private tabs too`() {
        app.settings.finish = Finish.DEFAULT
        assertFalse(browser().findViewById<View>(R.id.bottomBar).background is GlassPill)

        app.settings.finish = Finish.GLASSY
        val screen = browser()
        fun areGlass() = listOf(R.id.addressPill, R.id.bottomBar).all { screen.findViewById<View>(it).background is GlassPill }
        assertTrue(areGlass())
        screen.findViewById<View>(R.id.menuButton).performClick()
        ShadowDialog.getLatestDialog().findViewById<View>(R.id.menu_new_private_tab).performClick()
        settle()
        assertTrue(areGlass())
    }

    @Test
    @Config(sdk = [33])
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `a glass pill hides the page behind it and nothing round it`() {
        val picture = Bitmap.createBitmap(200, 48, Bitmap.Config.ARGB_8888)
        picture.eraseColor(Color.RED)
        GlassPill(0x80000000.toInt(), line = Color.TRANSPARENT, lineWidth = 1f)
            .apply { setBounds(0, 0, 200, 48) }.draw(Canvas(picture))
        assertEquals("no red is left, only the tint", 0x80000000.toInt(), picture.getPixel(100, 24))
        assertEquals("the corner is still the page", Color.RED, picture.getPixel(1, 1))
    }

    @Test
    fun `every tile in the menu can be seen`() {
        val screen = browser("https://a.example/")
        screen.findViewById<View>(R.id.menuButton).performClick()
        settle()
        val menu = ShadowDialog.getLatestDialog()
        listOf(
            R.id.menu_bookmark, R.id.menu_share, R.id.menu_copy_link, R.id.menu_desktop_site,
            R.id.menu_install_web_app, R.id.menu_open_in_browser, R.id.menu_new_tab, R.id.menu_settings
        ).forEach { id ->
            val tile = menu.findViewById<View>(id)
            val name = app.resources.getResourceEntryName(id)
            assertTrue("$name is ${tile.width} by ${tile.height}", tile.width > 40 && tile.height > 40)
        }
    }

    @Test
    fun `the theme is chosen on a pill that reads out which value is on`() {
        val controller = Robolectric.buildActivity(SettingsActivity::class.java)
        screens += controller
        val pill = controller.setup().get().findViewById<PillSwitch>(R.id.choicePill)
        settle()
        assertEquals(ThemeMode.SYSTEM.ordinal, pill.selectedIndex)

        val dark = pill.getChildAt(ThemeMode.DARK.ordinal)
        assertFalse(dark.createAccessibilityNodeInfo().isChecked)
        dark.performClick()
        assertTrue(dark.createAccessibilityNodeInfo().isChecked)
        settle()

        assertEquals(ThemeMode.DARK, app.settings.themeMode)
        assertTrue(Look.isDark(controller.get()))
    }
}
