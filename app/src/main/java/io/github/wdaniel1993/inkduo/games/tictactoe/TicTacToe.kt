package io.github.wdaniel1993.inkduo.games.tictactoe

import io.github.wdaniel1993.inkduo.core.data.Json
import io.github.wdaniel1993.inkduo.core.data.StateCodec
import io.github.wdaniel1993.inkduo.core.data.arr
import io.github.wdaniel1993.inkduo.core.data.int
import io.github.wdaniel1993.inkduo.core.data.obj
import io.github.wdaniel1993.inkduo.core.data.toArea
import io.github.wdaniel1993.inkduo.core.data.toJson
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.BoardFit
import io.github.wdaniel1993.inkduo.core.game.Game
import io.github.wdaniel1993.inkduo.core.game.GameOptions
import io.github.wdaniel1993.inkduo.core.game.MoveResult
import io.github.wdaniel1993.inkduo.core.game.Outcome
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import io.github.wdaniel1993.inkduo.core.snap.Snap

/** A cell on the 3 x 3 grid. */
data class Cell(val row: Int, val col: Int) {
    val index: Int get() = row * 3 + col
}

/**
 * [cells] is row-major: the player who owns the cell, or null when it is free. [open] is the cell
 * claimed by the move just played: more ink drawn in it belongs to that mark, until the other
 * player plays in a free cell.
 */
data class TicTacToeState(
    val area: Area,
    val cells: List<Int?>,
    val turn: Int,
    val starter: Int = 0,
    val open: Int? = null,
)

/** Spec 4.2: three in a row. Any mark inside a cell counts; the app knows whose turn it is. */
object TicTacToe : Game<TicTacToeState, Cell> {

    /** Share of the drawn length a cell needs before the mark counts: at least 60%. */
    const val CELL_SHARE = 0.6f

    private val LINES = listOf(
        intArrayOf(0, 1, 2), intArrayOf(3, 4, 5), intArrayOf(6, 7, 8),
        intArrayOf(0, 3, 6), intArrayOf(1, 4, 7), intArrayOf(2, 5, 8),
        intArrayOf(0, 4, 8), intArrayOf(2, 4, 6),
    )

    /** A grid saved on another board fitted into [to]: one scale, centred (the cells follow the area). */
    fun rescale(state: TicTacToeState, to: Area): TicTacToeState =
        state.copy(area = BoardFit.fitted(state.area, to))

    override fun start(options: GameOptions): TicTacToeState {
        val starter = options.options["starter"]?.toIntOrNull() ?: 0
        return TicTacToeState(options.area, List(9) { null }, turn = starter, starter = starter)
    }

    override fun readMove(state: TicTacToeState, strokes: List<Stroke>): MoveResult<Cell> {
        val snap = Snap.cell(strokes, state.area, 3, 3, CELL_SHARE)
            ?: return MoveResult.Rejected("Draw your mark inside one cell")
        val index = snap.row * 3 + snap.col
        val owner = state.cells[index]
        if (outcome(state) != null) {
            // After a win the mark claimed last may still be finished while the result waits its
            // second; every other stroke on a finished board is refused.
            return if (owner != null && state.open == index) MoveResult.Accepted(Cell(snap.row, snap.col))
            else MoveResult.Rejected("The game is over")
        }
        // A stroke in the cell claimed last is more ink on that mark; any other taken cell is refused.
        if (owner != null && state.open != index) return MoveResult.Rejected("That cell is taken")
        return MoveResult.Accepted(Cell(snap.row, snap.col))
    }

    override fun play(state: TicTacToeState, move: Cell): TicTacToeState {
        require(move.row in 0..2 && move.col in 0..2) { "cell ${move.row},${move.col} is off the board" }
        val index = move.index
        if (state.cells[index] != null) {
            // More ink on the mark claimed last: it belongs to that mark and the turn stays as it
            // is; also allowed after a win, until the result is shown.
            require(state.open == index) { "cell $index is taken" }
            return state
        }
        require(outcome(state) == null) { "the game is over" }
        val cells = state.cells.toMutableList()
        cells[index] = state.turn
        return state.copy(cells = cells, turn = 1 - state.turn, open = index)
    }

    /** Whose mark ink drawn in [cell] belongs to: the cell's owner, or the player to move in a free cell. */
    fun inkOwner(state: TicTacToeState, cell: Cell): Int = state.cells[cell.index] ?: state.turn

    /** The three cells of the winning line, or null when nobody has three in a row yet. */
    fun winningLine(state: TicTacToeState): List<Int>? {
        for (line in LINES) {
            val first = state.cells[line[0]]
            if (first != null && state.cells[line[1]] == first && state.cells[line[2]] == first) return line.toList()
        }
        return null
    }

    override fun outcome(state: TicTacToeState): Outcome? {
        val winner = winningLine(state)?.firstOrNull()?.let { state.cells[it] }
        if (winner != null) return Outcome.Winner(winner)
        return if (state.cells.all { it != null }) Outcome.Draw else null
    }

    /** A rematch with the other player starting (spec 4.2). */
    fun rematch(state: TicTacToeState): TicTacToeState = start(
        GameOptions(state.area, mapOf("starter" to (1 - state.starter).toString())),
    )
}

object TicTacToeCodec : StateCodec<TicTacToeState> {
    override val gameId = "ticTacToe"

    override fun encode(state: TicTacToeState): Json = obj(
        "area" to state.area.toJson(),
        "cells" to arr(state.cells.map { cell -> if (cell == null) Json.Null else Json.Num(cell.toDouble()) }),
        "turn" to Json.Num(state.turn.toDouble()),
        "starter" to Json.Num(state.starter.toDouble()),
        "open" to (state.open?.let { Json.Num(it.toDouble()) } ?: Json.Null),
    )

    override fun decode(json: Json): TicTacToeState {
        val o = json as Json.Obj
        val state = TicTacToeState(
            area = o.obj("area").toArea(),
            cells = o.arr("cells").items.map { cell -> (cell as? Json.Num)?.value?.toInt() },
            turn = o.int("turn"),
            starter = o.int("starter"),
            // Absent in a session saved before lift to play: nothing is open then.
            open = (o.fields["open"] as? Json.Num)?.value?.toInt(),
        )
        require(state.cells.size == 9) { "a 3 x 3 board needs 9 cells, got ${state.cells.size}" }
        require(state.cells.all { it == null || it == 0 || it == 1 }) { "a cell belongs to player 0 or 1" }
        require(state.turn in 0..1) { "turn out of range: ${state.turn}" }
        require(state.starter in 0..1) { "starter out of range: ${state.starter}" }
        require(state.open == null || (state.open in 0..8 && state.cells[state.open] != null)) {
            "open cell ${state.open} is not a claimed cell"
        }
        return state
    }
}
