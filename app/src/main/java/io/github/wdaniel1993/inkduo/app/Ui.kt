package io.github.wdaniel1993.inkduo.app

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.view.Gravity
import android.view.View.MeasureSpec
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import io.github.wdaniel1993.inkduo.R
import io.github.wdaniel1993.inkduo.core.game.Area

/** Shared view helpers: one look across the app, and controls above the 12 mm touch floor. */
object Ui {

    /** 12 mm at a 320 dpi panel is about 76 dp; the design buttons are 92 units tall. */
    const val CONTROL_DP = 92

    fun dp(context: Context, value: Int): Int = (value * context.resources.displayMetrics.density).toInt()

    /** The player's name: the Settings name, or Fox / Owl by default. */
    fun playerName(context: Context, player: Int): String = PlayerNames.name(context, player)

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
    /**
     * A button whose label shrinks to fit one line, never below the 21 sp floor: at the floor a
     * still-too-long label wraps to two lines rather than clip. [fittedSp] is the size it chose,
     * so a row can give every label the same size.
     */
    private class FitButton(context: Context) : Button(context) {
        var fittedSp: Float = 26f
        private var fixed = false
        /** The size the label starts at before it shrinks to fit. */
        var baseSp: Float = 26f

        fun shrinkTo(sp: Float) {
            fittedSp = sp
            fixed = true
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, sp)
        }

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            if (!fixed) {
                setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 26f)
                fittedSp = 26f
            }
            maxLines = 1
            isSingleLine = true
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
            val avail = MeasureSpec.getSize(widthMeasureSpec) - compoundPaddingLeft - compoundPaddingRight
            if (avail <= 0 || text.isNullOrEmpty()) return
            if (paint.measureText(text.toString()) <= avail) return
            if (!fixed) {
                var sp = baseSp
                while (sp > MIN_LABEL_SP && paint.measureText(text.toString()) > avail) {
                    sp = maxOf(MIN_LABEL_SP, sp - 1f)
                    setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, sp)
                }
                fittedSp = sp
            }
            if (paint.measureText(text.toString()) > avail) {
                maxLines = 2
                isSingleLine = false
            }
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        }

        companion object {
            /** The smallest label size anywhere in the app. */
            const val MIN_LABEL_SP = 21f
        }
    }

    /** A row of buttons that gives every label in it the same text size (never below 21 sp). */
    private class EqualRow(context: Context) : LinearLayout(context) {
        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
            var minSp = Float.MAX_VALUE
            for (i in 0 until childCount) {
                val b = getChildAt(i) as? FitButton ?: continue
                if (b.visibility != GONE && b.fittedSp < minSp) minSp = b.fittedSp
            }
            if (minSp == Float.MAX_VALUE) return
            var changed = false
            for (i in 0 until childCount) {
                val b = getChildAt(i) as? FitButton ?: continue
                if (b.visibility != GONE && b.fittedSp != minSp) {
                    b.shrinkTo(minSp)
                    changed = true
                }
            }
            if (changed) super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        }
    }

    fun button(context: Context, label: CharSequence, contentDescription: CharSequence? = null, onClick: () -> Unit): Button = FitButton(context).apply {
        text = label
        if (contentDescription != null) this.contentDescription = contentDescription
        textSize = 26f
        isSingleLine = true
        maxLines = 1
        isAllCaps = false
        gravity = Gravity.CENTER
        typeface = Design.typeface(context, 600)
        setTextColor(Design.INK)
        minHeight = dp(context, CONTROL_DP)
        minWidth = dp(context, CONTROL_DP)
        setPadding(dp(context, 23), 0, dp(context, 23), 0)
        fun outline(stroke: Int) = GradientDrawable().apply {
            setColor(Design.PAPER)
            setStroke(dp(context, Design.BORDER_DP), stroke)
            cornerRadius = dp(context, 46).toFloat()
        }
        background = StateListDrawable().apply {
            addState(intArrayOf(-android.R.attr.state_enabled), outline(Color.GRAY))
            addState(intArrayOf(), outline(Design.INK))
        }
        setTextColor(
            ColorStateList(
                arrayOf(intArrayOf(-android.R.attr.state_enabled), intArrayOf()),
                intArrayOf(Color.GRAY, Design.INK),
            ),
        )
        stateListAnimator = null
        elevation = 0f
        setOnClickListener { onClick() }
    }

    /**
     * The one solid black button of a screen (design: one solid black element per area marks what
     * matters now): white on black, pill shape, no ripple or shadow.
     */
    fun primaryButton(context: Context, label: CharSequence, onClick: () -> Unit): Button = FitButton(context).apply {
        text = label
        textSize = 26f
        isAllCaps = false
        gravity = Gravity.CENTER
        typeface = Design.typeface(context, 600)
        setTextColor(Design.PAPER)
        background = Design.rounded(context, fill = Design.INK, stroke = Design.INK, radiusDp = 36)
        minHeight = dp(context, 120)
        stateListAnimator = null
        elevation = 0f
        setOnClickListener { onClick() }
    }

    /**
     * The small pen-timing line the test builds show on screen (null in a release build), so the
     * last pen lift to pen ready time can be read without adb.
     */
    fun debugLabel(context: Context): TextView? {
        if ((context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) == 0) return null
        return TextView(context).apply {
            textSize = 21f
            setTextColor(Color.DKGRAY)
            setPadding(dp(context, 28), dp(context, 4), dp(context, 28), dp(context, 6))
        }
    }

    /** Test builds only: the text of the pen-timing label after a stroke's frame. */
    fun timingText(context: Context, ms: Long): String = context.getString(R.string.pen_lift_ms, ms)

    fun textView(context: Context, sizeSp: Float): TextView = TextView(context).apply {
        textSize = sizeSp
        typeface = Design.typeface(context, 500)
        setTextColor(Design.INK)
        setPadding(dp(context, 28), dp(context, 16), dp(context, 28), dp(context, 16))
    }

    /** A row of equally wide, equally tall buttons with the design gap between them. */
    fun buttonRow(context: Context, heightDp: Int = CONTROL_DP, vararg buttons: Button): LinearLayout =
        EqualRow(context).apply {
            orientation = LinearLayout.HORIZONTAL
            // Buttons of different text sizes must share the row height exactly, not their baselines.
            isBaselineAligned = false
            gravity = Gravity.CENTER_VERTICAL
            buttons.forEachIndexed { index, button ->
                val params = LinearLayout.LayoutParams(0, dp(context, heightDp), 1f)
                if (index > 0) params.marginStart = dp(context, Design.GAP_DP)
                addView(button, params)
            }
        }

    /** The old call form: same height for every button. */
    fun buttonRow(context: Context, vararg buttons: Button): LinearLayout = buttonRow(context, CONTROL_DP, *buttons)
}
