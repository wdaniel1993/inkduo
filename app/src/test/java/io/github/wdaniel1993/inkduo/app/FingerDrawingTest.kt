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
 * The boolean default for a BOOX (with a pen) is covered by Settings.hasPen(context)'s device
 * test; Robolectric has no pen, so the "without a pen" branch is the one exercised here.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w1080dp-h1440dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FingerDrawingTest {

    private val app get() = RuntimeEnvironment.getApplication()

    @Before
    fun clean() {
        Settings.resetDevicePenCacheForTests()
        app.getSharedPreferences("inkduo", Context.MODE_PRIVATE).edit().clear().commit()
        Store(app).clearSession("ticTacToe")
    }

    @Test
    fun fingerDrawingIsOnByDefaultWithoutAPenAndAChoiceWins() {
        assertFalse("Robolectric has no pen", Settings.hasPen(app))
        assertFalse("never the Onyx surface here", Settings.isOnyx())
        assertTrue("on by default without a pen", Settings.fingerDrawing(app))
        Settings.setFingerDrawing(app, false)
        assertFalse("an explicit off stays off", Settings.fingerDrawing(app))
        Settings.setFingerDrawing(app, true)
        assertTrue(Settings.fingerDrawing(app))
    }

    @Test
    fun aPenUsedOnceIsRememberedAndTurnsTheDefaultOffWhileTheChoiceWins() {
        assertFalse(Settings.hasPen(app))
        assertTrue("default without a pen", Settings.fingerDrawing(app))
        val view = View(app).apply { layout(0, 0, 400, 400) }
        val surface = BasicInkSurface(view) { Settings.rememberPen(app) }
        surface.open(
            Rect(0, 0, 400, 400),
            emptyList(),
            object : StrokeListener {
                override fun onStroke(stroke: Stroke) = Unit
            },
        )
        surface.setInputEnabled(true)
        // A finger is not a pen: nothing remembered.
        gesture(surface, MotionEvent.TOOL_TYPE_FINGER, 10f, 10f, 50f, 50f, 90f, 90f)
        assertFalse("a finger does not mark the device as pen-driven", Settings.hasPen(app))
        assertTrue(Settings.fingerDrawing(app))
        // A stylus is: remembered on the device from then on, default flips to off.
        gesture(surface, MotionEvent.TOOL_TYPE_STYLUS, 120f, 120f, 160f, 160f, 200f, 200f)
        assertTrue("a used pen is remembered", Settings.hasPen(app))
        assertTrue("and persisted", Settings.penSeen(app))
        assertFalse("finger drawing is now off by default", Settings.fingerDrawing(app))
        // The player's own choice always wins.
        Settings.setFingerDrawing(app, true)
        assertTrue(Settings.fingerDrawing(app))
    }

    @Test
    fun samsungSPenFeatureCountsAsAPen() {
        assertTrue(Settings.hasPen(app).not())
        shadowOf(app.packageManager).setSystemFeature("com.sec.feature.spen_usp", true)
        Settings.resetDevicePenCacheForTests() // the device checks are cached once per process
        try {
            assertTrue("the S Pen feature is a pen device", Settings.hasPen(app))
            assertTrue("finger drawing defaults off there", Settings.fingerDrawing(app).not())
            assertFalse("but the Onyx surface is never opened for it", Settings.isOnyx())
        } finally {
            shadowOf(app.packageManager).setSystemFeature("com.sec.feature.spen_usp", false)
            Settings.resetDevicePenCacheForTests()
        }
    }

    @Test
    fun aPenCancelsAFingerStrokeAndTakesOverAndASecondFingerCancelsTheStroke() {
        val view = View(app).apply { layout(0, 0, 400, 400) }
        val strokes = ArrayList<Stroke>()
        var downs = 0
        var ups = 0
        val surface = BasicInkSurface(view)
        surface.open(
            Rect(0, 0, 400, 400),
            emptyList(),
            object : StrokeListener {
                override fun onStroke(stroke: Stroke) {
                    strokes.add(stroke)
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
        surface.setFingerDrawing(true)

        // Finger draws, then the pen arrives on a second pointer: it cancels and takes over.
        surface.onTouchEvent(event(MotionEvent.ACTION_DOWN, 1000L, 10f, 10f, MotionEvent.TOOL_TYPE_FINGER))
        surface.onTouchEvent(event(MotionEvent.ACTION_MOVE, 1010L, 20f, 20f, MotionEvent.TOOL_TYPE_FINGER))
        surface.onTouchEvent(
            multi(
                MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), 1020L,
                intArrayOf(0, 1), intArrayOf(MotionEvent.TOOL_TYPE_FINGER, MotionEvent.TOOL_TYPE_STYLUS),
                floatArrayOf(20f, 200f), floatArrayOf(20f, 200f),
            ),
        )
        surface.onTouchEvent(
            multi(
                MotionEvent.ACTION_MOVE, 1030L,
                intArrayOf(0, 1), intArrayOf(MotionEvent.TOOL_TYPE_FINGER, MotionEvent.TOOL_TYPE_STYLUS),
                floatArrayOf(22f, 210f), floatArrayOf(22f, 210f),
            ),
        )
        surface.onTouchEvent(
            multi(
                MotionEvent.ACTION_POINTER_UP or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), 1040L,
                intArrayOf(0, 1), intArrayOf(MotionEvent.TOOL_TYPE_FINGER, MotionEvent.TOOL_TYPE_STYLUS),
                floatArrayOf(22f, 220f), floatArrayOf(22f, 220f),
            ),
        )
        surface.onTouchEvent(event(MotionEvent.ACTION_UP, 1050L, 22f, 22f, MotionEvent.TOOL_TYPE_FINGER))
        assertEquals("only the pen's stroke is produced", 1, strokes.size)
        assertTrue("it starts at the pen's point, not the finger's", strokes[0].points.all { it.x >= 200f })
        assertEquals("pen down reported once for the gesture", 1, downs)
        assertEquals("pen up once", 1, ups)

        // Two fingers drawing: the second finger cancels the stroke; nothing is drawn.
        surface.onTouchEvent(event(MotionEvent.ACTION_DOWN, 2000L, 30f, 30f, MotionEvent.TOOL_TYPE_FINGER))
        surface.onTouchEvent(event(MotionEvent.ACTION_MOVE, 2010L, 40f, 40f, MotionEvent.TOOL_TYPE_FINGER))
        surface.onTouchEvent(
            multi(
                MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), 2020L,
                intArrayOf(0, 1), intArrayOf(MotionEvent.TOOL_TYPE_FINGER, MotionEvent.TOOL_TYPE_FINGER),
                floatArrayOf(40f, 300f), floatArrayOf(40f, 300f),
            ),
        )
        surface.onTouchEvent(
            multi(
                MotionEvent.ACTION_MOVE, 2030L,
                intArrayOf(0, 1), intArrayOf(MotionEvent.TOOL_TYPE_FINGER, MotionEvent.TOOL_TYPE_FINGER),
                floatArrayOf(45f, 305f), floatArrayOf(45f, 305f),
            ),
        )
        surface.onTouchEvent(event(MotionEvent.ACTION_UP, 2040L, 45f, 45f, MotionEvent.TOOL_TYPE_FINGER))
        assertEquals("the cancelled two-finger gesture draws nothing", 1, strokes.size)
        assertEquals("its lift closed the reported gesture", 2, ups)
    }

    @Test
    fun aRestingPalmFollowedByThePenDrawsOnlyThePenStroke() {
        // Finger drawing off (the pen default): a palm down is ignored; the pen draws normally.
        val view = View(app).apply { layout(0, 0, 400, 400) }
        val strokes = ArrayList<Stroke>()
        var downs = 0
        var ups = 0
        val surface = BasicInkSurface(view)
        surface.open(
            Rect(0, 0, 400, 400),
            emptyList(),
            object : StrokeListener {
                override fun onStroke(stroke: Stroke) {
                    strokes.add(stroke)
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
        surface.onTouchEvent(event(MotionEvent.ACTION_DOWN, 1000L, 10f, 10f, MotionEvent.TOOL_TYPE_FINGER))
        assertTrue("the palm lays no ink", strokes.isEmpty())
        surface.onTouchEvent(
            multi(
                MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), 1010L,
                intArrayOf(0, 1), intArrayOf(MotionEvent.TOOL_TYPE_FINGER, MotionEvent.TOOL_TYPE_STYLUS),
                floatArrayOf(10f, 100f), floatArrayOf(10f, 100f),
            ),
        )
        surface.onTouchEvent(
            multi(
                MotionEvent.ACTION_MOVE, 1020L,
                intArrayOf(0, 1), intArrayOf(MotionEvent.TOOL_TYPE_FINGER, MotionEvent.TOOL_TYPE_STYLUS),
                floatArrayOf(12f, 140f), floatArrayOf(12f, 140f),
            ),
        )
        surface.onTouchEvent(
            multi(
                MotionEvent.ACTION_POINTER_UP or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), 1030L,
                intArrayOf(0, 1), intArrayOf(MotionEvent.TOOL_TYPE_FINGER, MotionEvent.TOOL_TYPE_STYLUS),
                floatArrayOf(12f, 180f), floatArrayOf(12f, 180f),
            ),
        )
        surface.onTouchEvent(event(MotionEvent.ACTION_UP, 1040L, 12f, 12f, MotionEvent.TOOL_TYPE_FINGER))
        assertEquals("the pen's stroke is drawn despite the resting palm", 1, strokes.size)
        assertTrue(strokes[0].points.all { it.x >= 100f })
        assertEquals(1, downs)
        assertEquals(1, ups)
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

    private fun multi(
        action: Int,
        time: Long,
        ids: IntArray,
        tools: IntArray,
        xs: FloatArray,
        ys: FloatArray,
    ): MotionEvent {
        val props = Array(ids.size) { i ->
            MotionEvent.PointerProperties().apply {
                id = ids[i]
                toolType = tools[i]
            }
        }
        val coords = Array(ids.size) { i ->
            MotionEvent.PointerCoords().apply {
                x = xs[i]
                y = ys[i]
                pressure = 1f
                toolMajor = 1f
            }
        }
        return MotionEvent.obtain(1000L, time, action, ids.size, props, coords, 0, 0, 1f, 1f, 0, 0, 0, 0)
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
