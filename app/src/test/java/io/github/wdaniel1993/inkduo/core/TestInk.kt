package io.github.wdaniel1993.inkduo.core

import io.github.wdaniel1993.inkduo.core.ink.InkPoint
import io.github.wdaniel1993.inkduo.core.ink.Stroke

/** Tiny stroke builders for the rule tests. */
object TestInk {
    fun pt(x: Float, y: Float): InkPoint = InkPoint(x, y, 1f)

    /** Polyline from flat x,y pairs: `stroke(0f, 0f, 10f, 0f)` is one horizontal segment. */
    fun stroke(vararg xy: Float): Stroke = Stroke(
        xy.toList().chunked(2).map { pair -> InkPoint(pair[0], pair[1], 1f) },
    )

    fun line(x0: Float, y0: Float, x1: Float, y1: Float): Stroke = stroke(x0, y0, x1, y1)
}
