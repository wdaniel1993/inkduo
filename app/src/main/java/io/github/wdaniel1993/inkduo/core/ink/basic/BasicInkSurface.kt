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
 */
class BasicInkSurface(private val view: View) : InkSurface {

    private var listener: StrokeListener? = null
    private var enabled = false
    private var points = ArrayList<InkPoint>()

    override fun open(area: Rect, excluded: List<Rect>, listener: StrokeListener) {
        this.listener = listener
        enabled = true
        points = ArrayList()
    }

    override fun setInputEnabled(enabled: Boolean) {
        this.enabled = enabled
        if (!enabled) points = ArrayList()
    }

    override fun setInkVisible(visible: Boolean) = Unit // our own copy is always what is drawn

    override fun refresh(full: Boolean) = view.invalidate()

    override fun close() {
        listener = null
        enabled = false
        points = ArrayList()
    }

    fun onTouchEvent(event: MotionEvent): Boolean {
        if (!enabled) return false
        if (event.getToolType(0) == MotionEvent.TOOL_TYPE_FINGER) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                points = ArrayList()
                add(event, event.actionIndex)
            }
            MotionEvent.ACTION_MOVE -> {
                for (i in 0 until event.historySize) points.add(historical(event, i))
                add(event, event.actionIndex)
            }
            MotionEvent.ACTION_UP -> {
                add(event, event.actionIndex)
                if (points.isNotEmpty()) listener?.onStroke(Stroke(points))
                points = ArrayList()
            }
            else -> return false
        }
        return true
    }

    private fun add(event: MotionEvent, index: Int) {
        points.add(InkPoint(event.getX(index), event.getY(index), event.getPressure(index)))
    }

    private fun historical(event: MotionEvent, index: Int) =
        InkPoint(event.getHistoricalX(index), event.getHistoricalY(index), event.getHistoricalPressure(index))
}
