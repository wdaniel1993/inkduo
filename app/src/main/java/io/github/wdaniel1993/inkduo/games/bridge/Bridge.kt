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
data class BridgeState(val level: Int, val beams: List<Beam> = emptyList())

/** A level: the gap between the cliffs and the shared ink the two players may spend. */
data class BridgeLevel(val index: Int, val gap: Float, val depth: Float, val ink: Float)

object BridgeLevels {
    /** Light grid step, the longest beam and the snap radius, in bridge units. */
    const val GRID = 50f
    const val MAX_BEAM = 130f
    const val SNAP = 34f

    /** Physics constants: load on each free road joint, dead weight per unit, and the limits. */
    const val ROAD_LOAD = 40.0
    const val WEIGHT_PER_UNIT = 0.2
    const val TENSION_MAX = 250.0
    const val COMPRESSION_MAX = 250.0
    const val EA = 1000.0

    /** Three levels: narrow with plenty of ink, medium, wide with little ink. */
    val all: List<BridgeLevel> = listOf(
        BridgeLevel(0, gap = 100f, depth = 100f, ink = 200f),
        BridgeLevel(1, gap = 200f, depth = 100f, ink = 350f),
        BridgeLevel(2, gap = 250f, depth = 100f, ink = 480f),
    )

    fun level(index: Int): BridgeLevel = all[index.coerceIn(0, all.lastIndex)]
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

    fun remove(state: BridgeState, index: Int): BridgeState {
        if (index !in state.beams.indices) return state
        return state.copy(beams = state.beams.toMutableList().also { it.removeAt(index) })
    }

    /** Points on the road line that take the people's load: every free node on y = 0. */
    fun roadJoints(state: BridgeState): Set<Pt> {
        val chips = state.beams.flatMap { listOf(it.a, it.b) }.toSet()
        val gap = level(state).gap
        return chips.filter { it.y == 0f && it.x > 0f && it.x < gap }.toSet()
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

    /** Solves the truss under the road load and dead weight; returns pass, break, or collapse. */
    fun test(state: BridgeState, roadLoad: Double = BridgeLevels.ROAD_LOAD): TestResult {
        val level = level(state)
        val points = ArrayList<Pt>()
        val index = HashMap<Pt, Int>()
        fun id(p: Pt): Int = index.getOrPut(p) { points.add(p); points.size - 1 }
        val bars = state.beams.map { Bar(id(it.a), id(it.b)) }
        val fixed = points.map { p -> (p.x == 0f || p.x == level.gap) && p.y in anchorsAt(level) }
        val loads = Array(points.size) { Pt(0f, 0f) }
        for (beam in state.beams) {
            val w = (BridgeLevels.WEIGHT_PER_UNIT * beam.length / 2.0).toFloat()
            for (end in listOf(beam.a, beam.b)) {
                val i = id(end)
                if (!fixed[i]) loads[i] = Pt(loads[i].x, loads[i].y + w)
            }
        }
        for (joint in roadJoints(state)) {
            val i = id(joint)
            if (!fixed[i]) loads[i] = Pt(loads[i].x, loads[i].y + roadLoad.toFloat())
        }
        val solved = Truss.solve(points, fixed, bars, loads.toList(), BridgeLevels.EA)
        if (solved.unstable) return TestResult.Unstable
        val broken = ArrayList<Int>()
        solved.forces.forEachIndexed { i, f ->
            if (f > BridgeLevels.TENSION_MAX + 1e-6 || f < -BridgeLevels.COMPRESSION_MAX - 1e-6) broken.add(i)
        }
        val weakest = weakest(solved.forces)
        return if (broken.isEmpty()) TestResult.Passed(solved.forces)
        else TestResult.Failed(broken, weakest, solved.forces)
    }

    /** The index of the beam loaded closest to its limit (tension or compression; 0 when empty). */
    fun weakest(forces: List<Double>): Int {
        var weakest = 0
        var worst = -1.0
        forces.forEachIndexed { i, f ->
            val ratio = abs(f) / if (f >= 0) BridgeLevels.TENSION_MAX else BridgeLevels.COMPRESSION_MAX
            if (ratio > worst) {
                worst = ratio
                weakest = i
            }
        }
        return weakest
    }

    private fun anchorsAt(level: BridgeLevel): List<Float> {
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
        return BridgeState(level, beams)
    }
}
