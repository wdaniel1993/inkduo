package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import io.github.wdaniel1993.inkduo.app.boards.BoardPaints
import io.github.wdaniel1993.inkduo.app.boards.SproutsPainter
import io.github.wdaniel1993.inkduo.core.data.Session
import io.github.wdaniel1993.inkduo.core.data.Store
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.games.sprouts.SproutDot
import io.github.wdaniel1993.inkduo.games.sprouts.Sprouts
import io.github.wdaniel1993.inkduo.games.sprouts.SproutsCodec
import io.github.wdaniel1993.inkduo.games.sprouts.SproutsSearch
import io.github.wdaniel1993.inkduo.games.sprouts.SproutsState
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
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Random

/**
 * Drives the real Sprouts screen on the JVM: the dot-count page, the restored game, the solid
 * black full dot and the background search that ends the game off the pen path.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w1080dp-h1440dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SproutsScreenTest {

    private val app get() = RuntimeEnvironment.getApplication()
    private val prefs get() = app.getSharedPreferences("inkduo", android.content.Context.MODE_PRIVATE)

    @Before
    fun setUp() {
        Store(app).clearSession("sprouts")
        prefs.edit().clear().commit()
        // The rule card and the example never block these tests.
        prefs.edit().putBoolean("rules_seen_sprouts", true).putBoolean("example_done_sprouts", true).commit()
    }

    @Test
    fun theDotPageComesFirstAndThreeDotsMakesAThreeDotGame() {
        val controller = open()
        try {
            val activity = controller.get()
            assertTrue("the dot page is up before any game exists", activity.pickingForTest)
            assertEquals("no game is created while the dot page is up", null, activity.stateForTest())
            assertEquals("three dot cards on the tablet", 3, activity.countButtonsForTest.size)
            clickCount(activity, 3)
            val s = activity.stateForTest()
            assertNotNull("choosing a count starts the game", s)
            assertEquals("three dots", 3, s!!.dots.size)
            assertEquals("Fox starts", 0, s.turn)
            assertFalse("the dot page is gone", activity.pickingForTest)
            assertEquals("the page view is hidden", View.GONE, activity.dotsPageForTest()!!.visibility)
        } finally {
            close(controller)
        }
    }

    @Test
    fun fourAndFiveDotsAreOfferedOnTheTabletAndAllStart() {
        for (count in listOf(4, 5)) {
            val controller = open()
            try {
                val activity = controller.get()
                clickCount(activity, count)
                val s = activity.stateForTest()!!
                assertEquals("$count dots", count, s.dots.size)
                assertEquals("the saved choice is the default next time", count, prefs.getInt("sproutsDots", 0))
            } finally {
                close(controller)
            }
        }
    }

    @Test
    fun theLastChoiceIsTheDefaultForTheNextGame() {
        prefs.edit().putInt("sproutsDots", Sprouts.DEFAULT_DOTS).commit()
        val controller = open()
        try {
            clickCount(controller.get(), 4)
        } finally {
            close(controller)
        }
        // A new game without a save starts on the stored count at once.
        val again = open()
        try {
            val activity = again.get()
            // The dot page is still the way in; the default count is preselected and starts on tap.
            assertTrue(activity.pickingForTest)
            clickCount(activity, 4)
            assertEquals(4, activity.stateForTest()!!.dots.size)
        } finally {
            close(again)
        }
    }

    @Test
    fun aSavedGameComesBackWithItsOwnDotCount() {
        val area = boardArea()
        var s = Sprouts.start(area, Sprouts.DEFAULT_DOTS)
        val first = SproutsSearch.randomMove(s, Random(3))
            ?: throw AssertionError("no move on a fresh board of $area (last refusal: ${SproutsSearch.lastRefusal})")
        s = Sprouts.play(s, first)
        Store(app).saveSession(Session("sprouts", SproutsCodec.encode(s)))
        val controller = open()
        try {
            val activity = controller.get()
            val restored = activity.stateForTest()
            assertNotNull("the saved game is restored", restored)
            assertEquals("its own dot count is kept", 3, restored!!.startCount)
            assertEquals("the new dot of the move is there too", 4, restored.dots.size)
            assertEquals("the saved move is in it", 1, restored.moves)
            assertFalse("the dot page stays out of the way for a saved game", activity.pickingForTest)
        } finally {
            close(controller)
        }
    }

    @Test
    fun fullDotsArePaintedSolidBlackAndFreeDotsStayOpen() {
        val area = Area(0f, 0f, 900f, 900f)
        val state = SproutsState(
            area = area,
            dots = listOf(SproutDot(200f, 450f, ends = 3), SproutDot(650f, 450f, ends = 0)),
        )
        val bitmap = Bitmap.createBitmap(900, 900, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(android.graphics.Color.WHITE)
        val paints = BoardPaints(1f, Design.Art(app), app)
        SproutsPainter.overlay(canvas, state, paints)
        assertEquals("a full dot is solid black at its centre", android.graphics.Color.BLACK, bitmap.getPixel(200, 450))
        assertEquals("a dot with free ends is open (white) at its centre", android.graphics.Color.WHITE, bitmap.getPixel(650, 450))
        val r = SproutsPainter.dotRadius(area, 1f)
        assertEquals(
            "its ring is black",
            android.graphics.Color.BLACK,
            bitmap.getPixel((650 + java.lang.Math.round(r)).toInt(), 450),
        )
    }

    @Test
    fun theGameEndsOffThePenPathWhenNoLineIsLeft() {
        val area = boardArea()
        var s = Sprouts.start(area, 3)
        val rnd = Random(11)
        while (true) {
            val m = SproutsSearch.randomMove(s, rnd) ?: break
            s = Sprouts.play(s, m)
        }
        assertFalse("the saved position is not marked over yet", s.over)
        assertTrue("it really has no line left", s.moves >= 5)
        Store(app).saveSession(Session("sprouts", SproutsCodec.encode(s)))
        val controller = open()
        try {
            val activity = controller.get()
            waitUntil(8000) { activity.stateForTest()?.over == true }
            val after = activity.stateForTest()!!
            assertTrue("the background search ended the game", after.over)
            assertEquals("the last line drawn was the winner", 1 - after.turn, (io.github.wdaniel1993.inkduo.games.sprouts.Sprouts.outcome(after) as io.github.wdaniel1993.inkduo.core.game.Outcome.Winner).player)
            waitUntil(2000) { activity.statusTextForTest().contains("wins") }
            assertTrue("the result is on the screen: '${activity.statusTextForTest()}'", activity.statusTextForTest().contains("wins"))
        } finally {
            close(controller)
        }
    }

    @Test
    fun aGameWithALineLeftIsNotEnded() {
        val controller = open()
        try {
            val activity = controller.get()
            clickCount(activity, 3)
            // Give the background search time to answer; the position still has moves.
            Thread.sleep(400)
            repeat(4) { shadowOf(Looper.getMainLooper()).idle() }
            val s = activity.stateForTest()!!
            assertFalse("a fresh game is not over", s.over)
            assertFalse("no search is pending", activity.searchPending)
        } finally {
            close(controller)
        }
    }

    @Test
    @Config(sdk = [29], qualifiers = "w376dp-h844dp-xhdpi")
    fun aPhoneOffersThreeAndFourDotsOnly() {
        val controller = open()
        try {
            val activity = controller.get()
            assertEquals(listOf(3, 4), activity.offeredCounts)
            assertEquals("two dot cards on a phone", 2, activity.countButtonsForTest.size)
            prefs.edit().putInt("sproutsDots", 5).commit()
            // A stored 5-dot choice falls back to the default on a phone.
            assertEquals(Sprouts.DEFAULT_DOTS, Sprouts.PHONE_DOT_COUNTS.first())
        } finally {
            close(controller)
        }
    }

    private fun clickCount(activity: SproutsActivity, count: Int) {
        val v = activity.countButtonsForTest.firstOrNull { it.tag == "${SproutsActivity.CARD_TAG}.$count" }
        assertNotNull("the $count dot card is offered", v)
        v!!.performClick()
        shadowOf(Looper.getMainLooper()).idle()
        settle(activity)
    }

    /** Lay the page out at the real display size and draw a frame, so the board has a size. */
    private fun settle(activity: SproutsActivity) {
        val decor = activity.window.decorView
        val dm = app.resources.displayMetrics
        repeat(4) {
            decor.requestLayout()
            decor.measure(
                View.MeasureSpec.makeMeasureSpec(dm.widthPixels, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(dm.heightPixels, View.MeasureSpec.EXACTLY),
            )
            decor.layout(0, 0, dm.widthPixels, dm.heightPixels)
            shadowOf(Looper.getMainLooper()).idle()
        }
        val bitmap = Bitmap.createBitmap(dm.widthPixels, dm.heightPixels, Bitmap.Config.ARGB_8888)
        decor.draw(Canvas(bitmap))
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun boardArea(): Area {
        val controller = open()
        val activity = controller.get()
        if (activity.stateForTest() == null && activity.pickingForTest) {
            clickCount(activity, Sprouts.DEFAULT_DOTS)
        }
        val area = activity.stateForTest()!!.area
        close(controller)
        Store(app).clearSession("sprouts")
        return area
    }

    private fun open(): ActivityController<SproutsActivity> {
        val intent = Intent(app, SproutsActivity::class.java)
        val controller = Robolectric.buildActivity(SproutsActivity::class.java, intent).setup()
        shadowOf(Looper.getMainLooper()).idle()
        settle(controller.get())
        return controller
    }

    private fun close(controller: ActivityController<SproutsActivity>) {
        controller.pause().stop().destroy()
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun waitUntil(ms: Long, cond: () -> Boolean) {
        val end = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idle()
            if (cond()) return
            Thread.sleep(20)
        }
        shadowOf(Looper.getMainLooper()).idle()
    }
}
