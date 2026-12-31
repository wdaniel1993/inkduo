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
import android.widget.TextView
import io.github.wdaniel1993.inkduo.R
import io.github.wdaniel1993.inkduo.core.bot.BotLevel
import io.github.wdaniel1993.inkduo.core.data.Store
import io.github.wdaniel1993.inkduo.core.game.InkStyle
import io.github.wdaniel1993.inkduo.games.racetrack.Racetrack
import io.github.wdaniel1993.inkduo.games.racetrack.RacetrackTracks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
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
 * Racetrack as a full duel: the menu card opens the "Who is playing?" choice page, the track page
 * only comes after it, a saved race comes back through Continue on its own track and New game asks
 * for a track again. Against Owl, Owl drives its car on the track by itself.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w992dp-h1323dp-300dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RacetrackDuelTest {

    private val app get() = RuntimeEnvironment.getApplication()
    private val w get() = app.resources.displayMetrics.widthPixels
    private val h get() = app.resources.displayMetrics.heightPixels

    @Before
    fun clean() {
        app.getSharedPreferences("inkduo", Context.MODE_PRIVATE).edit().clear().commit()
        app.getSharedPreferences("inkduo", Context.MODE_PRIVATE).edit()
            .putBoolean("rules_seen_racetrack", true)
            .putBoolean(RacetrackActivity.KEY_RULES_MOMENTUM_DONE, true)
            .commit()
        Store(app).clearSession("racetrack")
        Store(app).clearSession("racetrack-owl")
    }

    @Test
    fun theMenuCardOpensRacetrackAtTheChoicePage() {
        val c = Robolectric.buildActivity(MenuActivity::class.java).setup()
        try {
            val a = c.get()
            frame(a)
            val art = findArt(a.window.decorView, R.string.title_racetrack)
            assertNotNull("the Duel tab shows a Racetrack card", art)
            (art!!.parent as View).performClick()
            shadowOf(Looper.getMainLooper()).idle()
            val started = shadowOf(app).nextStartedActivity
            assertEquals("the card opens the Racetrack screen", RacetrackActivity::class.java.name, started.component?.className)
            assertTrue("and it opens the choice page first", started.getBooleanExtra(BoardGameActivity.EXTRA_MODE_PAGE, false))
        } finally {
            c.pause().stop().destroy()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test
    fun theChoicePageComesBeforeTheTrackPageAndOwlMovesOnTheTrack() {
        val c = open(withMode = true)
        try {
            val a = c.get()
            assertTrue("a fresh Racetrack opens the choice page", a.showingModePageForTest)
            assertTrue("the track page waits behind it", a.pickingForTest)
            a.modeView("modeOwl")!!.performClick()
            a.modeView("modeHard")!!.performClick()
            shadowOf(Looper.getMainLooper()).idle()
            a.modeView("modeStart")!!.performClick()
            shadowOf(Looper.getMainLooper()).idle()
            frame(a)
            assertFalse("the choice page is done", a.showingModePageForTest)
            assertTrue("the track page asks which track", a.pickingForTest)
            assertNull("no race before a track is chosen", a.stateForTest())
            assertTrue("Owl plays second", a.owlModeForTest)
            assertEquals(BotLevel.HARD, a.owlLevelForTest)
            assertEquals("its own save key", "racetrack-owl", a.activeSessionKeyForTest)
            assertEquals("its own score key", "racetrack-owl", a.activeScoreKeyForTest)

            card(a, "racetrack.card.oval")!!.performClick()
            settle(a)
            assertFalse("the track is chosen and the page is gone", a.pickingForTest)
            val start = a.stateForTest()!!
            assertEquals("the race runs on the oval", RacetrackTracks.oval, start.track)

            // Fox's first move by pen; Owl answers by itself on the same track.
            val board = findBoard(a.window.decorView)!!
            // A first move that leaves Fox with a dot to drive to next turn (no crash: a crashed
            // car stands still and hands the turn straight back to Owl).
            val move = Racetrack.moves(start, 0).first { m ->
                Racetrack.play(start, m)?.let { s -> s.turn == 1 && (s.fox.dx != 0 || s.fox.dy != 0) } == true
            }
            val from = Racetrack.point(start.area, start.fox.x, start.fox.y)
            val to = Racetrack.point(start.area, move.x, move.y)
            stroke(board, from.x, from.y, to.x, to.y)
            frame(a)
            assertEquals("Fox's line is on the board", 1, board.strokeCount)
            assertEquals("the turn passed to Owl", 1, a.stateForTest()!!.turn)
            val owlStart = RacetrackTracks.oval.startLine.owlDot
            waitForBot(a) { s -> s.turn == 0 && (s.owl.x to s.owl.y) != owlStart }
            val after = a.stateForTest()!!
            assertEquals("Owl drove and the turn is Fox's again", 0, after.turn)
            assertNotEquals("Owl's car left its start dot", owlStart, after.owl.x to after.owl.y)
            assertTrue("Owl drew at least one dashed line of its own", board.strokeCount >= 2)
            assertTrue(
                "only Fox's line is solid",
                board.strokes().drop(1).all { it.style == InkStyle.DASHED },
            )
        } finally {
            close(c)
        }
    }

    @Test
    fun aSavedRaceComesBackFromContinueWithItsOwnTrack() {
        // A race on the kidney, one Fox move played, then the screen is closed.
        val first = open(withMode = false)
        try {
            val a = first.get()
            card(a, "racetrack.card.kidney")!!.performClick()
            settle(a)
            val board = findBoard(a.window.decorView)!!
            val before = a.stateForTest()!!
            val move = Racetrack.moves(before, 0).first()
            val from = Racetrack.point(before.area, before.fox.x, before.fox.y)
            val to = Racetrack.point(before.area, move.x, move.y)
            stroke(board, from.x, from.y, to.x, to.y)
            frame(a)
            assertEquals("the move went in", 1, a.stateForTest()!!.turn)
        } finally {
            close(first)
        }

        val second = open(withMode = true)
        try {
            val a = second.get()
            assertTrue("a saved race makes the choice page offer Continue", a.showingModePageForTest)
            assertEquals("Continue", a.modeButtonTextForTest())
            a.modeView("modeStart")!!.performClick()
            shadowOf(Looper.getMainLooper()).idle()
            settle(a)
            assertFalse("the choice page is done", a.showingModePageForTest)
            assertFalse("the track page stays out of the way", a.pickingForTest)
            val restored = a.stateForTest()
            assertNotNull("the saved race came back", restored)
            assertEquals("on its own track", RacetrackTracks.kidney, restored!!.track)
            assertEquals("at its own turn", 1, restored.turn)
            assertEquals("with its own line", 1, findBoard(a.window.decorView)!!.strokeCount)
        } finally {
            close(second)
        }
    }

    @Test
    fun newGameOnTheChoicePageAsksForATrackAgain() {
        val first = open(withMode = false)
        try {
            val a = first.get()
            card(a, "racetrack.card.kidney")!!.performClick()
            settle(a)
            val board = findBoard(a.window.decorView)!!
            val before = a.stateForTest()!!
            val move = Racetrack.moves(before, 0).first()
            val from = Racetrack.point(before.area, before.fox.x, before.fox.y)
            val to = Racetrack.point(before.area, move.x, move.y)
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
            assertTrue("a new race asks for its track", a.pickingForTest)
            assertNull("no race exists yet", a.stateForTest())
            card(a, "racetrack.card.oval")!!.performClick()
            settle(a)
            val fresh = a.stateForTest()!!
            assertEquals("the new race runs on the chosen track", RacetrackTracks.oval, fresh.track)
            assertEquals("with Fox to move and no ink", 0, fresh.turn)
            assertEquals(0, findBoard(a.window.decorView)!!.strokeCount)
        } finally {
            close(second)
        }
    }

    // ---------- helpers ----------

    private fun open(withMode: Boolean): ActivityController<RacetrackActivity> {
        val intent = Intent(app, RacetrackActivity::class.java)
        if (withMode) intent.putExtra(BoardGameActivity.EXTRA_MODE_PAGE, true)
        val c = Robolectric.buildActivity(RacetrackActivity::class.java, intent).setup()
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

    private fun waitForBot(a: RacetrackActivity, timeoutMs: Long = 4000, done: (io.github.wdaniel1993.inkduo.games.racetrack.RacetrackState) -> Boolean) {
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

    private fun card(a: Activity, tag: String): View? = findTagged(a.window.decorView, tag)

    private fun findTagged(view: View, tag: String): View? {
        if (view.tag == tag) return view
        if (view is ViewGroup) for (i in 0 until view.childCount) findTagged(view.getChildAt(i), tag)?.let { return it }
        return null
    }
}
