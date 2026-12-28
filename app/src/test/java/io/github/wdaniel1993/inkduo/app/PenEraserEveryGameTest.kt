package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import io.github.wdaniel1993.inkduo.app.boards.DotsAndBoxesPainter
import io.github.wdaniel1993.inkduo.app.boards.PaperSoccerPainter
import io.github.wdaniel1993.inkduo.app.boards.SimPainter
import io.github.wdaniel1993.inkduo.app.boards.TicTacToePainter
import io.github.wdaniel1993.inkduo.app.boards.UltimatePainter
import io.github.wdaniel1993.inkduo.core.data.Store
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.GameOptions
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import io.github.wdaniel1993.inkduo.games.dotsandboxes.DotsAndBoxes
import io.github.wdaniel1993.inkduo.games.papersoccer.PaperSoccer
import io.github.wdaniel1993.inkduo.games.sim.Sim
import io.github.wdaniel1993.inkduo.games.tictactoe.TicTacToe
import io.github.wdaniel1993.inkduo.games.ultimate.Ultimate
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
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration

/**
 * The S Pen's eraser tip and side button in EVERY game on the MotionEvent fallback (Galaxy
 * Tab S6): Squiggle, Folded Monster and Two Halves erase with them (only where an Eraser
 * exists — Squiggle's add phase, never its first turn); the five duels, Blind Portrait and One
 * Line Each do nothing at all — no ink, no erase, no move.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w1080dp-h1440dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PenEraserEveryGameTest {

    private val pageWidth = 1080
    private val pageHeight = 1440
    private val app get() = RuntimeEnvironment.getApplication()
    private val pen get() = PenSession.last!!

    @Before
    fun setUp() {
        app.getSharedPreferences("inkduo", Context.MODE_PRIVATE).edit().clear().commit()
        Store(app).clearGallery()
        for (game in listOf(
            "ticTacToe", "ultimate", "dotsAndBoxes-6", "paperSoccer", "sim",
            "squiggle", "foldedMonster", "twoHalves", "blindPortrait", "oneLineEach",
        )) Store(app).clearSession(game)
    }

    // ---------- duels: the eraser tip and side button do nothing ----------

    @Test
    fun ticTacToeTheEraserTipAndButtonDoNothingAndAPenStrokePlays() {
        checkDuel(TicTacToeActivity::class.java) { board, _ ->
            val area = Area(0f, 0f, board.width.toFloat(), board.height.toFloat())
            TicTacToePainter.exampleStrokes(TicTacToe.start(GameOptions(area)))[0]
        }
    }

    @Test
    fun ultimateTheEraserTipAndButtonDoNothingAndAPenStrokePlays() {
        checkDuel(UltimateActivity::class.java) { board, _ ->
            val area = Area(0f, 0f, board.width.toFloat(), board.height.toFloat())
            UltimatePainter.exampleStrokes(Ultimate.start(GameOptions(area)))[0]
        }
    }

    @Test
    fun dotsAndBoxesTheEraserTipAndButtonDoNothingAndAPenStrokePlays() {
        checkDuel(DotsAndBoxesActivity::class.java) { board, activity ->
            val area = boardArea(board, activity, 1f, DotsAndBoxesActivity.BOARD_INSET_DP)
            DotsAndBoxesPainter.exampleStrokes(DotsAndBoxes.start(GameOptions(area, mapOf("size" to "6"))))[0]
        }
    }

    @Test
    fun paperSoccerTheEraserTipAndButtonDoNothingAndAPenStrokePlays() {
        checkDuel(PaperSoccerActivity::class.java) { board, activity ->
            val area = PaperSoccerActivity.pitchArea(Area(0f, 0f, board.width.toFloat(), board.height.toFloat()), activity.resources.displayMetrics.density)
            PaperSoccerPainter().exampleStrokes(PaperSoccer.start(GameOptions(area)))[0]
        }
    }

    @Test
    fun simTheEraserTipAndButtonDoNothingAndAPenStrokePlays() {
        checkDuel(SimActivity::class.java) { board, activity ->
            val area = boardArea(board, activity, 1f, SimActivity.BOARD_INSET_DP)
            SimPainter.exampleStrokes(Sim.start(GameOptions(area)))[0]
        }
    }

    // ---------- drawing games with an Eraser ----------

    @Test
    fun squiggleFirstTurnDoesNothingAndTheAddPhaseErasesWithTipAndButton() {
        val c = open(SquiggleActivity::class.java)
        try {
            val activity = c.get()
            val board = board(activity)
            val w = board.width.toFloat()
            val h = board.height.toFloat()
            assertFalse("no Eraser in the squiggle turn", pen.sideButtonEraseOn)

            // Eraser tip and side button do nothing in the first turn (no Eraser there).
            penGestureAt(board, MotionEvent.TOOL_TYPE_ERASER, 0, w * 0.2f, h * 0.4f, w * 0.6f, h * 0.45f)
            frame(activity)
            penGestureAt(board, MotionEvent.TOOL_TYPE_STYLUS, MotionEvent.BUTTON_STYLUS_PRIMARY, w * 0.2f, h * 0.4f, w * 0.6f, h * 0.45f)
            frame(activity)
            assertEquals("neither gesture drew a squiggle", 0, board.strokeCount)
            penGestureAt(board, MotionEvent.TOOL_TYPE_STYLUS, 0, w * 0.15f, h * 0.4f, w * 0.65f, h * 0.45f)
            frame(activity)
            assertEquals("the plain pen squiggle", 1, board.strokeCount)

            // Add phase: the game has an Eraser; both gestures erase the additions.
            button(activity, "Done")!!.performClick()
            frame(activity)
            button(activity, "I'm ready")!!.performClick()
            frame(activity)
            assertTrue("the add phase has an Eraser", pen.sideButtonEraseOn)
            penGestureAt(board, MotionEvent.TOOL_TYPE_STYLUS, 0, w * 0.2f, h * 0.2f, w * 0.35f, h * 0.25f)
            frame(activity)
            penGestureAt(board, MotionEvent.TOOL_TYPE_STYLUS, 0, w * 0.2f, h * 0.6f, w * 0.35f, h * 0.65f)
            frame(activity)
            assertEquals("squiggle plus two additions", 3, board.strokeCount)

            penGestureAt(board, MotionEvent.TOOL_TYPE_ERASER, 0, w * 0.3f, h * 0.15f, w * 0.25f, h * 0.7f)
            frame(activity)
            assertEquals("the eraser tip took both additions, the squiggle stays", 1, board.strokeCount)
            button(activity, "Undo")!!.performClick()
            frame(activity)
            assertEquals("Undo brings both additions back", 3, board.strokeCount)

            penGestureAt(board, MotionEvent.TOOL_TYPE_STYLUS, MotionEvent.BUTTON_STYLUS_PRIMARY, w * 0.3f, h * 0.15f, w * 0.25f, h * 0.7f)
            frame(activity)
            assertEquals("the side button took both additions too", 1, board.strokeCount)
            button(activity, "Undo")!!.performClick()
            frame(activity)
            assertEquals("and Undo brings them back again", 3, board.strokeCount)
            c.pause().stop()
        } finally {
            runCatching { c.destroy() }
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test
    fun foldedMonsterErasesWithTheEraserTipAndTheSideButton() {
        val c = open(MonsterActivity::class.java)
        try {
            val activity = c.get()
            val board = board(activity)
            val w = board.width.toFloat()
            val h = board.height.toFloat()
            assertTrue("Folded Monster has an Eraser while drawing", pen.sideButtonEraseOn)
            penGestureAt(board, MotionEvent.TOOL_TYPE_STYLUS, 0, w * 0.35f, h * 0.08f, w * 0.45f, h * 0.14f)
            frame(activity)
            penGestureAt(board, MotionEvent.TOOL_TYPE_STYLUS, 0, w * 0.55f, h * 0.08f, w * 0.62f, h * 0.15f)
            frame(activity)
            assertEquals("two lines drawn", 2, board.strokeCount)

            penGestureAt(board, MotionEvent.TOOL_TYPE_ERASER, 0, w * 0.3f, h * 0.2f, w * 0.7f, h * 0.05f)
            frame(activity)
            assertEquals("the eraser tip took both lines", 0, board.strokeCount)
            button(activity, "Undo")!!.performClick()
            frame(activity)
            assertEquals("Undo brings both back", 2, board.strokeCount)

            penGestureAt(board, MotionEvent.TOOL_TYPE_STYLUS, MotionEvent.BUTTON_STYLUS_SECONDARY, w * 0.3f, h * 0.2f, w * 0.7f, h * 0.05f)
            frame(activity)
            assertEquals("the side button took both lines", 0, board.strokeCount)
            button(activity, "Undo")!!.performClick()
            frame(activity)
            assertEquals("Undo brings them back again", 2, board.strokeCount)
            c.pause().stop()
        } finally {
            runCatching { c.destroy() }
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test
    fun twoHalvesErasesWithTheEraserTipAndTheSideButton() {
        val c = open(TwoHalvesActivity::class.java)
        try {
            val activity = c.get()
            val board = board(activity)
            val w = board.width.toFloat()
            val h = board.height.toFloat()
            assertFalse("no Eraser on the handover", pen.sideButtonEraseOn)
            button(activity, "I'm ready")!!.performClick()
            frame(activity)
            assertTrue("Two Halves has an Eraser while drawing", pen.sideButtonEraseOn)
            penGestureAt(board, MotionEvent.TOOL_TYPE_STYLUS, 0, w * 0.1f, h * 0.3f, w * 0.3f, h * 0.32f)
            frame(activity)
            penGestureAt(board, MotionEvent.TOOL_TYPE_STYLUS, 0, w * 0.1f, h * 0.5f, w * 0.3f, h * 0.52f)
            frame(activity)
            assertEquals("two lines drawn in Fox's half", 2, board.strokeCount)

            penGestureAt(board, MotionEvent.TOOL_TYPE_ERASER, 0, w * 0.05f, h * 0.2f, w * 0.35f, h * 0.6f)
            frame(activity)
            assertEquals("the eraser tip took both lines", 0, board.strokeCount)
            button(activity, "Undo")!!.performClick()
            frame(activity)
            assertEquals("Undo brings both back", 2, board.strokeCount)

            penGestureAt(board, MotionEvent.TOOL_TYPE_STYLUS, MotionEvent.BUTTON_STYLUS_PRIMARY, w * 0.05f, h * 0.2f, w * 0.35f, h * 0.6f)
            frame(activity)
            assertEquals("the side button took both lines", 0, board.strokeCount)
            button(activity, "Undo")!!.performClick()
            frame(activity)
            assertEquals("Undo brings them back again", 2, board.strokeCount)
            c.pause().stop()
        } finally {
            runCatching { c.destroy() }
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    // ---------- drawing games without an Eraser: nothing happens ----------

    @Test
    fun blindPortraitTheEraserTipAndButtonDoNothing() {
        val c = open(BlindPortraitActivity::class.java)
        try {
            val activity = c.get()
            val board = board(activity)
            val w = board.width.toFloat()
            val h = board.height.toFloat()
            button(activity, "I'm ready")!!.performClick()
            frame(activity)
            assertFalse("Blind Portrait has no Eraser", pen.sideButtonEraseOn)
            penGestureAt(board, MotionEvent.TOOL_TYPE_ERASER, 0, w * 0.2f, h * 0.2f, w * 0.6f, h * 0.5f)
            frame(activity)
            penGestureAt(board, MotionEvent.TOOL_TYPE_STYLUS, MotionEvent.BUTTON_STYLUS_PRIMARY, w * 0.2f, h * 0.2f, w * 0.6f, h * 0.5f)
            frame(activity)
            assertFalse("the ignored gestures drew nothing", button(activity, "Undo")!!.isEnabled)
            assertEquals("and no ink on the blind page", 0, board.strokeCount)

            // The same stroke with a plain pen does draw (blind: invisible, but Undo lights up).
            penGestureAt(board, MotionEvent.TOOL_TYPE_STYLUS, 0, w * 0.2f, h * 0.2f, w * 0.6f, h * 0.5f)
            frame(activity)
            assertTrue("a plain pen stroke is drawn", button(activity, "Undo")!!.isEnabled)
            c.pause().stop()
        } finally {
            runCatching { c.destroy() }
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test
    fun oneLineEachTheEraserTipAndButtonDoNothing() {
        val c = open(OneLineEachActivity::class.java)
        try {
            val activity = c.get()
            val board = board(activity)
            val w = board.width.toFloat()
            val h = board.height.toFloat()
            assertFalse("One Line Each has no Eraser", pen.sideButtonEraseOn)
            penGestureAt(board, MotionEvent.TOOL_TYPE_ERASER, 0, w * 0.2f, h * 0.2f, w * 0.6f, h * 0.5f)
            frame(activity)
            penGestureAt(board, MotionEvent.TOOL_TYPE_STYLUS, MotionEvent.BUTTON_STYLUS_PRIMARY, w * 0.2f, h * 0.2f, w * 0.6f, h * 0.5f)
            frame(activity)
            assertEquals("the ignored gestures drew nothing", 0, board.strokeCount)
            assertFalse("nothing to undo", button(activity, "Undo")!!.isEnabled)

            penGestureAt(board, MotionEvent.TOOL_TYPE_STYLUS, 0, w * 0.2f, h * 0.2f, w * 0.6f, h * 0.5f)
            frame(activity)
            assertEquals("the plain pen stroke is a line", 1, board.strokeCount)
            assertTrue("and it can be undone", button(activity, "Undo")!!.isEnabled)
            c.pause().stop()
        } finally {
            runCatching { c.destroy() }
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    // ---------- helpers ----------

    /** A duel without an Eraser: tip and button change nothing; the same stroke with a pen plays. */
    private fun <T : Activity> checkDuel(cls: Class<T>, example: (InkBoardView, T) -> Stroke) {
        val c = open(cls)
        try {
            val activity = c.get()
            val board = board(activity)
            val stroke = example(board, activity)
            assertFalse("a duel has no Eraser", pen.sideButtonEraseOn)
            val (x0, y0) = stroke.points.first().x to stroke.points.first().y
            val (x1, y1) = stroke.points.last().x to stroke.points.last().y

            penGestureAt(board, MotionEvent.TOOL_TYPE_ERASER, 0, x0, y0, x1, y1)
            play(activity)
            assertEquals("the eraser tip does nothing in ${cls.simpleName}", 0, board.strokeCount)
            penGestureAt(board, MotionEvent.TOOL_TYPE_STYLUS, MotionEvent.BUTTON_STYLUS_PRIMARY, x0, y0, x1, y1)
            play(activity)
            assertEquals("the side button does nothing in ${cls.simpleName}", 0, board.strokeCount)
            assertFalse("no move was played", button(activity, "Undo")!!.isEnabled)

            penGestureAt(board, MotionEvent.TOOL_TYPE_STYLUS, 0, x0, y0, x1, y1)
            play(activity)
            assertEquals("the same stroke with a plain pen is a valid move in ${cls.simpleName}", 1, board.strokeCount)
            c.pause().stop()
        } finally {
            runCatching { c.destroy() }
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    private fun boardArea(board: InkBoardView, activity: Activity, ratio: Float, insetDp: Int): Area = Ui.boardArea(
        Area(0f, 0f, board.width.toFloat(), board.height.toFloat()),
        ratio,
        insetDp * activity.resources.displayMetrics.density,
    )

    private fun <T : Activity> open(cls: Class<T>): ActivityController<T> {
        val c = Robolectric.buildActivity(cls).setup()
        shadowOf(Looper.getMainLooper()).idle()
        settle(c.get())
        return c
    }

    /** A whole lift-to-play move for the duels: the resting wait and its redraw, then a frame. */
    private fun play(activity: Activity) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(450))
        settle(activity)
    }

    private fun penGestureAt(board: InkBoardView, tool: Int, buttons: Int, x0: Float, y0: Float, x1: Float, y1: Float) {
        val down = penEvent(MotionEvent.ACTION_DOWN, 1000L, x0, y0, tool, buttons)
        board.dispatchTouchEvent(down)
        down.recycle()
        val move = penEvent(MotionEvent.ACTION_MOVE, 1010L, (x0 + x1) / 2, (y0 + y1) / 2, tool, buttons)
        board.dispatchTouchEvent(move)
        move.recycle()
        val up = penEvent(MotionEvent.ACTION_UP, 1020L, x1, y1, tool, buttons)
        board.dispatchTouchEvent(up)
        up.recycle()
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun penEvent(action: Int, time: Long, x: Float, y: Float, tool: Int, buttons: Int): MotionEvent {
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

    private fun settle(activity: Activity) {
        val decor = activity.window.decorView
        repeat(3) {
            decor.requestLayout()
            decor.measure(
                View.MeasureSpec.makeMeasureSpec(pageWidth, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(pageHeight, View.MeasureSpec.EXACTLY),
            )
            decor.layout(0, 0, pageWidth, pageHeight)
            shadowOf(Looper.getMainLooper()).idle()
        }
        decor.draw(Canvas(Bitmap.createBitmap(pageWidth, pageHeight, Bitmap.Config.ARGB_8888)))
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun frame(activity: Activity) = settle(activity)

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
            if (v.visibility != View.VISIBLE) return null
            if (v is Button && (v.text.toString() == text || v.contentDescription?.toString() == text)) return v
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))?.let { return it }
            return null
        }
        return walk(activity.window.decorView)
    }
}
