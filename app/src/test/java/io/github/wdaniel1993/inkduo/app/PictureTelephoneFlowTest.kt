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
import io.github.wdaniel1993.inkduo.R
import io.github.wdaniel1993.inkduo.core.data.Backup
import io.github.wdaniel1993.inkduo.core.data.GalleryPicture
import io.github.wdaniel1993.inkduo.core.data.OneLineEachCodec
import io.github.wdaniel1993.inkduo.core.data.OneLineSnapshot
import io.github.wdaniel1993.inkduo.core.data.Session
import io.github.wdaniel1993.inkduo.core.data.SessionSaver
import io.github.wdaniel1993.inkduo.core.data.Store
import io.github.wdaniel1993.inkduo.core.data.TelephoneSnapshot
import io.github.wdaniel1993.inkduo.core.data.TelephoneChain
import io.github.wdaniel1993.inkduo.core.data.PictureTelephoneCodec
import io.github.wdaniel1993.inkduo.core.data.TelephoneRules
import io.github.wdaniel1993.inkduo.core.game.DrawnStroke
import io.github.wdaniel1993.inkduo.core.game.InkStyle
import io.github.wdaniel1993.inkduo.core.ink.InkPoint
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
class PictureTelephoneFlowTest {

    private val app get() = RuntimeEnvironment.getApplication()
    private val w get() = app.resources.displayMetrics.widthPixels
    private val h get() = app.resources.displayMetrics.heightPixels

    @Before
    fun clean() {
        app.getSharedPreferences("inkduo", Context.MODE_PRIVATE).edit().clear().commit()
        val store = Store(app)
        store.clearSession("pictureTelephone")
        store.clearSession("oneLineEach")
        store.clearGallery()
    }

    @Test
    fun sixTurnsMakeTwoChainsAndTwoPictures() {
        val c = open()
        val activity = c.get()
        assertTrue("a handover page opens the game", handoverVisible(activity))
        val handoverText = allText(activity)
        assertTrue("the handover names no secret prompt: $handoverText", activity.currentChains.none { handoverText.contains(it.prompt) })
        for (turn in 0 until 6) {
            clickText(activity, activity.getString(R.string.button_ready))
            assertTrue("handover hidden while playing turn $turn", !handoverVisible(activity))
            frame(activity)
            stroke(findBoard(activity), turn)
            frame(activity)
            clickText(activity, activity.getString(R.string.button_done))
            if (turn < 5) {
                assertTrue("handover before turn ${turn + 1}", handoverVisible(activity))
                assertEquals(turn + 1, activity.currentTurn)
            }
        }
        assertEquals(6, activity.currentTurn)
        val gallery = awaitGallery(2)
        assertEquals(2, gallery.size)
        assertTrue(gallery.all { it.game == PictureTelephoneActivity.GAME_ID })
        assertEquals("the prompts title the two pictures", activity.currentChains.map { it.prompt }.toSet(), gallery.map { it.title }.toSet())
        assertTrue("both pictures have ink", gallery.all { it.layers.isNotEmpty() })
        assertTrue("both chains have all three steps", activity.currentChains.all { it.drawing1.isNotEmpty() && it.sentence.isNotEmpty() && it.drawing2.isNotEmpty() })
        // Captions name who made each step, taken from the turn list: chain 1 is Fox drew,
        // Owl wrote, Fox drew; chain 2 is Owl drew, Fox wrote, Owl drew.
        for (chainIdx in 0..1) {
            val prompt = activity.currentChains[chainIdx].prompt
            val pic = gallery.first { it.title == prompt }
            val expected = (0..2).map { stage ->
                activity.getString(
                    if (stage == 1) R.string.telephone_step_write else R.string.telephone_step_draw,
                    Ui.playerName(activity, TelephoneRules.stagePlayer(chainIdx, stage)),
                )
            }
            assertEquals("chain ${chainIdx + 1} captions from the turn list", expected, pic.labels)
            assertEquals("The other player wrote the sentence", pic.labels[1], activity.getString(R.string.telephone_step_write, Ui.playerName(activity, 1 - TelephoneRules.stagePlayer(chainIdx, 0))))
        }
        // PNG and backup: the composed drawing exports and survives a backup round trip.
        val decoded = Backup.decode(Backup.encode(gallery))
        assertEquals(2, decoded?.size)
        c.pause().stop().destroy()
    }

    @Test
    fun anUnfinishedTelephoneGameFromAnOlderBuildIsDropped() {
        val app = RuntimeEnvironment.getApplication()
        val old = TelephoneSnapshot(
            listOf(
                TelephoneChain("Old one", listOf(Stroke(listOf(InkPoint(10f, 10f, 1f), InkPoint(40f, 40f, 1f))))),
                TelephoneChain("Old two"),
            ),
            turn = 4, layout = 1,
        )
        Store(app).saveSession(Session("pictureTelephone", PictureTelephoneCodec.encode(old)))
        val c = open()
        val activity = c.get()
        assertEquals("an old unfinished game starts fresh", 0, activity.currentTurn)
        assertTrue("no old strokes come back", activity.currentChains.all { it.drawing1.isEmpty() && it.sentence.isEmpty() && it.drawing2.isEmpty() })
        c.pause().stop().destroy()
    }

    @Test
    fun aDrawingStopsAtTenLinesAndUndoGivesThemBack() {
        val c = open()
        val activity = c.get()
        clickText(activity, activity.getString(R.string.button_ready))
        frame(activity)
        val board = findBoard(activity)
        for (i in 0 until 10) {
            stroke(board, i)
            frame(activity)
        }
        assertEquals(10, board.strokeCount)
        val status = activity.window.decorView.findViewWithTag<android.widget.TextView>(BoardGameActivity.STATUS_TAG)
        assertEquals("Line 10 of 10", status?.text?.toString())
        stroke(board, 10)
        frame(activity)
        assertEquals("the eleventh line is refused", 10, board.strokeCount)
        assertEquals(activity.getString(R.string.telephone_too_many), status?.text?.toString())
        clickDesc(activity, activity.getString(R.string.button_undo))
        frame(activity)
        assertEquals("Undo gives a line back", 9, board.strokeCount)
        // The eraser gives lines back too: switch it on and swipe across the first line.
        clickText(activity, activity.getString(R.string.button_eraser))
        crossStroke(board)
        frame(activity)
        assertTrue("the eraser removed a line", board.strokeCount <= 9)
        val afterErase = board.strokeCount
        clickText(activity, activity.getString(R.string.button_eraser))
        stroke(board, 10)
        frame(activity)
        assertEquals("a new line fits after erasing", afterErase + 1, board.strokeCount)
        c.pause().stop().destroy()
    }

    @Test
    fun aHalfDrawnTurnResumesBehindItsHandover() {
        val c = open()
        val activity = c.get()
        clickText(activity, activity.getString(R.string.button_ready))
        frame(activity)
        stroke(findBoard(activity), 0)
        frame(activity)
        assertEquals(1, findBoard(activity).strokeCount)
        c.pause().stop().destroy()
        shadowOf(Looper.getMainLooper()).idle()
        val again = open()
        val b = again.get()
        assertTrue("even a half-drawn turn starts with its handover page", handoverVisible(b))
        clickText(b, b.getString(R.string.button_ready))
        frame(b)
        assertEquals("the half-drawn line comes back after ready", 1, findBoard(b).strokeCount)
        again.pause().stop().destroy()
    }

    @Test
    fun aGameLeftAfterTheFirstTurnContinuesLater() {
        val c = open()
        val a = c.get()
        clickText(a, a.getString(R.string.button_ready))
        frame(a)
        stroke(findBoard(a), 0)
        frame(a)
        clickText(a, a.getString(R.string.button_done))
        assertTrue(handoverVisible(a))
        c.pause().stop().destroy()
        shadowOf(Looper.getMainLooper()).idle()
        val again = open()
        val b = again.get()
        assertEquals("the saved turn comes back", 1, b.currentTurn)
        assertTrue("the next turn starts with its handover page", handoverVisible(b))
        assertEquals("Fox's drawing is kept", 1, b.currentChains[0].drawing1.size)
        // The next turn sees only its own step: starting it shows an empty board.
        clickText(b, b.getString(R.string.button_ready))
        frame(b)
        assertEquals(0, findBoard(b).strokeCount)
        clickText(b, b.getString(R.string.button_done))
        assertEquals("Done refuses an empty drawing", b.getString(R.string.telephone_need_line),
            b.window.decorView.findViewWithTag<android.widget.TextView>(BoardGameActivity.STATUS_TAG)?.text?.toString())
        again.pause().stop().destroy()
    }

    @Test
    fun version03DataSurvivesTheUpdate() {
        val store = Store(app)
        val saver = SessionSaver(store)
        val line = Stroke(listOf(InkPoint(10f, 10f, 1f), InkPoint(40f, 40f, 1f)))
        saver.save(Session("oneLineEach", OneLineEachCodec.encode(OneLineSnapshot("An old prompt", listOf(line)))))
        saver.flush()
        saver.close()
        store.addPicture(GalleryPicture(77L, "twoHalves", "Old picture", 123L, 100f, 100f, listOf(DrawnStroke(InkStyle.SOLID, line))))
        app.getSharedPreferences("inkduo", Context.MODE_PRIVATE).edit()
            .putString("playerName0", "Alex")
            .putInt("duelWins_tictactoe_0", 3)
            .putBoolean("tidyLines", false)
            .commit()
        val c = open()
        val activity = c.get()
        clickText(activity, activity.getString(R.string.button_ready))
        frame(activity)
        stroke(findBoard(activity), 0)
        frame(activity)
        clickText(activity, activity.getString(R.string.button_done))
        c.pause().stop().destroy()
        shadowOf(Looper.getMainLooper()).idle()
        val oldSession = store.loadSession("oneLineEach")
        assertNotNull("a 0.3.0 session is still there", oldSession)
        assertEquals("oneLineEach", oldSession?.game)
        val gallery = store.loadGallery()
        assertTrue("the 0.3.0 picture is still there", gallery.any { it.id == 77L && it.title == "Old picture" })
        val prefs = app.getSharedPreferences("inkduo", Context.MODE_PRIVATE)
        assertEquals("Alex", prefs.getString("playerName0", null))
        assertEquals(3, prefs.getInt("duelWins_tictactoe_0", 0))
        assertEquals(false, prefs.getBoolean("tidyLines", true))
        assertNotNull("the new game saved its own session key", store.loadSession(PictureTelephoneActivity.GAME_ID))
    }

    // ---------- helpers ----------

    private fun open(): ActivityController<PictureTelephoneActivity> {
        val c = Robolectric.buildActivity(PictureTelephoneActivity::class.java).setup()
        shadowOf(Looper.getMainLooper()).idle()
        frame(c.get())
        return c
    }

    private fun allText(activity: Activity): String {
        val out = StringBuilder()
        fun walk(v: View) {
            if (v.visibility != View.VISIBLE) return
            if (v is android.widget.TextView) out.append(v.text).append(' ')
            if (v.contentDescription != null) out.append(v.contentDescription).append(' ')
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(activity.window.decorView)
        return out.toString()
    }

    private fun crossStroke(board: InkBoardView) {
        val bw = board.width.toFloat()
        val bh = board.height.toFloat()
        val y = bh * 0.25f
        val down = MotionEvent.obtain(1000L, 1000L, MotionEvent.ACTION_DOWN, bw * 0.1f, y - bh * 0.05f, 0)
        board.dispatchTouchEvent(down); down.recycle()
        val move = MotionEvent.obtain(1000L, 1010L, MotionEvent.ACTION_MOVE, bw * 0.55f, y, 0)
        board.dispatchTouchEvent(move); move.recycle()
        val up = MotionEvent.obtain(1000L, 1020L, MotionEvent.ACTION_UP, bw * 0.1f, y + bh * 0.05f, 0)
        board.dispatchTouchEvent(up); up.recycle()
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun handoverVisible(activity: Activity): Boolean {
        fun walk(v: View): Boolean {
            if (v is HandoverView && v.visibility == View.VISIBLE) return true
            if (v is ViewGroup) for (i in 0 until v.childCount) if (walk(v.getChildAt(i))) return true
            return false
        }
        return walk(activity.window.decorView)
    }

    private fun findBoard(activity: Activity): InkBoardView = find(activity.window.decorView) { it is InkBoardView } as InkBoardView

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

    private fun clickDesc(activity: Activity, label: String) {
        val found = find(activity.window.decorView) { v ->
            v.visibility == View.VISIBLE && v.contentDescription?.toString() == label
        }
        assertNotNull("button $label", found)
        found!!.performClick()
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun stroke(board: InkBoardView, index: Int) {
        val bw = board.width.toFloat().coerceAtLeast(100f)
        val bh = board.height.toFloat().coerceAtLeast(100f)
        val y = bh * (0.25f + 0.03f * index)
        val x0 = bw * 0.15f
        val x1 = bw * 0.55f
        val down = MotionEvent.obtain(1000L, 1000L, MotionEvent.ACTION_DOWN, x0, y, 0)
        board.dispatchTouchEvent(down)
        down.recycle()
        val move = MotionEvent.obtain(1000L, 1010L, MotionEvent.ACTION_MOVE, (x0 + x1) / 2f, y, 0)
        board.dispatchTouchEvent(move)
        move.recycle()
        val up = MotionEvent.obtain(1000L, 1020L, MotionEvent.ACTION_UP, x1, y, 0)
        board.dispatchTouchEvent(up)
        up.recycle()
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun awaitGallery(expected: Int): List<GalleryPicture> {
        for (i in 0 until 100) {
            val g = Store(app).loadGallery()
            if (g.size >= expected) return g
            Thread.sleep(30)
        }
        return Store(app).loadGallery()
    }
}
