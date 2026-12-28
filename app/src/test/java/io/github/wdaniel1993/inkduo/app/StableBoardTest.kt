package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import io.github.wdaniel1993.inkduo.core.data.Session
import io.github.wdaniel1993.inkduo.core.data.Store
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.games.papersoccer.PaperSoccer
import io.github.wdaniel1993.inkduo.games.papersoccer.PaperSoccerCodec
import io.github.wdaniel1993.inkduo.games.papersoccer.PaperSoccerState
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import java.time.Duration

/**
 * The status line keeps its height, so showing a reason, an effect callout or the result never
 * resizes the board — which would move the ink and reopen the pen mid-game.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w1080dp-h1440dp-mdpi")
class StableBoardTest {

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
    fun theBoardKeepsItsSizeThroughARefusalAnEffectAndAResultInTicTacToe() {
        val controller = open(TicTacToeActivity::class.java)
        try {
            val activity = controller.get()
            val board = findBoard(activity.window.decorView)!!
            val w = board.width.toFloat()
            val h = board.height.toFloat()
            val start = Pair(board.width, board.height)
            // Fox claims (0,0), Owl (0,1).
            stroke(board, w * 0.05f, h * 0.05f, w * 0.25f, h * 0.25f)
            advance(450)
            frame(activity)
            assertEquals("after a move", start, Pair(board.width, board.height))
            stroke(board, w * 0.40f, h * 0.05f, w * 0.58f, h * 0.25f)
            advance(450)
            frame(activity)
            assertEquals("after the second move", start, Pair(board.width, board.height))
            // Fox again in (0,0): refused, the reason shows.
            stroke(board, w * 0.05f, h * 0.05f, w * 0.25f, h * 0.25f)
            assertEquals("That cell is taken", statusText(activity))
            advance(450)
            frame(activity)
            assertEquals("through a refusal", start, Pair(board.width, board.height))
            // Fox fills the left column: (1,0), Owl (1,1), then (2,0) wins.
            stroke(board, w * 0.05f, h * 0.40f, w * 0.25f, h * 0.58f)
            advance(450)
            frame(activity)
            stroke(board, w * 0.40f, h * 0.40f, w * 0.58f, h * 0.58f)
            advance(450)
            frame(activity)
            stroke(board, w * 0.05f, h * 0.70f, w * 0.25f, h * 0.92f)
            advance(450)
            frame(activity)
            assertEquals("through a win callout", start, Pair(board.width, board.height))
            advance(700)
            frame(activity)
            assertEquals("Fox wins", statusText(activity))
            assertEquals("through the result", start, Pair(board.width, board.height))
        } finally {
            controller.pause().stop().destroy()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test
    fun theBoardKeepsItsSizeThroughABoxCalloutInDotsAndBoxes() {
        val controller = open(DotsAndBoxesActivity::class.java)
        try {
            val activity = controller.get()
            val board = findBoard(activity.window.decorView)!!
            val start = Pair(board.width, board.height)
            val pitch = Ui.boardArea(Area(0f, 0f, board.width.toFloat(), board.height.toFloat()), 1f, 48f * activity.resources.displayMetrics.density)
            val step = pitch.width / 5f
            fun dot(row: Int, col: Int): Pair<Float, Float> = Pair(pitch.left + col * step, pitch.top + row * step)
            line(board, dot(0, 0), dot(0, 1))
            frame(activity)
            line(board, dot(0, 0), dot(1, 0))
            frame(activity)
            line(board, dot(0, 1), dot(1, 1))
            frame(activity)
            assertEquals("before the box", start, Pair(board.width, board.height))
            line(board, dot(1, 0), dot(1, 1))
            frame(activity)
            assertEquals("Box! Go again", statusText(activity))
            assertEquals("through the box callout", start, Pair(board.width, board.height))
        } finally {
            controller.pause().stop().destroy()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test
    fun theBoardKeepsItsSizeThroughABounceCalloutInPaperSoccer() {
        val board0 = paperSoccerArea()
        val state = PaperSoccerState(board0, PaperSoccer.COLS, PaperSoccer.ROWS, ball = 1 * 9 + 1, used = emptyList(), turn = 0, starter = 0)
        Store(app).saveSession(Session(PaperSoccerCodec.gameId, PaperSoccerCodec.encode(state)))
        val controller = open(PaperSoccerActivity::class.java)
        try {
            val activity = controller.get()
            val board = findBoard(activity.window.decorView)!!
            val start = Pair(board.width, board.height)
            val pitch = PaperSoccerActivity.pitchArea(Area(0f, 0f, board.width.toFloat(), board.height.toFloat()), activity.resources.displayMetrics.density)
            val sx = pitch.width / 8f
            val sy = pitch.height / 10f
            line(board, Pair(pitch.left + sx, pitch.top + sy), Pair(pitch.left, pitch.top + sy))
            frame(activity)
            assertEquals("Bounce! Go again", statusText(activity))
            assertEquals("through the bounce callout", start, Pair(board.width, board.height))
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
        frame(controller.get())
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
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))
    }

    private fun frame(activity: Activity) {
        val decor = activity.window.decorView
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(pageWidth, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(pageHeight, View.MeasureSpec.EXACTLY),
        )
        decor.layout(0, 0, pageWidth, pageHeight)
        decor.draw(Canvas(Bitmap.createBitmap(pageWidth, pageHeight, Bitmap.Config.ARGB_8888)))
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun findBoard(view: View): InkBoardView? {
        if (view is InkBoardView) return view
        if (view is ViewGroup) for (i in 0 until view.childCount) findBoard(view.getChildAt(i))?.let { return it }
        return null
    }

    private fun statusText(activity: Activity): String {
        fun walk(v: View): View? {
            if (v.tag == BoardGameActivity.STATUS_TAG) return v
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))?.let { return it }
            return null
        }
        return (walk(activity.window.decorView) as? TextView)?.text?.toString() ?: ""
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
        line(board, Pair(x0, y0), Pair(x1, y1))
    }
}
