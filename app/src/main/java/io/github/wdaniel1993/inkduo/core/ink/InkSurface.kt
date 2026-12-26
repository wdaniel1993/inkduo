package io.github.wdaniel1993.inkduo.core.ink

import android.graphics.Rect

/** What the surface reports: pen down, pen up, and each finished stroke. */
interface StrokeListener {
    fun onStroke(stroke: Stroke)

    /** The pen touched the surface (a drawing tool, not a finger). */
    fun onPenDown() = Unit

    /** The pen lifted: [onStroke] follows when it drew anything. */
    fun onPenUp() = Unit
}

/** Spec section 6: the pen surface the games draw on, above the Onyx SDK or the MotionEvent fallback. */
interface InkSurface {
    /** Enable pen input inside [area], keeping the [excluded] rects (buttons) out of it. */
    fun open(area: Rect, excluded: List<Rect>, listener: StrokeListener)

    /** Pause or resume pen input. While paused the screen refreshes normally. */
    fun setInputEnabled(enabled: Boolean)

    /** Show or hide the live raw ink without pausing input. */
    fun setInkVisible(visible: Boolean)

    /**
     * Redraw the screen after the app has drawn its own frame. [full] asks for a clean (GC)
     * refresh that clears ghosting; otherwise a fast partial refresh of [region] only (view
     * pixels), or of the whole view when [region] is null.
     */
    fun refresh(full: Boolean, region: Rect? = null)

    fun close()
}
