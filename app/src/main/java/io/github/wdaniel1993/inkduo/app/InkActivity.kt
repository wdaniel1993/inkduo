package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import android.widget.LinearLayout

/**
 * Base for every screen. Tablets and small tablets use their own density. A phone (narrower
 * than 600 dp) does not get a second layout: the whole app is scaled evenly so the screen counts
 * as [BASE_WIDTH_DP] wide — dialogs, boards, pen tolerances and line widths all follow the
 * overridden density, so everything that fits at 600 dp fits a phone.
 *
 * A window wider than tall (split screen, a resizable window, or an Android 16+ large screen that
 * ignores the portrait lock) keeps the app's portrait page: a centred 3:4 column
 * ([PORTRAIT_ASPECT]) laid out at [BASE_WIDTH_DP] wide — the 600 x 800 dp phone page. The strips
 * beside the page are paper and nothing is cut off. Finger and MotionEvent touches land where the
 * ink is because the framework moves them into the board's coordinates through the view
 * hierarchy. The Onyx raw-drawing surface is handed the board view itself; that the SDK offsets
 * it by the view's window position in a shifted page is relied on but NOT yet verified on the
 * tablet (see docs/rules-notes.md).
 */
open class InkActivity : Activity() {

    /** The width of the centred portrait page in px, or 0 in a normal portrait window. */
    private var frameWidthPx: Int = 0

    /** The window's own size in dp when this screen was built (rebuilt when it changes). */
    private var attachWidthDp: Int = 0
    private var attachHeightDp: Int = 0

    override fun attachBaseContext(newBase: Context) {
        val dm = newBase.resources.displayMetrics
        attachWidthDp = newBase.resources.configuration.screenWidthDp
        attachHeightDp = newBase.resources.configuration.screenHeightDp
        // Decide by the smallest width, never the current one: a phone turned sideways is still
        // a phone (and phones are kept in portrait on every screen anyway).
        val landscapeWindow = dm.widthPixels > dm.heightPixels
        val smallestPx = if (landscapeWindow) dm.heightPixels else minOf(dm.widthPixels, dm.heightPixels)
        val smallestDp = smallestPx / dm.density
        val cfg = Configuration(newBase.resources.configuration)
        // The chosen language (System / English / Deutsch), applied together with the scaling:
        // all resources, dialogs, rules, prompts and the default locale (dates) follow it.
        val systemLocale = newBase.resources.configuration.locales[0] ?: java.util.Locale.getDefault()
        val chosenLanguage = Settings.language(newBase)
        val locale = when (chosenLanguage) {
            Settings.LANGUAGE_ENGLISH -> java.util.Locale.ENGLISH
            Settings.LANGUAGE_GERMAN -> java.util.Locale.GERMAN
            else -> systemLocale
        }
        cfg.setLocale(locale)
        java.util.Locale.setDefault(locale)
        appliedLanguage = chosenLanguage
        // Narrow screens (phones, and 600-679 dp devices with the narrow chrome) keep the app's
        // own label sizes: an enlarged system font must not cut anything off.
        val narrow = landscapeWindow || smallestDp < NARROW_WIDTH_DP
        if (narrow) cfg.fontScale = minOf(cfg.fontScale, 1f)
        // The page the app lays itself out in. In a landscape window it is 3/4 of the window's
        // height wide and the full height tall, scaled so it is exactly [BASE_WIDTH_DP] x
        // [PORTRAIT_HEIGHT_DP] dp (600 x 800, the phone page). In portrait it is the smallest
        // side, scaled up to 600 dp below that.
        val scaledDensity = when {
            landscapeWindow -> dm.heightPixels / PORTRAIT_HEIGHT_DP.toFloat()
            smallestDp < BASE_WIDTH_DP -> smallestPx / BASE_WIDTH_DP.toFloat()
            else -> dm.density
        }
        val framePx = if (landscapeWindow) Math.round(BASE_WIDTH_DP * scaledDensity) else smallestPx
        val scaleToBase = landscapeWindow || smallestDp < BASE_WIDTH_DP
        if (scaleToBase) cfg.densityDpi = Math.round(160f * scaledDensity)
        if (landscapeWindow) {
            // The app's window is the centred portrait page, not the whole window: the resources
            // report the page (600 x 800 dp) so every narrow-layout rule and board size agrees
            // with what the views are actually measured at.
            cfg.screenWidthDp = BASE_WIDTH_DP
            cfg.screenHeightDp = PORTRAIT_HEIGHT_DP
            cfg.smallestScreenWidthDp = BASE_WIDTH_DP
        }
        val fontScale = cfg.fontScale
        applyOverrideConfiguration(cfg)
        super.attachBaseContext(newBase)
        val res = resources
        if (scaleToBase) {
            // Some platforms keep the display density in the base context; pin the app's density.
            res.displayMetrics.density = scaledDensity
            res.displayMetrics.scaledDensity = scaledDensity * fontScale
            res.displayMetrics.densityDpi = Math.round(160f * scaledDensity)
            res.configuration.densityDpi = Math.round(160f * scaledDensity)
        }
        if (landscapeWindow) {
            frameWidthPx = framePx
            res.displayMetrics.widthPixels = framePx
            res.displayMetrics.heightPixels = dm.heightPixels
            res.configuration.screenWidthDp = BASE_WIDTH_DP
            res.configuration.screenHeightDp = PORTRAIT_HEIGHT_DP
            res.configuration.smallestScreenWidthDp = BASE_WIDTH_DP
        }
    }

    /**
     * The manifest keeps `configChanges` (orientation, screenSize, screenLayout), so the platform
     * does not rebuild the activity when the window turns or is resized. The page, density and
     * resources are decided at attach time, so a live flip between portrait and landscape (split
     * screen drag, a resized window, an Android 16+ large screen) recreates the screen instead —
     * and so does a resize that keeps the orientation (a window dragged narrower), because the
     * boards would otherwise keep the pixel area of the old window while the save fits only on
     * layout. Rebuilding starts from the saved session, which is fitted to the new board.
     */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val nowLandscape = newConfig.orientation == Configuration.ORIENTATION_LANDSCAPE
        val resized = newConfig.screenWidthDp > 0 && newConfig.screenHeightDp > 0 &&
            attachWidthDp > 0 && attachHeightDp > 0 &&
            (newConfig.screenWidthDp != attachWidthDp || newConfig.screenHeightDp != attachHeightDp)
        if (nowLandscape != (frameWidthPx > 0) || resized) recreate()
    }

    override fun onContentChanged() {
        super.onContentChanged()
        applyPortraitFrame()
    }

    /**
     * In a window wider than tall the page is the centred 3:4 column and the rest of the window
     * is paper. Runs on every [setContentView], so a screen that replaces its content keeps the
     * frame.
     */
    private fun applyPortraitFrame() {
        if (frameWidthPx <= 0) return
        val content = findViewById<View>(android.R.id.content) ?: return
        val parent = content.parent as? ViewGroup ?: return
        content.layoutParams = when (parent) {
            is LinearLayout -> LinearLayout.LayoutParams(frameWidthPx, MATCH_PARENT).apply {
                gravity = Gravity.CENTER_HORIZONTAL
            }
            is FrameLayout -> FrameLayout.LayoutParams(frameWidthPx, MATCH_PARENT).apply {
                gravity = Gravity.CENTER_HORIZONTAL
            }
            else -> return
        }
        window.decorView.setBackgroundColor(Design.PAPER)
    }

    /** The language value this activity was created with. */
    private var appliedLanguage: String = Settings.LANGUAGE_SYSTEM

    /** True when the saved language differs from the one this activity was created with. */
    protected fun languageChanged(): Boolean = Settings.language(this) != appliedLanguage

    companion object {

        /** The narrowest width the design is built for; phones below it are scaled up to it. */
        const val BASE_WIDTH_DP = 600
        /** Below this width the tighter narrow chrome is used (phone and 600-679 dp devices). */
        const val NARROW_WIDTH_DP = 680
        /** The portrait page's width as a share of its height: 600 x 800 dp. */
        const val PORTRAIT_ASPECT = 0.75f
        /** The portrait page's height in dp (the 3:4 page at [BASE_WIDTH_DP] wide). */
        const val PORTRAIT_HEIGHT_DP = 800
    }
}
