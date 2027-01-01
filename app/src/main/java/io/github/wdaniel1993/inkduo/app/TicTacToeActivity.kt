package io.github.wdaniel1993.inkduo.app

import io.github.wdaniel1993.inkduo.R
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import io.github.wdaniel1993.inkduo.core.bot.TicTacToeBot
import io.github.wdaniel1993.inkduo.core.bot.BotLevel
import io.github.wdaniel1993.inkduo.core.bot.Bot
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
    override val titleRes = R.string.title_tictactoe
    override val game: Game<TicTacToeState, Cell> = TicTacToe
    override val codec: StateCodec<TicTacToeState> = TicTacToeCodec
    override val painter: BoardPainter<TicTacToeState, Cell> = TicTacToePainter

    override fun newState(area: Area): TicTacToeState = TicTacToe.start(GameOptions(area))

    /** A saved grid on another board is fitted to this one (one scale, centred); all cells follow it. */
    override fun stateArea(state: TicTacToeState): Area = state.area

    override fun fitState(state: TicTacToeState, target: Area): TicTacToeState = TicTacToe.rescale(state, target)

    override fun rematch(state: TicTacToeState): TicTacToeState = TicTacToe.rematch(state)

    override fun turn(state: TicTacToeState): Int = state.turn

    /** More strokes in the cell claimed last are that mark's ink (spec 4.2). */
    override fun inkOwner(state: TicTacToeState, move: Cell): Int = TicTacToe.inkOwner(state, move)

    /** Let the last mark land for a second before the result is shown. */
    override val resultDelayMs: Long = 1000L

    /** Keep the pen on while a mark is being drawn: redraw once the pen has rested a moment. */
    override val redrawDelayMs: Long = 400L

    /** Fox is always X, Owl is always O, whoever starts (guidance: a hint only, any mark counts). */
    override fun badge(state: TicTacToeState, player: Int): String =
        if (player == 0) "X" else "O"

    override fun instruction(state: TicTacToeState): String =
        getString(if (state.turn == 0) R.string.how_ttt_x else R.string.how_ttt_o)

    override fun turnLine(state: TicTacToeState): String = getString(R.string.your_turn_ttt, instruction(state))

    override fun resultText(state: TicTacToeState): String? = when (val outcome = TicTacToe.outcome(state)) {
        null -> null
        is Outcome.Winner -> getString(R.string.result_win, nameOf(outcome.player))
        Outcome.Draw -> getString(R.string.result_draw)
        is Outcome.Scored -> null
    }

    private val bot = TicTacToeBot()
    override fun botFor(level: BotLevel): Bot<TicTacToeState, Cell> = bot
    override fun botStroke(state: TicTacToeState, move: Cell): Stroke {
        val a = state.area
        val cw = a.width / 3f; val ch = a.height / 3f
        val cell = io.github.wdaniel1993.inkduo.core.game.Area(a.left + move.col * cw, a.top + move.row * ch, a.left + (move.col + 1) * cw, a.top + (move.row + 1) * ch)
        return BotInk.oMark(cell)
    }
}
