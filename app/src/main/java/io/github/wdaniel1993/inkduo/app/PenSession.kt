package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.graphics.Rect
import android.os.Build
import com.onyx.android.sdk.api.device.epd.EpdController
import io.github.wdaniel1993.inkduo.InkduoApp
import io.github.wdaniel1993.inkduo.R
import io.github.wdaniel1993.inkduo.core.ink.InkSurface
import io.github.wdaniel1993.inkduo.core.ink.MaskGeometry
import io.github.wdaniel1993.inkduo.core.ink.StrokeListener
import io.github.wdaniel1993.inkduo.core.ink.basic.BasicInkSurface
import io.github.wdaniel1993.inkduo.core.ink.onyx.OnyxInkSurface

/**
 * Owns the pen surface for one Activity: open/close, pause → redraw → refresh → resume
 * (spec section 7), fold-strip masking and the "screen is covered" pause.
 *
 * Every state change follows the same rule: pause raw input, let the app draw its own copy, and
 * only then refresh — a refresh issued before the draw would publish the stale frame.
 */
class PenSession(private val activity: Activity, private val board: InkBoardView) {

    /** A finished stroke, in view pixels. */
    var onStroke: ((io.github.wdaniel1993.inkduo.core.ink.Stroke) -> Unit)? = null

    /** Called after every presented frame (e.g. to update a redraw counter). */
    var onRedrawn: (() -> Unit)? = null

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

    fun onCreate() {
        onOnyx = InkduoApp.sdkReady && isOnyxTablet()
        board.onFrameDrawn = { full -> onFrameDrawn(full) }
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
        board.cancelPending()
        surface?.setInputEnabled(false)
    }

    fun onDestroy() {
        surface?.close()
        surface = null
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

    /** Pause the pen while a sheet covers the board (handover). The mask alone never pauses it. */
    fun setPaused(on: Boolean) {
        if (paused == on) return
        paused = on
        if (on) {
            surface?.setInputEnabled(false)
        } else {
            requestRedraw(full = false)
        }
    }

    /** Pause the pen and ask for a redraw; the refresh happens in [onFrameDrawn]. */
    fun requestRedraw(full: Boolean) {
        surface?.setInputEnabled(false)
        board.requestRedraw(full)
    }

    private fun onFrameDrawn(full: Boolean) {
        val s = surface ?: return
        if (!started) {
            s.setInputEnabled(false)
            return
        }
        s.refresh(full)
        s.setInputEnabled(!paused)
        onRedrawn?.invoke()
    }

    private fun openSurface() {
        if (board.width == 0 || board.height == 0) return
        if (surface != null && board.width == openedWidth && board.height == openedHeight) return
        openedWidth = board.width
        openedHeight = board.height
        surface?.close()
        val area = Rect(0, 0, board.width, board.height)
        val listener = StrokeListener { stroke -> onStroke?.invoke(stroke) }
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
}
