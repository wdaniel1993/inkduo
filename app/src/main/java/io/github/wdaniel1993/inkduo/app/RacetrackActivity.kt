package io.github.wdaniel1993.inkduo.app

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import io.github.wdaniel1993.inkduo.R
import io.github.wdaniel1993.inkduo.app.boards.BoardPainter
import io.github.wdaniel1993.inkduo.app.boards.BoardPaints
import io.github.wdaniel1993.inkduo.app.boards.RacetrackPainter
import io.github.wdaniel1993.inkduo.core.bot.Bot
import io.github.wdaniel1993.inkduo.core.bot.BotLevel
import io.github.wdaniel1993.inkduo.core.bot.RacetrackBot
import io.github.wdaniel1993.inkduo.core.bot.RacetrackDistances
import io.github.wdaniel1993.inkduo.core.data.StateCodec
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.Game
import io.github.wdaniel1993.inkduo.core.game.Outcome
import io.github.wdaniel1993.inkduo.core.ink.InkPoint
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import io.github.wdaniel1993.inkduo.games.racetrack.Racetrack
import io.github.wdaniel1993.inkduo.games.racetrack.RacetrackCodec
import io.github.wdaniel1993.inkduo.games.racetrack.RacetrackGame
import io.github.wdaniel1993.inkduo.games.racetrack.RacetrackMove
import io.github.wdaniel1993.inkduo.games.racetrack.RacetrackNotice
import io.github.wdaniel1993.inkduo.games.racetrack.PadOption
import io.github.wdaniel1993.inkduo.games.racetrack.RacetrackState
import io.github.wdaniel1993.inkduo.games.racetrack.RacetrackTracks
import io.github.wdaniel1993.inkduo.games.racetrack.Track
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import io.github.wdaniel1993.inkduo.games.racetrack.decodeTrack
import io.github.wdaniel1993.inkduo.games.racetrack.encodeTrack

/**
 * Racetrack (duel): a lap round a loop on the 20 x 26 dot grid. The first page is the track
 * choice — three ready tracks or one drawn with the pen — then the race itself: draw from your car
 * to a marked dot and lift to play. On a phone the two player cards give way to a 3 x 3 pad of
 * large buttons (each one a move: the centre is "same again"), since a finger cannot draw a line
 * that starts exactly on a dot.
 */
class RacetrackActivity : BoardGameActivity<RacetrackState, RacetrackMove>() {

    override val gameId = RacetrackCodec.gameId
    override val titleRes = R.string.title_racetrack
    override val game: Game<RacetrackState, RacetrackMove> = RacetrackGame
    override val codec: StateCodec<RacetrackState> = RacetrackCodec
    override val painter: BoardPainter<RacetrackState, RacetrackMove> = RacetrackPainter

    private val prefs by lazy { getSharedPreferences("inkduo", Context.MODE_PRIVATE) }

    /** The track of the game about to start: a ready name or a drawn one's own points. */
    private var chosen: String? = null

    /** True while the track choice page is up: no game exists and the pen stays off. */
    private var picking = true
    override val setupUp: Boolean get() = picking

    private val narrow: Boolean get() = resources.displayMetrics.widthPixels / resources.displayMetrics.density < 680f

    /**
     * On a short page (600 x 800 dp — every window wider than tall included) the pad rows and the
     * Undo row go lower so the track keeps at least 45 % of the page height; a taller phone keeps
     * its 88 dp pad.
     */
    override val compactPage: Boolean get() = narrow && ShortPage.isShort(pageHeightDp)

    /** The pad and Undo row height: 88 dp normally, lower on a short page (down to 56 dp). */
    private val padRowDp: Int get() = ShortPage.rowDp(pageHeightDp, chromeDp(PAD_ROWS, ShortPage.PAD_GAP_DP.toFloat()), PAD_ROWS, ShortPage.PAD_GAP_DP.toFloat())

    override fun toolRowHeightDp(): Int = if (compactPage) padRowDp else Ui.CONTROL_DP

    /** On a phone the cards give way to the pad; the turn then lives in the status line. */
    override val showDuelHeader: Boolean get() = !narrow

    private var trackPage: View? = null
    private val padButtons = ArrayList<PadMoveButton>()
    internal val padButtonsForTest: List<PadMoveButton> get() = padButtons
    private var padPreview: RacetrackMove? = null
    internal val padPreviewForTest: RacetrackMove? get() = padPreview

    override fun onCreate(savedInstanceState: Bundle?) {
        // The momentum wording replaces the old rule card: everyone who already saw the old card
        // gets the new one once, the first time Racetrack is opened after this update.
        val p = getSharedPreferences("inkduo", Context.MODE_PRIVATE)
        if (!p.getBoolean(KEY_RULES_MOMENTUM_DONE, false)) {
            p.edit().putBoolean(KEY_RULES_MOMENTUM_DONE, true).putBoolean("rules_seen_racetrack", false).commit()
        }
        chosen = prefs.getString(KEY_TRACK, null)
        super.onCreate(savedInstanceState)
        buildTrackPage()
    }

    // ---------- the track choice page ----------

    private data class TrackCard(val key: String, val label: Int, val track: Track?, val dashed: Boolean)

    private fun buildTrackPage() {
        val root = findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as ViewGroup
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Design.PAPER)
            setPadding(
                Design.dp(this@RacetrackActivity, Design.MARGIN_DP), Design.dp(this@RacetrackActivity, 24),
                Design.dp(this@RacetrackActivity, Design.MARGIN_DP), Design.dp(this@RacetrackActivity, Design.GAP_DP),
            )
            tag = PAGE_TAG
        }
        page.addView(
            Design.header(this, getString(titleRes), onBack = { finish() }, onHelp = null),
            LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT),
        )
        page.addView(
            Design.text(this, 34f, 600).apply {
                text = getString(R.string.racetrack_choose_track)
                gravity = Gravity.CENTER
            },
            LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = Design.dp(this@RacetrackActivity, 4) },
        )
        val cards = ArrayList<TrackCard>()
        RacetrackTracks.ready.forEachIndexed { i, track ->
            val label = when (i) {
                0 -> R.string.racetrack_track_oval
                1 -> R.string.racetrack_track_circuit
                else -> R.string.racetrack_track_kidney
            }
            cards.add(TrackCard(RacetrackTracks.names[i], label, track, false))
        }
        storedDrawn()?.let { text ->
            runCatching { decodeTrack(text) }.getOrNull()?.let { cards.add(TrackCard(text, R.string.racetrack_track_mine, it, false)) }
        }
        cards.add(TrackCard(DRAW_KEY, R.string.racetrack_track_draw, null, true))

        val grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        var row = 0
        while (row < cards.size) {
            val line = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                isBaselineAligned = false
            }
            for (col in 0..1) {
                val card = cards.getOrNull(row + col)
                val lp = LinearLayout.LayoutParams(0, MATCH_PARENT, 1f)
                if (col > 0) lp.marginStart = Design.dp(this@RacetrackActivity, Design.GAP_DP / 2)
                if (card == null) {
                    line.addView(View(this), lp)
                } else {
                    line.addView(trackCard(card), lp)
                }
            }
            grid.addView(line, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f).apply {
                if (row > 0) topMargin = Design.dp(this@RacetrackActivity, Design.GAP_DP / 2)
            })
            row += 2
        }
        page.addView(grid, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f).apply { topMargin = Design.dp(this@RacetrackActivity, Design.GAP_DP / 2) })
        // Above the game screen and below the choice page (the root stack is game, this page,
        // choice page): the track page only shows once the choice page is done with.
        root.addView(page, 1, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        trackPage = page
    }

    private fun trackCard(card: TrackCard): View {
        val view = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = Design.rounded(this@RacetrackActivity, dashed = card.dashed)
            setPadding(
                Design.dp(this@RacetrackActivity, 16), Design.dp(this@RacetrackActivity, 12),
                Design.dp(this@RacetrackActivity, 16), Design.dp(this@RacetrackActivity, 12),
            )
            isClickable = true
            tag = if (card.key == DRAW_KEY) DRAW_TAG else "$CARD_TAG.${if (RacetrackTracks.named(card.key) != null) card.key else "drawn"}"
            setOnClickListener { if (card.key == DRAW_KEY) openDrawPage() else choose(card.key) }
        }
        view.addView(TrackPreviewView(this, card.track), LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        view.addView(
            FitLabel(this, 31f, 600).apply {
                text = getString(card.label)
                gravity = Gravity.CENTER
                maxLines = 2
            },
            LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = Design.dp(this@RacetrackActivity, 8) },
        )
        return view
    }

    /** The stored drawn loop as a track text; only a prepared one is offered as a card again. */
    private fun storedDrawn(): String? = prefs.getString(KEY_DRAWN, null)

    private fun track(): Track = chosen?.let { runCatching { decodeTrack(it) }.getOrNull() } ?: RacetrackTracks.oval

    /** A ready track was tapped: remember it, close the page and let the race begin. */
    private fun choose(trackText: String) {
        chosen = trackText
        prefs.edit().putString(KEY_TRACK, trackText).apply()
        if (!RacetrackTracks.names.contains(trackText)) prefs.edit().putString(KEY_DRAWN, trackText).apply()
        picking = false
        trackPage?.visibility = View.GONE
        begin()
    }

    /** The choice page's New game: the new race needs a track again, so the track page comes up. */
    override fun freshFromPage() {
        picking = true
        trackPage?.visibility = View.VISIBLE
    }

    private fun openDrawPage() {
        startActivityForResult(Intent(this, RacetrackDrawActivity::class.java), REQUEST_DRAW)
    }

    @Deprecated("Plain startActivityForResult: the app carries no androidx activity library")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_DRAW && resultCode == RESULT_OK) {
            data?.getStringExtra(RacetrackDrawActivity.EXTRA_TRACK)?.let { choose(it) }
        }
    }

    // ---------- the race ----------

    override fun newState(area: Area): RacetrackState = Racetrack.start(area, track())

    /**
     * A saved race comes back on its own track (the choice page's Continue, or the Keep-playing
     * banner): the stored track is adopted and the track page stays out of the way.
     */
    override fun validRestored(state: RacetrackState): Boolean {
        chosen = encodeTrack(state.track)
        picking = false
        trackPage?.visibility = View.GONE
        return true
    }

    override fun stateArea(state: RacetrackState): Area = state.area

    override fun fitState(state: RacetrackState, target: Area): RacetrackState = Racetrack.rescale(state, target)

    override fun rematch(state: RacetrackState): RacetrackState = Racetrack.start(area(), state.track)

    override fun turn(state: RacetrackState): Int = state.turn

    override fun instruction(state: RacetrackState): String = getString(R.string.how_racetrack)

    /** On a phone the cards are hidden, so the status line names whose turn it is. */
    override fun defaultStatus(state: RacetrackState): String =
        if (narrow) getString(R.string.racetrack_turn, nameOf(state.turn)) else ""

    /**
     * What a move says in the status line: a crash ("Crash! Fox stops and misses a turn"), the lap
     * that gives the other player one last move, or a move backwards over the line. It stays
     * until the next move is played.
     */
    override fun effectText(before: RacetrackState, after: RacetrackState, move: RacetrackMove): String? {
        val n = Racetrack.notice(before, after) ?: return null
        return when (n.kind) {
            RacetrackNotice.Kind.CRASH ->
                if (Racetrack.crashTooFast(before, n.player)) getString(R.string.racetrack_crash_fast, nameOf(n.player))
                else getString(R.string.racetrack_crash, nameOf(n.player))
            RacetrackNotice.Kind.LAST_MOVE -> getString(R.string.racetrack_last_move, nameOf(n.player), nameOf(1 - n.player))
            RacetrackNotice.Kind.WRONG_WAY -> getString(R.string.racetrack_wrong_way)
        }
    }

    override fun resultText(state: RacetrackState): String? = when (val outcome = Racetrack.outcome(state)) {
        null -> null
        is Outcome.Winner -> getString(R.string.result_win, nameOf(outcome.player))
        Outcome.Draw -> getString(R.string.result_draw)
        is Outcome.Scored -> null
    }

    private val bot = RacetrackBot()
    override fun botFor(level: BotLevel): Bot<RacetrackState, RacetrackMove> = bot

    /** Owl's move is the line from Owl's car to the dot it drives to. */
    override fun botStroke(state: RacetrackState, move: RacetrackMove): Stroke {
        val car = state.car(state.turn)
        return BotInk.line(Racetrack.point(state.area, car.x, car.y), Racetrack.point(state.area, move.x, move.y))
    }

    // ---------- the phone pad ----------

    override fun belowBoard(): View? {
        if (!narrow) return null
        val rowDp = if (compactPage) padRowDp else PAD_BUTTON_DP
        val gapDp = if (compactPage) ShortPage.PAD_GAP_DP else 8
        val pad = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            tag = PAD_TAG
        }
        for (row in 0..2) {
            val line = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                isBaselineAligned = false
                gravity = Gravity.CENTER_VERTICAL
            }
            for (col in 0..2) {
                val side = col - 1
                val up = row - 1
                val b = PadMoveButton(this).apply {
                    tag = "$PAD_TAG.$row.$col"
                    contentDescription = getString(R.string.racetrack_pad_same)
                }
                b.setOnClickListener { tapPad(side, up) }
                b.setOnTouchListener { v, ev ->
                    val button = v as PadMoveButton
                    val inside = ev.x >= 0f && ev.y >= 0f && ev.x <= v.width && ev.y <= v.height
                    when (ev.actionMasked) {
                        MotionEvent.ACTION_DOWN -> {
                            val move = button.option?.move
                            if (button.isEnabled && move != null) {
                                button.isPressed = true
                                showPadPreview(move)
                            }
                            true
                        }
                        MotionEvent.ACTION_MOVE -> {
                            val move = button.option?.move
                            if (!inside) {
                                button.isPressed = false
                                cancelPadPreview()
                            } else if (button.isEnabled && move != null) {
                                button.isPressed = true
                                if (padPreview != move) showPadPreview(move)
                            }
                            true
                        }
                        MotionEvent.ACTION_UP -> {
                            val click = inside && button.isEnabled
                            button.isPressed = false
                            cancelPadPreview()
                            if (click) button.performClick()
                            true
                        }
                        MotionEvent.ACTION_CANCEL -> {
                            button.isPressed = false
                            cancelPadPreview()
                            true
                        }
                        else -> false
                    }
                }
                b.alpha = 1f
                val lp = LinearLayout.LayoutParams(0, Design.dp(this, rowDp), 1f)
                if (col > 0) lp.marginStart = Design.dp(this, 8)
                line.addView(b, lp)
                padButtons.add(b)
            }
            pad.addView(line, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                if (row > 0) topMargin = Design.dp(this@RacetrackActivity, gapDp)
            })
        }
        return pad
    }

    override fun stateShown(state: RacetrackState) {
        // The moves-left table Hard plays off: built on a background thread as soon as a race is
        // on the screen, never on the pen path.
        RacetrackDistances.preload(state.track)
        padPreview = null
        if (padButtons.isEmpty()) return
        val live = resultText(state) == null && !(owlMode && state.turn == 1)
        val options = Racetrack.padOptions(state, state.turn)
        val maxDx = options.maxOfOrNull { abs(it.vx).toFloat() } ?: 0f
        val maxDy = options.maxOfOrNull { abs(it.vy).toFloat() } ?: 0f
        // Only the 28 dp cap is fixed here: the per-button fit is worked out from the button's
        // real size when it draws (arrowEnds), so a race restored before layout gets the same
        // arrows as one where a move has just been played (there is no 88 dp fallback size).
        val scale = Design.dp(this, PadMoveButton.MAX_DP.toInt()).toFloat()
        padButtons.forEachIndexed { i, b ->
            val opt = options[i]
            b.option = opt
            b.cellScale = scale
            b.maxDx = maxDx
            b.maxDy = maxDy
            b.thickFrame = opt.sameAgain
            b.isEnabled = live && opt.move != null
            b.alpha = 1f
            b.contentDescription = padDescription(opt)
            b.invalidate()
        }
    }

    /** A move's words for a screen reader, e.g. "3 right, 1 up" / "3 rechts, 1 nach oben". */
    private fun padDescription(opt: PadOption): String {
        val parts = ArrayList<String>(2)
        if (opt.vx != 0) {
            parts.add(getString(
                R.string.racetrack_pad_count, abs(opt.vx),
                getString(if (opt.vx > 0) R.string.racetrack_pad_right else R.string.racetrack_pad_left),
            ))
        }
        if (opt.vy != 0) {
            parts.add(getString(
                R.string.racetrack_pad_count, abs(opt.vy),
                getString(if (opt.vy > 0) R.string.racetrack_pad_down else R.string.racetrack_pad_up),
            ))
        }
        return if (parts.isEmpty()) getString(R.string.racetrack_pad_none) else parts.joinToString(", ")
    }

    private fun showPadPreview(move: RacetrackMove) {
        padPreview = move
        board.invalidate()
    }

    private fun cancelPadPreview() {
        if (padPreview != null) {
            padPreview = null
            board.invalidate()
        }
    }

    override fun extraOverlay(canvas: Canvas, state: RacetrackState, paints: BoardPaints) {
        padPreview?.let { move -> RacetrackPainter.previewMove(canvas, state, move, paints) }
    }

    /** A pad button: the same move as drawing from the car to that dot. */
    private fun tapPad(side: Int, up: Int) {
        val s = currentGameState ?: return
        if (resultText(s) != null) return
        val car = s.car(s.turn)
        val tx = car.x + car.dx + side
        val ty = car.y + car.dy + up
        if (Racetrack.moves(s, s.turn).none { it.x == tx && it.y == ty }) return
        val from = Racetrack.point(s.area, car.x, car.y)
        val to = Racetrack.point(s.area, tx, ty)
        playLift(Stroke(listOf(InkPoint(from.x, from.y, 1f), InkPoint(to.x, to.y, 1f))))
    }

    internal val pickingForTest: Boolean get() = picking
    internal fun chooseForTest(trackText: String) = choose(trackText)
    internal fun trackPageForTest(): View? = trackPage
    internal fun openDrawForTest() = openDrawPage()

    companion object {
        const val PAGE_TAG = "racetrack.page"
        const val CARD_TAG = "racetrack.card"
        const val DRAW_TAG = "racetrack.drawOwn"
        const val PAD_TAG = "racetrack.pad"
        const val PAD_BUTTON_DP = 88
        /** The pad is three rows of three buttons. */
        const val PAD_ROWS = 3
        const val REQUEST_DRAW = 41

        private const val KEY_TRACK = "racetrackTrack"
        const val KEY_RULES_MOMENTUM_DONE = "racetrackRulesMomentum"
        private const val KEY_DRAWN = "racetrackDrawn"

        /** The nine pad buttons, row by row: the change of the last move (sideways, up or down). */
        val PAD_LABELS = listOf("↖", "↑", "↗", "←", "=", "→", "↙", "↓", "↘")

        /** A card's key for "draw your own": no track, opens the pen page. */
        const val DRAW_KEY = ""
    }
}

/**
 * One phone-pad button: the real move it makes drawn as an arrow from a small dot, with the
 * same cell scale on all nine so lengths compare. The middle "same again" button has the
 * thicker frame; an empty vector is drawn blank.
 */
class PadMoveButton(context: Context) : View(context) {

    var option: PadOption? = null
    /** The base per-dot scale (up to 28 dp); [arrowEnds] shrinks it to the real button size. */
    var cellScale: Float = 10f
    var maxDx: Float = 1f
    var maxDy: Float = 1f
    var thickFrame: Boolean = false

    private val d get() = resources.displayMetrics.density

    /** What the arrow of this button will be at this size: [tailX, tailY, tipX, tipY, scale]. */
    internal fun arrowEnds(w: Float, h: Float): FloatArray {
        val opt = option ?: return floatArrayOf(0f, 0f, 0f, 0f, 0f)
        val use = arrowScale(w, h, d, maxDx, maxDy, cellScale)
        val vx = opt.vx * use
        val vy = opt.vy * use
        val cx = w / 2f
        val cy = h / 2f
        return floatArrayOf(cx - vx / 2f, cy - vy / 2f, cx + vx / 2f, cy + vy / 2f, use)
    }

    companion object {
        /** Up to 28 dp per dot. */
        const val MAX_DP = 28f
        /** Keep 10 dp clear of the frame. */
        const val CLEAR_DP = 10f

        /**
         * One shared cell scale for all nine buttons: the base scale (up to 28 dp per dot),
         * shrunk together when the longest arrow would come nearer than 10 dp to the frame.
         */
        internal fun arrowScale(w: Float, h: Float, d: Float, maxDx: Float, maxDy: Float, base: Float): Float {
            val frameInset = 5.5f * d + d
            val inkR = 3f * d
            val safeX = w / 2f - frameInset - CLEAR_DP * d - inkR
            val safeY = h / 2f - frameInset - CLEAR_DP * d - inkR
            var s = base
            if (maxDx > 0f) s = minOf(s, 2f * safeX / maxDx)
            if (maxDy > 0f) s = minOf(s, 2f * safeY / maxDy)
            return maxOf(0f, s)
        }
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val ink = if (isEnabled) Color.BLACK else Color.rgb(0x66, 0x66, 0x66)
        val frame = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ink
            style = Paint.Style.STROKE
            strokeWidth = (if (thickFrame) 5.5f else 2.2f) * d
        }
        val inset = frame.strokeWidth / 2f + d
        canvas.drawRoundRect(RectF(inset, inset, w - inset, h - inset), 24f * d, 24f * d, frame)
        val opt = option ?: return
        if (opt.vx == 0 && opt.vy == 0) return
        val ends = arrowEnds(w, h)
        val use = ends[4]
        if (use <= 0f) return
        val vx = ends[2] - ends[0]
        val vy = ends[3] - ends[1]
        val len = hypot(vx, vy)
        if (len < 0.5f * d) return
        val angle = atan2(vy, vx)
        val tailX = ends[0]
        val tailY = ends[1]
        val tipX = ends[2]
        val tipY = ends[3]
        val head = min(10f * d, len * 0.42f)
        val baseX = tipX - cos(angle) * head
        val baseY = tipY - sin(angle) * head
        val shaft = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ink
            strokeWidth = 4f * d
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawLine(tailX, tailY, baseX, baseY, shaft)
        val half = head * 0.58f
        val px = -sin(angle) * half
        val py = cos(angle) * half
        val path = Path().apply {
            moveTo(tipX, tipY)
            lineTo(baseX + px, baseY + py)
            lineTo(baseX - px, baseY - py)
            close()
        }
        canvas.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink; style = Paint.Style.FILL })
        canvas.drawCircle(tailX, tailY, 3f * d, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink; style = Paint.Style.FILL })
    }
}

/** The small copy of a track on its choice card; a dashed loop for "draw your own". */
class TrackPreviewView(context: Context, private val track: Track?) : View(context) {

    private val paints by lazy { BoardPaints(resources.displayMetrics.density, Design.Art(context), context) }

    override fun onDraw(canvas: Canvas) {
        val area = Area(0f, 0f, width.toFloat(), height.toFloat())
        if (track != null) {
            RacetrackPainter.preview(canvas, track, area, paints)
            return
        }
        val d = resources.displayMetrics.density
        val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.GRAY
            style = Paint.Style.STROKE
            strokeWidth = 2.4f * d
            pathEffect = android.graphics.DashPathEffect(floatArrayOf(7f * d, 6f * d), 0f)
        }
        canvas.drawOval(
            RectF(area.left + area.width * 0.14f, area.top + area.height * 0.14f, area.right - area.width * 0.14f, area.bottom - area.height * 0.14f),
            pen,
        )
    }
}
