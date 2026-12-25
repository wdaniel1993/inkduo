package io.github.wdaniel1993.inkduo.app

import android.content.Context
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
    fun boardArea(area: Area, aspect: Float, inset: Float): Area {
        val inner = Area(area.left + inset, area.top + inset, area.right - inset, area.bottom - inset)
        return fitAspect(inner, aspect)
    }

    /**
     * The largest rectangle of the given width/height aspect, centred in [area]. The grid games
     * use it so the dot or point spacing is the same on both axes (one snap tolerance fits both).
     */
    fun fitAspect(area: Area, aspect: Float): Area {
        val width = minOf(area.width, area.height * aspect)
        val height = width / aspect
        val left = area.left + (area.width - width) / 2f
        val top = area.top + (area.height - height) / 2f
        return Area(left, top, left + width, top + height)
    }

    fun button(context: Context, label: CharSequence, onClick: () -> Unit): Button = Button(context).apply {
        text = label
        textSize = 16f
        isAllCaps = false
        gravity = Gravity.CENTER
        minHeight = dp(context, CONTROL_DP)
        minWidth = dp(context, CONTROL_DP)
        setPadding(dp(context, 8), 0, dp(context, 8), 0)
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
