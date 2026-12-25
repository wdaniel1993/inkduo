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

    /** An X inside cell (row, col). */
    private fun xIn(row: Int, col: Int) = listOf(
        line(row * 100f + 15f, col * 100f + 15f, row * 100f + 85f, col * 100f + 85f),
        line(row * 100f + 85f, col * 100f + 15f, row * 100f + 15f, col * 100f + 85f),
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
    fun marksInTakenCellsAreRefused() {
        val played = play(start, 0, 0)
        val again = TicTacToe.readMove(played, xIn(0, 0))
        assertEquals(MoveResult.Rejected("That cell is taken"), again)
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
}
