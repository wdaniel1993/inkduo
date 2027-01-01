package io.github.wdaniel1993.inkduo.app

import io.github.wdaniel1993.inkduo.R
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import io.github.wdaniel1993.inkduo.core.bot.DotsAndBoxesBot
import io.github.wdaniel1993.inkduo.core.bot.BotLevel
import io.github.wdaniel1993.inkduo.core.bot.Bot
import io.github.wdaniel1993.inkduo.app.boards.BoardPainter
import io.github.wdaniel1993.inkduo.app.boards.DotsAndBoxesPainter
import io.github.wdaniel1993.inkduo.core.data.StateCodec
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.Game
import io.github.wdaniel1993.inkduo.core.game.GameOptions
import io.github.wdaniel1993.inkduo.core.game.Outcome
import io.github.wdaniel1993.inkduo.games.dotsandboxes.DotsAndBoxes
import io.github.wdaniel1993.inkduo.games.dotsandboxes.DotsAndBoxesCodec
import io.github.wdaniel1993.inkduo.games.dotsandboxes.DotsAndBoxesState
import io.github.wdaniel1993.inkduo.games.dotsandboxes.Edge

class DotsAndBoxesActivity : BoardGameActivity<DotsAndBoxesState, Edge>() {

    override val gameId = DotsAndBoxesCodec.gameId
    override val titleRes = R.string.title_dotsandboxes
    override val game: Game<DotsAndBoxesState, Edge> = DotsAndBoxes
    override val codec: StateCodec<DotsAndBoxesState> = DotsAndBoxesCodec
    override val painter: BoardPainter<DotsAndBoxesState, Edge> = DotsAndBoxesPainter

    private val dots: Int
        get() = if (intent.getBooleanExtra(EXTRA_QUICK, false)) DotsAndBoxes.QUICK_DOTS else DotsAndBoxes.DOTS

    /** The 6 x 6 and the quick 4 x 4 board keep separate sessions, so switching modes loses nothing. */
    override val sessionKey: String get() = DotsAndBoxes.sessionKey(dots)

    /**
     * A square board inset from the view edges, so every outer dot is fully visible and easy to
     * reach and the dot spacing (and the snap tolerance) matches on both axes.
     */
    override fun newState(area: Area): DotsAndBoxesState =
        DotsAndBoxes.start(GameOptions(inset(area), mapOf("size" to dots.toString())))

    /** A session of another board size is not ours; another board rectangle is fitted to this one. */
    override fun validRestored(state: DotsAndBoxesState): Boolean = state.size == dots

    override fun gameArea(): Area = inset(area())

    override fun stateArea(state: DotsAndBoxesState): Area = state.area

    override fun fitState(state: DotsAndBoxesState, target: Area): DotsAndBoxesState = DotsAndBoxes.rescale(state, target)

    /** A rematch on the current board, with the other player starting. */
    override fun rematch(state: DotsAndBoxesState): DotsAndBoxesState = DotsAndBoxes.rematch(state, inset(area()))

    private fun inset(area: Area): Area = Ui.boardArea(area, 1f, BOARD_INSET_DP * resources.displayMetrics.density)

    override fun turn(state: DotsAndBoxesState): Int = state.turn

    override fun instruction(state: DotsAndBoxesState): String = getString(R.string.how_dnb)

    /** The box count on each player's card. */
    override fun badge(state: DotsAndBoxesState, player: Int): String =
        state.owners.count { it == player }.toString()

    /** A closed box says so: "Box! Go again" (or two at once). */
    override fun effectText(before: DotsAndBoxesState, after: DotsAndBoxesState, move: Edge): String? {
        return when (DotsAndBoxes.newBoxes(before, after)) {
            1 -> getString(R.string.effect_box)
            2 -> getString(R.string.effect_two_boxes)
            else -> null
        }
    }

    override fun resultText(state: DotsAndBoxesState): String? {
        val outcome = DotsAndBoxes.outcome(state) as? Outcome.Scored ?: return null
        val a = outcome.scores[0]
        val b = outcome.scores[1]
        return if (a >= b) getString(R.string.dnb_result, nameOf(0), a, b)
        else getString(R.string.dnb_result, nameOf(1), b, a)
    }


    private val bot = DotsAndBoxesBot()
    override fun botFor(level: BotLevel): Bot<DotsAndBoxesState, Edge> = bot
    override fun botStroke(state: DotsAndBoxesState, move: Edge): Stroke {
        val a = state.dot(move.row, move.col)
        val b = if (move.horizontal) state.dot(move.row, move.col + 1) else state.dot(move.row + 1, move.col)
        return BotInk.line(a, b)
    }

    companion object {
        const val GAME_ID = "dotsAndBoxes"
        const val EXTRA_QUICK = "quick"
        const val BOARD_INSET_DP = 48
    }
}
