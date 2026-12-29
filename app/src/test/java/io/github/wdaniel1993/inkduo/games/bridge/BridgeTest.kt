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
        val good = BridgeSearch.winner(0)!!
        val gap = BridgeRules.level(good).gap
        var mirrored = BridgeState(0)
        for (b in good.beams) {
            val r = BridgeRules.tryAdd(mirrored, p(gap - b.a.x, b.a.y), p(gap - b.b.x, b.b.y), b.material, enforceHand = false)
            assertTrue("mirrored piece ${b.a}->${b.b} is valid: $r", r is AddResult.Ok)
            mirrored = (r as AddResult.Ok).state
        }
        val ra = BridgeRules.test(good)
        val rb = BridgeRules.test(mirrored)
        assertTrue("the bridge is valid", ra is TestResult.Passed)
        assertTrue("the mirrored bridge is valid", rb is TestResult.Passed)
        ra as TestResult.Passed
        rb as TestResult.Passed
        val sa = ra.forces.sorted()
        val sb = rb.forces.sorted()
        assertEquals("same force count", sa.size, sb.size)
        for (i in sa.indices) assertEquals("mirrored utilisation $i", sa[i], sb[i], 0.15)
    }

    @Test
    fun piecesBetweenAnchorsOnTheSameCliffAreRefused() {
        for (levelIndex in BridgeLevels.all.indices) {
            val level = BridgeLevels.level(levelIndex)
            val anchors = BridgeRules.anchors(level)
            for (cliffX in listOf(0f, level.gap)) {
                val side = anchors.filter { it.x == cliffX }
                for (a in side) for (b in side) {
                    if (a == b) continue
                    val state = BridgeState(levelIndex)
                    for (m in BridgeSearch.available(levelIndex)) {
                        val r = BridgeRules.tryAdd(state, a, b, m, enforceHand = false)
                        assertTrue(
                            "bridge ${levelIndex + 1}: $a-$b with $m on the same cliff must be refused",
                            r is AddResult.Refused && (r as AddResult.Refused).reason == AddResult.Reason.SAME_CLIFF,
                        )
                    }
                }
            }
            val winner = BridgeSearch.winner(levelIndex) ?: continue
            for (b in winner.beams) {
                assertFalse("no winner uses a piece between anchors on the same cliff", BridgeRules.sameCliffAnchors(level, b.a, b.b))
            }
        }
    }

    @Test
    fun theWoodPlayerStartsEveryBridge() {
        for (levelIndex in BridgeLevels.all.indices) {
            val st = BridgeState(levelIndex)
            assertEquals("bridge ${levelIndex + 1} starts with wood", Material.WOOD, BridgeRules.allowedMaterial(st))
            val woodPlayer = BridgeRules.materialsForLevel(levelIndex).indexOf(Material.WOOD)
            assertEquals("the starting player is the wood holder", woodPlayer, st.turn)
        }
        // Bridge 3 has Owl (player 1) on wood; Skipping lets the rope player pass.
        assertEquals(1, BridgeState(2).turn)
        assertEquals(Material.ROPE, BridgeRules.allowedMaterial(BridgeRules.skip(BridgeState(2))))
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
        val foot = BridgeRules.pictures(BridgeState(1))
        assertEquals(5, foot.size)
        assertTrue("on foot uses Fox and Owl with two axles", foot.all { it.vehicle == VehicleKind.ON_FOOT && it.axleXs.size == 2 })
        val bike = BridgeRules.pictures(BridgeState(0), VehicleKind.BICYCLE)
        assertEquals(5, bike.size)
        assertTrue("bicycle pictures carry two axles", bike.all { it.vehicle == VehicleKind.BICYCLE && it.axleXs.size == 2 })
    }

    @Test
    fun levelsAreFourWideEnoughProblemsWithATenCellLimit() {
        assertEquals(8, BridgeLevels.all.size)
        assertTrue(BridgeLevels.all.all { it.cells <= 6 })
        assertEquals("eight bridges have eight levels so far", 8, BridgeLevels.all.size)
    }

    @Test
    fun bridgeEightIsTheFourCellBusOverABoatWithARockOverhangOnTheRightEnd() {
        val level = BridgeLevels.level(7)
        val targets = BridgeRules.snapTargets(level)
        assertEquals("four cells", 200f, level.gap)
        assertEquals("the long bus crosses", VehicleKind.BUS, level.vehicle)
        assertEquals("the heavy elephant is the bonus", VehicleKind.ELEPHANT, level.bonus)
        assertEquals("little ink: 700 ink", 700f, level.ink, 0f)
        assertEquals("80 ink left for the ink star", 80f, level.inkTarget, 0f)
        assertTrue("no dots below the boat", targets.none { it.y > 0f })
        assertTrue("the road ends are the only anchors (no below-road anchors)", targets.filter { it.x == 0f || it.x == 200f }.all { it.y == 0f })
        assertTrue("two sky dots on the left stay", Pt(50f, -50f) in targets && Pt(100f, -50f) in targets)
        assertFalse("the rock overhang takes the third sky dot", Pt(150f, -50f) in targets)
        assertTrue("only one sky row", targets.none { it.y <= -100f })
        val rock = level.blocks.last { it.y1 <= 0f }
        assertTrue("the rock hangs over the right end", rock.x0 > 100f && rock.x1 >= level.gap && rock.y1 < 0f)
        val r = BridgeRules.tryAdd(BridgeState(7), Pt(100f, -50f), Pt(150f, -50f), Material.WOOD, enforceHand = false)
        assertTrue("a piece under the rock is refused", r is AddResult.Refused)
        assertTrue("a piece running into the rock is blocked", BridgeRules.blockedSegment(level, Pt(50f, -50f), Pt(150f, -50f)))
        assertEquals("boat block below plus the rock block above", 2, level.blocks.size)
        assertTrue("a brace down through the boat is refused", BridgeRules.blockedSegment(level, Pt(50f, 0f), Pt(50f, 50f)))
    }

    @Test
    fun bridgeSevenHangsItsRockOverTheMiddleOfASixCellGap() {
        val level = BridgeLevels.level(6)
        val targets = BridgeRules.snapTargets(level)
        assertEquals("six cells", 300f, level.gap)
        assertTrue("both cliffs have below-road anchors", Pt(0f, 50f) in targets && Pt(300f, 50f) in targets)
        assertTrue("sky dots beside the rock stay", Pt(100f, -50f) in targets && Pt(200f, -50f) in targets)
        assertTrue("sky dots two rows up beside the rock stay", Pt(100f, -100f) in targets && Pt(200f, -100f) in targets)
        assertFalse("no sky dot under the rock", Pt(150f, -50f) in targets || Pt(150f, -100f) in targets)
        assertTrue("one row of dots below the road across the gap", Pt(150f, 50f) in targets && targets.none { it.y >= 100f })
        assertTrue("two rows of sky dots", targets.any { it.y == -100f })
        assertEquals("one rock block", 1, level.blocks.size)
        assertTrue("the rock hangs over the middle two cells", level.blocks[0].x0 == 100f && level.blocks[0].x1 == 200f && level.blocks[0].y1 <= 0f)
        // A piece may not cross the rock.
        val r = BridgeRules.tryAdd(BridgeState(6), Pt(100f, -50f), Pt(200f, -50f), Material.WOOD, enforceHand = false)
        assertTrue("a beam through the rock is refused", r is AddResult.Refused && r.reason == AddResult.Reason.BLOCKED)
    }

    @Test
    fun bridgeFiveHasAnchorsOnTheLeftCliffOnly() {
        val level = BridgeLevels.level(4)
        val anchors = BridgeRules.anchors(level)
        assertTrue("the left cliff has a below-road anchor", Pt(0f, 50f) in anchors)
        assertTrue("the left cliff road anchor stays", Pt(0f, 0f) in anchors)
        assertTrue("the right cliff road anchor stays", Pt(250f, 0f) in anchors)
        assertFalse("the right cliff has no below-road anchor", Pt(250f, 50f) in anchors)
        assertTrue("the gap is five cells", level.gap == 250f)
        assertTrue("one row below the road", BridgeRules.snapTargets(level).any { it.y == 50f })
        assertTrue("no dots above the road", BridgeRules.snapTargets(level).none { it.y < 0f })
    }

    @Test
    fun bridgeSixFloatsItsBoatInTheMiddleWithBelowDotsOnlyNearTheCliffs() {
        val level = BridgeLevels.level(5)
        val targets = BridgeRules.snapTargets(level)
        assertTrue("both cliffs have below-road anchors", Pt(0f, 50f) in targets && Pt(250f, 50f) in targets)
        assertTrue("below dots near the left cliff stay", Pt(50f, 50f) in targets && Pt(50f, 100f) in targets)
        assertTrue("below dots near the right cliff stay", Pt(200f, 50f) in targets && Pt(200f, 100f) in targets)
        assertFalse("no below dots under the boat", Pt(100f, 50f) in targets || Pt(150f, 50f) in targets)
        assertFalse("no below dots under the boat deeper down", Pt(100f, 100f) in targets || Pt(150f, 100f) in targets)
        assertTrue("one row of sky dots above the road", targets.any { it.y == -50f } && targets.none { it.y <= -100f })
        assertTrue("the boat block floats in the middle", level.blocks.size == 1 && level.blocks[0].x0 > 0f && level.blocks[0].x0 < level.gap)
        // A piece may not cross the boat's water.
        val r = BridgeRules.tryAdd(BridgeState(5), Pt(50f, 50f), Pt(150f, 0f), Material.WOOD, enforceHand = false)
        assertTrue("a brace through the boat is refused", r is AddResult.Refused && r.reason == AddResult.Reason.BLOCKED)
        assertEquals("five cells", 250f, level.gap)
    }

    @Test
    fun aNewCodecKeepsMaterialsAndRefusesOldOrBlockedFiles() {
        val state = road(BridgeState(1), 0f, 50f)
        val rope = (BridgeRules.tryAdd(state, p(50f, 0f), p(100f, -150f), Material.ROPE, enforceHand = false) as AddResult.Ok).state
        val back = BridgeCodec.decode(BridgeCodec.encode(rope))
        assertEquals("bridgeBuilders2", BridgeCodec.gameId)
        assertEquals(rope, back)
        assertEquals(Material.ROPE, back.beams[1].material)
        // A saved trick/old file is refused: clamp beam between anchors on one cliff, rope on bridge 1.
        val clamp = BridgeState(0, listOf(Beam.of(p(0f, 0f), p(0f, 50f), Material.WOOD)))
        val ropeOnBridge1 = BridgeState(0, listOf(Beam.of(p(0f, 0f), p(50f, 0f), Material.WOOD), Beam.of(p(50f, 0f), p(100f, 50f), Material.ROPE)))
        assertNull(runCatching { BridgeCodec.decode(BridgeCodec.encode(clamp)) }.getOrNull())
        assertNull(runCatching { BridgeCodec.decode(BridgeCodec.encode(ropeOnBridge1)) }.getOrNull())
        assertNull(runCatching { BridgeCodec.decode(io.github.wdaniel1993.inkduo.core.data.parseJson("""{"level":0,"beams":[[0,0,50,0]]}""")) }.getOrNull())
    }

    private fun assertNull(v: Any?) = assertTrue("expected null but was $v", v == null)
}
