package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import io.github.wdaniel1993.inkduo.core.data.Store
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

/** Folded Monster: Undo, Redo and Eraser of the part being drawn through LineTools. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w1080dp-h1440dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MonsterToolsTest {

    private val pageWidth = 1080
    private val pageHeight = 1440
    private val app get() = RuntimeEnvironment.getApplication()
    private val pen get() = PenSession.last!!

    @Before
    fun setUp() {
        Store(app).clearGallery()
        for (game in listOf("foldedMonster", "squiggle", "twoHalves", "oneLineEach")) Store(app).clearSession(game)
    }

    @Test
    fun monsterUndoRedoAndEraserWalkThePartBeingDrawn() {
        val controller = Robolectric.buildActivity(MonsterActivity::class.java).setup()
        try {
            val activity = controller.get()
            frame(activity)
            val board = board(activity)
            val w = board.width.toFloat()
            val h = board.height.toFloat()
            assertFalse("Undo starts disabled", button(activity, "Undo")!!.isEnabled)
            assertFalse("Redo starts disabled", button(activity, "Redo")!!.isEnabled)
            line(board, w * 0.35f, h * 0.08f, w * 0.45f, h * 0.14f)
            frame(activity)
            line(board, w * 0.55f, h * 0.08f, w * 0.62f, h * 0.15f)
            frame(activity)
            assertEquals(2, board.strokeCount)
            assertTrue("Undo is enabled after lines were drawn", button(activity, "Undo")!!.isEnabled)
            button(activity, "Undo")!!.performClick()
            frame(activity)
            assertEquals("Undo takes the last line back", 1, board.strokeCount)
            assertTrue("Redo is enabled", button(activity, "Redo")!!.isEnabled)
            button(activity, "Redo")!!.performClick()
            frame(activity)
            assertEquals("Redo brings it back", 2, board.strokeCount)
            // Eraser: hides the live ink, one swipe over both lines removes both.
            val eraser = eraser(activity)
            eraser.performClick()
            frame(activity)
            assertTrue("the eraser is on (black pill)", Ui.isOn(eraser))
            assertEquals("the label stays Eraser", "Eraser", eraser.text.toString())
            assertFalse("live ink hidden while erasing", pen.inkVisible)
            line(board, w * 0.3f, h * 0.2f, w * 0.7f, h * 0.05f)
            frame(activity)
            assertEquals("one swipe takes every line it touches", 0, board.strokeCount)
            button(activity, "Undo")!!.performClick()
            frame(activity)
            assertEquals("one Undo brings both lines back", 2, board.strokeCount)
            eraser.performClick()
            frame(activity)
            assertEquals("Eraser", eraser.text.toString())
            assertTrue("live ink visible again", pen.inkVisible)
            // Done commits the part; the committed lines are not undone by Undo (new turn).
            button(activity, "Done")!!.performClick()
            frame(activity)
            button(activity, "I'm ready")!!.performClick()
            frame(activity)
            assertEquals("the head is still on the page in the body turn", 2, board.strokeCount)
            assertFalse("Undo starts disabled in the new turn", button(activity, "Undo")!!.isEnabled)
            controller.pause().stop()
        } finally {
            runCatching { controller.destroy() }
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test
    fun monsterUndoAndEraserStillWorkAfterReopening() {
        val first = Robolectric.buildActivity(MonsterActivity::class.java).setup()
        try {
            val activity = first.get()
            frame(activity)
            val board = board(activity)
            line(board, board.width * 0.35f, board.height * 0.08f, board.width * 0.5f, board.height * 0.14f)
            frame(activity)
            line(board, board.width * 0.55f, board.height * 0.08f, board.width * 0.62f, board.height * 0.15f)
            frame(activity)
            first.pause().stop().destroy()
        } finally {
            shadowOf(Looper.getMainLooper()).idle()
        }
        val second = Robolectric.buildActivity(MonsterActivity::class.java).setup()
        try {
            val activity = second.get()
            frame(activity)
            val board = board(activity)
            assertEquals("both restored lines are back", 2, board.strokeCount)
            assertTrue("Undo works on the restored turn", button(activity, "Undo")!!.isEnabled)
            button(activity, "Undo")!!.performClick()
            frame(activity)
            assertEquals("the restored turn can be undone", 1, board.strokeCount)
            eraser(activity).performClick()
            frame(activity)
            line(board, board.width * 0.3f, board.height * 0.2f, board.width * 0.7f, board.height * 0.05f)
            frame(activity)
            assertEquals("the eraser works on the restored turn too", 0, board.strokeCount)
            second.pause().stop()
        } finally {
            runCatching { second.destroy() }
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    // ---------- helpers ----------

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

    private fun eraser(activity: Activity): Button {
        fun walk(v: View): Button? {
            if (v is Button && v.text.toString().startsWith("Eraser")) return v
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))?.let { return it }
            return null
        }
        return walk(activity.window.decorView)!!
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
