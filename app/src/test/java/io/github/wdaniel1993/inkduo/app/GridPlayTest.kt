package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.app.AlertDialog
import android.content.DialogInterface
import android.content.Intent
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
import io.github.wdaniel1993.inkduo.core.data.UndoSnapshot
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.DrawnStroke
import io.github.wdaniel1993.inkduo.core.game.InkStyle
import io.github.wdaniel1993.inkduo.games.tictactoe.Cell
import io.github.wdaniel1993.inkduo.games.tictactoe.TicTacToe
import io.github.wdaniel1993.inkduo.games.tictactoe.TicTacToeCodec
import io.github.wdaniel1993.inkduo.games.tictactoe.TicTacToeState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
import org.robolectric.shadows.ShadowAlertDialog
import java.time.Duration

/**
 * Drives the real Tic Tac Toe screen on the JVM: strokes come in through the board view's touch
 * fallback, so the lift-to-play path, undo, the New game dialog and the save on stop are exercised
 * end to end (no Onyx panel on the JVM).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w1080dp-h1440dp-mdpi")
class GridPlayTest {

    private val pageWidth = 1080
    private val pageHeight = 1440
    private val app get() = RuntimeEnvironment.getApplication()

    @Before
    fun setUp() {
        Store(app).clearSession("ticTacToe")
    }

    @Test
    fun aStrokeInAFreeCellPlaysAtOnceAndUndoTakesItBack() {
        val controller = open(TicTacToeActivity::class.java)
        try {
            val activity = controller.get()
            val board = findBoard(activity.window.decorView)!!
            val w = board.width.toFloat()
            val h = board.height.toFloat()
            // One leg of an X in cell (0, 0): well over 60% of the stroke is inside that cell.
            playStroke(activity, board, w * 0.05f, h * 0.05f, w * 0.25f, h * 0.25f)
            assertEquals("the active card is Owl with her instruction", "Your turn:\ndraw an O", activeLine(activity))
            assertTrue("Undo is offered after a move", button(activity, "Undo")!!.isEnabled)

            button(activity, "Undo")!!.performClick()
            assertEquals("Undo gives the turn back to Fox", "Your turn:\ndraw an X", activeLine(activity))
            assertFalse("nothing left to undo", button(activity, "Undo")!!.isEnabled)
        } finally {
            controller.pause().stop().destroy()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test
    fun aRefusedStrokeIsRemovedAndItsReasonShown() {
        val controller = open(TicTacToeActivity::class.java)
        try {
            val activity = controller.get()
            val board = findBoard(activity.window.decorView)!!
            val w = board.width.toFloat()
            val h = board.height.toFloat()
            // A stroke lying across the line between cell 0 and cell 1: split evenly, below 60%.
            stroke(board, w * 0.2f, h * 0.1f, w * 0.46f, h * 0.1f)
            assertEquals("Draw your mark inside one cell", statusText(activity))
            assertFalse("a refused stroke is not a move", button(activity, "Undo")!!.isEnabled)
        } finally {
            controller.pause().stop().destroy()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test
    fun cancelInTheNewGameDialogKeepsThePenOff() {
        seedWonGame()
        val controller = open(TicTacToeActivity::class.java)
        try {
            val activity = controller.get()
            val board = findBoard(activity.window.decorView)!!
            val newGame = button(activity, "New game")
            assertNotNull("a finished game offers New game", newGame)
            newGame!!.performClick()
            shadowOf(Looper.getMainLooper()).idle()
            val dialog = ShadowAlertDialog.getLatestAlertDialog()
            assertNotNull("the confirmation dialog is shown", dialog)
            dialog!!.getButton(DialogInterface.BUTTON_NEGATIVE).performClick()
            shadowOf(Looper.getMainLooper()).idle()
            settle(activity)

            // The pen must stay off: the board does not take a stroke after Cancel.
            val down = MotionEvent.obtain(1000L, 1000L, MotionEvent.ACTION_DOWN, board.width * 0.1f, board.height * 0.1f, 0)
            assertFalse("the finished board does not take pen input after Cancel", board.dispatchTouchEvent(down))
            down.recycle()
            assertNotNull("the result is still shown", button(activity, "New game"))
        } finally {
            controller.pause().stop().destroy()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test
    fun aMoveIsSavedOnStopEvenBeforeItsFrameIsDrawn() {
        val controller = open(TicTacToeActivity::class.java)
        try {
            val activity = controller.get()
            val board = findBoard(activity.window.decorView)!!
            val w = board.width.toFloat()
            val h = board.height.toFloat()
            stroke(board, w * 0.05f, h * 0.05f, w * 0.25f, h * 0.25f)
            // No frame is drawn after the stroke: the screen goes away first.
            controller.pause().stop()
        } finally {
            runCatching { controller.destroy() }
            shadowOf(Looper.getMainLooper()).idle()
        }
        val session = Store(app).loadSession("ticTacToe")
        assertNotNull("the move accepted before the frame was drawn is on disk", session)
        val state = TicTacToeCodec.decode(session!!.state)
        assertEquals("cell (0, 0) belongs to A", 0, state.cells[0])
    }

    @Test
    fun aRestoredWinCanBeUndone() {
        val area = boardArea()
        var s = TicTacToe.start(io.github.wdaniel1993.inkduo.core.game.GameOptions(area))
        for ((row, col) in listOf(0 to 0, 1 to 0, 0 to 1, 1 to 1)) s = TicTacToe.play(s, Cell(row, col))
        val beforeWin = s
        val won = TicTacToe.play(beforeWin, Cell(0, 2))
        val strokes = List(5) { i ->
            DrawnStroke(InkStyle.SOLID, io.github.wdaniel1993.inkduo.core.ink.Stroke(listOf(
                io.github.wdaniel1993.inkduo.core.ink.InkPoint(area.width * 0.1f * (i + 1), 50f, 1f),
                io.github.wdaniel1993.inkduo.core.ink.InkPoint(area.width * 0.1f * (i + 1) + 40f, 90f, 1f),
            )))
        }
        Store(app).saveSession(
            Session("ticTacToe", TicTacToeCodec.encode(won), strokes, listOf(UndoSnapshot(TicTacToeCodec.encode(beforeWin), 4))),
        )
        val controller = open(TicTacToeActivity::class.java)
        try {
            val activity = controller.get()
            assertNotNull("restored game shows its result", button(activity, "New game"))
            val undo = button(activity, "Undo")!!
            assertTrue("the restored session brings its undo step", undo.isEnabled)
            undo.performClick()
            assertNull("the win is undone", button(activity, "New game"))
            assertEquals("Undo gives the turn back to Fox", "Your turn:\ndraw an X", activeLine(activity))
        } finally {
            controller.pause().stop().destroy()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test
    fun aSecondStrokeAt300MsAnd700MsIsKeptForANormalMark() {
        val controller = open(TicTacToeActivity::class.java)
        try {
            val activity = controller.get()
            val board = findBoard(activity.window.decorView)!!
            val w = board.width.toFloat()
            val h = board.height.toFloat()
            // Stroke 1 at t = 0: A claims cell (0, 0).
            stroke(board, w * 0.05f, h * 0.05f, w * 0.25f, h * 0.25f)
            // B's stroke begins 300 ms later and is still down at 700 ms; the 400 ms redraw falls inside it.
            advance(300)
            down(board, w * 0.40f, h * 0.05f)
            advance(400)
            move(board, w * 0.45f, h * 0.10f)
            up(board, w * 0.58f, h * 0.25f)
            advance(450)
            settle(activity)
            assertEquals("the active card is Fox with his instruction", "Your turn:\ndraw an X", activeLine(activity))
            controller.pause().stop()
        } finally {
            runCatching { controller.destroy() }
            shadowOf(Looper.getMainLooper()).idle()
        }
        val state = TicTacToeCodec.decode(Store(app).loadSession("ticTacToe")!!.state)
        assertEquals("A's mark is kept", 0, state.cells[0])
        assertEquals("B's mark is kept", 1, state.cells[1])
    }

    @Test
    fun theWinningMarkCanStillBeExtendedAfterThe400MsRedraw() {
        seedPreWinGame()
        val controller = open(TicTacToeActivity::class.java)
        try {
            val activity = controller.get()
            val board = findBoard(activity.window.decorView)!!
            val w = board.width.toFloat()
            val h = board.height.toFloat()
            // First leg of the winning X in cell (0, 2); the result waits 1 s.
            stroke(board, w * 0.70f, h * 0.05f, w * 0.92f, h * 0.25f)
            // Past the 400 ms debounce: that frame is on the panel and the pen is still on.
            advance(450)
            settle(activity)
            assertNull("the result still waits", button(activity, "New game"))
            stroke(board, w * 0.72f, h * 0.24f, w * 0.90f, h * 0.06f)
            advance(450)
            settle(activity)
            assertNull("the second leg restarts the 1 s wait", button(activity, "New game"))
            advance(700)
            assertEquals("Fox wins", statusText(activity))
            assertNotNull("the result offers New game", button(activity, "New game"))
        } finally {
            controller.pause().stop().destroy()
            shadowOf(Looper.getMainLooper()).idle()
        }
        val session = Store(app).loadSession("ticTacToe")!!
        assertEquals("both legs of the winning mark are kept", 2, session.ink.size)
        assertEquals("the win stands", 0, TicTacToeCodec.decode(session.state).cells[2])
    }

    @Test
    fun aSecondStrokeAt300MsAnd700MsIsKeptForAWinningMark() {
        seedPreWinGame()
        val controller = open(TicTacToeActivity::class.java)
        try {
            val activity = controller.get()
            val board = findBoard(activity.window.decorView)!!
            val w = board.width.toFloat()
            val h = board.height.toFloat()
            // Stroke 1 at t = 0: A's first leg in cell (0, 2) wins the top row; the result waits 1 s.
            stroke(board, w * 0.70f, h * 0.05f, w * 0.92f, h * 0.25f)
            // Stroke 2 (the second leg of the same X) begins 300 ms later, still down at 700 ms.
            advance(300)
            down(board, w * 0.72f, h * 0.24f)
            advance(400)
            move(board, w * 0.80f, h * 0.16f)
            up(board, w * 0.90f, h * 0.06f)
            assertEquals("nothing new in the status line while the result waits", "", statusText(activity))
            assertNull("the result is not shown yet", button(activity, "New game"))
            // 720 + 400: the partial redraw of both legs.
            advance(400)
            settle(activity)
            // 1120 -> 1720: the result timer restarted with the second leg.
            assertNull("still waiting for the restarted result", button(activity, "New game"))
            advance(650)
            assertEquals("Fox wins", statusText(activity))
            assertNotNull("the result offers New game", button(activity, "New game"))
            controller.pause().stop()
        } finally {
            runCatching { controller.destroy() }
            shadowOf(Looper.getMainLooper()).idle()
        }
        val session = Store(app).loadSession("ticTacToe")!!
        assertEquals("both legs of the winning mark are kept", 2, session.ink.size)
        val state = TicTacToeCodec.decode(session.state)
        assertEquals("the win stands", 0, state.cells[2])
    }

    // ---------- helpers ----------

    @Test
    fun aRefusedReasonStaysInTheTicTacToeStatusLineAfterTheRedraw() {
        val controller = open(TicTacToeActivity::class.java)
        try {
            val activity = controller.get()
            val board = findBoard(activity.window.decorView)!!
            val w = board.width.toFloat()
            val h = board.height.toFloat()
            playStroke(activity, board, w * 0.05f, h * 0.05f, w * 0.25f, h * 0.25f) // A claims (0, 0)
            playStroke(activity, board, w * 0.40f, h * 0.05f, w * 0.58f, h * 0.25f) // B claims (0, 1)
            assertEquals("Your turn:\ndraw an X", activeLine(activity))
            stroke(board, w * 0.05f, h * 0.05f, w * 0.25f, h * 0.25f) // Fox again in (0, 0): taken
            assertEquals("That cell is taken", statusText(activity))
            advance(450)
            settle(activity)
            assertEquals("the reason survives the redraw", "That cell is taken", statusText(activity))
        } finally {
            controller.pause().stop().destroy()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test
    fun aRefusedReasonStaysInTheDotsAndBoxesStatusLineAfterTheRedraw() {
        Store(app).clearSession("dotsAndBoxes-6")
        val controller = open(DotsAndBoxesActivity::class.java)
        try {
            val activity = controller.get()
            val board = findBoard(activity.window.decorView)!!
            val pitch = Ui.boardArea(Area(0f, 0f, board.width.toFloat(), board.height.toFloat()), 1f, 48f * activity.resources.displayMetrics.density)
            val step = pitch.width / 5f // 6 x 6 dots: 5 boxes per side
            val cx = pitch.left + step * 0.5f
            val cy = pitch.top + step * 0.5f
            stroke(board, cx - step * 0.1f, cy, cx + step * 0.1f, cy) // between four dots, on none
            assertEquals("Start the line on a dot", statusText(activity))
            advance(50)
            settle(activity)
            assertEquals("the reason survives the redraw", "Start the line on a dot", statusText(activity))
        } finally {
            controller.pause().stop().destroy()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test
    fun aRefusedReasonStaysInThePaperSoccerStatusLineAfterTheRedraw() {
        Store(app).clearSession("paperSoccer")
        val controller = open(PaperSoccerActivity::class.java)
        try {
            val activity = controller.get()
            val board = findBoard(activity.window.decorView)!!
            val pitch = Ui.boardArea(
                Area(0f, 0f, board.width.toFloat(), board.height.toFloat()),
                8f / 10f,
                48f * activity.resources.displayMetrics.density,
            )
            val x = pitch.left + pitch.width * 0.1f
            val y = pitch.top + pitch.height * 0.15f
            stroke(board, x, y, x + pitch.width * 0.08f, y + pitch.height * 0.05f) // far from the ball
            assertEquals("Start the line at the ball", statusText(activity))
            advance(50)
            settle(activity)
            assertEquals("the reason survives the redraw", "Start the line at the ball", statusText(activity))
        } finally {
            controller.pause().stop().destroy()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    private fun seedPreWinGame() {
        val area = boardArea()
        var s = TicTacToe.start(io.github.wdaniel1993.inkduo.core.game.GameOptions(area))
        for ((row, col) in listOf(0 to 0, 1 to 0, 0 to 1, 1 to 1)) s = TicTacToe.play(s, Cell(row, col))
        Store(app).saveSession(Session("ticTacToe", TicTacToeCodec.encode(s)))
    }

    private fun down(board: InkBoardView, x: Float, y: Float) {
        val e = MotionEvent.obtain(1000L, 1000L, MotionEvent.ACTION_DOWN, x, y, 0)
        board.dispatchTouchEvent(e)
        e.recycle()
    }

    private fun move(board: InkBoardView, x: Float, y: Float) {
        val e = MotionEvent.obtain(1000L, 1010L, MotionEvent.ACTION_MOVE, x, y, 0)
        board.dispatchTouchEvent(e)
        e.recycle()
    }

    private fun up(board: InkBoardView, x: Float, y: Float) {
        val e = MotionEvent.obtain(1000L, 1020L, MotionEvent.ACTION_UP, x, y, 0)
        board.dispatchTouchEvent(e)
        e.recycle()
    }

    private fun seedWonGame() {
        val area = boardArea()
        var s = TicTacToe.start(io.github.wdaniel1993.inkduo.core.game.GameOptions(area))
        for ((row, col) in listOf(0 to 0, 1 to 0, 0 to 1, 1 to 1, 0 to 2)) s = TicTacToe.play(s, Cell(row, col))
        Store(app).saveSession(Session("ticTacToe", TicTacToeCodec.encode(s)))
    }

    private fun boardArea(): Area {
        val controller = open(TicTacToeActivity::class.java)
        val board = findBoard(controller.get().window.decorView)!!
        val area = Area(0f, 0f, board.width.toFloat(), board.height.toFloat())
        controller.pause().stop().destroy()
        shadowOf(Looper.getMainLooper()).idle()
        return area
    }

    private fun <T : Activity> open(cls: Class<T>, intent: Intent = Intent()): ActivityController<T> {
        intent.setClass(app, cls)
        val controller = Robolectric.buildActivity(cls, intent).setup()
        shadowOf(Looper.getMainLooper()).idle()
        settle(controller.get())
        return controller
    }

    /** Let the fake clock run: timers that fall due fire and their effects happen. */
    private fun advance(ms: Long) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))
    }

    /** A whole lift-to-play move: pen down, move, up, then the resting wait and its redraw. */
    private fun playStroke(activity: Activity, board: InkBoardView, x0: Float, y0: Float, x1: Float, y1: Float) {
        stroke(board, x0, y0, x1, y1)
        advance(450)
        settle(activity)
    }

    /** Lay the page out, draw a frame and let any pending delivery run. */
    private fun settle(activity: Activity) {
        val decor = activity.window.decorView
        repeat(4) {
            decor.requestLayout()
            decor.measure(
                View.MeasureSpec.makeMeasureSpec(pageWidth, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(pageHeight, View.MeasureSpec.EXACTLY),
            )
            decor.layout(0, 0, pageWidth, pageHeight)
            shadowOf(Looper.getMainLooper()).idle()
        }
        val bitmap = Bitmap.createBitmap(pageWidth, pageHeight, Bitmap.Config.ARGB_8888)
        decor.draw(Canvas(bitmap))
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun stroke(board: InkBoardView, x0: Float, y0: Float, x1: Float, y1: Float) {
        val down = MotionEvent.obtain(1000L, 1000L, MotionEvent.ACTION_DOWN, x0, y0, 0)
        board.dispatchTouchEvent(down)
        down.recycle()
        val move = MotionEvent.obtain(1000L, 1010L, MotionEvent.ACTION_MOVE, (x0 + x1) / 2, (y0 + y1) / 2, 0)
        board.dispatchTouchEvent(move)
        move.recycle()
        val up = MotionEvent.obtain(1000L, 1020L, MotionEvent.ACTION_UP, x1, y1, 0)
        board.dispatchTouchEvent(up)
        up.recycle()
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun findBoard(view: View): InkBoardView? {
        if (view is InkBoardView) return view
        if (view is ViewGroup) for (i in 0 until view.childCount) findBoard(view.getChildAt(i))?.let { return it }
        return null
    }

    private fun button(activity: Activity, label: String): Button? {
        fun walk(v: View): Button? {
            if (v.visibility != View.VISIBLE) return null
            if (v is Button && (v.text.toString() == label || v.contentDescription?.toString() == label)) return v
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))?.let { return it }
            return null
        }
        return walk(activity.window.decorView)
    }

    private fun statusText(activity: Activity): String {
        val view = findByTag(activity.window.decorView, BoardGameActivity.STATUS_TAG) as? TextView
        return view?.text?.toString() ?: ""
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

    /** The active player's turn line ("Your turn:\ndraw an O"). */
    private fun activeLine(activity: Activity): String = cardViews(activity).first { it.active }.lineText

    private fun findByTag(view: View, tag: String): View? {
        if (view.tag == tag) return view
        if (view is ViewGroup) for (i in 0 until view.childCount) findByTag(view.getChildAt(i), tag)?.let { return it }
        return null
    }
}
