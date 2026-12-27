package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import io.github.wdaniel1993.inkduo.core.data.Session
import io.github.wdaniel1993.inkduo.core.data.Store
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.games.ultimate.UltimateCodec
import io.github.wdaniel1993.inkduo.games.ultimate.UltimateState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
 * Ultimate Tic Tac Toe with real pen strokes: an X takes two strokes (the second is kept), a
 * board and the game can be won with an X, and the result waits its second (restarted by the
 * second stroke).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w1080dp-h1440dp-mdpi")
class UltimatePlayTest {

    private val pageWidth = 1080
    private val pageHeight = 1440
    private val app get() = RuntimeEnvironment.getApplication()

    @Before
    fun setUp() {
        Store(app).clearSession("ultimate")
    }

    @Test
    fun aRealTwoStrokeXIsKeptAndTheTurnGoesToOwl() {
        val controller = open()
        try {
            val activity = controller.get()
            val board = findBoard(activity.window.decorView)!!
            val w = board.width.toFloat()
            val h = board.height.toFloat()
            // Centre cell of the centre board.
            val left = w * 4f / 9f
            val top = h * 4f / 9f
            val cw = w / 9f
            val ch = h / 9f
            stroke(board, left + cw * 0.15f, top + ch * 0.15f, left + cw * 0.85f, top + ch * 0.85f)
            frame(activity)
            assertEquals("the first stroke claims the cell", 1, board.strokeCount)
            // The second stroke of the X is accepted at once; the pen did not even go off.
            stroke(board, left + cw * 0.85f, top + ch * 0.15f, left + cw * 0.15f, top + ch * 0.85f)
            frame(activity)
            assertEquals("the second stroke of the X is kept", 2, board.strokeCount)
            advance(450)
            frame(activity)
            val cards = cardViews(activity)
            assertEquals("Owl's turn after the X", 1, cards.first { it.active }.player)
            assertEquals("Your turn: Play in the framed board", cards.first { it.active }.lineText)
        } finally {
            controller.pause().stop().destroy()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test
    fun aTwoStrokeXWinsABoardAndItsSecondStrokeIsKept() {
        val area = boardArea()
        val cells = MutableList<Int?>(81) { null }
        cells[0 * 9 + 0] = 0
        cells[0 * 9 + 1] = 0
        val state = UltimateState(area, cells, List(9) { null }, next = 0, turn = 0, starter = 0)
        Store(app).saveSession(Session(UltimateCodec.gameId, UltimateCodec.encode(state)))
        val controller = open()
        try {
            val activity = controller.get()
            val board = findBoard(activity.window.decorView)!!
            val cw = board.width / 9f
            val ch = board.height / 9f
            // Board 0, cell 2: the top-right cell of the top-left board.
            val left = cw * 2f
            val top = 0f
            stroke(board, left + cw * 0.15f, top + ch * 0.15f, left + cw * 0.85f, top + ch * 0.85f)
            frame(activity)
            stroke(board, left + cw * 0.85f, top + ch * 0.15f, left + cw * 0.15f, top + ch * 0.85f)
            frame(activity)
            assertEquals("both strokes of the winning X are kept", 2, board.strokeCount)
            advance(450)
            frame(activity)
            assertNull("winning one board is not the game", newGame(activity))
        } finally {
            controller.pause().stop().destroy()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test
    fun aTwoStrokeXWinsTheGameTheResultWaitsASecondAndTheSecondStrokeRestartsIt() {
        val area = boardArea()
        val cells = MutableList<Int?>(81) { null }
        cells[2 * 9 + 0] = 0
        cells[2 * 9 + 1] = 0
        val boards = List(9) { if (it == 0 || it == 1) 0 else null }
        val state = UltimateState(area, cells, boards, next = 2, turn = 0, starter = 0)
        Store(app).saveSession(Session(UltimateCodec.gameId, UltimateCodec.encode(state)))
        val controller = open()
        try {
            val activity = controller.get()
            val board = findBoard(activity.window.decorView)!!
            val cw = board.width / 9f
            val ch = board.height / 9f
            // Board 2 is the top-right board; its cell 2 is its top-right cell: the board's corner.
            val left = cw * 8f
            val top = 0f
            stroke(board, left + cw * 0.15f, top + ch * 0.15f, left + cw * 0.85f, top + ch * 0.85f)
            frame(activity)
            assertEquals("the game is won but not shown yet", "", statusText(activity))
            assertNull(newGame(activity))
            // The second stroke lands in the winning second: it is kept and the wait restarts.
            stroke(board, left + cw * 0.85f, top + ch * 0.15f, left + cw * 0.15f, top + ch * 0.85f)
            frame(activity)
            assertEquals("the second stroke of the winning X is kept", 2, board.strokeCount)
            advance(900)
            frame(activity)
            assertNull("still waiting for the restarted second", newGame(activity))
            advance(250)
            frame(activity)
            assertEquals("Fox wins", statusText(activity))
            assertNotNull("the result offers New game", newGame(activity))
        } finally {
            controller.pause().stop().destroy()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    // ---------- helpers ----------

    private fun open(): ActivityController<UltimateActivity> {
        val controller = Robolectric.buildActivity(UltimateActivity::class.java).setup()
        shadowOf(Looper.getMainLooper()).idle()
        frame(controller.get())
        return controller
    }

    private fun boardArea(): Area {
        val controller = open()
        val board = findBoard(controller.get().window.decorView)!!
        val area = Area(0f, 0f, board.width.toFloat(), board.height.toFloat())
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

    private fun cardViews(activity: Activity): List<PlayerCardView> {
        val out = ArrayList<PlayerCardView>()
        fun walk(v: View) {
            if (v is PlayerCardView) out.add(v)
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(activity.window.decorView)
        return out
    }

    private fun newGame(activity: Activity): Button? {
        fun walk(v: View): Button? {
            if (v.visibility != View.VISIBLE) return null
            if (v is Button && (v.text.toString() == "New game" || v.contentDescription?.toString() == "New game")) return v
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))?.let { return it }
            return null
        }
        return walk(activity.window.decorView)
    }

    private fun statusText(activity: Activity): String {
        fun walk(v: View): View? {
            if (v.tag == BoardGameActivity.STATUS_TAG) return v
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))?.let { return it }
            return null
        }
        return (walk(activity.window.decorView) as? TextView)?.text?.toString() ?: ""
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
