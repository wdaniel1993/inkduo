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
 * Every gesture is consumed, so the board keeps receiving events when a palm rests down first
 * and a pen arrives second; the pointer rules live in [StrokeTracker] and are unit tested.
 * shortcut: no area/excluded clipping — the board view is the only input surface in this app.
 */
class BasicInkSurface(private val view: View) : InkSurface {

    private var listener: StrokeListener? = null
    private var enabled = false
    private var fingerDrawing = false
    private val tracker = StrokeTracker()
    private var downReported = false

    /** Points of the stroke in progress, for the view's live preview. */
    fun liveStroke(): List<InkPoint> = tracker.live

    /** Leaves input disabled until the caller enables it (see [setInputEnabled]). */
    override fun open(area: Rect, excluded: List<Rect>, listener: StrokeListener) {
        this.listener = listener
        tracker.cancel()
    }

    override fun setInputEnabled(enabled: Boolean) {
        this.enabled = enabled
        if (!enabled) {
            if (downReported) reportUp() // a pause mid-stroke ends it: the caller loses nothing else
            tracker.cancel()
        }
    }

    override fun setInkVisible(visible: Boolean) = Unit // the app's own copy is the only thing drawn

    override fun setFingerDrawing(enabled: Boolean) {
        fingerDrawing = enabled
    }

    /** The caller has already redrawn its own copy; a full refresh is that draw again. */
    override fun refresh(full: Boolean, region: Rect?) {
        if (full) view.invalidate()
    }

    override fun close() {
        listener = null
        enabled = false
        tracker.cancel()
    }

    fun onTouchEvent(event: MotionEvent): Boolean {
        if (!enabled) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                tracker.down(event.getPointerId(0), draws(event.getToolType(0)), event.getX(0), event.getY(0), event.getPressure(0))
                if (tracker.active != null) reportDown()
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                val i = event.actionIndex
                tracker.pointerDown(
                    event.getPointerId(i), draws(event.getToolType(i)),
                    event.getX(i), event.getY(i), event.getPressure(i),
                )
                if (tracker.active != null) reportDown()
            }
            MotionEvent.ACTION_MOVE -> {
                val id = tracker.active ?: return true // a finger-only gesture: consumed and ignored
                val index = event.findPointerIndex(id)
                if (index < 0) {
                    tracker.cancel()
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
                        reportUp()
                        emit(tracker.up(event.getX(index), event.getY(index), event.getPressure(index)))
                    } else {
                        reportUp()
                        tracker.cancel()
                    }
                }
            }
            MotionEvent.ACTION_POINTER_UP -> {
                val id = tracker.active
                val stroke = tracker.pointerUp(event.getPointerId(event.actionIndex))
                if (id != null && tracker.active == null) reportUp()
                emit(stroke)
            }
            MotionEvent.ACTION_CANCEL -> {
                if (downReported) reportUp()
                tracker.cancel()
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
        if (stroke != null) listener?.onStroke(stroke)
    }

    private fun draws(toolType: Int) = toolType != MotionEvent.TOOL_TYPE_FINGER || fingerDrawing
}
