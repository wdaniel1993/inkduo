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
import org.junit.Assert.assertEquals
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
        for (game in listOf("squiggle", "twoHalves", "ticTacToe", "dotsAndBoxes-4", "dotsAndBoxes-6", "dotsAndBoxes", "sinkFleet")) Store(app).clearSession(game)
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
    fun keepPlayingOffersAGrowingMapWithThePlayerToMove() {
        val line = Stroke(listOf(InkPoint(100f, 200f, 1f), InkPoint(300f, 260f, 1f)))
        val closed = Stroke(listOf(InkPoint(60f, 60f, 1f), InkPoint(400f, 60f, 1f), InkPoint(400f, 400f, 1f), InkPoint(60f, 400f, 1f), InkPoint(60f, 60f, 1f)))
        val map = io.github.wdaniel1993.inkduo.core.data.GrowingMapSnapshot(
            coast = listOf(closed),
            places = listOf(
                io.github.wdaniel1993.inkduo.core.data.MapPlace(strokes = listOf(line), rumour = listOf(line)),
                io.github.wdaniel1993.inkduo.core.data.MapPlace(),
            ),
            step = io.github.wdaniel1993.inkduo.core.data.MapStep.PLACE,
            width = 900f,
            height = 1100f,
        )
        Store(app).saveSession(Session("growingMap", io.github.wdaniel1993.inkduo.core.data.GrowingMapCodec.encode(map)))
        Store(app).recordPlayed("growingMap")
        val c = Robolectric.buildActivity(MenuActivity::class.java).setup()
        try {
            val activity = c.get()
            frame(activity)
            assertTrue("banner shown", hasText(activity, "Keep playing"))
            assertTrue("the map is named with the player to move", hasText(activity, "Growing Map, Owl to move"))
            c.pause().stop()
        } finally {
            runCatching { c.destroy() }
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test
    fun keepPlayingOffersSinkTheFleetWithThePlayerToMoveAndNoFleetData() {
        // The banner names the game and whose turn it is, nothing of the hidden fleets.
        val state = io.github.wdaniel1993.inkduo.games.sinkfleet.SinkFleetState(
            area = Area(0f, 0f, 600f, 600f),
            phase = io.github.wdaniel1993.inkduo.games.sinkfleet.SinkPhase.PLACE,
            turn = 0,
            starter = 0,
            fleets = listOf(listOf(io.github.wdaniel1993.inkduo.games.sinkfleet.Ship(listOf(0, 1, 2, 3))), emptyList()),
        )
        Store(app).saveSession(Session("sinkFleet", io.github.wdaniel1993.inkduo.games.sinkfleet.SinkFleetCodec.encode(state)))
        Store(app).recordPlayed("sinkFleet")
        val c = Robolectric.buildActivity(MenuActivity::class.java).setup()
        try {
            val activity = c.get()
            frame(activity)
            assertTrue("banner shown", hasText(activity, "Keep playing"))
            assertTrue("Sink the Fleet is named with the player to move", hasText(activity, "Sink the Fleet, Fox to move"))
            val texts = allTexts(activity.window.decorView)
            assertTrue("nothing of the fleet is written on the menu: $texts", texts.none { it.contains("0, 1, 2") || it.contains("ship") })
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

    @Test
    fun keepPlayingPicksTheMostRecentContinuableGameAndResumesTheQuickDots() {
        val line = Stroke(listOf(InkPoint(100f, 200f, 1f), InkPoint(300f, 260f, 1f)))
        // A finished quick 4x4 Dots session and an older unfinished 6x6: the 6x6 is offered.
        val q4 = io.github.wdaniel1993.inkduo.games.dotsandboxes.DotsAndBoxes.start(
            io.github.wdaniel1993.inkduo.core.game.GameOptions(Area(0f, 0f, 400f, 400f), mapOf("size" to "4")),
        )
        val q6 = io.github.wdaniel1993.inkduo.games.dotsandboxes.DotsAndBoxes.start(
            io.github.wdaniel1993.inkduo.core.game.GameOptions(Area(0f, 0f, 600f, 600f), mapOf("size" to "6")),
        )
        Store(app).saveSession(Session("dotsAndBoxes-4", io.github.wdaniel1993.inkduo.games.dotsandboxes.DotsAndBoxesCodec.encode(q4)))
        Store(app).saveSession(Session("dotsAndBoxes-6", io.github.wdaniel1993.inkduo.games.dotsandboxes.DotsAndBoxesCodec.encode(q6)))
        // The 4x4 session has ink, the 6x6 none: only the 4x4 is continuable.
        Store(app).saveSession(
            Session(
                "dotsAndBoxes-4",
                io.github.wdaniel1993.inkduo.games.dotsandboxes.DotsAndBoxesCodec.encode(q4),
                listOf(DrawnStroke(InkStyle.SOLID, line)),
            ),
        )
        Store(app).recordPlayed("dotsAndBoxes")
        val c = Robolectric.buildActivity(MenuActivity::class.java).setup()
        try {
            val activity = c.get()
            frame(activity)
            assertTrue("the continuable 4x4 is offered", hasText(activity, "Keep playing"))
            assertTrue("with the player to move", hasText(activity, "Dots and Boxes"))
            // Tapping the banner opens the quick 4x4 board.
            fun findKeep(v: View): View? {
                if (v is ViewGroup && v.background != null && v.childCount >= 2) {
                    for (i in 0 until v.childCount) {
                        val child = v.getChildAt(i)
                        if (child is ViewGroup && hasDescendantText(child, "Keep playing")) return v
                    }
                }
                if (v is ViewGroup) for (i in 0 until v.childCount) findKeep(v.getChildAt(i))?.let { return it }
                return null
            }
            val banner = findKeep(activity.window.decorView)
            assertTrue("the banner is a clickable card", banner != null)
            banner!!.performClick()
            shadowOf(Looper.getMainLooper()).idle()
            val started = shadowOf(app).nextStartedActivity
            assertEquals("the quick board opens", DotsAndBoxesActivity::class.java.name, started.component?.className)
            assertTrue("with the quick 4x4 extra", started.getBooleanExtra(DotsAndBoxesActivity.EXTRA_QUICK, false))
            c.pause().stop()
        } finally {
            runCatching { c.destroy() }
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    private fun hasDescendantText(view: View, text: String): Boolean {
        if (view is TextView && view.text.toString().contains(text)) return true
        if (view is ViewGroup) for (i in 0 until view.childCount) if (hasDescendantText(view.getChildAt(i), text)) return true
        return false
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

    private fun allTexts(root: View): List<String> {
        val out = ArrayList<String>()
        fun walk(v: View) {
            if (v is TextView) out.add(v.text?.toString() ?: "")
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(root)
        return out
    }
}
