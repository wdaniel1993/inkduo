package io.github.wdaniel1993.inkduo.core.ink

import android.graphics.Rect

/** Called once per finished stroke. */
fun interface StrokeListener {
    fun onStroke(stroke: Stroke)
}

/** Spec section 6: the pen surface the games draw on, above the Onyx SDK or the MotionEvent fallback. */
interface InkSurface {
    /** Enable pen input inside [area], keeping the [excluded] rects (buttons) out of it. */
    fun open(area: Rect, excluded: List<Rect>, listener: StrokeListener)

    /** Pause or resume pen input. While paused the screen refreshes normally. */
    fun setInputEnabled(enabled: Boolean)

    /** Show or hide the live raw ink without pausing input. */
    fun setInkVisible(visible: Boolean)

    /** Redraw the screen; [full] asks for a clean (GC) refresh that clears ghosting. */
    fun refresh(full: Boolean)

    fun close()
}
