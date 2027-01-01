package io.github.wdaniel1993.inkduo.app.boards

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.InkStyle
import io.github.wdaniel1993.inkduo.core.ink.InkPoint
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import io.github.wdaniel1993.inkduo.games.sinkfleet.SHIP_SIZES
import io.github.wdaniel1993.inkduo.games.sinkfleet.Ship
import io.github.wdaniel1993.inkduo.games.sinkfleet.SinkFleet
import io.github.wdaniel1993.inkduo.games.sinkfleet.SinkFleetGeometry
import io.github.wdaniel1993.inkduo.games.sinkfleet.SinkFleetState
import io.github.wdaniel1993.inkduo.games.sinkfleet.SinkMove
import io.github.wdaniel1993.inkduo.games.sinkfleet.SinkPhase
import kotlin.math.max
import kotlin.math.min

/**
 * Sink the Fleet's two seas, drawn from the state alone (the board carries no committed ink: a
 * lift changes the state and the picture is rebuilt from it). Fox's marks are solid, Owl's
 * dashed. On your own sea the small sea below shows your ships and the other player's shots; the
 * big sea on top is the other player's sea with your shots — the other fleet is never drawn
 * there except the ships you sank (outlined), and a hit shows as a black dot once the turn's
 * three shots are resolved.
 */
object SinkFleetPainter : BoardPainter<SinkFleetState, SinkMove> {

    /** Minimum stroke width in px for a shot cross, as dp. */
    private const val CROSS_DP = 2.4f

    override fun draw(canvas: Canvas, state: SinkFleetState, paints: BoardPaints) {
        val seas = SinkFleetGeometry.seas(state.area)
        if (seas.big.width <= 0f) return
        val d = paints.density
        sea(canvas, seas.big, d, bold = true)
        if (state.phase == SinkPhase.PLACE) {
            // Placing: the big sea is your own sea, with the ships you have laid so far.
            val placer = state.turn
            for (ship in state.fleets[placer]) ship(canvas, seas.big, ship, placer, d)
            return
        }
        if (seas.small.width > 0f) sea(canvas, seas.small, d, bold = false)
        val shooter = state.turn
        val target = 1 - shooter
        // Big: the other player's sea, with the shooter's shots and the results shown so far.
        marks(canvas, seas.big, state, seaOwner = target, shooter = shooter, showOwnFleet = false, d = d)
        // Small: your own sea with the other player's shots.
        if (seas.small.width > 0f) marks(canvas, seas.small, state, seaOwner = shooter, shooter = target, showOwnFleet = true, d = d)
    }

    private fun sea(canvas: Canvas, sea: Area, d: Float, bold: Boolean) {
        val frame = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            style = Paint.Style.STROKE
            strokeWidth = (if (bold) 3f else 2f) * d
        }
        val grid = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            style = Paint.Style.STROKE
            strokeWidth = (if (bold) 1.2f else 0.9f) * d
        }
        val size = SinkFleetGeometry.cellSize(sea)
        for (i in 1 until SinkFleetGeometry.GRID) {
            val x = sea.left + i * size
            canvas.drawLine(x, sea.top, x, sea.bottom, grid)
            val y = sea.top + i * size
            canvas.drawLine(sea.left, y, sea.right, y, grid)
        }
        canvas.drawRect(sea.left, sea.top, sea.right, sea.bottom, frame)
    }

    private fun marks(canvas: Canvas, sea: Area, state: SinkFleetState, seaOwner: Int, shooter: Int, showOwnFleet: Boolean, d: Float) {
        val resolved = state.shots[seaOwner]
        val ownerShips = state.fleets[seaOwner]
        // Your own sea shows your whole fleet; the other sea shows only what sank.
        for (ship in ownerShips) {
            val sunk = ship.cells.all { it in resolved }
            if (showOwnFleet || sunk) ship(canvas, sea, ship, seaOwner, d)
        }
        val shipCells = ownerShips.flatMap { it.cells }.toSet()
        val pending = if (state.phase == SinkPhase.SHOOT && seaOwner != state.turn) state.pending else emptyList()
        for (cell in resolved) {
            shot(canvas, sea, cell, shooter, hit = cell in shipCells, resolved = true, d = d)
        }
        for (cell in pending) {
            shot(canvas, sea, cell, state.turn, hit = false, resolved = false, d = d)
        }
    }

    /** A ship as an outline round its cells, in its owner's line style. */
    private fun ship(canvas: Canvas, sea: Area, ship: Ship, owner: Int, d: Float) {
        if (ship.cells.isEmpty()) return
        val size = SinkFleetGeometry.cellSize(sea)
        val rows = ship.cells.map { it / SinkFleetGeometry.GRID }
        val cols = ship.cells.map { it % SinkFleetGeometry.GRID }
        val inset = size * 0.16f
        val rect = RectF(
            sea.left + cols.min() * size + inset,
            sea.top + rows.min() * size + inset,
            sea.left + (cols.max() + 1) * size - inset,
            sea.top + (rows.max() + 1) * size - inset,
        )
        val paint = line(owner, d, max(1.8f * d, size * 0.05f))
        val radius = size * 0.24f
        canvas.drawRoundRect(rect, radius, radius, paint)
    }

    /** One shot: a cross in the cell, and once results are shown a black dot for a hit. */
    private fun shot(canvas: Canvas, sea: Area, cell: Int, shooter: Int, hit: Boolean, resolved: Boolean, d: Float) {
        if (cell !in 0 until SinkFleetGeometry.CELLS) return
        val size = SinkFleetGeometry.cellSize(sea)
        val rect = SinkFleetGeometry.cellRect(sea, cell)
        val inset = size * 0.26f
        val paint = line(shooter, d, max(CROSS_DP * d * (if (size < 30f * d) 0.8f else 1f), size * 0.06f))
        canvas.drawLine(rect.left + inset, rect.top + inset, rect.right - inset, rect.bottom - inset, paint)
        canvas.drawLine(rect.right - inset, rect.top + inset, rect.left + inset, rect.bottom - inset, paint)
        if (resolved && hit) {
            val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; style = Paint.Style.FILL }
            canvas.drawCircle((rect.left + rect.right) / 2f, (rect.top + rect.bottom) / 2f, size * 0.15f, fill)
        }
    }

    private fun line(player: Int, d: Float, width: Float): Paint {
        val style = if (player == 0) InkStyle.SOLID else InkStyle.DASHED
        return Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            this.style = Paint.Style.STROKE
            strokeWidth = width
            strokeCap = if (style == InkStyle.DASHED) Paint.Cap.BUTT else Paint.Cap.ROUND
            if (style == InkStyle.DASHED) pathEffect = DashPathEffect(floatArrayOf(3f * d, 2.4f * d), 0f)
        }
    }

    /** The dotted example move: a ship through its cells while placing, a cross in a cell while shooting. */
    override fun exampleStrokes(state: SinkFleetState): List<Stroke> {
        val sea = SinkFleetGeometry.seas(state.area).big
        if (sea.width <= 0f) return emptyList()
        if (state.phase == SinkPhase.PLACE) {
            val left = SinkFleet.remainingSizes(state, state.turn)
            if (left.isEmpty()) return emptyList()
            val existing = state.fleets[state.turn].map { it.cells }
            val placement = SinkFleet.placements(left.first()).firstOrNull { cells -> !SinkFleet.touchesAny(cells, existing) } ?: return emptyList()
            val a = SinkFleetGeometry.cellCenter(sea, placement.first())
            val b = SinkFleetGeometry.cellCenter(sea, placement.last())
            return listOf(Stroke(listOf(InkPoint(a.x, a.y, 1f), InkPoint(b.x, b.y, 1f))))
        }
        if (state.phase != SinkPhase.SHOOT) return emptyList()
        val taken = (state.shots[1 - state.turn] + state.pending).toSet()
        val cell = (0 until SinkFleetGeometry.CELLS).firstOrNull { it !in taken } ?: return emptyList()
        val c = SinkFleetGeometry.cellCenter(sea, cell)
        val r = SinkFleetGeometry.cellSize(sea) * 0.28f
        return listOf(
            Stroke(listOf(InkPoint(c.x - r, c.y - r, 1f), InkPoint(c.x + r, c.y + r, 1f))),
            Stroke(listOf(InkPoint(c.x + r, c.y - r, 1f), InkPoint(c.x - r, c.y + r, 1f))),
        )
    }

    /** The cells whose look a move can have changed (for a partial refresh). */
    fun changedCells(state: SinkFleetState, move: SinkMove): List<Int> = when (move) {
        is SinkMove.Place -> move.cells
        is SinkMove.Shoot -> listOf(move.cell)
    }

    /**
     * The part of the board a move can have changed. A placed ship changes its own cells; a
     * shot changes its cell, and the third shot of a turn resolves all three at once — the hits
     * and sunk outlines can then appear anywhere on the big sea, so the whole big sea is asked
     * for (the small sea, the header and the buttons stay untouched).
     */
    override fun changedArea(state: SinkFleetState, move: SinkMove, before: SinkFleetState): Rect? {
        val sea = SinkFleetGeometry.seas(state.area).big
        if (sea.width <= 0f) return null
        if (move is SinkMove.Shoot && state.phase == SinkPhase.RESULTS && before.phase != SinkPhase.RESULTS) {
            return Rect(sea.left.toInt(), sea.top.toInt(), sea.right.toInt(), sea.bottom.toInt())
        }
        val cells = changedCells(state, move)
        if (cells.isEmpty()) return null
        var l = Float.MAX_VALUE
        var t = Float.MAX_VALUE
        var r = -Float.MAX_VALUE
        var b = -Float.MAX_VALUE
        for (cell in cells) {
            val rect = SinkFleetGeometry.cellRect(sea, cell)
            l = min(l, rect.left)
            t = min(t, rect.top)
            r = max(r, rect.right)
            b = max(b, rect.bottom)
        }
        return Rect(l.toInt(), t.toInt(), r.toInt(), b.toInt())
    }
}
