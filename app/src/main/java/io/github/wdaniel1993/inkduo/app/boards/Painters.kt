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
import io.github.wdaniel1993.inkduo.games.tictactoe.Cell
import io.github.wdaniel1993.inkduo.games.tictactoe.TicTacToeState

/** The 3 x 3 grid of Tic Tac Toe; the marks themselves are the players' ink. */
object TicTacToePainter : BoardPainter<TicTacToeState, Cell> {
    override fun draw(canvas: Canvas, state: TicTacToeState, paints: BoardPaints) {
        val area = state.area
        for (i in 1..2) {
            val x = area.left + area.width * i / 3f
            val y = area.top + area.height * i / 3f
            canvas.drawLine(x, area.top, x, area.bottom, paints.line)
            canvas.drawLine(area.left, y, area.right, y, paints.line)
        }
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
