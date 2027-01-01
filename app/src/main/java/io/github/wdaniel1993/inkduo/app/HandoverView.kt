package io.github.wdaniel1993.inkduo.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import io.github.wdaniel1993.inkduo.R

/**
 * The shared "Pass the tablet to Owl" screen (docs/design handover): a full-page picture of the
 * next player on a watercolour wash, one large title, one line saying what to draw, one big
 * black button. The page covers the board, so the handover is clean even on e-ink, and the pen
 * stays paused until the button is tapped.
 */
class HandoverView(context: Context) : LinearLayout(context) {

    var onReady: (() -> Unit)? = null

    /** "Done by mistake": back to the previous player's drawing (until the next one is ready). */
    var onBack: (() -> Unit)? = null

    /** The game menu (Restart, Rules, Back to games) on the handover page too. */
    var onMenu: (() -> Unit)? = null

    private val tag: TextView = Design.text(context, 27f, 600, Design.PAPER).apply {
        background = Design.rounded(context, fill = Design.INK, stroke = Design.INK, radiusDp = 32)
        setPadding(Design.dp(context, 32), Design.dp(context, 14), Design.dp(context, 32), Design.dp(context, 14))
    }
    private val art = HandoverArtView(context)
    private val title: TextView = Design.text(context, 80f, 700).apply { gravity = Gravity.CENTER }
    private val line: TextView = Design.text(context, 34f, 500).apply {
        gravity = Gravity.CENTER
        setPadding(Design.dp(context, 24), Design.dp(context, 14), Design.dp(context, 24), Design.dp(context, 24))
    }
    private val ready: Button = Ui.primaryButton(context, context.getString(R.string.button_ready)) {
        onBack = null
        onReady?.invoke()
    }
    private val back: Button = Ui.button(context, context.getString(R.string.button_back_to_drawing)) {
        onBack?.invoke()
    }
    private val menuButton: Button = Design.circleButton(context, "≡") { onMenu?.invoke() }

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        setBackgroundColor(Color.WHITE)
        setPadding(Design.dp(context, Design.MARGIN_DP), Design.dp(context, 24), Design.dp(context, Design.MARGIN_DP), Design.dp(context, Design.MARGIN_DP))
        // The tag sits left, the menu button right: the handover covers the header, so the menu
        // has to be reachable here too.
        val topRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isBaselineAligned = false
        }
        topRow.addView(tag, LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
        topRow.addView(View(context), LayoutParams(0, 1, 1f))
        topRow.addView(menuButton, LayoutParams(Design.dp(context, 88), Design.dp(context, 88)))
        addView(topRow, LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        addView(art, LayoutParams(MATCH_PARENT, 0, 1f).apply { topMargin = Design.dp(context, 12) })
        addView(title, LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        addView(line, LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        addView(ready, LayoutParams(MATCH_PARENT, Design.dp(context, 120)).apply { topMargin = Design.dp(context, 16) })
        addView(back, LayoutParams(MATCH_PARENT, Design.dp(context, 92)).apply { topMargin = Design.dp(context, Design.GAP_DP) })
        back.visibility = GONE
        visibility = GONE
    }

    /** Single-string form (older callers): the first line is the title, the rest the line. */
    fun show(text: String) {
        val parts = text.split("\n", limit = 2)
        show(parts[0], parts.getOrElse(1) { "" }, -1, "")
    }

    /**
     * Shows the handover: [title] ("Pass it to Owl"), [line] ("Draw the body. No peeking!"),
     * the [player] whose picture is shown (0 Fox, 1 Owl, -1 sun wash) and an optional [tagName].
     */
    fun show(title: String, line: String, player: Int, tagName: String, back: Boolean = false) {
        this.title.text = title
        this.line.text = line
        this.line.visibility = if (line.isEmpty()) GONE else VISIBLE
        this.tag.text = tagName
        this.tag.visibility = if (tagName.isEmpty()) GONE else VISIBLE
        art.player = player
        art.invalidate()
        this.back.visibility = if (back) VISIBLE else GONE
        menuButton.visibility = if (onMenu != null) VISIBLE else GONE
        if (!back) onBack = null
        visibility = VISIBLE
    }

    fun hide() {
        onBack = null
        visibility = GONE
    }

    /** For the screen tests: what the page says while it is up (title, line). */
    internal fun readyButtonForTest(): Button = ready
    internal fun menuButtonForTest(): Button = menuButton
    internal fun titleTextForTest(): String = title.text.toString()
    internal fun lineTextForTest(): String = line.text.toString()
}

/** The big picture on the handover: the next player's animal over a watercolour wash. */
class HandoverArtView(context: Context) : View(context) {

    var player: Int = -1

    private val art = Design.Art(context)

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(Color.WHITE)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val washRes = when (player) {
            0 -> art.playerWash(0, 2)
            1 -> art.playerWash(1, 2)
            else -> art.sun(0)
        }
        val rx = minOf(w * 0.44f, h * 0.46f)
        val ry = minOf(h * 0.44f, w * 0.42f)
        // Owl's handover picture brings its own yellow wash; the token gets a blob behind it.
        if (player != 1) art.wash(canvas, washRes, RectF(w / 2f - rx, h / 2f - ry, w / 2f + rx, h / 2f + ry))
        if (player >= 0) {
            // The design's big picture: Fox is the token; Owl is the handover picture (branch and pencil).
            val drawable = context.resources
                .getDrawable(if (player == 0) R.drawable.token_fox else R.drawable.owl_handover, context.theme)
                .mutate()
            val aspect = drawable.intrinsicWidth.toFloat() / drawable.intrinsicHeight
            val maxW = w * 0.86f
            val maxH = h * 0.94f
            var dw = maxW
            var dh = dw / aspect
            if (dh > maxH) {
                dh = maxH
                dw = dh * aspect
            }
            val left = (w - dw) / 2f
            val top = (h - dh) / 2f
            drawable.setBounds(left.toInt(), top.toInt(), (left + dw).toInt(), (top + dh).toInt())
            drawable.draw(canvas)
        }
    }
}
