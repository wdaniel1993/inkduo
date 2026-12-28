package io.github.wdaniel1993.inkduo.games.bridge

import io.github.wdaniel1993.inkduo.core.data.Json
import io.github.wdaniel1993.inkduo.core.data.StateCodec
import io.github.wdaniel1993.inkduo.core.data.arr
import io.github.wdaniel1993.inkduo.core.data.int
import io.github.wdaniel1993.inkduo.core.data.obj
import kotlin.math.abs
import kotlin.math.hypot

/** The two materials: wood can push and pull and is the only road; rope only pulls. */
enum class Material { WOOD, ROPE }

/** One piece between two snapped points: a wood beam or a rope. */
data class Beam(val a: Pt, val b: Pt, val material: Material = Material.WOOD) {
    val length: Float get() = hypot(b.x - a.x, b.y - a.y)

    companion object {
        fun of(a: Pt, b: Pt, material: Material = Material.WOOD): Beam =
            if (a.x < b.x || (a.x == b.x && a.y <= b.y)) Beam(a, b, material) else Beam(b, a, material)
    }
}

/** A blocked rectangle in world units (open interior): no dots, and no piece may cross it. */
data class Block(val x0: Float, val y0: Float, val x1: Float, val y1: Float)

/** The vehicles that cross a bridge: two axles, total weight and axle length. */
enum class VehicleKind { ON_FOOT, BICYCLE, CART, BUS, ELEPHANT }

data class Vehicle(val kind: VehicleKind, val weight: Float, val length: Float)

object Vehicles {
    val foot = Vehicle(VehicleKind.ON_FOOT, weight = 24f, length = 20f)
    val bicycle = Vehicle(VehicleKind.BICYCLE, weight = 16f, length = 18f)
    val cart = Vehicle(VehicleKind.CART, weight = 40f, length = 24f)
    val bus = Vehicle(VehicleKind.BUS, weight = 38f, length = 46f)
    val elephant = Vehicle(VehicleKind.ELEPHANT, weight = 78f, length = 16f)

    fun of(kind: VehicleKind): Vehicle = when (kind) {
        VehicleKind.ON_FOOT -> foot
        VehicleKind.BICYCLE -> bicycle
        VehicleKind.CART -> cart
        VehicleKind.BUS -> bus
        VehicleKind.ELEPHANT -> elephant
    }
}

/** Progress of one bridge: the pieces laid so far and whose turn it is. New storage key. */
data class BridgeState(
    val level: Int,
    val beams: List<Beam> = emptyList(),
    val turn: Int = 0,
    val passed: Boolean = false,
)

/**
 * One bridge problem: gap width in grid cells, rows below and above the road, ink, towers
 * (anchors above the road on the cliffs), blocked space, the vehicle and the bonus vehicle.
 */
data class BridgeLevel(
    val index: Int,
    val cells: Int,
    val depthCells: Int,
    val aboveCells: Int,
    val ink: Float,
    val towers: Boolean = false,
    val blocks: List<Block> = emptyList(),
    val vehicle: VehicleKind = VehicleKind.ON_FOOT,
    val bonus: VehicleKind? = null,
    val inkTarget: Float = 0f,
) {
    val gap: Float get() = cells * BridgeLevels.GRID
    val depth: Float get() = depthCells * BridgeLevels.GRID
    val above: Float get() = aboveCells * BridgeLevels.GRID
}

object BridgeLevels {
    const val GRID = 50f
    const val MAX_WOOD = 112f
    const val MAX_ROPE = 170f
    const val SNAP = 34f

    /** Rigid-frame constants: EA (axial) and EI (bending) in bridge units. */
    const val EA = 800000.0
    const val EI = 400000.0

    /** A holding bridge sags at most this many units; the drawings clamp to it. */
    const val SAG_LIMIT = 15f

    /** Wood: axial force and bending moment added together; rope: tension only. */
    const val AXIAL_MAX = 512.0
    const val BENDING_MAX = 768.0
    const val ROPE_MAX = 300.0

    /** Dead weight per unit of wood; ropes are light. One person's weight and their gap. */
    const val WEIGHT_PER_UNIT = 0.06
    const val PEOPLE_LOAD = 12.0
    const val PEOPLE_GAP = 20.0

    /** Rope iterations: solve, switch off ropes under pressure, solve again. */
    const val ROPE_ROUNDS = 8
    const val SLACK_EPS = 1e-6

    private val belowAll = Block(-1e4f, 1e-3f, 1e4f, 1e4f)
    private val aboveAll = Block(-1e4f, -1e4f, 1e4f, -1e-3f)

    /**
     * Bridges 1 to 4 of v0.5.0 (the rest follow in the second part):
     * 1 wood below, easy; 2 rope from towers, easy; 3 boat below, build only above;
     * 4 overhanging rock, build only below.
     */
    val all: List<BridgeLevel> = listOf(
        BridgeLevel(0, cells = 3, depthCells = 2, aboveCells = 0, ink = 360f, towers = false, vehicle = VehicleKind.ON_FOOT, inkTarget = 60f),
        BridgeLevel(1, cells = 3, depthCells = 2, aboveCells = 2, ink = 300f, towers = true, vehicle = VehicleKind.BICYCLE, bonus = VehicleKind.CART, inkTarget = 40f),
        BridgeLevel(2, cells = 3, depthCells = 2, aboveCells = 2, ink = 420f, towers = true, blocks = listOf(belowAll), vehicle = VehicleKind.CART, bonus = VehicleKind.ELEPHANT, inkTarget = 50f),
        BridgeLevel(3, cells = 4, depthCells = 2, aboveCells = 0, ink = 460f, towers = false, blocks = listOf(aboveAll), vehicle = VehicleKind.BUS, bonus = VehicleKind.ELEPHANT, inkTarget = 50f),
    )

    fun level(index: Int): BridgeLevel = all[index.coerceIn(0, all.lastIndex)]

    /** The five picture progress values: start, quarter, half, three quarters, across. */
    val pictureFractions: List<Float> = listOf(0f, 0.25f, 0.5f, 0.75f, 1f)
}

sealed class AddResult {
    data class Ok(val state: BridgeState) : AddResult()
    data class Refused(val reason: Reason) : AddResult()
    enum class Reason { NOT_A_POINT, SAME_POINT, DUPLICATE, TOO_LONG, NO_INK, WRONG_MATERIAL, NOT_ROAD, BLOCKED }
}

sealed class TestResult {
    data class Passed(val forces: List<Double>) : TestResult()
    data class Failed(val broken: List<Int>, val weakest: Int, val forces: List<Double>) : TestResult()
    object Unstable : TestResult()
}

object BridgeRules {

    fun level(state: BridgeState): BridgeLevel = BridgeLevels.level(state.level)

    /** Blocked space: no dots inside it (open interior). */
    fun blockedPoint(level: BridgeLevel, p: Pt): Boolean = level.blocks.any { b ->
        p.x > b.x0 + 1e-3f && p.x < b.x1 - 1e-3f && p.y > b.y0 + 1e-3f && p.y < b.y1 - 1e-3f
    }

    /** True when the straight piece from [a] to [b] crosses the open interior of a block. */
    fun blockedSegment(level: BridgeLevel, a: Pt, b: Pt): Boolean = level.blocks.any { blk ->
        segmentHitsRect(a, b, Block(blk.x0 + 1e-3f, blk.y0 + 1e-3f, blk.x1 - 1e-3f, blk.y1 - 1e-3f))
    }

    private fun segmentHitsRect(a: Pt, b: Pt, r: Block): Boolean {
        val dx = b.x - a.x
        val dy = b.y - a.y
        var t0 = 0.0
        var t1 = 1.0
        fun clip(p: Double, q: Double): Boolean {
            if (abs(p) < 1e-12) return q >= 0.0
            val t = q / p
            if (p < 0.0) {
                if (t > t1) return false
                if (t > t0) t0 = t
            } else {
                if (t < t0) return false
                if (t < t1) t1 = t
            }
            return true
        }
        return clip(-dx.toDouble(), (a.x - r.x0).toDouble()) &&
            clip(dx.toDouble(), (r.x1 - a.x).toDouble()) &&
            clip(-dy.toDouble(), (a.y - r.y0).toDouble()) &&
            clip(dy.toDouble(), (r.y1 - a.y).toDouble()) &&
            t0 <= t1 + 1e-9
    }

    /** Anchors on the cliffs: at and below the road, plus above it when there are towers. */
    fun anchors(level: BridgeLevel): List<Pt> {
        val out = ArrayList<Pt>()
        val firstRow = if (level.towers && level.aboveCells > 0) -level.aboveCells else 0
        for (row in firstRow..level.depthCells) {
            val y = row * BridgeLevels.GRID
            for (x in listOf(0f, level.gap)) {
                val p = Pt(x, y)
                if (!blockedPoint(level, p)) out.add(p)
            }
        }
        return out
    }

    /** The light grid across the gap, also above the road where there is space. */
    fun grid(level: BridgeLevel): List<Pt> {
        val out = ArrayList<Pt>()
        for (row in -level.aboveCells..level.depthCells) {
            val y = row * BridgeLevels.GRID
            for (col in 1 until level.cells) {
                val p = Pt(col * BridgeLevels.GRID, y)
                if (!blockedPoint(level, p)) out.add(p)
            }
        }
        return out
    }

    /** Anchors, joints already built and grid points: every end snaps to one of these. */
    fun snapTargets(level: BridgeLevel): List<Pt> = anchors(level) + grid(level)

    fun snap(level: BridgeLevel, p: Pt): Pt? = snapTargets(level).minByOrNull { hypot(it.x - p.x, it.y - p.y) }
        ?.takeIf { hypot(it.x - p.x, it.y - p.y) <= BridgeLevels.SNAP }

    /** Bridge 1 is wood for both; from bridge 2 the hand swaps after every bridge. */
    fun materialsForLevel(levelIndex: Int): List<Material> = when {
        levelIndex == 0 -> listOf(Material.WOOD, Material.WOOD)
        levelIndex % 2 == 1 -> listOf(Material.WOOD, Material.ROPE)
        else -> listOf(Material.ROPE, Material.WOOD)
    }

    fun materialFor(levelIndex: Int, turn: Int): Material = materialsForLevel(levelIndex)[turn]

    fun allowedMaterial(state: BridgeState): Material = materialFor(state.level, state.turn)

    fun maxLength(material: Material): Float = if (material == Material.ROPE) BridgeLevels.MAX_ROPE else BridgeLevels.MAX_WOOD

    fun cost(beam: Beam): Float = beam.length * (if (beam.material == Material.ROPE) 0.5f else 1f)

    fun usedInk(state: BridgeState): Float = state.beams.sumOf { cost(it).toDouble() }.toFloat()

    fun inkLeft(state: BridgeState): Float = (level(state).ink - usedInk(state)).coerceAtLeast(0f)

    fun tryAdd(
        state: BridgeState,
        from: Pt,
        to: Pt,
        material: Material = Material.WOOD,
        enforceHand: Boolean = true,
    ): AddResult {
        if (from == to) return AddResult.Refused(AddResult.Reason.SAME_POINT)
        val level = level(state)
        val targets = snapTargets(level)
        if (from !in targets || to !in targets) return AddResult.Refused(AddResult.Reason.NOT_A_POINT)
        if (blockedPoint(level, from) || blockedPoint(level, to) || blockedSegment(level, from, to)) {
            return AddResult.Refused(AddResult.Reason.BLOCKED)
        }
        if (material == Material.ROPE && from.y == 0f && to.y == 0f) {
            return AddResult.Refused(AddResult.Reason.NOT_ROAD)
        }
        val beam = Beam.of(from, to, material)
        if (state.beams.any { it.a == beam.a && it.b == beam.b }) {
            return AddResult.Refused(AddResult.Reason.DUPLICATE)
        }
        if (beam.length > maxLength(material) + 1e-3f) return AddResult.Refused(AddResult.Reason.TOO_LONG)
        if (enforceHand && material != allowedMaterial(state)) return AddResult.Refused(AddResult.Reason.WRONG_MATERIAL)
        if (cost(beam) > inkLeft(state) + 1e-3f) return AddResult.Refused(AddResult.Reason.NO_INK)
        return AddResult.Ok(state.copy(beams = state.beams + beam))
    }

    /** A piece was placed (or the turn skipped): it is the other player's turn. */
    fun toggleTurn(state: BridgeState): BridgeState = state.copy(turn = 1 - state.turn)

    /** Skip the turn without spending ink. */
    fun skip(state: BridgeState): BridgeState = toggleTurn(state)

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

    /** True when a closed chain of WOOD beams at road height joins the two cliffs. */
    fun roadComplete(state: BridgeState): Boolean {
        val level = level(state)
        val road = state.beams.filter { it.material == Material.WOOD && it.a.y == 0f && it.b.y == 0f }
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

    /** One solved picture: loads at the picture position, deflections, slack ropes and outcome. */
    data class Picture(
        val index: Int,
        val foxX: Float,
        val owlX: Float,
        val nodes: List<Pt>,
        val displacement: List<Pt>,
        val broken: List<Int>,
        val unstable: Boolean,
        val utilisation: List<Double>,
        val slack: List<Boolean> = emptyList(),
        val vehicle: VehicleKind = VehicleKind.ON_FOOT,
        val axleXs: List<Float> = emptyList(),
    )

    /** The five still pictures of the vehicle crossing. */
    fun pictures(state: BridgeState): List<Picture> {
        val level = level(state)
        val vehicle = Vehicles.of(level.vehicle)
        val out = ArrayList<Picture>()
        if (vehicle.kind == VehicleKind.ON_FOOT) {
            for ((i, frac) in BridgeLevels.pictureFractions.withIndex()) {
                val centre = frac * level.gap
                val fox: Float
                val owl: Float
                if (i == 0) { fox = 0f; owl = 0f }
                else if (i == 4) { fox = level.gap; owl = level.gap }
                else {
                    fox = (centre - BridgeLevels.PEOPLE_GAP / 2).toFloat()
                    owl = (centre + BridgeLevels.PEOPLE_GAP / 2).toFloat()
                }
                val loads = listOf(fox to BridgeLevels.PEOPLE_LOAD, owl to BridgeLevels.PEOPLE_LOAD)
                out.add(solveAt(state, level, i, loadList = loads, clampLoads = true, vehicle = vehicle, foxX = fox, owlX = owl, axleXs = listOf(fox, owl)))
            }
            return out
        }
        val half = vehicle.length / 2f
        for ((i, frac) in BridgeLevels.pictureFractions.withIndex()) {
            val centre = -half + frac * (level.gap + vehicle.length)
            val ax1 = centre - half
            val ax2 = centre + half
            val w = vehicle.weight / 2.0
            val loads = ArrayList<Pair<Float, Double>>()
            if (ax1 > 0.01f && ax1 < level.gap - 0.01f) loads.add(ax1 to w)
            if (ax2 > 0.01f && ax2 < level.gap - 0.01f) loads.add(ax2 to w)
            out.add(solveAt(state, level, i, loadList = loads, clampLoads = false, vehicle = vehicle, foxX = 0f, owlX = 0f, axleXs = listOf(ax1, ax2)))
        }
        return out
    }

    private fun solveAt(
        state: BridgeState,
        level: BridgeLevel,
        index: Int,
        loadList: List<Pair<Float, Double>>,
        clampLoads: Boolean,
        vehicle: Vehicle,
        foxX: Float,
        owlX: Float,
        axleXs: List<Float>,
    ): Picture {
        val subs = subdivide(state, level)
        val points = ArrayList<Pt>()
        val ids = HashMap<Pt, Int>()
        fun id(p: Pt): Int = ids.getOrPut(p) { points.add(p); points.size - 1 }
        for (sub in subs) { id(sub.a); id(sub.b) }
        val anchorSet = anchors(level).toSet()
        val fixed = points.map { p ->
            val anchor = p in anchorSet
            booleanArrayOf(anchor, anchor, false)
        }
        val nodeLoads = List(points.size) { DoubleArray(3) }
        val uniform = subs.map { if (it.material == Material.ROPE) 0.0 else BridgeLevels.WEIGHT_PER_UNIT }
        val pointLoads = List(subs.size) { ArrayList<PointLoad>() }
        fun placeLoad(xIn: Float, p: Double) {
            var x = xIn
            if (clampLoads) {
                x = if (xIn <= 1f) 0f else if (xIn >= level.gap - 1f) level.gap else xIn
            } else if (xIn <= 0f || xIn >= level.gap) {
                return
            }
            val nodeIndex = points.indexOfFirst { abs(it.x - x) < 1e-3f && abs(it.y) < 1e-3f }
            if (nodeIndex >= 0) {
                nodeLoads[nodeIndex][1] += p
                return
            }
            for ((bi, sub) in subs.withIndex()) {
                if (sub.material != Material.WOOD) continue
                if (sub.a.y != 0f || sub.b.y != 0f) continue
                val x0 = minOf(sub.a.x, sub.b.x)
                val x1 = maxOf(sub.a.x, sub.b.x)
                if (x < x0 - 1e-4f || x > x1 + 1e-4f) continue
                val dx = (sub.b.x - sub.a.x).toDouble()
                val dy = (sub.b.y - sub.a.y).toDouble()
                val len = hypot(dx, dy)
                val c = if (len > 1e-9) dx / len else 1.0
                val along = ((x - sub.a.x) * c).toDouble().coerceIn(0.0, len)
                // Vertical global load (0, p) -> local +y component p * c.
                pointLoads[bi].add(PointLoad(along, p * c))
                return
            }
        }
        for ((x, p) in loadList) placeLoad(x, p)
        val bars = subs.map { Bar(id(it.a), id(it.b), it.material == Material.ROPE) }
        val solved = solveMembers(points, fixed, bars, nodeLoads, uniform, pointLoads, BridgeLevels.EA, BridgeLevels.EI)
        val frame = solved.result
        val disp = List(points.size) { i ->
            if (frame == null || frame.unstable) Pt(0f, 0f)
            else Pt(if (fixed[i][0]) 0f else frame.dx(i).toFloat(), if (fixed[i][1]) 0f else frame.dy(i).toFloat())
        }
        val slack = BooleanArray(state.beams.size)
        if (frame == null || frame.unstable) {
            return Picture(index, foxX, owlX, points, disp, emptyList(), unstable = true,
                utilisation = List(state.beams.size) { Double.MAX_VALUE }, slack = slack.toList(), vehicle = vehicle.kind, axleXs = axleXs)
        }
        val util = DoubleArray(state.beams.size)
        for ((si, sub) in subs.withIndex()) {
            if (sub.material == Material.ROPE && !solved.active[si]) {
                slack[sub.parent] = true
                continue
            }
            val g = solved.endForces[si] ?: continue
            if (sub.material == Material.ROPE) {
                val tension = -g[0]
                util[sub.parent] = maxOf(util[sub.parent], maxOf(0.0, tension) / BridgeLevels.ROPE_MAX)
                continue
            }
            val len = hypot((sub.b.x - sub.a.x).toDouble(), (sub.b.y - sub.a.y).toDouble())
            if (len < 1e-9) continue
            val axial = abs(g[3])
            var bending = maxOf(abs(g[2]), abs(g[5]))
            val loads = pointLoads[si]
            val dxs = (sub.b.x - sub.a.x).toDouble()
            val dys = (sub.b.y - sub.a.y).toDouble()
            val subLen = hypot(dxs, dys)
            val wy = if (subLen > 1e-9) BridgeLevels.WEIGHT_PER_UNIT * (dxs / subLen) else 0.0
            val xs = ArrayList<Double>()
            xs.add(0.0); xs.add(subLen / 2); xs.add(subLen)
            for (l in loads) xs.add(l.along)
            for (x in xs) bending = maxOf(bending, abs(internalBending(g, subLen, loads, wy, x)))
            val u = axial / BridgeLevels.AXIAL_MAX + bending / BridgeLevels.BENDING_MAX
            util[sub.parent] = maxOf(util[sub.parent], u)
        }
        val broken = state.beams.indices.filter { util[it] > 1.0000001 }
        return Picture(index, foxX, owlX, points, disp, broken, unstable = false, utilisation = util.toList(),
            slack = slack.toList(), vehicle = vehicle.kind, axleXs = axleXs)
    }

    /** Where every piece is cut: wood beams at every snap target they end on or pass over; ropes stay one bar. */
    internal data class SubBeam(val a: Pt, val b: Pt, val parent: Int, val material: Material = Material.WOOD)

    internal fun subdivide(state: BridgeState, level: BridgeLevel): List<SubBeam> {
        val cuts = snapTargets(level)
        val out = ArrayList<SubBeam>()
        state.beams.forEachIndexed { parent, beam ->
            if (beam.material == Material.ROPE) {
                out.add(SubBeam(beam.a, beam.b, parent, Material.ROPE))
                return@forEachIndexed
            }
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
                if (a != b) out.add(SubBeam(a, b, parent, Material.WOOD))
            }
        }
        return out
    }

    /** Result of the rope rounds: final frame, which bars stayed active, end forces per bar (null = slack). */
    data class RopeSolve(
        val result: Frame.Result?,
        val active: List<Boolean>,
        val endForces: List<DoubleArray?>,
    )

    /**
     * Solve, switch off ropes under pressure (no tension), solve again until nothing changes,
     * with a fixed round limit. Points held only by ropes are handled by the frame solver.
     */
    fun solveMembers(
        points: List<Pt>,
        fixed: List<BooleanArray>,
        bars: List<Bar>,
        nodeLoads: List<DoubleArray>,
        uniform: List<Double>,
        pointLoads: List<List<PointLoad>>,
        ea: Double,
        ei: Double,
        maxRounds: Int = BridgeLevels.ROPE_ROUNDS,
    ): RopeSolve {
        val active = BooleanArray(bars.size) { true }
        var frame: Frame.Result? = null
        var order: List<Int> = emptyList()
        for (round in 0 until maxRounds) {
            order = bars.indices.filter { !bars[it].rope || active[it] }
            val r = Frame.solve(
                points, fixed,
                order.map { bars[it] },
                nodeLoads,
                order.map { uniform[it] },
                order.map { pointLoads[it] },
                ea, ei,
            )
            frame = r
            if (r.unstable) break
            var changed = false
            for ((k, bi) in order.withIndex()) {
                if (!bars[bi].rope) continue
                val tension = -r.endForces[k][0]
                if (tension <= BridgeLevels.SLACK_EPS) {
                    active[bi] = false
                    changed = true
                }
            }
            if (!changed) break
        }
        val forces = MutableList<DoubleArray?>(bars.size) { null }
        if (frame != null && !frame.unstable) {
            for ((k, bi) in order.withIndex()) forces[bi] = frame.endForces[k]
        }
        return RopeSolve(frame, active.toList(), forces)
    }

    /** Solves the five pictures and reports the worst outcome. */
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

    /** The index of the piece loaded closest to its limit (largest utilisation; 0 when empty). */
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
}

/** Session codec for v0.5.0: a new storage key, level, turn, passed and every piece with material. */
object BridgeCodec : StateCodec<BridgeState> {
    override val gameId = "bridgeBuilders2"

    override fun encode(state: BridgeState): Json = obj(
        "level" to Json.Num(state.level.toDouble()),
        "passed" to Json.Bool(state.passed),
        "turn" to Json.Num(state.turn.toDouble()),
        "beams" to arr(state.beams.map { b ->
            arr(listOf(
                Json.Num(b.a.x.toDouble()), Json.Num(b.a.y.toDouble()),
                Json.Num(b.b.x.toDouble()), Json.Num(b.b.y.toDouble()),
                Json.Str(b.material.name),
            ))
        }),
    )

    override fun decode(json: Json): BridgeState {
        val o = json as Json.Obj
        val levelIndex = o.int("level")
        require(levelIndex in BridgeLevels.all.indices) { "unknown bridge level $levelIndex" }
        val level = BridgeLevels.level(levelIndex)
        val targets = BridgeRules.snapTargets(level).toSet()
        val beams = o.arr("beams").items.map { item ->
            val arr = (item as Json.Arr).items
            require(arr.size == 5) { "a piece has four coordinates and a material" }
            val v = arr.take(4).map { (it as Json.Num).value.toFloat() }
            val material = runCatching { Material.valueOf((arr[4] as Json.Str).value) }.getOrNull()
            require(material != null) { "unknown material" }
            val beam = Beam.of(Pt(v[0], v[1]), Pt(v[2], v[3]), material!!)
            require(beam.a != beam.b && beam.a in targets && beam.b in targets) { "piece $beam is not on the grid" }
            require(!BridgeRules.blockedSegment(level, beam.a, beam.b)) { "piece $beam crosses blocked space" }
            require(!(material == Material.ROPE && beam.a.y == 0f && beam.b.y == 0f)) { "rope cannot be road" }
            beam
        }
        require(beams.distinct().size == beams.size) { "a piece appears twice" }
        val turn = o.fields["turn"]?.let { (it as Json.Num).value.toInt() } ?: 0
        require(turn in 0..1) { "bridge turn out of range: $turn" }
        val passed = (o.fields["passed"] as? Json.Bool)?.value ?: false
        return BridgeState(levelIndex, beams, turn, passed)
    }
}

/** Seeded search over bridge designs of a level (kept for tests, screenshots and later proofs). */
object BridgeSearch {
    data class Stats(
        val level: Int,
        val complete: Int,
        val passed: Int,
        val broken: Int,
        val collapsed: Int,
        val winners: List<Int>,
    )

    fun winner(levelIndex: Int): BridgeState? = winners(levelIndex, 1).firstOrNull()

    fun winners(levelIndex: Int, max: Int): List<BridgeState> {
        val out = ArrayList<BridgeState>()
        for (st in candidates(levelIndex)) {
            if (BridgeRules.test(st) is TestResult.Passed) {
                out.add(st)
                if (out.size >= max) break
            }
        }
        return out
    }

    fun stats(levelIndex: Int): Stats {
        var complete = 0; var passed = 0; var broken = 0; var collapsed = 0
        val winners = ArrayList<Int>()
        for (st in candidates(levelIndex)) {
            complete++
            when (BridgeRules.test(st)) {
                is TestResult.Passed -> { passed++; winners.add(st.beams.size) }
                is TestResult.Failed -> broken++
                TestResult.Unstable -> collapsed++
            }
        }
        return Stats(levelIndex, complete, passed, broken, collapsed, winners)
    }

    private fun partitions(cells: Int): List<List<Int>> {
        if (cells == 0) return listOf(emptyList())
        val out = ArrayList<List<Int>>()
        for (first in 1..minOf(2, cells)) for (rest in partitions(cells - first)) out.add(listOf(first) + rest)
        return out
    }

    private fun addAll(state: BridgeState, list: List<Triple<Pt, Pt, Material>>): BridgeState? {
        var s = state
        for ((a, b, m) in list) {
            val r = BridgeRules.tryAdd(s, a, b, m, enforceHand = false)
            if (r !is AddResult.Ok) return null
            s = r.state
        }
        return s
    }

    private fun candidates(levelIndex: Int): List<BridgeState> {
        val level = BridgeLevels.level(levelIndex)
        val targets = BridgeRules.snapTargets(level)
        val below = targets.filter { it.y > 0f }.sortedBy { it.y }
        val above = targets.filter { it.y < 0f }.sortedBy { -it.y }
        val anchorsAbove = BridgeRules.anchors(level).filter { it.y < 0f }
        val random = java.util.Random(17L + levelIndex)
        val seen = HashSet<List<Beam>>()
        val out = ArrayList<BridgeState>()
        for (parts in partitions(level.cells)) {
            var road = BridgeState(levelIndex)
            var x = 0
            val joints = ArrayList<Pt>()
            var ok = true
            for (part in parts) {
                val a = Pt(x * BridgeLevels.GRID, 0f)
                val b = Pt((x + part) * BridgeLevels.GRID, 0f)
                val r = BridgeRules.tryAdd(road, a, b, Material.WOOD, enforceHand = false)
                if (r is AddResult.Ok) road = r.state else { ok = false; break }
                if (x > 0) joints.add(a)
                x += part
            }
            if (!ok || !BridgeRules.roadComplete(road)) continue
            val base = ArrayList<List<Triple<Pt, Pt, Material>>>()
            base.add(emptyList())
            // Two diagonals / braces to the nearest supports below (wood).
            base.add(joints.mapNotNull { j ->
                below.minByOrNull { kotlin.math.hypot((it.x - j.x).toDouble(), (it.y - j.y).toDouble()) }
                    ?.takeIf { kotlin.math.hypot((it.x - j.x).toDouble(), (it.y - j.y).toDouble()) <= BridgeLevels.MAX_WOOD }
                    ?.let { Triple(j, it, Material.WOOD) }
            })
            // Row of triangles below: every joint braced down and the feet joined up.
            val feet = joints.mapNotNull { j ->
                below.minByOrNull { kotlin.math.hypot((it.x - j.x).toDouble(), (it.y - j.y).toDouble()) }
                    ?.takeIf { kotlin.math.hypot((it.x - j.x).toDouble(), (it.y - j.y).toDouble()) <= BridgeLevels.MAX_WOOD }
            }
            val rowTri = ArrayList<Triple<Pt, Pt, Material>>()
            joints.forEachIndexed { i, j -> feet.getOrNull(i)?.let { rowTri.add(Triple(j, it, Material.WOOD)) } }
            for (i in 0 until feet.size - 1) if (feet[i] != feet[i + 1]) rowTri.add(Triple(feet[i], feet[i + 1], Material.WOOD))
            base.add(rowTri)
            // Ropes from the towers (or above anchors) down to the road joints.
            if (anchorsAbove.isNotEmpty()) {
                val ropes = ArrayList<Triple<Pt, Pt, Material>>()
                for (j in joints) {
                    val near = anchorsAbove.minByOrNull { kotlin.math.hypot((it.x - j.x).toDouble(), (it.y - j.y).toDouble()) }
                    if (near != null && kotlin.math.hypot((near.x - j.x).toDouble(), (near.y - j.y).toDouble()) <= BridgeLevels.MAX_ROPE) {
                        ropes.add(Triple(near, j, Material.ROPE))
                    }
                }
                base.add(ropes)
                // Ropes from the towers plus a wooden frame above.
                val mix = ArrayList(ropes)
                if (above.isNotEmpty()) {
                    val top = ArrayList<Triple<Pt, Pt, Material>>()
                    for (j in joints) {
                        val near = above.minByOrNull { kotlin.math.hypot((it.x - j.x).toDouble(), (it.y - j.y).toDouble()) }
                        if (near != null && kotlin.math.hypot((near.x - j.x).toDouble(), (near.y - j.y).toDouble()) <= BridgeLevels.MAX_WOOD) {
                            top.add(Triple(j, near, Material.WOOD))
                        }
                    }
                    base.add(mix + top)
                }
            }
            // A wooden frame above the road (works without towers too).
            if (above.isNotEmpty()) {
                val frame = ArrayList<Triple<Pt, Pt, Material>>()
                val tops = ArrayList<Pt>()
                for (j in joints) {
                    val near = above.minByOrNull { kotlin.math.hypot((it.x - j.x).toDouble(), (it.y - j.y).toDouble()) }
                    if (near != null && kotlin.math.hypot((near.x - j.x).toDouble(), (near.y - j.y).toDouble()) <= BridgeLevels.MAX_WOOD) {
                        frame.add(Triple(j, near, Material.WOOD))
                        tops.add(near)
                    }
                }
                for (i in 0 until tops.size - 1) if (tops[i] != tops[i + 1]) frame.add(Triple(tops[i], tops[i + 1], Material.WOOD))
                base.add(frame)
            }
            for (extra in base) {
                val seed = addAll(road, extra) ?: continue
                val variants = ArrayList<BridgeState>()
                variants.add(seed)
                // A few seeded random additions (wood or rope) from existing joints to nearby dots.
                var st = seed
                repeat(70) {
                    val existing = st.beams.flatMap { listOf(it.a, it.b) }.distinct()
                    val a = existing[random.nextInt(existing.size)]
                    val b = targets[random.nextInt(targets.size)]
                    if (a == b) return@repeat
                    val mat = if (random.nextBoolean()) Material.WOOD else Material.ROPE
                    val r = BridgeRules.tryAdd(st, a, b, mat, enforceHand = false)
                    if (r is AddResult.Ok) {
                        st = r.state
                        variants.add(st)
                    }
                }
                for (v in variants) {
                    if (seen.add(v.beams)) out.add(v)
                }
            }
        }
        return out
    }
}
