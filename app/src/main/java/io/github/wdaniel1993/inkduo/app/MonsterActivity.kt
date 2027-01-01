package io.github.wdaniel1993.inkduo.app

import android.app.Activity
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
import io.github.wdaniel1993.inkduo.core.game.BoardFit
import io.github.wdaniel1993.inkduo.core.game.DrawnStroke
import io.github.wdaniel1993.inkduo.core.game.InkLine
import io.github.wdaniel1993.inkduo.core.game.InkStyle
import io.github.wdaniel1993.inkduo.core.game.LineTools
import io.github.wdaniel1993.inkduo.core.game.MoveResult
import io.github.wdaniel1993.inkduo.core.ink.MaskGeometry
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import io.github.wdaniel1993.inkduo.games.foldedmonster.FoldedMonster
import io.github.wdaniel1993.inkduo.games.foldedmonster.FoldedMonsterCodec
import io.github.wdaniel1993.inkduo.games.foldedmonster.MonsterCreature
import io.github.wdaniel1993.inkduo.games.foldedmonster.MonsterGeometry
import io.github.wdaniel1993.inkduo.games.foldedmonster.MonsterPart
import io.github.wdaniel1993.inkduo.games.foldedmonster.MonsterPhase
import io.github.wdaniel1993.inkduo.games.foldedmonster.MonsterState

/**
 * Spec 4.3: A draws the head, B the body, A the legs; after every part everything except a strip
 * at the fold is hidden, and the next round starts with B. At the end a full reveal and a name.
 * The part being drawn is edited through LineTools: Undo and Redo walk through its lines of this
 * turn and the Eraser removes whole lines of the current player (Undo brings them back, one swipe
 * takes every line it touches). The flow state (phases, masking, handovers) is saved, so a
 * restart restores the same moment.
 */
class MonsterActivity : InkActivity() {

    private lateinit var board: InkBoardView
    private lateinit var pen: PenSession
    private lateinit var status: TextView
    private lateinit var done: Button
    private lateinit var undoButton: Button
    private lateinit var redoButton: Button
    private lateinit var eraserButton: Button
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
    private var state: MonsterState? = null
    private var uncommitted = 0

    /** The lines of the part being drawn (the current turn only). */
    private var tools = LineTools()

    /** True while the eraser is on: strokes erase whole lines instead of drawing ink. */
    private var erasing = false

    // Lazy: an Activity's fields are initialised before attachBaseContext(), so `resources` is
    // still null there and reading it in a field initialiser crashes on open.
    private val density by lazy { resources.displayMetrics.density }
    private val foldPaint by lazy {
        Paint().apply {
            color = Color.GRAY
            style = Paint.Style.STROKE
            strokeWidth = 1.5f * density
        }
    }
    private val zonePaint by lazy {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            style = Paint.Style.STROKE
            strokeWidth = 2.5f * density
        }
    }
    private val labelPaint by lazy {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.DKGRAY
            textSize = 21f * density
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(this)
        saver = SessionSaver(store)
        val root = buildUi()
        setContentView(root)
        insetScreen(root)
        RuleCard.maybeShow(this, FoldedMonsterCodec.gameId)
        pen = PenSession(this, board)
        pen.chrome = listOf(status, cards[0], cards[1]) + listOfNotNull(timing)
        pen.onStroke = { stroke -> onStroke(stroke) }
        pen.onEraseStroke = { stroke -> eraseGesture(stroke) }
        pen.onRedrawn = { flushPendingSave() }
        pen.onTiming = { ms -> showTiming(ms) }
        pen.onCreate()
        board.underlay = { canvas -> drawZones(canvas) }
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
            setPadding(Design.dp(this@MonsterActivity, Design.MARGIN_DP), Design.dp(this@MonsterActivity, Design.MARGIN_DP), Design.dp(this@MonsterActivity, Design.MARGIN_DP), Design.dp(this@MonsterActivity, Design.GAP_DP))
        }
        column.addView(
            Design.header(
                this,
                getString(R.string.title_monster),
                onBack = { finish() },
                onHelp = null,
                onRestart = { restartFromMenu() },
                onRules = { RuleCard.show(this, FoldedMonsterCodec.gameId) },
                onMenu = {
                    Design.gameMenu(
                        this,
                        pen,
                        onRestart = { restartFromMenu() },
                        onRules = { RuleCard.show(this, FoldedMonsterCodec.gameId) },
                        onBack = { finish() },
                    )
                },
            ),
            LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT),
        )
        for (i in 0..1) cards.add(PlayerCardView(this))
        column.addView(
            rowOf(this, cards[0], cards[1]),
            LinearLayout.LayoutParams(MATCH_PARENT, Design.dp(this@MonsterActivity, 132)).apply { topMargin = Design.dp(this@MonsterActivity, Design.GAP_DP) },
        )
        status = Design.text(this, 23f, 500).apply {
            gravity = Gravity.CENTER
            tag = BoardGameActivity.STATUS_TAG
        }
        column.addView(status, LinearLayout.LayoutParams(MATCH_PARENT, Design.dp(this, 56)))
        board = InkBoardView(this)
        column.addView(board, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        undoButton = Ui.iconButton(this, R.drawable.ic_undo, getString(R.string.button_undo)) { undo() }
        redoButton = Ui.iconButton(this, R.drawable.ic_redo, getString(R.string.button_redo)) { redo() }
        eraserButton = Ui.button(this, getString(R.string.button_eraser)) { setErasing(!erasing) }
        done = Ui.button(this, getString(R.string.button_done)) { onDone() }
        column.addView(Ui.buttonRow(this, undoButton, redoButton, eraserButton, done), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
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
                onRules = { RuleCard.show(this, FoldedMonsterCodec.gameId) },
                onBack = { finish() },
            )
        }
        root.addView(handover, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))

        finished = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        pairView = PicturePairView(this)
        finished.addView(pairView, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        val again = Ui.primaryButton(this, getString(R.string.reveal_play_again)) { restartMonster() }
        val menu = Ui.button(this, getString(R.string.button_menu)) {
            pendingSession = null
            savePending = false
            saver.post { store.clearSession(FoldedMonsterCodec.gameId) }
            finish()
        }
        finished.addView(Ui.buttonRow(this, 120, again, menu), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        finished.visibility = View.GONE
        root.addView(finished, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        return root
    }

    private fun begin() {
        if (state != null || board.width == 0 || board.height == 0) return
        val session = store.loadSession(FoldedMonsterCodec.gameId)?.takeIf { it.game == FoldedMonsterCodec.gameId }
        val areaNow = boardArea()
        val decoded = session?.let { s -> runCatching { FoldedMonsterCodec.decode(s.state) }.getOrNull() }
        // A monster saved on another board (another window) is fitted to this one, never ignored:
        // state, ink and the part being drawn take the same frame (one scale, centred).
        val frame = decoded?.let { st ->
            if (st.area.width > 0f && st.area.height > 0f && !st.area.isCloseTo(areaNow)) BoardFit.between(st.area, areaNow) else null
        }
        val restored = decoded?.let { st -> if (frame != null) FoldedMonster.rescale(st, areaNow) else st }
        state = restored ?: FoldedMonster.start(areaNow)
        lastRestored = restored != null
        // The strokes drawn since the last Done come back too (they are the tail of the saved ink).
        val committed = state!!.parts.sumOf { it.size }
        val savedInk = if (restored != null) session?.ink.orEmpty() else emptyList()
        val extra = savedInk.drop(committed).map { ink -> if (frame != null) frame.map(ink.stroke) else ink.stroke }
        val s = state!!
        if (s.phase == MonsterPhase.DRAWING && extra.isNotEmpty()) restorePartTurn(s, extra) else tools = LineTools()
        rebuildInk()
        applyPhase()
    }

    private fun boardArea(): Area = Area(0f, 0f, board.width.toFloat(), board.height.toFloat())

    /** A fresh turn for the part about to be drawn. */
    private fun startPartTurn(s: MonsterState) {
        tools = LineTools()
        tools.startTurn(s.drawer, s.partIndex + 1)
    }

    /** Restores the lines of the part being drawn; they stay editable (Undo, eraser). */
    private fun restorePartTurn(s: MonsterState, strokes: List<Stroke>) {
        tools = LineTools()
        val lines = strokes.map { InkLine(listOf(it), owner = s.drawer, turn = s.partIndex + 1) }
        tools.restore(lines, owner = s.drawer, turn = s.partIndex + 1)
    }

    /** Draw every completed part of the current monster and the lines of the part being drawn. */
    private fun rebuildInk() {
        val s = state ?: return
        board.clearStrokes()
        for (i in s.parts.indices) addPart(i, s.parts[i])
        for (drawn in tools.strokes()) board.add(drawn)
        uncommitted = tools.strokes().size
    }

    private fun addPart(partIndex: Int, strokes: List<Stroke>) {
        for (stroke in strokes) board.add(DrawnStroke(InkStyle.SOLID, stroke))
    }

    /** The duel turn cards: the active player's card is black and says what to draw. */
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

    private fun setTools(canUndo: Boolean, canRedo: Boolean) {
        undoButton.isEnabled = canUndo
        undoButton.alpha = if (canUndo) 1f else 0.35f
        redoButton.isEnabled = canRedo
        redoButton.alpha = if (canRedo) 1f else 0.35f
    }

    /** The eraser shows clearly when it is on and hides the live ink while it is. */
    private fun setErasing(on: Boolean) {
        erasing = on
        Ui.setOn(eraserButton, on)
        eraserButton.setBackground(Design.rounded(this, fill = if (on) Design.INK else Design.PAPER, stroke = Design.INK))
        eraserButton.setTextColor(if (on) Design.PAPER else Design.INK)
        pen.setInkVisible(!on)
    }

    private fun applyPhase() {
        val s = state ?: return
        strokesSinceFull = 0
        // One source of truth for masking: the fold above the part being drawn (null = everything visible).
        // The saved area is the geometry of the strokes (validated on restore), so the mask uses it too.
        val strip = FoldedMonster.visibleStrip(s)
        pen.setMask(strip)
        handover.hide()
        finished.visibility = View.GONE
        when (s.phase) {
            MonsterPhase.DRAWING -> {
                // While masked, earlier ink is clipped to the strip; the part being drawn stays visible.
                // The restored lines of this turn stay visible: they are the last uncommitted strokes.
                board.visibleFrom = if (strip != null) board.strokeCount - uncommitted else 0
                board.liveStyle = InkStyle.SOLID
                status.text = ""
                turn(s.drawer, getString(R.string.how_monster, partLabel(s.part)))
                done.text = getString(R.string.button_done)
                done.visibility = View.VISIBLE
                undoButton.visibility = View.VISIBLE
                redoButton.visibility = View.VISIBLE
                eraserButton.visibility = View.VISIBLE
                setTools(tools.canUndo(), tools.canRedo())
                pen.setSideButtonErase(true)
                pen.setPaused(false)
            }
            MonsterPhase.HANDOVER -> {
                if (erasing) setErasing(false)
                pen.setSideButtonErase(false)
                board.visibleFrom = board.strokeCount
                status.text = ""
                done.visibility = View.GONE
                undoButton.visibility = View.GONE
                redoButton.visibility = View.GONE
                eraserButton.visibility = View.GONE
                val canGoBack = s.parts.isNotEmpty()
                handover.onBack = if (canGoBack) ({ backToDrawing() }) else null
                handover.show(
                    getString(R.string.handover_to, Ui.playerName(this, s.drawer)),
                    getString(R.string.handover_part_line, partLabel(s.part)),
                    s.drawer,
                    getString(R.string.title_monster),
                    back = canGoBack,
                )
                pen.setPaused(true)
            }
            MonsterPhase.REVEAL -> {
                if (erasing) setErasing(false)
                pen.setSideButtonErase(false)
                board.visibleFrom = 0
                // The pen is off and nobody's turn: both cards go white.
                turn(-1, "")
                status.text = getString(R.string.monster_status_reveal)
                done.text = getString(R.string.button_name)
                done.visibility = View.VISIBLE
                undoButton.visibility = View.GONE
                redoButton.visibility = View.GONE
                eraserButton.visibility = View.GONE
                // Naming only: the pen stays off so no stroke sneaks onto a finished monster.
                pen.setPaused(true)
            }
            MonsterPhase.DONE -> {
                if (erasing) setErasing(false)
                finished.visibility = View.VISIBLE
                pairView.pictures = s.creatures.mapIndexed { index, creature -> toGallery(System.currentTimeMillis() + index, creature) }
                pairView.invalidate()
                pen.setPaused(true)
            }
        }
        pen.requestRedraw(full = true)
    }

    private fun partLabel(part: MonsterPart): String = when (part) {
        MonsterPart.HEAD -> getString(R.string.part_head)
        MonsterPart.BODY -> getString(R.string.part_body)
        MonsterPart.LEGS -> getString(R.string.part_legs)
    }

    private fun toGallery(id: Long, creature: MonsterCreature): GalleryPicture {
        // The layers are board coordinates (the fitted area may sit inside the board), so the
        // picture's canvas is the whole board, never the fitted rectangle alone.
        val area = if (board.width > 0 && board.height > 0) boardArea() else state?.area ?: boardArea()
        return GalleryPicture(id, FoldedMonsterCodec.gameId, creature.name, System.currentTimeMillis(), area.width, area.height, FoldedMonster.layers(creature))
    }

    private fun queueSave(s: MonsterState) {
        pendingSession = Session(
            FoldedMonsterCodec.gameId,
            FoldedMonsterCodec.encode(s),
            board.strokes().map { DrawnStroke(InkStyle.SOLID, it.stroke) },
        )
        savePending = true
    }

    private fun onStroke(stroke: Stroke) {
        val s = state ?: return
        if (erasing) {
            eraseGesture(stroke)
            return
        }
        // Scribble to erase (setting): a tight zigzag over this part's lines erases what it
        // touches; on empty paper it is ordinary ink.
        if (s.phase == MonsterPhase.DRAWING && Settings.isEraseScribble(this, stroke) && tools.erase(stroke, strokePad(), ScribbleErase.MIN_CROSSINGS)) {
            rebuildInk()
            setTools(tools.canUndo(), tools.canRedo())
            queueSave(s)
            pen.requestRedraw(full = false, region = null)
            return
        }
        when (val result = FoldedMonster.readStroke(s, stroke)) {
            is MoveResult.Accepted -> {
                tools.add(InkLine(listOf(stroke), owner = s.drawer, turn = s.partIndex + 1))
                board.add(DrawnStroke(InkStyle.SOLID, stroke))
                uncommitted = tools.strokes().size
                // Save after every stroke, not only on Done: the lines of this part go in as ink.
                queueSave(s)
                setTools(tools.canUndo(), tools.canRedo())
                status.text = ""
                turn(s.drawer, getString(R.string.how_monster, partLabel(s.part)))
                strokesSinceFull++
                val full = strokesSinceFull >= FULL_EVERY
                if (full) strokesSinceFull = 0
                pen.requestRedraw(full, if (full) null else stroke.bounds(strokePad()))
            }
            is MoveResult.Rejected -> {
                // Ink outside the zone is refused: the app's own copy never had it, the redraw clears it.
                status.text = Messages.localize(this, result.message)
                pen.requestRedraw(full = false, region = stroke.bounds(strokePad()))
            }
        }
    }

    /**
     * The eraser gesture (Erase button or the pen's own eraser / side button): one swipe takes
     * every line of this turn it touches; one Undo brings them back. It never becomes ink itself.
     */
    private fun eraseGesture(stroke: Stroke) {
        val s = state ?: return
        if (s.phase == MonsterPhase.DRAWING && tools.erase(stroke, strokePad())) {
            rebuildInk()
            setTools(tools.canUndo(), tools.canRedo())
            queueSave(s)
        }
        pen.requestRedraw(full = false, region = null)
    }

    /** Undo: back through the lines of this part's turn. */
    private fun undo() {
        val s = state ?: return
        if (s.phase != MonsterPhase.DRAWING || !tools.canUndo()) return
        tools.undo()
        rebuildInk()
        setTools(tools.canUndo(), tools.canRedo())
        queueSave(s)
        pen.requestRedraw(full = false, region = null)
    }

    private fun redo() {
        val s = state ?: return
        if (s.phase != MonsterPhase.DRAWING || !tools.canRedo()) return
        tools.redo()
        rebuildInk()
        setTools(tools.canUndo(), tools.canRedo())
        queueSave(s)
        pen.requestRedraw(full = false, region = null)
    }

    /**
     * Fold lines at 1/3 and 2/3 and the zone of the part being drawn. Only while folding is in
     * play: the reveal and the end show the clean picture, with no guide lines on top of it.
     */
    private fun drawZones(canvas: Canvas) {
        val s = state ?: return
        if (s.phase != MonsterPhase.DRAWING && s.phase != MonsterPhase.HANDOVER) return
        val h = s.area.height
        val w = s.area.width
        if (h <= 0f || w <= 0f) return
        val left = s.area.left
        val top = s.area.top
        val right = s.area.right
        for (fold in 1 until MonsterGeometry.ZONES) {
            val y = top + MaskGeometry.foldRow(h.toInt(), fold).toFloat()
            canvas.drawLine(left, y, right, y, foldPaint)
        }
        val narrow = resources.displayMetrics.widthPixels / resources.displayMetrics.density < InkActivity.NARROW_WIDTH_DP
        // A tall phone board: all three zones are outlined, sharing the full height.
        val active = if (s.phase == MonsterPhase.DRAWING) s.partIndex else -1
        for (index in MonsterGeometry.outlinedZones(narrow, active)) {
            val z = MonsterGeometry.zone(index, s.area)
            canvas.drawRect(left + 1f, z.top + 1f, right - 1f, z.bottom - 1f, foldPaint)
        }
        if (s.phase == MonsterPhase.DRAWING) {
            val zone = MonsterGeometry.zone(s.partIndex, s.area)
            canvas.drawRect(left + 1f, zone.top + 1f, right - 1f, zone.bottom - 1f, zonePaint)
            canvas.drawText(partLabel(s.part), left + labelPaint.textSize, zone.top + labelPaint.textSize, labelPaint)
        }
    }

    /** Restart from the header menu: at any moment; asks only when something has been drawn. */
    private fun restartFromMenu() {
        val s = state ?: return
        val drawn = s.parts.isNotEmpty() || uncommitted > 0
        if (!drawn) {
            restartMonster()
            return
        }
        GameDialogs.alert(
            pen,
            AlertDialog.Builder(this).setMessage(R.string.restart_confirm),
            positive = R.string.menu_restart,
            onPositive = { restartMonster() },
            negative = R.string.button_cancel,
        )
    }

    /** Play again from the finished monster: a new monster, Fox starts. */
    private fun restartMonster() {
        state = FoldedMonster.start(boardArea())
        tools = LineTools()
        uncommitted = 0
        lastRestored = false
        pendingSession = null
        savePending = false
        if (erasing) setErasing(false)
        saver.post { store.clearSession(FoldedMonsterCodec.gameId) }
        rebuildInk()
        applyPhase()
    }

    /** "Back to drawing": the part just committed becomes the current turn again, its lines editable. */
    private fun backToDrawing() {
        val s = state ?: return
        if (s.phase != MonsterPhase.HANDOVER || s.parts.isEmpty()) return
        val last = s.parts.last()
        state = FoldedMonster.back(s)
        restorePartTurn(state!!, last)
        rebuildInk()
        queueSave(state!!)
        applyPhase()
    }

    private fun strokePad(): Float = 24f * resources.displayMetrics.density

    private fun onDone() {
        val s = state ?: return
        when (s.phase) {
            MonsterPhase.DRAWING -> {
                if (uncommitted == 0) return
                val partStrokes = tools.strokes().map { it.stroke }
                state = FoldedMonster.commitPart(s, partStrokes)
                tools = LineTools()
                uncommitted = 0
                if (erasing) setErasing(false)
                save()
                applyPhase()
            }
            MonsterPhase.REVEAL -> askName(s)
            else -> Unit
        }
    }

    private fun askName(s: MonsterState) {
        val suggested = getString(R.string.monster_unnamed)
        val input = Design.dialogField(this).apply { setText(suggested); setSelection(text.length) }
        fun name(title: String) {
            val named = FoldedMonster.name(s, title.ifBlank { suggested })
            val entry = toGallery(store.nextPictureId(), named.creatures.last())
            saver.post { store.addPicture(entry) }
            state = named
            tools = LineTools()
            save()
            rebuildInk()
            // A second monster comes back as HANDOVER (B starts), the end as DONE.
            applyPhase()
        }
        GameDialogs.alert(
            pen,
            AlertDialog.Builder(this).setTitle(R.string.monster_name_prompt).setView(Design.wrapDialogField(this, input)).setCancelable(false),
            positive = R.string.button_ok,
            onPositive = { name(input.text.toString()) },
            neutral = R.string.button_skip,
            onNeutral = { name(suggested) },
            negative = R.string.button_cancel,
        )
    }

    private fun onReady() {
        handover.hide()
        val s = state ?: return
        if (s.phase == MonsterPhase.HANDOVER) {
            state = FoldedMonster.handOver(s)
            startPartTurn(state!!)
            save()
        }
        applyPhase()
    }

    /** Queue the session; it is written once the frame showing it is on screen. */
    private fun save() {
        val s = state ?: return
        if (s.phase == MonsterPhase.DONE) {
            // A finished game is not a session: drop any waiting save and clear the file in order.
            pendingSession = null
            savePending = false
            saver.post { store.clearSession(FoldedMonsterCodec.gameId) }
            return
        }
        if (s.phase == MonsterPhase.DRAWING && s.parts.isEmpty() && board.strokeCount == 0 && s.creatures.isEmpty()) {
            pendingSession = null
            savePending = false
            saver.post { store.clearSession(FoldedMonsterCodec.gameId) }
            return
        }
        queueSave(s)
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

    companion object {
        /** A full GC refresh every this many strokes, to keep ghosting down. */
        const val FULL_EVERY = 15

        /** True when the last open restored a saved session (for the smoke test). */
        var lastRestored: Boolean = false
    }
}
