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
 * Sprouts screens in every size and language: the menu with the Sprouts card and the keep-playing
 * banner, "Who is playing?" with its two levels, the dot-count page, the game at its start and
 * after one line each (Fox solid, Owl dashed), and the rule card. The size and language
 * subclasses carry the qualifiers and the output folder.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w992dp-h1323dp-300dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
open class SproutsScreensTest {

    protected val app get() = RuntimeEnvironment.getApplication()
    protected open val outDir: File get() = File("build/screens").apply { mkdirs() }
    protected open val prefix: String get() = "sprouts-"
    protected open val shortPrefix: String get() = ""
    protected open val realWidthDp: Float? = null
    private val pageWidth get() = app.resources.displayMetrics.widthPixels
    private val pageHeight get() = app.resources.displayMetrics.heightPixels

    @Before
    fun clean() {
        val prefs = app.getSharedPreferences("inkduo", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        // The rule card has its own shot below: no first-open card in the way.
        prefs.edit().putBoolean("rules_seen_sprouts", true).putBoolean("example_done_sprouts", true).commit()
        Store(app).clearSession("sprouts")
        Store(app).clearSession("sprouts-owl")
        Store(app).clearSession("squiggle")
        Store(app).clearGallery()
    }

    @Test
    fun sproutsScreensFit() {
        menuScreens()
        gameScreens()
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

    private fun gameScreens() {
        val intent = Intent().setClass(app, SproutsActivity::class.java)
            .putExtra(BoardGameActivity.EXTRA_MODE_PAGE, true)
        val c = Robolectric.buildActivity(SproutsActivity::class.java, intent).setup()
        try {
            val a = c.get()
            settle(a)
            shot("${prefix}choice-two", a)

            clickTag(a, "modeOwl")
            clickTag(a, "modeMedium")
            settle(a)
            shot("${prefix}choice-owl", a)

            clickTag(a, "modeStart")
            settle(a)
            shot("${prefix}dots", a)

            clickTag(a, SproutsActivity.CARD_TAG + ".3")
            settle(a)
            shot("${prefix}start", a)

            // Fox's first line by pen, then Owl's own dashed answer, so the shot shows both.
            val board = findBoard(a.window.decorView)!!
            val s0 = a.stateForTest()!!
            val d0 = s0.dots[0]
            val d1 = s0.dots[1]
            playStroke(a, board, d0.x, d0.y, d1.x, d1.y)
            assertEquals("Fox's line is on the board", 1, board.strokeCount)
            waitForBot(a) { s -> s.moves >= 2 && s.turn == 0 }
            val s1 = a.stateForTest()!!
            assertEquals("Fox and Owl each drew one line", 2, s1.moves)
            assertTrue("Owl's line is on the board too", board.strokeCount >= 2)
            shot("${prefix}game", a)
        } finally {
            c.pause().stop().destroy()
            shadowOf(Looper.getMainLooper()).idle()
            Store(app).clearSession("sprouts")
            Store(app).clearSession("sprouts-owl")
        }
    }

    private fun ruleCard() {
        val intent = Intent().setClass(app, RulesActivity::class.java)
            .putExtra(RulesActivity.EXTRA_GAME, "sprouts")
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
        val issues = LayoutAudit.check(name, activity.window.decorView, realWidthDp = realWidthDp)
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
        val move = MotionEvent.obtain(1000L, 1010L, MotionEvent.ACTION_MOVE, (x0 + x1) / 2f, (y0 + y1) / 2f, 0)
        board.dispatchTouchEvent(move)
        move.recycle()
        val up = MotionEvent.obtain(1000L, 1020L, MotionEvent.ACTION_UP, x1, y1, 0)
        board.dispatchTouchEvent(up)
        up.recycle()
        advance(450)
        settle(activity)
    }

    private fun waitForBot(a: SproutsActivity, timeoutMs: Long = 6000, done: (io.github.wdaniel1993.inkduo.games.sprouts.SproutsState) -> Boolean) {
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
}
