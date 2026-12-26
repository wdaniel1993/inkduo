package io.github.wdaniel1993.inkduo.app.boards

import io.github.wdaniel1993.inkduo.games.dotsandboxes.DotsAndBoxes
import io.github.wdaniel1993.inkduo.games.dotsandboxes.DotsAndBoxesState
import io.github.wdaniel1993.inkduo.games.dotsandboxes.Edge
import io.github.wdaniel1993.inkduo.games.papersoccer.PaperSoccer
import io.github.wdaniel1993.inkduo.games.papersoccer.SoccerMove
import io.github.wdaniel1993.inkduo.games.tictactoe.Cell
import io.github.wdaniel1993.inkduo.games.tictactoe.TicTacToe
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.GameOptions
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The changed area a move paints besides its stroke: what a partial e-ink refresh has to cover. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class PainterChangedAreaTest {

    private val square = Area(0f, 0f, 300f, 300f)

    @Test
    fun aTicTacToeMoveCoversItsCell() {
        val state = TicTacToe.start(GameOptions(square))
        val rect = TicTacToePainter.changedArea(state, Cell(1, 2), state)
        assertNotNull(rect)
        assertTrue("right column cell: x around 200..303", rect.left in 197..203 && rect.right in 300..306)
        assertTrue("middle row cell: y around 100..203", rect.top in 97..103 && rect.bottom in 200..206)
    }

    @Test
    fun closingALineInDotsAndBoxesCoversTheClaimedBox() {
        val start = DotsAndBoxes.start(GameOptions(square, mapOf("size" to "2"))) // one box, 300 px
        var s = start
        for (edge in listOf(Edge(true, 0, 0), Edge(true, 1, 0), Edge(false, 0, 0))) s = DotsAndBoxes.play(s, edge)
        val closing = Edge(false, 0, 1)
        val scored: DotsAndBoxesState = DotsAndBoxes.play(s, closing)
        val rect = DotsAndBoxesPainter.changedArea(scored, closing, s)
        assertNotNull("the claimed box is part of the changed area", rect)
        assertTrue(rect!!.left <= 0 && rect.top <= 0 && rect.right >= 300 && rect.bottom >= 300)
        assertNull("a plain line changes no box", DotsAndBoxesPainter.changedArea(DotsAndBoxes.play(start, Edge(true, 0, 0)), Edge(true, 0, 0), start))
    }

    @Test
    fun aPaperSoccerMoveCoversTheOldAndTheNewBall() {
        val start = PaperSoccer.start(GameOptions(Area(0f, 0f, 400f, 500f)))
        val move = SoccerMove(start.ball, start.index(5, 6))
        val next = PaperSoccer.play(start, move)
        val rect = PaperSoccerPainter().changedArea(next, move, start)
        val from = start.point(move.from)
        val to = start.point(move.to)
        assertTrue(rect.left < from.x && rect.top < from.y && rect.right > from.x && rect.bottom > from.y)
        assertTrue("reaches past the new ball ring and ticks", rect.right > to.x + start.spacing && rect.bottom > to.y)
    }
}
