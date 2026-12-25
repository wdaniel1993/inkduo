package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.onyx.android.sdk.api.device.epd.EpdController
import io.github.wdaniel1993.inkduo.core.ink.InkSurface
import io.github.wdaniel1993.inkduo.core.ink.StrokeListener
import io.github.wdaniel1993.inkduo.core.ink.basic.BasicInkSurface
import io.github.wdaniel1993.inkduo.core.ink.onyx.OnyxInkSurface

/**
 * M0 pen test: draw, pause, redraw, resume — plus the masking check (draw, hide to the fold
 * strip, full refresh, look for ghosting). No game logic yet.
 */
class MainActivity : Activity() {

    private lateinit var board: InkBoardView
    private lateinit var status: TextView
    private lateinit var hideButton: Button
    private var surface: InkSurface? = null
    private var onOnyx = false
    private var strokes = 0
    private var commits = 0
    private var masked = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        onOnyx = isOnyxTablet()
        setContentView(buildUi())
        board.post { openSurface() }
    }

    override fun onDestroy() {
        surface?.close()
        surface = null
        super.onDestroy()
    }

    private fun buildUi(): View {
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        status = TextView(this).apply {
            textSize = 14f
            setPadding(dp(14), dp(8), dp(14), dp(4))
        }
        root.addView(status, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        board = InkBoardView(this)
        root.addView(board, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))

        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(button("Done") { commit() })
        hideButton = button("Hide") { toggleMask() }
        row.addView(hideButton)
        row.addView(button("Refresh") { cycle(full = true) })
        row.addView(button("Clear") {
            board.clearStrokes()
            strokes = 0
            cycle(full = true)
        })
        root.addView(row, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        return root
    }

    private fun button(label: String, onClick: () -> Unit): Button = Button(this).apply {
        text = label
        textSize = 16f
        gravity = Gravity.CENTER
        minHeight = dp(64) // comfortably above the 12 mm touch-target floor
        setOnClickListener { onClick() }
        layoutParams = LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f)
    }

    private fun openSurface() {
        if (board.width == 0) return
        val area = Rect(0, 0, board.width, board.height)
        val listener = StrokeListener { stroke ->
            strokes++
            board.addStroke(stroke)
            cycle(full = false)
        }
        surface = if (onOnyx) {
            OnyxInkSurface(board, 4f * resources.displayMetrics.density).also { it.open(area, emptyList(), listener) }
        } else {
            BasicInkSurface(board).also {
                board.fallback = it
                it.open(area, emptyList(), listener)
            }
        }
        updateStatus()
    }

    /** Pause raw input, redraw our own copy, refresh, resume — the move cycle of spec section 7. */
    private fun cycle(full: Boolean) {
        val s = surface ?: return
        s.setInputEnabled(false)
        board.invalidate()
        s.refresh(full)
        s.setInputEnabled(true)
        commits++
        updateStatus()
    }

    private fun commit() {
        cycle(full = false)
    }

    private fun toggleMask() {
        masked = !masked
        board.masked = masked
        hideButton.text = if (masked) "Reveal" else "Hide"
        cycle(full = true)
    }

    private fun updateStatus() {
        val source = if (onOnyx) "BOOX pen" else "Android fallback"
        status.text = "Draw, then Done. Hide leaves a 5% strip at the fold.\n" +
            "$source · strokes $strokes · redraws $commits" + if (masked) " · masked" else ""
    }

    private fun isOnyxTablet(): Boolean {
        val id = "${Build.MANUFACTURER} ${Build.BRAND} ${Build.MODEL}".lowercase()
        if ("onyx" in id || "boox" in id) return true
        return runCatching { EpdController.getMaxTouchPressure() > 0 }.getOrDefault(false)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
