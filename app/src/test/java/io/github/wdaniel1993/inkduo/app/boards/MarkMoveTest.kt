package io.github.wdaniel1993.inkduo.app.boards

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.GameOptions
import io.github.wdaniel1993.inkduo.games.dotsandboxes.DotsAndBoxes
import io.github.wdaniel1993.inkduo.games.dotsandboxes.Edge
import io.github.wdaniel1993.inkduo.games.papersoccer.PaperSoccer
import io.github.wdaniel1993.inkduo.games.papersoccer.SoccerMove
import io.github.wdaniel1993.inkduo.games.sim.Sim
import io.github.wdaniel1993.inkduo.games.sim.SimEdge
import io.github.wdaniel1993.inkduo.games.tictactoe.Cell
import io.github.wdaniel1993.inkduo.games.tictactoe.TicTacToe
import io.github.wdaniel1993.inkduo.games.ultimate.Ultimate
import io.github.wdaniel1993.inkduo.games.ultimate.UltimateMove
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The last-move dot ("last move stays marked until player draws"): every duel painter marks a
 * move with a small dot inside the area it reports, and Paper Soccer needs none (the ball marks it).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MarkMoveTest {

    private val square = Area(0f, 0f, 300f, 300f)
    private val paints = BoardPaints(1f)

    private fun bitmap(): Bitmap = Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888)

    /** Dark pixels inside [r] and outside it, as (inside, outside) counts. */
    private fun count(bmp: Bitmap, r: Rect): Pair<Int, Int> {
        var inside = 0
        var outside = 0
        for (y in 0 until bmp.height) {
            for (x in 0 until bmp.width) {
                val c = bmp.getPixel(x, y)
                val dark = (c ushr 24) > 128 && ((c shr 16 and 0xff) + (c shr 8 and 0xff) + (c and 0xff)) < 384
                if (!dark) continue
                if (x >= r.left && x <= r.right && y >= r.top && y <= r.bottom) inside++ else outside++
            }
        }
        return inside to outside
    }

    /** The bounding box of the dark pixels drawn. */
    private fun darkBox(bmp: Bitmap): Rect? {
        var box: Rect? = null
        for (y in 0 until bmp.height) for (x in 0 until bmp.width) {
            val c = bmp.getPixel(x, y)
            if ((c ushr 24) <= 128) continue
            val dark = ((c shr 16 and 0xff) + (c shr 8 and 0xff) + (c and 0xff)) < 384
            if (!dark) continue
            box = box?.apply { union(x, y) } ?: Rect(x, y, x + 1, y + 1)
        }
        return box
    }

    @Test
    fun ticTacToeMarksTheCellCornerClearOfTheMark() {
        val state = TicTacToe.start(GameOptions(square))
        val move = Cell(2, 2)
        val rect = TicTacToePainter.markArea(state, move, 1f)
        assertNotNull(rect)
        val bmp = bitmap()
        TicTacToePainter.markMove(Canvas(bmp), state, move, paints)
        val (inside, outside) = count(bmp, rect!!)
        assertTrue("the dot is visible inside the cell", inside > 20)
        assertEquals("nothing is drawn outside the reported area", 0, outside)
        val box = darkBox(bmp)!!
        // The cell spans 200..300; the X/O marks use 0.22..0.78 of it, the dot stays in the corner.
        assertTrue("the dot is in the cell's top-left corner: $box", box.left >= 200 && box.right <= 225 && box.top >= 200 && box.bottom <= 225)
    }

    @Test
    fun ultimateMarksTheCellCornerClearOfTheMark() {
        val state = Ultimate.start(GameOptions(square))
        val move = UltimateMove(4, 4)
        val rect = UltimatePainter.markArea(state, move, 1f)
        assertNotNull(rect)
        val bmp = bitmap()
        UltimatePainter.markMove(Canvas(bmp), state, move, paints)
        val (inside, outside) = count(bmp, rect!!)
        assertTrue("the dot is visible in the played cell", inside > 10)
        assertEquals("nothing is drawn outside the reported area", 0, outside)
    }

    @Test
    fun dotsAndBoxesMarksTheMiddleOfTheEdge() {
        val state = DotsAndBoxes.play(DotsAndBoxes.start(GameOptions(square, mapOf("size" to "3"))), Edge(true, 0, 0))
        val move = Edge(true, 0, 0)
        val rect = DotsAndBoxesPainter.markArea(state, move, 1f)
        assertNotNull(rect)
        val bmp = bitmap()
        DotsAndBoxesPainter.markMove(Canvas(bmp), state, move, paints)
        val (inside, outside) = count(bmp, rect!!)
        assertTrue("the dot is visible on the edge", inside > 20)
        assertEquals("nothing is drawn outside the reported area", 0, outside)
        val a = state.dot(0, 0)
        val b = state.dot(0, 1)
        val box = darkBox(bmp)!!
        val cx = (box.left + box.right) / 2f
        assertTrue("the dot sits at the middle of the edge", kotlin.math.abs(cx - (a.x + b.x) / 2f) < 3f)
    }

    @Test
    fun simMarksTheMiddleOfTheEdge() {
        val state = Sim.start(GameOptions(square))
        val move = SimEdge(0, 1)
        val rect = SimPainter.markArea(state, move, 1f)
        assertNotNull(rect)
        val bmp = bitmap()
        SimPainter.markMove(Canvas(bmp), state, move, paints)
        val (inside, outside) = count(bmp, rect!!)
        assertTrue("the dot is visible on the edge", inside > 20)
        assertEquals("nothing is drawn outside the reported area", 0, outside)
    }

    @Test
    fun paperSoccerNeedsNoDotBecauseTheBallMarksTheLastMove() {
        val state = PaperSoccer.start(GameOptions(Area(0f, 0f, 400f, 500f)))
        val move = SoccerMove(state.ball, state.index(5, 6))
        assertNull("the ball is the mark", PaperSoccerPainter().markArea(state, move, 1f))
        val bmp = bitmap()
        PaperSoccerPainter().markMove(Canvas(bmp), state, move, paints)
        assertEquals("nothing extra is drawn", 0, darkBox(bmp)?.let { it.width() * it.height() } ?: 0)
    }
}
