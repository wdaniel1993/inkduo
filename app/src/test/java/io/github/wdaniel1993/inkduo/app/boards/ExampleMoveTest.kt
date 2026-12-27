package io.github.wdaniel1993.inkduo.app.boards

import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.GameOptions
import io.github.wdaniel1993.inkduo.core.game.MoveResult
import io.github.wdaniel1993.inkduo.games.dotsandboxes.DotsAndBoxes
import io.github.wdaniel1993.inkduo.games.papersoccer.PaperSoccer
import io.github.wdaniel1993.inkduo.games.sim.Sim
import io.github.wdaniel1993.inkduo.games.tictactoe.TicTacToe
import io.github.wdaniel1993.inkduo.games.ultimate.Ultimate
import org.junit.Assert.assertTrue
import org.junit.Test

/** Every dotted example move is drawn in the game's own geometry, so readMove accepts it. */
class ExampleMoveTest {

    private val area = Area(0f, 0f, 600f, 600f)

    @Test
    fun theTicTacToeExampleIsAnXInTheCentreCell() {
        val state = TicTacToe.start(GameOptions(area))
        val strokes = TicTacToePainter.exampleStrokes(state)
        assertTrue("two strokes make the X", strokes.size == 2)
        assertTrue(TicTacToe.readMove(state, strokes) is MoveResult.Accepted)
    }

    @Test
    fun theDotsExampleIsAnEdgeBetweenTwoNeighbouringDots() {
        val state = DotsAndBoxes.start(GameOptions(area, mapOf("size" to "6")))
        val strokes = DotsAndBoxesPainter.exampleStrokes(state)
        assertTrue(strokes.isNotEmpty())
        assertTrue(DotsAndBoxes.readMove(state, strokes) is MoveResult.Accepted)
    }

    @Test
    fun theSoccerExampleIsALineFromTheBallToALegalNeighbour() {
        val state = PaperSoccer.start(GameOptions(Area(0f, 0f, 480f, 600f)))
        val strokes = PaperSoccerPainter().exampleStrokes(state)
        assertTrue("the ball has a legal move at the start", strokes.isNotEmpty())
        assertTrue(PaperSoccer.readMove(state, strokes) is MoveResult.Accepted)
    }

    @Test
    fun theUltimateExampleIsAnXInTheCentreCellOfTheCentreBoard() {
        val state = Ultimate.start(GameOptions(area))
        val strokes = UltimatePainter.exampleStrokes(state)
        assertTrue(strokes.isNotEmpty())
        assertTrue(Ultimate.readMove(state, strokes) is MoveResult.Accepted)
    }

    @Test
    fun theSimExampleIsALineBetweenTheFirstTwoDots() {
        val state = Sim.start(GameOptions(area))
        val strokes = SimPainter.exampleStrokes(state)
        assertTrue(strokes.isNotEmpty())
        assertTrue(Sim.readMove(state, strokes) is MoveResult.Accepted)
    }
}
