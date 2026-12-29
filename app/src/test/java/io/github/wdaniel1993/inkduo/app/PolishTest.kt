package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.content.DialogInterface
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import io.github.wdaniel1993.inkduo.R
import io.github.wdaniel1993.inkduo.core.data.GalleryPicture
import io.github.wdaniel1993.inkduo.core.data.Session
import io.github.wdaniel1993.inkduo.core.data.Store
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.DrawnStroke
import io.github.wdaniel1993.inkduo.core.game.GameOptions
import io.github.wdaniel1993.inkduo.games.tictactoe.Cell
import io.github.wdaniel1993.inkduo.games.tictactoe.TicTacToe
import io.github.wdaniel1993.inkduo.games.tictactoe.TicTacToeCodec
import io.github.wdaniel1993.inkduo.games.tictactoe.TicTacToeState
import io.github.wdaniel1993.inkduo.core.game.InkStyle
import io.github.wdaniel1993.inkduo.core.ink.InkPoint
import io.github.wdaniel1993.inkduo.core.ink.Stroke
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
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowAlertDialog

/** Back to drawing on the Monster handover, picture rename/delete, and the Keep playing banner. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w1080dp-h1440dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PolishTest {

    private val pageWidth = 1080
    private val pageHeight = 1440
    private val app get() = RuntimeEnvironment.getApplication()

    @Before
    fun setUp() {
        Store(app).clearGallery()
        for (game in listOf("foldedMonster", "squiggle", "ticTacToe")) Store(app).clearSession(game)
    }

    @Test
    fun monsterHandoverOffersBackToDrawingAndThePartBecomesCurrentAgain() {
        val controller = Robolectric.buildActivity(MonsterActivity::class.java).setup()
        try {
            val activity = controller.get()
            frame(activity)
            val board = board(activity)
            stroke(board, board.width * 0.4f, board.height * 0.08f, board.width * 0.6f, board.height * 0.15f)
            frame(activity)
            button(activity, "Done")!!.performClick()
            frame(activity)
            val back = button(activity, "Back to drawing")
            assertNotNull("the Monster handover offers Back to drawing", back)
            assertEquals(View.VISIBLE, back!!.visibility)
            back.performClick()
            frame(activity)
            assertEquals("the head line is the current turn again", 1, board.strokeCount)
            assertTrue("still drawing: Done and Undo are there", button(activity, "Done") != null && button(activity, "Undo") != null)
            // Carry on: a second line in the head zone and Done commits both.
            stroke(board, board.width * 0.45f, board.height * 0.1f, board.width * 0.55f, board.height * 0.12f)
            frame(activity)
            assertEquals(2, board.strokeCount)
            button(activity, "Done")!!.performClick()
            frame(activity)
            assertNotNull("the handover comes back after Done", button(activity, "I'm ready"))
            controller.pause().stop()
        } finally {
            runCatching { controller.destroy() }
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test
    fun picturePageRenamesAndDeletesWithConfirmation() {
        val picture = GalleryPicture(
            700L, "squiggle", "Old title", 1_766_700_000_000L, 600f, 600f,
            listOf(DrawnStroke(InkStyle.SOLID, Stroke(listOf(InkPoint(50f, 50f, 1f), InkPoint(300f, 300f, 1f))))),
        )
        Store(app).addPicture(picture)
        val intent = android.content.Intent(app, PictureActivity::class.java).putExtra(PictureActivity.EXTRA_ID, 700L)
        val controller = Robolectric.buildActivity(PictureActivity::class.java, intent).setup()
        try {
            val activity = controller.get()
            frame(activity)
            button(activity, "Rename")!!.performClick()
            shadowOf(Looper.getMainLooper()).idle()
            val renameDialog = ShadowAlertDialog.getLatestAlertDialog()
            assertNotNull("Rename opens a dialog", renameDialog)
            val input = findEditText(renameDialog!!.window!!.decorView)
            assertNotNull("with a pre-filled title", input)
            assertEquals("Old title", input!!.text.toString())
            input.setText("A new title")
            renameDialog.getButton(DialogInterface.BUTTON_POSITIVE).performClick()
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals("the gallery has the new title", "A new title", Store(app).loadGallery().single().title)
            assertTrue("the header shows the new title", hasText(activity, "A new title"))
            button(activity, "Delete")!!.performClick()
            shadowOf(Looper.getMainLooper()).idle()
            val confirm = ShadowAlertDialog.getLatestAlertDialog()
            assertNotNull("Delete asks for confirmation", confirm)
            confirm!!.getButton(DialogInterface.BUTTON_NEGATIVE).performClick()
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals("Cancel keeps the picture", 1, Store(app).loadGallery().size)
            button(activity, "Delete")!!.performClick()
            shadowOf(Looper.getMainLooper()).idle()
            ShadowAlertDialog.getLatestAlertDialog()!!.getButton(DialogInterface.BUTTON_POSITIVE).performClick()
            shadowOf(Looper.getMainLooper()).idle()
            assertTrue("Delete removes the picture", Store(app).loadGallery().isEmpty())
            assertTrue("and closes the page", activity.isFinishing)
        } finally {
            runCatching { controller.destroy() }
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test
    fun keepPlayingShowsTheMostRecentlyPlayedGameAndRefreshesOnReturn() {
        // A real saved Squiggle position (the line drawn, no Done yet).
        val squiggle = Robolectric.buildActivity(SquiggleActivity::class.java).setup()
        val sq = squiggle.get()
        frame(sq)
        val sb = board(sq)
        stroke(sb, sb.width * 0.15f, sb.height * 0.4f, sb.width * 0.65f, sb.height * 0.45f)
        frame(sq)
        squiggle.pause().stop().destroy()
        shadowOf(Looper.getMainLooper()).idle()
        Store(app).recordPlayed("squiggle")

        val menu = Robolectric.buildActivity(MenuActivity::class.java).setup()
        try {
            val activity = menu.get()
            frame(activity)
            assertTrue("Keep playing is shown for the saved squiggle", hasText(activity, "Keep playing"))
            assertTrue("with the game's name", hasText(activity, "Squiggle"))
            // The game is finished (session cleared): returning to the menu refreshes the banner away.
            Store(app).clearSession("squiggle")
            menu.pause()
            menu.resume()
            frame(activity)
            assertFalse("the banner is gone when nothing is left to continue", hasText(activity, "Keep playing"))
            menu.pause().stop()
        } finally {
            runCatching { menu.destroy() }
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    /**
     * Delta review finding 4: the banner's title line and token come from the continuable game
     * the banner opens — a newer FINISHED Owl save must not blank its "to move" line.
     */
    @Test
    fun keepPlayingBannerReadsTheContinuableGameNotANewerFinishedOne() {
        Store(app).clearSession("ticTacToe")
        Store(app).clearSession("ticTacToe-owl")
        // The board area the screen really uses, so the saved game restores on this device size.
        val probe = Robolectric.buildActivity(TicTacToeActivity::class.java).setup()
        frame(probe.get())
        val area = (probe.get().stateForTest() as TicTacToeState).area
        probe.pause().stop().destroy()
        shadowOf(Looper.getMainLooper()).idle()
        val line = Stroke(listOf(InkPoint(100f, 100f, 1f), InkPoint(200f, 200f, 1f)))
        // An unfinished two-player game (with ink, so it is continuable) ...
        var two = TicTacToe.start(GameOptions(area))
        two = TicTacToe.play(two, Cell(0, 0))
        Store(app).saveSession(Session("ticTacToe", TicTacToeCodec.encode(two), listOf(DrawnStroke(InkStyle.SOLID, line))))
        Thread.sleep(30)
        // ... and a NEWER, finished Owl game.
        var owl = TicTacToe.start(GameOptions(area, mapOf("starter" to "0")))
        for ((r, c) in listOf(0 to 0, 1 to 0, 0 to 1, 1 to 1, 0 to 2)) owl = TicTacToe.play(owl, Cell(r, c))
        Store(app).saveSession(Session("ticTacToe-owl", TicTacToeCodec.encode(owl), level = "MEDIUM"))
        var started: android.content.Intent? = null
        val menu = Robolectric.buildActivity(MenuActivity::class.java).setup()
        try {
            val activity = menu.get()
            frame(activity)
            assertTrue("the unfinished two-player game is offered", hasText(activity, "Keep playing"))
            val expected = activity.getString(R.string.keep_playing_turn, activity.getString(R.string.title_tictactoe), "Owl")
            assertTrue("the banner names the player to move in the continuable game ($expected)", hasText(activity, expected))
            val banner = findKeep(activity.window.decorView)
            assertNotNull("the banner is clickable", banner)
            banner!!.performClick()
            shadowOf(Looper.getMainLooper()).idle()
            started = shadowOf(app).nextStartedActivity
            assertEquals("the banner opens Tic Tac Toe", TicTacToeActivity::class.java.name, started?.component?.className)
            assertEquals("the banner's chosen mode is carried to the game", "two", started?.getStringExtra(BoardGameActivity.EXTRA_FORCE_MODE))
        } finally {
            runCatching { menu.pause().stop().destroy() }
            shadowOf(Looper.getMainLooper()).idle()
        }
        // Following the banner's intent resumes the two-player game, not the newer finished Owl save.
        val resumed = Robolectric.buildActivity(TicTacToeActivity::class.java, started!!).setup()
        try {
            frame(resumed.get())
            val a = resumed.get()
            assertFalse("the banner forces two players even though Owl is newer", a.owlModeForTest)
            assertFalse("no choice page on resume", a.showingModePageForTest)
            val st = a.stateForTest() as TicTacToeState
            assertEquals("the unfinished two-player move is resumed", 0, st.cells[0])
            assertEquals("with Owl to move as saved", 1, st.turn)
            resumed.pause().stop()
        } finally {
            runCatching { resumed.destroy() }
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    // ---------- helpers ----------

    private fun frame(activity: Activity) {
        val decor = activity.window.decorView
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(pageWidth, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(pageHeight, View.MeasureSpec.EXACTLY),
        )
        decor.layout(0, 0, pageWidth, pageHeight)
        decor.draw(android.graphics.Canvas(android.graphics.Bitmap.createBitmap(pageWidth, pageHeight, android.graphics.Bitmap.Config.ARGB_8888)))
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun board(activity: Activity): InkBoardView {
        fun walk(v: View): InkBoardView? {
            if (v is InkBoardView) return v
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))?.let { return it }
            return null
        }
        return walk(activity.window.decorView)!!
    }

    private fun button(activity: Activity, text: String): Button? {
        fun walk(v: View): Button? {
            if (v is Button && (v.text.toString() == text || v.contentDescription?.toString() == text)) return v
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))?.let { return it }
            return null
        }
        return walk(activity.window.decorView)
    }

    private fun hasText(activity: Activity, text: String): Boolean {
        fun walk(v: View): Boolean {
            if (v is TextView && v.text.toString().contains(text)) return true
            if (v is ViewGroup) for (i in 0 until v.childCount) if (walk(v.getChildAt(i))) return true
            return false
        }
        return walk(activity.window.decorView)
    }

    private fun hasDescendantText(view: View, text: String): Boolean {
        if (view is TextView && view.text.toString().contains(text)) return true
        if (view is ViewGroup) for (i in 0 until view.childCount) if (hasDescendantText(view.getChildAt(i), text)) return true
        return false
    }

    private fun findKeep(v: View): View? {
        if (v is ViewGroup && v.background != null && v.childCount >= 2) {
            for (i in 0 until v.childCount) {
                val child = v.getChildAt(i)
                if (child is ViewGroup && hasDescendantText(child, "Keep playing")) return v
            }
        }
        if (v is ViewGroup) for (i in 0 until v.childCount) findKeep(v.getChildAt(i))?.let { return it }
        return null
    }

    private fun findEditText(view: View): EditText? {
        if (view is EditText) return view
        if (view is ViewGroup) for (i in 0 until view.childCount) findEditText(view.getChildAt(i))?.let { return it }
        return null
    }

    private fun stroke(board: InkBoardView, x0: Float, y0: Float, x1: Float, y1: Float) {
        val down = MotionEvent.obtain(1000L, 1000L, MotionEvent.ACTION_DOWN, x0, y0, 0)
        board.dispatchTouchEvent(down)
        down.recycle()
        val up = MotionEvent.obtain(1000L, 1020L, MotionEvent.ACTION_UP, x1, y1, 0)
        board.dispatchTouchEvent(up)
        up.recycle()
        shadowOf(Looper.getMainLooper()).idle()
    }
}
