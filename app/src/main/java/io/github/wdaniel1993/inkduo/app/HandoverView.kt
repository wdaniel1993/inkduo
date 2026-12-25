package io.github.wdaniel1993.inkduo.app

import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import io.github.wdaniel1993.inkduo.R

/**
 * The shared "Pass the tablet to B" screen (spec section 6). A plain white page covers the board,
 * so the handover is clean even on e-ink, and the pen stays paused until Ready is tapped.
 */
class HandoverView(context: Context) : LinearLayout(context) {

    var onReady: (() -> Unit)? = null

    private val message = TextView(context).apply {
        textSize = 30f
        gravity = Gravity.CENTER
        setPadding(Ui.dp(context, 24), 0, Ui.dp(context, 24), Ui.dp(context, 24))
    }
    private val ready: Button = Ui.button(context, context.getString(R.string.button_ready)) {
        onReady?.invoke()
    }

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER
        setBackgroundColor(Color.WHITE)
        addView(message, LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        addView(ready, LayoutParams(Ui.dp(context, 240), WRAP_CONTENT))
        visibility = GONE
    }

    fun show(text: String) {
        message.text = text
        visibility = VISIBLE
    }

    fun hide() {
        visibility = GONE
    }
}
