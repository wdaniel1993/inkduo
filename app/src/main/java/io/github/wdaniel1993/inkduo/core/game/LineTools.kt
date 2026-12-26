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
        data class Erased(val line: InkLine, val index: Int) : Op()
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

    /** Restores a saved line list at the start of a turn (no Undo history). */
    fun restore(lines: List<InkLine>, owner: Int, turn: Int) {
        list.clear()
        list.addAll(lines)
        done.clear()
        undone.clear()
        this.owner = owner
        this.turn = turn
        turnStart = list.size
    }

    fun canUndo(): Boolean = done.isNotEmpty()

    fun canRedo(): Boolean = undone.isNotEmpty()

    /** Undoes the last change of this turn; true when something changed. */
    fun undo(): Boolean {
        val op = done.removeLastOrNull() ?: return false
        when (op) {
            is Op.Added -> if (list.isNotEmpty()) list.removeAt(list.size - 1)
            is Op.Erased -> list.add(minOf(op.index, list.size), op.line)
        }
        undone.add(op)
        return true
    }

    /** Redoes the last undone change; true when something changed. */
    fun redo(): Boolean {
        val op = undone.removeLastOrNull() ?: return false
        when (op) {
            is Op.Added -> list.add(op.line)
            is Op.Erased -> if (op.index in list.indices) list.removeAt(op.index) else list.remove(op.line)
        }
        done.add(op)
        return true
    }

    /** The current player's line of this turn hit by an erase gesture, or null. */
    fun hit(hitStroke: Stroke, threshold: Float): InkLine? =
        list.withIndex()
            .filter { (index, line) -> index >= turnStart && line.owner == owner && StrokeHit.hits(hitStroke, line.pieces, threshold) }
            .maxByOrNull { it.index }
            ?.value

    /** Removes a whole line of this turn (Undo brings it back); false when nothing is hit. */
    fun erase(hitStroke: Stroke, threshold: Float): Boolean {
        val line = hit(hitStroke, threshold) ?: return false
        val index = list.indexOf(line)
        list.removeAt(index)
        done.add(Op.Erased(line, index))
        undone.clear()
        return true
    }

    /** Erases exactly this line (the pen's own eraser may report the line itself). */
    fun eraseLine(line: InkLine): Boolean {
        val index = list.indexOf(line)
        if (index < turnStart || line.owner != owner) return false
        list.removeAt(index)
        done.add(Op.Erased(line, index))
        undone.clear()
        return true
    }
}

/** Does an erase gesture touch a line? Distance from the gesture's points to the line's ink. */
object StrokeHit {

    fun hits(hit: Stroke, pieces: List<Stroke>, threshold: Float): Boolean {
        if (hit.points.isEmpty()) return false
        for (piece in pieces) {
            val pts = piece.points
            if (pts.isEmpty()) continue
            if (pts.size == 1) {
                if (hit.points.any { distance(it, pts[0]) <= threshold * 2f }) return true
                continue
            }
            for (i in 1 until pts.size) {
                val a = pts[i - 1]
                val b = pts[i]
                for (p in hit.points) {
                    if (distanceToSegment(p, a, b) <= threshold) return true
                }
            }
        }
        return false
    }

    private fun distance(p: InkPoint, q: InkPoint): Float {
        val dx = p.x - q.x
        val dy = p.y - q.y
        return kotlin.math.sqrt(dx * dx + dy * dy)
    }

    private fun distanceToSegment(p: InkPoint, a: InkPoint, b: InkPoint): Float {
        val vx = b.x - a.x
        val vy = b.y - a.y
        val len2 = vx * vx + vy * vy
        if (len2 <= 0.0001f) return distance(p, a)
        val t = (((p.x - a.x) * vx + (p.y - a.y) * vy) / len2).coerceIn(0f, 1f)
        return distance(p, InkPoint(a.x + vx * t, a.y + vy * t, 0f))
    }
}
