package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import io.github.wdaniel1993.inkduo.core.data.Session
import io.github.wdaniel1993.inkduo.core.data.Store
import io.github.wdaniel1993.inkduo.core.data.TwoHalvesCodec
import io.github.wdaniel1993.inkduo.core.data.TwoHalvesSnapshot
import io.github.wdaniel1993.inkduo.core.data.UndoSnapshot
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.BoardFit
import io.github.wdaniel1993.inkduo.core.game.DrawnStroke
import io.github.wdaniel1993.inkduo.core.game.GameOptions
import io.github.wdaniel1993.inkduo.core.game.InkStyle
import io.github.wdaniel1993.inkduo.core.ink.InkPoint
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import io.github.wdaniel1993.inkduo.games.foldedmonster.FoldedMonster
import io.github.wdaniel1993.inkduo.games.foldedmonster.FoldedMonsterCodec
import io.github.wdaniel1993.inkduo.games.foldedmonster.MonsterPhase
import io.github.wdaniel1993.inkduo.games.sinkfleet.SinkFleet
import io.github.wdaniel1993.inkduo.games.sinkfleet.SinkFleetCodec
import io.github.wdaniel1993.inkduo.games.sinkfleet.SinkMove
import io.github.wdaniel1993.inkduo.games.tictactoe.Cell
import io.github.wdaniel1993.inkduo.games.tictactoe.TicTacToe
import io.github.wdaniel1993.inkduo.games.tictactoe.TicTacToeCodec
import org.junit.Assert.assertEquals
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
import java.time.Duration

/**
 * Saved games must not depend on the window size: a save made on one board (another window, a
 * split screen, a resize) is restored on the board it is opened on — the state, the ink, the undo
 * steps and the drawn routes all take the same fit (one uniform scale, centred, never stretched)
 * — and the old game is never ignored and overwritten by a fresh one.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w1080dp-h1440dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WindowSaveTest {

    private val pageWidth = 1080
    private val pageHeight = 1440
    private val app get() = RuntimeEnvironment.getApplication()

    @Before
    fun setUp() {
        val p = app.getSharedPreferences("inkduo", Context.MODE_PRIVATE).edit()
        for (game in listOf("ticTacToe", "sinkFleet", "twoHalves", "foldedMonster")) {
            p.putBoolean("rules_seen_$game", true)
            p.putBoolean("example_done_$game", true)
        }
        p.commit()
        for (game in listOf("ticTacToe", "ticTacToe-owl", "sinkFleet", "sinkFleet-owl", "twoHalves", "foldedMonster")) {
            Store(app).clearSession(game)
        }
    }

    @Test
    fun aDuelSaveFromAnotherWindowComesBackFittedWithItsInkAndUndoSteps() {
        val old = Area(0f, 0f, 800f, 600f)
        val start = TicTacToe.start(GameOptions(old))
        val played = TicTacToe.play(start, Cell(0, 0))
        val oldStroke = Stroke(listOf(InkPoint(60f, 40f, 1f), InkPoint(220f, 160f, 1f)))
        Store(app).saveSession(
            Session(
                "ticTacToe",
                TicTacToeCodec.encode(played),
                listOf(DrawnStroke(InkStyle.SOLID, oldStroke)),
                listOf(UndoSnapshot(TicTacToeCodec.encode(start), 0)),
            ),
        )
        val c = open(TicTacToeActivity::class.java)
        try {
            val a = c.get()
            val board = findBoard(a.window.decorView)!!
            val boardArea = Area(0f, 0f, board.width.toFloat(), board.height.toFloat())
            val f = BoardFit.between(old, boardArea)
            val state = a.stateForTest()
            assertNotNull("the saved game was restored, not replaced by a fresh one", state)
            assertEquals("with its mark", 0, state!!.cells[0])
            assertEquals("the board is the fitted rectangle", f.map(old).left, state.area.left, 0.5f)
            assertEquals(f.map(old).top, state.area.top, 0.5f)
            assertEquals(f.map(old).width, state.area.width, 0.5f)
            assertEquals(f.map(old).height, state.area.height, 0.5f)
            val ink = board.strokes().single().stroke
            assertEquals("the ink took the same frame", f.map(oldStroke).points, ink.points)
            // Undo still walks back to the state before the move, fitted with the same frame.
            val undo = findButton(a.window.decorView, "Undo")
            assertNotNull("Undo is offered", undo)
            assertTrue("Undo is enabled", undo!!.isEnabled)
            undo.performClick()
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(450))
            frame(a)
            val back = a.stateForTest()!!
            assertEquals("the mark is gone again", null, back.cells[0])
            assertEquals("and the empty grid is fitted too", f.map(old).left, back.area.left, 0.5f)
            assertEquals("the undone ink left the board", 0, board.strokeCount)
        } finally {
            c.pause().stop().destroy()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test
    fun aSinkFleetSaveFromAnotherWindowIsKeptNotOverwritten() {
        val old = Area(0f, 0f, 1080f, 1440f)
        val placed = SinkFleet.play(SinkFleet.start(GameOptions(old)), SinkMove.Place(listOf(0, 1, 2, 3)))
        Store(app).saveSession(Session("sinkFleet", SinkFleetCodec.encode(placed)))
        val c = open(SinkFleetActivity::class.java)
        try {
            val a = c.get()
            val board = findBoard(a.window.decorView)!!
            val boardArea = Area(0f, 0f, board.width.toFloat(), board.height.toFloat())
            val state = a.stateForTest()
            assertNotNull("the saved fleet was restored", state)
            assertEquals("with its ship", listOf(0, 1, 2, 3), state!!.fleets[0].single().cells)
            val want = BoardFit.fitted(old, boardArea)
            assertTrue("the seas sit in the fitted rectangle: ${state.area} vs $want", state.area.isCloseTo(want, 0.5f))
        } finally {
            c.pause().stop().destroy()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test
    fun aTwoHalvesSaveFromAnotherWindowIsFittedToThisBoard() {
        val old = Area(0f, 0f, 600f, 800f)
        val oldStroke = Stroke(listOf(InkPoint(60f, 100f, 1f), InkPoint(200f, 300f, 1f)))
        Store(app).saveSession(
            Session(
                "twoHalves",
                TwoHalvesCodec.encode(TwoHalvesSnapshot("Two cats", 0, listOf(listOf(oldStroke)), 1, 0, old)),
            ),
        )
        val c = open(TwoHalvesActivity::class.java)
        try {
            val a = c.get()
            val board = findBoard(a.window.decorView)!!
            val boardArea = Area(0f, 0f, board.width.toFloat(), board.height.toFloat())
            val f = BoardFit.between(old, boardArea)
            assertEquals("the restored line took the frame", listOf(f.map(oldStroke).points), board.strokes().map { it.stroke.points })
        } finally {
            c.pause().stop().destroy()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test
    fun aMonsterSaveFromAnotherWindowIsFittedWithItsInk() {
        val old = Area(0f, 0f, 800f, 600f)
        val oldStroke = Stroke(listOf(InkPoint(100f, 40f, 1f), InkPoint(300f, 90f, 1f)))
        val saved = FoldedMonster.start(old).copy(phase = MonsterPhase.HANDOVER, parts = listOf(listOf(oldStroke)))
        Store(app).saveSession(
            Session(
                "foldedMonster",
                FoldedMonsterCodec.encode(saved),
                listOf(DrawnStroke(InkStyle.SOLID, oldStroke)),
            ),
        )
        val c = open(MonsterActivity::class.java)
        try {
            val a = c.get()
            assertTrue("the saved monster was restored", MonsterActivity.lastRestored)
            val board = findBoard(a.window.decorView)!!
            val boardArea = Area(0f, 0f, board.width.toFloat(), board.height.toFloat())
            val f = BoardFit.between(old, boardArea)
            assertEquals("the part took the frame", listOf(f.map(oldStroke).points), board.strokes().map { it.stroke.points })
        } finally {
            c.pause().stop().destroy()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    // ---------- helpers ----------

    private fun <T : Activity> open(cls: Class<T>): org.robolectric.android.controller.ActivityController<T> {
        val controller = Robolectric.buildActivity(cls).setup()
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

    private fun findBoard(view: View): InkBoardView? {
        if (view is InkBoardView) return view
        if (view is ViewGroup) for (i in 0 until view.childCount) findBoard(view.getChildAt(i))?.let { return it }
        return null
    }

    private fun findButton(view: View, text: String): Button? {
        if (view is Button && (view.text.toString() == text || view.contentDescription?.toString() == text)) return view
        if (view is ViewGroup) for (i in 0 until view.childCount) findButton(view.getChildAt(i), text)?.let { return it }
        return null
    }
}
