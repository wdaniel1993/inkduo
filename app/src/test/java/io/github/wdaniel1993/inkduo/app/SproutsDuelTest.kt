package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import io.github.wdaniel1993.inkduo.R
import io.github.wdaniel1993.inkduo.core.bot.BotLevel
import io.github.wdaniel1993.inkduo.core.data.Store
import io.github.wdaniel1993.inkduo.core.game.InkStyle
import io.github.wdaniel1993.inkduo.games.sprouts.Sprouts
import io.github.wdaniel1993.inkduo.games.sprouts.SproutsState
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
import org.robolectric.annotation.GraphicsMode
import java.time.Duration

/**
 * Sprouts as a full duel: the menu card opens "Who is playing?" first, the dot-count page only
 * comes after it, Owl offers two levels only (Easy and Medium), a saved game comes back with its
 * own dot count through Continue, and New game asks for the dots again. Against Owl, Owl draws its
 * own line on the board.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w992dp-h1323dp-300dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SproutsDuelTest {

    private val app get() = RuntimeEnvironment.getApplication()
    private val prefs get() = app.getSharedPreferences("inkduo", Context.MODE_PRIVATE)
    private val w get() = app.resources.displayMetrics.widthPixels
    private val h get() = app.resources.displayMetrics.heightPixels

    @Before
    fun clean() {
        prefs.edit().clear().commit()
        prefs.edit().putBoolean("rules_seen_sprouts", true).putBoolean("example_done_sprouts", true).commit()
        Store(app).clearSession("sprouts")
        Store(app).clearSession("sprouts-owl")
    }

    @Test
    fun theMenuCardOpensSproutsAtTheChoicePage() {
        val c = Robolectric.buildActivity(MenuActivity::class.java).setup()
        try {
            val a = c.get()
            frame(a)
            val art = findArt(a.window.decorView, R.string.title_sprouts)
            assertNotNull("the Duel tab shows a Sprouts card", art)
            (art!!.parent as View).performClick()
            shadowOf(Looper.getMainLooper()).idle()
            val started = shadowOf(app).nextStartedActivity
            assertEquals("the card opens the Sprouts screen", SproutsActivity::class.java.name, started.component?.className)
            assertTrue("and it opens the choice page first", started.getBooleanExtra(BoardGameActivity.EXTRA_MODE_PAGE, false))
        } finally {
            c.pause().stop().destroy()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test
    fun theChoicePageOffersTwoLevelsOnlyAndComesBeforeTheDotPage() {
        val c = open(withMode = true)
        try {
            val a = c.get()
            assertTrue("a fresh Sprouts opens the choice page", a.showingModePageForTest)
            assertTrue("the dot page waits behind it", a.pickingForTest)
            assertNotNull("Easy is offered", a.modeView("modeEasy"))
            assertNotNull("Medium is offered", a.modeView("modeMedium"))
            assertNull("Hard is not offered (it plays as Medium)", a.modeView("modeHard"))
            assertEquals(BotLevel.EASY, BotLevel.entries.first())
            a.modeView("modeOwl")!!.performClick()
            a.modeView("modeMedium")!!.performClick()
            shadowOf(Looper.getMainLooper()).idle()
            a.modeView("modeStart")!!.performClick()
            shadowOf(Looper.getMainLooper()).idle()
            frame(a)
            assertFalse("the choice page is done", a.showingModePageForTest)
            assertTrue("the dot page asks how many dots", a.pickingForTest)
            assertNull("no game before the dots are chosen", a.stateForTest())
            assertTrue("Owl plays second", a.owlModeForTest)
            assertEquals(BotLevel.MEDIUM, a.owlLevelForTest)
            assertEquals("its own save key", "sprouts-owl", a.activeSessionKeyForTest)
            assertEquals("its own score key", "sprouts-owl", a.activeScoreKeyForTest)
            assertEquals("the choice is remembered", "owl", prefs.getString("duelMode_sprouts", null))
            assertEquals("with its level", "MEDIUM", prefs.getString("duelLevel_sprouts", null))

            val card = a.countButtonsForTest.first { it.tag == "${SproutsActivity.CARD_TAG}.3" }
            card.performClick()
            settle(a)
            assertFalse("the dot page is gone", a.pickingForTest)
            val start = a.stateForTest()!!
            assertEquals("three dots", 3, start.dots.size)
            assertEquals("Fox starts", 0, start.turn)
        } finally {
            close(c)
        }
    }

    @Test
    fun owlDrawsItsOwnLineAndFoxCanDrawAgain() {
        val c = open(withMode = true)
        try {
            val a = c.get()
            a.modeView("modeOwl")!!.performClick()
            a.modeView("modeMedium")!!.performClick()
            shadowOf(Looper.getMainLooper()).idle()
            a.modeView("modeStart")!!.performClick()
            shadowOf(Looper.getMainLooper()).idle()
            settle(a)
            a.countButtonsForTest.first { it.tag == "${SproutsActivity.CARD_TAG}.3" }.performClick()
            settle(a)
            val start = a.stateForTest()!!
            val board = findBoard(a.window.decorView)!!
            // Fox's first line: dot 0 to dot 1, straight.
            val a0 = start.dots[0]
            val b0 = start.dots[1]
            stroke(board, a0.x, a0.y, b0.x, b0.y)
            frame(a)
            assertEquals("Fox's line is on the board", 1, board.strokeCount)

            waitForBot(a) { s -> s.moves >= 2 && s.turn == 0 }
            val after = a.stateForTest()!!
            assertEquals("Fox drew once and Owl drew once", 2, after.moves)
            assertEquals("it is Fox's turn again", 0, after.turn)
            assertTrue("Owl drew a line of its own", board.strokeCount >= 2)
            assertEquals("Owl's line is dashed", InkStyle.DASHED, board.strokes()[1].style)
            assertEquals("Fox's line stays solid", InkStyle.SOLID, board.strokes()[0].style)
            // A new dot grew on every line: three start dots plus two new ones.
            assertEquals("a new dot on each line", 5, after.dots.size)
        } finally {
            close(c)
        }
    }

    @Test
    fun aSavedGameComesBackFromContinueWithItsOwnDotCount() {
        val first = open(withMode = false)
        try {
            val a = first.get()
            a.countButtonsForTest.first { it.tag == "${SproutsActivity.CARD_TAG}.4" }.performClick()
            settle(a)
            val board = findBoard(a.window.decorView)!!
            val s = a.stateForTest()!!
            val from = s.dots[0]
            val to = s.dots[1]
            stroke(board, from.x, from.y, to.x, to.y)
            frame(a)
            assertEquals("the move went in", 1, a.stateForTest()!!.moves)
            assertEquals("four dots started it", 4, a.stateForTest()!!.startCount)
        } finally {
            close(first)
        }

        val second = open(withMode = true)
        try {
            val a = second.get()
            assertTrue("a saved game makes the choice page offer Continue", a.showingModePageForTest)
            assertEquals("Continue", a.modeButtonTextForTest())
            a.modeView("modeStart")!!.performClick()
            shadowOf(Looper.getMainLooper()).idle()
            settle(a)
            assertFalse("the choice page is done", a.showingModePageForTest)
            assertFalse("the dot page stays out of the way", a.pickingForTest)
            val restored = a.stateForTest()
            assertNotNull("the saved game came back", restored)
            assertEquals("with its own dot count", 4, restored!!.startCount)
            assertEquals("at its own move", 1, restored.moves)
            assertEquals("with its own line", 1, findBoard(a.window.decorView)!!.strokeCount)
        } finally {
            close(second)
        }
    }

    @Test
    fun newGameOnTheChoicePageAsksForTheDotsAgain() {
        val first = open(withMode = false)
        try {
            val a = first.get()
            a.countButtonsForTest.first { it.tag == "${SproutsActivity.CARD_TAG}.3" }.performClick()
            settle(a)
            val board = findBoard(a.window.decorView)!!
            val s = a.stateForTest()!!
            val from = s.dots[0]
            val to = s.dots[1]
            stroke(board, from.x, from.y, to.x, to.y)
            frame(a)
        } finally {
            close(first)
        }

        val second = open(withMode = true)
        try {
            val a = second.get()
            assertTrue("New game is offered beside Continue", a.modeNewVisibleForTest())
            a.modeView("modeNew")!!.performClick()
            shadowOf(Looper.getMainLooper()).idle()
            settle(a)
            assertFalse("the choice page is done", a.showingModePageForTest)
            assertTrue("a new game asks for its dots", a.pickingForTest)
            assertNull("no game exists yet", a.stateForTest())
            a.countButtonsForTest.first { it.tag == "${SproutsActivity.CARD_TAG}.5" }.performClick()
            settle(a)
            val fresh = a.stateForTest()!!
            assertEquals("five dots", 5, fresh.dots.size)
            assertEquals("Fox to move, no ink", 0, fresh.turn)
            assertEquals(0, findBoard(a.window.decorView)!!.strokeCount)
        } finally {
            close(second)
        }
    }

    // ---------- helpers ----------

    private fun open(withMode: Boolean): ActivityController<SproutsActivity> {
        val intent = Intent(app, SproutsActivity::class.java)
        if (withMode) intent.putExtra(BoardGameActivity.EXTRA_MODE_PAGE, true)
        val c = Robolectric.buildActivity(SproutsActivity::class.java, intent).setup()
        shadowOf(Looper.getMainLooper()).idle()
        frame(c.get())
        return c
    }

    private fun close(c: ActivityController<*>) {
        c.pause().stop().destroy()
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun frame(a: Activity) {
        val decor = a.window.decorView
        decor.requestLayout()
        decor.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        decor.layout(0, 0, w, h)
        decor.draw(Canvas(Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)))
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun settle(a: Activity) {
        repeat(3) { frame(a) }
    }

    private fun stroke(board: InkBoardView, x0: Float, y0: Float, x1: Float, y1: Float) {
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
    }

    private fun waitForBot(a: SproutsActivity, timeoutMs: Long = 6000, done: (SproutsState) -> Boolean) {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
            shadowOf(Looper.getMainLooper()).idle()
            frame(a)
            val s = a.stateForTest()
            if (s != null && done(s)) return
            Thread.sleep(40)
        }
    }

    private fun findBoard(view: View): InkBoardView? {
        if (view is InkBoardView) return view
        if (view is ViewGroup) for (i in 0 until view.childCount) findBoard(view.getChildAt(i))?.let { return it }
        return null
    }

    private fun findArt(view: View, titleRes: Int): View? {
        if (view is MenuArtView && view.tag == titleRes) return view
        if (view is ViewGroup) for (i in 0 until view.childCount) findArt(view.getChildAt(i), titleRes)?.let { return it }
        return null
    }
}
