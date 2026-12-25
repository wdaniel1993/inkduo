package io.github.wdaniel1993.inkduo.app

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.MotionEvent
import android.view.View
import io.github.wdaniel1993.inkduo.core.game.DrawnStroke
import io.github.wdaniel1993.inkduo.core.game.InkStyle
import io.github.wdaniel1993.inkduo.core.ink.MaskGeometry
import io.github.wdaniel1993.inkduo.core.ink.basic.BasicInkSurface

/**
 * The app's own copy of the page ink: every committed stroke, redrawn as a still image
 * (design rule 4). Raw native ink never stays on screen: the pen is paused after each stroke and
 * the page is redrawn from here.
 */
@SuppressLint("ClickableViewAccessibility") // a drawing surface: touches are ink, not clicks
class InkBoardView(context: Context) : View(context) {

    /** Non-null only on the MotionEvent fallback; raw input goes through the Onyx SDK instead. */
    var fallback: BasicInkSurface? = null

    /** Board artwork under the ink (grid, dots, owned-box patterns, ball ring, ticks). */
    var underlay: ((Canvas) -> Unit)? = null

    /**
     * Masking (spec 4.3). While a fold [maskStrip] is set, strokes before [visibleFrom] are
     * clipped to that strip and strokes from [visibleFrom] on stay visible; with [visibleFrom] at
     * the stroke count everything is hidden except the strip. Null shows every stroke.
     */
    var maskStrip: MaskGeometry.Strip? = null
    var visibleFrom = 0

    /** Style the fallback's live preview is drawn in. */
    var liveStyle: InkStyle = InkStyle.SOLID

    /** Called once per presented frame: requests coalesce and a full refresh is never downgraded. */
    var onFrameDrawn: ((full: Boolean) -> Unit)? = null

    private val strokes = ArrayList<DrawnStroke>()
    private val palette = InkPalette(resources.displayMetrics.density)
    private val guidePaint = Paint().apply {
        color = Color.GRAY
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * resources.displayMetrics.density
    }
    private var pending = false
    private var pendingFull = false
    private var scheduled = false

    val strokeCount: Int get() = strokes.size

    /** A snapshot of the committed ink, e.g. to save a session. */
    fun strokes(): List<DrawnStroke> = strokes.toList()

    fun add(stroke: DrawnStroke) {
        strokes.add(stroke)
    }

    fun truncate(count: Int) {
        while (strokes.size > count) strokes.removeAt(strokes.size - 1)
    }

    fun clearStrokes() {
        strokes.clear()
    }

    /** Ask for a redraw; [onFrameDrawn] fires once the new frame has been presented. */
    fun requestRedraw(full: Boolean) {
        pending = true
        pendingFull = pendingFull || full
        if (width == 0 || height == 0 || !isAttachedToWindow) {
            // Nothing will be drawn: deliver now rather than leaving the pen paused.
            deliver()
            return
        }
        invalidate()
    }

    /** Drop a pending delivery, e.g. when the Activity stops. */
    fun cancelPending() {
        pending = false
        pendingFull = false
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val fallback = fallback
        if (fallback != null && fallback.onTouchEvent(event)) return true
        return super.onTouchEvent(event)
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(Color.WHITE)
        underlay?.invoke(canvas)
        val split = minOf(visibleFrom, strokes.size)
        val strip = maskStrip
        if (strip != null) {
            canvas.save()
            canvas.clipRect(0f, strip.top.toFloat(), width.toFloat(), strip.bottom.toFloat())
            for (i in 0 until split) palette.draw(canvas, strokes[i])
            canvas.restore()
            if (strip.bottom > strip.top) {
                canvas.drawLine(0f, strip.top.toFloat(), width.toFloat(), strip.top.toFloat(), guidePaint)
                canvas.drawLine(0f, strip.bottom.toFloat(), width.toFloat(), strip.bottom.toFloat(), guidePaint)
            }
        } else {
            for (i in 0 until split) palette.draw(canvas, strokes[i])
        }
        for (i in split until strokes.size) palette.draw(canvas, strokes[i])
        val live = fallback?.liveStroke()
        if (live != null && live.isNotEmpty()) palette.drawPath(canvas, live, liveStyle)
        if (pending) scheduleDelivery()
    }

    /**
     * Deliver after the frame has been committed (API 29+), with a posted fallback in case no
     * frame commit arrives. Both paths call [deliver], which is idempotent.
     */
    private fun scheduleDelivery() {
        if (scheduled) return
        scheduled = true
        val observer = viewTreeObserver
        if (observer.isAlive) observer.registerFrameCommitCallback { deliver() }
        post { deliver() }
    }

    private fun deliver() {
        scheduled = false
        if (!pending) return
        val full = pendingFull
        pending = false
        pendingFull = false
        onFrameDrawn?.invoke(full)
    }
}
