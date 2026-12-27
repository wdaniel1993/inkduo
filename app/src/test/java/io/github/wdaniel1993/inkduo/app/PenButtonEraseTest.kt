package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import io.github.wdaniel1993.inkduo.core.ink.StrokeListener
import io.github.wdaniel1993.inkduo.core.ink.basic.BasicInkSurface
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A Samsung Galaxy Tab S6 S Pen on the MotionEvent fallback: the eraser tip (TOOL_TYPE_ERASER)
 * and the held side button (BUTTON_STYLUS_PRIMARY / SECONDARY) travel as erase gestures, never
 * ink. The side button works only where the game has an Eraser (Two Halves here), like the BOOX
 * pen's own eraser; the eraser tip never lays ink.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w1080dp-h1440dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PenButtonEraseTest {

    private val app get() = RuntimeEnvironment.getApplication()
    private val pen get() = PenSession.last!!

    @Test
    fun theEraserTipErasesAndNeverLaysInkAndTheSideButtonErasesOnlyWhereThereIsAnEraser() {
        val view = View(app).apply { layout(0, 0, 400, 400) }
        val ink = ArrayList<Stroke>()
        val erased = ArrayList<Stroke>()
        var downs = 0
        var ups = 0
        val surface = BasicInkSurface(view)
        surface.open(
            Rect(0, 0, 400, 400),
            emptyList(),
            object : StrokeListener {
                override fun onStroke(stroke: Stroke) {
                    ink.add(stroke)
                }

                override fun onEraseStroke(stroke: Stroke) {
                    erased.add(stroke)
                }

                override fun onPenDown() {
                    downs++
                }

                override fun onPenUp() {
                    ups++
                }
            },
        )
        surface.setInputEnabled(true)

        // The eraser tip is always an erase gesture, even with the side-button eraser off.
        gesture(surface, MotionEvent.TOOL_TYPE_ERASER, 0)
        assertEquals("the eraser tip erases", 1, erased.size)
        assertEquals("the eraser tip lays no ink", 0, ink.size)
        assertEquals("erasing is not a pen-down wait", 0, downs)
        assertEquals("erasing is not a pen-up lift", 0, ups)

        // A held side button with the eraser off draws like a plain stylus (a game without an Eraser).
        gesture(surface, MotionEvent.TOOL_TYPE_STYLUS, MotionEvent.BUTTON_STYLUS_PRIMARY)
        assertEquals("without an eraser game the button draws normally", 1, ink.size)
        assertEquals("nothing is erased", 1, erased.size)
        assertEquals("a normal stroke reports pen down", 1, downs)
        assertEquals("and pen up", 1, ups)

        // With a game Eraser on, either stylus button becomes an erase gesture.
        surface.setSideButtonErase(true)
        gesture(surface, MotionEvent.TOOL_TYPE_STYLUS, MotionEvent.BUTTON_STYLUS_PRIMARY)
        assertEquals("the primary stylus button erases", 2, erased.size)
        gesture(surface, MotionEvent.TOOL_TYPE_STYLUS, MotionEvent.BUTTON_STYLUS_SECONDARY)
        assertEquals("the secondary stylus button erases too", 3, erased.size)
        assertEquals("no ink from the button", 1, ink.size)
        assertEquals("erase gestures do not report pen down", 1, downs)
        assertEquals("nor pen up", 1, ups)
        assertTrue("the erase stroke carries its samples", erased.all { it.points.size >= 2 })
    }

    @Test
    fun twoHalvesErasesALineWithAHeldS6PenButton() {
        val c = Robolectric.buildActivity(TwoHalvesActivity::class.java).setup()
        try {
            val activity = c.get()
            frame(activity)
            button(activity, "I'm ready")!!.performClick()
            frame(activity)
            assertTrue("the game has an Eraser while drawing", pen.sideButtonEraseOn)
            val board = board(activity)
            val w = board.width.toFloat()
            val h = board.height.toFloat()
            line(board, w * 0.1f, h * 0.3f, w * 0.3f, h * 0.32f)
            frame(activity)
            line(board, w * 0.1f, h * 0.5f, w * 0.3f, h * 0.52f)
            frame(activity)
            assertEquals("two lines drawn", 2, board.strokeCount)

            // A swipe with the S Pen side button held across both lines: an erase, no new ink.
            gestureThroughBoard(board, MotionEvent.BUTTON_STYLUS_PRIMARY, w * 0.05f, h * 0.2f, w * 0.35f, h * 0.6f)
            frame(activity)
            assertEquals("the held pen button erased both lines and added none", 0, board.strokeCount)
            button(activity, "Undo")!!.performClick()
            frame(activity)
            assertEquals("one Undo brings both lines back", 2, board.strokeCount)
            c.pause().stop()
        } finally {
            runCatching { c.destroy() }
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    // ---------- helpers ----------

    private fun gesture(surface: BasicInkSurface, tool: Int, buttons: Int) {
        surface.onTouchEvent(event(MotionEvent.ACTION_DOWN, 1000L, 10f, 10f, tool, buttons))
        surface.onTouchEvent(event(MotionEvent.ACTION_MOVE, 1010L, 50f, 50f, tool, buttons))
        surface.onTouchEvent(event(MotionEvent.ACTION_UP, 1020L, 90f, 90f, tool, buttons))
    }

    private fun gestureThroughBoard(board: InkBoardView, buttons: Int, x0: Float, y0: Float, x1: Float, y1: Float) {
        val down = event(MotionEvent.ACTION_DOWN, 1000L, x0, y0, MotionEvent.TOOL_TYPE_STYLUS, buttons)
        board.dispatchTouchEvent(down)
        down.recycle()
        val move = event(MotionEvent.ACTION_MOVE, 1010L, (x0 + x1) / 2, (y0 + y1) / 2, MotionEvent.TOOL_TYPE_STYLUS, buttons)
        board.dispatchTouchEvent(move)
        move.recycle()
        val up = event(MotionEvent.ACTION_UP, 1020L, x1, y1, MotionEvent.TOOL_TYPE_STYLUS, buttons)
        board.dispatchTouchEvent(up)
        up.recycle()
        shadowOf(Looper.getMainLooper()).idle()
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

    private fun event(action: Int, time: Long, x: Float, y: Float, tool: Int, buttons: Int): MotionEvent {
        val props = MotionEvent.PointerProperties().apply {
            id = 0
            toolType = tool
        }
        val coords = MotionEvent.PointerCoords().apply {
            this.x = x
            this.y = y
            pressure = 1f
            toolMajor = 1f
        }
        return MotionEvent.obtain(1000L, time, action, 1, arrayOf(props), arrayOf(coords), 0, buttons, 1f, 1f, 0, 0, 0, 0)
    }

    private fun frame(activity: Activity) {
        val decor = activity.window.decorView
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(1440, View.MeasureSpec.EXACTLY),
        )
        decor.layout(0, 0, 1080, 1440)
        decor.draw(Canvas(Bitmap.createBitmap(1080, 1440, Bitmap.Config.ARGB_8888)))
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
            if (v is Button && v.text.toString() == text) return v
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))?.let { return it }
            return null
        }
        val found = walk(activity.window.decorView)
        assertNotNull("button '$text'", found)
        return found
    }
}
