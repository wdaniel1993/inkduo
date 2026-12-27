package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.content.Context
import android.content.res.Configuration

/**
 * Base for every screen. Tablets and small tablets use their own density. A phone (narrower
 * than 600 dp) does not get a second layout: the whole app is scaled evenly so the screen counts
 * as [BASE_WIDTH_DP] wide — dialogs, boards, pen tolerances and line widths all follow the
 * overridden density, so everything that fits at 600 dp fits a phone.
 */
open class InkActivity : Activity() {

    override fun attachBaseContext(newBase: Context) {
        val dm = newBase.resources.displayMetrics
        // Decide by the smallest width, never the current one: a phone turned sideways is still
        // a phone (and phones are kept in portrait on every screen anyway).
        val smallestPx = minOf(dm.widthPixels, dm.heightPixels)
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
        val narrow = smallestDp < NARROW_WIDTH_DP
        if (narrow) cfg.fontScale = minOf(cfg.fontScale, 1f)
        if (smallestDp < BASE_WIDTH_DP) {
            val scaledDensity = smallestPx / BASE_WIDTH_DP.toFloat()
            cfg.densityDpi = Math.round(160f * scaledDensity)
        }
        val fontScale = cfg.fontScale
        applyOverrideConfiguration(cfg)
        super.attachBaseContext(newBase)
        if (smallestDp < BASE_WIDTH_DP) {
            val scaledDensity = smallestPx / BASE_WIDTH_DP.toFloat()
            // Some platforms keep the display density in the base context; pin the app's density.
            val res = resources
            res.displayMetrics.density = scaledDensity
            res.displayMetrics.scaledDensity = scaledDensity * fontScale
            res.displayMetrics.densityDpi = Math.round(160f * scaledDensity)
            res.configuration.densityDpi = Math.round(160f * scaledDensity)
        }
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
    }
}
