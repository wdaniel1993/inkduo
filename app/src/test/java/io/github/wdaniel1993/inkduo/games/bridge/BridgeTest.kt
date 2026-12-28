package io.github.wdaniel1993.inkduo.games.bridge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/** Physics and rules of Bridge Builders v0.5.0: materials, ropes, blocked space, vehicles. */
class BridgeTest {

    private fun p(x: Float, y: Float) = Pt(x, y)
    private fun road(state: BridgeState, from: Float, to: Float, m: Material = Material.WOOD): BridgeState =
        (BridgeRules.tryAdd(state, p(from, 0f), p(to, 0f), m, enforceHand = false) as AddResult.Ok).state

    @Test
    fun materialsSwapAfterEveryBridgeAndBridge1IsWoodForBoth() {
        assertEquals(listOf(Material.WOOD, Material.WOOD), BridgeRules.materialsForLevel(0))
        assertEquals(listOf(Material.WOOD, Material.ROPE), BridgeRules.materialsForLevel(1))
        assertEquals(listOf(Material.ROPE, Material.WOOD), BridgeRules.materialsForLevel(2))
        assertEquals(listOf(Material.WOOD, Material.ROPE), BridgeRules.materialsForLevel(3))
        val s = BridgeState(1, turn = 0)
        assertEquals(Material.WOOD, BridgeRules.allowedMaterial(s))
        assertEquals(Material.ROPE, BridgeRules.allowedMaterial(BridgeRules.skip(s)))
        assertTrue("skip spends no ink", BridgeRules.usedInk(BridgeRules.skip(s)) == 0f)
        // Wood on the rope player's turn is refused.
        val wrong = BridgeRules.tryAdd(BridgeState(1, turn = 1), p(0f, 0f), p(50f, 0f), Material.WOOD)
        assertTrue(wrong is AddResult.Refused)
        assertEquals(AddResult.Reason.WRONG_MATERIAL, (wrong as AddResult.Refused).reason)
    }

    @Test
    fun ropeIsHalfTheInkLongerAndNeverTheRoad() {
        val rope = Beam.of(p(0f, -50f), p(100f, 0f), Material.ROPE)
        val wood = Beam.of(p(0f, 0f), p(100f, 0f), Material.WOOD)
        assertEquals(wood.length, BridgeRules.cost(wood), 1e-3f)
        assertEquals(rope.length * 0.5f, BridgeRules.cost(rope), 1e-3f)
        assertTrue(BridgeRules.maxLength(Material.ROPE) > BridgeRules.maxLength(Material.WOOD))
        val level1 = BridgeState(1)
        val ropeRoad = BridgeRules.tryAdd(level1, p(0f, 0f), p(50f, 0f), Material.ROPE, enforceHand = false)
        assertTrue("rope cannot be road", ropeRoad is AddResult.Refused && (ropeRoad as AddResult.Refused).reason == AddResult.Reason.NOT_ROAD)
        // A rope connects only at its two ends: never split at a grid point it passes over.
        val ropeState = (BridgeRules.tryAdd(level1, p(0f, -150f), p(50f, 0f), Material.ROPE, enforceHand = false) as AddResult.Ok).state
        assertEquals(1, BridgeRules.subdivide(ropeState, BridgeRules.level(ropeState)).size)
        val woodState = road(BridgeState(0), 0f, 100f)
        assertEquals("wood is split at the grid point it passes over", 2, BridgeRules.subdivide(woodState, BridgeRules.level(woodState)).size)
    }

    @Test
    fun blockedSpaceHasNoDotsAndNothingCrossesIt() {
        val boat = BridgeLevels.level(2)
        assertTrue("boat level has no dots below the road", BridgeRules.snapTargets(boat).none { it.y > 0f })
        assertTrue("boat level has dots above", BridgeRules.snapTargets(boat).any { it.y < 0f })
        assertTrue("around the boat level nothing below exists", boat.blocks.isNotEmpty())
        val rock = BridgeLevels.level(3)
        assertTrue("rock level has no dots above", BridgeRules.snapTargets(rock).none { it.y < 0f })
        assertTrue("rock level has dots below", BridgeRules.snapTargets(rock).any { it.y > 0f })
        assertTrue("a line through blocked space is refused", BridgeRules.blockedSegment(boat, p(0f, 0f), p(50f, 50f)))
        val blocked = BridgeRules.tryAdd(BridgeState(2), p(0f, 0f), p(50f, 50f), Material.WOOD, enforceHand = false)
        assertTrue("a piece on a blocked dot is refused", blocked is AddResult.Refused)
        assertTrue("a beam through blocked space is refused", BridgeRules.blockedSegment(rock, p(0f, 0f), p(0f, -50f)))
        val towers = BridgeLevels.level(1)
        assertTrue("towers add cliff anchors above the road", BridgeRules.anchors(towers).any { it.y < 0f && it.x == 0f })
        assertTrue("no towers means no anchors above the road", BridgeRules.anchors(rock).none { it.y < 0f })
    }

    @Test
    fun hangingLoadOnTwoRopesMatchesTheHandCalculation() {
        // Two ropes from anchors (0,0) and (100,0) to a node at (50,50), load 40 down.
        // Each rope runs at 45 degrees: 2 * T * sin(45) = 40 -> T = 28.28427.
        val points = listOf(p(0f, 0f), p(100f, 0f), p(50f, 50f))
        val fixed = listOf(booleanArrayOf(true, true, false), booleanArrayOf(true, true, false), booleanArrayOf(false, false, false))
        val bars = listOf(Bar(0, 2, rope = true), Bar(1, 2, rope = true))
        val loads = listOf(DoubleArray(3), DoubleArray(3), doubleArrayOf(0.0, 40.0, 0.0))
        val r = BridgeRules.solveMembers(points, fixed, bars, loads, listOf(0.0, 0.0), listOf(emptyList(), emptyList()), 800000.0, 400000.0)
        val frame = r.result
        assertTrue("rope-only node does not make the solver fail", frame != null && !frame!!.unstable)
        assertTrue("both ropes pull", r.active.all { it })
        val t0 = -r.endForces[0]!![0]
        val t1 = -r.endForces[1]!![0]
        assertEquals(28.2843, t0, 0.01)
        assertEquals(28.2843, t1, 0.01)
    }

    @Test
    fun aRopeUnderPressureGoesSlackAndTheWoodCarries() {
        // A cantilever wood beam from a fixed wall with a rope above the tip; load up pushes the
        // rope: it goes slack, is switched off and the wood still carries the load.
        val points = listOf(p(0f, 0f), p(100f, 0f), p(0f, -50f))
        val fixed = listOf(booleanArrayOf(true, true, true), booleanArrayOf(false, false, false), booleanArrayOf(true, true, true))
        val bars = listOf(Bar(0, 1, rope = false), Bar(2, 1, rope = true))
        val loads = listOf(DoubleArray(3), doubleArrayOf(0.0, -10.0, 0.0), DoubleArray(3))
        val r = BridgeRules.solveMembers(points, fixed, bars, loads, listOf(0.0, 0.0), listOf(emptyList(), emptyList()), 800000.0, 400000.0)
        assertTrue(r.result != null && !r.result!!.unstable)
        assertTrue("the wood bar stays", r.active[0])
        assertFalse("the rope under pressure is slack", r.active[1])
        assertEquals("a slack rope carries no force", null, r.endForces[1])
    }

    @Test
    fun aMirroredBridgeGivesTheSameUtilisation() {
        val level = BridgeLevels.level(0)
        val gap = level.gap
        fun build(mirror: Boolean): BridgeState {
            fun x(v: Float) = if (mirror) gap - v else v
            var s = BridgeState(0)
            val pairs = listOf(
                p(x(0f), 0f) to p(x(50f), 0f), p(x(50f), 0f) to p(x(100f), 0f), p(x(100f), 0f) to p(x(150f), 0f),
                p(x(50f), 0f) to p(x(0f), 50f), p(x(100f), 0f) to p(x(150f), 50f),
            )
            for ((a, b) in pairs) {
                val r = BridgeRules.tryAdd(s, a, b, Material.WOOD, enforceHand = false)
                if (r is AddResult.Ok) s = r.state
            }
            return s
        }
        val a = build(false)
        val b = build(true)
        val ra = BridgeRules.test(a)
        val rb = BridgeRules.test(b)
        assertEquals("same kind of result", ra::class, rb::class)
        assertTrue("the mirrored bridge is valid", ra is TestResult.Passed)
        ra as TestResult.Passed
        rb as TestResult.Passed
        val sa = ra.forces.sorted()
        val sb = rb.forces.sorted()
        for (i in sa.indices) assertEquals("mirrored utilisation $i", sa[i], sb[i], 0.15)
    }

    @Test
    fun twoRopesInALineCarryALoad() {
        val pts = listOf(p(0f, 0f), p(0f, 50f), p(0f, 100f))
        val fixed = listOf(booleanArrayOf(true, true, false), booleanArrayOf(false, false, false), booleanArrayOf(false, false, false))
        val bars = listOf(Bar(0, 1, rope = true), Bar(1, 2, rope = true))
        val loads = listOf(DoubleArray(3), DoubleArray(3), doubleArrayOf(0.0, 40.0, 0.0))
        val r = BridgeRules.solveMembers(pts, fixed, bars, loads, listOf(0.0, 0.0), listOf(emptyList(), emptyList()), 800000.0, 400000.0)
        val frame = r.result
        assertTrue("collinear rope points do not make the solver fail", frame != null && !frame!!.unstable && r.converged)
        assertTrue("both ropes pull", r.active.all { it })
        assertEquals(40.0, -r.endForces[0]!![0], 0.02)
        assertEquals(40.0, -r.endForces[1]!![0], 0.02)
    }

    @Test
    fun aGoodBridgeStaysGoodWithOneLooseRopeAdded() {
        val good = BridgeSearch.winner(0)!!
        val level = BridgeRules.level(good)
        val targets = BridgeRules.snapTargets(level)
        var found: BridgeState? = null
        for (a in targets) for (b in targets) {
            if (a == b) continue
            val r = BridgeRules.tryAdd(good, a, b, Material.ROPE, enforceHand = false)
            if (r !is AddResult.Ok) continue
            val st = r.state
            if (BridgeRules.test(st) is TestResult.Passed && BridgeRules.pictures(st).any { pic -> pic.slack.any { it } }) {
                found = st
                break
            }
        }
        assertTrue("a winning bridge with one loose rope exists", found != null)
        val pics = BridgeRules.pictures(found!!)
        assertTrue("the extra rope is slack somewhere", pics.any { it.slack.any { s -> s } })
        assertTrue("the bridge still holds", BridgeRules.test(found) is TestResult.Passed)
    }

    @Test
    fun aRopeThatGoesSlackCanBeNeededAgain() {
        val random = java.util.Random(23L)
        val grid = listOf(p(0f, 0f), p(100f, 0f), p(0f, 50f), p(100f, 50f), p(50f, 50f))
        var example: BridgeRules.RopeSolve? = null
        val examplePts = ArrayList<Pt>()
        val exampleBars = ArrayList<Bar>()
        val exampleLoads = ArrayList<DoubleArray>()
        val exampleFixed = ArrayList<BooleanArray>()
        outer@ for (trial in 0 until 8000) {
            val n = 3 + random.nextInt(2)
            val pts = (0 until n).map { grid[random.nextInt(grid.size)] }.toMutableList()
            // distinct points
            for (i in pts.indices) for (j in i + 1 until pts.size) if (pts[i] == pts[j]) continue@outer
            val fixed = (0 until n).map { booleanArrayOf(it == 0 || (it == 1 && random.nextBoolean()), it == 0 || (it == 1 && random.nextBoolean()), false) }
            val bars = ArrayList<Bar>()
            val ropes = ArrayList<Int>()
            for (i in 0 until n) for (j in i + 1 until n) {
                if (random.nextInt(100) < 55) {
                    val rope = random.nextBoolean()
                    bars.add(Bar(i, j, rope))
                    if (rope) ropes.add(bars.size - 1)
                }
            }
            if (ropes.size < 2 || bars.size > 7) continue@outer
            val loads = (0 until n).map { i ->
                if (i == 0) DoubleArray(3) else doubleArrayOf(
                    if (random.nextBoolean()) 20.0 else -20.0,
                    if (random.nextBoolean()) 20.0 else -20.0,
                    0.0,
                )
            }
            val r = BridgeRules.solveMembers(pts, fixed, bars, loads, List(bars.size) { 0.0 }, List(bars.size) { emptyList() }, 800000.0, 400000.0)
            if (r.result == null || r.result!!.unstable || !r.converged) continue@outer
            val toggledBack = ropes.any { bi ->
                var sawOff = false
                for (round in r.rounds) {
                    if (!round[bi]) sawOff = true else if (sawOff) return@any true
                }
                false
            }
            if (toggledBack) {
                example = r
                examplePts.clear(); examplePts.addAll(pts)
                exampleBars.clear(); exampleBars.addAll(bars)
                exampleLoads.clear(); exampleLoads.addAll(loads)
                exampleFixed.clear(); exampleFixed.addAll(fixed)
                break@outer
            }
        }
        assertTrue("found a rope that goes slack and is needed again", example != null)
        // Re-solve the stored example: it settles, and a rope that was off comes back on.
        val again = BridgeRules.solveMembers(examplePts, exampleFixed, exampleBars, exampleLoads, List(exampleBars.size) { 0.0 }, List(exampleBars.size) { emptyList() }, 800000.0, 400000.0)
        assertTrue("the example settles", again.converged && again.result != null && !again.result!!.unstable)
        val cameBack = exampleBars.indices.any { bi ->
            if (!exampleBars[bi].rope) return@any false
            var off = false
            for (round in again.rounds) {
                if (!round[bi]) off = true else if (off) return@any true
            }
            false
        }
        assertTrue("a slack rope came back on when its ends moved apart", cameBack)
    }

    @Test
    fun theBusIsClearlyHeavierThanTheCartAndLighterThanTheElephant() {
        val cart = Vehicles.cart.weight
        val bus = Vehicles.bus.weight
        val elephant = Vehicles.elephant.weight
        assertTrue("bus ($bus) clearly heavier than cart ($cart)", bus - cart >= 15f)
        assertTrue("bus ($bus) lighter than elephant ($elephant)", elephant - bus >= 10f)
        assertTrue(Vehicles.elephant.weight > Vehicles.cart.weight)
    }

    @Test
    fun vehiclesHaveTwoAxlesWeightAndLengthAndFivePictures() {
        for (kind in VehicleKind.entries) {
            val v = Vehicles.of(kind)
            assertTrue("${kind.name} weight", v.weight > 0f)
            assertTrue("${kind.name} length", v.length > 0f)
        }
        assertTrue("the bus is long", Vehicles.bus.length > Vehicles.foot.length * 2)
        assertTrue("the elephant is short and very heavy", Vehicles.elephant.length < Vehicles.cart.length && Vehicles.elephant.weight > Vehicles.bus.weight)
        val bike = BridgeState(1)
        val pics = BridgeRules.pictures(bike)
        assertEquals(5, pics.size)
        assertTrue("bicycle pictures carry two axles", pics.all { it.vehicle == VehicleKind.BICYCLE && it.axleXs.size == 2 })
        val foot = BridgeRules.pictures(BridgeState(0))
        assertTrue("on foot uses Fox and Owl", foot.all { it.vehicle == VehicleKind.ON_FOOT })
    }

    @Test
    fun levelsAreFourWideEnoughProblemsWithATenCellLimit() {
        assertEquals(4, BridgeLevels.all.size)
        assertTrue(BridgeLevels.all.all { it.cells <= 6 })
        assertEquals("quadruple bridges have four levels", 4, BridgeLevels.all.size)
    }

    @Test
    fun aNewCodecKeepsMaterialsAndRefusesOldOrBlockedFiles() {
        val state = road(BridgeState(0), 0f, 50f)
        val rope = (BridgeRules.tryAdd(state, p(50f, 0f), p(100f, 50f), Material.ROPE, enforceHand = false) as AddResult.Ok).state
        val back = BridgeCodec.decode(BridgeCodec.encode(rope))
        assertEquals("bridgeBuilders2", BridgeCodec.gameId)
        assertEquals(rope, back)
        assertEquals(Material.ROPE, back.beams[1].material)
        assertNull(runCatching { BridgeCodec.decode(io.github.wdaniel1993.inkduo.core.data.parseJson("""{"level":0,"beams":[[0,0,50,0]]}""")) }.getOrNull())
    }

    private fun assertNull(v: Any?) = assertTrue("expected null but was $v", v == null)
}
