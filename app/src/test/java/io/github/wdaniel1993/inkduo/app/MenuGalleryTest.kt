package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import io.github.wdaniel1993.inkduo.core.data.GalleryPicture
import io.github.wdaniel1993.inkduo.core.data.Session
import io.github.wdaniel1993.inkduo.core.data.Store
import io.github.wdaniel1993.inkduo.core.data.TwoHalvesCodec
import io.github.wdaniel1993.inkduo.core.data.TwoHalvesSnapshot
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.DrawnStroke
import io.github.wdaniel1993.inkduo.core.game.InkStyle
import io.github.wdaniel1993.inkduo.core.game.MoveResult
import io.github.wdaniel1993.inkduo.core.ink.InkPoint
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import io.github.wdaniel1993.inkduo.games.squiggle.Squiggle
import io.github.wdaniel1993.inkduo.games.squiggle.SquiggleCodec
import io.github.wdaniel1993.inkduo.games.squiggle.SquigglePhase
import org.junit.Assert.assertFalse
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

/** The gallery rebuilt on return, and Keep playing from the phase / result with the real player. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w1350dp-h2400dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MenuGalleryTest {

    private val app get() = RuntimeEnvironment.getApplication()

    @Before
    fun setUp() {
        Store(app).clearGallery()
        for (game in listOf("squiggle", "twoHalves", "ticTacToe")) Store(app).clearSession(game)
    }

    @Test
    fun galleryIsRebuiltOnReturnSoDeleteAndRenameShowAtOnce() {
        Store(app).addPicture(
            GalleryPicture(
                810L, "squiggle", "First title", 1_766_700_000_000L, 400f, 400f,
                listOf(DrawnStroke(InkStyle.SOLID, Stroke(listOf(InkPoint(10f, 10f, 1f), InkPoint(200f, 200f, 1f))))),
            ),
        )
        val c = Robolectric.buildActivity(GalleryActivity::class.java).setup()
        try {
            val activity = c.get()
            frame(activity)
            assertTrue("the picture is shown with its title", hasText(activity, "First title"))
            // Renamed elsewhere (the Picture page): coming back must show the new title.
            Store(app).renamePicture(810L, "Second title")
            c.pause()
            c.resume()
            frame(activity)
            assertTrue("the new title shows after returning", hasText(activity, "Second title"))
            assertFalse("the old title is gone", hasText(activity, "First title"))
            // Deleted elsewhere: coming back shows the empty gallery.
            Store(app).deletePicture(810L)
            c.pause()
            c.resume()
            frame(activity)
            assertFalse("no stale picture after Delete", hasText(activity, "Second title"))
            assertTrue("the empty gallery message shows", hasText(activity, activity.getString(io.github.wdaniel1993.inkduo.R.string.gallery_empty)))
        } finally {
            c.pause().stop().destroy()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test
    fun keepPlayingShowsThePlayerToMoveOfADrawingGame() {
        val area = Area(0f, 0f, 600f, 600f)
        val line = Stroke(listOf(InkPoint(100f, 200f, 1f), InkPoint(300f, 260f, 1f)))
        Store(app).saveSession(
            Session("twoHalves", TwoHalvesCodec.encode(TwoHalvesSnapshot("a cat", phase = 1, groups = listOf(listOf(line)), foxGroups = 1, leftLayers = 1))),
        )
        Store(app).recordPlayed("twoHalves")
        val c = Robolectric.buildActivity(MenuActivity::class.java).setup()
        try {
            val activity = c.get()
            frame(activity)
            assertTrue("banner shown", hasText(activity, "Keep playing"))
            assertTrue("the drawing game is named with the player to move", hasText(activity, "Two Halves, Owl to move"))
            c.pause().stop()
        } finally {
            runCatching { c.destroy() }
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test
    fun keepPlayingSkipsAFinishedSquiggle() {
        val area = Area(0f, 0f, 600f, 600f)
        val line = Stroke(listOf(InkPoint(100f, 200f, 1f), InkPoint(500f, 220f, 1f)))
        var s = Squiggle.start(area)
        s = (Squiggle.addSquiggle(s, line) as MoveResult.Accepted).move
        s = (Squiggle.done(s) as MoveResult.Accepted).move
        s = Squiggle.ready(s)
        s = Squiggle.finish(s, "one")
        s = (Squiggle.addSquiggle(s, line) as MoveResult.Accepted).move
        s = (Squiggle.done(s) as MoveResult.Accepted).move
        s = Squiggle.ready(s)
        s = Squiggle.finish(s, "two")
        assertTrue("the seeded session is finished", s.phase == SquigglePhase.DONE)
        Store(app).saveSession(Session("squiggle", SquiggleCodec.encode(s)))
        Store(app).recordPlayed("squiggle")
        // Between the first and the second picture it is NOT finished: one picture only.
        var half = Squiggle.start(area)
        half = (Squiggle.addSquiggle(half, line) as MoveResult.Accepted).move
        half = (Squiggle.done(half) as MoveResult.Accepted).move
        half = Squiggle.ready(half)
        half = Squiggle.finish(half, "one")
        Store(app).saveSession(Session("squiggle", SquiggleCodec.encode(half)))
        val c = Robolectric.buildActivity(MenuActivity::class.java).setup()
        try {
            val activity = c.get()
            frame(activity)
            assertTrue("between the first and the second picture Squiggle is offered", hasText(activity, "Keep playing"))
            assertTrue("with the player to draw the next squiggle", hasText(activity, "Squiggle, Owl to move"))
            // The finished two-picture session is skipped.
            Store(app).saveSession(Session("squiggle", SquiggleCodec.encode(s)))
            c.pause()
            c.resume()
            frame(activity)
            assertFalse("a finished game is not offered", hasText(activity, "Keep playing"))
            c.pause().stop()
        } finally {
            runCatching { c.destroy() }
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    // ---------- helpers ----------

    private fun frame(activity: Activity) {
        val decor = activity.window.decorView
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(1350, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY),
        )
        decor.layout(0, 0, 1350, 2400)
        decor.draw(android.graphics.Canvas(android.graphics.Bitmap.createBitmap(1350, 2400, android.graphics.Bitmap.Config.ARGB_8888)))
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun hasText(activity: Activity, text: String): Boolean {
        fun walk(v: View): Boolean {
            if (v is TextView && v.text.toString().contains(text)) return true
            if (v is ViewGroup) for (i in 0 until v.childCount) if (walk(v.getChildAt(i))) return true
            return false
        }
        return walk(activity.window.decorView)
    }
}
