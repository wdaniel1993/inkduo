package io.github.wdaniel1993.inkduo.app.boards

import android.graphics.Canvas
import android.graphics.Rect
import android.graphics.RectF
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.app.PaperSoccerActivity
import io.github.wdaniel1993.inkduo.core.game.DrawnStroke
import io.github.wdaniel1993.inkduo.core.game.InkStyle
import io.github.wdaniel1993.inkduo.core.game.Pt
import io.github.wdaniel1993.inkduo.core.game.styleFor
import io.github.wdaniel1993.inkduo.core.ink.InkPoint
import io.github.wdaniel1993.inkduo.core.ink.Stroke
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


/** A clean mark centred in a cell: Fox solid, Owl dashed, whoever owns the cell. */
private fun tidyMark(owner: Int, left: Float, top: Float, cw: Float, ch: Float): List<DrawnStroke> {
    val style = styleFor(owner)
    // Sized by the shorter side of the cell: the O is a round circle and the X is never stretched.
    val d = minOf(cw, ch)
    val x0 = left + (cw - d) / 2f
    val y0 = top + (ch - d) / 2f
    val p = 0.22f
    fun pt(x: Float, y: Float) = InkPoint(x0 + d * x, y0 + d * y, 1f)
    return if (owner == 0) {
        listOf(
            DrawnStroke(style, Stroke(listOf(pt(p, p), pt(1 - p, 1 - p)))),
            DrawnStroke(style, Stroke(listOf(pt(1 - p, p), pt(p, 1 - p)))),
        )
    } else {
        val cx = x0 + d / 2f
        val cy = y0 + d / 2f
        val r = d * 0.30f
        val pts = (0..24).map { i ->
            val a = Math.PI * 2 * i / 24.0
            InkPoint((cx + r * kotlin.math.cos(a)).toFloat(), (cy + r * kotlin.math.sin(a)).toFloat(), 1f)
        }
        listOf(DrawnStroke(style, Stroke(pts + pts.first())))
    }
}

/** A rect around the tidy line from [a] to [b], with room for the line width. */
private fun tidyLineRect(a: Pt, b: Pt, pad: Float): Rect = Rect(
    (minOf(a.x, b.x) - pad).toInt() - 1,
    (minOf(a.y, b.y) - pad).toInt() - 1,
    (maxOf(a.x, b.x) + pad).toInt() + 2,
    (maxOf(a.y, b.y) + pad).toInt() + 2,
)

/** A straight line from one dot to the next in the style of the hand-drawn stroke it replaces. */
private fun tidyLine(from: Pt, to: Pt, style: InkStyle): DrawnStroke =
    DrawnStroke(style, Stroke(listOf(InkPoint(from.x, from.y, 1f), InkPoint(to.x, to.y, 1f))))

/** Distance from a drawn point to a board dot. */
private fun off(p: InkPoint, q: Pt): Float = kotlin.math.abs(p.x - q.x) + kotlin.math.abs(p.y - q.y)

/** The last-move dot: a filled black dot at [x], [y], sized by [cell], never under 5 dp. */
private fun lastMoveDot(canvas: Canvas, x: Float, y: Float, cell: Float, density: Float) {
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.BLACK
        style = android.graphics.Paint.Style.FILL
    }
    canvas.drawCircle(x, y, maxOf(cell * 0.05f, 5f * density), paint)
}

/** The rectangle the last-move dot on a line from [a] to [b] lives in. */
private fun markLineRect(a: Pt, b: Pt, cell: Float, density: Float): Rect {
    val pad = maxOf(cell * 0.05f, 5f * density) + 3f * density
    return Rect(
        (minOf(a.x, b.x) - pad).toInt(), (minOf(a.y, b.y) - pad).toInt(),
        (maxOf(a.x, b.x) + pad).toInt(), (maxOf(a.y, b.y) + pad).toInt(),
    )
}

/** Per-edge style: the hand-drawn strokes are matched to their straight lines by their ends. */
private fun stylesOfEdges(edges: List<Pair<Pt, Pt>>, ink: List<DrawnStroke>): List<InkStyle> {
    val styles = MutableList(edges.size) { InkStyle.SOLID }
    for (stroke in ink) {
        val first = stroke.stroke.points.firstOrNull() ?: continue
        val last = stroke.stroke.points.lastOrNull() ?: continue
        var best = -1
        var bestD = Float.MAX_VALUE
        edges.forEachIndexed { i, e ->
            val d = minOf(off(first, e.first) + off(last, e.second), off(first, e.second) + off(last, e.first))
            if (d < bestD) {
                bestD = d
                best = i
            }
        }
        if (best >= 0) styles[best] = stroke.style
    }
    return styles
}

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

    /** Example move: an X in the centre cell of the state's own grid. */
    override fun exampleStrokes(state: TicTacToeState): List<Stroke> {
        val a = state.area
        val cw = a.width / 3f
        val ch = a.height / 3f
        val left = a.left + cw
        val top = a.top + ch
        val p = 0.22f
        fun pt(x: Float, y: Float) = InkPoint(left + cw * x, top + ch * y, 1f)
        return listOf(
            Stroke(listOf(pt(p, p), pt(1 - p, 1 - p))),
            Stroke(listOf(pt(1 - p, p), pt(p, 1 - p))),
        )
    }

    /** Tidy lines: every claimed cell shows a clean X (Fox, solid) or O (Owl, dashed). */
    override fun tidy(state: TicTacToeState, ink: List<DrawnStroke>): List<DrawnStroke> {
        val a = state.area
        val cw = a.width / 3f
        val ch = a.height / 3f
        val out = ArrayList<DrawnStroke>()
        for (cell in 0 until 9) {
            val owner = state.cells.getOrNull(cell) ?: continue
            out.addAll(tidyMark(owner, a.left + (cell % 3) * cw, a.top + (cell / 3) * ch, cw, ch))
        }
        return out
    }

    /** Last move: a dot inside the cell's top-left corner, clear of the X or O. */
    override fun markMove(canvas: Canvas, state: TicTacToeState, move: Cell, paints: BoardPaints) {
        val a = state.area
        val cw = a.width / 3f
        val ch = a.height / 3f
        val d = minOf(cw, ch)
        val x0 = a.left + move.col * cw
        val y0 = a.top + move.row * ch
        lastMoveDot(canvas, x0 + d * 0.14f, y0 + d * 0.14f, d, paints.density)
    }

    override fun markArea(state: TicTacToeState, move: Cell, density: Float): Rect = changedArea(state, move, state)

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
                // Colour is the reward: a square wash that fills the claimed box, pattern on top.
                paints.art?.let { art ->
                    paints.wash(
                        canvas,
                        art.playerFill(owner, row * 7 + col * 3),
                        Area(rect.left, rect.top, rect.right, rect.bottom),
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

    /** Example move: a line along the first horizontal edge, dot to dot. */
    override fun exampleStrokes(state: DotsAndBoxesState): List<Stroke> {
        if (state.size < 2) return emptyList()
        val from = state.dot(0, 0)
        val to = state.dot(0, 1)
        return listOf(Stroke(listOf(InkPoint(from.x, from.y, 1f), InkPoint(to.x, to.y, 1f))))
    }

    /** Tidy lines: every drawn edge is a straight line dot to dot, in its drawer's style. */
    override fun tidy(state: DotsAndBoxesState, ink: List<DrawnStroke>): List<DrawnStroke> {
        val edges = ArrayList<Pair<Pt, Pt>>()
        for (row in 0 until state.size) {
            for (col in 0 until state.size - 1) {
                if (state.horizontal.getOrNull(state.hIndex(row, col)) == true) {
                    edges.add(state.dot(row, col) to state.dot(row, col + 1))
                }
            }
        }
        for (row in 0 until state.size - 1) {
            for (col in 0 until state.size) {
                if (state.vertical.getOrNull(state.vIndex(row, col)) == true) {
                    edges.add(state.dot(row, col) to state.dot(row + 1, col))
                }
            }
        }
        val styles = stylesOfEdges(edges, ink)
        return edges.mapIndexed { i, e -> tidyLine(e.first, e.second, styles[i]) }
    }

    private fun edgeEnds(state: DotsAndBoxesState, move: Edge): Pair<io.github.wdaniel1993.inkduo.core.game.Pt, io.github.wdaniel1993.inkduo.core.game.Pt> =
        state.dot(move.row, move.col) to
            if (move.horizontal) state.dot(move.row, move.col + 1) else state.dot(move.row + 1, move.col)

    /** Last move: a dot on the middle of the edge, so the newest line stands out. */
    override fun markMove(canvas: Canvas, state: DotsAndBoxesState, move: Edge, paints: BoardPaints) {
        val (a, b) = edgeEnds(state, move)
        lastMoveDot(canvas, (a.x + b.x) / 2f, (a.y + b.y) / 2f, state.spacing, paints.density)
    }

    override fun markArea(state: DotsAndBoxesState, move: Edge, density: Float): Rect {
        val (a, b) = edgeEnds(state, move)
        return markLineRect(a, b, state.spacing, density)
    }

    /** Only boxes this move closed changed besides the line itself. */
    override fun changedArea(state: DotsAndBoxesState, move: Edge, before: DotsAndBoxesState): Rect? {
        // Tidy lines: the clean line runs dot to dot, so the refresh must cover the whole line
        // even when the hand-drawn stroke stopped short of a dot (a Boox would keep the end missing).
        val a = state.dot(move.row, move.col)
        val b = if (move.horizontal) state.dot(move.row, move.col + 1) else state.dot(move.row + 1, move.col)
        var changed: Rect = tidyLineRect(a, b, maxOf(6f, state.spacing * 0.06f))
        for ((row, col) in state.boxesTouching(move)) {
            val index = row * state.boxesPerSide + col
            if (state.owners.getOrNull(index) == null || before.owners.getOrNull(index) != null) continue
            val topLeft = state.dot(row, col)
            val bottomRight = state.dot(row + 1, col + 1)
            val box = Rect(topLeft.x.toInt() - 3, topLeft.y.toInt() - 3, bottomRight.x.toInt() + 4, bottomRight.y.toInt() + 4)
            changed.union(box)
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
        val d = paints.density
        // No watercolour on the pitch: the players still draw here. White paper, ink and dots only.
        val spacing = area.width / state.cols
        // Black grid dots instead of grid lines: every line on the pitch is a played move.
        val dotR = maxOf(2.6f * d, spacing * 0.075f)
        for (x in 0..state.cols) {
            for (y in 0..state.rows) {
                canvas.drawCircle(area.left + area.width * x / state.cols, area.top + area.height * y / state.rows, dotR, paints.fill)
            }
        }
        // The outline is clearly stronger than the old thin line; the halfway line is dotted.
        val outline = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.BLACK
            style = android.graphics.Paint.Style.STROKE
            strokeWidth = 3.4f * d
            strokeCap = android.graphics.Paint.Cap.ROUND
            strokeJoin = android.graphics.Paint.Join.ROUND
        }
        canvas.drawRect(area.left, area.top, area.right, area.bottom, outline)
        val halfway = android.graphics.Paint(outline).apply {
            strokeWidth = 2.6f * d
            pathEffect = android.graphics.DashPathEffect(floatArrayOf(0.5f * d, 7f * d), 0f)
            strokeCap = android.graphics.Paint.Cap.ROUND
        }
        val midY = area.top + area.height * 0.5f
        canvas.drawLine(area.left, midY, area.right, midY, halfway)

        val goalLeft = area.left + area.width * state.goalFrom / state.cols
        val goalRight = area.left + area.width * state.goalTo / state.cols
        val mouth = android.graphics.Paint(outline).apply { strokeWidth = 5.5f * d }
        canvas.drawLine(goalLeft, area.top, goalRight, area.top, mouth)
        canvas.drawLine(goalLeft, area.bottom, goalRight, area.bottom, mouth)

        // Both goals as small boxes outside the pitch: Owl scores at the top, Fox at the bottom.
        drawGoalBox(canvas, paints, state, area, player = 0, top = false, goalLeft = goalLeft, goalRight = goalRight)
        drawGoalBox(canvas, paints, state, area, player = 1, top = true, goalLeft = goalLeft, goalRight = goalRight)

        if (ticks) {
            // Move hints stay, clearly lighter than the played lines.
            val hint = android.graphics.Paint(outline).apply {
                color = android.graphics.Color.rgb(150, 150, 150)
                strokeWidth = 1.8f * d
                pathEffect = android.graphics.DashPathEffect(floatArrayOf(1f * d, 5f * d), 0f)
            }
            val ball = state.point(state.ball)
            for (move in PaperSoccer.legalMoves(state)) {
                val to = state.point(move.to)
                canvas.drawLine(
                    ball.x + (to.x - ball.x) * 0.45f, ball.y + (to.y - ball.y) * 0.45f,
                    ball.x + (to.x - ball.x) * 0.82f, ball.y + (to.y - ball.y) * 0.82f,
                    hint,
                )
            }
        }
    }

    /** A goal box outside the pitch: white with a narrow strip of the player's colour at the goal
     *  line; the face and the caption sit on white beside the goal (no text on colour). */
    private fun drawGoalBox(
        canvas: Canvas, paints: BoardPaints, state: PaperSoccerState, area: io.github.wdaniel1993.inkduo.core.game.Area,
        player: Int, top: Boolean, goalLeft: Float, goalRight: Float,
    ) {
        val d = paints.density
        val cell = area.height / state.rows
        val boxH = cell * PaperSoccerActivity.GOAL_BOX_CELLS
        val boxTop = if (top) area.top - boxH else area.bottom
        val boxBottom = boxTop + boxH
        val white = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE; style = android.graphics.Paint.Style.FILL
        }
        val frame = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.BLACK; style = android.graphics.Paint.Style.STROKE; strokeWidth = 2.4f * d
        }
        canvas.drawRect(goalLeft, boxTop, goalRight, boxBottom, white)
        canvas.drawRect(goalLeft, boxTop, goalRight, boxBottom, frame)
        // The player's colour: only this narrow strip at the goal, with nothing drawn on top of it.
        val stripH = boxH * 0.28f
        val strip = if (top) {
            io.github.wdaniel1993.inkduo.core.game.Area(goalLeft + 1.5f * d, boxBottom - stripH - 1.5f * d, goalRight - 1.5f * d, boxBottom - 1.5f * d)
        } else {
            io.github.wdaniel1993.inkduo.core.game.Area(goalLeft + 1.5f * d, boxTop + 1.5f * d, goalRight - 1.5f * d, boxTop + stripH + 1.5f * d)
        }
        paints.art?.let { art -> paints.wash(canvas, art.playerFill(player, if (top) 0 else 1), strip) }
        // Face and caption on white, next to the goal (right side if it has room, else left).
        val ctx = paints.context ?: return
        val inset = cell * 0.12f
        val faceSize = boxH * 0.92f
        val spd = ctx.resources.displayMetrics.scaledDensity
        val floor = 21f * spd
        val name = paints.nameOf?.invoke(player) ?: io.github.wdaniel1993.inkduo.app.PlayerNames.name(ctx, player)
        val label = ctx.getString(io.github.wdaniel1993.inkduo.R.string.soccer_goal, name)
        val text = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.BLACK
            typeface = io.github.wdaniel1993.inkduo.app.Design.typeface(ctx, 600)
            textSize = maxOf(floor, boxH * 0.60f)
        }
        val gap1 = cell * 0.30f
        val gap2 = cell * 0.18f
        val rightFaceLeft = goalRight + gap1
        val rightTextLeft = rightFaceLeft + faceSize + gap2
        val availRight = canvas.width.toFloat() - inset - rightTextLeft
        val leftTextRight = goalLeft - gap1 - faceSize - gap2
        val availLeft = leftTextRight - inset
        // Prefer the right side only when the caption fits there at the 21 sp floor; else the
        // left side; if neither has room (a very long name on a phone) take the wider side and
        // shrink below the floor rather than drawing off the board.
        text.textSize = floor
        val widthAtFloor = text.measureText(label)
        val fitsRight = widthAtFloor <= availRight
        val fitsLeft = widthAtFloor <= availLeft
        val useRight = if (fitsRight) true else if (fitsLeft) false else availRight >= availLeft
        val avail = maxOf(availRight, availLeft).coerceAtLeast(10f)
        val lowerBound = if (fitsRight || fitsLeft) floor else 12f * spd
        text.textSize = maxOf(floor, boxH * 0.60f)
        while (text.measureText(label) > avail && text.textSize > lowerBound) text.textSize = maxOf(lowerBound, text.textSize * 0.94f)
        val faceLeft = if (useRight) rightFaceLeft else goalLeft - gap1 - faceSize
        // Label block sits in its band but at least 6 dp away from the pitch outline.
        val band = boxH + PaperSoccerActivity.PAD_DP * d
        val gapPitch = 6f * d
        val regionTop = if (top) area.top - band else area.bottom + gapPitch
        val regionBottom = if (top) area.top - gapPitch else area.bottom + band
        val regionMid = (regionTop + regionBottom) / 2f
        val faceTop = regionMid - faceSize / 2f
        val face = ctx.resources.getDrawable(
            if (player == 0) io.github.wdaniel1993.inkduo.R.drawable.token_fox else io.github.wdaniel1993.inkduo.R.drawable.token_owl, null,
        )
        face.setBounds(faceLeft.toInt(), faceTop.toInt(), (faceLeft + faceSize).toInt(), (faceTop + faceSize).toInt())
        face.draw(canvas)
        val fm = text.fontMetrics
        val baseline = regionMid - (fm.ascent + fm.descent) / 2f
        if (useRight) {
            canvas.drawText(label, rightTextLeft, baseline, text)
        } else {
            text.textAlign = android.graphics.Paint.Align.RIGHT
            canvas.drawText(label, leftTextRight, baseline, text)
        }
    }

    /** The ball stays visible on top of the lines: a filled black dot with a white ring. */
    override fun overlay(canvas: Canvas, state: PaperSoccerState, paints: BoardPaints) {
        val ball = state.point(state.ball)
        val d = paints.density
        val white = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            style = android.graphics.Paint.Style.FILL
        }
        val black = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.BLACK
            style = android.graphics.Paint.Style.FILL
        }
        val ring = state.spacing * 0.34f
        val dot = state.spacing * 0.17f
        canvas.drawCircle(ball.x, ball.y, ring, white)
        canvas.drawCircle(ball.x, ball.y, ring, android.graphics.Paint(black).apply {
            style = android.graphics.Paint.Style.STROKE; strokeWidth = 1.8f * d
        })
        canvas.drawCircle(ball.x, ball.y, dot, black)
    }

    /** Example move: a line from the ball to its first legal neighbour. */
    override fun exampleStrokes(state: PaperSoccerState): List<Stroke> {
        val move = PaperSoccer.legalMoves(state).firstOrNull() ?: return emptyList()
        val from = state.point(move.from)
        val to = state.point(move.to)
        return listOf(Stroke(listOf(InkPoint(from.x, from.y, 1f), InkPoint(to.x, to.y, 1f))))
    }

    /** Tidy lines: every used line is a straight line between its two grid points (Fox solid, Owl dashed). */
    override fun tidy(state: PaperSoccerState, ink: List<DrawnStroke>): List<DrawnStroke> {
        val edges = state.used.map { key ->
            state.point(key / PaperSoccerState.KEY_STRIDE) to state.point(key % PaperSoccerState.KEY_STRIDE)
        }
        val styles = stylesOfEdges(edges, ink)
        return edges.mapIndexed { i, e -> tidyLine(e.first, e.second, styles[i]) }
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
                paints.art?.let { art -> paints.wash(canvas, art.playerFill(owner, b), ba.inset(-ba.width * 0.02f)) }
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
            // The frame is thick on all four sides, inset by half its width where the playable
            // board touches the outer edge so the stroke is never clipped away.
            val thick = android.graphics.Paint(paints.heavy).apply { strokeWidth = 10f * paints.density }
            val half = thick.strokeWidth / 2f
            val b = state.boardArea(state.next)
            val left = if (b.left <= area.left + 1f) area.left + half else b.left
            val top = if (b.top <= area.top + 1f) area.top + half else b.top
            val right = if (b.right >= area.right - 1f) area.right - half else b.right
            val bottom = if (b.bottom >= area.bottom - 1f) area.bottom - half else b.bottom
            canvas.drawRect(left, top, right, bottom, thick)
        }
    }

    /** Tidy lines: every claimed cell of every small board shows a clean X or O. */
    override fun tidy(state: UltimateState, ink: List<DrawnStroke>): List<DrawnStroke> {
        val out = ArrayList<DrawnStroke>()
        for (board in 0..8) {
            for (cell in 0..8) {
                val owner = state.cells.getOrNull(board * 9 + cell) ?: continue
                val c = state.cellArea(board, cell)
                out.addAll(tidyMark(owner, c.left, c.top, c.width, c.height))
            }
        }
        return out
    }

    /** Example move: an X in the centre cell of the centre board. */
    override fun exampleStrokes(state: UltimateState): List<Stroke> {
        val c = state.cellArea(4, 4)
        val p = 0.22f
        fun pt(x: Float, y: Float) = InkPoint(c.left + c.width * x, c.top + c.height * y, 1f)
        return listOf(
            Stroke(listOf(pt(p, p), pt(1 - p, 1 - p))),
            Stroke(listOf(pt(1 - p, p), pt(p, 1 - p))),
        )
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

    /** Last move: a dot inside the cell's top-left corner, clear of the X or O. */
    override fun markMove(canvas: Canvas, state: UltimateState, move: UltimateMove, paints: BoardPaints) {
        val c = state.cellArea(move.board, move.cell)
        val d = minOf(c.width, c.height)
        lastMoveDot(canvas, c.left + d * 0.14f, c.top + d * 0.14f, d, paints.density)
    }

    override fun markArea(state: UltimateState, move: UltimateMove, density: Float): Rect {
        val c = state.cellArea(move.board, move.cell)
        return Rect(c.left.toInt() - 4, c.top.toInt() - 4, c.right.toInt() + 5, c.bottom.toInt() + 5)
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
            // The wash and the pattern are both clipped to the triangle: nothing spills outside it.
            canvas.save()
            canvas.clipPath(path)
            paints.art?.let { art -> paints.wash(canvas, art.playerWash(loser, 0), Area(bounds.left, bounds.top, bounds.right, bounds.bottom)) }
            if (loser == 0) paints.hatch(canvas, bounds) else paints.stipple(canvas, bounds)
            canvas.restore()
            val thick = android.graphics.Paint(paints.heavy).apply { strokeWidth = 7f * paints.density }
            canvas.drawPath(path, thick)
        }
        for (p in points) canvas.drawCircle(p.x, p.y, paints.dotRadius * 1.6f, paints.fill)
    }

    /** Tidy lines: every joined pair is a straight line between its dots, in its owner's style. */
    override fun tidy(state: SimState, ink: List<DrawnStroke>): List<DrawnStroke> {
        val out = ArrayList<DrawnStroke>()
        for (i in SimState.PAIRS.indices) {
            val owner = state.edges.getOrNull(i) ?: continue
            val pair = SimState.PAIRS[i]
            out.add(tidyLine(state.dot(pair.first), state.dot(pair.second), styleFor(owner)))
        }
        return out
    }

    /** Example move: a line between the top dot and the next one clockwise. */
    override fun exampleStrokes(state: SimState): List<Stroke> {
        val a = state.dot(0)
        val b = state.dot(1)
        return listOf(Stroke(listOf(InkPoint(a.x, a.y, 1f), InkPoint(b.x, b.y, 1f))))
    }

    /** Last move: a dot on the middle of the edge, so the newest line stands out. */
    override fun markMove(canvas: Canvas, state: SimState, move: SimEdge, paints: BoardPaints) {
        val a = state.dot(move.a)
        val b = state.dot(move.b)
        lastMoveDot(canvas, (a.x + b.x) / 2f, (a.y + b.y) / 2f, state.area.minSide, paints.density)
    }

    override fun markArea(state: SimState, move: SimEdge, density: Float): Rect =
        markLineRect(state.dot(move.a), state.dot(move.b), state.area.minSide, density)

    override fun changedArea(state: SimState, move: SimEdge, before: SimState): Rect? {
        val pad = state.area.minSide * 0.05f
        // The tidy line runs dot to dot between the two dots of the move.
        val changed = tidyLineRect(state.dot(move.a), state.dot(move.b), maxOf(6f, pad))
        val triangle = state.triangle ?: return changed
        val points = triangle.map { state.dot(it) }
        val left = points.minOf { it.x } - pad
        val top = points.minOf { it.y } - pad
        val right = points.maxOf { it.x } + pad
        val bottom = points.maxOf { it.y } + pad
        changed.union(Rect(left.toInt() - 2, top.toInt() - 2, right.toInt() + 3, bottom.toInt() + 3))
        return changed
    }
}
