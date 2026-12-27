package io.github.wdaniel1993.inkduo.app

import android.content.Context
import android.os.Build
import com.onyx.android.sdk.api.device.epd.EpdController
import io.github.wdaniel1993.inkduo.InkduoApp

/**
 * The on/off settings kept in SharedPreferences ("inkduo"). Defaults follow the device:
 * finger drawing is on only where there is no pen (the MotionEvent fallback), off on a BOOX
 * where a resting palm must never draw.
 */
object Settings {
    const val PREFS = "inkduo"

    /** Player preference for finger drawing; unset means "on only without a pen". */
    const val KEY_FINGER_DRAWING = "fingerDrawing"

    /** Tidy lines in the duels; unset means on. */
    const val KEY_TIDY_LINES = "tidyLines"

    /** True on a BOOX tablet where raw pen input is available (a phone has no pen). */
    fun hasPen(): Boolean = InkduoApp.sdkReady && isOnyxTablet()

    /** Finger drawing: on by default only without a pen, and switchable once chosen. */
    fun fingerDrawing(context: Context): Boolean =
        prefs(context).getBoolean(KEY_FINGER_DRAWING, !hasPen())

    fun setFingerDrawing(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean(KEY_FINGER_DRAWING, on).apply()
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** BOOX brand/model, or an EPD panel with pen pressure; a phone or emulator has no pen. */
    private fun isOnyxTablet(): Boolean {
        val id = "${Build.MANUFACTURER} ${Build.BRAND} ${Build.MODEL}".lowercase()
        if ("onyx" in id || "boox" in id) return true
        return runCatching { EpdController.getMaxTouchPressure() > 0 }.getOrDefault(false)
    }
}
