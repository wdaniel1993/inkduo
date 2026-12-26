package io.github.wdaniel1993.inkduo.app

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import io.github.wdaniel1993.inkduo.R
import io.github.wdaniel1993.inkduo.core.game.Area

/** Shared view helpers: one look across the app, and controls above the 12 mm touch floor. */
object Ui {

    /** 12 mm at a 320 dpi panel is about 76 dp; used as minimum for every button. */
    const val CONTROL_DP = 76

    fun dp(context: Context, value: Int): Int = (value * context.resources.displayMetrics.density).toInt()

    fun playerName(context: Context, player: Int): String =
        context.getString(if (player == 0) R.string.player_a else R.string.player_b)

    /**
     * The board rectangle for a grid game: [inset] px off every side so the outer dots or points
     * are fully visible and easy to reach with the pen, then the largest rectangle of the given
     * width/height [aspect] (square for Dots and Boxes, 8:10 for Paper Soccer so squares stay square).
     */
    fun boardArea(area: Area, aspect: Float, inset: Float): Area = area.inset(inset).fitAspect(aspect)

    /**
     * A still button: white with a black outline, no ripple and no shadow (design rule 4 and the
     * snappiness target: the panel must not redraw a pressed state or a shadow).
     */
    fun button(context: Context, label: CharSequence, onClick: () -> Unit): Button = Button(context).apply {
        text = label
        textSize = 16f
        isAllCaps = false
        gravity = Gravity.CENTER
        setTextColor(Color.BLACK)
        minHeight = dp(context, CONTROL_DP)
        minWidth = dp(context, CONTROL_DP)
        setPadding(dp(context, 8), 0, dp(context, 8), 0)
        background = GradientDrawable().apply {
            setColor(Color.WHITE)
            setStroke(dp(context, 2), Color.BLACK)
            cornerRadius = dp(context, 12).toFloat()
        }
        stateListAnimator = null
        elevation = 0f
        setOnClickListener { onClick() }
    }

    fun textView(context: Context, sizeSp: Float): TextView = TextView(context).apply {
        textSize = sizeSp
        setPadding(dp(context, 14), dp(context, 8), dp(context, 14), dp(context, 8))
    }

    /** A row of equally wide buttons at the bottom of a screen. */
    fun buttonRow(context: Context, vararg buttons: Button): LinearLayout =
        LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            for (button in buttons) {
                addView(button, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            }
        }
}
