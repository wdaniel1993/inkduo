package io.github.wdaniel1993.inkduo.core.ink

/**
 * Platform-independent stroke state for the MotionEvent fallback: which pointer is drawing and
 * what has been sampled so far. Pure Kotlin so the pointer rules can be unit tested.
 */
class StrokeTracker {

    private val points = ArrayList<InkPoint>()
    private var activePointerId = NONE

    /** Points of the stroke in progress (for the view's live preview). */
    val live: List<InkPoint> get() = points

    /** Pointer id of the stroke in progress, or null when no stroke is active. */
    val active: Int? get() = if (activePointerId == NONE) null else activePointerId

    val tracking: Boolean get() = activePointerId != NONE

    /** The first pointer of the gesture went down. Only a drawing tool starts a stroke. */
    fun down(pointerId: Int, draws: Boolean, x: Float, y: Float, pressure: Float) {
        points.clear()
        activePointerId = NONE
        if (draws) {
            activePointerId = pointerId
            points.add(InkPoint(x, y, pressure))
        }
    }

    /** Another pointer went down while the gesture is already in progress. */
    fun pointerDown(pointerId: Int, draws: Boolean, x: Float, y: Float, pressure: Float) {
        if (activePointerId != NONE || !draws) return
        activePointerId = pointerId
        points.add(InkPoint(x, y, pressure))
    }

    /** Samples of the active pointer: batched history first, then the current point. */
    fun move(history: List<InkPoint>, x: Float, y: Float, pressure: Float) {
        if (activePointerId == NONE) return
        points.addAll(history)
        points.add(InkPoint(x, y, pressure))
    }

    /** The last pointer went up (ACTION_UP). Returns the finished stroke, if any. */
    fun up(x: Float, y: Float, pressure: Float): Stroke? {
        if (activePointerId == NONE) return null
        points.add(InkPoint(x, y, pressure))
        return finish()
    }

    /** Some pointer went up (ACTION_POINTER_UP). Ends the stroke only for its own pointer. */
    fun pointerUp(pointerId: Int): Stroke? = if (pointerId == activePointerId) finish() else null

    /** The gesture was cancelled or the pointer vanished: drop the stroke. */
    fun cancel() {
        points.clear()
        activePointerId = NONE
    }

    private fun finish(): Stroke? {
        val stroke = if (points.isNotEmpty()) Stroke(points.toList()) else null
        points.clear()
        activePointerId = NONE
        return stroke
    }

    companion object {
        /** No pointer is drawing. */
        const val NONE = -1
    }
}
