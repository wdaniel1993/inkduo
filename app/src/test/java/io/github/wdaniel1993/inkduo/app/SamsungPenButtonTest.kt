package io.github.wdaniel1993.inkduo.app

import android.view.MotionEvent
import android.view.View
import io.github.wdaniel1993.inkduo.core.ink.InkSurface
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import io.github.wdaniel1993.inkduo.core.ink.StrokeListener
import io.github.wdaniel1993.inkduo.core.ink.basic.BasicInkSurface
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Galaxy Tab S6 (Android 13 and older) sends its own actions while the S Pen button is held:
 * 211 down, 212 up, 213 move, 214 cancel — with an empty buttonState. They behave as the normal
 * actions with the button pressed: erase where the game has an Eraser, nothing at all elsewhere.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class SamsungPenButtonTest {

    private val app get() = RuntimeEnvironment.getApplication()

    private class Recorder : StrokeListener {
        val strokes = ArrayList<Stroke>()
        val erases = ArrayList<Stroke>()
        var downs = 0
        var ups = 0
        override fun onStroke(stroke: Stroke) {
            strokes.add(stroke)
        }

        override fun onEraseStroke(stroke: Stroke) {
            erases.add(stroke)
        }

        override fun onPenDown() {
            downs++
        }

        override fun onPenUp() {
            ups++
        }
    }

    private fun surface(sideErase: Boolean, recorder: Recorder): BasicInkSurface {
        val view = View(app).apply { layout(0, 0, 800, 800) }
        val surface = BasicInkSurface(view)
        surface.open(android.graphics.Rect(0, 0, 800, 800), emptyList(), recorder)
        surface.setInputEnabled(true)
        surface.setSideButtonErase(sideErase)
        return surface
    }

    private fun event(action: Int, x: Float, y: Float): MotionEvent =
        MotionEvent.obtain(1000L, 1000L, action, x, y, 0)

    private fun feed(surface: BasicInkSurface, action: Int, x: Float, y: Float) {
        val e = event(action, x, y)
        surface.onTouchEvent(e)
        e.recycle()
    }

    private fun buttonStroke(surface: BasicInkSurface) {
        feed(surface, 211, 100f, 100f) // down with the button held
        feed(surface, 213, 160f, 140f) // move
        feed(surface, 213, 220f, 180f) // move
        feed(surface, 212, 240f, 200f) // up
    }

    @Test
    fun allFourButtonActionsEraseWhereTheGameHasAnEraser() {
        val recorder = Recorder()
        val surface = surface(sideErase = true, recorder = recorder)
        buttonStroke(surface)
        assertEquals("no ink is drawn", 0, recorder.strokes.size)
        assertEquals("the button gesture erases once", 1, recorder.erases.size)
        val stroke = recorder.erases.single()
        assertTrue("the gesture's points were tracked through the 213 moves", stroke.points.size >= 4)
        assertEquals(100f, stroke.points.first().x, 0.01f)
        assertEquals(240f, stroke.points.last().x, 0.01f)
        assertEquals("an erase gesture is not reported as pen down", 0, recorder.downs)

        // 214 cancel: the gesture is dropped, nothing is emitted.
        feed(surface, 211, 50f, 50f)
        feed(surface, 213, 70f, 70f)
        feed(surface, 214, 80f, 80f)
        assertEquals("cancel emits no erase stroke", 1, recorder.erases.size)
        assertEquals("cancel leaves no ink either", 0, recorder.strokes.size)
    }

    @Test
    fun theButtonActionsDoNothingInGamesWithoutAnEraserAndNeverLayInk() {
        val recorder = Recorder()
        val surface = surface(sideErase = false, recorder = recorder) // e.g. a duel
        buttonStroke(surface)
        feed(surface, 211, 50f, 50f)
        feed(surface, 213, 70f, 70f)
        feed(surface, 214, 80f, 80f)
        assertEquals("no ink from a held S Pen button", 0, recorder.strokes.size)
        assertEquals("no erase in a game without an Eraser", 0, recorder.erases.size)
    }

    @Test
    fun theEraserTipAlsoDoesNothingWithoutAnEraser() {
        val recorder = Recorder()
        val view = View(app).apply { layout(0, 0, 800, 800) }
        val surface = BasicInkSurface(view)
        surface.open(android.graphics.Rect(0, 0, 800, 800), emptyList(), recorder)
        surface.setInputEnabled(true)
        surface.setSideButtonErase(false)
        // An eraser tip (toolType ERASER) with side erase off: nothing at all.
        val props = arrayOf(MotionEvent.PointerProperties().apply { id = 0; toolType = MotionEvent.TOOL_TYPE_ERASER })
        val coords = arrayOf(MotionEvent.PointerCoords().apply { x = 100f; y = 100f; pressure = 1f })
        fun tip(action: Int): MotionEvent = MotionEvent.obtain(
            1000L, 1000L, action, 1, props, coords, 0, 0, 1f, 1f, 0, 0, android.view.InputDevice.SOURCE_STYLUS, 0,
        )
        for (action in intArrayOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP)) {
            val e = tip(action)
            surface.onTouchEvent(e)
            e.recycle()
        }
        assertEquals("no ink from the eraser tip", 0, recorder.strokes.size)
        assertEquals("no erase where the game has no Eraser", 0, recorder.erases.size)
        // And with the Eraser on, the same tip erases.
        val recorder2 = Recorder()
        val surface2 = BasicInkSurface(View(app).apply { layout(0, 0, 800, 800) })
        surface2.open(android.graphics.Rect(0, 0, 800, 800), emptyList(), recorder2)
        surface2.setInputEnabled(true)
        surface2.setSideButtonErase(true)
        for (action in intArrayOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP)) {
            val e = tip(action)
            surface2.onTouchEvent(e)
            e.recycle()
        }
        assertEquals("no ink from the eraser tip", 0, recorder2.strokes.size)
        assertEquals("the tip erases where the game has an Eraser", 1, recorder2.erases.size)
    }
}
