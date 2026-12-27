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
import org.junit.Assert.assertFalse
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
 * A Samsung Galaxy Tab S6 S Pen on the MotionEvent fallback: its eraser tip (TOOL_TYPE_ERASER)
 * and held side button (BUTTON_STYLUS_PRIMARY / SECONDARY) erase ONLY where the game has an
 * Eraser; in a game without one they do nothing — no ink, no erase. While an erase gesture runs
 * no live ink shows on the way. The BOOX path is covered by PenListenerEraseTest.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w1080dp-h1440dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PenButtonEraseTest {

    private val app get() = RuntimeEnvironment.getApplication()
    private val pen get() = PenSession.last!!

    @Test
    fun theEraserTipAndSideButtonEraseOnlyWhereThereIsAnEraserAndDoNothingOtherwise() {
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

        // No Eraser in the game: the eraser tip does nothing at all.
        gesture(surface, MotionEvent.TOOL_TYPE_ERASER, 0)
        assertEquals("the eraser tip lays no ink", 0, ink.size)
        assertEquals("and erases nothing without an Eraser", 0, erased.size)
        assertEquals("nor starts a pen gesture", 0, downs)
        assertEquals(0, ups)

        // No Eraser: a held side button does nothing either (no ink, no erase).
        gesture(surface, MotionEvent.TOOL_TYPE_STYLUS, MotionEvent.BUTTON_STYLUS_PRIMARY)
        gesture(surface, MotionEvent.TOOL_TYPE_STYLUS, MotionEvent.BUTTON_STYLUS_SECONDARY)
        assertEquals("a held button draws no ink without an Eraser", 0, ink.size)
        assertEquals("and erases nothing", 0, erased.size)
        assertEquals(0, downs)
        assertEquals(0, ups)
        assertTrue("nothing is previewed either", surface.liveStroke().isEmpty())

        // A plain stylus still draws.
        gesture(surface, MotionEvent.TOOL_TYPE_STYLUS, 0)
        assertEquals("the plain stylus draws", 1, ink.size)
        assertEquals(0, erased.size)
        assertEquals("a normal stroke reports pen down", 1, downs)
        assertEquals("and pen up", 1, ups)

        // The game has an Eraser now: both the eraser tip and either stylus button erase.
        surface.setSideButtonErase(true)
        gesture(surface, MotionEvent.TOOL_TYPE_ERASER, 0)
        assertEquals("the eraser tip erases with an Eraser", 1, erased.size)
        gesture(surface, MotionEvent.TOOL_TYPE_STYLUS, MotionEvent.BUTTON_STYLUS_PRIMARY)
        assertEquals("the primary stylus button erases", 2, erased.size)
        gesture(surface, MotionEvent.TOOL_TYPE_STYLUS, MotionEvent.BUTTON_STYLUS_SECONDARY)
        assertEquals("the secondary stylus button erases too", 3, erased.size)
        assertEquals("no erase gesture laid ink", 1, ink.size)
        assertEquals("erase gestures do not report pen down", 1, downs)
        assertEquals("nor pen up", 1, ups)
        assertTrue("the erase stroke carries its samples", erased.all { it.points.size >= 2 })
    }

    @Test
    fun noLiveInkShowsWhileErasingWithTheSPen() {
        val view = InkBoardView(app)
        val fallback = BasicInkSurface(view)
        view.fallback = fallback
        fallback.open(
            Rect(0, 0, 400, 400),
            emptyList(),
            object : StrokeListener {
                override fun onStroke(stroke: Stroke) = Unit
            },
        )
        fallback.setInputEnabled(true)
        fallback.setSideButtonErase(true)
        view.measure(
            View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY),
        )
        view.layout(0, 0, 400, 400)

        fun darkPixels(): Int {
            val bitmap = Bitmap.createBitmap(400, 400, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            var ink = 0
            for (y in 0 until 400) for (x in 0 until 400) {
                if ((bitmap.getPixel(x, y) and 0xFFFFFF) != 0xFFFFFF) ink++
            }
            bitmap.recycle()
            return ink
        }

        // Eraser tip dragged across the page: nothing appears on the way.
        view.onTouchEvent(event(MotionEvent.ACTION_DOWN, 1000L, 40f, 40f, MotionEvent.TOOL_TYPE_ERASER, 0))
        view.onTouchEvent(event(MotionEvent.ACTION_MOVE, 1010L, 200f, 200f, MotionEvent.TOOL_TYPE_ERASER, 0))
        assertTrue("the eraser tip previews nothing", fallback.liveStroke().isEmpty())
        assertEquals("no ink on the page while erasing with the eraser tip", 0, darkPixels())
        view.onTouchEvent(event(MotionEvent.ACTION_UP, 1020L, 360f, 360f, MotionEvent.TOOL_TYPE_ERASER, 0))

        // Held side button dragged across the page: nothing appears either.
        view.onTouchEvent(event(MotionEvent.ACTION_DOWN, 2000L, 40f, 40f, MotionEvent.TOOL_TYPE_STYLUS, MotionEvent.BUTTON_STYLUS_PRIMARY))
        view.onTouchEvent(event(MotionEvent.ACTION_MOVE, 2010L, 200f, 200f, MotionEvent.TOOL_TYPE_STYLUS, MotionEvent.BUTTON_STYLUS_PRIMARY))
        assertTrue("the side button previews nothing", fallback.liveStroke().isEmpty())
        assertEquals("no ink on the page while erasing with the side button", 0, darkPixels())
        view.onTouchEvent(event(MotionEvent.ACTION_UP, 2020L, 360f, 360f, MotionEvent.TOOL_TYPE_STYLUS, MotionEvent.BUTTON_STYLUS_PRIMARY))

        // Sanity: a plain stylus stroke does show its live ink on the way.
        view.onTouchEvent(event(MotionEvent.ACTION_DOWN, 3000L, 40f, 40f, MotionEvent.TOOL_TYPE_STYLUS, 0))
        view.onTouchEvent(event(MotionEvent.ACTION_MOVE, 3010L, 200f, 200f, MotionEvent.TOOL_TYPE_STYLUS, 0))
        assertTrue("a plain pen stroke previews its ink", fallback.liveStroke().isNotEmpty())
        assertTrue("and the page shows it", darkPixels() > 0)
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
            gestureThroughBoard(board, MotionEvent.TOOL_TYPE_STYLUS, MotionEvent.BUTTON_STYLUS_PRIMARY, w * 0.05f, h * 0.2f, w * 0.35f, h * 0.6f)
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

    private fun gestureThroughBoard(board: InkBoardView, tool: Int, buttons: Int, x0: Float, y0: Float, x1: Float, y1: Float) {
        val down = event(MotionEvent.ACTION_DOWN, 1000L, x0, y0, tool, buttons)
        board.dispatchTouchEvent(down)
        down.recycle()
        val move = event(MotionEvent.ACTION_MOVE, 1010L, (x0 + x1) / 2, (y0 + y1) / 2, tool, buttons)
        board.dispatchTouchEvent(move)
        move.recycle()
        val up = event(MotionEvent.ACTION_UP, 1020L, x1, y1, tool, buttons)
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
            if (v is Button && (v.text.toString() == text || v.contentDescription?.toString() == text)) return v
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))?.let { return it }
            return null
        }
        val found = walk(activity.window.decorView)
        assertNotNull("button '$text'", found)
        return found
    }
}
