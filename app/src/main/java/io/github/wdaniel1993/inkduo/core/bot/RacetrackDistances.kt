package io.github.wdaniel1993.inkduo.core.bot

import io.github.wdaniel1993.inkduo.core.game.Pt
import io.github.wdaniel1993.inkduo.games.racetrack.Car
import io.github.wdaniel1993.inkduo.games.racetrack.Racetrack
import io.github.wdaniel1993.inkduo.games.racetrack.RacetrackMove
import io.github.wdaniel1993.inkduo.games.racetrack.RacetrackState
import io.github.wdaniel1993.inkduo.games.racetrack.Track
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.ceil
import kotlin.math.hypot

/**
 * Everything a Racetrack bot needs about one track, worked out once and cached:
 *
 * - the legal dot-to-dot lines ([edge]) of the road, so a move is a look-up instead of a
 *   geometry check;
 * - [progress]: how far round the loop every dot lies, in cells from the start point (a simple
 *   measure Medium and Easy steer by);
 * - the **moves-left-to-the-finish table** [movesLeft]: for every dot, speed and crossing state a
 *   single car can be in, the number of its own moves it still needs to cross the start line
 *   forward (a crash — no dot left — is one of those moves: the car stays and its speed resets).
 *   Built by a breadth-first walk backwards from every finishing move, so the table is exact for
 *   one car alone; the other car only takes its own dot away, which the bot handles by picking
 *   among the real legal moves. The crossing count is kept as 0, -1 or "two or more back" (a
 *   car that drives backwards over the line loses a crossing each time), enough for any race.
 *
 * The table is a few hundred milliseconds of work, so the app starts it on a background thread
 * ([RacetrackDistances.preload]) when a race begins and never on the pen path.
 */
class RacetrackTable internal constructor(
    val track: Track,
    private val edges: HashSet<Int>,
    private val onRoad: BooleanArray,
    private val along: FloatArray,
    private val dist: HashMap<Int, Int>,
    val loopLength: Float,
) {
    /** How many states the table covers: every road dot, speed and crossing state. */
    val states: Int get() = dist.size

    /** Whether [x], [y] is a dot on the road. */
    fun road(x: Int, y: Int): Boolean =
        x in 0..Racetrack.COLS && y in 0..Racetrack.ROWS && onRoad[y * W + x]

    /** Whether a straight line from dot ([ax], [ay]) to dot ([bx], [by]) stays on the road. */
    fun edge(ax: Int, ay: Int, bx: Int, by: Int): Boolean =
        ((ay * W + ax) shl 10 or (by * W + bx)) in edges

    /** How far round the loop dot ([x], [y]) lies, in cells from the start point. */
    fun along(x: Int, y: Int): Float = along[y * W + x]

    /** A car's progress round the lap in cells: along the loop plus whole laps for crossings. */
    fun progress(car: Car, crossings: Int): Float = along[car.y * W + car.x] + crossings * loopLength

    /**
     * How many of its own moves the car needs to finish from this dot, speed and crossing count;
     * 0 once it has crossed the line forward, [INF] when it can never get there.
     */
    fun movesLeft(car: Car, crossings: Int): Int {
        if (crossings >= Racetrack.LAP) return 0
        if (car.x !in 0..Racetrack.COLS || car.y !in 0..Racetrack.ROWS) return INF
        return dist[stateKey(car.x, car.y, car.dx, car.dy, cIdx(crossings))] ?: INF
    }

    /** The dots [player] may draw to, the same list [Racetrack.moves] offers, without the geometry walk. */
    fun moves(state: RacetrackState, player: Int): List<RacetrackMove> {
        val car = state.car(player)
        val other = state.car(1 - player)
        val out = ArrayList<RacetrackMove>(9)
        for (side in -1..1) {
            for (up in -1..1) {
                val speedX = car.dx + side
                val speedY = car.dy + up
                if (speedX == 0 && speedY == 0) continue
                val x = car.x + speedX
                val y = car.y + speedY
                if (x !in 0..Racetrack.COLS || y !in 0..Racetrack.ROWS) continue
                if (x == other.x && y == other.y) continue
                if (!edge(car.x, car.y, x, y)) continue
                out.add(RacetrackMove(x, y, sameAgain = side == 0 && up == 0))
            }
        }
        return out.sortedWith(compareBy({ it.y }, { it.x }))
    }

    /** [Racetrack.play] on the precomputed road: same rules, no geometry checks. */
    fun play(state: RacetrackState, step: RacetrackMove): RacetrackState? {
        if (Racetrack.outcome(state) != null) return null
        val p = state.turn
        val car = state.car(p)
        val sx = step.x - car.x
        val sy = step.y - car.y
        val side = sx - car.dx
        val up = sy - car.dy
        if (side !in -1..1 || up !in -1..1) return null
        if (sx == 0 && sy == 0) return null
        val other = state.car(1 - p)
        if (step.x == other.x && step.y == other.y) return null
        if (!edge(car.x, car.y, step.x, step.y)) return null
        val next = Car(step.x, step.y, sx, sy)
        val moved = state.with(p, next).copy(turn = 1 - p)
        val crossed = Racetrack.crossing(state.track, car, next)
        var s = if (p == 0) {
            moved.copy(foxCrossings = moved.foxCrossings + crossed)
        } else {
            moved.copy(owlCrossings = moved.owlCrossings + crossed)
        }
        if (state.lastChance) return s.copy(over = true)
        if (s.finished(p)) {
            s = s.copy(lastChance = true)
            return if (moves(s, s.turn).isEmpty()) {
                val o = s.turn
                s.with(o, s.car(o).copy(dx = 0, dy = 0)).copy(over = true)
            } else {
                s
            }
        }
        return settle(s)
    }

    /** [Racetrack.settle] on the precomputed road. */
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

    companion object {
        /** Moves-left value of a state from which the car can never finish. */
        const val INF = Int.MAX_VALUE / 4

        /** Dots across (20 cells) + 1. */
        private const val W = Racetrack.COLS + 1

        /** Dots down (26 cells) + 1. */
        private const val H = Racetrack.ROWS + 1

        /**
         * Crossing levels the table keeps: 0 = never crossed forward, 1 = one crossing down
         * (crossed backwards once), 2 = two or more crossings down (clamped).
         */
        private const val C_FLOOR = 2

        private fun cIdx(crossings: Int): Int = when {
            crossings >= 0 -> 0
            crossings == -1 -> 1
            else -> C_FLOOR
        }

        private fun stateKey(x: Int, y: Int, dx: Int, dy: Int, c: Int): Int =
            x or (y shl 5) or ((dx + Racetrack.COLS) shl 10) or ((dy + Racetrack.ROWS) shl 16) or (c shl 22)

        private fun sx(k: Int): Int = k and 31
        private fun sy(k: Int): Int = (k ushr 5) and 31
        private fun sdx(k: Int): Int = ((k ushr 10) and 63) - Racetrack.COLS
        private fun sdy(k: Int): Int = ((k ushr 16) and 63) - Racetrack.ROWS
        private fun sc(k: Int): Int = (k ushr 22) and 3

        /** The crossing level after crossing the line [cr] (-1, 0, +1) ways, or -1 when that finishes the lap. */
        private fun nextC(c: Int, cr: Int): Int = when {
            cr == 0 -> c
            cr == -1 -> minOf(C_FLOOR, c + 1)
            else -> if (c == 0) -1 else c - 1
        }

        internal fun build(track: Track): RacetrackTable {
            val centre = track.centre
            val segs = nearIndex(centre)

            fun onRoadAt(px: Float, py: Float): Boolean {
                val key = segs.bucket(px, py)
                val list = segs.lists[key]
                val limit = Racetrack.ROAD_HALF + 0.001f
                for (i in list) {
                    if (segDistance(px, py, centre[i], centre[(i + 1) % centre.size]) <= limit) return true
                }
                return false
            }

            val onRoad = BooleanArray(W * H)
            val dots = ArrayList<Int>()
            for (y in 0..Racetrack.ROWS) {
                for (x in 0..Racetrack.COLS) {
                    if (onRoadAt(x.toFloat(), y.toFloat())) {
                        onRoad[y * W + x] = true
                        dots.add(y * W + x)
                    }
                }
            }

            // Every legal dot-to-dot line: both ends on the road, the whole line on the road. The
            // midpoint and the quarter points have to be on the road for any straight line inside
            // the road, which throws out the chords across the infield before the full walk.
            fun lineOnRoad(ax: Int, ay: Int, bx: Int, by: Int): Boolean {
                val dx = bx - ax
                val dy = by - ay
                val len = hypot(dx.toFloat(), dy.toFloat())
                if (onRoadAt(ax + dx * 0.5f, ay + dy * 0.5f).not()) return false
                if (onRoadAt(ax + dx * 0.25f, ay + dy * 0.25f).not()) return false
                if (onRoadAt(ax + dx * 0.75f, ay + dy * 0.75f).not()) return false
                val steps = maxOf(1, ceil(len / Racetrack.LINE_STEP).toInt())
                for (i in 1 until steps) {
                    val t = i.toFloat() / steps
                    if (!onRoadAt(ax + dx * t, ay + dy * t)) return false
                }
                return true
            }

            val edges = HashSet<Int>(dots.size * 16)
            for (ai in dots) {
                val ax = ai % W
                val ay = ai / W
                for (bi in dots) {
                    if (bi == ai) continue
                    val bx = bi % W
                    val by = bi / W
                    if (lineOnRoad(ax, ay, bx, by)) edges.add((ai shl 10) or bi)
                }
            }

            // How far round the loop each dot lies, measured from the track's start point.
            val n = centre.size
            val cum = FloatArray(n + 1)
            for (i in 0 until n) {
                val a = centre[i]
                val b = centre[(i + 1) % n]
                cum[i + 1] = cum[i] + hypot(b.x - a.x, b.y - a.y)
            }
            val total = cum[n]
            fun rawAlong(p: Pt): Float {
                var best = Float.MAX_VALUE
                var at = 0f
                for (i in 0 until n) {
                    val a = centre[i]
                    val b = centre[(i + 1) % n]
                    val dx = b.x - a.x
                    val dy = b.y - a.y
                    val len2 = dx * dx + dy * dy
                    val t = if (len2 <= 0f) 0f else (((p.x - a.x) * dx + (p.y - a.y) * dy) / len2).coerceIn(0f, 1f)
                    val d = hypot(p.x - (a.x + t * dx), p.y - (a.y + t * dy))
                    if (d < best) {
                        best = d
                        at = cum[i] + t * hypot(dx, dy)
                    }
                }
                return at
            }
            val startAlong = rawAlong(track.start)
            val along = FloatArray(W * H)
            for (y in 0..Racetrack.ROWS) {
                for (x in 0..Racetrack.COLS) {
                    val a = rawAlong(Pt(x.toFloat(), y.toFloat())) - startAlong
                    along[y * W + x] = ((a % total) + total) % total
                }
            }

            val dist = buildDistances(track, edges, dots)
            return RacetrackTable(track, edges, onRoad, along, dist, total)
        }

        private fun segDistance(px: Float, py: Float, a: Pt, b: Pt): Float {
            val dx = b.x - a.x
            val dy = b.y - a.y
            val len2 = dx * dx + dy * dy
            val t = if (len2 == 0f) 0f else (((px - a.x) * dx + (py - a.y) * dy) / len2).coerceIn(0f, 1f)
            return hypot(px - (a.x + t * dx), py - (a.y + t * dy))
        }

        /**
         * The centreline segments bucketed in 2-cell boxes, each segment in every box its bounding
         * box grown by the road's half width touches: a point can only be within the road half
         * width of a segment listed in its own box, so road checks stay exact and touch a handful
         * of segments instead of the whole loop.
         */
        private class NearIndex(val lists: Array<ArrayList<Int>>) {
            val gw = ceil((Racetrack.COLS + 1) / BOX).toInt() + 1
            val gh = ceil((Racetrack.ROWS + 1) / BOX).toInt() + 1

            fun bucket(px: Float, py: Float): Int {
                val cx = (px / BOX).toInt().coerceIn(0, gw - 1)
                val cy = (py / BOX).toInt().coerceIn(0, gh - 1)
                return cy * gw + cx
            }
        }

        private const val BOX = 2f

        /** Grown on top of the road's half width so the 0.001 on-road tolerance never misses a segment in a neighbouring box. */
        private const val BOX_MARGIN = 0.02f

        private fun nearIndex(centre: List<Pt>): NearIndex {
            val gw = ceil((Racetrack.COLS + 1) / BOX).toInt() + 1
            val gh = ceil((Racetrack.ROWS + 1) / BOX).toInt() + 1
            val lists = Array(gw * gh) { ArrayList<Int>(8) }
            for (i in centre.indices) {
                val a = centre[i]
                val b = centre[(i + 1) % centre.size]
                val x0 = (minOf(a.x, b.x) - Racetrack.ROAD_HALF - BOX_MARGIN).coerceAtLeast(0f)
                val x1 = (maxOf(a.x, b.x) + Racetrack.ROAD_HALF + BOX_MARGIN).coerceAtMost(Racetrack.COLS.toFloat())
                val y0 = (minOf(a.y, b.y) - Racetrack.ROAD_HALF - BOX_MARGIN).coerceAtLeast(0f)
                val y1 = (maxOf(a.y, b.y) + Racetrack.ROAD_HALF + BOX_MARGIN).coerceAtMost(Racetrack.ROWS.toFloat())
                val cx0 = (x0 / BOX).toInt().coerceIn(0, gw - 1)
                val cx1 = (x1 / BOX).toInt().coerceIn(0, gw - 1)
                val cy0 = (y0 / BOX).toInt().coerceIn(0, gh - 1)
                val cy1 = (y1 / BOX).toInt().coerceIn(0, gh - 1)
                for (cy in cy0..cy1) for (cx in cx0..cx1) lists[cy * gw + cx].add(i)
            }
            return NearIndex(lists)
        }

        /**
         * The moves-left table: breadth-first backwards from every state that can finish in one
         * move. A state's predecessors are the states with a move into it (one of nine speed
         * changes, the dot one move back) and, at a standstill, the states that crash into it
         * (no legal move left: a lost turn that only resets the speed).
         */
        private fun buildDistances(track: Track, edges: HashSet<Int>, dots: List<Int>): HashMap<Int, Int> {
            val states = HashSet<Int>(edges.size * 3 + dots.size * 3)
            for (d in dots) {
                val x = d % W
                val y = d / W
                for (c in 0..C_FLOOR) states.add(stateKey(x, y, 0, 0, c))
            }
            for (e in edges) {
                val ai = e ushr 10
                val bi = e and 1023
                val ax = ai % W
                val ay = ai / W
                val bx = bi % W
                val by = bi / W
                for (c in 0..C_FLOOR) states.add(stateKey(bx, by, bx - ax, by - ay, c))
            }

            fun hasMoves(x: Int, y: Int, dx: Int, dy: Int): Boolean {
                for (side in -1..1) {
                    for (up in -1..1) {
                        val vx = dx + side
                        val vy = dy + up
                        if (vx == 0 && vy == 0) continue
                        val nx = x + vx
                        val ny = y + vy
                        if (nx !in 0..Racetrack.COLS || ny !in 0..Racetrack.ROWS) continue
                        if (((y * W + x) shl 10 or (ny * W + nx)) in edges) return true
                    }
                }
                return false
            }

            fun finishesNow(x: Int, y: Int, dx: Int, dy: Int): Boolean {
                val from = Car(x, y, dx, dy)
                for (side in -1..1) {
                    for (up in -1..1) {
                        val vx = dx + side
                        val vy = dy + up
                        if (vx == 0 && vy == 0) continue
                        val nx = x + vx
                        val ny = y + vy
                        if (nx !in 0..Racetrack.COLS || ny !in 0..Racetrack.ROWS) continue
                        if (((y * W + x) shl 10 or (ny * W + nx)) !in edges) continue
                        if (Racetrack.crossing(track, from, Car(nx, ny, vx, vy)) == 1) return true
                    }
                }
                return false
            }

            val dist = HashMap<Int, Int>(states.size * 2)
            val queue = ArrayDeque<Int>()
            for (s in states) {
                if (sc(s) != 0) continue
                if (finishesNow(sx(s), sy(s), sdx(s), sdy(s))) {
                    dist[s] = 1
                    queue.add(s)
                }
            }

            // Stuck states (speed not zero, no legal move left) crash to a standstill at the same dot.
            val stuck = HashMap<Int, MutableList<Int>>()
            for (s in states) {
                val dx = sdx(s)
                val dy = sdy(s)
                if (dx == 0 && dy == 0) continue
                val x = sx(s)
                val y = sy(s)
                if (!hasMoves(x, y, dx, dy)) {
                    stuck.getOrPut(stateKey(x, y, 0, 0, sc(s))) { ArrayList() }.add(s)
                }
            }

            while (queue.isNotEmpty()) {
                val t = queue.removeFirst()
                val d = dist[t] ?: continue
                val x = sx(t)
                val y = sy(t)
                val dx = sdx(t)
                val dy = sdy(t)
                val c = sc(t)
                if (dx == 0 && dy == 0) {
                    // The states that crash into this standstill: one lost turn, then this state.
                    stuck[t]?.forEach { s ->
                        if (dist[s] == null) {
                            dist[s] = d + 1
                            queue.add(s)
                        }
                    }
                    continue
                }
                val px = x - dx
                val py = y - dy
                if (px !in 0..Racetrack.COLS || py !in 0..Racetrack.ROWS) continue
                if (((py * W + px) shl 10 or (y * W + x)) !in edges) continue
                val cur = Car(x, y, dx, dy)
                for (side in -1..1) {
                    for (up in -1..1) {
                        val psx = dx - side
                        val psy = dy - up
                        if (psx !in -Racetrack.COLS..Racetrack.COLS || psy !in -Racetrack.ROWS..Racetrack.ROWS) continue
                        val prev = Car(px, py, psx, psy)
                        val cr = Racetrack.crossing(track, prev, cur)
                        // Which crossing levels the predecessor had, given this crossing.
                        val prevCs = when {
                            cr == 0 -> intArrayOf(c)
                            cr == 1 -> if (c + 1 <= C_FLOOR) intArrayOf(c + 1) else IntArray(0)
                            else -> if (c == 0) IntArray(0) else if (c == C_FLOOR) intArrayOf(c - 1, c) else intArrayOf(c - 1)
                        }
                        for (pc in prevCs) {
                            val k = stateKey(px, py, psx, psy, pc)
                            if (k in states && dist[k] == null) {
                                dist[k] = d + 1
                                queue.add(k)
                            }
                        }
                    }
                }
            }
            return dist
        }
    }
}

/** The moves-left tables, one per track, built at most once and offered on a background thread. */
object RacetrackDistances {

    private val cache = ConcurrentHashMap<Track, RacetrackTable>()
    private val loading = ConcurrentHashMap<Track, Thread>()

    /** The table for [track] when it is already built, else null. */
    fun cached(track: Track): RacetrackTable? = cache[track]

    /** The table for [track], built now if it is not in the cache yet (blocks the caller). */
    fun of(track: Track): RacetrackTable = cache[track] ?: RacetrackTable.build(track).also { cache.putIfAbsent(track, it) }

    /**
     * Starts building the table for [track] on a background thread so Hard's first search finds
     * it ready; does nothing when it is cached or already being built. [onDone] runs on that
     * background thread once the table is in the cache.
     */
    fun preload(track: Track, onDone: (() -> Unit)? = null) {
        if (cache.containsKey(track)) {
            onDone?.invoke()
            return
        }
        loading.computeIfAbsent(track) { t ->
            Thread({
                try {
                    of(t)
                    onDone?.invoke()
                } finally {
                    loading.remove(t)
                }
            }, "inkduo-racetrack-table").apply {
                isDaemon = true
                start()
            }
        }
    }
}
