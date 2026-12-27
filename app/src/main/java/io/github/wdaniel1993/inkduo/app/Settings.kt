package io.github.wdaniel1993.inkduo.app

import android.content.Context
import android.hardware.input.InputManager
import android.os.Build
import android.view.InputDevice
import com.onyx.android.sdk.api.device.epd.EpdController
import io.github.wdaniel1993.inkduo.InkduoApp

/**
 * The on/off settings kept in SharedPreferences ("inkduo"). Defaults follow the device:
 * finger drawing is on only where there is no pen (the MotionEvent fallback), off on a BOOX or
 * any tablet with a pen where a resting palm must never draw. The player's own choice always
 * wins once set.
 */
object Settings {
    const val PREFS = "inkduo"

    /** Player preference for finger drawing; unset means "on only without a pen". */
    const val KEY_FINGER_DRAWING = "fingerDrawing"

    /** The app language: "system" (default), "en" or "de". */
    const val KEY_LANGUAGE = "language"
    const val LANGUAGE_SYSTEM = "system"
    const val LANGUAGE_ENGLISH = "en"
    const val LANGUAGE_GERMAN = "de"

    fun language(context: Context): String = prefs(context).getString(KEY_LANGUAGE, LANGUAGE_SYSTEM) ?: LANGUAGE_SYSTEM

    fun setLanguage(context: Context, value: String) {
        prefs(context).edit().putString(KEY_LANGUAGE, value).apply()
    }

    /** Tidy lines in the duels; unset means on. */
    const val KEY_TIDY_LINES = "tidyLines"

    /** Scribble to erase in the drawing games; unset means off. */
    const val KEY_SCRIBBLE_ERASE = "scribbleToErase"

    /** A pen was used on this device once: remembered so the finger-drawing default stays off. */
    const val KEY_PEN_SEEN = "penSeen"

    /** Samsung's S Pen feature flag (all S Pen tablets report it). */
    private const val SAMSUNG_SPEN_FEATURE = "com.sec.feature.spen_usp"

    /**
     * The BOOX Onyx raw pen surface: only where the Onyx SDK initialised on a BOOX (or an Onyx
     * EPD panel). Never opened on a Samsung — its S Pen comes through the MotionEvent fallback.
     */
    fun isOnyx(): Boolean = InkduoApp.sdkReady && isOnyxTablet()

    /**
     * True where the device has a pen: a BOOX, an input device that reports a stylus, a Samsung
     * S Pen tablet, or once a pen was used here (remembered across sessions).
     */
    fun hasPen(context: Context): Boolean =
        isOnyx() || penSeen(context) || hasStylus(context) || hasSamsungPen(context)

    @Volatile private var cachedOnyx: Boolean? = null
    @Volatile private var cachedStylus: Boolean? = null
    @Volatile private var cachedSamsungPen: Boolean? = null

    /** Tests that change the pretend device features call this. */
    internal fun resetDevicePenCacheForTests() {
        cachedOnyx = null
        cachedStylus = null
        cachedSamsungPen = null
    }

    /** True once a pen was used on the MotionEvent fallback (remembered forever). */
    fun penSeen(context: Context): Boolean = prefs(context).getBoolean(KEY_PEN_SEEN, false)

    /** Remember that a pen was used here; finger drawing then defaults to off. */
    fun rememberPen(context: Context) {
        if (!penSeen(context)) prefs(context).edit().putBoolean(KEY_PEN_SEEN, true).apply()
    }

    /** Finger drawing: on by default only without a pen, and switchable once chosen. */
    fun fingerDrawing(context: Context): Boolean =
        prefs(context).getBoolean(KEY_FINGER_DRAWING, !hasPen(context))

    fun setFingerDrawing(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean(KEY_FINGER_DRAWING, on).apply()
    }

    /** Tidy lines in the duels: on by default, the original strokes stay saved. */
    fun tidyLines(context: Context): Boolean = prefs(context).getBoolean(KEY_TIDY_LINES, true)

    fun setTidyLines(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean(KEY_TIDY_LINES, on).apply()
    }

    /** Scribble to erase (Squiggle, Folded Monster, Two Halves): off by default. */
    fun scribbleToErase(context: Context): Boolean = prefs(context).getBoolean(KEY_SCRIBBLE_ERASE, false)

    fun setScribbleToErase(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean(KEY_SCRIBBLE_ERASE, on).apply()
    }

    /** True when the switch is on and the stroke is a tight zigzag scribble gesture. */
    fun isEraseScribble(context: Context, stroke: io.github.wdaniel1993.inkduo.core.ink.Stroke): Boolean =
        scribbleToErase(context) && io.github.wdaniel1993.inkduo.core.game.ScribbleErase.isScribble(stroke, context.resources.displayMetrics.density)

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** BOOX brand/model, or an EPD panel with pen pressure; a phone or emulator has no pen. */
    private fun isOnyxTablet(): Boolean {
        val id = "${Build.MANUFACTURER} ${Build.BRAND} ${Build.MODEL}".lowercase()
        if ("onyx" in id || "boox" in id) return true
        return runCatching { EpdController.getMaxTouchPressure() > 0 }.getOrDefault(false)
    }

    /** An attached input device reports a stylus digitizer (SOURCE_STYLUS). */
    private fun hasStylus(context: Context): Boolean = cachedStylus ?: runCatching {
        val input = context.getSystemService(Context.INPUT_SERVICE) as? InputManager ?: return false
        input.inputDeviceIds.any { id ->
            val sources = input.getInputDevice(id)?.sources ?: 0
            (sources and InputDevice.SOURCE_STYLUS) == InputDevice.SOURCE_STYLUS
        }
    }.getOrDefault(false).also { cachedStylus = it }

    /** Samsung reports its S Pen tablets through a system feature. */
    private fun hasSamsungPen(context: Context): Boolean = cachedSamsungPen ?: runCatching {
        context.packageManager.hasSystemFeature(SAMSUNG_SPEN_FEATURE)
    }.getOrDefault(false).also { cachedSamsungPen = it }
}
