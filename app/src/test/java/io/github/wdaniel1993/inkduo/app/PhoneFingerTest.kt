package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import io.github.wdaniel1993.inkduo.R
import io.github.wdaniel1993.inkduo.core.data.Store
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.GameOptions
import io.github.wdaniel1993.inkduo.games.dotsandboxes.DotsAndBoxes
import io.github.wdaniel1993.inkduo.games.papersoccer.PaperSoccer
import io.github.wdaniel1993.inkduo.games.sim.Sim
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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
import java.time.Duration

/**
 * A phone (376 x 844 dp, scaled to the app's 600 dp base) with a finger, no pen: every game takes
 * the finger stroke and acts on the cell or dot it actually hit — the cell centres and dot
 * positions come from the game's own geometry, mapped onto the physical board pixels.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w376dp-h844dp-480dpi")
class PhoneFingerTest {

    private val app get() = RuntimeEnvironment.getApplication()
    private val pageWidth get() = app.resources.displayMetrics.widthPixels
    private val pageHeight get() = app.resources.displayMetrics.heightPixels

    @Before
    fun setUp() {
        Store(app).clearSession("ticTacToe")
        Store(app).clearSession("ultimate")
        Store(app).clearSession("dotsAndBoxes-6")
        Store(app).clearSession("dotsAndBoxes-4")
        Store(app).clearSession("paperSoccer")
        Store(app).clearSession("sim")
        Store(app).clearSession("squiggle")
        Store(app).clearSession("foldedMonster")
        Store(app).clearSession("twoHalves")
        Store(app).clearSession("blindPortrait")
        Store(app).clearSession("oneLineEach")
    }

    @Test
    fun ticTacToeATapInTheFirstCellMarksThatCellAndPassesTheTurn() {
        val c = open(TicTacToeActivity::class.java)
        try {
            val activity = c.get()
            val board = board(activity)
            playStroke(activity, board, board.width * 0.05f, board.height * 0.05f, board.width * 0.25f, board.height * 0.25f)
            assertEquals("Your turn: draw an O", activeLine(activity))
            // Bottom-right cell belongs to Owl now.
            playStroke(activity, board, board.width * 0.8f, board.height * 0.8f, board.width * 0.92f, board.height * 0.92f)
            assertEquals("Your turn: draw an X", activeLine(activity))
        } finally {
            close(c)
        }
    }

    @Test
    fun ultimateFingerStrokesHitTheCentreCellOfTheCentreBoardOnAPhone() {
        val c = open(UltimateActivity::class.java)
        try {
            val activity = c.get()
            val board = board(activity)
            val w = board.width.toFloat()
            val h = board.height.toFloat()
            val cw = w / 9f
            val ch = h / 9f
            val left = cw * 4f
            val top = ch * 4f
            // Fox's X in the centre cell needs two strokes.
            playStroke(activity, board, left + cw * 0.15f, top + ch * 0.15f, left + cw * 0.85f, top + ch * 0.85f)
            playStroke(activity, board, left + cw * 0.85f, top + ch * 0.15f, left + cw * 0.15f, top + ch * 0.85f)
            assertTrue("Owl plays in the framed board: ${activeLine(activity)}", activeLine(activity).contains("framed board"))
            assertEquals(1, cards(activity).first { it.active }.player)
            // Owl's X in the top-left cell of the framed (centre) board; the centre cell is taken.
            val ox = cw * 3f
            val oy = ch * 3f
            playStroke(activity, board, ox + cw * 0.2f, oy + ch * 0.2f, ox + cw * 0.8f, oy + ch * 0.8f)
            playStroke(activity, board, ox + cw * 0.8f, oy + ch * 0.2f, ox + cw * 0.2f, oy + ch * 0.8f)
            assertEquals("Fox again after two moves", 0, cards(activity).first { it.active }.player)
        } finally {
            close(c)
        }
    }

    @Test
    fun dotsAndBoxesAJoiningFingerStrokeBetweenTwoDotsIsAccepted() {
        val c = open(DotsAndBoxesActivity::class.java)
        try {
            val activity = c.get()
            val board = board(activity)
            val area = Ui.boardArea(Area(0f, 0f, board.width.toFloat(), board.height.toFloat()), 1f, DotsAndBoxesActivity.BOARD_INSET_DP * activity.resources.displayMetrics.density)
            val state = DotsAndBoxes.start(GameOptions(area))
            val a = state.dot(0, 0)
            val b = state.dot(0, 1)
            playStroke(activity, board, a.x + 4f, a.y, b.x - 4f, b.y)
            assertEquals("Owl's turn after Fox's line", 1, cards(activity).first { it.active }.player)
        } finally {
            close(c)
        }
    }

    @Test
    fun paperSoccerAFingerPassFromTheBallToTheNextPointIsAccepted() {
        val c = open(PaperSoccerActivity::class.java)
        try {
            val activity = c.get()
            val board = board(activity)
            val pitch = Ui.boardArea(Area(0f, 0f, board.width.toFloat(), board.height.toFloat()), PaperSoccer.COLS.toFloat() / PaperSoccer.ROWS, PaperSoccerActivity.BOARD_INSET_DP * activity.resources.displayMetrics.density)
            val state = PaperSoccer.start(GameOptions(pitch))
            val from = state.point(state.ball)
            val to = state.point(state.index(4, 6))
            playStroke(activity, board, from.x, from.y, to.x, to.y)
            assertEquals("Owl's turn after the pass", 1, cards(activity).first { it.active }.player)
        } finally {
            close(c)
        }
    }

    @Test
    fun simAFingerLineBetweenTwoDotsIsAccepted() {
        val c = open(SimActivity::class.java)
        try {
            val activity = c.get()
            val board = board(activity)
            val area = Ui.boardArea(Area(0f, 0f, board.width.toFloat(), board.height.toFloat()), 1f, SimActivity.BOARD_INSET_DP * activity.resources.displayMetrics.density)
            val state = Sim.start(GameOptions(area))
            val a = state.dot(0)
            val b = state.dot(2)
            playStroke(activity, board, a.x, a.y, b.x, b.y)
            assertEquals("Owl's turn after Fox's line", 1, cards(activity).first { it.active }.player)
        } finally {
            close(c)
        }
    }

    @Test
    fun theTogetherGamesTakeAFingerStrokeToo() {
        // Two Halves: ready, one stroke in Fox's left half, then Owl's handover is back.
        val th = open(TwoHalvesActivity::class.java)
        try {
            val a = th.get()
            button(a, app.getString(R.string.button_ready))!!.performClick()
            settle(a)
            val b = board(a)
            playStroke(a, b, b.width * 0.15f, b.height * 0.4f, b.width * 0.35f, b.height * 0.5f)
            button(a, app.getString(R.string.button_done))!!.performClick()
            advance(450)
            settle(a)
            assertNotNull("Owl's handover after Fox's half", button(a, app.getString(R.string.button_ready)))
        } finally {
            close(th)
        }
        // Blind Portrait: ready, one stroke in the top strip, then the other player's handover.
        val bp = open(BlindPortraitActivity::class.java)
        try {
            val a = bp.get()
            button(a, app.getString(R.string.button_ready))!!.performClick()
            settle(a)
            val b = board(a)
            playStroke(a, b, b.width * 0.3f, b.height * 0.2f, b.width * 0.6f, b.height * 0.25f)
            button(a, app.getString(R.string.button_done))!!.performClick()
            advance(450)
            settle(a)
            assertNotNull("handover after the blind stroke", button(a, app.getString(R.string.button_ready)))
        } finally {
            close(bp)
        }
        // One Line Each: no handover; the turn passes.
        val ol = open(OneLineEachActivity::class.java)
        try {
            val a = ol.get()
            val b = board(a)
            playStroke(a, b, b.width * 0.3f, b.height * 0.45f, b.width * 0.55f, b.height * 0.5f)
            assertEquals("Owl's turn after Fox's line", 1, cards(a).first { it.active }.player)
        } finally {
            close(ol)
        }
        // Squiggle: the stroke stays on the board.
        val sq = open(SquiggleActivity::class.java)
        try {
            val a = sq.get()
            val b = board(a)
            playStroke(a, b, b.width * 0.2f, b.height * 0.4f, b.width * 0.6f, b.height * 0.55f)
            assertTrue("the squiggle is on the board", b.strokeCount >= 1)
        } finally {
            close(sq)
        }
        // Folded Monster: the finger draws on the monster.
        val mo = open(MonsterActivity::class.java)
        try {
            val a = mo.get()
            val b = board(a)
            playStroke(a, b, b.width * 0.35f, b.height * 0.08f, b.width * 0.45f, b.height * 0.14f)
            assertTrue("the monster takes the stroke", b.strokeCount >= 1)
            assertTrue("Undo is offered after it", button(a, "Undo")!!.isEnabled)
        } finally {
            close(mo)
        }
    }

    private fun <T : Activity> open(cls: Class<T>, intent: Intent = Intent()): ActivityController<T> {
        intent.setClass(app, cls)
        val controller = Robolectric.buildActivity(cls, intent).setup()
        shadowOf(Looper.getMainLooper()).idle()
        settle(controller.get())
        return controller
    }

    private fun close(c: ActivityController<*>) {
        c.pause().stop().destroy()
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun advance(ms: Long) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))
    }

    private fun playStroke(activity: Activity, board: InkBoardView, x0: Float, y0: Float, x1: Float, y1: Float) {
        val down = MotionEvent.obtain(1000L, 1000L, MotionEvent.ACTION_DOWN, x0, y0, 0)
        board.dispatchTouchEvent(down)
        down.recycle()
        val move = MotionEvent.obtain(1000L, 1010L, MotionEvent.ACTION_MOVE, (x0 + x1) / 2f, (y0 + y1) / 2f, 0)
        board.dispatchTouchEvent(move)
        move.recycle()
        val up = MotionEvent.obtain(1000L, 1020L, MotionEvent.ACTION_UP, x1, y1, 0)
        board.dispatchTouchEvent(up)
        up.recycle()
        shadowOf(Looper.getMainLooper()).idle()
        advance(450)
        settle(activity)
    }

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

    private fun board(activity: Activity): InkBoardView = findBoard(activity.window.decorView)!!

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

    private fun cards(activity: Activity): List<PlayerCardView> {
        val out = ArrayList<PlayerCardView>()
        fun walk(v: View) {
            if (v is PlayerCardView) out.add(v)
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(activity.window.decorView)
        return out
    }

    private fun activeLine(activity: Activity): String = cards(activity).first { it.active }.lineText
}
