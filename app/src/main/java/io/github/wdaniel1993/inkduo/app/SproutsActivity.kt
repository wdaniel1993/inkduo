package io.github.wdaniel1993.inkduo.app

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.LinearLayout
import io.github.wdaniel1993.inkduo.R
import io.github.wdaniel1993.inkduo.app.boards.BoardPainter
import io.github.wdaniel1993.inkduo.app.boards.BoardPaints
import io.github.wdaniel1993.inkduo.app.boards.SproutsPainter
import io.github.wdaniel1993.inkduo.core.data.StateCodec
import io.github.wdaniel1993.inkduo.core.bot.Bot
import io.github.wdaniel1993.inkduo.core.bot.BotLevel
import io.github.wdaniel1993.inkduo.core.bot.SproutsBot
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.Game
import io.github.wdaniel1993.inkduo.core.ink.InkPoint
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import io.github.wdaniel1993.inkduo.games.sprouts.Sprouts
import io.github.wdaniel1993.inkduo.games.sprouts.SproutsCodec
import io.github.wdaniel1993.inkduo.games.sprouts.SproutsGame
import io.github.wdaniel1993.inkduo.games.sprouts.SproutsMove
import io.github.wdaniel1993.inkduo.games.sprouts.SproutsSearch
import io.github.wdaniel1993.inkduo.games.sprouts.SproutsState
import java.util.concurrent.Executors

/**
 * Sprouts (duel): draw a line from one dot to another (or back to the same dot), never crossing
 * or touching a line, itself or a dot. The app puts a new dot on every new line, so the game
 * grows; a dot takes three line ends and whoever draws the last line wins. The first page asks
 * how many dots the game starts with (3, 4 or 5; on a phone 3 or 4), and the search for "is a
 * line still left?" runs off the pen path.
 */
class SproutsActivity : BoardGameActivity<SproutsState, SproutsMove>() {

    override val gameId = SproutsCodec.gameId
    override val titleRes = R.string.title_sprouts
    override val game: Game<SproutsState, SproutsMove> = SproutsGame
    override val codec: StateCodec<SproutsState> = SproutsCodec
    override val painter: BoardPainter<SproutsState, SproutsMove> = SproutsPainter

    private val prefs by lazy { getSharedPreferences("inkduo", Context.MODE_PRIVATE) }

    private val narrow: Boolean get() = resources.displayMetrics.widthPixels / resources.displayMetrics.density < 680f

    /** The dot count of the game about to start (or restored). */
    private var chosen: Int = Sprouts.DEFAULT_DOTS

    /** True while the dot-count page is up: no game exists and the pen stays off. */
    private var picking = true
    override val setupUp: Boolean get() = picking

    private var dotsPage: View? = null
    private val countButtons = ArrayList<View>()
    internal val countButtonsForTest: List<View> get() = countButtons

    /** The dot counts this screen offers: 3, 4 and 5 on the tablet; 3 and 4 on a phone. */
    internal val offeredCounts: List<Int> get() = if (narrow) Sprouts.PHONE_DOT_COUNTS else Sprouts.DOT_COUNTS

    private val main: Handler by lazy { Handler(Looper.getMainLooper()) }
    private val search = Executors.newSingleThreadExecutor { r -> Thread(r, "inkduo-sprouts").apply { isDaemon = true } }
    private var searchToken = 0
    private var searched: SproutsState? = null
    private var searchPendingForTest = false
    internal val searchPending: Boolean get() = searchPendingForTest

    override fun onCreate(savedInstanceState: Bundle?) {
        chosen = prefs.getInt(KEY_DOTS, Sprouts.DEFAULT_DOTS)
        if (chosen !in offeredCounts) chosen = Sprouts.DEFAULT_DOTS
        super.onCreate(savedInstanceState)
        buildDotsPage()
    }

    override fun onDestroy() {
        searchToken++
        search.shutdownNow()
        super.onDestroy()
    }

    // ---------- the dot-count page ----------

    private fun buildDotsPage() {
        val root = findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as ViewGroup
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Design.PAPER)
            setPadding(
                Design.dp(this@SproutsActivity, Design.MARGIN_DP), Design.dp(this@SproutsActivity, 24),
                Design.dp(this@SproutsActivity, Design.MARGIN_DP), Design.dp(this@SproutsActivity, Design.GAP_DP),
            )
            tag = PAGE_TAG
        }
        page.addView(
            Design.header(this, getString(titleRes), onBack = { finish() }, onHelp = null),
            LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT),
        )
        page.addView(
            Design.text(this, 34f, 600).apply {
                text = getString(R.string.sprouts_choose_dots)
                gravity = Gravity.CENTER
            },
            LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = Design.dp(this@SproutsActivity, 4) },
        )
        val counts = offeredCounts
        val grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        var row = 0
        while (row < counts.size) {
            val line = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                isBaselineAligned = false
            }
            for (col in 0..1) {
                val count = counts.getOrNull(row + col)
                val lp = LinearLayout.LayoutParams(0, MATCH_PARENT, 1f)
                if (col > 0) lp.marginStart = Design.dp(this@SproutsActivity, Design.GAP_DP / 2)
                if (count == null) line.addView(View(this), lp) else line.addView(countCard(count), lp)
            }
            grid.addView(line, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f).apply {
                if (row > 0) topMargin = Design.dp(this@SproutsActivity, Design.GAP_DP / 2)
            })
            row += 2
        }
        page.addView(grid, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f).apply { topMargin = Design.dp(this@SproutsActivity, Design.GAP_DP / 2) })
        // Above the game screen and below the choice page (the root stack is game, this page,
        // choice page): the dot page only shows once the choice page is done with.
        root.addView(page, 1, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        dotsPage = page
    }

    private fun countCard(count: Int): View {
        val view = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = Design.rounded(this@SproutsActivity)
            setPadding(
                Design.dp(this@SproutsActivity, 16), Design.dp(this@SproutsActivity, 12),
                Design.dp(this@SproutsActivity, 16), Design.dp(this@SproutsActivity, 12),
            )
            isClickable = true
            tag = "$CARD_TAG.$count"
            contentDescription = getString(R.string.sprouts_dots_n, count)
            setOnClickListener { choose(count) }
        }
        view.addView(DotsPreviewView(this, count), LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        view.addView(
            FitLabel(this, 31f, 600).apply {
                text = getString(R.string.sprouts_dots_n, count)
                gravity = Gravity.CENTER
                maxLines = 1
            },
            LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = Design.dp(this@SproutsActivity, 8) },
        )
        countButtons.add(view)
        return view
    }

    private fun choose(count: Int) {
        chosen = count
        prefs.edit().putInt(KEY_DOTS, count).apply()
        picking = false
        dotsPage?.visibility = View.GONE
        begin()
    }

    /** The choice page's New game: the new game needs a dot count again, so its page comes up. */
    override fun freshFromPage() {
        picking = true
        dotsPage?.visibility = View.VISIBLE
    }

    // ---------- the game ----------

    override fun newState(area: Area): SproutsState = Sprouts.start(area, chosen)

    /** A saved game comes back with its own dot count (the choice page's Continue, keep-playing). */
    override fun validRestored(state: SproutsState): Boolean {
        chosen = state.startCount
        picking = false
        dotsPage?.visibility = View.GONE
        return true
    }

    override fun stateArea(state: SproutsState): Area = state.area

    override fun fitState(state: SproutsState, target: Area): SproutsState = Sprouts.rescale(state, target)

    override fun rematch(state: SproutsState): SproutsState = Sprouts.rematch(state)

    override fun turn(state: SproutsState): Int = state.turn

    // ---------- Owl: two levels (Hard does not beat Medium clearly, see SproutsBot) ----------

    private val bot = SproutsBot()

    override val botLevels: List<BotLevel> get() = listOf(BotLevel.EASY, BotLevel.MEDIUM)

    override fun botFor(level: BotLevel): Bot<SproutsState, SproutsMove> = bot

    /** Owl's move is the line the search found: its own route from dot to dot. */
    override fun botStroke(state: SproutsState, move: SproutsMove): Stroke =
        Stroke(move.points.map { p -> InkPoint(p.x, p.y, 1f) })

    override fun instruction(state: SproutsState): String = getString(R.string.how_sprouts)

    override fun resultText(state: SproutsState): String? =
        if (state.over) getString(R.string.result_win, nameOf(1 - state.turn)) else null

    /**
     * Whether a line is still left is decided by [SproutsSearch] on a background thread (never on
     * the pen path): when the search finds none, the game is marked over and its result shown.
     */
    override fun stateShown(state: SproutsState) {
        // A hint belongs to the position it was found for: a new position takes it away.
        if (state !== hintState) {
            hintDots = emptyList()
            hintState = null
            hintToken++
        }
        if (state.over || state == searched) return
        searched = state
        val token = ++searchToken
        searchPendingForTest = true
        search.execute {
            val result = runCatching { SproutsSearch.anyMove(state) }
            main.post {
                if (token != searchToken) return@post
                searchPendingForTest = false
                if (currentGameState != state) {
                    // The search answered for a position that is gone (Change opponent, a new game):
                    // let the position be searched again if it ever comes back.
                    if (searched == state) searched = null
                    return@post
                }
                if (!result.getOrDefault(true)) finishHere(Sprouts.finish(state))
                else if (result.isFailure && searched == state) searched = null
            }
        }
    }

    // ---------- "Show a move" ----------

    /** The dots of the last "Show a move" hint, drawn over the board; empty while there is none. */
    private var hintDots: List<Int> = emptyList()
    private var hintState: SproutsState? = null
    private var hintToken = 0
    internal val hintDotsForTest: List<Int> get() = hintDots
    internal var hintPendingForTest = false

    override fun menuExtras(): List<Pair<String, () -> Unit>> =
        listOf(getString(R.string.menu_show_move) to { showMove() })

    /**
     * "Show a move": the background search looks for one line that is still possible and rings its
     * two dots over the board (the same dot once for a loop). The pen is never blocked: the answer
     * comes a moment later and the board is redrawn.
     */
    private fun showMove() {
        val state = currentGameState ?: return
        if (state.over) return
        val token = ++hintToken
        hintPendingForTest = true
        search.execute {
            val move = runCatching { SproutsSearch.hintMove(state) }.getOrNull()
            main.post {
                if (token != hintToken) return@post
                hintPendingForTest = false
                if (currentGameState != state) return@post
                hintState = state
                hintDots = move?.let { m -> if (m.a == m.b) listOf(m.a) else listOf(m.a, m.b) } ?: emptyList()
                updateScreen()
            }
        }
    }

    override fun extraOverlay(canvas: Canvas, state: SproutsState, paints: BoardPaints) {
        if (hintState === state && hintDots.isNotEmpty()) SproutsPainter.hint(canvas, state, hintDots, paints)
    }

    internal val pickingForTest: Boolean get() = picking
    internal fun chooseForTest(count: Int) = choose(count)
    internal fun dotsPageForTest(): View? = dotsPage
    internal val chosenForTest: Int get() = chosen
    /** The header menu's own items, as the screen offers them (label to action). */
    internal fun menuExtrasForTest(): List<Pair<String, () -> Unit>> = menuExtras()

    companion object {
        const val PAGE_TAG = "sprouts.page"
        const val CARD_TAG = "sprouts.count"
        private const val KEY_DOTS = "sproutsDots"
    }
}

/** The start dots of a game as a preview on the dot-count page. */
class DotsPreviewView(context: Context, private val count: Int) : View(context) {

    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Design.INK
        style = Paint.Style.FILL
    }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Design.INK
        style = Paint.Style.STROKE
        strokeWidth = 2.4f * resources.displayMetrics.density
        strokeCap = Paint.Cap.ROUND
    }

    override fun onDraw(canvas: Canvas) {
        val side = minOf(width, height).toFloat()
        val left = (width - side) / 2f
        val top = (height - side) / 2f
        val area = Area(left, top, left + side, top + side)
        val dots = SproutsPainter.startDots(area, count)
        val r = maxOf(4f * resources.displayMetrics.density, side * 0.022f)
        // The dots alone: the lines come from the players.
        for (d in dots) canvas.drawCircle(d.x, d.y, r, dotPaint)
    }
}
