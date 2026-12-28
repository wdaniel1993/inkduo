package io.github.wdaniel1993.inkduo.games.bridge

import io.github.wdaniel1993.inkduo.core.data.Json
import io.github.wdaniel1993.inkduo.core.data.StateCodec
import io.github.wdaniel1993.inkduo.core.data.arr
import io.github.wdaniel1993.inkduo.core.data.int
import io.github.wdaniel1993.inkduo.core.data.obj
import kotlin.math.abs
import kotlin.math.hypot

/** One beam between two snapped points. Order of ends is normalised so a beam is unique. */
data class Beam(val a: Pt, val b: Pt) {
    constructor(a: Pt, b: Pt, unused: Int) : this(a, b)

    val length: Float get() = hypot(b.x - a.x, b.y - a.y)

    companion object {
        fun of(a: Pt, b: Pt): Beam = if (a.x < b.x || (a.x == b.x && a.y <= b.y)) Beam(a, b) else Beam(b, a)
    }
}

/** Progress of one level: the beams laid so far. New storage key "bridgeBuilders" (v0.4.0). */
data class BridgeState(val level: Int, val beams: List<Beam> = emptyList(), val turn: Int = 0, val passed: Boolean = false)

/** A level: the gap between the cliffs and the shared ink the two players may spend. */
data class BridgeLevel(val index: Int, val gap: Float, val depth: Float, val ink: Float)

object BridgeLevels {
    /** Light grid step, the longest beam and the snap radius, in bridge units. */
    const val GRID = 50f
    const val MAX_BEAM = 112f
    const val SNAP = 34f

    /** Rigid-frame constants: EA (axial) and EI (bending) in bridge units. */
    const val EA = 800000.0
    const val EI = 400000.0

    /** A holding bridge sags at most this many units; the drawings clamp to it. */
    const val SAG_LIMIT = 15f

    /** Per-beam capacities: axial force and bending moment, added together when checked. */
    const val AXIAL_MAX = 512.0
    const val BENDING_MAX = 768.0

    /** One person's weight at their position; dead weight per unit of beam. */
    const val PEOPLE_LOAD = 12.0
    const val WEIGHT_PER_UNIT = 0.06
    /** Fox stands left, Owl right of the walking centre, this far apart (bridge units). */
    const val PEOPLE_GAP = 20.0

    /** Three levels: narrow with plenty of ink, medium, wide with little ink. */
    val all: List<BridgeLevel> = listOf(
        BridgeLevel(0, gap = 150f, depth = 100f, ink = 400f),
        BridgeLevel(1, gap = 200f, depth = 100f, ink = 460f),
        BridgeLevel(2, gap = 250f, depth = 100f, ink = 560f),
    )

    fun level(index: Int): BridgeLevel = all[index.coerceIn(0, all.lastIndex)]

    /** The five pictures: start, quarter, half, three quarters, across. */
    fun pictureCentres(gap: Float): List<Double> = listOf(0.0, 0.25, 0.5, 0.75, 1.0).map { it * gap }
}

sealed class AddResult {
    data class Ok(val state: BridgeState) : AddResult()
    data class Refused(val reason: Reason) : AddResult()
    enum class Reason { NOT_A_POINT, SAME_POINT, DUPLICATE, TOO_LONG, NO_INK }
}

sealed class TestResult {
    data class Passed(val forces: List<Double>) : TestResult()
    data class Failed(val broken: List<Int>, val weakest: Int, val forces: List<Double>) : TestResult()
    object Unstable : TestResult()
}

object BridgeRules {

    fun level(state: BridgeState): BridgeLevel = BridgeLevels.level(state.level)

    /** Fixed anchor points on both cliff walls at road height and below it. */
    fun anchors(level: BridgeLevel): List<Pt> {
        val out = ArrayList<Pt>()
        var y = 0f
        while (y <= level.depth + 1e-3f) {
            out.add(Pt(0f, y))
            out.add(Pt(level.gap, y))
            y += BridgeLevels.GRID
        }
        return out
    }

    /** The light grid across the gap: every snapping point that is not on a cliff. */
    fun grid(level: BridgeLevel): List<Pt> {
        val out = ArrayList<Pt>()
        var y = 0f
        while (y <= level.depth + 1e-3f) {
            var x = BridgeLevels.GRID
            while (x < level.gap - 1e-3f) {
                out.add(Pt(x, y))
                x += BridgeLevels.GRID
            }
            y += BridgeLevels.GRID
        }
        return out
    }

    /** Anchors, joints already built and grid points: every end snaps to one of these. */
    fun snapTargets(level: BridgeLevel): List<Pt> = anchors(level) + grid(level)

    fun snap(level: BridgeLevel, p: Pt): Pt? = snapTargets(level).minByOrNull { hypot(it.x - p.x, it.y - p.y) }
        ?.takeIf { hypot(it.x - p.x, it.y - p.y) <= BridgeLevels.SNAP }

    fun usedInk(state: BridgeState): Float = state.beams.sumOf { it.length.toDouble() }.toFloat()

    fun inkLeft(state: BridgeState): Float = (level(state).ink - usedInk(state)).coerceAtLeast(0f)

    fun tryAdd(state: BridgeState, from: Pt, to: Pt): AddResult {
        if (from == to) return AddResult.Refused(AddResult.Reason.SAME_POINT)
        val beam = Beam.of(from, to)
        if (beam in state.beams || state.beams.any { it.a == beam.b && it.b == beam.a }) {
            return AddResult.Refused(AddResult.Reason.DUPLICATE)
        }
        if (beam.length > BridgeLevels.MAX_BEAM + 1e-3f) return AddResult.Refused(AddResult.Reason.TOO_LONG)
        if (beam.length > inkLeft(state) + 1e-3f) return AddResult.Refused(AddResult.Reason.NO_INK)
        return AddResult.Ok(state.copy(beams = state.beams + beam))
    }

    /** A beam was placed: it is the other player's turn. */
    fun toggleTurn(state: BridgeState): BridgeState = state.copy(turn = 1 - state.turn)

    /** A point as the painter draws it: moved by the picture's clamped sag. */
    fun drawnPoint(picture: Picture?, p: Pt): Pt {
        if (picture == null) return p
        val i = picture.nodes.indexOf(p)
        if (i < 0) return p
        val d = clampedSag(picture.displacement[i])
        return Pt(p.x + d.x, p.y + d.y)
    }

    /** A drawn displacement clamped to the sag limit so nothing ever leaves the board. */
    fun clampedSag(d: Pt): Pt {
        val len = hypot(d.x.toDouble(), d.y.toDouble())
        if (len <= BridgeLevels.SAG_LIMIT) return d
        val k = BridgeLevels.SAG_LIMIT / len
        return Pt((d.x * k).toFloat(), (d.y * k).toFloat())
    }

    fun remove(state: BridgeState, index: Int): BridgeState {
        if (index !in state.beams.indices) return state
        return state.copy(beams = state.beams.toMutableList().also { it.removeAt(index) })
    }

    /** True when a closed chain of beams at road height joins the two cliffs. */
    fun roadComplete(state: BridgeState): Boolean {
        val level = level(state)
        val road = state.beams.filter { it.a.y == 0f && it.b.y == 0f }
        val seen = HashSet<Pt>()
        val queue = ArrayDeque<Pt>()
        val start = Pt(0f, 0f)
        queue.add(start)
        seen.add(start)
        while (queue.isNotEmpty()) {
            val p = queue.removeFirst()
            if (p.x == level.gap && p.y == 0f) return true
            for (beam in road) {
                val other = when {
                    beam.a == p -> beam.b
                    beam.b == p -> beam.a
                    else -> null
                } ?: continue
                if (seen.add(other)) queue.add(other)
            }
        }
        return false
    }

    /** One solved picture of the bridge: where the people stand, deflections and the outcome. */
    data class Picture(
        val index: Int,
        val foxX: Float,
        val owlX: Float,
        val nodes: List<Pt>,
        val displacement: List<Pt>,
        val broken: List<Int>,
        val unstable: Boolean,
        val utilisation: List<Double>,
    )

    /** The five still pictures with Fox and Owl walking across. */
    fun pictures(state: BridgeState): List<Picture> {
        val level = level(state)
        val centres = BridgeLevels.pictureCentres(level.gap)
        return centres.mapIndexed { i, centre ->
            if (i == 0 || i == centres.size - 1) {
                // Start: both on the left cliff. Across: both on the right cliff.
                val x = if (i == 0) 0f else level.gap
                solveAt(state, level, i, x, x)
            } else {
                solveAt(state, level, i, (centre - BridgeLevels.PEOPLE_GAP / 2).toFloat(), (centre + BridgeLevels.PEOPLE_GAP / 2).toFloat())
            }
        }
    }

    private fun solveAt(state: BridgeState, level: BridgeLevel, index: Int, foxX: Float, owlX: Float): Picture {
        val subs = subdivide(state, level)
        val points = ArrayList<Pt>()
        val ids = HashMap<Pt, Int>()
        fun id(p: Pt): Int = ids.getOrPut(p) { points.add(p); points.size - 1 }
        val bars = subs.map { Bar(id(it.a), id(it.b)) }
        val anchorYs = anchorHeights(level)
        val fixed = points.map { p ->
            val anchor = (p.x == 0f || p.x == level.gap) && p.y in anchorYs
            // Anchors are pinned: position fixed, rotation free.
            booleanArrayOf(anchor, anchor, false)
        }
        val nodeLoads = List(points.size) { DoubleArray(3) }
        val uniform = List(subs.size) { BridgeLevels.WEIGHT_PER_UNIT }
        val pointLoads = List(subs.size) { ArrayList<PointLoad>() }
        fun placePeople(x: Float, p: Double) {
            val xc = if (x <= 1f) 0f else if (x >= level.gap - 1f) level.gap else x
            // On a node -> node load; on a road beam -> point load in its local axis.
            val nodeIndex = points.indexOfFirst { abs(it.x - xc) < 1e-3f && abs(it.y) < 1e-3f }
            if (nodeIndex >= 0) {
                nodeLoads[nodeIndex][1] += p
                return
            }
            for ((bi, sub) in subs.withIndex()) {
                if (sub.a.y != 0f || sub.b.y != 0f) continue
                val x0 = minOf(sub.a.x, sub.b.x)
                val x1 = maxOf(sub.a.x, sub.b.x)
                if (xc < x0 - 1e-4f || xc > x1 + 1e-4f) continue
                val dx = (sub.b.x - sub.a.x).toDouble()
                val dy = (sub.b.y - sub.a.y).toDouble()
                val len = hypot(dx, dy)
                val c = dx / len
                val along = ((xc - sub.a.x) * c).toDouble().coerceIn(0.0, len)
                // Vertical global load (0, p) -> local +y component p * c.
                pointLoads[bi].add(PointLoad(along, p * c))
                return
            }
        }
        placePeople(foxX, BridgeLevels.PEOPLE_LOAD)
        placePeople(owlX, BridgeLevels.PEOPLE_LOAD)
        val solved = Frame.solve(points, fixed, bars, nodeLoads, uniform, pointLoads, BridgeLevels.EA, BridgeLevels.EI)
        val disp = List(points.size) { i ->
            Pt(if (fixed[i][0]) 0f else solved.dx(i).toFloat(), if (fixed[i][1]) 0f else solved.dy(i).toFloat())
        }
        if (solved.unstable) {
            return Picture(index, foxX, owlX, points, disp, emptyList(), unstable = true, utilisation = List(state.beams.size) { Double.MAX_VALUE })
        }
        val util = DoubleArray(state.beams.size)
        val broken = ArrayList<Int>()
        for ((bi, sub) in subs.withIndex()) {
            val g = solved.endForces[bi]
            val len = hypot((sub.b.x - sub.a.x).toDouble(), (sub.b.y - sub.a.y).toDouble())
            val axial = abs(g[3])
            var bending = maxOf(abs(g[2]), abs(g[5]))
            val loads = pointLoads[bi]
            val dxs = (sub.b.x - sub.a.x).toDouble()
            val dys = (sub.b.y - sub.a.y).toDouble()
            val subLen = hypot(dxs, dys)
            val wy = if (subLen > 1e-9) BridgeLevels.WEIGHT_PER_UNIT * (dxs / subLen) else 0.0
            val xs = ArrayList<Double>()
            xs.add(0.0); xs.add(subLen / 2); xs.add(subLen)
            for (l in loads) xs.add(l.along)
            for (x in xs) bending = maxOf(bending, abs(internalBending(g, subLen, loads, wy, x)))
            if (len < 1e-9) continue
            val u = axial / BridgeLevels.AXIAL_MAX + bending / BridgeLevels.BENDING_MAX
            if (u > util[sub.parent]) util[sub.parent] = u
        }
        state.beams.indices.forEach { i ->
            if (util[i] > 1.0000001) broken.add(i)
        }
        return Picture(index, foxX, owlX, points, disp, broken, unstable = false, utilisation = util.toList())
    }

    /** Where every beam is cut: at every anchor and grid point it ends on or passes over. */
    internal data class SubBeam(val a: Pt, val b: Pt, val parent: Int)

    internal fun subdivide(state: BridgeState, level: BridgeLevel): List<SubBeam> {
        val cuts = snapTargets(level)
        val out = ArrayList<SubBeam>()
        state.beams.forEachIndexed { parent, beam ->
            val pts = ArrayList<Pair<Float, Pt>>()
            pts.add(0f to beam.a)
            pts.add(1f to beam.b)
            val dx = beam.b.x - beam.a.x
            val dy = beam.b.y - beam.a.y
            val l2 = dx * dx + dy * dy
            if (l2 > 1e-6f) {
                for (p in cuts) {
                    if (p == beam.a || p == beam.b) continue
                    val t = ((p.x - beam.a.x) * dx + (p.y - beam.a.y) * dy) / l2
                    if (t <= 1e-4f || t >= 1f - 1e-4f) continue
                    val projX = beam.a.x + t * dx
                    val projY = beam.a.y + t * dy
                    if (hypot(p.x - projX, p.y - projY) < 1e-3f) pts.add(t to p)
                }
            }
            pts.sortBy { it.first }
            for (i in 0 until pts.size - 1) {
                val a = pts[i].second
                val b = pts[i + 1].second
                if (a != b) out.add(SubBeam(a, b, parent))
            }
        }
        return out
    }

    /** Solves the five pictures (Fox and Owl walking across) and reports the worst outcome. */
    fun test(state: BridgeState): TestResult {
        val pics = pictures(state)
        val worst = DoubleArray(state.beams.size)
        var anyUnstable = false
        for (pic in pics) {
            if (pic.unstable) {
                anyUnstable = true
                continue
            }
            for (i in worst.indices) worst[i] = maxOf(worst[i], pic.utilisation.getOrElse(i) { 0.0 })
            if (pic.broken.isNotEmpty()) {
                // The walk stops at the picture where a beam breaks.
                val forces = worst.toList()
                return TestResult.Failed(pic.broken, weakest(forces), forces)
            }
        }
        val forces = worst.toList()
        return if (anyUnstable) TestResult.Unstable else TestResult.Passed(forces)
    }

    /**
     * Internal bending moment at distance [x] from the left end of a bar: the left end moment,
     * the shear and the uniform dead weight `-wy x^2 / 2` (total end-force form, the same
     * convention as the point-load term `-P (x - a)`), plus every point load already passed.
     */
    internal fun internalBending(g: DoubleArray, len: Double, loads: List<PointLoad>, wy: Double, x: Double): Double {
        var m = g[2] - g[1] * x - wy * x * x / 2
        for (l in loads) if (l.along <= x + 1e-9) m -= l.py * (x - l.along)
        return m
    }

    /** The index of the beam loaded closest to its limit (largest utilisation; 0 when empty). */
    fun weakest(forces: List<Double>): Int {
        var weakest = 0
        var worst = -1.0
        forces.forEachIndexed { i, f ->
            if (f > worst) {
                worst = f
                weakest = i
            }
        }
        return weakest
    }

    private fun anchorHeights(level: BridgeLevel): List<Float> {
        val out = ArrayList<Float>()
        var y = 0f
        while (y <= level.depth + 1e-3f) {
            out.add(y)
            y += BridgeLevels.GRID
        }
        return out
    }
}

/**
 * Session codec for the bridge: the level and every beam's four coordinates. A beam is only
 * accepted when both ends are snap targets of the level and no beam appears twice; a broken file
 * starts a fresh bridge instead of landing on a half-garbage one.
 */
object BridgeCodec : StateCodec<BridgeState> {
    override val gameId = "bridgeBuilders"

    override fun encode(state: BridgeState): Json = obj(
        "level" to Json.Num(state.level.toDouble()),
        "passed" to Json.Bool(state.passed),
        "turn" to Json.Num(state.turn.toDouble()),
        "beams" to arr(state.beams.map { b ->
            arr(listOf(b.a.x, b.a.y, b.b.x, b.b.y).map { Json.Num(it.toDouble()) })
        }),
    )

    override fun decode(json: Json): BridgeState {
        val o = json as Json.Obj
        val level = o.int("level")
        require(level in BridgeLevels.all.indices) { "unknown bridge level $level" }
        val targets = BridgeRules.snapTargets(BridgeLevels.level(level)).toSet()
        val beams = o.arr("beams").items.map { item ->
            val v = (item as Json.Arr).items.map { (it as Json.Num).value.toFloat() }
            require(v.size == 4) { "a beam has four coordinates" }
            val beam = Beam.of(Pt(v[0], v[1]), Pt(v[2], v[3]))
            require(beam.a != beam.b && beam.a in targets && beam.b in targets) { "beam $beam is not on the grid" }
            beam
        }
        require(beams.distinct().size == beams.size) { "a beam appears twice" }
        val turn = o.fields["turn"]?.let { (it as Json.Num).value.toInt() } ?: 0
        require(turn in 0..1) { "bridge turn out of range: $turn" }
        val passed = (o.fields["passed"] as? Json.Bool)?.value ?: false
        return BridgeState(level, beams, turn, passed)
    }
}

/** A seeded random search over bridges of a level, kept for tuning and its test. */
object BridgeSearch {
    data class Stats(
        val level: Int,
        val complete: Int,
        val passed: Int,
        val broken: Int,
        val collapsed: Int,
        val winners: List<Int>,
    )

    fun randomState(levelIndex: Int, random: java.util.Random, maxBeams: Int = 7): BridgeState {
        val level = BridgeLevels.level(levelIndex)
        val targets = BridgeRules.snapTargets(level)
        var state = BridgeState(levelIndex)
        // A random road first: the gap in pieces of one or two grid cells.
        val cells = (level.gap / BridgeLevels.GRID).toInt()
        var at = 0
        while (at < cells) {
            val step = if (cells - at >= 2 && random.nextBoolean()) 2 else 1
            val to = at + step
            val r = BridgeRules.tryAdd(state, Pt(at * BridgeLevels.GRID, 0f), Pt(to * BridgeLevels.GRID, 0f))
            if (r is AddResult.Ok) state = r.state else return state
            at = to
        }
        // Then braces, each starting from a joint that is already there, up to the ink.
        val extraTarget = level.ink * (0.55f + 0.45f * random.nextFloat())
        var guard = 0
        val wantExtra = 1 + random.nextInt(maxBeams) // how many more beams are attempted
        var added = 0
        while (guard++ < 200 && added < wantExtra && state.beams.size < maxBeams) {
            if (BridgeRules.usedInk(state) >= twoThirds(level.ink)) break
            val existing = state.beams.flatMap { listOf(it.a, it.b) }.distinct()
            val a = existing[random.nextInt(existing.size)]
            val b = targets[random.nextInt(targets.size)]
            val r = BridgeRules.tryAdd(state, a, b)
            if (r is AddResult.Ok) {
                state = r.state
                added++
                if (BridgeRules.usedInk(state) >= extraTarget) break
            }
        }
        return state
    }

    private fun twoThirds(v: Float): Float = v * 0.66f

    /** All road partitions into 1- and 2-cell beams. */
    private fun partition(cells: Int): List<List<Int>> {
        if (cells == 0) return listOf(emptyList())
        val out = ArrayList<List<Int>>()
        for (first in 1..minOf(2, cells)) {
            for (rest in partition(cells - first)) out.add(listOf(first) + rest)
        }
        return out
    }

    /**
     * Deterministic enumeration of supported bridges: every road partition, and for every
     * interior road joint one brace to a grid point or anchor within beam length (nearest
     * candidates). Used to tune the ink and limits and kept as a test.
     */
    fun enumerate(levelIndex: Int, seed: Long = 7L, cap: Int = 3500): Stats = stats(levelIndex, candidates(levelIndex, seed, cap))

    /** The first winning bridge the enumeration finds for a level (for tests and screenshots). */
    fun winner(levelIndex: Int): BridgeState? = winners(levelIndex, 1).firstOrNull()

    /** Up to [max] winning bridges of a level (for tests). */
    fun winners(levelIndex: Int, max: Int): List<BridgeState> =
        candidates(levelIndex, 7L, 3500).filter { BridgeRules.test(it) is TestResult.Passed }.take(max)

    private fun candidates(levelIndex: Int, seed: Long = 7L, cap: Int = 3500): List<BridgeState> {
        val level = BridgeLevels.level(levelIndex)
        val cells = (level.gap / BridgeLevels.GRID).toInt()
        val targets = BridgeRules.snapTargets(level)
        val random = java.util.Random(seed)
        val seen = HashSet<List<Beam>>()
        val candidates = ArrayList<BridgeState>()
        for (parts in partition(cells)) {
            var road = BridgeState(levelIndex)
            var x = 0
            val joints = ArrayList<Pt>()
            var ok = true
            for (part in parts) {
                val a = Pt(x * BridgeLevels.GRID, 0f)
                val b = Pt((x + part) * BridgeLevels.GRID, 0f)
                val r = BridgeRules.tryAdd(road, a, b)
                if (r is AddResult.Ok) road = r.state else {
                    ok = false
                    break
                }
                if (x > 0) joints.add(a)
                x += part
            }
            if (!ok || !BridgeRules.roadComplete(road)) continue
            // Each interior road joint gets one or two braces to nearby grid points or anchors.
            val options = joints.map { joint ->
                val near = targets.filter {
                    it.y > 0f && kotlin.math.hypot((it.x - joint.x).toDouble(), (it.y - joint.y).toDouble()) <= BridgeLevels.MAX_BEAM + 1e-3
                }.sortedBy { kotlin.math.hypot((it.x - joint.x).toDouble(), (it.y - joint.y).toDouble()) }.take(6)
                val sets = ArrayList<List<Pt>>()
                for (i in near.indices) {
                    sets.add(listOf(near[i]))
                    for (j in i + 1 until near.size) sets.add(listOf(near[i], near[j]))
                }
                joint to sets
            }
            var combos = 1
            for ((_, list) in options) combos *= maxOf(1, list.size)
            val picks = LinkedHashSet<Int>()
            if (combos <= cap) {
                for (i in 0 until combos) picks.add(i)
            } else {
                repeat(cap) { picks.add(random.nextInt(combos)) }
            }
            for (pick in picks) {
                var state = road
                var code = pick
                var valid = true
                for ((joint, sets) in options) {
                    if (sets.isEmpty()) continue
                    val set = sets[code % sets.size]
                    code /= sets.size
                    for (choice in set) {
                        val r = BridgeRules.tryAdd(state, joint, choice)
                        if (r is AddResult.Ok) state = r.state else {
                            valid = false
                            break
                        }
                    }
                    if (!valid) break
                }
                if (!valid) continue
                if (seen.add(state.beams)) candidates.add(state)
            }
        }
        return candidates
    }

    private fun stats(levelIndex: Int, candidates: List<BridgeState>): Stats {
        var passed = 0
        var broken = 0
        var collapsed = 0
        val winners = ArrayList<Int>()
        for (state in candidates) {
            when (BridgeRules.test(state)) {
                is TestResult.Passed -> {
                    passed++
                    winners.add(state.beams.size)
                }
                is TestResult.Failed -> broken++
                TestResult.Unstable -> collapsed++
            }
        }
        return Stats(levelIndex, candidates.size, passed, broken, collapsed, winners)
    }

    fun search(levelIndex: Int, samples: Int, seed: Long): Stats {
        val random = java.util.Random(seed)
        var complete = 0
        var passed = 0
        var broken = 0
        var collapsed = 0
        val winners = ArrayList<Int>()
        repeat(samples) {
            val state = randomState(levelIndex, random)
            if (!BridgeRules.roadComplete(state)) return@repeat
            complete++
            when (BridgeRules.test(state)) {
                is TestResult.Passed -> {
                    passed++
                    winners.add(state.beams.size)
                }
                is TestResult.Failed -> broken++
                TestResult.Unstable -> collapsed++
            }
        }
        return Stats(levelIndex, complete, passed, broken, collapsed, winners)
    }
}
