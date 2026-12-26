package io.github.wdaniel1993.inkduo.app

import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import io.github.wdaniel1993.inkduo.R
import io.github.wdaniel1993.inkduo.app.boards.BoardPainter
import io.github.wdaniel1993.inkduo.app.boards.PaperSoccerPainter
import io.github.wdaniel1993.inkduo.core.data.StateCodec
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.Game
import io.github.wdaniel1993.inkduo.core.game.GameOptions
import io.github.wdaniel1993.inkduo.core.game.Outcome
import io.github.wdaniel1993.inkduo.games.papersoccer.PaperSoccer
import io.github.wdaniel1993.inkduo.games.papersoccer.PaperSoccerCodec
import io.github.wdaniel1993.inkduo.games.papersoccer.PaperSoccerState
import io.github.wdaniel1993.inkduo.games.papersoccer.SoccerMove

class PaperSoccerActivity : BoardGameActivity<PaperSoccerState, SoccerMove>() {

    override val gameId = PaperSoccerCodec.gameId
    override val titleRes = R.string.title_papersoccer
    override val game: Game<PaperSoccerState, SoccerMove> = PaperSoccer
    override val codec: StateCodec<PaperSoccerState> = PaperSoccerCodec

    private val soccerPainter = PaperSoccerPainter()
    override val painter: BoardPainter<PaperSoccerState, SoccerMove> get() = soccerPainter

    /**
     * A pitch of 8 : 10 squares, inset from the view edges so every outer point is fully visible
     * and reachable, with square cells (one snap tolerance fits both axes).
     */
    override fun newState(area: Area): PaperSoccerState = PaperSoccer.start(GameOptions(inset(area)))

    /** A saved pitch of another shape, or on a different board rectangle, is not ours. */
    override fun validRestored(state: PaperSoccerState): Boolean =
        state.cols == PaperSoccer.COLS && state.rows == PaperSoccer.ROWS && state.area.isCloseTo(inset(area()))

    /** A rematch on the current board, with the other player starting. */
    override fun rematch(state: PaperSoccerState): PaperSoccerState = PaperSoccer.rematch(state, inset(area()))

    private fun inset(area: Area): Area =
        Ui.boardArea(area, PaperSoccer.COLS.toFloat() / PaperSoccer.ROWS, BOARD_INSET_DP * resources.displayMetrics.density)

    override fun turn(state: PaperSoccerState): Int = state.turn

    override fun instruction(state: PaperSoccerState): String = getString(R.string.how_soccer)

    /** A bounce leaves the turn with the same player: say so. */
    override fun effectText(before: PaperSoccerState, after: PaperSoccerState, move: SoccerMove): String? =
        if (PaperSoccer.outcome(after) == null && after.turn == before.turn) getString(R.string.effect_bounce) else null

    override fun resultText(state: PaperSoccerState): String? {
        val outcome = PaperSoccer.outcome(state) as? Outcome.Winner ?: return null
        val winner = Ui.playerName(this, outcome.player)
        return if (state.isGoalPoint(state.ball)) getString(R.string.soccer_goal, winner)
        else getString(R.string.soccer_stuck, winner)
    }

    /** The ticks that show legal moves can be turned off (spec 4.5). */
    override fun extraButtons(row: LinearLayout) {
        val ticks = Ui.button(this, getString(R.string.button_ticks)) {
            soccerPainter.ticks = !soccerPainter.ticks
            updateScreen()
        }
        row.addView(ticks, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
    }

    companion object {
        const val BOARD_INSET_DP = 32
    }
}
