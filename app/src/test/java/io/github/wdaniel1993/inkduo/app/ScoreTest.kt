package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.content.Context
import android.content.DialogInterface
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import io.github.wdaniel1993.inkduo.core.data.Store
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
import org.robolectric.shadows.ShadowAlertDialog
import java.time.Duration

/**
 * The running score of the duels ("Fox 3 : 2 Owl"): a win adds a point, Undo after a win takes it
 * back, the score survives closing the app, and Reset score from the header menu asks first.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w992dp-h1323dp-300dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScoreTest {

    private val app get() = RuntimeEnvironment.getApplication()

    @Before
    fun clean() {
        val prefs = app.getSharedPreferences("inkduo", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        Store(app).clearSession("ticTacToe")
    }

    @Test
    fun aWinAddsAPointUndoTakesItBackAndReopeningDoesNotCountItTwice() {
        val store = Store(app)
        val c = Robolectric.buildActivity(TicTacToeActivity::class.java).setup()
        try {
            val activity = c.get()
            frame(activity)
            val board = board(activity)
            assertEquals("a fresh game starts at 0 : 0", "Fox 0 : 0 Owl", scoreText(activity))
            foxWins(activity, board)
            assertEquals("the win adds one point for Fox", 1 to 0, store.duelWins("ticTacToe"))
            assertEquals("the score line shows it", "Fox 1 : 0 Owl", scoreText(activity))

            // Undo takes the winning mark back: the point goes with it.
            clickButton(activity, "Undo")
            frame(activity)
            assertEquals("Undo after a win takes the point back", 0 to 0, store.duelWins("ticTacToe"))
            assertEquals("Fox 0 : 0 Owl", scoreText(activity))

            // Play the winning move again: the point is back, once.
            advance(450); frame(activity)
            xIn(board, 0, 2)
            advance(450); frame(activity)
            advance(700); frame(activity)
            assertEquals("the win counts again", 1 to 0, store.duelWins("ticTacToe"))

            c.pause().stop()
        } finally {
            runCatching { c.destroy() }
            idle()
        }

        // Reopen: the finished game is restored and must NOT add the point a second time.
        val c2 = Robolectric.buildActivity(TicTacToeActivity::class.java).setup()
        try {
            frame(c2.get())
            assertEquals("reopening keeps the score as it was", 1 to 0, store.duelWins("ticTacToe"))
            assertEquals("Fox 1 : 0 Owl", scoreText(c2.get()))
            c2.pause().stop()
        } finally {
            runCatching { c2.destroy() }
            idle()
        }
    }

    @Test
    fun resetScoreInTheHeaderMenuAsksFirstAndClearsOnlyThisGame() {
        val store = Store(app)
        store.addDuelWin("ticTacToe", 0)
        store.addDuelWin("ticTacToe", 0)
        store.addDuelWin("ticTacToe", 1)
        store.addDuelWin("sim", 1)
        val c = Robolectric.buildActivity(TicTacToeActivity::class.java).setup()
        try {
            val activity = c.get()
            frame(activity)
            assertEquals("Fox 2 : 1 Owl", scoreText(activity))

            // Header menu: Restart, Rules, Reset score, Back to games.
            clickButton(activity, "≡")
            idle()
            val menu = ShadowAlertDialog.getLatestAlertDialog()
            assertNotNull("the header menu opens", menu)
            assertEquals("the menu has four rows", 4, menu!!.listView.adapter.count)
            assertEquals("Reset score", menu.listView.adapter.getItem(2).toString())
            shadowOf(menu).clickOnItem(2)
            idle()
            val confirm = ShadowAlertDialog.getLatestAlertDialog()
            assertNotNull("Reset score asks first", confirm)
            confirm!!.getButton(DialogInterface.BUTTON_NEGATIVE).performClick()
            idle()
            frame(activity)
            assertEquals("Cancel keeps the score", 2 to 1, store.duelWins("ticTacToe"))

            clickButton(activity, "≡")
            idle()
            shadowOf(ShadowAlertDialog.getLatestAlertDialog()).clickOnItem(2)
            idle()
            ShadowAlertDialog.getLatestAlertDialog()!!.getButton(DialogInterface.BUTTON_POSITIVE).performClick()
            idle()
            frame(activity)
            assertEquals("Reset clears this game", 0 to 0, store.duelWins("ticTacToe"))
            assertEquals("Fox 0 : 0 Owl", scoreText(activity))
            assertEquals("another game keeps its score", 0 to 1, store.duelWins("sim"))

            // With a 0 : 0 score the menu has no Reset score row.
            clickButton(activity, "≡")
            idle()
            val menu2 = ShadowAlertDialog.getLatestAlertDialog()!!
            assertEquals("no Reset score while the score is zero", 3, menu2.listView.adapter.count)
            menu2.cancel()
            idle()
            frame(activity)
            c.pause().stop()
        } finally {
            runCatching { c.destroy() }
            idle()
        }
    }

    @Test
    fun resetScoreInTheMiddleOfAGameGivesThePenBackAfterTheRedraw() {
        val store = Store(app)
        store.addDuelWin("ticTacToe", 0)
        val pen = PenSession.last
        val c = Robolectric.buildActivity(TicTacToeActivity::class.java).setup()
        try {
            val activity = c.get()
            frame(activity)
            val board = board(activity)
            xIn(board, 0, 0)
            advance(450); frame(activity)
            assertTrue("a mark was drawn", board.strokeCount > 0)
            assertFalse("the pen is on mid-game", PenSession.last!!.paused)

            clickButton(activity, "≡")
            idle()
            shadowOf(ShadowAlertDialog.getLatestAlertDialog()).clickOnItem(2) // Reset score
            idle()
            ShadowAlertDialog.getLatestAlertDialog()!!.getButton(DialogInterface.BUTTON_POSITIVE).performClick()
            idle()
            assertTrue("after confirming, the pen stays off until the board has refreshed", PenSession.last!!.paused)
            frame(activity)
            assertFalse("after that frame the pen is on again mid-game", PenSession.last!!.paused)
            assertEquals("the score was reset", 0 to 0, store.duelWins("ticTacToe"))

            // The next mark is accepted, so the game really is still playable.
            val before = board.strokeCount
            oIn(board, 1, 1)
            advance(450); frame(activity)
            assertTrue("the next player's mark is accepted", board.strokeCount > before)
            c.pause().stop()
        } finally {
            runCatching { c.destroy() }
            idle()
        }
    }

    @Test
    fun winningAndLeavingBeforeTheResultShowsKeepsThePointOnReopen() {
        val store = Store(app)
        var c = Robolectric.buildActivity(TicTacToeActivity::class.java).setup()
        try {
            val activity = c.get()
            frame(activity)
            val board = board(activity)
            // The winning stroke lands, but the 1 s result delay has not elapsed yet.
            xIn(board, 0, 0)
            advance(450); frame(activity)
            oIn(board, 1, 1)
            advance(450); frame(activity)
            xIn(board, 0, 1)
            advance(450); frame(activity)
            oIn(board, 2, 2)
            advance(450); frame(activity)
            xIn(board, 0, 2)
            advance(450); frame(activity)
            assertEquals("the result is not shown yet", 0 to 0, store.duelWins("ticTacToe"))
            c.pause().stop().destroy()
            idle()
        } finally {
            runCatching { c.destroy() }
        }
        // Reopen: the stored finished position was NOT counted, so the point is added now, once.
        c = Robolectric.buildActivity(TicTacToeActivity::class.java).setup()
        try {
            val activity = c.get()
            frame(activity)
            advance(1200); frame(activity)
            assertEquals("the win is counted on reopen", 1 to 0, store.duelWins("ticTacToe"))
            assertEquals("Fox 1 : 0 Owl", scoreText(activity))
            c.pause().stop()
        } finally {
            runCatching { c.destroy() }
            idle()
        }
    }

    // ---------- helpers ----------

    private fun foxWins(activity: Activity, board: InkBoardView) {
        // Fox fills the left column: X (0,0), Owl O (1,1), X (0,1), Owl O (2,2), X (0,2) wins.
        xIn(board, 0, 0)
        advance(450); frame(activity)
        oIn(board, 1, 1)
        advance(450); frame(activity)
        xIn(board, 0, 1)
        advance(450); frame(activity)
        oIn(board, 2, 2)
        advance(450); frame(activity)
        xIn(board, 0, 2)
        advance(450); frame(activity)
        advance(700); frame(activity)
    }

    private fun board(activity: Activity): InkBoardView {
        fun walk(v: View): InkBoardView? {
            if (v is InkBoardView) return v
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))?.let { return it }
            return null
        }
        return walk(activity.window.decorView)!!
    }

    private fun scoreText(activity: Activity): String {
        fun walk(v: View): View? {
            if (v.tag == BoardGameActivity.SCORE_TAG) return v
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))?.let { return it }
            return null
        }
        return (walk(activity.window.decorView) as? TextView)?.text?.toString() ?: ""
    }

    private fun clickButton(activity: Activity, label: String) {
        fun walk(v: View): Button? {
            if (v is Button && (v.text.toString() == label || v.contentDescription?.toString() == label)) return v
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))?.let { return it }
            return null
        }
        val b = walk(activity.window.decorView)
        assertNotNull("button '$label'", b)
        b!!.performClick()
    }

    private fun xIn(board: InkBoardView, col: Int, row: Int) {
        val cw = board.width / 3f
        val ch = board.height / 3f
        val l = col * cw
        val t = row * ch
        val p = 0.22f
        polyline(board, Pair(l + cw * p, t + ch * p), Pair(l + cw * (1 - p), t + ch * (1 - p)))
        polyline(board, Pair(l + cw * (1 - p), t + ch * p), Pair(l + cw * p, t + ch * (1 - p)))
    }

    private fun oIn(board: InkBoardView, col: Int, row: Int) {
        val cw = board.width / 3f
        val ch = board.height / 3f
        val cx = col * cw + cw / 2f
        val cy = row * ch + ch / 2f
        val rx = cw * 0.3f
        val ry = ch * 0.3f
        val pts = (0..12).map {
            val a = Math.PI * 2 * it / 12.0
            Pair((cx + rx * kotlin.math.cos(a)).toFloat(), (cy + ry * kotlin.math.sin(a)).toFloat())
        }
        polyline(board, *pts.toTypedArray())
    }

    private fun polyline(board: InkBoardView, vararg pts: Pair<Float, Float>) {
        var t = 1000L
        val down = MotionEvent.obtain(1000L, t, MotionEvent.ACTION_DOWN, pts.first().first, pts.first().second, 0)
        board.dispatchTouchEvent(down)
        down.recycle()
        for (i in 1 until pts.size) {
            t += 10
            val a = MotionEvent.obtain(1000L, t, MotionEvent.ACTION_MOVE, pts[i].first, pts[i].second, 0)
            board.dispatchTouchEvent(a)
            a.recycle()
        }
        t += 10
        val up = MotionEvent.obtain(1000L, t, MotionEvent.ACTION_UP, pts.last().first, pts.last().second, 0)
        board.dispatchTouchEvent(up)
        up.recycle()
        idle()
    }

    private fun frame(activity: Activity) {
        val metrics = app.resources.displayMetrics
        val w = metrics.widthPixels
        val h = metrics.heightPixels
        val root = activity.window.decorView
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        root.layout(0, 0, w, h)
        root.draw(Canvas(Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)))
        idle()
    }

    private fun advance(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()
}
