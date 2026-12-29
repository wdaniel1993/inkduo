package io.github.wdaniel1993.inkduo.app

import io.github.wdaniel1993.inkduo.R
import io.github.wdaniel1993.inkduo.games.bridge.BridgeLevels
import io.github.wdaniel1993.inkduo.games.bridge.BridgeRules
import io.github.wdaniel1993.inkduo.games.bridge.BridgeSearch
import io.github.wdaniel1993.inkduo.games.bridge.BridgeState
import io.github.wdaniel1993.inkduo.games.bridge.BridgeSolutions
import io.github.wdaniel1993.inkduo.games.bridge.AddResult
import io.github.wdaniel1993.inkduo.games.bridge.Material
import io.github.wdaniel1993.inkduo.games.bridge.Pt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

/**
 * One Bridge Builders story for the screenshots: every bridge is built freely with wood and
 * rope, tested (the test is the real drive; its clock is advanced step by step) and passed, then
 * a plain road breaks on bridge 1. The English and the German screenshot tests both call this,
 * so the text comes from the activity's own resources and every size runs the same story.
 */
object BridgeScreenScript {

    /** Short file-name word for each bridge's terrain (the screenshots name the shot with it). */
    val names: List<String> = listOf("", "towers", "boat", "rock", "anchors", "boatmiddle", "rockmiddle", "bus", "split", "wide")

    private val winnerCache = HashMap<Int, BridgeState>()

    /** The bridge to draw for [level]: the pinned all-star design (wood and rope both free). */
    fun winnerFor(level: Int): BridgeState = winnerCache.getOrPut(level) {
        val pinned = BridgeSolutions.allStar(level)
        if (pinned != null) {
            var st = BridgeState(level)
            for (b in pinned) st = (BridgeRules.tryAdd(st, b.a, b.b, b.material) as AddResult.Ok).state
            return@getOrPut st
        }
        val candidates = BridgeSearch.winners(level, 60)
        candidates.minByOrNull { st -> BridgeRules.usedInk(st) + 1e-3f * st.beams.size }
            ?: error("no buildable winning bridge for bridge ${level + 1}")
    }

    fun run(
        a: BridgeActivity,
        frame: () -> Unit,
        click: (String) -> Unit,
        status: () -> String,
        drawWorld: (Pt, Pt) -> Unit,
        shot: (String) -> Unit,
        advance: (Long) -> Unit,
    ) {
        val names = BridgeScreenScript.names
        shot("bridge-start-page")
        a.startCard(0).performClick()
        frame()
        shot("bridge-start")
        for (level in BridgeLevels.all.indices) {
            if (level > 0) {
                click(a.getString(R.string.button_next_bridge))
                frame()
                assertEquals("bridge ${level + 1} opened", level, a.levelForTest)
                assertTrue("bridge ${level + 1} starts empty", a.beamsForTest.isEmpty())
                shot("bridge-${names[level]}-start")
            }
            val winner = winnerFor(level)
            for (beam in winner.beams) {
                if (a.toolForTest != beam.material.name) {
                    click(a.getString(if (beam.material == Material.ROPE) R.string.bridge_material_rope else R.string.bridge_material_wood))
                    frame()
                }
                drawWorld(beam.a, beam.b)
                frame()
            }
            shot(if (level == 0) "bridge-road" else "bridge-${names[level]}-road")
            click(a.getString(R.string.button_test))
            frame()
            if (level == 0) {
                // The test is one slow drive: step its clock through the five still positions.
                waitForFirstFrame(a, advance, frame)
                shot("bridge-test-start")
                advance(1250); frame()
                shot("bridge-quarter")
                advance(1250); frame()
                shot("bridge-half")
                advance(1250); frame()
                shot("bridge-threequarters")
                advance(1200); frame()
                shot("bridge-across")
                advance(400); frame()
            } else {
                a.skipDriveForTest()
            }
            var guard = 0
            while (a.drivingForTest && guard++ < 200) {
                advance(30)
                frame()
                Thread.sleep(10)
            }
            // Let the stars appear one after the other, then the real count settles.
            advance(1200)
            frame()
            assertTrue("bridge ${level + 1} passes", a.phasePassedForTest)
            assertEquals(a.getString(R.string.bridge_holds), status())
            if (level == 0) {
                shot("bridge-passed")
                assertTrue("the bonus vehicle is offered after a pass", a.bonusVisibleForTest)
                assertTrue("main and ink stars are saved", a.starsForTest(0) and 3 == 3)
                val bonusText = a.bonusOfferForTest(0)
                click(bonusText)
                frame()
                a.skipDriveForTest()
                var bonusGuard = 0
                while (a.drivingForTest && bonusGuard++ < 200) { frame(); Thread.sleep(10) }
                advance(1200)
                frame()
                assertEquals("the bonus crosses and all three stars are saved", 7, a.starsForTest(0))
                shot("bridge-bonus")
            }
        }
        // Back to the start page: all bridges open, with their stars.
        a.showStartPageForTest()
        frame()
        assertTrue("the start page shows the saved stars", a.startCard(0).text.toString().contains("★★★"))
        shot("bridge-start-page-stars")
        a.startCard(0).performClick()
        frame()
        assertEquals("choosing bridge 1 opens it fresh", 0, a.levelForTest)
        // A plain road on bridge 1 breaks: the walk stops with the splash.
        drawWorld(Pt(0f, 0f), Pt(100f, 0f))
        frame()
        drawWorld(Pt(100f, 0f), Pt(200f, 0f))
        frame()
        drawWorld(Pt(200f, 0f), Pt(250f, 0f))
        frame()
        assertEquals("the plain road is five pieces", 5, a.beamsForTest.size)
        fun runPlainRoadTest() {
            click(a.getString(R.string.button_test))
            frame()
            a.skipDriveForTest()
            var g = 0
            while (a.drivingForTest && g++ < 200) { frame(); Thread.sleep(10) }
            frame()
            assertFalse("the plain road does not pass", a.phasePassedForTest)
            assertEquals(a.getString(R.string.bridge_broke), status())
        }
        runPlainRoadTest()
        shot("bridge-break")
        // Two more failed tests offer the hint; it marks two dots and costs no star.
        runPlainRoadTest()
        runPlainRoadTest()
        assertTrue("after three failed tests the hint is offered", a.hintVisibleForTest)
        assertEquals("failed tests cost no star", 7, a.starsForTest(0))
        click(a.getString(R.string.bridge_hint))
        frame()
        assertTrue("the hint marks two dots", a.hintForTest != null)
        shot("bridge-hint")
    }

    /** Waits for the background plan and the first drive frame so a shot shows the drive. */
    private fun waitForFirstFrame(a: BridgeActivity, advance: (Long) -> Unit, frame: () -> Unit) {
        var guard = 0
        while (a.drivingForTest && a.pictureForTest == null && guard++ < 200) {
            advance(20)
            frame()
            Thread.sleep(10)
        }
        assertTrue("the drive is running", a.drivingForTest)
        assertTrue("the first drive frame is drawn", a.pictureForTest != null)
    }
}
