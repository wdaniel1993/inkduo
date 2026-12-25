package io.github.wdaniel1993.inkduo.core.snap

import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.Pt
import io.github.wdaniel1993.inkduo.core.ink.InkPoint
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import kotlin.math.sqrt

/** The cell a stroke mostly lies in: [share] is the fraction of the drawn length inside it. */
data class CellSnap(val row: Int, val col: Int, val share: Float)

/** Shared snapping for the grid games (spec section 6): to a cell, an edge or a node. */
object Snap {

    /**
     * The cell holding most of the total stroke length across all [strokes] (a multi-stroke mark
     * such as an X counts as one move). Returns null when the winning cell holds less than
     * [threshold] of the drawn length, which means "ask for a redraw".
     */
    fun cell(strokes: List<Stroke>, area: Area, rows: Int, cols: Int, threshold: Float): CellSnap? {
        if (strokes.isEmpty() || rows <= 0 || cols <= 0 || area.width <= 0f || area.height <= 0f) return null
        val cellW = area.width / cols
        val cellH = area.height / rows
        val lengths = DoubleArray(rows * cols)
        for (stroke in strokes) {
            val points = stroke.points
            for (i in 1 until points.size) {
                val x0 = points[i - 1].x
                val y0 = points[i - 1].y
                val x1 = points[i].x
                val y1 = points[i].y
                for (r in 0 until rows) {
                    val top = area.top + r * cellH
                    val bottom = top + cellH
                    for (c in 0 until cols) {
                        val left = area.left + c * cellW
                        val len = clippedLength(x0, y0, x1, y1, left, top, left + cellW, bottom)
                        if (len > 0f) lengths[r * cols + c] += len.toDouble()
                    }
                }
            }
        }
        var total = 0.0
        for (len in lengths) total += len
        if (total <= 0.0) return null
        var best = 0
        for (i in lengths.indices) if (lengths[i] > lengths[best]) best = i
        val share = (lengths[best] / total).toFloat()
        if (share < threshold) return null
        return CellSnap(best / cols, best % cols, share)
    }

    /** The nearest node within [maxDistance], or null. Ties go to the earlier node. */
    fun nearest(point: InkPoint, nodes: List<Pt>, maxDistance: Float): Int? {
        var best = -1
        var bestDist = maxDistance
        for (i in nodes.indices) {
            val dx = nodes[i].x - point.x
            val dy = nodes[i].y - point.y
            val d = sqrt(dx * dx + dy * dy)
            if (d <= maxDistance && (best < 0 || d < bestDist)) {
                best = i
                bestDist = d
            }
        }
        return if (best < 0) null else best
    }

    /** Length of the segment (x0,y0)-(x1,y1) inside the rectangle; Liang-Barsky clipping. */
    fun clippedLength(
        x0: Float, y0: Float, x1: Float, y1: Float,
        left: Float, top: Float, right: Float, bottom: Float,
    ): Float {
        val dx = x1 - x0
        val dy = y1 - y0
        var t0 = 0f
        var t1 = 1f
        fun clip(p: Float, q: Float): Boolean {
            if (p == 0f) return q >= 0f
            val r = q / p
            if (p < 0f) {
                if (r > t1) return false
                if (r > t0) t0 = r
            } else {
                if (r < t0) return false
                if (r < t1) t1 = r
            }
            return true
        }
        if (!clip(-dx, x0 - left)) return 0f
        if (!clip(dx, right - x0)) return 0f
        if (!clip(-dy, y0 - top)) return 0f
        if (!clip(dy, bottom - y0)) return 0f
        val span = t1 - t0
        if (span <= 0f) return 0f
        return span * sqrt(dx * dx + dy * dy)
    }
}
