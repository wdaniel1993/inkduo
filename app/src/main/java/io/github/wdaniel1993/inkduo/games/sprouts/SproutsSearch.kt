package io.github.wdaniel1993.inkduo.games.sprouts

import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.Pt
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * The free-space search behind "is a line still possible?" and the bot's real lines. The board is
 * cut into a fine raster; a cell a line may not use is blocked when its centre comes within the
 * gap rule's distance ([Sprouts.gap], grown by half a cell diagonal so a path of cell centres
 * stays clear at every point between two centres), and the free cells are flooded into
 * components. Two dots can still be joined when free cells next to them lie in the same
 * component — leaving a dot into a cell is checked with the same gap rule as a stroke.
 */
object SproutsSearch {

    /** Cells along the board's longer side: fine enough that the gap is several cells wide. */
    const val SIDE = 240f

    /** A pair of dots that can still be joined, through free-space component [comp]; a == b is a loop. */
    data class Link(val a: Int, val b: Int, val comp: Int)

    /** Why the last [line] call came back empty (diagnostics for tests). */
    @Volatile
    internal var lastRefusal: String? = null

    /** The raster of one position: the gap rule's blocked cells, their free components and the dots' exits. */
    class FreeGrid(val state: SproutsState, side: Float = SIDE) {
        val area: Area get() = state.area
        val gap = Sprouts.gap(state.area)
        val cell = max(state.area.width, state.area.height) / side
        val halfDiag = cell * 0.7072f

        /** A cell centre at least this far from every line and dot is free. */
        val clear = gap + halfDiag
        val cols = max(1, ceil(state.area.width / cell).toInt())
        val rows = max(1, ceil(state.area.height / cell).toInt())

        private val lineBlocked = BooleanArray(cols * rows)
        private val dotBlocked = BooleanArray(cols * rows)

        /** Component id of each cell; -1 for a blocked cell. */
        val comp = IntArray(cols * rows) { -1 }

        /** Free cells just outside each dot that a line may leave the dot into. */
        val exits: List<List<Int>> by lazy { state.dots.indices.map { exitCells(it) } }

        fun cx(c: Int): Float = state.area.left + (c + 0.5f) * cell
        fun cy(r: Int): Float = state.area.top + (r + 0.5f) * cell

        private fun colAt(x: Float): Int = kotlin.math.floor(((x - state.area.left) / cell).toDouble()).toInt()
        private fun rowAt(y: Float): Int = kotlin.math.floor(((y - state.area.top) / cell).toDouble()).toInt()

        /** Marks every cell whose centre is within [margin] of the segment [a]..[b]. */
        private fun eachCell(minX: Float, maxX: Float, minY: Float, maxY: Float, margin: Float, mark: (Float, Float, Int, Int) -> Unit) {
            val c0 = max(0, colAt(minX - margin))
            val c1 = min(cols - 1, colAt(maxX + margin))
            val r0 = max(0, rowAt(minY - margin))
            val r1 = min(rows - 1, rowAt(maxY + margin))
            for (r in r0..r1) for (c in c0..c1) mark(cx(c), cy(r), c, r)
        }

        private fun markSegment(a: Pt, b: Pt) {
            eachCell(min(a.x, b.x), max(a.x, b.x), min(a.y, b.y), max(a.y, b.y), clear + cell) { x, y, c, r ->
                if (Sprouts.segmentDistance(Pt(x, y), a, b) <= clear) lineBlocked[r * cols + c] = true
            }
        }

        private fun markDot(x: Float, y: Float) {
            eachCell(x, x, y, y, clear + cell) { px, py, c, r ->
                if (hypot(px - x, py - y) <= clear) dotBlocked[r * cols + c] = true
            }
        }

        private fun isFree(idx: Int): Boolean = !lineBlocked[idx] && !dotBlocked[idx]

        init {
            for (line in state.lines) {
                val pts = line.points
                for (i in 0 until pts.size - 1) markSegment(pts[i], pts[i + 1])
            }
            for (d in state.dots) markDot(d.x, d.y)
            flood()
        }

        private fun flood() {
            val n = cols * rows
            val queue = IntArray(n)
            var next = 0
            for (start in 0 until n) {
                if (comp[start] != -1 || !isFree(start)) continue
                val id = next++
                var head = 0
                var tail = 0
                comp[start] = id
                queue[tail++] = start
                while (head < tail) {
                    val cur = queue[head++]
                    val c = cur % cols
                    val r = cur / cols
                    for (dr in -1..1) {
                        for (dc in -1..1) {
                            if (dr == 0 && dc == 0) continue
                            val nc = c + dc
                            val nr = r + dr
                            if (nc < 0 || nc >= cols || nr < 0 || nr >= rows) continue
                            val idx = nr * cols + nc
                            if (comp[idx] != -1 || !isFree(idx)) continue
                            comp[idx] = id
                            queue[tail++] = idx
                        }
                    }
                }
            }
        }

        /** Free cells around dot [d] that a straight line from the dot reaches without breaking the gap rule. */
        private fun exitCells(d: Int): List<Int> {
            val dot = state.dots[d]
            val reach = Sprouts.attach(state.area) + 2.2f * cell
            val origin = Pt(dot.x, dot.y)
            val out = ArrayList<Int>()
            eachCell(dot.x, dot.x, dot.y, dot.y, reach) { x, y, c, r ->
                val idx = r * cols + c
                if (comp[idx] < 0) return@eachCell
                val p = Pt(x, y)
                val dist = hypot(p.x - origin.x, p.y - origin.y)
                if (dist > reach) return@eachCell
                if (stubClear(state, d, origin, p)) out.add(idx)
            }
            return out
        }

        /**
         * Every line segment of the position in a coarse bucket grid (a bucket holds each segment
         * that reaches within [Sprouts.gap] of it), so a clearance question only tests the segments
         * that can be near the point. Built only when a position needs stubs to be checked.
         */
        private val segments: Segments by lazy { Segments() }

        private inner class Segments {
            private val size = cell * 4f
            private val cols = max(1, ceil(state.area.width / size).toInt())
            private val rows = max(1, ceil(state.area.height / size).toInt())
            private val count = state.lines.sumOf { line -> maxOf(0, line.points.size - 1) }
            private val x1 = FloatArray(count)
            private val y1 = FloatArray(count)
            private val x2 = FloatArray(count)
            private val y2 = FloatArray(count)
            private val start = IntArray(cols * rows + 1)
            private val ids: IntArray

            init {
                var k = 0
                for (line in state.lines) {
                    val pts = line.points
                    for (i in 0 until pts.size - 1) {
                        x1[k] = pts[i].x
                        y1[k] = pts[i].y
                        x2[k] = pts[i + 1].x
                        y2[k] = pts[i + 1].y
                        k++
                    }
                }
                val per = IntArray(cols * rows)
                for (i in 0 until count) eachBucket(i) { b -> per[b]++ }
                for (b in 0 until cols * rows) start[b + 1] = start[b] + per[b]
                ids = IntArray(start[cols * rows])
                val fill = start.copyOf()
                for (i in 0 until count) eachBucket(i) { b -> ids[fill[b]++] = i }
            }

            /** Every bucket that overlaps the segment's box grown by the gap (a point nearer than the gap lies in one). */
            private inline fun eachBucket(i: Int, mark: (Int) -> Unit) {
                val r = gap + 1e-3f
                val c0 = max(0, floor(((min(x1[i], x2[i]) - r - state.area.left) / size).toDouble()).toInt())
                val c1 = min(cols - 1, floor(((max(x1[i], x2[i]) + r - state.area.left) / size).toDouble()).toInt())
                val r0 = max(0, floor(((min(y1[i], y2[i]) - r - state.area.top) / size).toDouble()).toInt())
                val r1 = min(rows - 1, floor(((max(y1[i], y2[i]) + r - state.area.top) / size).toDouble()).toInt())
                for (row in r0..r1) for (col in c0..c1) mark(row * cols + col)
            }

            /** Whether a segment comes closer to [p] than [limit]. */
            fun near(p: Pt, limit: Float): Boolean {
                val c = floor(((p.x - state.area.left) / size).toDouble()).toInt()
                val r = floor(((p.y - state.area.top) / size).toDouble()).toInt()
                if (c < 0 || c >= cols || r < 0 || r >= rows) return false
                val b = r * cols + c
                for (j in start[b] until start[b + 1]) {
                    val i = ids[j]
                    if (Sprouts.segmentDistance(p, x1[i], y1[i], x2[i], y2[i]) < limit - 1e-3f) return true
                }
                return false
            }
        }

        /** Whether a straight stub from dot [d] out to [to] keeps the gap rule (attach zone and all). */
        private fun stubClear(state: SproutsState, d: Int, from: Pt, to: Pt): Boolean {
            val len = hypot(to.x - from.x, to.y - from.y)
            val gap = Sprouts.gap(state.area)
            if (len <= gap) return false
            // Only the other dots whose gap zone the stub's box touches can be in the way.
            val dots = state.dots.indices.filter { k ->
                k != d &&
                    state.dots[k].x >= min(from.x, to.x) - gap && state.dots[k].x <= max(from.x, to.x) + gap &&
                    state.dots[k].y >= min(from.y, to.y) - gap && state.dots[k].y <= max(from.y, to.y) + gap
            }
            val steps = max(2, ceil(len / (cell * 0.5f)).toInt())
            for (i in 1..steps) {
                val t = i.toFloat() / steps
                val p = Pt(from.x + (to.x - from.x) * t, from.y + (to.y - from.y) * t)
                val limit = Sprouts.gapAt(state.area, hypot(p.x - from.x, p.y - from.y))
                for (k in dots) {
                    if (hypot(p.x - state.dots[k].x, p.y - state.dots[k].y) < gap - 1e-3f) return false
                }
                if (segments.near(p, limit)) return false
            }
            return true
        }

        fun cellOf(p: Pt): Int {
            val c = ((p.x - state.area.left) / cell).toInt().coerceIn(0, cols - 1)
            val r = ((p.y - state.area.top) / cell).toInt().coerceIn(0, rows - 1)
            return r * cols + c
        }

        fun pointOf(idx: Int): Pt = Pt(cx(idx % cols), cy(idx / cols))

        /**
         * Open-space clearance of every cell: its distance in board px to the nearest blocked cell
         * (where the gap rule forbids the pen), by a two-pass chamfer distance. A line whose cells
         * all keep at least a gap of clearance runs about two gaps from every line and dot.
         */
        val clearance: FloatArray by lazy {
            val n = cols * rows
            val d = FloatArray(n)
            val big = Float.MAX_VALUE / 4f
            for (i in 0 until n) d[i] = if (isFree(i)) big else 0f
            val diag = 1.4142f
            for (r in 0 until rows) {
                for (c in 0 until cols) {
                    val i = r * cols + c
                    if (d[i] == 0f) continue
                    var v = d[i]
                    if (c > 0) v = min(v, d[i - 1] + 1f)
                    if (r > 0) {
                        v = min(v, d[i - cols] + 1f)
                        if (c > 0) v = min(v, d[i - cols - 1] + diag)
                        if (c < cols - 1) v = min(v, d[i - cols + 1] + diag)
                    }
                    d[i] = v
                }
            }
            for (r in rows - 1 downTo 0) {
                for (c in cols - 1 downTo 0) {
                    val i = r * cols + c
                    if (d[i] == 0f) continue
                    var v = d[i]
                    if (c < cols - 1) v = min(v, d[i + 1] + 1f)
                    if (r < rows - 1) {
                        v = min(v, d[i + cols] + 1f)
                        if (c < cols - 1) v = min(v, d[i + cols + 1] + diag)
                        if (c > 0) v = min(v, d[i + cols - 1] + diag)
                    }
                    d[i] = v
                }
            }
            for (i in 0 until n) d[i] *= cell
            d
        }

        /** Whether the cell centre is in open space: about two gaps from every line and dot. */
        fun isOpen(idx: Int): Boolean = clearance[idx] >= gap
    }

    /**
     * The route a player draws through open space: the shortest cell path that keeps to open
     * cells ([FreeGrid.isOpen]) except within [radius] of its own two endpoint dots, where every
     * line must pass close to its dots. Null when there is no such route (a tight board): the
     * caller falls back to [path].
     */
    internal fun openPath(
        grid: FreeGrid,
        sources: List<Int>,
        targets: Set<Int>,
        comp: Int,
        dots: List<Pt>,
        radius: Float,
        blocked: Set<Int> = emptySet(),
    ): List<Int>? {
        val n = grid.cols * grid.rows
        val prev = IntArray(n) { -1 }
        val queue = IntArray(n)
        var head = 0
        var tail = 0
        for (s in sources) {
            if (grid.comp[s] != comp || prev[s] != -1) continue
            prev[s] = s
            queue[tail++] = s
        }
        var found = -1
        while (head < tail) {
            val cur = queue[head++]
            if (targets.contains(cur)) {
                found = cur
                break
            }
            val c = cur % grid.cols
            val r = cur / grid.cols
            for (dr in -1..1) {
                for (dc in -1..1) {
                    if (dr == 0 && dc == 0) continue
                    val nc = c + dc
                    val nr = r + dr
                    if (nc < 0 || nc >= grid.cols || nr < 0 || nr >= grid.rows) continue
                    val idx = nr * grid.cols + nc
                    if (prev[idx] != -1 || grid.comp[idx] != comp) continue
                    if (idx in blocked) continue
                    if (!grid.isOpen(idx) && !nearAny(grid, idx, dots, radius)) continue
                    prev[idx] = cur
                    queue[tail++] = idx
                }
            }
        }
        if (found < 0) return null
        val out = ArrayList<Int>()
        var cur = found
        while (true) {
            out.add(cur)
            val p = prev[cur]
            if (p == cur) break
            cur = p
        }
        out.reverse()
        return out
    }

    /** Whether the centre of cell [idx] lies within [radius] of one of [dots]. */
    private fun nearAny(grid: FreeGrid, idx: Int, dots: List<Pt>, radius: Float): Boolean {
        val x = grid.cx(idx % grid.cols)
        val y = grid.cy(idx / grid.cols)
        for (d in dots) if (hypot(x - d.x, y - d.y) <= radius) return true
        return false
    }

    /**
     * Every pair of dots that can still be joined (each with the free component it joins through),
     * top to bottom, left to right. Empty means no line is left: the game is over.
     */
    fun links(state: SproutsState, grid: FreeGrid = FreeGrid(state)): List<Link> {
        val comps = grid.exits.map { cells -> cells.map { grid.comp[it] }.distinct() }
        val out = ArrayList<Link>()
        for (a in state.dots.indices) {
            if (state.dots[a].free < 1 || comps[a].isEmpty()) continue
            for (b in a until state.dots.size) {
                if (state.dots[b].free < 1) continue
                if (a == b) {
                    if (state.dots[a].free < 2) continue
                    // A loop needs two free cells next to the dot in one component: out and back in.
                    val cells = grid.exits[a]
                    for (c in comps[a]) if (cells.count { grid.comp[it] == c } >= 2) out.add(Link(a, b, c))
                } else {
                    for (c in comps[a]) if (c in comps[b]) out.add(Link(a, b, c))
                }
            }
        }
        return out.sortedWith(compareBy({ it.a }, { it.b }))
    }

    /**
     * The grids a search looks at, in order. A coarser grid blocks a little more than the gap rule
     * does (half a cell diagonal on top), so a narrow channel the fine grid closes can still be
     * free at the doubled grid: every search falls back to it before it gives up.
     */
    private fun grids(state: SproutsState, only: FreeGrid? = null): Sequence<FreeGrid> =
        if (only != null) sequenceOf(only) else sequenceOf(SIDE, SIDE * 2).map { FreeGrid(state, it) }

    /**
     * Whether the player to move has any line left: a link for which a real line can be drawn
     * (every line the search draws is checked with the gap rule the stroke check uses).
     */
    fun anyMove(state: SproutsState): Boolean {
        for (grid in grids(state)) {
            for (link in links(state, grid)) if (line(state, link, grid) != null) return true
        }
        return false
    }

    /**
     * The dot pair of one line that is still possible, for the menu's "Show a move": two different
     * dots whenever such a line exists, a loop (the same dot twice) only when nothing else is left.
     * Null when no line is left at all.
     */
    fun hintMove(state: SproutsState): SproutsMove? {
        for (grid in grids(state)) {
            val all = links(state, grid)
            for (link in all.filter { it.a != it.b } + all.filter { it.a == it.b }) {
                line(state, link, grid)?.let { return it }
            }
        }
        return null
    }

    /**
     * A real line for [link] — a path through its free component, snapped and smoothed — or null.
     * With [wide] the route prefers open space (about two gaps clear of lines where there is room)
     * and is drawn as a soft curve; without it the shortest path and the light smoothing are used,
     * which is what the searches count on being cheap.
     */
    fun line(state: SproutsState, link: Link, grid: FreeGrid = FreeGrid(state), rnd: Random? = null, wide: Boolean = false): SproutsMove? {
        val fromCells = grid.exits[link.a].filter { grid.comp[it] == link.comp }
        val toCells = grid.exits[link.b].filter { grid.comp[it] == link.comp }
        if (fromCells.isEmpty() || toCells.isEmpty()) {
            lastRefusal = "no exit cell"
            return null
        }
        val radius = Sprouts.attach(state.area) + 2f * Sprouts.gap(state.area)
        if (link.a == link.b) {
            // A loop only keeps the gap rule when its two arms leave the dot on opposite sides:
            // the widest pairs are tried first (see [loopPaths]).
            for (cells in loopPaths(grid, link, rnd, wide)) lineFor(state, link, grid, cells, soft = wide)?.let { return it }
            if (lastRefusal == null) lastRefusal = "no loop path"
            return null
        }
        val dots = listOf(state.dot(link.a), state.dot(link.b))
        // The route through open space first; a board with no room for it falls back to the
        // shortest path, hugging what is in the way.
        val cells = (if (wide) openPath(grid, fromCells, toCells.toSet(), link.comp, dots, radius) else null)
            ?: path(grid, fromCells, toCells.toSet(), link.comp)
            ?: run { lastRefusal = "no path"; return null }
        lineFor(state, link, grid, cells, soft = wide)?.let { return it }
        // The first route can graze a dot or a line the gap rule keeps clear. One alternate
        // path — the cells of the first one blocked — catches the corridor the first one missed.
        val alternate = (if (wide) openPath(grid, fromCells, toCells.toSet(), link.comp, dots, radius, cells.toSet()) else null)
            ?: path(grid, fromCells, toCells.toSet(), link.comp, blocked = cells.toSet())
        return if (alternate != null) lineFor(state, link, grid, alternate, soft = wide) else null
    }

    /** The route [cells] as a real line: resampled, tidied, snapped and checked with the gap rule. */
    private fun lineFor(state: SproutsState, link: Link, grid: FreeGrid, cells: List<Int>, soft: Boolean = false): SproutsMove? {
        val raw = ArrayList<Pt>(cells.size + 2)
        raw.add(state.dot(link.a))
        for (cell in cells) raw.add(grid.pointOf(cell))
        raw.add(state.dot(link.b))
        lastRefusal = null
        for (pts in tidyRoutes(state, link.a, link.b, raw, soft)) {
            val r = Sprouts.gapRefusal(state, link.a, link.b, pts)
            if (r == null) return SproutsMove(link.a, link.b, pts)
            lastRefusal = r
        }
        return null
    }

    /** How many loop routes around a dot are tried before a loop is given up. */
    private const val LOOP_TRIES = 8

    /**
     * Candidate routes for a loop at [link.a], out of the dot and back in: a lazy sequence, so a
     * route is only searched for when the one before it was refused. Two exit cells next to each
     * other make a tight arc at the dot that always crosses itself, so each exit cell is paired
     * with the one opposite it across the dot (the widest loop first); [rnd] only changes the order
     * the best pairs are tried in, so random games vary.
     */
    private fun loopPaths(grid: FreeGrid, link: Link, rnd: Random?, wide: Boolean = false): Sequence<List<Int>> {
        val cells = grid.exits[link.a].filter { grid.comp[it] == link.comp }
        if (cells.size < 2) {
            lastRefusal = "loop needs two exit cells"
            return emptySequence()
        }
        val dot = grid.state.dot(link.a)
        val radius = Sprouts.attach(grid.area) + 2f * Sprouts.gap(grid.area)
        val byAngle = cells.map { idx ->
            idx to atan2(
                (grid.cy(idx / grid.cols) - dot.y).toDouble(),
                (grid.cx(idx % grid.cols) - dot.x).toDouble(),
            )
        }.sortedBy { it.second }
        val n = byAngle.size
        // Each exit cell and the exit cell nearest to the opposite direction from the dot.
        val pairs = ArrayList<Triple<Int, Int, Double>>()
        for (i in 0 until n) {
            var target = byAngle[i].second + PI
            if (target > PI) target -= 2 * PI
            var lo = 0
            var hi = n
            while (lo < hi) {
                val mid = (lo + hi) / 2
                if (byAngle[mid].second < target) lo = mid + 1 else hi = mid
            }
            for (j in listOf(lo - 1, lo)) {
                if (j < 0 || j >= n || j == i) continue
                val diff = abs(byAngle[j].second - byAngle[i].second)
                // How far the pair is from pointing in opposite directions: 0 is straight across.
                val off = abs(minOf(diff, 2 * PI - diff) - PI)
                pairs.add(Triple(minOf(byAngle[i].first, byAngle[j].first), maxOf(byAngle[i].first, byAngle[j].first), off))
            }
        }
        val best = pairs.distinctBy { it.first to it.second }.sortedBy { it.third }.take(LOOP_TRIES)
        val tried = if (rnd == null) best else best.shuffled(rnd)
        return tried.asSequence().mapNotNull { p ->
            val route = if (wide) {
                openPath(grid, listOf(p.first), setOf(p.second), link.comp, listOf(dot), radius)
            } else {
                null
            }
            route ?: path(grid, listOf(p.first), setOf(p.second), link.comp)
        }
    }

    /**
     * A real line for [link] the long way round, as a hand draws it: the shortest route is
     * blocked and the search takes the detour, blocking again while a longer one is still found
     * (at most [tries] routes), and the longest accepted route at the end is the line. For a loop
     * the widest pair of exit cells across the dot is tried first, then round the first loop's own
     * cells. This is what the space test in the docs plays: wide detours and big loops, not the
     * shortest path. Null when no detour is accepted.
     */
    fun wideLine(state: SproutsState, link: Link, grid: FreeGrid, rnd: Random? = null, tries: Int = 3): SproutsMove? {
        var best: SproutsMove? = null
        var bestLen = -1f
        fun consider(cells: List<Int>) {
            val m = lineFor(state, link, grid, cells) ?: return
            val len = length(m.points)
            if (len > bestLen) {
                bestLen = len
                best = m
            }
        }
        if (link.a == link.b) {
            for (cells in loopPaths(grid, link, rnd)) {
                var blocked = HashSet<Int>()
                var route: List<Int>? = cells
                var k = 0
                while (route != null && k < tries) {
                    consider(route)
                    blocked.addAll(route)
                    route = path(grid, listOf(cells.first()), setOf(cells.last()), link.comp, blocked)
                    k++
                }
                if (best != null) return best
            }
            return null
        }
        val fromCells = grid.exits[link.a].filter { grid.comp[it] == link.comp }
        val toCells = grid.exits[link.b].filter { grid.comp[it] == link.comp }
        if (fromCells.isEmpty() || toCells.isEmpty()) return null
        var blocked = HashSet<Int>()
        var route = path(grid, fromCells, toCells.toSet(), link.comp)
        var k = 0
        while (route != null && k < tries) {
            consider(route)
            blocked.addAll(route)
            route = path(grid, fromCells, toCells.toSet(), link.comp, blocked)
            k++
        }
        return best
    }

    /** Length of a route through [pts] in board pixels. */
    private fun length(pts: List<Pt>): Float {
        var len = 0f
        for (i in 1 until pts.size) len += abs(pts[i].x - pts[i - 1].x) + abs(pts[i].y - pts[i - 1].y)
        return len
    }

    /** A random legal line, or null when none is left; both grids unless one is given. */
    fun randomMove(state: SproutsState, rnd: Random, grid: FreeGrid? = null, deadlineNanos: Long = Long.MAX_VALUE): SproutsMove? {
        var first = true
        for (g in grids(state, grid)) {
            val all = links(state, g).shuffled(rnd)
            for (link in all) {
                // The first try is never skipped, so an expired deadline still gives a move if
                // one is at hand; the rest of the sweep stops as soon as the turn's time is out.
                if (!first && (System.nanoTime() >= deadlineNanos || Thread.currentThread().isInterrupted)) return null
                first = false
                val m = line(state, link, g, rnd) ?: line(state, link, g, null)
                if (m != null) return m
            }
        }
        return null
    }

    /** The first legal line for each link, up to [limit]; both grids unless one is given. */
    fun candidateMoves(state: SproutsState, limit: Int, grid: FreeGrid? = null): List<SproutsMove> {
        val out = ArrayList<SproutsMove>()
        for (g in grids(state, grid)) {
            for (link in links(state, g)) {
                if (out.size >= limit) return out
                line(state, link, g)?.let { out.add(it) }
            }
        }
        return out
    }

    /** The shortest cell path from any of [sources] to any of [targets] inside component [comp]. */
    internal fun path(grid: FreeGrid, sources: List<Int>, targets: Set<Int>, comp: Int, blocked: Set<Int> = emptySet()): List<Int>? {
        val n = grid.cols * grid.rows
        val prev = IntArray(n) { -1 }
        val queue = IntArray(n)
        var head = 0
        var tail = 0
        for (s in sources) {
            if (grid.comp[s] != comp || prev[s] != -1) continue
            prev[s] = s
            queue[tail++] = s
        }
        var found = -1
        while (head < tail) {
            val cur = queue[head++]
            if (targets.contains(cur)) {
                found = cur
                break
            }
            val c = cur % grid.cols
            val r = cur / grid.cols
            for (dr in -1..1) {
                for (dc in -1..1) {
                    if (dr == 0 && dc == 0) continue
                    val nc = c + dc
                    val nr = r + dr
                    if (nc < 0 || nc >= grid.cols || nr < 0 || nr >= grid.rows) continue
                    val idx = nr * grid.cols + nc
                    if (prev[idx] != -1 || grid.comp[idx] != comp) continue
                    if (idx in blocked) continue
                    prev[idx] = cur
                    queue[tail++] = idx
                }
            }
        }
        if (found < 0) return null
        val out = ArrayList<Int>()
        var cur = found
        while (true) {
            out.add(cur)
            val p = prev[cur]
            if (p == cur) break
            cur = p
        }
        out.reverse()
        return out
    }

    /**
     * A cell path as candidate lines: resampled, the straight segments that keep the gap kept
     * (others dropped), the ends on the dots; the smoothed one first, the plain one as fallback.
     * The route the path took is never left.
     */
    internal fun tidyRoutes(state: SproutsState, a: Int, b: Int, raw: List<Pt>, soft: Boolean = false): List<List<Pt>> {
        val gap = Sprouts.gap(state.area)
        val even = Sprouts.resample(raw, gap / 5f)
        val keep = (if (a == b) simplifyLoop(state, a, even) else simplify(state, a, b, even))
            .let { Sprouts.resample(it, gap / 5f) }
        val plain = withEnds(state, a, b, keep)
        val smoothed = withEnds(state, a, b, Sprouts.smooth(keep))
        val direct = withEnds(state, a, b, even)
        val out = ArrayList<List<Pt>>(4)
        if (soft) {
            val rounded = withEnds(state, a, b, Sprouts.soft(keep, radius = 3, passes = 3))
            if (out.none { it == rounded }) out.add(rounded)
        }
        for (c in listOf(smoothed, plain, direct)) if (out.none { it == c }) out.add(c)
        return out
    }

    /** Greedy line of sight: keep a point only when the straight chord to a later point breaks the gap. */
    private fun simplify(state: SproutsState, a: Int, b: Int, even: List<Pt>): List<Pt> {
        val out = ArrayList<Pt>()
        out.add(even.first())
        var i = 0
        while (i < even.size - 1) {
            var j = even.size - 1
            while (j > i + 1 && !segmentClear(state, a, b, even[i], even[j])) j--
            out.add(even[j])
            i = j
        }
        return out
    }

    /** A loop is simplified in two halves, from the dot to its farthest point and back. */
    private fun simplifyLoop(state: SproutsState, a: Int, even: List<Pt>): List<Pt> {
        val dot = state.dot(a)
        var m = 0
        var best = -1f
        for (i in even.indices) {
            val d = hypot(even[i].x - dot.x, even[i].y - dot.y)
            if (d > best) {
                best = d
                m = i
            }
        }
        if (m <= 0 || m >= even.size - 1) return simplify(state, a, a, even)
        val first = simplify(state, a, a, even.subList(0, m + 1))
        val second = simplify(state, a, a, even.subList(m, even.size))
        return first + second.drop(1)
    }

    /** The ends on the two dots, the middle as given; never fewer than three points. */
    private fun withEnds(state: SproutsState, a: Int, b: Int, pts: List<Pt>): List<Pt> {
        val out = ArrayList<Pt>(pts.size + 2)
        out.add(state.dot(a))
        for (k in 1 until pts.size - 1) out.add(pts[k])
        out.add(state.dot(b))
        if (out.size < 3) return listOf(state.dot(a), midOf(state.dot(a), state.dot(b)), state.dot(b))
        return out
    }

    private fun midOf(a: Pt, b: Pt): Pt = Pt((a.x + b.x) / 2f, (a.y + b.y) / 2f)

    /** Whether the straight segment [from]..[to] keeps the gap rule (the dots' own attachment aside). */
    internal fun segmentClear(state: SproutsState, a: Int, b: Int, from: Pt, to: Pt): Boolean {
        val gap = Sprouts.gap(state.area)
        val len = hypot(to.x - from.x, to.y - from.y)
        val steps = max(1, ceil(len / (gap / 4f)).toInt())
        for (i in 1 until steps) {
            val t = i.toFloat() / steps
            val p = Pt(from.x + (to.x - from.x) * t, from.y + (to.y - from.y) * t)
            if (!pointClear(state, a, b, p)) return false
        }
        return true
    }

    private fun pointClear(state: SproutsState, a: Int, b: Int, p: Pt): Boolean {
        val gap = Sprouts.gap(state.area)
        for (k in state.dots.indices) {
            if (k == a || k == b) continue
            val d = state.dots[k]
            if (hypot(p.x - d.x, p.y - d.y) < gap - 1e-3f) return false
        }
        val r = minOf(
            hypot(p.x - state.dot(a).x, p.y - state.dot(a).y),
            hypot(p.x - state.dot(b).x, p.y - state.dot(b).y),
        )
        val limit = Sprouts.gapAt(state.area, r)
        for (line in state.lines) if (Sprouts.polylineDistance(p, line.points) < limit - 1e-3f) return false
        return true
    }
}
