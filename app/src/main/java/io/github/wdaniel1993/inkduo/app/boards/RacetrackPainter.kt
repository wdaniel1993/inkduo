package io.github.wdaniel1993.inkduo.app.boards

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.DrawnStroke
import io.github.wdaniel1993.inkduo.core.game.Pt
import io.github.wdaniel1993.inkduo.core.ink.InkPoint
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import io.github.wdaniel1993.inkduo.games.racetrack.Car
import io.github.wdaniel1993.inkduo.games.racetrack.Racetrack
import io.github.wdaniel1993.inkduo.games.racetrack.RacetrackMove
import io.github.wdaniel1993.inkduo.games.racetrack.RacetrackState
import io.github.wdaniel1993.inkduo.games.racetrack.Track
import kotlin.math.max

/**
 * The Racetrack board: the road as its two edges, the dots on the road, the start line, the two
 * cars and the dots the player to move may draw to (the "same again" dot carries a filled centre).
 * No colour on the road: there the players still draw, so only ink goes down.
 */
object RacetrackPainter : BoardPainter<RacetrackState, RacetrackMove> {

    private var cachedTrack: Track? = null
    private var roadDots: List<Pt> = emptyList()
    private var leftEdge: List<Pt> = emptyList()
    private var rightEdge: List<Pt> = emptyList()

    /** Grid units to board pixels: the inverse of [Racetrack.gridPoint]. */
    private fun board(area: Area, p: Pt): Pt {
        val s = Racetrack.cell(area)
        val o = Racetrack.origin(area)
        return Pt(o.x + p.x * s, o.y + p.y * s)
    }

    /** The road dots and the two edges of [track], worked out once per track. */
    private fun prepare(track: Track) {
        if (cachedTrack == track) return
        val dots = ArrayList<Pt>()
        for (y in 0..Racetrack.ROWS) {
            for (x in 0..Racetrack.COLS) {
                if (Racetrack.onTrack(track, Pt(x.toFloat(), y.toFloat()))) dots.add(Pt(x.toFloat(), y.toFloat()))
            }
        }
        val (l, r) = Racetrack.roadEdges(track)
        roadDots = dots
        leftEdge = l
        rightEdge = r
        cachedTrack = track
    }

    private fun path(area: Area, pts: List<Pt>): Path {
        val p = Path()
        pts.forEachIndexed { i, q ->
            val b = board(area, q)
            if (i == 0) p.moveTo(b.x, b.y) else p.lineTo(b.x, b.y)
        }
        p.close()
        return p
    }

    /** The start line: across the road at the track's start, square to the way the lap runs. */
    private fun startLine(area: Area, track: Track, paint: Paint, canvas: Canvas) {
        val n = track.startLine.normal
        val across = Pt(-n.y, n.x)
        val s = track.start
        val a = board(area, Pt(s.x + across.x * Racetrack.ROAD_HALF, s.y + across.y * Racetrack.ROAD_HALF))
        val b = board(area, Pt(s.x - across.x * Racetrack.ROAD_HALF, s.y - across.y * Racetrack.ROAD_HALF))
        canvas.drawLine(a.x, a.y, b.x, b.y, paint)
    }

    override fun draw(canvas: Canvas, state: RacetrackState, paints: BoardPaints) {
        val area = state.area
        drawRoad(canvas, state.track, area, paints)
        val start = Paint(paints.ring).apply {
            strokeWidth = 3.2f * paints.density
            strokeCap = Paint.Cap.ROUND
        }
        startLine(area, state.track, start, canvas)
    }

    /**
     * The arrow that says which way the lap runs, filled ink: beside the road inside the loop next
     * to the start line, or on the road just behind it where the infield has no room ([Racetrack.directionArrow]).
     */
    internal fun directionArrow(canvas: Canvas, track: Track, area: Area, paints: BoardPaints) {
        val arrow = Racetrack.directionArrow(track)
        val p = Path()
        arrow.outline.forEachIndexed { i, q ->
            val b = board(area, q)
            if (i == 0) p.moveTo(b.x, b.y) else p.lineTo(b.x, b.y)
        }
        p.close()
        canvas.drawPath(p, paints.fill)
    }

    /** The road itself: two edges, the dots on the road, the start line. */
    private fun drawRoad(canvas: Canvas, track: Track, area: Area, paints: BoardPaints) {
        prepare(track)
        val d = paints.density
        val cell = Racetrack.cell(area)
        val edge = Paint(paints.line).apply {
            strokeWidth = 2.4f * d
            strokeJoin = Paint.Join.ROUND
        }
        canvas.drawPath(path(area, leftEdge), edge)
        canvas.drawPath(path(area, rightEdge), edge)
        val dotR = max(cell * 0.10f, 1.4f * d)
        for (g in roadDots) {
            val p = board(area, g)
            canvas.drawCircle(p.x, p.y, dotR, paints.fill)
        }
        directionArrow(canvas, track, area, paints)
        val start = Paint(paints.ring).apply { strokeWidth = 1.8f * d; strokeCap = Paint.Cap.ROUND }
        startLine(area, track, start, canvas)
    }

    /** A small copy of [track] in [area]: the road, the start line and both cars on their start dots. */
    fun preview(canvas: Canvas, track: Track, area: Area, paints: BoardPaints) {
        prepare(track)
        val d = paints.density
        val edge = Paint(paints.line).apply {
            strokeWidth = 1.6f * d
            strokeJoin = Paint.Join.ROUND
        }
        canvas.drawPath(path(area, leftEdge), edge)
        canvas.drawPath(path(area, rightEdge), edge)
        directionArrow(canvas, track, area, paints)
        val start = Paint(paints.ring).apply { strokeWidth = 1.4f * d; strokeCap = Paint.Cap.ROUND }
        startLine(area, track, start, canvas)
        val cell = Racetrack.cell(area)
        val line = track.startLine
        for ((dot, solid) in listOf(line.foxDot to true, line.owlDot to false)) {
            val p = board(area, Pt(dot.first.toFloat(), dot.second.toFloat()))
            val r = max(cell * 0.55f, 3f * d)
            canvas.drawCircle(p.x, p.y, r, Paint(paints.ring).apply {
                strokeWidth = 1.8f * d
                if (!solid) pathEffect = android.graphics.DashPathEffect(floatArrayOf(2f * d, 2f * d), 0f)
            })
        }
    }

    /** The guide of the "draw your own" page: the dot grid and the box the loop has to stay inside. */
    fun drawGuide(canvas: Canvas, area: Area, paints: BoardPaints) {
        val d = paints.density
        val cell = Racetrack.cell(area)
        val faint = Paint(paints.line).apply {
            color = android.graphics.Color.GRAY
            alpha = 110
            strokeWidth = 1.2f * d
        }
        val lo = Racetrack.ROAD_HALF
        val a = board(area, Pt(lo, lo))
        val b = board(area, Pt(Racetrack.COLS - lo, Racetrack.ROWS - lo))
        canvas.drawRect(a.x, a.y, b.x, b.y, faint)
        val dot = max(cell * 0.08f, 0.9f * d)
        for (y in 0..Racetrack.ROWS) {
            for (x in 0..Racetrack.COLS) {
                val p = Racetrack.point(area, x, y)
                canvas.drawCircle(p.x, p.y, dot, Paint(paints.fill).apply { alpha = 120 })
            }
        }
    }

    /** On top of the ink: the allowed dots of the player to move, and both cars. */
    override fun overlay(canvas: Canvas, state: RacetrackState, paints: BoardPaints) {
        val area = state.area
        val d = paints.density
        val cell = Racetrack.cell(area)
        if (Racetrack.outcome(state) == null) {
            drawMomentum(canvas, state, paints, cross = false)
            val ring = Paint(paints.ring).apply { strokeWidth = 2.2f * d }
            val r = max(cell * 0.30f, 2.6f * d)
            for (m in Racetrack.moves(state, state.turn)) {
                val p = board(area, Pt(m.x.toFloat(), m.y.toFloat()))
                canvas.drawCircle(p.x, p.y, r, ring)
                if (m.sameAgain) canvas.drawCircle(p.x, p.y, r * 0.45f, paints.fill)
            }
        }
        drawCar(canvas, area, state.fox, solid = true, paints = paints, cell = cell)
        drawCar(canvas, area, state.owl, solid = false, paints = paints, cell = cell)
        if (Racetrack.outcome(state) == null) drawMomentum(canvas, state, paints, cross = true)
    }

    /**
     * The momentum line of the car whose turn it is: a thin grey dashed line towards its "same
     * again" dot; when that straight leaves the road it stops at the edge with a small cross.
     * Never drawn from standstill. The grey and thin dashes keep it apart from Owl's ink line.
     */
    private fun drawMomentum(canvas: Canvas, state: RacetrackState, paints: BoardPaints, cross: Boolean) {
        val guide = Racetrack.momentum(state, state.turn) ?: return
        val area = state.area
        val d = paints.density
        val a = board(area, guide.from)
        val b = board(area, guide.to)
        if (!cross) {
            val pen = Paint(paints.line).apply {
                color = Color.rgb(0x66, 0x66, 0x66)
                strokeWidth = 1.8f * d
                strokeCap = Paint.Cap.ROUND
                pathEffect = android.graphics.DashPathEffect(floatArrayOf(4f * d, 4f * d), 0f)
            }
            canvas.drawLine(a.x, a.y, b.x, b.y, pen)
            return
        }
        if (guide.offRoad) {
            val pen = Paint(paints.line).apply {
                color = Color.rgb(0x66, 0x66, 0x66)
                strokeWidth = 2.4f * d
                strokeCap = Paint.Cap.ROUND
            }
            val r = max(Racetrack.cell(area) * 0.20f, 4f * d)
            canvas.drawLine(b.x - r, b.y - r, b.x + r, b.y + r, pen)
            canvas.drawLine(b.x - r, b.y + r, b.x + r, b.y - r, pen)
        }
    }

    /** The phone-pad preview: the move's line from the car and the target dot marked on the track. */
    fun previewMove(canvas: Canvas, state: RacetrackState, move: RacetrackMove, paints: BoardPaints) {
        val area = state.area
        val d = paints.density
        val cell = Racetrack.cell(area)
        val car = state.car(state.turn)
        val a = board(area, Pt(car.x.toFloat(), car.y.toFloat()))
        val b = board(area, Pt(move.x.toFloat(), move.y.toFloat()))
        val pen = Paint(paints.line).apply {
            color = Color.DKGRAY
            strokeWidth = 2.8f * d
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawLine(a.x, a.y, b.x, b.y, pen)
        val ring = Paint(paints.ring).apply { strokeWidth = 2.2f * d }
        canvas.drawCircle(b.x, b.y, max(cell * 0.38f, 3.4f * d), ring)
        canvas.drawCircle(b.x, b.y, max(cell * 0.16f, 2.2f * d), paints.fill)
    }

    /** Fox solid, Owl dashed, as in every duel; the ring sits on the car's dot. */
    private fun drawCar(canvas: Canvas, area: Area, car: Car, solid: Boolean, paints: BoardPaints, cell: Float) {
        val p = board(area, Pt(car.x.toFloat(), car.y.toFloat()))
        val d = paints.density
        val r = max(cell * 0.60f, 5f * d)
        val ring = Paint(paints.ring).apply {
            strokeWidth = 3.2f * d
            if (!solid) pathEffect = android.graphics.DashPathEffect(floatArrayOf(2.4f * d, 2.4f * d), 0f)
        }
        canvas.drawCircle(p.x, p.y, r, ring)
    }

    /** The dots a move can change: the old and new car positions and the allowed dots before and after. */
    override fun changedArea(state: RacetrackState, move: RacetrackMove, before: RacetrackState): Rect? {
        val area = state.area
        val cell = Racetrack.cell(area)
        var l = Float.MAX_VALUE
        var t = Float.MAX_VALUE
        var r = -Float.MAX_VALUE
        var b = -Float.MAX_VALUE
        fun add(p: Pt, reach: Float) {
            l = minOf(l, p.x - reach)
            t = minOf(t, p.y - reach)
            r = maxOf(r, p.x + reach)
            b = maxOf(b, p.y + reach)
        }
        for (s in listOf(before, state)) {
            for (player in 0..1) {
                val car = s.car(player)
                add(board(area, Pt(car.x.toFloat(), car.y.toFloat())), cell * 0.75f)
            }
            if (Racetrack.outcome(s) == null) {
                Racetrack.momentum(s, s.turn)?.let { g ->
                    add(board(area, Pt(g.to.x, g.to.y)), cell * 0.35f)
                }
                for (m in Racetrack.moves(s, s.turn)) {
                    add(board(area, Pt(m.x.toFloat(), m.y.toFloat())), cell * 0.40f)
                }
            }
        }
        if (l > r) return null
        return Rect(l.toInt() - 1, t.toInt() - 1, r.toInt() + 2, b.toInt() + 2)
    }

    /** The example move: from the car to its "same again" dot, else to the first dot offered. */
    override fun exampleStrokes(state: RacetrackState): List<Stroke> {
        val moves = Racetrack.moves(state, state.turn)
        val move = moves.firstOrNull { it.sameAgain } ?: moves.firstOrNull() ?: return emptyList()
        val car = state.car(state.turn)
        val from = Racetrack.point(state.area, car.x, car.y)
        val to = Racetrack.point(state.area, move.x, move.y)
        return listOf(Stroke(listOf(InkPoint(from.x, from.y, 1f), InkPoint(to.x, to.y, 1f))))
    }

    /** Owl's last move against the bot: a small filled dot on the dot it ended on. */
    override fun markMove(canvas: Canvas, state: RacetrackState, move: RacetrackMove, paints: BoardPaints) {
        val p = board(state.area, Pt(move.x.toFloat(), move.y.toFloat()))
        canvas.drawCircle(p.x, p.y, max(Racetrack.cell(state.area) * 0.05f, 5f * paints.density), paints.fill)
    }

    override fun markArea(state: RacetrackState, move: RacetrackMove, density: Float): Rect? {
        val p = board(state.area, Pt(move.x.toFloat(), move.y.toFloat()))
        val pad = max(Racetrack.cell(state.area) * 0.05f, 5f * density) + 3f * density
        return Rect((p.x - pad).toInt(), (p.y - pad).toInt(), (p.x + pad).toInt(), (p.y + pad).toInt())
    }

    /** Tidy lines: each move is a straight line from the car's dot to the dot it was drawn to. */
    override fun tidy(state: RacetrackState, ink: List<DrawnStroke>): List<DrawnStroke> {
        val area = state.area
        return ink.map { s ->
            val pts = s.stroke.points
            val from = pts.firstOrNull()?.let { Racetrack.dotNear(area, Pt(it.x, it.y)) }
            val to = pts.lastOrNull()?.let { Racetrack.dotNear(area, Pt(it.x, it.y)) }
            if (from == null || to == null) return@map s
            val a = Racetrack.point(area, from.first, from.second)
            val b = Racetrack.point(area, to.first, to.second)
            DrawnStroke(s.style, Stroke(listOf(InkPoint(a.x, a.y, 1f), InkPoint(b.x, b.y, 1f))))
        }
    }
}
