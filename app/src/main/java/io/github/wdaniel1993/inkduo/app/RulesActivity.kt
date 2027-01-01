package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.TextView
import io.github.wdaniel1993.inkduo.R
import io.github.wdaniel1993.inkduo.core.ink.MaskGeometry
import io.github.wdaniel1993.inkduo.games.dotsandboxes.DotsAndBoxesCodec
import io.github.wdaniel1993.inkduo.games.foldedmonster.MonsterGeometry
import io.github.wdaniel1993.inkduo.games.sinkfleet.SinkFleetGeometry

/**
 * One-screen rules (design rule 6): a title, one picture and at most three sentences, then Start.
 */
class RulesActivity : InkActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val info = MenuActivity.find(intent.getStringExtra(EXTRA_GAME) ?: MenuActivity.all.first().id)

        val returning = intent.getBooleanExtra(EXTRA_RETURN, false)
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Design.dp(this@RulesActivity, Design.MARGIN_DP), Design.dp(this@RulesActivity, Design.MARGIN_DP), Design.dp(this@RulesActivity, Design.MARGIN_DP), Design.dp(this@RulesActivity, Design.MARGIN_DP))
        }
        column.addView(
            Design.header(this, getString(info.title), onBack = { finish() }, onHelp = null),
            LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = Design.dp(this@RulesActivity, Design.GAP_DP) },
        )

        val picture = RulesView(this, info.id)
        column.addView(picture, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))

        val rules = Design.text(this, 27f, 500).apply {
            text = getString(info.rules, Ui.playerName(this@RulesActivity, 0), Ui.playerName(this@RulesActivity, 1))
            gravity = Gravity.START
            setPadding(Design.dp(this@RulesActivity, 12), Design.dp(this@RulesActivity, 20), Design.dp(this@RulesActivity, 12), Design.dp(this@RulesActivity, 24))
        }
        column.addView(rules, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        val start = Ui.primaryButton(this, getString(if (returning) R.string.button_ok else R.string.button_start)) {
            if (!returning) startActivity(Intent(this, info.activity))
            finish()
        }
        column.addView(start, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        if (info.id == DotsAndBoxesCodec.gameId) {
            val quick = Ui.button(this, getString(R.string.button_quick)) {
                startActivity(
                    Intent(this, info.activity).putExtra(DotsAndBoxesActivity.EXTRA_QUICK, true),
                )
                finish()
            }
            column.addView(
                quick,
                LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = Design.dp(this@RulesActivity, Design.GAP_DP) },
            )
        }

        setContentView(column)
        insetScreen(column)
    }

    companion object {
        const val EXTRA_GAME = "game"

        /** Opened from a running game ("?" or the first open): OK just returns to it. */
        const val EXTRA_RETURN = "returnToGame"
    }
}

/** Growing Map rules picture: the two places' geometry for a map area of cw x ch at (left, top). */
internal class GrowingMapPlaces(val s: Float, val houseX: Float, val houseY: Float, val treeX: Float, val treeY: Float) {
    /** Radius of a place's number circle. */
    val badgeR: Float get() = s * 0.38f
    val badge1X: Float get() = houseX + s * 0.8f + s * 0.35f + badgeR
    val badge1Y: Float get() = houseY + s * 0.55f
    val badge1Right: Float get() = badge1X + badgeR
    val badge2X: Float get() = treeX + s * 0.36f + s * 0.35f + badgeR
    val badge2Y: Float get() = treeY - s * 0.15f
    val badge2Left: Float get() = badge2X - badgeR
    val badge2Right: Float get() = badge2X + badgeR
    val canopyLeft: Float get() = treeX - s * 0.36f
}

/**
 * The place sizes and positions are in s units (not a fraction of the width): the badge beside the
 * house needs 1.91 s to its right and the tree's canopy starts 0.36 s left of the trunk, so the two
 * places sit 2.7 s apart and s is capped by the width — at phone aspect (cw ≈ 1.35 ch) the map
 * area is short and wide enough to shrink s instead of overlapping.
 */
internal fun growingMapPlaces(left: Float, cw: Float, top: Float, ch: Float): GrowingMapPlaces {
    val s = minOf(ch * 0.22f, cw * 0.15f)
    val houseX = left + cw * 0.18f
    return GrowingMapPlaces(s, houseX, top + ch * 0.34f, houseX + s * 2.7f, top + ch * 0.50f)
}

/** The single rules picture of each game: a few lines, circles and a wash where it means something. */
class RulesView : View {

    private val gameId: String

    /** The rules screen passes the game; the (Context, AttributeSet) form only satisfies the tools. */
    constructor(context: Context, gameId: String) : super(context) {
        this.gameId = gameId
    }

    @Suppress("unused")
    constructor(context: Context, attrs: android.util.AttributeSet?) : super(context, attrs) {
        this.gameId = ""
    }

    private val density = resources.displayMetrics.density
    private val art = Design.Art(context)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
    }
    private val heavy = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        style = Paint.Style.STROKE
        strokeWidth = 6f * density
        strokeCap = Paint.Cap.ROUND
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; style = Paint.Style.FILL }
    private val faint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.GRAY
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
        alpha = 130
    }
    private val dash = Paint(heavy).apply { pathEffect = android.graphics.DashPathEffect(floatArrayOf(12f, 10f), 0f) }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(Color.WHITE)
        val w = width.toFloat()
        val h = height.toFloat()
        when (gameId) {
            "squiggle" -> drawSquiggle(canvas, w, h)
            "ticTacToe" -> drawTicTacToe(canvas, w, h)
            "foldedMonster" -> drawMonster(canvas, w, h)
            "dotsAndBoxes" -> drawDotsAndBoxes(canvas, w, h)
            "paperSoccer" -> drawSoccer(canvas, w, h)
            "ultimate" -> drawUltimate(canvas, w, h)
            "sim" -> drawSim(canvas, w, h)
            "twoHalves" -> drawTwoHalves(canvas, w, h)
            "blindPortrait" -> drawBlindPortrait(canvas, w, h)
            "oneLineEach" -> drawOneLineEach(canvas, w, h)
            "whatIsIt" -> drawWhatIsIt(canvas, w, h)
            "bridgeBuilders2" -> drawBridge(canvas, w, h)
            "racetrack" -> drawRacetrack(canvas, w, h)
            "sprouts" -> drawSprouts(canvas, w, h)
            "growingMap" -> drawGrowingMap(canvas, w, h)
            "sinkFleet" -> drawSinkFleet(canvas, w, h)
        }
    }

    /**
     * Sink the Fleet: the big other sea above your small own sea, exactly as the game lays them
     * out. On the big sea a sunk Owl ship (dashed outline) with Fox's solid crosses and hit dots
     * and one miss; on the small own sea Fox's ships (solid) with Owl's dashed crosses.
     */
    private fun drawSinkFleet(canvas: Canvas, w: Float, h: Float) {
        val seas = SinkFleetGeometry.seas(io.github.wdaniel1993.inkduo.core.game.Area(0f, 0f, w, h))
        if (seas.big.width <= 0f) return
        val big = seas.big
        val bs = SinkFleetGeometry.cellSize(big)
        val pen = Paint(line).apply { strokeCap = Paint.Cap.ROUND }
        val foxPen = Paint(pen).apply { strokeWidth = (bs * 0.07f).coerceAtLeast(1.6f * density) }
        val owlPen = Paint(foxPen).apply {
            pathEffect = android.graphics.DashPathEffect(floatArrayOf(bs * 0.26f, bs * 0.20f), 0f)
        }
        fun sea(area: io.github.wdaniel1993.inkduo.core.game.Area, bold: Boolean) {
            val size = SinkFleetGeometry.cellSize(area)
            val grid = Paint(line).apply { strokeWidth = (if (bold) 1.2f else 0.9f) * density }
            val frame = Paint(line).apply { strokeWidth = (if (bold) 3f else 2f) * density }
            for (i in 1 until SinkFleetGeometry.GRID) {
                canvas.drawLine(area.left + i * size, area.top, area.left + i * size, area.bottom, grid)
                canvas.drawLine(area.left, area.top + i * size, area.right, area.top + i * size, grid)
            }
            canvas.drawRect(area.left, area.top, area.right, area.bottom, frame)
        }
        fun cross(area: io.github.wdaniel1993.inkduo.core.game.Area, cell: Int, p: Paint, hit: Boolean) {
            val size = SinkFleetGeometry.cellSize(area)
            val r = SinkFleetGeometry.cellRect(area, cell)
            val inset = size * 0.26f
            canvas.drawLine(r.left + inset, r.top + inset, r.right - inset, r.bottom - inset, p)
            canvas.drawLine(r.right - inset, r.top + inset, r.left + inset, r.bottom - inset, p)
            if (hit) canvas.drawCircle((r.left + r.right) / 2f, (r.top + r.bottom) / 2f, size * 0.15f, fill)
        }
        fun ship(area: io.github.wdaniel1993.inkduo.core.game.Area, cells: List<Int>, p: Paint) {
            val size = SinkFleetGeometry.cellSize(area)
            val rows = cells.map { it / SinkFleetGeometry.GRID }
            val cols = cells.map { it % SinkFleetGeometry.GRID }
            val inset = size * 0.16f
            val rect = android.graphics.RectF(
                area.left + cols.min() * size + inset,
                area.top + rows.min() * size + inset,
                area.left + (cols.max() + 1) * size - inset,
                area.top + (rows.max() + 1) * size - inset,
            )
            canvas.drawRoundRect(rect, size * 0.24f, size * 0.24f, p)
        }
        val small = seas.small
        sea(big, bold = true)
        // The other sea: a miss at row 1 col 4, and a sunk two-cell ship at row 4 cols 2..3 (Fox's solid crosses, black hit dots, Owl's dashed outline).
        val sunk = listOf(4 * SinkFleetGeometry.GRID + 2, 4 * SinkFleetGeometry.GRID + 3)
        ship(big, sunk, owlPen)
        for (c in sunk) cross(big, c, foxPen, hit = true)
        cross(big, 1 * SinkFleetGeometry.GRID + 4, foxPen, hit = false)
        if (small.width > 0f) {
            sea(small, bold = false)
            // Your own sea: two Fox ships (solid) and Owl's dashed shots — one hit, one miss.
            ship(small, listOf(0, 1, 2, 3), foxPen)
            ship(small, listOf(6 * SinkFleetGeometry.GRID + 5, 6 * SinkFleetGeometry.GRID + 6), foxPen)
            cross(small, 1, owlPen, hit = true)
            cross(small, 3 * SinkFleetGeometry.GRID + 3, owlPen, hit = false)
        }
    }

    /** Sprouts: Fox's solid line with its new dot, Owl's dashed line and loop — only the dot with three ends is black. */
    private fun drawSprouts(canvas: Canvas, w: Float, h: Float) {
        val r = minOf(w, h) * 0.05f
        val a = android.graphics.PointF(w * 0.30f, h * 0.68f)
        val b = android.graphics.PointF(w * 0.74f, h * 0.62f)
        val c = android.graphics.PointF(w * 0.52f, h * 0.24f)
        val mid = android.graphics.PointF(w * 0.51f, h * 0.80f)
        // A line from the left dot to the right one, a new dot on it.
        canvas.drawPath(
            android.graphics.Path().apply {
                moveTo(a.x, a.y)
                cubicTo(w * 0.40f, h * 0.86f, w * 0.62f, h * 0.86f, b.x, b.y)
            },
            line,
        )
        // Owl's dashed line back to the top dot, then a loop at the top dot: three ends, so it is full.
        canvas.drawPath(
            android.graphics.Path().apply {
                moveTo(c.x, c.y)
                cubicTo(w * 0.76f, h * 0.30f, w * 0.74f, h * 0.44f, b.x, b.y)
            },
            dash,
        )
        canvas.drawPath(
            android.graphics.Path().apply {
                moveTo(c.x, c.y)
                cubicTo(w * 0.38f, h * 0.10f, w * 0.60f, h * 0.06f, c.x, c.y)
            },
            dash,
        )
        // One end and two ends: open rings. Three ends: filled black.
        for (p in listOf(a, b, mid)) {
            canvas.drawCircle(p.x, p.y, r, paperFill)
            canvas.drawCircle(p.x, p.y, r, line)
        }
        canvas.drawCircle(c.x, c.y, r, fill)
    }

    private val paperFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.FILL }

    /**
     * Racetrack: a straight and one corner with the move dots of both cars. The solid car moves
     * 1, 2, 3 dots along the straight and then shorter steps (2+1, 1+2, 1) round the corner; the
     * dashed car moves 1, 2, 3, 4, 5 dots and leaves the road, marked with a cross. Every move
     * changes the last one by at most one dot in each direction.
     */
    private fun drawRacetrack(canvas: Canvas, w: Float, h: Float) {
        val band = minOf(w * 0.14f, h * 0.20f)
        val left = w * 0.10f
        val right = w * 0.86f
        val top = h * 0.18f
        val bottom = h * 0.84f
        val innerX = right - band
        val innerY = top + band
        val road = android.graphics.Path().apply {
            moveTo(left, top)
            lineTo(right, top)
            lineTo(right, bottom)
            lineTo(innerX, bottom)
            lineTo(innerX, innerY)
            lineTo(left, innerY)
            close()
        }
        canvas.drawPath(road, heavy)
        // The start line across the straight.
        val startX = left + (right - left) * 0.10f
        canvas.drawLine(startX, top, startX, innerY, heavy)
        // The direction arrow on the straight, pointing the way the lap runs.
        directionArrow(canvas, left + (right - left) * 0.20f, top + band * 0.50f, band * 1.07f, band * 0.36f)

        val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; style = Paint.Style.FILL }
        fun mark(x: Float, y: Float, r: Float) { canvas.drawCircle(x, y, r, dot) }

        // Solid car: speeds (1,0), (2,0), (3,0), (2,1), (1,2), (0,1) -> 1,2,3 then shorter round.
        val solidVectors = listOf(1 to 0, 2 to 0, 3 to 0, 2 to 1, 1 to 2, 0 to 1)
        val verticalX = right - band * 0.50f
        val maxU = (verticalX - (left + (right - left) * 0.16f)) / 9f
        val u = minOf(maxU, band * 0.30f)
        var sx = verticalX - 9f * u
        var sy = top + band * 0.68f
        canvas.drawCircle(sx, sy, band * 0.13f, fill)
        for ((vx, vy) in solidVectors) {
            val nx = sx + vx * u
            val ny = sy + vy * u
            canvas.drawLine(sx, sy, nx, ny, heavy)
            mark(nx, ny, band * 0.085f)
            sx = nx
            sy = ny
        }

        // Dashed car: speeds (1,0), (2,0), (3,0), (4,0), (5,0); the last two steps are past the
        // road edge. The cross marks where it left the road.
        val dStart = w * 0.50f
        val du = (w * 0.95f - dStart) / 15f
        val dy = top + band * 0.30f
        var dx = dStart
        val dashedPen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            style = Paint.Style.STROKE
            strokeWidth = 2.4f * density
            strokeCap = Paint.Cap.ROUND
            pathEffect = android.graphics.DashPathEffect(floatArrayOf(8f * density, 7f * density), 0f)
        }
        canvas.drawCircle(dx, dy, band * 0.13f, dashedPen)
        for (v in listOf(1, 2, 3, 4, 5)) {
            val nx = dx + v * du
            canvas.drawLine(dx, dy, nx, dy, dashedPen)
            mark(nx, dy, band * 0.085f)
            dx = nx
        }
        val cross = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            style = Paint.Style.STROKE
            strokeWidth = 3.0f * density
            strokeCap = Paint.Cap.ROUND
        }
        val cr = band * 0.13f
        canvas.drawLine(dx - cr, dy - cr, dx + cr, dy + cr, cross)
        canvas.drawLine(dx - cr, dy + cr, dx + cr, dy - cr, cross)
    }

    /** A solid arrow pointing right: a shaft and a filled head. */
    private fun directionArrow(canvas: Canvas, cx: Float, cy: Float, length: Float, head: Float) {
        val tip = cx + length / 2f
        val base = tip - head
        canvas.drawLine(cx - length / 2f, cy, base, cy, heavy)
        val half = head * 0.62f
        canvas.drawPath(
            android.graphics.Path().apply {
                moveTo(tip, cy)
                lineTo(base, cy - half)
                lineTo(base, cy + half)
                close()
            },
            fill,
        )
    }

    /** Bridge Builders: two solid cliffs, grid dots and anchors, a braced road across the gap. */
    private fun drawBridge(canvas: Canvas, w: Float, h: Float) {
        val left = w * 0.22f
        val right = w * 0.78f
        val road = h * 0.40f
        val mid = h * 0.56f
        val floor = h * 0.74f
        val cliffFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(0xEA, 0xEA, 0xEA); style = Paint.Style.FILL }
        // Two solid cliffs: ground on top and the rock face down past the valley floor.
        canvas.drawRect(left - w * 0.16f, road, left, floor + h * 0.06f, cliffFill)
        canvas.drawRect(right, road, right + w * 0.16f, floor + h * 0.06f, cliffFill)
        canvas.drawLine(left - w * 0.16f, road, left, road, heavy)
        canvas.drawLine(left, road, left, floor + h * 0.06f, heavy)
        canvas.drawLine(right + w * 0.16f, road, right, road, heavy)
        canvas.drawLine(right, road, right, floor + h * 0.06f, heavy)
        // Grid dots (hollow) and the cliff anchors (solid) at road height and one step down.
        val j1 = left + (right - left) * 0.25f
        val j2 = right - (right - left) * 0.25f
        for (x in listOf(j1, (left + right) / 2f, j2)) for (y in listOf(road, mid)) canvas.drawCircle(x, y, 5f * density, line)
        for (y in listOf(road, mid)) {
            canvas.drawCircle(left, y, 8f * density, fill)
            canvas.drawCircle(right, y, 8f * density, fill)
        }
        // Wood: the road from dot to dot and a brace on each cliff (thick and heavy).
        canvas.drawLine(left, road, j1, road, heavy)
        canvas.drawLine(j1, road, j2, road, heavy)
        canvas.drawLine(j2, road, right, road, heavy)
        // Slim wooden towers on the cliffs, with rope (clearly thinner than wood) hanging the road.
        val rope = Paint(heavy).apply { strokeWidth = 2.6f * density }
        val towerTop = h * 0.17f
        for ((tx, jx) in listOf(left to j1, right to j2)) {
            canvas.drawLine(tx, road, tx, towerTop, heavy)
            canvas.drawCircle(tx, towerTop, 7f * density, fill)
            canvas.drawLine(tx, towerTop, jx, road, rope)
            canvas.drawCircle(jx, road, 6f * density, fill)
        }
    }

    private fun wash(canvas: Canvas, res: Int, left: Float, top: Float, right: Float, bottom: Float) {
        art.wash(canvas, res, android.graphics.RectF(left, top, right, bottom))
    }

    /** What Is It?: a small drawing with a big question mark. */
    private fun drawWhatIsIt(canvas: Canvas, w: Float, h: Float) {
        val size = minOf(w, h) * 0.62f
        val cx = w / 2f
        val cy = h * 0.5f
        val left = cx - size * 0.44f
        val top = cy - size * 0.28f
        val bw = size * 0.54f
        val bh = size * 0.56f
        wash(canvas, art.playerWash(0, 1), left - size * 0.03f, top - size * 0.03f, left + bw + size * 0.03f, top + bh + size * 0.03f)
        canvas.drawRect(left, top, left + bw, top + bh, heavy)
        // A small doodle inside the picture: a sun, a hill and a wavy line.
        canvas.drawCircle(left + bw * 0.74f, top + bh * 0.26f, bh * 0.10f, fill)
        canvas.drawLine(left + bw * 0.12f, top + bh * 0.78f, left + bw * 0.44f, top + bh * 0.42f, heavy)
        canvas.drawLine(left + bw * 0.44f, top + bh * 0.42f, left + bw * 0.86f, top + bh * 0.80f, heavy)
        canvas.drawLine(left + bw * 0.12f, top + bh * 0.84f, left + bw * 0.86f, top + bh * 0.84f, line)
        // The question mark beside it, in the app font.
        val q = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Design.INK
            textSize = size * 0.62f
            typeface = Design.typeface(context, 700)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("?", left + bw + size * 0.20f, top + bh * 0.86f, q)
    }

    /** Squiggle: one long line with the sun wash as its reward. */
    private fun drawSquiggle(canvas: Canvas, w: Float, h: Float) {
        wash(canvas, art.sun(0), w * 0.1f, h * 0.18f, w * 0.92f, h * 0.62f)
        val path = android.graphics.Path()
        path.moveTo(w * 0.12f, h * 0.45f)
        path.cubicTo(w * 0.3f, h * 0.2f, w * 0.45f, h * 0.7f, w * 0.6f, h * 0.42f)
        path.cubicTo(w * 0.7f, h * 0.25f, w * 0.8f, h * 0.5f, w * 0.88f, h * 0.38f)
        canvas.drawPath(path, heavy)
        canvas.drawLine(w * 0.88f, h * 0.38f, w * 0.96f, h * 0.52f, line)
        canvas.drawCircle(w * 0.72f, h * 0.38f, 4f * density, fill)
    }

    /** Tic Tac Toe: an X in its cell and an O in its cell, each on its owner's wash. */
    private fun drawTicTacToe(canvas: Canvas, w: Float, h: Float) {
        val size = minOf(w, h) * 0.62f
        val left = (w - size) / 2f
        val top = (h - size) / 2f
        val cell = size / 3f
        wash(canvas, art.playerFill(0, 0), left, top, left + cell, top + cell)
        wash(canvas, art.playerFill(1, 1), left + cell, top + cell, left + 2 * cell, top + 2 * cell)
        for (i in 1..2) {
            val x = left + cell * i
            val y = top + cell * i
            canvas.drawLine(x, top, x, top + size, line)
            canvas.drawLine(left, y, left + size, y, line)
        }
        canvas.drawLine(left + cell * 0.22f, top + cell * 0.22f, left + cell * 0.78f, top + cell * 0.78f, heavy)
        canvas.drawLine(left + cell * 0.78f, top + cell * 0.22f, left + cell * 0.22f, top + cell * 0.78f, heavy)
        wash(canvas, 0, 0f, 0f, 0f, 0f)
        val o = android.graphics.RectF(left + cell * 1.2f, top + cell * 1.2f, left + cell * 1.8f, top + cell * 1.8f)
        canvas.drawOval(o, dash)
    }

    /** Folded Monster: the menu card's monster (340 x 156 design units), on its leaf wash. */
    private fun drawMonster(canvas: Canvas, w: Float, h: Float) {
        val k = minOf(w / 340f, h / 156f)
        val tx = (w - 340f * k) / 2f
        val ty = (h - 156f * k) / 2f
        fun X(x: Float) = tx + x * k
        fun Y(y: Float) = ty + y * k
        wash(canvas, art.leafFill(1), X(86f), Y(16f), X(254f), Y(148f))
        fun path(build: android.graphics.Path.() -> Unit): android.graphics.Path =
            android.graphics.Path().apply { build() }
        fun line(x0: Float, y0: Float, x1: Float, y1: Float, paint: Paint) = canvas.drawLine(X(x0), Y(y0), X(x1), Y(y1), paint)
        canvas.drawPath(path { moveTo(X(142f), Y(50f)); cubicTo(X(138f), Y(12f), X(202f), Y(12f), X(198f), Y(50f)) }, heavy)
        line(150f, 19f, 136f, 5f, heavy)
        line(190f, 19f, 204f, 5f, heavy)
        canvas.drawCircle(X(170f), Y(32f), 10f * k, fill)
        canvas.drawPath(
            path {
                moveTo(X(142f), Y(50f))
                cubicTo(X(116f), Y(66f), X(120f), Y(96f), X(140f), Y(104f))
                lineTo(X(200f), Y(104f))
                cubicTo(X(220f), Y(96f), X(224f), Y(66f), X(198f), Y(50f))
                moveTo(X(126f), Y(72f)); lineTo(X(94f), Y(58f))
                moveTo(X(214f), Y(72f)); lineTo(X(246f), Y(58f))
                moveTo(X(150f), Y(74f)); quadTo(X(170f), Y(92f), X(190f), Y(74f))
            },
            heavy,
        )
        line(148f, 104f, 148f, 138f, heavy); line(148f, 138f, 132f, 138f, heavy)
        line(170f, 104f, 170f, 138f, heavy); line(170f, 138f, 156f, 138f, heavy)
        line(192f, 104f, 192f, 138f, heavy); line(192f, 138f, 208f, 138f, heavy)
        val fold = Paint(faint).apply { pathEffect = android.graphics.DashPathEffect(floatArrayOf(6f * density, 5f * density), 0f) }
        line(56f, 52f, 284f, 52f, fold)
        line(56f, 104f, 284f, 104f, fold)
    }

    /** Dots and Boxes: dots, one box claimed by Fox (wash + hatch) and one by Owl (wash + dots). */
    private fun drawDotsAndBoxes(canvas: Canvas, w: Float, h: Float) {
        val span = minOf(w, h) * 0.62f
        val left = (w - span) / 2f
        val top = (h - span) / 2f
        val step = span / 3f
        wash(canvas, art.playerFill(0, 0), left, top, left + step, top + step)
        wash(canvas, art.playerFill(1, 2), left + step, top + step, left + 2 * step, top + 2 * step)
        for (row in 0..3) for (col in 0..3) canvas.drawCircle(left + col * step, top + row * step, 4f * density, fill)
        canvas.drawLine(left, top, left + step, top, heavy)
        canvas.drawLine(left + step, top, left + step, top + step, heavy)
        canvas.drawLine(left, top + step, left + step, top + step, heavy)
        canvas.drawLine(left, top, left, top + step, heavy)
        canvas.save()
        canvas.clipRect(left, top, left + step, top + step)
        var x = left - step
        while (x < left + step) {
            canvas.drawLine(x, top + step, x + step, top, line)
            x += 14f * density
        }
        canvas.restore()
        // Owl's box: a ring of dots
        canvas.save()
        canvas.clipRect(left + step, top + step, left + 2 * step, top + 2 * step)
        var yy = top + step + 10f * density
        while (yy < top + 2 * step) {
            var xx = left + step + 10f * density
            while (xx < left + 2 * step) {
                canvas.drawCircle(xx, yy, 2.4f * density, fill)
                xx += 16f * density
            }
            yy += 16f * density
        }
        canvas.restore()
    }

    /** Paper Soccer: the pitch, its outline, the goals and the ball, all on a green wash. */
    private fun drawSoccer(canvas: Canvas, w: Float, h: Float) {
        // White pitch with black grid dots, strong outline, dotted halfway line, a short real path
        // from dot to dot (solid, dashed, solid) ending at the ball, and the two goal boxes
        // outside with a narrow colour strip and face + caption on white beside them.
        val pad = PaperSoccerActivity.PAD_DP * density
        val cell = minOf(w * 0.60f / 8f, (h - 2f * pad) / 11.3f)
        val pitchW = cell * 8f
        val pitchH = cell * 10f
        val left = (w - pitchW) / 2f
        val top = (h - pitchH) / 2f
        val strong = Paint(heavy).apply { strokeWidth = 5f * density }
        val dots = Paint(fill)
        for (cx in 0..8) for (cy in 0..10) {
            canvas.drawCircle(left + cell * cx, top + cell * cy, cell * 0.09f, dots)
        }
        canvas.drawRect(left, top, left + pitchW, top + pitchH, strong)
        val halfway = Paint(line).apply {
            strokeWidth = 3f * density
            pathEffect = android.graphics.DashPathEffect(floatArrayOf(0.5f * density, 9f * density), 0f)
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawLine(left, top + pitchH / 2f, left + pitchW, top + pitchH / 2f, halfway)
        // A real short path from dot to dot: Fox solid, Owl dashed, Fox solid; the ball at its end.
        fun gx(c: Int) = left + cell * c
        fun gy(r: Int) = top + cell * r
        val solid = Paint(heavy).apply { strokeWidth = 4.2f * density }
        val dashed = Paint(heavy).apply {
            strokeWidth = 4.2f * density
            pathEffect = android.graphics.DashPathEffect(floatArrayOf(9f * density, 7f * density), 0f)
        }
        canvas.drawLine(gx(1), gy(7), gx(2), gy(7), solid)
        canvas.drawLine(gx(2), gy(7), gx(2), gy(5), dashed)
        canvas.drawLine(gx(2), gy(5), gx(3), gy(5), solid)
        // The two goal boxes outside the pitch (same look as the game).
        for (player in 0..1) {
            val topBox = player == 1
            val boxH = cell * PaperSoccerActivity.GOAL_BOX_CELLS
            val bx0 = left + pitchW / 2f - cell
            val bx1 = left + pitchW / 2f + cell
            val by0 = if (topBox) top - boxH else top + pitchH
            val by1 = by0 + boxH
            val white = Paint(fill).apply { color = android.graphics.Color.WHITE }
            canvas.drawRect(bx0, by0, bx1, by1, white)
            canvas.drawRect(bx0, by0, bx1, by1, Paint(strong).apply { strokeWidth = 2.6f * density })
            val stripH = boxH * 0.28f
            val sy0 = if (topBox) by1 - stripH - 1.5f * density else by0 + 1.5f * density
            wash(canvas, art.playerFill(player, if (topBox) 0 else 1), bx0 + 1.5f * density, sy0, bx1 - 1.5f * density, sy0 + stripH)
            val ctx = context
            val faceSize = boxH * 0.92f
            val spd = ctx.resources.displayMetrics.scaledDensity
            val floor = 21f * spd
            val label = ctx.getString(R.string.soccer_goal, Ui.playerName(ctx, player))
            val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.BLACK
                textSize = maxOf(floor, boxH * 0.60f)
                typeface = Design.typeface(ctx, 600)
            }
            val gap1 = cell * 0.30f
            val gap2 = cell * 0.18f
            val rightFaceLeft = bx1 + gap1
            val rightTextLeft = rightFaceLeft + faceSize + gap2
            val availRight = w - 4f * density - rightTextLeft
            val leftTextRight = bx0 - gap1 - faceSize - gap2
            val availLeft = leftTextRight - 4f * density
            text.textSize = floor
            val widthAtFloor = text.measureText(label)
            val fitsRight = widthAtFloor <= availRight
            val fitsLeft = widthAtFloor <= availLeft
            val useRight = if (fitsRight) true else if (fitsLeft) false else availRight >= availLeft
            val avail = maxOf(availRight, availLeft).coerceAtLeast(10f)
            val lowerBound = if (fitsRight || fitsLeft) floor else 12f * spd
            text.textSize = maxOf(floor, boxH * 0.60f)
            while (text.measureText(label) > avail && text.textSize > lowerBound) text.textSize = maxOf(lowerBound, text.textSize * 0.94f)
            val faceLeft = if (useRight) rightFaceLeft else bx0 - gap1 - faceSize
            val band = boxH + pad
            val gapPitch = 6f * density
            val regionTop = if (topBox) top - band else top + pitchH + gapPitch
            val regionBottom = if (topBox) top - gapPitch else top + pitchH + band
            val regionMid = (regionTop + regionBottom) / 2f
            val faceTop = regionMid - faceSize / 2f
            val face = ctx.getDrawable(if (player == 0) R.drawable.token_fox else R.drawable.token_owl)?.mutate()
            face?.setBounds(faceLeft.toInt(), faceTop.toInt(), (faceLeft + faceSize).toInt(), (faceTop + faceSize).toInt())
            face?.draw(canvas)
            val fm = text.fontMetrics
            val baseline = regionMid - (fm.ascent + fm.descent) / 2f
            if (useRight) {
                canvas.drawText(label, rightTextLeft, baseline, text)
            } else {
                text.textAlign = Paint.Align.RIGHT
                canvas.drawText(label, leftTextRight, baseline, text)
            }
        }
        // Ball at the end of the path: filled black dot in a white ring, on top of the line.
        val bx = gx(3)
        val by = gy(5)
        canvas.drawCircle(bx, by, cell * 0.34f, Paint(fill).apply { color = android.graphics.Color.WHITE })
        canvas.drawCircle(bx, by, cell * 0.34f, Paint(strong).apply { strokeWidth = 2.2f * density; style = Paint.Style.STROKE })
        canvas.drawCircle(bx, by, cell * 0.17f, Paint(fill))
    }

    /** Ultimate: three by three small boards, each with three by three cells; one won on a wash. */
    private fun drawUltimate(canvas: Canvas, w: Float, h: Float) {
        val size = minOf(w, h) * 0.62f
        val left = (w - size) / 2f
        val top = (h - size) / 2f
        val board = size / 3f
        // The middle board is Fox's: its wash and a big X in one cell.
        wash(canvas, art.playerFill(0, 1), left + board, top + board, left + 2 * board, top + 2 * board)
        canvas.drawRect(left, top, left + size, top + size, heavy)
        for (b in 0..8) {
            val bx = left + (b % 3) * board
            val by = top + (b / 3) * board
            val cell = board / 3f
            for (i in 1..2) {
                canvas.drawLine(bx + cell * i, by, bx + cell * i, by + board, line)
                canvas.drawLine(bx, by + cell * i, bx + board, by + cell * i, line)
            }
        }
        for (i in 1..2) {
            canvas.drawLine(left + board * i, top, left + board * i, top + size, heavy)
            canvas.drawLine(left, top + board * i, left + size, top + board * i, heavy)
        }
        // The framed board: the top-middle one, thick on all four sides.
        val fx = left + board
        val fy = top
        canvas.drawRect(fx + 3f * density, fy + 3f * density, fx + board - 3f * density, fy + board - 3f * density, Paint(heavy).apply { strokeWidth = 9f * density })
        val cell = board / 3f
        val cx = fx + cell * 1.5f
        val cy = fy + cell * 1.5f
        canvas.drawLine(cx - cell * 0.28f, cy - cell * 0.28f, cx + cell * 0.28f, cy + cell * 0.28f, heavy)
        canvas.drawLine(cx + cell * 0.28f, cy - cell * 0.28f, cx - cell * 0.28f, cy + cell * 0.28f, heavy)
    }

    /** Sim: six dots on a circle; Owl's own triangle is closed and washed (the loser). */
    private fun drawSim(canvas: Canvas, w: Float, h: Float) {
        val cx = w / 2f
        val cy = h / 2f
        val r = minOf(w, h) * 0.28f
        val pts = (0 until 6).map {
            val a = Math.toRadians(-90.0 + it * 60.0)
            Pair(cx + r * kotlin.math.cos(a).toFloat(), cy + r * kotlin.math.sin(a).toFloat())
        }
        val tri = android.graphics.Path().apply {
            moveTo(pts[0].first, pts[0].second)
            lineTo(pts[2].first, pts[2].second)
            lineTo(pts[4].first, pts[4].second)
            close()
        }
        val bounds = android.graphics.RectF()
        tri.computeBounds(bounds, true)
        canvas.save()
        canvas.clipPath(tri)
        wash(canvas, art.playerFill(1, 0), bounds.left, bounds.top, bounds.right, bounds.bottom)
        canvas.restore()
        canvas.drawLine(pts[0].first, pts[0].second, pts[1].first, pts[1].second, heavy)
        canvas.drawLine(pts[1].first, pts[1].second, pts[2].first, pts[2].second, heavy)
        canvas.drawPath(tri, dash)
        for (p in pts) canvas.drawCircle(p.first, p.second, 6f * density, fill)
    }

    /** Two Halves: one frame split by the seam; each half has the wash of the player drawing it. */
    private fun drawTwoHalves(canvas: Canvas, w: Float, h: Float) {
        val left = w * 0.16f
        val right = w * 0.84f
        val top = h * 0.2f
        val bottom = h * 0.8f
        val seam = w / 2f
        wash(canvas, art.playerFill(0, 1), left, top, seam, bottom)
        wash(canvas, art.playerFill(1, 0), seam, top, right, bottom)
        canvas.drawRect(left, top, right, bottom, heavy)
        canvas.drawLine(seam, top, seam, bottom, dash)
        canvas.drawLine(left + (seam - left) * 0.2f, bottom - 12f * density, seam, top + 24f * density, heavy)
        canvas.drawLine(seam, top + 24f * density, seam + (right - seam) * 0.7f, bottom - 12f * density, line)
    }

    /** Blind Portrait: two frames side by side with their washes; the faces were drawn blind. */
    private fun drawBlindPortrait(canvas: Canvas, w: Float, h: Float) {
        val top = h * 0.22f
        val bottom = h * 0.78f
        val gap = w * 0.04f
        val fw = (w * 0.68f - gap) / 2f
        val l1 = (w - fw * 2 - gap) / 2f
        val l2 = l1 + fw + gap
        wash(canvas, art.playerFill(0, 2), l1, top, l1 + fw, bottom)
        wash(canvas, art.playerFill(1, 1), l2, top, l2 + fw, bottom)
        canvas.drawRect(l1, top, l1 + fw, bottom, line)
        canvas.drawRect(l2, top, l2 + fw, bottom, line)
        canvas.drawCircle(l1 + fw / 2f, top + (bottom - top) * 0.35f, fw * 0.22f, heavy)
        canvas.drawCircle(l2 + fw / 2f, top + (bottom - top) * 0.35f, fw * 0.22f, heavy)
        canvas.drawLine(l1 + fw * 0.3f, bottom - 18f * density, l1 + fw * 0.7f, bottom - 18f * density, line)
        canvas.drawLine(l2 + fw * 0.3f, bottom - 18f * density, l2 + fw * 0.7f, bottom - 18f * density, line)
    }

    /** One Line Each: lines added one at a time, Fox solid, Owl dashed, on a leaf wash. */
    private fun drawOneLineEach(canvas: Canvas, w: Float, h: Float) {
        wash(canvas, art.leaf(2), w * 0.1f, h * 0.2f, w * 0.9f, h * 0.7f)
        canvas.drawLine(w * 0.18f, h * 0.62f, w * 0.38f, h * 0.36f, heavy)
        canvas.drawLine(w * 0.38f, h * 0.36f, w * 0.56f, h * 0.6f, heavy)
        canvas.drawLine(w * 0.56f, h * 0.6f, w * 0.82f, h * 0.42f, heavy)
    }

    /** Growing Map: the closed coast, two numbered places inside it and one rumour below the map. */
    private fun drawGrowingMap(canvas: Canvas, w: Float, h: Float) {
        val left = w * 0.08f
        val right = w * 0.92f
        val top = h * 0.08f
        val bottom = h * 0.62f
        val cw = right - left
        val ch = bottom - top
        // Fox's coast: one closed, hand-drawn line around the island.
        val coast = android.graphics.Path().apply {
            moveTo(left + cw * 0.14f, top + ch * 0.30f)
            cubicTo(left + cw * 0.24f, top - ch * 0.02f, left + cw * 0.60f, top - ch * 0.04f, left + cw * 0.74f, top + ch * 0.10f)
            cubicTo(right - cw * 0.02f, top + ch * 0.26f, right, top + ch * 0.70f, left + cw * 0.80f, bottom)
            cubicTo(left + cw * 0.52f, bottom + ch * 0.07f, left + cw * 0.20f, bottom, left + cw * 0.04f, top + ch * 0.62f)
            cubicTo(left - cw * 0.03f, top + ch * 0.44f, left + cw * 0.06f, top + ch * 0.38f, left + cw * 0.14f, top + ch * 0.30f)
            close()
        }
        canvas.drawPath(coast, heavy)

        // Place 1: a house. Place 2: a strange tree. Sizes and the gap between the two places are
        // measured in s, so the number badge beside the house never runs into the tree at any
        // picture aspect (it did at phone aspect, where the width is only 1.35 heights).
        val lay = growingMapPlaces(left, cw, top, ch)
        val s = lay.s
        val houseX = lay.houseX
        val houseY = lay.houseY
        canvas.drawLine(houseX, houseY + s * 0.4f, houseX + s * 0.4f, houseY, heavy)
        canvas.drawLine(houseX + s * 0.4f, houseY, houseX + s * 0.8f, houseY + s * 0.4f, heavy)
        canvas.drawLine(houseX, houseY + s * 0.4f, houseX, houseY + s, heavy)
        canvas.drawLine(houseX + s * 0.8f, houseY + s * 0.4f, houseX + s * 0.8f, houseY + s, heavy)
        canvas.drawLine(houseX, houseY + s, houseX + s * 0.8f, houseY + s, heavy)

        val treeX = lay.treeX
        val treeY = lay.treeY
        canvas.drawLine(treeX, treeY, treeX, treeY + s * 0.9f, heavy)
        canvas.drawCircle(treeX, treeY - s * 0.15f, s * 0.36f, heavy)
        canvas.drawLine(treeX - s * 0.12f, treeY + s * 0.15f, treeX - s * 0.32f, treeY - s * 0.02f, heavy)
        canvas.drawLine(treeX + s * 0.12f, treeY + s * 0.15f, treeX + s * 0.32f, treeY - s * 0.02f, heavy)

        // The numbers in their small white circles beside the two places, as on the map: a gap of
        // 0.35 diameters, never on the ink.
        val r = s * 0.38f
        numberBadge(canvas, "1", lay.badge1X, lay.badge1Y, r)
        numberBadge(canvas, "2", lay.badge2X, lay.badge2Y, r)

        // The rumour below the map: one handwritten line on the ruled strip.
        val stripTop = h * 0.74f
        val stripH = h * 0.17f
        canvas.drawLine(left, stripTop, right, stripTop, line)
        canvas.drawLine(left, stripTop + stripH, right, stripTop + stripH, line)
        val ink = Paint(heavy).apply { strokeWidth = 3.4f * density; strokeCap = Paint.Cap.ROUND }
        val startX = left + cw * 0.06f
        val letters = 18
        val step = cw * 0.52f / letters
        val base = stripTop + stripH * 0.64f
        val rumour = android.graphics.Path().apply {
            moveTo(startX, base)
            for (i in 0 until letters) {
                val x = startX + i * step
                val tall = if (i % 4 == 1 || i % 9 == 5) stripH * 0.48f else stripH * 0.22f
                cubicTo(x + step * 0.25f, base - tall, x + step * 0.55f, base - tall * 0.9f, x + step * 0.62f, base)
                cubicTo(x + step * 0.74f, base - tall * 0.35f, x + step * 0.86f, base - tall * 0.3f, x + step, base)
            }
        }
        canvas.drawPath(rumour, ink)
    }

    /** A small numbered circle in the app font: white disc, black ring, centred digit. */
    private fun numberBadge(canvas: Canvas, text: String, cx: Float, cy: Float, r: Float) {
        canvas.drawCircle(cx, cy, r, paperFill)
        canvas.drawCircle(cx, cy, r, Paint(line).apply { strokeWidth = 2.4f * density })
        val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Design.INK
            textSize = r * 1.35f
            typeface = Design.typeface(context, 600)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(text, cx, cy + label.textSize * 0.36f, label)
    }
}
