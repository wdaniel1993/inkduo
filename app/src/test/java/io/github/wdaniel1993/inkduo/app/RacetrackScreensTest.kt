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
import io.github.wdaniel1993.inkduo.core.data.Session
import io.github.wdaniel1993.inkduo.core.data.Store
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.MoveResult
import io.github.wdaniel1993.inkduo.core.ink.InkPoint
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import io.github.wdaniel1993.inkduo.core.game.Pt
import io.github.wdaniel1993.inkduo.games.racetrack.Car
import io.github.wdaniel1993.inkduo.games.racetrack.Racetrack
import io.github.wdaniel1993.inkduo.games.racetrack.RacetrackCodec
import io.github.wdaniel1993.inkduo.games.racetrack.RacetrackMove
import io.github.wdaniel1993.inkduo.games.racetrack.RacetrackState
import io.github.wdaniel1993.inkduo.games.racetrack.RacetrackTracks
import io.github.wdaniel1993.inkduo.games.squiggle.Squiggle
import io.github.wdaniel1993.inkduo.games.squiggle.SquiggleCodec
import org.junit.Assert.assertEquals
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
import org.robolectric.android.controller.ActivityController
import java.io.File
import java.io.FileOutputStream
import java.time.Duration

/**
 * Racetrack screens in every size and language: the menu with the new duel card (four rows, so
 * the compact cards) and the keep-playing banner, the "Who is playing?" page, the track page, the
 * race at its start and after one move each (Fox solid, Owl dashed, the allowed dots marked; the
 * 3 x 3 pad on a phone), the draw-your-own page and the rule card. The size and language
 * subclasses carry the qualifiers and the output folder.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w992dp-h1323dp-300dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
open class RacetrackScreensTest {

    protected val app get() = RuntimeEnvironment.getApplication()
    protected open val outDir: File get() = File("build/screens").apply { mkdirs() }
    protected open val prefix: String get() = "racetrack-"
    protected open val shortPrefix: String get() = ""
    protected open val realWidthDp: Float? = null
    private val pageWidth get() = app.resources.displayMetrics.widthPixels
    private val pageHeight get() = app.resources.displayMetrics.heightPixels

    @Before
    fun clean() {
        val prefs = app.getSharedPreferences("inkduo", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        // The rule card has its own shot below: no first-open card in the way.
        prefs.edit().putBoolean("rules_seen_racetrack", true).putBoolean(RacetrackActivity.KEY_RULES_MOMENTUM_DONE, true).commit()
        Store(app).clearSession("racetrack")
        Store(app).clearSession("racetrack-owl")
        Store(app).clearSession("squiggle")
        Store(app).clearGallery()
    }

    @Test
    fun racetrackRulesTextAndTooFastCrashAreTheNewWording() {
        val german = app.resources.configuration.locales[0].language.startsWith("de")
        val rules = app.getString(R.string.rules_racetrack)
        val expectedRules = if (german) {
            "Dein Auto behält seinen Schwung: Jeder Zug ist wie dein letzter, plus oder minus ein Punkt in jede Richtung. Gib auf den Geraden Gas und brems rechtzeitig vor den Kurven. Bist du zu schnell, hast du einen Unfall und startest wieder aus dem Stand. Fahrt eine Runde in Pfeilrichtung. Wer zuerst im Ziel ist, lässt dem anderen noch einen letzten Zug."
        } else {
            "Your car keeps its momentum: each move is like your last one, give or take one dot in each direction. Speed up on the straights and brake in time for the corners. If you are too fast, you crash and start again from standstill. Race one lap in the direction of the arrow. If you cross the line first, the other player gets one last move."
        }
        assertEquals("the momentum rules text", expectedRules, rules)
        val fast = app.getString(R.string.racetrack_crash_fast, "Fox")
        assertEquals(if (german) "Zu schnell! Fox hat einen Unfall und setzt aus" else "Too fast! Fox crashes and misses a turn", fast)
        assertTrue(app.getString(R.string.racetrack_crash, "Fox").startsWith(if (german) "Unfall!" else "Crash!"))
    }

    @Test
    fun racetrackScreensFit() {
        menuScreens()
        raceScreens()
        padScreens()
        drawPage()
        ruleCard()
    }

    private fun menuName(base: String): String = if (shortPrefix.isEmpty()) base else "$shortPrefix$base"

    private fun menuScreens() {
        open(MenuActivity::class.java).let { c ->
            shadowOf(Looper.getMainLooper()).idle()
            shot(menuName("menu-duel"), c.get())
            c.pause().stop().destroy()
            shadowOf(Looper.getMainLooper()).idle()
        }
        // A real in-progress squiggle for the banner, as the main screenshot test seeds it.
        val area = Area(0f, 0f, 600f, 600f)
        val drawn = Squiggle.addSquiggle(
            Squiggle.start(area),
            Stroke(listOf(InkPoint(60f, 240f, 1f), InkPoint(540f, 320f, 1f))),
        ) as MoveResult.Accepted
        Store(app).saveSession(Session("squiggle", SquiggleCodec.encode(drawn.move)))
        Store(app).recordPlayed("squiggle")
        open(MenuActivity::class.java).let { c ->
            shadowOf(Looper.getMainLooper()).idle()
            shot(menuName("menu-keep-playing"), c.get())
            c.pause().stop().destroy()
            shadowOf(Looper.getMainLooper()).idle()
        }
        Store(app).clearSession("squiggle")
    }

    private fun raceScreens() {
        val intent = Intent().setClass(app, RacetrackActivity::class.java)
            .putExtra(BoardGameActivity.EXTRA_MODE_PAGE, true)
        val c = Robolectric.buildActivity(RacetrackActivity::class.java, intent).setup()
        try {
            val a = c.get()
            settle(a)
            shot("${prefix}choice-two", a)

            clickTag(a, "modeOwl")
            clickTag(a, "modeHard")
            settle(a)
            shot("${prefix}choice-owl", a)

            clickTag(a, "modeTwo")
            clickTag(a, "modeStart")
            settle(a)
            shot("${prefix}tracks", a)

            clickTag(a, RacetrackActivity.CARD_TAG + ".oval")
            settle(a)
            shot("${prefix}start", a)
            shot("${prefix}pad-standstill", a)

            // Fox's first move by pen, then Owl's, so the shot shows both lines and the marked dots.
            // The pair is picked so the position is still live: Fox has a dot to draw to next turn.
            // Both moves go the way the lap runs (the arrow's way), never backwards over the line.
            val board = findBoard(a.window.decorView)!!
            val st0 = a.stateForTest()!!
            val dir = st0.track.startLine.normal
            fun forward(car: Int, from: RacetrackState, to: RacetrackState): Boolean {
                val a0 = from.car(car)
                val b0 = to.car(car)
                return (b0.x - a0.x) * dir.x + (b0.y - a0.y) * dir.y > 0f
            }
            var m0: RacetrackMove? = null
            var m1: RacetrackMove? = null
            outer@ for (f in Racetrack.moves(st0, 0)) {
                val s1 = Racetrack.play(st0, f) ?: continue
                if (s1.turn != 1 || !forward(0, st0, s1)) continue
                for (o in Racetrack.moves(s1, 1)) {
                    val s2 = Racetrack.play(s1, o) ?: continue
                    if (s2.turn == 0 && forward(1, s1, s2) && Racetrack.moves(s2, 0).isNotEmpty()) {
                        m0 = f
                        m1 = o
                        break@outer
                    }
                }
            }
            val foxMove = m0 ?: error("no live two-move opening on the oval")
            val owlMove = m1!!
            val from = Racetrack.point(st0.area, st0.fox.x, st0.fox.y)
            val to = Racetrack.point(st0.area, foxMove.x, foxMove.y)
            playStroke(a, board, from.x, from.y, to.x, to.y)
            assertEquals("Fox's move is on the board", 1, board.strokeCount)

            val st1 = a.stateForTest()!!
            assertEquals("Owl to move after Fox's line", 1, st1.turn)
            val of = Racetrack.point(st1.area, st1.owl.x, st1.owl.y)
            val ot = Racetrack.point(st1.area, owlMove.x, owlMove.y)
            playStroke(a, board, of.x, of.y, ot.x, ot.y)
            assertEquals("Owl's move is on the board too", 2, board.strokeCount)
            assertEquals("it is Fox's turn again with dots to draw to", 0, a.stateForTest()!!.turn)
            shot("${prefix}race", a)
        } finally {
            c.pause().stop().destroy()
            shadowOf(Looper.getMainLooper()).idle()
            Store(app).clearSession("racetrack")
            Store(app).clearSession("racetrack-owl")
            app.getSharedPreferences("inkduo", Context.MODE_PRIVATE).edit().remove("racetrackTrack").commit()
        }
    }

    /** The pad at speed (a 3-right last move) and before a corner where the momentum line leaves the road. */
    private fun padScreens() {
        val intent0 = Intent().setClass(app, RacetrackActivity::class.java)
        val first = Robolectric.buildActivity(RacetrackActivity::class.java, intent0).setup()
        val area = try {
            val a = first.get()
            settle(a)
            clickTag(a, RacetrackActivity.CARD_TAG + ".oval")
            settle(a)
            a.stateForTest()!!.area
        } finally {
            first.pause().stop().destroy()
            shadowOf(Looper.getMainLooper()).idle()
            Store(app).clearSession("racetrack")
        }
        for ((name, corner) in listOf("pad-speed" to false, "pad-corner" to true)) {
            val speeds = if (corner) listOf(3 to 0, 3 to 1, 2 to 1, 4 to 0, 2 to 0, 3 to -1) else listOf(3 to 0)
            var state: RacetrackState? = null
            for (sp in speeds) { state = seededState(area, speed = sp, corner = corner); if (state != null) break }
            val picked = state ?: error("no $name state on the oval")
            Store(app).saveSession(Session("racetrack", RacetrackCodec.encode(picked)))
            val c = Robolectric.buildActivity(RacetrackActivity::class.java, Intent().setClass(app, RacetrackActivity::class.java)).setup()
            try {
                shadowOf(Looper.getMainLooper()).idle()
                settle(c.get())
                shot("${prefix}$name", c.get())
            } finally {
                c.pause().stop().destroy()
                shadowOf(Looper.getMainLooper()).idle()
                Store(app).clearSession("racetrack")
            }
        }
    }

    private fun seededState(area: Area, speed: Pair<Int, Int>, corner: Boolean): RacetrackState? {
        val track = RacetrackTracks.oval
        val owl = track.startLine.owlDot
        for (y in 0..Racetrack.ROWS) for (x in 0..Racetrack.COLS) {
            if (!Racetrack.onTrack(track, Pt(x.toFloat(), y.toFloat()))) continue
            if (x == owl.first && y == owl.second) continue
            val st = RacetrackState(area, track, fox = Car(x, y, dx = speed.first, dy = speed.second), owl = Car(owl.first, owl.second), turn = 0)
            val opts = Racetrack.padOptions(st, 0)
            if (opts.count { it.move != null } < (if (corner) 2 else 5)) continue
            val guide = Racetrack.momentum(st, 0) ?: continue
            if (corner) {
                if (!guide.offRoad) continue
                val len = kotlin.math.hypot((guide.to.x - guide.from.x).toDouble(), (guide.to.y - guide.from.y).toDouble())
                if (len < 2.0) continue
            }
            if (!corner && (guide.offRoad || opts[1].move == null || opts[3].move == null || opts[5].move == null)) continue
            return st
        }
        return null
    }

    private fun drawPage() {
        val intent = Intent().setClass(app, RacetrackDrawActivity::class.java)
        val c = Robolectric.buildActivity(RacetrackDrawActivity::class.java, intent).setup()
        try {
            shadowOf(Looper.getMainLooper()).idle()
            settle(c.get())
            shot("${prefix}draw", c.get())
        } finally {
            c.pause().stop().destroy()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    private fun ruleCard() {
        val intent = Intent().setClass(app, RulesActivity::class.java)
            .putExtra(RulesActivity.EXTRA_GAME, "racetrack")
        val c = Robolectric.buildActivity(RulesActivity::class.java, intent).setup()
        try {
            shadowOf(Looper.getMainLooper()).idle()
            settle(c.get())
            shot("${prefix}rule", c.get())
        } finally {
            c.pause().stop().destroy()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    // ---------- helpers ----------

    private fun shot(name: String, activity: Activity) {
        frame(activity)
        val dm = activity.resources.displayMetrics
        // A short page may lower its pad rows and Undo down to ShortPage.MIN_ROW_DP; taller pages
        // keep the 88 dp floor for every button.
        val minButton = if (ShortPage.isShort(dm.heightPixels / dm.density)) ShortPage.MIN_ROW_DP.toFloat() else 88f
        val issues = LayoutAudit.check(name, activity.window.decorView, realWidthDp = realWidthDp, minButtonDp = minButton)
        assertTrue("$name must fit: $issues", issues.isEmpty())
        val bitmap = Bitmap.createBitmap(pageWidth, pageHeight, Bitmap.Config.ARGB_8888)
        activity.window.decorView.draw(Canvas(bitmap))
        FileOutputStream(File(outDir, "$name.png")).use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, out) }
        bitmap.recycle()
    }

    private fun open(cls: Class<out Activity>): ActivityController<out Activity> {
        val intent = Intent().setClass(app, cls)
        val controller = Robolectric.buildActivity(cls, intent).setup()
        shadowOf(Looper.getMainLooper()).idle()
        frame(controller.get())
        return controller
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

    /** A few layout passes and a drawn frame so a click's new page is laid out and the pen is back on. */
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
        decor.draw(Canvas(Bitmap.createBitmap(pageWidth, pageHeight, Bitmap.Config.ARGB_8888)))
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun advance(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    private fun findBoard(view: View): InkBoardView? {
        if (view is InkBoardView) return view
        if (view is ViewGroup) for (i in 0 until view.childCount) findBoard(view.getChildAt(i))?.let { return it }
        return null
    }

    private fun clickTag(activity: Activity, tag: String) {
        fun walk(v: View): View? {
            if (v.visibility != View.VISIBLE) return null
            if (v.tag == tag) return v
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))?.let { return it }
            return null
        }
        val target = walk(activity.window.decorView)
        assertTrue("view tagged $tag", target != null)
        target!!.performClick()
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
}
