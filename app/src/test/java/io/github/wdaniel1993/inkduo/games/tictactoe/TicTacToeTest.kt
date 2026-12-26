package io.github.wdaniel1993.inkduo.games.tictactoe

import io.github.wdaniel1993.inkduo.core.TestInk.line
import io.github.wdaniel1993.inkduo.core.data.parseJson
import io.github.wdaniel1993.inkduo.core.data.stringify
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.GameOptions
import io.github.wdaniel1993.inkduo.core.game.MoveResult
import io.github.wdaniel1993.inkduo.core.game.Outcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TicTacToeTest {

    private val board = Area(0f, 0f, 300f, 300f)
    private val start = TicTacToe.start(GameOptions(board))

    /** An X inside cell (row, col): x runs along columns, y along rows. */
    private fun xIn(row: Int, col: Int) = listOf(
        line(col * 100f + 15f, row * 100f + 15f, col * 100f + 85f, row * 100f + 85f),
        line(col * 100f + 85f, row * 100f + 15f, col * 100f + 15f, row * 100f + 85f),
    )

    private fun play(state: TicTacToeState, row: Int, col: Int): TicTacToeState {
        val move = (TicTacToe.readMove(state, xIn(row, col)) as MoveResult.Accepted).move
        return TicTacToe.play(state, move)
    }

    @Test
    fun startsEmptyWithPlayerAZero() {
        assertEquals(9, start.cells.size)
        assertTrue(start.cells.all { it == null })
        assertEquals(0, start.turn)
        assertNull(TicTacToe.outcome(start))
    }

    @Test
    fun aMultiStrokeMarkCountsAsOneMove() {
        val result = TicTacToe.readMove(start, xIn(1, 1))
        assertEquals(MoveResult.Accepted(Cell(1, 1)), result)
    }

    @Test
    fun aMarkBelowSixtyPercentInOneCellAsksForARedraw() {
        val split = listOf(line(60f, 50f, 140f, 50f)) // 40 px left, 40 px right
        val result = TicTacToe.readMove(start, split)
        assertEquals(MoveResult.Rejected("Draw your mark inside one cell"), result)
    }

    @Test
    fun theFirstStrokeClaimsACellAndOpensItForMoreInk() {
        val played = play(start, 0, 0)
        assertEquals(0, played.cells[0])
        assertEquals(0, played.open)
        assertEquals(1, played.turn)
        // More ink in the cell just claimed is that mark's ink, not the other player's move.
        assertEquals(MoveResult.Accepted(Cell(0, 0)), TicTacToe.readMove(played, xIn(0, 0)))
    }

    @Test
    fun aContinuationStrokeLeavesTheStateAlone() {
        val played = play(start, 0, 0)
        val again = TicTacToe.play(played, Cell(0, 0))
        assertEquals(played, again)
        assertEquals(1, again.turn)
        assertEquals(0, TicTacToe.inkOwner(played, Cell(0, 0)))
        assertEquals(1, TicTacToe.inkOwner(played, Cell(0, 1)))
    }

    @Test
    fun anOlderCellIsTakenOnceTheOtherPlayerPlaysInAFreeCell() {
        val afterA = play(start, 0, 0)
        val afterB = play(afterA, 0, 1)
        assertEquals(1, afterB.open)
        assertEquals(MoveResult.Rejected("That cell is taken"), TicTacToe.readMove(afterB, xIn(0, 0)))
        // The cell just claimed is still open to B's own second stroke.
        assertEquals(MoveResult.Accepted(Cell(0, 1)), TicTacToe.readMove(afterB, xIn(0, 1)))
    }

    @Test
    fun theOpenCellAndAnAbsentOneSurviveTheCodec() {
        val played = play(start, 0, 0)
        assertEquals(played, TicTacToeCodec.decode(parseJson(TicTacToeCodec.encode(played).stringify())))
        // A session saved before open cells existed has no "open" and decodes with none open.
        val legacy = parseJson("{\"area\":{\"left\":0.0,\"top\":0.0,\"right\":300.0,\"bottom\":300.0}," +
            "\"cells\":[0,null,null,null,null,null,null,null,null],\"turn\":1,\"starter\":0}")
        val decoded = TicTacToeCodec.decode(legacy)
        assertNull(decoded.open)
        assertEquals(MoveResult.Rejected("That cell is taken"), TicTacToe.readMove(decoded, xIn(0, 0)))
    }

    @Test
    fun turnAlternatesAndAWinLineEndsTheGame() {
        var s = play(start, 0, 0) // A
        s = play(s, 1, 0) // B
        s = play(s, 0, 1) // A
        s = play(s, 1, 1) // B
        assertNull(TicTacToe.outcome(s))
        s = play(s, 0, 2) // A wins the top row
        assertEquals(Outcome.Winner(0), TicTacToe.outcome(s))
        assertTrue(TicTacToe.readMove(s, xIn(2, 2)) is MoveResult.Rejected)
    }

    @Test
    fun aFullBoardWithoutAWinIsADraw() {
        // A B A / A B B / B A A — every row, column and diagonal mixes the two players.
        var s = start
        for ((r, c) in listOf(0 to 0, 0 to 1, 0 to 2, 1 to 1, 1 to 0, 1 to 2, 2 to 1, 2 to 0, 2 to 2)) {
            s = play(s, r, c)
        }
        assertEquals(Outcome.Draw, TicTacToe.outcome(s))
    }

    @Test
    fun rematchStartsWithTheOtherPlayer() {
        val next = TicTacToe.rematch(play(start, 0, 0))
        assertEquals(1, next.starter)
        assertEquals(1, next.turn)
        assertTrue(next.cells.all { it == null })
    }

    @Test
    fun stateSurvivesTheCodec() {
        val state = play(play(start, 2, 1), 0, 0)
        val decoded = TicTacToeCodec.decode(parseJson(TicTacToeCodec.encode(state).stringify()))
        assertEquals(state, decoded)
    }

    @Test(expected = IllegalArgumentException::class)
    fun playRejectsACellThatIsOffTheBoard() {
        TicTacToe.play(start, Cell(0, 3))
    }

    @Test(expected = IllegalArgumentException::class)
    fun playRejectsAMoveAfterTheGameIsOver() {
        var s = play(start, 0, 0)
        s = play(s, 1, 0)
        s = play(s, 0, 1)
        s = play(s, 1, 1)
        s = play(s, 0, 2)
        TicTacToe.play(s, Cell(2, 2))
    }

    @Test(expected = IllegalArgumentException::class)
    fun theCodecRefusesAShortBoard() {
        val broken = start.copy(cells = List(8) { null })
        TicTacToeCodec.decode(parseJson(TicTacToeCodec.encode(broken).stringify()))
    }

    @Test
    fun moreInkOnTheWinningMarkIsAllowedUntilTheResultIsShown() {
        var s = play(start, 0, 0) // A
        s = play(s, 1, 0) // B
        s = play(s, 0, 1) // A
        s = play(s, 1, 1) // B
        s = play(s, 0, 2) // A wins the top row
        assertEquals(Outcome.Winner(0), TicTacToe.outcome(s))
        // The winning cell is still open: the second leg of A's X is that mark's ink.
        assertEquals(MoveResult.Accepted(Cell(0, 2)), TicTacToe.readMove(s, xIn(0, 2)))
        assertEquals(s, TicTacToe.play(s, Cell(0, 2)))
        assertEquals(0, TicTacToe.inkOwner(s, Cell(0, 2)))
        // Any other stroke on the finished board is refused.
        assertEquals(MoveResult.Rejected("The game is over"), TicTacToe.readMove(s, xIn(2, 2)))
        assertEquals(MoveResult.Rejected("The game is over"), TicTacToe.readMove(s, xIn(0, 0)))
    }

    @Test
    fun moreInkOnTheLastCellIsAllowedAfterADrawToo() {
        var s = start
        for ((r, c) in listOf(0 to 0, 0 to 1, 0 to 2, 1 to 1, 1 to 0, 1 to 2, 2 to 1, 2 to 0, 2 to 2)) {
            s = play(s, r, c)
        }
        assertEquals(Outcome.Draw, TicTacToe.outcome(s))
        assertEquals(MoveResult.Accepted(Cell(2, 2)), TicTacToe.readMove(s, xIn(2, 2)))
        assertEquals(MoveResult.Rejected("The game is over"), TicTacToe.readMove(s, xIn(0, 0)))
    }
}
