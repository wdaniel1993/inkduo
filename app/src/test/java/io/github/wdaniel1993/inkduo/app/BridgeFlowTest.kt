package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import io.github.wdaniel1993.inkduo.R
import io.github.wdaniel1993.inkduo.core.data.Store
import io.github.wdaniel1993.inkduo.games.bridge.AddResult
import io.github.wdaniel1993.inkduo.games.bridge.Beam
import io.github.wdaniel1993.inkduo.games.bridge.BridgeGeometry
import io.github.wdaniel1993.inkduo.games.bridge.BridgeDrive
import io.github.wdaniel1993.inkduo.games.bridge.BridgeLevels
import io.github.wdaniel1993.inkduo.games.bridge.BridgeSearch
import io.github.wdaniel1993.inkduo.games.bridge.BridgeSolutions
import io.github.wdaniel1993.inkduo.games.bridge.Material
import io.github.wdaniel1993.inkduo.games.bridge.VehicleKind
import io.github.wdaniel1993.inkduo.games.bridge.Vehicles
import io.github.wdaniel1993.inkduo.games.bridge.TestResult
import io.github.wdaniel1993.inkduo.games.bridge.BridgeRules
import io.github.wdaniel1993.inkduo.games.bridge.BridgeState
import io.github.wdaniel1993.inkduo.games.bridge.Pt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w992dp-h1323dp-300dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BridgeFlowTest {

    private val app get() = RuntimeEnvironment.getApplication()
    private val w get() = app.resources.displayMetrics.widthPixels
    private val h get() = app.resources.displayMetrics.heightPixels

    @Before
    fun clean() {
        app.getSharedPreferences("inkduo", Context.MODE_PRIVATE).edit().clear().commit()
        Store(app).clearSession(BridgeActivity.GAME_ID)
    }


    @Test
    fun buildingStaysOpenAfterAPassAndToolsAndBothTestsRemain() {
        val c = open()
        val a = c.get()
        val board = findBoard(a)
        for (beam in BridgeSolutions.allStar(0)!!) { draw(a, board, beam.a, beam.b, beam.material); frame(a) }
        runTest(a)
        assertTrue("main passed", a.phasePassedForTest)
        assertEquals("two stars after the all-star main test", 3, a.starsForTest(0))
        assertEquals("Test stays Test", a.getString(R.string.button_test), button(a, a.getString(R.string.button_test)).text.toString())
        assertTrue("Test is visible", button(a, a.getString(R.string.button_test)).visibility == View.VISIBLE)
        assertTrue("Test: Bicycle is visible", button(a, a.getString(R.string.button_test_bonus, "bicycle")).visibility == View.VISIBLE)
        assertTrue("Next bridge is visible", button(a, a.getString(R.string.button_next_bridge)).visibility == View.VISIBLE)
        assertTrue("Undo is enabled", button(a, a.getString(R.string.button_undo)).isEnabled)
        for (kind in listOf(BridgeToolButton.Kind.WOOD, BridgeToolButton.Kind.ROPE, BridgeToolButton.Kind.ERASER)) {
            assertTrue("$kind stays enabled after a pass", a.toolButtonForTest(kind).isEnabled)
        }
        val before = a.beamsForTest.size
        draw(a, board, Pt(100f, 50f), Pt(150f, 50f))
        frame(a)
        assertEquals("a new beam can be added after the pass", before + 1, a.beamsForTest.size)
        assertEquals("won stars stay", 3, a.starsForTest(0))
        assertTrue("Test still visible after editing", button(a, a.getString(R.string.button_test)).visibility == View.VISIBLE)
        assertTrue("bonus test still visible after editing", a.bonusVisibleForTest)
        c.pause().stop().destroy()

        val c2 = open()
        val b = c2.get()
        assertTrue("reopened bridge is still passed", b.phasePassedForTest)
        assertEquals("saved stars are kept", 3, b.starsForTest(0))
        assertEquals("edited bridge is restored", before + 1, b.beamsForTest.size)
        assertTrue("both tests come back after reopening", button(b, b.getString(R.string.button_test)).visibility == View.VISIBLE && b.bonusVisibleForTest)
        assertTrue("Next bridge comes back after reopening", button(b, b.getString(R.string.button_next_bridge)).visibility == View.VISIBLE)
        c2.pause().stop().destroy()
    }

    @Test
    fun threeFailedBonusTestsOfferAHintForTheMissingStar() {
        val c = open()
        val a = c.get()
        val board = findBoard(a)
        val design = BridgeSearch.winners(0, 4000).first { BridgeRules.test(it, VehicleKind.BICYCLE) !is TestResult.Passed }
        for (beam in design.beams) { draw(a, board, beam.a, beam.b, beam.material); frame(a) }
        runTest(a)
        assertFalse("bonus star not yet", a.starsForTest(0) and 4 == 4)
        val label = a.bonusOfferForTest(0)
        repeat(3) {
            clickText(a, label)
            frame(a)
            skipDrive(a)
        }
        assertEquals("three failed bonus tests are counted", 3, a.failsForTest(0))
        assertTrue("after three failed bonus tests the hint is offered", a.hintVisibleForTest)
        clickText(a, a.getString(R.string.bridge_hint))
        frame(a)
        assertNotNull("the hint for the missing star marks two dots", a.hintForTest)
        c.pause().stop().destroy()
    }

    @Test
    fun theThirdStarCanBeWonLaterByChangingTheBridge() {
        val c = open()
        val a = c.get()
        val board = findBoard(a)
        val design = BridgeSearch.winners(0, 4000).first {
            BridgeRules.inkStar(it) && BridgeRules.test(it, VehicleKind.BICYCLE) !is TestResult.Passed
        }
        for (beam in design.beams) { draw(a, board, beam.a, beam.b, beam.material); frame(a) }
        runTest(a)
        val before = a.starsForTest(0)
        assertTrue("two stars before the bonus", Integer.bitCount(before) == 2 && before and 4 == 0)
        val level = BridgeLevels.level(0)
        val targets = BridgeRules.snapTargets(level)
        var pick: Beam? = null
        loop@ for (i in targets.indices) for (j in i + 1 until targets.size) {
            if (BridgeRules.overlapsExisting(BridgeState(0, beams = a.beamsForTest), targets[i], targets[j])) continue
            val r = BridgeRules.tryAdd(BridgeState(0, beams = a.beamsForTest), targets[i], targets[j], Material.WOOD)
            if (r is AddResult.Ok && BridgeRules.test(r.state, VehicleKind.BICYCLE) is TestResult.Passed) {
                pick = r.state.beams.last(); break@loop
            }
        }
        assertNotNull("a beam that makes the bonus pass exists", pick)
        draw(a, board, pick!!.a, pick.b, pick.material)
        frame(a)
        clickText(a, a.bonusOfferForTest(0))
        frame(a)
        skipDrive(a)
        assertEquals("the third star is won later", 7, a.starsForTest(0))
        assertEquals(a.getString(R.string.bridge_bonus_ok_bicycle), status(a))
        c.pause().stop().destroy()
    }

    @Test
    fun aPassedBonusTestWithTooLittleInkDoesNotAwardTheInkStar() {
        val c = open()
        val a = c.get()
        val board = findBoard(a)
        val design = BridgeSearch.winners(0, 4000).first {
            BridgeRules.test(it, VehicleKind.BICYCLE) is TestResult.Passed &&
                BridgeRules.test(it, VehicleKind.CART) is TestResult.Passed &&
                !BridgeRules.inkStar(it)
        }
        for (beam in design.beams) { draw(a, board, beam.a, beam.b, beam.material); frame(a) }
        runTest(a)
        val before = a.starsForTest(0)
        assertEquals("main pass without enough ink is one star", 1, before)
        clickText(a, a.bonusOfferForTest(0))
        frame(a)
        skipDrive(a)
        assertEquals("bonus pass keeps the ink star off", 5, a.starsForTest(0))
        assertTrue("no ink star was added", a.starsForTest(0) and 2 == 0)
        c.pause().stop().destroy()
    }

    @Test
    fun afterMakingTheBridgeCheaperOnlyTheBonusTestAwardsAllThreeStars() {
        val c = open()
        val a = c.get()
        val board = findBoard(a)
        val design = BridgeSearch.winners(0, 4000).first {
            BridgeRules.test(it, VehicleKind.BICYCLE) is TestResult.Passed &&
                BridgeRules.test(it, VehicleKind.CART) is TestResult.Passed &&
                !BridgeRules.inkStar(it)
        }
        for (beam in design.beams) { draw(a, board, beam.a, beam.b, beam.material); frame(a) }
        val initial = a.beamsForTest.size
        runTest(a)
        assertEquals("the first pass leaves too little ink, so one star", 1, a.starsForTest(0))
        clickText(a, a.getString(R.string.button_eraser))
        frame(a)
        val geo = BridgeGeometry(BridgeLevels.level(0), board.width.toFloat(), board.height.toFloat())
        // Derive the two beams to erase from the built design: a retune of the seeded search must
        // not silently point the eraser at empty track. Removing both must keep the road closed
        // and leave enough ink for the ink star.
        val built = a.beamsForTest
        val drop = built.indices.firstNotNullOfOrNull { i ->
            built.indices.drop(i + 1).firstOrNull { j ->
                val rest = built.filterIndexed { k, _ -> k != i && k != j }
                val st = BridgeState(0, beams = rest)
                BridgeRules.roadComplete(st) && BridgeRules.inkStar(st)
            }?.let { j -> listOf(built[i], built[j]) }
        }
        assertNotNull("two beams can go and the road still closes with the ink star", drop)
        val pic = a.pictureForTest
        for (beam in drop!!) {
            val pa = BridgeRules.drawnPoint(pic, beam.a)
            val pb = BridgeRules.drawnPoint(pic, beam.b)
            val mx = (pa.x + pb.x) / 2f; val my = (pa.y + pb.y) / 2f
            val dx = pb.x - pa.x; val dy = pb.y - pa.y
            val len = kotlin.math.hypot(dx, dy).coerceAtLeast(1e-3f)
            val nx = -dy / len * 8f; val ny = dx / len * 8f
            val e0 = geo.toView(Pt(mx - nx, my - ny)); val e1 = geo.toView(Pt(mx + nx, my + ny))
            strokeView(board, e0.x, e0.y, e1.x, e1.y)
            frame(a)
        }
        assertEquals("two braces removed make the bridge cheaper", initial - 2, a.beamsForTest.size)
        val cheaper = BridgeState(0, beams = a.beamsForTest)
        assertTrue("the road is still closed", BridgeRules.roadComplete(cheaper))
        assertTrue("now enough ink is left for the ink star", BridgeRules.inkStar(cheaper))
        clickText(a, a.bonusOfferForTest(0))
        frame(a)
        skipDrive(a)
        assertEquals("bonus pass awards the ink star too: all three stars", 7, a.starsForTest(0))
        c.pause().stop().destroy()
    }

    @Test
    fun ropesNeedHoldInTheUiAndErasingWoodTakesTheRopeInTheSameUndoStep() {
        val c = open()
        val a = c.get()
        a.unlockForTest(0)
        a.showStartPageForTest()
        frame(a)
        a.startCard(1).performClick()
        frame(a)
        val board = findBoard(a)
        assertEquals("bridge 2 opened", 1, a.levelForTest)
        draw(a, board, Pt(0f, -100f), Pt(50f, -100f), Material.ROPE)
        frame(a)
        assertTrue("a rope to a free dot is refused", a.beamsForTest.isEmpty())
        assertEquals(a.getString(R.string.bridge_rope_unsupported), status(a))
        draw(a, board, Pt(0f, 0f), Pt(100f, 0f))
        frame(a)
        assertEquals("the road is two short wood pieces", 2, a.beamsForTest.size)
        draw(a, board, Pt(0f, -100f), Pt(100f, 0f), Material.ROPE)
        frame(a)
        assertEquals("the rope ties to the wood end", 3, a.beamsForTest.size)
        val inkWithRope = a.inkLeftForTest
        clickText(a, a.getString(R.string.button_eraser))
        frame(a)
        val geo = BridgeGeometry(BridgeLevels.level(1), board.width.toFloat(), board.height.toFloat())
        val e0 = geo.toView(Pt(75f, -8f)); val e1 = geo.toView(Pt(75f, 8f))
        strokeView(board, e0.x, e0.y, e1.x, e1.y)
        frame(a)
        assertEquals("erasing the wood removes its rope too", 1, a.beamsForTest.size)
        assertTrue("no rope is left unsupported", a.beamsForTest.none { it.material == Material.ROPE })
        assertTrue("wood and rope ink are back", a.inkLeftForTest > inkWithRope + 50f)
        clickText(a, a.getString(R.string.button_undo))
        frame(a)
        assertEquals("one undo brings wood and rope back", 3, a.beamsForTest.size)
        assertEquals("and the rope is back", 1, a.beamsForTest.count { it.material == Material.ROPE })
        c.pause().stop().destroy()
    }

    private fun open(): ActivityController<BridgeActivity> {
        val c = Robolectric.buildActivity(BridgeActivity::class.java).setup()
        shadowOf(Looper.getMainLooper()).idle()
        val a = c.get()
        frame(a)
        if (a.showingStartForTest) {
            a.startCard(0).performClick()
            shadowOf(Looper.getMainLooper()).idle()
            frame(a)
        }
        return c
    }

    private fun openAtStart(): ActivityController<BridgeActivity> {
        val c = Robolectric.buildActivity(BridgeActivity::class.java).setup()
        shadowOf(Looper.getMainLooper()).idle()
        frame(c.get())
        return c
    }


    @Test
    fun aBonusBreakKeepsTheBridgeAndItsOtherStars() {
        val c = open()
        val a = c.get()
        val board = findBoard(a)
        val design = BridgeSearch.winners(0, 4000).first { BridgeRules.test(it, VehicleKind.BICYCLE) !is TestResult.Passed }
        for (beam in design.beams) {
            draw(a, board, beam.a, beam.b, beam.material)
            frame(a)
        }
        runTest(a)
        assertTrue("main vehicle passes", a.phasePassedForTest)
        val before = a.starsForTest(0)
        assertTrue("main star is saved", before and 1 == 1)
        assertFalse("bonus star not yet", before and 4 == 4)
        val bonusLabel = a.bonusOfferForTest(0)
        clickText(a, bonusLabel)
        frame(a)
        skipDrive(a)
        assertEquals("a bonus break leaves the saved stars unchanged", before, a.starsForTest(0))
        assertTrue("the bridge still counts as passed", a.phasePassedForTest)
        assertEquals(a.getString(R.string.bridge_bonus_broke_bicycle), status(a))
        assertTrue("the broken beam is marked after a bonus break", a.brokenForTest.isNotEmpty())
        assertTrue("the weakest beam is marked after a bonus break", a.weakestForTest >= 0)
        assertEquals("the bridge stands straight again", null, a.pictureForTest)
        assertTrue("wood stays enabled after a bonus break", a.toolButtonForTest(BridgeToolButton.Kind.WOOD).isEnabled)
        assertTrue("rope stays enabled after a bonus break", a.toolButtonForTest(BridgeToolButton.Kind.ROPE).isEnabled)
        assertTrue("eraser stays enabled after a bonus break", a.toolButtonForTest(BridgeToolButton.Kind.ERASER).isEnabled)
        assertTrue("both tests stay available after a bonus break", a.bonusVisibleForTest)
        c.pause().stop().destroy()
    }

    @Test
    fun pickingALockedOrEmptyBridgeDoesNotSaveAnEmptySession() {
        val c = open()
        val a = c.get()
        val board = findBoard(a)
        // Open a bridge, draw nothing, then go back to the start page and reopen: start page stays.
        draw(a, board, Pt(0f, 0f), Pt(50f, 0f)); frame(a)
        clickText(a, a.getString(R.string.button_undo)); frame(a)
        c.pause().stop().destroy()
        val c2 = openAtStart()
        assertTrue("no empty session was saved", c2.get().showingStartForTest)
        c2.pause().stop().destroy()
    }

    @Test
    fun theStartPageShowsTheBridgesWithStarsAndLocks() {
        val c = openAtStart()
        val a = c.get()
        assertTrue("a fresh open shows the start page", a.showingStartForTest)
        assertTrue("bridge 1 is open", a.startCard(0).isEnabled)
        assertFalse("bridge 2 is locked until a star or three fails", a.startCard(1).isEnabled)
        assertTrue("bridge 1 shows three empty stars", a.startCard(0).text.toString().contains("☆☆☆"))
        assertTrue("the card sketch is on the start card", a.startCard(0).childCount >= 2)
        a.startCard(0).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        frame(a)
        assertFalse("choosing bridge 1 opens the board", a.showingStartForTest)
        assertEquals("the bonus goal is visible before building", "Bonus: Bicycle", a.goalForTest())
        assertEquals("the ink star target is the level's", 120f, a.inkBarTargetForTest(0), 0f)
        assertEquals("the ink bar shows the star threshold", 120f / 850f, a.inkBarTargetFractionForTest, 1e-4f)
        assertEquals("the bonus test names the vehicle", "Test: bicycle", a.bonusOfferForTest(0))
        assertTrue("the start card text has the bridge number", a.startCard(0).text.toString().contains("1"))
        c.pause().stop().destroy()
    }

    @Test
    fun threeFailedTestsOfferAHintThatMarksAGoodPiece() {
        val c = open()
        val a = c.get()
        val board = findBoard(a)
        // A plain road breaks under the load; repeat the failed test three times.
        draw(a, board, Pt(0f, 0f), Pt(100f, 0f)); frame(a)
        draw(a, board, Pt(100f, 0f), Pt(200f, 0f)); frame(a)
        draw(a, board, Pt(200f, 0f), Pt(250f, 0f)); frame(a)
        assertFalse("no hint before three failed tests", a.hintVisibleForTest)
        repeat(3) {
            runTest(a)
            assertFalse("still building after a failure", a.phasePassedForTest)
        }
        assertEquals("three failed tests are counted", 3, a.failsForTest(0))
        assertEquals("a failed hint costs no star", 0, a.starsForTest(0))
        assertTrue("after three failures the hint is offered", a.hintVisibleForTest)
        clickText(a, a.getString(R.string.bridge_hint))
        frame(a)
        val hint = a.hintForTest
        assertNotNull("the hint marks two dots", hint)
        assertEquals("the hint changes no pieces", 5, a.beamsForTest.size)
        assertEquals("the hint costs no star", 0, a.starsForTest(0))
        val level = BridgeLevels.level(a.levelForTest)
        assertTrue("hint dot 1 is a dot", hint!!.first in BridgeRules.snapTargets(level))
        assertTrue("hint dot 2 is a dot", hint.second in BridgeRules.snapTargets(level))
        c.pause().stop().destroy()
    }

    @Test
    fun aPassedBridgeOffersTheBonusVehicleAndSavesBestStars() {
        val c = open()
        val a = c.get()
        val board = findBoard(a)
        val design = BridgeSolutions.allStar(0)!!
        for (beam in design) {
            draw(a, board, beam.a, beam.b, beam.material)
            frame(a)
        }
        runTest(a)
        assertTrue("the pinned all-star design passes bridge 1", a.phasePassedForTest)
        assertTrue("main vehicle + ink star are saved", a.starsForTest(0) and 3 == 3)
        assertTrue("two stars are shown before the bonus (★★☆, not ★★★)", a.levelTextForTest().contains("★★☆") && !a.levelTextForTest().contains("★★★"))
        assertTrue("the bonus vehicle is offered", a.bonusVisibleForTest)
        val bonusLabel = a.bonusOfferForTest(0)
        clickText(a, bonusLabel)
        frame(a)
        skipDrive(a)
        assertTrue("the bonus vehicle crosses too", a.starsForTest(0) and 4 == 4)
        assertEquals("all three stars", 7, a.starsForTest(0))
        val pic = a.pictureForTest
        assertTrue("the bonus vehicle is shown across", pic != null && pic.vehicle == VehicleKind.BICYCLE)
        assertTrue("the bonus vehicle stands on the right cliff, not the left", pic!!.axleXs.isNotEmpty() && pic.axleXs.first() >= 250f)
        assertTrue("both tests stay available after the bonus crossed", a.bonusVisibleForTest)
        c.pause().stop().destroy()
    }

    @Test
    fun aStrokeBecomesASnappedBeamAndClosesTheRoad() {
        val c = open()
        val a = c.get()
        val board = findBoard(a)
        val test = button(a, a.getString(R.string.button_test))
        assertEquals("Test hides until the road is closed", View.GONE, test.visibility)
        draw(a, board, Pt(0f, 0f), Pt(50f, 0f))
        frame(a)
        assertEquals(listOf(Beam.of(Pt(0f, 0f), Pt(50f, 0f))), a.beamsForTest)
        assertEquals("a 50 unit beam uses 50 ink of 850", 800f, a.inkLeftForTest, 0.01f)
        assertFalse("bridge 1 has no rope tool", a.ropeVisibleForTest)
        assertEquals("one beam is not a road yet", a.getString(R.string.bridge_start_hint), status(a))
        draw(a, board, Pt(50f, 0f), Pt(150f, 0f))
        frame(a)
        draw(a, board, Pt(150f, 0f), Pt(250f, 0f))
        frame(a)
        assertEquals("the road is closed", a.getString(R.string.bridge_road_closed), status(a))
        assertEquals("Test appears on a closed road", View.VISIBLE, button(a, a.getString(R.string.button_test)).visibility)
        c.pause().stop().destroy()
    }

    @Test
    fun oneLongWoodStrokeLaysTheWholeRoadAndUndoIsOneStep() {
        val c = open()
        val a = c.get()
        val board = findBoard(a)
        draw(a, board, Pt(0f, 0f), Pt(250f, 0f))
        frame(a)
        assertEquals("one long stroke made all five road beams", 5, a.beamsForTest.size)
        assertEquals("the road is closed in one stroke", a.getString(R.string.bridge_road_closed), status(a))
        assertEquals("250 ink was used", 600f, a.inkLeftForTest, 0.01f)
        clickText(a, a.getString(R.string.button_undo))
        frame(a)
        assertEquals("one undo step takes the whole long stroke back", 0, a.beamsForTest.size)
        c.pause().stop().destroy()
    }

    @Test
    fun refusalsShowTheirReasonAndNeverAddABeam() {
        val c = open()
        val a = c.get()
        val board = findBoard(a)
        draw(a, board, Pt(25f, 25f), Pt(50f, 0f))
        frame(a)
        assertTrue("no beam from a point off the grid", a.beamsForTest.isEmpty())
        assertEquals(a.getString(R.string.bridge_draw_dots), status(a))
        draw(a, board, Pt(0f, 0f), Pt(150f, 100f))
        frame(a)
        assertTrue(a.beamsForTest.isEmpty())
        assertEquals(a.getString(R.string.bridge_too_long), status(a))
        draw(a, board, Pt(0f, 0f), Pt(50f, 0f))
        frame(a)
        draw(a, board, Pt(0f, 0f), Pt(50f, 0f))
        frame(a)
        assertEquals("the duplicate was refused", 1, a.beamsForTest.size)
        assertEquals(a.getString(R.string.bridge_twice), status(a))
        // Spend the 620 ink of bridge 1 (cells 5): road 250 + four braces 365, leaving 5.
        draw(a, board, Pt(50f, 0f), Pt(150f, 0f))
        frame(a)
        draw(a, board, Pt(150f, 0f), Pt(250f, 0f))
        frame(a)
        draw(a, board, Pt(0f, 50f), Pt(50f, 0f))
        frame(a)
        draw(a, board, Pt(150f, 0f), Pt(200f, 50f))
        frame(a)
        draw(a, board, Pt(50f, 0f), Pt(100f, 100f))
        frame(a)
        draw(a, board, Pt(150f, 0f), Pt(100f, 100f))
        frame(a)
        draw(a, board, Pt(0f, 50f), Pt(100f, 0f))
        frame(a)
        draw(a, board, Pt(200f, 50f), Pt(100f, 0f))
        frame(a)
        assertEquals(11, a.beamsForTest.size)
        assertTrue("ink is nearly gone: ${a.inkLeftForTest}", a.inkLeftForTest < 20f)
        draw(a, board, Pt(50f, 100f), Pt(100f, 50f))
        frame(a)
        assertEquals("no beam without ink", 11, a.beamsForTest.size)
        assertEquals(a.getString(R.string.bridge_no_ink), status(a))
        c.pause().stop().destroy()
    }

    @Test
    fun undoAndTheEraserGiveInkBack() {
        val c = open()
        val a = c.get()
        val board = findBoard(a)
        draw(a, board, Pt(0f, 0f), Pt(50f, 0f))
        frame(a)
        draw(a, board, Pt(50f, 0f), Pt(100f, 0f))
        frame(a)
        assertEquals(2, a.beamsForTest.size)
        assertEquals(750f, a.inkLeftForTest, 0.01f)
        clickText(a, a.getString(R.string.button_undo))
        frame(a)
        assertEquals("Undo takes the last beam back", 1, a.beamsForTest.size)
        assertEquals(800f, a.inkLeftForTest, 0.01f)
        clickText(a, a.getString(R.string.button_eraser))
        frame(a)
        assertEquals("the eraser tool is active", "ERASER", a.toolForTest)
        val geo0 = BridgeGeometry(BridgeLevels.level(a.levelForTest), board.width.toFloat(), board.height.toFloat())
        val e0 = geo0.toView(Pt(25f, -8f)); val e1 = geo0.toView(Pt(25f, 8f))
        strokeView(board, e0.x, e0.y, e1.x, e1.y)
        frame(a)
        assertTrue("the beam is erased", a.beamsForTest.isEmpty())
        assertEquals("its ink came back", 850f, a.inkLeftForTest, 0.01f)
        clickText(a, a.getString(R.string.button_undo))
        frame(a)
        assertEquals("Undo brings the erased beam back", 1, a.beamsForTest.size)
        c.pause().stop().destroy()
    }

    @Test
    fun theTestDrivePassesEveryLevel() {
        val c = open()
        val a = c.get()
        val board = findBoard(a)
        for (level in BridgeLevels.all.indices) {
            val winner = BridgeSearch.winner(level)
            assertNotNull("a winning bridge exists for level ${level + 1}", winner)
            winner!!
            for (beam in winner.beams) {
                draw(a, board, beam.a, beam.b, beam.material)
                frame(a)
            }
            assertTrue("the winner's pieces are on the board (level ${level + 1})", a.beamsForTest.isNotEmpty())
            // Test starts one slow drive (no Next button); skipping by a tap goes to the result.
            clickText(a, a.getString(R.string.button_test))
            frame(a)
            assertTrue("the drive is running", a.drivingForTest)
            assertEquals("no weakest mark during the drive", -1, a.weakestForTest)
            assertFalse("Undo is off during the drive", button(a, a.getString(R.string.button_undo)).isEnabled)
            skipDrive(a)
            assertTrue("level ${level + 1} passes", a.phasePassedForTest)
            assertEquals(a.getString(R.string.bridge_holds), status(a))
            assertTrue("the weakest beam is on the board", a.weakestForTest in winner.beams.indices)
            val next = button(a, a.getString(if (level < BridgeLevels.all.lastIndex) R.string.button_next_bridge else R.string.button_play_again))
            assertEquals("the next-bridge button fills the row", 0, (next.layoutParams as android.widget.LinearLayout.LayoutParams).marginStart)
            assertEquals("the next-bridge button fills the full width", (next.parent as View).width, next.width)
            next.performClick()
            shadowOf(Looper.getMainLooper()).idle()
            frame(a)
            assertEquals("next level", (level + 1) % BridgeLevels.all.size, a.levelForTest)
            assertTrue(a.beamsForTest.isEmpty())
        }
        c.pause().stop().destroy()
    }

    @Test
    fun aBrokenBridgeIsKeptMarkedAndShowsTheSplash() {
        val c = open()
        val a = c.get()
        val board = findBoard(a)
        // A plain road bends and breaks under the walking load.
        draw(a, board, Pt(0f, 0f), Pt(100f, 0f))
        frame(a)
        draw(a, board, Pt(100f, 0f), Pt(200f, 0f))
        frame(a)
        draw(a, board, Pt(200f, 0f), Pt(250f, 0f))
        frame(a)
        runTest(a)
        assertFalse("a plain road does not pass", a.phasePassedForTest)
        assertEquals(a.getString(R.string.bridge_broke), status(a))
        assertTrue("a beam broke", a.brokenForTest.isNotEmpty())
        assertTrue("the weakest beam is marked", a.weakestForTest >= 0)
        assertEquals("the bridge is kept to brace", 5, a.beamsForTest.size)
        val splash = find(a.window.decorView) { it.tag == "bridgeSplash" }
        assertNotNull(splash)
        assertEquals("the bridge stands again at once, no splash", View.GONE, splash!!.visibility)
        assertEquals("straight bridge again", null, a.pictureForTest)
        assertEquals("both players can go on building at once", "WOOD", a.toolForTest)
        // Erasing along the straight beam hits it.
        val bi = a.brokenForTest.first()
        val geo = BridgeGeometry(BridgeLevels.level(a.levelForTest), board.width.toFloat(), board.height.toFloat())
        val (pa, pb) = BridgePainter.beamPoints(geo, BridgeState(a.levelForTest, a.beamsForTest), null)[bi]
        val mx = (pa.x + pb.x) / 2f
        val my = (pa.y + pb.y) / 2f
        val dx = pb.x - pa.x
        val dy = pb.y - pa.y
        val len = kotlin.math.hypot(dx.toDouble(), dy.toDouble()).toFloat().coerceAtLeast(1f)
        val px = -dy / len * 18f
        val py = dx / len * 18f
        clickText(a, a.getString(R.string.button_eraser))
        frame(a)
        strokeView(board, mx - px, my - py, mx + px, my + py)
        frame(a)
        assertEquals("the broken beam can be erased", 4, a.beamsForTest.size)
        c.pause().stop().destroy()
    }

    @Test
    fun aSavedBridgeComesBackWithItsTestButton() {
        val c = open()
        val a = c.get()
        val board = findBoard(a)
        draw(a, board, Pt(0f, 0f), Pt(100f, 0f))
        frame(a)
        draw(a, board, Pt(100f, 0f), Pt(200f, 0f))
        frame(a)
        draw(a, board, Pt(200f, 0f), Pt(250f, 0f))
        frame(a)
        c.pause().stop().destroy()
        shadowOf(Looper.getMainLooper()).idle()
        val again = open()
        val b = again.get()
        assertEquals("five beams come back", 5, b.beamsForTest.size)
        assertEquals("the closed road offers Test again", b.getString(R.string.bridge_road_closed), status(b))
        assertEquals(View.VISIBLE, button(b, b.getString(R.string.button_test)).visibility)
        again.pause().stop().destroy()
    }

    @Test
    fun undoAfterReopenStillUndoesOneBeamAtATime() {
        val c = open()
        val a = c.get()
        val board = findBoard(a)
        draw(a, board, Pt(0f, 0f), Pt(50f, 0f))
        frame(a)
        draw(a, board, Pt(50f, 0f), Pt(100f, 0f))
        frame(a)
        c.pause().stop().destroy()
        shadowOf(Looper.getMainLooper()).idle()
        val again = open()
        val b = again.get()
        assertEquals(2, b.beamsForTest.size)
        clickText(b, b.getString(R.string.button_undo))
        frame(b)
        assertEquals("Undo takes the last beam back", 1, b.beamsForTest.size)
        clickText(b, b.getString(R.string.button_undo))
        frame(b)
        assertEquals(0, b.beamsForTest.size)
        again.pause().stop().destroy()
    }

    @Test
    fun aPassedBridgeComesBackPassed() {
        val c = open()
        val a = c.get()
        val board = findBoard(a)
        val winner = BridgeSearch.winner(0)!!
        for (beam in winner.beams) {
            draw(a, board, beam.a, beam.b, beam.material)
            frame(a)
        }
        runTest(a)
        assertTrue(a.phasePassedForTest)
        c.pause().stop().destroy()
        shadowOf(Looper.getMainLooper()).idle()
        val again = open()
        val b = again.get()
        assertTrue("a passed bridge reopens passed", b.phasePassedForTest)
        assertEquals(b.getString(R.string.bridge_holds), status(b))
        assertTrue("its weakest beam is marked", b.weakestForTest in winner.beams.indices)
        assertTrue("Next bridge is offered", button(b, b.getString(R.string.button_next_bridge)).visibility == View.VISIBLE)
        again.pause().stop().destroy()
    }

    @Test
    fun theDriveBendsBetweenTheStillsAndATapSkipsTheRest() {
        val c = open()
        val a = c.get()
        val board = findBoard(a)
        for (beam in BridgeSolutions.allStar(0)!!) { draw(a, board, beam.a, beam.b, beam.material); frame(a) }
        a.animationsDisabledForTest = false
        clickText(a, a.getString(R.string.button_test))
        frame(a)
        assertTrue("the drive is running", a.drivingForTest)
        waitForFirstFrame(a)
        assertNotNull("the first drive frame is drawn", a.pictureForTest)
        // Halfway through the five seconds the bridge is bending between the known stills.
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(2500))
        frame(a)
        assertTrue("a pass drives five seconds, not less", a.drivingForTest)
        val mid = a.pictureForTest
        assertNotNull("a bending frame is on the board", mid)
        val stills = BridgeRules.pictures(BridgeState(0, a.beamsForTest), BridgeLevels.level(0).vehicle)
        assertTrue("the bending differs from the start still", mid!!.displacement != stills[0].displacement)
        assertTrue("the front axle is between the cliffs", mid.axleXs.first() in 0f..250f)
        // One tap skips to the end.
        skipDrive(a)
        assertTrue("the drive skipped to the pass", a.phasePassedForTest)
        assertEquals(a.getString(R.string.bridge_holds), status(a))
        assertTrue("the main star was awarded", a.starsForTest(0) and 1 == 1)
        c.pause().stop().destroy()
    }

    @Test
    fun aBreakDriveShowsTheSnapTheFallAndTheSplashThenStandsStraightAgain() {
        val c = open()
        val a = c.get()
        val board = findBoard(a)
        draw(a, board, Pt(0f, 0f), Pt(100f, 0f)); frame(a)
        draw(a, board, Pt(100f, 0f), Pt(200f, 0f)); frame(a)
        draw(a, board, Pt(200f, 0f), Pt(250f, 0f)); frame(a)
        a.animationsDisabledForTest = false
        clickText(a, a.getString(R.string.button_test))
        frame(a)
        waitForFirstFrame(a)
        var sawBreak = false
        var sawFall = false
        var sawSplash = false
        var guard = 0
        while (a.drivingForTest && guard++ < 200) {
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100))
            frame(a)
            if (a.brokenForTest.isNotEmpty()) sawBreak = true
            if (a.driveFallForTest() > 0f) sawFall = true
            if (a.splashVisibleForTest) sawSplash = true
        }
        assertFalse("the breaking drive ends by itself", a.drivingForTest)
        assertTrue("the beam snaps first", sawBreak)
        assertTrue("then the bridge and vehicle fall into the water", sawFall)
        assertTrue("the splash shows at the bottom", sawSplash)
        assertFalse("a plain road does not pass", a.phasePassedForTest)
        assertEquals(a.getString(R.string.bridge_broke), status(a))
        assertTrue("the broken beam stays marked", a.brokenForTest.isNotEmpty())
        assertEquals("the splash is hidden again", View.GONE, find(a.window.decorView) { it.tag == "bridgeSplash" }!!.visibility)
        assertEquals("the bridge stands straight again for bracing", null, a.pictureForTest)
        assertEquals("both players can go on building", "WOOD", a.toolForTest)
        c.pause().stop().destroy()
    }

    @Test
    fun withSystemAnimationsOffOnlyTheStartAndTheResultShow() {
        val c = open()
        val a = c.get()
        val board = findBoard(a)
        for (beam in BridgeSolutions.allStar(0)!!) { draw(a, board, beam.a, beam.b, beam.material); frame(a) }
        a.animationsDisabledForTest = true
        clickText(a, a.getString(R.string.button_test))
        frame(a)
        assertTrue("the drive still starts and shows its start picture", a.drivingForTest)
        var guard = 0
        while (a.drivingForTest && guard++ < 200) {
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(30))
            frame(a)
            Thread.sleep(10)
        }
        assertFalse("the result comes without a tap", a.drivingForTest)
        assertTrue("the bridge passes", a.phasePassedForTest)
        assertEquals(a.getString(R.string.bridge_holds), status(a))
        assertTrue("the main star was awarded", a.starsForTest(0) and 1 == 1)
        c.pause().stop().destroy()
    }

    @Test
    fun afterTheVehicleStopsTheStarsAppearOneAfterTheOther() {
        val c = open()
        val a = c.get()
        val board = findBoard(a)
        for (beam in BridgeSolutions.allStar(0)!!) { draw(a, board, beam.a, beam.b, beam.material); frame(a) }
        a.animationsDisabledForTest = false
        clickText(a, a.getString(R.string.button_test))
        frame(a)
        waitForFirstFrame(a)
        var guard = 0
        while (a.drivingForTest && guard++ < 300) {
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100))
            frame(a)
        }
        assertFalse("the pass drive ends by itself", a.drivingForTest)
        assertTrue("the bridge passes", a.phasePassedForTest)
        assertTrue("the drive ends with no star lit yet: ${a.starsShownForTest}", a.starsShownForTest.contains("☆☆☆"))
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(400))
        frame(a)
        assertTrue("the first star lights up: ${a.starsShownForTest}", a.starsShownForTest.contains("★☆☆"))
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(400))
        frame(a)
        assertTrue("the second star lights up after it: ${a.starsShownForTest}", a.starsShownForTest.contains("★★☆"))
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(400))
        frame(a)
        assertTrue("the saved stars stay: ${a.starsShownForTest}", a.starsShownForTest.contains("★★☆"))
        c.pause().stop().destroy()
    }

    @Test
    fun stoppingTheRevealHalfwayLeavesTheSavedStarsOnTheLabel() {
        val c = open()
        val a = c.get()
        val board = findBoard(a)
        for (beam in BridgeSolutions.allStar(0)!!) { draw(a, board, beam.a, beam.b, beam.material); frame(a) }
        a.animationsDisabledForTest = false
        clickText(a, a.getString(R.string.button_test))
        frame(a)
        waitForFirstFrame(a)
        var guard = 0
        while (a.drivingForTest && guard++ < 300) {
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100))
            frame(a)
        }
        assertTrue("the bridge passes", a.phasePassedForTest)
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(400))
        frame(a)
        assertTrue("one star is lit mid-reveal: ${a.starsShownForTest}", a.starsShownForTest.contains("★☆☆"))
        c.pause().stop()
        // onStop stops the reveal; the label must show the stars that were already saved.
        assertTrue("the saved stars show at once after stopping: ${a.starsShownForTest}", a.starsShownForTest.contains("★★☆"))
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(800))
        assertTrue("a later reveal tick does not change the label: ${a.starsShownForTest}", a.starsShownForTest.contains("★★☆"))
        c.destroy()
    }

    @Test
    fun leavingTheScreenDuringTheDriveStopsItCleanly() {
        val c = open()
        val a = c.get()
        val board = findBoard(a)
        for (beam in BridgeSolutions.allStar(0)!!) { draw(a, board, beam.a, beam.b, beam.material); frame(a) }
        a.animationsDisabledForTest = false
        clickText(a, a.getString(R.string.button_test))
        frame(a)
        waitForFirstFrame(a)
        assertTrue("the drive runs before leaving", a.drivingForTest)
        c.pause().stop()
        shadowOf(Looper.getMainLooper()).idle()
        assertFalse("leaving stops the drive", a.drivingForTest)
        assertFalse("the bridge did not pass by leaving", a.phasePassedForTest)
        assertEquals("no bent picture stays behind", null, a.pictureForTest)
        assertEquals("the skip catcher is gone", View.GONE, a.tapCatcherForTest.visibility)
        // Time passing after leaving must not finish the drive or give stars.
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(6000))
        assertFalse("no delayed tick resumes the drive", a.drivingForTest)
        assertTrue("no star was awarded by leaving", a.starsForTest(0) == 0)
        c.destroy()
    }

    @Test
    fun theAnimationRegionCoversTheBridgeAndVehicleOnly() {
        val geo = BridgeGeometry(BridgeLevels.level(0), 900f * 1.875f, 1100f * 1.875f)
        val w = 900f * 1.875f
        val h = 1100f * 1.875f
        var st = BridgeState(0)
        for (beam in BridgeSolutions.allStar(0)!!) st = (BridgeRules.tryAdd(st, beam.a, beam.b, beam.material) as io.github.wdaniel1993.inkduo.games.bridge.AddResult.Ok).state
        val pics = BridgeRules.pictures(st, BridgeLevels.level(0).vehicle)
        val r = BridgePainter.changedRegion(geo, st, 1.875f, pics[1], pics[2], 0f, w.toInt(), h.toInt())
        assertNotNull("a drive frame has a changed region", r)
        r!!
        assertTrue("left edge on the board", r.left >= 0 && r.top >= 0 && r.right <= w.toInt() && r.bottom <= h.toInt())
        assertTrue("it is a band, not the whole board", r.height() < h * 0.75f)
        for (p in listOf(1, 2)) {
            val pic = pics[p]
            for ((pa, pb) in BridgePainter.beamPoints(geo, st, pic)) {
                assertTrue("beam x covered", pa.x >= r.left && pa.x <= r.right && pb.x >= r.left && pb.x <= r.right)
                assertTrue("beam y covered", pa.y >= r.top && pa.y <= r.bottom && pb.y >= r.top && pb.y <= r.bottom)
            }
            for (ax in pic.axleXs) {
                val vx = geo.viewX(ax)
                assertTrue("axle $ax covered", vx >= r.left && vx <= r.right)
                val vy = geo.viewY(io.github.wdaniel1993.inkduo.games.bridge.BridgeRules.roadSagAt(pic, ax))
                assertTrue("axle height covered", vy >= r.top && vy <= r.bottom)
            }
            for ((idx, beam) in st.beams.withIndex()) {
                if (beam.a.y != 0f || beam.b.y != 0f) continue
                for (q in io.github.wdaniel1993.inkduo.games.bridge.BridgeRules.roadCurve(pic, beam.a, beam.b, 8)) {
                    val qx = geo.viewX(q.x); val qy = geo.viewY(q.y)
                    assertTrue("road curve point $idx covered in x", qx >= r.left && qx <= r.right)
                    assertTrue("road curve point $idx covered in y", qy >= r.top && qy <= r.bottom)
                }
            }
        }
        // A fallen bridge and vehicle stay inside the board region too.
        val low = BridgePainter.changedRegion(geo, st, 1.875f, pics[3], pics[4], 300f, w.toInt(), h.toInt())
        assertNotNull("a falling frame also has a region", low)
        assertTrue("the region reaches further down", low!!.bottom >= r.bottom)
        // During the fall the previous frame was drawn at an earlier, higher fall: the region
        // reaches up to where the previous picture still was (checked on a vehicle bridge, where
        // the top edge follows the vehicle) and covers the preview that waited on the left cliff.
        val geo2 = BridgeGeometry(BridgeLevels.level(2), 900f * 1.875f, 1100f * 1.875f)
        var st2 = BridgeState(2)
        for (beam in BridgeSolutions.allStar(2)!!) st2 = (BridgeRules.tryAdd(st2, beam.a, beam.b, beam.material) as io.github.wdaniel1993.inkduo.games.bridge.AddResult.Ok).state
        val p2 = BridgeRules.pictures(st2, BridgeLevels.level(2).vehicle)
        val driveRegion = BridgePainter.changedRegion(geo2, st2, 1.875f, p2[2], p2[3], 0f, w.toInt(), h.toInt())!!
        for (ax in p2[3].axleXs) {
            val wheelX = geo2.viewX(ax + io.github.wdaniel1993.inkduo.games.bridge.BridgeRules.roadDxAt(p2[3], ax))
            val wheelY = geo2.viewY(io.github.wdaniel1993.inkduo.games.bridge.BridgeRules.roadSagAt(p2[3], ax))
            assertTrue("vehicle wheel $ax inside drive region x", wheelX >= driveRegion.left && wheelX <= driveRegion.right)
            assertTrue("vehicle wheel $ax inside drive region y", wheelY >= driveRegion.top && wheelY <= driveRegion.bottom)
        }
        val lowSame = BridgePainter.changedRegion(geo2, st2, 1.875f, p2[3], p2[4], 120f, w.toInt(), h.toInt())
        val step = BridgePainter.changedRegion(geo2, st2, 1.875f, p2[3], p2[4], 120f, w.toInt(), h.toInt(), fromFall = 60f)
        assertNotNull("a fall step has a region", step)
        assertNotNull("a same-fall region exists", lowSame)
        assertTrue("the previous frame's higher position is covered: ${step!!.top} vs ${lowSame!!.top}", step.top < lowSame.top)
        for ((pa, pb) in BridgePainter.beamPoints(geo2, st2, p2[3], 60f)) {
            assertTrue("previous picture's beam y covered", pa.y >= step.top && pb.y >= step.top && pa.y <= step.bottom && pb.y <= step.bottom)
        }
        val first = BridgePainter.changedRegion(geo2, st2, 1.875f, null, p2[0], 0f, w.toInt(), h.toInt())
        assertNotNull("the first frame covers the preview", first)
        val (previewLeft, previewRight) = BridgePainter.previewExtent(geo2, io.github.wdaniel1993.inkduo.games.bridge.Vehicles.of(BridgeLevels.level(2).vehicle), 1.875f)
        assertTrue("the preview vehicle on the left cliff is in the region", first!!.left <= previewLeft + 1f && first.right >= previewRight - 1f)
        assertTrue("and its height above the road too", first.top <= (geo2.viewY(0f) - 56f * 1.875f - 16f * 1.875f).toInt() + 1)
    }

    @Test
    fun everyDriveFrameRegionStartsFromThePreviousFramesFall() {
        val c = open()
        val a = c.get()
        val board = findBoard(a)
        draw(a, board, Pt(0f, 0f), Pt(100f, 0f)); frame(a)
        draw(a, board, Pt(100f, 0f), Pt(200f, 0f)); frame(a)
        draw(a, board, Pt(200f, 0f), Pt(250f, 0f)); frame(a)
        a.animationsDisabledForTest = false
        clickText(a, a.getString(R.string.button_test))
        frame(a)
        waitForFirstFrame(a)
        var maxFromFall = 0f
        var fallFrames = 0
        var strictFrames = 0
        var guard = 0
        while (a.drivingForTest && guard++ < 400) {
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(BridgeDrive.SMOOTH_FRAME_MS))
            frame(a)
            val falls = a.lastDriveRegionFallsForTest ?: continue
            if (a.drivingForTest && falls.second > 0f) {
                assertTrue("the region never starts after its own frame: $falls", falls.first <= falls.second)
                assertNotNull("a falling frame has a region on the board", a.lastDriveRegionForTest)
                if (falls.first < falls.second) strictFrames++
                maxFromFall = maxOf(maxFromFall, falls.first)
                fallFrames++
            }
        }
        assertTrue("the fall produced frames to check: $fallFrames", fallFrames >= 2)
        assertTrue("growing fall frames start from an earlier fall: $strictFrames", strictFrames >= 2)
        assertTrue("a later fall frame carries the previous frame's positive fall: $maxFromFall", maxFromFall > 0f)
        c.pause().stop().destroy()
    }

    @Test
    fun theFirstFrameRegionCoversTheOnFootFacesAndAShrunkPreview() {
        val w = 900f * 1.875f
        val h = 1100f * 1.875f
        var st0 = BridgeState(0)
        for (beam in BridgeSolutions.allStar(0)!!) st0 = (BridgeRules.tryAdd(st0, beam.a, beam.b, beam.material) as io.github.wdaniel1993.inkduo.games.bridge.AddResult.Ok).state
        val geo0 = BridgeGeometry(BridgeLevels.level(0), w, h)
        val p0 = BridgeRules.pictures(st0, BridgeLevels.level(0).vehicle)
        val firstFoot = BridgePainter.changedRegion(geo0, st0, 1.875f, null, p0[0], 0f, w.toInt(), h.toInt())
        assertNotNull("the on-foot first frame has a region", firstFoot)
        val faces = BridgePainter.cliffFaces(geo0, 1.875f)
        assertEquals("both cliff faces are drawn", 2, faces.size)
        for (vr in faces) {
            assertTrue("cliff face $vr is covered by $firstFoot",
                firstFoot!!.left <= vr.left && firstFoot.right >= vr.right &&
                    firstFoot.top <= vr.top && firstFoot.bottom >= vr.bottom)
        }
        // On a board too narrow for the preview vehicle the preview is shrunk uniformly (scaleK < 1);
        // the first frame's region must cover the shrunk preview too.
        val nw = 200f * 1.875f
        val nh = 1000f * 1.875f
        var st2 = BridgeState(2)
        for (beam in BridgeSolutions.allStar(2)!!) st2 = (BridgeRules.tryAdd(st2, beam.a, beam.b, beam.material) as io.github.wdaniel1993.inkduo.games.bridge.AddResult.Ok).state
        val geoN = BridgeGeometry(BridgeLevels.level(2), nw, nh)
        val pN = BridgeRules.pictures(st2, BridgeLevels.level(2).vehicle)
        val vehicle = Vehicles.of(BridgeLevels.level(2).vehicle)
        assertTrue("the preview vehicle is shrunk: ${BridgePainter.preBuildPreview(geoN, vehicle, 1.875f).scaleK}",
            BridgePainter.preBuildPreview(geoN, vehicle, 1.875f).scaleK < 1f)
        val firstN = BridgePainter.changedRegion(geoN, st2, 1.875f, null, pN[0], 0f, nw.toInt(), nh.toInt())
        assertNotNull("the narrow first frame has a region", firstN)
        val (vl, vr) = BridgePainter.previewExtent(geoN, vehicle, 1.875f)
        assertTrue("the shrunk preview ($vl..$vr) is inside $firstN", firstN!!.left <= vl + 1f && firstN.right >= vr - 1f)
    }

    @Test
    fun aTestBuildBridgeSaveThatIsDroppedKeepsTheStars() {
        // Stars live in the progress prefs, not in the session file, so a saved bridge that no
        // longer decodes (a test build) is dropped while its stars stay.
        app.getSharedPreferences("inkduo", Context.MODE_PRIVATE).edit().putInt("bridgeStars_0", 7).commit()
        Store(app).saveSession(
            io.github.wdaniel1993.inkduo.core.data.Session(
                BridgeActivity.GAME_ID,
                io.github.wdaniel1993.inkduo.core.data.parseJson("""{"level":99,"beams":[]}"""),
            ),
        )
        val c = open()
        val a = c.get()
        assertEquals("the saved stars survive a dropped bridge session", 7, a.starsForTest(0))
        assertFalse("the invalid bridge was not restored", a.phasePassedForTest)
        assertTrue("the bridge opens fresh and empty", a.beamsForTest.isEmpty())
        c.pause().stop().destroy()
    }

    // ---------- helpers ----------

    /** Taps Test, then skips the drive to its end (the break keeps the bridge ready to brace). */
    private fun runTest(a: BridgeActivity) {
        clickText(a, a.getString(R.string.button_test))
        frame(a)
        skipDrive(a)
    }

    /** Waits for the background plan and the first drive frame, without skipping. */
    private fun waitForFirstFrame(a: BridgeActivity) {
        var guard = 0
        while (a.drivingForTest && a.pictureForTest == null && guard++ < 200) {
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(20))
            frame(a)
            Thread.sleep(10)
        }
        assertTrue("the drive is still running", a.drivingForTest)
    }

    private fun skipDrive(a: BridgeActivity) {
        assertTrue("the drive started", a.drivingForTest)
        val tap = find(a.window.decorView) { it.tag == "bridgeDriveTap" }
        assertNotNull("the skip tap catcher covers the screen", tap)
        tap!!.performClick()
        shadowOf(Looper.getMainLooper()).idle()
        // The plan is computed on a background thread; wait for the skip to reach its end.
        var guard = 0
        while (a.drivingForTest && guard++ < 100) {
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(30))
            frame(a)
            Thread.sleep(15)
        }
        frame(a)
        assertFalse("skipping ends the drive", a.drivingForTest)
    }

    private fun draw(activity: BridgeActivity, board: InkBoardView, from: Pt, to: Pt, material: Material = Material.WOOD) {
        if (activity.toolForTest != material.name) {
            clickText(activity, activity.getString(if (material == Material.ROPE) R.string.bridge_material_rope else R.string.bridge_material_wood))
            frame(activity)
        }
        val geo = BridgeGeometry(
            BridgeLevels.level(activity.levelForTest),
            board.width.toFloat(),
            board.height.toFloat(),
        )
        val p0 = geo.toView(from)
        val p1 = geo.toView(to)
        val down = MotionEvent.obtain(1000L, 1000L, MotionEvent.ACTION_DOWN, p0.x, p0.y, 0)
        board.dispatchTouchEvent(down); down.recycle()
        val move = MotionEvent.obtain(1000L, 1010L, MotionEvent.ACTION_MOVE, (p0.x + p1.x) / 2f, (p0.y + p1.y) / 2f, 0)
        board.dispatchTouchEvent(move); move.recycle()
        val up = MotionEvent.obtain(1000L, 1020L, MotionEvent.ACTION_UP, p1.x, p1.y, 0)
        board.dispatchTouchEvent(up); up.recycle()
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun strokeView(board: InkBoardView, x0: Float, y0: Float, x1: Float, y1: Float) {
        val down = MotionEvent.obtain(1000L, 1000L, MotionEvent.ACTION_DOWN, x0, y0, 0)
        board.dispatchTouchEvent(down); down.recycle()
        val move = MotionEvent.obtain(1000L, 1010L, MotionEvent.ACTION_MOVE, (x0 + x1) / 2f, (y0 + y1) / 2f, 0)
        board.dispatchTouchEvent(move); move.recycle()
        val up = MotionEvent.obtain(1000L, 1020L, MotionEvent.ACTION_UP, x1, y1, 0)
        board.dispatchTouchEvent(up); up.recycle()
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun status(activity: Activity): String =
        (find(activity.window.decorView) { it.tag == BoardGameActivity.STATUS_TAG } as? TextView)?.text?.toString() ?: ""

    private fun button(activity: Activity, label: String): Button =
        find(activity.window.decorView) { v -> v is Button && (v.text.toString() == label || v.contentDescription?.toString() == label) } as Button

    private fun findBoard(activity: Activity): InkBoardView =
        find(activity.window.decorView) { it is InkBoardView } as InkBoardView

    private fun find(v: View, pred: (View) -> Boolean): View? {
        if (pred(v)) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) find(v.getChildAt(i), pred)?.let { return it }
        return null
    }

    private fun frame(activity: Activity) {
        val decor = activity.window.decorView
        decor.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        decor.layout(0, 0, w, h)
        decor.draw(Canvas(Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)))
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun clickText(activity: Activity, label: String) {
        val found = find(activity.window.decorView) { v ->
            v.visibility == View.VISIBLE && ((v is Button && v.text.toString() == label) || v.contentDescription?.toString() == label)
        }
        assertNotNull("button $label", found)
        found!!.performClick()
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun aBonusSuccessReopensWithTheVehicleOnTheRightCliff() {
        val c = open()
        val a = c.get()
        val board = findBoard(a)
        for (beam in BridgeSolutions.allStar(0)!!) { draw(a, board, beam.a, beam.b, beam.material); frame(a) }
        runTest(a)
        assertTrue("main passes", a.phasePassedForTest)
        clickText(a, a.bonusOfferForTest(0))
        frame(a)
        skipDrive(a)
        assertEquals("bonus success text", a.getString(R.string.bridge_bonus_ok_bicycle), status(a))
        assertTrue("bonus picture is the bicycle across", a.pictureForTest?.vehicle == VehicleKind.BICYCLE)
        c.pause().stop().destroy()
        val c2 = open()
        val a2 = c2.get()
        assertEquals("reopened bonus status", a2.getString(R.string.bridge_bonus_ok_bicycle), status(a2))
        assertTrue("reopened bonus still shows the bicycle on the right", a2.pictureForTest?.vehicle == VehicleKind.BICYCLE && a2.pictureForTest!!.axleXs.first() >= 250f)
        c2.pause().stop().destroy()
    }

    @Test
    fun bonusOnBridgesThreeToSevenPutsTheBusOnTheRightCliff() {
        for (level in listOf(2, 3, 4, 5, 6)) {
            app.getSharedPreferences("inkduo", Context.MODE_PRIVATE).edit().clear().commit()
            Store(app).clearSession(BridgeActivity.GAME_ID)
            val c = openAtStart()
            val a = c.get()
            for (j in 0..level) a.unlockForTest(j)
            a.showStartPageForTest()
            frame(a)
            a.startCard(level).performClick()
            shadowOf(Looper.getMainLooper()).idle()
            frame(a)
            assertEquals("opened bridge ${level + 1}", level, a.levelForTest)
            val board = findBoard(a)
            for (beam in BridgeSolutions.allStar(level)!!) {
                draw(a, board, beam.a, beam.b, beam.material); frame(a)
            }
            runTest(a)
            assertTrue("bridge ${level + 1} passes", a.phasePassedForTest)
            clickText(a, a.bonusOfferForTest(level))
            frame(a)
            skipDrive(a)
            assertEquals("bus bonus ok on bridge ${level + 1}", a.getString(R.string.bridge_bonus_ok_bus), status(a))
            val pic = a.pictureForTest
            assertTrue("bus shown across on bridge ${level + 1}", pic != null && pic.vehicle == VehicleKind.BUS)
            val gap = BridgeLevels.level(level).gap
            assertTrue("bus stands on the right cliff of bridge ${level + 1}", pic!!.axleXs.first() >= gap)
            c.pause().stop().destroy()
        }
    }
}
