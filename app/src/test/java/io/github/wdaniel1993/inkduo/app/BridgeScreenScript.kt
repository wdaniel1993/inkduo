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
 * One Bridge Builders story for the screenshots: every bridge is built with the real hand
 * rule (Skip when the hand cannot place the next piece), tested and passed, then a plain road
 * breaks on bridge 1. The English and the German screenshot tests both call this, so the text
 * comes from the activity's own resources and every size runs the same story.
 */
object BridgeScreenScript {

    /** Short file-name word for each bridge's terrain (the screenshots name the shot with it). */
    val names: List<String> = listOf("", "towers", "boat", "rock", "anchors", "boatmiddle", "rockmiddle", "bus", "split", "wide")

    private val winnerCache = HashMap<Int, BridgeState>()

    /** The bridge to draw for [level]: only the materials the two hands actually have, ropes where possible. */
    fun winnerFor(level: Int): BridgeState = winnerCache.getOrPut(level) {
        val hands = BridgeRules.materialsForLevel(level).toSet()
        val pinned = BridgeSolutions.allStar(level)?.takeIf { list -> list.all { it.material in hands } }
        if (pinned != null) {
            var st = BridgeState(level)
            for (b in pinned) st = (BridgeRules.tryAdd(st, b.a, b.b, b.material, enforceHand = false) as AddResult.Ok).state
            return@getOrPut st
        }
        val candidates = BridgeSearch.winners(level, 60)
            .filter { st -> st.beams.all { it.material in hands } }
            .filter { st -> level == 0 || st.beams.any { it.material == Material.ROPE } }
            .ifEmpty { BridgeSearch.winners(level, 60).filter { st -> st.beams.all { it.material in hands } } }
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
                // One piece per turn, one material per player: skip until the hand can place it.
                var guard = 0
                while (BridgeRules.materialFor(a.levelForTest, a.turnForTest) != beam.material && guard++ < 4) {
                    click(a.getString(R.string.bridge_skip))
                    frame()
                }
                val before = a.beamsForTest.size
                drawWorld(beam.a, beam.b)
                frame()
                assertEquals("beam ${before + 1} of bridge ${level + 1} is placed", before + 1, a.beamsForTest.size)
            }
            shot(if (level == 0) "bridge-road" else "bridge-${names[level]}-road")
            click(a.getString(R.string.button_test))
            frame()
            if (level == 0) {
                shot("bridge-test-start")
                for (name in listOf("quarter", "half", "threequarters", "across")) {
                    click(a.getString(R.string.bridge_next_picture))
                    frame()
                    shot("bridge-$name")
                }
            }
            var guard = 0
            while (a.viewingForTest && guard++ < 6) {
                click(a.getString(R.string.bridge_next_picture))
                frame()
            }
            assertTrue("bridge ${level + 1} passes", a.phasePassedForTest)
            assertEquals(a.getString(R.string.bridge_holds), status())
            if (level == 0) {
                shot("bridge-passed")
                assertTrue("the bonus vehicle is offered after a pass", a.bonusVisibleForTest)
                assertTrue("main and ink stars are saved", a.starsForTest(0) and 3 == 3)
                val bonusText = a.bonusOfferForTest(0)
                click(bonusText)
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
        assertEquals("the plain road is three pieces", 3, a.beamsForTest.size)
        fun runPlainRoadTest() {
            click(a.getString(R.string.button_test))
            frame()
            var g = 0
            while (a.viewingForTest && g++ < 6) {
                click(a.getString(R.string.bridge_next_picture))
                frame()
            }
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
}
