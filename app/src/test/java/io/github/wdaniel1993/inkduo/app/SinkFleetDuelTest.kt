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
import io.github.wdaniel1993.inkduo.games.sinkfleet.SinkFleetGeometry
import io.github.wdaniel1993.inkduo.games.sinkfleet.SinkFleetState
import io.github.wdaniel1993.inkduo.games.sinkfleet.SinkPhase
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
 * Sink the Fleet as a full duel on the tablet: the menu card opens "Who is playing?" first, two
 * players get a handover page before each placement and before each turn (the page hides both
 * seas), the results of a turn stay until Done, Undo ends at every handover and at the results,
 * and against Owl there is no handover — Owl places its fleet unseen and shoots from its own
 * view only.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w992dp-h1323dp-300dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SinkFleetDuelTest {

    private val app get() = RuntimeEnvironment.getApplication()
    private val prefs get() = app.getSharedPreferences("inkduo", Context.MODE_PRIVATE)
    private val w get() = app.resources.displayMetrics.widthPixels
    private val h get() = app.resources.displayMetrics.heightPixels

    // Deterministic fleets that never touch: Fox on rows 0, 2, 4, 6; Owl on rows 1, 3, 5, 7.
    private val foxFleet = listOf(listOf(0, 1, 2, 3), listOf(16, 17, 18), listOf(32, 33, 34), listOf(48, 49))
    private val owlFleet = listOf(listOf(9, 10, 11, 12), listOf(25, 26, 27), listOf(41, 42, 43), listOf(57, 58))

    @Before
    fun clean() {
        prefs.edit().clear().commit()
        prefs.edit().putBoolean("rules_seen_sinkFleet", true).putBoolean("example_done_sinkFleet", true).commit()
        Store(app).clearSession("sinkFleet")
        Store(app).clearSession("sinkFleet-owl")
    }

    @Test
    fun theMenuCardOpensSinkFleetAtTheChoicePage() {
        val c = Robolectric.buildActivity(MenuActivity::class.java).setup()
        try {
            val a = c.get()
            frame(a)
            val art = findArt(a.window.decorView, R.string.title_sinkfleet)
            assertNotNull("the Duel tab shows a Sink the Fleet card", art)
            (art!!.parent as View).performClick()
            shadowOf(Looper.getMainLooper()).idle()
            val started = shadowOf(app).nextStartedActivity
            assertEquals("the card opens the Sink the Fleet screen", SinkFleetActivity::class.java.name, started.component?.className)
            assertTrue("and it opens the choice page first", started.getBooleanExtra(BoardGameActivity.EXTRA_MODE_PAGE, false))
        } finally {
            c.pause().stop().destroy()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test
    fun twoPlayersGetAHandoverBeforeEachPlacementAndBeforeEachTurn() {
        val c = open(withMode = true)
        try {
            val a = c.get()
            startTwoPlayers(a)
            assertTrue("the choice page is done", !a.showingModePageForTest)
            assertEquals("its own two-player save key", "sinkFleet", a.activeSessionKeyForTest)
            assertEquals("its own two-player score key", "sinkFleet", a.activeScoreKeyForTest)
            assertTrue("a fresh two-player game hides both seas behind the handover page", a.handoverUpForTest)
            val (title, line) = a.handoverTextForTest()!!
            assertTrue("the page names Fox: $title", title.contains(Ui.playerName(a, 0)))
            assertTrue("and says what to do: $line", line.contains("No peeking"))
            assertTrue("no system screenshot or app-switcher picture of the fleets", SinkFleetActivity.isSecure(a.window))

            ready(a)
            assertFalse("I'm ready closes the page", a.handoverUpForTest)
            assertEquals("Fox places first", SinkPhase.PLACE, a.stateForTest()!!.phase)
            assertEquals("the action is Place them for me", a.getString(R.string.sinkfleet_place_for_me), a.actionLabelForTest())

            placeFleet(a, foxFleet)
            assertEquals("the fleet is complete", 4, a.stateForTest()!!.fleets[0].size)
            assertEquals("then the same button is Ready", a.getString(R.string.sinkfleet_ready), a.actionLabelForTest())
            clickAction(a)
            settle(a)
            assertTrue("Owl gets the page before placing", a.handoverUpForTest)
            assertTrue("with Owl's name", a.handoverTextForTest()!!.first.contains(Ui.playerName(a, 1)))
            assertEquals("Owl places next", 1, a.stateForTest()!!.turn)

            ready(a)
            placeFleet(a, owlFleet)
            clickAction(a)
            settle(a)
            assertTrue("Fox shoots first: the page comes back", a.handoverUpForTest)
            assertEquals(SinkPhase.SHOOT, a.stateForTest()!!.phase)
            assertEquals("Fox starts", 0, a.stateForTest()!!.turn)
            assertTrue("the page says to shoot", a.handoverTextForTest()!!.second.contains("No peeking"))

            ready(a)
            assertEquals("no action while shooting", "", a.actionLabelForTest())

            // Fox's turn: three shots. After the third the results stay until Done.
            shootAt(a, 0, 25)
            assertEquals("two pending", 2, a.stateForTest()!!.pending.size)
            assertTrue("Undo still works inside the turn", a.undoEnabledForTest())
            shootAt(a, 57)
            assertEquals("the results show after the third shot", SinkPhase.RESULTS, a.stateForTest()!!.phase)
            assertEquals(a.getString(R.string.sinkfleet_done), a.actionLabelForTest())
            assertFalse("no Undo once the results show", a.undoEnabledForTest())
            assertFalse("no handover for the shooter's own results", a.handoverUpForTest)

            clickAction(a)
            settle(a)
            assertTrue("Done passes the tablet: a handover for Owl", a.handoverUpForTest)
            assertEquals("Owl shoots now", 1, a.stateForTest()!!.turn)
            assertTrue("and the undo steps of Fox's turn are gone", !a.undoEnabledForTest())
        } finally {
            close(c)
        }
    }

    @Test
    fun pauseHidesBothSeasAndReopeningAsksWhoHoldsTheTablet() {
        val first = open(withMode = true)
        try {
            val a = first.get()
            startTwoPlayers(a)
            ready(a)
            placeLine(a, foxFleet[0])
            assertEquals("one ship placed", 1, a.stateForTest()!!.fleets[0].size)

            // Going away mid-turn: the handover page covers both seas (the app switcher too).
            first.pause()
            shadowOf(Looper.getMainLooper()).idle()
            assertTrue("leaving the app puts the handover page up", a.handoverUpForTest)
        } finally {
            close(first)
        }

        val second = open(withMode = true)
        try {
            val a = second.get()
            assertTrue("a saved game makes the choice page offer Continue", a.showingModePageForTest)
            assertEquals("Continue", a.modeButtonTextForTest())
            click(a, "modeStart")
            settle(a)
            val restored = a.stateForTest()
            assertNotNull("the saved game came back", restored)
            assertEquals("with its ship", 1, restored!!.fleets[0].size)
            assertEquals("on its own board", true, restored.area.isCloseTo(area(a)))
            assertTrue("but the seas wait behind the handover page", a.handoverUpForTest)
            ready(a)
            assertFalse("I'm ready shows them again", a.handoverUpForTest)
            assertEquals("at the same ship", 1, a.stateForTest()!!.fleets[0].size)
        } finally {
            close(second)
        }
    }

    @Test
    fun undoNeverCrossesThePlacementHandover() {
        val c = open(withMode = true)
        try {
            val a = c.get()
            startTwoPlayers(a)
            ready(a)
            placeFleet(a, foxFleet)
            assertTrue("Undo is offered while Fox places", a.undoEnabledForTest())
            clickAction(a) // Ready: Owl places next
            settle(a)
            assertTrue("Owl gets the page", a.handoverUpForTest)
            ready(a)
            assertFalse("Owl cannot undo Fox's ships across the handover", a.undoEnabledForTest())
            assertEquals("Fox's fleet is intact", foxFleet, a.stateForTest()!!.fleets[0].map { it.cells })
            assertEquals("and it is Owl's placement now", 1, a.stateForTest()!!.turn)
        } finally {
            close(c)
        }
    }

    @Test
    fun undoStopsAtTheEndOfAPlacementAndTakesBackTheLastShipBefore() {
        val c = open(withMode = true)
        try {
            val a = c.get()
            startTwoPlayers(a)
            ready(a)
            placeLine(a, foxFleet[0])
            placeLine(a, foxFleet[1])
            assertEquals(2, a.stateForTest()!!.fleets[0].size)
            assertTrue("Undo is offered while placing", a.undoEnabledForTest())
            val undo = findButton(a.window.decorView) { it.text?.toString() == a.getString(R.string.button_undo) && it.visibility == View.VISIBLE }
            assertNotNull("the Undo button is on the screen", undo)
            undo!!.performClick()
            shadowOf(Looper.getMainLooper()).idle()
            settle(a)
            val after = a.stateForTest()!!.fleets[0]
            assertEquals("Undo takes back the last ship", 1, after.size)
            assertEquals("the first ship stays", foxFleet[0], after[0].cells)
        } finally {
            close(c)
        }
    }

    @Test
    fun owlPlacesItsFleetUnseenAndShootsWithoutAHandoverPage() {
        val c = open(withMode = true)
        try {
            val a = c.get()
            click(a, "modeOwl")
            click(a, "modeMedium")
            shadowOf(Looper.getMainLooper()).idle()
            click(a, "modeStart")
            settle(a)
            assertTrue("against Owl there is no handover page", !a.handoverUpForTest)
            assertEquals("its own save key", "sinkFleet-owl", a.activeSessionKeyForTest)
            assertEquals("its own score key", "sinkFleet-owl", a.activeScoreKeyForTest)
            assertTrue("Owl plays second", a.owlModeForTest)
            assertEquals(BotLevel.MEDIUM, a.owlLevelForTest)

            // Fox places the fleet; Ready places Owl's fleet unseen and the shooting starts.
            assertEquals(SinkPhase.PLACE, a.stateForTest()!!.phase)
            clickAction(a) // Place them for me
            settle(a)
            assertTrue("the fleet is complete and unseen to nobody: it is Fox's own", a.stateForTest()!!.fleets[0].size == 4)
            assertEquals(a.getString(R.string.sinkfleet_ready), a.actionLabelForTest())
            clickAction(a)
            settle(a)
            val s = a.stateForTest()!!
            assertEquals("shooting starts", SinkPhase.SHOOT, s.phase)
            assertEquals("Owl's fleet was placed for it", 4, s.fleets[1].size)
            assertEquals("Fox starts the shooting", 0, s.turn)
            assertFalse("no handover for Owl's fleet", a.handoverUpForTest)

            // Fox shoots three; Done starts Owl's turn and the bot answers without any page.
            shootAt(a, 0, 1)
            shootAt(a, 2)
            assertEquals(SinkPhase.RESULTS, a.stateForTest()!!.phase)
            clickAction(a)
            settle(a)
            waitForBot(a) { it.phase == SinkPhase.RESULTS && it.turn == 1 && it.shots[0].size >= 3 }
            assertFalse("still no handover page", a.handoverUpForTest)
            val afterOwl = a.stateForTest()!!
            assertEquals("Owl fired its three shots", 3, afterOwl.shots[0].size)
            assertEquals("the human closes Owl's turn", a.getString(R.string.sinkfleet_done), a.actionLabelForTest())
            clickAction(a)
            settle(a)
            assertEquals("Fox shoots again", 0, a.stateForTest()!!.turn)
            assertEquals(SinkPhase.SHOOT, a.stateForTest()!!.phase)
        } finally {
            close(c)
        }
    }

    // ---------- helpers ----------

    private fun open(withMode: Boolean): ActivityController<SinkFleetActivity> {
        val intent = Intent(app, SinkFleetActivity::class.java)
        if (withMode) intent.putExtra(BoardGameActivity.EXTRA_MODE_PAGE, true)
        val c = Robolectric.buildActivity(SinkFleetActivity::class.java, intent).setup()
        shadowOf(Looper.getMainLooper()).idle()
        frame(c.get())
        return c
    }

    private fun startTwoPlayers(a: SinkFleetActivity) {
        click(a, "modeTwo")
        shadowOf(Looper.getMainLooper()).idle()
        click(a, "modeStart")
        settle(a)
    }

    private fun click(a: SinkFleetActivity, tag: String) {
        val v = a.modeView(tag)
        assertNotNull("the choice page has $tag", v)
        v!!.performClick()
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun clickAction(a: SinkFleetActivity) {
        val label = a.actionLabelForTest()
        assertTrue("there is an action to tap", label.isNotEmpty())
        val b = findButton(a.window.decorView) { it.contentDescription?.toString() == label && it.visibility == View.VISIBLE }
        assertNotNull("the action button '$label' is on the screen", b)
        b!!.performClick()
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun ready(a: SinkFleetActivity) {
        val page = a.handoverViewForTest()
        assertNotNull("the screen has a handover page", page)
        page!!.readyButtonForTest().performClick()
        settle(a)
    }

    private fun area(a: Activity): io.github.wdaniel1993.inkduo.core.game.Area {
        val board = findBoard(a.window.decorView) ?: return io.github.wdaniel1993.inkduo.core.game.Area(0f, 0f, 0f, 0f)
        return io.github.wdaniel1993.inkduo.core.game.Area(0f, 0f, board.width.toFloat(), board.height.toFloat())
    }

    private fun placeLine(a: SinkFleetActivity, cells: List<Int>) {
        val s = a.stateForTest()!!
        val sea = SinkFleetGeometry.seas(s.area).big
        val from = SinkFleetGeometry.cellCenter(sea, cells.first())
        val to = SinkFleetGeometry.cellCenter(sea, cells.last())
        val board = findBoard(a.window.decorView)!!
        stroke(board, from.x, from.y, to.x, to.y)
        settle(a)
    }

    private fun placeFleet(a: SinkFleetActivity, fleet: List<List<Int>>) {
        for (ship in fleet) placeLine(a, ship)
    }

    private fun shootAt(a: SinkFleetActivity, vararg cells: Int) {
        val board = findBoard(a.window.decorView)!!
        for (cell in cells) {
            val s = a.stateForTest()!!
            val sea = SinkFleetGeometry.seas(s.area).big
            val c = SinkFleetGeometry.cellCenter(sea, cell)
            val r = SinkFleetGeometry.cellSize(sea) * 0.28f
            stroke(board, c.x - r, c.y - r, c.x + r, c.y + r)
            settle(a)
        }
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

    private fun waitForBot(a: SinkFleetActivity, timeoutMs: Long = 6000, done: (SinkFleetState) -> Boolean) {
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

    private fun findButton(view: View, match: (android.widget.Button) -> Boolean): android.widget.Button? {
        if (view is android.widget.Button && match(view)) return view
        if (view is ViewGroup) for (i in 0 until view.childCount) findButton(view.getChildAt(i), match)?.let { return it }
        return null
    }
}
