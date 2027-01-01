package io.github.wdaniel1993.inkduo.app

import io.github.wdaniel1993.inkduo.R
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import io.github.wdaniel1993.inkduo.core.bot.SimBot
import io.github.wdaniel1993.inkduo.core.bot.BotLevel
import io.github.wdaniel1993.inkduo.core.bot.Bot
import io.github.wdaniel1993.inkduo.app.boards.BoardPainter
import io.github.wdaniel1993.inkduo.app.boards.SimPainter
import io.github.wdaniel1993.inkduo.core.data.StateCodec
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.Game
import io.github.wdaniel1993.inkduo.core.game.GameOptions
import io.github.wdaniel1993.inkduo.core.game.Outcome
import io.github.wdaniel1993.inkduo.games.sim.Sim
import io.github.wdaniel1993.inkduo.games.sim.SimCodec
import io.github.wdaniel1993.inkduo.games.sim.SimEdge
import io.github.wdaniel1993.inkduo.games.sim.SimState

/** Sim (Duel): six dots in a circle; completing a triangle with your own lines loses. */
class SimActivity : BoardGameActivity<SimState, SimEdge>() {

    override val gameId = SimCodec.gameId
    override val titleRes = R.string.title_sim
    override val game: Game<SimState, SimEdge> = Sim
    override val codec: StateCodec<SimState> = SimCodec
    override val painter: BoardPainter<SimState, SimEdge> = SimPainter

    override fun newState(area: Area): SimState = Sim.start(GameOptions(Ui.boardArea(area, 1f, BOARD_INSET_DP * resources.displayMetrics.density)))

    override fun gameArea(): Area = Ui.boardArea(area(), 1f, BOARD_INSET_DP * resources.displayMetrics.density)

    override fun stateArea(state: SimState): Area = state.area

    override fun fitState(state: SimState, target: Area): SimState = Sim.rescale(state, target)

    override fun rematch(state: SimState): SimState = Sim.rematch(state.copy(area = Ui.boardArea(area(), 1f, BOARD_INSET_DP * resources.displayMetrics.density)))

    override fun turn(state: SimState): Int = state.turn

    override fun instruction(state: SimState): String = getString(R.string.how_sim)

    override fun resultText(state: SimState): String? = when (val outcome = Sim.outcome(state)) {
        null -> null
        is Outcome.Winner -> {
            val loser = 1 - outcome.player
            getString(R.string.result_sim_loses, nameOf(loser))
        }
        Outcome.Draw -> getString(R.string.result_draw)
        is Outcome.Scored -> null
    }


    private val bot = SimBot()
    override fun botFor(level: BotLevel): Bot<SimState, SimEdge> = bot
    override fun botStroke(state: SimState, move: SimEdge): Stroke = BotInk.line(state.dot(move.a), state.dot(move.b))

    companion object {
        const val BOARD_INSET_DP = 48
    }
}
