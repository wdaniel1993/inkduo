package io.github.wdaniel1993.inkduo.app

import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.Pt
import io.github.wdaniel1993.inkduo.core.ink.InkPoint
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import kotlin.math.cos
import kotlin.math.sin

/** Synthetic ink for a bot move: dashed (Owl's style) and shaped so the board shows the move. */
object BotInk {
    fun line(a: Pt, b: Pt): Stroke = Stroke(
        listOf(
            InkPoint(a.x, a.y, 1f),
            InkPoint((a.x + b.x) / 2f, (a.y + b.y) / 2f, 1f),
            InkPoint(b.x, b.y, 1f),
        ),
    )

    /** An O mark inside [area], clear of the cell borders. */
    fun oMark(area: Area, pressure: Float = 1f): Stroke {
        val cx = (area.left + area.right) / 2f
        val cy = (area.top + area.bottom) / 2f
        val r = minOf(area.width, area.height) * 0.28f
        val pts = ArrayList<InkPoint>()
        for (i in 0..24) {
            val a = Math.toRadians(i * 15.0)
            pts.add(InkPoint(cx + r * cos(a).toFloat(), cy + r * sin(a).toFloat(), pressure))
        }
        return Stroke(pts)
    }
}
