package io.github.wdaniel1993.inkduo.app

import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import io.github.wdaniel1993.inkduo.R
import io.github.wdaniel1993.inkduo.app.boards.BoardPainter
import io.github.wdaniel1993.inkduo.app.boards.SinkFleetPainter
import io.github.wdaniel1993.inkduo.core.bot.Bot
import io.github.wdaniel1993.inkduo.core.bot.BotLevel
import io.github.wdaniel1993.inkduo.core.bot.SinkFleetBot
import io.github.wdaniel1993.inkduo.core.data.StateCodec
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.Game
import io.github.wdaniel1993.inkduo.core.game.GameOptions
import io.github.wdaniel1993.inkduo.core.game.Outcome
import io.github.wdaniel1993.inkduo.core.ink.InkPoint
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import io.github.wdaniel1993.inkduo.games.sinkfleet.SinkFleet
import io.github.wdaniel1993.inkduo.games.sinkfleet.SinkFleetCodec
import io.github.wdaniel1993.inkduo.games.sinkfleet.SinkFleetGeometry
import io.github.wdaniel1993.inkduo.games.sinkfleet.SinkFleetState
import io.github.wdaniel1993.inkduo.games.sinkfleet.SinkMove
import io.github.wdaniel1993.inkduo.games.sinkfleet.SinkPhase
import java.util.Random

/**
 * Sink the Fleet (duel): an 8 x 8 sea each. Two players on one tablet place a fleet behind a
 * handover page each and shoot three shots a turn; against Owl there is no handover, Owl's fleet
 * is placed unseen and Owl only ever decides from what a player may see (`SinkFleetPlayerView`).
 *
 * Everything on the board is drawn from the state ([SinkFleetPainter]) — a lifted stroke only
 * changes the state and leaves no ink — so the two seas never show a stroke the state does not
 * allow: the other fleet appears only where it sank. While the results of a turn are on the
 * screen the pen is off and Undo is gone; after each handover the undo steps are dropped too.
 */
class SinkFleetActivity : BoardGameActivity<SinkFleetState, SinkMove>() {

    override val gameId = SinkFleetCodec.gameId
    override val titleRes = R.string.title_sinkfleet
    override val game: Game<SinkFleetState, SinkMove> = SinkFleet
    override val codec: StateCodec<SinkFleetState> = SinkFleetCodec
    override val painter: BoardPainter<SinkFleetState, SinkMove> = SinkFleetPainter

    /** No committed ink: the painter draws both seas from the state alone. */
    override val showsInk: Boolean get() = false

    private val density get() = resources.displayMetrics.density
    private val widthDp get() = resources.displayMetrics.widthPixels / density

    /**
     * Narrow pages (every phone, 600 x 800 dp and every window wider than tall) drop the score
     * line and the two player cards so the seas — and with them the cells — stay large: the turn
     * then lives in the status line. The tablet (992 dp) keeps the duel's cards.
     */
    private val narrow: Boolean get() = widthDp < 900f

    override val showDuelHeader: Boolean get() = !narrow
    override val pageMarginDp: Int get() = if (narrow) 16 else Design.MARGIN_DP
    override val compactPage: Boolean get() = narrow && ShortPage.isShort(pageHeightDp)
    override fun toolRowHeightDp(): Int = if (compactPage) ShortPage.MIN_ROW_DP else Ui.CONTROL_DP

    private var handover: HandoverView? = null
    private var handoverUp = false
    /** The player whose turn the screen was last unlocked for (two players on one tablet). */
    private var seenActor: Int? = null
    private var actionButton: Button? = null
    private var undoButton: Button? = null
    /** The position the undo steps were last dropped for (results on the screen, a handover). */
    private var undoDroppedFor: SinkFleetState? = null

    internal val handoverUpForTest: Boolean get() = handoverUp
    internal fun handoverViewForTest(): HandoverView? = handover

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The hidden fleets live in this window: no system screenshot and no app-switcher
        // picture of it (the handover page covers the screen while the app is away as well).
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        val content = findViewById<ViewGroup>(android.R.id.content)
        val root = content.getChildAt(0) as? ViewGroup ?: return
        val page = HandoverView(this)
        page.onReady = { unlockHandover() }
        page.onMenu = { openGameMenu() }
        // Above the game screen, below the "Who is playing?" page the base class added after it.
        root.addView(page, 1, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        handover = page
    }

    override fun newState(area: Area): SinkFleetState =
        SinkFleet.start(GameOptions(area, mapOf("starter" to "0")))

    override fun rematch(state: SinkFleetState): SinkFleetState = SinkFleet.rematch(state)

    /** A saved game from another window is fitted to these seas; only the fleet and the sea count decide if it is ours. */
    override fun stateArea(state: SinkFleetState): Area = state.area

    override fun fitState(state: SinkFleetState, target: Area): SinkFleetState = SinkFleet.rescale(state, target)

    override fun hasSomethingToSave(state: SinkFleetState): Boolean =
        state.phase != SinkPhase.PLACE || state.fleets[0].isNotEmpty() || state.fleets[1].isNotEmpty()

    override fun turn(state: SinkFleetState): Int = state.turn

    // ---------- texts ----------

    override fun instruction(state: SinkFleetState): String = when (state.phase) {
        SinkPhase.PLACE -> getString(R.string.sinkfleet_place_ship)
        SinkPhase.SHOOT, SinkPhase.RESULTS -> getString(R.string.sinkfleet_shoot)
        SinkPhase.OVER -> ""
    }

    override fun defaultStatus(state: SinkFleetState): String = when (state.phase) {
        SinkPhase.RESULTS -> getString(R.string.sinkfleet_tap_done)
        SinkPhase.SHOOT -> if (showDuelHeader) {
            getString(R.string.sinkfleet_shots_left, SinkFleet.shotsThisTurn(state) - state.pending.size, SinkFleet.shotsThisTurn(state))
        } else {
            getString(R.string.sinkfleet_status_shoot, nameOf(state.turn))
        }
        SinkPhase.PLACE -> if (showDuelHeader) "" else getString(R.string.sinkfleet_status_place, nameOf(state.turn))
        SinkPhase.OVER -> ""
    }

    override fun resultText(state: SinkFleetState): String? = when (val outcome = SinkFleet.outcome(state)) {
        is Outcome.Winner -> getString(R.string.result_win, nameOf(outcome.player))
        Outcome.Draw -> getString(R.string.result_draw)
        else -> null
    }

    // ---------- the row under the board: Undo, New game, and the one action of the moment ----------

    override fun extraButtons(row: LinearLayout) {
        undoButton = row.getChildAt(0) as? Button
        val action = Ui.button(this, getString(R.string.sinkfleet_place_for_me)) { onAction() }
        val height = Design.dp(this, toolRowHeightDp())
        val gap = Design.dp(this, Design.GAP_DP)
        row.addView(action, LinearLayout.LayoutParams(0, height, 1f).apply { marginStart = gap })
        actionButton = action
    }

    private fun onAction() {
        val s = currentGameState ?: return
        if (handoverUp) return
        when {
            s.phase == SinkPhase.RESULTS -> finishHere(SinkFleet.done(s))
            s.phase == SinkPhase.PLACE && SinkFleet.fleetComplete(s, s.turn) -> readyUp(s)
            s.phase == SinkPhase.PLACE -> {
                val next = SinkFleet.autoPlace(s, Random())
                finishHere(next)
            }
        }
    }

    /**
     * The placer has laid the whole fleet. Two players: the other player places next (or the
     * starter shoots) — [stateShown] puts the handover page up. Against Owl its fleet is placed
     * for it at random, unseen, and the shooting starts at once.
     */
    private fun readyUp(s: SinkFleetState) {
        var next = SinkFleet.ready(s)
        if (owlMode && next.phase == SinkPhase.PLACE) {
            next = SinkFleet.autoPlace(next, Random())
            next = SinkFleet.ready(next)
        }
        finishHere(next)
    }

    private fun updateAction(state: SinkFleetState?) {
        val b = actionButton ?: return
        if (state == null) {
            b.visibility = View.INVISIBLE
            return
        }
        val label: String = when {
            state.phase == SinkPhase.RESULTS -> getString(R.string.sinkfleet_done)
            state.phase == SinkPhase.PLACE && SinkFleet.fleetComplete(state, state.turn) -> getString(R.string.sinkfleet_ready)
            state.phase == SinkPhase.PLACE -> getString(R.string.sinkfleet_place_for_me)
            else -> ""
        }
        b.visibility = if (label.isEmpty()) View.INVISIBLE else View.VISIBLE
        b.text = label
        b.contentDescription = label
        b.isEnabled = label.isNotEmpty() && !handoverUp
    }

    // ---------- handover (two players on one tablet) ----------

    /** Whose view the screen shows: the placer, the shooter (also while results show); none at the end. */
    private fun actorOf(state: SinkFleetState): Int? = if (state.phase == SinkPhase.OVER) null else state.turn

    private fun showHandoverFor(state: SinkFleetState, actor: Int) {
        val page = handover ?: return
        if (seenActor != actor) {
            // Another player takes the tablet: the undo steps of the last one end here, so
            // nobody can undo the other player's placement or shots across a handover.
            resetUndo(state)
            undoButton?.isEnabled = false
            undoDroppedFor = null
        }
        handoverUp = true
        seenActor = actor
        pen.setPaused(true)
        val line = when (state.phase) {
            SinkPhase.PLACE -> getString(R.string.sinkfleet_handover_place)
            else -> getString(R.string.sinkfleet_handover_shoot)
        }
        page.show(getString(R.string.handover_to, nameOf(actor)), line, actor, getString(titleRes))
        updateAction(state)
    }

    /** "I'm ready": the page goes away and the pen comes back after the screen is refreshed. */
    private fun unlockHandover() {
        val page = handover ?: return
        page.hide()
        handoverUp = false
        updateAction(currentGameState)
        updateScreen(full = true)
        pen.resumeAfterRedraw()
    }

    /** The choice page started a game (new or continued): the seas wait behind the handover page. */
    override fun freshFromPage() {
        seenActor = null
    }

    /** Leaving the app mid-game: the handover page covers both seas, the app switcher included. */
    override fun onPause() {
        super.onPause()
        if (isFinishing || owlMode) return
        val s = currentGameState ?: return
        val actor = actorOf(s) ?: return
        if (!handoverUp) showHandoverFor(s, actor)
    }

    /** True when the pen may draw: not behind the handover page, not while results are on the screen. */
    override fun penGateOpen(): Boolean {
        if (handoverUp) return false
        val s = currentGameState ?: return false
        if (s.phase == SinkPhase.RESULTS || s.phase == SinkPhase.OVER) return false
        return super.penGateOpen()
    }

    /**
     * Undo takes back the last ship (until Ready) or the last shot of this turn. It is gone once
     * the results of a turn are on the screen and across every handover, and never takes back
     * Owl's own shots.
     */
    override val undoAllowed: Boolean
        get() = if (handoverUp) false else when (val s = currentGameState) {
            null -> false
            else -> when (s.phase) {
                SinkPhase.PLACE -> true
                SinkPhase.SHOOT -> !(owlMode && s.turn == 1)
                else -> false
            }
        }

    // ---------- state shown ----------

    override fun stateShown(state: SinkFleetState) {
        dropUndoAtBoundary(state)
        if (!owlMode) {
            val actor = actorOf(state)
            if (actor == null) {
                // The game is over (a result or a draw): the next game starts with a page again.
                seenActor = null
                if (handoverUp) {
                    handover?.hide()
                    handoverUp = false
                }
            } else if (handoverUp && seenActor != actor) {
                // Restart / Play again while a page was up: the page names the new player now.
                showHandoverFor(state, actor)
            } else if (actor != seenActor && !handoverUp) {
                showHandoverFor(state, actor)
            }
        } else if (handoverUp) {
            handover?.hide()
            handoverUp = false
        }
        updateAction(state)
    }

    /**
     * The undo steps end where a turn ends: the moment the results of a turn show, the start of a
     * shooting turn (after the handover) and the end of the game. Identity, not equality: a
     * Restart that lands on the same position must still drop the old steps.
     */
    private fun dropUndoAtBoundary(state: SinkFleetState) {
        val boundary = state.phase == SinkPhase.RESULTS || state.phase == SinkPhase.OVER ||
            (state.phase == SinkPhase.SHOOT && state.pending.isEmpty())
        if (!boundary || undoDroppedFor === state) return
        undoDroppedFor = state
        resetUndo(state)
        undoButton?.isEnabled = false
    }

    // ---------- Owl ----------

    private val bot = SinkFleetBot()

    override fun botFor(level: BotLevel): Bot<SinkFleetState, SinkMove> = bot

    /** Owl's shot: a cross in the cell it shoots at. */
    override fun botStroke(state: SinkFleetState, move: SinkMove): Stroke? {
        if (move !is SinkMove.Shoot) return null
        val sea = SinkFleetGeometry.seas(state.area).big
        if (sea.width <= 0f) return null
        val c = SinkFleetGeometry.cellCenter(sea, move.cell)
        val r = SinkFleetGeometry.cellSize(sea) * 0.28f
        return Stroke(
            listOf(
                InkPoint(c.x - r, c.y - r, 1f), InkPoint(c.x + r, c.y + r, 1f),
                InkPoint(c.x + r, c.y - r, 1f), InkPoint(c.x - r, c.y + r, 1f),
            ),
        )
    }

    // ---------- tests ----------

    internal fun actionLabelForTest(): String = actionButton?.text?.toString() ?: ""
    internal fun actionVisibleForTest(): Boolean = actionButton?.visibility == View.VISIBLE
    internal fun undoEnabledForTest(): Boolean = undoButton?.isEnabled == true
    internal fun handoverTextForTest(): Pair<String, String>? {
        val page = handover ?: return null
        return if (handoverUp) page.titleTextForTest() to page.lineTextForTest() else null
    }

    companion object {
        /** The window keeps its content out of system screenshots and the app switcher. */
        fun isSecure(window: android.view.Window): Boolean =
            (window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE) != 0
    }
}
