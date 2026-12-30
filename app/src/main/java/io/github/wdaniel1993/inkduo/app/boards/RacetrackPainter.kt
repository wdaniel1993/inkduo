package io.github.wdaniel1993.inkduo.app.boards

import android.graphics.Canvas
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
import kotlin.math.hypot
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

    /** The two road edges: the centreline moved half a road to each side, in grid units. */
    private fun edges(track: Track): Pair<List<Pt>, List<Pt>> {
        val c = track.centre
        val n = c.size
        val left = ArrayList<Pt>(n)
        val right = ArrayList<Pt>(n)
        for (i in 0 until n) {
            val a = c[(i - 1 + n) % n]
            val b = c[(i + 1) % n]
            val tx = b.x - a.x
            val ty = b.y - a.y
            val len = hypot(tx, ty)
            if (len <= 1e-4f) {
                left.add(c[i])
                right.add(c[i])
                continue
            }
            val nx = -ty / len
            val ny = tx / len
            left.add(Pt(c[i].x + nx * Racetrack.ROAD_HALF, c[i].y + ny * Racetrack.ROAD_HALF))
            right.add(Pt(c[i].x - nx * Racetrack.ROAD_HALF, c[i].y - ny * Racetrack.ROAD_HALF))
        }
        return left to right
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
        val (l, r) = edges(track)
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
     * The arrow just past the start line: the way the lap runs. It follows the centreline, so it
     * stays on the road round a corner, and its head is filled ink.
     */
    internal fun directionArrow(canvas: Canvas, track: Track, area: Area, paints: BoardPaints, w: Float) {
        val headBase = ARROW_TIP - ARROW_HEAD
        val shaft = Path()
        var cells = ARROW_TAIL
        var first = true
        while (cells <= headBase + 0.001f) {
            val b = board(area, Racetrack.pointAlong(track, cells))
            if (first) {
                shaft.moveTo(b.x, b.y)
                first = false
            } else {
                shaft.lineTo(b.x, b.y)
            }
            cells += 0.25f
        }
        val pen = Paint(paints.line).apply {
            strokeWidth = w
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        canvas.drawPath(shaft, pen)
        val base = Racetrack.pointAlong(track, headBase)
        val tip = Racetrack.pointAlong(track, ARROW_TIP)
        val dx = tip.x - base.x
        val dy = tip.y - base.y
        val len = hypot(dx, dy)
        if (len <= 1e-3f) return
        val ax = -dy / len * ARROW_HALF
        val ay = dx / len * ARROW_HALF
        val head = Path()
        val t = board(area, tip)
        val p1 = board(area, Pt(base.x + ax, base.y + ay))
        val p2 = board(area, Pt(base.x - ax, base.y - ay))
        head.moveTo(t.x, t.y)
        head.lineTo(p1.x, p1.y)
        head.lineTo(p2.x, p2.y)
        head.close()
        canvas.drawPath(head, paints.fill)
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
        directionArrow(canvas, track, area, paints, 3.4f * d)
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
        directionArrow(canvas, track, area, paints, 1.8f * d)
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

    /** The direction arrow past the start line: from [ARROW_TAIL] to [ARROW_TIP] cells along the lap. */
    private const val ARROW_TAIL = 1.0f
    private const val ARROW_TIP = 3.2f
    private const val ARROW_HEAD = 1.1f
    private const val ARROW_HALF = 0.8f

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
