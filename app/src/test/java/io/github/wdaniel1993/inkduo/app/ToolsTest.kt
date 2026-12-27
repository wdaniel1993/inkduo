package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import io.github.wdaniel1993.inkduo.core.data.Store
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
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowAlertDialog

/** Undo, Redo and the Eraser in Two Halves and Blind Portrait, and the header menu Restart. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w1080dp-h1440dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ToolsTest {

    private val pageWidth = 1080
    private val pageHeight = 1440
    private val app get() = RuntimeEnvironment.getApplication()

    @Before
    fun setUp() {
        Store(app).clearGallery()
        for (game in listOf("twoHalves", "blindPortrait", "oneLineEach")) Store(app).clearSession(game)
    }

    @Test
    fun twoHalvesUndoAndRedoWalkThroughAllLinesOfTheTurn() {
        val controller = Robolectric.buildActivity(TwoHalvesActivity::class.java).setup()
        try {
            val activity = controller.get()
            frame(activity)
            ready(activity)
            val board = board(activity)
            val w = board.width.toFloat()
            val h = board.height.toFloat()
            line(board, w * 0.1f, h * 0.3f, w * 0.2f, h * 0.4f)
            frame(activity)
            line(board, w * 0.25f, h * 0.3f, w * 0.35f, h * 0.4f)
            frame(activity)
            assertEquals(2, board.strokeCount)
            button(activity, "Undo")!!.performClick()
            frame(activity)
            assertEquals(1, board.strokeCount)
            button(activity, "Undo")!!.performClick()
            frame(activity)
            assertEquals("Undo goes back through all lines of this turn", 0, board.strokeCount)
            button(activity, "Redo")!!.performClick()
            frame(activity)
            assertEquals(1, board.strokeCount)
            button(activity, "Redo")!!.performClick()
            frame(activity)
            assertEquals("Redo brings both lines back", 2, board.strokeCount)
            controller.pause().stop()
        } finally {
            runCatching { controller.destroy() }
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test
    fun twoHalvesEraserRemovesWholeLinesAndUndoBringsThemBack() {
        val controller = Robolectric.buildActivity(TwoHalvesActivity::class.java).setup()
        try {
            val activity = controller.get()
            frame(activity)
            ready(activity)
            val board = board(activity)
            val w = board.width.toFloat()
            val h = board.height.toFloat()
            line(board, w * 0.1f, h * 0.3f, w * 0.3f, h * 0.5f)
            frame(activity)
            line(board, w * 0.1f, h * 0.6f, w * 0.3f, h * 0.7f)
            frame(activity)
            assertEquals(2, board.strokeCount)
            val eraser = button(activity, "Eraser")
            assertNotNull("the eraser button is there", eraser)
            eraser!!.performClick()
            frame(activity)
            assertTrue("the eraser shows it is on (black pill)", Ui.isOn(eraser))
            assertEquals("the eraser label stays the same", "Eraser", eraser.text.toString())
            // One stroke across the first line erases that whole line.
            line(board, w * 0.08f, h * 0.45f, w * 0.35f, h * 0.35f)
            frame(activity)
            assertEquals("the whole line is gone, the other stays", 1, board.strokeCount)
            assertEquals("the eraser stroke is not ink on the page", 1, board.strokeCount)
            button(activity, "Undo")!!.performClick()
            frame(activity)
            assertEquals("Undo brings the erased line back", 2, board.strokeCount)
            button(activity, "Redo")!!.performClick()
            frame(activity)
            assertEquals("Redo erases it again", 1, board.strokeCount)
            eraser.performClick()
            frame(activity)
            assertEquals("tap again to draw", "Eraser", eraser.text.toString())
            controller.pause().stop()
        } finally {
            runCatching { controller.destroy() }
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test
    fun twoHalvesUndoStillWorksAfterBackToDrawing() {
        val controller = Robolectric.buildActivity(TwoHalvesActivity::class.java).setup()
        try {
            val activity = controller.get()
            frame(activity)
            ready(activity)
            val board = board(activity)
            val w = board.width.toFloat()
            val h = board.height.toFloat()
            line(board, w * 0.1f, h * 0.3f, w * 0.3f, h * 0.5f)
            frame(activity)
            button(activity, "Done")!!.performClick()
            frame(activity)
            button(activity, "Back to drawing")!!.performClick()
            frame(activity)
            assertEquals("the line is still there", 1, board.strokeCount)
            button(activity, "Undo")!!.performClick()
            frame(activity)
            assertEquals("Undo works on the turn after Back to drawing", 0, board.strokeCount)
            controller.pause().stop()
        } finally {
            runCatching { controller.destroy() }
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test
    fun blindPortraitHasUndoAndRedoButNoEraser() {
        val controller = Robolectric.buildActivity(BlindPortraitActivity::class.java).setup()
        try {
            val activity = controller.get()
            frame(activity)
            ready(activity)
            assertNotNull("Redo", button(activity, "Redo"))
            assertNull("no eraser in Blind Portrait", button(activity, "Eraser"))
            val board = board(activity)
            line(board, board.width * 0.2f, board.height * 0.2f, board.width * 0.6f, board.height * 0.5f)
            frame(activity)
            frame(activity)
            button(activity, "Undo")!!.performClick()
            frame(activity)
            button(activity, "Redo")!!.performClick()
            frame(activity)
            button(activity, "Done")!!.performClick()
            frame(activity)
            ready(activity)
            button(activity, "Done")!!.performClick()
            frame(activity)
            assertNotNull("the reveal shows with the redone line", findReveal(activity.window.decorView))
            controller.pause().stop()
        } finally {
            runCatching { controller.destroy() }
            shadowOf(Looper.getMainLooper()).idle()
        }
        assertEquals("one line was drawn, undone and redone: one layer", 1, Store(app).loadGallery().single().layers.size)
    }

    @Test
    fun headerMenuRestartClearsTheGameAndTheSavedSession() {
        val first = Robolectric.buildActivity(TwoHalvesActivity::class.java).setup()
        try {
            val activity = first.get()
            frame(activity)
            ready(activity)
            val board = board(activity)
            line(board, board.width * 0.1f, board.height * 0.3f, board.width * 0.3f, board.height * 0.5f)
            frame(activity)
            assertEquals(1, board.strokeCount)
            // The header menu: ≡ → Restart → confirm.
            val menu = button(activity, "≡")
            assertNotNull("the header menu button is there", menu)
            menu!!.performClick()
            shadowOf(Looper.getMainLooper()).idle()
            val list = ShadowAlertDialog.getLatestAlertDialog()
            assertNotNull("the menu opens", list)
            shadowOf(list).clickOnItem(0) // Restart
            shadowOf(Looper.getMainLooper()).idle()
            val confirm = ShadowAlertDialog.getLatestAlertDialog()
            assertNotNull("Restart asks because something was drawn", confirm)
            confirm!!.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick()
            shadowOf(Looper.getMainLooper()).idle()
            frame(activity)
            assertEquals("the board is cleared", 0, board.strokeCount)
            assertEquals("and the handover for Fox is back", "I'm ready", button(activity, "I'm ready")?.text.toString())
            first.pause().stop().destroy()
            shadowOf(Looper.getMainLooper()).idle()
        } finally {
            runCatching { first.destroy() }
            shadowOf(Looper.getMainLooper()).idle()
        }
        assertNull("the saved session is cleared", Store(app).loadSession("twoHalves"))
        val second = Robolectric.buildActivity(TwoHalvesActivity::class.java).setup()
        try {
            val activity = second.get()
            frame(activity)
            assertEquals("the old game does not come back", 0, board(activity).strokeCount)
            second.pause().stop()
        } finally {
            runCatching { second.destroy() }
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
