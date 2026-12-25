package io.github.wdaniel1993.inkduo.app

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.view.MotionEvent
import android.view.View
import io.github.wdaniel1993.inkduo.core.ink.InkPoint
import io.github.wdaniel1993.inkduo.core.ink.MaskGeometry
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import io.github.wdaniel1993.inkduo.core.ink.basic.BasicInkSurface

/** The app's own copy of the ink: every committed stroke, redrawn as a still image. */
@SuppressLint("ClickableViewAccessibility") // a drawing surface: touches are ink, not clicks
class InkBoardView(context: Context) : View(context) {

    /** Non-null only on the MotionEvent fallback; raw input goes through the Onyx SDK instead. */
    var fallback: BasicInkSurface? = null

    var masked = false

    /**
     * Called once per presented frame: redraws requested while a frame is pending coalesce into
     * one delivery, and a full (GC) refresh requested by any of them is never downgraded.
     */
    var onFrameDrawn: ((full: Boolean) -> Unit)? = null

    private val paths = ArrayList<Path>()
    private var pending = false
    private var pendingFull = false
    private var scheduled = false

    private val inkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = 4f * resources.displayMetrics.density
    }
    private val maskPaint = Paint().apply { color = Color.WHITE }
    private val guidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.GRAY
        style = Paint.Style.STROKE
        strokeWidth = 1f * resources.displayMetrics.density
    }

    fun addStroke(stroke: Stroke) {
        paths.add(stroke.toPath())
    }

    fun clearStrokes() {
        paths.clear()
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
        for (path in paths) canvas.drawPath(path, inkPaint)
        val live = fallback?.liveStroke()
        if (live != null && live.isNotEmpty()) canvas.drawPath(live.toPath(), inkPaint)
        if (masked) drawMask(canvas)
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

    private fun drawMask(canvas: Canvas) {
        val strip = MaskGeometry.strip(height)
        if (strip.bottom <= strip.top) return
        val top = strip.top.toFloat()
        val bottom = strip.bottom.toFloat()
        canvas.drawRect(0f, 0f, width.toFloat(), top, maskPaint)
        canvas.drawRect(0f, bottom, width.toFloat(), height.toFloat(), maskPaint)
        canvas.drawLine(0f, top, width.toFloat(), top, guidePaint)
        canvas.drawLine(0f, bottom, width.toFloat(), bottom, guidePaint)
    }

    private fun Stroke.toPath(): Path = points.toPath()

    private fun List<InkPoint>.toPath(): Path {
        val pts = this
        return Path().apply {
            val first = pts.first()
            moveTo(first.x, first.y)
            // A single tap is a dot: a zero-length segment with a round cap draws it.
            if (pts.size == 1) lineTo(first.x + 0.01f, first.y)
            for (i in 1 until pts.size) lineTo(pts[i].x, pts[i].y)
        }
    }
}
