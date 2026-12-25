package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.app.AlertDialog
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
import io.github.wdaniel1993.inkduo.core.data.StateCodec
import io.github.wdaniel1993.inkduo.core.data.Store
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.DrawnStroke
import io.github.wdaniel1993.inkduo.core.game.Game
import io.github.wdaniel1993.inkduo.core.game.MoveResult
import io.github.wdaniel1993.inkduo.core.game.styleFor
import io.github.wdaniel1993.inkduo.core.ink.Stroke

/**
 * One screen for the grid games: the board artwork under the ink, the player's strokes on top,
 * and Done to commit the drawn move (design rule 5: redraw until Done). The rules themselves live
 * in a `Game`; this class only moves ink and state around.
 *
 * The session (state + committed ink) is saved after every committed move and restored on open.
 */
abstract class BoardGameActivity<S, M> : Activity() {

    protected abstract val gameId: String
    protected abstract val game: Game<S, M>

    /** The session file this screen reads and writes; a mode with its own board keeps its own save. */
    protected open val sessionKey: String get() = gameId
    protected abstract val codec: StateCodec<S>
    protected abstract val painter: BoardPainter<S>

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

    protected lateinit var board: InkBoardView
        private set
    protected lateinit var pen: PenSession
        private set

    private lateinit var status: TextView
    private lateinit var done: Button
    private lateinit var store: Store
    private val paints by lazy { BoardPaints(resources.displayMetrics.density) }
    private var state: S? = null
    private var uncommitted = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(this)
        setContentView(buildUi())
        pen = PenSession(this, board)
        pen.onStroke = { stroke -> onStroke(stroke) }
        pen.onCreate()
        board.underlay = { canvas -> state?.let { painter.draw(canvas, it, paints) } }
        board.addOnLayoutChangeListener { _, l, t, r, b, _, _, _, _ ->
            if (state == null && r - l > 0 && b - t > 0) begin()
        }
        board.post { begin() }
    }

    override fun onStart() {
        super.onStart()
        pen.onStart()
    }

    override fun onStop() {
        pen.onStop()
        super.onStop()
    }

    override fun onDestroy() {
        pen.onDestroy()
        super.onDestroy()
    }

    private fun buildUi(): View {
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        status = Ui.textView(this, 15f)
        root.addView(status, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        board = InkBoardView(this)
        root.addView(board, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        done = Ui.button(this, getString(R.string.button_done)) { commit() }
        val redraw = Ui.button(this, getString(R.string.button_redraw)) { dropUncommitted() }
        val row = Ui.buttonRow(this, done, redraw)
        extraButtons(row)
        root.addView(row, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        return root
    }

    private fun begin() {
        if (state != null || board.width == 0 || board.height == 0) return
        val session = store.loadSession(sessionKey)?.takeIf { it.game == sessionKey }
        val restored = session?.let { s -> runCatching { codec.decode(s.state) }.getOrNull() }?.takeIf { validRestored(it) }
        if (session != null && restored != null) {
            board.clearStrokes()
            for (ink in session.ink) board.add(ink)
            state = restored
        } else {
            state = newState(area())
        }
        uncommitted = 0
        updateScreen()
    }

    /** Redraw status, button label and the board after any state change. */
    protected fun updateScreen() {
        val s = state ?: return
        val over = resultText(s)
        status.text = over ?: defaultStatus(s)
        done.text = getString(if (over != null) R.string.button_new_game else R.string.button_done)
        board.liveStyle = styleFor(turn(s))
        // A finished game takes no more ink until New game.
        pen.setPaused(over != null)
        pen.requestRedraw(full = true)
    }

    private fun onStroke(stroke: Stroke) {
        val s = state ?: return
        if (resultText(s) != null) return
        board.add(DrawnStroke(styleFor(turn(s)), stroke))
        uncommitted++
        // A refusal note only applies to the ink it refused: the next stroke brings the prompt back.
        status.text = defaultStatus(s)
        pen.requestRedraw(full = false)
    }

    /** Done: read the drawn move, and either commit it or ask for a redraw. */
    private fun commit() {
        val s = state ?: return
        if (resultText(s) != null) {
            confirmNewGame()
            return
        }
        if (uncommitted == 0) return
        val ink = board.strokes().takeLast(uncommitted).map { it.stroke }
        when (val result = game.readMove(s, ink)) {
            is MoveResult.Accepted -> {
                state = game.play(s, result.move)
                uncommitted = 0
                save()
                updateScreen()
            }
            is MoveResult.Rejected -> {
                board.truncate(board.strokeCount - uncommitted)
                uncommitted = 0
                save()
                status.text = result.message
                pen.requestRedraw(full = true)
            }
        }
    }

    /** Drop the ink that has not been committed yet (design rule 5: redraw until Done). */
    private fun dropUncommitted() {
        val s = state ?: return
        if (uncommitted > 0) {
            board.truncate(board.strokeCount - uncommitted)
            uncommitted = 0
            pen.requestRedraw(full = true)
        }
        status.text = resultText(s) ?: defaultStatus(s)
    }

    /** Ask before a finished result is cleared, so a stray tap cannot wipe it. */
    private fun confirmNewGame() {
        val s = state ?: return
        AlertDialog.Builder(this)
            .setMessage(R.string.new_game_confirm)
            .setCancelable(true)
            .setPositiveButton(R.string.button_new_game) { _, _ -> startNew(s) }
            .setNegativeButton(R.string.button_cancel, null)
            .show()
    }

    private fun startNew(previous: S) {
        board.clearStrokes()
        uncommitted = 0
        state = rematch(previous)
        save()
        updateScreen()
    }

    /** The board view rectangle; a fresh game insets this, a restored one has to match it. */
    protected fun area(): Area = Area(0f, 0f, board.width.toFloat(), board.height.toFloat())

    private fun save() {
        val s = state ?: return
        store.saveSession(Session(sessionKey, codec.encode(s), board.strokes()))
    }
}
