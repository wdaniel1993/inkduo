package io.github.wdaniel1993.inkduo.app

import android.content.Context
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
import io.github.wdaniel1993.inkduo.R
import io.github.wdaniel1993.inkduo.core.bot.BotLevel
import io.github.wdaniel1993.inkduo.core.data.Session
import io.github.wdaniel1993.inkduo.core.data.Store
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.GameOptions
import io.github.wdaniel1993.inkduo.games.dotsandboxes.DotsAndBoxesCodec
import io.github.wdaniel1993.inkduo.games.dotsandboxes.DotsAndBoxesState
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
import org.robolectric.shadows.ShadowAlertDialog
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w992dp-h1323dp-300dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DuelOwlTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val w get() = app.resources.displayMetrics.widthPixels
    private val h get() = app.resources.displayMetrics.heightPixels

    @Before
    fun clean() {
        app.getSharedPreferences("inkduo", Context.MODE_PRIVATE).edit().clear().commit()
        Store(app).clearSession("ticTacToe")
        Store(app).clearSession("ticTacToe-owl")
    }

    private fun open(extra: Boolean): ActivityController<TicTacToeActivity> {
        val intent = Intent(app, TicTacToeActivity::class.java)
        if (extra) intent.putExtra(BoardGameActivity.EXTRA_MODE_PAGE, true)
        val c = Robolectric.buildActivity(TicTacToeActivity::class.java, intent).setup()
        shadowOf(Looper.getMainLooper()).idle()
        frame(c.get())
        return c
    }

    private fun frame(a: android.app.Activity) {
        val decor = a.window.decorView
        decor.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        decor.layout(0, 0, w, h)
        decor.draw(Canvas(Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)))
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun findBoard(root: View): InkBoardView? {
        if (root is InkBoardView) return root
        if (root is ViewGroup) for (i in 0 until root.childCount) findBoard(root.getChildAt(i))?.let { return it }
        return null
    }

    private fun findText(root: View, label: String): View? {
        if (root.visibility == View.VISIBLE && ((root is Button && root.text.toString() == label) || root is TextView && root.text.toString() == label)) return root
        if (root is ViewGroup) for (i in 0 until root.childCount) findText(root.getChildAt(i), label)?.let { return it }
        return null
    }

    /** Dark pixels of the board view itself inside a small square around [cx], [cy]. */
    private fun darkAround(board: InkBoardView, cx: Float, cy: Float, r: Float): Int {
        val bmp = Bitmap.createBitmap(board.width, board.height, Bitmap.Config.ARGB_8888)
        board.draw(Canvas(bmp))
        var n = 0
        for (y in (cy - r).toInt().coerceAtLeast(0) until (cy + r).toInt().coerceAtMost(bmp.height)) {
            for (x in (cx - r).toInt().coerceAtLeast(0) until (cx + r).toInt().coerceAtMost(bmp.width)) {
                val c = bmp.getPixel(x, y)
                if ((c ushr 24) > 128 && ((c shr 16 and 0xff) + (c shr 8 and 0xff) + (c and 0xff)) < 384) n++
            }
        }
        return n
    }

    private fun stroke(board: InkBoardView, x0: Float, y0: Float, x1: Float, y1: Float) {
        val down = MotionEvent.obtain(1000L, 1000L, MotionEvent.ACTION_DOWN, x0, y0, 0); board.dispatchTouchEvent(down); down.recycle()
        val move = MotionEvent.obtain(1000L, 1010L, MotionEvent.ACTION_MOVE, (x0 + x1) / 2f, (y0 + y1) / 2f, 0); board.dispatchTouchEvent(move); move.recycle()
        val up = MotionEvent.obtain(1000L, 1020L, MotionEvent.ACTION_UP, x1, y1, 0); board.dispatchTouchEvent(up); up.recycle()
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun waitForBot(a: BoardGameActivity<*, *>, timeoutMs: Long = 3000, done: () -> Boolean) {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
            shadowOf(Looper.getMainLooper()).idle()
            frame(a)
            if (done()) return
            Thread.sleep(40)
        }
    }

    @Test
    fun modePageIsOneTapWithLastChoicePreselected() {
        val c = open(true)
        val a = c.get()
        assertTrue("a fresh duel shows the choice page", a.showingModePageForTest)
        assertNotNull(a.modeView("modeTwo")); assertNotNull(a.modeView("modeOwl")); assertNotNull(a.modeView("modeStart"))
        assertEquals(DuelMode.TWO, a.modeChoiceForTest().mode)
        a.modeView("modeOwl")!!.performClick()
        a.modeView("modeHard")!!.performClick()
        shadowOf(Looper.getMainLooper()).idle()
        a.modeView("modeStart")!!.performClick()
        shadowOf(Looper.getMainLooper()).idle(); frame(a)
        assertFalse(a.showingModePageForTest)
        assertTrue("Owl is the second player", a.owlModeForTest)
        assertEquals(BotLevel.HARD, a.owlLevelForTest)
        assertEquals("ticTacToe-owl", a.activeSessionKeyForTest)
        assertEquals("ticTacToe-owl", a.activeScoreKeyForTest)
        assertEquals("Owl", a.nameForTest(1))
        c.pause().stop().destroy()
        // Last choice is preselected next time: a single tap on Start plays against Owl again.
        Store(app).clearSession("ticTacToe-owl")
        val c2 = open(true)
        val a2 = c2.get()
        assertTrue(a2.showingModePageForTest)
        assertTrue(a2.modeChoiceForTest().mode == DuelMode.OWL && a2.modeChoiceForTest().level == BotLevel.HARD)
        c2.pause().stop().destroy()
    }

    /** P7: the choice page's buttons read real text for screen readers; tags are the test hooks. */
    @Test
    fun modePagePillsCarryRealTextForScreenReaders() {
        val c = open(true)
        val a = c.get()
        for (tag in listOf("modeTwo", "modeOwl", "modeEasy", "modeMedium", "modeHard", "modeStart")) {
            val v = a.modeView(tag) as Button
            val cd = v.contentDescription?.toString()
            assertTrue("$tag has real screen-reader text (was $cd)", !cd.isNullOrBlank() && !cd.any { it.isDigit() } && cd != tag)
            assertEquals("$tag reads its own label", v.text.toString(), cd)
            assertEquals("$tag is tagged for tests", tag, v.tag)
        }
        c.pause().stop().destroy()
    }

    /** P1: an Owl turn that overruns the runner timeout still answers (quick legal move), once. */
    @Test
    fun owlStillMovesWhenItsTurnOverrunsTheRunnerTimeout() {
        val c = open(true)
        val a = c.get()
        a.botComputeDelayForTestMs = 1200L
        a.modeView("modeOwl")!!.performClick()
        a.modeView("modeMedium")!!.performClick()
        a.modeView("modeStart")!!.performClick()
        shadowOf(Looper.getMainLooper()).idle(); frame(a)
        val board = findBoard(a.window.decorView)!!
        stroke(board, board.width * 0.05f, board.height * 0.05f, board.width * 0.25f, board.height * 0.25f)
        frame(a)
        // Way past BOT_TIMEOUT_MS (1000 ms): the fallback move lands instead of hanging in a loop.
        waitForBot(a, timeoutMs = 5000) { (a.stateForTest() as? TicTacToeState)?.cells?.count { it != null } == 2 }
        assertEquals("Owl answered despite the overrun", 2, (a.stateForTest() as TicTacToeState).cells.count { it != null })
        // No restart loop on the same state: nothing moves while Fox does not draw.
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(1500))
        frame(a)
        assertEquals("no repeated auto-move after the answer", 2, (a.stateForTest() as TicTacToeState).cells.count { it != null })
        c.pause().stop().destroy()
    }

    @Test
    fun choicePageButtonsFollowTheSavedGamesOfTheSelectedMode() {
        val area = boardArea()
        fun state(cell: Int): TicTacToeState = TicTacToe.play(TicTacToe.start(GameOptions(area)), Cell(cell / 3, cell % 3))

        // No saved game: Start, no smaller New game.
        var c = open(true)
        var a = c.get()
        assertEquals("Start", a.modeButtonTextForTest())
        assertFalse(a.modeNewVisibleForTest())
        c.pause().stop().destroy(); shadowOf(Looper.getMainLooper()).idle()

        // Only a two-player game: Continue + smaller New game; switching to Owl shows Start.
        Store(app).saveSession(Session("ticTacToe", TicTacToeCodec.encode(state(0))))
        c = open(true); a = c.get()
        assertEquals(DuelMode.TWO, a.modeChoiceForTest().mode)
        assertEquals("Continue", a.modeButtonTextForTest())
        assertTrue(a.modeNewVisibleForTest())
        a.modeView("modeOwl")!!.performClick(); shadowOf(Looper.getMainLooper()).idle()
        assertEquals("Start", a.modeButtonTextForTest())
        assertFalse(a.modeNewVisibleForTest())
        a.modeView("modeTwo")!!.performClick(); shadowOf(Looper.getMainLooper()).idle()
        assertEquals("Continue", a.modeButtonTextForTest())
        c.pause().stop().destroy(); shadowOf(Looper.getMainLooper()).idle()

        // Only an Owl game: Continue + smaller New game; switching to Two shows Start.
        Store(app).clearSession("ticTacToe")
        Thread.sleep(30)
        Store(app).saveSession(Session("ticTacToe-owl", TicTacToeCodec.encode(state(4)), level = BotLevel.MEDIUM.name))
        c = open(true); a = c.get()
        assertEquals(DuelMode.OWL, a.modeChoiceForTest().mode)
        assertEquals("Continue", a.modeButtonTextForTest())
        assertTrue(a.modeNewVisibleForTest())
        a.modeView("modeTwo")!!.performClick(); shadowOf(Looper.getMainLooper()).idle()
        assertEquals("Start", a.modeButtonTextForTest())
        a.modeView("modeOwl")!!.performClick(); shadowOf(Looper.getMainLooper()).idle()
        assertEquals("Continue", a.modeButtonTextForTest())
        c.pause().stop().destroy(); shadowOf(Looper.getMainLooper()).idle()

        // Both saved: switching between them keeps Continue + smaller New game.
        Store(app).saveSession(Session("ticTacToe", TicTacToeCodec.encode(state(1))))
        c = open(true); a = c.get()
        assertEquals("Continue", a.modeButtonTextForTest())
        a.modeView("modeTwo")!!.performClick(); shadowOf(Looper.getMainLooper()).idle()
        assertEquals("Continue", a.modeButtonTextForTest())
        assertTrue(a.modeNewVisibleForTest())
        a.modeView("modeOwl")!!.performClick(); shadowOf(Looper.getMainLooper()).idle()
        assertEquals("Continue", a.modeButtonTextForTest())
        assertTrue(a.modeNewVisibleForTest())
        c.pause().stop().destroy()
    }

    @Test
    fun choicePageShowsTheNormalHeaderWithBackArrowAndGameName() {
        val c = open(true)
        val a = c.get()
        assertTrue(a.showingModePageForTest)
        val page = a.modeView("modePage")!!
        val title = findText(page, a.getString(io.github.wdaniel1993.inkduo.R.string.title_tictactoe))
        val back = findText(page, "←")
        assertNotNull("the normal header names the game", title)
        assertNotNull("the normal header has the back arrow", back)
        back!!.performClick()
        assertTrue("the back arrow leaves the game", a.isFinishing)
        c.pause().stop().destroy()
    }

    @Test
    fun foxMovesThenOwlAnswersDashedAndUndoTakesBothBack() {
        val c = open(true)
        val a = c.get()
        a.modeView("modeOwl")!!.performClick()
        a.modeView("modeMedium")!!.performClick()
        a.modeView("modeStart")!!.performClick()
        shadowOf(Looper.getMainLooper()).idle(); frame(a)
        val board = findBoard(a.window.decorView)!!
        val bw = board.width.toFloat(); val bh = board.height.toFloat()
        stroke(board, bw * 0.05f, bh * 0.05f, bw * 0.25f, bh * 0.25f)
        frame(a)
        var s = a.stateForTest() as TicTacToeState
        assertEquals("Fox's move is played", 1, s.cells.count { it != null })
        waitForBot(a) { (a.stateForTest() as? TicTacToeState)?.cells?.count { it != null } == 2 }
        s = a.stateForTest() as TicTacToeState
        assertEquals("Owl answered", 2, s.cells.count { it != null })
        assertEquals("the second mark belongs to Owl", 1, s.cells[s.cells.indexOf(1)])
        assertEquals("the turn is back with Fox", 0, s.turn)
        assertEquals("no loose mode page", false, a.showingModePageForTest)
        val undo = findText(a.window.decorView, a.getString(io.github.wdaniel1993.inkduo.R.string.button_undo))!!
        undo.performClick()
        shadowOf(Looper.getMainLooper()).idle(); frame(a)
        s = a.stateForTest() as TicTacToeState
        assertEquals("Undo takes back Fox's move and Owl's answer together", 0, s.cells.count { it != null })
        c.pause().stop().destroy()
    }

    @Test
    fun owlMoveStaysMarkedUntilThePlayerDraws() {
        val c = open(true)
        val a = c.get()
        a.modeView("modeOwl")!!.performClick()
        a.modeView("modeMedium")!!.performClick()
        a.modeView("modeStart")!!.performClick()
        shadowOf(Looper.getMainLooper()).idle(); frame(a)
        assertNull("nothing marked before a move", a.lastMoveMarkForTest())
        val board = findBoard(a.window.decorView)!!
        val bw = board.width.toFloat(); val bh = board.height.toFloat()
        stroke(board, bw * 0.05f, bh * 0.05f, bw * 0.25f, bh * 0.25f)
        frame(a)
        waitForBot(a) { (a.stateForTest() as? TicTacToeState)?.cells?.count { it != null } == 2 }
        val mark = a.lastMoveMarkForTest()
        assertNotNull("Owl's move is marked", mark)
        val s = a.stateForTest() as TicTacToeState
        val owlCell = mark as Cell
        assertEquals("the mark sits on Owl's cell", 1, s.cells[owlCell.row * 3 + owlCell.col])
        assertEquals("Owl's mark and Fox's move are the ink", 2, board.strokes().size)
        assertTrue("Owl's mark is dashed", board.strokes().last().style == io.github.wdaniel1993.inkduo.core.game.InkStyle.DASHED)
        // Fox draws in a free cell: the mark goes away (its area is refreshed too).
        val free = (0 until 9).first { s.cells[it] == null }
        val area = s.area
        val cw = area.width / 3f
        val ch = area.height / 3f
        val markX = area.left + owlCell.col * cw + minOf(cw, ch) * 0.14f
        val markY = area.top + owlCell.row * ch + minOf(cw, ch) * 0.14f
        assertTrue("the dot is visible in Owl's cell corner", darkAround(board, markX, markY, minOf(cw, ch) * 0.06f) > 5)
        val cx = area.left + (free % 3) * cw
        val cy = area.top + (free / 3) * ch
        stroke(board, cx + cw * 0.3f, cy + ch * 0.3f, cx + cw * 0.7f, cy + ch * 0.7f)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(450))
        frame(a)
        assertNull("the player's own move clears Owl's mark", a.lastMoveMarkForTest())
        assertEquals("and the dot is gone from the board", 0, darkAround(board, markX, markY, minOf(cw, ch) * 0.06f))
        // The refresh that cleared the dot must cover the dot's own area, not only the new stroke.
        val region = board.lastRequestedRegion
        assertNotNull("the clearing stroke asked for a partial refresh", region)
        assertTrue(
            "the cleared mark's area is inside the refresh region ($region)",
            markX >= region!!.left - 1 && markX <= region.right + 1 && markY >= region.top - 1 && markY <= region.bottom + 1,
        )
        assertTrue("Fox's move was accepted", (a.stateForTest() as TicTacToeState).cells.count { it != null } >= 3)
        c.pause().stop().destroy()
    }

    @Test
    fun owlThinkingLabelShowsOnlyWhenTheAnswerTakesLonger() {
        val c = open(true)
        val a = c.get()
        a.botComputeDelayForTestMs = 800L
        a.modeView("modeOwl")!!.performClick()
        a.modeView("modeMedium")!!.performClick()
        a.modeView("modeStart")!!.performClick()
        shadowOf(Looper.getMainLooper()).idle(); frame(a)
        val board = findBoard(a.window.decorView)!!
        val bw = board.width.toFloat(); val bh = board.height.toFloat()
        val thinking = a.getString(io.github.wdaniel1993.inkduo.R.string.bot_thinking)
        stroke(board, bw * 0.05f, bh * 0.05f, bw * 0.25f, bh * 0.25f)
        // During the half-second pause Owl has not moved and there is no thinking label.
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(250))
        assertEquals("Owl waits about half a second", 1, (a.stateForTest() as TicTacToeState).cells.count { it != null })
        assertFalse("no label during the pause", a.statusTextForTest() == thinking)
        // Past the pause the slow Owl is announced.
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(350))
        assertEquals("the slow Owl is announced", thinking, a.statusTextForTest())
        frame(a)
        waitForBot(a) { (a.stateForTest() as? TicTacToeState)?.cells?.count { it != null } == 2 }
        assertFalse("the label clears when the move arrives", a.statusTextForTest() == thinking)
        assertNotNull("and the move is marked on the board", a.lastMoveMarkForTest())
        c.pause().stop().destroy()
    }

    @Test
    fun owlGameHasItsOwnSaveAndTwoPlayerStaysUntouched() {
        val c = open(true)
        val a = c.get()
        a.modeView("modeOwl")!!.performClick()
        a.modeView("modeEasy")!!.performClick()
        a.modeView("modeStart")!!.performClick()
        shadowOf(Looper.getMainLooper()).idle(); frame(a)
        val board = findBoard(a.window.decorView)!!
        stroke(board, board.width * 0.05f, board.height * 0.05f, board.width * 0.25f, board.height * 0.25f)
        waitForBot(a) { (a.stateForTest() as? TicTacToeState)?.cells?.count { it != null } == 2 }
        c.pause().stop().destroy()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
        assertTrue("Owl has its own saved game", Store(app).sessionSavedAt("ticTacToe-owl") > 0)
        assertEquals("the two-player save is untouched", 0L, Store(app).sessionSavedAt("ticTacToe"))
        // Tapping the game always opens the choice page; the saved Owl game is preselected
        // with its stored level, the big button says Continue and the smaller New game sits below.
        val c2 = open(true)
        val a2 = c2.get()
        assertTrue("a saved game still opens the choice page", a2.showingModePageForTest)
        assertEquals(DuelMode.OWL, a2.modeChoiceForTest().mode)
        assertEquals(BotLevel.EASY, a2.modeChoiceForTest().level)
        assertEquals("Continue", a2.modeButtonTextForTest())
        assertTrue(a2.modeNewVisibleForTest())
        a2.modeView("modeStart")!!.performClick()
        shadowOf(Looper.getMainLooper()).idle(); frame(a2)
        assertFalse("Continue resumes the saved Owl game", a2.showingModePageForTest)
        assertTrue(a2.owlModeForTest)
        assertEquals("ticTacToe-owl", a2.activeSessionKeyForTest)
        c2.pause().stop().destroy()
        // A direct launch without the menu extra keeps the old two-player screen untouched.
        val c3 = open(false)
        val a3 = c3.get()
        assertFalse(a3.showingModePageForTest)
        assertFalse(a3.owlModeForTest)
        assertEquals("ticTacToe", a3.activeSessionKeyForTest)
        assertEquals("ticTacToe", a3.activeScoreKeyForTest)
        c3.pause().stop().destroy()
    }

    /** P4: the game menu switches opponent through the choice page; both games stay saved. */
    @Test
    fun changeOpponentInTheMenuSwitchesAndKeepsBothGamesSaved() {
        val c = open(true)
        val a = c.get()
        a.modeView("modeTwo")!!.performClick()
        a.modeView("modeStart")!!.performClick()
        shadowOf(Looper.getMainLooper()).idle(); frame(a)
        assertFalse("two-player game started", a.owlModeForTest)
        val board = findBoard(a.window.decorView)!!
        stroke(board, board.width * 0.05f, board.height * 0.05f, board.width * 0.25f, board.height * 0.25f)
        frame(a)
        assertEquals("one move in the two-player game", 1, (a.stateForTest() as TicTacToeState).cells.count { it != null })

        // Change opponent from the game menu opens the choice page.
        findText(a.window.decorView, "≡")!!.performClick()
        shadowOf(Looper.getMainLooper()).idle()
        val menu = ShadowAlertDialog.getLatestAlertDialog()!!
        val adapter = menu.listView.adapter
        val labels = (0 until adapter.count).map { adapter.getItem(it).toString() }
        val idx = labels.indexOf(a.getString(R.string.menu_change_opponent))
        assertTrue("the game menu offers Change opponent ($labels)", idx >= 0)
        shadowOf(menu).clickOnItem(idx)
        shadowOf(Looper.getMainLooper()).idle(); frame(a)
        assertTrue("the choice page opens from the menu", a.showingModePageForTest)

        // Pick Owl (Easy) and start: a fresh Owl game begins.
        a.modeView("modeOwl")!!.performClick()
        a.modeView("modeEasy")!!.performClick()
        a.modeView("modeStart")!!.performClick()
        shadowOf(Looper.getMainLooper()).idle(); frame(a)
        assertTrue(a.owlModeForTest)
        assertEquals(0, (a.stateForTest() as TicTacToeState).cells.count { it != null })
        val owlBoard = findBoard(a.window.decorView)!!
        stroke(owlBoard, owlBoard.width * 0.05f, owlBoard.height * 0.05f, owlBoard.width * 0.25f, owlBoard.height * 0.25f)
        frame(a)
        waitForBot(a) { (a.stateForTest() as? TicTacToeState)?.cells?.count { it != null } == 2 }
        assertTrue("the two-player game is still saved", Store(app).sessionSavedAt("ticTacToe") > 0)
        assertTrue("the Owl game has its own save", Store(app).sessionSavedAt("ticTacToe-owl") > 0)

        // Switch back: the two-player game is restored exactly as it was left.
        findText(a.window.decorView, "≡")!!.performClick()
        shadowOf(Looper.getMainLooper()).idle()
        val menu2 = ShadowAlertDialog.getLatestAlertDialog()!!
        shadowOf(menu2).clickOnItem(idx)
        shadowOf(Looper.getMainLooper()).idle(); frame(a)
        assertTrue(a.showingModePageForTest)
        a.modeView("modeTwo")!!.performClick()
        a.modeView("modeStart")!!.performClick()
        shadowOf(Looper.getMainLooper()).idle(); frame(a)
        assertFalse("back with two players", a.owlModeForTest)
        assertEquals("the two-player game continues where it was left", 1, (a.stateForTest() as TicTacToeState).cells.count { it != null })
        assertEquals("ticTacToe", a.activeSessionKeyForTest)
        c.pause().stop().destroy()
    }

    /** P5: Play again (New game) starts straight into the rematch with the same opponent and level. */
    @Test
    fun playAgainStartsDirectlyWithTheSameOpponentAndLevel() {
        val area = boardArea()
        OpponentPrefs.save(app, "ticTacToe", DuelChoice(DuelMode.OWL, BotLevel.HARD))
        var s = TicTacToe.start(GameOptions(area, mapOf("starter" to "0")))
        for ((r, c) in listOf(0 to 0, 1 to 0, 0 to 1, 1 to 1, 0 to 2)) s = TicTacToe.play(s, Cell(r, c))
        Store(app).saveSession(Session("ticTacToe-owl", TicTacToeCodec.encode(s), level = BotLevel.HARD.name))

        val c = open(true)
        val a = c.get()
        assertTrue("the saved game opens the choice page", a.showingModePageForTest)
        assertEquals("Continue", a.modeButtonTextForTest())
        a.modeView("modeStart")!!.performClick()
        shadowOf(Looper.getMainLooper()).idle(); frame(a)
        assertFalse("Continue resumes the finished Owl game", a.showingModePageForTest)
        assertTrue(a.owlModeForTest)
        assertEquals(BotLevel.HARD, a.owlLevelForTest)
        val newGame = findText(a.window.decorView, a.getString(R.string.button_new_game))
        assertNotNull("New game is offered after the result", newGame)
        newGame!!.performClick()
        shadowOf(Looper.getMainLooper()).idle()
        val confirm = ShadowAlertDialog.getLatestAlertDialog()!!
        confirm.getButton(DialogInterface.BUTTON_POSITIVE).performClick()
        shadowOf(Looper.getMainLooper()).idle(); frame(a)
        assertFalse("Play again goes straight into the rematch, no choice page", a.showingModePageForTest)
        assertTrue("same opponent", a.owlModeForTest)
        assertEquals("same level", BotLevel.HARD, a.owlLevelForTest)
        val fresh = a.stateForTest() as TicTacToeState
        assertNull("a fresh board, result cleared", TicTacToe.outcome(fresh))
        c.pause().stop().destroy()
    }

    /** P6: a running Owl game stores its level, so the level survives a different last choice. */
    @Test
    fun theRunningOwlGameRemembersItsLevelNotOnlyTheLastChoice() {
        val area = boardArea()
        var s = TicTacToe.start(GameOptions(area))
        s = TicTacToe.play(s, Cell(0, 0))
        Store(app).saveSession(Session("ticTacToe-owl", TicTacToeCodec.encode(s), level = BotLevel.EASY.name))
        // The last choice says something else entirely.
        OpponentPrefs.save(app, "ticTacToe", DuelChoice(DuelMode.TWO, BotLevel.HARD))
        val c = open(true)
        val a = c.get()
        assertTrue("the running Owl game opens the choice page", a.showingModePageForTest)
        assertEquals(BotLevel.EASY, a.modeChoiceForTest().level)
        assertEquals("Continue", a.modeButtonTextForTest())
        a.modeView("modeStart")!!.performClick()
        shadowOf(Looper.getMainLooper()).idle(); frame(a)
        assertTrue("the running Owl game continues", a.owlModeForTest)
        assertEquals("the level comes from the running game", BotLevel.EASY, a.owlLevelForTest)
        waitForBot(a) { (a.stateForTest() as? TicTacToeState)?.cells?.count { it != null } == 2 }
        c.pause().stop().destroy()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
        assertEquals("the saved running game keeps its level", BotLevel.EASY.name, Store(app).loadSession("ticTacToe-owl")?.level)
    }

    /**
     * Delta finding 1: a fallback move that keeps Owl's turn (it takes a box) must start a fresh
     * request, not pin the state and leave Owl stuck with the turn forever.
     */
    @Test
    fun owlFallbackMoveThatKeepsTheTurnGetsAFreshRequest() {
        // The 4x4 board rectangle of the Dots screen.
        val probeIntent = Intent(app, DotsAndBoxesActivity::class.java).putExtra(DotsAndBoxesActivity.EXTRA_QUICK, true)
        val probe = Robolectric.buildActivity(DotsAndBoxesActivity::class.java, probeIntent).setup()
        val pb = findBoard(probe.get().window.decorView)!!
        val boardArea = Ui.boardArea(Area(0f, 0f, pb.width.toFloat(), pb.height.toFloat()), 1f, DotsAndBoxesActivity.BOARD_INSET_DP * app.resources.displayMetrics.density)
        probe.pause().stop().destroy()
        shadowOf(Looper.getMainLooper()).idle()

        // 4x4 dots: only two edges are missing, each completes a different box (both keep the turn).
        val size = 4
        val bps = size - 1
        val horizontal = MutableList(size * bps) { true }
        val vertical = MutableList(bps * size) { true }
        val owners = MutableList<Int?>(bps * bps) { 0 }
        horizontal[0] = false          // h(0,0): top of box (0,0)
        horizontal[1] = false          // h(0,1): top of box (0,1)
        owners[0] = null
        owners[1] = null
        val s = DotsAndBoxesState(boardArea, size, horizontal, vertical, owners, turn = 1)
        Store(app).saveSession(Session("dotsAndBoxes-4-owl", DotsAndBoxesCodec.encode(s), level = BotLevel.MEDIUM.name))
        Store(app).clearSession("dotsAndBoxes-4")

        // A slow Owl makes the runner time out, so the single quick fallback move is played.
        val intent = Intent(app, DotsAndBoxesActivity::class.java)
        intent.putExtra(BoardGameActivity.EXTRA_MODE_PAGE, true)
        intent.putExtra(DotsAndBoxesActivity.EXTRA_QUICK, true)
        val c = Robolectric.buildActivity(DotsAndBoxesActivity::class.java, intent)
        c.get().botComputeDelayForTestMs = 1200L
        c.setup()
        val a = c.get()
        shadowOf(Looper.getMainLooper()).idle(); frame(a)
        assertTrue("a saved Owl game opens the choice page", a.showingModePageForTest)
        assertEquals("Continue", a.modeButtonTextForTest())
        a.modeView("modeStart")!!.performClick()
        shadowOf(Looper.getMainLooper()).idle(); frame(a)
        assertFalse("Continue resumes the saved Owl game", a.showingModePageForTest)
        assertTrue(a.owlModeForTest)
        assertEquals("it is Owl's turn", 1, (a.stateForTest() as DotsAndBoxesState).turn)
        // Two boxes in a row: after the first fallback box Owl still has the turn, so a fresh
        // request must take the second and finish the game.
        waitForBot(a, timeoutMs = 8000) { (a.stateForTest() as? DotsAndBoxesState)?.owners?.all { it != null } == true }
        val done = a.stateForTest() as DotsAndBoxesState
        assertTrue("both boxes are claimed (${done.owners})", done.owners.all { it != null })
        assertEquals("Owl took both instead of stalling on its own turn", listOf(1, 1), done.owners.take(2))
        c.pause().stop().destroy()
    }

    /**
     * B3: the choice page preselects the stored Owl level; choosing another level only applies
     * to a new game, so the big button becomes New game and the old game is replaced only on tap.
     */
    @Test
    fun choicePagePreselectsTheStoredOwlLevelAndATappedLevelStartsANewGame() {
        val area = boardArea()
        var owl = TicTacToe.start(GameOptions(area))
        owl = TicTacToe.play(owl, Cell(0, 0))
        Store(app).saveSession(Session("ticTacToe-owl", TicTacToeCodec.encode(owl), level = BotLevel.EASY.name))
        Thread.sleep(30)
        var two = TicTacToe.start(GameOptions(area))
        two = TicTacToe.play(two, Cell(1, 1))
        Store(app).saveSession(Session("ticTacToe", TicTacToeCodec.encode(two)))
        OpponentPrefs.save(app, "ticTacToe", DuelChoice(DuelMode.TWO, BotLevel.HARD))

        val c = open(true)
        val a = c.get()
        assertTrue("the newest saved game's mode is preselected", a.showingModePageForTest)
        assertEquals("the newer two-player game is preselected", DuelMode.TWO, a.modeChoiceForTest().mode)
        assertEquals("Continue", a.modeButtonTextForTest())
        a.modeView("modeOwl")!!.performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("the stored Owl level is preselected", BotLevel.EASY, a.modeChoiceForTest().level)
        assertEquals("Continue", a.modeButtonTextForTest())
        a.modeView("modeHard")!!.performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("another level only applies to a new game", "New game", a.modeButtonTextForTest())
        assertFalse("no smaller New game while the big button already says it", a.modeNewVisibleForTest())
        assertEquals("the old Owl game is untouched until the button is tapped", 0, (TicTacToeCodec.decode(Store(app).loadSession("ticTacToe-owl")!!.state)).cells[0])

        a.modeView("modeStart")!!.performClick()
        shadowOf(Looper.getMainLooper()).idle(); frame(a)
        assertFalse(a.showingModePageForTest)
        assertTrue(a.owlModeForTest)
        assertEquals("the tapped level starts the new game", BotLevel.HARD, a.owlLevelForTest)
        val fresh = a.stateForTest() as TicTacToeState
        assertEquals("a fresh board", 0, fresh.cells.count { it != null })
        assertNull("the old Owl game is replaced", Store(app).loadSession("ticTacToe-owl"))
        val board = findBoard(a.window.decorView)!!
        stroke(board, board.width * 0.05f, board.height * 0.05f, board.width * 0.25f, board.height * 0.25f)
        waitForBot(a) { (a.stateForTest() as? TicTacToeState)?.cells?.count { it != null } == 2 }
        assertEquals("new Owl game is stored at the tapped level", BotLevel.HARD.name, Store(app).loadSession("ticTacToe-owl")?.level)
        c.pause().stop().destroy()
    }

    /**
     * Delta finding 7: the pen never comes on while it is Owl's turn — the SetPen guard covers an
     * Owl-to-move position (a restored Owl save whose turn is Owl's), not only dialogs and the page.
     */
    @Test
    fun penStaysOffWhileItIsOwlsTurn() {
        val area = boardArea()
        var s = TicTacToe.start(GameOptions(area))
        s = TicTacToe.play(s, Cell(0, 0)) // Fox moved: now Owl's turn.
        Store(app).saveSession(Session("ticTacToe-owl", TicTacToeCodec.encode(s), level = BotLevel.MEDIUM.name))
        val c = open(true)
        val a = c.get()
        assertTrue("the Owl game opens the choice page", a.showingModePageForTest)
        a.modeView("modeStart")!!.performClick()
        shadowOf(Looper.getMainLooper()).idle(); frame(a)
        assertTrue("the Owl game is restored", a.owlModeForTest)
        assertEquals("it is Owl's turn", 1, (a.stateForTest() as TicTacToeState).turn)
        assertFalse("the pen must not come on while Owl is to move", a.penAllowed(true))
        assertTrue("the pen really is paused on Owl's turn", PenSession.last?.paused == true)
        // A dialog cancel or the reset-score answer asks the pen back via resumeAfterRedraw():
        // the gate keeps it off while Owl's turn is pending.
        PenSession.last!!.resumeAfterRedraw()
        frame(a)
        assertTrue("resumeAfterRedraw cannot bypass the gate on Owl's turn", PenSession.last?.paused == true)
        waitForBot(a) { (a.stateForTest() as? TicTacToeState)?.cells?.count { it != null } == 2 }
        assertTrue("after Owl's answer the pen may come on again", a.penAllowed(true))
        assertFalse("and the pen is back on for the human's turn", PenSession.last?.paused == true)
        c.pause().stop().destroy()
    }

    /**
     * Round-4 finding: a menu that was open while Owl answered must hand the pen back when it
     * closes — the dialog asks the pen gate at close, not only what it captured when it opened.
     */
    @Test
    fun cancellingTheMenuAfterOwlAnsweredHandsThePenBack() {
        val c = open(true)
        val a = c.get()
        a.modeView("modeOwl")!!.performClick()
        a.modeView("modeMedium")!!.performClick()
        a.modeView("modeStart")!!.performClick()
        shadowOf(Looper.getMainLooper()).idle(); frame(a)
        val board = findBoard(a.window.decorView)!!
        stroke(board, board.width * 0.05f, board.height * 0.05f, board.width * 0.25f, board.height * 0.25f)
        frame(a)
        assertEquals("Fox's move is played", 1, (a.stateForTest() as TicTacToeState).cells.count { it != null })
        assertTrue("the pen is off while Owl moves", PenSession.last?.paused == true)
        // The menu goes up while Owl is still thinking; Owl's answer lands behind it.
        findText(a.window.decorView, "≡")!!.performClick()
        shadowOf(Looper.getMainLooper()).idle()
        val menu = ShadowAlertDialog.getLatestAlertDialog()!!
        waitForBot(a) { (a.stateForTest() as? TicTacToeState)?.cells?.count { it != null } == 2 }
        assertTrue("the menu is still up while Owl answered", menu.isShowing)
        assertEquals("Owl's answer is on the board", 2, (a.stateForTest() as TicTacToeState).cells.count { it != null })
        assertTrue("the pen stays off behind the menu", PenSession.last?.paused == true)
        menu.cancel()
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue("the pen stays off until the board has refreshed", PenSession.last?.paused == true)
        frame(a)
        assertFalse("after that frame the human can draw again", PenSession.last?.paused == true)
        c.pause().stop().destroy()
    }

    private fun boardArea(): Area {
        val c = open(false)
        val board = findBoard(c.get().window.decorView)!!
        val area = Area(0f, 0f, board.width.toFloat(), board.height.toFloat())
        c.pause().stop().destroy()
        shadowOf(Looper.getMainLooper()).idle()
        return area
    }
}
