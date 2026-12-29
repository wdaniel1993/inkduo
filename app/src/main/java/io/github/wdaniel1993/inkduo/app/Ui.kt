package io.github.wdaniel1993.inkduo.app

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.view.Gravity
import android.view.View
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
        var baseSp: Float = 26f
        /** A page's main button: its label starts larger, and a row with it matches its size. */
        var primary: Boolean = false
        private var fixed = false

        /** An icon drawn centred in the button (undo/redo); tinted black, grey when disabled. */
        var centerIcon: Drawable? = null
        var iconSize: Int = 0
        private val lines: List<String> get() = text?.toString()?.split('\n') ?: emptyList()
        private fun labelWidth(): Float = lines.maxOfOrNull { paint.measureText(it) } ?: 0f

        fun shrinkTo(sp: Float) {
            fittedSp = sp
            fixed = true
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, sp)
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val d = centerIcon ?: return
            d.setTint(if (isEnabled) Design.INK else Color.GRAY)
            val left = (width - iconSize) / 2
            val top = (height - iconSize) / 2
            d.setBounds(left, top, left + iconSize, top + iconSize)
            d.draw(canvas)
        }

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            // maxLines, never isSingleLine: a single-line TextView ignores minHeight.
            val explicitLines = text?.contains('\n') == true
            maxLines = if (explicitLines) 2 else 1
            if (!fixed) {
                setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, baseSp)
                fittedSp = baseSp
            }
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
            if (centerIcon != null || text.isNullOrEmpty()) return
            val avail = MeasureSpec.getSize(widthMeasureSpec) - compoundPaddingLeft - compoundPaddingRight
            if (avail <= 0) return
            if (labelWidth() <= avail) return
            if (!fixed) {
                var sp = baseSp
                while (sp > MIN_LABEL_SP && labelWidth() > avail) {
                    sp = maxOf(MIN_LABEL_SP, sp - 1f)
                    setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, sp)
                }
                fittedSp = sp
            }
            if (labelWidth() > avail) {
                maxLines = if (explicitLines) 3 else 2
            }
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        }

        companion object {
            /** The smallest label size anywhere in the app. */
            const val MIN_LABEL_SP = 21f
        }
    }

    /**
     * A row of buttons that gives every label in it the same text size, never below 21 sp: the
     * smallest fitted size, or the main button's larger size when the row has one.
     */
    private class EqualRow(context: Context) : LinearLayout(context) {
        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
            var minSp = Float.MAX_VALUE
            var maxSp = 0f
            var hasPrimary = false
            for (i in 0 until childCount) {
                val b = getChildAt(i) as? FitButton ?: continue
                if (b.visibility == GONE) continue
                if (b.fittedSp < minSp) minSp = b.fittedSp
                if (b.fittedSp > maxSp) maxSp = b.fittedSp
                if (b.primary) hasPrimary = true
            }
            if (minSp == Float.MAX_VALUE) return
            val target = if (hasPrimary) maxSp else minSp
            var changed = false
            for (i in 0 until childCount) {
                val b = getChildAt(i) as? FitButton ?: continue
                if (b.visibility != GONE && b.fittedSp != target) {
                    b.shrinkTo(target)
                    changed = true
                }
            }
            if (changed) super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        }
    }

    private fun outlineBackground(context: Context): Drawable {
        fun outline(stroke: Int) = GradientDrawable().apply {
            setColor(Design.PAPER)
            setStroke(dp(context, Design.BORDER_DP), stroke)
            cornerRadius = dp(context, 46).toFloat()
        }
        return StateListDrawable().apply {
            addState(intArrayOf(-android.R.attr.state_enabled), outline(Color.GRAY))
            addState(intArrayOf(), outline(Design.INK))
        }
    }

    private fun inkColors(context: Context): ColorStateList = ColorStateList(
        arrayOf(intArrayOf(-android.R.attr.state_enabled), intArrayOf()),
        intArrayOf(Color.GRAY, Design.INK),
    )

    private val onStates = java.util.WeakHashMap<View, Boolean>()

    /** True when [setOn] switched the button on (the eraser): black means on. */
    fun isOn(button: Button): Boolean = onStates[button] == true

    /** Switches a button on (filled black, white text) or off (outline, ink text); the label stays. */
    fun setOn(button: Button, on: Boolean) {
        val context = button.context
        // Kept off View.tag so tests can tag the button (and screen readers keep its real text).
        if (on) onStates[button] = true else onStates.remove(button)
        if (on) {
            button.background = Design.rounded(context, fill = Design.INK, stroke = Design.INK, radiusDp = 46)
            button.setTextColor(Design.PAPER)
        } else {
            button.background = outlineBackground(context)
            button.setTextColor(inkColors(context))
        }
    }

    /** An icon button of a tool row: a 40 dp drawn icon with the word as content description. */
    fun iconButton(context: Context, iconRes: Int, contentDescription: CharSequence, onClick: () -> Unit): Button =
        FitButton(context).apply {
            text = ""
            this.contentDescription = contentDescription
            minHeight = dp(context, CONTROL_DP)
            minWidth = dp(context, CONTROL_DP)
            background = outlineBackground(context)
            centerIcon = context.getDrawable(iconRes)!!.mutate()
            iconSize = dp(context, 40)
            gravity = Gravity.CENTER
            isClickable = true
            stateListAnimator = null
            elevation = 0f
            setOnClickListener { onClick() }
        }

    fun button(context: Context, label: CharSequence, contentDescription: CharSequence? = null, onClick: () -> Unit): Button = FitButton(context).apply {
        text = label
        if (contentDescription != null) this.contentDescription = contentDescription
        textSize = 26f
        maxLines = 1
        isAllCaps = false
        gravity = Gravity.CENTER
        typeface = Design.typeface(context, 600)
        setTextColor(Design.INK)
        minHeight = dp(context, CONTROL_DP)
        minWidth = dp(context, CONTROL_DP)
        val narrowSide = if (context.resources.displayMetrics.widthPixels / context.resources.displayMetrics.density < 680f) 16 else 23
        setPadding(dp(context, narrowSide), 0, dp(context, narrowSide), 0)
        background = outlineBackground(context)
        setTextColor(inkColors(context))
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
        baseSp = 38f
        primary = true
        textSize = 38f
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
            // The four-button tool rows (undo, redo, Eraser, Done) keep the tighter 8 dp side padding.
            val narrowRow = context.resources.displayMetrics.widthPixels / context.resources.displayMetrics.density < InkActivity.NARROW_WIDTH_DP
            if (narrowRow && buttons.size >= 4) buttons.forEach { b -> b.setPadding(dp(context, 8), b.paddingTop, dp(context, 8), b.paddingBottom) }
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

/**
 * A single-line label (titles) that shrinks to fit its width instead of being ellipsised, down to
 * [minSp]; at the floor it may wrap to two lines. Never cut off.
 */
class FitLabel(context: android.content.Context, private val startSp: Float, weight: Int = 600, color: Int = Design.INK) : TextView(context) {
    var minSp: Float = 21f
    /** When true (names) the label never wraps: at the floor it is ellipsised instead. */
    var wrapAtFloor: Boolean = true
        set(value) {
            field = value
            ellipsize = if (value) null else android.text.TextUtils.TruncateAt.END
            maxLines = 1
        }

    init {
        textSize = startSp
        typeface = Design.typeface(context, weight)
        setTextColor(color)
        includeFontPadding = false
        maxLines = 1
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val avail = MeasureSpec.getSize(widthMeasureSpec) - compoundPaddingLeft - compoundPaddingRight
        if (avail > 0 && text.isNotEmpty()) {
            var sp = startSp
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, sp)
            val need = { paint.measureText(text.toString()) }
            while (sp > minSp && need() > avail) {
                sp = maxOf(minSp, sp - 1f)
                setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, sp)
            }
            maxLines = if (wrapAtFloor && need() > avail) 2 else 1
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }
}
