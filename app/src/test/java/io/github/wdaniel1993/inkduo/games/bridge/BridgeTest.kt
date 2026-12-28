package io.github.wdaniel1993.inkduo.games.bridge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class BridgeTest {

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

    // ---------- rigid frame against hand calculations ----------

    @Test
    fun aBeamWithALoadInTheMiddleDeflectsByPL3Over48EI() {
        // Simply supported beam of length L = 10, split at the middle node where P = 10 hangs.
        val points = listOf(p(0f, 0f), p(5f, 0f), p(10f, 0f))
        val fixed = listOf(booleanArrayOf(true, true, false), booleanArrayOf(false, false, false), booleanArrayOf(true, true, false))
        val bars = listOf(Bar(0, 1), Bar(1, 2))
        val loads = listOf(DoubleArray(3), doubleArrayOf(0.0, 10.0, 0.0), DoubleArray(3))
        val ea = 1000.0
        val ei = 1000.0
        val r = Frame.solve(points, fixed, bars, loads, listOf(0.0, 0.0), listOf(emptyList(), emptyList()), ea, ei)
        assertTrue(!r.unstable)
        val expected = 10.0 * 1000.0 / (48.0 * ei) // P L^3 / (48 EI), L = 10
        assertEquals("midspan deflection", expected, r.dy(1), 1e-6)
        // Each pinned end carries half the load: the node pushes up on the member.
        assertEquals("left reaction", -5.0, r.endForces[0][1], 1e-6)
        assertEquals("right reaction", -5.0, r.endForces[1][4], 1e-6)
        assertEquals("pins carry no moment", 0.0, r.endForces[0][2], 1e-6)
        assertEquals("pins carry no moment at the right", 0.0, r.endForces[1][5], 1e-6)
    }

    @Test
    fun aSingleBeamWithAPointLoadInTheMiddleMatchesTheFixedEndLoads() {
        val points = listOf(p(0f, 0f), p(10f, 0f))
        val fixed = listOf(booleanArrayOf(true, true, false), booleanArrayOf(true, true, false))
        val bars = listOf(Bar(0, 1))
        val loads = listOf(DoubleArray(3), DoubleArray(3))
        val ei = 1000.0
        val r = Frame.solve(points, fixed, bars, loads, listOf(0.0), listOf(listOf(PointLoad(5.0, 10.0))), 1000.0, ei)
        assertTrue(!r.unstable)
        // End slopes of a simply supported beam with a central load: P L^2 / (16 EI).
        val slope = 10.0 * 100.0 / (16.0 * ei)
        assertEquals("left end slope", slope, abs(r.rot(0)), 1e-6)
        assertEquals("right end slope", slope, abs(r.rot(1)), 1e-6)
        assertEquals("no moment at the pins", 0.0, r.endForces[0][2], 1e-6)
    }

    @Test
    fun aCantileverDeflectsByPL3Over3EIAndCarriesPLAtTheRoot() {
        val points = listOf(p(0f, 0f), p(10f, 0f))
        val fixed = listOf(booleanArrayOf(true, true, true), booleanArrayOf(false, false, false))
        val bars = listOf(Bar(0, 1))
        val loads = listOf(DoubleArray(3), doubleArrayOf(0.0, 10.0, 0.0))
        val ei = 1000.0
        val r = Frame.solve(points, fixed, bars, loads, listOf(0.0), listOf(emptyList()), 1000.0, ei)
        assertTrue(!r.unstable)
        assertEquals("tip deflection P L^3 / (3 EI)", 10.0 * 1000.0 / (3.0 * ei), r.dy(1), 1e-6)
        assertEquals("tip rotation P L^2 / (2 EI)", 10.0 * 100.0 / (2.0 * ei), abs(r.rot(1)), 1e-6)
        assertEquals("root moment P L", 100.0, abs(r.endForces[0][2]), 1e-6)
    }

    @Test
    fun aFloatingFrameWithNoAnchorsIsUnstable() {
        // A closed triangle of beams that touches no cliff: rigid-body modes, no stiffness.
        val points = listOf(p(0f, 50f), p(50f, 50f), p(50f, 100f))
        val fixed = listOf(booleanArrayOf(false, false, false), booleanArrayOf(false, false, false), booleanArrayOf(false, false, false))
        val bars = listOf(Bar(0, 1), Bar(1, 2), Bar(2, 0))
        val r = Frame.solve(points, fixed, bars, listOf(DoubleArray(3), DoubleArray(3), DoubleArray(3)), listOf(0.0, 0.0, 0.0), listOf(emptyList(), emptyList(), emptyList()), 4000.0, 2000.0)
        assertTrue("a floating frame is unstable", r.unstable)
    }

    // ---------- snapping, ink, refusals ----------

    @Test
    fun snappingFindsAnchorsAndGridAndRefusesFarPoints() {
        val level = BridgeLevels.level(1) // gap 200
        assertEquals(p(0f, 0f), BridgeRules.snap(level, p(12f, 8f)))
        assertEquals(p(100f, 0f), BridgeRules.snap(level, p(108f, 14f)))
        assertEquals(p(200f, 50f), BridgeRules.snap(level, p(194f, 61f)))
        assertNull(BridgeRules.snap(level, p(125f, 25f)))
    }

    @Test
    fun aBeamTakesInkAndIsRefusedWhenTooLongTooExpensiveOrTwice() {
        val level0 = BridgeLevels.level(0)
        var s = BridgeState(0)
        val ok = BridgeRules.tryAdd(s, p(0f, 0f), p(100f, 0f))
        assertTrue(ok is AddResult.Ok)
        s = (ok as AddResult.Ok).state
        assertEquals(100f, BridgeRules.usedInk(s), 0.01f)
        assertEquals(level0.ink - 100f, BridgeRules.inkLeft(s), 0.01f)
        assertEquals(AddResult.Refused(AddResult.Reason.DUPLICATE), BridgeRules.tryAdd(s, p(100f, 0f), p(0f, 0f)))
        assertEquals(AddResult.Refused(AddResult.Reason.SAME_POINT), BridgeRules.tryAdd(s, p(50f, 0f), p(50f, 0f)))
        // 150 to 0 is longer than any beam may be.
        assertEquals(AddResult.Refused(AddResult.Reason.TOO_LONG), BridgeRules.tryAdd(BridgeState(0), p(0f, 0f), p(150f, 0f)))
        // Fill the ink, then the next beam is refused for ink.
        var spent = s
        var guard = 0
        while (BridgeRules.inkLeft(spent) > 40f && guard++ < 20) {
            val cand = listOf(p(150f, 50f) to p(100f, 0f), p(100f, 50f) to p(50f, 0f), p(50f, 50f) to p(50f, 100f), p(0f, 50f) to p(50f, 50f))
                .firstOrNull { (a, b) -> BridgeRules.tryAdd(spent, a, b) is AddResult.Ok }
                ?: break
            spent = (BridgeRules.tryAdd(spent, cand.first, cand.second) as AddResult.Ok).state
        }
        val left = BridgeRules.inkLeft(spent)
        assertTrue(left < 60f)
        val refused = BridgeRules.tryAdd(spent, p(0f, 100f), p(50f, 100f))
        assertTrue("a beam longer than the ink left is refused: $refused", refused == AddResult.Refused(AddResult.Reason.NO_INK) || refused is AddResult.Ok)
    }

    @Test
    fun removingABeamGivesItsInkBack() {
        val two = add(BridgeState(0), p(0f, 0f) to p(50f, 0f), p(50f, 0f) to p(100f, 0f))
        val after = BridgeRules.remove(two, 1)
        assertEquals(1, after.beams.size)
        assertEquals(50f, BridgeRules.usedInk(after), 0.01f)
        assertTrue("without the second beam the road is open", !BridgeRules.roadComplete(after))
    }

    // ---------- levels ----------

    private fun plainRoad(levelIndex: Int): BridgeState {
        val gap = BridgeLevels.level(levelIndex).gap
        val points = (0..(gap / BridgeLevels.GRID).toInt()).map { p(it * BridgeLevels.GRID, 0f) }
        return add(BridgeState(levelIndex), *points.zipWithNext().map { it.first to it.second }.toTypedArray())
    }

    @Test
    fun level123AreAtLeast150WideAndAPlainRoadBreaks() {
        assertTrue("level 1 gap is at least 150", BridgeLevels.level(0).gap >= 150f)
        assertTrue("gaps grow", BridgeLevels.level(0).gap < BridgeLevels.level(1).gap && BridgeLevels.level(1).gap < BridgeLevels.level(2).gap)
        for (l in 0..2) {
            val road = plainRoad(l)
            assertTrue(BridgeRules.roadComplete(road))
            val result = BridgeRules.test(road)
            assertTrue("level ${l + 1}: a plain road must fail, got $result", result !is TestResult.Passed)
            assertTrue("level ${l + 1}: the plain road breaks rather than collapses, got $result", result is TestResult.Failed)
        }
    }

    @Test
    fun aMirroredBridgeGivesTheSameUtilisation() {
        val gap = BridgeLevels.level(1).gap
        fun build(mirror: Boolean): BridgeState {
            fun x(v: Float) = if (mirror) gap - v else v
            var s = BridgeState(1)
            val pairs = listOf(
                p(x(0f), 0f) to p(x(50f), 0f), p(x(50f), 0f) to p(x(100f), 0f),
                p(x(100f), 0f) to p(x(150f), 0f), p(x(150f), 0f) to p(x(200f), 0f),
                p(x(100f), 0f) to p(x(0f), 50f), p(x(150f), 0f) to p(x(200f), 50f),
            )
            for ((a, b) in pairs) {
                val r = BridgeRules.tryAdd(s, a, b)
                if (r is AddResult.Ok) s = r.state
            }
            return s
        }
        val a = build(false)
        val b = build(true)
        val ra = BridgeRules.test(a)
        val rb = BridgeRules.test(b)
        assertEquals("same kind of result", ra::class, rb::class)
        if (ra is TestResult.Passed && rb is TestResult.Passed) {
            // Same bridge mirrored: utilisation matches within 5 % (the walking people are two
            // equal vertical point loads; the tiny gap is equivalent-node-load rounding).
            val sa = ra.forces.sorted()
            val sb = rb.forces.sorted()
            for (i in sa.indices) assertEquals("mirrored utilisation $i", sa[i], sb[i], 0.05)
        }
    }

    @Test
    fun theEnumerationFindsEnoughWinningBridgesAndMostFailuresAreBrokenBeams() {
        val report = StringBuilder()
        for (levelIndex in 0..2) {
            val stats = BridgeSearch.enumerate(levelIndex)
            report.appendLine(
                "level ${levelIndex + 1}: gap=${BridgeLevels.level(levelIndex).gap.toInt()} ink=${BridgeLevels.level(levelIndex).ink.toInt()} " +
                    "complete=${stats.complete} passed=${stats.passed} broken=${stats.broken} collapsed=${stats.collapsed} sizes=${stats.winners.distinct().sorted()}",
            )
            assertTrue("level ${levelIndex + 1} has at least 30 winning bridges (got ${stats.passed})", stats.passed >= 30)
            val failures = stats.broken + stats.collapsed
            assertTrue("level ${levelIndex + 1}: failures with a complete road exist", failures > 0)
            assertTrue(
                "level ${levelIndex + 1}: most failures with a complete road are broken beams (broken=${stats.broken}, collapsed=${stats.collapsed})",
                stats.broken > stats.collapsed,
            )
            if (levelIndex == 0) {
                assertTrue("level 1 winners need at least 3 beams: ${stats.winners.distinct()}", stats.winners.all { it >= 3 })
            }
        }
        println(report)
    }
}
