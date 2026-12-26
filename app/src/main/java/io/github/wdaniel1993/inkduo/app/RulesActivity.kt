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

/**
 * One-screen rules (design rule 6): a title, one picture and at most three sentences, then Start.
 */
class RulesActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val info = MenuActivity.find(intent.getStringExtra(EXTRA_GAME) ?: MenuActivity.all.first().id)

        val returning = intent.getBooleanExtra(EXTRA_RETURN, false)
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Design.dp(this@RulesActivity, Design.MARGIN_DP), Design.dp(this@RulesActivity, 24), Design.dp(this@RulesActivity, Design.MARGIN_DP), Design.dp(this@RulesActivity, Design.MARGIN_DP))
        }
        column.addView(
            Design.header(this, getString(info.title), onBack = { finish() }, onHelp = null),
            LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = Design.dp(this@RulesActivity, Design.GAP_DP) },
        )

        val picture = RulesView(this, info.id)
        column.addView(picture, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))

        val rules = Design.text(this, 27f, 500).apply {
            text = getString(info.rules)
            gravity = Gravity.START
            setPadding(Design.dp(this@RulesActivity, 12), Design.dp(this@RulesActivity, 20), Design.dp(this@RulesActivity, 12), Design.dp(this@RulesActivity, 24))
        }
        column.addView(rules, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        val start = Ui.primaryButton(this, getString(if (returning) R.string.button_ok else R.string.button_start)) {
            if (!returning) startActivity(Intent(this, info.activity))
            finish()
        }
        if (info.id == DotsAndBoxesCodec.gameId) {
            val quick = Ui.button(this, getString(R.string.button_quick)) {
                startActivity(
                    Intent(this, info.activity).putExtra(DotsAndBoxesActivity.EXTRA_QUICK, true),
                )
                finish()
            }
            column.addView(
                Ui.buttonRow(this, start, quick),
                LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT),
            )
        } else {
            column.addView(start, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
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

/** The single rules picture of each game, drawn with a handful of lines and circles. */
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
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        style = Paint.Style.FILL
    }
    private val faint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.GRAY
        style = Paint.Style.STROKE
        strokeWidth = 1f * density
        alpha = 110
    }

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
        }
    }

    private fun drawSquiggle(canvas: Canvas, w: Float, h: Float) {
        val path = android.graphics.Path()
        path.moveTo(w * 0.12f, h * 0.45f)
        path.cubicTo(w * 0.3f, h * 0.2f, w * 0.45f, h * 0.7f, w * 0.6f, h * 0.42f)
        path.cubicTo(w * 0.7f, h * 0.25f, w * 0.8f, h * 0.5f, w * 0.88f, h * 0.38f)
        canvas.drawPath(path, heavy)
        // the partner's additions: a tail and an eye
        canvas.drawLine(w * 0.88f, h * 0.38f, w * 0.96f, h * 0.52f, line)
        canvas.drawCircle(w * 0.72f, h * 0.38f, 4f * density, fill)
    }

    private fun drawTicTacToe(canvas: Canvas, w: Float, h: Float) {
        val size = minOf(w, h) * 0.6f
        val left = (w - size) / 2f
        val top = (h - size) / 2f
        for (i in 1..2) {
            val x = left + size * i / 3f
            val y = top + size * i / 3f
            canvas.drawLine(x, top, x, top + size, line)
            canvas.drawLine(left, y, left + size, y, line)
        }
        val cell = size / 3f
        // X in the top left cell, O in the middle
        canvas.drawLine(left + cell * 0.2f, top + cell * 0.2f, left + cell * 0.8f, top + cell * 0.8f, heavy)
        canvas.drawLine(left + cell * 0.8f, top + cell * 0.2f, left + cell * 0.2f, top + cell * 0.8f, heavy)
        canvas.drawCircle(left + cell * 1.5f, top + cell * 1.5f, cell * 0.3f, line)
    }

    private fun drawMonster(canvas: Canvas, w: Float, h: Float) {
        val left = w * 0.2f
        val right = w * 0.8f
        val top = h * 0.04f
        val bottom = h * 0.96f
        val cx = (left + right) / 2f
        // the whole creature across the three zones: head, body, legs — visible, not hidden
        canvas.drawCircle(cx, top + (bottom - top) * 0.17f, (right - left) * 0.16f, heavy)
        canvas.drawLine(left + (right - left) * 0.3f, top + (bottom - top) * 0.45f, left + (right - left) * 0.7f, top + (bottom - top) * 0.45f, heavy)
        canvas.drawLine(left + (right - left) * 0.35f, top + (bottom - top) * 0.6f, left + (right - left) * 0.3f, bottom, heavy)
        canvas.drawLine(left + (right - left) * 0.65f, top + (bottom - top) * 0.6f, left + (right - left) * 0.7f, bottom, heavy)
        // both folds at 1/3 and 2/3 of the page
        for (fold in 1 until MonsterGeometry.ZONES) {
            val y = MaskGeometry.foldRow(h.toInt(), fold).toFloat()
            canvas.drawLine(left, y, right, y, faint)
        }
        // the zone being drawn (the legs) is marked
        val zone = MonsterGeometry.zone(2, h)
        canvas.drawRect(2f * density, zone.top + 2f, w - 2f * density, zone.bottom - 2f, line)
    }

    private fun drawDotsAndBoxes(canvas: Canvas, w: Float, h: Float) {
        val span = minOf(w, h) * 0.6f
        val left = (w - span) / 2f
        val top = (h - span) / 2f
        val step = span / 3f
        for (row in 0..3) {
            for (col in 0..3) {
                canvas.drawCircle(left + col * step, top + row * step, 4f * density, fill)
            }
        }
        canvas.drawLine(left, top, left + step, top, heavy)
        canvas.drawLine(left + step, top, left + step, top + step, heavy)
        canvas.drawLine(left, top + step, left + step, top + step, heavy)
        canvas.drawLine(left, top, left, top + step, heavy)
        // A's hatch inside the claimed box
        canvas.save()
        canvas.clipRect(left, top, left + step, top + step)
        var x = left - step
        while (x < left + step) {
            canvas.drawLine(x, top + step, x + step, top, line)
            x += 14f * density
        }
        canvas.restore()
    }

    private fun drawSoccer(canvas: Canvas, w: Float, h: Float) {
        val pitch = minOf(w, h) * 0.7f
        val cols = 8
        val rows = 10
        val cell = pitch / rows
        val width = cell * cols
        val left = (w - width) / 2f
        val top = (h - cell * rows) / 2f
        for (x in 0..cols) canvas.drawLine(left + x * cell, top, left + x * cell, top + rows * cell, faint)
        for (y in 0..rows) canvas.drawLine(left, top + y * cell, left + width, top + y * cell, faint)
        canvas.drawRect(left, top, left + width, top + rows * cell, line)
        canvas.drawLine(left + width * 3 / 8f, top, left + width * 5 / 8f, top, heavy)
        canvas.drawLine(left + width * 3 / 8f, top + rows * cell, left + width * 5 / 8f, top + rows * cell, heavy)
        canvas.drawCircle(left + width / 2f, top + rows * cell / 2f, cell * 0.35f, heavy)
        canvas.drawLine(left + width / 2f, top + rows * cell / 2f, left + width * 5 / 8f, top + rows * cell * 4 / 10f, heavy)
    }
}
