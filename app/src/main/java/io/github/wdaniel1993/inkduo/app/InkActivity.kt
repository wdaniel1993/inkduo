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
        if (smallestDp < BASE_WIDTH_DP) {
            val scaledDensity = smallestPx / BASE_WIDTH_DP.toFloat()
            cfg.densityDpi = Math.round(160f * scaledDensity)
            // A phone's enlarged system font must not cut labels off: the app keeps its own sizes.
            cfg.fontScale = minOf(cfg.fontScale, 1f)
        }
        applyOverrideConfiguration(cfg)
        super.attachBaseContext(newBase)
        if (smallestDp < BASE_WIDTH_DP) {
            val scaledDensity = smallestPx / BASE_WIDTH_DP.toFloat()
            // Some platforms keep the display density in the base context; pin the app's density.
            val res = resources
            res.displayMetrics.density = scaledDensity
            res.displayMetrics.scaledDensity = scaledDensity
            res.displayMetrics.densityDpi = Math.round(160f * scaledDensity)
            res.configuration.densityDpi = Math.round(160f * scaledDensity)
        }
    }

    companion object {
        /** The narrowest width the design is built for; phones below it are scaled up to it. */
        const val BASE_WIDTH_DP = 600
    }
}
