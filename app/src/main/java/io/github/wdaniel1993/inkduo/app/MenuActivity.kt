package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import io.github.wdaniel1993.inkduo.R
import io.github.wdaniel1993.inkduo.core.data.Store
import io.github.wdaniel1993.inkduo.games.dotsandboxes.DotsAndBoxesCodec
import io.github.wdaniel1993.inkduo.games.papersoccer.PaperSoccerCodec
import io.github.wdaniel1993.inkduo.games.sim.SimCodec
import io.github.wdaniel1993.inkduo.games.tictactoe.TicTacToeCodec
import io.github.wdaniel1993.inkduo.games.ultimate.UltimateCodec

/**
 * The start screen (docs/design): no scrolling. Two large tabs, "Duel" and "Together", each with
 * its five games plus the Gallery card, and "Keep playing" when a game is saved.
 */
class MenuActivity : Activity() {

    enum class Group { DUEL, TOGETHER }

    private lateinit var grid: GridLayout
    private val tabViews = ArrayList<android.widget.TextView>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Design.dp(this@MenuActivity, Design.MARGIN_DP), Design.dp(this@MenuActivity, 24), Design.dp(this@MenuActivity, Design.MARGIN_DP), Design.dp(this@MenuActivity, Design.GAP_DP))
        }
        root.addView(brandRow(), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        val saved = savedGame()
        if (saved != null) {
            root.addView(
                keepPlaying(saved),
                LinearLayout.LayoutParams(MATCH_PARENT, Design.dp(this, 120)).apply { topMargin = Design.dp(this@MenuActivity, Design.GAP_DP) },
            )
        }

        // The two tabs are the groups themselves: the active one is black, the other outlined.
        val tabRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for (g in Group.entries) {
            val label = getString(if (g == Group.DUEL) R.string.tag_duel else R.string.tag_together)
            val tab = Design.text(this, 27f, 600).apply {
                text = label
                gravity = Gravity.CENTER
                setOnClickListener { selectTab(g) }
            }
            tabViews.add(tab)
            val params = LinearLayout.LayoutParams(0, Design.dp(this, 76), 1f)
            if (tabViews.size > 1) params.marginStart = Design.dp(this, Design.GAP_DP)
            tabRow.addView(tab, params)
        }
        root.addView(tabRow, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = Design.dp(this@MenuActivity, Design.GAP_DP) })

        grid = GridLayout(this).apply {
            columnCount = 2
            rowCount = 3
        }
        root.addView(grid, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f).apply { topMargin = Design.dp(this@MenuActivity, Design.GAP_DP / 2) })

        setContentView(root)
        insetScreen(root)
        selectTab(Group.DUEL)
    }

    private fun brandRow(): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = Design.text(this, 72f, 700).apply {
            text = getString(R.string.app_name_lower)
            letterSpacing = -0.02f
        }
        row.addView(title, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        for (player in 0..1) {
            val token = ImageView(this)
            token.setImageResource(if (player == 0) R.drawable.token_fox else R.drawable.token_owl)
            row.addView(token, LinearLayout.LayoutParams(Design.dp(this, 92), Design.dp(this, 92)))
        }
        return row
    }

    /** The first saved session of a game, or null when nothing is waiting to be continued. */
    private fun savedGame(): GameInfo? {
        val store = Store(this)
        for (game in all) {
            val keys = if (game.id == DotsAndBoxesActivity.GAME_ID) listOf("dotsAndBoxes-6", "dotsAndBoxes-4") else listOf(game.id)
            if (keys.any { store.loadSession(it) != null }) return game
        }
        return null
    }

    private fun keepPlaying(game: GameInfo): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = Design.rounded(this@MenuActivity, fill = Design.INK, stroke = Design.INK)
            setPadding(Design.dp(this@MenuActivity, 24), 0, Design.dp(this@MenuActivity, 32), 0)
            setOnClickListener { open(game) }
        }
        val token = ImageView(this).apply { setImageResource(R.drawable.token_fox) }
        card.addView(token, LinearLayout.LayoutParams(Design.dp(this, 80), Design.dp(this, 80)))
        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        column.addView(Design.text(this, 32f, 600, Design.PAPER).apply { text = getString(R.string.keep_playing) })
        column.addView(Design.text(this, 23f, 500, Design.PAPER).apply { text = keepPlayingLine(game) })
        val columnParams = LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f)
        columnParams.marginStart = Design.dp(this, 24)
        card.addView(column, columnParams)
        card.addView(Design.text(this, 38f, 600, Design.PAPER).apply { text = "→" })
        return card
    }

    private fun selectTab(g: Group) {
        for ((index, tab) in tabViews.withIndex()) {
            val active = Group.entries[index] == g
            tab.background = Design.rounded(this, fill = if (active) Design.INK else Design.PAPER, radiusDp = 32)
            tab.setTextColor(if (active) Design.PAPER else Design.INK)
        }
        fillGrid(g)
    }

    /** Six cards in three rows of two: five games of the tab and the Gallery; no scrolling. */
    private fun fillGrid(g: Group) {
        grid.removeAllViews()
        val cards = gamesIn(g).map { gameCard(it) } + galleryCard()
        val gap = Design.dp(this, Design.GAP_DP) / 2
        cards.forEachIndexed { index, card ->
            val params = GridLayout.LayoutParams(
                GridLayout.spec(index / 2, 1f),
                GridLayout.spec(index % 2, 1f),
            )
            params.setMargins(gap, gap, gap, gap)
            params.width = 0
            params.height = 0
            grid.addView(card, params)
        }
    }

    private fun gameCard(game: GameInfo): View =
        card(getString(game.title), getString(tagOf(game.group)), game.title) { open(game) }

    private fun galleryCard(): View =
        card(getString(R.string.title_gallery), getString(R.string.tag_gallery), R.string.title_gallery, dashed = true) {
            startActivity(Intent(this, GalleryActivity::class.java))
        }

    /** "Dots and Boxes, Fox to move" when the saved state knows whose turn it is; else the title. */
    private fun keepPlayingLine(game: GameInfo): String {
        val title = getString(game.title)
        val store = Store(this)
        val turn: Int? = when (game.id) {
            "ticTacToe" -> store.loadSession("ticTacToe")?.let { s -> runCatching { TicTacToeCodec.decode(s.state).turn }.getOrNull() }
            "ultimate" -> store.loadSession("ultimate")?.let { s -> runCatching { UltimateCodec.decode(s.state).turn }.getOrNull() }
            "sim" -> store.loadSession("sim")?.let { s -> runCatching { SimCodec.decode(s.state).turn }.getOrNull() }
            "paperSoccer" -> store.loadSession("paperSoccer")?.let { s -> runCatching { PaperSoccerCodec.decode(s.state).turn }.getOrNull() }
            "dotsAndBoxes" -> listOf("dotsAndBoxes-6", "dotsAndBoxes-4").firstNotNullOfOrNull { key ->
                store.loadSession(key)?.let { s -> runCatching { DotsAndBoxesCodec.decode(s.state).turn }.getOrNull() }
            }
            else -> null
        }
        return if (turn != null) getString(R.string.keep_playing_turn, title, Ui.playerName(this, turn)) else title
    }

    private fun tagOf(group: Group): Int = if (group == Group.DUEL) R.string.tag_duel else R.string.tag_together

    private fun card(title: String, tag: String, artTag: Int, dashed: Boolean = false, onClick: () -> Unit): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = Design.rounded(this@MenuActivity, dashed = dashed)
            setPadding(Design.dp(this@MenuActivity, 28), Design.dp(this@MenuActivity, 16), Design.dp(this@MenuActivity, 28), Design.dp(this@MenuActivity, 22))
            isClickable = true
            setOnClickListener { onClick() }
        }
        val art = MenuArtView(this)
        art.tag = artTag
        card.addView(art, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        val footer = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.BOTTOM }
        footer.addView(Design.text(this, 31f, 600).apply { text = title }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        footer.addView(Design.text(this, 21f, 500).apply { text = tag })
        card.addView(footer, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        return card
    }

    private fun open(game: GameInfo) {
        startActivity(Intent(this, game.activity))
    }

    private fun gamesIn(g: Group): List<GameInfo> = all.filter { it.group == g }

    /** One entry per game: title, rules text, the activity that plays it and its menu tab. */
    data class GameInfo(val id: String, val title: Int, val rules: Int, val activity: Class<*>, val group: Group)

    companion object {
        val all: List<GameInfo> = listOf(
            GameInfo("ticTacToe", R.string.title_tictactoe, R.string.rules_tictactoe, TicTacToeActivity::class.java, Group.DUEL),
            GameInfo("ultimate", R.string.title_ultimate, R.string.rules_ultimate, UltimateActivity::class.java, Group.DUEL),
            GameInfo("dotsAndBoxes", R.string.title_dotsandboxes, R.string.rules_dotsandboxes, DotsAndBoxesActivity::class.java, Group.DUEL),
            GameInfo("paperSoccer", R.string.title_papersoccer, R.string.rules_papersoccer, PaperSoccerActivity::class.java, Group.DUEL),
            GameInfo("sim", R.string.title_sim, R.string.rules_sim, SimActivity::class.java, Group.DUEL),
            GameInfo("squiggle", R.string.title_squiggle, R.string.rules_squiggle, SquiggleActivity::class.java, Group.TOGETHER),
            GameInfo("foldedMonster", R.string.title_monster, R.string.rules_monster, MonsterActivity::class.java, Group.TOGETHER),
            GameInfo("twoHalves", R.string.title_twohalves, R.string.rules_twohalves, TwoHalvesActivity::class.java, Group.TOGETHER),
            GameInfo("blindPortrait", R.string.title_blindportrait, R.string.rules_blindportrait, BlindPortraitActivity::class.java, Group.TOGETHER),
            GameInfo("oneLineEach", R.string.title_onelineeach, R.string.rules_onelineeach, OneLineEachActivity::class.java, Group.TOGETHER),
        )

        fun find(id: String): GameInfo = all.first { it.id == id }
    }
}

/**
 * The small drawing on each menu card: a few strokes with a watercolour wash behind, one picture
 * per game. Kept simple so the menu stays a still page and cheap to redraw.
 */
class MenuArtView(context: Context) : View(context) {

    var tag: Int = 0

    private val art = Design.Art(context)
    private val density = resources.displayMetrics.density
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Design.INK
        style = Paint.Style.STROKE
        strokeWidth = 2.4f * density
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val thick = Paint(line).apply { strokeWidth = 5f * density }
    private val thin = Paint(line).apply { strokeWidth = 1.6f * density }
    private val dash = Paint(line).apply {
        pathEffect = android.graphics.DashPathEffect(floatArrayOf(3f * density, 2.5f * density), 0f)
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Design.INK
        style = Paint.Style.FILL
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(Color.WHITE)
        val w = width.toFloat()
        val h = height.toFloat()
        val s = minOf(w, h)
        val cx = w / 2f
        val cy = h / 2f
        when (tag) {
            R.string.title_tictactoe -> ticTacToe(canvas, cx, cy, s)
            R.string.title_ultimate -> ultimate(canvas, cx, cy, s)
            R.string.title_dotsandboxes -> dotsAndBoxes(canvas, cx, cy, s)
            R.string.title_papersoccer -> soccer(canvas, cx, cy, s)
            R.string.title_sim -> sim(canvas, cx, cy, s)
            R.string.title_squiggle -> squiggle(canvas, cx, cy, s)
            R.string.title_monster -> monster(canvas, cx, cy, s)
            R.string.title_twohalves -> twoHalves(canvas, cx, cy, s)
            R.string.title_blindportrait -> blindPortrait(canvas, cx, cy, s)
            R.string.title_onelineeach -> oneLineEach(canvas, cx, cy, s)
            R.string.title_gallery -> gallery(canvas, cx, cy, s)
            else -> Unit
        }
    }

    private fun wash(canvas: Canvas, res: Int, cx: Float, cy: Float, rx: Float, ry: Float) {
        art.wash(canvas, res, RectF(cx - rx, cy - ry, cx + rx, cy + ry))
    }

    private fun ticTacToe(canvas: Canvas, cx: Float, cy: Float, s: Float) {
        wash(canvas, art.sun(1), cx, cy, s * 0.44f, s * 0.36f)
        val g = s * 0.72f
        val x0 = cx - g / 2
        val y0 = cy - g / 2
        canvas.drawLine(cx - g / 6, y0, cx - g / 6, y0 + g, line)
        canvas.drawLine(cx + g / 6, y0, cx + g / 6, y0 + g, line)
        canvas.drawLine(x0, cy - g / 6, x0 + g, cy - g / 6, line)
        canvas.drawLine(x0, cy + g / 6, x0 + g, cy + g / 6, line)
        val c = g / 6
        val p = c * 0.45f
        canvas.drawLine(x0 + p, y0 + p, x0 + 2 * c - p, y0 + 2 * c - p, line)
        canvas.drawLine(x0 + 2 * c - p, y0 + p, x0 + p, y0 + 2 * c - p, line)
        canvas.drawCircle(cx, y0 + 3 * c, c * 0.42f, line)
    }

    private fun ultimate(canvas: Canvas, cx: Float, cy: Float, s: Float) {
        wash(canvas, art.playerWash(1, 1), cx - s * 0.18f, cy - s * 0.14f, s * 0.3f, s * 0.26f)
        val g = s * 0.76f
        val x0 = cx - g / 2
        val y0 = cy - g / 2
        for (i in 1..2) {
            canvas.drawLine(x0 + g * i / 3f, y0, x0 + g * i / 3f, y0 + g, line)
            canvas.drawLine(x0, y0 + g * i / 3f, x0 + g, y0 + g * i / 3f, line)
        }
        val cell = g / 3f
        val fx = x0 + cell * 2
        val fy = y0 + cell * 2
        canvas.drawRect(fx, fy, fx + cell, fy + cell, thick)
        canvas.drawLine(fx + cell * 0.2f, fy + cell * 0.2f, fx + cell * 0.8f, fy + cell * 0.8f, line)
        canvas.drawLine(fx + cell * 0.8f, fy + cell * 0.2f, fx + cell * 0.2f, fy + cell * 0.8f, line)
    }

    private fun dotsAndBoxes(canvas: Canvas, cx: Float, cy: Float, s: Float) {
        wash(canvas, art.playerWash(0, 0), cx - s * 0.16f, cy - s * 0.14f, s * 0.2f, s * 0.18f)
        wash(canvas, art.playerWash(1, 1), cx + s * 0.14f, cy + s * 0.12f, s * 0.2f, s * 0.18f)
        val g = s * 0.66f
        val x0 = cx - g / 2
        val y0 = cy - g / 2
        val step = g / 2
        for (i in 0..2) for (j in 0..2) canvas.drawCircle(x0 + i * step, y0 + j * step, 4.5f * density, fill)
        canvas.drawLine(x0, y0, x0 + step, y0, line)
        canvas.drawLine(x0, y0, x0, y0 + step, dash)
        canvas.drawLine(x0 + step, y0 + step, x0 + 2 * step, y0 + step, dash)
        canvas.drawLine(x0 + 2 * step, y0 + step, x0 + 2 * step, y0 + 2 * step, line)
    }

    private fun soccer(canvas: Canvas, cx: Float, cy: Float, s: Float) {
        val half = s * 0.4f
        wash(canvas, art.leaf(0), cx, cy, s * 0.46f, s * 0.34f)
        canvas.drawRect(cx - half, cy - half * 0.8f, cx + half, cy + half * 0.8f, line)
        val path = Path().apply {
            moveTo(cx - half * 0.7f, cy + half * 0.3f)
            lineTo(cx - half * 0.2f, cy - half * 0.2f)
            lineTo(cx + half * 0.1f, cy + half * 0.3f)
            lineTo(cx + half * 0.5f, cy - half * 0.4f)
        }
        canvas.drawPath(path, line)
        canvas.drawCircle(cx + half * 0.5f, cy - half * 0.4f, 6f * density, line)
    }

    private fun sim(canvas: Canvas, cx: Float, cy: Float, s: Float) {
        wash(canvas, art.sun(0), cx, cy, s * 0.36f, s * 0.34f)
        val r = s * 0.36f
        val pts = (0 until 6).map {
            val a = Math.toRadians(-90.0 + it * 60.0)
            Pair(cx + r * kotlin.math.cos(a).toFloat(), cy + r * kotlin.math.sin(a).toFloat())
        }
        for (i in pts.indices) {
            val a = pts[i]
            val b = pts[(i + 1) % 6]
            canvas.drawLine(a.first, a.second, b.first, b.second, line)
        }
        canvas.drawLine(pts[0].first, pts[0].second, pts[2].first, pts[2].second, dash)
        canvas.drawLine(pts[0].first, pts[0].second, pts[4].first, pts[4].second, dash)
        for (p in pts) canvas.drawCircle(p.first, p.second, 4.5f * density, fill)
    }

    private fun squiggle(canvas: Canvas, cx: Float, cy: Float, s: Float) {
        wash(canvas, art.sun(2), cx, cy, s * 0.44f, s * 0.3f)
        val path = Path().apply {
            moveTo(cx - s * 0.36f, cy + s * 0.2f)
            cubicTo(cx - s * 0.2f, cy - s * 0.4f, cx - s * 0.05f, cy - s * 0.2f, cx, cy)
            cubicTo(cx + s * 0.1f, cy + s * 0.24f, cx + s * 0.12f, cy - s * 0.34f, cx + s * 0.34f, cy - s * 0.12f)
        }
        canvas.drawPath(path, line)
    }

    private fun monster(canvas: Canvas, cx: Float, cy: Float, s: Float) {
        wash(canvas, art.leaf(1), cx, cy, s * 0.4f, s * 0.34f)
        val r = s * 0.22f
        canvas.drawCircle(cx, cy - r * 0.7f, r, line)
        canvas.drawArc(RectF(cx - r * 1.2f, cy - r * 0.3f, cx + r * 1.2f, cy + r * 1.6f), 180f, 180f, false, line)
        canvas.drawLine(cx - s * 0.4f, cy - r * 0.9f, cx + s * 0.4f, cy - r * 0.9f, dash)
    }

    private fun twoHalves(canvas: Canvas, cx: Float, cy: Float, s: Float) {
        wash(canvas, art.sun(0), cx - s * 0.2f, cy, s * 0.24f, s * 0.3f)
        wash(canvas, art.playerWash(1, 2), cx + s * 0.2f, cy, s * 0.24f, s * 0.3f)
        val half = s * 0.36f
        canvas.drawRect(cx - half, cy - half * 0.8f, cx + half, cy + half * 0.8f, line)
        canvas.drawLine(cx, cy - half * 0.8f, cx, cy + half * 0.8f, dash)
        canvas.drawLine(cx - half * 0.6f, cy + half * 0.3f, cx - half * 0.15f, cy - half * 0.3f, line)
    }

    private fun blindPortrait(canvas: Canvas, cx: Float, cy: Float, s: Float) {
        wash(canvas, art.sun(1), cx - s * 0.2f, cy, s * 0.2f, s * 0.24f)
        wash(canvas, art.playerWash(1, 0), cx + s * 0.2f, cy, s * 0.2f, s * 0.24f)
        val half = s * 0.36f
        canvas.drawRect(cx - half, cy - half * 0.8f, cx - half * 0.08f, cy + half * 0.8f, thin)
        canvas.drawRect(cx + half * 0.08f, cy - half * 0.8f, cx + half, cy + half * 0.8f, thin)
        canvas.drawCircle(cx - half * 0.54f, cy - half * 0.1f, half * 0.3f, line)
        canvas.drawCircle(cx + half * 0.54f, cy - half * 0.1f, half * 0.3f, line)
    }

    private fun oneLineEach(canvas: Canvas, cx: Float, cy: Float, s: Float) {
        wash(canvas, art.leaf(2), cx, cy, s * 0.4f, s * 0.3f)
        canvas.drawLine(cx - s * 0.3f, cy + s * 0.1f, cx - s * 0.1f, cy - s * 0.2f, line)
        canvas.drawLine(cx - s * 0.1f, cy - s * 0.2f, cx + s * 0.1f, cy + s * 0.16f, dash)
        canvas.drawLine(cx + s * 0.1f, cy + s * 0.16f, cx + s * 0.3f, cy - s * 0.08f, line)
    }

    private fun gallery(canvas: Canvas, cx: Float, cy: Float, s: Float) {
        wash(canvas, art.sun(1), cx - s * 0.14f, cy - s * 0.04f, s * 0.2f, s * 0.22f)
        wash(canvas, art.playerWash(1, 2), cx + s * 0.16f, cy + s * 0.06f, s * 0.2f, s * 0.22f)
        canvas.drawRect(cx - s * 0.36f, cy - s * 0.3f, cx - s * 0.04f, cy + s * 0.22f, thin)
        canvas.drawRect(cx + s * 0.04f, cy - s * 0.22f, cx + s * 0.36f, cy + s * 0.3f, thin)
        canvas.drawLine(cx - s * 0.28f, cy + s * 0.06f, cx - s * 0.14f, cy - s * 0.16f, line)
    }
}
