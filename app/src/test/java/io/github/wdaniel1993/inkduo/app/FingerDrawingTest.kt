package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import io.github.wdaniel1993.inkduo.core.data.Store
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import io.github.wdaniel1993.inkduo.core.ink.StrokeListener
import io.github.wdaniel1993.inkduo.core.ink.basic.BasicInkSurface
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
import java.time.Duration

/**
 * Finger drawing (v0.3.0): on by default only where there is no pen, the fallback surface takes
 * finger strokes only when the switch is on, and the game screen re-reads the setting on resume.
 * The boolean default for a BOOX (with a pen) is covered by Settings.hasPen()'s device test;
 * Robolectric has no pen, so the "without a pen" branch is the one exercised here.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w1080dp-h1440dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FingerDrawingTest {

    private val app get() = RuntimeEnvironment.getApplication()

    @Before
    fun clean() {
        app.getSharedPreferences("inkduo", Context.MODE_PRIVATE).edit().clear().commit()
        Store(app).clearSession("ticTacToe")
    }

    @Test
    fun fingerDrawingIsOnByDefaultWithoutAPenAndAChoiceWins() {
        assertFalse("Robolectric has no pen", Settings.hasPen())
        assertTrue("on by default without a pen", Settings.fingerDrawing(app))
        Settings.setFingerDrawing(app, false)
        assertFalse("an explicit off stays off", Settings.fingerDrawing(app))
        Settings.setFingerDrawing(app, true)
        assertTrue(Settings.fingerDrawing(app))
    }

    @Test
    fun theFallbackSurfaceTakesAFingerOnlyWhenFingerDrawingIsOn() {
        val view = View(app).apply { layout(0, 0, 400, 400) }
        val strokes = ArrayList<Stroke>()
        val surface = BasicInkSurface(view)
        surface.open(
            Rect(0, 0, 400, 400),
            emptyList(),
            object : StrokeListener {
                override fun onStroke(stroke: Stroke) {
                    strokes.add(stroke)
                }
            },
        )
        surface.setInputEnabled(true)

        gesture(surface, MotionEvent.TOOL_TYPE_FINGER, 10f, 10f, 50f, 50f, 90f, 90f)
        assertTrue("a finger does not draw while the switch is off", strokes.isEmpty())

        surface.setFingerDrawing(true)
        gesture(surface, MotionEvent.TOOL_TYPE_FINGER, 10f, 10f, 50f, 50f, 90f, 90f)
        assertEquals("a finger draws once the switch is on", 1, strokes.size)
        assertTrue("the finger stroke keeps its samples", strokes[0].points.size >= 3)

        surface.setFingerDrawing(false)
        gesture(surface, MotionEvent.TOOL_TYPE_STYLUS, 120f, 120f, 160f, 160f, 200f, 200f)
        assertEquals("the pen still draws with finger drawing off", 2, strokes.size)
    }

    @Test
    fun theGameScreenReReadsTheSettingAndTakesAFingerStrokeOnlyWhenOn() {
        Settings.setFingerDrawing(app, false)
        val controller = Robolectric.buildActivity(TicTacToeActivity::class.java).setup()
        try {
            val activity = controller.get()
            settle(activity)
            val pen = PenSession.last
            assertFalse("the session handed the off setting to the surface", pen!!.fingerDrawing)
            val board = findBoard(activity.window.decorView)!!
            val w = board.width.toFloat()
            val h = board.height.toFloat()
            fingerStroke(board, w * 0.05f, h * 0.04f, w * 0.30f, h * 0.29f)
            advance(450)
            settle(activity)
            assertEquals("a finger draws nothing while finger drawing is off", 0, board.strokeCount)

            // The switch is turned on while the screen is stopped (as the Settings page would).
            controller.pause().stop()
            Settings.setFingerDrawing(app, true)
            controller.start().resume()
            settle(activity)
            assertTrue("the resumed session re-read the setting", pen.fingerDrawing)
            fingerStroke(board, w * 0.05f, h * 0.04f, w * 0.30f, h * 0.29f)
            advance(450)
            settle(activity)
            assertEquals("the finger stroke is in the game", 1, board.strokeCount)
            controller.pause().stop()
        } finally {
            runCatching { controller.destroy() }
            idle()
        }
    }

    // ---------- helpers ----------

    private fun gesture(surface: BasicInkSurface, tool: Int, x0: Float, y0: Float, xm: Float, ym: Float, x1: Float, y1: Float) {
        surface.onTouchEvent(event(MotionEvent.ACTION_DOWN, 1000L, x0, y0, tool))
        surface.onTouchEvent(event(MotionEvent.ACTION_MOVE, 1010L, xm, ym, tool))
        surface.onTouchEvent(event(MotionEvent.ACTION_UP, 1020L, x1, y1, tool))
    }

    private fun fingerStroke(board: InkBoardView, x0: Float, y0: Float, x1: Float, y1: Float) {
        val down = event(MotionEvent.ACTION_DOWN, 1000L, x0, y0, MotionEvent.TOOL_TYPE_FINGER)
        board.dispatchTouchEvent(down)
        down.recycle()
        val move = event(MotionEvent.ACTION_MOVE, 1010L, (x0 + x1) / 2, (y0 + y1) / 2, MotionEvent.TOOL_TYPE_FINGER)
        board.dispatchTouchEvent(move)
        move.recycle()
        val up = event(MotionEvent.ACTION_UP, 1020L, x1, y1, MotionEvent.TOOL_TYPE_FINGER)
        board.dispatchTouchEvent(up)
        up.recycle()
        idle()
    }

    private fun event(action: Int, time: Long, x: Float, y: Float, tool: Int): MotionEvent {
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
        return MotionEvent.obtain(1000L, time, action, 1, arrayOf(props), arrayOf(coords), 0, 0, 1f, 1f, 0, 0, 0, 0)
    }

    private fun settle(activity: Activity) {
        val w = 1080
        val h = 1440
        val decor = activity.window.decorView
        repeat(4) {
            decor.requestLayout()
            decor.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
            decor.layout(0, 0, w, h)
            idle()
        }
        decor.draw(Canvas(Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)))
        idle()
    }

    private fun findBoard(view: View): InkBoardView? {
        if (view is InkBoardView) return view
        if (view is ViewGroup) for (i in 0 until view.childCount) findBoard(view.getChildAt(i))?.let { return it }
        return null
    }

    private fun advance(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()
}
