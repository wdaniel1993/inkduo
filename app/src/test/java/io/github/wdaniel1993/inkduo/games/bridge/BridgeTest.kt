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
        (BridgeRules.tryAdd(state, p(from, 0f), p(to, 0f), m) as AddResult.Ok).state

    @Test
    fun woodAndRopeAreFreeForBothAndBridge1HasWoodOnly() {
        assertEquals(listOf(Material.WOOD), BridgeRules.materialsForLevel(0))
        for (i in 1 until BridgeLevels.all.size) assertEquals(listOf(Material.WOOD, Material.ROPE), BridgeRules.materialsForLevel(i))
        val bridge1 = BridgeState(0)
        val rope1 = BridgeRules.tryAdd(bridge1, p(0f, 50f), p(50f, 0f), Material.ROPE)
        assertTrue("bridge 1 has no rope", rope1 is AddResult.Refused && (rope1 as AddResult.Refused).reason == AddResult.Reason.WRONG_MATERIAL)
        val s = BridgeState(1)
        val wood = BridgeRules.tryAdd(s, p(0f, 0f), p(50f, 0f), Material.WOOD)
        assertTrue("wood is free on bridge 2", wood is AddResult.Ok)
        val rope = BridgeRules.tryAdd((wood as AddResult.Ok).state, p(0f, -100f), p(50f, 0f), Material.ROPE)
        assertTrue("rope is free on bridge 2 when tied to wood", rope is AddResult.Ok)
        assertEquals("no turn changes when a piece is placed", 0, (wood as AddResult.Ok).state.turn)
        val line = BridgeRules.tryAddLine(BridgeState(0), listOf(p(0f, 0f), p(50f, 0f), p(100f, 0f), p(150f, 0f), p(200f, 0f), p(250f, 0f)), Material.WOOD)
        assertTrue("one wood stroke lays the whole road", line is AddResult.Ok && (line as AddResult.Ok).state.beams.size == 5)
        val poor = BridgeState(0).copy(beams = List(20) { Beam.of(p(0f, 0f), p(50f, 0f)) })
        val tooMuch = BridgeRules.tryAddLine(poor, listOf(p(50f, 0f), p(100f, 0f), p(150f, 0f)), Material.WOOD)
        assertTrue("not enough ink builds nothing", tooMuch is AddResult.Refused && (tooMuch as AddResult.Refused).reason == AddResult.Reason.NO_INK)
    }

    @Test
    fun ropeIsHalfTheInkLongerAndNeverTheRoad() {
        val rope = Beam.of(p(0f, -50f), p(100f, 0f), Material.ROPE)
        val wood = Beam.of(p(0f, 0f), p(100f, 0f), Material.WOOD)
        assertEquals(wood.length, BridgeRules.cost(wood), 1e-3f)
        assertEquals(rope.length * 0.5f, BridgeRules.cost(rope), 1e-3f)
        assertTrue(BridgeRules.maxLength(Material.ROPE) > BridgeRules.maxLength(Material.WOOD))
        val level1 = BridgeState(1)
        val ropeRoad = BridgeRules.tryAdd(level1, p(0f, 0f), p(50f, 0f), Material.ROPE)
        assertTrue("rope cannot be road", ropeRoad is AddResult.Refused && (ropeRoad as AddResult.Refused).reason == AddResult.Reason.NOT_ROAD)
        // A rope connects only at its two ends: never split at a grid point it passes over.
        val ropeState = BridgeState(1, beams = listOf(Beam.of(p(0f, -100f), p(50f, 0f), Material.ROPE)))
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
        val blocked = BridgeRules.tryAdd(BridgeState(2), p(0f, 0f), p(50f, 50f), Material.WOOD)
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
            val r = BridgeRules.tryAdd(mirrored, p(gap - b.a.x, b.a.y), p(gap - b.b.x, b.b.y), b.material)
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
    fun ropesNeedWoodOrAnAnchorAtBothEndsAndWoodMayEndFree() {
        val a = p(0f, -100f) // tower anchor on bridge 2
        val free = p(50f, -100f)
        val free2 = p(100f, -100f)
        val empty = BridgeState(1)
        val noHold = BridgeRules.tryAdd(empty, a, free, Material.ROPE)
        assertTrue("rope to a free dot is refused", noHold is AddResult.Refused && (noHold as AddResult.Refused).reason == AddResult.Reason.ROPE_UNSUPPORTED)
        val bothFree = BridgeRules.tryAdd(empty, free, free2, Material.ROPE)
        assertTrue("rope between two free dots is refused", bothFree is AddResult.Refused && (bothFree as AddResult.Refused).reason == AddResult.Reason.ROPE_UNSUPPORTED)
        val post = BridgeRules.tryAdd(empty, p(50f, 0f), free, Material.WOOD)
        assertTrue("wood may end at a free dot", post is AddResult.Ok)
        var road = BridgeState(1)
        road = (BridgeRules.tryAdd(road, p(0f, 0f), p(50f, 0f), Material.WOOD) as AddResult.Ok).state
        road = (BridgeRules.tryAdd(road, p(50f, 0f), p(100f, 0f), Material.WOOD) as AddResult.Ok).state
        val held = BridgeRules.tryAdd(road, a, p(50f, 0f), Material.ROPE)
        assertTrue("rope to wood end is allowed", held is AddResult.Ok)
        var long = BridgeState(1)
        long = (BridgeRules.tryAdd(long, p(0f, 0f), p(100f, 0f), Material.WOOD) as AddResult.Ok).state
        val passing = BridgeRules.tryAdd(long, a, p(50f, 0f), Material.ROPE)
        assertTrue("rope to a point where wood passes is allowed", passing is AddResult.Ok)
        val heldState = (held as AddResult.Ok).state
        val codecOk = runCatching { BridgeCodec.decode(BridgeCodec.encode(heldState)) }
        assertTrue("saved rope with support decodes", codecOk.isSuccess)
        val ropeFirst = BridgeState(1, beams = listOf(heldState.beams.last()) + heldState.beams.dropLast(1))
        assertTrue("a saved rope stored before its wood still decodes", runCatching { BridgeCodec.decode(BridgeCodec.encode(ropeFirst)) }.isSuccess)
        val bad = BridgeState(1, beams = listOf(Beam.of(p(0f, -100f), p(50f, -100f), Material.ROPE)))
        assertTrue("saved rope in mid-air is refused", runCatching { BridgeCodec.decode(BridgeCodec.encode(bad)) }.isFailure)
    }

    @Test
    fun erasingWoodDropsARopeThatLostItsHoldAndRestoresItsInk() {
        var st = BridgeState(1)
        st = (BridgeRules.tryAdd(st, p(0f, 0f), p(50f, 0f), Material.WOOD) as AddResult.Ok).state
        st = (BridgeRules.tryAdd(st, p(50f, 0f), p(100f, 0f), Material.WOOD) as AddResult.Ok).state
        st = (BridgeRules.tryAdd(st, p(0f, -100f), p(100f, 0f), Material.ROPE) as AddResult.Ok).state
        assertEquals(3, st.beams.size)
        val inkBefore = BridgeRules.inkLeft(st)
        val after = BridgeRules.remove(st, 1) // remove the wood beam ending at (100,0)
        assertEquals("the unsupported rope is removed with the wood", 1, after.beams.size)
        assertEquals(Material.WOOD, after.beams[0].material)
        val inkAfter = BridgeRules.inkLeft(after)
        val expectedBack = BridgeRules.cost(st.beams[1]) + BridgeRules.cost(st.beams[2])
        assertEquals("wood and rope ink are back", inkBefore + expectedBack, inkAfter, 0.01f)
        val stillHeld = BridgeRules.remove(st, 0) // rope still held by the other wood beam
        assertEquals("a rope with another wood support stays", 2, stillHeld.beams.size)
    }

    @Test
    fun bridge2MatchesTheNewBicycleNumbers() {
        val lv = BridgeLevels.level(1)
        assertEquals(6, lv.cells)
        assertEquals(2, lv.aboveCells)
        assertEquals(850f, lv.ink, 0f)
        assertEquals(80f, lv.inkTarget, 0f)
        assertEquals(VehicleKind.BICYCLE, lv.vehicle)
        assertEquals(VehicleKind.CART, lv.bonus)
        var base = BridgeState(1)
        for (b in listOf(
            Beam.of(p(0f, 0f), p(100f, 0f)),
            Beam.of(p(100f, 0f), p(200f, 0f)),
            Beam.of(p(200f, 0f), p(300f, 0f)),
            Beam.of(p(0f, -100f), p(100f, 0f), Material.ROPE),
            Beam.of(p(200f, 0f), p(300f, -100f), Material.ROPE),
        )) {
            val r = BridgeRules.tryAdd(base, b.a, b.b, b.material)
            assertTrue("new bridge 2 base piece $b: $r", r is AddResult.Ok)
            base = (r as AddResult.Ok).state
        }
        val passed = BridgeRules.test(base)
        assertTrue("road plus two ropes carries the bicycle", passed is TestResult.Passed)
        val worst = BridgeRules.pictures(base).filter { !it.unstable }.maxOf { it.utilisation.max() }
        assertEquals("bicycle strain is about 0.76", 0.76, worst, 0.02)
        var star = BridgeState(1)
        for (b in BridgeSolutions.allStar(1)!!) star = (BridgeRules.tryAdd(star, b.a, b.b, b.material) as AddResult.Ok).state
        assertEquals("cart all-star adds six pieces to the five-piece base", 11, star.beams.size)
        assertEquals("cart all-star costs about 756", 756.0, BridgeRules.usedInk(star).toDouble(), 5.0)
        assertTrue("cart all-star reaches the ink star", BridgeRules.inkStar(star))
        assertTrue("cart crosses", BridgeRules.test(star, VehicleKind.CART) is TestResult.Passed)
    }

    @Test
    fun noWoodenPieceMayCoverAnotherPiece() {
        var st = BridgeState(0)
        st = (BridgeRules.tryAdd(st, p(0f, 0f), p(50f, 0f), Material.WOOD) as AddResult.Ok).state
        st = (BridgeRules.tryAdd(st, p(50f, 0f), p(100f, 0f), Material.WOOD) as AddResult.Ok).state
        val over = BridgeRules.tryAdd(st, p(0f, 0f), p(100f, 0f), Material.WOOD)
        assertTrue("a 100-unit beam over two 50s is refused", over is AddResult.Refused && (over as AddResult.Refused).reason == AddResult.Reason.OVERLAP)
        val long = (BridgeRules.tryAdd(BridgeState(0), p(0f, 0f), p(100f, 0f), Material.WOOD) as AddResult.Ok).state
        val short = BridgeRules.tryAdd(long, p(0f, 0f), p(50f, 0f), Material.WOOD)
        assertTrue("a 50-unit beam over half of a 100 is refused", short is AddResult.Refused && (short as AddResult.Refused).reason == AddResult.Reason.OVERLAP)
        val bad = BridgeState(0, beams = listOf(Beam.of(p(0f, 0f), p(50f, 0f)), Beam.of(p(0f, 0f), p(100f, 0f))))
        assertTrue("a saved overlapping bridge is refused", runCatching { BridgeCodec.decode(BridgeCodec.encode(bad)) }.isFailure)
        for (i in BridgeLevels.all.indices) {
            for (cand in BridgeSearch.candidates(i)) {
                for (k in cand.beams.indices) {
                    val b = cand.beams[k]
                    if (b.material != Material.WOOD) continue
                    val earlier = BridgeState(i, beams = cand.beams.take(k))
                    assertFalse("search design has overlapping wood on bridge ${i + 1}: $b", BridgeRules.overlapsExisting(earlier, b.a, b.b))
                }
            }
        }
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
                        val r = BridgeRules.tryAdd(state, a, b, m)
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
    fun vehiclesHaveTwoAxlesWeightAndLengthAndFivePictures() {
        for (kind in VehicleKind.entries) {
            val v = Vehicles.of(kind)
            assertTrue("${kind.name} weight", v.weight > 0f)
            assertTrue("${kind.name} length", v.length > 0f)
        }
        assertTrue("the bus is long", Vehicles.bus.length > Vehicles.foot.length * 2)
        assertTrue("the elephant is short and very heavy", Vehicles.elephant.length < Vehicles.cart.length && Vehicles.elephant.weight > Vehicles.bus.weight)
        val foot = BridgeRules.pictures(BridgeState(0))
        assertEquals(5, foot.size)
        assertTrue("on foot uses Fox and Owl with two axles", foot.all { it.vehicle == VehicleKind.ON_FOOT && it.axleXs.size == 2 })
        val bike = BridgeRules.pictures(BridgeState(0), VehicleKind.BICYCLE)
        assertEquals(5, bike.size)
        assertTrue("bicycle pictures carry two axles", bike.all { it.vehicle == VehicleKind.BICYCLE && it.axleXs.size == 2 })
    }

    @Test
    fun levelsAreFourWideEnoughProblemsWithATenCellLimit() {
        assertEquals(7, BridgeLevels.all.size)
        assertTrue(BridgeLevels.all.all { it.cells <= 6 })
        assertEquals("seven bridges have seven levels so far", 7, BridgeLevels.all.size)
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
        val r = BridgeRules.tryAdd(BridgeState(6), Pt(100f, -50f), Pt(200f, -50f), Material.WOOD)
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
        val r = BridgeRules.tryAdd(BridgeState(5), Pt(50f, 50f), Pt(150f, 0f), Material.WOOD)
        assertTrue("a brace through the boat is refused", r is AddResult.Refused && r.reason == AddResult.Reason.BLOCKED)
        assertEquals("five cells", 250f, level.gap)
    }

    @Test
    fun aNewCodecKeepsMaterialsAndRefusesOldOrBlockedFiles() {
        val state = road(BridgeState(1), 0f, 50f)
        val rope = (BridgeRules.tryAdd(state, p(0f, -100f), p(50f, 0f), Material.ROPE) as AddResult.Ok).state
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
