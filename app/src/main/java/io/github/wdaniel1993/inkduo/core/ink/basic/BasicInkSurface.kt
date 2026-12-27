package io.github.wdaniel1993.inkduo.core.ink.basic

import android.graphics.Rect
import android.view.MotionEvent
import android.view.View
import io.github.wdaniel1993.inkduo.core.ink.InkPoint
import io.github.wdaniel1993.inkduo.core.ink.InkSurface
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import io.github.wdaniel1993.inkduo.core.ink.StrokeListener
import io.github.wdaniel1993.inkduo.core.ink.StrokeTracker

/**
 * MotionEvent fallback for the emulator and non-BOOX devices: stylus and mouse draw, and a
 * finger draws too once finger drawing is on (the default where there is no pen); otherwise
 * fingers are left to the UI. The view forwards its touch events here via [onTouchEvent].
 *
 * A Galaxy Tab S6 S Pen reports its eraser tip as [MotionEvent.TOOL_TYPE_ERASER] and its side
 * button in [MotionEvent.getButtonState] ([MotionEvent.BUTTON_STYLUS_PRIMARY] /
 * [MotionEvent.BUTTON_STYLUS_SECONDARY]); both become erase gestures through
 * [StrokeListener.onEraseStroke] (the side button only where the game has an Eraser, exactly
 * like the BOOX pen's own eraser), never ink. An eraser tip never lays ink in any game.
 *
 * Every gesture is consumed, so the board keeps receiving events when a palm rests down first
 * and a pen arrives second; the pointer rules live in [StrokeTracker] and are unit tested.
 * shortcut: no area/excluded clipping — the board view is the only input surface in this app.
 */
class BasicInkSurface(private val view: View) : InkSurface {

    private var listener: StrokeListener? = null
    private var enabled = false
    private var fingerDrawing = false
    private var sideErase = false
    private var eraseGesture = false
    private val tracker = StrokeTracker()
    private var downReported = false

    /** Points of the stroke in progress, for the view's live preview. */
    fun liveStroke(): List<InkPoint> = tracker.live

    /** Leaves input disabled until the caller enables it (see [setInputEnabled]). */
    override fun open(area: Rect, excluded: List<Rect>, listener: StrokeListener) {
        this.listener = listener
        eraseGesture = false
        tracker.cancel()
    }

    override fun setInputEnabled(enabled: Boolean) {
        this.enabled = enabled
        if (!enabled) {
            if (downReported) reportUp() // a pause mid-stroke ends it: the caller loses nothing else
            eraseGesture = false
            tracker.cancel()
        }
    }

    override fun setInkVisible(visible: Boolean) = Unit // the app's own copy is the only thing drawn

    override fun setFingerDrawing(enabled: Boolean) {
        fingerDrawing = enabled
    }

    /** The pen's own eraser / side button erases only where the game has an Eraser. */
    override fun setSideButtonErase(enabled: Boolean) {
        sideErase = enabled
    }

    /** The caller has already redrawn its own copy; a full refresh is that draw again. */
    override fun refresh(full: Boolean, region: Rect?) {
        if (full) view.invalidate()
    }

    override fun close() {
        listener = null
        enabled = false
        eraseGesture = false
        tracker.cancel()
    }

    fun onTouchEvent(event: MotionEvent): Boolean {
        if (!enabled) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                eraseGesture = erases(event, 0)
                tracker.down(event.getPointerId(0), draws(event, 0), event.getX(0), event.getY(0), event.getPressure(0))
                if (tracker.active == null) eraseGesture = false
                else if (!eraseGesture) reportDown()
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                val i = event.actionIndex
                val starting = tracker.active == null
                if (starting) eraseGesture = erases(event, i)
                tracker.pointerDown(
                    event.getPointerId(i), draws(event, i),
                    event.getX(i), event.getY(i), event.getPressure(i),
                )
                if (tracker.active == null) eraseGesture = false
                else if (!eraseGesture) reportDown()
            }
            MotionEvent.ACTION_MOVE -> {
                val id = tracker.active ?: return true // a finger-only gesture: consumed and ignored
                val index = event.findPointerIndex(id)
                if (index < 0) {
                    tracker.cancel()
                    eraseGesture = false
                } else {
                    val history = ArrayList<InkPoint>(event.historySize)
                    for (h in 0 until event.historySize) {
                        history.add(
                            InkPoint(
                                event.getHistoricalX(h, index),
                                event.getHistoricalY(h, index),
                                event.getHistoricalPressure(h, index),
                            ),
                        )
                    }
                    tracker.move(history, event.getX(index), event.getY(index), event.getPressure(index))
                }
            }
            MotionEvent.ACTION_UP -> {
                val id = tracker.active
                if (id != null) {
                    val index = event.findPointerIndex(id)
                    if (index >= 0) {
                        if (!eraseGesture) reportUp()
                        emit(tracker.up(event.getX(index), event.getY(index), event.getPressure(index)))
                    } else {
                        if (!eraseGesture) reportUp()
                        tracker.cancel()
                    }
                }
                eraseGesture = false
            }
            MotionEvent.ACTION_POINTER_UP -> {
                val id = tracker.active
                val stroke = tracker.pointerUp(event.getPointerId(event.actionIndex))
                if (id != null && tracker.active == null && !eraseGesture) reportUp()
                emit(stroke)
                if (tracker.active == null) eraseGesture = false
            }
            MotionEvent.ACTION_CANCEL -> {
                if (downReported) reportUp()
                tracker.cancel()
                eraseGesture = false
            }
            else -> return false
        }
        view.invalidate()
        return true
    }

    private fun reportDown() {
        if (downReported) return
        downReported = true
        listener?.onPenDown()
    }

    private fun reportUp() {
        if (!downReported) return
        downReported = false
        listener?.onPenUp()
    }

    private fun emit(stroke: Stroke?) {
        if (stroke == null) return
        if (eraseGesture) listener?.onEraseStroke(stroke) else listener?.onStroke(stroke)
    }

    /** An eraser tip always erases; a held side button erases where the game has an Eraser. */
    private fun erases(event: MotionEvent, index: Int): Boolean {
        if (event.getToolType(index) == MotionEvent.TOOL_TYPE_ERASER) return true
        if (!sideErase) return false
        val buttons = event.buttonState
        return (buttons and (MotionEvent.BUTTON_STYLUS_PRIMARY or MotionEvent.BUTTON_STYLUS_SECONDARY)) != 0
    }

    private fun draws(event: MotionEvent, index: Int): Boolean =
        erases(event, index) || event.getToolType(index) != MotionEvent.TOOL_TYPE_FINGER || fingerDrawing
}
