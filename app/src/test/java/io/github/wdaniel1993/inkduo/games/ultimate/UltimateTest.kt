package io.github.wdaniel1993.inkduo.games.ultimate

import io.github.wdaniel1993.inkduo.core.TestInk.line
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.GameOptions
import io.github.wdaniel1993.inkduo.core.game.MoveResult
import io.github.wdaniel1993.inkduo.core.game.Outcome
import io.github.wdaniel1993.inkduo.core.ink.InkPoint
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Rules of Ultimate Tic Tac Toe: nine boards, the cell decides the next board, three boards win. */
class UltimateTest {

    private val area = Area(0f, 0f, 900f, 900f)
    private val start = Ultimate.start(GameOptions(area))

    /** A short stroke inside cell [cell] of [board], placed from the state's own geometry. */
    private fun inCell(state: UltimateState, board: Int, cell: Int): List<Stroke> {
        val c = state.cellArea(board, cell)
        return listOf(
            Stroke(
                listOf(
                    InkPoint(c.left + c.width * 0.2f, c.top + c.height * 0.2f, 1f),
                    InkPoint(c.left + c.width * 0.8f, c.top + c.height * 0.8f, 1f),
                ),
            ),
        )
    }

    private fun moveOf(state: UltimateState, board: Int, cell: Int): UltimateMove {
        val result = Ultimate.readMove(state, inCell(state, board, cell))
        assertTrue("move $board/$cell should be accepted, was $result", result is MoveResult.Accepted)
        return (result as MoveResult.Accepted).move
    }

    private fun play(state: UltimateState, board: Int, cell: Int): UltimateState =
        Ultimate.play(state, moveOf(state, board, cell))

    /** The two strokes of an X in [cell] of [board]. */
    private fun twoStrokes(state: UltimateState, board: Int, cell: Int): List<Stroke> {
        val c = state.cellArea(board, cell)
        val p = 0.2f
        fun pt(x: Float, y: Float) = InkPoint(c.left + c.width * x, c.top + c.height * y, 1f)
        return listOf(
            stroke(pt(p, p), pt(1 - p, 1 - p)),
            stroke(pt(1 - p, p), pt(p, 1 - p)),
        )
    }

    private fun stroke(vararg points: InkPoint): Stroke = Stroke(points.toList())

    /** A state with the given cells owned (board/board-cell pairs) and the rest empty. */
    private fun withCells(turn: Int, next: Int, vararg owned: Triple<Int, Int, Int>, boards: List<Int?> = List(9) { null }): UltimateState {
        val cells = MutableList<Int?>(81) { null }
        for ((b, c, p) in owned) cells[b * 9 + c] = p
        return UltimateState(area, cells, boards, next, turn, starter = 0)
    }

    @Test
    fun theBoardStartsEmptyAndFree() {
        assertTrue(start.cells.all { it == null })
        assertTrue(start.boards.all { it == null })
        assertEquals(UltimateState.FREE, start.next)
        assertEquals(0, start.turn)
        assertNull(Ultimate.outcome(start))
    }

    @Test
    fun aStrokeClaimsItsCellAndNamesTheNextBoard() {
        assertEquals(MoveResult.Accepted(UltimateMove(board = 4, cell = 0)), Ultimate.readMove(start, inCell(start, board = 4, cell = 0)))
        val next = play(start, board = 4, cell = 0)
        assertEquals(0, next.cells[4 * 9 + 0])
        assertEquals(1, next.turn)
        assertEquals("the cell index names the next board", 0, next.next)
    }

    @Test
    fun theOpponentMustPlayInTheFramedBoard() {
        val one = play(start, board = 4, cell = 0)
        assertEquals(MoveResult.Rejected("Play in the framed board"), Ultimate.readMove(one, inCell(one, board = 5, cell = 4)))
        assertTrue(Ultimate.readMove(one, inCell(one, board = 0, cell = 4)) is MoveResult.Accepted)
    }

    @Test
    fun aTakenCellAFinishedBoardAndAStrokeAcrossLinesAreRefused() {
        val taken = withCells(1, next = UltimateState.FREE, Triple(4, 4, 0))
        assertEquals(MoveResult.Rejected("That cell is taken"), Ultimate.readMove(taken, inCell(taken, board = 4, cell = 4)))
        val wonBoard = withCells(1, next = UltimateState.FREE, boards = List(9) { if (it == 0) 0 else null })
        assertEquals(MoveResult.Rejected("That board is finished"), Ultimate.readMove(wonBoard, inCell(wonBoard, board = 0, cell = 3)))
        assertEquals(MoveResult.Rejected("Draw your mark inside one cell"), Ultimate.readMove(start, listOf(line(0f, 50f, 250f, 50f))))
    }

    @Test
    fun winningASmallBoardMarksItAndSendsTheOpponentByTheWinningCell() {
        val before = withCells(0, next = 0, Triple(0, 0, 0), Triple(0, 1, 0))
        val after = play(before, board = 0, cell = 2)
        assertEquals("board 0 is Fox's: the top row", 0, after.boards[0])
        assertEquals("cell 2 names board 2, which is open", 2, after.next)
        assertEquals(1, after.turn)
        assertNull(Ultimate.outcome(after))
    }

    @Test
    fun aFinishedNextBoardGivesAFreeChoice() {
        // Fox wins board 4 down the right column: cells 2, 5, 8. Cell 8 names board 8, which is
        // already drawn, so Owl may choose any open board.
        val before = withCells(
            0, next = 4, Triple(4, 2, 0), Triple(4, 5, 0),
            boards = List(9) { if (it == 8) UltimateState.DRAWN else null },
        )
        val after = play(before, board = 4, cell = 8)
        assertEquals(0, after.boards[4])
        assertEquals(UltimateState.FREE, after.next)
        assertEquals(1, after.turn)
    }

    @Test
    fun threeWonBoardsInARowWinTheGame() {
        val before = withCells(
            0, next = 2, Triple(2, 0, 0), Triple(2, 1, 0),
            boards = List(9) { if (it == 0 || it == 1) 0 else null },
        )
        val won = play(before, board = 2, cell = 2)
        assertEquals(Outcome.Winner(0), Ultimate.outcome(won))
        assertEquals(MoveResult.Rejected("The game is over"), Ultimate.readMove(won, inCell(won, 3, 0)))
    }

    @Test
    fun aFullSmallBoardWithNoLineIsDrawnAndAllBoardsDoneIsADraw() {
        // Board 3 fills in a pattern with no three in a row: X O X / X O O / O X X.
        val before = withCells(
            1, next = 3,
            Triple(3, 0, 0), Triple(3, 1, 1), Triple(3, 2, 0),
            Triple(3, 3, 0), Triple(3, 4, 1), Triple(3, 5, 1),
            Triple(3, 6, 1), Triple(3, 7, 0),
        )
        val after = play(before, board = 3, cell = 8)
        assertEquals(UltimateState.DRAWN, after.boards[3])
        assertNull(Ultimate.outcome(after))
        val allDrawn = start.copy(boards = List(9) { UltimateState.DRAWN })
        assertEquals(Outcome.Draw, Ultimate.outcome(allDrawn))
    }

    @Test
    fun rematchKeepsTheBoardAndSwapsTheStarter() {
        val again = Ultimate.rematch(start)
        assertEquals(1, again.starter)
        assertEquals(1, again.turn)
        assertEquals(UltimateState.FREE, again.next)
        assertTrue(again.cells.all { it == null })
    }

    @Test
    fun theCodecRoundTripsAndRefusesBrokenBoards() {
        var s = start
        s = play(s, board = 4, cell = 0)
        assertEquals(s, UltimateCodec.decode(UltimateCodec.encode(s)))
        // 80 cells is not a board.
        val short = s.copy(cells = List(80) { null })
        assertTrue("80 cells must be refused", runCatching { UltimateCodec.decode(UltimateCodec.encode(short)) }.isFailure)
        // next names a finished board.
        val badNext = s.copy(next = 4, boards = List(9) { if (it == 4) 0 else null })
        assertTrue("a finished next board must be refused", runCatching { UltimateCodec.decode(UltimateCodec.encode(badNext)) }.isFailure)
    }

    @Test
    fun anXNeedsTwoStrokesAndTheSecondIsKeptAsTheSameMarksInk() {
        val one = twoStrokes(start, board = 4, cell = 4)
        val claim = Ultimate.readMove(start, listOf(one[0]))
        assertTrue("the first stroke claims the cell", claim is MoveResult.Accepted)
        val claimed = Ultimate.play(start, (claim as MoveResult.Accepted).move)
        assertEquals(4 * 9 + 4, claimed.open)
        // The second stroke of the X, by the next player whose turn it is, is accepted as more ink.
        assertEquals(claim, Ultimate.readMove(claimed, listOf(one[1])))
        assertEquals("the continuation changes nothing", claimed, Ultimate.play(claimed, (claim as MoveResult.Accepted).move))
        assertEquals("the turn stays with the opponent", 1, claimed.turn)
    }

    @Test
    fun theSecondStrokeOfTheWinningMarkStaysAllowedAfterTheBoardAndAfterTheGame() {
        val before = withCells(0, next = 0, Triple(0, 0, 0), Triple(0, 1, 0))
        val strokes = twoStrokes(before, board = 0, cell = 2)
        val won = Ultimate.play(before, Ultimate.readMove(before, listOf(strokes[0])).let { (it as MoveResult.Accepted).move })
        assertEquals("board 0 is won by the claiming stroke", 0, won.boards[0])
        assertEquals("the open cell is the winning cell", 0 * 9 + 2, won.open)
        // The finish of the X is accepted after the board win and after the game win.
        assertTrue(Ultimate.readMove(won, listOf(strokes[1])) is MoveResult.Accepted)
        assertEquals(won, Ultimate.play(won, UltimateMove(0, 2)))
        val gameWon = withCells(
            0, next = 2, Triple(2, 0, 0), Triple(2, 1, 0),
            boards = List(9) { if (it == 0 || it == 1) 0 else null },
        )
        val winStrokes = twoStrokes(gameWon, board = 2, cell = 2)
        val finished = Ultimate.play(gameWon, (Ultimate.readMove(gameWon, listOf(winStrokes[0])) as MoveResult.Accepted).move)
        assertEquals(Outcome.Winner(0), Ultimate.outcome(finished))
        assertTrue("the second stroke of the winning X is still accepted", Ultimate.readMove(finished, listOf(winStrokes[1])) is MoveResult.Accepted)
        assertEquals(finished, Ultimate.play(finished, UltimateMove(2, 2)))
        // A stroke in the now-open cell is not a free pass elsewhere.
        assertEquals(MoveResult.Rejected("The game is over"), Ultimate.readMove(finished, inCell(finished, 5, 5)))
    }
}
