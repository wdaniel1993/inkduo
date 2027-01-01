package io.github.wdaniel1993.inkduo.games.racetrack

import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.BoardFit
import io.github.wdaniel1993.inkduo.core.game.InkStyle
import io.github.wdaniel1993.inkduo.core.game.MoveResult
import io.github.wdaniel1993.inkduo.core.game.Outcome
import io.github.wdaniel1993.inkduo.core.game.Pt
import io.github.wdaniel1993.inkduo.core.game.styleFor
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * A car on the dot grid: the dot it stands on and the move (in dots) that brought it there.
 * A car that has not moved yet stands still, its speed is zero.
 */
data class Car(val x: Int, val y: Int, val dx: Int = 0, val dy: Int = 0)

/**
 * A dot the car may draw to. [sameAgain] marks the dot reached by repeating the last move
 * unchanged; a car still standing still has no such dot.
 */
data class RacetrackMove(val x: Int, val y: Int, val sameAgain: Boolean)

/**
 * One button of the phone pad: the change of the last move ([side], [up], each -1..1) and the
 * real move vector it makes, [vx] = dx + side and [vy] = dy + up, in cells. [move] is the offered
 * move when that vector is allowed, else null. The middle button (side 0, up 0) is "same again";
 * from standstill its vector is (0, 0) and no move exists.
 */
data class PadOption(val side: Int, val up: Int, val vx: Int, val vy: Int, val move: RacetrackMove?) {
    val sameAgain: Boolean get() = side == 0 && up == 0
}

/**
 * The momentum guide of [player]'s car: from its dot towards the "same again" dot. Null from
 * standstill. When that straight line leaves the road, [to] is the point on the edge where it
 * leaves (in grid cells) and [offRoad] is true; otherwise [to] is the same-again dot.
 */
data class MomentumGuide(val from: Pt, val to: Pt, val offRoad: Boolean)

/**
 * The start line across the road: the two dots the cars start on, side by side, and [normal], the
 * unit direction the lap runs across it. A car's [side] is its signed distance past the line in
 * cells: 0 on the line, positive past it, negative behind it.
 */
data class StartLine(
    val foxDot: Pair<Int, Int>,
    val owlDot: Pair<Int, Int>,
    val normal: Pt,
    val origin: Pt,
) {
    /** Signed distance past the start line in cells: 0 on the line, positive past it. */
    fun side(x: Float, y: Float): Float = (x - origin.x) * normal.x + (y - origin.y) * normal.y

    /** Signed distance of a car's dot past the start line in cells. */
    fun side(car: Car): Float = side(car.x.toFloat(), car.y.toFloat())
}

/**
 * A closed racing track: [centre] is its centreline in grid units (dots sit at whole numbers,
 * x 0..[Racetrack.COLS], y 0..[Racetrack.ROWS]), closed from the last point back to the first.
 * [start] is the point on it where the start line crosses. The road is about four cells wide.
 */
data class Track(val centre: List<Pt>, val start: Pt) {
    init {
        require(centre.size >= 3) { "a track needs at least three centre points" }
    }

    /** The start line across the road, worked out once from the centreline and [start]. */
    val startLine: StartLine by lazy { Racetrack.buildStartLine(this) }

    /**
     * The stretch of the centreline within [Racetrack.CROSSING_REACH] of the start, either way:
     * a crossing of the start line only counts when its crossing point lies on the road next to
     * this stretch (the line's extension crosses the far side of the loop too, and a pen-drawn
     * hairpin may pass close to the start).
     */
    val startZone: List<Pt> by lazy { Racetrack.startZone(this) }
}

/**
 * Racetrack on the same 20 x 26 grid of cells on every device: dots at x 0..[Racetrack.COLS]
 * and y 0..[Racetrack.ROWS]. Fox is player 0, Owl player 1; [turn] is the player to move next.
 * Cars stand on dots on [track] and move from dot to dot, so a move is the car's new speed.
 * [foxCrossings] and [owlCrossings] count the start-line crossings: +1 forward, -1 backward.
 * [lastChance] is true while the player to move takes the one last move after the other finished;
 * [over] is true once that last move is played: the race is decided.
 */
data class RacetrackState(
    val area: Area,
    val track: Track,
    val fox: Car,
    val owl: Car,
    val turn: Int = 0,
    val foxCrossings: Int = 0,
    val owlCrossings: Int = 0,
    val lastChance: Boolean = false,
    val over: Boolean = false,
) {
    fun car(player: Int): Car = if (player == 0) fox else owl

    fun with(player: Int, car: Car): RacetrackState =
        if (player == 0) copy(fox = car) else copy(owl = car)

    /** The start-line crossings the player has made: +1 forward, -1 backward. */
    fun crossings(player: Int): Int = if (player == 0) foxCrossings else owlCrossings

    /** Whether the player has crossed the start line forward: one lap done. */
    fun finished(player: Int): Boolean = crossings(player) >= Racetrack.LAP
}

/**
 * What a played move says in the status line, or null for an ordinary move. [player] is the
 * player the words are about.
 */
data class RacetrackNotice(val kind: Kind, val player: Int) {
    enum class Kind {
        /** The player had no dot left and stopped where it was, missing a turn. */
        CRASH,

        /** The player crossed the line first: the other player has one last move. */
        LAST_MOVE,

        /** The move went backwards over the start line. */
        WRONG_WAY,
    }
}

object Racetrack {
    /** Cells across. Fixed: the same 20 x 26 grid on every device, never scaled by screen size. */
    const val COLS = 20
    /** Cells down. */
    const val ROWS = 26

    /** Whether (x, y) is a dot of the grid. */
    fun onGrid(x: Int, y: Int): Boolean = x in 0..COLS && y in 0..ROWS

    /** Side of one cell in board pixels: the grid fits [area] with square cells, centred. */
    fun cell(area: Area): Float = min(area.width / COLS, area.height / ROWS)

    /** Where the dot (0, 0) sits in board pixels: the grid is centred inside [area]. */
    fun origin(area: Area): Pt {
        val s = cell(area)
        return Pt(area.left + (area.width - s * COLS) / 2f, area.top + (area.height - s * ROWS) / 2f)
    }

    /** The dot (x, y) in board pixels. */
    fun point(area: Area, x: Int, y: Int): Pt {
        val s = cell(area)
        val o = origin(area)
        return Pt(o.x + x * s, o.y + y * s)
    }

    /** Every dot of the grid, row by row. */
    fun dots(area: Area): List<Pt> = (0..ROWS).flatMap { y -> (0..COLS).map { x -> point(area, x, y) } }

    /** Fox solid, Owl dashed, as in every duel. */
    fun inkStyle(player: Int): InkStyle = styleFor(player)

    /**
     * The dots [player] may draw to from the car's dot: the last move repeated, changed by at most
     * one dot sideways and one up or down. A car standing still starts from zero, so its first move
     * is one dot at most in each direction. Dots off the grid, dots off the track, lines that leave
     * the track and the other car's dot are not offered; the car cannot stay where it is. A car
     * with no dot left cannot move.
     */
    fun moves(state: RacetrackState, player: Int): List<RacetrackMove> {
        val car = state.car(player)
        val other = state.car(1 - player)
        val from = Pt(car.x.toFloat(), car.y.toFloat())
        val out = ArrayList<RacetrackMove>(9)
        for (side in -1..1) {
            for (up in -1..1) {
                val speedX = car.dx + side
                val speedY = car.dy + up
                if (speedX == 0 && speedY == 0) continue
                val x = car.x + speedX
                val y = car.y + speedY
                if (!onGrid(x, y)) continue
                if (x == other.x && y == other.y) continue
                if (!lineOnTrack(state.track, from, Pt(x.toFloat(), y.toFloat()))) continue
                out.add(RacetrackMove(x, y, sameAgain = side == 0 && up == 0))
            }
        }
        return out.sortedWith(compareBy({ it.y }, { it.x }))
    }

    /**
     * The nine phone-pad buttons, row by row top-left to bottom-right, for [player]'s car: each
     * real move vector is the last move changed by at most one dot sideways and one up or down.
     * [PadOption.move] is null when that vector is not offered (or is zero from standstill).
     */
    fun padOptions(state: RacetrackState, player: Int): List<PadOption> {
        val car = state.car(player)
        val offered = moves(state, player).associateBy { it.x to it.y }
        return (0..8).map { i ->
            val side = i % 3 - 1
            val up = i / 3 - 1
            val vx = car.dx + side
            val vy = car.dy + up
            PadOption(side, up, vx, vy, offered[car.x + vx to car.y + vy])
        }
    }

    /**
     * The momentum guide of [player]'s car: a straight line towards the dot repeating its last
     * move. Null from standstill. If that straight leaves the road, the guide ends on the road
     * edge ([MomentumGuide.offRoad]); every returned point is on the road.
     */
    fun momentum(state: RacetrackState, player: Int): MomentumGuide? {
        val car = state.car(player)
        if (car.dx == 0 && car.dy == 0) return null
        val from = Pt(car.x.toFloat(), car.y.toFloat())
        val target = Pt((car.x + car.dx).toFloat(), (car.y + car.dy).toFloat())
        if (lineOnTrack(state.track, from, target)) return MomentumGuide(from, target, offRoad = false)
        var last = 0f
        var t = 0.002f
        while (t <= 1f) {
            val p = Pt(from.x + (target.x - from.x) * t, from.y + (target.y - from.y) * t)
            if (!onTrack(state.track, p)) break
            last = t
            t += 0.002f
        }
        val end = Pt(from.x + (target.x - from.x) * last, from.y + (target.y - from.y) * last)
        return MomentumGuide(from, end, offRoad = true)
    }

    /**
     * True when [player]'s crash was caused by speed alone (no possible move even if the other
     * car were not there); false when the other car alone blocks the last allowed move.
     */
    fun crashTooFast(state: RacetrackState, player: Int): Boolean {
        val car = state.car(player)
        val from = Pt(car.x.toFloat(), car.y.toFloat())
        for (side in -1..1) {
            for (up in -1..1) {
                val speedX = car.dx + side
                val speedY = car.dy + up
                if (speedX == 0 && speedY == 0) continue
                val x = car.x + speedX
                val y = car.y + speedY
                if (!onGrid(x, y)) continue
                if (!lineOnTrack(state.track, from, Pt(x.toFloat(), y.toFloat()))) continue
                return false
            }
        }
        return true
    }

    /**
     * Move the player's car from its dot to the dot ([toX], [toY]). The move it made is its new
     * speed and the turn passes to the other player. Null when that dot is not one of the
     * [moves] offered to the player.
     */
    fun move(state: RacetrackState, player: Int, toX: Int, toY: Int): RacetrackState? {
        if (moves(state, player).none { it.x == toX && it.y == toY }) return null
        val car = state.car(player)
        val next = Car(toX, toY, toX - car.x, toY - car.y)
        return state.with(player, next).copy(turn = 1 - player)
    }

    /** How close to a dot an endpoint has to be, as a fraction of the dot spacing. */
    const val TOLERANCE = 0.45f

    /** The dot nearest to [p] when it lies within [maxDistance] px, or null. */
    fun dotNear(area: Area, p: Pt, maxDistance: Float = TOLERANCE * cell(area)): Pair<Int, Int>? {
        val s = cell(area)
        if (s <= 0f || maxDistance <= 0f) return null
        val o = origin(area)
        val x = ((p.x - o.x) / s).roundToInt()
        val y = ((p.y - o.y) / s).roundToInt()
        if (!onGrid(x, y)) return null
        val dot = point(area, x, y)
        return if (hypot(dot.x - p.x, dot.y - p.y) <= maxDistance) x to y else null
    }

    /**
     * The move the ink stands for, lifted to play: one line drawn from the car's dot to one of the
     * dots [moves] offers. The move is the dot drawn to; the line itself is painted by the screen.
     */
    fun readMove(state: RacetrackState, strokes: List<Stroke>): MoveResult<RacetrackMove> {
        if (strokes.isEmpty()) return MoveResult.Rejected("Draw from your car to a dot")
        val player = state.turn
        val car = state.car(player)
        val area = state.area
        val first = strokes.first().points.first()
        val last = strokes.last().points.last()
        val from = dotNear(area, Pt(first.x, first.y))
        if (from == null || from.first != car.x || from.second != car.y) return MoveResult.Rejected("Start the line at your car")
        val to = dotNear(area, Pt(last.x, last.y)) ?: return MoveResult.Rejected("End the line on a dot")
        val move = moves(state, player).firstOrNull { it.x == to.first && it.y == to.second }
            ?: return MoveResult.Rejected("Draw to one of the marked dots")
        return MoveResult.Accepted(move)
    }

    /** A lap is one crossing of the start line forward. */
    const val LAP = 1

    /** How close to the start line a dot counts as standing on it, in cells. */
    private const val ON_LINE = 1e-4f

    /** Two cars this close to the same distance past the line are equally far past it. */
    private const val TIE = 0.01f

    /**
     * Play the accepted [step] of the player to move, or null when it is not one of [moves] or the
     * race is over. A move that crosses the start line counts +1 forward and -1 backward; standing
     * on the line counts as past it. A player who crosses forward finishes: the other player gets
     * one last move ([RacetrackState.lastChance]). After that last move the race is over and
     * [outcome] decides it. A player with no allowed dot left crashes, as [settle] says, unless the
     * race is decided by the move.
     */
    fun play(state: RacetrackState, step: RacetrackMove): RacetrackState? {
        if (outcome(state) != null) return null
        val p = state.turn
        val moved = move(state, p, step.x, step.y) ?: return null
        val crossed = crossing(state.track, state.car(p), moved.car(p))
        var s = if (p == 0) {
            moved.copy(foxCrossings = moved.foxCrossings + crossed)
        } else {
            moved.copy(owlCrossings = moved.owlCrossings + crossed)
        }
        if (state.lastChance) return s.copy(over = true)
        if (s.finished(p)) {
            s = s.copy(lastChance = true)
            return if (crashes(s)) {
                val o = s.turn
                s.with(o, s.car(o).copy(dx = 0, dy = 0)).copy(over = true)
            } else {
                s
            }
        }
        return settle(s)
    }

    /**
     * How a move from [from] to [to] changes the player's crossing count: +1 when the line is
     * crossed from behind to past it (the way the lap runs), -1 when it is crossed backwards, 0
     * otherwise. Standing on the line counts as past it. Only a crossing point on the road next
     * to the start ([Track.startZone]) counts: the start line's extension crosses the far side of
     * the loop too, and a pen-drawn hairpin may pass close to the start, neither of which is a lap.
     */
    internal fun crossing(track: Track, from: Car, to: Car): Int {
        val line = track.startLine
        val a = line.side(from.x.toFloat(), from.y.toFloat())
        val b = line.side(to.x.toFloat(), to.y.toFloat())
        val pastA = a >= -ON_LINE
        val pastB = b >= -ON_LINE
        if (pastA == pastB) return 0
        val t = a / (a - b)
        val cx = from.x + (to.x - from.x) * t
        val cy = from.y + (to.y - from.y) * t
        if (distanceToZone(track.startZone, Pt(cx, cy)) > ROAD_HALF + 0.001f) return 0
        return if (!pastA) 1 else -1
    }

    /**
     * How the race stands: null while it is still on. When a player finishes, the other gets one
     * last move. If both finished, the one further past the start line wins, otherwise it is a
     * draw; if only one finished, that player wins.
     */
    fun outcome(state: RacetrackState): Outcome? {
        if (!state.over) return null
        val foxDone = state.finished(0)
        val owlDone = state.finished(1)
        if (foxDone && owlDone) {
            val line = state.track.startLine
            val f = line.side(state.fox.x.toFloat(), state.fox.y.toFloat())
            val o = line.side(state.owl.x.toFloat(), state.owl.y.toFloat())
            return when {
                f > o + TIE -> Outcome.Winner(0)
                o > f + TIE -> Outcome.Winner(1)
                else -> Outcome.Draw
            }
        }
        return when {
            foxDone -> Outcome.Winner(0)
            owlDone -> Outcome.Winner(1)
            else -> null
        }
    }

    /**
     * What the move from [before] to [after] says in the status line: a car left standing where it
     * was because no dot was left (the mover, or the other car that [settle] stopped at once), the
     * mover's lap that gives the other player one last move, or a move backwards over the start
     * line. Null for an ordinary move.
     */
    fun notice(before: RacetrackState, after: RacetrackState): RacetrackNotice? {
        val p = before.turn
        val other = 1 - p
        val moverCrashed = after.car(p).x == before.car(p).x && after.car(p).y == before.car(p).y
        val otherWasMoving = before.car(other).dx != 0 || before.car(other).dy != 0
        val otherCrashed = otherWasMoving && after.car(other).dx == 0 && after.car(other).dy == 0
        return when {
            moverCrashed -> RacetrackNotice(RacetrackNotice.Kind.CRASH, p)
            otherCrashed -> RacetrackNotice(RacetrackNotice.Kind.CRASH, other)
            !before.lastChance && after.lastChance -> RacetrackNotice(RacetrackNotice.Kind.LAST_MOVE, p)
            crossing(before.track, before.car(p), after.car(p)) < 0 -> RacetrackNotice(RacetrackNotice.Kind.WRONG_WAY, p)
            else -> null
        }
    }

    /**
     * A race saved on another board fitted into [to]: the dots follow the area (the track is
     * kept in grid units), so one uniform scale and centring moves the whole race together.
     */
    fun rescale(state: RacetrackState, to: Area): RacetrackState =
        state.copy(area = BoardFit.fitted(state.area, to))

    /** A fresh race on [track]: both cars stand side by side on the start line, Fox to move. */
    fun start(area: Area, track: Track): RacetrackState {
        val line = track.startLine
        val (fx, fy) = line.foxDot
        val (ox, oy) = line.owlDot
        return RacetrackState(area, track, fox = Car(fx, fy), owl = Car(ox, oy), turn = 0)
    }

    /**
     * A player with no allowed dot left crashes: the car stays where it is, its speed is zero and
     * the turn is over. Applies to the player to move and to the other player when the crash
     * leaves them stuck too; a state whose player to move can move is returned as it is.
     */
    fun settle(state: RacetrackState): RacetrackState {
        var s = state
        var crashes = 0
        while (crashes < 2 && moves(s, s.turn).isEmpty()) {
            val p = s.turn
            s = s.with(p, s.car(p).copy(dx = 0, dy = 0)).copy(turn = 1 - p)
            crashes++
        }
        return s
    }

    /** Whether the player to move has no allowed dot left: the car crashes. */
    fun crashes(state: RacetrackState): Boolean = moves(state, state.turn).isEmpty()

    // --- the track: a closed loop, the road about four cells wide ---

    /** Half the road width in cells: the road is about four cells wide, two cells either side of the centreline. */
    const val ROAD_HALF = 2f

    /** The road is about four cells wide. */
    const val ROAD_WIDTH = ROAD_HALF * 2

    /**
     * How finely a line is sampled when its points are checked against the road, in cells: fine
     * enough that even the narrowest gap between two road edges (legs just over four cells apart)
     * is caught. The table builder walks the same step.
     */
    const val LINE_STEP = 0.05f

    /** How far from [Track.start] along the loop a crossing of the start line may lie: the road's half width plus two cells. */
    internal const val CROSSING_REACH = ROAD_HALF + 2f

    /** A loop shorter than this (in cells along its centreline) is refused: a lap needs room. */
    const val MIN_TRACK_LENGTH = 40f

    /**
     * The two road edges of [track], in grid units: the centreline moved [ROAD_HALF] cells to each
     * side, with the loops taken out that an offset makes on the inside of a corner tighter than
     * the road is wide. Every point that is kept sits exactly [ROAD_HALF] from the centreline.
     */
    fun roadEdges(track: Track): Pair<List<Pt>, List<Pt>> {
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
            left.add(Pt(c[i].x + nx * ROAD_HALF, c[i].y + ny * ROAD_HALF))
            right.add(Pt(c[i].x - nx * ROAD_HALF, c[i].y - ny * ROAD_HALF))
        }
        return trimLoops(left) to trimLoops(right)
    }

    /**
     * Takes the loops out of a closed offset polyline: wherever two of its edges cross, the
     * shorter of the two arcs between them is dropped and the crossing point takes its place, so
     * what is left is one simple border. The points that stay are the original ones, untouched.
     */
    internal fun trimLoops(input: List<Pt>): List<Pt> {
        var pts = input
        while (pts.size >= 4) {
            val n = pts.size
            var cut: Pair<Int, Int>? = null
            var at: Pt? = null
            loop@ for (i in 0 until n) {
                for (j in i + 1 until n) {
                    if (j == i + 1 || (i == 0 && j == n - 1)) continue
                    val p = segmentCrossPoint(pts[i], pts[(i + 1) % n], pts[j], pts[(j + 1) % n]) ?: continue
                    cut = i to j
                    at = p
                    break@loop
                }
            }
            val c = cut ?: break
            val p = at!!
            val (i, j) = c
            // The two arcs between the crossing edges: i+1 .. j (inside), and j+1 .. n-1, 0 .. i (outside).
            val inside = ArrayList<Pt>()
            for (k in i + 1..j) inside.add(pts[k])
            val outside = ArrayList<Pt>()
            for (k in j + 1 until n) outside.add(pts[k])
            for (k in 0..i) outside.add(pts[k])
            val keepInside = pathLength(inside) > pathLength(outside)
            val next = ArrayList<Pt>()
            if (keepInside) {
                next.add(p)
                next.addAll(inside)
            } else {
                next.addAll(outside)
                next.add(p)
            }
            pts = next.filterIndexed { k, q ->
                val prev = next[(k - 1 + next.size) % next.size]
                hypot(q.x - prev.x, q.y - prev.y) > 1e-4f
            }
        }
        return pts
    }

    /** Length of the open polyline [pts] in cells, including the step from its last point to its first. */
    private fun pathLength(pts: List<Pt>): Float {
        if (pts.size < 2) return 0f
        var len = 0f
        for (i in 0 until pts.size) {
            val a = pts[i]
            val b = pts[(i + 1) % pts.size]
            len += hypot(b.x - a.x, b.y - a.y)
        }
        return len
    }

    /** Where the segments a-b and c-d cross, or null when they do not properly cross. */
    private fun segmentCrossPoint(a: Pt, b: Pt, c: Pt, d: Pt): Pt? {
        val rx = b.x - a.x
        val ry = b.y - a.y
        val sx = d.x - c.x
        val sy = d.y - c.y
        val denom = rx * sy - ry * sx
        if (kotlin.math.abs(denom) < 1e-7f) return null
        val t = ((c.x - a.x) * sy - (c.y - a.y) * sx) / denom
        val u = ((c.x - a.x) * ry - (c.y - a.y) * rx) / denom
        if (t <= 0f || t >= 1f || u <= 0f || u >= 1f) return null
        return Pt(a.x + rx * t, a.y + ry * t)
    }

    /** Whether the closed polyline [pts] crosses itself: two edges that share no corner cross. */
    internal fun selfCrosses(pts: List<Pt>): Boolean {
        val n = pts.size
        if (n < 4) return false
        for (i in 0 until n) {
            for (j in i + 1 until n) {
                if (j == i + 1 || (i == 0 && j == n - 1)) continue
                if (segmentsCross(pts[i], pts[(i + 1) % n], pts[j], pts[(j + 1) % n])) return true
            }
        }
        return false
    }

    /**
     * Along-the-track distance in cells from which two points of the loop count as separate parts:
     * closer along the loop they are just the curve itself, farther apart their edges may not touch.
     */
    const val PART_GAP = 12f

    /** How far the pen's end may miss the start of the loop and still count as a closed loop, in cells. */
    const val CLOSE_TOLERANCE = 2.5f

    /** Distance from a board point [p] to the segment from [a] to [b]. */
    private fun segmentDistance(p: Pt, a: Pt, b: Pt): Float {
        val dx = b.x - a.x
        val dy = b.y - a.y
        val len2 = dx * dx + dy * dy
        val t = if (len2 == 0f) 0f else (((p.x - a.x) * dx + (p.y - a.y) * dy) / len2).coerceIn(0f, 1f)
        return hypot(p.x - (a.x + t * dx), p.y - (a.y + t * dy))
    }

    /** Distance from a grid point to the track's centreline, in cells. */
    fun distanceTo(track: Track, p: Pt): Float {
        val c = track.centre
        var best = Float.MAX_VALUE
        for (i in c.indices) {
            val d = segmentDistance(p, c[i], c[(i + 1) % c.size])
            if (d < best) best = d
        }
        return best
    }

    /** Whether a grid point lies on the road. */
    fun onTrack(track: Track, p: Pt): Boolean = distanceTo(track, p) <= ROAD_HALF + 0.001f

    /** Whether the whole line from [a] to [b] stays on the road. */
    fun lineOnTrack(track: Track, a: Pt, b: Pt): Boolean {
        if (!onTrack(track, a) || !onTrack(track, b)) return false
        val len = hypot(b.x - a.x, b.y - a.y)
        val steps = max(1, ceil(len / LINE_STEP).toInt())
        for (i in 1 until steps) {
            val t = i.toFloat() / steps
            if (!onTrack(track, Pt(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t))) return false
        }
        return true
    }

    /** Length of a closed loop's centreline in cells. */
    fun loopLength(centre: List<Pt>): Float {
        var len = 0f
        for (i in centre.indices) {
            val a = centre[i]
            val b = centre[(i + 1) % centre.size]
            len += hypot(b.x - a.x, b.y - a.y)
        }
        return len
    }

    /**
     * Why the closed loop [centre] cannot be a track, or null when it can: it must form one closed
     * loop, must not be too short, may not leave the page, may not cross itself and no two parts
     * may come so close that their road edges touch.
     */
    fun trackRefusal(centre: List<Pt>): String? {
        if (centre.size < 3) return "Draw one closed loop"
        if (loopLength(centre) < MIN_TRACK_LENGTH) return "The track is too short"
        for (p in centre) {
            if (p.x < ROAD_HALF || p.x > COLS - ROAD_HALF || p.y < ROAD_HALF || p.y > ROWS - ROAD_HALF) {
                return "The track leaves the page"
            }
        }
        val n = centre.size
        for (i in 0 until n) {
            for (j in i + 1 until n) {
                if (j == (i + 1) % n || (j + 1) % n == i) continue
                if (segmentsCross(centre[i], centre[(i + 1) % n], centre[j], centre[(j + 1) % n])) {
                    return "The track crosses itself"
                }
            }
        }
        if (partsTooClose(centre)) return "Two parts of the track are too close"
        return null
    }

    /** Signed area of the triangle a, b, c: the sign tells which side of ab the point c lies on. */
    private fun orient(a: Pt, b: Pt, c: Pt): Float = (b.x - a.x) * (c.y - a.y) - (b.y - a.y) * (c.x - a.x)

    private fun segmentsCross(a: Pt, b: Pt, c: Pt, d: Pt): Boolean {
        val o1 = orient(a, b, c)
        val o2 = orient(a, b, d)
        val o3 = orient(c, d, a)
        val o4 = orient(c, d, b)
        val straddles = (o1 > 0f && o2 < 0f) || (o1 < 0f && o2 > 0f)
        val other = (o3 > 0f && o4 < 0f) || (o3 < 0f && o4 > 0f)
        return straddles && other
    }

    /** Whether two parts of the loop that are far apart along it come so close that their edges touch. */
    private fun partsTooClose(centre: List<Pt>): Boolean {
        val pts = resample(centre, 0.5f)
        val n = pts.size
        if (n < 3) return false
        val along = FloatArray(n + 1)
        for (i in 0 until n) {
            val a = pts[i]
            val b = pts[(i + 1) % n]
            along[i + 1] = along[i] + hypot(b.x - a.x, b.y - a.y)
        }
        val total = along[n]
        for (i in 0 until n) {
            for (j in i + 1 until n) {
                val apart = along[j] - along[i]
                if (min(apart, total - apart) < PART_GAP) continue
                val d = hypot(pts[i].x - pts[j].x, pts[i].y - pts[j].y)
                if (d <= ROAD_WIDTH) return true
            }
        }
        return false
    }

    /** A board point [p] in grid units (dots at whole numbers). */
    fun gridPoint(area: Area, p: Pt): Pt {
        val s = cell(area)
        val o = origin(area)
        return Pt((p.x - o.x) / s, (p.y - o.y) / s)
    }

    /** How far along the track from [Track.start] a dot may sit and still be a start dot, in cells. */
    private const val START_ALONG = 1.5f

    /** A grid dot near the start line, with its distance along the track and its side of the line. */
    private data class StartDot(val x: Int, val y: Int, val side: Float, val along: Float)

    /** How far either side of [Track.start] the tangent is read along the centreline, in cells. */
    private const val TANGENT_REACH = 1f

    /** A point [cells] along the centreline from the point at fraction [t] of segment [seg], forward or backward. */
    private fun alongCentreline(centre: List<Pt>, seg: Int, t: Float, cells: Float, forward: Boolean): Pt {
        val n = centre.size
        var i = seg
        var frac = t
        var left = cells
        var guard = 0
        while (guard <= n) {
            guard++
            val a = centre[i]
            val b = centre[(i + 1) % n]
            val len = hypot(b.x - a.x, b.y - a.y)
            if (len <= 0f) {
                i = if (forward) (i + 1) % n else (i - 1 + n) % n
                frac = if (forward) 0f else 1f
                continue
            }
            val toEnd = if (forward) len * (1f - frac) else len * frac
            if (left <= toEnd) {
                val u = frac + if (forward) left / len else -left / len
                return Pt(a.x + (b.x - a.x) * u, a.y + (b.y - a.y) * u)
            }
            left -= toEnd
            if (forward) {
                i = (i + 1) % n
                frac = 0f
            } else {
                i = (i - 1 + n) % n
                frac = 1f
            }
        }
        return centre[seg]
    }

    /** The segment of the centreline nearest to [Track.start] and the fraction along it. */
    private fun startParam(track: Track): Pair<Int, Float> {
        val c = track.centre
        val n = c.size
        var seg = 0
        var tAt = 0f
        var best = Float.MAX_VALUE
        for (i in 0 until n) {
            val a = c[i]
            val b = c[(i + 1) % n]
            val dx = b.x - a.x
            val dy = b.y - a.y
            val len2 = dx * dx + dy * dy
            if (len2 <= 0f) continue
            val t = (((track.start.x - a.x) * dx + (track.start.y - a.y) * dy) / len2).coerceIn(0f, 1f)
            val d = hypot(track.start.x - (a.x + t * dx), track.start.y - (a.y + t * dy))
            if (d < best) {
                best = d
                seg = i
                tAt = t
            }
        }
        return seg to tAt
    }

    /**
     * A point [cells] along the lap from [Track.start], in grid units: positive is the way the lap
     * runs, negative back along the road. Follows the centreline, so it stays on the road round
     * corners too.
     */
    fun pointAlong(track: Track, cells: Float): Pt {
        val (seg, tAt) = startParam(track)
        return if (cells >= 0f) {
            alongCentreline(track.centre, seg, tAt, cells, forward = true)
        } else {
            alongCentreline(track.centre, seg, tAt, -cells, forward = false)
        }
    }

    /**
     * The arrow that says which way the lap runs, in grid units. [onRoad] is true when it sits on
     * the road just behind the start line because the infield had no room for it; otherwise it is
     * beside the road inside the loop next to the start line, where no dot and no car ever is.
     */
    data class DirectionArrow(val outline: List<Pt>, val onRoad: Boolean)

    /**
     * The direction arrow of [track]: a real arrow with a shaft and a filled head, pointing along
     * the driving direction at the start line. It is placed beside the road inside the loop next
     * to the start line; where the infield has no room for it, it goes on the road just behind the
     * line, out of reach of the start dots and the dots of a first move from standstill.
     */
    fun directionArrow(track: Track): DirectionArrow {
        val u = track.startLine.normal
        val s = pointAlong(track, 0f)
        val perp = Pt(-u.y, u.x)
        val probe = ROAD_HALF + 0.8f
        val inward = if (insideLoop(track.centre, Pt(s.x + perp.x * probe, s.y + perp.y * probe))) perp else Pt(-perp.x, -perp.y)
        val side = ROAD_HALF + ARROW_GAP + ARROW_HEAD_HALF
        fun at(a: Float, i: Float) = Pt(s.x + u.x * a + inward.x * i, s.y + u.y * a + inward.y * i)
        val outline = listOf(
            at(ARROW_TAIL, side - ARROW_SHAFT_HALF),
            at(ARROW_HEAD_BASE, side - ARROW_SHAFT_HALF),
            at(ARROW_HEAD_BASE, side - ARROW_HEAD_HALF),
            at(ARROW_TIP, side),
            at(ARROW_HEAD_BASE, side + ARROW_HEAD_HALF),
            at(ARROW_HEAD_BASE, side + ARROW_SHAFT_HALF),
            at(ARROW_TAIL, side + ARROW_SHAFT_HALF),
        )
        return if (arrowFits(track, outline)) DirectionArrow(outline, false) else DirectionArrow(roadArrow(track), true)
    }

    /** Whether every point of the closed [outline] lies inside the loop, clear of the road. */
    private fun arrowFits(track: Track, outline: List<Pt>): Boolean {
        val n = outline.size
        for (i in 0 until n) {
            val a = outline[i]
            val b = outline[(i + 1) % n]
            val steps = max(1, ceil(hypot(b.x - a.x, b.y - a.y) / 0.1f).toInt())
            for (k in 0..steps) {
                val t = k.toFloat() / steps
                val p = Pt(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)
                if (!insideLoop(track.centre, p)) return false
                if (distanceTo(track, p) <= ROAD_HALF + ARROW_CLEAR) return false
            }
        }
        return true
    }

    /** Whether [p] lies inside the closed polyline [poly] (ray casting). */
    private fun insideLoop(poly: List<Pt>, p: Pt): Boolean {
        var inside = false
        var j = poly.size - 1
        for (i in poly.indices) {
            val a = poly[i]
            val b = poly[j]
            if ((a.y > p.y) != (b.y > p.y) && p.x < (b.x - a.x) * (p.y - a.y) / (b.y - a.y) + a.x) inside = !inside
            j = i
        }
        return inside
    }

    /** The arrow on the road just behind the start line, following the centreline round a corner. */
    private fun roadArrow(track: Track): List<Pt> {
        fun sidePoint(cells: Float, offset: Float): Pt {
            val p = pointAlong(track, cells)
            val ahead = pointAlong(track, cells + 0.2f)
            val behind = pointAlong(track, cells - 0.2f)
            val dx = ahead.x - behind.x
            val dy = ahead.y - behind.y
            val len = hypot(dx, dy)
            if (len <= 1e-4f) return p
            return Pt(p.x - dy / len * offset, p.y + dx / len * offset)
        }
        val out = ArrayList<Pt>()
        var c = ROAD_ARROW_TAIL
        while (c < ROAD_ARROW_BASE - 0.001f) {
            out.add(sidePoint(c, ARROW_SHAFT_HALF))
            c += 0.25f
        }
        out.add(sidePoint(ROAD_ARROW_BASE, ARROW_SHAFT_HALF))
        out.add(sidePoint(ROAD_ARROW_BASE, ARROW_HEAD_HALF))
        out.add(pointAlong(track, ROAD_ARROW_TIP))
        out.add(sidePoint(ROAD_ARROW_BASE, -ARROW_HEAD_HALF))
        out.add(sidePoint(ROAD_ARROW_BASE, -ARROW_SHAFT_HALF))
        c = ROAD_ARROW_BASE - 0.25f
        while (c > ROAD_ARROW_TAIL + 0.001f) {
            out.add(sidePoint(c, -ARROW_SHAFT_HALF))
            c -= 0.25f
        }
        out.add(sidePoint(ROAD_ARROW_TAIL, -ARROW_SHAFT_HALF))
        return out
    }

    /** The arrow shape in grid units, along the lap: shaft half height, head length and width, gap to the road edge. */
    private const val ARROW_TAIL = -1.4f
    private const val ARROW_HEAD_BASE = 0.25f
    private const val ARROW_TIP = 1.4f
    private const val ARROW_SHAFT_HALF = 0.20f
    private const val ARROW_HEAD_HALF = 0.60f
    private const val ARROW_GAP = 0.75f

    /**
     * How much clear road-free space the infield arrow keeps from the road edge, in cells. A car dot
     * can sit 2.0 cells from the centreline and its ring reaches 0.6 past it, so the outline must
     * stay more than 2.6 cells from the centreline to be sure of clearing every dot (review: a
     * narrow drawn rectangle let a marked dot come 0.47 cells from the arrow).
     */
    private const val ARROW_CLEAR = 0.6f

    /** The arrow on the road behind the start line, in cells along the centreline: tail, head base, tip. */
    private const val ROAD_ARROW_TAIL = -5.2f
    private const val ROAD_ARROW_BASE = -3.55f
    private const val ROAD_ARROW_TIP = -2.4f

    /**
     * The stretch of the centreline from [CROSSING_REACH] cells before the start to
     * [CROSSING_REACH] cells after it: the road next to it is where a crossing of the start line
     * counts.
     */
    internal fun startZone(track: Track): List<Pt> {
        val c = track.centre
        val (seg, tAt) = startParam(track)
        val steps = 8
        val out = ArrayList<Pt>(2 * steps + 1)
        for (k in -steps..steps) {
            val cells = CROSSING_REACH * k / steps
            out.add(
                if (cells >= 0f) alongCentreline(c, seg, tAt, cells, forward = true)
                else alongCentreline(c, seg, tAt, -cells, forward = false),
            )
        }
        return out
    }

    /** Distance from a board point [p] to a short polyline [zone], in cells. */
    private fun distanceToZone(zone: List<Pt>, p: Pt): Float {
        var best = Float.MAX_VALUE
        for (i in 0 until zone.size - 1) {
            val d = segmentDistance(p, zone[i], zone[i + 1])
            if (d < best) best = d
        }
        return best
    }

    /** The direction the lap runs at [Track.start]: the direction of the centreline from a point a
     * cell behind the start to a point a cell ahead of it, so a coarse polygon corner or an
     * unevenly sampled loop still gives the direction along the road.
     */
    private fun startDirection(track: Track): Pt {
        val c = track.centre
        val (seg, tAt) = startParam(track)
        val ahead = alongCentreline(c, seg, tAt, TANGENT_REACH, forward = true)
        val behind = alongCentreline(c, seg, tAt, TANGENT_REACH, forward = false)
        val dx = ahead.x - behind.x
        val dy = ahead.y - behind.y
        val len = hypot(dx, dy)
        return if (len <= 0f) Pt(1f, 0f) else Pt(dx / len, dy / len)
    }

    /**
     * The start line of [track]: the two dots on the road nearest to the line across the
     * centreline at [Track.start], one either side of it, and the direction the lap runs there.
     */
    fun buildStartLine(track: Track): StartLine {
        val f = startDirection(track)
        val across = Pt(-f.y, f.x)
        val s = track.start
        val dots = ArrayList<StartDot>()
        for (x in 0..COLS) {
            for (y in 0..ROWS) {
                if (!onTrack(track, Pt(x.toFloat(), y.toFloat()))) continue
                val along = (x - s.x) * f.x + (y - s.y) * f.y
                if (kotlin.math.abs(along) > START_ALONG) continue
                val side = (x - s.x) * across.x + (y - s.y) * across.y
                if (kotlin.math.abs(side) > ROAD_HALF + 0.001f) continue
                dots.add(StartDot(x, y, side, along))
            }
        }
        require(dots.isNotEmpty()) { "a track needs dots on its road at the start line" }
        // Dots nearest the start line along the track first, then nearest the centreline across it:
        // the two start dots sit side by side across the road, not along it.
        val nearest = compareBy<StartDot>({ kotlin.math.abs(it.along) }, { kotlin.math.abs(it.side) })
        val left = dots.filter { it.side < -ON_LINE }.minWithOrNull(nearest)
        val right = dots.filter { it.side > ON_LINE }.minWithOrNull(nearest)
        val onLine = dots.filter { kotlin.math.abs(it.side) <= ON_LINE }.minWithOrNull(nearest)
        val fox = left ?: onLine ?: right ?: dots.minWithOrNull(nearest)!!
        val owl = right ?: onLine?.takeIf { it != fox } ?: dots.firstOrNull { it != fox } ?: fox
        val d = Pt((owl.x - fox.x).toFloat(), (owl.y - fox.y).toFloat())
        val dl = hypot(d.x, d.y)
        val raw = if (dl <= 0f) across else Pt(d.y / dl, -d.x / dl)
        val normal = if (raw.x * f.x + raw.y * f.y < 0f) Pt(-raw.x, -raw.y) else raw
        return StartLine(fox.x to fox.y, owl.x to owl.y, normal, Pt(fox.x.toFloat(), fox.y.toFloat()))
    }

    /** The two dots the cars start on, side by side on the start line: Fox's dot and Owl's dot. */
    fun startDots(track: Track): Pair<Pair<Int, Int>, Pair<Int, Int>> {
        val line = track.startLine
        return line.foxDot to line.owlDot
    }

    /**
     * The track the ink draws: one closed loop with the pen, smoothed and rounded, or a clear
     * refusal (not closed, too short, off the page, crossing itself, two parts too close).
     */
    fun trackFromStrokes(area: Area, strokes: List<Stroke>): MoveResult<Track> {
        val raw = strokes.flatMap { it.points }.map { gridPoint(area, Pt(it.x, it.y)) }
        if (raw.size < 3) return MoveResult.Rejected("Draw one closed loop")
        val gap = hypot(raw.first().x - raw.last().x, raw.first().y - raw.last().y)
        if (gap > CLOSE_TOLERANCE) return MoveResult.Rejected("Draw one closed loop")
        val loop = smooth(resample(raw, 0.5f))
        trackRefusal(loop)?.let { return MoveResult.Rejected(it) }
        return MoveResult.Accepted(Track(loop, loop.first()))
    }

    /** The closed polyline [pts] resampled every [step] cells. */
    private fun resample(pts: List<Pt>, step: Float): List<Pt> {
        val closed = pts + pts.first()
        val out = ArrayList<Pt>()
        var carry = 0f
        for (i in 0 until closed.size - 1) {
            val a = closed[i]
            val b = closed[i + 1]
            val len = hypot(b.x - a.x, b.y - a.y)
            if (len <= 0f) continue
            var t = carry
            while (t < len) {
                val u = t / len
                out.add(Pt(a.x + (b.x - a.x) * u, a.y + (b.y - a.y) * u))
                t += step
            }
            carry = t - len
        }
        return out
    }

    /** Round off pen wobble: a circular moving average over the closed loop, [passes] times. */
    private fun smooth(pts: List<Pt>, radius: Int = 2, passes: Int = 2): List<Pt> {
        var cur = pts
        repeat(passes) {
            val old = cur
            val n = old.size
            val window = (2 * radius + 1).toFloat()
            cur = List(n) { i ->
                var sx = 0f
                var sy = 0f
                for (k in -radius..radius) {
                    val p = old[((i + k) % n + n) % n]
                    sx += p.x
                    sy += p.y
                }
                Pt(sx / window, sy / window)
            }
        }
        return cur
    }
}
