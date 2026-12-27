package io.github.wdaniel1993.inkduo.core.game

import io.github.wdaniel1993.inkduo.core.ink.InkPoint
import io.github.wdaniel1993.inkduo.core.ink.Stroke

/**
 * A line the player drew: one accepted pen stroke. At the seam of Two Halves a line is several
 * pieces but still one line — Undo takes it back whole, the eraser removes it whole.
 */
data class InkLine(val pieces: List<Stroke>, val owner: Int, val turn: Int) {
    val strokes: List<Stroke> get() = pieces
}

/**
 * Per-turn editing of the drawing games: Undo and Redo walk through the lines of this turn, and
 * the eraser removes whole lines of the current player (Undo brings them back). Lines of earlier
 * turns are frozen.
 */
class LineTools {

    private sealed class Op {
        data class Added(val line: InkLine) : Op()

        /** One eraser swipe may take several lines; one Undo brings all of them back. */
        data class Erased(val lines: List<InkLine>, val indices: List<Int>) : Op()
    }

    private val list = ArrayList<InkLine>()
    private val done = ArrayList<Op>()
    private val undone = ArrayList<Op>()
    private var turnStart = 0
    var turn: Int = 1
        private set
    var owner: Int = 0
        private set

    val lines: List<InkLine> get() = list

    /** All layers the board shows, in drawing order. */
    fun strokes(style: InkStyle = InkStyle.SOLID): List<DrawnStroke> =
        list.flatMap { line -> line.pieces.map { DrawnStroke(style, it) } }

    /** Lines that came before the current turn (e.g. the hidden parts of a folded draw). */
    fun strokesBeforeTurn(): Int = list.take(turnStart).sumOf { it.pieces.size }

    /** The first layer index of the given owner's lines (for masking); all layers if none. */
    fun firstLayerOf(owner: Int): Int {
        var layers = 0
        for (line in list) {
            if (line.owner == owner) return layers
            layers += line.pieces.size
        }
        return layers
    }

    /** Starts a turn: earlier lines are frozen, Undo and Redo start empty. */
    fun startTurn(owner: Int, turn: Int) {
        this.owner = owner
        this.turn = turn
        turnStart = list.size
        done.clear()
        undone.clear()
    }

    /** Appends a line of the current turn (anything undone before is forgotten). */
    fun add(line: InkLine) {
        list.add(line.copy(owner = owner, turn = turn))
        done.add(Op.Added(list.last()))
        undone.clear()
    }

    /**
     * Restores a saved line list. The lines of the current [turn] are NOT frozen: Undo walks back
     * through them (and the eraser / Back to drawing keep working), earlier turns stay frozen.
     */
    fun restore(lines: List<InkLine>, owner: Int, turn: Int) {
        list.clear()
        list.addAll(lines)
        done.clear()
        undone.clear()
        this.owner = owner
        this.turn = turn
        val first = list.indexOfFirst { it.turn == turn }
        turnStart = if (first < 0) list.size else first
        for (i in turnStart until list.size) done.add(Op.Added(list[i]))
    }

    /** Resumes an earlier turn (e.g. "Back to drawing"): its lines can be undone and erased again. */
    fun resume(owner: Int, turn: Int) {
        this.owner = owner
        this.turn = turn
        val first = list.indexOfFirst { it.turn == turn }
        turnStart = if (first < 0) list.size else first
        done.clear()
        undone.clear()
        for (i in turnStart until list.size) done.add(Op.Added(list[i]))
    }

    fun canUndo(): Boolean = done.isNotEmpty()

    fun canRedo(): Boolean = undone.isNotEmpty()

    /** Undoes the last change of this turn; true when something changed. */
    fun undo(): Boolean {
        val op = done.removeLastOrNull() ?: return false
        when (op) {
            is Op.Added -> if (list.isNotEmpty()) list.removeAt(list.size - 1)
            is Op.Erased -> for (i in op.lines.indices) list.add(minOf(op.indices[i], list.size), op.lines[i])
        }
        undone.add(op)
        return true
    }

    /** Redoes the last undone change; true when something changed. */
    fun redo(): Boolean {
        val op = undone.removeLastOrNull() ?: return false
        when (op) {
            is Op.Added -> list.add(op.line)
            is Op.Erased -> for (i in op.lines.indices.reversed()) {
                val index = op.indices[i]
                if (index in list.indices && list[index] == op.lines[i]) list.removeAt(index) else list.remove(op.lines[i])
            }
        }
        done.add(op)
        return true
    }

    /** The current player's lines of this turn hit by an erase gesture, in drawing order. */
    fun hits(hitStroke: Stroke, threshold: Float): List<InkLine> =
        list.withIndex()
            .filter { (index, line) -> index >= turnStart && line.owner == owner && StrokeHit.hits(hitStroke, line.pieces, threshold) }
            .map { it.value }

    /** The topmost line hit by the gesture, or null. */
    fun hit(hitStroke: Stroke, threshold: Float): InkLine? =
        list.withIndex()
            .filter { (index, line) -> index >= turnStart && line.owner == owner && StrokeHit.hits(hitStroke, line.pieces, threshold) }
            .maxByOrNull { it.index }
            ?.value

    /**
     * One eraser swipe removes every line of the current player of this turn that it touches;
     * one Undo brings all of them back. False when nothing is hit.
     */
    fun erase(hitStroke: Stroke, threshold: Float, minCrossings: Int = 0): Boolean {
        val taken = list.withIndex()
            .filter { (index, line) ->
                index >= turnStart && line.owner == owner && StrokeHit.hits(hitStroke, line.pieces, threshold) &&
                    (minCrossings <= 0 || StrokeHit.crossings(hitStroke, line.pieces) >= minCrossings)
            }
        if (taken.isEmpty()) return false
        val indices = taken.map { it.index }.sorted()
        val lines = indices.map { list.removeAt(it - shift(indices, it)) }
        done.add(Op.Erased(lines, indices))
        undone.clear()
        return true
    }

    private fun shift(indices: List<Int>, at: Int): Int = indices.count { it < at }

    /** Erases exactly this line (the pen's own eraser may report the line itself). */
    fun eraseLine(line: InkLine): Boolean {
        val index = list.indexOf(line)
        if (index < turnStart || line.owner != owner) return false
        list.removeAt(index)
        done.add(Op.Erased(listOf(line), listOf(index)))
        undone.clear()
        return true
    }
}

/** Does an erase gesture touch a line? Distance from the gesture's points to the line's ink. */
object StrokeHit {

    /** How many of the hit stroke's segments really cross the line's ink (not mere nearness). */
    fun crossings(hit: Stroke, pieces: List<Stroke>): Int {
        val hitSegs = segments(hit)
        if (hitSegs.isEmpty()) return 0
        var count = 0
        for ((a, b) in hitSegs) {
            var crossesInk = false
            outer@ for (piece in pieces) {
                val pts = piece.points
                for (i in 1 until pts.size) {
                    if (crosses(a, b, pts[i - 1], pts[i])) {
                        crossesInk = true
                        break@outer
                    }
                }
            }
            if (crossesInk) count++
        }
        return count
    }

    fun hits(hit: Stroke, pieces: List<Stroke>, threshold: Float): Boolean {
        if (hit.points.isEmpty()) return false
        val hitSegments = segments(hit)
        for (piece in pieces) {
            val pts = piece.points
            if (pts.isEmpty()) continue
            if (pts.size == 1) {
                val p = pts[0]
                if (hit.points.any { distance(it, p) <= threshold * 2f }) return true
                if (hitSegments.any { distancePointSegment(p, it.first, it.second) <= threshold }) return true
                continue
            }
            for (i in 1 until pts.size) {
                val a = pts[i - 1]
                val b = pts[i]
                // Segment against segment: a quick swipe from one side to the other still counts.
                for (h in hitSegments) {
                    if (segmentsTouch(a, b, h.first, h.second, threshold)) return true
                }
                for (p in hit.points) {
                    if (distanceToSegment(p, a, b) <= threshold) return true
                }
            }
        }
        return false
    }

    private fun segments(stroke: Stroke): List<Pair<InkPoint, InkPoint>> {
        val pts = stroke.points
        if (pts.size < 2) return emptyList()
        return (1 until pts.size).map { i -> Pair(pts[i - 1], pts[i]) }
    }

    /** Distance between two segments (0 when they cross or touch). */
    private fun segmentDistance(a: InkPoint, b: InkPoint, c: InkPoint, d: InkPoint): Float {
        if (crosses(a, b, c, d)) return 0f
        return minOf(
            distanceToSegment(a, c, d), distanceToSegment(b, c, d),
            distanceToSegment(c, a, b), distanceToSegment(d, a, b),
        )
    }

    private fun segmentsTouch(a: InkPoint, b: InkPoint, c: InkPoint, d: InkPoint, threshold: Float): Boolean =
        segmentDistance(a, b, c, d) <= threshold

    private fun crosses(a: InkPoint, b: InkPoint, c: InkPoint, d: InkPoint): Boolean {
        fun orient(p: InkPoint, q: InkPoint, r: InkPoint): Float = (q.x - p.x) * (r.y - p.y) - (q.y - p.y) * (r.x - p.x)
        val o1 = orient(a, b, c)
        val o2 = orient(a, b, d)
        val o3 = orient(c, d, a)
        val o4 = orient(c, d, b)
        return (o1 > 0f != o2 > 0f) && (o3 > 0f != o4 > 0f)
    }

    private fun distance(p: InkPoint, q: InkPoint): Float {
        val dx = p.x - q.x
        val dy = p.y - q.y
        return kotlin.math.sqrt(dx * dx + dy * dy)
    }

    private fun distancePointSegment(p: InkPoint, a: InkPoint, b: InkPoint): Float = distanceToSegment(p, a, b)

    private fun distanceToSegment(p: InkPoint, a: InkPoint, b: InkPoint): Float {
        val vx = b.x - a.x
        val vy = b.y - a.y
        val len2 = vx * vx + vy * vy
        if (len2 <= 0.0001f) return distance(p, a)
        val t = (((p.x - a.x) * vx + (p.y - a.y) * vy) / len2).coerceIn(0f, 1f)
        return distance(p, InkPoint(a.x + vx * t, a.y + vy * t, 0f))
    }
}
