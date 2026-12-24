package com.reweb.browser.ui

import android.content.Context
import android.graphics.Color
import android.util.TypedValue
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.test.core.app.ApplicationProvider
import com.reweb.browser.R
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Every ink the app writes with, on every plane it writes on, in both themes and both
 * styles. Glassy is judged over the two worst wallpapers there can be, black and white.
 */
@RunWith(RobolectricTestRunner::class)
class LookContrastTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun colour(id: Int) = ContextCompat.getColor(context, id)

    private fun assertReadable(where: String, ink: Int, plane: Int, least: Double = WCAG_AA) {
        val contrast = ColorUtils.calculateContrast(colour(ink), plane)
        val name = context.resources.getResourceEntryName(ink)
        assertTrue("$name on $where has contrast ${"%.2f".format(contrast)}", contrast >= least)
    }

    private val inks = listOf(R.color.ink, R.color.primary, R.color.good, R.color.caution, R.color.danger)

    @Test
    @Config(sdk = [33], qualifiers = "notnight")
    fun `light is readable`() = checkAll()

    @Test
    @Config(sdk = [33], qualifiers = "night")
    fun `dark is readable`() = checkAll()

    private fun checkAll() {
        // Default
        for (plane in listOf(R.color.page, R.color.card, R.color.sheet, R.color.sheet_card)) {
            val name = context.resources.getResourceEntryName(plane)
            (inks + R.color.ink_quiet).forEach { assertReadable(name, it, colour(plane)) }
        }
        assertReadable("field", R.color.ink, colour(R.color.field))
        assertReadable("field", R.color.ink_quiet, colour(R.color.field))
        assertReadable("tonal", R.color.ink, colour(R.color.tonal))
        assertReadable("primary", R.color.on_primary, colour(R.color.primary))

        // Glassy
        for (wallpaper in listOf(Color.BLACK, Color.WHITE)) {
            for (veil in listOf(R.color.glass_veil_blurred, R.color.glass_veil_plain)) {
                val behind = ColorUtils.compositeColors(colour(veil), wallpaper)
                val card = ColorUtils.compositeColors(colour(R.color.glass_card), behind)
                val field = ColorUtils.compositeColors(colour(R.color.glass_field), card)
                val tonal = ColorUtils.compositeColors(colour(R.color.glass_tonal), card)
                val on = "over ${if (wallpaper == Color.BLACK) "black" else "white"}"
                assertReadable("the veil $on", R.color.ink, behind)
                assertReadable("the veil $on", R.color.glass_ink_quiet, behind)
                (inks + R.color.glass_ink_quiet).forEach { assertReadable("a glass card $on", it, card) }
                assertReadable("a glass field $on", R.color.ink, field)
                assertReadable("a glass badge $on", R.color.ink, tonal)

                val pill = ColorUtils.compositeColors(colour(R.color.glass_bar), behind)
                listOf(R.color.ink, R.color.glass_ink_quiet).forEach { assertReadable("a glass pill $on", it, pill) }
                // There these two only colour the padlock.
                listOf(R.color.caution, R.color.danger).forEach { assertReadable("a glass pill $on", it, pill, WCAG_ICON) }
            }
        }

        // A glass sheet, over the dimmed page beneath it
        val dim = TypedValue().also { context.resources.getValue(R.dimen.glass_sheet_dim, it, true) }.float
        for (page in listOf(Color.BLACK, Color.WHITE)) {
            val dimmed = ColorUtils.blendARGB(page, Color.BLACK, dim)
            for (glass in listOf(R.color.glass_sheet, R.color.glass_thick)) {
                val sheet = ColorUtils.compositeColors(colour(glass), dimmed)
                val planes = listOf(R.color.glass_card, R.color.glass_tonal).map { ColorUtils.compositeColors(colour(it), sheet) }
                for (plane in planes + sheet) {
                    assertReadable("a glass sheet", R.color.ink, plane)
                    assertReadable("a glass sheet", R.color.glass_ink_quiet, plane)
                }
            }
        }

        // A private tab's glass pills have no veil under them, so that they stay its own colour
        for (wallpaper in listOf(Color.BLACK, Color.WHITE)) {
            val pill = ColorUtils.compositeColors(colour(R.color.private_glass), wallpaper)
            assertReadable("a private glass pill", R.color.private_ink, pill)
            assertReadable("a private glass pill", R.color.private_ink_quiet, pill)
        }

        // Private tabs, and the results in Diagnostics, whose tint lies on a card
        assertReadable("a private bar", R.color.private_ink, colour(R.color.private_page))
        assertReadable("a private field", R.color.private_ink, colour(R.color.private_field))
        assertReadable("a private field", R.color.private_ink_quiet, colour(R.color.private_field))
        for (tint in listOf(R.color.good_tint, R.color.caution_tint, R.color.danger_tint)) {
            val plane = ColorUtils.compositeColors(colour(tint), colour(R.color.card))
            assertReadable("a result", R.color.ink_quiet, plane)
        }
    }

    private companion object {
        const val WCAG_AA = 4.5
        const val WCAG_ICON = 3.0
    }
}
