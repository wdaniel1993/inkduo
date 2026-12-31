package io.github.wdaniel1993.inkduo.app.boards

import android.graphics.Canvas
import android.graphics.Paint
import io.github.wdaniel1993.inkduo.core.game.DrawnStroke
import io.github.wdaniel1993.inkduo.core.game.InkStyle
import io.github.wdaniel1993.inkduo.core.game.Pt
import io.github.wdaniel1993.inkduo.core.ink.InkPoint
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import io.github.wdaniel1993.inkduo.games.sprouts.Sprouts
import io.github.wdaniel1993.inkduo.games.sprouts.SproutsMove
import io.github.wdaniel1993.inkduo.games.sprouts.SproutsState
import kotlin.math.max

/**
 * The Sprouts board: the dots, drawn over the ink. A dot with a free line end is a white circle
 * with a black ring; a dot that has taken all three line ends is solid black. No colour: the
 * lines are the players' ink (Fox solid, Owl dashed).
 */
object SproutsPainter : BoardPainter<SproutsState, SproutsMove> {

    /** The radius of a dot on a board of [area], in board pixels: never under 5 dp. */
    fun dotRadius(area: io.github.wdaniel1993.inkduo.core.game.Area, density: Float): Float =
        max(5f * density, area.minSide * 0.011f)

    override fun draw(canvas: Canvas, state: SproutsState, paints: BoardPaints) {
        // Nothing under the ink: the dots go on top (overlay), so a line ending inside its dot
        // does not paint over the dot.
    }

    override fun overlay(canvas: Canvas, state: SproutsState, paints: BoardPaints) {
        val r = dotRadius(state.area, paints.density)
        val ring = Paint(paints.line).apply {
            strokeWidth = 2.4f * paints.density
            style = Paint.Style.STROKE
        }
        val fill = Paint(paints.line).apply { style = Paint.Style.FILL; color = android.graphics.Color.WHITE }
        val solid = Paint(paints.line).apply { style = Paint.Style.FILL; color = android.graphics.Color.BLACK }
        for (dot in state.dots) {
            canvas.drawCircle(dot.x, dot.y, r, fill)
            if (dot.full) {
                // A full dot turns solid black (a touch bigger, so it reads at a glance).
                canvas.drawCircle(dot.x, dot.y, r * 1.1f, solid)
            } else {
                canvas.drawCircle(dot.x, dot.y, r, ring)
            }
        }
    }

    /**
     * "Show a move": a ring round each dot of a line that can still be drawn (the same dot once
     * for a loop). Grey and dashed, so it never reads as a dot — a dot is a black ring or a solid
     * black disc.
     */
    fun hint(canvas: Canvas, state: SproutsState, dots: List<Int>, paints: BoardPaints) {
        val d = paints.density
        val r = dotRadius(state.area, d) * 2.3f
        val ring = Paint(paints.line).apply {
            color = android.graphics.Color.rgb(150, 150, 150)
            strokeWidth = 2.4f * d
            style = Paint.Style.STROKE
            pathEffect = android.graphics.DashPathEffect(floatArrayOf(5f * d, 5f * d), 0f)
        }
        for (i in dots.distinct()) {
            val dot = state.dots.getOrNull(i) ?: continue
            canvas.drawCircle(dot.x, dot.y, r, ring)
        }
    }

    /** The example move: a straight line from the first dot to the second on an empty board. */
    override fun exampleStrokes(state: SproutsState): List<Stroke> {
        if (state.lines.isNotEmpty() || state.dots.size < 2) return emptyList()
        val a = state.dots[0]
        val b = state.dots[1]
        return listOf(Stroke(listOf(InkPoint(a.x, a.y, 1f), InkPoint(b.x, b.y, 1f))))
    }

    /**
     * Tidy lines: the lines the game stores (the routes the pen drew, validated and snapped at
     * both ends), drawn in the style of the player who drew each move. Null while there is no
     * line yet, so the live ink shows.
     */
    override fun tidy(state: SproutsState, ink: List<DrawnStroke>): List<DrawnStroke>? {
        if (state.lines.isEmpty()) return null
        return state.lines.mapIndexed { i, line ->
            val player = (state.starter + i / 2) % 2
            val style = if (player == 0) InkStyle.SOLID else InkStyle.DASHED
            DrawnStroke(style, Stroke(line.points.map { p -> InkPoint(p.x, p.y, 1f) }))
        }
    }

    /** The dot list of a start game, for the dot-count page and tests. */
    fun startDots(area: io.github.wdaniel1993.inkduo.core.game.Area, count: Int): List<Pt> =
        (0 until count).map { i -> Sprouts.startDot(area, i, count) }
}
