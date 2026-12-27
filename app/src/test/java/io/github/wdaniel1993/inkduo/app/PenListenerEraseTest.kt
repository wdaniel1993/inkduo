package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.content.DialogInterface
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import io.github.wdaniel1993.inkduo.core.data.Store
import io.github.wdaniel1993.inkduo.core.ink.InkPoint
import io.github.wdaniel1993.inkduo.core.ink.Stroke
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

/**
 * The pen's own eraser / side button (sent through the pen listener, not the button) always
 * erases; and a cancelled Restart mid-game gives the pen back so a move can be played.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w1080dp-h1440dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PenListenerEraseTest {

    private val pageWidth = 1080
    private val pageHeight = 1440
    private val app get() = RuntimeEnvironment.getApplication()
    private val pen get() = PenSession.last!!

    @Before
    fun setUp() {
        Store(app).clearGallery()
        for (game in listOf("foldedMonster", "twoHalves", "ticTacToe", "ultimate", "blindPortrait", "oneLineEach", "squiggle")) Store(app).clearSession(game)
    }

    @Test
    fun foldedMonsterPenEraserAlwaysErasesEvenWithTheButtonOff() {
        val c = Robolectric.buildActivity(MonsterActivity::class.java).setup()
        try {
            val activity = c.get()
            frame(activity)
            val board = board(activity)
            val w = board.width.toFloat()
            val h = board.height.toFloat()
            assertTrue("side-button eraser is on while drawing", pen.sideButtonEraseOn)
            line(board, w * 0.35f, h * 0.08f, w * 0.45f, h * 0.14f)
            frame(activity)
            line(board, w * 0.55f, h * 0.08f, w * 0.62f, h * 0.15f)
            frame(activity)
            assertEquals(2, board.strokeCount)
            assertFalse("the Eraser button is off", activity.window.decorView.findEraserText()?.contains("on") == true)
            // An erase gesture from the pen's own eraser: it must erase, never draw a line.
            pen.listenerForTest!!.onEraseStroke(Stroke(listOf(InkPoint(w * 0.3f, h * 0.2f, 1f), InkPoint(w * 0.7f, h * 0.05f, 1f))))
            frame(activity)
            assertEquals("the pen eraser removed both lines and added none", 0, board.strokeCount)
            c.pause().stop()
        } finally {
            runCatching { c.destroy() }
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test
    fun twoHalvesSideButtonEraserIsOnWhileDrawingAndErases() {
        val c = Robolectric.buildActivity(TwoHalvesActivity::class.java).setup()
        try {
            val activity = c.get()
            frame(activity)
            assertFalse("no side-button eraser on the handover", pen.sideButtonEraseOn)
            button(activity, "I'm ready")!!.performClick()
            frame(activity)
            assertTrue("side-button eraser on while Fox draws", pen.sideButtonEraseOn)
            val board = board(activity)
            val w = board.width.toFloat()
            val h = board.height.toFloat()
            line(board, w * 0.1f, h * 0.3f, w * 0.3f, h * 0.32f)
            frame(activity)
            line(board, w * 0.1f, h * 0.5f, w * 0.3f, h * 0.52f)
            frame(activity)
            assertEquals(2, board.strokeCount)
            pen.listenerForTest!!.onEraseStroke(Stroke(listOf(InkPoint(w * 0.05f, h * 0.2f, 1f), InkPoint(w * 0.35f, h * 0.6f, 1f))))
            frame(activity)
            assertEquals("the pen's own eraser takes both lines", 0, board.strokeCount)
            button(activity, "Undo")!!.performClick()
            frame(activity)
            assertEquals("one Undo brings both back", 2, board.strokeCount)
            c.pause().stop()
        } finally {
            runCatching { c.destroy() }
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test
    fun duelRestartCancelGivesThePenBackAndAMovePlays() {
        // Tic Tac Toe: move, Restart, Cancel, then another move is accepted.
        val ttt = Robolectric.buildActivity(TicTacToeActivity::class.java).setup()
        try {
            val activity = ttt.get()
            frame(activity)
            val board = board(activity)
            val w = board.width.toFloat()
            val h = board.height.toFloat()
            line(board, w * 0.05f, h * 0.05f, w * 0.25f, h * 0.25f)
            frame(activity)
            assertEquals("one mark drawn", 1, board.strokeCount)
            restartThenCancel(activity)
            frame(activity)
            assertFalse("after Cancel the pen is on again", pen.paused)
            line(board, w * 0.70f, h * 0.05f, w * 0.92f, h * 0.25f)
            frame(activity)
            assertEquals("a move can be played after the cancelled Restart", 2, board.strokeCount)
            ttt.pause().stop()
        } finally {
            runCatching { ttt.destroy() }
            shadowOf(Looper.getMainLooper()).idle()
        }
        // Ultimate: same flow in the framed centre board.
        val ult = Robolectric.buildActivity(UltimateActivity::class.java).setup()
        try {
            val activity = ult.get()
            frame(activity)
            val board = board(activity)
            val w = board.width.toFloat()
            val h = board.height.toFloat()
            val left = w * 4f / 9f + w / 9f * 0.15f
            val top = h * 4f / 9f + h / 9f * 0.15f
            val size = w / 9f * 0.7f
            line(board, left, top, left + size, top + size)
            frame(activity)
            assertEquals(1, board.strokeCount)
            restartThenCancel(activity)
            frame(activity)
            assertFalse("Ultimate: the pen is on again after Cancel", pen.paused)
            line(board, left + size, top, left, top + size)
            frame(activity)
            assertEquals("Ultimate: the second stroke of the X is accepted after Cancel", 2, board.strokeCount)
            ult.pause().stop()
        } finally {
            runCatching { ult.destroy() }
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    // ---------- helpers ----------

    /** Header menu -> Restart -> the confirmation -> Cancel. */
    private fun restartThenCancel(activity: Activity) {
        button(activity, "≡")!!.performClick()
        shadowOf(Looper.getMainLooper()).idle()
        shadowOf(ShadowAlertDialog.getLatestAlertDialog()).clickOnItem(0)
        shadowOf(Looper.getMainLooper()).idle()
        val confirm = ShadowAlertDialog.getLatestAlertDialog()
        assertNotNull("Restart asks because something was drawn", confirm)
        confirm!!.getButton(DialogInterface.BUTTON_NEGATIVE).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue("after Cancel the pen stays off until the board has refreshed", pen.paused)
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

    private fun button(activity: Activity, text: String): Button? {
        fun walk(v: View): Button? {
            if (v is Button && (v.text.toString() == text || v.contentDescription?.toString() == text)) return v
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))?.let { return it }
            return null
        }
        return walk(activity.window.decorView)
    }

    private fun View.findEraserText(): String? {
        if (this is Button && text.toString().startsWith("Eraser")) return text.toString()
        if (this is ViewGroup) for (i in 0 until childCount) getChildAt(i).findEraserText()?.let { return it }
        return null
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
