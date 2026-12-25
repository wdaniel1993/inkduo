package io.github.wdaniel1993.inkduo.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.view.MotionEvent
import android.view.View
import io.github.wdaniel1993.inkduo.core.ink.MaskGeometry
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import io.github.wdaniel1993.inkduo.core.ink.basic.BasicInkSurface

/** The app's own copy of the ink: every committed stroke, redrawn as a still image. */
class InkBoardView(context: Context) : View(context) {

    /** Non-null only on the MotionEvent fallback; raw input goes through the Onyx SDK instead. */
    var fallback: BasicInkSurface? = null

    var masked = false

    private val paths = ArrayList<Path>()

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

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val fallback = fallback
        if (fallback != null && fallback.onTouchEvent(event)) return true
        return super.onTouchEvent(event)
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(Color.WHITE)
        for (path in paths) canvas.drawPath(path, inkPaint)
        if (masked) drawMask(canvas)
    }

    private fun drawMask(canvas: Canvas) {
        val strip = MaskGeometry.strip(height)
        val top = strip.top.toFloat()
        val bottom = strip.bottom.toFloat()
        canvas.drawRect(0f, 0f, width.toFloat(), top, maskPaint)
        canvas.drawRect(0f, bottom, width.toFloat(), height.toFloat(), maskPaint)
        canvas.drawLine(0f, top, width.toFloat(), top, guidePaint)
        canvas.drawLine(0f, bottom, width.toFloat(), bottom, guidePaint)
    }

    private fun Stroke.toPath(): Path = Path().apply {
        val first = points.first()
        moveTo(first.x, first.y)
        // A single tap is a dot: a zero-length segment with a round cap draws it.
        if (points.size == 1) lineTo(first.x + 0.01f, first.y)
        for (i in 1 until points.size) lineTo(points[i].x, points[i].y)
    }
}
