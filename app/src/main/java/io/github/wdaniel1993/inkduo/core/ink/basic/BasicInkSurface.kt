package io.github.wdaniel1993.inkduo.core.ink.basic

import android.graphics.Rect
import android.view.MotionEvent
import android.view.View
import io.github.wdaniel1993.inkduo.core.ink.InkPoint
import io.github.wdaniel1993.inkduo.core.ink.InkSurface
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import io.github.wdaniel1993.inkduo.core.ink.StrokeListener

/**
 * MotionEvent fallback for the emulator and non-BOOX devices: stylus and mouse draw, fingers
 * are left to the UI. The view forwards its touch events here via [onTouchEvent].
 *
 * One active pointer per stroke: the pointer that went down first. A second finger resting on
 * the screen neither starts a stroke nor breaks the one in progress.
 * shortcut: no area/excluded clipping — the board view is the only input surface in this app.
 */
class BasicInkSurface(private val view: View) : InkSurface {

    private var listener: StrokeListener? = null
    private var enabled = false
    private var points = ArrayList<InkPoint>()
    private var activePointerId = MotionEvent.INVALID_POINTER_ID

    /** Points of the stroke in progress, for the view's live preview. */
    fun liveStroke(): List<InkPoint> = points

    override fun open(area: Rect, excluded: List<Rect>, listener: StrokeListener) {
        this.listener = listener
        enabled = true
        cancel()
    }

    override fun setInputEnabled(enabled: Boolean) {
        this.enabled = enabled
        if (!enabled) cancel()
    }

    override fun setInkVisible(visible: Boolean) = Unit // the app's own copy is the only thing drawn

    override fun refresh(full: Boolean) = view.invalidate()

    override fun close() {
        listener = null
        enabled = false
        cancel()
    }

    fun onTouchEvent(event: MotionEvent): Boolean {
        if (!enabled) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (!draws(event.getToolType(0))) return false
                points = ArrayList()
                activePointerId = event.getPointerId(0)
                add(event, 0)
                view.invalidate()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val index = activeIndex(event) ?: return false
                for (h in 0 until event.historySize) {
                    points.add(
                        InkPoint(
                            event.getHistoricalX(h, index),
                            event.getHistoricalY(h, index),
                            event.getHistoricalPressure(h, index),
                        ),
                    )
                }
                add(event, index)
                view.invalidate()
                return true
            }
            MotionEvent.ACTION_UP -> {
                val index = activeIndex(event)
                if (index != null) add(event, index)
                finish()
                return true
            }
            MotionEvent.ACTION_POINTER_UP -> {
                // Only the stroke's own pointer lifting ends it; fingers coming and going do not.
                if (event.getPointerId(event.actionIndex) == activePointerId) {
                    finish()
                    return true
                }
                return activePointerId != MotionEvent.INVALID_POINTER_ID
            }
            MotionEvent.ACTION_POINTER_DOWN -> return activePointerId != MotionEvent.INVALID_POINTER_ID
            MotionEvent.ACTION_CANCEL -> {
                val active = activePointerId != MotionEvent.INVALID_POINTER_ID
                cancel()
                return active
            }
            else -> return false
        }
    }

    /** Pointer index of the stroke's own pointer; null when the stroke is no longer active. */
    private fun activeIndex(event: MotionEvent): Int? {
        if (activePointerId == MotionEvent.INVALID_POINTER_ID) return null
        val index = event.findPointerIndex(activePointerId)
        if (index < 0) {
            cancel() // the pointer vanished without an UP (lost capture): drop the stroke
            return null
        }
        return index
    }

    private fun finish() {
        val stroke = if (points.isNotEmpty()) Stroke(points) else null
        points = ArrayList()
        activePointerId = MotionEvent.INVALID_POINTER_ID
        view.invalidate()
        if (stroke != null) listener?.onStroke(stroke)
    }

    private fun cancel() {
        points = ArrayList()
        activePointerId = MotionEvent.INVALID_POINTER_ID
        view.invalidate()
    }

    private fun add(event: MotionEvent, index: Int) {
        points.add(InkPoint(event.getX(index), event.getY(index), event.getPressure(index)))
    }

    private fun draws(toolType: Int) = toolType != MotionEvent.TOOL_TYPE_FINGER
}
