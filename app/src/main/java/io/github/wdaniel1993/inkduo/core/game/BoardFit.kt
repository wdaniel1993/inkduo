package io.github.wdaniel1993.inkduo.core.game

import io.github.wdaniel1993.inkduo.core.ink.InkPoint
import io.github.wdaniel1993.inkduo.core.ink.Stroke

/**
 * One board moved into another: every point takes one [scale] (never stretched, so both axes
 * keep their ratio) and lands at ([dx], [dy]) plus the scaled coordinate, centred in the target.
 */
data class BoardFrame(val scale: Float, val dx: Float, val dy: Float) {

    fun map(p: Pt): Pt = Pt(dx + p.x * scale, dy + p.y * scale)

    fun map(p: InkPoint): InkPoint = InkPoint(dx + p.x * scale, dy + p.y * scale, p.pressure)

    fun map(stroke: Stroke): Stroke = Stroke(stroke.points.map { map(it) })

    fun map(area: Area): Area = Area(dx + area.left * scale, dy + area.top * scale, dx + area.right * scale, dy + area.bottom * scale)
}

/**
 * Saved games must not depend on the window size (Growing Map's rule, one shared way for every
 * game): a board saved on one rectangle is fitted into the rectangle of the board it is opened
 * on — one uniform scale, centred, never stretched. The fitted rectangle keeps the saved board's
 * own shape, so fitting back and forth always derives the same rectangle from the target size
 * and only float rounding can move a point (see BoardFitTest: 20 changes move no point by 1 px).
 */
object BoardFit {

    /** The frame that fits [from] into [to] at one scale, centred. */
    fun between(from: Area, to: Area): BoardFrame {
        require(from.width > 0f && from.height > 0f && to.width > 0f && to.height > 0f) {
            "cannot fit $from into $to"
        }
        val scale = minOf(to.width / from.width, to.height / from.height)
        val dx = to.left + (to.width - from.width * scale) / 2f - from.left * scale
        val dy = to.top + (to.height - from.height * scale) / 2f - from.top * scale
        return BoardFrame(scale, dx, dy)
    }

    /** [from] fitted into [to]: the rectangle the saved board takes on the new board. */
    fun fitted(from: Area, to: Area): Area = between(from, to).map(from)

    /** True when the two rectangles already are the same board (within the saved-area tolerance). */
    fun same(from: Area, to: Area): Boolean = from.width > 0f && from.height > 0f && from.isCloseTo(to)
}
