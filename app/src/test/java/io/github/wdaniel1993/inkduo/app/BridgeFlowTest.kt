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
import io.github.wdaniel1993.inkduo.games.bridge.Beam
import io.github.wdaniel1993.inkduo.games.bridge.BridgeGeometry
import io.github.wdaniel1993.inkduo.games.bridge.BridgeLevels
import io.github.wdaniel1993.inkduo.games.bridge.BridgeSearch
import io.github.wdaniel1993.inkduo.games.bridge.BridgeSolutions
import io.github.wdaniel1993.inkduo.games.bridge.VehicleKind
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
            draw(a, board, beam.a, beam.b)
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
        assertEquals("a bonus break leaves the saved stars unchanged", before, a.starsForTest(0))
        assertTrue("the bridge still counts as passed", a.phasePassedForTest)
        assertEquals(a.getString(R.string.bridge_bonus_broke_bicycle), status(a))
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
        assertEquals("the bonus offer names the vehicle in small letters inside the sentence", "Send the bicycle, too?", a.bonusOfferForTest(0))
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
        assertEquals("the hint changes no pieces", 3, a.beamsForTest.size)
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
            draw(a, board, beam.a, beam.b)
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
        assertTrue("the bonus vehicle crosses too", a.starsForTest(0) and 4 == 4)
        assertEquals("all three stars", 7, a.starsForTest(0))
        val pic = a.pictureForTest
        assertTrue("the bonus vehicle is shown across", pic != null && pic.vehicle == VehicleKind.BICYCLE)
        assertTrue("the bonus vehicle stands on the right cliff, not the left", pic!!.axleXs.isNotEmpty() && pic.axleXs.first() >= 250f)
        assertFalse("the bonus offer is gone after it crossed", a.bonusVisibleForTest)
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
        assertEquals("the other player is next", 1, a.turnForTest)
        assertEquals("two player cards like the other games", 2, a.cardCountForTest)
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
    fun refusalsShowTheirReasonAndNeverAddABeam() {
        val c = open()
        val a = c.get()
        val board = findBoard(a)
        draw(a, board, Pt(25f, 25f), Pt(50f, 0f))
        frame(a)
        assertTrue("no beam from a point off the grid", a.beamsForTest.isEmpty())
        assertEquals(a.getString(R.string.bridge_draw_dots), status(a))
        draw(a, board, Pt(0f, 0f), Pt(100f, 100f))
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
        assertEquals(9, a.beamsForTest.size)
        assertTrue("ink is nearly gone: ${a.inkLeftForTest}", a.inkLeftForTest < 20f)
        draw(a, board, Pt(50f, 100f), Pt(100f, 50f))
        frame(a)
        assertEquals("no beam without ink", 9, a.beamsForTest.size)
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
        assertEquals("Undo gives the turn back", 1, a.turnForTest)
        clickText(a, a.getString(R.string.button_eraser))
        frame(a)
        assertTrue("the eraser is on", Ui.isOn(button(a, a.getString(R.string.button_eraser))))
        draw(a, board, Pt(25f, -8f), Pt(25f, 8f))
        frame(a)
        assertTrue("the beam is erased", a.beamsForTest.isEmpty())
        assertEquals("its ink came back", 850f, a.inkLeftForTest, 0.01f)
        assertEquals("erasing is free: the turn stays", 1, a.turnForTest)
        clickText(a, a.getString(R.string.button_undo))
        frame(a)
        assertEquals("Undo brings the erased beam back", 1, a.beamsForTest.size)
        c.pause().stop().destroy()
    }

    @Test
    fun theTestWalksFivePicturesAndPassesEveryLevel() {
        val c = open()
        val a = c.get()
        val board = findBoard(a)
        for (level in BridgeLevels.all.indices) {
            val winner = BridgeSearch.winner(level)
            assertNotNull("a winning bridge exists for level ${level + 1}", winner)
            winner!!
            for (beam in winner.beams) {
                // One piece per turn, one material per player: skip until this hand can place it.
                var guardHand = 0
                while (BridgeRules.materialFor(a.levelForTest, a.turnForTest) != beam.material && guardHand++ < 4) {
                    clickText(a, a.getString(R.string.bridge_skip))
                    frame(a)
                }
                draw(a, board, beam.a, beam.b)
                frame(a)
            }
            assertEquals("all beams of the winner are on the board", winner.beams.size, a.beamsForTest.size)
            assertTrue("while building, a card says what to draw", a.cardsForTest.any { it.lineText.isNotEmpty() })
            // First tap starts the walk: no card may say Draw a beam, the weakest mark is hidden,
            // and Undo/Eraser are off while the pictures are stepping.
            clickText(a, a.getString(R.string.button_test))
            frame(a)
            assertTrue("viewing the pictures", a.viewingForTest)
            assertTrue("no Draw a beam card during the walk", a.cardsForTest.none { it.lineText.isNotEmpty() })
            assertEquals("no weakest mark during the walk", -1, a.weakestForTest)
            assertFalse("Undo is off during the walk", button(a, a.getString(R.string.button_undo)).isEnabled)
            // Finish stepping.
            var guard = 0
            while (guard++ < 7) {
                val st = status(a)
                if (!(st.startsWith("Picture ") || st.startsWith("Bild "))) break
                button(a, a.getString(R.string.bridge_next_picture)).performClick()
                shadowOf(Looper.getMainLooper()).idle()
                frame(a)
            }
            assertTrue("level ${level + 1} passes", a.phasePassedForTest)
            assertEquals(a.getString(R.string.bridge_holds), status(a))
            assertTrue("the weakest beam is on the board", a.weakestForTest in winner.beams.indices)
            assertTrue("no Draw a beam card after the pass", a.cardsForTest.none { it.lineText.isNotEmpty() })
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
        assertEquals("the bridge is kept to brace", 3, a.beamsForTest.size)
        assertEquals("after the failure the other player starts", 0, a.turnForTest)
        val splash = find(a.window.decorView) { it.tag == "bridgeSplash" }
        assertNotNull("the friendly splash is there", splash)
        assertEquals(View.VISIBLE, splash!!.visibility)
        assertTrue("after a failure the other player sees what to draw again", a.cardsForTest.any { it.lineText.isNotEmpty() })
        // The bridge is drawn bent; erasing along the drawn broken beam must hit it.
        val pic = a.pictureForTest
        assertNotNull("the breaking picture stays for drawing", pic)
        val bi = a.brokenForTest.first()
        val geo = BridgeGeometry(BridgeLevels.level(a.levelForTest), board.width.toFloat(), board.height.toFloat())
        val (pa, pb) = BridgePainter.beamPoints(geo, BridgeState(a.levelForTest, a.beamsForTest), pic)[bi]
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
        assertEquals("the bent beam can be erased where it is drawn", 2, a.beamsForTest.size)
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
        assertEquals("three beams come back", 3, b.beamsForTest.size)
        assertEquals("the closed road offers Test again", b.getString(R.string.bridge_road_closed), status(b))
        assertEquals(View.VISIBLE, button(b, b.getString(R.string.button_test)).visibility)
        again.pause().stop().destroy()
    }

    @Test
    fun undoAfterReopenGivesTheRightTurnBack() {
        val c = open()
        val a = c.get()
        val board = findBoard(a)
        draw(a, board, Pt(0f, 0f), Pt(50f, 0f))
        frame(a)
        assertEquals(1, a.turnForTest)
        draw(a, board, Pt(50f, 0f), Pt(100f, 0f))
        frame(a)
        assertEquals("after two beams it is Fox's turn again", 0, a.turnForTest)
        c.pause().stop().destroy()
        shadowOf(Looper.getMainLooper()).idle()
        val again = open()
        val b = again.get()
        assertEquals(2, b.beamsForTest.size)
        assertEquals(0, b.turnForTest)
        clickText(b, b.getString(R.string.button_undo))
        frame(b)
        assertEquals("Undo takes Owl's beam back", 1, b.beamsForTest.size)
        assertEquals("and gives Owl the turn back", 1, b.turnForTest)
        clickText(b, b.getString(R.string.button_undo))
        frame(b)
        assertEquals(0, b.beamsForTest.size)
        assertEquals("Fox's turn again", 0, b.turnForTest)
        again.pause().stop().destroy()
    }

    @Test
    fun aPassedBridgeComesBackPassed() {
        val c = open()
        val a = c.get()
        val board = findBoard(a)
        val winner = BridgeSearch.winner(0)!!
        for (beam in winner.beams) {
            draw(a, board, beam.a, beam.b)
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
        assertTrue("no Draw a beam card after a pass", b.cardsForTest.none { it.lineText.isNotEmpty() })
        again.pause().stop().destroy()
    }

    // ---------- helpers ----------

    /** Taps Test, then Next until the walk ends (it stops early at a breaking picture). */
    private fun runTest(a: BridgeActivity) {
        clickText(a, a.getString(R.string.button_test))
        frame(a)
        var guard = 0
        while (guard++ < 7) {
            val st = status(a)
            val stepping = st.startsWith("Picture ") || st.startsWith("Bild ")
            if (!stepping) break
            val next = button(a, a.getString(R.string.bridge_next_picture))
            if (next.visibility != View.VISIBLE) break
            next.performClick()
            shadowOf(Looper.getMainLooper()).idle()
            frame(a)
        }
    }

    private fun draw(activity: BridgeActivity, board: InkBoardView, from: Pt, to: Pt) {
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
        for (beam in BridgeSolutions.allStar(0)!!) { draw(a, board, beam.a, beam.b); frame(a) }
        runTest(a)
        assertTrue("main passes", a.phasePassedForTest)
        clickText(a, a.bonusOfferForTest(0))
        frame(a)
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
                var guard = 0
                while (BridgeRules.materialFor(level, a.turnForTest) != beam.material && guard++ < 4) {
                    clickText(a, a.getString(R.string.bridge_skip)); frame(a)
                }
                draw(a, board, beam.a, beam.b); frame(a)
            }
            runTest(a)
            assertTrue("bridge ${level + 1} passes", a.phasePassedForTest)
            clickText(a, a.bonusOfferForTest(level))
            frame(a)
            assertEquals("bus bonus ok on bridge ${level + 1}", a.getString(R.string.bridge_bonus_ok_bus), status(a))
            val pic = a.pictureForTest
            assertTrue("bus shown across on bridge ${level + 1}", pic != null && pic.vehicle == VehicleKind.BUS)
            val gap = BridgeLevels.level(level).gap
            assertTrue("bus stands on the right cliff of bridge ${level + 1}", pic!!.axleXs.first() >= gap)
            c.pause().stop().destroy()
        }
    }
}
