package io.github.wdaniel1993.inkduo.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.View

/**
 * Our own switch for e-ink: 88 x 48 dp with a black outline. On is filled black with a white
 * knob, off is white with a black knob.
 */
class InkSwitch(context: Context) : View(context) {

    var isChecked: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                invalidate()
                listener?.invoke(value)
            }
        }

    private var listener: ((Boolean) -> Unit)? = null
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    fun setOnCheckedChangeListener(l: (Boolean) -> Unit) {
        listener = l
    }

    init {
        isClickable = true
        isFocusable = true
        setOnClickListener { isChecked = !isChecked }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(Design.dp(context, 88), Design.dp(context, 48))
    }

    override fun onInitializeAccessibilityNodeInfo(info: android.view.accessibility.AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(info)
        info.className = "android.widget.Switch"
        info.isCheckable = true
        info.isChecked = isChecked
        info.isClickable = true
    }

    override fun onDraw(canvas: Canvas) {
        val stroke = Design.dp(context, 3).toFloat()
        val r = height / 2f
        val rect = RectF(stroke / 2f, stroke / 2f, width - stroke / 2f, height - stroke / 2f)
        paint.style = Paint.Style.FILL
        paint.color = if (isChecked) Design.INK else Design.PAPER
        canvas.drawRoundRect(rect, r, r, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = stroke
        paint.color = Design.INK
        canvas.drawRoundRect(rect, r, r, paint)
        // The knob: white on the black track when on (at the right), black on white when off.
        val knobR = height / 2f - stroke - Design.dp(context, 5)
        val cx = if (isChecked) width - r else r
        paint.style = Paint.Style.FILL
        paint.color = if (isChecked) Design.PAPER else Design.INK
        canvas.drawCircle(cx, height / 2f, knobR, paint)
    }
}
