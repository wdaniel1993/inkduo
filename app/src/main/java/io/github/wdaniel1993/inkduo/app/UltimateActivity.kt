package io.github.wdaniel1993.inkduo.app

import io.github.wdaniel1993.inkduo.R
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import io.github.wdaniel1993.inkduo.core.bot.UltimateBot
import io.github.wdaniel1993.inkduo.core.bot.BotLevel
import io.github.wdaniel1993.inkduo.core.bot.Bot
import io.github.wdaniel1993.inkduo.app.boards.BoardPainter
import io.github.wdaniel1993.inkduo.app.boards.UltimatePainter
import io.github.wdaniel1993.inkduo.core.data.StateCodec
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.Game
import io.github.wdaniel1993.inkduo.core.game.GameOptions
import io.github.wdaniel1993.inkduo.core.game.Outcome
import io.github.wdaniel1993.inkduo.games.ultimate.Ultimate
import io.github.wdaniel1993.inkduo.games.ultimate.UltimateCodec
import io.github.wdaniel1993.inkduo.games.ultimate.UltimateMove
import io.github.wdaniel1993.inkduo.games.ultimate.UltimateState

/** Ultimate Tic Tac Toe (Duel): nine boards in one, lift to play, Undo as in Tic Tac Toe. */
class UltimateActivity : BoardGameActivity<UltimateState, UltimateMove>() {

    override val gameId = UltimateCodec.gameId
    override val titleRes = R.string.title_ultimate
    override val game: Game<UltimateState, UltimateMove> = Ultimate
    override val codec: StateCodec<UltimateState> = UltimateCodec
    override val painter: BoardPainter<UltimateState, UltimateMove> = UltimatePainter

    override fun newState(area: Area): UltimateState = Ultimate.start(GameOptions(area))

    override fun stateArea(state: UltimateState): Area = state.area

    override fun fitState(state: UltimateState, target: Area): UltimateState = Ultimate.rescale(state, target)

    override fun rematch(state: UltimateState): UltimateState = Ultimate.rematch(state)

    override fun turn(state: UltimateState): Int = state.turn

    /** The second stroke of an X or O is the owner's ink (guidance: any mark still counts). */
    override fun inkOwner(state: UltimateState, move: UltimateMove): Int =
        state.cells[move.board * 9 + move.cell] ?: state.turn

    /** Let the last mark land for a second before the result is shown. */
    override val resultDelayMs: Long = 1000L

    /** Keep the pen on while an X is being drawn: redraw once the pen has rested a moment. */
    override val redrawDelayMs: Long = 400L

    /** Fox is X, Owl is O, whoever starts. */
    override fun badge(state: UltimateState, player: Int): String = if (player == 0) "X" else "O"

    override fun instruction(state: UltimateState): String =
        getString(if (state.next == UltimateState.FREE) R.string.how_ultimate_free else R.string.how_ultimate_board)

    override fun resultText(state: UltimateState): String? = when (val outcome = Ultimate.outcome(state)) {
        null -> null
        is Outcome.Winner -> getString(R.string.result_win, nameOf(outcome.player))
        Outcome.Draw -> getString(R.string.result_draw)
        is Outcome.Scored -> null
    }

    private val bot = UltimateBot()
    override fun botFor(level: BotLevel): Bot<UltimateState, UltimateMove> = bot
    override fun botStroke(state: UltimateState, move: UltimateMove): Stroke = BotInk.oMark(state.cellArea(move.board, move.cell))
}
