package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.content.Context
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import io.github.wdaniel1993.inkduo.core.data.Store
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Scribble to erase (v0.3.0): on only with the Settings switch, a tight zigzag over this turn's
 * lines removes them in Squiggle (add phase), Folded Monster and Two Halves, the zigzag itself
 * never stays as ink, Undo brings the lines back, empty paper keeps the zigzag as normal ink and
 * hatching/fur strokes are not scribbles.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w1080dp-h1440dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScribbleToEraseTest {

    private val pageWidth = 1080
    private val pageHeight = 1440
    private val app get() = RuntimeEnvironment.getApplication()

    @Before
    fun setUp() {
        app.getSharedPreferences("inkduo", Context.MODE_PRIVATE).edit().clear().commit()
        Store(app).clearGallery()
        for (game in listOf("twoHalves", "foldedMonster", "squiggle", "blindPortrait", "oneLineEach")) Store(app).clearSession(game)
        Settings.setScribbleToErase(app, true)
    }

    @Test
    fun twoHalvesScribbleErasesThisTurnsLineAndUndoRestoresIt() {
        val controller = Robolectric.buildActivity(TwoHalvesActivity::class.java).setup()
        try {
            val activity = controller.get()
            frame(activity)
            ready(activity)
            val board = board(activity)
            val w = board.width.toFloat()
            val h = board.height.toFloat()
            line(board, w * 0.10f, h * 0.30f, w * 0.26f, h * 0.30f)
            frame(activity)
            assertEquals("one line of this turn", 1, board.strokeCount)
            scribble(board, w * 0.18f, h * 0.30f)
            frame(activity)
            assertEquals("the zigzag erased the line and never stayed as ink", 0, board.strokeCount)
            button(activity, "Undo")!!.performClick()
            frame(activity)
            assertEquals("Undo brings the erased line back", 1, board.strokeCount)
            controller.pause().stop()
        } finally {
            runCatching { controller.destroy() }
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test
    fun twoHalvesScribbleOnEmptyPaperIsNormalInk() {
        val controller = Robolectric.buildActivity(TwoHalvesActivity::class.java).setup()
        try {
            val activity = controller.get()
            frame(activity)
            ready(activity)
            val board = board(activity)
            scribble(board, board.width * 0.18f, board.height * 0.45f)
            frame(activity)
            assertEquals("nothing to erase: the zigzag is ordinary ink", 1, board.strokeCount)
            controller.pause().stop()
        } finally {
            runCatching { controller.destroy() }
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test
    fun withTheSwitchOffTheZigzagAlwaysStaysInk() {
        Settings.setScribbleToErase(app, false)
        val controller = Robolectric.buildActivity(TwoHalvesActivity::class.java).setup()
        try {
            val activity = controller.get()
            frame(activity)
            ready(activity)
            val board = board(activity)
            val w = board.width.toFloat()
            val h = board.height.toFloat()
            line(board, w * 0.10f, h * 0.30f, w * 0.26f, h * 0.30f)
            frame(activity)
            scribble(board, w * 0.18f, h * 0.30f)
            frame(activity)
            assertEquals("with the switch off the zigzag just draws", 2, board.strokeCount)
            controller.pause().stop()
        } finally {
            runCatching { controller.destroy() }
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test
    fun hatchingAcrossAShapeIsNotScribbleErase() {
        val controller = Robolectric.buildActivity(TwoHalvesActivity::class.java).setup()
        try {
            val activity = controller.get()
            frame(activity)
            ready(activity)
            val board = board(activity)
            val w = board.width.toFloat()
            val h = board.height.toFloat()
            line(board, w * 0.10f, h * 0.30f, w * 0.26f, h * 0.30f)
            frame(activity)
            // Wide back-and-forth hatching (120 dp sweeps): shading/fur stays ink.
            hatch(board, w * 0.14f, h * 0.30f)
            frame(activity)
            assertEquals("long hatch sweeps stay ink and erase nothing", 2, board.strokeCount)
            controller.pause().stop()
        } finally {
            runCatching { controller.destroy() }
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test
    fun foldedMonsterScribbleErasesThisPartsLinesAndKeepsCommittedParts() {
        val controller = Robolectric.buildActivity(MonsterActivity::class.java).setup()
        try {
            val activity = controller.get()
            frame(activity)
            val board = board(activity)
            val w = board.width.toFloat()
            val h = board.height.toFloat()
            // Head: a line in the top zone; a scribble over it erases it, Undo restores it.
            line(board, w * 0.32f, h * 0.14f, w * 0.62f, h * 0.14f)
            frame(activity)
            assertEquals(1, board.strokeCount)
            scribble(board, w * 0.47f, h * 0.14f)
            frame(activity)
            assertEquals("the scribble erases the head line and is not ink", 0, board.strokeCount)
            button(activity, "Undo")!!.performClick()
            frame(activity)
            assertEquals("Undo restores the head line", 1, board.strokeCount)
            // Done commits the head; the body turn starts.
            button(activity, "Done")!!.performClick()
            frame(activity)
            ready(activity)
            assertEquals("the committed head stays on the page", 1, board.strokeCount)
            // A body line, then a scribble over it: only the body line goes, the head stays.
            line(board, w * 0.32f, h * 0.50f, w * 0.62f, h * 0.50f)
            frame(activity)
            assertEquals(2, board.strokeCount)
            scribble(board, w * 0.47f, h * 0.50f)
            frame(activity)
            assertEquals("the committed head is untouched", 1, board.strokeCount)
            button(activity, "Undo")!!.performClick()
            frame(activity)
            assertEquals("Undo brings the body line back", 2, board.strokeCount)
            // Empty paper in the body turn: the zigzag is ordinary ink.
            button(activity, "Undo")!!.performClick()
            frame(activity)
            assertEquals(1, board.strokeCount)
            scribble(board, w * 0.47f, h * 0.60f)
            frame(activity)
            assertEquals("nothing to erase: the zigzag stays as ink", 2, board.strokeCount)
            controller.pause().stop()
        } finally {
            runCatching { controller.destroy() }
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test
    fun squiggleScribbleErasesOnlyTheAdditionsOfTheAddPhase() {
        val controller = Robolectric.buildActivity(SquiggleActivity::class.java).setup()
        try {
            val activity = controller.get()
            frame(activity)
            val board = board(activity)
            val w = board.width.toFloat()
            val h = board.height.toFloat()
            line(board, w * 0.20f, h * 0.16f, w * 0.55f, h * 0.16f)
            frame(activity)
            assertEquals("the first squiggle", 1, board.strokeCount)
            button(activity, "Done")!!.performClick()
            frame(activity)
            ready(activity)
            // Add phase: an addition, then a scribble over it.
            line(board, w * 0.20f, h * 0.50f, w * 0.42f, h * 0.50f)
            frame(activity)
            assertEquals(2, board.strokeCount)
            scribble(board, w * 0.31f, h * 0.50f)
            frame(activity)
            assertEquals("the addition is erased, the squiggle stays", 1, board.strokeCount)
            button(activity, "Undo")!!.performClick()
            frame(activity)
            assertEquals("Undo brings the addition back", 2, board.strokeCount)
            // Empty paper in the add phase: the zigzag becomes an addition (normal ink).
            button(activity, "Undo")!!.performClick()
            frame(activity)
            button(activity, "Undo")!!.performClick()
            frame(activity)
            assertEquals("only the squiggle remains", 1, board.strokeCount)
            scribble(board, w * 0.31f, h * 0.70f)
            frame(activity)
            assertEquals("nothing to erase: the zigzag is ordinary ink", 2, board.strokeCount)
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

    private fun button(activity: Activity, text: String): Button? {
        fun walk(v: View): Button? {
            if (v is Button && (v.text.toString() == text || v.contentDescription?.toString() == text)) return v
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))?.let { return it }
            return null
        }
        return walk(activity.window.decorView)
    }

    /** A straight two-point stroke, as the pen fallback delivers one on lift. */
    private fun line(board: InkBoardView, x0: Float, y0: Float, x1: Float, y1: Float) {
        val down = MotionEvent.obtain(1000L, 1000L, MotionEvent.ACTION_DOWN, x0, y0, 0)
        board.dispatchTouchEvent(down)
        down.recycle()
        val up = MotionEvent.obtain(1000L, 1020L, MotionEvent.ACTION_UP, x1, y1, 0)
        board.dispatchTouchEvent(up)
        up.recycle()
        shadowOf(Looper.getMainLooper()).idle()
    }

    /** A tight back-and-forth zigzag around ([cx], [cy]): 16 px drift, 44 px sweeps. */
    private fun scribble(board: InkBoardView, cx: Float, cy: Float) {
        val pts = ArrayList<Pair<Float, Float>>()
        for (s in 0 until 6) {
            val x = cx - 42f + s * 16f
            val y = if (s % 2 == 0) cy - 22f else cy + 22f
            pts.add(Pair(x, y))
        }
        gesture(board, pts)
    }

    /** Wide back-and-forth hatching across a patch: 120 px sweeps, a shading/fur stroke. */
    private fun hatch(board: InkBoardView, cx: Float, cy: Float) {
        val pts = ArrayList<Pair<Float, Float>>()
        for (s in 0 until 6) {
            val x = cx - 40f + s * 16f
            val y = if (s % 2 == 0) cy + 60f else cy - 60f
            pts.add(Pair(x, y))
        }
        gesture(board, pts)
    }

    private fun gesture(board: InkBoardView, pts: List<Pair<Float, Float>>) {
        var t = 1000L
        val down = MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, pts[0].first, pts[0].second, 0)
        board.dispatchTouchEvent(down)
        down.recycle()
        for (i in 1 until pts.size) {
            t += 8
            val move = MotionEvent.obtain(1000L, t, MotionEvent.ACTION_MOVE, pts[i].first, pts[i].second, 0)
            board.dispatchTouchEvent(move)
            move.recycle()
        }
        t += 8
        val up = MotionEvent.obtain(1000L, t, MotionEvent.ACTION_UP, pts.last().first, pts.last().second, 0)
        board.dispatchTouchEvent(up)
        up.recycle()
        shadowOf(Looper.getMainLooper()).idle()
    }
}
