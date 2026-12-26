package io.github.wdaniel1993.inkduo.app.boards

import android.graphics.Canvas
import android.graphics.Rect
import android.graphics.RectF
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.games.dotsandboxes.DotsAndBoxesState
import io.github.wdaniel1993.inkduo.games.dotsandboxes.Edge
import io.github.wdaniel1993.inkduo.games.papersoccer.PaperSoccer
import io.github.wdaniel1993.inkduo.games.papersoccer.PaperSoccerState
import io.github.wdaniel1993.inkduo.games.papersoccer.SoccerMove
import io.github.wdaniel1993.inkduo.core.game.Outcome
import io.github.wdaniel1993.inkduo.games.tictactoe.Cell
import io.github.wdaniel1993.inkduo.games.tictactoe.TicTacToe
import io.github.wdaniel1993.inkduo.games.tictactoe.TicTacToeState
import io.github.wdaniel1993.inkduo.games.sim.SimEdge
import io.github.wdaniel1993.inkduo.games.sim.SimState
import io.github.wdaniel1993.inkduo.games.ultimate.UltimateMove
import io.github.wdaniel1993.inkduo.games.ultimate.UltimateState

/** The 3 x 3 grid of Tic Tac Toe; the marks themselves are the players' ink. */
object TicTacToePainter : BoardPainter<TicTacToeState, Cell> {
    override fun draw(canvas: Canvas, state: TicTacToeState, paints: BoardPaints) {
        val area = state.area
        // Colour is the reward: the winner's line gets a wash behind its three marks.
        val winner = TicTacToe.outcome(state) as? Outcome.Winner
        val line = TicTacToe.winningLine(state)
        if (winner != null && line != null) {
            line.forEachIndexed { index, cell ->
                val row = cell / 3
                val col = cell % 3
                val box = Area(
                    area.left + area.width * col / 3f - area.width * 0.04f,
                    area.top + area.height * row / 3f - area.height * 0.04f,
                    area.left + area.width * (col + 1) / 3f + area.width * 0.04f,
                    area.top + area.height * (row + 1) / 3f + area.height * 0.04f,
                )
                paints.wash(canvas, paints.art?.playerWash(winner.player, index) ?: 0, box)
            }
        }
        for (i in 1..2) {
            val x = area.left + area.width * i / 3f
            val y = area.top + area.height * i / 3f
            canvas.drawLine(x, area.top, x, area.bottom, paints.line)
            canvas.drawLine(area.left, y, area.right, y, paints.line)
        }
    }

    /** Example move: a dotted X in the centre cell, gone with the first real stroke. */
    override fun example(canvas: Canvas, paints: BoardPaints) {
        val size = canvas.width.toFloat()
        val c = size / 3f
        val pad = c * 0.22f
        val x0 = c + pad
        val x1 = 2 * c - pad
        val y0 = c + pad
        val y1 = 2 * c - pad
        canvas.drawLine(x0, y0, x1, y1, paints.example)
        canvas.drawLine(x1, y0, x0, y1, paints.example)
    }

    /** A move lands in one cell: the whole cell is the changed area. */
    override fun changedArea(state: TicTacToeState, move: Cell, before: TicTacToeState): Rect {
        val area = state.area
        val left = area.left + area.width * move.col / 3f
        val top = area.top + area.height * move.row / 3f
        return Rect(
            left.toInt() - 2,
            top.toInt() - 2,
            (left + area.width / 3f).toInt() + 3,
            (top + area.height / 3f).toInt() + 3,
        )
    }
}

/** Dots and Boxes: the dot grid, and a pattern per claimed box (hatch for A, dots for B). */
object DotsAndBoxesPainter : BoardPainter<DotsAndBoxesState, Edge> {
    override fun draw(canvas: Canvas, state: DotsAndBoxesState, paints: BoardPaints) {
        for (row in 0 until state.boxesPerSide) {
            for (col in 0 until state.boxesPerSide) {
                val owner = state.owners[row * state.boxesPerSide + col] ?: continue
                val topLeft = state.dot(row, col)
                val bottomRight = state.dot(row + 1, col + 1)
                val rect = RectF(topLeft.x, topLeft.y, bottomRight.x, bottomRight.y)
                // Colour is the reward: the claimed box gets the owner's wash under its pattern.
                paints.art?.let { art ->
                    val pad = state.spacing * 0.06f
                    paints.wash(
                        canvas,
                        art.playerWash(owner, row * 7 + col * 3),
                        Area(rect.left - pad, rect.top - pad, rect.right + pad, rect.bottom + pad),
                    )
                }
                if (owner == 0) paints.hatch(canvas, rect) else paints.stipple(canvas, rect)
            }
        }
        for (row in 0 until state.size) {
            for (col in 0 until state.size) {
                val dot = state.dot(row, col)
                canvas.drawCircle(dot.x, dot.y, paints.dotRadius, paints.fill)
            }
        }
    }

    /** Example move: a dotted line between the first two dots of the top row. */
    override fun example(canvas: Canvas, paints: BoardPaints) {
        // Dots of a 6 x 6 board sit on a square grid inset inside the view; the first row is at
        // the top-left of that square. Drawn without state: the view's own geometry.
        val side = minOf(canvas.width, canvas.height).toFloat()
        val step = side / 5f
        val x0 = (canvas.width - side) / 2f + step * 0.15f
        val y0 = (canvas.height - side) / 2f + step * 0.15f
        canvas.drawLine(x0, y0, x0 + step * 0.7f, y0, paints.example)
    }

    /** Only boxes this move closed changed besides the line itself. */
    override fun changedArea(state: DotsAndBoxesState, move: Edge, before: DotsAndBoxesState): Rect? {
        var changed: Rect? = null
        for ((row, col) in state.boxesTouching(move)) {
            val index = row * state.boxesPerSide + col
            if (state.owners.getOrNull(index) == null || before.owners.getOrNull(index) != null) continue
            val topLeft = state.dot(row, col)
            val bottomRight = state.dot(row + 1, col + 1)
            val box = Rect(topLeft.x.toInt() - 3, topLeft.y.toInt() - 3, bottomRight.x.toInt() + 4, bottomRight.y.toInt() + 4)
            changed = changed?.let { Rect(it).apply { union(box) } } ?: box
        }
        return changed
    }
}

/**
 * Paper Soccer: the paper grid, the pitch outline, both goal mouths, the ball ring and small
 * ticks towards the legal moves (ticks can be switched off).
 */
class PaperSoccerPainter(var ticks: Boolean = true) : BoardPainter<PaperSoccerState, SoccerMove> {
    override fun draw(canvas: Canvas, state: PaperSoccerState, paints: BoardPaints) {
        val area = state.area
        // The pitch is a green wash; no colour in the ink on top of it.
        paints.art?.let { paints.wash(canvas, it.leaf(0), area.inset(-state.spacing * 0.2f)) }
        for (x in 0..state.cols) {
            val px = area.left + area.width * x / state.cols
            canvas.drawLine(px, area.top, px, area.bottom, paints.faint)
        }
        for (y in 0..state.rows) {
            val py = area.top + area.height * y / state.rows
            canvas.drawLine(area.left, py, area.right, py, paints.faint)
        }
        canvas.drawRect(area.left, area.top, area.right, area.bottom, paints.line)

        val goalLeft = area.left + area.width * state.goalFrom / state.cols
        val goalRight = area.left + area.width * state.goalTo / state.cols
        canvas.drawLine(goalLeft, area.top, goalRight, area.top, paints.heavy)
        canvas.drawLine(goalLeft, area.bottom, goalRight, area.bottom, paints.heavy)

        val ball = state.point(state.ball)
        canvas.drawCircle(ball.x, ball.y, state.spacing * 0.35f, paints.ring)
        if (ticks) {
            for (move in PaperSoccer.legalMoves(state)) {
                val to = state.point(move.to)
                canvas.drawLine(
                    ball.x + (to.x - ball.x) * 0.5f, ball.y + (to.y - ball.y) * 0.5f,
                    ball.x + (to.x - ball.x) * 0.8f, ball.y + (to.y - ball.y) * 0.8f,
                    paints.line,
                )
            }
        }
    }

    /** Example move: a dotted line from the ball towards one legal neighbour. */
    override fun example(canvas: Canvas, paints: BoardPaints) {
        val side = minOf(canvas.width / 8f, canvas.height / 10f)
        val cx = canvas.width / 2f
        val cy = canvas.height / 2f
        canvas.drawLine(cx, cy, cx + side * 0.7f, cy - side * 0.7f, paints.example)
    }

    /** The old and the new ball neighbourhood: ring plus ticks reach about 0.8 of a diagonal. */
    override fun changedArea(state: PaperSoccerState, move: SoccerMove, before: PaperSoccerState): Rect {
        val reach = state.spacing * 1.25f
        val from = state.point(move.from)
        val to = state.point(move.to)
        val left = minOf(from.x, to.x) - reach
        val top = minOf(from.y, to.y) - reach
        val right = maxOf(from.x, to.x) + reach
        val bottom = maxOf(from.y, to.y) + reach
        return Rect(left.toInt() - 1, top.toInt() - 1, right.toInt() + 2, bottom.toInt() + 2)
    }
}

/** The board rectangle of an [area] game as an Android rect, clamped to the view. */
fun Area.asRect(): Rect = Rect(left.toInt(), top.toInt(), right.toInt(), bottom.toInt())

/**
 * Ultimate Tic Tac Toe: nine small boards, the playable one framed thick. A won small board gets
 * the winner's wash and pattern behind it (colour is the reward, the pattern carries the meaning).
 */
object UltimatePainter : BoardPainter<UltimateState, UltimateMove> {
    override fun draw(canvas: Canvas, state: UltimateState, paints: BoardPaints) {
        val area = state.area
        for (b in 0..8) {
            val owner = state.boards[b]
            val ba = state.boardArea(b)
            if (owner == 0 || owner == 1) {
                paints.art?.let { art -> paints.wash(canvas, art.playerWash(owner, b), ba.inset(-ba.width * 0.03f)) }
                val rect = RectF(ba.left, ba.top, ba.right, ba.bottom)
                if (owner == 0) paints.hatch(canvas, rect) else paints.stipple(canvas, rect)
            }
            // Thin thirds inside the small board.
            for (i in 1..2) {
                val x = ba.left + ba.width * i / 3f
                val y = ba.top + ba.height * i / 3f
                canvas.drawLine(x, ba.top, x, ba.bottom, paints.line)
                canvas.drawLine(ba.left, y, ba.right, y, paints.line)
            }
        }
        // The board separators are heavier, the playable board the heaviest.
        for (i in 1..2) {
            val x = area.left + area.width * i / 3f
            val y = area.top + area.height * i / 3f
            canvas.drawLine(x, area.top, x, area.bottom, paints.heavy)
            canvas.drawLine(area.left, y, area.right, y, paints.heavy)
        }
        canvas.drawRect(area.left, area.top, area.right, area.bottom, paints.heavy)
        if (state.next != UltimateState.FREE) {
            val framed = state.boardArea(state.next).inset(-paints.density * 2f)
            val thick = android.graphics.Paint(paints.heavy).apply { strokeWidth = 9f * paints.density }
            canvas.drawRect(framed.left, framed.top, framed.right, framed.bottom, thick)
        }
    }

    /** Example move: a dotted X in the centre cell of the centre board. */
    override fun example(canvas: Canvas, paints: BoardPaints) {
        val w = canvas.width.toFloat()
        val h = canvas.height.toFloat()
        val cw = w / 9f
        val ch = h / 9f
        val left = 4 * cw
        val top = 4 * ch
        val p = cw * 0.22f
        canvas.drawLine(left + p, top + p, left + cw - p, top + ch - p, paints.example)
        canvas.drawLine(left + cw - p, top + p, left + p, top + ch - p, paints.example)
    }

    override fun changedArea(state: UltimateState, move: UltimateMove, before: UltimateState): Rect? {
        var changed: Rect? = null
        fun add(a: Area) {
            val r = Rect(a.left.toInt() - 4, a.top.toInt() - 4, a.right.toInt() + 5, a.bottom.toInt() + 5)
            changed = changed?.let { Rect(it).apply { union(r) } } ?: r
        }
        add(state.cellArea(move.board, move.cell))
        if (state.boards[move.board] != before.boards[move.board]) add(state.boardArea(move.board))
        if (before.next != UltimateState.FREE) add(state.boardArea(before.next))
        if (state.next != UltimateState.FREE) add(state.boardArea(state.next))
        return changed
    }
}

/** Sim: the six dots on their circle; the losing triangle gets the loser's wash and pattern. */
object SimPainter : BoardPainter<SimState, SimEdge> {
    override fun draw(canvas: Canvas, state: SimState, paints: BoardPaints) {
        val points = (0 until 6).map { state.dot(it) }
        canvas.drawCircle(
            (state.area.left + state.area.right) / 2f, (state.area.top + state.area.bottom) / 2f,
            state.area.minSide * 0.38f, paints.faint,
        )
        val triangle = state.triangle
        val loser = state.loser
        if (triangle != null && loser != null) {
            val path = android.graphics.Path().apply {
                moveTo(points[triangle[0]].x, points[triangle[0]].y)
                lineTo(points[triangle[1]].x, points[triangle[1]].y)
                lineTo(points[triangle[2]].x, points[triangle[2]].y)
                close()
            }
            val bounds = android.graphics.RectF()
            path.computeBounds(bounds, true)
            paints.art?.let { art -> paints.wash(canvas, art.playerWash(loser, 0), Area(bounds.left, bounds.top, bounds.right, bounds.bottom)) }
            canvas.save()
            canvas.clipPath(path)
            if (loser == 0) paints.hatch(canvas, bounds) else paints.stipple(canvas, bounds)
            canvas.restore()
            val thick = android.graphics.Paint(paints.heavy).apply { strokeWidth = 7f * paints.density }
            canvas.drawPath(path, thick)
        }
        for (p in points) canvas.drawCircle(p.x, p.y, paints.dotRadius * 1.6f, paints.fill)
    }

    /** Example move: a dotted line between the top dot and the next one clockwise. */
    override fun example(canvas: Canvas, paints: BoardPaints) {
        val cx = canvas.width / 2f
        val cy = canvas.height / 2f
        val r = minOf(canvas.width, canvas.height) * 0.38f
        val a0 = Math.toRadians(-90.0)
        val a1 = Math.toRadians(-30.0)
        canvas.drawLine(cx + r * kotlin.math.cos(a0).toFloat(), cy + r * kotlin.math.sin(a0).toFloat(),
            cx + r * kotlin.math.cos(a1).toFloat(), cy + r * kotlin.math.sin(a1).toFloat(), paints.example)
    }

    override fun changedArea(state: SimState, move: SimEdge, before: SimState): Rect? {
        val triangle = state.triangle ?: return null
        val points = triangle.map { state.dot(it) }
        val left = points.minOf { it.x } - state.area.minSide * 0.05f
        val top = points.minOf { it.y } - state.area.minSide * 0.05f
        val right = points.maxOf { it.x } + state.area.minSide * 0.05f
        val bottom = points.maxOf { it.y } + state.area.minSide * 0.05f
        return Rect(left.toInt() - 2, top.toInt() - 2, right.toInt() + 3, bottom.toInt() + 3)
    }
}
