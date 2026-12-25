package io.github.wdaniel1993.inkduo.app

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import io.github.wdaniel1993.inkduo.core.game.DrawnStroke
import io.github.wdaniel1993.inkduo.core.game.InkStyle
import io.github.wdaniel1993.inkduo.core.ink.InkPoint

/** Black ink for the three stroke styles (design rule 3: no colour needed). */
class InkPalette(private val density: Float) {

    private val paints: Map<InkStyle, Paint> = InkStyle.entries.associateWith { style ->
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            this.style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            strokeWidth = (if (style == InkStyle.HEAVY) 7f else 4f) * density
            if (style == InkStyle.DASHED) pathEffect = DashPathEffect(floatArrayOf(12f * density, 9f * density), 0f)
        }
    }

    fun paint(style: InkStyle): Paint = paints.getValue(style)

    fun draw(canvas: Canvas, stroke: DrawnStroke) = drawPath(canvas, stroke.stroke.points, stroke.style)

    fun drawPath(canvas: Canvas, points: List<InkPoint>, style: InkStyle) {
        canvas.drawPath(path(points), paint(style))
    }

    private fun path(points: List<InkPoint>): Path = Path().apply {
        val first = points.first()
        moveTo(first.x, first.y)
        // A single tap is a dot: a zero-length segment with a round cap draws it.
        if (points.size == 1) lineTo(first.x + 0.01f, first.y)
        for (i in 1 until points.size) lineTo(points[i].x, points[i].y)
    }
}
