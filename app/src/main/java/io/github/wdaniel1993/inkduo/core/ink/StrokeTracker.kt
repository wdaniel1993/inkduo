package io.github.wdaniel1993.inkduo.core.ink

/**
 * Platform-independent stroke state for the MotionEvent fallback: which pointer is drawing and
 * what has been sampled so far. Pure Kotlin so the pointer rules can be unit tested.
 *
 * With finger drawing on, a pen always wins: a pen pointer arriving mid-stroke cancels the
 * finger stroke and takes over ([PointerResult.REPLACED]). A second finger cancels the finger
 * stroke ([PointerResult.CANCELLED]) and further fingers of that gesture are ignored until it
 * ends; a palm or finger landing while the pen draws is ignored too.
 */
class StrokeTracker {

    /** What [pointerDown] did with an additional pointer. */
    enum class PointerResult { IGNORED, STARTED, REPLACED, CANCELLED }

    private val points = ArrayList<InkPoint>()
    private var activePointerId = NONE
    private var activePen = false
    private var fingersBlocked = false

    /** Points of the stroke in progress (for the view's live preview). */
    val live: List<InkPoint> get() = points

    /** Pointer id of the stroke in progress, or null when no stroke is active. */
    val active: Int? get() = if (activePointerId == NONE) null else activePointerId

    val tracking: Boolean get() = activePointerId != NONE

    /** The first pointer of the gesture went down. Only a drawing tool starts a stroke. */
    fun down(pointerId: Int, draws: Boolean, x: Float, y: Float, pressure: Float, pen: Boolean = false) {
        points.clear()
        activePointerId = NONE
        activePen = false
        fingersBlocked = false
        if (draws) {
            activePointerId = pointerId
            activePen = pen
            points.add(InkPoint(x, y, pressure))
        }
    }

    /** Another pointer went down while the gesture is already in progress. */
    fun pointerDown(
        pointerId: Int,
        draws: Boolean,
        x: Float,
        y: Float,
        pressure: Float,
        pen: Boolean = false,
    ): PointerResult {
        if (activePointerId != NONE) {
            if (pen) {
                if (activePen) return PointerResult.IGNORED // a second pen pointer mid-stroke
                // A pen cancels a finger stroke and takes over — but only when it may draw or
                // erase here: an eraser tip or held button in a game without an Eraser must not
                // take over (it would ink when lifted).
                if (!draws) return PointerResult.IGNORED
                points.clear()
                activePointerId = pointerId
                activePen = true
                fingersBlocked = false
                points.add(InkPoint(x, y, pressure))
                return PointerResult.REPLACED
            }
            if (activePen) return PointerResult.IGNORED // a palm or finger does not disturb the pen
            // A second finger cancels the finger stroke; the gesture draws nothing more.
            points.clear()
            activePointerId = NONE
            activePen = false
            fingersBlocked = true
            return PointerResult.CANCELLED
        }
        if (!draws) return PointerResult.IGNORED
        if (pen) {
            fingersBlocked = false
        } else if (fingersBlocked) {
            return PointerResult.IGNORED
        }
        activePointerId = pointerId
        activePen = pen
        points.add(InkPoint(x, y, pressure))
        return PointerResult.STARTED
    }

    /** Samples of the active pointer: batched history first, then the current point. */
    fun move(history: List<InkPoint>, x: Float, y: Float, pressure: Float) {
        if (activePointerId == NONE) return
        points.addAll(history)
        points.add(InkPoint(x, y, pressure))
    }

    /** The last pointer went up (ACTION_UP): clears a cancelled gesture, returns the stroke if any. */
    fun up(x: Float, y: Float, pressure: Float): Stroke? {
        fingersBlocked = false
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
        activePen = false
        fingersBlocked = false
    }

    private fun finish(): Stroke? {
        val stroke = if (points.isNotEmpty()) Stroke(points.toList()) else null
        points.clear()
        activePointerId = NONE
        activePen = false
        return stroke
    }

    companion object {
        /** No pointer is drawing. */
        const val NONE = -1
    }
}
