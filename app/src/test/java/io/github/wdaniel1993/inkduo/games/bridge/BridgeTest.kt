package io.github.wdaniel1993.inkduo.games.bridge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class BridgeTest {

    private val l1 = BridgeState(0)
    private val l2 = BridgeState(1)
    private val l3 = BridgeState(2)

    private fun p(x: Float, y: Float) = Pt(x, y)

    private fun add(state: BridgeState, vararg pairs: Pair<Pt, Pt>): BridgeState {
        var s = state
        for ((a, b) in pairs) {
            val r = BridgeRules.tryAdd(s, a, b)
            assertTrue("beam $a-$b should be accepted, got $r", r is AddResult.Ok)
            s = (r as AddResult.Ok).state
        }
        return s
    }

    // ---------- stiffness method against hand calculations ----------

    @Test
    fun aTwoBarTrussCarriesHalfTheLoadTimesRootTwoInEachBar() {
        val points = listOf(p(0f, 0f), p(2f, 0f), p(1f, 1f))
        val bars = listOf(Bar(0, 2), Bar(1, 2))
        val load = listOf(p(0f, 0f), p(0f, 0f), p(0f, 100f))
        val result = Truss.solve(points, listOf(true, true, false), bars, load)
        assertTrue(!result.unstable)
        val expected = 100.0 / Math.sqrt(2.0)
        assertEquals("hand calculation: each 45 degree bar takes F/sqrt(2) in tension", expected, result.forces[0], 1e-6)
        assertEquals(expected, result.forces[1], 1e-6)
        assertTrue("displacement is downward", result.displacement[2].y > 0f)
    }

    @Test
    fun anUpwardLoadPutsTheSameBarsInCompression() {
        val points = listOf(p(0f, 0f), p(2f, 0f), p(1f, 1f))
        val bars = listOf(Bar(0, 2), Bar(1, 2))
        val load = listOf(p(0f, 0f), p(0f, 0f), p(0f, -100f))
        val result = Truss.solve(points, listOf(true, true, false), bars, load)
        val expected = 100.0 / Math.sqrt(2.0)
        assertEquals(-expected, result.forces[0], 1e-6)
        assertEquals(-expected, result.forces[1], 1e-6)
    }

    @Test
    fun aStraightChainWithAFreeJointIsUnstable() {
        val points = listOf(p(0f, 0f), p(100f, 0f), p(200f, 0f))
        val bars = listOf(Bar(0, 1), Bar(1, 2))
        val result = Truss.solve(points, listOf(true, false, true), bars, listOf(p(0f, 0f), p(0f, 50f), p(0f, 0f)))
        assertTrue("a mechanism is reported unstable", result.unstable)
    }

    @Test
    fun aSimpleTriangleIsStableAndCarriesTheLoad() {
        // Apex at (50,0) on two bars from the cliff anchors (0,0) and (0,50); the load pulls down.
        val points = listOf(p(0f, 0f), p(0f, 50f), p(50f, 0f))
        val bars = listOf(Bar(0, 2), Bar(1, 2))
        val result = Truss.solve(points, listOf(true, true, false), bars, listOf(p(0f, 0f), p(0f, 0f), p(0f, 60f)))
        assertTrue(!result.unstable)
        val f1 = result.forces[0]
        val f2 = result.forces[1]
        // Vertical equilibrium at the apex: the diagonal's vertical component plus the load is zero
        // (y grows downward, so tension would pull the apex down: a negative force is compression).
        val vertical = f1 * 0.0 + f2 * (50.0 / Math.hypot(50.0, 50.0)) + 60.0
        assertEquals("vertical equilibrium", 0.0, vertical, 1e-6)
        assertTrue("the diagonal bar is in compression", f2 < 0.0)
    }

    @Test
    fun mirroredTrussesGiveTheSameForces() {
        val points = listOf(p(0f, 0f), p(200f, 0f), p(100f, 0f), p(0f, 50f))
        val bars = listOf(Bar(0, 2), Bar(2, 1), Bar(3, 2))
        val load = listOf(p(0f, 0f), p(0f, 0f), p(0f, 75f), p(0f, 0f))
        val fixed = listOf(true, true, false, true)
        val first = Truss.solve(points, fixed, bars, load)
        // Mirror x -> 200 - x.
        val mirroredPoints = points.map { p(200f - it.x, it.y) }
        // Mirroring swaps which anchor the road beams meet: bar 0 (A-M) becomes the B-M beam.
        val mirroredBars = listOf(Bar(1, 2), Bar(0, 2), Bar(2, 3))
        val mirrored = Truss.solve(mirroredPoints, fixed, mirroredBars, load)
        assertTrue(!first.unstable && !mirrored.unstable)
        assertEquals("road beam A-M mirrors to B-M", first.forces[0], mirrored.forces[1], 1e-4)
        assertEquals("road beam M-B mirrors to M-A", first.forces[1], mirrored.forces[0], 1e-4)
        assertEquals("the brace is its own mirror image", first.forces[2], mirrored.forces[2], 1e-4)
        for (i in points.indices) {
            assertEquals("x mirrored", first.displacement[i].x, -mirrored.displacement[i].x, 1e-3f)
            assertEquals("y equal", first.displacement[i].y, mirrored.displacement[i].y, 1e-3f)
        }
    }

    // ---------- bridge rules ----------

    @Test
    fun snappingFindsAnchorsGridAndRefusesFarPoints() {
        val level = BridgeLevels.level(1)
        assertEquals(p(0f, 0f), BridgeRules.snap(level, p(12f, 8f)))
        assertEquals(p(100f, 0f), BridgeRules.snap(level, p(108f, 14f)))
        assertEquals(p(200f, 50f), BridgeRules.snap(level, p(194f, 61f)))
        assertNull(BridgeRules.snap(level, p(125f, 25f)))
    }

    @Test
    fun aBeamTakesInkAndIsRefusedWhenTooLongTooExpensiveOrTwice() {
        var s = l1
        val ok = BridgeRules.tryAdd(s, p(0f, 0f), p(100f, 0f))
        assertTrue(ok is AddResult.Ok)
        s = (ok as AddResult.Ok).state
        assertEquals(100f, BridgeRules.usedInk(s), 0.01f)
        assertEquals(100f, BridgeRules.inkLeft(s), 0.01f)
        assertEquals(AddResult.Refused(AddResult.Reason.DUPLICATE), BridgeRules.tryAdd(s, p(100f, 0f), p(0f, 0f)))
        val tooLong = BridgeRules.tryAdd(BridgeState(2), p(0f, 0f), p(150f, 0f))
        assertEquals(AddResult.Refused(AddResult.Reason.TOO_LONG), tooLong)
        assertEquals(AddResult.Refused(AddResult.Reason.SAME_POINT), BridgeRules.tryAdd(s, p(50f, 0f), p(50f, 0f)))
        // 150 of the 200 ink is gone: a 100 unit beam no longer fits.
        val spent = add(l1, p(0f, 0f) to p(100f, 0f), p(0f, 0f) to p(0f, 50f))
        assertEquals(50f, BridgeRules.inkLeft(spent), 0.01f)
        assertEquals(AddResult.Refused(AddResult.Reason.NO_INK), BridgeRules.tryAdd(spent, p(100f, 0f), p(200f, 0f)))
    }

    @Test
    fun levelOneHasTwoSolutionsAndAPlainRoadPasses() {
        val plain = add(l1, p(0f, 0f) to p(100f, 0f))
        assertTrue("a single road beam closes the road", BridgeRules.roadComplete(plain))
        assertTrue("level 1 plain road passes", BridgeRules.test(plain) is TestResult.Passed)

        val braced = add(l1, p(0f, 0f) to p(50f, 0f), p(50f, 0f) to p(100f, 0f), p(50f, 0f) to p(0f, 50f))
        assertTrue(BridgeRules.roadComplete(braced))
        assertTrue("level 1 solution 2 passes", BridgeRules.test(braced) is TestResult.Passed)
        assertTrue("both fit the ink", BridgeRules.usedInk(braced) <= 200f)
    }

    @Test
    fun levelTwoNeedsSupportsAndHasTwoSolutions() {
        val plain = add(l2, p(0f, 0f) to p(100f, 0f), p(100f, 0f) to p(200f, 0f))
        assertTrue(BridgeRules.roadComplete(plain))
        assertTrue("a plain road must fail from level 2 on", BridgeRules.test(plain) is TestResult.Unstable)

        val oneBrace = add(l2, p(0f, 0f) to p(100f, 0f), p(100f, 0f) to p(200f, 0f), p(100f, 0f) to p(0f, 50f))
        assertTrue(BridgeRules.usedInk(oneBrace) <= 350f)
        assertTrue("level 2 solution 1 passes: ${BridgeRules.test(oneBrace)}", BridgeRules.test(oneBrace) is TestResult.Passed)

        val twoBraces = add(
            l2,
            p(0f, 0f) to p(50f, 0f), p(50f, 0f) to p(150f, 0f), p(150f, 0f) to p(200f, 0f),
            p(50f, 0f) to p(0f, 50f), p(150f, 0f) to p(200f, 50f),
        )
        assertTrue("level 2 solution 2 fits the ink: ${BridgeRules.usedInk(twoBraces)}", BridgeRules.usedInk(twoBraces) <= 350f)
        assertTrue(BridgeRules.roadComplete(twoBraces))
        assertTrue("level 2 solution 2 passes: ${BridgeRules.test(twoBraces)}", BridgeRules.test(twoBraces) is TestResult.Passed)
    }

    @Test
    fun levelThreeIsWideWithLittleInkAndAlsoHasTwoSolutions() {
        val plainRoad = add(l3, p(0f, 0f) to p(100f, 0f), p(100f, 0f) to p(150f, 0f), p(150f, 0f) to p(250f, 0f))
        assertTrue("a plain road must fail from level 2 on", BridgeRules.test(plainRoad) is TestResult.Unstable)

        val longRight = add(
            l3,
            p(0f, 0f) to p(100f, 0f), p(100f, 0f) to p(200f, 0f), p(200f, 0f) to p(250f, 0f),
            p(100f, 0f) to p(0f, 50f), p(200f, 0f) to p(250f, 50f),
        )
        assertTrue("level 3 solution 1 fits: ${BridgeRules.usedInk(longRight)}", BridgeRules.usedInk(longRight) <= 480f)
        assertTrue("level 3 solution 1 passes: ${BridgeRules.test(longRight)}", BridgeRules.test(longRight) is TestResult.Passed)

        val longLeft = add(
            l3,
            p(0f, 0f) to p(100f, 0f), p(100f, 0f) to p(150f, 0f), p(150f, 0f) to p(250f, 0f),
            p(100f, 0f) to p(0f, 50f), p(150f, 0f) to p(250f, 50f),
        )
        assertTrue("level 3 solution 2 fits: ${BridgeRules.usedInk(longLeft)}", BridgeRules.usedInk(longLeft) <= 480f)
        assertTrue("level 3 solution 2 passes: ${BridgeRules.test(longLeft)}", BridgeRules.test(longLeft) is TestResult.Passed)
    }

    @Test
    fun aBeamBreaksAboveItsLimitAndTheWeakestIsNamed() {
        val brace = add(l2, p(0f, 0f) to p(100f, 0f), p(100f, 0f) to p(200f, 0f), p(100f, 0f) to p(0f, 50f))
        val heavy = BridgeRules.test(brace, roadLoad = 2000.0)
        assertTrue("heavy load breaks the truss", heavy is TestResult.Failed)
        heavy as TestResult.Failed
        assertTrue("something breaks", heavy.broken.isNotEmpty())
        assertTrue("broken bars exceed the limit", heavy.broken.all { i ->
            val f = heavy.forces[i]
            f > BridgeLevels.TENSION_MAX || f < -BridgeLevels.COMPRESSION_MAX
        })
        assertEquals("the weakest is the worst loaded bar", heavy.forces.indices.maxByOrNull { i ->
            abs(heavy.forces[i]) / if (heavy.forces[i] >= 0) BridgeLevels.TENSION_MAX else BridgeLevels.COMPRESSION_MAX
        }, heavy.weakest)
        assertEquals("the same bridge gives the same result", heavy.forces, (BridgeRules.test(brace, roadLoad = 2000.0) as TestResult.Failed).forces)
    }

    @Test
    fun theWeakestBeamOfAHoldingBridgeIsTheMostLoadedOne() {
        val braced = add(l2, p(0f, 0f) to p(100f, 0f), p(100f, 0f) to p(200f, 0f), p(0f, 50f) to p(100f, 0f))
        val result = BridgeRules.test(braced)
        assertTrue(result is TestResult.Passed)
        result as TestResult.Passed
        assertEquals("the brace carries the most load", 2, BridgeRules.weakest(result.forces))
        assertTrue("the brace is in compression, the road in tension", result.forces[2] < 0.0 && result.forces[0] > 0.0)
    }

    @Test
    fun removingABeamGivesItsInkBack() {
        val two = add(l1, p(0f, 0f) to p(50f, 0f), p(50f, 0f) to p(100f, 0f))
        val after = BridgeRules.remove(two, 1)
        assertEquals(1, after.beams.size)
        assertEquals(50f, BridgeRules.usedInk(after), 0.01f)
        assertTrue("without the second beam the road is open", !BridgeRules.roadComplete(after))
    }
}
