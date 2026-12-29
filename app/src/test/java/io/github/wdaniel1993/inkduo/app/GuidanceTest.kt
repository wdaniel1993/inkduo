package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.graphics.Canvas
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import io.github.wdaniel1993.inkduo.core.data.Session
import io.github.wdaniel1993.inkduo.core.data.Store
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.GameOptions
import io.github.wdaniel1993.inkduo.games.dotsandboxes.DotsAndBoxes
import io.github.wdaniel1993.inkduo.games.dotsandboxes.DotsAndBoxesCodec
import io.github.wdaniel1993.inkduo.games.dotsandboxes.Edge
import io.github.wdaniel1993.inkduo.games.papersoccer.PaperSoccer
import io.github.wdaniel1993.inkduo.games.papersoccer.PaperSoccerCodec
import io.github.wdaniel1993.inkduo.games.papersoccer.PaperSoccerState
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

/**
 * The guidance layer at the screen (guidance rules 4–8): whose turn it is on the black card with
 * the instruction of the turn, Tic Tac Toe's X / O badges, the dotted example move until the
 * first valid move, and the callouts for a closed box and a bounce.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w1080dp-h1440dp-mdpi")
class GuidanceTest {

    private val pageWidth = 1080
    private val pageHeight = 1440
    private val app get() = RuntimeEnvironment.getApplication()

    @Before
    fun setUp() {
        val store = Store(app)
        store.clearSession("ticTacToe")
        store.clearSession("dotsAndBoxes-6")
        store.clearSession("paperSoccer")
    }

    @Test
    fun ticTacToeShowsTheMarkOnTheCardsAndTheInstructionOfTheTurn() {
        val controller = open(TicTacToeActivity::class.java)
        try {
            val activity = controller.get()
            val board = findBoard(activity.window.decorView)!!
            val cards = cardViews(activity)
            assertEquals("Fox is X on his card", "X", cards.first { it.player == 0 }.badgeText)
            assertEquals("Owl is O on her card", "O", cards.first { it.player == 1 }.badgeText)
            assertEquals("Your turn:\ndraw an X", cards.first { it.active }.lineText)
            assertTrue("the dotted example shows before the first move", (activity as BoardGameActivity<*, *>).showingExample)
            val top = board.height * 0.1f
            val left = board.width * 0.1f
            stroke(board, left, top, left + board.width * 0.12f, top + board.height * 0.12f)
            assertFalse("the example is gone after the first valid move", (activity as BoardGameActivity<*, *>).showingExample)
            advance(450)
            val after = cardViews(activity)
            assertEquals("Owl's turn now", 1, after.first { it.active }.player)
            assertEquals("Your turn:\ndraw an O", after.first { it.active }.lineText)
        } finally {
            controller.pause().stop().destroy()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test
    fun closingABoxSaysBoxGoAgainAndKeepsTheTurn() {
        val controller = open(DotsAndBoxesActivity::class.java)
        try {
            val activity = controller.get()
            val board = findBoard(activity.window.decorView)!!
            val pitch = Ui.boardArea(Area(0f, 0f, board.width.toFloat(), board.height.toFloat()), 1f, 48f * activity.resources.displayMetrics.density)
            val step = pitch.width / 5f
            fun dot(row: Int, col: Int): Pair<Float, Float> = Pair(pitch.left + col * step, pitch.top + row * step)
            // Three sides of the top-left box, then the fourth; each redraw switches the pen back on.
            line(board, dot(0, 0), dot(0, 1))
            frame(activity)
            line(board, dot(0, 0), dot(1, 0))
            frame(activity)
            line(board, dot(0, 1), dot(1, 1))
            frame(activity)
            assertFalse("the example is gone after the first move", (activity as BoardGameActivity<*, *>).showingExample)
            assertEquals("no callout yet", "", statusText(activity))
            line(board, dot(1, 0), dot(1, 1))
            frame(activity)
            assertEquals("Box! Go again", statusText(activity))
            val cards = cardViews(activity)
            assertEquals("the box counts on Owl's card (she drew the closing line)", "1", cards.first { it.player == 1 }.badgeText)
            assertEquals("the boxer keeps the turn: Owl", 1, cards.first { it.active }.player)
            assertEquals("Your turn: Join two neighbouring dots", cards.first { it.active }.lineText)
        } finally {
            controller.pause().stop().destroy()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test
    fun aBounceSaysBounceGoAgainAndKeepsTheTurn() {
        // Seed a pitch with the ball at (1, 1); a line to the border point (0, 1) bounces.
        val pitch = paperSoccerArea()
        val state = PaperSoccerState(pitch, PaperSoccer.COLS, PaperSoccer.ROWS, ball = 1 * 9 + 1, used = emptyList(), turn = 0, starter = 0)
        Store(app).saveSession(Session(PaperSoccerCodec.gameId, PaperSoccerCodec.encode(state)))
        val controller = open(PaperSoccerActivity::class.java)
        try {
            val activity = controller.get()
            val board = findBoard(activity.window.decorView)!!
            val real = PaperSoccerActivity.pitchArea(Area(0f, 0f, board.width.toFloat(), board.height.toFloat()), activity.resources.displayMetrics.density)
            val sx = real.width / 8f
            val sy = real.height / 10f
            val from = Pair(real.left + 1 * sx, real.top + 1 * sy)
            val to = Pair(real.left + 0 * sx, real.top + 1 * sy)
            line(board, from, to)
            frame(activity)
            assertEquals("Bounce! Go again", statusText(activity))
            assertEquals("Fox keeps the turn after the bounce", 0, cardViews(activity).first { it.active }.player)
        } finally {
            controller.pause().stop().destroy()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    // ---------- helpers ----------

    private fun <T : Activity> open(cls: Class<T>): ActivityController<T> {
        val controller = Robolectric.buildActivity(cls).setup()
        shadowOf(Looper.getMainLooper()).idle()
        val decor = controller.get().window.decorView
        repeat(3) {
            decor.measure(
                View.MeasureSpec.makeMeasureSpec(pageWidth, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(pageHeight, View.MeasureSpec.EXACTLY),
            )
            decor.layout(0, 0, pageWidth, pageHeight)
            shadowOf(Looper.getMainLooper()).idle()
        }
        // A frame is drawn and delivered: the pen fallback is only switched on after the first frame.
        decor.draw(Canvas(android.graphics.Bitmap.createBitmap(pageWidth, pageHeight, android.graphics.Bitmap.Config.ARGB_8888)))
        shadowOf(Looper.getMainLooper()).idle()
        return controller
    }

    private fun paperSoccerArea(): Area {
        val controller = open(PaperSoccerActivity::class.java)
        val board = findBoard(controller.get().window.decorView)!!
        val area = PaperSoccerActivity.pitchArea(Area(0f, 0f, board.width.toFloat(), board.height.toFloat()), controller.get().resources.displayMetrics.density)
        controller.pause().stop().destroy()
        shadowOf(Looper.getMainLooper()).idle()
        return area
    }

    private fun advance(ms: Long) {
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(ms))
    }

    /** Draw a frame and let any pending delivery run: a redraw switches the pen back on. */
    private fun frame(activity: Activity) {
        val decor = activity.window.decorView
        decor.draw(Canvas(android.graphics.Bitmap.createBitmap(pageWidth, pageHeight, android.graphics.Bitmap.Config.ARGB_8888)))
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun findBoard(view: View): InkBoardView? {
        if (view is InkBoardView) return view
        if (view is ViewGroup) for (i in 0 until view.childCount) findBoard(view.getChildAt(i))?.let { return it }
        return null
    }

    private fun cardViews(activity: Activity): List<PlayerCardView> {
        val out = ArrayList<PlayerCardView>()
        fun walk(v: View) {
            if (v is PlayerCardView) out.add(v)
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(activity.window.decorView)
        return out
    }

    private fun statusText(activity: Activity): String {
        fun walk(v: View): View? {
            if (v.tag == BoardGameActivity.STATUS_TAG) return v
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))?.let { return it }
            return null
        }
        val view = walk(activity.window.decorView) as? android.widget.TextView ?: return ""
        return view.text?.toString() ?: ""
    }

    private fun line(board: InkBoardView, from: Pair<Float, Float>, to: Pair<Float, Float>) {
        val down = MotionEvent.obtain(1000L, 1000L, MotionEvent.ACTION_DOWN, from.first, from.second, 0)
        board.dispatchTouchEvent(down)
        down.recycle()
        val up = MotionEvent.obtain(1000L, 1020L, MotionEvent.ACTION_UP, to.first, to.second, 0)
        board.dispatchTouchEvent(up)
        up.recycle()
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun stroke(board: InkBoardView, x0: Float, y0: Float, x1: Float, y1: Float) {
        val down = MotionEvent.obtain(1000L, 1000L, MotionEvent.ACTION_DOWN, x0, y0, 0)
        board.dispatchTouchEvent(down)
        down.recycle()
        val up = MotionEvent.obtain(1000L, 1020L, MotionEvent.ACTION_UP, x1, y1, 0)
        board.dispatchTouchEvent(up)
        up.recycle()
        shadowOf(Looper.getMainLooper()).idle()
    }
}
