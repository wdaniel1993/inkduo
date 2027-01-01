package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Canvas
import android.graphics.Rect
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import io.github.wdaniel1993.inkduo.R
import io.github.wdaniel1993.inkduo.app.boards.BoardPainter
import io.github.wdaniel1993.inkduo.app.boards.BoardPaints
import io.github.wdaniel1993.inkduo.core.bot.Bot
import io.github.wdaniel1993.inkduo.core.bot.BotDeadline
import io.github.wdaniel1993.inkduo.core.bot.BotLevel
import io.github.wdaniel1993.inkduo.core.bot.BotRunner
import io.github.wdaniel1993.inkduo.core.data.Session
import io.github.wdaniel1993.inkduo.core.data.SessionSaver
import io.github.wdaniel1993.inkduo.core.data.StateCodec
import io.github.wdaniel1993.inkduo.core.data.Store
import io.github.wdaniel1993.inkduo.core.data.UndoSnapshot
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.BoardFit
import io.github.wdaniel1993.inkduo.core.game.BoardFrame
import io.github.wdaniel1993.inkduo.core.game.DrawnStroke
import io.github.wdaniel1993.inkduo.core.game.FlowEffect
import io.github.wdaniel1993.inkduo.core.game.FlowEvent
import io.github.wdaniel1993.inkduo.core.game.FlowTimer
import io.github.wdaniel1993.inkduo.core.game.Game
import io.github.wdaniel1993.inkduo.core.game.GridFlow
import io.github.wdaniel1993.inkduo.core.game.MoveResult
import io.github.wdaniel1993.inkduo.core.game.Outcome
import io.github.wdaniel1993.inkduo.core.game.StrokeOutcome
import io.github.wdaniel1993.inkduo.core.game.UndoHistory
import io.github.wdaniel1993.inkduo.core.game.styleFor
import io.github.wdaniel1993.inkduo.core.ink.Stroke

/**
 * One screen for the grid games. Lifting the pen plays the stroke (design rule 5: lift to play,
 * undo if wrong): there is no Done button, one Undo button takes back the last move and New game
 * appears only when the game is over. The rules live in a `Game`; the pen and redraw timing live
 * in the pure [GridFlow] state machine. This class only forwards events to the flow and carries
 * out the effects it returns — it keeps no timing state of its own.
 */
abstract class BoardGameActivity<S, M> : InkActivity() {

    protected abstract val gameId: String
    protected abstract val titleRes: Int
    protected abstract val game: Game<S, M>

    /** The session file this screen reads and writes; a mode with its own board keeps its own save. */
    protected open val sessionKey: String get() = gameId
    protected abstract val codec: StateCodec<S>
    protected abstract val painter: BoardPainter<S, M>

    protected abstract fun newState(area: Area): S

    /** Whose ink is next, 0 = A (solid), 1 = B (dashed). */
    protected abstract fun turn(state: S): Int

    /** The one-line instruction of the player to move ("Join two neighbouring dots"). */
    protected open fun instruction(state: S): String = ""

    /** A small badge on a player's card: the Tic Tac Toe mark (X / O) or a score. */
    protected open fun badge(state: S, player: Int): String? = null

    /** What this move did besides drawing: "Box! Go again", "Bounce! Go again"; null when plain. */
    protected open fun effectText(before: S, after: S, move: M): String? = null

    /** The status line when nothing else is shown; the turn itself lives on the player cards. */
    protected open fun defaultStatus(state: S): String = ""

    /** The result line once the game is over, null while it runs. */
    protected abstract fun resultText(state: S): String?

    /** A fresh game after a result; Tic Tac Toe flips the starting player. */
    protected open fun rematch(state: S): S = newState(area())

    /**
     * Whether a restored (already fitted to this board) session really belongs to this screen:
     * a different dot count, a pitch that does not fit, anything but the board rectangle — the
     * board size itself is fitted first ([fitState]), so a save from another window is kept.
     */
    protected open fun validRestored(state: S): Boolean = true

    /** The board rectangle a state was saved in (its own area); used to fit it into this board. */
    protected abstract fun stateArea(state: S): Area

    /** Fits a state saved on another board into [target] (one uniform scale, centred, never stretched). */
    protected abstract fun fitState(state: S, target: Area): S

    /** The board rectangle a fresh game of this screen uses on this board (grid games inset it). */
    protected open fun gameArea(): Area = area()

    /** Extra game-specific buttons for the bottom row. */
    protected open fun extraButtons(row: LinearLayout) {}

    /** The game's own items in the header menu, listed below Rules (Sprouts' "Show a move"). */
    protected open fun menuExtras(): List<Pair<String, () -> Unit>> = emptyList()

    /** Marks drawn over the ink for the game's own menu items (Sprouts' "Show a move" rings). */
    protected open fun extraOverlay(canvas: Canvas, state: S, paints: BoardPaints) {}

    /**
     * A view a screen places right under the board (Racetrack's finger pad on a phone); null for
     * the other duels.
     */
    protected open fun belowBoard(): View? = null

    /**
     * Whether the score line and the two player cards are shown. Racetrack turns them off on a
     * phone to make room for its pad; the turn then lives in the status line.
     */
    protected open val showDuelHeader: Boolean get() = true

    /**
     * True while a page the subclass shows before the first game is up (Racetrack's track page):
     * no game is created and the pen stays off until the subclass calls [begin].
     */
    protected open val setupUp: Boolean get() = false

    /**
     * Called when the choice page's New game button starts a fresh game: a screen with a setup
     * page of its own (Racetrack's track choice) opens it again for the new game.
     */
    protected open fun freshFromPage() {}

    /** Called with the state whenever the screen is synced (buttons a screen adds follow it). */
    protected open fun stateShown(state: S) {}

    /** Whose ink a stroke for [move] belongs to; Tic Tac Toe keeps the mark's owner on a second leg. */
    protected open fun inkOwner(state: S, move: M): Int = turn(state)

    /**
     * Whether the committed strokes are kept as board ink. False for a screen that draws
     * everything from the state itself (Sink the Fleet): the lifted stroke only changes the
     * state and leaves no ink behind.
     */
    protected open val showsInk: Boolean get() = true

    /** Whether Undo may be offered right now (Sink the Fleet turns it off while results show). */
    protected open val undoAllowed: Boolean get() = true

    /** Whether the current position is worth saving; a fresh, empty game is not. */
    protected open fun hasSomethingToSave(state: S): Boolean =
        board.strokeCount > 0 || history?.snapshots?.isNotEmpty() == true

    /** Drops the undo steps (a point of no return: a handover, or results on the screen). */
    protected fun resetUndo(state: S) {
        history = UndoHistory(state, board.strokeCount)
    }

    /** The page's own side margin: the design's 48 dp, or less on a narrow page the game needs wider. */
    protected open val pageMarginDp: Int get() = Design.MARGIN_DP

    /** Wait before a final result is shown; the pen stays on meanwhile. */
    protected open val resultDelayMs: Long get() = 0L

    /** Wait after a lift before the screen is redrawn (0 = redraw at once). */
    protected open val redrawDelayMs: Long get() = 0L

    /** A move still gets a full refresh every this many moves, to keep ghosting down. */
    protected open val fullEveryMoves: Int get() = 15

    protected lateinit var board: InkBoardView
        private set
    protected lateinit var pen: PenSession
        private set

    private lateinit var status: TextView
    private lateinit var scoreLine: TextView
    /** The winner whose point is currently counted for the finished position, if any. */
    private var scoredWinner: Int? = null
    private val cards = ArrayList<PlayerCardView>()
    private var timing: TextView? = null
    private lateinit var undoButton: Button
    private lateinit var newGameButton: Button
    private lateinit var store: Store
    private lateinit var saver: SessionSaver
    private val paints by lazy { BoardPaints(resources.displayMetrics.density, Design.Art(this), this) }
    private var history: UndoHistory<S>? = null
    private var exampleActive = false
    private lateinit var flow: GridFlow

    protected var owlMode: Boolean = false
        private set
    protected var owlLevel: BotLevel = BotLevel.MEDIUM
        private set
    private var modePageView: LinearLayout? = null
    private var modePageShown = false
    private var modeChoice = DuelChoice()

    /** True once a level pill was tapped on the choice page: that pick beats the stored level. */
    private var levelPickedOnPage = false
    private var modeTwo: Button? = null
    private var modeOwl: Button? = null
    private var levelButtons: List<Button> = emptyList()
    private var modeStart: Button? = null
    private var modeNew: Button? = null
    private enum class PageAction { START, CONTINUE, NEW_GAME }
    private val mainHandler: Handler by lazy { Handler(Looper.getMainLooper()) }
    private val botRunner: BotRunner<List<M>> by lazy { BotRunner(BOT_TIMEOUT_MS, deliver = { r -> mainHandler.post(r) }) }
    private var botBusy = false
    private var botToken = 0
    private var botStartedState: S? = null
    private var botStartedAt = 0L
    private var botMoves: List<M>? = null
    private lateinit var botThinkingText: String
    /** Owl's last move, marked on the board until the player draws a move of their own. */
    private var lastMoveMark: M? = null
    /** Test seam: a delay inside the background compute, to exercise the thinking label. */
    internal var botComputeDelayForTestMs: Long = 0L

    private val activeSessionKey: String get() = OpponentPrefs.sessionKey(sessionKey, if (owlMode) DuelMode.OWL else DuelMode.TWO)
    private val activeScoreKey: String get() = OpponentPrefs.scoreKey(gameId, if (owlMode) DuelMode.OWL else DuelMode.TWO)
    private val modeEnabled: Boolean get() = intent?.getBooleanExtra(EXTRA_MODE_PAGE, false) == true

    protected fun nameOf(player: Int): String =
        if (owlMode && player == 1) getString(R.string.player_b) else Ui.playerName(this, player)

    /** The active card's line; Tic Tac Toe breaks it after "Your turn:" so the X or O is not left alone. */
    protected open fun turnLine(state: S): String = getString(R.string.your_turn, instruction(state))

    protected open fun botFor(level: BotLevel): Bot<S, M>? = null
    protected open fun botStroke(state: S, move: M): Stroke? = null

    /**
     * The bot levels the choice page offers. Every duel offers Easy, Medium and Hard; Sprouts
     * offers two only, because its Hard does not beat Medium clearly (see [SproutsBot]).
     */
    protected open val botLevels: List<BotLevel> get() = listOf(BotLevel.EASY, BotLevel.MEDIUM, BotLevel.HARD)

    /** A stored or chosen level the page cannot offer falls back to the first one it does. */
    private fun offeredLevel(level: BotLevel): BotLevel = if (level in botLevels) level else botLevels.first()

    internal val owlModeForTest: Boolean get() = owlMode
    internal val owlLevelForTest: BotLevel get() = owlLevel
    internal val showingModePageForTest: Boolean get() = modePageShown
    internal fun modeView(tag: String): View? = findTagged(modePageView, tag)
    internal fun modeChoiceForTest(): DuelChoice = modeChoice
    internal fun statusTextForTest(): String = status.text.toString()
    internal val activeSessionKeyForTest: String get() = activeSessionKey
    internal val activeScoreKeyForTest: String get() = activeScoreKey
    internal fun nameForTest(player: Int): String = nameOf(player)
    internal fun lastMoveMarkForTest(): M? = lastMoveMark

    private val redrawDue = Runnable { send(FlowEvent.RedrawDue(now())) }
    private val resultDue = Runnable { send(FlowEvent.ResultDue(now())) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(this)
        saver = SessionSaver(store)
        val content = buildUi()
        val root = FrameLayout(this).apply { setBackgroundColor(Design.PAPER) }
        root.addView(content, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        modePageView = buildModePage()
        root.addView(modePageView, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        setContentView(root)
        insetScreen(root)
        flow = GridFlow(redrawDelayMs, resultDelayMs, fullEveryMoves) { stroke -> applyStroke(stroke) }
        exampleActive = !RuleCard.exampleDone(this, gameId)
        botThinkingText = getString(R.string.bot_thinking)
        RuleCard.maybeShow(this, gameId)
        pen = PenSession(this, board)
        // The screen's own gate for the pen: never while the choice page is up, the game is over
        // or it is Owl's turn (a dialog restore or a redraw resume must not bypass this).
        pen.penGate = { penGateOpen() }
        // The soccer goal box caption uses the screen's player names ("Owl" in a game against Owl).
        paints.nameOf = { player -> nameOf(player) }
        pen.chrome = listOf(status) + (if (showDuelHeader) listOf(cards[0], cards[1]) else emptyList()) + listOfNotNull(timing)
        pen.onPenDown = { send(FlowEvent.PenDown(now())) }
        pen.onPenLift = { stroke -> send(FlowEvent.PenUp(now(), stroke)) }
        pen.onRedrawn = { send(FlowEvent.FrameShown(now())) }
        pen.onTiming = { ms -> showTiming(ms) }
        pen.onCreate()
        board.underlay = { canvas -> history?.let { painter.draw(canvas, it.state, paints) } }
        board.overlay = { canvas ->
            val h = history
            if (h != null) {
                painter.overlay(canvas, h.state, paints)
                lastMoveMark?.let { painter.markMove(canvas, h.state, it, paints) }
                extraOverlay(canvas, h.state, paints)
            }
        }
        board.example = { canvas ->
            val h = history
            if (h != null && showExample()) painter.example(canvas, h.state, paints)
        }
        board.addOnLayoutChangeListener { _, l, t, r, b, _, _, _, _ ->
            if (!modePageShown && history == null && r - l > 0 && b - t > 0) begin()
        }
        initDuelMode()
        board.post { if (!modePageShown) begin() }
    }

    override fun onStart() {
        super.onStart()
        pen.onStart()
        if (history != null) startEvent()
    }

    override fun onStop() {
        cancelBot()
        send(FlowEvent.Stop(now()))
        pen.onStop()
        saver.flush()
        super.onStop()
    }

    override fun onDestroy() {
        cancelBot()
        board.removeCallbacks(redrawDue)
        board.removeCallbacks(resultDue)
        pen.onDestroy()
        saver.close()
        super.onDestroy()
    }

    /** The page height in dp a short page is decided by (the logical page, not the window). */
    protected val pageHeightDp: Float get() = resources.displayMetrics.heightPixels / resources.displayMetrics.density

    /**
     * True on a short page (600 x 800 dp, and every window wider than tall, whose page is that
     * 600 x 800 column) where a game lowers its own controls so the board keeps its share of the
     * page. Nothing changes on a taller page.
     */
    protected open val compactPage: Boolean get() = false

    /**
     * Everything on the page that is not the board, the [rows] pad rows and the Undo row, in dp:
     * the page's margins, the header, the status line, the gap above the Undo row and the
     * test-build timing label. The pad rows and the Undo row take the rest ([ShortPage.rowDp]).
     */
    protected fun chromeDp(rows: Int, padGapDp: Float): Float {
        val compact = compactPage
        var chrome = (if (compact) ShortPage.MARGIN_TOP_DP + ShortPage.MARGIN_BOTTOM_DP else Design.MARGIN_DP + Design.GAP_DP).toFloat()
        chrome += 88f // the header row
        chrome += (if (compact) ShortPage.STATUS_DP else 56).toFloat() // the status line
        chrome += if (compact) 0f else 6f // the gap above the Undo row
        if (timing != null) chrome += if (compact) ShortPage.TIMING_DP else 37.9f
        return chrome
    }

    /** The height of the Undo row: 92 dp normally, lower on a short page. */
    protected open fun toolRowHeightDp(): Int = Ui.CONTROL_DP

    private fun buildUi(): View {
        val compact = compactPage
        // Decided before the pad is built: the pad heights depend on it.
        timing = Ui.debugLabel(this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val side = Design.dp(this@BoardGameActivity, pageMarginDp)
            setPadding(
                side,
                Design.dp(this@BoardGameActivity, if (compact) ShortPage.MARGIN_TOP_DP else Design.MARGIN_DP),
                side,
                Design.dp(this@BoardGameActivity, if (compact) ShortPage.MARGIN_BOTTOM_DP else Design.GAP_DP),
            )
        }
        val header = Design.header(
            this,
            getString(titleRes),
            onBack = { finish() },
            onHelp = null,
            onRestart = { restartFromMenu() },
            onRules = { RuleCard.show(this, gameId) },
            onMenu = { openGameMenu() },
        )
        root.addView(header, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        // The running score of this duel ("Fox 3 : 2 Owl"): a fixed line so the board never resizes.
        scoreLine = Design.text(this, 23f, 600).apply {
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            tag = SCORE_TAG
        }
        val narrowScreen = resources.displayMetrics.widthPixels / resources.displayMetrics.density < 680f
        val cardHeight = Design.dp(this, if (narrowScreen) 152 else 132)
        for (player in 0..1) {
            cards.add(PlayerCardView(this))
        }
        // A phone screen may trade the score line and the player cards for room (Racetrack's pad).
        if (showDuelHeader) {
            root.addView(scoreLine, LinearLayout.LayoutParams(MATCH_PARENT, Design.dp(this, 44)).apply { topMargin = Design.dp(this@BoardGameActivity, Design.GAP_DP / 2) })
            val playerRow = rowOf(this, cards[0], cards[1])
            root.addView(playerRow, LinearLayout.LayoutParams(MATCH_PARENT, cardHeight).apply { topMargin = Design.dp(this@BoardGameActivity, Design.GAP_DP / 2) })
        }

        // The status line always keeps its height: showing a reason or a result must not resize
        // the board (that would move the ink and reopen the pen).
        status = Design.text(this, 23f, 500).apply {
            gravity = Gravity.CENTER
            tag = STATUS_TAG
        }
        root.addView(status, LinearLayout.LayoutParams(MATCH_PARENT, Design.dp(this, if (compact) ShortPage.STATUS_DP else 56)))

        board = InkBoardView(this)
        root.addView(board, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        belowBoard()?.let { extra -> root.addView(extra, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)) }

        undoButton = Ui.button(this, getString(R.string.button_undo)) { undo() }
        newGameButton = Ui.button(this, getString(R.string.button_new_game)) { confirmNewGame() }
        newGameButton.visibility = View.GONE
        val row = Ui.buttonRow(this, toolRowHeightDp(), undoButton, newGameButton)
        extraButtons(row)
        root.addView(row, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = Design.dp(this@BoardGameActivity, if (compact) 0 else 6) })
        timing?.also { label ->
            root.addView(label, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }
        return root
    }

    /**
     * The header menu: Restart, Rules, the game's own items, Back to games. Also what a page
     * drawn over the game (a handover) opens from its own menu button.
     */
    protected fun openGameMenu() {
        val wins = store.duelWins(activeScoreKey)
        Design.gameMenu(
            this,
            pen,
            onRestart = { restartFromMenu() },
            onRules = { RuleCard.show(this, gameId) },
            onBack = { finish() },
            onResetScore = if (wins.first + wins.second > 0) ({ confirmResetScore() }) else null,
            onMode = if (modeEnabled) ({ changeOpponent() }) else null,
            extra = menuExtras(),
        )
    }

    /** Creates the game (or restores the saved one) once the board is laid out. */
    protected fun begin() {
        if (modePageShown || history != null || board.width == 0 || board.height == 0) return
        val pickedOnPage = levelPickedOnPage
        levelPickedOnPage = false
        val session = store.loadSession(activeSessionKey)?.takeIf { it.game == activeSessionKey }
        val target = gameArea()
        val decoded = session?.let { s -> runCatching { codec.decode(s.state) }.getOrNull() }
        // A save from another window (board size) is fitted to this board, never ignored: one
        // uniform scale, centred — state, ink and undo steps all take the same frame.
        val frame = decoded?.let { fitFrame(stateArea(it), target) }
        val restored = decoded?.let { st ->
            (if (frame != null) fitState(st, target) else st).takeIf { validRestored(it) }
        }
        // A setup page the screen shows before the first game stays up for a new game only: the
        // choice page's Continue (a saved game) comes back over it.
        if (setupUp && restored == null) return
        board.clearStrokes()
        lastMoveMark = null
        if (session != null && restored != null) {
            // A running Owl game remembers the level it was started with, not just the last choice
            // — unless the player just picked another level on the choice page.
            if (owlMode && !pickedOnPage) {
                session.level?.let { saved -> runCatching { BotLevel.valueOf(saved) }.getOrNull()?.let { owlLevel = offeredLevel(it) } }
            }
            if (owlMode) modeChoice = DuelChoice(DuelMode.OWL, owlLevel)
            for (ink in session.ink) board.add(if (frame != null) DrawnStroke(ink.style, frame.map(ink.stroke)) else ink)
            // The undo steps come back too, fitted with the same frame; a snapshot that no longer
            // decodes is dropped.
            val past = session.undo.mapNotNull { snapshot ->
                runCatching {
                    val st = codec.decode(snapshot.state)
                    val f = fitFrame(stateArea(st), target)
                    UndoHistory.Snapshot(if (f != null) fitState(st, target) else st, snapshot.ink)
                }.getOrNull()
            }
            history = UndoHistory(restored, board.strokeCount, past)
        } else {
            history = UndoHistory(newState(area()), 0)
        }
        // A restored finished position counts only when it was saved as counted (leaving before
        // the result showed must not lose the point).
        scoredWinner = if (restored != null && resultText(restored) != null && session?.winCounted == true) winnerOf(restored) else null
        startEvent()
    }

    private fun startEvent() {
        val s = state()
        send(FlowEvent.Start(now(), s != null && resultText(s) != null))
    }

    // ---------- events in ----------

    private fun send(event: FlowEvent) {
        for (effect in flow.on(event)) apply(effect)
    }

    private fun undo() {
        if (!undoAllowed) return
        val h = history ?: return
        cancelBot()
        h.undo() ?: return
        lastMoveMark = null
        if (owlMode) {
            var guard = 0
            while (guard++ < 64 && h.canUndo && turn(h.state) == 1) h.undo()
        }
        board.truncate(h.ink)
        send(FlowEvent.Undo(now()))
    }

    private fun confirmNewGame() {
        val h = history ?: return
        val finished = h.state
        send(FlowEvent.DialogOpened(now()))
        GameDialogs.alert(
            pen,
            AlertDialog.Builder(this).setMessage(R.string.new_game_confirm).setCancelable(true),
            positive = R.string.button_new_game,
            onPositive = { dialogClosed(restarted = true, previous = finished) },
            negative = R.string.button_cancel,
            onNegative = { cancelDialog() },
            onCancel = { cancelDialog() },
        )
    }

    /** Restart from the header menu: at any moment; asks only when something has been drawn. */
    private fun restartFromMenu() {
        if (history == null) return
        cancelBot()
        if (board.strokeCount == 0) {
            startFresh()
            return
        }
        send(FlowEvent.DialogOpened(now()))
        GameDialogs.alert(
            pen,
            AlertDialog.Builder(this).setMessage(R.string.restart_confirm).setCancelable(true),
            positive = R.string.menu_restart,
            onPositive = { startFresh() },
            negative = R.string.button_cancel,
            onNegative = { cancelDialog() },
            onCancel = { cancelDialog() },
        )
    }

    /** The winner of a finished game (0 or 1), or null for a draw or a game still running. */
    private fun winnerOf(state: S): Int? = when (val outcome = game.outcome(state)) {
        is Outcome.Winner -> outcome.player
        is Outcome.Scored -> {
            val first = outcome.scores.getOrNull(0) ?: 0
            val second = outcome.scores.getOrNull(1) ?: 0
            if (first > second) 0 else if (second > first) 1 else null
        }
        else -> null
    }

    /** Reset score from the header menu: asks first, then clears this game's running score. */
    private fun confirmResetScore() {
        send(FlowEvent.DialogOpened(now()))
        GameDialogs.alert(
            pen,
            AlertDialog.Builder(this).setMessage(R.string.reset_score_confirm).setCancelable(true),
            positive = R.string.menu_reset_score,
            onPositive = {
                store.resetDuelWins(activeScoreKey)
                val h = history
                val over = h != null && resultText(h.state) != null
                // A finished position keeps its result on screen without counting the point again.
                scoredWinner = if (over) winnerOf(h!!.state) else null
                send(FlowEvent.DialogClosed(now(), false))
                updateScreen()
                // Mid-game the pen comes back after the refresh, unless the gate keeps it off
                // (Owl's turn: the pen is switched on again when Owl's answer lands).
                if (!over && penGateOpen()) pen.resumeAfterRedraw()
            },
            negative = R.string.button_cancel,
            onNegative = { cancelDialog() },
            onCancel = { cancelDialog() },
        )
    }

    /**
     * A cancelled dialog: a game still in play keeps the pen (on only after the board refreshed).
     * [GameDialogs] has already restored the pen from the current gate, so this only closes the
     * dialog in the flow (and the screen decides over/redraw).
     */
    private fun cancelDialog() {
        val over = history?.let { resultText(it.state) != null } ?: false
        send(FlowEvent.DialogClosed(now(), false, over = over))
    }

    /** A new game at once: the board is cleared and the old game cannot come back. */
    private fun startFresh() {
        if (history == null) return
        cancelBot()
        lastMoveMark = null
        // A win already counted stays counted; a fresh game starts with no result to score.
        scoredWinner = null
        board.clearStrokes()
        history = UndoHistory(newState(area()), 0)
        // The queue is in order: whatever save was still waiting is followed by the fresh state.
        send(FlowEvent.DialogClosed(now(), true))
        saveNow()
    }

    private fun dialogClosed(restarted: Boolean, previous: S?) {
        if (restarted && previous != null) {
            // Play again: same opponent and level, straight into the rematch, no choice page.
            cancelBot()
            lastMoveMark = null
            scoredWinner = null
            board.clearStrokes()
            history = UndoHistory(rematch(previous), 0)
            send(FlowEvent.DialogClosed(now(), true))
            saveNow()
            return
        }
        send(FlowEvent.DialogClosed(now(), restarted))
    }

    // ---------- effects out ----------

    private fun apply(effect: FlowEffect) {
        when (effect) {
            // A dialog, the opponent page or Owl's turn: nothing may switch the pen on behind it.
            is FlowEffect.SetPen -> pen.setPaused(!penAllowed(effect.on))
            is FlowEffect.Redraw -> {
                syncUi()
                pen.requestRedraw(effect.full, effect.region?.toRect())
            }
            is FlowEffect.StartTimer -> board.postDelayed(runnableFor(effect.timer), effect.afterMs)
            is FlowEffect.CancelTimer -> board.removeCallbacks(runnableFor(effect.timer))
            FlowEffect.Save -> saveNow()
            is FlowEffect.ShowResult -> syncUi()
            is FlowEffect.ShowReason -> syncUi()
        }
    }

    private fun runnableFor(timer: FlowTimer): Runnable = if (timer == FlowTimer.REDRAW) redrawDue else resultDue

    /**
     * Whether the pen may be on: no dialog or choice page is up and it is not Owl's turn (Owl
     * moves by itself, so the human must not draw ink before it answers).
     */
    internal fun penAllowed(on: Boolean): Boolean = on && pen.dialogDepth == 0 && penGateOpen()

    /**
     * Whether the screen allows the pen on right now: a game exists, the choice page is not up
     * and it is not Owl's turn. A decided game (Tic Tac Toe, Ultimate) keeps the pen on until
     * its result is on the screen, so the winning mark can still be extended in its open cell.
     */
    protected open fun penGateOpen(): Boolean {
        val s = history?.state ?: return false
        val overShown = resultText(s) != null && flow.resultVisible
        return !modePageShown && !owlToMove() && !overShown
    }

    /** True while the game waits for Owl to move (Owl mode, not over, turn is player 1). */
    private fun owlToMove(): Boolean {
        if (!owlMode) return false
        val s = history?.state ?: return false
        return resultText(s) == null && turn(s) == 1
    }

    /**
     * Cards, status, buttons and live ink; the pen pause and the redraws are the flow's effects.
     * The active player's card is black and carries the instruction of this turn.
     */
    private fun syncUi() {
        val h = history ?: return
        val s = h.state
        val final = resultText(s)
        val over = final != null
        // A refused stroke's reason and an effect callout ("Box! Go again") stay in the status
        // line until the next accepted stroke, Undo, new game or restart (the flow keeps them);
        // a shown result wins over them.
        val note = flow.reason
        val line = when {
            over && flow.resultVisible -> final
            note != null -> Messages.localize(this, note)
            over -> status.text.toString()
            else -> defaultStatus(s)
        }
        status.text = line
        val big = (over && flow.resultVisible) || (note != null && flow.callout)
        status.typeface = Design.typeface(this, if (big) 700 else 500)
        if (big) {
            // The big result/callout keeps its 56 dp box: a long line (German results, long
            // names) shrinks down to the 21 sp floor and may use two lines.
            val boxW = (if (status.width > 0) status.width else resources.displayMetrics.widthPixels - 2 * Design.dp(this, Design.MARGIN_DP)).toFloat()
            val boxH = Design.dp(this, 56).toFloat()
            var sp = 32f
            status.maxLines = 2
            while (sp > 21f) {
                status.textSize = sp
                val fm = status.paint.fontMetrics
                val lineH = fm.descent - fm.ascent + fm.leading
                val lines = Math.ceil((status.paint.measureText(line) / boxW).toDouble()).toInt().coerceAtLeast(1)
                if (lines <= 2 && (lines == 1 || 2 * lineH <= boxH)) break
                sp -= 1f
            }
            status.textSize = sp
        } else {
            status.maxLines = 1
            status.textSize = 23f
        }
        // Tidy lines: the duels show clean lines/marks instead of the hand-drawn ink; the original
        // strokes stay in the session and in the undo counts. Off only when the switch says so.
        val tidyOn = Settings.tidyLines(this)
        board.tidy = if (tidyOn) painter.tidy(s, board.strokes()) else null

        // Running score: a win is counted once its result is on screen; Undo takes the point back.
        val winner = if (over) winnerOf(s) else null
        val counted = scoredWinner
        if (winner != null && flow.resultVisible) {
            if (counted != winner) {
                store.addDuelWin(activeScoreKey, winner)
                scoredWinner = winner
                saveNow()
            }
        } else if (!over && counted != null) {
            store.addDuelWin(activeScoreKey, counted, -1)
            scoredWinner = null
            saveNow()
        }
        val wins = store.duelWins(activeScoreKey)
        if (showDuelHeader) scoreLine.text = getString(R.string.duel_score, nameOf(0), wins.first, wins.second, nameOf(1))

        val active = if (over) -1 else turn(s)
        for (player in 0..1) {
            val yours = player == active
            cards[player].bind(
                player = player,
                active = yours,
                // Owl is the bot: its card never asks the human to draw (the status line says
                // "Owl is thinking…" only when the answer takes longer).
                turnLine = if (yours && !(owlMode && player == 1)) turnLine(s) else "",
                badgeText = badge(s, player),
                nameText = nameOf(player),
            )
        }
        newGameButton.visibility = if (over && flow.resultVisible) View.VISIBLE else View.GONE
        undoButton.isEnabled = h.canUndo && undoAllowed
        board.liveStyle = styleFor(turn(s))
        stateShown(s)
        maybeStartBot()
    }

    /**
     * A move played without the pen (the phone pad): the synthesized stroke goes in as if it had
     * been lifted, so the same lift-to-play path reads it and the same timers redraw it.
     */
    protected fun playLift(stroke: Stroke) {
        send(FlowEvent.PenUp(now(), stroke))
    }

    /** The game as it stands, for a subclass that drives extra input (the phone pad). */
    protected val currentGameState: S? get() = history?.state

    /**
     * A state change the screen drives itself, without new ink (Sprouts ends the game when its
     * background search finds no line left): the state is replaced in place — no undo step — the
     * game is saved and its result (if any) shown.
     */
    protected fun finishHere(next: S) {
        val h = history ?: return
        if (h.state == next) return
        h.settle(next)
        saveNow()
        send(FlowEvent.Start(now(), resultText(next) != null))
    }

    /** True while the dotted example move is on the board (no move played yet). */
    val showingExample: Boolean get() = showExample()

    /** The dotted example move shows on the first open of a game until its first valid move. */
    private fun showExample(): Boolean {
        if (!exampleActive) return false
        val h = history ?: return false
        return h.snapshots.isEmpty() && resultText(h.state) == null
    }

    /** Played by the flow for every lift that drew ink: rules, ink, undo history, changed area. */
    private fun applyStroke(stroke: Stroke): StrokeOutcome {
        val h = history ?: return StrokeOutcome.Ignored
        val s = h.state
        if (owlMode && turn(s) == 1 && resultText(s) == null) return StrokeOutcome.Ignored
        if (resultText(s) != null && flow.resultVisible) return StrokeOutcome.Ignored
        val pad = STROKE_PAD_DP * resources.displayMetrics.density
        val strokeArea = stroke.bounds(pad)?.toArea()
        return when (val result = game.readMove(s, listOf(stroke))) {
            is MoveResult.Accepted -> {
                val inkBefore = board.strokeCount
                if (showsInk) board.add(DrawnStroke(styleFor(inkOwner(s, result.move)), stroke))
                val next = game.play(s, result.move)
                val moved = h.commit(next, inkBefore, board.strokeCount)
                val extra = painter.changedArea(next, result.move, s)?.toArea()
                // Owl's last-move dot goes away when the player draws: refresh its place too.
                val markArea = lastMoveMark?.let { painter.markArea(s, it, paints.density)?.toArea() }
                lastMoveMark = null
                val changed = listOfNotNull(strokeArea, extra, markArea).reduceOrNull { a, b -> a.union(b) }
                // The first valid move clears the dotted example: refresh the whole board once so
                // the example cannot stay behind as a ghost.
                var shown = changed
                if (exampleActive) {
                    exampleActive = false
                    RuleCard.markExampleDone(this, gameId)
                    // Whole-board partial refresh once, so the cleared example leaves no ghost.
                    shown = Area(0f, 0f, board.width.toFloat(), board.height.toFloat())
                }
                maybeStartBot()
                StrokeOutcome.Accepted(moved, resultText(next) != null, shown, effectText(s, next, result.move))
            }
            is MoveResult.Rejected -> StrokeOutcome.Refused(result.message, strokeArea)
        }
    }

    private fun saveNow() {
        val h = history ?: return
        // Never write an empty game (nothing drawn and nothing to undo).
        if (!hasSomethingToSave(h.state)) {
            saver.post { store.clearSession(activeSessionKey) }
            return
        }
        saver.save(
            Session(
                activeSessionKey,
                codec.encode(h.state),
                board.strokes(),
                h.snapshots.map { snapshot -> UndoSnapshot(codec.encode(snapshot.state), snapshot.ink) },
                // Whether this stored position's win point is already in the running score.
                winCounted = scoredWinner != null,
                // The running Owl game carries its level with it.
                level = if (owlMode) owlLevel.name else null,
            ),
        )
    }

    private fun showTiming(ms: Long) {
        val label = timing ?: return
        label.text = getString(R.string.pen_lift_ms, ms)
        pen.refreshView(label)
    }

    private fun state(): S? = history?.state

    /** For tests: the state the board is showing (restored or fresh). */
    internal fun stateForTest(): S? = history?.state

    private fun now(): Long = SystemClock.uptimeMillis()

    /** Redraw status, buttons and board now (a toggle the game screen owns, e.g. ticks). */
    protected fun updateScreen(full: Boolean = false, region: Rect? = null) {
        syncUi()
        pen.requestRedraw(full, region)
    }

    /** The board view rectangle; a fresh game insets this, a restored one has to match it. */
    protected fun area(): Area = Area(0f, 0f, board.width.toFloat(), board.height.toFloat())

    /**
     * The frame that fits a saved board rectangle into [target]: null when the saved board
     * already is this board (within the saved-area tolerance) or a side is missing.
     */
    private fun fitFrame(from: Area, to: Area): BoardFrame? {
        if (from.width <= 0f || from.height <= 0f || to.width <= 0f || to.height <= 0f) return null
        if (from.isCloseTo(to)) return null
        return BoardFit.between(from, to)
    }

    // ---------- opponent choice page and Owl bot ----------

    private fun initDuelMode() {
        if (!modeEnabled) {
            owlMode = false
            modePageShown = false
            modePageView?.visibility = View.GONE
            return
        }
        val base = sessionKey
        val choice = OpponentPrefs.choice(this, base)
        val twoSaved = store.sessionSavedAt(OpponentPrefs.sessionKey(base, DuelMode.TWO))
        val owlSaved = store.sessionSavedAt(OpponentPrefs.sessionKey(base, DuelMode.OWL))
        val forced = when (intent?.getStringExtra(EXTRA_FORCE_MODE)) {
            "owl" -> DuelMode.OWL
            "two" -> DuelMode.TWO
            else -> null
        }
        val direct = intent?.getBooleanExtra(EXTRA_DIRECT_CONTINUE, false) == true
        if (direct) {
            // The Keep-playing banner goes straight into the chosen save (no choice page).
            val forcedSaved = forced != null && (if (forced == DuelMode.OWL) owlSaved else twoSaved) > 0L
            val runMode = when {
                forcedSaved -> forced
                twoSaved == 0L && owlSaved == 0L -> null
                owlSaved > twoSaved -> DuelMode.OWL
                else -> DuelMode.TWO
            }
            if (runMode != null) {
                owlMode = runMode == DuelMode.OWL
                owlLevel = offeredLevel(if (owlMode) storedOwlLevel() ?: choice.level else choice.level)
                modeChoice = DuelChoice(runMode, owlLevel)
                modePageShown = false
                modePageView?.visibility = View.GONE
                return
            }
        }
        // Tapping a duel always opens the choice page; the newest saved game's mode (or the last
        // chosen mode when nothing is saved) is preselected, and a saved Owl game preselects its
        // own stored level.
        val lastMode = when {
            twoSaved == 0L && owlSaved == 0L -> choice.mode
            owlSaved > twoSaved -> DuelMode.OWL
            else -> DuelMode.TWO
        }
        val level = offeredLevel(if (lastMode == DuelMode.OWL) storedOwlLevel() ?: choice.level else choice.level)
        owlMode = lastMode == DuelMode.OWL
        owlLevel = level
        modeChoice = DuelChoice(lastMode, level)
        levelPickedOnPage = false
        modePageShown = true
        updateModePage()
        modePageView?.visibility = View.VISIBLE
        pen.setPaused(true)
    }

    private fun buildModePage(): LinearLayout {
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setBackgroundColor(Design.PAPER)
            setPadding(Design.dp(this@BoardGameActivity, Design.MARGIN_DP), Design.dp(this@BoardGameActivity, Design.MARGIN_DP), Design.dp(this@BoardGameActivity, Design.MARGIN_DP), Design.dp(this@BoardGameActivity, Design.GAP_DP))
            visibility = View.GONE
            tag = "modePage"
        }
        page.addView(
            Design.header(this, getString(titleRes), onBack = { finish() }, onHelp = null),
            LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT),
        )
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        content.addView(Design.text(this, 34f, 600).apply {
            text = getString(R.string.duel_mode_title)
            gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        fun pill(tagName: String, label: Int, onClick: () -> Unit): Button {
            // Real text for screen readers; the tag is the test hook (Ui.setOn keeps View.tag free).
            val b = Ui.button(this, getString(label)) { onClick() }
            b.tag = tagName
            b.contentDescription = getString(label)
            return b
        }
        modeTwo = pill("modeTwo", R.string.duel_mode_two) {
            modeChoice = modeChoice.copy(mode = DuelMode.TWO); updateModePage()
        }
        modeOwl = pill("modeOwl", R.string.duel_mode_owl) {
            modeChoice = modeChoice.copy(mode = DuelMode.OWL, level = offeredLevel(storedOwlLevel() ?: modeChoice.level))
            levelPickedOnPage = false
            updateModePage()
        }
        for (b in listOf(modeTwo!!, modeOwl!!)) {
            content.addView(b, LinearLayout.LayoutParams(MATCH_PARENT, Design.dp(this, 92)).apply { topMargin = Design.dp(this@BoardGameActivity, Design.GAP_DP) })
        }
        // Never baseline-aligned: the row's buttons share one height and sit centred in it.
        val levels = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; isBaselineAligned = false; gravity = Gravity.CENTER_VERTICAL }
        levelButtons = botLevels.map { level ->
            val (tag, label) = when (level) {
                BotLevel.EASY -> "modeEasy" to R.string.bot_easy
                BotLevel.MEDIUM -> "modeMedium" to R.string.bot_medium
                BotLevel.HARD -> "modeHard" to R.string.bot_hard
            }
            pill(tag, label) { modeChoice = modeChoice.copy(level = level); levelPickedOnPage = true; updateModePage() }
        }
        levelButtons.forEachIndexed { i, b ->
            val lp = LinearLayout.LayoutParams(0, Design.dp(this, 88), 1f)
            if (i > 0) lp.marginStart = Design.dp(this@BoardGameActivity, 12)
            levels.addView(b, lp)
        }
        content.addView(levels, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = Design.dp(this@BoardGameActivity, Design.GAP_DP) })
        modeStart = Ui.button(this, getString(R.string.duel_mode_start)) { onModePagePrimary() }.apply {
            tag = "modeStart"
            contentDescription = getString(R.string.duel_mode_start)
            Ui.setOn(this, true)
        }
        content.addView(modeStart, LinearLayout.LayoutParams(MATCH_PARENT, Design.dp(this, 104)).apply { topMargin = Design.dp(this@BoardGameActivity, Design.GAP_DP * 2) })
        modeNew = Ui.button(this, getString(R.string.button_new_game)) { startNewFromModePage() }.apply {
            tag = "modeNew"
            contentDescription = getString(R.string.button_new_game)
        }
        content.addView(modeNew, LinearLayout.LayoutParams(MATCH_PARENT, Design.dp(this, 84)).apply { topMargin = Design.dp(this@BoardGameActivity, Design.GAP_DP) })
        page.addView(content, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        return page
    }

    private fun savedSessionFor(mode: DuelMode): Session? {
        val key = OpponentPrefs.sessionKey(sessionKey, mode)
        return store.loadSession(key)?.takeIf { it.game == key }
    }

    private fun pageAction(): PageAction {
        val session = savedSessionFor(modeChoice.mode) ?: return PageAction.START
        if (modeChoice.mode == DuelMode.TWO) return PageAction.CONTINUE
        val level = modeChoice.level
        val stored = offeredLevel(storedOwlLevel() ?: BotLevel.MEDIUM)
        return if (level == stored) PageAction.CONTINUE else PageAction.NEW_GAME
    }

    private fun updateModePage() {
        if (modeTwo == null || modeOwl == null || levelButtons.isEmpty()) return
        Ui.setOn(modeTwo!!, modeChoice.mode == DuelMode.TWO)
        Ui.setOn(modeOwl!!, modeChoice.mode == DuelMode.OWL)
        val levels = botLevels
        levelButtons.forEachIndexed { i, b ->
            Ui.setOn(b, modeChoice.mode == DuelMode.OWL && modeChoice.level == levels[i])
            b.isEnabled = modeChoice.mode == DuelMode.OWL
            b.alpha = if (b.isEnabled) 1f else 0.35f
        }
        val action = pageAction()
        val label = when (action) {
            PageAction.CONTINUE -> getString(R.string.duel_continue)
            PageAction.NEW_GAME -> getString(R.string.button_new_game)
            PageAction.START -> getString(R.string.duel_mode_start)
        }
        modeStart?.text = label
        modeStart?.contentDescription = label
        modeNew?.visibility = if (action == PageAction.CONTINUE) View.VISIBLE else View.GONE
    }

    private fun onModePagePrimary() {
        when (pageAction()) {
            PageAction.CONTINUE -> resumeFromModePage()
            PageAction.NEW_GAME, PageAction.START -> startNewFromModePage()
        }
    }

    private fun resumeFromModePage() {
        OpponentPrefs.save(this, sessionKey, modeChoice)
        owlMode = modeChoice.mode == DuelMode.OWL
        owlLevel = offeredLevel(if (owlMode) storedOwlLevel() ?: modeChoice.level else modeChoice.level)
        modePageShown = false
        modePageView?.visibility = View.GONE
        levelPickedOnPage = false
        lastMoveMark = null
        board.clearStrokes()
        history = null
        begin()
    }

    private fun startNewFromModePage() {
        OpponentPrefs.save(this, sessionKey, modeChoice)
        owlMode = modeChoice.mode == DuelMode.OWL
        owlLevel = modeChoice.level
        // A new game replaces only the selected mode's old save; the other mode's game stays.
        store.clearSession(OpponentPrefs.sessionKey(sessionKey, modeChoice.mode))
        modePageShown = false
        modePageView?.visibility = View.GONE
        levelPickedOnPage = false
        lastMoveMark = null
        scoredWinner = null
        board.clearStrokes()
        history = null
        freshFromPage()
        begin()
    }

    internal fun modeButtonTextForTest(): String = modeStart?.text?.toString() ?: ""
    internal fun modeNewVisibleForTest(): Boolean = modeNew?.visibility == View.VISIBLE

    /**
     * "Change opponent" in the game menu: the running game stays saved under its own key
     * (two players or Owl are separate saves), and the choice page opens again.
     */
    private fun changeOpponent() {
        if (!modeEnabled) return
        cancelBot()
        // Make sure the game we leave is on disk before the other mode's save is read back.
        saveNow()
        saver.flush()
        lastMoveMark = null
        scoredWinner = null
        history = null
        board.clearStrokes()
        showModePage()
    }

    /** The level stored with a running Owl save of this game, if there is one. */
    private fun storedOwlLevel(): BotLevel? =
        store.loadSession(OpponentPrefs.sessionKey(sessionKey, DuelMode.OWL))?.level
            ?.let { runCatching { BotLevel.valueOf(it) }.getOrNull() }

    /** Shows the choice page with the current opponent and level preselected; the pen stays off. */
    private fun showModePage() {
        // Preselect what Start will actually resume: the saved Owl game's own level first.
        modeChoice = DuelChoice(if (owlMode) DuelMode.OWL else DuelMode.TWO, offeredLevel(storedOwlLevel() ?: owlLevel))
        levelPickedOnPage = false
        modePageShown = true
        updateModePage()
        modePageView?.visibility = View.VISIBLE
        send(FlowEvent.DialogClosed(now(), true))
        pen.setPaused(true)
    }

    private fun findTagged(v: View?, tag: String): View? {
        if (v == null) return null
        if (v.tag == tag || v.contentDescription == tag) return v
        if (v is android.view.ViewGroup) for (i in 0 until v.childCount) findTagged(v.getChildAt(i), tag)?.let { return it }
        return null
    }

    private fun cancelBot() {
        botToken++
        botBusy = false
        botStartedState = null
        botMoves = null
        runCatching { botRunner.cancel() }
    }

    private fun maybeStartBot() {
        if (!owlMode || modePageShown || botBusy) return
        val h = history ?: return
        val s = h.state
        if (resultText(s) != null || turn(s) != 1) return
        val bot = botFor(owlLevel) ?: return
        if (botStartedState == s) return
        val token = ++botToken
        botBusy = true
        botStartedState = s
        botStartedAt = now()
        botMoves = null
        pen.setPaused(true)
        val seed = 31L * s.hashCode() + board.strokeCount
        botRunner.request(
            compute = {
                if (botComputeDelayForTestMs > 0) Thread.sleep(botComputeDelayForTestMs)
                // One deadline for the whole turn: bounces and extra boxes share the budget.
                val deadline = BotDeadline.after(BOT_TURN_MS)
                // The bot instance is shared (its search memos are plain hash maps) and the
                // runner's timeout fallback enters the same bot: one calculation on it at a time
                // (the runner's single worker serialises compute and fallback; this lock is the
                // second guard).
                synchronized(bot) {
                    val moves = ArrayList<M>()
                    var cur = s
                    var n = 0
                    while (game.outcome(cur) == null && turn(cur) == 1 && n++ < 48) {
                        val m = bot.move(cur, owlLevel, seed + n, deadline) ?: break
                        moves.add(m)
                        cur = game.play(cur, m)
                    }
                    moves
                }
            },
            // Owl ALWAYS moves: the last resort is one quick legal move with the deadline gone.
            fallback = {
                val m = synchronized(bot) { bot.move(s, owlLevel, seed, BotDeadline.after(0L)) }
                listOfNotNull(m)
            },
            onResult = { moves ->
                if (token != botToken || !botBusy) return@request
                botMoves = moves
                if (moves == null) {
                    // No move at all (no legal move left): do not restart the same turn in a loop.
                    botBusy = false
                    botStartedState = s
                    send(FlowEvent.Start(now(), false))
                    return@request
                }
                val wait = 500L - (now() - botStartedAt)
                mainHandler.postDelayed({
                    if (token == botToken && botBusy) applyBotMoves(moves)
                }, wait.coerceAtLeast(0L))
            },
        )
        mainHandler.postDelayed({
            if (token == botToken && botBusy && botMoves == null) {
                status.text = botThinkingText
                pen.requestRedraw(full = false, region = null)
            }
        }, 520L)
    }

    private fun applyBotMoves(moves: List<M>) {
        val h = history ?: run { botBusy = false; return }
        var cur = h.state
        var any = false
        for (m in moves) {
            if (game.outcome(cur) != null || turn(cur) != 1) break
            val stroke = botStroke(cur, m) ?: break
            val inkBefore = board.strokeCount
            if (showsInk) board.add(DrawnStroke(styleFor(1), stroke))
            val next = game.play(cur, m)
            h.commit(next, inkBefore, board.strokeCount)
            cur = next
            lastMoveMark = m
            any = true
        }
        botBusy = false
        botMoves = null
        // A turn that is still Owl's — a fallback move that took a box, a bounce, or the end of a
        // capped list — gets a fresh request; only a finished turn (or an empty answer) is pinned,
        // so the same state never restarts in a loop.
        val turnDone = !any || resultText(cur) != null || turn(cur) != 1
        botStartedState = if (turnDone) cur else null
        if (!any) {
            send(FlowEvent.Start(now(), false))
            return
        }
        exampleActive = false
        RuleCard.markExampleDone(this, gameId)
        saveNow()
        send(FlowEvent.Start(now(), resultText(cur) != null))
    }

    companion object {
        const val EXTRA_MODE_PAGE = "duelModePage"
        const val EXTRA_FORCE_MODE = "duelForceMode"
        const val EXTRA_DIRECT_CONTINUE = "duelDirectContinue"

        /** The whole Owl turn (bounces and extra boxes included) gets this budget. */
        const val BOT_TURN_MS = 300L

        /** Runner safety net: past this a quick legal move is delivered instead. */
        const val BOT_TIMEOUT_MS = 1000L

        /** Test tag of the status line. */
        const val STATUS_TAG = "inkduo.status"

        /** Test tag of the running duel score line. */
        const val SCORE_TAG = "inkduo.score"

        /** Padding around a stroke's bounds so its own width is inside the refreshed region. */
        private const val STROKE_PAD_DP = 24f
    }
}
