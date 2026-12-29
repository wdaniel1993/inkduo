package io.github.wdaniel1993.inkduo.games.racetrack

import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.InkStyle
import io.github.wdaniel1993.inkduo.core.game.MoveResult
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
 * A closed racing track: [centre] is its centreline in grid units (dots sit at whole numbers,
 * x 0..[Racetrack.COLS], y 0..[Racetrack.ROWS]), closed from the last point back to the first.
 * [start] is the point on it where the start line crosses. The road is about four cells wide.
 */
data class Track(val centre: List<Pt>, val start: Pt) {
    init {
        require(centre.size >= 3) { "a track needs at least three centre points" }
    }
}

/**
 * Racetrack on the same 20 x 26 grid of cells on every device: dots at x 0..[Racetrack.COLS]
 * and y 0..[Racetrack.ROWS]. Fox is player 0, Owl player 1; [turn] is the player to move next.
 * Cars stand on dots on [track] and move from dot to dot, so a move is the car's new speed.
 */
data class RacetrackState(
    val area: Area,
    val track: Track,
    val fox: Car,
    val owl: Car,
    val turn: Int = 0,
) {
    fun car(player: Int): Car = if (player == 0) fox else owl

    fun with(player: Int, car: Car): RacetrackState =
        if (player == 0) copy(fox = car) else copy(owl = car)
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

    /** Play the accepted [step] of the player to move, or null when it is no longer one of [moves]. */
    fun play(state: RacetrackState, step: RacetrackMove): RacetrackState? =
        move(state, state.turn, step.x, step.y)?.let { settle(it) }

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

    /** A loop shorter than this (in cells along its centreline) is refused: a lap needs room. */
    const val MIN_TRACK_LENGTH = 40f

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
        val steps = max(1, ceil(len / 0.2f).toInt())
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
