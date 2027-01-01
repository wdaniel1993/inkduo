package io.github.wdaniel1993.inkduo.app

import android.app.AlertDialog
import android.content.Context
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
import io.github.wdaniel1993.inkduo.core.data.GrowingMapCodec
import io.github.wdaniel1993.inkduo.core.data.GrowingMapCompose
import io.github.wdaniel1993.inkduo.core.data.GrowingMapNumbers
import io.github.wdaniel1993.inkduo.core.data.GrowingMapPrompts
import io.github.wdaniel1993.inkduo.core.data.GrowingMapRules
import io.github.wdaniel1993.inkduo.core.data.GrowingMapSnapshot
import io.github.wdaniel1993.inkduo.core.data.MapStep
import io.github.wdaniel1993.inkduo.core.data.NumberSpot
import io.github.wdaniel1993.inkduo.core.data.Session
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.DrawnStroke
import io.github.wdaniel1993.inkduo.core.game.InkLine
import io.github.wdaniel1993.inkduo.core.game.InkStyle
import io.github.wdaniel1993.inkduo.core.game.LineTools
import io.github.wdaniel1993.inkduo.core.ink.InkPoint
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import java.util.Random

/**
 * Growing Map / "Wachsende Karte" (Together): one shared map. Fox draws the coast with one closed
 * line; then every turn has two steps — draw a place anywhere on the map, and write a rumour about
 * it in the strip below. The other player sees that rumour at the top and draws a place that
 * answers it. Nothing is secret, so there is no handover page: only the active player's card
 * changes. After eight places the map is named and saved to the gallery with its rumours; from
 * the gallery it can keep growing, four places at a time, up to sixteen.
 */
class GrowingMapActivity : TogetherActivity() {

    private lateinit var board: InkBoardView
    /** The playing column; hidden behind the reveal page of a finished map. */
    private lateinit var gameColumn: LinearLayout
    private lateinit var banner: RumourBannerView
    private lateinit var cards: List<PlayerCardView>
    private lateinit var prompt: TextView
    private lateinit var status: TextView
    private lateinit var revealBox: FrameLayout
    private lateinit var pen: PenSession
    private var ideaButton: Button? = null
    private var undoButton: Button? = null
    private var redoButton: Button? = null
    private var eraserButton: Button? = null
    private var doneButton: Button? = null
    private var timing: TextView? = null

    private var state = GrowingMapSnapshot()
    /** The numbers of the finished places, recomputed when the map commits, never per frame or lift. */
    private var numberSpots: List<NumberSpot> = emptyList()
    private var spotsState: GrowingMapSnapshot? = null
    private var numberPaint: Paint? = null
    private var numberFill: Paint? = null
    private var numberRing: Paint? = null
    private var numberPaintSize = 0f
    private var tools = LineTools()
    private var erasing = false
    private var finished = false
    private var asking = false
    /** The gallery picture being grown (null for a new map). */
    private var growPictureId: Long? = null
    private var growTitle: String? = null
    private var picture: GalleryPicture? = null
    private val random = Random()
    private val deviceLanguage: String get() = resources.configuration.locales[0].language
    private val density get() = resources.displayMetrics.density

    /** For tests: the map as it stands (with the lines of the step being played merged in). */
    internal val currentState: GrowingMapSnapshot get() = liveState()
    internal val currentStep: MapStep get() = state.step
    internal val currentPicture: GalleryPicture? get() = picture
    internal val boardForTest: InkBoardView get() = board
    /** For tests: the spots of the numbers drawn beside the finished places. */
    internal val numberSpotsForTest: List<NumberSpot> get() = numberSpots
    /** For tests: the name a growing map keeps from the gallery picture being grown. */
    internal val growTitleForTest: String? get() = growTitle
    /** For tests: the gallery picture being grown (null for a new map). */
    internal val growPictureIdForTest: Long? get() = growPictureId

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startSession()
        val root = FrameLayout(this)
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                Design.dp(this@GrowingMapActivity, Design.MARGIN_DP), Design.dp(this@GrowingMapActivity, 24),
                Design.dp(this@GrowingMapActivity, Design.MARGIN_DP), Design.dp(this@GrowingMapActivity, Design.GAP_DP),
            )
        }
        column.addView(
            Design.header(
                this,
                getString(R.string.title_growingmap),
                onBack = { finish() },
                onHelp = null,
                onRestart = { restartFromMenu() },
                onRules = { RuleCard.show(this, GAME_ID) },
                onMenu = {
                    Design.gameMenu(
                        this, pen,
                        onRestart = { restartFromMenu() },
                        onRules = { RuleCard.show(this, GAME_ID) },
                        onBack = { finish() },
                        extra = listOf(getString(R.string.map_read_rumours) to { showRumours() }),
                    )
                },
            ),
            LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT),
        )
        cards = listOf(PlayerCardView(this), PlayerCardView(this))
        column.addView(
            rowOf(this, cards[0], cards[1]),
            LinearLayout.LayoutParams(MATCH_PARENT, Design.dp(this, 132)).apply { topMargin = Design.dp(this@GrowingMapActivity, Design.GAP_DP) },
        )
        // The rumour the other player wrote sits at the top.
        val bannerRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        banner = RumourBannerView(this)
        bannerRow.addView(banner, LinearLayout.LayoutParams(MATCH_PARENT, Design.dp(this, 88)))
        column.addView(bannerRow, LinearLayout.LayoutParams(MATCH_PARENT, Design.dp(this, 88)).apply { topMargin = Design.dp(this@GrowingMapActivity, Design.GAP_DP / 2) })
        // The prompt line, with "Give me an idea" beside it while a place is being drawn.
        val promptRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        prompt = FitLabel(this, 27f, 600).apply {
            gravity = Gravity.CENTER
            maxLines = 2
            tag = PROMPT_TAG
        }
        promptRow.addView(prompt, LinearLayout.LayoutParams(0, MATCH_PARENT, 1f))
        val idea = Ui.button(this, getString(R.string.map_idea)) { giveIdea() }
        ideaButton = idea
        promptRow.addView(
            idea,
            LinearLayout.LayoutParams(WRAP_CONTENT, Design.dp(this, 88)).apply { marginStart = Design.dp(this@GrowingMapActivity, Design.GAP_DP / 2) },
        )
        column.addView(
            promptRow,
            LinearLayout.LayoutParams(MATCH_PARENT, Design.dp(this, 88)).apply { topMargin = Design.dp(this@GrowingMapActivity, Design.GAP_DP / 4) },
        )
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
        gameColumn = column
        root.addView(column, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))

        revealBox = FrameLayout(this).apply { visibility = View.GONE }
        root.addView(revealBox, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))

        pen = PenSession(this, board)
        pen.chrome = listOf(status, prompt, banner, cards[0], cards[1]) + listOfNotNull(timing)
        pen.onStroke = { stroke -> if (erasing) eraseStroke(stroke) else onStroke(stroke) }
        pen.onEraseStroke = { stroke -> eraseStroke(stroke) }
        pen.onTiming = { ms -> showTiming(ms) }
        board.overlay = { canvas -> drawNumbers(canvas) }
        pen.onCreate()
        setContentView(root)
        insetScreen(root)
        pen.setPaused(true)
        // The board gets its size and every later size only after layout: a cold restore and a
        // live resize both reach applyBoardSize here, not just the first start.
        board.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> applyBoardSize() }

        val growId = intent.getLongExtra(EXTRA_GROW_ID, -1L)
        if (growId >= 0) {
            // A live session of this very grow round wins over regrowing from the gallery: after a
            // recreate the progress of the round must survive, not be thrown away for the old map.
            val saved = savedSnapshot()
            if (saved != null && saved.growId == growId) restore() else startGrowing(growId)
        } else if (!restore()) {
            newGame()
        }
        RuleCard.maybeShow(this, GAME_ID)
    }

    // ---------- game flow ----------

    private fun newGame() {
        finished = false
        growPictureId = null
        growTitle = null
        picture = null
        state = GrowingMapRules.newMap(board.width.toFloat(), board.height.toFloat())
        startStep(emptyList())
        if (board.width <= 0 || board.height <= 0) board.post { applyBoardSize() }
    }

    /**
     * The board gets its size only after the first layout; the map's coordinates are board pixels.
     * A board of another size (a flip, a resize, another window, a gallery map from another
     * device) scales the map into the new board instead: no old pixel coordinate is ever reused
     * in a board of another size. The lines of the step being played come back as that step's own
     * strokes, scaled with the rest.
     */
    private fun applyBoardSize() {
        if (finished || asking) return
        val bw = board.width.toFloat()
        val bh = board.height.toFloat()
        if (bw <= 0f || bh <= 0f) return
        if (state.width > 0f && state.height > 0f) {
            if (kotlin.math.abs(state.width - bw) < 1f && kotlin.math.abs(state.height - bh) < 1f) return
            val scaled = GrowingMapRules.rescale(liveState(), bw, bh)
            state = scaled
            if (state.step == MapStep.NAMING) {
                rebuildBoard()
                updateChrome()
                save()
                pen.requestRedraw(full = true, region = null)
                return
            }
            startStep(GrowingMapRules.stepLines(scaled))
            return
        }
        state = state.copy(width = bw, height = bh)
        rebuildBoard()
        pen.requestRedraw(full = true, region = null)
    }

    /** A map from the gallery keeps growing: four more places, the old picture stays until it is done. */
    private fun startGrowing(id: Long) {
        val found = store.loadGallery().firstOrNull { it.id == id && it.game == GAME_ID }
        val map = found?.map
        if (found == null || map == null || map.places.size >= GrowingMapRules.MAX_PLACES) {
            newGame()
            return
        }
        finished = false
        growPictureId = found.id
        growTitle = found.title
        picture = null
        val prompt = nextPrompt(map.places.map { it.prompt }.filter { it.isNotBlank() }.toSet())
        // The gallery picture being grown travels in the map itself, so the round survives a
        // leave and a reopen without the grow intent: the finished round still replaces it.
        state = GrowingMapRules.grow(map, prompt).copy(growId = found.id, growTitle = found.title)
        startStep(emptyList())
    }

    private fun usedPrompts(): Set<String> = state.places.map { it.prompt }.filter { it.isNotBlank() }.toSet()

    private fun nextPrompt(used: Set<String>): String = GrowingMapPrompts.one(random, deviceLanguage, used)

    /** Starts the step the state is in: its own turn tools, board, banner and chrome. */
    private fun startStep(initial: List<Stroke>) {
        setErasing(false)
        if (state.step == MapStep.NAMING) {
            tools = LineTools()
            showNaming()
            return
        }
        val player = GrowingMapRules.playerToMove(state)
        val turn = turnCode()
        tools = LineTools().apply { startTurn(player, turn) }
        initial.forEach { s -> tools.add(InkLine(listOf(s), player, turn)) }
        rebuildBoard()
        applyUnderlay()
        rebuildBanner()
        updateChrome()
        save()
        pen.setSideButtonErase(true)
        pen.setPaused(false)
        pen.requestRedraw(full = true, region = null)
    }

    private fun turnCode(): Int = when (state.step) {
        MapStep.COAST -> 0
        MapStep.PLACE -> 1 + 2 * GrowingMapRules.placeInPlay(state)
        MapStep.RUMOUR -> 2 + 2 * GrowingMapRules.placeInPlay(state)
        MapStep.NAMING -> 0
    }

    /** The map with the lines of the step being played merged in (those are not committed yet). */
    private fun liveState(): GrowingMapSnapshot {
        val lines = tools.strokes().map { it.stroke }
        return when (state.step) {
            MapStep.COAST -> state.copy(coast = lines)
            MapStep.PLACE -> state.copy(places = state.places.dropLast(1) + state.places.last().copy(strokes = lines))
            MapStep.RUMOUR -> state.copy(places = state.places.dropLast(1) + state.places.last().copy(rumour = lines))
            MapStep.NAMING -> state
        }
    }

    private fun rebuildBoard() {
        board.clearStrokes()
        val live = liveState()
        // The committed map decides the numbers: a place still being drawn adds no ink to them, so
        // they never jump while the pen is down and are not recomputed on every stroke lift.
        if (spotsState !== state) {
            spotsState = state
            numberSpots = GrowingMapNumbers.spots(state)
        }
        for (s in live.coast) board.add(DrawnStroke(InkStyle.SOLID, s))
        for (place in live.places) for (s in place.strokes) board.add(DrawnStroke(InkStyle.SOLID, s))
        // Only the rumour being written sits in the strip; finished ones live in the banner and the gallery.
        if (live.step == MapStep.RUMOUR && live.places.isNotEmpty()) {
            for (s in live.places.last().rumour) board.add(DrawnStroke(InkStyle.SOLID, s))
        }
    }

    private fun applyUnderlay() {
        board.underlay = if (state.frame != null || state.step == MapStep.RUMOUR) {
            { canvas ->
                drawMapFrame(canvas)
                if (state.step == MapStep.RUMOUR) drawRumourStrip(canvas)
            }
        } else null
    }

    /**
     * The map's own rectangle on the board: its frame once it was fitted from another window,
     * the whole board otherwise. Ink is only taken inside it, so a later window change maps every
     * stroke of the map back inside the new board (see GrowingMapRules.rescale).
     */
    private fun mapRect(): Area = state.frame ?: Area(0f, 0f, board.width.toFloat(), board.height.toFloat())

    /** The map area's light outline, shown only while a fitted map leaves empty margins. */
    private fun drawMapFrame(canvas: Canvas) {
        val frame = state.frame ?: return
        if (frame.width <= 0f || frame.height <= 0f) return
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(150, 150, 150)
            style = Paint.Style.STROKE
            strokeWidth = 2f * density
            pathEffect = android.graphics.DashPathEffect(floatArrayOf(6f * density, 6f * density), 0f)
        }
        canvas.drawRect(frame.left, frame.top, frame.right, frame.bottom, paint)
    }

    /** The strip below the map where the rumour is written: one ruled line. */
    private fun drawRumourStrip(canvas: Canvas) {
        val r = mapRect()
        if (r.width <= 0f || r.height <= 0f) return
        val guide = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(90, 90, 90)
            style = Paint.Style.STROKE
            strokeWidth = 2f * density
        }
        canvas.drawLine(r.left + r.width * 0.04f, r.top + r.height * 0.78f, r.right - r.width * 0.04f, r.top + r.height * 0.78f, guide)
        canvas.drawLine(r.left + r.width * 0.04f, r.top + r.height * 0.94f, r.right - r.width * 0.04f, r.top + r.height * 0.94f, guide)
    }

    /** The small number next to every finished place, never on ink: a white disc with a ring. */
    private fun drawNumbers(canvas: Canvas) {
        val w = board.width.toFloat()
        val h = board.height.toFloat()
        if (w <= 0f || h <= 0f || numberSpots.isEmpty()) return
        val size = GrowingMapNumbers.sizeFor(w, h)
        if (numberPaint == null || numberPaintSize != size) {
            numberPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = size * NUMBER_TEXT_SHARE
                textAlign = Paint.Align.CENTER
                typeface = Design.typeface(this@GrowingMapActivity, 600)
            }
            numberFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.FILL }
            numberRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                style = Paint.Style.STROKE
                strokeWidth = maxOf(1.6f * density, size * 0.07f)
            }
            numberPaintSize = size
        }
        val text = numberPaint ?: return
        val fill = numberFill ?: return
        val ring = numberRing ?: return
        for (spot in numberSpots) {
            val r = spot.radius
            val cx = spot.centreX
            val cy = spot.centreY
            canvas.drawCircle(cx, cy, r, fill)
            canvas.drawCircle(cx, cy, r - ring.strokeWidth / 2f, ring)
            canvas.drawText((spot.place + 1).toString(), cx, cy + text.textSize * 0.36f, text)
        }
    }

    private fun rebuildBanner() {
        val index = GrowingMapRules.placeInPlay(state)
        val rumour = if ((state.step == MapStep.PLACE || state.step == MapStep.RUMOUR) && index > 0) {
            state.places[index - 1].rumour
        } else {
            emptyList()
        }
        banner.strokes = rumour
        banner.visibility = if (rumour.isEmpty()) View.INVISIBLE else View.VISIBLE
    }

    private fun updateChrome() {
        val step = state.step
        val index = GrowingMapRules.placeInPlay(state)
        prompt.text = when (step) {
            MapStep.COAST -> getString(R.string.map_step_coast)
            MapStep.PLACE -> state.places.getOrNull(index)?.prompt?.takeIf { it.isNotBlank() }
                ?.let { getString(R.string.prompt_line, it) } ?: getString(R.string.map_step_place)
            MapStep.RUMOUR -> getString(R.string.map_step_rumour)
            MapStep.NAMING -> getString(R.string.map_step_name)
        }
        prompt.visibility = View.VISIBLE
        val hint = when (step) {
            MapStep.COAST -> getString(R.string.map_hint_coast)
            MapStep.PLACE -> getString(R.string.map_hint_place)
            MapStep.RUMOUR -> getString(R.string.map_hint_rumour)
            MapStep.NAMING -> getString(R.string.map_hint_name)
        }
        val active = if (step == MapStep.NAMING) null else GrowingMapRules.playerToMove(state)
        for (p in 0..1) {
            val on = active == p
            cards[p].bind(
                player = p,
                active = on,
                turnLine = if (on) getString(R.string.your_turn, hint) else "",
                badgeText = null,
            )
        }
        ideaButton?.visibility = if (step == MapStep.PLACE) View.VISIBLE else View.GONE
        status.text = when (step) {
            MapStep.COAST, MapStep.NAMING -> ""
            else -> getString(R.string.map_progress, index + 1, state.target)
        }
        val canEdit = step != MapStep.NAMING && !finished && !asking
        undoButton?.isEnabled = canEdit && tools.canUndo()
        undoButton?.alpha = if (undoButton?.isEnabled == true) 1f else 0.35f
        redoButton?.isEnabled = canEdit && tools.canRedo()
        redoButton?.alpha = if (redoButton?.isEnabled == true) 1f else 0.35f
        eraserButton?.visibility = if (step == MapStep.NAMING) View.GONE else View.VISIBLE
        doneButton?.text = getString(if (step == MapStep.NAMING) R.string.button_name else R.string.button_done)
    }

    private fun onStroke(stroke: Stroke) {
        if (finished || asking || state.step == MapStep.NAMING) return
        if (state.frame != null) {
            val r = mapRect()
            if (stroke.points.any { it.x < r.left || it.x > r.right || it.y < r.top || it.y > r.bottom }) {
                // Outside the fitted map area the ink would leave the board on the next window change.
                status.text = getString(R.string.map_outside)
                pen.requestRedraw(full = false, region = null)
                return
            }
        }
        if (state.step == MapStep.COAST && tools.strokes().size >= GrowingMapRules.COAST_LINES) {
            // The coast is one closed line: a second stroke is refused with a message.
            status.text = getString(R.string.map_coast_one_line)
            pen.requestRedraw(full = false, region = null)
            return
        }
        tools.add(InkLine(listOf(stroke), GrowingMapRules.playerToMove(state), turnCode()))
        afterChange()
    }

    private fun eraseStroke(stroke: Stroke) {
        if (finished || asking || state.step == MapStep.NAMING) return
        if (tools.erase(stroke, ERASE_DP * density)) afterChange()
    }

    private fun onUndo() {
        if (finished || asking || state.step == MapStep.NAMING) return
        if (tools.undo()) afterChange()
    }

    private fun onRedo() {
        if (finished || asking || erasing || state.step == MapStep.NAMING) return
        if (tools.redo()) afterChange()
    }

    private fun afterChange() {
        rebuildBoard()
        updateChrome()
        save()
        pen.requestRedraw(full = false, region = null)
    }

    private fun setErasing(on: Boolean) {
        erasing = on
        val e = eraserButton ?: return
        Ui.setOn(e, on)
        e.setBackground(Design.rounded(this, fill = if (on) Design.INK else Design.PAPER, stroke = Design.INK))
        e.setTextColor(if (on) Design.PAPER else Design.INK)
        pen.setInkVisible(!on)
    }

    private fun refuse(res: Int) {
        status.text = getString(res)
        pen.requestRedraw(full = false, region = null)
    }

    private fun onDone() {
        if (finished || asking) return
        when (state.step) {
            MapStep.COAST -> {
                val lines = tools.strokes().map { it.stroke }
                if (lines.isEmpty()) { refuse(R.string.map_need_coast); return }
                if (!GrowingMapRules.coastClosed(lines, state.width, state.height)) { refuse(R.string.map_coast_closed); return }
                state = state.copy(coast = lines)
                state = GrowingMapRules.startPlace(state, nextPrompt(usedPrompts()))
                startStep(emptyList())
            }
            MapStep.PLACE -> {
                val lines = tools.strokes().map { it.stroke }
                if (lines.isEmpty()) { refuse(R.string.map_need_line); return }
                state = state.copy(places = state.places.dropLast(1) + state.places.last().copy(strokes = lines))
                state = GrowingMapRules.toRumour(state)
                startStep(emptyList())
            }
            MapStep.RUMOUR -> {
                val lines = tools.strokes().map { it.stroke }
                if (lines.isEmpty()) { refuse(R.string.map_need_rumour); return }
                state = state.copy(places = state.places.dropLast(1) + state.places.last().copy(rumour = lines))
                val next = GrowingMapRules.afterRumour(state)
                state = next
                if (next.step == MapStep.NAMING && !GrowingMapRules.needsName(next)) {
                    // A growing map keeps its name: the one the gallery picture has NOW, so a
                    // rename made while the round was open wins over the name it started with.
                    val current = growPictureId?.let { id -> store.loadGallery().firstOrNull { it.id == id }?.title?.takeIf { it.isNotBlank() } }
                    finishMap(current ?: growTitle ?: getString(R.string.map_default_title))
                } else {
                    startStep(emptyList())
                }
            }
            MapStep.NAMING -> askName()
        }
    }

    /** "Give me an idea": a prompt for the place being drawn, shown in the prompt line. */
    private fun giveIdea() {
        if (finished || asking || state.step != MapStep.PLACE) return
        val idea = nextPrompt(usedPrompts())
        state = state.copy(places = state.places.dropLast(1) + state.places.last().copy(prompt = idea))
        updateChrome()
        save()
        pen.requestRedraw(full = false, region = null)
    }

    /**
     * The header menu's "Read rumours": every rumour written so far, each with the number of its
     * place, as handwriting. The playing screen itself shows no list — the last rumour sits at the
     * top and this dialog has the rest.
     */
    private fun showRumours() {
        // Whether the pen was off before this dialog (the naming step keeps it off): OK must not
        // switch it on behind the naming step, where every stroke would be thrown away.
        val wasPaused = pen.dialogOuterPaused ?: pen.paused
        val places = liveState().places.withIndex().filter { it.value.rumour.isNotEmpty() }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Design.dp(this@GrowingMapActivity, 24), Design.dp(this@GrowingMapActivity, 8), Design.dp(this@GrowingMapActivity, 24), Design.dp(this@GrowingMapActivity, 8))
        }
        val rowH = Design.dp(this, 80)
        if (places.isEmpty()) {
            box.addView(
                Design.text(this, 27f, 500).apply { text = getString(R.string.map_no_rumours) },
                LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT),
            )
        } else {
            for ((index, place) in places) {
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                row.addView(
                    Design.text(this, 27f, 600).apply { text = (index + 1).toString() },
                    LinearLayout.LayoutParams(Design.dp(this@GrowingMapActivity, 52), WRAP_CONTENT),
                )
                row.addView(RumourBannerView(this).apply { this.strokes = place.rumour }, LinearLayout.LayoutParams(0, rowH, 1f))
                box.addView(row, LinearLayout.LayoutParams(MATCH_PARENT, rowH))
            }
        }
        val scroll = android.widget.ScrollView(this).apply {
            isFillViewport = false
            addView(box, android.view.ViewGroup.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }
        val needed = if (places.isEmpty()) Design.dp(this, 140) else places.size * rowH + Design.dp(this, 16)
        val maxHeight = (resources.displayMetrics.heightPixels * 0.5f).toInt()
        scroll.layoutParams = android.view.ViewGroup.LayoutParams(MATCH_PARENT, minOf(needed, maxHeight))
        GameDialogs.alert(
            pen,
            AlertDialog.Builder(this).setTitle(R.string.map_read_rumours).setView(scroll),
            positive = R.string.button_ok,
            onPositive = {
                if (!wasPaused) {
                    pen.resumeAfterRedraw()
                } else {
                    // Kept off, but still refresh the board under the closed dialog.
                    pen.setPaused(true)
                    pen.requestRedraw(full = false, region = null)
                }
            },
        )
    }

    private fun showNaming() {
        rebuildBoard()
        applyUnderlay()
        rebuildBanner()
        updateChrome()
        save()
        pen.setSideButtonErase(false)
        pen.setPaused(true)
        pen.requestRedraw(full = true, region = null)
        askName()
    }

    private fun askName() {
        asking = true
        pen.setPaused(true)
        val input = Design.dialogField(this).apply {
            setText(growTitle ?: getString(R.string.map_default_title))
            setSelection(text.length)
        }
        GameDialogs.alert(
            pen,
            AlertDialog.Builder(this)
                .setTitle(R.string.map_name_prompt)
                .setView(Design.wrapDialogField(this, input))
                .setCancelable(false),
            positive = R.string.button_name,
            onPositive = { finishMap(input.text.toString().trim().ifBlank { getString(R.string.map_default_title) }) },
            negative = R.string.button_cancel,
            onNegative = {
                asking = false
                status.text = getString(R.string.map_step_name)
                doneButton?.visibility = View.VISIBLE
                updateChrome()
            },
        )
    }

    /** Puts the finished map into the gallery (replacing the grown one) and shows it on the reveal page. */
    private fun finishMap(title: String) {
        asking = false
        finished = true
        pen.setPaused(true)
        pen.setSideButtonErase(false)
        // A finished map is no growing round any more: the stored map carries no grow fields.
        state = state.copy(step = MapStep.NAMING, growId = -1L, growTitle = "")
        val w = PICTURE_W
        val composedMap = state
        val h = GrowingMapCompose.heightFor(composedMap, w)
        val composed = GrowingMapCompose.compose(composedMap, w, h, heading = getString(R.string.map_rumours))
        val existing = growPictureId?.let { id -> store.loadGallery().firstOrNull { it.id == id } }
        val saved = GalleryPicture(
            id = existing?.id ?: store.nextPictureId(),
            game = GAME_ID,
            title = title,
            // A grown map keeps its place and date in the gallery. A picture deleted while the
            // round was open stays deleted: the finished round becomes a new picture (new id,
            // new date), never the old one brought back.
            createdAt = existing?.createdAt ?: System.currentTimeMillis(),
            width = w,
            height = h,
            layers = composed.layers,
            notes = composed.notes,
            map = state,
        )
        picture = saved
        if (existing != null) {
            // The picture was there when the round ended: replace it in place. If it is deleted in
            // the instant before, nothing is put back — deletion wins (the reveal page still
            // shows the finished map).
            saver.post { store.replacePicture(saved) }
        } else {
            saver.post { store.addPicture(saved) }
        }
        saver.post { store.clearSession(GAME_ID) }
        revealBox.removeAllViews()
        revealBox.addView(RevealView(this, saved, "", scrollPicture = true) { restart() }, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        revealBox.visibility = View.VISIBLE
        // The reveal page is the whole screen now: no game chrome behind it (it covers it anyway).
        gameColumn.visibility = View.INVISIBLE
        updateChrome()
    }

    private fun restart() {
        revealBox.removeAllViews()
        revealBox.visibility = View.GONE
        gameColumn.visibility = View.VISIBLE
        saver.post { store.clearSession(GAME_ID) }
        newGame()
    }

    private fun restartFromMenu() {
        val live = liveState()
        val drawn = live.coast.isNotEmpty() || live.places.any { it.strokes.isNotEmpty() || it.rumour.isNotEmpty() } || finished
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

    private fun save() {
        if (finished) return
        val snapshot = liveState()
        val empty = snapshot.coast.isEmpty() && snapshot.places.all { it.strokes.isEmpty() && it.rumour.isEmpty() }
        if (empty) {
            saver.post { store.clearSession(GAME_ID) }
            return
        }
        saver.save(Session(GAME_ID, GrowingMapCodec.encode(snapshot)))
    }

    /** Restores a half-drawn map; false when there is nothing to continue. */
    private fun restore(): Boolean {
        val snapshot = savedSnapshot() ?: return false
        state = snapshot
        // The picture being grown travels with the session, so a resumed round still replaces it.
        growPictureId = if (snapshot.growId >= 0L) snapshot.growId else null
        growTitle = snapshot.growTitle.takeIf { it.isNotBlank() }
        startStep(GrowingMapRules.stepLines(snapshot))
        return true
    }

    /** The saved session's map, or null when there is none or it does not decode. */
    private fun savedSnapshot(): GrowingMapSnapshot? {
        val session = store.loadSession(GAME_ID)?.takeIf { it.game == GAME_ID } ?: return null
        return runCatching { GrowingMapCodec.decode(session.state) }.getOrNull()
    }

    private fun showTiming(ms: Long) {
        val label = timing ?: return
        label.text = getString(R.string.pen_lift_ms, ms)
        pen.refreshView(label)
    }

    override fun onStart() {
        super.onStart()
        pen.onStart()
        if (board.width > 0 && board.height > 0) applyBoardSize()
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
        const val GAME_ID = "growingMap"
        const val PROMPT_TAG = "mapPrompt"
        /** The gallery picture a growing round continues (absent for a new map). */
        const val EXTRA_GROW_ID = "growMapPicture"
        private const val ERASE_DP = 24f
        /** The digit's height inside its number circle: 66 % of the circle's diameter. */
        private const val NUMBER_TEXT_SHARE = 0.66f
        private const val PICTURE_W = 1200f
    }
}

/** The other player's rumour at the top of the map: their handwritten line, fitted into the strip. */
class RumourBannerView(context: Context) : View(context) {

    var strokes: List<Stroke> = emptyList()
        set(value) {
            field = value
            invalidate()
        }
    private val palette = InkPalette(resources.displayMetrics.density)

    override fun onDraw(canvas: Canvas) {
        if (strokes.isEmpty()) return
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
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
        val scale = minOf(w * 0.94f / bw, h * 0.86f / bh)
        val ox = (w - bw * scale) / 2f - minX * scale
        val oy = (h - bh * scale) / 2f - minY * scale
        for (stroke in strokes) {
            val moved = stroke.points.map { p -> InkPoint(ox + p.x * scale, oy + p.y * scale, p.pressure) }
            palette.drawPath(canvas, moved, InkStyle.SOLID)
        }
    }
}
