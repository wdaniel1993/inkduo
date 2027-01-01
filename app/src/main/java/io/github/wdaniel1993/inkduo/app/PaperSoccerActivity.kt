package io.github.wdaniel1993.inkduo.app

import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import io.github.wdaniel1993.inkduo.R
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import io.github.wdaniel1993.inkduo.core.bot.PaperSoccerBot
import io.github.wdaniel1993.inkduo.core.bot.BotLevel
import io.github.wdaniel1993.inkduo.core.bot.Bot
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

    /**
     * A saved pitch is ours when it has the right shape and still fits the board (the board size
     * itself is fitted first: [fitState]). Since v0.4.0 the goal bands are 0.5 cells instead of
     * 1.6, so a 0.3.0 pitch rectangle is smaller but sits inside the same board: keep it (and its
     * hand-drawn ink) instead of starting a fresh game.
     */
    override fun validRestored(state: PaperSoccerState): Boolean {
        if (state.cols != PaperSoccer.COLS || state.rows != PaperSoccer.ROWS) return false
        val boardRect = area()
        val a = state.area
        return a.width > 0f && a.height > 0f &&
            a.left >= boardRect.left - 1f && a.top >= boardRect.top - 1f &&
            a.right <= boardRect.right + 1f && a.bottom <= boardRect.bottom + 1f
    }

    override fun gameArea(): Area = inset(area())

    override fun stateArea(state: PaperSoccerState): Area = state.area

    override fun fitState(state: PaperSoccerState, target: Area): PaperSoccerState = PaperSoccer.rescale(state, target)

    /** A rematch on the current board, with the other player starting. */
    override fun rematch(state: PaperSoccerState): PaperSoccerState = PaperSoccer.rematch(state, inset(area()))

    private fun inset(area: Area): Area = pitchArea(area, resources.displayMetrics.density)

    override fun turn(state: PaperSoccerState): Int = state.turn

    override fun instruction(state: PaperSoccerState): String = getString(R.string.how_soccer)

    /** A bounce leaves the turn with the same player: say so. */
    override fun effectText(before: PaperSoccerState, after: PaperSoccerState, move: SoccerMove): String? =
        if (PaperSoccer.bounced(before, after)) getString(R.string.effect_bounce) else null

    override fun resultText(state: PaperSoccerState): String? {
        val outcome = PaperSoccer.outcome(state) as? Outcome.Winner ?: return null
        val winner = nameOf(outcome.player)
        return if (state.isGoalPoint(state.ball)) getString(R.string.soccer_goal, winner)
        else getString(R.string.soccer_stuck, winner)
    }

    /** The ticks that show legal moves can be turned off and on (spec 4.5). */
    override fun extraButtons(row: LinearLayout) {
        lateinit var toggle: android.widget.Button
        toggle = Ui.button(this, getString(if (soccerPainter.ticks) R.string.button_hide_moves else R.string.button_show_moves)) {
            soccerPainter.ticks = !soccerPainter.ticks
            toggle.text = getString(if (soccerPainter.ticks) R.string.button_hide_moves else R.string.button_show_moves)
            updateScreen()
        }
        row.addView(
            toggle,
            LinearLayout.LayoutParams(0, Design.dp(this, Ui.CONTROL_DP), 1f).apply { marginStart = Design.dp(this@PaperSoccerActivity, Design.GAP_DP) },
        )
    }


    private val bot = PaperSoccerBot()
    override fun botFor(level: BotLevel): Bot<PaperSoccerState, SoccerMove> = bot
    override fun botStroke(state: PaperSoccerState, move: SoccerMove): Stroke = BotInk.line(state.point(move.from), state.point(move.to))

    companion object {
        const val BOARD_INSET_DP = 48
        /** Goal box height in grid cells, above and below the pitch. */
        const val GOAL_BOX_CELLS = 0.5f
        /** Extra room on the pitch side of each goal band so the label keeps 6 dp off the outline. */
        const val PAD_DP = 7.5f

        /**
         * The pitch rectangle inside [area], centred, leaving room above and below for the two
         * goal boxes (each 0.5 cells deep) so no game line ever runs over their colour.
         */
        fun pitchArea(area: Area, density: Float): Area {
            val m = 8f * density
            val availW = (area.width - 2 * m).coerceAtLeast(1f)
            val availH = (area.height - 2 * m).coerceAtLeast(1f)
            val factor = 1f + 2f * GOAL_BOX_CELLS / PaperSoccer.ROWS
            val pad = PAD_DP * density
            val pitchH = minOf((availH - 2f * pad).coerceAtLeast(1f) / factor, availW * PaperSoccer.ROWS / PaperSoccer.COLS)
            val pitchW = pitchH * PaperSoccer.COLS / PaperSoccer.ROWS
            val band = pitchH / PaperSoccer.ROWS * GOAL_BOX_CELLS + pad
            val totalH = pitchH + 2f * band
            val left = area.left + (area.width - pitchW) / 2f
            val top = area.top + (area.height - totalH) / 2f + band
            return Area(left, top, left + pitchW, top + pitchH)
        }
    }
}
