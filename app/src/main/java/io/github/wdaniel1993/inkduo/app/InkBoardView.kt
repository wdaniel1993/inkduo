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

    private val paths = ArrayList<Path>()
    private var afterDraw: (() -> Unit)? = null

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

    /** Redraw, then run [action] once the new frame has been drawn. */
    fun redrawThen(action: () -> Unit) {
        if (width == 0 || height == 0 || !isAttachedToWindow) {
            // Nothing will be drawn yet: run at once rather than leaving the pen paused.
            post(action)
            return
        }
        afterDraw = action
        invalidate()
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
        val action = afterDraw
        afterDraw = null
        if (action != null) post(action)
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
