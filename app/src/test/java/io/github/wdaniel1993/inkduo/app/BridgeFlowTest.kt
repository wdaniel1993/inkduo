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
import io.github.wdaniel1993.inkduo.games.bridge.BridgeCodec
import io.github.wdaniel1993.inkduo.games.bridge.BridgeGeometry
import io.github.wdaniel1993.inkduo.games.bridge.BridgeRules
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
import org.robolectric.shadows.ShadowAlertDialog

/** The bridge build loop through the real screen: strokes to snapped beams, refusals, undo, eraser, Test. */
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
        frame(c.get())
        return c
    }

    @Test
    fun aStrokeBecomesASnappedBeamAndClosesTheRoad() {
        val c = open()
        val activity = c.get()
        val board = findBoard(activity)
        val test = button(activity, activity.getString(R.string.button_test))
        assertEquals("Test hides until the road is closed", View.GONE, test.visibility)
        draw(activity, board, Pt(0f, 0f), Pt(100f, 0f))
        frame(activity)
        assertEquals(listOf(Beam.of(Pt(0f, 0f), Pt(100f, 0f))), activity.beamsForTest)
        assertEquals("a 100 unit beam uses 100 ink of 200", 100f, activity.inkLeftForTest, 0.01f)
        assertEquals("the road is closed", activity.getString(R.string.bridge_road_closed), status(activity))
        assertEquals("Test appears on a closed road", View.VISIBLE, test.visibility)
        c.pause().stop().destroy()
    }

    @Test
    fun refusalsShowTheirReasonAndNeverAddABeam() {
        val c = open()
        val activity = c.get()
        val board = findBoard(activity)
        // A point in the middle of a grid square is too far from every dot: (25, 25) is 35.4 away.
        draw(activity, board, Pt(25f, 25f), Pt(50f, 0f))
        frame(activity)
        assertTrue("no beam from a point off the grid", activity.beamsForTest.isEmpty())
        assertEquals(activity.getString(R.string.bridge_draw_dots), status(activity))
        // 141 units between two anchors is longer than the 130 limit.
        draw(activity, board, Pt(0f, 0f), Pt(100f, 100f))
        frame(activity)
        assertTrue(activity.beamsForTest.isEmpty())
        assertEquals(activity.getString(R.string.bridge_too_long), status(activity))
        // The same beam twice.
        draw(activity, board, Pt(0f, 0f), Pt(100f, 0f))
        frame(activity)
        draw(activity, board, Pt(0f, 0f), Pt(100f, 0f))
        frame(activity)
        assertEquals("the duplicate was refused", 1, activity.beamsForTest.size)
        assertEquals(activity.getString(R.string.bridge_twice), status(activity))
        // 200 ink: 100 for the road, 70.7 for a brace, then 70.7 more does not fit.
        draw(activity, board, Pt(0f, 50f), Pt(50f, 0f))
        frame(activity)
        assertEquals(2, activity.beamsForTest.size)
        draw(activity, board, Pt(0f, 100f), Pt(50f, 50f))
        frame(activity)
        assertEquals("no beam without ink", 2, activity.beamsForTest.size)
        assertEquals(activity.getString(R.string.bridge_no_ink), status(activity))
        c.pause().stop().destroy()
    }

    @Test
    fun undoAndTheEraserGiveInkBack() {
        val c = open()
        val activity = c.get()
        val board = findBoard(activity)
        draw(activity, board, Pt(0f, 0f), Pt(50f, 0f))
        frame(activity)
        draw(activity, board, Pt(50f, 0f), Pt(100f, 0f))
        frame(activity)
        assertEquals(2, activity.beamsForTest.size)
        assertEquals(100f, activity.inkLeftForTest, 0.01f)
        clickText(activity, activity.getString(R.string.button_undo))
        frame(activity)
        assertEquals("Undo takes the last beam back", 1, activity.beamsForTest.size)
        assertEquals(150f, activity.inkLeftForTest, 0.01f)

        clickText(activity, activity.getString(R.string.button_eraser))
        frame(activity)
        val eraser = button(activity, activity.getString(R.string.button_eraser))
        assertTrue("the eraser is clearly on", Ui.isOn(eraser))
        assertEquals(activity.getString(R.string.bridge_erasing), status(activity))
        assertEquals("live ink hides while erasing", false, PenSession.last?.inkVisible)
        // A swipe across the middle of the beam removes it and returns its ink.
        draw(activity, board, Pt(25f, -8f), Pt(25f, 8f))
        frame(activity)
        assertTrue("the beam is gone", activity.beamsForTest.isEmpty())
        assertEquals("its ink came back", 200f, activity.inkLeftForTest, 0.01f)
        // One Undo brings the erased beam back.
        clickText(activity, activity.getString(R.string.button_undo))
        frame(activity)
        assertEquals(1, activity.beamsForTest.size)
        clickText(activity, activity.getString(R.string.button_eraser))
        frame(activity)
        assertFalse("the eraser is off again", Ui.isOn(eraser))
        assertEquals("live ink shows again", true, PenSession.last?.inkVisible)
        c.pause().stop().destroy()
    }

    @Test
    fun theTestPassesWobblesAndLeadsToTheNextBridge() {
        val c = open()
        val activity = c.get()
        val board = findBoard(activity)
        draw(activity, board, Pt(0f, 0f), Pt(100f, 0f))
        frame(activity)
        clickText(activity, activity.getString(R.string.button_test))
        frame(activity)
        assertTrue("a single road beam holds on the first bridge", activity.phasePassedForTest)
        assertEquals(activity.getString(R.string.bridge_holds), status(activity))
        assertEquals("the weakest beam of the bridge is marked", 0, activity.weakestForTest)
        clickText(activity, activity.getString(R.string.button_next_bridge))
        frame(activity)
        assertEquals("the next bridge is level 2", 1, activity.levelForTest)
        assertTrue(activity.beamsForTest.isEmpty())
        assertEquals("its ink is fresh", 350f, activity.inkLeftForTest, 0.01f)
        assertEquals(activity.getString(R.string.bridge_start_hint), status(activity))

        // Level 2: a plain road is a mechanism, so it wobbles.
        draw(activity, board, Pt(0f, 0f), Pt(100f, 0f))
        frame(activity)
        draw(activity, board, Pt(100f, 0f), Pt(200f, 0f))
        frame(activity)
        clickText(activity, activity.getString(R.string.button_test))
        frame(activity)
        assertFalse("a plain road does not pass", activity.phasePassedForTest)
        assertEquals(activity.getString(R.string.bridge_wobbles), status(activity))
        assertEquals("the bridge is kept to brace", 2, activity.beamsForTest.size)

        // One brace to the cliff makes a triangle and the bridge holds; the brace is the weakest beam.
        draw(activity, board, Pt(0f, 50f), Pt(100f, 0f))
        frame(activity)
        clickText(activity, activity.getString(R.string.button_test))
        frame(activity)
        assertTrue("the braced bridge holds", activity.phasePassedForTest)
        assertEquals("the brace carries the most load", 2, activity.weakestForTest)
        assertTrue(activity.brokenForTest.isEmpty())

        clickText(activity, activity.getString(R.string.button_next_bridge))
        frame(activity)
        assertEquals(2, activity.levelForTest)
        assertEquals(480f, activity.inkLeftForTest, 0.01f)

        // Level 3: the two-brace solution from the rules tests passes, and the last bridge offers Play again.
        val l3 = listOf(
            Pt(0f, 0f) to Pt(100f, 0f),
            Pt(100f, 0f) to Pt(150f, 0f),
            Pt(150f, 0f) to Pt(250f, 0f),
            Pt(0f, 50f) to Pt(100f, 0f),
            Pt(150f, 0f) to Pt(250f, 50f),
        )
        for ((a, b) in l3) {
            draw(activity, board, a, b)
            frame(activity)
        }
        assertEquals(5, activity.beamsForTest.size)
        clickText(activity, activity.getString(R.string.button_test))
        frame(activity)
        assertTrue("the wide bridge holds", activity.phasePassedForTest)
        clickText(activity, activity.getString(R.string.button_play_again))
        frame(activity)
        assertEquals("Play again starts at the first bridge", 0, activity.levelForTest)
        assertTrue(activity.beamsForTest.isEmpty())
        c.pause().stop().destroy()
    }

    @Test
    fun restartAsksAndClearsTheCurrentBridge() {
        val c = open()
        val activity = c.get()
        val board = findBoard(activity)
        draw(activity, board, Pt(0f, 0f), Pt(100f, 0f))
        frame(activity)
        clickText(activity, "≡")
        shadowOf(Looper.getMainLooper()).idle()
        val menu = ShadowAlertDialog.getLatestAlertDialog()
        assertNotNull("the header menu opens", menu)
        shadowOf(menu).clickOnItem(0) // Restart
        shadowOf(Looper.getMainLooper()).idle()
        val confirm = ShadowAlertDialog.getLatestAlertDialog()
        assertNotNull("Restart asks because beams are laid", confirm)
        confirm!!.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        frame(activity)
        assertTrue("Restart clears the beams", activity.beamsForTest.isEmpty())
        assertEquals("and stays on the same bridge", 0, activity.levelForTest)
        assertEquals(activity.getString(R.string.bridge_start_hint), status(activity))
        c.pause().stop().destroy()
    }

    @Test
    fun aSavedBridgeComesBackAndAnEmptyOneIsNotSaved() {
        val first = open()
        val a = first.get()
        val board = findBoard(a)
        draw(a, board, Pt(0f, 0f), Pt(100f, 0f))
        frame(a)
        first.pause().stop().destroy()

        val second = open()
        val b = second.get()
        assertEquals("the saved beam is back", 1, b.beamsForTest.size)
        assertEquals(0, b.levelForTest)
        assertEquals("and the closed road offers Test again", b.getString(R.string.bridge_road_closed), status(b))
        // Undo the only beam: an empty first bridge leaves no session behind.
        clickText(b, b.getString(R.string.button_undo))
        frame(b)
        assertTrue(b.beamsForTest.isEmpty())
        second.pause().stop().destroy()
        for (i in 0 until 50) {
            if (Store(app).loadSession(BridgeActivity.GAME_ID) == null) break
            Thread.sleep(20)
        }
        assertEquals("an empty bridge is no saved game", null, Store(app).loadSession(BridgeActivity.GAME_ID))

        // Passing the first bridge and going on saves the level, even with no beams yet.
        val third = open()
        val d = third.get()
        draw(d, findBoard(d), Pt(0f, 0f), Pt(100f, 0f))
        frame(d)
        clickText(d, d.getString(R.string.button_test))
        frame(d)
        clickText(d, d.getString(R.string.button_next_bridge))
        frame(d)
        assertEquals(1, d.levelForTest)
        third.pause().stop().destroy()

        val fourth = open()
        val e = fourth.get()
        assertEquals("the reached level is back", 1, e.levelForTest)
        assertTrue(e.beamsForTest.isEmpty())
        fourth.pause().stop().destroy()
    }

    @Test
    fun theMenuOffersTheSavedBridgeAsKeepPlaying() {
        // Save a bridge with a beam and check the codec round trip through the store.
        val c = open()
        val a = c.get()
        draw(a, findBoard(a), Pt(0f, 0f), Pt(100f, 0f))
        frame(a)
        c.pause().stop().destroy()
        for (i in 0 until 50) {
            if (Store(app).loadSession(BridgeActivity.GAME_ID) != null) break
            Thread.sleep(20)
        }
        val session = Store(app).loadSession(BridgeActivity.GAME_ID)
        assertNotNull("the bridge saved under its own key", session)
        val decoded = BridgeCodec.decode(session!!.state)
        assertEquals(listOf(Beam.of(Pt(0f, 0f), Pt(100f, 0f))), decoded.beams)
        assertEquals("no 0.3.0 session key was touched", null, Store(app).loadSession("squiggle"))
    }

    // ---------- helpers ----------

    /** World points (bridge units) to a pen stroke on the board. */
    private fun draw(activity: BridgeActivity, board: InkBoardView, from: Pt, to: Pt) {
        val geo = BridgeGeometry(
            io.github.wdaniel1993.inkduo.games.bridge.BridgeLevels.level(activity.levelForTest),
            board.width.toFloat(),
            board.height.toFloat(),
        )
        val p0 = geo.toView(from)
        val p1 = geo.toView(to)
        val down = MotionEvent.obtain(1000L, 1000L, MotionEvent.ACTION_DOWN, p0.x, p0.y, 0)
        board.dispatchTouchEvent(down)
        down.recycle()
        val move = MotionEvent.obtain(1000L, 1010L, MotionEvent.ACTION_MOVE, (p0.x + p1.x) / 2f, (p0.y + p1.y) / 2f, 0)
        board.dispatchTouchEvent(move)
        move.recycle()
        val up = MotionEvent.obtain(1000L, 1020L, MotionEvent.ACTION_UP, p1.x, p1.y, 0)
        board.dispatchTouchEvent(up)
        up.recycle()
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun status(activity: Activity): String {
        val view = find(activity.window.decorView) { it.tag == BoardGameActivity.STATUS_TAG } as? TextView
        return view?.text?.toString() ?: ""
    }

    private fun button(activity: Activity, label: String): Button = find(activity.window.decorView) { v ->
        v is Button && (v.text.toString() == label || v.contentDescription?.toString() == label)
    } as Button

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
}
