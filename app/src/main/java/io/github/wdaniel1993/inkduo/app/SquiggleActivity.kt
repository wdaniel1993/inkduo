package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import io.github.wdaniel1993.inkduo.R
import io.github.wdaniel1993.inkduo.core.data.GalleryPicture
import io.github.wdaniel1993.inkduo.core.data.Session
import io.github.wdaniel1993.inkduo.core.data.SessionSaver
import io.github.wdaniel1993.inkduo.core.data.Store
import io.github.wdaniel1993.inkduo.core.game.ScribbleErase
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.DrawnStroke
import io.github.wdaniel1993.inkduo.core.game.InkLine
import io.github.wdaniel1993.inkduo.core.game.InkStyle
import io.github.wdaniel1993.inkduo.core.game.LineTools
import io.github.wdaniel1993.inkduo.core.game.MoveResult
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import io.github.wdaniel1993.inkduo.games.squiggle.Squiggle
import io.github.wdaniel1993.inkduo.games.squiggle.SquiggleCodec
import io.github.wdaniel1993.inkduo.games.squiggle.SquigglePhase
import io.github.wdaniel1993.inkduo.games.squiggle.SquigglePicture
import io.github.wdaniel1993.inkduo.games.squiggle.SquiggleState

/**
 * Spec 4.1: A draws one squiggle, the tablet is passed, B adds to it until happy and gives it a
 * title; then the roles swap. After two pictures both are shown side by side.
 * Every phase is part of the saved state, so a restart also restores a pending handover.
 */
class SquiggleActivity : InkActivity() {

    private lateinit var board: InkBoardView
    private lateinit var pen: PenSession
    private lateinit var status: TextView
    private lateinit var done: Button
    private lateinit var undoBtn: Button
    private lateinit var redoBtn: Button
    private lateinit var eraserBtn: Button
    private lateinit var handover: HandoverView
    private val cards = ArrayList<PlayerCardView>()
    private lateinit var finished: LinearLayout
    private lateinit var pairView: PicturePairView
    private lateinit var store: Store
    private lateinit var saver: SessionSaver
    private var timing: TextView? = null
    private var savePending = false
    private var pendingSession: Session? = null
    private var strokesSinceFull = 0
    private var state: SquiggleState? = null

    /** The phase currently on screen: only a change of phase asks for a full GC refresh. */
    private var shownPhase: SquigglePhase? = null

    /** The partner's additions of the open picture (Undo, Redo, Eraser through LineTools). */
    private var addTools = LineTools()

    /** Redo stack of the first turn: the squiggle line taken back by Undo. */
    private val squiggleUndo = ArrayList<Stroke>()

    /** True while the eraser is on (add phase only): strokes erase whole additions. */
    private var erasing = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(this)
        saver = SessionSaver(store)
        val root = buildUi()
        setContentView(root)
        insetScreen(root)
        RuleCard.maybeShow(this, SquiggleCodec.gameId)
        pen = PenSession(this, board)
        pen.chrome = listOf(status, cards[0], cards[1]) + listOfNotNull(timing)
        pen.onStroke = { stroke -> onStroke(stroke) }
        pen.onEraseStroke = { stroke -> eraseStroke(stroke) }
        pen.onRedrawn = { flushPendingSave() }
        pen.onTiming = { ms -> showTiming(ms) }
        pen.onCreate()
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
        // A save waiting for its frame still has to be written: the frame is cancelled below.
        flushPendingSave()
        pen.onStop()
        saver.flush()
        super.onStop()
    }

    override fun onDestroy() {
        pen.onDestroy()
        saver.close()
        super.onDestroy()
    }

    private fun buildUi(): View {
        val root = FrameLayout(this)

        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Design.dp(this@SquiggleActivity, Design.MARGIN_DP), Design.dp(this@SquiggleActivity, Design.MARGIN_DP), Design.dp(this@SquiggleActivity, Design.MARGIN_DP), Design.dp(this@SquiggleActivity, Design.GAP_DP))
        }
        column.addView(
            Design.header(
                this,
                getString(R.string.title_squiggle),
                onBack = { finish() },
                onHelp = null,
                onRestart = { restartFromMenu() },
                onRules = { RuleCard.show(this, SquiggleCodec.gameId) },
                onMenu = {
                    Design.gameMenu(
                        this,
                        pen,
                        onRestart = { restartFromMenu() },
                        onRules = { RuleCard.show(this, SquiggleCodec.gameId) },
                        onBack = { finish() },
                    )
                },
            ),
            LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT),
        )
        for (i in 0..1) cards.add(PlayerCardView(this))
        column.addView(
            rowOf(this, cards[0], cards[1]),
            LinearLayout.LayoutParams(MATCH_PARENT, Design.dp(this@SquiggleActivity, 132)).apply { topMargin = Design.dp(this@SquiggleActivity, Design.GAP_DP) },
        )
        status = Design.text(this, 23f, 500).apply {
            gravity = Gravity.CENTER
            tag = BoardGameActivity.STATUS_TAG
        }
        column.addView(status, LinearLayout.LayoutParams(MATCH_PARENT, Design.dp(this@SquiggleActivity, 56)))
        board = InkBoardView(this)
        column.addView(board, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        undoBtn = Ui.iconButton(this, R.drawable.ic_undo, getString(R.string.button_undo)) { undoPressed() }
        redoBtn = Ui.iconButton(this, R.drawable.ic_redo, getString(R.string.button_redo)) { redoPressed() }
        eraserBtn = Ui.button(this, getString(R.string.button_eraser)) { setErasing(!erasing) }
        done = Ui.button(this, getString(R.string.button_done)) { onDone() }
        column.addView(Ui.buttonRow(this, undoBtn, redoBtn, eraserBtn, done), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        timing = Ui.debugLabel(this)?.also { label ->
            column.addView(label, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }
        root.addView(column, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))

        handover = HandoverView(this)
        handover.onReady = { onReady() }
        handover.onMenu = {
            Design.gameMenu(
                this,
                pen,
                onRestart = { restartFromMenu() },
                onRules = { RuleCard.show(this, SquiggleCodec.gameId) },
                onBack = { finish() },
            )
        }
        root.addView(handover, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))

        finished = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        pairView = PicturePairView(this)
        finished.addView(pairView, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        val again = Ui.primaryButton(this, getString(R.string.reveal_play_again)) { restartSquiggle() }
        val menu = Ui.button(this, getString(R.string.button_menu)) {
            pendingSession = null
            savePending = false
            saver.post { store.clearSession(SquiggleCodec.gameId) }
            finish()
        }
        finished.addView(Ui.buttonRow(this, 120, again, menu), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        finished.visibility = View.GONE
        root.addView(finished, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        return root
    }

    private fun begin() {
        if (state != null || board.width == 0 || board.height == 0) return
        val session = store.loadSession(SquiggleCodec.gameId)?.takeIf { it.game == SquiggleCodec.gameId }
        val boardArea = Area(0f, 0f, board.width.toFloat(), board.height.toFloat())
        val decoded = session?.let { s -> runCatching { SquiggleCodec.decode(s.state) }.getOrNull() }
        // A squiggle saved on another board (another window) is fitted to this one, never ignored.
        val restored = decoded?.let { st ->
            if (st.area.width > 0f && st.area.height > 0f && !st.area.isCloseTo(boardArea)) Squiggle.rescale(st, boardArea) else st
        }
        state = restored ?: Squiggle.start(boardArea)
        // The additions of an open picture come back editable (Undo, Redo, Eraser).
        val s = state!!
        squiggleUndo.clear()
        addTools = LineTools()
        if (s.phase == SquigglePhase.ADD) {
            addTools.restore(
                s.additions.map { InkLine(listOf(it), owner = s.partner, turn = 2) },
                owner = s.partner,
                turn = 2,
            )
        }
        rebuildInk()
        showPhase()
    }

    /** Draw the current picture's ink: the squiggle in the heavier line (spec 4.1), additions normally. */
    private fun rebuildInk() {
        val s = state ?: return
        board.clearStrokes()
        val squiggle = s.squiggle
        // The squiggle shows in its own phase too (reopened after the line, before Done).
        if (squiggle != null) board.add(DrawnStroke(InkStyle.HEAVY, squiggle))
        if (s.phase == SquigglePhase.HANDOVER || s.phase == SquigglePhase.ADD) {
            for (addition in s.additions) board.add(DrawnStroke(InkStyle.SOLID, addition))
        }
    }

    /** The duel turn cards: the active player's card is black and says what to do. */
    private fun turn(player: Int, instruction: String) {
        for (p in 0..1) {
            val active = p == player
            cards[p].bind(
                player = p,
                active = active,
                turnLine = if (active) getString(R.string.your_turn, instruction) else "",
                badgeText = null,
            )
        }
    }

    private fun showPhase() {
        val s = state ?: return
        strokesSinceFull = 0
        handover.hide()
        finished.visibility = View.GONE
        when (s.phase) {
            SquigglePhase.SQUIGGLE -> {
                status.text = ""
                pen.setSideButtonErase(false)
                turn(s.squigglePlayer, getString(R.string.how_squiggle))
                board.liveStyle = InkStyle.HEAVY
                // Lifting the pen does not end the turn: Undo takes the line back, Done passes it on.
                done.visibility = View.VISIBLE
                undoBtn.visibility = View.VISIBLE
                redoBtn.visibility = View.VISIBLE
                eraserBtn.visibility = View.GONE
                pen.setPaused(false)
            }
            SquigglePhase.HANDOVER -> {
                status.text = ""
                pen.setSideButtonErase(false)
                done.visibility = View.GONE
                undoBtn.visibility = View.GONE
                redoBtn.visibility = View.GONE
                eraserBtn.visibility = View.GONE
                handover.onBack = {
                    state = Squiggle.back(s)
                    save()
                    showPhase()
                }
                handover.show(
                    getString(R.string.handover_to, Ui.playerName(this, s.partner)),
                    getString(R.string.handover_add_line),
                    s.partner,
                    getString(R.string.title_squiggle),
                    back = true,
                )
                pen.setPaused(true)
            }
            SquigglePhase.ADD -> {
                status.text = ""
                turn(s.partner, getString(R.string.how_squiggle_add))
                board.liveStyle = InkStyle.SOLID
                done.visibility = View.VISIBLE
                undoBtn.visibility = View.VISIBLE
                redoBtn.visibility = View.VISIBLE
                eraserBtn.visibility = View.VISIBLE
                pen.setSideButtonErase(true)
                pen.setPaused(false)
            }
            SquigglePhase.DONE -> {
                pen.setSideButtonErase(false)
                pairView.pictures = s.pictures.map { picture -> toGallery(0L, picture) }
                pairView.invalidate()
                finished.visibility = View.VISIBLE
                pen.setPaused(true)
            }
        }
        if (s.phase != SquigglePhase.ADD && erasing) setErasing(false)
        updateTools()
        val phaseChanged = shownPhase != s.phase
        shownPhase = s.phase
        pen.requestRedraw(full = phaseChanged)
    }

    /** Enabled state of Undo and Redo for the phase on screen. */
    private fun updateTools() {
        val s = state ?: return
        when (s.phase) {
            SquigglePhase.SQUIGGLE -> setTools(s.squiggle != null, squiggleUndo.isNotEmpty())
            SquigglePhase.ADD -> setTools(addTools.canUndo(), addTools.canRedo())
            else -> setTools(false, false)
        }
    }

    private fun setTools(canUndo: Boolean, canRedo: Boolean) {
        undoBtn.isEnabled = canUndo
        undoBtn.alpha = if (canUndo) 1f else 0.35f
        redoBtn.isEnabled = canRedo
        redoBtn.alpha = if (canRedo) 1f else 0.35f
    }

    /** The eraser shows clearly when it is on and hides the live ink while it is. */
    private fun setErasing(on: Boolean) {
        erasing = on
        Ui.setOn(eraserBtn, on)
        eraserBtn.setBackground(Design.rounded(this, fill = if (on) Design.INK else Design.PAPER, stroke = Design.INK))
        eraserBtn.setTextColor(if (on) Design.PAPER else Design.INK)
        pen.setInkVisible(!on)
    }

    /** Restart from the header menu: at any moment; asks only when something has been drawn. */
    private fun restartFromMenu() {
        val s = state ?: return
        val drawn = s.squiggle != null || s.additions.isNotEmpty() || s.pictures.isNotEmpty()
        if (!drawn) {
            restartSquiggle()
            return
        }
        GameDialogs.alert(
            pen,
            AlertDialog.Builder(this).setMessage(R.string.restart_confirm),
            positive = R.string.menu_restart,
            onPositive = { restartSquiggle() },
            negative = R.string.button_cancel,
        )
    }

    /** Play again from the finished pictures: a new game, Fox starts. */
    private fun restartSquiggle() {
        val area = state?.area ?: Area(0f, 0f, board.width.toFloat(), board.height.toFloat())
        state = Squiggle.start(area)
        addTools = LineTools()
        squiggleUndo.clear()
        if (erasing) setErasing(false)
        shownPhase = null
        // Any save still waiting is dropped; the old game must not come back.
        pendingSession = null
        savePending = false
        saver.post { store.clearSession(SquiggleCodec.gameId) }
        rebuildInk()
        showPhase()
    }

    private fun toGallery(id: Long, picture: SquigglePicture): GalleryPicture {
        // The layers are board coordinates (a restored drawing may sit in a fitted rectangle
        // inside the board), so the picture's canvas is the whole board.
        val area = if (board.width > 0 && board.height > 0) Area(0f, 0f, board.width.toFloat(), board.height.toFloat()) else state?.area ?: Area(0f, 0f, board.width.toFloat(), board.height.toFloat())
        return GalleryPicture(id, SquiggleCodec.gameId, picture.title, System.currentTimeMillis(), area.width, area.height, Squiggle.layers(picture))
    }

    private fun onStroke(stroke: Stroke) {
        val s = state ?: return
        if (erasing) {
            eraseStroke(stroke)
            return
        }
        when (s.phase) {
            SquigglePhase.SQUIGGLE -> {
                when (val result = Squiggle.addSquiggle(s, stroke)) {
                    is MoveResult.Accepted -> {
                        state = result.move
                        squiggleUndo.clear()
                        board.clearStrokes()
                        board.add(DrawnStroke(InkStyle.HEAVY, stroke))
                        save()
                        // The pen lift does not end the turn: Undo or Done decide.
                        showPhase()
                    }
                    is MoveResult.Rejected -> {
                        status.text = Messages.localize(this, result.message)
                        pen.requestRedraw(full = false, region = stroke.bounds(strokePad()))
                    }
                }
            }
            SquigglePhase.ADD -> {
                // Scribble to erase (setting): a tight zigzag over this turn's additions erases
                // what it touches; on empty paper it is ordinary ink.
                if (Settings.isEraseScribble(this, stroke) && addTools.erase(stroke, strokePad(), ScribbleErase.MIN_CROSSINGS)) {
                    state = s.copy(additions = addTools.strokes().map { it.stroke })
                    rebuildInk()
                    updateTools()
                    save()
                    pen.requestRedraw(full = false, region = null)
                    return
                }
                val next = Squiggle.add(s, stroke)
                addTools.add(InkLine(listOf(stroke), owner = s.partner, turn = 2))
                state = next.copy(additions = addTools.strokes().map { it.stroke })
                board.add(DrawnStroke(InkStyle.SOLID, stroke))
                updateTools()
                strokesSinceFull++
                val full = strokesSinceFull >= FULL_EVERY
                if (full) strokesSinceFull = 0
                save()
                pen.requestRedraw(full, if (full) null else stroke.bounds(strokePad()))
            }
            SquigglePhase.HANDOVER, SquigglePhase.DONE -> pen.requestRedraw(full = false)
        }
    }

    private fun onReady() {
        val s = state ?: return
        if (s.phase != SquigglePhase.HANDOVER) return
        handover.hide()
        state = Squiggle.ready(s)
        addTools = LineTools()
        addTools.startTurn(state!!.partner, 2)
        save()
        showPhase()
    }

    private fun onDone() {
        val s = state ?: return
        if (s.phase == SquigglePhase.SQUIGGLE) {
            // Done passes the tablet on; the squiggle is the only line of this turn.
            when (val result = Squiggle.done(s)) {
                is MoveResult.Accepted -> {
                    state = result.move
                    save()
                    showPhase()
                }
                is MoveResult.Rejected -> status.text = Messages.localize(this, result.message)
            }
            return
        }
        if (s.phase != SquigglePhase.ADD) return
        // The dialog covers the board: GameDialogs switches the pen off while it is up.
        val suggested = getString(R.string.squiggle_untitled)
        val input = Design.dialogField(this).apply { setText(suggested); setSelection(text.length) }
        GameDialogs.alert(
            pen,
            AlertDialog.Builder(this).setTitle(R.string.squiggle_title_prompt).setView(Design.wrapDialogField(this, input)).setCancelable(false),
            positive = R.string.button_ok,
            onPositive = { finishPicture(input.text.toString().ifBlank { suggested }) },
            neutral = R.string.button_skip,
            onNeutral = { finishPicture(suggested) },
            negative = R.string.button_cancel,
        )
    }

    private fun finishPicture(title: String) {
        val s = state ?: return
        val next = Squiggle.finish(s, title)
        val picture = next.pictures.last()
        val entry = toGallery(store.nextPictureId(), picture)
        saver.post { store.addPicture(entry) }
        state = next
        addTools = LineTools()
        squiggleUndo.clear()
        save()
        rebuildInk()
        showPhase()
    }

    /** Undo: the one squiggle line in the first turn, the partner's last change in the add phase. */
    private fun undoPressed() {
        val s = state ?: return
        when (s.phase) {
            SquigglePhase.SQUIGGLE -> {
                val line = s.squiggle ?: return
                squiggleUndo.add(line)
                state = Squiggle.undoSquiggle(s)
                rebuildInk()
                save()
                showPhase()
            }
            SquigglePhase.ADD -> {
                if (!addTools.canUndo()) return
                addTools.undo()
                state = s.copy(additions = addTools.strokes().map { it.stroke })
                rebuildInk()
                updateTools()
                save()
                pen.requestRedraw(full = false, region = null)
            }
            else -> Unit
        }
    }

    /** Redo of the line (or the additions) taken back by Undo. */
    private fun redoPressed() {
        val s = state ?: return
        when (s.phase) {
            SquigglePhase.SQUIGGLE -> {
                if (squiggleUndo.isEmpty()) return
                val line = squiggleUndo.removeAt(squiggleUndo.size - 1)
                state = s.copy(squiggle = line)
                rebuildInk()
                save()
                showPhase()
            }
            SquigglePhase.ADD -> {
                if (!addTools.canRedo()) return
                addTools.redo()
                state = s.copy(additions = addTools.strokes().map { it.stroke })
                rebuildInk()
                updateTools()
                save()
                pen.requestRedraw(full = false, region = null)
            }
            else -> Unit
        }
    }

    /** The eraser (add phase): one swipe takes every addition of this turn it touches. */
    private fun eraseStroke(stroke: Stroke) {
        val s = state ?: return
        if (s.phase == SquigglePhase.ADD && addTools.erase(stroke, strokePad())) {
            state = s.copy(additions = addTools.strokes().map { it.stroke })
            rebuildInk()
            updateTools()
            save()
        }
        // The eraser stroke itself is never ink on the page.
        pen.requestRedraw(full = false, region = null)
    }

    private fun strokePad(): Float = 24f * resources.displayMetrics.density

    /** Queue the session; it is written once the frame showing it is on screen. */
    private fun save() {
        val s = state ?: return
        if (s.phase == SquigglePhase.DONE) {
            // A finished game is not a session: drop any waiting save and clear the file in order.
            pendingSession = null
            savePending = false
            saver.post { store.clearSession(SquiggleCodec.gameId) }
            return
        }
        if (s.phase == SquigglePhase.SQUIGGLE && s.squiggle == null && s.pictures.isEmpty()) {
            // Nothing is drawn (e.g. after Undo): no session is kept for an empty board.
            pendingSession = null
            savePending = false
            // Through the saver queue, so a save still in flight cannot recreate the file.
            saver.post { store.clearSession(SquiggleCodec.gameId) }
            return
        }
        pendingSession = Session(SquiggleCodec.gameId, SquiggleCodec.encode(s))
        savePending = true
    }

    private fun flushPendingSave() {
        if (!savePending) return
        savePending = false
        pendingSession?.let { saver.save(it) }
        pendingSession = null
    }

    private fun showTiming(ms: Long) {
        val label = timing ?: return
        label.text = getString(R.string.pen_lift_ms, ms)
        pen.refreshView(label)
    }

    private companion object {
        /** A full GC refresh every this many strokes, to keep ghosting down. */
        const val FULL_EVERY = 15
    }
}
