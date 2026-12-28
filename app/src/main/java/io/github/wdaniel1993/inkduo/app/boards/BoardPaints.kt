package io.github.wdaniel1993.inkduo.app.boards

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import io.github.wdaniel1993.inkduo.app.Design
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.DrawnStroke
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import android.graphics.Path

/** Paints for the board artwork drawn under the ink; one density-scaled set per Activity. */
class BoardPaints(val density: Float, val art: Design.Art? = null, val context: Context? = null) {

    /** Player name for captions (the duel screens pass the Owl-aware name); null = the settings names. */
    var nameOf: ((Int) -> String)? = null

    /** The dotted line of the example move shown until the first valid move. */
    val example = Design.dotted(density)

    /** Draws [strokes] in the dotted example paint (the example move of the first open). */
    fun drawExample(canvas: Canvas, strokes: List<Stroke>) {
        for (stroke in strokes) {
            val points = stroke.points
            val path = Path().apply {
                moveTo(points.first().x, points.first().y)
                for (i in 1 until points.size) lineTo(points[i].x, points[i].y)
            }
            canvas.drawPath(path, example)
        }
    }

    /** A watercolour wash behind [area] (pre-rendered PNG; nothing is drawn without an Art). */
    fun wash(canvas: Canvas, res: Int, area: Area) {
        art?.wash(canvas, res, RectF(area.left, area.top, area.right, area.bottom))
    }

    val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
    }
    val heavy = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        style = Paint.Style.STROKE
        strokeWidth = 5f * density
        strokeCap = Paint.Cap.ROUND
    }
    val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        style = Paint.Style.STROKE
        strokeWidth = 4f * density
    }
    val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        style = Paint.Style.FILL
    }
    val faint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.GRAY
        style = Paint.Style.STROKE
        strokeWidth = 1f * density
        alpha = 110
    }

    val dotRadius: Float = 5f * density

    /** Player 0's claimed box: diagonal hatching (design rule 3: patterns, never colour). */
    fun hatch(canvas: Canvas, rect: RectF) {
        canvas.save()
        canvas.clipRect(rect)
        val step = 14f * density
        var x = rect.left - rect.height()
        while (x < rect.right) {
            canvas.drawLine(x, rect.bottom, x + rect.height(), rect.top, line)
            x += step
        }
        canvas.restore()
    }

    /** Player 1's claimed box: a regular dot pattern. */
    fun stipple(canvas: Canvas, rect: RectF) {
        canvas.save()
        canvas.clipRect(rect)
        val step = 14f * density
        var y = rect.top + step / 2f
        while (y < rect.bottom) {
            var x = rect.left + step / 2f
            while (x < rect.right) {
                canvas.drawCircle(x, y, 2f * density, fill)
                x += step
            }
            y += step
        }
        canvas.restore()
    }
}

/** Draws a game's board and state overlays; the hand-drawn ink goes on top of this. */
interface BoardPainter<S, M> {
    fun draw(canvas: Canvas, state: S, paints: BoardPaints)

    /**
     * The example move as strokes in the board's own geometry — so it is a move `readMove`
     * accepts, and it sits exactly where such a move would be drawn. Empty when there is none.
     */
    fun exampleStrokes(state: S): List<Stroke> = emptyList()

    /**
     * A small dotted example of one move, drawn under the ink until the first valid move
     * (guidance: the first time a game is opened the player sees what a move looks like).
     */
    fun example(canvas: Canvas, state: S, paints: BoardPaints) = paints.drawExample(canvas, exampleStrokes(state))

    /**
     * The part of the board, besides the stroke itself, that a move to [state] can have changed:
     * the cells or boxes it claimed, the ball it moved (with its ring and ticks). View pixels;
     * null when only the stroke's own bounds changed.
     */
    fun changedArea(state: S, move: M, before: S): Rect? = null

    /** Drawn on top of the ink (e.g. the Paper Soccer ball that stays visible over the lines). */
    fun overlay(canvas: Canvas, state: S, paints: BoardPaints) {}

    /**
     * Marks a move as the last one played (Owl's move against the bot) with a small dot the
     * player can see until they draw. Paper Soccer needs no dot: the ball sits where the last
     * move ended.
     */
    fun markMove(canvas: Canvas, state: S, move: M, paints: BoardPaints) {}

    /** The area [markMove] draws in (at [density]), for the refresh showing or clearing the mark. */
    fun markArea(state: S, move: M, density: Float): Rect? = null

    /**
     * Tidy lines (duels only): the ink shown for [state] instead of the hand-drawn [ink] —
     * straight lines between the dots, a clean X or O centred in its cell. The original strokes
     * stay in the session; null means the duels of this painter do not tidy.
     */
    fun tidy(state: S, ink: List<DrawnStroke>): List<DrawnStroke>? = null
}
