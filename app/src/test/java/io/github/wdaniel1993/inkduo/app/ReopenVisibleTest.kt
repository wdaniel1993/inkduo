package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.content.DialogInterface
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import io.github.wdaniel1993.inkduo.core.data.Store
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
import org.robolectric.shadows.ShadowAlertDialog

/**
 * The reopen bugs: closing and reopening a game must show what was there — checked on the board
 * pixels, not only on the stroke count.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w1080dp-h1440dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReopenVisibleTest {

    private val pageWidth = 1080
    private val pageHeight = 1440
    private val app get() = RuntimeEnvironment.getApplication()

    @Before
    fun setUp() {
        Store(app).clearGallery()
        for (game in listOf("squiggle", "foldedMonster", "twoHalves", "blindPortrait", "oneLineEach")) Store(app).clearSession(game)
    }

    @Test
    fun squiggleReopenedAfterTheLineShowsItAndRefusesASecondLine() {
        val first = open(SquiggleActivity::class.java)
        try {
            val activity = first.get()
            val board = board(activity)
            val w = board.width.toFloat()
            val h = board.height.toFloat()
            stroke(board, w * 0.15f, h * 0.4f, w * 0.65f, h * 0.45f)
            frame(activity)
            assertEquals("the line is accepted", 1, board.strokeCount)
            assertTrue("the line is on the board", inkOnBoard(activity) > 500)
            // Still the same turn: a second line is refused.
            stroke(board, w * 0.2f, h * 0.7f, w * 0.5f, h * 0.75f)
            frame(activity)
            assertEquals("one line only", 1, board.strokeCount)
            assertEquals("One line only — Undo or Done", status(activity))
            first.pause().stop().destroy()
        } finally {
            shadowOf(Looper.getMainLooper()).idle()
        }
        val second = open(SquiggleActivity::class.java)
        try {
            val activity = second.get()
            val board = board(activity)
            assertEquals("the saved squiggle is back", 1, board.strokeCount)
            assertTrue("and it is visible on the board, not a blank page", inkOnBoard(activity) > 500)
            assertEquals("still the squiggle phase", "Your turn: Draw one squiggle", activeLine(activity))
            val w = board.width.toFloat()
            val h = board.height.toFloat()
            stroke(board, w * 0.2f, h * 0.7f, w * 0.5f, h * 0.75f)
            frame(activity)
            assertEquals("a new line is refused, the saved one is still there", 1, board.strokeCount)
            assertTrue("still visible", inkOnBoard(activity) > 500)
            second.pause().stop()
        } finally {
            runCatching { second.destroy() }
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test
    fun squiggleUndoClearsTheSavedLineSoItDoesNotComeBack() {
        val first = open(SquiggleActivity::class.java)
        try {
            val activity = first.get()
            val board = board(activity)
            stroke(board, board.width * 0.15f, board.height * 0.4f, board.width * 0.65f, board.height * 0.45f)
            frame(activity)
            assertEquals(1, board.strokeCount)
            button(activity, "Undo")!!.performClick()
            frame(activity)
            assertEquals("Undo takes the line back", 0, board.strokeCount)
            assertEquals("and the board is blank", 0, inkOnBoard(activity))
            first.pause().stop().destroy()
        } finally {
            shadowOf(Looper.getMainLooper()).idle()
        }
        assertNull("no session is left for a board with no line", Store(app).loadSession("squiggle"))
        val second = open(SquiggleActivity::class.java)
        try {
            val activity = second.get()
            assertEquals(0, board(activity).strokeCount)
            assertEquals(0, inkOnBoard(activity))
            second.pause().stop()
        } finally {
            runCatching { second.destroy() }
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test
    fun monsterReopenedWhileDrawingTheBodyShowsTheRestoredLine() {
        val first = open(MonsterActivity::class.java)
        try {
            val activity = first.get()
            val board = board(activity)
            stroke(board, board.width * 0.4f, board.height * 0.08f, board.width * 0.6f, board.height * 0.15f)
            frame(activity)
            assertEquals("head line drawn", 1, board.strokeCount)
            button(activity, "Done")!!.performClick()
            frame(activity)
            button(activity, "I'm ready")!!.performClick()
            frame(activity)
            // Body: the next part, both the head and the new line visible.
            stroke(board, board.width * 0.35f, board.height * 0.4f, board.width * 0.6f, board.height * 0.5f)
            frame(activity)
            assertEquals(2, board.strokeCount)
            assertTrue("both lines are visible", inkOnBoard(activity) > 500)
            first.pause().stop().destroy()
        } finally {
            shadowOf(Looper.getMainLooper()).idle()
        }
        val second = open(MonsterActivity::class.java)
        try {
            val activity = second.get()
            val board = board(activity)
            assertTrue("restored", MonsterActivity.lastRestored)
            assertEquals("head and body line are back", 2, board.strokeCount)
            assertTrue("the restored body line is visible, not hidden by visibleFrom", inkOnBoard(activity) > 500)
            button(activity, "Done")!!.performClick()
            frame(activity)
            assertNotNull("Done commits the restored body line", button(activity, "I'm ready"))
            second.pause().stop()
        } finally {
            runCatching { second.destroy() }
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test
    fun monsterUndoSavesAndTheLineDoesNotComeBack() {
        val first = open(MonsterActivity::class.java)
        try {
            val activity = first.get()
            val board = board(activity)
            stroke(board, board.width * 0.4f, board.height * 0.08f, board.width * 0.6f, board.height * 0.15f)
            frame(activity)
            button(activity, "Done")!!.performClick()
            frame(activity)
            button(activity, "I'm ready")!!.performClick()
            frame(activity)
            stroke(board, board.width * 0.35f, board.height * 0.4f, board.width * 0.6f, board.height * 0.5f)
            frame(activity)
            assertEquals(2, board.strokeCount)
            button(activity, "Undo")!!.performClick()
            frame(activity)
            assertEquals("Undo takes the body line back", 1, board.strokeCount)
            first.pause().stop().destroy()
        } finally {
            shadowOf(Looper.getMainLooper()).idle()
        }
        val second = open(MonsterActivity::class.java)
        try {
            val activity = second.get()
            assertEquals("the undone line does not come back", 1, board(activity).strokeCount)
            assertTrue("the head is still visible", inkOnBoard(activity) > 200)
            second.pause().stop()
        } finally {
            runCatching { second.destroy() }
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test
    fun twoHalvesUndoingTheOnlyLineClearsTheSession() {
        val first = open(TwoHalvesActivity::class.java)
        try {
            val activity = first.get()
            button(activity, "I'm ready")!!.performClick()
            frame(activity)
            val board = board(activity)
            stroke(board, board.width * 0.1f, board.height * 0.3f, board.width * 0.3f, board.height * 0.5f)
            frame(activity)
            assertEquals(1, board.strokeCount)
            button(activity, "Undo")!!.performClick()
            frame(activity)
            assertEquals(0, board.strokeCount)
            first.pause().stop().destroy()
        } finally {
            shadowOf(Looper.getMainLooper()).idle()
        }
        assertNull("an undone empty game leaves no session behind", Store(app).loadSession("twoHalves"))
        val second = open(TwoHalvesActivity::class.java)
        try {
            val activity = second.get()
            button(activity, "I'm ready")!!.performClick()
            frame(activity)
            assertEquals("starts fresh", 0, board(activity).strokeCount)
            // Only the grey seam is on the board, no ink.
            assertTrue("no ink on the fresh board", inkOnBoard(activity) < 2000)
            second.pause().stop()
        } finally {
            runCatching { second.destroy() }
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test
    fun oneLineEachCancelThenNameOpensTheDialogAgain() {
        val controller = open(OneLineEachActivity::class.java)
        try {
            val activity = controller.get()
            val board = board(activity)
            drawTwelveLines(activity, board)
            shadowOf(Looper.getMainLooper()).idle()
            val dialog = ShadowAlertDialog.getLatestAlertDialog()!!
            dialog.getButton(DialogInterface.BUTTON_NEGATIVE).performClick() // Cancel
            shadowOf(Looper.getMainLooper()).idle()
            frame(activity)
            assertNull("Cancel leaves the picture without saving it", findReveal(activity.window.decorView))
            assertEquals("nothing is in the gallery", 0, Store(app).loadGallery().size)
            assertEquals("the twelve lines are still on the board", 12, board.strokeCount)
            val name = button(activity, "Name")
            assertNotNull("the Name button is offered again", name)
            name!!.performClick()
            shadowOf(Looper.getMainLooper()).idle()
            val again = ShadowAlertDialog.getLatestAlertDialog()
            assertNotNull("tapping Name opens the name dialog again", again)
            assertTrue("and it is showing", again!!.isShowing)
            again.getButton(DialogInterface.BUTTON_POSITIVE).performClick()
            shadowOf(Looper.getMainLooper()).idle()
            frame(activity)
            assertNotNull("named: the reveal shows", findReveal(activity.window.decorView))
            controller.pause().stop()
        } finally {
            runCatching { controller.destroy() }
            shadowOf(Looper.getMainLooper()).idle()
        }
        assertEquals(1, Store(app).loadGallery().size)
    }

    @Test
    fun oneLineEachReopenedAtTwelveLinesHasTheDialogUpAndNoLineThirteen() {
        val prompt: String
        val first = open(OneLineEachActivity::class.java)
        try {
            val activity = first.get()
            drawTwelveLines(activity, board(activity))
            shadowOf(Looper.getMainLooper()).idle()
            assertNotNull(ShadowAlertDialog.getLatestAlertDialog())
            prompt = promptText(activity)
            assertTrue("a prompt is shown before closing", prompt.isNotEmpty())
            first.pause().stop().destroy() // closed with the dialog up
        } finally {
            shadowOf(Looper.getMainLooper()).idle()
        }
        val second = open(OneLineEachActivity::class.java)
        try {
            val activity = second.get()
            shadowOf(Looper.getMainLooper()).idle()
            val board = board(activity)
            val dialog = ShadowAlertDialog.getLatestAlertDialog()
            assertNotNull("reopened at twelve lines: the name dialog is up", dialog)
            assertTrue("and showing", dialog!!.isShowing)
            assertEquals("the saved prompt is kept on reopen", prompt, promptText(activity))
            assertEquals("no 'Line 13 of 12' behind it", "", status(activity))
            assertEquals("all twelve lines are on the board", 12, board.strokeCount)
            stroke(board, board.width * 0.6f, board.height * 0.6f, board.width * 0.7f, board.height * 0.7f)
            frame(activity)
            assertEquals("the pen is off behind the dialog: no thirteenth line", 12, board.strokeCount)
            dialog.getButton(DialogInterface.BUTTON_POSITIVE).performClick()
            shadowOf(Looper.getMainLooper()).idle()
            frame(activity)
            assertNotNull("naming reveals the picture", findReveal(activity.window.decorView))
            second.pause().stop()
        } finally {
            runCatching { second.destroy() }
            shadowOf(Looper.getMainLooper()).idle()
        }
        assertEquals(12, Store(app).loadGallery().single().layers.size)
    }

    @Test
    fun anotherPromptComesBackAfterPlayAgainAndIsHiddenWhenLinesAreRestored() {
        val prompt: String
        val first = open(TwoHalvesActivity::class.java)
        try {
            val activity = first.get()
            button(activity, "I'm ready")!!.performClick()
            frame(activity)
            assertEquals(View.VISIBLE, button(activity, "Another prompt")!!.visibility)
            val board = board(activity)
            stroke(board, board.width * 0.1f, board.height * 0.3f, board.width * 0.3f, board.height * 0.5f)
            frame(activity)
            assertEquals("gone after the first line", View.GONE, button(activity, "Another prompt")!!.visibility)
            button(activity, "Done")!!.performClick()
            frame(activity)
            button(activity, "I'm ready")!!.performClick()
            frame(activity)
            button(activity, "Done")!!.performClick()
            frame(activity)
            assertNotNull("the reveal shows", findReveal(activity.window.decorView))
            button(activity, "Play again")!!.performClick()
            frame(activity)
            button(activity, "I'm ready")!!.performClick()
            frame(activity)
            assertEquals("Another prompt is back for the new picture", View.VISIBLE, button(activity, "Another prompt")!!.visibility)
            // Draw a line, close and reopen: the picture with lines has no Another prompt.
            stroke(board(activity), board.width * 0.1f, board.height * 0.3f, board.width * 0.3f, board.height * 0.5f)
            frame(activity)
            prompt = promptText(activity)
            assertTrue("a prompt is shown before closing", prompt.isNotEmpty())
            first.pause().stop().destroy()
        } finally {
            shadowOf(Looper.getMainLooper()).idle()
        }
        val second = open(TwoHalvesActivity::class.java)
        try {
            val activity = second.get()
            assertEquals("restored with a line: the prompt is fixed", View.GONE, button(activity, "Another prompt")!!.visibility)
            assertEquals("the saved prompt is kept on reopen", prompt, promptText(activity))
            second.pause().stop()
        } finally {
            runCatching { second.destroy() }
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    // ---------- helpers ----------

    private fun <T : Activity> open(cls: Class<T>): ActivityController<T> {
        val controller = Robolectric.buildActivity(cls).setup()
        shadowOf(Looper.getMainLooper()).idle()
        frame(controller.get())
        return controller
    }

    private fun drawTwelveLines(activity: Activity, board: InkBoardView) {
        val w = board.width.toFloat()
        val h = board.height.toFloat()
        for (i in 0 until OneLineEachActivity.TOTAL_LINES) {
            val x = w * (0.15f + (i % 6) * 0.06f)
            stroke(board, x, h * 0.32f, x + w * 0.04f, h * 0.44f)
            frame(activity)
        }
    }

    private fun frame(activity: Activity) {
        val decor = activity.window.decorView
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(pageWidth, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(pageHeight, View.MeasureSpec.EXACTLY),
        )
        decor.layout(0, 0, pageWidth, pageHeight)
        decor.draw(Canvas(Bitmap.createBitmap(pageWidth, pageHeight, Bitmap.Config.ARGB_8888)))
        shadowOf(Looper.getMainLooper()).idle()
    }

    /** Dark pixels inside the board's rectangle of the drawn frame: the visible ink. */
    private fun inkOnBoard(activity: Activity): Int {
        val board = board(activity)
        val bitmap = Bitmap.createBitmap(pageWidth, pageHeight, Bitmap.Config.ARGB_8888)
        activity.window.decorView.draw(Canvas(bitmap))
        val loc = IntArray(2)
        board.getLocationInWindow(loc)
        var ink = 0
        for (y in loc[1] until minOf(loc[1] + board.height, pageHeight)) {
            for (x in loc[0] until minOf(loc[0] + board.width, pageWidth)) {
                if ((bitmap.getPixel(x, y) and 0xFFFFFF) != 0xFFFFFF) ink++
            }
        }
        bitmap.recycle()
        return ink
    }

    private fun board(activity: Activity): InkBoardView {
        fun walk(v: View): InkBoardView? {
            if (v is InkBoardView) return v
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))?.let { return it }
            return null
        }
        return walk(activity.window.decorView)!!
    }

    private fun button(activity: Activity, text: String): Button? {
        fun walk(v: View): Button? {
            if (v is Button && (v.text.toString() == text || v.contentDescription?.toString() == text)) return v
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))?.let { return it }
            return null
        }
        return walk(activity.window.decorView)
    }

    private fun findReveal(view: View): RevealView? {
        if (view is RevealView && view.visibility == View.VISIBLE) return view
        if (view is ViewGroup) for (i in 0 until view.childCount) findReveal(view.getChildAt(i))?.let { return it }
        return null
    }

    private fun status(activity: Activity): String {
        fun walk(v: View): View? {
            if (v.tag == BoardGameActivity.STATUS_TAG) return v
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))?.let { return it }
            return null
        }
        return (walk(activity.window.decorView) as? TextView)?.text?.toString() ?: ""
    }

    private fun activeLine(activity: Activity): String {
        val out = ArrayList<PlayerCardView>()
        fun walk(v: View) {
            if (v is PlayerCardView) out.add(v)
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(activity.window.decorView)
        return out.first { it.active }.lineText
    }

    /** The prompt line shown on the screen ("“…”" in English, „…“ in German). */
    private fun promptText(activity: Activity): String {
        fun walk(v: View): TextView? {
            if (v is TextView && (v.text.toString().startsWith("“") || v.text.toString().startsWith("„"))) return v
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))?.let { return it }
            return null
        }
        return walk(activity.window.decorView)?.text?.toString() ?: ""
    }

    private fun stroke(board: InkBoardView, x0: Float, y0: Float, x1: Float, y1: Float) {
        val down = MotionEvent.obtain(1000L, 1000L, MotionEvent.ACTION_DOWN, x0, y0, 0)
        board.dispatchTouchEvent(down)
        down.recycle()
        val up = MotionEvent.obtain(1000L, 1020L, MotionEvent.ACTION_UP, x1, y1, 0)
        board.dispatchTouchEvent(up)
        up.recycle()
        shadowOf(Looper.getMainLooper()).idle()
    }
}
