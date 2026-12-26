package io.github.wdaniel1993.inkduo.app

import io.github.wdaniel1993.inkduo.R
import io.github.wdaniel1993.inkduo.app.boards.BoardPainter
import io.github.wdaniel1993.inkduo.app.boards.TicTacToePainter
import io.github.wdaniel1993.inkduo.core.data.StateCodec
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.Game
import io.github.wdaniel1993.inkduo.core.game.GameOptions
import io.github.wdaniel1993.inkduo.core.game.Outcome
import io.github.wdaniel1993.inkduo.games.tictactoe.Cell
import io.github.wdaniel1993.inkduo.games.tictactoe.TicTacToe
import io.github.wdaniel1993.inkduo.games.tictactoe.TicTacToeCodec
import io.github.wdaniel1993.inkduo.games.tictactoe.TicTacToeState

class TicTacToeActivity : BoardGameActivity<TicTacToeState, Cell>() {

    override val gameId = TicTacToeCodec.gameId
    override val game: Game<TicTacToeState, Cell> = TicTacToe
    override val codec: StateCodec<TicTacToeState> = TicTacToeCodec
    override val painter: BoardPainter<TicTacToeState, Cell> = TicTacToePainter

    override fun newState(area: Area): TicTacToeState = TicTacToe.start(GameOptions(area))

    /** A saved grid on another board rectangle would put the cells in the wrong place. */
    override fun validRestored(state: TicTacToeState): Boolean = state.area.isCloseTo(area())

    override fun rematch(state: TicTacToeState): TicTacToeState = TicTacToe.rematch(state)

    override fun turn(state: TicTacToeState): Int = state.turn

    /** More strokes in the cell claimed last are that mark's ink (spec 4.2). */
    override fun inkOwner(state: TicTacToeState, move: Cell): Int = TicTacToe.inkOwner(state, move)

    /** Let the last mark land for a second before the result is shown. */
    override val resultDelayMs: Long = 1000L

    /** Keep the pen on while a mark is being drawn: redraw once the pen has rested a moment. */
    override val redrawDelayMs: Long = 400L

    override fun defaultStatus(state: TicTacToeState): String =
        getString(R.string.ttt_status, Ui.playerName(this, state.turn))

    override fun resultText(state: TicTacToeState): String? = when (val outcome = TicTacToe.outcome(state)) {
        null -> null
        is Outcome.Winner -> getString(R.string.result_win, Ui.playerName(this, outcome.player))
        Outcome.Draw -> getString(R.string.result_draw)
        is Outcome.Scored -> null
    }
}
