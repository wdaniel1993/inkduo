package io.github.wdaniel1993.inkduo.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View
import io.github.wdaniel1993.inkduo.R

/**
 * One tool in the Bridge Builders tool bar: "Wood" with a short thick line, "Rope" with a short
 * thin line, "Eraser" with its word. The active tool is filled black like the menu tabs; the
 * others are paper-white with an ink outline. The whole row stays ink-only on e-ink.
 */
class BridgeToolButton(
    context: Context,
    private val kind: Kind,
    onPick: () -> Unit,
) : View(context) {
    enum class Kind { WOOD, ROPE, ERASER }

    private val density = resources.displayMetrics.density
    private val label: String = when (kind) {
        Kind.WOOD -> context.getString(R.string.bridge_material_wood)
        Kind.ROPE -> context.getString(R.string.bridge_material_rope)
        Kind.ERASER -> context.getString(R.string.button_eraser)
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Design.typeface(context, 600)
        textSize = 26f * context.resources.displayMetrics.scaledDensity
        textAlign = Paint.Align.LEFT
    }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = Design.dp(context, 3).toFloat() }

    var active: Boolean = false
        set(value) { field = value; invalidate() }

    init {
        isClickable = true
        isFocusable = true
        contentDescription = label
        stateListAnimator = null
        elevation = 0f
        setOnClickListener { onPick() }
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val r = h / 2f
        val ink = if (active) Design.PAPER else Design.INK
        if (active) {
            fillPaint.color = Design.INK
            canvas.drawRoundRect(0f, 0f, w, h, r, r, fillPaint)
        } else {
            fillPaint.color = Design.PAPER
            canvas.drawRoundRect(0f, 0f, w, h, r, r, fillPaint)
            strokePaint.color = Design.INK
            canvas.drawRoundRect(strokePaint.strokeWidth / 2f, strokePaint.strokeWidth / 2f, w - strokePaint.strokeWidth / 2f, h - strokePaint.strokeWidth / 2f, r, r, strokePaint)
        }
        textPaint.color = ink
        linePaint.color = ink
        val textW = textPaint.measureText(label)
        val lineW = if (kind == Kind.ERASER) 0f else Design.dp(context, 38).toFloat()
        val gap = if (kind == Kind.ERASER) 0f else Design.dp(context, 12).toFloat()
        val total = lineW + gap + textW
        var x = (w - total) / 2f
        val cy = h / 2f
        if (kind != Kind.ERASER) {
            linePaint.strokeWidth = (if (kind == Kind.WOOD) 7f else 2.2f) * density
            canvas.drawLine(x, cy, x + lineW, cy, linePaint)
            x += lineW + gap
        }
        val fm = textPaint.fontMetrics
        val baseline = cy - (fm.ascent + fm.descent) / 2f
        canvas.drawText(label, x, baseline, textPaint)
    }
}
