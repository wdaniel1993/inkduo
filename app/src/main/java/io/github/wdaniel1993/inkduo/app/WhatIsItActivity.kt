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
import io.github.wdaniel1993.inkduo.core.data.WhatIsItCodec
import io.github.wdaniel1993.inkduo.core.data.Session
import io.github.wdaniel1993.inkduo.core.data.WhatIsItPicture
import io.github.wdaniel1993.inkduo.core.data.WhatIsItCompose
import io.github.wdaniel1993.inkduo.core.data.WhatIsItPrompts
import io.github.wdaniel1993.inkduo.core.data.WhatIsItRules
import io.github.wdaniel1993.inkduo.core.data.WhatIsItSnapshot
import io.github.wdaniel1993.inkduo.core.data.fitInto
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.DrawnStroke
import io.github.wdaniel1993.inkduo.core.game.InkLine
import io.github.wdaniel1993.inkduo.core.game.InkStyle
import io.github.wdaniel1993.inkduo.core.game.LineTools
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import java.util.Random

/**
 * What Is It? / "Was ist das?" (Together): four pictures, two drawn by each player. Fox draws 1,
 * Owl guesses 1 and draws 2, Fox guesses 2 and draws 3, Owl guesses 3 and draws 4, Fox guesses 4.
 * A handover page only when the tablet changes hands (four times); nobody sees a prompt that is
 * not theirs, and every picture is revealed and saved with the real prompt at the end.
 */
class WhatIsItActivity : TogetherActivity() {

    private enum class Phase { HANDOVER, ACTIVE, FINISHED }
    private enum class Kind { DRAW, GUESS }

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

    private val boards = ArrayList<WhatIsItPicture>()
    private var turn = 0
    private var tools = LineTools()
    private var erasing = false
    private var pendingInitial: List<Stroke> = emptyList()
    private var phase = Phase.HANDOVER
    /** The rectangle a restored game was fitted into; a save keeps it (see BoardFit). */
    private var drawingArea: Area? = null
    private var boardStarted = false
    private val random = Random()
    private val deviceLanguage: String get() = resources.configuration.locales[0].language
    private val density get() = resources.displayMetrics.density

    /** For tests: the chain prompts and the current turn. */
    internal val currentTurn: Int get() = turn
    internal val currentPictures: List<WhatIsItPicture> get() = boards.mapIndexed { i, c -> merge(i, c) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startSession()
        val root = FrameLayout(this)
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                Design.dp(this@WhatIsItActivity, Design.MARGIN_DP), Design.dp(this@WhatIsItActivity, 24),
                Design.dp(this@WhatIsItActivity, Design.MARGIN_DP), Design.dp(this@WhatIsItActivity, Design.GAP_DP),
            )
        }
        column.addView(
            Design.header(
                this,
                getString(R.string.title_whatisit),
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
            LinearLayout.LayoutParams(MATCH_PARENT, Design.dp(this, 132)).apply { topMargin = Design.dp(this@WhatIsItActivity, Design.GAP_DP) },
        )
        prompt = Design.text(this, 27f, 600).apply {
            gravity = Gravity.CENTER
            tag = PROMPT_TAG
        }
        column.addView(prompt, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = Design.dp(this@WhatIsItActivity, Design.GAP_DP) })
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
        // Restored once the board has its size: a save from another window is fitted to it.
        board.addOnLayoutChangeListener { _, l, t, r, b, _, _, _, _ ->
            if (!boardStarted && r - l > 0 && b - t > 0) {
                boardStarted = true
                if (!restore()) newGame()
            }
        }
        RuleCard.maybeShow(this, GAME_ID)
    }

    // ---------- game flow ----------

    private fun newGame() {
        val prompts = WhatIsItPrompts.four(random, deviceLanguage)
        boards.clear()
        prompts.forEach { boards.add(WhatIsItPicture(prompt = it)) }
        drawingArea = null
        turn = 0
        tools = LineTools()
        pendingInitial = emptyList()
        showCover()
    }

    /** The cover before the first prompt: "Fox starts" / "Owl, look away!" until I'm ready. */
    private fun showCover() {
        phase = Phase.HANDOVER
        setErasing(false)
        pen.setPaused(true)
        board.clearStrokes()
        board.underlay = null
        for (p in 0..1) cards[p].bind(player = p, active = false, turnLine = "", badgeText = null)
        prompt.visibility = View.GONE
        status.text = ""
        setToolsVisibility(active = false)
        board.requestRedraw(full = true, region = null)
        val first = WhatIsItRules.player(0)
        val other = 1 - first
        val title = getString(R.string.whatisit_cover_title, Ui.playerName(this, first))
        val line = getString(R.string.whatisit_cover_line, Ui.playerName(this, other))
        handover.show(title, line, first, getString(R.string.telephone_chain_tag, 1), back = false)
    }

    private fun kindOf(t: Int): Kind =
        if (t >= WhatIsItRules.TURNS) Kind.DRAW else if (WhatIsItRules.kind(t) == 1) Kind.GUESS else Kind.DRAW

    private fun kind(): Kind = kindOf(turn)
    private fun player(): Int = WhatIsItRules.player(turn)
    private fun pictureIndex(): Int = WhatIsItRules.picture(turn)

    /** What this player may see: only the drawing when guessing, nothing when drawing. */
    private fun previousStep(): List<Stroke>? = WhatIsItRules.previous(turn, boards[pictureIndex()])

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
            Kind.DRAW -> getString(R.string.telephone_draw_secret)
            Kind.GUESS -> getString(R.string.telephone_guess_secret)
        }
        prompt.text = title
        prompt.visibility = View.GONE
        status.text = ""
        setToolsVisibility(active = false)
        board.requestRedraw(full = true, region = null)
        handover.show(title, line, player, getString(R.string.telephone_chain_tag, pictureIndex() + 1), back = false)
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
            Kind.DRAW -> getString(R.string.prompt_line, boards[pictureIndex()].prompt)
            Kind.GUESS -> getString(R.string.telephone_guess_line)
        }
        prompt.visibility = View.VISIBLE
        val instruction = when (kind) {
            Kind.DRAW -> getString(R.string.telephone_draw_hint)
            Kind.GUESS -> getString(R.string.telephone_guess_hint)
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
        board.underlay = if (prev == null) null else { canvas ->
            drawPrevious(canvas, prev)
        }
    }

    private fun drawPrevious(canvas: Canvas, strokes: List<Stroke>) {
        val w = board.width.toFloat()
        val h = board.height.toFloat()
        if (w <= 0f || h <= 0f) return
        val guide = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(90, 90, 90)
            style = Paint.Style.STROKE
            strokeWidth = 2f * density
        }
        // The drawing to guess sits in the top part; two ruled lines below are where to write.
        drawFitted(canvas, strokes, w * 0.06f, h * 0.03f, w * 0.88f, h * 0.42f)
        canvas.drawLine(w * 0.05f, h * 0.665f, w * 0.95f, h * 0.665f, guide)
        canvas.drawLine(w * 0.05f, h * 0.905f, w * 0.95f, h * 0.905f, guide)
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
            kind() == Kind.GUESS -> ""
            else -> getString(R.string.telephone_progress, tools.strokes().size.coerceAtMost(WhatIsItRules.MAX_LINES), WhatIsItRules.MAX_LINES)
        }
    }

    private fun onStroke(stroke: Stroke) {
        if (phase != Phase.ACTIVE) return
        val kind = kind()
        val count = tools.strokes().size
        if (!WhatIsItRules.canAddLine(count, kind.code())) {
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
            status.text = getString(if (kind() == Kind.GUESS) R.string.telephone_need_sentence else R.string.telephone_need_line)
            pen.requestRedraw(full = false, region = null)
            return
        }
        val index = pictureIndex()
        val item = merge(index, boards[index])
        boards[index] = when (kind()) {
            Kind.DRAW -> item.copy(drawing = lines)
            Kind.GUESS -> item.copy(guess = lines)
        }
        tools = LineTools()
        pendingInitial = emptyList()
        board.clearStrokes()
        turn++
        if (turn >= WhatIsItRules.TURNS) {
            endGame()
        } else if (WhatIsItRules.needsHandover(turn)) {
            save()
            showHandover()
            board.requestRedraw(full = true, region = null)
        } else {
            save()
            phase = Phase.ACTIVE
            handover.hide()
            startTurnUi(emptyList())
            board.requestRedraw(full = true, region = null)
        }
    }

    private fun endGame() {
        setErasing(false)
        phase = Phase.FINISHED
        pen.setPaused(true)
        pen.setSideButtonErase(false)
        pen.requestRedraw(full = true, region = null)
        turn = WhatIsItRules.TURNS
        val w = PICTURE_W
        val h = PICTURE_H
        val bw = if (board.width > 0) board.width.toFloat() else 1200f
        val bh = if (board.height > 0) board.height.toFloat() else 1200f
        val created = System.currentTimeMillis()
        val drewRes = R.string.telephone_step_draw
        val guessRes = R.string.telephone_step_guess
        pictures = boards.mapIndexed { i, c ->
            val drewBy = Ui.playerName(this, WhatIsItRules.stagePlayer(i, 0))
            val guessedBy = Ui.playerName(this, WhatIsItRules.stagePlayer(i, 1))
            GalleryPicture(
                id = store.nextPictureId() + i,
                game = GAME_ID,
                title = c.prompt,
                createdAt = created,
                width = w,
                height = h,
                layers = WhatIsItCompose.layers(c, bw, bh, w, h),
                labels = listOf(getString(drewRes, drewBy), getString(guessRes, guessedBy)),
            )
        }
        pictures.forEach { p -> saver.post { store.addPicture(p) } }
        saver.post { store.clearSession(GAME_ID) }
        showReveal(0)
    }

    private var pictures: List<GalleryPicture> = emptyList()

    private fun showReveal(index: Int) {
        val picture = pictures.getOrNull(index) ?: return
        val view = WhatIsItRevealView(
            this,
            picture,
            chainLabel = getString(R.string.telephone_chain, index + 1, WhatIsItRules.PICTURES),
            showNext = index < WhatIsItRules.PICTURES - 1,
            onNext = { showReveal(index + 1) },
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
        val drawn = boards.any { it.drawing.isNotEmpty() || it.guess.isNotEmpty() } ||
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

    /** Picture [index] with the strokes of the current turn merged in (those are not committed yet). */
    private fun merge(index: Int, picture: WhatIsItPicture): WhatIsItPicture {
        if (phase != Phase.ACTIVE || index != pictureIndex()) return picture
        val lines = tools.strokes().map { it.stroke }
        return when (kind()) {
            Kind.DRAW -> picture.copy(drawing = lines)
            Kind.GUESS -> picture.copy(guess = lines)
        }
    }

    private fun save() {
        if (phase == Phase.FINISHED || boards.size < WhatIsItRules.PICTURES) return
        val boardArea = Area(0f, 0f, board.width.toFloat(), board.height.toFloat())
        val snapshot = WhatIsItSnapshot((0 until WhatIsItRules.PICTURES).map { i -> merge(i, boards[i]) }, turn, drawingArea ?: boardArea)
        saver.save(Session(GAME_ID, WhatIsItCodec.encode(snapshot)))
    }

    /** Restores a half-played game; false when there is nothing to continue. */
    private fun restore(): Boolean {
        val session = store.loadSession(GAME_ID)?.takeIf { it.game == GAME_ID } ?: return false
        val boardArea = Area(0f, 0f, board.width.toFloat(), board.height.toFloat())
        val snapshot = runCatching { WhatIsItCodec.decode(session.state) }.getOrNull()?.fitInto(boardArea) ?: return false
        if (snapshot.turn >= WhatIsItRules.TURNS) return false
        drawingArea = snapshot.area
        boards.clear()
        boards.addAll(snapshot.pictures)
        turn = snapshot.turn
        val index = pictureIndex()
        val current = boards[index]
        val partial: List<Stroke> = when (kind()) {
            Kind.DRAW -> current.drawing
            Kind.GUESS -> current.guess
        }
        // The partial strokes stay in the picture and come back in the tools; the saved value is
        // never overwritten by the empty LineTools before the player continues.
        tools = LineTools()
        pendingInitial = partial
        // A reopened drawing turn always shows a page first, so no prompt is visible before the
        // button is tapped; a guess turn whose player changed shows the handover page.
        if (turn == 0) {
            showCover()
        } else if (WhatIsItRules.kind(turn) == 0 || WhatIsItRules.needsHandover(turn)) {
            showHandover()
        } else {
            phase = Phase.ACTIVE
            handover.hide()
            val initial = pendingInitial
            pendingInitial = emptyList()
            startTurnUi(initial)
        }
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
        const val GAME_ID = "whatIsIt"
        const val PROMPT_TAG = "whatisitPrompt"
        private const val ERASE_DP = 24f
        private const val PICTURE_W = 1200f
        private const val PICTURE_H = 1800f
        private fun Kind.code(): Int = when (this) { Kind.GUESS -> 1; Kind.DRAW -> 0 }
    }
}

/** One finished chain on its own page: the prompt as title, the composed picture, Next / Play again / Menu. */
class WhatIsItRevealView(
    activity: WhatIsItActivity,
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
