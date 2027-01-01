package io.github.wdaniel1993.inkduo.games.sprouts

import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.BoardFit
import io.github.wdaniel1993.inkduo.core.game.MoveResult
import io.github.wdaniel1993.inkduo.core.game.Outcome
import io.github.wdaniel1993.inkduo.core.game.Pt
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * A dot: where it sits and how many of its three line ends are already in use. A dot that takes
 * all three is full and turns solid black.
 */
data class SproutDot(val x: Float, val y: Float, val ends: Int = 0) {
    val position: Pt get() = Pt(x, y)
    val full: Boolean get() = ends >= Sprouts.ENDS_PER_DOT

    /** How many line ends this dot can still take. */
    val free: Int get() = (Sprouts.ENDS_PER_DOT - ends).coerceAtLeast(0)
}

/**
 * One line from dot [a] to dot [b] — the same index for a loop — as the route the pen drew.
 * [points] run from the centre of [a] to the centre of [b].
 */
data class SproutLine(val a: Int, val b: Int, val points: List<Pt>)

/**
 * One move: a line from dot [a] to dot [b] (equal for a loop), [points] running from the centre
 * of [a] to the centre of [b]. [Sprouts.play] puts the new dot on it: near the middle, where
 * there is most room.
 */
data class SproutsMove(val a: Int, val b: Int, val points: List<Pt>)

/**
 * A Sprouts position: the dots (the first ones from the start, every later one added by a move),
 * the lines drawn so far, whose turn it is and who started. [over] is set once the player to move
 * has no line left ([SproutsSearch.anyMove] decides that off the pen path); the player who drew
 * the last line has then won.
 */
data class SproutsState(
    val area: Area,
    val dots: List<SproutDot>,
    val lines: List<SproutLine> = emptyList(),
    val turn: Int = 0,
    val starter: Int = 0,
    val moves: Int = 0,
    val over: Boolean = false,
    /** How many dots the game started with (3, 4 or 5): a rematch uses the same game. */
    val startCount: Int = dots.size,
) {
    fun dot(i: Int): Pt = dots[i].position
}

/**
 * Sprouts: a line from one dot to another (or back to the same dot), never crossing or touching
 * a line, itself or a dot. The app puts a new dot on every new line, so the game grows; a dot
 * takes three line ends, and whoever draws the last possible line wins.
 */
object Sprouts {
    /** A dot takes three line ends; a new dot already has two (one line runs through it). */
    const val ENDS_PER_DOT = 3

    /** A new dot sits on its line, so two of its three ends are used from the start. */
    const val NEW_DOT_ENDS = 2

    /** How many dots a game starts with. */
    val DOT_COUNTS = listOf(3, 4, 5)

    /** Phones only offer the smaller games. */
    val PHONE_DOT_COUNTS = listOf(3, 4)

    const val DEFAULT_DOTS = 3

    /**
     * The gap a line keeps from every other line and from every dot, as a fraction of the board's
     * short side. The same gap decides whether a stroke is accepted and whether a line is still
     * possible ([SproutsSearch]).
     */
    const val GAP_FRACTION = 0.03f

    /** How close a stroke's start or end has to be to a dot, as a fraction of the board's short side. */
    const val SNAP_FRACTION = 0.045f

    /** The dots of the start sit on a circle of this radius, as a fraction of the board's short side. */
    const val START_RADIUS = 0.30f

    /** Lines attach to their dots within this many gaps of the dot centre. */
    const val ATTACH_GAPS = 2.2f

    /**
     * Inside a dot's attach zone a line keeps half a gap from other lines (so three lines can
     * leave one dot); outside it a line keeps the full gap.
     */
    const val INNER_FACTOR = 0.5f

    /**
     * Two parts of a line are compared for a self-touch only when they are more than this many
     * gaps apart along the line: a corner is naturally closer across than along the arc.
     */
    const val SELF_ARC_GAPS = 2f

    fun gap(area: Area): Float = area.minSide * GAP_FRACTION

    /** The radius around a dot inside which a line attaches to it. */
    fun attach(area: Area): Float = gap(area) * ATTACH_GAPS

    /** The clearance a line keeps inside a dot's attach zone: half a gap. */
    fun innerGap(area: Area): Float = gap(area) * INNER_FACTOR

    /**
     * The clearance a line keeps from other lines at [r] from its own endpoint dot: at the dot
     * itself the lines meet, so the clearance grows evenly from zero at the centre to [innerGap]
     * at the edge of the attach zone (an angle of about 13 degrees between two lines), then the
     * full [gap].
     */
    fun gapAt(area: Area, r: Float): Float {
        val attach = attach(area)
        return if (r >= attach) gap(area) else minOf(gap(area), innerGap(area) * r / attach)
    }

    fun snap(area: Area): Float = area.minSide * SNAP_FRACTION

    /** Where the start dot [index] of [count] sits: on a circle in the middle of the board, from the top clockwise. */
    fun startDot(area: Area, index: Int, count: Int): Pt {
        val cx = (area.left + area.right) / 2f
        val cy = (area.top + area.bottom) / 2f
        val radius = area.minSide * START_RADIUS
        val angle = Math.toRadians(-90.0 + index * 360.0 / count)
        return Pt(cx + radius * cos(angle).toFloat(), cy + radius * sin(angle).toFloat())
    }

    /**
     * A Sprouts position saved on another board fitted into [to]: the area, every dot and every
     * drawn route take the same uniform scale and centring, so the lines stay on their dots.
     */
    fun rescale(state: SproutsState, to: Area): SproutsState {
        val f = BoardFit.between(state.area, to)
        return state.copy(
            area = f.map(state.area),
            dots = state.dots.map { dot -> f.map(Pt(dot.x, dot.y)).let { dot.copy(x = it.x, y = it.y) } },
            lines = state.lines.map { line -> line.copy(points = line.points.map { f.map(it) }) },
        )
    }

    /** A fresh game with [count] dots; [starter] draws the first line. */
    fun start(area: Area, count: Int = DEFAULT_DOTS, starter: Int = 0): SproutsState {
        val n = count.coerceIn(DOT_COUNTS.first(), DOT_COUNTS.last())
        val dots = (0 until n).map { i ->
            val p = startDot(area, i, n)
            SproutDot(p.x, p.y)
        }
        return SproutsState(area, dots, turn = starter, starter = starter, startCount = n)
    }

    /** The game after a result: the same number of dots, the other player starts. */
    fun rematch(state: SproutsState): SproutsState =
        start(state.area, state.startCount, starter = 1 - state.starter)

    /** The nearest dot to [p] within [snap] px, or -1. */
    fun nearestDot(state: SproutsState, p: Pt): Int {
        val limit = snap(state.area)
        var best = -1
        var bestD = Float.MAX_VALUE
        for (i in state.dots.indices) {
            val dot = state.dots[i]
            val d = hypot(p.x - dot.x, p.y - dot.y)
            if (d <= limit && d < bestD) {
                best = i
                bestD = d
            }
        }
        return best
    }

    /**
     * The move the ink stands for, lifted to play: one line from a dot with a free end to another
     * (or back to the same dot, which needs two free ends). The ends snap onto their dots and the
     * route is smoothed lightly, never changed; [gapRefusal] is the one gap rule.
     */
    fun readMove(state: SproutsState, strokes: List<Stroke>): MoveResult<SproutsMove> {
        if (state.over) return MoveResult.Rejected("The game is over")
        val raw = strokes.flatMap { it.points }
        if (raw.size < 2) return MoveResult.Rejected("Draw a line from one dot to another")
        val first = Pt(raw.first().x, raw.first().y)
        val last = Pt(raw.last().x, raw.last().y)
        val a = nearestDot(state, first)
        if (a < 0) return MoveResult.Rejected("Start the line on a dot")
        val b = nearestDot(state, last)
        if (b < 0) return MoveResult.Rejected("End the line on a dot")
        if (state.dots[a].free < 1) return MoveResult.Rejected("That dot is full")
        if (a == b) {
            if (state.dots[a].free < 2) return MoveResult.Rejected("A loop needs two free ends")
        } else if (state.dots[b].free < 1) {
            return MoveResult.Rejected("That dot is full")
        }
        val candidates = tidyRoutes(state.area, state.dot(a), state.dot(b), raw.map { Pt(it.x, it.y) })
        var why: String? = null
        for (pts in candidates) {
            val refusal = gapRefusal(state, a, b, pts)
            if (refusal == null) return MoveResult.Accepted(SproutsMove(a, b, pts))
            why = refusal
        }
        return MoveResult.Rejected(why ?: "The line crosses or touches a line")
    }

    /**
     * Snap the ends onto the dots, resample evenly and smooth lightly — the route stays as
     * drawn. Legality is judged on the plain resampled route (so smoothing never turns a drawn
     * line into a refused one): smoothing is kept only when it stays legal.
     */
    internal fun tidy(area: Area, from: Pt, to: Pt, raw: List<Pt>): List<Pt> = tidyRoutes(area, from, to, raw).first()

    /** The tidy route candidates, best first: [Sprouts.readMove] uses the first that is legal. */
    internal fun tidyRoutes(area: Area, from: Pt, to: Pt, raw: List<Pt>): List<List<Pt>> {
        val step = gap(area) / 5f
        val route = ArrayList<Pt>(raw.size + 2)
        route.add(from)
        for (p in raw) {
            if (hypot(p.x - route.last().x, p.y - route.last().y) > step) route.add(p)
        }
        route.add(to)
        val plain = resample(route, step)
        val smoothed = smooth(plain)
        val out = ArrayList<List<Pt>>(3)
        for (c in listOf(smoothed, plain)) if (out.none { it == c }) out.add(c)
        // Last resort: the route resampled without dropping any drawn point and without
        // smoothing — for a corridor the plain candidate's dropped corners cut through. Still
        // sampled densely, so a self-crossing stroke is caught.
        val exact = ArrayList<Pt>(raw.size + 2)
        exact.add(from)
        for (p in raw) {
            val last = exact.last()
            if (hypot(p.x - last.x, p.y - last.y) > 1e-3f) exact.add(p)
        }
        if (hypot(to.x - exact.last().x, to.y - exact.last().y) > 1e-3f) exact.add(to) else exact[exact.size - 1] = to
        val direct = resample(exact, step)
        if (direct.size >= 3 && out.none { it == direct }) out.add(direct)
        return out
    }

    /** The polyline [pts] resampled every [step] px, both ends kept exactly. */
    internal fun resample(pts: List<Pt>, step: Float): List<Pt> {
        val out = ArrayList<Pt>(pts.size)
        out.add(pts.first())
        var since = 0f
        for (i in 0 until pts.size - 1) {
            val a = pts[i]
            val b = pts[i + 1]
            val len = hypot(b.x - a.x, b.y - a.y)
            if (len <= 1e-4f) continue
            var t = step - since
            while (t <= len) {
                val u = t / len
                out.add(Pt(a.x + (b.x - a.x) * u, a.y + (b.y - a.y) * u))
                t += step
            }
            since = len - (t - step)
        }
        val last = pts.last()
        if (out.size == 1 || hypot(out.last().x - last.x, out.last().y - last.y) > step * 0.4f) {
            out.add(last)
        } else {
            out[out.size - 1] = last
        }
        return out
    }

    /** Light smoothing: a 3-point average of the interior points; the ends stay on their dots. */
    internal fun smooth(pts: List<Pt>): List<Pt> {
        if (pts.size < 3) return pts
        val out = ArrayList<Pt>(pts.size)
        out.add(pts.first())
        for (i in 1 until pts.size - 1) {
            out.add(
                Pt(
                    (pts[i - 1].x + pts[i].x + pts[i + 1].x) / 3f,
                    (pts[i - 1].y + pts[i].y + pts[i + 1].y) / 3f,
                ),
            )
        }
        out.add(pts.last())
        return out
    }

    /**
     * A soft curve: [passes] rounds of a moving average over [radius] points either side (the
     * ends stay on their dots). Rounds the corners of a route without leaving it.
     */
    internal fun soft(pts: List<Pt>, radius: Int = 3, passes: Int = 3): List<Pt> {
        if (pts.size < 3) return pts
        var cur = pts
        repeat(passes) {
            val out = ArrayList<Pt>(cur.size)
            out.add(cur.first())
            for (i in 1 until cur.size - 1) {
                var sx = 0f
                var sy = 0f
                var n = 0
                for (k in max(0, i - radius)..min(cur.size - 1, i + radius)) {
                    sx += cur[k].x
                    sy += cur[k].y
                    n++
                }
                out.add(Pt(sx / n, sy / n))
            }
            out.add(cur.last())
            cur = out
        }
        return cur
    }

    /** Distance from [p] to the segment [a]..[b]. */
    internal fun segmentDistance(p: Pt, a: Pt, b: Pt): Float = segmentDistance(p, a.x, a.y, b.x, b.y)

    /** Distance from [p] to the segment (ax, ay)..(bx, by), without building two points. */
    internal fun segmentDistance(p: Pt, ax: Float, ay: Float, bx: Float, by: Float): Float {
        val dx = bx - ax
        val dy = by - ay
        val len2 = dx * dx + dy * dy
        val t = if (len2 == 0f) 0f else (((p.x - ax) * dx + (p.y - ay) * dy) / len2).coerceIn(0f, 1f)
        return hypot(p.x - (ax + t * dx), p.y - (ay + t * dy))
    }

    /** Distance from [p] to the polyline [pts]. */
    internal fun polylineDistance(p: Pt, pts: List<Pt>): Float {
        if (pts.isEmpty()) return Float.MAX_VALUE
        if (pts.size == 1) return hypot(p.x - pts[0].x, p.y - pts[0].y)
        var best = Float.MAX_VALUE
        for (i in 0 until pts.size - 1) {
            val d = segmentDistance(p, pts[i], pts[i + 1])
            if (d < best) best = d
        }
        return best
    }

    /** Arc length along [pts] at every point. */
    internal fun arcLengths(pts: List<Pt>): FloatArray {
        val arc = FloatArray(pts.size)
        for (i in 1 until pts.size) {
            arc[i] = arc[i - 1] + hypot(pts[i].x - pts[i - 1].x, pts[i].y - pts[i - 1].y)
        }
        return arc
    }

    /**
     * The one gap rule, used to accept a stroke and (through [SproutsSearch]) to see whether a
     * line is still possible. Outside a dot's attach zone the line keeps the full [gap] from every
     * line and every dot; inside the attach zone of its own two endpoint dots it keeps half a gap
     * from lines (so three lines can leave one dot), and it always keeps the full gap from every
     * other dot. No two parts of the line more than a gap apart along it come closer than the
     * same limits. Returns the refusal the player reads, or null when the line is legal.
     */
    fun gapRefusal(state: SproutsState, a: Int, b: Int, pts: List<Pt>): String? {
        val gap = gap(state.area)
        val attach = attach(state.area)
        val arc = arcLengths(pts)
        val total = arc.lastOrNull() ?: 0f
        if (total < 2f * gap) return "The line is too short"
        val pa = state.dot(a)
        val pb = state.dot(b)
        val ra = FloatArray(pts.size)
        val rb = FloatArray(pts.size)
        val near = FloatArray(pts.size)
        for (i in pts.indices) {
            val p = pts[i]
            ra[i] = hypot(p.x - pa.x, p.y - pa.y)
            rb[i] = hypot(p.x - pb.x, p.y - pb.y)
            near[i] = minOf(ra[i], rb[i])
        }
        for (i in pts.indices) {
            val p = pts[i]
            for (k in state.dots.indices) {
                if (k == a || k == b) continue
                val d = state.dots[k]
                if (hypot(p.x - d.x, p.y - d.y) < gap - 1e-3f) {
                    // Through the dot's own circle it is a touch; merely within a gap of it, too close.
                    val touch = polylineDistance(Pt(d.x, d.y), pts) <= dotTouch(state.area)
                    return if (touch) "The line crosses or touches a dot" else "Too close to a dot"
                }
            }
            val limit = gapAt(state.area, near[i])
            for (line in state.lines) {
                if (polylineDistance(p, line.points) < limit - 1e-3f) {
                    val cross = crossesLine(pts, line.points, pa, pb, attach)
                    return if (cross) "The line crosses or touches a line" else "Too close to another line"
                }
            }
            for (j in 0 until i) {
                // Only parts far enough apart along the line count as a self-touch: a bend of the
                // pen is naturally closer across a corner than along the arc.
                if (arc[i] - arc[j] <= SELF_ARC_GAPS * gap) continue
                val sameDot = (ra[i] <= attach && ra[j] <= attach) || (rb[i] <= attach && rb[j] <= attach)
                val selfLimit = if (sameDot) minOf(limit, gapAt(state.area, near[j])) else gap
                if (hypot(p.x - pts[j].x, p.y - pts[j].y) < selfLimit - 1e-3f) {
                    val cross = selfCrosses(pts, pa, pb, attach)
                    return if (cross) "The line crosses itself" else "The line is too close to itself"
                }
            }
        }
        return null
    }

    /** The radius of a dot on the board in core units, mirroring `SproutsPainter.dotRadius` without density. */
    internal fun dotTouch(area: Area): Float = area.minSide * 0.011f

    /** Signed area of the triangle a, b, c. */
    private fun orient(a: Pt, b: Pt, c: Pt): Float = (b.x - a.x) * (c.y - a.y) - (b.y - a.y) * (c.x - a.x)

    /** Whether the segments a-b and c-d cross or touch (a shared point counts as touching). */
    private fun segmentsCrossOrTouch(a: Pt, b: Pt, c: Pt, d: Pt): Boolean {
        val o1 = orient(a, b, c)
        val o2 = orient(a, b, d)
        val o3 = orient(c, d, a)
        val o4 = orient(c, d, b)
        if (((o1 > 0f && o2 < 0f) || (o1 < 0f && o2 > 0f)) && ((o3 > 0f && o4 < 0f) || (o3 < 0f && o4 > 0f))) return true
        val eps = TOUCH_EPS
        return segmentDistance(a, c, d) <= eps || segmentDistance(b, c, d) <= eps ||
            segmentDistance(c, a, b) <= eps || segmentDistance(d, a, b) <= eps
    }

    /**
     * Whether the new route [pts] crosses or touches the line [other]. Lines meet at their dots, so
     * a meeting within [attach] of either of the new line's own dots does not count.
     */
    private fun crossesLine(pts: List<Pt>, other: List<Pt>, pa: Pt, pb: Pt, attach: Float): Boolean {
        fun near(p: Pt, q: Pt, d: Pt) = hypot(p.x - d.x, p.y - d.y) <= attach && hypot(q.x - d.x, q.y - d.y) <= attach
        for (i in 0 until pts.size - 1) {
            val a = pts[i]
            val b = pts[i + 1]
            for (j in 0 until other.size - 1) {
                val c = other[j]
                val d = other[j + 1]
                if (!segmentsCrossOrTouch(a, b, c, d)) continue
                if (near(a, b, pa) || near(a, b, pb)) continue
                return true
            }
        }
        return false
    }

    /** Whether the route crosses or touches itself away from its own dots (where a loop's ends meet). */
    private fun selfCrosses(pts: List<Pt>, pa: Pt, pb: Pt, attach: Float): Boolean {
        val n = pts.size
        for (i in 0 until n - 1) {
            val a = pts[i]
            val b = pts[i + 1]
            for (j in i + 2 until n - 1) {
                val c = pts[j]
                val d = pts[j + 1]
                if (!segmentsCrossOrTouch(a, b, c, d)) continue
                val nearA = hypot(a.x - pa.x, a.y - pa.y) <= attach && hypot(b.x - pa.x, b.y - pa.y) <= attach &&
                    hypot(c.x - pa.x, c.y - pa.y) <= attach && hypot(d.x - pa.x, d.y - pa.y) <= attach
                val nearB = hypot(a.x - pb.x, a.y - pb.y) <= attach && hypot(b.x - pb.x, b.y - pb.y) <= attach &&
                    hypot(c.x - pb.x, c.y - pb.y) <= attach && hypot(d.x - pb.x, d.y - pb.y) <= attach
                if (!nearA && !nearB) return true
            }
        }
        return false
    }

    /** How close two segments have to be to count as touching rather than merely near, in px. */
    private const val TOUCH_EPS = 0.05f

    /**
     * Where on [move] the new dot goes: near the middle, at the sample point with the most room
     * around it (the largest distance to every other line and dot). The index of that point in
     * [SproutsMove.points].
     */
    internal fun newDotIndex(state: SproutsState, move: SproutsMove): Int {
        val pts = move.points
        if (pts.size <= 2) return pts.size / 2
        val arc = arcLengths(pts)
        val total = arc.last()
        val gap = gap(state.area)
        var best = 1
        var bestScore = Float.NEGATIVE_INFINITY
        for (i in 1 until pts.size - 1) {
            val frac = if (total <= 0f) 0.5f else arc[i] / total
            if (frac < 0.3f || frac > 0.7f) continue
            var clearance = 2f * gap
            val p = pts[i]
            for (k in state.dots.indices) {
                if (k == move.a || k == move.b) continue
                val d = state.dots[k]
                clearance = minOf(clearance, hypot(p.x - d.x, p.y - d.y))
            }
            for (line in state.lines) {
                clearance = minOf(clearance, polylineDistance(p, line.points))
            }
            val score = clearance - kotlin.math.abs(frac - 0.5f)
            if (score > bestScore) {
                bestScore = score
                best = i
            }
        }
        return best
    }

    /**
     * Play [move]: a new dot goes on the line where there is most room, the line is split into
     * its two halves (a to the new dot, the new dot to b), the ends of the two dots are used and
     * the turn passes. The new dot already has two of its three ends used.
     */
    fun play(state: SproutsState, move: SproutsMove): SproutsState {
        if (state.over) return state
        if (move.a !in state.dots.indices || move.b !in state.dots.indices) return state
        if (move.points.size < 3) return state
        val idx = newDotIndex(state, move).coerceIn(1, move.points.size - 2)
        val p = move.points[idx]
        val newDot = SproutDot(p.x, p.y, NEW_DOT_ENDS)
        val m = state.dots.size
        val before = move.points.subList(0, idx + 1).toList()
        val after = move.points.subList(idx, move.points.size).toList()
        val dots = state.dots.mapIndexed { i, d ->
            when {
                move.a == move.b && i == move.a -> d.copy(ends = d.ends + 2)
                i == move.a || i == move.b -> d.copy(ends = d.ends + 1)
                else -> d
            }
        } + newDot
        val lines = state.lines + SproutLine(move.a, m, before) + SproutLine(m, move.b, after)
        return state.copy(dots = dots, lines = lines, turn = 1 - state.turn, moves = state.moves + 1)
    }

    /** The game is over once the player to move has no line left ([SproutsSearch.anyMove] decides). */
    fun finish(state: SproutsState): SproutsState = if (state.over) state else state.copy(over = true)

    /** The player who drew the last possible line wins. */
    fun outcome(state: SproutsState): Outcome? = if (!state.over) null else Outcome.Winner(1 - state.turn)
}
