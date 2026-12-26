package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import io.github.wdaniel1993.inkduo.R
import io.github.wdaniel1993.inkduo.core.data.SessionSaver
import io.github.wdaniel1993.inkduo.core.data.Store
import io.github.wdaniel1993.inkduo.core.ink.Stroke

/**
 * Shared scaffolding of the Together screens (Two Halves, Blind Portrait, One Line Each): the
 * header, a prompt/status line, the board, Done and Undo, the handover page over it all and a
 * container for the reveal. The Activity keeps the game state and answers the callbacks.
 */
class TogetherScreen(
    private val activity: Activity,
    title: String,
    private val gameId: String,
    private val onReady: () -> Unit,
    private val onStroke: (Stroke) -> Unit,
    private val onDone: () -> Unit,
    private val onUndo: (() -> Unit)?,
    showDone: Boolean = true,
) {

    val root = FrameLayout(activity)
    val board = InkBoardView(activity)
    val handover = HandoverView(activity)
    val pen: PenSession
    val done: Button?
    val undo: Button?
    private val status: TextView
    private val prompt: TextView
    private val timing: TextView?
    private val revealBox = FrameLayout(activity)

    init {
        val column = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                Design.dp(activity, Design.MARGIN_DP), Design.dp(activity, 24),
                Design.dp(activity, Design.MARGIN_DP), Design.dp(activity, Design.GAP_DP),
            )
        }
        column.addView(
            Design.header(activity, title, onBack = { activity.finish() }, onHelp = { RuleCard.show(activity, gameId) }),
            LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT),
        )
        prompt = Design.text(activity, 27f, 600).apply { gravity = Gravity.CENTER }
        column.addView(prompt, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = Design.dp(activity, 4) })
        status = Design.text(activity, 23f, 500).apply {
            gravity = Gravity.CENTER
            tag = BoardGameActivity.STATUS_TAG
        }
        column.addView(status, LinearLayout.LayoutParams(MATCH_PARENT, Design.dp(activity, 56)))
        column.addView(board, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        done = if (showDone) Ui.button(activity, activity.getString(R.string.button_done)) { onDone() } else null
        undo = if (onUndo != null) Ui.button(activity, activity.getString(R.string.button_undo)) { onUndo() } else null
        val buttons = listOfNotNull(done, undo)
        if (buttons.isNotEmpty()) {
            column.addView(Ui.buttonRow(activity, *buttons.toTypedArray()), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }
        timing = Ui.debugLabel(activity)?.also { label ->
            column.addView(label, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }
        root.addView(column, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))

        handover.onReady = { onReady() }
        root.addView(handover, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))

        revealBox.visibility = View.GONE
        root.addView(revealBox, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))

        pen = PenSession(activity, board)
        pen.chrome = listOfNotNull(status, timing)
        pen.onStroke = { stroke -> onStroke(stroke) }
        pen.onTiming = { ms -> showTiming(ms) }
        pen.onCreate()
        activity.setContentView(root)
        activity.insetScreen(root)
        pen.setPaused(true)
        RuleCard.maybeShow(activity, gameId)
    }

    fun setPrompt(text: String) {
        prompt.text = text
        prompt.visibility = if (text.isEmpty()) View.GONE else View.VISIBLE
    }

    fun setStatus(text: String) {
        status.text = text
    }

    fun showHandover(title: String, line: String, player: Int, tag: String) {
        pen.setPaused(true)
        handover.show(title, line, player, tag)
    }

    fun hideHandover() {
        handover.hide()
        pen.setPaused(false)
        pen.requestRedraw(full = false, region = null)
    }

    /** Shows the reveal page over the finished drawing; the pen stays off. */
    fun showReveal(view: View) {
        pen.setPaused(true)
        handover.hide()
        revealBox.removeAllViews()
        revealBox.addView(view, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        revealBox.visibility = View.VISIBLE
    }

    fun hideReveal() {
        revealBox.removeAllViews()
        revealBox.visibility = View.GONE
    }

    private fun showTiming(ms: Long) {
        val label = timing ?: return
        label.text = activity.getString(R.string.pen_lift_ms, ms)
        pen.refreshView(label)
    }
}

/** The reveal page of a Together game: wash title, the picture and two buttons. */
class RevealView(
    activity: Activity,
    title: String,
    picture: io.github.wdaniel1993.inkduo.core.data.GalleryPicture,
    private val caption: String,
    private val onAgain: () -> Unit,
) : LinearLayout(activity) {

    init {
        orientation = VERTICAL
        setBackgroundColor(android.graphics.Color.WHITE)
        setPadding(
            Design.dp(activity, Design.MARGIN_DP), Design.dp(activity, 24),
            Design.dp(activity, Design.MARGIN_DP), Design.dp(activity, Design.MARGIN_DP),
        )
        val heading = RevealTitleView(activity).apply { this.title = title }
        addView(heading, LayoutParams(MATCH_PARENT, Design.dp(activity, 140)))
        val view = PictureView(activity).apply { this.picture = picture }
        addView(view, LayoutParams(MATCH_PARENT, 0, 1f))
        if (caption.isNotEmpty()) {
            addView(
                Design.text(activity, 23f, 500).apply { gravity = Gravity.CENTER; text = caption },
                LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = Design.dp(activity, 4) },
            )
        }
        val again = Ui.primaryButton(activity, activity.getString(R.string.reveal_play_again), onAgain)
        val menu = Ui.button(activity, activity.getString(R.string.button_menu)) { activity.finish() }
        addView(
            Ui.buttonRow(activity, again, menu),
            LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = Design.dp(activity, 8) },
        )
    }
}

/** Shared bits of the Together Activities: the store, the saver and the reveal picture builder. */
abstract class TogetherActivity : Activity() {

    protected lateinit var store: Store
    protected lateinit var saver: SessionSaver

    protected fun startSession() {
        store = Store(this)
        saver = SessionSaver(store)
    }

    override fun onStop() {
        if (::saver.isInitialized) saver.flush()
        super.onStop()
    }

    override fun onDestroy() {
        if (::saver.isInitialized) saver.close()
        super.onDestroy()
    }
}
