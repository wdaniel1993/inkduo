package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import io.github.wdaniel1993.inkduo.core.data.Session
import io.github.wdaniel1993.inkduo.games.racetrack.Car
import io.github.wdaniel1993.inkduo.games.racetrack.Racetrack
import io.github.wdaniel1993.inkduo.games.racetrack.RacetrackCodec
import io.github.wdaniel1993.inkduo.games.racetrack.RacetrackMove
import io.github.wdaniel1993.inkduo.games.racetrack.RacetrackNotice
import io.github.wdaniel1993.inkduo.games.racetrack.RacetrackTracks
import io.github.wdaniel1993.inkduo.games.racetrack.RacetrackState
import io.github.wdaniel1993.inkduo.core.data.Store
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
import java.time.Duration

/**
 * The Racetrack screen on a tablet: the track page comes first, a line drawn from the car to a
 * marked dot is the move (lift to play), a line to any other dot is refused with its reason, and
 * Undo takes the move back.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w1080dp-h1440dp-mdpi")
class RacetrackScreenTest {

    private val pageWidth = 1080
    private val pageHeight = 1440
    private val app get() = RuntimeEnvironment.getApplication()

    @Before
    fun setUp() {
        Store(app).clearSession("racetrack")
        app.getSharedPreferences("inkduo", Context.MODE_PRIVATE).edit().remove("racetrackTrack").remove("racetrackDrawn").commit()
    }

    @Test
    fun theTrackPageComesFirstAndAReadyTrackStartsTheRaceOnItsStartDots() {
        val controller = open(RacetrackActivity::class.java)
        try {
            val activity = controller.get()
            assertTrue("the track page is up first", activity.pickingForTest)
            assertNull("no game exists before a track is chosen", activity.stateForTest())
            assertNotNull("the card for the oval", card(activity, "racetrack.card.oval"))

            card(activity, "racetrack.card.oval")!!.performClick()
            settle(activity)
            assertFalse("the page is gone", activity.pickingForTest)
            val state = activity.stateForTest()
            assertNotNull("the race has begun", state)
            assertEquals("the race runs on the oval", RacetrackTracks.oval, state!!.track)
            val line = state.track.startLine
            assertEquals("Fox stands on Fox's start dot", line.foxDot, state.fox.x to state.fox.y)
            assertEquals("Owl stands on Owl's start dot", line.owlDot, state.owl.x to state.owl.y)
        } finally {
            close(controller)
        }
    }

    @Test
    fun aLineFromTheCarToAMarkedDotIsTheMoveAndUndoTakesItBack() {
        val controller = open(RacetrackActivity::class.java)
        try {
            val activity = controller.get()
            card(activity, "racetrack.card.oval")!!.performClick()
            settle(activity)
            val board = findBoard(activity.window.decorView)!!
            val before = activity.stateForTest()!!
            val move = Racetrack.moves(before, 0).first()
            val from = Racetrack.point(before.area, before.fox.x, before.fox.y)
            val to = Racetrack.point(before.area, move.x, move.y)
            playStroke(activity, board, from.x, from.y, to.x, to.y)

            val after = activity.stateForTest()!!
            assertEquals("the turn passes to Owl", 1, after.turn)
            assertEquals("Fox stands on the dot drawn to", move.x to move.y, after.fox.x to after.fox.y)
            assertEquals("the line is kept as ink", 1, board.strokeCount)
            assertEquals("the active card is Owl's and carries the instruction", "Your turn: Draw to a marked dot", cards(activity).first { it.active }.lineText)

            val undo = button(activity, "Undo")!!
            assertTrue("Undo is offered", undo.isEnabled)
            undo.performClick()
            settle(activity)
            val back = activity.stateForTest()!!
            assertEquals("Undo gives the turn back to Fox", 0, back.turn)
            assertEquals(before.fox, back.fox)
            assertEquals("the ink is gone", 0, board.strokeCount)
        } finally {
            close(controller)
        }
    }

    @Test
    fun aLineToADotThatIsNotMarkedIsRefusedWithItsReason() {
        val controller = open(RacetrackActivity::class.java)
        try {
            val activity = controller.get()
            card(activity, "racetrack.card.oval")!!.performClick()
            settle(activity)
            val board = findBoard(activity.window.decorView)!!
            val state = activity.stateForTest()!!
            val from = Racetrack.point(state.area, state.fox.x, state.fox.y)
            // Three cells along the road: on the track, but not one of the dots a first move reaches.
            val to = Racetrack.point(state.area, state.fox.x + 3, state.fox.y)
            playStroke(activity, board, from.x, from.y, to.x, to.y)
            assertEquals("Draw to one of the marked dots", status(activity))
            assertEquals("a refused line is no move", 0, activity.stateForTest()!!.turn)
            assertEquals("and no ink stays", 0, board.strokeCount)
        } finally {
            close(controller)
        }
    }

    @Test
    fun theChosenTrackIsRememberedForTheNextVisit() {
        val first = open(RacetrackActivity::class.java)
        try {
            card(first.get(), "racetrack.card.kidney")!!.performClick()
            settle(first.get())
            assertEquals(RacetrackTracks.kidney, first.get().stateForTest()!!.track)
        } finally {
            close(first)
        }
        val second = open(RacetrackActivity::class.java)
        try {
            val activity = second.get()
            assertTrue("the page still asks first", activity.pickingForTest)
            card(activity, "racetrack.card.kidney")!!.performClick()
            settle(activity)
            assertEquals("the kidney is chosen again", RacetrackTracks.kidney, activity.stateForTest()!!.track)
        } finally {
            close(second)
        }
    }

    @Test
    fun drawYourOwnOpensThePenPage() {
        val controller = open(RacetrackActivity::class.java)
        try {
            val activity = controller.get()
            card(activity, "racetrack.drawOwn")!!.performClick()
            val started = shadowOf(activity).nextStartedActivityForResult
            assertNotNull("the pen page was asked for", started)
            assertEquals(RacetrackDrawActivity::class.java.name, started.intent.component?.className)
        } finally {
            close(controller)
        }
    }

    @Test
    fun aMoveBackwardsOverTheStartLineSaysWrongWay() {
        val controller = open(RacetrackActivity::class.java)
        try {
            val activity = controller.get()
            card(activity, "racetrack.card.oval")!!.performClick()
            settle(activity)
            val board = findBoard(activity.window.decorView)!!
            val before = activity.stateForTest()!!
            val back = Racetrack.moves(before, 0).firstOrNull {
                Racetrack.crossing(before.track, before.fox, Car(it.x, it.y)) < 0
            }
            assertNotNull("a first move backwards over the line is offered", back)
            val from = Racetrack.point(before.area, before.fox.x, before.fox.y)
            val to = Racetrack.point(before.area, back!!.x, back.y)
            playStroke(activity, board, from.x, from.y, to.x, to.y)
            assertEquals("the status line says so", "Wrong way", status(activity))

            // The words stay until the next move is played.
            val after = activity.stateForTest()!!
            val owl = Racetrack.moves(after, 1).firstOrNull { m ->
                Racetrack.crossing(after.track, after.owl, Car(m.x, m.y)) >= 0
            } ?: Racetrack.moves(after, 1).first()
            val of = Racetrack.point(after.area, after.owl.x, after.owl.y)
            val ot = Racetrack.point(after.area, owl.x, owl.y)
            playStroke(activity, board, of.x, of.y, ot.x, ot.y)
            assertTrue("\"Wrong way\" is gone after the next move: ${status(activity)}", status(activity) != "Wrong way")
        } finally {
            close(controller)
        }
    }

    @Test
    fun aCrashSaysInTheStatusLineWhoStopped() {
        // A saved race one move short of a crash: the position is found on the oval with the
        // board's own area, then seeded so the screen restores it.
        val first = open(RacetrackActivity::class.java)
        val area = try {
            card(first.get(), "racetrack.card.oval")!!.performClick()
            settle(first.get())
            first.get().stateForTest()!!.area
        } finally {
            close(first)
        }
        val queue = ArrayDeque<RacetrackState>()
        queue.add(Racetrack.start(area, RacetrackTracks.oval))
        var found: Pair<RacetrackState, RacetrackMove>? = null
        var nodes = 0
        while (queue.isNotEmpty() && nodes < 4000 && found == null) {
            val s = queue.removeFirst()
            nodes++
            for (m in Racetrack.moves(s, s.turn)) {
                val next = Racetrack.play(s, m) ?: continue
                val n = Racetrack.notice(s, next)
                if (n != null && n.kind == RacetrackNotice.Kind.CRASH) {
                    found = s to m
                    break
                }
                if (Racetrack.outcome(next) == null) queue.add(next)
            }
        }
        val (before, move) = found ?: error("no crash reachable on the oval in $nodes positions")
        val crash = Racetrack.notice(before, Racetrack.play(before, move)!!)!!
        val expected = "Crash! ${if (crash.player == 0) "Fox" else "Owl"} stops and misses a turn"
        Store(app).saveSession(Session("racetrack", RacetrackCodec.encode(before)))

        val controller = open(RacetrackActivity::class.java)
        try {
            val activity = controller.get()
            val board = findBoard(activity.window.decorView)!!
            val state = activity.stateForTest()!!
            assertEquals("the seeded race came back on the oval", RacetrackTracks.oval, state.track)
            val car = state.car(state.turn)
            val from = Racetrack.point(state.area, car.x, car.y)
            val to = Racetrack.point(state.area, move.x, move.y)
            playStroke(activity, board, from.x, from.y, to.x, to.y)
            assertEquals("the status line names the car that stopped", expected, status(activity))

            // It stays until the next move is played.
            settle(activity)
            assertEquals("the words stay", expected, status(activity))
            val after = activity.stateForTest()!!
            val next = Racetrack.moves(after, after.turn).firstOrNull { m ->
                Racetrack.notice(after, Racetrack.play(after, m)!!)?.kind != RacetrackNotice.Kind.CRASH
            }
            if (next != null) {
                val c2 = after.car(after.turn)
                val f2 = Racetrack.point(after.area, c2.x, c2.y)
                val t2 = Racetrack.point(after.area, next.x, next.y)
                playStroke(activity, board, f2.x, f2.y, t2.x, t2.y)
                assertTrue("the crash words are gone after the next move: ${status(activity)}", status(activity) != expected)
            }
        } finally {
            close(controller)
            Store(app).clearSession("racetrack")
        }
    }

    // ---------- helpers ----------

    private fun <T : Activity> open(cls: Class<T>): ActivityController<T> {
        val intent = android.content.Intent().setClass(app, cls)
        val controller = Robolectric.buildActivity(cls, intent).setup()
        shadowOf(Looper.getMainLooper()).idle()
        settle(controller.get())
        return controller
    }

    private fun close(controller: ActivityController<*>) {
        controller.pause().stop().destroy()
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun advance(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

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

    private fun playStroke(activity: Activity, board: InkBoardView, x0: Float, y0: Float, x1: Float, y1: Float) {
        val down = MotionEvent.obtain(1000L, 1000L, MotionEvent.ACTION_DOWN, x0, y0, 0)
        board.dispatchTouchEvent(down)
        down.recycle()
        val move = MotionEvent.obtain(1000L, 1010L, MotionEvent.ACTION_MOVE, (x0 + x1) / 2, (y0 + y1) / 2, 0)
        board.dispatchTouchEvent(move)
        move.recycle()
        val up = MotionEvent.obtain(1000L, 1020L, MotionEvent.ACTION_UP, x1, y1, 0)
        board.dispatchTouchEvent(up)
        up.recycle()
        advance(450)
        settle(activity)
    }

    private fun findBoard(view: View): InkBoardView? {
        if (view is InkBoardView) return view
        if (view is ViewGroup) for (i in 0 until view.childCount) findBoard(view.getChildAt(i))?.let { return it }
        return null
    }

    private fun card(activity: Activity, tag: String): View? = findTagged(activity.window.decorView, tag)

    private fun findTagged(view: View, tag: String): View? {
        if (view.tag == tag) return view
        if (view is ViewGroup) for (i in 0 until view.childCount) findTagged(view.getChildAt(i), tag)?.let { return it }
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

    private fun status(activity: Activity): String =
        (findTagged(activity.window.decorView, BoardGameActivity.STATUS_TAG) as? TextView)?.text?.toString() ?: ""

    private fun cards(activity: Activity): List<PlayerCardView> {
        val out = ArrayList<PlayerCardView>()
        fun walk(v: View) {
            if (v is PlayerCardView) out.add(v)
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(activity.window.decorView)
        return out
    }
}

/**
 * Racetrack on a phone: the two player cards give way to a 3 x 3 pad of large buttons; a tap plays
 * the move like drawing it would, and the track still keeps room above the pad.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w360dp-h800dp-480dpi")
class RacetrackPhoneTest {

    private val pageWidth = 1080
    private val pageHeight = 2400
    private val app get() = RuntimeEnvironment.getApplication()

    @Before
    fun setUp() {
        Store(app).clearSession("racetrack")
        app.getSharedPreferences("inkduo", Context.MODE_PRIVATE).edit().remove("racetrackTrack").remove("racetrackDrawn").commit()
        app.getSharedPreferences("inkduo", Context.MODE_PRIVATE).edit().putBoolean("rules_seen_racetrack", true).commit()
    }

    @Test
    fun thePadPlaysAMoveWithAFingerAndTheTrackKeepsRoomAboveIt() {
        val controller = open()
        try {
            val activity = controller.get()
            card(activity, "racetrack.card.oval")!!.performClick()
            settle(activity)
            val pad = activity.padButtonsForTest
            assertEquals("a 3 x 3 pad", 9, pad.size)
            assertTrue("every button is on screen", pad.all { it.visibility == View.VISIBLE })
            val board = findBoard(activity.window.decorView)!!
            val density = activity.resources.displayMetrics.density
            assertTrue("the track keeps room above the pad: ${board.height / density} dp", board.height / density >= 150f)

            val before = activity.stateForTest()!!
            val moves = Racetrack.moves(before, 0)
            assertEquals("one enabled button per allowed dot", moves.size, pad.count { it.isEnabled })
            val move = moves.first { it.x != before.fox.x && it.y == before.fox.y } // one dot sideways
            val index = (move.y - before.fox.y - before.fox.dy + 1) * 3 + (move.x - before.fox.x - before.fox.dx + 1)
            assertTrue("the button for that dot is enabled", pad[index].isEnabled)
            pad[index].performClick()
            settle(activity)

            val after = activity.stateForTest()!!
            assertEquals("the turn passes to Owl", 1, after.turn)
            assertEquals("Fox stands on the dot tapped", move.x to move.y, after.fox.x to after.fox.y)
            assertEquals("the move leaves its line", 1, board.strokeCount)
        } finally {
            close(controller)
        }
    }

    @Test
    fun thePhoneScreenPassesTheLayoutAudit() {
        val controller = open()
        try {
            val activity = controller.get()
            card(activity, "racetrack.card.oval")!!.performClick()
            settle(activity)
            val issues = LayoutAudit.check("racetrack-phone", activity.window.decorView, 360f)
            assertTrue("racetrack on a phone:\n" + issues.joinToString("\n"), issues.isEmpty())
        } finally {
            close(controller)
        }
    }

    private fun open(): ActivityController<RacetrackActivity> {
        val intent = android.content.Intent().setClass(app, RacetrackActivity::class.java)
        val controller = Robolectric.buildActivity(RacetrackActivity::class.java, intent).setup()
        shadowOf(Looper.getMainLooper()).idle()
        settle(controller.get())
        return controller
    }

    private fun close(controller: ActivityController<*>) {
        controller.pause().stop().destroy()
        shadowOf(Looper.getMainLooper()).idle()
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

    private fun findBoard(view: View): InkBoardView? {
        if (view is InkBoardView) return view
        if (view is ViewGroup) for (i in 0 until view.childCount) findBoard(view.getChildAt(i))?.let { return it }
        return null
    }

    private fun card(activity: Activity, tag: String): View? = findTagged(activity.window.decorView, tag)

    private fun findTagged(view: View, tag: String): View? {
        if (view.tag == tag) return view
        if (view is ViewGroup) for (i in 0 until view.childCount) findTagged(view.getChildAt(i), tag)?.let { return it }
        return null
    }
}
