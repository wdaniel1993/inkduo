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
    private val onRedo: (() -> Unit)? = null,
    showDone: Boolean = true,
    doneLabel: String? = null,
    showAnother: Boolean = false,
    onRestart: (() -> Unit)? = null,
    showEraser: Boolean = false,
    private val onEraseStroke: ((io.github.wdaniel1993.inkduo.core.ink.Stroke) -> Unit)? = null,
    /** False on a page where nobody has a turn (the Racetrack "Draw your own" page): no player cards. */
    private val showCards: Boolean = true,
) {

    val root = FrameLayout(activity)
    val board = InkBoardView(activity)
    val handover = HandoverView(activity)
    val cards: List<PlayerCardView> = listOf(PlayerCardView(activity), PlayerCardView(activity))
    val pen: PenSession
    val done: Button?
    val undo: Button?
    val another: Button?
    val redo: Button?
    val eraser: Button?

    /** True while the eraser is on: a pen stroke erases whole lines instead of drawing ink. */
    var erasing: Boolean = false
        private set
    private val status: TextView
    private val prompt: TextView
    private val timing: TextView?
    private val revealBox = FrameLayout(activity)

    /** True for the games with an Eraser: the pen's own side-button eraser is on while drawing. */
    private val eraserAllowed = showEraser

    /** Set right after the pen exists; the header and handover menus read it at click time. */
    private var penForMenu: PenSession? = null

    init {
        val column = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                Design.dp(activity, Design.MARGIN_DP), Design.dp(activity, 24),
                Design.dp(activity, Design.MARGIN_DP), Design.dp(activity, Design.GAP_DP),
            )
        }
        column.addView(
            Design.header(
                activity,
                title,
                onBack = { activity.finish() },
                onHelp = null,
                onRestart = onRestart,
                onRules = { RuleCard.show(activity, gameId) },
                onMenu = {
                    Design.gameMenu(
                        activity,
                        penForMenu,
                        onRestart = onRestart,
                        onRules = { RuleCard.show(activity, gameId) },
                        onBack = { activity.finish() },
                    )
                },
            ),
            LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT),
        )
        if (showCards) {
            column.addView(
                rowOf(activity, cards[0], cards[1]),
                LinearLayout.LayoutParams(MATCH_PARENT, Design.dp(activity, 132)).apply { topMargin = Design.dp(activity, Design.GAP_DP) },
            )
        }
        prompt = Design.text(activity, 27f, 600).apply { gravity = Gravity.CENTER }
        if (showAnother) {
            // "Another prompt": a new prompt before the first line of the picture is drawn.
            val promptRow = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            promptRow.addView(prompt, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            another = Ui.button(activity, activity.getString(R.string.button_another_prompt)) { onAnother?.invoke() }
            promptRow.addView(
                another,
                LinearLayout.LayoutParams(WRAP_CONTENT, Design.dp(activity, 88)).apply { marginStart = Design.dp(activity, Design.GAP_DP / 2) },
            )
            column.addView(promptRow, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = Design.dp(activity, Design.GAP_DP) })
        } else {
            another = null
            column.addView(prompt, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = Design.dp(activity, 4) })
        }
        status = Design.text(activity, 23f, 500).apply {
            gravity = Gravity.CENTER
            tag = BoardGameActivity.STATUS_TAG
        }
        column.addView(status, LinearLayout.LayoutParams(MATCH_PARENT, Design.dp(activity, 56)))
        column.addView(board, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        done = if (showDone) Ui.button(activity, doneLabel ?: activity.getString(R.string.button_done)) { onDone() } else null
        undo = if (onUndo != null) Ui.iconButton(activity, R.drawable.ic_undo, activity.getString(R.string.button_undo)) { onUndo() } else null
        redo = if (onRedo != null) Ui.iconButton(activity, R.drawable.ic_redo, activity.getString(R.string.button_redo)) { onRedo() } else null
        eraser = if (showEraser) Ui.button(activity, activity.getString(R.string.button_eraser)) { setErasing(!erasing) } else null
        val buttons = listOfNotNull(undo, redo, eraser, done)
        if (buttons.isNotEmpty()) {
            column.addView(Ui.buttonRow(activity, *buttons.toTypedArray()), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }
        timing = Ui.debugLabel(activity)?.also { label ->
            column.addView(label, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }
        root.addView(column, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))

        handover.onReady = { onReady() }
        handover.onMenu = {
            Design.gameMenu(
                activity,
                penForMenu,
                onRestart = onRestart,
                onRules = { RuleCard.show(activity, gameId) },
                onBack = { activity.finish() },
            )
        }
        root.addView(handover, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))

        revealBox.visibility = View.GONE
        root.addView(revealBox, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))

        pen = PenSession(activity, board)
        penForMenu = pen
        pen.chrome = listOf(status) + (if (showCards) listOf(cards[0], cards[1]) else emptyList()) + listOfNotNull(timing)
        pen.onStroke = { stroke ->
            if (erasing && onEraseStroke != null) onEraseStroke.invoke(stroke) else onStroke(stroke)
        }
        pen.onEraseStroke = { stroke -> onEraseStroke?.invoke(stroke) }
        pen.onTiming = { ms -> showTiming(ms) }
        pen.onCreate()
        activity.setContentView(root)
        activity.insetScreen(root)
        pen.setPaused(true)
        RuleCard.maybeShow(activity, gameId)
    }

    /** Undo/Redo enabled state after every change. */
    fun setTools(canUndo: Boolean, canRedo: Boolean) {
        undo?.let {
            it.isEnabled = canUndo
            it.alpha = if (canUndo) 1f else 0.35f
        }
        redo?.let {
            it.isEnabled = canRedo
            it.alpha = if (canRedo) 1f else 0.35f
        }
    }

    /** Turns the eraser on or off; it is clearly shown while it is on. */
    fun setErasing(on: Boolean) {
        erasing = on
        val e = eraser ?: return
        Ui.setOn(e, on)
        e.setBackground(Design.rounded(activity, fill = if (on) Design.INK else Design.PAPER, stroke = Design.INK))
        e.setTextColor(if (on) Design.PAPER else Design.INK)
        // While the eraser is on the live ink is hidden: an erasing stroke never shows as ink.
        pen.setInkVisible(!on)
    }

    /** The same turn cards as the duels: the active one is black and says what to do. */
    fun setTurn(player: Int?, instruction: String) {
        if (!showCards) return
        for (p in 0..1) {
            val active = player != null && p == player
            cards[p].bind(
                player = p,
                active = active,
                turnLine = if (active && instruction.isNotEmpty()) activity.getString(R.string.your_turn, instruction) else "",
                badgeText = null,
            )
        }
    }

    /** Set by the screen's owner: "Another prompt" was tapped. */
    var onAnother: (() -> Unit)? = null

    fun setAnotherVisible(visible: Boolean) {
        another?.visibility = if (visible) View.VISIBLE else View.GONE
    }

    fun setPrompt(text: String) {
        prompt.text = text
        prompt.visibility = if (text.isEmpty()) View.GONE else View.VISIBLE
    }

    fun setStatus(text: String) {
        status.text = text
    }

    fun showHandover(title: String, line: String, player: Int, tag: String, onBack: (() -> Unit)? = null) {
        setErasing(false)
        pen.setSideButtonErase(false)
        pen.setPaused(true)
        setTurn(null, "")
        handover.onBack = onBack
        handover.show(title, line, player, tag, back = onBack != null)
    }

    fun hideHandover() {
        handover.hide()
        // Drawing again: the pen's own side-button eraser works where the game has an Eraser.
        pen.setSideButtonErase(eraserAllowed)
        pen.setPaused(false)
        pen.requestRedraw(full = false, region = null)
    }

    /** Shows the reveal page over the finished drawing; the pen stays off. */
    fun showReveal(view: View) {
        setErasing(false)
        pen.setSideButtonErase(false)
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

/** The reveal page: the picture's own title wrapped to two lines on a wash, the picture, captions, buttons. */
class RevealView(
    activity: Activity,
    picture: io.github.wdaniel1993.inkduo.core.data.GalleryPicture,
    private val caption: String,
    private val captions: Pair<String, String>? = null,
    /** A Growing Map picture is shown at the full page width; the page scrolls for the rumours. */
    private val scrollPicture: Boolean = false,
    private val onAgain: () -> Unit,
) : LinearLayout(activity) {

    init {
        orientation = VERTICAL
        setBackgroundColor(android.graphics.Color.WHITE)
        setPadding(
            Design.dp(activity, Design.MARGIN_DP), Design.dp(activity, 24),
            Design.dp(activity, Design.MARGIN_DP), Design.dp(activity, Design.MARGIN_DP),
        )
        val heading = FrameLayout(activity)
        heading.addView(WashBackdrop(activity), LayoutParams(MATCH_PARENT, MATCH_PARENT))
        heading.addView(
            Design.text(activity, 40f, 700).apply {
                text = picture.title
                gravity = Gravity.CENTER
                maxLines = 2
                ellipsize = android.text.TextUtils.TruncateAt.END
                setPadding(Design.dp(activity, 24), Design.dp(activity, 8), Design.dp(activity, 24), Design.dp(activity, 8))
            },
            FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT),
        )
        addView(heading, LayoutParams(MATCH_PARENT, Design.dp(activity, 120)))
        val view = PictureView(activity).apply {
            this.picture = picture
            fillWidth = scrollPicture
        }
        if (scrollPicture) {
            val scroll = android.widget.ScrollView(activity).apply { addView(view, LayoutParams(MATCH_PARENT, WRAP_CONTENT)) }
            addView(scroll, LayoutParams(MATCH_PARENT, 0, 1f))
        } else {
            addView(view, LayoutParams(MATCH_PARENT, 0, 1f))
        }
        if (captions != null) {
            val row = rowOf(
                activity,
                Design.text(activity, 23f, 500).apply { text = captions.first; gravity = Gravity.CENTER },
                Design.text(activity, 23f, 500).apply { text = captions.second; gravity = Gravity.CENTER },
            )
            addView(row, LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = Design.dp(activity, 12) })
        } else if (caption.isNotEmpty() && caption != picture.title) {
            addView(
                Design.text(activity, 23f, 500).apply { gravity = Gravity.CENTER; text = caption },
                LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = Design.dp(activity, 4) },
            )
        }
        val again = Ui.primaryButton(activity, activity.getString(R.string.reveal_play_again), onAgain)
        val menu = Ui.button(activity, activity.getString(R.string.button_menu)) { activity.finish() }
        addView(
            Ui.buttonRow(activity, 120, again, menu),
            LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = Design.dp(activity, 12) },
        )
    }
}

/** Shared bits of the Together Activities: the store, the saver and the reveal picture builder. */
abstract class TogetherActivity : InkActivity() {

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
