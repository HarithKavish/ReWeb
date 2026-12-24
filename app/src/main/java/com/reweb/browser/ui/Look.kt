package com.reweb.browser.ui

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Bundle
import android.util.TypedValue
import android.view.MenuItem
import android.view.View
import android.view.Window
import android.view.WindowManager
import androidx.annotation.AttrRes
import androidx.annotation.ColorInt
import androidx.annotation.RequiresApi
import androidx.annotation.StyleRes
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import com.reweb.browser.R
import com.reweb.browser.ReWebApplication
import java.util.function.Consumer

/** Light or dark, or whichever the phone is using. */
enum class ThemeMode(val nightMode: Int) {
    LIGHT(AppCompatDelegate.MODE_NIGHT_NO),
    DARK(AppCompatDelegate.MODE_NIGHT_YES),
    SYSTEM(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
}

/** Solid pages and cards, or frosted panes over the phone's wallpaper. */
enum class Finish { DEFAULT, GLASSY }

/** What the screens share about how they are dressed. Colours themselves live in the resources. */
object Look {

    /** How far the wallpaper is blurred behind Glassy, in dp: its light stays, its shapes go. */
    private const val BLUR_DP = 28

    fun isDark(context: Context): Boolean =
        context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
            Configuration.UI_MODE_NIGHT_YES

    /** Whether the wallpaper behind Glassy is blurred now: battery saver and some phones turn it off. */
    fun blurs(context: Context): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            ContextCompat.getSystemService(context, WindowManager::class.java)?.isCrossWindowBlurEnabled == true

    @ColorInt
    fun themeColor(context: Context, @AttrRes attr: Int): Int {
        val value = TypedValue()
        context.theme.resolveAttribute(attr, value, true)
        return if (value.resourceId != 0) ContextCompat.getColor(context, value.resourceId) else value.data
    }

    /**
     * Status and navigation bars that take the window's own colour, with icons that can be read
     * on it. A web page behind the bars gives them its own colours instead.
     */
    @Suppress("DEPRECATION")
    fun dressBars(activity: AppCompatActivity, @ColorInt statusColor: Int? = null, @ColorInt navigationColor: Int? = null) {
        val window = activity.window
        window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
        val darkIcons = statusColor?.let(::isLight) ?: !isDark(activity)
        val navigationDarkIcons = navigationColor?.let(::isLight) ?: !isDark(activity)

        window.statusBarColor = when {
            // Before Android 6 the icons are always white.
            Build.VERSION.SDK_INT < Build.VERSION_CODES.M && (statusColor == null || darkIcons) ->
                ContextCompat.getColor(activity, R.color.status_bar_legacy)
            else -> statusColor ?: Color.TRANSPARENT
        }
        window.navigationBarColor =
            // Before Android 8.1 the navigation icons are always white.
            if (navigationDarkIcons && Build.VERSION.SDK_INT < Build.VERSION_CODES.O_MR1) Color.BLACK
            else navigationColor ?: Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) window.isNavigationBarContrastEnforced = false

        // The WindowInsetsController equivalent is API 30+, and the browser's fullscreen
        // mode uses these flags too; mixing the two leaves one overwriting the other.
        var flags = 0
        if (darkIcons && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags = flags or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        }
        if (navigationDarkIcons && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            flags = flags or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        }
        window.decorView.systemUiVisibility = flags
    }

    /** Whether dark icons read better on [color] than white ones. */
    private fun isLight(@ColorInt color: Int): Boolean {
        val opaque = ColorUtils.setAlphaComponent(color, 255)
        return ColorUtils.calculateContrast(Color.BLACK, opaque) > ColorUtils.calculateContrast(Color.WHITE, opaque)
    }

    /** The colour behind everything: the page, or the veil over the wallpaper. */
    fun dressBackground(window: Window, context: Context, finish: Finish, blurred: Boolean) {
        val color = if (finish == Finish.DEFAULT) R.color.page else veil(blurred)
        window.setBackgroundDrawable(ColorDrawable(ContextCompat.getColor(context, color)))
    }

    private fun veil(blurred: Boolean) = if (blurred) R.color.glass_veil_blurred else R.color.glass_veil_plain

    /** What the floating pills are made of in Glassy, a private tab's in its own colour. */
    fun glassPill(context: Context, isPrivate: Boolean): Drawable {
        fun colour(id: Int) = ContextCompat.getColor(context, id)
        val lineWidth = context.resources.displayMetrics.density
        return if (isPrivate) {
            GlassPill(colour(R.color.private_glass), line = colour(R.color.private_edge), lineWidth = lineWidth)
        } else {
            GlassPill(
                colour(veil(blurs(context))), colour(R.color.glass_bar),
                line = colour(R.color.glass_hairline), lineWidth = lineWidth
            )
        }
    }

    /** A Glassy sheet blurs the page beneath it. Where the phone does not blur, it is nearly solid. */
    fun dressSheet(window: Window, context: Context) {
        val blurred = blurs(context)
        val color = if (blurred) R.color.glass_sheet else R.color.glass_thick
        val radius = context.resources.getDimension(R.dimen.sheet_radius)
        window.setBackgroundDrawable(SheetGlass(ContextCompat.getColor(context, color), radius))
        if (blurred && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) blurBehind(window, context)
    }

    @RequiresApi(Build.VERSION_CODES.S)
    fun blurBehind(window: Window, context: Context) {
        window.setBackgroundBlurRadius((BLUR_DP * context.resources.displayMetrics.density).toInt())
    }
}

/**
 * A screen in the look chosen under Personalisation.
 *
 * Light and dark need nothing here: AppCompat changes them on open screens itself. The style
 * does, because a window's theme is fixed once it is made, so a new style makes the window anew.
 */
abstract class LookActivity : AppCompatActivity() {

    protected val app: ReWebApplication get() = application as ReWebApplication

    /** This screen's theme when Glassy is chosen. */
    @get:StyleRes
    protected open val glassTheme: Int = R.style.Theme_ReWeb_Settings_Glass

    private lateinit var finishMade: Finish
    protected val isGlassy: Boolean get() = finishMade == Finish.GLASSY
    private var blurListener: Any? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        finishMade = app.settings.finish
        if (finishMade == Finish.GLASSY) setTheme(glassTheme)
        super.onCreate(savedInstanceState)
        dressWindow()
    }

    protected fun dressWindow() {
        Look.dressBackground(window, this, finishMade, Look.blurs(this))
        Look.dressBars(this)
    }

    override fun onStart() {
        super.onStart()
        if (finishMade == Finish.GLASSY && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) listenForBlur()
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun listenForBlur() {
        Look.blurBehind(window, this)
        // Called at once with the present state, and again when battery saver changes it.
        val listener = Consumer<Boolean> { on ->
            Look.dressBackground(window, this, finishMade, on)
            onBlurChanged()
        }
        windowManager.addCrossWindowBlurEnabledListener(mainExecutor, listener)
        blurListener = listener
    }

    /** The phone began or stopped blurring, which the thickness of the glass goes by. */
    protected open fun onBlurChanged() = Unit

    override fun onStop() {
        super.onStop()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) stopListeningForBlur()
    }

    @RequiresApi(Build.VERSION_CODES.S)
    @Suppress("UNCHECKED_CAST")
    private fun stopListeningForBlur() {
        (blurListener as? Consumer<Boolean>)?.let(windowManager::removeCrossWindowBlurEnabledListener)
        blurListener = null
    }

    override fun onResume() {
        super.onResume()
        if (app.settings.finish != finishMade) recreate()
    }

    /** The arrow in the title bar, on the screens that have one. */
    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) {
            finish()
            return true
        }
        return super.onOptionsItemSelected(item)
    }
}
