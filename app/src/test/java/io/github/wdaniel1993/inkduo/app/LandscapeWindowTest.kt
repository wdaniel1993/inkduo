package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.View.MeasureSpec
import android.view.ViewGroup
import io.github.wdaniel1993.inkduo.core.data.Store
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
import java.time.Duration

/**
 * A window wider than tall (split screen, a resizable window, or an Android 16+ large screen that
 * ignores the portrait lock) keeps the app's portrait page: a centred 3:4 column laid out as the
 * 600 x 800 dp phone page, paper beside it, nothing cut off, and the pen lands where the ink is.
 */
abstract class LandscapeWindowBase {

    /** The window in px (the tests run at mdpi, so one px is one dp). */
    abstract val windowW: Int
    abstract val windowH: Int

    protected val app get() = RuntimeEnvironment.getApplication()

    /** The centred page's width in px: 600 dp at the density that makes the page 800 dp tall. */
    protected val framePx: Int
        get() = Math.round(InkActivity.BASE_WIDTH_DP * (windowH / InkActivity.PORTRAIT_HEIGHT_DP.toFloat()))

    @Before
    fun setUp() {
        Store(app).clearSession("ticTacToe")
        Store(app).clearSession("racetrack")
        val p = app.getSharedPreferences("inkduo", Context.MODE_PRIVATE).edit()
        for (game in listOf("tictactoe", "racetrack", "squiggle", "whatisit", "bridgeBuilders2", "twoHalves")) {
            p.putBoolean("rules_seen_$game", true)
        }
        p.putBoolean(RacetrackActivity.KEY_RULES_MOMENTUM_DONE, true)
        p.commit()
    }

    @Test
    fun thePageIsACentredPortraitColumnWithPaperBesideIt() {
        val c = openAndSettle(MenuActivity::class.java)
        try {
            val activity = c.get()
            val dm = activity.resources.displayMetrics
            assertEquals("the page counts as 600 dp wide", 600f, dm.widthPixels / dm.density, 1f)
            assertEquals("and 800 dp tall", 800f, dm.heightPixels / dm.density, 1.5f)
            assertEquals("density follows the page width", framePx / 600f, dm.density, 0.01f)
            val content = contentOf(activity)
            assertEquals("page width", framePx, content.width)
            assertEquals("page height is the window's", windowH, content.height)
            assertEquals("centred horizontally", (windowW - framePx) / 2f, content.left.toFloat(), 1.5f)
            assertEquals("the narrow chrome is on", 600f, dm.widthPixels / dm.density, 1f)

            val bitmap = Bitmap.createBitmap(windowW, windowH, Bitmap.Config.ARGB_8888)
            activity.window.decorView.draw(Canvas(bitmap))
            assertEquals("the left strip is paper", Color.WHITE, bitmap.getPixel(1, windowH / 2))
            assertEquals("the right strip is paper", Color.WHITE, bitmap.getPixel(windowW - 2, windowH / 2))
        } finally {
            close(c)
        }
    }

    @Test
    fun everyScreenFitsInThePageWithNothingCutOff() {
        val realWidthDp = framePx.toFloat()
        val screens: List<Class<out Activity>> = listOf(
            MenuActivity::class.java,
            SettingsActivity::class.java,
            RulesListActivity::class.java,
            LicencesActivity::class.java,
            GalleryActivity::class.java,
            TicTacToeActivity::class.java,
            RacetrackActivity::class.java,
            SquiggleActivity::class.java,
            WhatIsItActivity::class.java,
            BridgeActivity::class.java,
        )
        for (cls in screens) {
            val c = openAndSettle(cls)
            try {
                val activity = c.get()
                val name = "landscape-${cls.simpleName}"
                val content = contentOf(activity)
                val root = (content as ViewGroup).getChildAt(0) ?: error("$name has no content")
                assertTrue(
                    "$name: the root stays inside the page [${root.left},${root.right}] in ${content.width}",
                    root.left >= -1 && root.right <= content.width + 1,
                )
                val issues = LayoutAudit.check(name, activity.window.decorView, realWidthDp)
                assertTrue("$name in a ${windowW}x$windowH window:\n" + issues.joinToString("\n"), issues.isEmpty())
            } finally {
                close(c)
            }
        }
    }

    @Test
    fun thePenLandsWhereTheInkIsInTheCentredPage() {
        val c = openAndSettle(TicTacToeActivity::class.java)
        try {
            val activity = c.get()
            val board = findBoard(activity.window.decorView) ?: error("no board")
            val content = contentOf(activity)
            val loc = IntArray(2)
            board.getLocationInWindow(loc)
            assertTrue(
                "the board sits inside the centred page: x=${loc[0]} page=${content.left}..${content.left + content.width}",
                loc[0] >= content.left && loc[0] + board.width <= content.left + content.width,
            )
            assertEquals("the board is centred in the window", windowW / 2f, loc[0] + board.width / 2f, 2f)
            assertTrue("the page is narrower than the window", content.width < windowW)

            // Dispatch in WINDOW coordinates through the decor, as the system does: the framework
            // moves the touch into the board's own coordinates across the centred page's offset.
            val w = board.width.toFloat()
            val h = board.height.toFloat()
            val ox = loc[0].toFloat()
            val oy = loc[1].toFloat()
            strokeOnDecor(activity, ox + w * 0.05f, oy + h * 0.05f, ox + w * 0.25f, oy + h * 0.25f)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(450))
            settle(activity)
            assertEquals("the pen drew Fox's X in that cell", "Your turn:\ndraw an O", activeLine(activity))
        } finally {
            close(c)
        }
    }

    private fun openAndSettle(cls: Class<out Activity>): org.robolectric.android.controller.ActivityController<out Activity> {
        val c = Robolectric.buildActivity(cls).setup()
        shadowOf(Looper.getMainLooper()).idle()
        settle(c.get())
        return c
    }

    private fun close(c: org.robolectric.android.controller.ActivityController<out Activity>) {
        c.pause().stop().destroy()
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun contentOf(activity: Activity): View = activity.findViewById(android.R.id.content)

    /** Lay the whole window out at its real size, draw a frame and let pending runs finish. */
    private fun settle(activity: Activity) {
        val decor = activity.window.decorView
        repeat(4) {
            decor.requestLayout()
            decor.measure(
                MeasureSpec.makeMeasureSpec(windowW, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(windowH, MeasureSpec.EXACTLY),
            )
            decor.layout(0, 0, windowW, windowH)
            shadowOf(Looper.getMainLooper()).idle()
        }
        val bitmap = Bitmap.createBitmap(windowW, windowH, Bitmap.Config.ARGB_8888)
        decor.draw(Canvas(bitmap))
        shadowOf(Looper.getMainLooper()).idle()
    }

    /** A stroke in window coordinates, dispatched at the decor like a finger on the screen. */
    private fun strokeOnDecor(activity: Activity, x0: Float, y0: Float, x1: Float, y1: Float) {
        val decor = activity.window.decorView
        val down = MotionEvent.obtain(1000L, 1000L, MotionEvent.ACTION_DOWN, x0, y0, 0)
        decor.dispatchTouchEvent(down)
        down.recycle()
        val move = MotionEvent.obtain(1000L, 1010L, MotionEvent.ACTION_MOVE, (x0 + x1) / 2, (y0 + y1) / 2, 0)
        decor.dispatchTouchEvent(move)
        move.recycle()
        val up = MotionEvent.obtain(1000L, 1020L, MotionEvent.ACTION_UP, x1, y1, 0)
        decor.dispatchTouchEvent(up)
        up.recycle()
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun findBoard(view: View): InkBoardView? {
        if (view is InkBoardView) return view
        if (view is ViewGroup) for (i in 0 until view.childCount) findBoard(view.getChildAt(i))?.let { return it }
        return null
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

    private fun activeLine(activity: Activity): String = cardViews(activity).first { it.active }.lineText
}

/** A large window: 1280 x 800 dp at 1x. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w1280dp-h800dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LandscapeWindow1280Test : LandscapeWindowBase() {
    override val windowW: Int = 1280
    override val windowH: Int = 800
}

/** The tablet's own width, 750 tall: 992 x 750 dp at 1x (the page scales to 600 x 800 dp). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w992dp-h750dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LandscapeWindow992Test : LandscapeWindowBase() {
    override val windowW: Int = 992
    override val windowH: Int = 750
}
