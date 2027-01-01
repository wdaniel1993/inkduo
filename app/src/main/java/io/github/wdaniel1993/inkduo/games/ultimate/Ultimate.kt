package io.github.wdaniel1993.inkduo.games.ultimate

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

/** A cell inside one of the nine boards: [board] and [cell] are both 0..8, row-major. */
data class UltimateMove(val board: Int, val cell: Int) {
    val boardRow: Int get() = board / 3
    val boardCol: Int get() = board % 3
    val row: Int get() = cell / 3
    val col: Int get() = cell % 3
}

/**
 * Ultimate Tic Tac Toe: nine 3 x 3 boards in one big 3 x 3 board.
 *
 * [cells] is 81 entries, row-major over the big grid (r * 9 + c): the player who owns the cell or
 * null. [boards] is 9 entries: null while a small board runs, 0 or 1 when it was won, [DRAWN] when
 * it filled with no winner. [next] is the board the player to move must play in, or [FREE] to
 * choose any open board (the cell they just played on was finished).
 */
data class UltimateState(
    val area: Area,
    val cells: List<Int?>,
    val boards: List<Int?>,
    val next: Int,
    val turn: Int,
    val starter: Int = 0,
    /** The cell claimed by the last move (0..80): more ink there belongs to the same mark (X / O). */
    val open: Int? = null,
) {
    /** The pixel rectangle of small board [board]. */
    fun boardArea(board: Int): Area {
        val w = area.width / 3f
        val h = area.height / 3f
        val left = area.left + (board % 3) * w
        val top = area.top + (board / 3) * h
        return Area(left, top, left + w, top + h)
    }

    /** The pixel rectangle of [cell] inside [board]. */
    fun cellArea(board: Int, cell: Int): Area {
        val b = boardArea(board)
        val w = b.width / 3f
        val h = b.height / 3f
        val left = b.left + (cell % 3) * w
        val top = b.top + (cell / 3) * h
        return Area(left, top, left + w, top + h)
    }

    companion object {
        const val DRAWN = 2
        const val FREE = -1
    }
}

/** Spec: nine boards in one. A move's cell decides the next board; three won boards in a row win. */
object Ultimate : Game<UltimateState, UltimateMove> {

    /** Share of the drawn length a cell needs before the mark counts. */
    const val CELL_SHARE = 0.6f

    private val LINES = listOf(
        intArrayOf(0, 1, 2), intArrayOf(3, 4, 5), intArrayOf(6, 7, 8),
        intArrayOf(0, 3, 6), intArrayOf(1, 4, 7), intArrayOf(2, 5, 8),
        intArrayOf(0, 4, 8), intArrayOf(2, 4, 6),
    )

    /** Nine boards saved elsewhere fitted into [to]: one scale, centred (every cell follows the area). */
    fun rescale(state: UltimateState, to: Area): UltimateState =
        state.copy(area = BoardFit.fitted(state.area, to))

    override fun start(options: GameOptions): UltimateState {
        val starter = options.options["starter"]?.toIntOrNull() ?: 0
        return UltimateState(
            area = options.area,
            cells = List(81) { null },
            boards = List(9) { null },
            next = UltimateState.FREE,
            turn = starter,
            starter = starter,
        )
    }

    override fun readMove(state: UltimateState, strokes: List<Stroke>): MoveResult<UltimateMove> {
        val snap = Snap.cell(strokes, state.area, 9, 9, CELL_SHARE)
            ?: return MoveResult.Rejected("Draw your mark inside one cell")
        val board = (snap.row / 3) * 3 + snap.col / 3
        val cell = (snap.row % 3) * 3 + snap.col % 3
        val index = board * 9 + cell
        val owner = state.cells[index]
        // More ink in the cell claimed last: the second stroke of the same X or O. It stays
        // allowed until the other player claims a free cell, also after a won board or the win.
        if (owner != null && state.open == index) return MoveResult.Accepted(UltimateMove(board, cell))
        if (outcome(state) != null) return MoveResult.Rejected("The game is over")
        if (state.boards[board] != null) return MoveResult.Rejected("That board is finished")
        if (state.next != UltimateState.FREE && board != state.next) {
            return MoveResult.Rejected("Play in the framed board")
        }
        if (owner != null) return MoveResult.Rejected("That cell is taken")
        return MoveResult.Accepted(UltimateMove(board, cell))
    }

    override fun play(state: UltimateState, move: UltimateMove): UltimateState {
        require(move.board in 0..8 && move.cell in 0..8) { "cell off the board: $move" }
        val index = move.board * 9 + move.cell
        if (state.cells[index] != null) {
            require(state.open == index) { "cell $index is taken" }
            return state
        }
        require(outcome(state) == null) { "the game is over" }
        require(state.boards[move.board] == null) { "board ${move.board} is finished" }
        require(state.next == UltimateState.FREE || move.board == state.next) { "board ${move.board} is not the framed board" }
        val cells = state.cells.toMutableList()
        cells[index] = state.turn
        val boards = state.boards.toMutableList()
        val local = cells.subList(move.board * 9, move.board * 9 + 9)
        if (wonBy(local, state.turn)) {
            boards[move.board] = state.turn
        } else if (local.all { it != null }) {
            boards[move.board] = UltimateState.DRAWN
        }
        val next = if (boards[move.cell] == null) move.cell else UltimateState.FREE
        return state.copy(cells = cells, boards = boards, next = next, turn = 1 - state.turn, open = index)
    }

    override fun outcome(state: UltimateState): Outcome? {
        for (line in LINES) {
            val first = state.boards[line[0]]
            if (first != null && first != UltimateState.DRAWN && state.boards[line[1]] == first && state.boards[line[2]] == first) {
                return Outcome.Winner(first)
            }
        }
        return if (state.boards.all { it != null }) Outcome.Draw else null
    }

    /** Three of [player] in a row on the 9-cell local board [cells]. */
    fun wonBy(cells: List<Int?>, player: Int): Boolean = LINES.any { line ->
        cells[line[0]] == player && cells[line[1]] == player && cells[line[2]] == player
    }

    /** A rematch with the other player starting. */
    fun rematch(state: UltimateState): UltimateState =
        start(GameOptions(state.area, mapOf("starter" to (1 - state.starter).toString())))
}

object UltimateCodec : StateCodec<UltimateState> {
    override val gameId = "ultimate"

    override fun encode(state: UltimateState): Json = obj(
        "area" to state.area.toJson(),
        "cells" to arr(state.cells.map { c -> if (c == null) Json.Null else Json.Num(c.toDouble()) }),
        "boards" to arr(state.boards.map { b -> if (b == null) Json.Null else Json.Num(b.toDouble()) }),
        "next" to Json.Num(state.next.toDouble()),
        "turn" to Json.Num(state.turn.toDouble()),
        "starter" to Json.Num(state.starter.toDouble()),
        "open" to (state.open?.let { Json.Num(it.toDouble()) } ?: Json.Null),
    )

    override fun decode(json: Json): UltimateState {
        val o = json as Json.Obj
        val state = UltimateState(
            area = o.obj("area").toArea(),
            cells = o.arr("cells").items.map { (it as? Json.Num)?.value?.toInt() },
            boards = o.arr("boards").items.map { (it as? Json.Num)?.value?.toInt() },
            next = o.int("next"),
            turn = o.int("turn"),
            starter = (o.fields["starter"] as? Json.Num)?.value?.toInt() ?: 0,
            open = (o.fields["open"] as? Json.Num)?.value?.toInt(),
        )
        require(state.cells.size == 81) { "an ultimate board needs 81 cells, got ${state.cells.size}" }
        require(state.cells.all { it == null || it == 0 || it == 1 }) { "a cell belongs to player 0 or 1" }
        require(state.boards.size == 9) { "nine small boards, got ${state.boards.size}" }
        require(state.boards.all { it == null || it == 0 || it == 1 || it == UltimateState.DRAWN }) {
            "a board is open, won by 0 or 1, or drawn"
        }
        require(state.next == UltimateState.FREE || (state.next in 0..8 && state.boards[state.next] == null)) {
            "next board ${state.next} is not an open board"
        }
        require(state.turn in 0..1) { "turn out of range: ${state.turn}" }
        require(state.starter in 0..1) { "starter out of range: ${state.starter}" }
        require(state.open == null || (state.open in 0..80 && state.cells[state.open] != null)) {
            "open cell ${state.open} is not a claimed cell"
        }
        return state
    }
}
