package com.reweb.browser.browser

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.reweb.browser.engine.BrowserEngine
import java.lang.reflect.Proxy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** When a tab may cost an engine, and what is loaded into it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class TabManagerTest {

    private val loads = mutableListOf<String>()
    private var built = 0

    private val manager = TabManager(ApplicationProvider.getApplicationContext<Context>()) {
        built++
        fakeEngine()
    }

    /** Records what it is asked to load; everything else answers with nothing. */
    private fun fakeEngine(): BrowserEngine = Proxy.newProxyInstance(
        javaClass.classLoader,
        arrayOf(BrowserEngine::class.java)
    ) { _, method, args ->
        if (method.name.startsWith("loadUrl") && !method.name.contains("default")) loads.add(args[0] as String)
        when (method.returnType) {
            java.lang.Boolean.TYPE -> false
            Integer.TYPE -> 0
            else -> null
        }
    } as BrowserEngine

    @Test
    fun `a tab on the start screen has no engine, and is not called suspended`() {
        val tab = manager.createTab()
        assertEquals(0, built)
        assertFalse(tab.isSuspended)

        val other = manager.createTab()
        manager.closeTab(other.id)
        assertEquals("going back to a start screen builds none either", 0, built)
        assertEquals(tab, manager.activeTab)
    }

    @Test
    fun `a link is loaded once`() {
        manager.createTab(url = "https://a.example/")
        assertEquals(listOf("https://a.example/"), loads)
    }

    @Test
    fun `a suspended tab does not fetch its old page when it is about to open another`() {
        val tab = manager.createTab(url = "https://a.example/", activate = false)
        assertTrue(tab.isSuspended)
        assertNotNull(manager.ensureEngine(tab, reloadLastUrl = false))
        assertEquals(emptyList<String>(), loads)
    }

    @Test
    fun `tabs handed over keep their order, their kind and which one is open`() {
        manager.createTab(url = "https://a.example/")
        val open = manager.createTab(url = "https://b.example/", isPrivate = true)
        manager.createTab(url = "https://c.example/", activate = false)

        val handover = manager.handOver()
        assertEquals(0, manager.count)
        handover.tabs.forEach { assertNull("an engine would keep the old screen alive", it.engine) }

        val next = TabManager(ApplicationProvider.getApplicationContext<Context>()) { fakeEngine() }
        assertTrue(next.takeOver(handover))
        assertEquals(listOf("https://a.example/", "https://b.example/", "https://c.example/"), next.tabs.map { it.url })
        assertEquals(open, next.activeTab)
        assertTrue(next.activeTab!!.isPrivate)
        assertNotNull(next.activeTab!!.engine)
        assertEquals("ids stay unique", 4, (next.tabs + next.createTab()).map { it.id }.toSet().size)
    }

    @Test
    fun `nothing is taken over from a screen without tabs`() {
        assertFalse(manager.takeOver(manager.handOver()))
    }
}
