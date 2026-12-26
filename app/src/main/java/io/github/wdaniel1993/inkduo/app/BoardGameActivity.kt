package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Rect
import android.os.Bundle
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import io.github.wdaniel1993.inkduo.R
import io.github.wdaniel1993.inkduo.app.boards.BoardPainter
import io.github.wdaniel1993.inkduo.app.boards.BoardPaints
import io.github.wdaniel1993.inkduo.core.data.Session
import io.github.wdaniel1993.inkduo.core.data.SessionSaver
import io.github.wdaniel1993.inkduo.core.data.StateCodec
import io.github.wdaniel1993.inkduo.core.data.Store
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.DrawnStroke
import io.github.wdaniel1993.inkduo.core.game.Game
import io.github.wdaniel1993.inkduo.core.game.MoveResult
import io.github.wdaniel1993.inkduo.core.game.UndoHistory
import io.github.wdaniel1993.inkduo.core.game.styleFor
import io.github.wdaniel1993.inkduo.core.ink.Stroke

/**
 * One screen for the grid games. Lifting the pen plays the stroke (design rule 5: lift to play,
 * undo if wrong): there is no Done button, one Undo button takes back the last move and New game
 * appears only when the game is over. A refused stroke is removed and the reason shows in the
 * status line, without a dialog. The rules live in a `Game`; this class only moves ink, refresh
 * and state around.
 *
 * Refresh budget: a clean GC refresh only on game start, game end and every [fullEveryMoves]
 * moves; every other move is a fast partial refresh of the changed area (the stroke plus what
 * the painter says the move changed: a claimed box, the moved ball). The session is saved after
 * the frame is on screen, off the UI thread, in order, and flushed in onStop.
 */
abstract class BoardGameActivity<S, M> : Activity() {

    protected abstract val gameId: String
    protected abstract val game: Game<S, M>

    /** The session file this screen reads and writes; a mode with its own board keeps its own save. */
    protected open val sessionKey: String get() = gameId
    protected abstract val codec: StateCodec<S>
    protected abstract val painter: BoardPainter<S, M>

    protected abstract fun newState(area: Area): S

    /** Whose ink is next, 0 = A (solid), 1 = B (dashed). */
    protected abstract fun turn(state: S): Int

    protected abstract fun defaultStatus(state: S): String

    /** The result line once the game is over, null while it runs. */
    protected abstract fun resultText(state: S): String?

    /** A fresh game after a result; Tic Tac Toe flips the starting player. */
    protected open fun rematch(state: S): S = newState(area())

    /** Whether a restored session really belongs to the board this screen was opened with. */
    protected open fun validRestored(state: S): Boolean = true

    /** Extra game-specific buttons for the bottom row. */
    protected open fun extraButtons(row: LinearLayout) {}

    /** Whose ink a stroke for [move] belongs to; Tic Tac Toe keeps the mark's owner on a second leg. */
    protected open fun inkOwner(state: S, move: M): Int = turn(state)

    /** Wait before a final result is shown; Tic Tac Toe lets the last mark land first. */
    protected open val resultDelayMs: Long get() = 0L

    /** A move still gets a full GC refresh every this many moves, to keep ghosting down. */
    protected open val fullEveryMoves: Int get() = 15

    protected lateinit var board: InkBoardView
        private set
    protected lateinit var pen: PenSession
        private set

    private lateinit var status: TextView
    private lateinit var undoButton: Button
    private lateinit var newGameButton: Button
    private lateinit var store: Store
    private lateinit var saver: SessionSaver
    private val paints by lazy { BoardPaints(resources.displayMetrics.density) }
    private var history: UndoHistory<S>? = null
    private var resultVisible = true
    private var movesSinceFull = 0
    private var saveOnFrame = false

    private val showResultLater = Runnable {
        resultVisible = true
        updateScreen(full = true)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(this)
        saver = SessionSaver(store)
        setContentView(buildUi())
        pen = PenSession(this, board)
        pen.chrome = listOf(status)
        pen.onStroke = { stroke -> onStroke(stroke) }
        pen.onRedrawn = { onFrameShown() }
        pen.onCreate()
        board.underlay = { canvas -> history?.let { painter.draw(canvas, it.state, paints) } }
        board.addOnLayoutChangeListener { _, l, t, r, b, _, _, _, _ ->
            if (history == null && r - l > 0 && b - t > 0) begin()
        }
        board.post { begin() }
    }

    override fun onStart() {
        super.onStart()
        pen.onStart()
    }

    override fun onStop() {
        pen.onStop()
        saver.flush()
        super.onStop()
    }

    override fun onDestroy() {
        board.removeCallbacks(showResultLater)
        pen.onDestroy()
        saver.close()
        super.onDestroy()
    }

    private fun buildUi(): View {
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        status = Ui.textView(this, 15f)
        root.addView(status, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        board = InkBoardView(this)
        root.addView(board, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        undoButton = Ui.button(this, getString(R.string.button_undo)) { undo() }
        newGameButton = Ui.button(this, getString(R.string.button_new_game)) { confirmNewGame() }
        newGameButton.visibility = View.GONE
        val row = Ui.buttonRow(this, undoButton, newGameButton)
        extraButtons(row)
        root.addView(row, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        return root
    }

    private fun begin() {
        if (history != null || board.width == 0 || board.height == 0) return
        val session = store.loadSession(sessionKey)?.takeIf { it.game == sessionKey }
        val restored = session?.let { s -> runCatching { codec.decode(s.state) }.getOrNull() }?.takeIf { validRestored(it) }
        board.clearStrokes()
        if (session != null && restored != null) {
            for (ink in session.ink) board.add(ink)
            history = UndoHistory(restored, board.strokeCount)
        } else {
            history = UndoHistory(newState(area()), 0)
        }
        resultVisible = true
        movesSinceFull = 0
        // Game start: a clean full refresh.
        updateScreen(full = true)
    }

    /** Redraw status, buttons and board after any change; callers say whether a full GC is due. */
    protected fun updateScreen(full: Boolean = false, region: Rect? = null) {
        val h = history ?: return
        val s = h.state
        val final = resultText(s)
        val over = final != null
        if (!over || resultVisible) status.text = final ?: defaultStatus(s)
        newGameButton.visibility = if (over && resultVisible) View.VISIBLE else View.GONE
        undoButton.isEnabled = h.canUndo
        board.liveStyle = styleFor(turn(s))
        // A finished game takes no more ink until Undo or New game.
        pen.setPaused(over)
        pen.requestRedraw(full, region)
    }

    /** The pen lifted: the stroke is the move. Accepted ink stays; refused ink is gone with its reason. */
    private fun onStroke(stroke: Stroke) {
        val h = history ?: return
        val s = h.state
        if (resultText(s) != null) return
        val pad = STROKE_PAD_DP * resources.displayMetrics.density
        val strokeRect = stroke.bounds(pad)
        when (val result = game.readMove(s, listOf(stroke))) {
            is MoveResult.Accepted -> onAccepted(h, s, result.move, stroke, strokeRect)
            is MoveResult.Rejected -> {
                // No dialog: the ink never entered the board, so the redraw removes it.
                status.text = result.message
                pen.requestRedraw(full = false, region = strokeRect)
            }
        }
    }

    private fun onAccepted(h: UndoHistory<S>, s: S, move: M, stroke: Stroke, strokeRect: Rect?) {
        val inkBefore = board.strokeCount
        board.add(DrawnStroke(styleFor(inkOwner(s, move)), stroke))
        val next = game.play(s, move)
        val moved = h.commit(next, inkBefore, board.strokeCount)
        if (moved) movesSinceFull++
        val nowOver = resultText(next) != null
        if (nowOver && resultDelayMs > 0) {
            resultVisible = false
            board.removeCallbacks(showResultLater)
            board.postDelayed(showResultLater, resultDelayMs)
        }
        val full = nowOver || movesSinceFull >= fullEveryMoves
        if (full) movesSinceFull = 0
        val changed = (strokeRect ?: boardRect()).unionWith(painter.changedArea(next, move, s))
        saveOnFrame = true
        updateScreen(full = full, region = if (full) null else changed)
    }

    /** One Undo button: takes back the last move (and the ink that belongs to it). */
    private fun undo() {
        val h = history ?: return
        h.undo() ?: return
        board.removeCallbacks(showResultLater)
        resultVisible = true
        board.truncate(h.ink)
        saveOnFrame = true
        updateScreen(full = false, region = null)
    }

    /** Ask before a finished result is cleared, so a stray tap cannot wipe it. */
    private fun confirmNewGame() {
        val h = history ?: return
        val finished = h.state
        pen.setPaused(true)
        AlertDialog.Builder(this)
            .setMessage(R.string.new_game_confirm)
            .setCancelable(true)
            .setOnCancelListener { pen.setPaused(false) }
            .setPositiveButton(R.string.button_new_game) { _, _ -> startNew(finished) }
            .setNegativeButton(R.string.button_cancel) { _, _ -> pen.setPaused(false) }
            .show()
    }

    private fun startNew(previous: S) {
        board.removeCallbacks(showResultLater)
        board.clearStrokes()
        history = UndoHistory(rematch(previous), 0)
        resultVisible = true
        movesSinceFull = 0
        saveOnFrame = true
        // New game: a clean full refresh.
        updateScreen(full = true)
    }

    /** After the frame is on screen: queue the session to be written off the UI thread, in order. */
    private fun onFrameShown() {
        if (!saveOnFrame) return
        saveOnFrame = false
        val h = history ?: return
        saver.save(Session(sessionKey, codec.encode(h.state), board.strokes()))
    }

    /** The board view rectangle; a fresh game insets this, a restored one has to match it. */
    protected fun area(): Area = Area(0f, 0f, board.width.toFloat(), board.height.toFloat())

    private fun boardRect(): Rect = Rect(0, 0, board.width, board.height)

    private companion object {
        /** Padding around a stroke's bounds so its own width is inside the refreshed region. */
        const val STROKE_PAD_DP = 24f
    }
}
