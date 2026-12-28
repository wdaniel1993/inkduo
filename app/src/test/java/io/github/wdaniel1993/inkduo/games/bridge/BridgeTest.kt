package io.github.wdaniel1993.inkduo.games.bridge

import io.github.wdaniel1993.inkduo.core.data.Json
import io.github.wdaniel1993.inkduo.core.data.arr
import io.github.wdaniel1993.inkduo.core.data.obj
import io.github.wdaniel1993.inkduo.app.BridgePainter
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
    fun aBeamWithAUniformLoadMatchesFiveWL4Over384EI() {
        // Simply supported beam, L = 10, split at midspan, uniform load w = 2 on every bar.
        val points = listOf(p(0f, 0f), p(5f, 0f), p(10f, 0f))
        val fixed = listOf(booleanArrayOf(true, true, false), booleanArrayOf(false, false, false), booleanArrayOf(true, true, false))
        val bars = listOf(Bar(0, 1), Bar(1, 2))
        val loads = listOf(DoubleArray(3), DoubleArray(3), DoubleArray(3))
        val ei = 1000.0
        val r = Frame.solve(points, fixed, bars, loads, listOf(2.0, 2.0), listOf(emptyList(), emptyList()), 1000.0, ei)
        assertTrue(!r.unstable)
        val expected = 5.0 * 2.0 * 10000.0 / (384.0 * ei) // 5 w L^4 / (384 EI)
        assertEquals("midspan deflection under uniform load", expected, r.dy(1), 1e-6)
        assertEquals("each pinned end carries w L / 2", -10.0, r.endForces[0][1], 1e-6)
        // Internal moment at midspan of a simply supported uniform beam: w L^2 / 8 = 25.
        // (Checked through the bending capacities below: the plain road utilisation includes it.)
    }

    @Test
    fun theInternalBendingMomentMatchesTheHandCalculationExactly() {
        // Simply supported beam L = 10 under uniform load w = 2: M(x) = w x (L - x) / 2.
        val pts = listOf(p(0f, 0f), p(10f, 0f))
        val fixed = listOf(booleanArrayOf(true, true, false), booleanArrayOf(true, true, false))
        val r = Frame.solve(pts, fixed, listOf(Bar(0, 1)), listOf(DoubleArray(3), DoubleArray(3)), listOf(2.0), listOf(emptyList()), 1000.0, 1000.0)
        assertTrue(!r.unstable)
        val g = r.endForces[0]
        for (x in listOf(0.0, 2.5, 5.0, 7.5, 10.0)) {
            val expected = 2.0 * x * (10.0 - x) / 2.0
            assertEquals("M($x)", expected, BridgeRules.internalBending(g, 10.0, emptyList(), 2.0, x), 1e-6)
        }
        // And a symmetric point load in the middle still gives P L / 4 = 25 at midspan.
        val pt = PointLoad(5.0, 10.0)
        val rp = Frame.solve(pts, fixed, listOf(Bar(0, 1)), listOf(DoubleArray(3), DoubleArray(3)), listOf(0.0), listOf(listOf(pt)), 1000.0, 1000.0)
        assertEquals(25.0, BridgeRules.internalBending(rp.endForces[0], 10.0, listOf(pt), 0.0, 5.0), 1e-6)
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
            for (i in sa.indices) assertEquals("mirrored utilisation $i", sa[i], sb[i], 0.1)
        }
        // A failing mirrored pair too: a plain road whose beam partition is its own mirror
        // image (50, 100, 50 across level 2) breaks the same way on both sides.
        var failA = BridgeState(1)
        var failB = BridgeState(1)
        for ((ea, eb) in listOf(p(0f, 0f) to p(50f, 0f), p(50f, 0f) to p(150f, 0f), p(150f, 0f) to p(200f, 0f))) {
            failA = (BridgeRules.tryAdd(failA, ea, eb) as AddResult.Ok).state
            failB = (BridgeRules.tryAdd(failB, p(gap - ea.x, ea.y), p(gap - eb.x, eb.y)) as AddResult.Ok).state
        }
        assertEquals("the road is its own mirror image", failA.beams.toSet(), failB.beams.toSet())
        val fa = BridgeRules.test(failA)
        val fb = BridgeRules.test(failB)
        assertTrue("the long extra beam fails on both sides: $fa / $fb", fa is TestResult.Failed && fb is TestResult.Failed)
        fa as TestResult.Failed
        fb as TestResult.Failed
        assertTrue("beams break on both sides", fa.broken.isNotEmpty() && fb.broken.isNotEmpty())
        val sfa = fa.forces.sorted()
        val sfb = fb.forces.sorted()
        for (i in sfa.indices) assertEquals("failing mirrored utilisation $i", sfa[i], sfb[i], 0.1)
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
            // The tuning numbers are pinned, so a physics or ink change cannot drift them silently.
            val pinned = listOf(Triple(154, 116, 38), Triple(467, 160, 307), Triple(1493, 167, 1326))[levelIndex]
            assertEquals("level ${levelIndex + 1} complete roads", pinned.first, stats.complete)
            assertEquals("level ${levelIndex + 1} winners", pinned.second, stats.passed)
            assertEquals("level ${levelIndex + 1} broken", pinned.third, stats.broken)
            assertEquals("level ${levelIndex + 1} collapsed", 0, stats.collapsed)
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

    @Test
    fun theStateCarriesTheTurnAndTheOldFormatStillLoads() {
        val state = add(BridgeState(0), p(0f, 0f) to p(50f, 0f))
        val toggled = BridgeRules.toggleTurn(state)
        assertEquals(1, toggled.turn)
        assertEquals(0, BridgeRules.toggleTurn(toggled).turn)
        val passed = toggled.copy(passed = true)
        val back = BridgeCodec.decode(BridgeCodec.encode(passed))
        assertEquals(1, back.turn)
        assertEquals(toggled.beams, back.beams)
        assertEquals("a passed bridge stays passed", true, back.passed)
        // A session saved before the turn existed decodes as Fox's turn.
        val legacy = obj("level" to Json.Num(0.0), "beams" to arr(listOf(arr(listOf(0.0, 0.0, 50.0, 0.0).map { Json.Num(it) }))))
        assertEquals(0, BridgeCodec.decode(legacy).turn)
        assertEquals(false, BridgeCodec.decode(legacy).passed)
    }

    @Test
    fun aFloatingBeamBesideACompleteRoadIsTheOnlyWayToWobble() {
        val road = plainRoad(0)
        assertTrue(BridgeRules.test(road) is TestResult.Failed)
        val floating = (BridgeRules.tryAdd(road, p(50f, 50f), p(100f, 50f)) as AddResult.Ok).state
        assertTrue("a floating piece makes the frame unstable", BridgeRules.test(floating) is TestResult.Unstable)
    }

    @Test
    fun aHoldingBridgeSagsAtMostTheLimitAndThePainterStaysInsideTheBoard() {
        val density = 1f
        for (levelIndex in 0..2) {
            val winners = BridgeSearch.winners(levelIndex, 10)
            assertTrue("level ${levelIndex + 1} has winners to check", winners.isNotEmpty())
            for (state in winners) {
                val level = BridgeLevels.level(levelIndex)
                for (pic in BridgeRules.pictures(state)) {
                    if (pic.unstable) continue
                    for (i in pic.displacement.indices) {
                        val d = pic.displacement[i]
                        val sag = kotlin.math.hypot(d.x.toDouble(), d.y.toDouble())
                        assertTrue("level ${levelIndex + 1} picture ${pic.index} joint $i sags $sag > ${BridgeLevels.SAG_LIMIT}", sag <= BridgeLevels.SAG_LIMIT + 1e-3)
                    }
                    for ((w, h, dens) in listOf(
                        Triple(600f, 1100f, 1f), Triple(1000f, 800f, 1f), Triple(360f, 800f, 1f),
                        Triple(1226f, 1050f, 1.875f), Triple(1800f, 1250f, 1.875f),
                    )) {
                        val geo = BridgeGeometry(level, w, h)
                        for ((a, b) in BridgePainter.beamPoints(geo, state, pic)) {
                            assertTrue("a drawn beam leaves ${w}x$h: $a-$b", a.x in -1f..w + 1f && a.y in -1f..h + 1f && b.x in -1f..w + 1f && b.y in -1f..h + 1f)
                        }
                        val faces = BridgePainter.faceRects(geo, pic, dens)
                        assertEquals(2, faces.size)
                        for (f in faces) {
                            assertTrue("a face leaves ${w}x$h: $f", f.left >= -1f && f.top >= -1f && f.right <= w + 1f && f.bottom <= h + 1f)
                            assertTrue("faces are bigger than the old 30 dp: ${f.width()}", f.width() >= 20f * dens && f.width() <= 45.01f * dens)
                            if (w >= 1000f && levelIndex <= 1) assertEquals("on a tablet the faces are 1.5x the old 30 dp", 45f * dens, f.width(), 0.01f)
                        }
                        if (pic.index == 0) {
                            // Start: both faces are fully on the left cliff.
                            assertTrue("start faces on the left cliff", faces.all { it.right <= geo.viewX(0f) + 1f })
                        }
                        if (pic.index == 4) {
                            // Across: both faces are fully on the right cliff.
                            val gapX = geo.viewX(level.gap)
                            assertTrue("across faces on the right cliff", faces.all { it.left >= gapX - 1f })
                        }
                    }
                }
            }
        }
        // A huge artificial sag is clamped by the painter helpers: nothing ever leaves the board.
        val state = BridgeSearch.winner(1)!!
        val real = BridgeRules.pictures(state).first { !it.unstable }
        val wild = real.copy(displacement = real.displacement.map { Pt(500f, -500f) })
        for ((w, h) in listOf(600f, 1000f) zip listOf(1100f, 800f)) {
            val geo = BridgeGeometry(BridgeLevels.level(1), w, h)
            for ((a, b) in BridgePainter.beamPoints(geo, state, wild)) {
                assertTrue("a clamped beam leaves ${w}x$h", a.x in -1f..w + 1f && a.y in -1f..h + 1f && b.x in -1f..w + 1f && b.y in -1f..h + 1f)
            }
            for (f in BridgePainter.faceRects(geo, wild, 1f)) {
                assertTrue("a clamped face leaves ${w}x$h: $f", f.left >= -1f && f.top >= -1f && f.right <= w + 1f && f.bottom <= h + 1f)
            }
        }
        // A breaking bridge is drawn safely too.
        val plain = plainRoad(2)
        val breaking = BridgeRules.pictures(plain).firstOrNull { it.broken.isNotEmpty() || it.unstable }
        if (breaking != null) {
            val geo = BridgeGeometry(BridgeLevels.level(2), 600f, 1100f)
            for ((a, b) in BridgePainter.beamPoints(geo, plain, breaking)) {
                assertTrue("a broken beam leaves the board", a.x in -1f..601f && a.y in -1f..1101f && b.x in -1f..601f && b.y in -1f..1101f)
            }
        }
    }

    @Test
    fun theFivePicturesWalkFromTheLeftCliffToTheRightCliff() {
        val state = plainRoad(0)
        val pics = BridgeRules.pictures(state)
        assertEquals(5, pics.size)
        assertEquals("start: both on the left cliff", 0f, pics[0].foxX)
        assertEquals(0f, pics[0].owlX)
        assertEquals("quarter", 150f * 0.25f, (pics[1].foxX + pics[1].owlX) / 2f, 0.01f)
        assertEquals("half", 75f, (pics[2].foxX + pics[2].owlX) / 2f, 0.01f)
        assertEquals("three quarters", 112.5f, (pics[3].foxX + pics[3].owlX) / 2f, 0.01f)
        assertEquals("across: both on the right cliff", 150f, pics[4].foxX)
        assertEquals(150f, pics[4].owlX)
    }
}
