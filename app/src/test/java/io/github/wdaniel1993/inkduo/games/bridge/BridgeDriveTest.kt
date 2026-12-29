package io.github.wdaniel1993.inkduo.games.bridge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The bridge test drive: plan over the five known positions, interpolation, timing. */
class BridgeDriveTest {

    private fun roadOn(level: Int): BridgeState {
        var st = BridgeState(level)
        val levelDef = BridgeLevels.level(level)
        var x = 0
        while (x < levelDef.cells) {
            val r = BridgeRules.tryAdd(st, Pt(x * BridgeLevels.GRID, 0f), Pt((x + 1) * BridgeLevels.GRID, 0f), Material.WOOD)
            st = (r as AddResult.Ok).state
            x += 1
        }
        return st
    }

    @Test
    fun thePlanReadsHoldOrBreakOnlyOffTheFiveKnownPictures() {
        val winner = BridgeSearch.winner(0)
        assertNotNull("a bridge 1 winner exists", winner)
        val ok = BridgeDrive.plan(winner!!, BridgeLevels.level(0).vehicle)
        assertEquals(5, ok.pictures.size)
        assertTrue("a winner passes", ok.result is TestResult.Passed)
        assertEquals("a pass breaks nowhere", -1, ok.breakAt)
        assertEquals("a pass drives the whole 5 seconds", BridgeDrive.DURATION_MS, ok.failTimeMs)

        val plain = BridgeDrive.plan(roadOn(0), BridgeLevels.level(0).vehicle)
        val result = plain.result
        assertTrue("a plain road fails", result is TestResult.Failed)
        assertTrue("it breaks at one of the five positions", plain.breakAt in 0..4)
        val firstBroken = plain.pictures.indexOfFirst { !it.unstable && it.broken.isNotEmpty() }
        assertEquals("the break time is the first breaking picture", firstBroken, plain.breakAt)
        assertEquals(
            "the break happens at that picture's share of the drive",
            (plain.breakAt / 4f * BridgeDrive.DURATION_MS).toLong(),
            plain.failTimeMs,
        )
        // The four positions before the break show no broken beam; the break is decided only by test().
        for (p in 0 until plain.breakAt) {
            assertTrue("picture $p before the break is intact", plain.pictures[p].broken.isEmpty() && !plain.pictures[p].unstable)
        }
    }

    @Test
    fun aFailedDriveBreaksAtItsFirstBrokenPictureNotAtAnEarlierUnstableOne() {
        val pics = BridgeRules.pictures(roadOn(0), BridgeLevels.level(0).vehicle).mapIndexed { i, p ->
            when (i) {
                1 -> p.copy(unstable = true, broken = emptyList())
                2 -> p.copy(unstable = false, broken = listOf(0))
                else -> p.copy(unstable = false, broken = emptyList())
            }
        }
        val failed = TestResult.Failed(broken = listOf(0), weakest = 0, forces = emptyList())
        assertEquals(
            "an unstable picture before the break does not move the break (BridgeRules.test skips it)",
            2, BridgeDrive.breakIndex(failed, pics),
        )
        assertEquals("an unstable drive stops at its first unstable picture", 1, BridgeDrive.breakIndex(TestResult.Unstable, pics))
        assertEquals("a pass never breaks", -1, BridgeDrive.breakIndex(TestResult.Passed(emptyList()), pics))
    }

    @Test
    fun interpolationBlendsOnlyBetweenTheKnownPositions() {
        val level = BridgeLevels.level(0)
        val state = roadOn(0)
        val pics = BridgeRules.pictures(state, level.vehicle)
        assertEquals(5, pics.size)

        val atStart = BridgeDrive.interpolate(pics, 0f)
        assertEquals(pics[0].displacement, atStart.displacement)
        assertEquals(pics[0].axleXs, atStart.axleXs)
        val atEnd = BridgeDrive.interpolate(pics, 1f)
        assertEquals(pics[4].displacement, atEnd.displacement)
        assertEquals(pics[4].axleXs, atEnd.axleXs)
        assertEquals("clamped below zero", pics[0].displacement, BridgeDrive.interpolate(pics, -2f).displacement)
        assertEquals("clamped above one", pics[4].displacement, BridgeDrive.interpolate(pics, 3f).displacement)

        // A quarter of the way from position 0 to position 1 is the exact midpoint.
        val mid = BridgeDrive.interpolate(pics, 0.125f)
        for (k in pics[0].displacement.indices) {
            val a = pics[0].displacement[k]
            val b = pics[1].displacement[k]
            val got = mid.displacement[k]
            assertEquals("node $k x", (a.x + b.x) / 2f, got.x, 1e-4f)
            assertEquals("node $k y", (a.y + b.y) / 2f, got.y, 1e-4f)
        }
        for (k in pics[0].axleXs.indices) {
            assertEquals("axle $k", (pics[0].axleXs[k] + pics[1].axleXs[k]) / 2f, mid.axleXs[k], 1e-4f)
        }
        for (k in pics[0].utilisation.indices) {
            assertEquals("utilisation $k", (pics[0].utilisation[k] + pics[1].utilisation[k]) / 2.0, mid.utilisation[k], 1e-6)
        }
        // Interpolated frames never carry break marks of their own: the plan decides the break.
        val onKnown = BridgeDrive.interpolate(pics, 0.5f)
        assertTrue("no break marks in a blended frame", onKnown.broken.isEmpty())
        assertFalse("a blended frame is never marked unstable", onKnown.unstable)
        assertEquals("the blended picture keeps the drive's vehicle", level.vehicle, mid.vehicle)
    }

    @Test
    fun everyPinnedDesignStillWinsItsDrive() {
        for (i in BridgeLevels.all.indices) {
            val designs = listOfNotNull(BridgeSolutions.allStar(i), BridgeSolutions.smallest(i))
            assertTrue("bridge ${i + 1} has a pinned design", designs.isNotEmpty())
            for ((k, design) in designs.withIndex()) {
                var st = BridgeState(i)
                for (b in design) st = (BridgeRules.tryAdd(st, b.a, b.b, b.material) as AddResult.Ok).state
                val plan = BridgeDrive.plan(st, BridgeLevels.level(i).vehicle)
                assertTrue("bridge ${i + 1} pinned design $k passes", plan.result is TestResult.Passed)
                assertEquals("bridge ${i + 1} pinned design $k drives without a break", -1, plan.breakAt)
                assertEquals("bridge ${i + 1} pinned design $k drives the full 5 s", BridgeDrive.DURATION_MS, plan.failTimeMs)
            }
        }
    }

    @Test
    fun timingIsAboutFiveSecondsPlusOneAndAHalfOnABreak() {
        assertEquals(5000L, BridgeDrive.DURATION_MS)
        assertEquals("break pause + fall + splash is about 1.5 s", 1500L, BridgeDrive.BREAK_PAUSE_MS + BridgeDrive.FALL_MS + BridgeDrive.SPLASH_MS)
        assertTrue("a short pause after the snap", BridgeDrive.BREAK_PAUSE_MS in 100L..400L)
        assertTrue("the fall is about a second", BridgeDrive.FALL_MS in 800L..1200L)
        assertTrue("the splash is short", BridgeDrive.SPLASH_MS in 100L..400L)
        // Onyx draws 4 to 6 pictures per second; normal screens draw smoothly (at least 20 fps).
        assertTrue("Onyx frame gap", BridgeDrive.ONYX_FRAME_MS in 167L..250L)
        assertTrue("smooth frame gap", BridgeDrive.SMOOTH_FRAME_MS in 1L..50L)
    }

    @Test
    fun drawnBendingIsFourTimesLargerCappedAtFifteenAndSmoothBetweenDots() {
        assertEquals("drawing scale is 4x", 4f, BridgeRules.DRAW_SAG_SCALE, 0f)
        assertEquals(Pt(4f, 8f), BridgeRules.clampedSag(Pt(1f, 2f)))
        val clamped = BridgeRules.clampedSag(Pt(10f, 0f))
        assertEquals("still capped at 15 units", 15f, kotlin.math.hypot(clamped.x.toDouble(), clamped.y.toDouble()).toFloat(), 1e-4f)
        var st = BridgeState(0)
        for (b in BridgeSolutions.allStar(0)!!) st = (BridgeRules.tryAdd(st, b.a, b.b, b.material) as AddResult.Ok).state
        val pic = BridgeRules.pictures(st).maxBy { p -> p.displacement.maxOf { kotlin.math.hypot(it.x.toDouble(), it.y.toDouble()) } }
        for (i in pic.nodes.indices) {
            if (pic.nodes[i].y != 0f) continue
            val expected = BridgeRules.clampedSag(pic.displacement[i]).y
            assertEquals("road curve goes through dot ${pic.nodes[i]}", expected, BridgeRules.roadSagAt(pic, pic.nodes[i].x), 1e-3f)
        }
        val road = pic.nodes.indices.map { pic.nodes[it].x }.distinct().sorted()
        var bentBetween = false
        for (k in 0 until road.size - 1) {
            val a = road[k]; val b = road[k + 1]
            if (b - a < 20f) continue
            val curve = BridgeRules.roadCurve(pic, Pt(a, 0f), Pt(b, 0f), 8)
            assertEquals(9, curve.size)
            assertEquals("curve starts at the drawn dot", BridgeRules.drawnPoint(pic, Pt(a, 0f)), curve.first())
            assertEquals("curve ends at the drawn dot", BridgeRules.drawnPoint(pic, Pt(b, 0f)), curve.last())
            for (q in curve) assertTrue("curve stays inside the sag limit", kotlin.math.abs(q.y) <= BridgeLevels.SAG_LIMIT + 1e-3f)
            val mid = BridgeRules.roadSagAt(pic, (a + b) / 2f)
            val linear = (BridgeRules.roadSagAt(pic, a) + BridgeRules.roadSagAt(pic, b)) / 2f
            if (kotlin.math.abs(mid - linear) > 1e-4f) bentBetween = true
        }
        assertTrue("the drawn curve bends between the dots", bentBetween)
    }

}
