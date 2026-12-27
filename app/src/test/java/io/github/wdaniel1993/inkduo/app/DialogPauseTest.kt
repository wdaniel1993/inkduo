package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.content.DialogInterface
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import io.github.wdaniel1993.inkduo.core.data.Store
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
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowAlertDialog

/**
 * The pen is off while any dialog of a game is up (a Boox does not refresh while raw drawing is
 * on), and the state from before the dialog is restored on cancel. Plus the eraser fixes and
 * One Line Each's restart.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w1080dp-h1440dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DialogPauseTest {

    private val pageWidth = 1080
    private val pageHeight = 1440
    private val app get() = RuntimeEnvironment.getApplication()
    private val pen get() = PenSession.last!!

    @Before
    fun setUp() {
        Store(app).clearGallery()
        for (game in listOf("twoHalves", "blindPortrait", "oneLineEach", "ticTacToe", "squiggle", "foldedMonster")) Store(app).clearSession(game)
    }

    @Test
    fun headerMenuPausesThePenAndRestoresItOnCancel() {
        val controller = Robolectric.buildActivity(TwoHalvesActivity::class.java).setup()
        try {
            val activity = controller.get()
            frame(activity)
            ready(activity)
            assertFalse("before the dialog the pen is on", pen.paused)
            button(activity, "≡")!!.performClick()
            shadowOf(Looper.getMainLooper()).idle()
            val menu = ShadowAlertDialog.getLatestAlertDialog()
            assertNotNull("the menu opens", menu)
            assertTrue("while the menu is open the pen is off", pen.paused)
            menu!!.cancel()
            shadowOf(Looper.getMainLooper()).idle()
            assertTrue("after cancelling the pen stays off until the board has refreshed", pen.paused)
            frame(activity)
            assertFalse("after that frame the pen is on again", pen.paused)
            controller.pause().stop()
        } finally {
            runCatching { controller.destroy() }
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test
    fun restartDialogPausesThePenAndCancelKeepsTheDrawing() {
        val controller = Robolectric.buildActivity(TwoHalvesActivity::class.java).setup()
        try {
            val activity = controller.get()
            frame(activity)
            ready(activity)
            val board = board(activity)
            line(board, board.width * 0.1f, board.height * 0.3f, board.width * 0.3f, board.height * 0.5f)
            frame(activity)
            assertEquals(1, board.strokeCount)
            assertFalse(pen.paused)
            button(activity, "≡")!!.performClick()
            shadowOf(Looper.getMainLooper()).idle()
            shadowOf(ShadowAlertDialog.getLatestAlertDialog()).clickOnItem(0) // Restart
            shadowOf(Looper.getMainLooper()).idle()
            val confirm = ShadowAlertDialog.getLatestAlertDialog()
            assertNotNull("Restart asks because a line was drawn", confirm)
            assertTrue("while the confirm is open the pen is off", pen.paused)
            confirm!!.getButton(DialogInterface.BUTTON_NEGATIVE).performClick()
            shadowOf(Looper.getMainLooper()).idle()
            assertTrue("cancel keeps the pen off until the board has refreshed", pen.paused)
            frame(activity)
            assertFalse("and switches it on after that frame", pen.paused)
            assertEquals("the drawing is untouched", 1, board.strokeCount)
            // Positive: the game restarts, the handover keeps the pen off.
            button(activity, "≡")!!.performClick()
            shadowOf(Looper.getMainLooper()).idle()
            shadowOf(ShadowAlertDialog.getLatestAlertDialog()).clickOnItem(0)
            shadowOf(Looper.getMainLooper()).idle()
            ShadowAlertDialog.getLatestAlertDialog()!!.getButton(DialogInterface.BUTTON_POSITIVE).performClick()
            shadowOf(Looper.getMainLooper()).idle()
            frame(activity)
            assertEquals("the board is cleared", 0, board.strokeCount)
            assertTrue("the handover keeps the pen off", pen.paused)
            ready(activity)
            assertFalse("ready turns the pen back on", pen.paused)
            controller.pause().stop()
        } finally {
            runCatching { controller.destroy() }
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test
    fun namingDialogPausesThePenAndCancelRestoresIt() {
        val controller = Robolectric.buildActivity(OneLineEachActivity::class.java).setup()
        try {
            val activity = controller.get()
            frame(activity)
            val board = board(activity)
            for (i in 0 until OneLineEachActivity.TOTAL_LINES) {
                val x = board.width * (0.15f + (i % 6) * 0.06f)
                line(board, x, board.height * 0.32f, x + board.width * 0.04f, board.height * 0.44f)
                frame(activity)
            }
            shadowOf(Looper.getMainLooper()).idle()
            assertNotNull("the name dialog is up", ShadowAlertDialog.getLatestAlertDialog())
            assertTrue("the pen is off while naming", pen.paused)
            ShadowAlertDialog.getLatestAlertDialog()!!.getButton(DialogInterface.BUTTON_NEGATIVE).performClick()
            shadowOf(Looper.getMainLooper()).idle()
            assertTrue("at twelve lines the pen stays off after Cancel (until Undo)", pen.paused)
            frame(activity)
            assertTrue("and still off after the refresh: nothing can be drawn until Undo", pen.paused)
            line(board, board.width * 0.6f, board.height * 0.7f, board.width * 0.65f, board.height * 0.75f)
            frame(activity)
            assertEquals("no ink lands while the pen is off at twelve lines", 12, board.strokeCount)
            button(activity, "Undo")!!.performClick()
            frame(activity)
            assertFalse("Undo takes a line back and turns the pen on again", pen.paused)
            assertEquals(11, board.strokeCount)
            controller.pause().stop()
        } finally {
            runCatching { controller.destroy() }
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test
    fun theHandoverPageHasTheMenuButtonAndKeepsThePenOff() {
        val controller = Robolectric.buildActivity(TwoHalvesActivity::class.java).setup()
        try {
            val activity = controller.get()
            frame(activity)
            assertNotNull("the handover page shows the menu button", button(activity, "≡"))
            assertTrue("the pen is off on the handover", pen.paused)
            button(activity, "≡")!!.performClick()
            shadowOf(Looper.getMainLooper()).idle()
            assertNotNull("the menu opens over the handover", ShadowAlertDialog.getLatestAlertDialog())
            assertTrue("still off while the menu is open", pen.paused)
            ShadowAlertDialog.getLatestAlertDialog()!!.cancel()
            shadowOf(Looper.getMainLooper()).idle()
            assertTrue("and still off after cancelling on the handover", pen.paused)
            controller.pause().stop()
        } finally {
            runCatching { controller.destroy() }
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test
    fun eraserHidesTheLiveInkAndTakesEveryTouchedLineWithOneUndoForAll() {
        val controller = Robolectric.buildActivity(TwoHalvesActivity::class.java).setup()
        try {
            val activity = controller.get()
            frame(activity)
            ready(activity)
            val board = board(activity)
            val w = board.width.toFloat()
            val h = board.height.toFloat()
            line(board, w * 0.1f, h * 0.3f, w * 0.3f, h * 0.32f)
            frame(activity)
            line(board, w * 0.1f, h * 0.45f, w * 0.3f, h * 0.47f)
            frame(activity)
            line(board, w * 0.1f, h * 0.7f, w * 0.3f, h * 0.72f)
            frame(activity)
            assertEquals(3, board.strokeCount)
            assertTrue("ink is visible before the eraser", pen.inkVisible)
            eraser(activity).performClick()
            frame(activity)
            assertFalse("the live ink is hidden while the eraser is on", pen.inkVisible)
            // One vertical swipe across the first two lines: both disappear.
            line(board, w * 0.08f, h * 0.25f, w * 0.35f, h * 0.55f)
            frame(activity)
            assertEquals("one swipe removes every line it touches", 1, board.strokeCount)
            button(activity, "Undo")!!.performClick()
            frame(activity)
            assertEquals("one Undo brings both lines back", 3, board.strokeCount)
            eraser(activity).performClick()
            frame(activity)
            assertTrue("the live ink is visible again after the eraser", pen.inkVisible)
            controller.pause().stop()
        } finally {
            runCatching { controller.destroy() }
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test
    fun oneLineEachRestartClearsRedoHidesNameAndDisablesBothTools() {
        val controller = Robolectric.buildActivity(OneLineEachActivity::class.java).setup()
        try {
            val activity = controller.get()
            frame(activity)
            val board = board(activity)
            val undo = button(activity, "Undo")!!
            val redo = button(activity, "Redo")!!
            assertFalse("a new game starts with Undo disabled", undo.isEnabled)
            assertFalse("and Redo disabled", redo.isEnabled)
            line(board, board.width * 0.15f, board.height * 0.3f, board.width * 0.2f, board.height * 0.4f)
            frame(activity)
            line(board, board.width * 0.25f, board.height * 0.3f, board.width * 0.3f, board.height * 0.4f)
            frame(activity)
            undo.performClick()
            frame(activity)
            assertEquals(1, board.strokeCount)
            assertTrue("Redo is enabled after Undo", redo.isEnabled)
            // Restart from the menu: confirm (something is drawn).
            button(activity, "≡")!!.performClick()
            shadowOf(Looper.getMainLooper()).idle()
            shadowOf(ShadowAlertDialog.getLatestAlertDialog()).clickOnItem(0)
            shadowOf(Looper.getMainLooper()).idle()
            ShadowAlertDialog.getLatestAlertDialog()!!.getButton(DialogInterface.BUTTON_POSITIVE).performClick()
            shadowOf(Looper.getMainLooper()).idle()
            frame(activity)
            assertEquals("the new game has no lines", 0, board.strokeCount)
            assertFalse("Redo cannot bring back a line of the old game", redo.isEnabled)
            redo.performClick()
            frame(activity)
            assertEquals("nothing comes back", 0, board.strokeCount)
            assertFalse("Undo is disabled in the new game", undo.isEnabled)
            controller.pause().stop()
        } finally {
            runCatching { controller.destroy() }
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    // ---------- helpers ----------

    private fun ready(activity: Activity) {
        button(activity, "I'm ready")?.performClick()
        frame(activity)
    }

    private fun frame(activity: Activity) {
        val decor = activity.window.decorView
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(pageWidth, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(pageHeight, View.MeasureSpec.EXACTLY),
        )
        decor.layout(0, 0, pageWidth, pageHeight)
        decor.draw(android.graphics.Canvas(android.graphics.Bitmap.createBitmap(pageWidth, pageHeight, android.graphics.Bitmap.Config.ARGB_8888)))
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun board(activity: Activity): InkBoardView {
        fun walk(v: View): InkBoardView? {
            if (v is InkBoardView) return v
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))?.let { return it }
            return null
        }
        return walk(activity.window.decorView)!!
    }

    /** The eraser button, on or off ("Eraser" / "Eraser on"). */
    private fun eraser(activity: Activity): Button {
        fun walk(v: View): Button? {
            if (v is Button && v.text.toString().startsWith("Eraser")) return v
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

    private fun line(board: InkBoardView, x0: Float, y0: Float, x1: Float, y1: Float) {
        val down = MotionEvent.obtain(1000L, 1000L, MotionEvent.ACTION_DOWN, x0, y0, 0)
        board.dispatchTouchEvent(down)
        down.recycle()
        val up = MotionEvent.obtain(1000L, 1020L, MotionEvent.ACTION_UP, x1, y1, 0)
        board.dispatchTouchEvent(up)
        up.recycle()
        shadowOf(Looper.getMainLooper()).idle()
    }
}
