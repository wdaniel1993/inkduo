package io.github.wdaniel1993.inkduo.core.game

import io.github.wdaniel1993.inkduo.games.dotsandboxes.DotsAndBoxes
import io.github.wdaniel1993.inkduo.games.dotsandboxes.DotsAndBoxesState
import io.github.wdaniel1993.inkduo.games.dotsandboxes.Edge
import io.github.wdaniel1993.inkduo.games.papersoccer.PaperSoccer
import io.github.wdaniel1993.inkduo.games.papersoccer.PaperSoccerState
import io.github.wdaniel1993.inkduo.games.papersoccer.SoccerMove
import io.github.wdaniel1993.inkduo.games.tictactoe.Cell
import io.github.wdaniel1993.inkduo.games.tictactoe.TicTacToe
import io.github.wdaniel1993.inkduo.games.tictactoe.TicTacToeState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Spec design rule 5: lift to play, undo if wrong. Undo is driven through real game states. */
class UndoTest {

    private val board = Area(0f, 0f, 500f, 500f)

    // ---------- Dots and Boxes ----------

    private fun dotsWithHistory(): Pair<UndoHistory<DotsAndBoxesState>, DotsAndBoxesState> {
        // 2 x 2 dots = one box; three edges drawn by A, B, A, so B is to play and can close it.
        var s = DotsAndBoxes.start(GameOptions(board, mapOf("size" to "2")))
        val h = UndoHistory(s, 0)
        var ink = 0
        for (edge in listOf(Edge(true, 0, 0), Edge(true, 1, 0), Edge(false, 0, 0))) {
            s = DotsAndBoxes.play(s, edge)
            h.commit(s, ink, ++ink)
        }
        return h to s
    }

    @Test
    fun undoAfterAClosedBoxTakesBackTheBoxAndTheExtraTurn() {
        val (h, beforeClose) = dotsWithHistory()
        val closing = DotsAndBoxes.play(beforeClose, Edge(false, 0, 1))
        assertNotNull("the closing line ends the one-box game", DotsAndBoxes.outcome(closing))
        assertEquals(listOf<Int?>(1), closing.owners)
        assertEquals("a closed box keeps the turn", 1, closing.turn)
        assertTrue(h.commit(closing, h.ink, h.ink + 1))

        val undone = h.undo()
        assertEquals(beforeClose, undone)
        assertEquals(listOf<Int?>(null), undone!!.owners)
        assertFalse("the box edge is gone", undone.vertical[1])
        assertEquals(1, undone.turn)
        assertNull("the game is running again", DotsAndBoxes.outcome(undone))
        assertEquals("the ink of the closing line goes too", 3, h.ink)
    }

    @Test
    fun undoWalksBackEveryMoveToTheStart() {
        val (h, s) = dotsWithHistory()
        var current: DotsAndBoxesState? = s
        repeat(3) { assertNotNull(current); current = h.undo() }
        assertEquals(DotsAndBoxes.start(GameOptions(board, mapOf("size" to "2"))), current)
        assertFalse(h.canUndo)
        assertNull(h.undo())
        assertEquals(0, h.ink)
    }

    // ---------- Paper Soccer ----------

    private fun soccerNearBorder(): PaperSoccerState {
        val start = PaperSoccer.start(GameOptions(board))
        // Put the ball on a middle-row point next to the left border so one move bounces.
        return start.copy(ball = start.index(1, 5))
    }

    @Test
    fun undoAfterABouncePutsTheBallAndTheLineBack() {
        val before = soccerNearBorder()
        val move = SoccerMove(before.ball, before.index(0, 5))
        val bounced = PaperSoccer.play(before, move)
        assertEquals("the move landed on a border point", before.index(0, 5), bounced.ball)
        assertEquals("a bounce keeps the turn", before.turn, bounced.turn)
        assertEquals(1, bounced.used.size)

        val h = UndoHistory(before, 0)
        assertTrue(h.commit(bounced, 0, 1))
        val undone = h.undo()
        assertEquals(before, undone)
        assertEquals(before.ball, undone!!.ball)
        assertTrue("the line is free again", undone.used.isEmpty())
        assertEquals(before.turn, undone.turn)
        assertEquals(0, h.ink)
    }

    @Test
    fun undoAfterAGoalLeavesTheGameRunning() {
        val start = PaperSoccer.start(GameOptions(board))
        val nearGoal = start.copy(ball = start.index(4, 1))
        val goal = PaperSoccer.play(nearGoal, SoccerMove(nearGoal.ball, nearGoal.index(4, 0)))
        assertNotNull(PaperSoccer.outcome(goal))
        val h = UndoHistory(nearGoal, 0)
        h.commit(goal, 0, 1)
        val undone = h.undo()!!
        assertNull(PaperSoccer.outcome(undone))
        assertEquals(start.index(4, 1), undone.ball)
    }

    // ---------- Tic Tac Toe ----------

    private fun tttState(vararg cells: Pair<Cell, Int>, turn: Int): TicTacToeState {
        val list = MutableList<Int?>(9) { null }
        var open: Int? = null
        for ((cell, owner) in cells) {
            list[cell.index] = owner
            open = cell.index
        }
        return TicTacToeState(board, list, turn = turn, open = open)
    }

    @Test
    fun undoAfterAWinLeavesTheGameRunning() {
        // A has (0,0) and (0,1); B has (1,0) and (1,1); A is to play and wins with (0,2).
        val before = tttState(Cell(0, 0) to 0, Cell(1, 0) to 1, Cell(0, 1) to 0, Cell(1, 1) to 1, turn = 0)
        val won = TicTacToe.play(before, Cell(0, 2))
        assertEquals(Outcome.Winner(0), TicTacToe.outcome(won))

        val h = UndoHistory(before, 4)
        assertTrue(h.commit(won, 4, 5))
        val undone = h.undo()
        assertEquals(before, undone)
        assertNull("the win is undone", TicTacToe.outcome(undone!!))
        assertNull("and the winning cell is free again", undone.cells[2])
        assertEquals(0, undone.turn)
        assertEquals(4, h.ink)
    }

    @Test
    fun continuationInkIsUndoneWithTheMoveThatClaimedTheCell() {
        val start = TicTacToe.start(GameOptions(board))
        val h = UndoHistory(start, 0)
        // Stroke 1 claims cell 0; strokes 2 and 3 are the rest of the same mark (state unchanged).
        val claimed = TicTacToe.play(start, Cell(0, 0))
        assertTrue(h.commit(claimed, 0, 1))
        assertFalse(h.commit(TicTacToe.play(claimed, Cell(0, 0)), 1, 2))
        assertFalse(h.commit(TicTacToe.play(claimed, Cell(0, 0)), 2, 3))
        assertEquals(3, h.ink)

        val undone = h.undo()
        assertEquals(start, undone)
        assertEquals("all three strokes of the mark are gone", 0, h.ink)
        assertFalse(h.canUndo)
    }

    @Test
    fun undoIsPerMoveNotPerStrokeForTheOtherGames() {
        val (h, _) = dotsWithHistory()
        assertEquals(3, h.ink)
        val undone = h.undo()!!
        assertEquals(2, h.ink)
        val further = h.undo()!!
        assertEquals(1, h.ink)
        assertTrue(further.horizontal[0])
        assertFalse(further.horizontal[1])
    }

    @Test
    fun aRestoredHistoryCanStillUndo() {
        val start = TicTacToe.start(GameOptions(board))
        val before = tttState(Cell(0, 0) to 0, Cell(1, 0) to 1, Cell(0, 1) to 0, Cell(1, 1) to 1, turn = 0)
        val won = TicTacToe.play(before, Cell(0, 2))
        // What a session stores: the snapshots oldest first, then the state to restore.
        val past = listOf(UndoHistory.Snapshot(start, 0), UndoHistory.Snapshot(before, 4))
        val h = UndoHistory(won, 5, past)
        assertEquals("the stored undo steps come back", past, h.snapshots)
        assertTrue(h.canUndo)
        assertEquals(before, h.undo())
        assertEquals(4, h.ink)
        assertEquals(start, h.undo())
        assertFalse(h.canUndo)
    }
}
