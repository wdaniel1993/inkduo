package io.github.wdaniel1993.inkduo.core.game

import io.github.wdaniel1993.inkduo.core.ink.InkPoint
import io.github.wdaniel1993.inkduo.core.ink.Stroke

/**
 * Cutting a pen stroke at a vertical seam (the fold of Two Halves). A stroke that crosses the seam
 * is really cut: the piece ends at the computed crossing point, and if the pen comes back into the
 * own half a new piece starts there — no ink is ever laid along the seam itself.
 */
object SeamCut {

    private const val EPS = 0.01f

    /** The pieces of [stroke] that lie inside the own half: left of [seam] for Fox, right for Owl. */
    fun cut(stroke: Stroke, seam: Float, keepLeft: Boolean): List<Stroke> {
        if (stroke.points.isEmpty()) return emptyList()
        fun inside(p: InkPoint): Boolean = if (keepLeft) p.x <= seam else p.x >= seam
        val out = ArrayList<Stroke>()
        var current = ArrayList<InkPoint>()
        fun add(p: InkPoint) {
            val last = current.lastOrNull()
            if (last == null || Math.abs(last.x - p.x) > EPS || Math.abs(last.y - p.y) > EPS) current.add(p)
        }
        fun flush() {
            if (current.size >= 2) out.add(Stroke(current.toList()))
            current = ArrayList()
        }
        for (i in stroke.points.indices) {
            val p = stroke.points[i]
            if (i == 0) {
                if (inside(p)) add(p)
                continue
            }
            val q = stroke.points[i - 1]
            val pIn = inside(p)
            val qIn = inside(q)
            when {
                pIn && qIn -> {
                    if (current.isEmpty()) add(q)
                    add(p)
                }
                qIn && !pIn -> {
                    if (current.isEmpty()) add(q)
                    add(crossing(q, p, seam))
                    flush()
                }
                !qIn && pIn -> {
                    flush()
                    add(crossing(q, p, seam))
                    add(p)
                }
                else -> Unit // both outside the own half: nothing to keep
            }
        }
        flush()
        return out
    }

    private fun crossing(a: InkPoint, b: InkPoint, seam: Float): InkPoint {
        val dx = b.x - a.x
        val t = if (dx == 0f) 0f else ((seam - a.x) / dx).coerceIn(0f, 1f)
        return InkPoint(seam, a.y + (b.y - a.y) * t, a.pressure + (b.pressure - a.pressure) * t)
    }
}
