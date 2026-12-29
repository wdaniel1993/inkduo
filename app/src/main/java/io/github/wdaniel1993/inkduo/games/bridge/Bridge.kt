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
    val bicycle = Vehicle(VehicleKind.BICYCLE, weight = 40f, length = 18f)
    val cart = Vehicle(VehicleKind.CART, weight = 78f, length = 24f)
    val bus = Vehicle(VehicleKind.BUS, weight = 160f, length = 46f)
    val elephant = Vehicle(VehicleKind.ELEPHANT, weight = 200f, length = 16f)

    fun of(kind: VehicleKind): Vehicle = when (kind) {
        VehicleKind.ON_FOOT -> foot
        VehicleKind.BICYCLE -> bicycle
        VehicleKind.CART -> cart
        VehicleKind.BUS -> bus
        VehicleKind.ELEPHANT -> elephant
    }
}

/** Progress of one bridge: the pieces laid so far. Both players build together, no turns. */
data class BridgeState(
    val level: Int,
    val beams: List<Beam> = emptyList(),
    /** Kept for old session files only; free building has no turns and never changes it. */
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
    /** Whether the cliffs below the road have anchors. Bridge 4 anchors only at the cliff tops. */
    val belowAnchors: Boolean = true,
    /** Whether the right cliff has the below-road anchors too (bridge 5: the left cliff only). */
    val rightAnchors: Boolean = true,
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

    /** Dead weight per unit of wood; ropes are light. */
    const val WEIGHT_PER_UNIT = 0.06

    /** Rope iterations: solve, switch off ropes under pressure, solve again. */
    const val ROPE_ROUNDS = 16
    const val SLACK_EPS = 1e-12

    private val belowAll = Block(-1e4f, 1e-3f, 1e4f, 1e4f)
    private val aboveAll = Block(-1e4f, -1e4f, 1e4f, -1e-3f)

    /**
     * Bridges of v0.5.0 (8 to 10 follow):
     * 1 wood below, easy; 2 rope from towers, easy; 3 boat below, build only above;
     * 4 overhanging rock, build only below; 5 anchors on the left cliff only;
     * 6 boat in the middle (below dots only near the cliffs, one row above the road);
     * 7 rock hanging over the middle of a 6-cell gap (no dots above the middle two cells).
     */
    val all: List<BridgeLevel> = listOf(
        BridgeLevel(0, cells = 5, depthCells = 2, aboveCells = 0, ink = 850f, towers = false, vehicle = VehicleKind.ON_FOOT, bonus = VehicleKind.BICYCLE, inkTarget = 120f),
        BridgeLevel(1, cells = 6, depthCells = 2, aboveCells = 2, ink = 850f, towers = true, vehicle = VehicleKind.BICYCLE, bonus = VehicleKind.CART, inkTarget = 80f),
        BridgeLevel(2, cells = 4, depthCells = 2, aboveCells = 2, ink = 650f, towers = false, blocks = listOf(belowAll), vehicle = VehicleKind.CART, bonus = VehicleKind.BUS, inkTarget = 60f, belowAnchors = false),
        BridgeLevel(3, cells = 4, depthCells = 2, aboveCells = 2, ink = 650f, towers = false, blocks = listOf(aboveAll), vehicle = VehicleKind.CART, bonus = VehicleKind.BUS, inkTarget = 60f, belowAnchors = false),
        BridgeLevel(4, cells = 5, depthCells = 1, aboveCells = 0, ink = 1000f, towers = false, vehicle = VehicleKind.CART, bonus = VehicleKind.BUS, inkTarget = 130f, rightAnchors = false),
        BridgeLevel(5, cells = 5, depthCells = 2, aboveCells = 1, ink = 1000f, towers = false, blocks = listOf(Block(75f, 1e-3f, 175f, 1e4f)), vehicle = VehicleKind.CART, bonus = VehicleKind.BUS, inkTarget = 130f),
        BridgeLevel(6, cells = 6, depthCells = 1, aboveCells = 2, ink = 1400f, towers = false, blocks = listOf(Block(100f, -1e4f, 200f, -1e-3f)), vehicle = VehicleKind.CART, bonus = VehicleKind.BUS, inkTarget = 90f),
    )

    fun level(index: Int): BridgeLevel = all[index.coerceIn(0, all.lastIndex)]

    /** The five picture progress values: start, quarter, half, three quarters, across. */
    val pictureFractions: List<Float> = listOf(0f, 0.25f, 0.5f, 0.75f, 1f)
}

sealed class AddResult {
    data class Ok(val state: BridgeState) : AddResult()
    data class Refused(val reason: Reason) : AddResult()
    enum class Reason { NOT_A_POINT, SAME_POINT, DUPLICATE, OVERLAP, TOO_LONG, NO_INK, WRONG_MATERIAL, NOT_ROAD, ROPE_UNSUPPORTED, BLOCKED, SAME_CLIFF }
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

    /**
     * Anchors on the cliffs. Tower bridges have only the tower top (aboveCells rows above the road)
     * and the road ends as anchors: wood (max 112) cannot reach the tower top, only a rope can.
     * Other bridges anchor at the road and below it.
     */
    fun anchors(level: BridgeLevel): List<Pt> {
        val out = ArrayList<Pt>()
        if (level.towers && level.aboveCells > 0) {
            val top = -level.aboveCells * BridgeLevels.GRID
            for (p in listOf(Pt(0f, 0f), Pt(level.gap, 0f), Pt(0f, top), Pt(level.gap, top))) {
                if (!blockedPoint(level, p)) out.add(p)
            }
            return out
        }
        val rows = if (level.belowAnchors) 0..level.depthCells else 0..0
        val rightRows = if (level.belowAnchors && level.rightAnchors) 0..level.depthCells else 0..0
        for (x in listOf(0f, level.gap)) {
            val side = if (x == 0f) rows else rightRows
            for (row in side) {
                val p = Pt(x, row * BridgeLevels.GRID)
                if (!blockedPoint(level, p)) out.add(p)
            }
        }
        return out
    }

    /**
     * The light grid across the gap. Tower bridges have the tower-top row and the road joints,
     * nothing in between and nothing below: wood cannot ladder up, ropes reach the top row.
     * Other bridges have the rows above, the road and the rows below (minus blocked space).
     */
    fun grid(level: BridgeLevel): List<Pt> {
        val out = ArrayList<Pt>()
        val rows: List<Int> = if (level.towers && level.aboveCells > 0) {
            listOf(-level.aboveCells, 0)
        } else {
            (-level.aboveCells..level.depthCells).toList()
        }
        for (row in rows) {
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

    /** Both ends are anchors on the same cliff (a beam flat on the cliff wall would clamp the road). */
    fun sameCliffAnchors(level: BridgeLevel, a: Pt, b: Pt): Boolean {
        if (a.x != b.x) return false
        if (a.x != 0f && a.x != level.gap) return false
        val anchors = anchors(level)
        return a in anchors && b in anchors
    }

    fun snap(level: BridgeLevel, p: Pt): Pt? = snapTargets(level).minByOrNull { hypot(it.x - p.x, it.y - p.y) }
        ?.takeIf { hypot(it.x - p.x, it.y - p.y) <= BridgeLevels.SNAP }

    /** Materials both players may pick freely: wood everywhere, rope from bridge 2 on. */
    fun materialsForLevel(levelIndex: Int): List<Material> =
        if (levelIndex == 0) listOf(Material.WOOD) else listOf(Material.WOOD, Material.ROPE)

    fun onFootHalfWeight(): Double = Vehicles.foot.weight / 2.0

    fun maxLength(material: Material): Float = if (material == Material.ROPE) BridgeLevels.MAX_ROPE else BridgeLevels.MAX_WOOD

    fun cost(beam: Beam): Float = beam.length * (if (beam.material == Material.ROPE) 0.5f else 1f)

    fun usedInk(state: BridgeState): Float = state.beams.sumOf { cost(it).toDouble() }.toFloat()

    fun inkLeft(state: BridgeState): Float = (level(state).ink - usedInk(state)).coerceAtLeast(0f)

    fun inkStar(state: BridgeState): Boolean {
        val target = level(state).inkTarget
        return target <= 0f || inkLeft(state) + 1e-3f >= target
    }

    /**
     * Two dots where one good piece fits. On the pinned all-star route it marks the first missing
     * piece of that design (current hand preferred). If the players built a different way, or a
     * test failed, it marks a legal missing piece reinforcing the broken/weakest beam's ends.
     */
    /** True when a new piece would lie on top of an existing piece (same line, overlapping length). */
    fun overlapsExisting(state: BridgeState, a: Pt, b: Pt): Boolean = state.beams.any { overlaps(it, a, b) }

    /** True when a piece on [a]-[b] would overlap [e] (same line, overlapping length). */
    fun overlaps(e: Beam, a: Pt, b: Pt): Boolean {
        val dx = b.x - a.x; val dy = b.y - a.y
        val ex = e.b.x - e.a.x; val ey = e.b.y - e.a.y
        val cross = dx * ey - dy * ex
        if (kotlin.math.abs(cross) > 1e-3f) return false
        val cross1 = (e.a.x - a.x) * dy - (e.a.y - a.y) * dx
        val cross2 = (e.b.x - a.x) * dy - (e.b.y - a.y) * dx
        if (kotlin.math.abs(cross1) > 1e-2f || kotlin.math.abs(cross2) > 1e-2f) return false
        val len2 = dx * dx + dy * dy
        if (len2 < 1e-6f) return false
        val t1 = (e.a.x - a.x) * dx + (e.a.y - a.y) * dy
        val t2 = (e.b.x - a.x) * dx + (e.b.y - a.y) * dy
        val lo = minOf(t1, t2); val hi = maxOf(t1, t2)
        return hi > 1e-3f && lo < len2 - 1e-3f
    }

    /** True when [piece] lies on [design] (same material, collinear and inside its ends). */
    private fun pieceWithin(piece: Beam, design: Beam): Boolean {
        if (piece.material != design.material) return false
        val dx = design.b.x - design.a.x
        val dy = design.b.y - design.a.y
        val len2 = dx * dx + dy * dy
        if (len2 < 1e-6f) return false
        fun inside(p: Pt): Boolean {
            val cross = (p.x - design.a.x) * dy - (p.y - design.a.y) * dx
            if (abs(cross) > 1e-2f * kotlin.math.sqrt(len2)) return false
            val t = ((p.x - design.a.x) * dx + (p.y - design.a.y) * dy) / len2
            return t >= -1e-3f && t <= 1f + 1e-3f
        }
        return inside(piece.a) && inside(piece.b)
    }

    /**
     * The first uncovered part of [design], or null when the pieces already cover all of it.
     * A long pinned wooden piece counts as covered by two short 50-unit pieces on the same line.
     */
    private fun uncoveredGap(state: BridgeState, design: Beam): Pair<Pt, Pt>? {
        val dx = design.b.x - design.a.x
        val dy = design.b.y - design.a.y
        val len2 = dx * dx + dy * dy
        if (len2 < 1e-6f) return null
        data class Iv(val t0: Float, val p0: Pt, val t1: Float, val p1: Pt)
        val ivs = ArrayList<Iv>()
        for (e in state.beams) {
            if (e.material != design.material) continue
            val crossA = (e.a.x - design.a.x) * dy - (e.a.y - design.a.y) * dx
            val crossB = (e.b.x - design.a.x) * dy - (e.b.y - design.a.y) * dx
            val tol = 1e-2f * kotlin.math.sqrt(len2)
            if (abs(crossA) > tol || abs(crossB) > tol) continue
            val ta = ((e.a.x - design.a.x) * dx + (e.a.y - design.a.y) * dy) / len2
            val tb = ((e.b.x - design.a.x) * dx + (e.b.y - design.a.y) * dy) / len2
            val pa = if (ta <= tb) e.a else e.b
            val pb = if (ta <= tb) e.b else e.a
            val loT = maxOf(0f, minOf(ta, tb))
            val hiT = minOf(1f, maxOf(ta, tb))
            if (hiT <= loT + 1e-4f) continue
            val loP = if (loT <= 1e-4f) design.a else pa
            val hiP = if (hiT >= 1f - 1e-4f) design.b else pb
            ivs.add(Iv(loT, loP, hiT, hiP))
        }
        ivs.sortBy { it.t0 }
        var cursor = 0f
        var cursorPt = design.a
        for (iv in ivs) {
            if (iv.t1 <= cursor + 1e-4f) continue
            if (iv.t0 > cursor + 1e-4f) return cursorPt to iv.p0
            if (iv.t1 > cursor) {
                cursor = iv.t1
                cursorPt = iv.p1
            }
        }
        return if (cursor < 1f - 1e-4f) cursorPt to design.b else null
    }

    fun hintPair(state: BridgeState, broken: List<Int> = emptyList(), weakest: Int = -1): Pair<Pt, Pt>? {
        val level = level(state)
        val design = BridgeSolutions.allStar(state.level)
        fun placeable(a: Pt, b: Pt, m: Material): Boolean =
            tryAdd(state, a, b, m) is AddResult.Ok

        if (design != null) {
            // Still on the pinned route: every placed piece lies on a piece of that design.
            // A pinned long piece may be built from shorter pieces (one long stroke makes 50s).
            val onRoute = state.beams.all { b -> design.any { d -> pieceWithin(b, d) } }
            if (onRoute) {
                data class Missing(val material: Material, val a: Pt, val b: Pt)
                val missing = design.mapNotNull { d ->
                    uncoveredGap(state, d)?.let { (a, b) -> Missing(d.material, a, b) }
                }
                val options = missing.filter {
                    it.material in materialsForLevel(state.level) && placeable(it.a, it.b, it.material)
                }.sortedBy { if (it.material == Material.WOOD) 0 else 1 }
                val pick = options.firstOrNull()
                if (pick != null) return pick.a to pick.b
            }
        }
        // Different route or failed test: reinforce the broken/weakest spot with a legal piece.
        val spotIdx = when {
            broken.isNotEmpty() -> broken
            weakest >= 0 -> listOf(weakest)
            else -> emptyList()
        }
        val spotPoints = state.beams.filterIndexed { i, _ -> i in spotIdx }.flatMap { listOf(it.a, it.b) }.toSet()
        val anchors = anchors(level).toSet()
        val statePoints = state.beams.flatMap { listOf(it.a, it.b) }.toSet()
        val targets = snapTargets(level)
        data class Cand(val a: Pt, val b: Pt, val material: Material, val score: Int)
        val cands = ArrayList<Cand>()
        for (i in targets.indices) for (j in i + 1 until targets.size) {
            val a = targets[i]; val b = targets[j]
            if (overlapsExisting(state, a, b)) continue
            for (m in materialsForLevel(state.level)) {
                if (!placeable(a, b, m)) continue
                if (spotPoints.isNotEmpty() && a !in spotPoints && b !in spotPoints) continue
                val touchesSpot = (a in spotPoints || b in spotPoints)
                val meetsExisting = (a in statePoints || b in statePoints || a in anchors || b in anchors)
                if (spotPoints.isEmpty() && !meetsExisting) continue
                var score = if (m == Material.WOOD) 2 else 0
                if (touchesSpot) score += 100
                if (a in anchors || b in anchors) score += 10
                if (a in statePoints || b in statePoints) score += 5
                cands.add(Cand(a, b, m, score))
            }
        }
        val best = cands.maxByOrNull { it.score } ?: return null
        return best.a to best.b
    }

    /** True when [p] lies on the segment [beam] (including its ends), with a small tolerance. */
    private fun pointOnBeam(p: Pt, beam: Beam): Boolean {
        val dx = beam.b.x - beam.a.x
        val dy = beam.b.y - beam.a.y
        val len2 = dx * dx + dy * dy
        if (len2 < 1e-9f) return p == beam.a
        val cross = (p.x - beam.a.x) * dy - (p.y - beam.a.y) * dx
        if (abs(cross) > 1e-2f * kotlin.math.sqrt(len2)) return false
        val t = ((p.x - beam.a.x) * dx + (p.y - beam.a.y) * dy) / len2
        return t >= -1e-3f && t <= 1f + 1e-3f
    }

    /** A rope end needs an anchor/tower or a point where wood ends or passes. */
    fun woodSupports(state: BridgeState, p: Pt): Boolean {
        if (p in anchors(level(state))) return true
        return state.beams.any { it.material == Material.WOOD && pointOnBeam(p, it) }
    }

    fun ropeSupported(state: BridgeState, from: Pt, to: Pt): Boolean =
        woodSupports(state, from) && woodSupports(state, to)

    fun allRopesSupported(state: BridgeState): Boolean =
        state.beams.filter { it.material == Material.ROPE }.all { ropeSupported(state, it.a, it.b) }

    fun tryAdd(
        state: BridgeState,
        from: Pt,
        to: Pt,
        material: Material = Material.WOOD,
        enforceRopeSupport: Boolean = true,
    ): AddResult {
        if (from == to) return AddResult.Refused(AddResult.Reason.SAME_POINT)
        val level = level(state)
        val targets = snapTargets(level)
        if (from !in targets || to !in targets) return AddResult.Refused(AddResult.Reason.NOT_A_POINT)
        if (sameCliffAnchors(level, from, to)) return AddResult.Refused(AddResult.Reason.SAME_CLIFF)
        if (blockedPoint(level, from) || blockedPoint(level, to) || blockedSegment(level, from, to)) {
            return AddResult.Refused(AddResult.Reason.BLOCKED)
        }
        if (material == Material.ROPE && from.y == 0f && to.y == 0f) {
            return AddResult.Refused(AddResult.Reason.NOT_ROAD)
        }
        if (material !in materialsForLevel(state.level)) return AddResult.Refused(AddResult.Reason.WRONG_MATERIAL)
        if (material == Material.ROPE && enforceRopeSupport && !ropeSupported(state, from, to)) {
            return AddResult.Refused(AddResult.Reason.ROPE_UNSUPPORTED)
        }
        val beam = Beam.of(from, to, material)
        if (state.beams.any { it.a == beam.a && it.b == beam.b }) {
            return AddResult.Refused(AddResult.Reason.DUPLICATE)
        }
        if (material == Material.WOOD && state.beams.any { overlaps(it, from, to) }) {
            return AddResult.Refused(AddResult.Reason.OVERLAP)
        }
        if (beam.length > maxLength(material) + 1e-3f) return AddResult.Refused(AddResult.Reason.TOO_LONG)
        if (cost(beam) > inkLeft(state) + 1e-3f) return AddResult.Refused(AddResult.Reason.NO_INK)
        return AddResult.Ok(state.copy(beams = state.beams + beam))
    }

    /**
     * One stroke can lay every beam along a line of dots at once (the whole road in one go).
     * Existing beams on the same line are left as they are; if any new beam is refused (not
     * enough ink for the whole stroke included) nothing is built.
     */
    fun tryAddLine(state: BridgeState, points: List<Pt>, material: Material): AddResult {
        if (points.size < 2) return AddResult.Refused(AddResult.Reason.SAME_POINT)
        var cur = state
        var added = 0
        for (i in 0 until points.size - 1) {
            val a = points[i]
            val b = points[i + 1]
            if (a == b) continue
            val beam = Beam.of(a, b, material)
            if (cur.beams.any { it.a == beam.a && it.b == beam.b }) continue
            when (val r = tryAdd(cur, a, b, material)) {
                is AddResult.Ok -> { cur = r.state; added++ }
                is AddResult.Refused -> return r
            }
        }
        return if (added == 0) AddResult.Refused(AddResult.Reason.DUPLICATE) else AddResult.Ok(cur)
    }

    /** A point as the painter draws it: moved by the picture's clamped sag. */
    fun drawnPoint(picture: Picture?, p: Pt): Pt {
        if (picture == null) return p
        val i = picture.nodes.indexOf(p)
        if (i < 0) return p
        val d = clampedSag(picture.displacement[i])
        return Pt(p.x + d.x, p.y + d.y)
    }

    /** Drawn bending is exaggerated four times; still capped at the sag limit so nothing leaves the board. */
    const val DRAW_SAG_SCALE = 4f

    /** A drawn displacement: 4x the computed bending, clamped to the sag limit. */
    fun clampedSag(d: Pt): Pt {
        val sx = d.x * DRAW_SAG_SCALE
        val sy = d.y * DRAW_SAG_SCALE
        val len = hypot(sx.toDouble(), sy.toDouble())
        if (len <= BridgeLevels.SAG_LIMIT) return Pt(sx, sy)
        val k = BridgeLevels.SAG_LIMIT / len
        return Pt((sx * k).toFloat(), (sy * k).toFloat())
    }

    /** Smooth road curve at world x: cubic Hermite through the displaced road dots. */
    fun roadSagAt(picture: Picture?, x: Float): Float {
        if (picture == null) return 0f
        val xs = ArrayList<Float>()
        val ys = ArrayList<Float>()
        for (i in picture.nodes.indices) {
            if (picture.nodes[i].y != 0f) continue
            xs.add(picture.nodes[i].x)
            ys.add(clampedSag(picture.displacement.getOrElse(i) { Pt(0f, 0f) }).y)
        }
        if (xs.isEmpty()) return 0f
        val order = xs.indices.sortedBy { xs[it] }
        val sx = order.map { xs[it] }.toFloatArray()
        val sy = order.map { ys[it] }.toFloatArray()
        if (x <= sx.first()) return sy.first()
        if (x >= sx.last()) return sy.last()
        var i = 0
        while (i < sx.size - 2 && x > sx[i + 1]) i++
        val x0 = sx[i]; val x1 = sx[i + 1]
        val y0 = sy[i]; val y1 = sy[i + 1]
        val h = x1 - x0
        if (h < 1e-6f) return y0
        val m0 = if (i > 0) (y1 - sy[i - 1]) / (x1 - sx[i - 1]) else (y1 - y0) / h
        val m1 = if (i + 2 < sx.size) (sy[i + 2] - y0) / (sx[i + 2] - x0) else (y1 - y0) / h
        val t = (x - x0) / h
        val t2 = t * t
        val t3 = t2 * t
        val y = (2 * t3 - 3 * t2 + 1) * y0 + (t3 - 2 * t2 + t) * h * m0 +
            (-2 * t3 + 3 * t2) * y1 + (t3 - t2) * h * m1
        return y.coerceIn(-BridgeLevels.SAG_LIMIT, BridgeLevels.SAG_LIMIT)
    }

    /** Horizontal drawn shift of the smooth road at world x (cubic Hermite, 4x clamped). */
    fun roadDxAt(picture: Picture?, x: Float): Float {
        if (picture == null) return 0f
        val xs = ArrayList<Float>()
        val ds = ArrayList<Float>()
        for (i in picture.nodes.indices) {
            if (picture.nodes[i].y != 0f) continue
            xs.add(picture.nodes[i].x)
            ds.add(clampedSag(picture.displacement.getOrElse(i) { Pt(0f, 0f) }).x)
        }
        if (xs.isEmpty()) return 0f
        val order = xs.indices.sortedBy { xs[it] }
        val sx = order.map { xs[it] }.toFloatArray()
        val sd = order.map { ds[it] }.toFloatArray()
        if (x <= sx.first()) return sd.first()
        if (x >= sx.last()) return sd.last()
        var i = 0
        while (i < sx.size - 2 && x > sx[i + 1]) i++
        val x0 = sx[i]; val x1 = sx[i + 1]
        val y0 = sd[i]; val y1 = sd[i + 1]
        val h = x1 - x0
        if (h < 1e-6f) return y0
        val m0 = if (i > 0) (y1 - sd[i - 1]) / (x1 - sx[i - 1]) else (y1 - y0) / h
        val m1 = if (i + 2 < sx.size) (sd[i + 2] - y0) / (sx[i + 2] - x0) else (y1 - y0) / h
        val t = (x - x0) / h
        val t2 = t * t
        val t3 = t2 * t
        val d = (2 * t3 - 3 * t2 + 1) * y0 + (t3 - 2 * t2 + t) * h * m0 +
            (-2 * t3 + 3 * t2) * y1 + (t3 - t2) * h * m1
        return d.coerceIn(-BridgeLevels.SAG_LIMIT, BridgeLevels.SAG_LIMIT)
    }

    /** Points along a road beam following the smooth displaced road; other beams stay straight. */
    fun roadCurve(picture: Picture?, a: Pt, b: Pt, steps: Int = 8): List<Pt> {
        if (picture == null) return listOf(a, b)
        if (a.y != 0f || b.y != 0f) return listOf(drawnPoint(picture, a), drawnPoint(picture, b))
        val out = ArrayList<Pt>(steps + 1)
        for (k in 0..steps) {
            val t = k.toFloat() / steps
            val x = a.x + (b.x - a.x) * t
            out.add(Pt(x + roadDxAt(picture, x), roadSagAt(picture, x)))
        }
        return out
    }

    fun remove(state: BridgeState, index: Int): BridgeState = removeAll(state, setOf(index))

    /** Removes the chosen pieces and every rope that loses its hold, in one undo step. */
    fun removeAll(state: BridgeState, indices: Set<Int>): BridgeState {
        if (indices.isEmpty()) return state
        var beams = state.beams.filterIndexed { i, _ -> i !in indices }
        while (true) {
            val cur = state.copy(beams = beams)
            val keep = beams.filter { it.material != Material.ROPE || ropeSupported(cur, it.a, it.b) }
            if (keep.size == beams.size) break
            beams = keep
        }
        return state.copy(beams = beams)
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

    /** The five still pictures of a vehicle crossing (default: the bridge's main vehicle). */
    fun pictures(state: BridgeState, kind: VehicleKind = level(state).vehicle): List<Picture> {
        val level = level(state)
        val vehicle = Vehicles.of(kind)
        val out = ArrayList<Picture>()
        if (vehicle.kind == VehicleKind.ON_FOOT) {
            for ((i, frac) in BridgeLevels.pictureFractions.withIndex()) {
                val centre = frac * level.gap
                val fox: Float
                val owl: Float
                if (i == 0) { fox = 0f; owl = 0f }
                else if (i == 4) { fox = level.gap; owl = level.gap }
                else {
                    fox = (centre - vehicle.length / 2).toFloat()
                    owl = (centre + vehicle.length / 2).toFloat()
                }
                // One weight value per vehicle: the two on foot share Vehicles.foot.weight (24).
                val halfWeight = if (kind == VehicleKind.ON_FOOT) onFootHalfWeight() else vehicle.weight / 2.0
                val loads = listOf(fox to halfWeight, owl to halfWeight)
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
        if (frame == null || frame.unstable || !solved.converged) {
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

    /** Result of the rope rounds: final frame, which bars stayed active, forces, and whether it settled. */
    data class RopeSolve(
        val result: Frame.Result?,
        val active: List<Boolean>,
        val endForces: List<DoubleArray?>,
        val converged: Boolean = false,
        val rounds: List<List<Boolean>> = emptyList(),
    )

    /**
     * Solve, switch off ropes under pressure (no tension), switch a slack rope back on when its
     * ends moved apart after another rope dropped out, solve again until nothing changes, with a
     * fixed round limit. If the limit is reached while something still changes, [converged] is
     * false and callers must never report the old forces as a pass.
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
        var converged = false
        val history = ArrayList<List<Boolean>>()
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
            if (r.unstable) {
                history.add(active.toList())
                break
            }
            // A rope switched off in this round is only eligible to come back next round.
            val activeAtRoundStart = active.copyOf()
            var changed = false
            for ((k, bi) in order.withIndex()) {
                if (!bars[bi].rope) continue
                val tension = -r.endForces[k][0]
                if (tension <= BridgeLevels.SLACK_EPS) {
                    active[bi] = false
                    changed = true
                }
            }
            // A slack rope never stays off for good: if its ends moved apart beyond its rest
            // length after other ropes changed, it pulls again in the next round.
            for (bi in bars.indices) {
                if (!bars[bi].rope || active[bi] || activeAtRoundStart[bi]) continue
                val bar = bars[bi]
                val pa = points[bar.a]
                val pb = points[bar.b]
                val rest = hypot((pb.x - pa.x).toDouble(), (pb.y - pa.y).toDouble())
                val nx = (pb.x + r.dx(bar.b)) - (pa.x + r.dx(bar.a))
                val ny = (pb.y + r.dy(bar.b)) - (pa.y + r.dy(bar.a))
                val now = hypot(nx, ny)
                if (now > rest + maxOf(1e-6, rest * 1e-6)) {
                    active[bi] = true
                    changed = true
                }
            }
            history.add(active.toList())
            if (!changed) {
                converged = true
                break
            }
        }
        val forces = MutableList<DoubleArray?>(bars.size) { null }
        if (frame != null && !frame.unstable) {
            for ((k, bi) in order.withIndex()) forces[bi] = frame.endForces[k]
        }
        return RopeSolve(frame, active.toList(), forces, converged, history)
    }

    /** Solves the five pictures and reports the worst outcome. */
    fun test(state: BridgeState, kind: VehicleKind = level(state).vehicle): TestResult {
        val pics = pictures(state, kind)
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
        var st = BridgeState(levelIndex, emptyList(), 0, false)
        val parsed = ArrayList<Beam>()
        for (item in o.arr("beams").items) {
            val arr = (item as Json.Arr).items
            require(arr.size == 5) { "a piece has four coordinates and a material" }
            val v = arr.take(4).map { (it as Json.Num).value.toFloat() }
            val material = runCatching { Material.valueOf((arr[4] as Json.Str).value) }.getOrNull()
            require(material != null) { "unknown material" }
            require(material in BridgeRules.materialsForLevel(levelIndex)) { "material $material is not used on bridge ${levelIndex + 1}" }
            val beam = Beam.of(Pt(v[0], v[1]), Pt(v[2], v[3]), material!!)
            require(beam.a != beam.b && beam.a in targets && beam.b in targets) { "piece $beam is not on the grid" }
            parsed.add(beam)
        }
        // Wood first so a saved rope may rely on a wood piece stored after it; every piece
        // still goes through the game rules, including the rope-hold rule.
        for (beam in parsed.sortedBy { it.material.ordinal }) {
            val r = BridgeRules.tryAdd(st, beam.a, beam.b, beam.material)
            require(r is AddResult.Ok) { "piece $beam is not legal: $r" }
            st = r.state
        }
        val passed = (o.fields["passed"] as? Json.Bool)?.value ?: false
        return st.copy(passed = passed)
    }

}

/** Seeded search over bridge designs of a level (tests, screenshots and the proofs). */
object BridgeSearch {
    data class Stats(
        val level: Int,
        val complete: Int,
        val passed: Int,
        val broken: Int,
        val collapsed: Int,
        val inkStar: Int,
        val winners: List<Int>,
        val woodOnly: Stats? = null,
        /** Passing designs made of rope only (never allowed) and of at least two wood and two rope pieces. */
        val ropeOnly: Int = 0,
        val mixed: Int = 0,
        /** Passing designs that reach the ink star and use at least one rope. */
        val inkStarRope: Int = 0,
    )

    fun inkStar(state: BridgeState): Boolean = BridgeRules.inkStar(state)

    fun available(levelIndex: Int): Set<Material> = BridgeRules.materialsForLevel(levelIndex).toSet()

    fun winner(levelIndex: Int, materials: Set<Material> = available(levelIndex)): BridgeState? =
        winners(levelIndex, 1, materials).firstOrNull()

    fun winners(levelIndex: Int, max: Int, materials: Set<Material> = available(levelIndex)): List<BridgeState> {
        val out = ArrayList<BridgeState>()
        for (st in candidates(levelIndex, materials)) {
            if (BridgeRules.test(st) is TestResult.Passed) {
                out.add(st)
                if (out.size >= max) break
            }
        }
        return out
    }

    fun stats(levelIndex: Int, withWoodOnly: Boolean = true): Stats =
        computeStats(levelIndex, available(levelIndex), withWoodOnly && available(levelIndex).size > 1)

    private fun computeStats(levelIndex: Int, materials: Set<Material>, withWoodOnly: Boolean): Stats {
        var complete = 0; var passed = 0; var broken = 0; var collapsed = 0; var inkStar = 0
        var ropeOnly = 0; var mixed = 0; var inkStarRope = 0
        val winners = ArrayList<Int>()
        for (st in candidates(levelIndex, materials)) {
            complete++
            when (BridgeRules.test(st)) {
                is TestResult.Passed -> {
                    passed++; winners.add(st.beams.size)
                    if (inkStar(st)) {
                        inkStar++
                        if (st.beams.any { it.material == Material.ROPE }) inkStarRope++
                    }
                    if (st.beams.all { it.material == Material.ROPE }) ropeOnly++
                    if (st.beams.count { it.material == Material.WOOD } >= 2 && st.beams.count { it.material == Material.ROPE } >= 2) mixed++
                }
                is TestResult.Failed -> broken++
                TestResult.Unstable -> collapsed++
            }
        }
        val wood = if (withWoodOnly) computeStats(levelIndex, setOf(Material.WOOD), false) else null
        return Stats(levelIndex, complete, passed, broken, collapsed, inkStar, winners, wood, ropeOnly, mixed, inkStarRope)
    }

    enum class Recipe(val label: String) {
        TWO_DIAGONALS_BELOW("two diagonals below"),
        ROW_TRIANGLES_BELOW("row of triangles below"),
        ROPES_FROM_TOWERS("ropes from the towers"),
        WOODEN_FRAME_ABOVE("wooden frame above"),
    }

    /**
     * The four recipe tricks: a fixed road deck (2-cell wood beams) plus the trick's supports.
     * Returns null when the level's space or materials do not allow the trick at all.
     */
    fun recipeState(levelIndex: Int, recipe: Recipe): BridgeState? {
        val level = BridgeLevels.level(levelIndex)
        val targets = snapTargetsOf(level)
        var road = BridgeState(levelIndex)
        var x = 0
        val joints = ArrayList<Pt>()
        while (x < level.cells) {
            val part = minOf(2, level.cells - x)
            val a = Pt(x * BridgeLevels.GRID, 0f)
            val b = Pt((x + part) * BridgeLevels.GRID, 0f)
            val r = BridgeRules.tryAdd(road, a, b, Material.WOOD)
            if (r !is AddResult.Ok) return null
            road = r.state
            x += part
            if (x < level.cells) joints.add(b)
        }
        val extras = ArrayList<Triple<Pt, Pt, Material>>()
        when (recipe) {
            Recipe.TWO_DIAGONALS_BELOW -> {
                val cliffAnchors = BridgeRules.anchors(level).filter { it.y > 0f }
                if (cliffAnchors.isEmpty() || joints.isEmpty()) return null
                val left = cliffAnchors.filter { it.x == 0f }.minByOrNull { it.y } ?: return null
                val right = cliffAnchors.filter { it.x == level.gap }.minByOrNull { it.y } ?: return null
                extras.add(Triple(left, joints.first(), Material.WOOD))
                extras.add(Triple(right, joints.last(), Material.WOOD))
            }
            Recipe.ROW_TRIANGLES_BELOW -> {
                val below = targets.filter { it.y > 0f }
                val left = below.filter { it.x == 0f }.minByOrNull { it.y }
                val right = below.filter { it.x == level.gap }.minByOrNull { it.y }
                val feet = ArrayList<Pt>()
                for (j in joints) {
                    val foot = below.filter { kotlin.math.abs(it.x - j.x) < 1e-3f }.minByOrNull { it.y }
                        ?: ((if (j.x < level.gap / 2) left else right) ?: continue)
                    if (kotlin.math.hypot((foot.x - j.x).toDouble(), (foot.y - j.y).toDouble()) > BridgeLevels.MAX_WOOD) return null
                    extras.add(Triple(j, foot, Material.WOOD))
                    feet.add(foot)
                }
                if (feet.isEmpty()) return null
                for (i in 0 until feet.size - 1) {
                    if (kotlin.math.hypot((feet[i].x - feet[i + 1].x).toDouble(), (feet[i].y - feet[i + 1].y).toDouble()) <= BridgeLevels.MAX_WOOD) {
                        extras.add(Triple(feet[i], feet[i + 1], Material.WOOD))
                    }
                }
                for (i in 0 until feet.size - 1) {
                    val j = joints.getOrNull(i + 1) ?: continue
                    if (feet[i] != j && kotlin.math.hypot((feet[i].x - j.x).toDouble(), (feet[i].y - j.y).toDouble()) <= BridgeLevels.MAX_WOOD) {
                        extras.add(Triple(feet[i], j, Material.WOOD))
                    }
                }
            }
            Recipe.ROPES_FROM_TOWERS -> {
                val towerAnchors = BridgeRules.anchors(level).filter { it.y < 0f }
                if (towerAnchors.isEmpty()) return null
                val roadPoints = (1 until level.cells).map { Pt(it * BridgeLevels.GRID, 0f) }
                var added = 0
                for (t in towerAnchors) {
                    val near = roadPoints.minByOrNull { kotlin.math.hypot((it.x - t.x).toDouble(), (it.y - t.y).toDouble()) } ?: continue
                    if (kotlin.math.hypot((near.x - t.x).toDouble(), (near.y - t.y).toDouble()) <= BridgeLevels.MAX_ROPE) {
                        extras.add(Triple(t, near, Material.ROPE))
                        added++
                    }
                }
                if (added == 0) return null
            }
            Recipe.WOODEN_FRAME_ABOVE -> {
                val above = targets.filter { it.y < 0f }
                if (above.isEmpty()) return null
                // Flat wooden frame over the road on the first row above it, anchored at the cliffs.
                val frameNodes = ArrayList<Pt>()
                for (c in 1 until level.cells) {
                    val x = c * BridgeLevels.GRID
                    val pick = above.filter { kotlin.math.abs(it.x - x) < 1e-3f }.minByOrNull { kotlin.math.abs(it.y + BridgeLevels.GRID) } ?: continue
                    frameNodes.add(pick)
                }
                if (frameNodes.isEmpty()) return null
                var prev = Pt(0f, 0f)
                for (n in frameNodes + Pt(level.gap, 0f)) {
                    if (kotlin.math.hypot((prev.x - n.x).toDouble(), (prev.y - n.y).toDouble()) > BridgeLevels.MAX_WOOD) return null
                    extras.add(Triple(prev, n, Material.WOOD))
                    prev = n
                }
                // Hang the road from the frame: ropes where rope is a hand (bridge 3), else wood posts.
                val hangMaterial = if (Material.ROPE in BridgeSearch.available(levelIndex)) Material.ROPE else Material.WOOD
                for (c in 1 until level.cells) {
                    val x = c * BridgeLevels.GRID
                    val roadPoint = Pt(x, 0f)
                    val near = frameNodes.minByOrNull { kotlin.math.hypot((it.x - x).toDouble(), it.y.toDouble()) } ?: continue
                    if (kotlin.math.hypot((near.x - x).toDouble(), near.y.toDouble()) <= BridgeRules.maxLength(hangMaterial)) {
                        extras.add(Triple(roadPoint, near, hangMaterial))
                    }
                }
            }
        }
        var st = road
        for ((a, b, m) in extras) {
            val r = BridgeRules.tryAdd(st, a, b, m)
            if (r !is AddResult.Ok) return null
            st = r.state
        }
        return if (BridgeRules.roadComplete(st)) st else null
    }

    fun recipeWins(levelIndex: Int, recipe: Recipe): Boolean {
        val st = recipeState(levelIndex, recipe) ?: return false
        return BridgeRules.test(st) is TestResult.Passed
    }

    private fun snapTargetsOf(level: BridgeLevel): List<Pt> = BridgeRules.snapTargets(level)

    private fun partitions(cells: Int): List<List<Int>> {
        if (cells == 0) return listOf(emptyList())
        val out = ArrayList<List<Int>>()
        for (first in 1..minOf(2, cells)) for (rest in partitions(cells - first)) out.add(listOf(first) + rest)
        return out
    }

    private fun addAll(state: BridgeState, list: List<Triple<Pt, Pt, Material>>, allowed: Set<Material>): BridgeState? {
        var s = state
        for ((a, b, m) in list) {
            if (m !in allowed) return null
            val r = BridgeRules.tryAdd(s, a, b, m)
            if (r !is AddResult.Ok) return null
            s = r.state
        }
        return s
    }

    private val cache = HashMap<Pair<Int, Set<Material>>, List<BridgeState>>()

    fun candidates(levelIndex: Int, materials: Set<Material> = available(levelIndex)): List<BridgeState> =
        cache.getOrPut(levelIndex to materials) { computeCandidates(levelIndex, materials) }

    private fun computeCandidates(levelIndex: Int, materials: Set<Material>): List<BridgeState> {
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
                val r = BridgeRules.tryAdd(road, a, b, Material.WOOD)
                if (r is AddResult.Ok) road = r.state else { ok = false; break }
                if (x > 0) joints.add(a)
                x += part
            }
            if (!ok || !BridgeRules.roadComplete(road)) continue
            val base = ArrayList<List<Triple<Pt, Pt, Material>>>()
            base.add(emptyList())
            // Wood braces below to the nearest dots / anchors.
            if (Material.WOOD in materials) {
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
            }
            // Ropes from the towers (the tower top anchors) down to the road joints.
            if (Material.ROPE in materials && anchorsAbove.isNotEmpty()) {
                val ropes = ArrayList<Triple<Pt, Pt, Material>>()
                val roadPoints = (1 until level.cells).map { Pt(it * BridgeLevels.GRID, 0f) }
                for (j in roadPoints) {
                    val near = anchorsAbove.minByOrNull { kotlin.math.hypot((it.x - j.x).toDouble(), (it.y - j.y).toDouble()) }
                    if (near != null && kotlin.math.hypot((near.x - j.x).toDouble(), (near.y - j.y).toDouble()) <= BridgeLevels.MAX_ROPE) {
                        ropes.add(Triple(near, j, Material.ROPE))
                    }
                }
                base.add(ropes)
                // Ropes from the tower tops plus a wooden top chord (and ropes from that row).
                val topRow = targets.filter { it.y < 0f }
                val mixed = ArrayList(ropes)
                if (Material.WOOD in materials) {
                    val sorted = topRow.sortedBy { it.x }
                    for (i in 0 until sorted.size - 1) mixed.add(Triple(sorted[i], sorted[i + 1], Material.WOOD))
                }
                for (j in joints) {
                    for (t in topRow) {
                        if (t == j) continue
                        if (kotlin.math.hypot((t.x - j.x).toDouble(), (t.y - j.y).toDouble()) <= BridgeLevels.MAX_ROPE) {
                            val already = mixed.any { (it.first == t && it.second == j) || (it.first == j && it.second == t) }
                            if (!already) mixed.add(Triple(t, j, Material.ROPE))
                        }
                    }
                }
                base.add(mixed)
            }
            // Wooden posts below the road, held by ropes from the cliffs (bridge 4 idea):
            // post from a road joint down to a deep foot; ropes from cliff anchors above the
            // foot pull it up on both sides.
            if (Material.WOOD in materials && Material.ROPE in materials && anchorsAbove.isEmpty() && below.isNotEmpty()) {
                val allAnchors = BridgeRules.anchors(level)
                if (allAnchors.isNotEmpty()) {
                    for (deep in listOf(true, false)) {
                        val pattern = ArrayList<Triple<Pt, Pt, Material>>()
                        for (j in joints) {
                            val feet = below.filter { kotlin.math.abs(it.x - j.x) < 1e-3f }
                            val foot = (if (deep) feet.maxByOrNull { it.y } else feet.minByOrNull { it.y }) ?: continue
                            val postLen = kotlin.math.hypot((foot.x - j.x).toDouble(), (foot.y - j.y).toDouble())
                            if (postLen > BridgeLevels.MAX_WOOD) continue
                            pattern.add(Triple(j, foot, Material.WOOD))
                            for (a in allAnchors) {
                                if (a.y >= foot.y - 1e-3f) continue // anchor must be above the foot
                                val dl = kotlin.math.hypot((a.x - foot.x).toDouble(), (a.y - foot.y).toDouble())
                                if (dl <= BridgeLevels.MAX_ROPE) pattern.add(Triple(a, foot, Material.ROPE))
                            }
                        }
                        base.add(pattern)
                    }
                }
            }
            // A wooden frame above the road (for towerless bridges with sky dots), with the
            // road hung from it: wood posts or ropes. Also the simple joint-to-dot frame.
            if (Material.WOOD in materials && anchorsAbove.isEmpty() && above.isNotEmpty()) {
                val leftAnchor = Pt(0f, 0f)
                val rightAnchor = Pt(level.gap, 0f)
                // Wooden frames above: a flat frame on row -1, a tent-shaped arch, and a high arch.
                val pathWants = listOf<(Int) -> Int>(
                    { _ -> -1 },
                    { c -> if (c % 2 == 1) -1 else -2 },
                    { _ -> -2 },
                )
                val archPaths = ArrayList<List<Pt>>()
                for (want in pathWants) {
                    val nodes = ArrayList<Pt>()
                    for (c in 1 until level.cells) {
                        val x = c * BridgeLevels.GRID
                        val wantY = want(c) * BridgeLevels.GRID
                        val cand = above.filter { kotlin.math.abs(it.x - x) < 1e-3f }
                        val pick = cand.minByOrNull { kotlin.math.abs(it.y - wantY) } ?: continue
                        nodes.add(pick)
                    }
                    if (nodes.isNotEmpty()) archPaths.add(nodes)
                }
                for (archNodes in archPaths) {
                    val arch = ArrayList<Triple<Pt, Pt, Material>>()
                    var prev = leftAnchor
                    for (n in archNodes + rightAnchor) {
                        arch.add(Triple(prev, n, Material.WOOD))
                        prev = n
                    }
                    val woodHang = ArrayList<Triple<Pt, Pt, Material>>()
                    val ropeHang = ArrayList<Triple<Pt, Pt, Material>>()
                    for (j in joints) {
                        val near = archNodes.minByOrNull { kotlin.math.hypot((it.x - j.x).toDouble(), (it.y - j.y).toDouble()) } ?: continue
                        val dl = kotlin.math.hypot((near.x - j.x).toDouble(), (near.y - j.y).toDouble())
                        if (dl <= BridgeLevels.MAX_WOOD) woodHang.add(Triple(j, near, Material.WOOD))
                        if (Material.ROPE in materials && dl <= BridgeLevels.MAX_ROPE) ropeHang.add(Triple(j, near, Material.ROPE))
                    }
                    base.add(arch + woodHang)
                    if (Material.ROPE in materials) base.add(arch + ropeHang)
                }
                // Simple frame: each road joint climbs to the nearest dot above, top dots joined.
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
                if (frame.isNotEmpty()) base.add(frame)
            }
            for (extra in base) {
                val seed = addAll(road, extra, materials) ?: continue
                val variants = ArrayList<BridgeState>()
                variants.add(seed)
                var st = seed
                // Canonical Material order (WOOD, ROPE): the seeded search must not depend on
                // how materialsForLevel happens to list the set.
                val mats = Material.entries.filter { it in materials }
                repeat(260) {
                    val existing = st.beams.flatMap { listOf(it.a, it.b) }.distinct()
                    if (existing.isEmpty()) return@repeat
                    val a = existing[random.nextInt(existing.size)]
                    val material = mats[random.nextInt(mats.size)]
                    val maxL = BridgeRules.maxLength(material)
                    val options = targets.filter { b ->
                        if (b == a) return@filter false
                        val d = kotlin.math.hypot((b.x - a.x).toDouble(), (b.y - a.y).toDouble())
                        d <= maxL && !BridgeRules.blockedSegment(level, a, b)
                    }
                    if (options.isEmpty()) return@repeat
                    val b = options[random.nextInt(options.size)]
                    val r = BridgeRules.tryAdd(st, a, b, material)
                    if (r is AddResult.Ok) {
                        st = r.state
                        variants.add(st)
                    }
                }
                // Independent random builds from the same seed branch out into many designs.
                repeat(110) {
                    var branch = seed
                    val steps = 1 + random.nextInt(4)
                    var added = 0
                    for (attempt in 0 until 60) {
                        if (added >= steps) break
                        val existing = branch.beams.flatMap { listOf(it.a, it.b) }.distinct()
                        if (existing.isEmpty()) break
                        val a = existing[random.nextInt(existing.size)]
                        val material = mats[random.nextInt(mats.size)]
                        val maxL = BridgeRules.maxLength(material)
                        val options = targets.filter { b ->
                            if (b == a) return@filter false
                            val d = kotlin.math.hypot((b.x - a.x).toDouble(), (b.y - a.y).toDouble())
                            d <= maxL && !BridgeRules.blockedSegment(level, a, b)
                        }
                        if (options.isEmpty()) continue
                        val b = options[random.nextInt(options.size)]
                        val r = BridgeRules.tryAdd(branch, a, b, material)
                        if (r is AddResult.Ok) {
                            branch = r.state
                            added++
                            variants.add(branch)
                        }
                    }
                }
                for (v in variants) if (seen.add(v.beams)) out.add(v)
            }
        }
        return out
    }
}
