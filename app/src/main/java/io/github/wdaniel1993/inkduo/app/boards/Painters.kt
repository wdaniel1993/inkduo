package io.github.wdaniel1993.inkduo.app.boards

import android.graphics.Canvas
import android.graphics.RectF
import io.github.wdaniel1993.inkduo.games.dotsandboxes.DotsAndBoxesState
import io.github.wdaniel1993.inkduo.games.papersoccer.PaperSoccer
import io.github.wdaniel1993.inkduo.games.papersoccer.PaperSoccerState
import io.github.wdaniel1993.inkduo.games.tictactoe.TicTacToeState

/** The 3 x 3 grid of Tic Tac Toe; the marks themselves are the players' ink. */
object TicTacToePainter : BoardPainter<TicTacToeState> {
    override fun draw(canvas: Canvas, state: TicTacToeState, paints: BoardPaints) {
        val area = state.area
        for (i in 1..2) {
            val x = area.left + area.width * i / 3f
            val y = area.top + area.height * i / 3f
            canvas.drawLine(x, area.top, x, area.bottom, paints.line)
            canvas.drawLine(area.left, y, area.right, y, paints.line)
        }
    }
}

/** Dots and Boxes: the dot grid, and a pattern per claimed box (hatch for A, dots for B). */
object DotsAndBoxesPainter : BoardPainter<DotsAndBoxesState> {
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
}

/**
 * Paper Soccer: the paper grid, the pitch outline, both goal mouths, the ball ring and small
 * ticks towards the legal moves (ticks can be switched off).
 */
class PaperSoccerPainter(var ticks: Boolean = true) : BoardPainter<PaperSoccerState> {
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
}
