package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.content.pm.ApplicationInfo
import android.graphics.Rect
import android.os.Build
import android.os.SystemClock
import android.util.Log
import android.view.View
import com.onyx.android.sdk.api.device.epd.EpdController
import io.github.wdaniel1993.inkduo.InkduoApp
import io.github.wdaniel1993.inkduo.R
import io.github.wdaniel1993.inkduo.core.ink.InkSurface
import io.github.wdaniel1993.inkduo.core.ink.MaskGeometry
import io.github.wdaniel1993.inkduo.core.ink.StrokeListener
import io.github.wdaniel1993.inkduo.core.ink.basic.BasicInkSurface
import io.github.wdaniel1993.inkduo.core.ink.onyx.OnyxInkSurface
import io.github.wdaniel1993.inkduo.core.ink.onyx.OnyxRefresh

/**
 * Owns the pen surface for one Activity: open/close, pause → redraw → refresh → resume
 * (spec section 7), fold-strip masking, the "screen is covered" pause and the refresh budget:
 * a clean GC refresh only when the caller asks (game start, game end, handover, reveal, every
 * 15 moves), every other frame a fast partial refresh of the board's changed [Rect] plus the
 * [chrome] views (the status line).
 *
 * Every state change follows the same rule: pause raw input, let the app draw its own copy, and
 * only then refresh — a refresh issued before the draw would publish the stale frame. In a
 * debuggable (test) build the time from pen lift to pen ready again is logged as
 * `pen lift to ready: N ms`.
 */
class PenSession(private val activity: Activity, private val board: InkBoardView) {

    /** A finished stroke, in view pixels. */
    var onStroke: ((io.github.wdaniel1993.inkduo.core.ink.Stroke) -> Unit)? = null

    /** Called after every presented frame (e.g. to update a redraw counter). */
    var onRedrawn: (() -> Unit)? = null

    /** Called with the pen-off time of a stroke's frame (milliseconds), debug builds only. */
    var onTiming: ((Long) -> Unit)? = null

    /** Small views outside the board refreshed whole (fast) with every partial redraw. */
    var chrome: List<View> = emptyList()

    /** The fold strip the view may show while masking (spec 4.3), or null when nothing is hidden. */
    var maskStrip: MaskGeometry.Strip? = null
        private set

    /** Paused: a full-screen sheet (handover) covers the board, so the pen must not draw. */
    var paused = false
        private set

    private var surface: InkSurface? = null
    private var onOnyx = false
    private var started = false
    private var openedWidth = 0
    private var openedHeight = 0

    /** Uptime of the pen lift waiting for its frame, 0 when nothing is being measured. */
    private var liftAt = 0L
    private val logTiming = (activity.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0

    fun onCreate() {
        onOnyx = InkduoApp.sdkReady && isOnyxTablet()
        board.onFrameDrawn = { full, region -> onFrameDrawn(full, region) }
        board.addOnLayoutChangeListener { _, l, t, r, b, ol, ot, or, ob ->
            if (r - l != or - ol || b - t != ob - ot) openSurface()
        }
        board.post { openSurface() }
    }

    fun onStart() {
        started = true
        if (surface != null) requestRedraw(full = true)
    }

    fun onStop() {
        started = false
        liftAt = 0L
        board.cancelPending()
        surface?.setInputEnabled(false)
    }

    fun onDestroy() {
        surface?.close()
        surface = null
        liftAt = 0L
    }

    /** True when raw pen input comes from the BOOX SDK, false on the MotionEvent fallback. */
    val rawPen: Boolean get() = onOnyx

    fun sourceName(): String =
        activity.getString(if (onOnyx) R.string.source_onyx else R.string.source_fallback)

    fun setMask(strip: MaskGeometry.Strip?) {
        if (maskStrip == strip) return
        maskStrip = strip
        board.maskStrip = strip
        requestRedraw(full = true)
    }

    /**
     * Pause or resume pen input (a sheet or dialog covers the board, or a game is over). It only
     * switches input; the caller asks for the redraw that shows what is under the sheet.
     */
    fun setPaused(on: Boolean) {
        if (paused == on) return
        paused = on
        if (on) {
            surface?.setInputEnabled(false)
        } else if (started) {
            surface?.setInputEnabled(true)
        }
    }

    /** Refresh one small view now (whole, fast); used for the test-build timing label. */
    fun refreshView(view: View) {
        if (!onOnyx) return
        if (view.isAttachedToWindow && view.width > 0 && view.height > 0) {
            OnyxRefresh.partial(view, Rect(0, 0, view.width, view.height))
        }
    }

    /**
     * Pause the pen and ask for a redraw; the refresh happens in [onFrameDrawn]. [full] asks for a
     * clean GC refresh; otherwise only [region] (board view pixels) is refreshed, or the whole
     * board when [region] is null.
     */
    fun requestRedraw(full: Boolean, region: Rect? = null) {
        surface?.setInputEnabled(false)
        board.requestRedraw(full, region)
    }

    private fun onFrameDrawn(full: Boolean, region: Rect?) {
        val s = surface ?: return
        if (!started) {
            s.setInputEnabled(false)
            return
        }
        if (full) {
            s.refresh(full = true, region = null)
        } else {
            s.refresh(full = false, region = region)
            if (onOnyx) {
                for (view in chrome) refreshView(view)
            }
        }
        s.setInputEnabled(!paused)
        logLiftToReady(full, region)
        onRedrawn?.invoke()
    }

    /** In a debuggable build: the time the pen was off between the lift and being ready again. */
    private fun logLiftToReady(full: Boolean, region: Rect?) {
        val lift = liftAt
        if (lift == 0L) return
        liftAt = 0L
        if (paused) return
        val ms = SystemClock.uptimeMillis() - lift
        if (logTiming) {
            val mode = if (full) "GC" else if (region != null) "partial" else "partial all"
            Log.i(TAG, "pen lift to ready: $ms ms ($mode)")
        }
        onTiming?.invoke(ms)
    }

    private fun openSurface() {
        if (board.width == 0 || board.height == 0) return
        if (surface != null && board.width == openedWidth && board.height == openedHeight) return
        openedWidth = board.width
        openedHeight = board.height
        surface?.close()
        val area = Rect(0, 0, board.width, board.height)
        val listener = StrokeListener { stroke ->
            if (liftAt == 0L) liftAt = SystemClock.uptimeMillis()
            onStroke?.invoke(stroke)
        }
        surface = if (onOnyx) {
            OnyxInkSurface(board, 4f * activity.resources.displayMetrics.density).also {
                it.open(area, emptyList(), listener)
            }
        } else {
            BasicInkSurface(board).also {
                board.fallback = it
                it.open(area, emptyList(), listener)
            }
        }
        if (started) requestRedraw(full = true) else surface?.setInputEnabled(false)
    }

    private fun isOnyxTablet(): Boolean {
        val id = "${Build.MANUFACTURER} ${Build.BRAND} ${Build.MODEL}".lowercase()
        if ("onyx" in id || "boox" in id) return true
        return runCatching { EpdController.getMaxTouchPressure() > 0 }.getOrDefault(false)
    }

    private companion object {
        const val TAG = "inkduo"
    }
}
