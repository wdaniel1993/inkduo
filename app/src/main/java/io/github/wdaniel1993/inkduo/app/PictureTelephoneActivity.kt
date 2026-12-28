package io.github.wdaniel1993.inkduo.app

import android.app.AlertDialog
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import io.github.wdaniel1993.inkduo.R
import io.github.wdaniel1993.inkduo.core.data.GalleryPicture
import io.github.wdaniel1993.inkduo.core.data.PictureTelephoneCodec
import io.github.wdaniel1993.inkduo.core.data.Session
import io.github.wdaniel1993.inkduo.core.data.TelephoneChain
import io.github.wdaniel1993.inkduo.core.data.TelephoneCompose
import io.github.wdaniel1993.inkduo.core.data.TelephonePrompts
import io.github.wdaniel1993.inkduo.core.data.TelephoneRules
import io.github.wdaniel1993.inkduo.core.data.TelephoneSnapshot
import io.github.wdaniel1993.inkduo.core.game.DrawnStroke
import io.github.wdaniel1993.inkduo.core.game.InkLine
import io.github.wdaniel1993.inkduo.core.game.InkStyle
import io.github.wdaniel1993.inkduo.core.game.LineTools
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import java.util.Random

/**
 * Picture Telephone / "Stille Post" (Together): two chains run at once, one started by each
 * player. Order: Fox draws prompt 1, Owl draws prompt 2, Fox writes a sentence about Owl's
 * drawing, Owl writes a sentence about Fox's drawing, then Fox draws Owl's sentence and Owl draws
 * Fox's sentence. Every player sees only the step right before their own, behind a handover page.
 */
class PictureTelephoneActivity : TogetherActivity() {


    private enum class Phase { HANDOVER, ACTIVE, FINISHED }
    private enum class Kind { DRAW1, SENTENCE, DRAW2 }

    private lateinit var board: InkBoardView
    private lateinit var handover: HandoverView
    private lateinit var cards: List<PlayerCardView>
    private lateinit var prompt: TextView
    private lateinit var status: TextView
    private lateinit var revealBox: FrameLayout
    private lateinit var pen: PenSession
    private var undoButton: Button? = null
    private var redoButton: Button? = null
    private var eraserButton: Button? = null
    private var doneButton: Button? = null
    private var revealView: View? = null
    private var timing: TextView? = null

    private val chains = ArrayList<TelephoneChain>()
    private var turn = 0
    private var tools = LineTools()
    private var erasing = false
    private var pendingInitial: List<Stroke> = emptyList()
    private var phase = Phase.HANDOVER
    private val random = Random()
    private val deviceLanguage: String get() = resources.configuration.locales[0].language
    private val density get() = resources.displayMetrics.density

    /** For tests: the chain prompts and the current turn. */
    internal val currentTurn: Int get() = turn
    internal val currentChains: List<TelephoneChain> get() = chains.mapIndexed { i, c -> merge(i, c) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startSession()
        val root = FrameLayout(this)
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                Design.dp(this@PictureTelephoneActivity, Design.MARGIN_DP), Design.dp(this@PictureTelephoneActivity, 24),
                Design.dp(this@PictureTelephoneActivity, Design.MARGIN_DP), Design.dp(this@PictureTelephoneActivity, Design.GAP_DP),
            )
        }
        column.addView(
            Design.header(
                this,
                getString(R.string.title_picturetelephone),
                onBack = { finish() },
                onHelp = null,
                onRestart = { restartFromMenu() },
                onRules = { RuleCard.show(this, GAME_ID) },
                onMenu = { Design.gameMenu(this, pen, onRestart = { restartFromMenu() }, onRules = { RuleCard.show(this, GAME_ID) }, onBack = { finish() }) },
            ),
            LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT),
        )
        cards = listOf(PlayerCardView(this), PlayerCardView(this))
        column.addView(
            rowOf(this, cards[0], cards[1]),
            LinearLayout.LayoutParams(MATCH_PARENT, Design.dp(this, 132)).apply { topMargin = Design.dp(this@PictureTelephoneActivity, Design.GAP_DP) },
        )
        prompt = Design.text(this, 27f, 600).apply {
            gravity = Gravity.CENTER
            tag = PROMPT_TAG
        }
        column.addView(prompt, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = Design.dp(this@PictureTelephoneActivity, Design.GAP_DP) })
        status = Design.text(this, 23f, 500).apply {
            gravity = Gravity.CENTER
            tag = BoardGameActivity.STATUS_TAG
        }
        column.addView(status, LinearLayout.LayoutParams(MATCH_PARENT, Design.dp(this, 56)))
        board = InkBoardView(this)
        column.addView(board, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        val undo = Ui.iconButton(this, R.drawable.ic_undo, getString(R.string.button_undo)) { onUndo() }
        val redo = Ui.iconButton(this, R.drawable.ic_redo, getString(R.string.button_redo)) { onRedo() }
        val eraser = Ui.button(this, getString(R.string.button_eraser)) { setErasing(!erasing) }
        val done = Ui.button(this, getString(R.string.button_done)) { onDone() }
        undoButton = undo
        redoButton = redo
        eraserButton = eraser
        doneButton = done
        column.addView(Ui.buttonRow(this, undo, redo, eraser, done), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        timing = Ui.debugLabel(this)?.also { column.addView(it, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)) }
        root.addView(column, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))

        handover = HandoverView(this)
        handover.onReady = { onReady() }
        handover.onMenu = { Design.gameMenu(this, pen, onRestart = { restartFromMenu() }, onRules = { RuleCard.show(this, GAME_ID) }, onBack = { finish() }) }
        root.addView(handover, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))

        revealBox = FrameLayout(this).apply { visibility = View.GONE }
        root.addView(revealBox, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))

        pen = PenSession(this, board)
        pen.chrome = listOf(status, prompt, cards[0], cards[1]) + listOfNotNull(timing)
        pen.onStroke = { stroke -> if (erasing) eraseStroke(stroke) else onStroke(stroke) }
        pen.onEraseStroke = { stroke -> eraseStroke(stroke) }
        pen.onTiming = { ms -> showTiming(ms) }
        pen.onCreate()
        setContentView(root)
        insetScreen(root)
        pen.setPaused(true)
        if (!restore()) newGame()
        RuleCard.maybeShow(this, GAME_ID)
    }

    // ---------- game flow ----------

    private fun newGame() {
        val (p1, p2) = TelephonePrompts.two(random, deviceLanguage)
        chains.clear()
        chains.add(TelephoneChain(prompt = p1))
        chains.add(TelephoneChain(prompt = p2))
        turn = 0
        tools = LineTools()
        pendingInitial = emptyList()
        showHandover()
    }

    private fun kindOf(t: Int): Kind = when (if (t >= TelephoneRules.TURNS) 0 else TelephoneRules.kind(t)) {
        1 -> Kind.SENTENCE
        2 -> Kind.DRAW2
        else -> Kind.DRAW1
    }

    private fun kind(): Kind = kindOf(turn)
    private fun player(): Int = TelephoneRules.player(turn)
    private fun chainIndex(): Int = TelephoneRules.chain(turn)

    /** The step before this turn in its chain: what this player may see. */
    private fun previousStep(): List<Stroke>? = TelephoneRules.previous(turn, chains[chainIndex()])

    private fun showHandover() {
        phase = Phase.HANDOVER
        setErasing(false)
        pen.setPaused(true)
        board.clearStrokes()
        board.underlay = null
        for (p in 0..1) cards[p].bind(player = p, active = p == player(), turnLine = "", badgeText = null)
        val player = player()
        val title = getString(R.string.telephone_handover_title, Ui.playerName(this, player))
        val line = when (kind()) {
            Kind.DRAW1 -> getString(R.string.telephone_draw_secret)
            Kind.SENTENCE -> getString(R.string.telephone_sentence_line)
            Kind.DRAW2 -> getString(R.string.telephone_last_draw_line)
        }
        prompt.text = title
        prompt.visibility = View.GONE
        status.text = ""
        setToolsVisibility(active = false)
        board.requestRedraw(full = true, region = null)
        handover.show(title, line, player, getString(R.string.telephone_chain_tag, chainIndex() + 1), back = false)
    }

    private fun onReady() {
        if (phase != Phase.HANDOVER) return
        phase = Phase.ACTIVE
        handover.hide()
        val initial = pendingInitial
        pendingInitial = emptyList()
        startTurnUi(initial = initial)
    }

    /** Sets up the board and chrome for the current turn; [initial] are already-written strokes. */
    private fun startTurnUi(initial: List<Stroke>) {
        val player = player()
        val kind = kind()
        tools = LineTools().apply { startTurn(player, turn) }
        initial.forEach { s -> tools.add(InkLine(listOf(s), player, turn)) }
        rebuildBoard()
        setUnderlay()
        prompt.text = when (kind) {
            Kind.DRAW1 -> getString(R.string.prompt_line, chains[chainIndex()].prompt)
            Kind.SENTENCE -> getString(R.string.telephone_describe)
            Kind.DRAW2 -> getString(R.string.telephone_hint)
        }
        prompt.visibility = View.VISIBLE
        val instruction = when (kind) {
            Kind.DRAW1 -> getString(R.string.telephone_draw_hint)
            Kind.SENTENCE -> getString(R.string.telephone_sentence_hint)
            Kind.DRAW2 -> getString(R.string.telephone_hint)
        }
        cards[0].bind(player = 0, active = player == 0, turnLine = if (player == 0) getString(R.string.your_turn, instruction) else "", badgeText = null)
        cards[1].bind(player = 1, active = player == 1, turnLine = if (player == 1) getString(R.string.your_turn, instruction) else "", badgeText = null)
        setToolsVisibility(active = true)
        if (eraserButton?.visibility == View.VISIBLE) setErasing(false)
        updateChrome()
        pen.setSideButtonErase(true)
        pen.setPaused(false)
        pen.requestRedraw(full = true, region = null)
    }

    private fun setUnderlay() {
        val prev = previousStep()
        val kind = kind()
        board.underlay = if (prev == null) null else { canvas ->
            drawPrevious(canvas, prev, kind)
        }
    }

    private fun drawPrevious(canvas: Canvas, strokes: List<Stroke>, kind: Kind) {
        val w = board.width.toFloat()
        val h = board.height.toFloat()
        if (w <= 0f || h <= 0f) return
        val guide = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(90, 90, 90)
            style = Paint.Style.STROKE
            strokeWidth = 2f * density
        }
        if (kind == Kind.SENTENCE) {
            // The drawing to describe sits in the top part; two ruled lines below are where to write.
            drawFitted(canvas, strokes, w * 0.06f, h * 0.03f, w * 0.88f, h * 0.42f)
            canvas.drawLine(w * 0.05f, h * 0.665f, w * 0.95f, h * 0.665f, guide)
            canvas.drawLine(w * 0.05f, h * 0.905f, w * 0.95f, h * 0.905f, guide)
        } else {
            // The handwritten sentence to draw: at most 30 % of the upper board; the drawing gets the rest.
            drawFitted(canvas, strokes, w * 0.06f, h * 0.02f, w * 0.88f, h * 0.28f)
            canvas.drawLine(w * 0.05f, h * 0.30f, w * 0.95f, h * 0.30f, guide)
        }
    }

    /** Draws [strokes] fitted into the box, never enlarged more than 1.5x, at the normal line width. */
    private fun drawFitted(canvas: Canvas, strokes: List<Stroke>, boxLeft: Float, boxTop: Float, boxW: Float, boxH: Float) {
        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        for (stroke in strokes) for (p in stroke.points) {
            minX = minOf(minX, p.x); minY = minOf(minY, p.y)
            maxX = maxOf(maxX, p.x); maxY = maxOf(maxY, p.y)
        }
        if (minX > maxX) return
        val bw = (maxX - minX).coerceAtLeast(1f)
        val bh = (maxY - minY).coerceAtLeast(1f)
        val scale = minOf(boxW / bw, boxH / bh, 1.5f)
        val ox = boxLeft + (boxW - bw * scale) / 2f
        val oy = boxTop + (boxH - bh * scale) / 2f
        val palette = InkPalette(density)
        for (stroke in strokes) {
            val moved = Stroke(stroke.points.map { p ->
                io.github.wdaniel1993.inkduo.core.ink.InkPoint(ox + (p.x - minX) * scale, oy + (p.y - minY) * scale, p.pressure)
            })
            palette.draw(canvas, DrawnStroke(InkStyle.SOLID, moved))
        }
    }

    private fun setToolsVisibility(active: Boolean) {
        val kind = kind()
        undoButton?.visibility = if (active) View.VISIBLE else View.INVISIBLE
        redoButton?.visibility = if (active) View.VISIBLE else View.INVISIBLE
        eraserButton?.visibility = if (active) View.VISIBLE else View.INVISIBLE
        doneButton?.visibility = if (active) View.VISIBLE else View.INVISIBLE
    }

    private fun updateChrome() {
        undoButton?.isEnabled = tools.canUndo()
        undoButton?.alpha = if (tools.canUndo()) 1f else 0.35f
        redoButton?.isEnabled = tools.canRedo()
        redoButton?.alpha = if (tools.canRedo()) 1f else 0.35f
        status.text = when {
            phase != Phase.ACTIVE -> ""
            kind() == Kind.SENTENCE -> ""
            else -> getString(R.string.telephone_progress, tools.strokes().size.coerceAtMost(TelephoneRules.MAX_LINES), TelephoneRules.MAX_LINES)
        }
    }

    private fun onStroke(stroke: Stroke) {
        if (phase != Phase.ACTIVE) return
        val kind = kind()
        val count = tools.strokes().size
        if (!TelephoneRules.canAddLine(count, kind.code())) {
            status.text = getString(R.string.telephone_too_many)
            pen.requestRedraw(full = false, region = null)
            return
        }
        tools.add(InkLine(listOf(stroke), player(), turn))
        board.add(DrawnStroke(InkStyle.SOLID, stroke))
        afterChange(region = null)
    }

    private fun eraseStroke(stroke: Stroke) {
        if (phase != Phase.ACTIVE) return
        if (tools.erase(stroke, ERASE_DP * density)) afterChange(region = null)
    }

    private fun onUndo() {
        if (phase != Phase.ACTIVE) return
        if (tools.undo()) afterChange(region = null)
    }

    private fun onRedo() {
        if (phase != Phase.ACTIVE || erasing) return
        if (tools.redo()) afterChange(region = null)
    }

    private fun afterChange(region: android.graphics.Rect?) {
        rebuildBoard()
        updateChrome()
        save()
        pen.requestRedraw(full = false, region = region)
    }

    private fun rebuildBoard() {
        board.clearStrokes()
        tools.strokes().forEach { board.add(it) }
    }

    private fun setErasing(on: Boolean) {
        erasing = on
        val e = eraserButton ?: return
        Ui.setOn(e, on)
        e.setBackground(Design.rounded(this, fill = if (on) Design.INK else Design.PAPER, stroke = Design.INK))
        e.setTextColor(if (on) Design.PAPER else Design.INK)
        pen.setInkVisible(!on)
    }

    private fun onDone() {
        if (phase != Phase.ACTIVE) return
        val lines = tools.strokes().map { it.stroke }
        if (lines.isEmpty()) {
            status.text = getString(if (kind() == Kind.SENTENCE) R.string.telephone_need_sentence else R.string.telephone_need_line)
            pen.requestRedraw(full = false, region = null)
            return
        }
        val index = chainIndex()
        val chain = merge(index, chains[index])
        chains[index] = when (kind()) {
            Kind.DRAW1 -> chain.copy(drawing1 = lines)
            Kind.SENTENCE -> chain.copy(sentence = lines)
            Kind.DRAW2 -> chain.copy(drawing2 = lines)
        }
        tools = LineTools()
        pendingInitial = emptyList()
        board.clearStrokes()
        turn++
        if (turn >= TelephoneRules.TURNS) {
            endGame()
        } else {
            save()
            showHandover()
            board.requestRedraw(full = true, region = null)
        }
    }

    private fun endGame() {
        setErasing(false)
        phase = Phase.FINISHED
        pen.setPaused(true)
        pen.setSideButtonErase(false)
        pen.requestRedraw(full = true, region = null)
        turn = TelephoneRules.TURNS
        val w = PICTURE_W
        val h = PICTURE_H
        val bw = if (board.width > 0) board.width.toFloat() else 1200f
        val bh = if (board.height > 0) board.height.toFloat() else 1200f
        val created = System.currentTimeMillis()
        val drewRes = R.string.telephone_step_draw
        val wroteRes = R.string.telephone_step_write
        pictures = chains.mapIndexed { i, c ->
            // Who made each of the three steps comes from the turn list (never a fixed rule).
            val stepLabels = (0..2).map { stage ->
                val who = Ui.playerName(this, TelephoneRules.stagePlayer(i, stage))
                getString(if (stage == 1) wroteRes else drewRes, who)
            }
            GalleryPicture(
                id = store.nextPictureId() + i,
                game = GAME_ID,
                title = c.prompt,
                createdAt = created,
                width = w,
                height = h,
                layers = TelephoneCompose.layers(c, bw, bh, w, h),
                labels = stepLabels,
            )
        }
        pictures.forEach { p -> saver.post { store.addPicture(p) } }
        saver.post { store.clearSession(GAME_ID) }
        showReveal(0)
    }

    private var pictures: List<GalleryPicture> = emptyList()

    private fun showReveal(index: Int) {
        val picture = pictures.getOrNull(index) ?: return
        val view = TelephoneRevealView(
            this,
            picture,
            chainLabel = getString(R.string.telephone_chain, index + 1, 2),
            showNext = index == 0,
            onNext = { showReveal(1) },
            onAgain = { restart() },
            onMenu = { finish() },
        )
        revealBox.removeAllViews()
        revealBox.addView(view, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        revealBox.visibility = View.VISIBLE
        handover.hide()
    }

    private fun hideReveal() {
        revealBox.removeAllViews()
        revealBox.visibility = View.GONE
        pictures = emptyList()
    }

    private fun restart() {
        hideReveal()
        saver.post { store.clearSession(GAME_ID) }
        newGame()
    }

    private fun restartFromMenu() {
        val drawn = chains.any { it.drawing1.isNotEmpty() || it.sentence.isNotEmpty() || it.drawing2.isNotEmpty() } ||
            tools.strokes().isNotEmpty() || phase == Phase.FINISHED
        if (!drawn) {
            restart()
            return
        }
        GameDialogs.alert(
            pen,
            AlertDialog.Builder(this).setMessage(R.string.restart_confirm),
            positive = R.string.menu_restart,
            onPositive = { restart() },
            negative = R.string.button_cancel,
        )
    }

    // ---------- saving and restoring ----------

    /** Chain [index] with the strokes of the current turn merged in (those are not committed yet). */
    private fun merge(index: Int, chain: TelephoneChain): TelephoneChain {
        if (phase != Phase.ACTIVE || index != chainIndex()) return chain
        val lines = tools.strokes().map { it.stroke }
        return when (kind()) {
            Kind.DRAW1 -> chain.copy(drawing1 = lines)
            Kind.SENTENCE -> chain.copy(sentence = lines)
            Kind.DRAW2 -> chain.copy(drawing2 = lines)
        }
    }

    private fun save() {
        if (phase == Phase.FINISHED || chains.size < 2) return
        val snapshot = TelephoneSnapshot((0..1).map { i -> merge(i, chains[i]) }, turn)
        saver.save(Session(GAME_ID, PictureTelephoneCodec.encode(snapshot)))
    }

    /** Restores a half-played game; false when there is nothing to continue. */
    private fun restore(): Boolean {
        val session = store.loadSession(GAME_ID)?.takeIf { it.game == GAME_ID } ?: return false
        val snapshot = runCatching { PictureTelephoneCodec.decode(session.state) }.getOrNull() ?: return false
        // Older test builds had the last two turns on the wrong chains: drop such unfinished games.
        if (snapshot.layout != 2) {
            store.clearSession(GAME_ID)
            return false
        }
        if (snapshot.turn >= TelephoneRules.TURNS) return false
        chains.clear()
        chains.addAll(snapshot.chains)
        turn = snapshot.turn
        val index = chainIndex()
        val current = chains[index]
        val partial: List<Stroke> = when (kind()) {
            Kind.DRAW1 -> current.drawing1
            Kind.SENTENCE -> current.sentence
            Kind.DRAW2 -> current.drawing2
        }
        chains[index] = when (kind()) {
            Kind.DRAW1 -> current.copy(drawing1 = emptyList())
            Kind.SENTENCE -> current.copy(sentence = emptyList())
            Kind.DRAW2 -> current.copy(drawing2 = emptyList())
        }
        // Every turn starts with its handover page, even the half-drawn one being resumed; the
        // partial strokes come back in the tools when the player taps "I'm ready".
        tools = LineTools()
        pendingInitial = partial
        if (partial.isNotEmpty()) {
            chains[index] = when (kind()) {
                Kind.DRAW1 -> current.copy(drawing1 = partial)
                Kind.SENTENCE -> current.copy(sentence = partial)
                Kind.DRAW2 -> current.copy(drawing2 = partial)
            }
        }
        showHandover()
        return true
    }

    private fun showTiming(ms: Long) {
        val label = timing ?: return
        label.text = getString(R.string.pen_lift_ms, ms)
        pen.refreshView(label)
    }

    override fun onStart() {
        super.onStart()
        pen.onStart()
    }

    override fun onStop() {
        pen.onStop()
        save()
        saver.flush()
        super.onStop()
    }

    override fun onDestroy() {
        pen.onDestroy()
        super.onDestroy()
    }

    companion object {
        const val GAME_ID = "pictureTelephone"
        const val PROMPT_TAG = "telephonePrompt"
        private const val ERASE_DP = 24f
        private const val PICTURE_W = 1200f
        private const val PICTURE_H = 1800f
        private fun Kind.code(): Int = when (this) { Kind.SENTENCE -> 1; Kind.DRAW2 -> 2; Kind.DRAW1 -> 0 }
    }
}

/** One finished chain on its own page: the prompt as title, the composed picture, Next / Play again / Menu. */
class TelephoneRevealView(
    activity: PictureTelephoneActivity,
    picture: GalleryPicture,
    chainLabel: String,
    showNext: Boolean,
    onNext: () -> Unit,
    onAgain: () -> Unit,
    onMenu: () -> Unit,
) : LinearLayout(activity) {

    init {
        orientation = VERTICAL
        setBackgroundColor(Color.WHITE)
        setPadding(
            Design.dp(activity, Design.MARGIN_DP), Design.dp(activity, 24),
            Design.dp(activity, Design.MARGIN_DP), Design.dp(activity, Design.MARGIN_DP),
        )
        addView(
            Design.text(activity, 23f, 600, Design.INK).apply { text = chainLabel; gravity = Gravity.CENTER },
            LayoutParams(MATCH_PARENT, WRAP_CONTENT),
        )
        addView(
            Design.text(activity, 40f, 700).apply {
                text = picture.title
                gravity = Gravity.CENTER
                maxLines = 2
                ellipsize = android.text.TextUtils.TruncateAt.END
            },
            LayoutParams(MATCH_PARENT, Design.dp(activity, 120)),
        )
        val shown = picture
        val view = PictureView(activity).apply { this.picture = shown }
        addView(view, LayoutParams(MATCH_PARENT, 0, 1f))
        if (showNext) {
            val next = Ui.primaryButton(activity, activity.getString(R.string.telephone_next), onClick = onNext)
            addView(next, LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = Design.dp(activity, 12) })
        } else {
            val again = Ui.primaryButton(activity, activity.getString(R.string.reveal_play_again), onClick = onAgain)
            val menu = Ui.button(activity, activity.getString(R.string.button_menu)) { onMenu() }
            addView(
                Ui.buttonRow(activity, 120, again, menu),
                LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = Design.dp(activity, 12) },
            )
        }
    }
}
