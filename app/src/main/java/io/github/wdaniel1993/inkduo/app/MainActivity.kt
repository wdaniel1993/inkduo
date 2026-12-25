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
import io.github.wdaniel1993.inkduo.InkduoApp
import io.github.wdaniel1993.inkduo.R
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
    private var started = false
    private var strokes = 0
    private var redraws = 0
    private var masked = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        onOnyx = InkduoApp.sdkReady && isOnyxTablet()
        setContentView(buildUi())
        board.onFrameDrawn = { full -> onFrameDrawn(full) }
        board.addOnLayoutChangeListener { _, l, t, r, b, ol, ot, or, ob ->
            if (r - l != or - ol || b - t != ob - ot) openSurface()
        }
        board.post { openSurface() }
    }

    override fun onStart() {
        super.onStart()
        started = true
        if (surface != null) requestRedraw(full = true)
    }

    override fun onStop() {
        started = false
        board.cancelPending()
        surface?.setInputEnabled(false)
        super.onStop()
    }

    override fun onDestroy() {
        surface?.close()
        surface = null
        super.onDestroy()
    }

    private fun buildUi(): View {
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val hint = TextView(this).apply {
            setText(R.string.hint)
            textSize = 13f
            setPadding(dp(14), dp(10), dp(14), dp(2))
        }
        root.addView(hint, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        status = TextView(this).apply {
            textSize = 14f
            setPadding(dp(14), dp(0), dp(14), dp(6))
        }
        root.addView(status, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        board = InkBoardView(this)
        root.addView(board, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))

        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(button(R.string.button_done) { requestRedraw(full = false) })
        hideButton = button(R.string.button_hide) { toggleMask() }
        row.addView(hideButton)
        row.addView(button(R.string.button_refresh) { requestRedraw(full = true) })
        row.addView(button(R.string.button_clear) {
            board.clearStrokes()
            strokes = 0
            requestRedraw(full = true)
        })
        root.addView(row, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        return root
    }

    private fun button(label: Int, onClick: () -> Unit): Button = Button(this).apply {
        setText(label)
        textSize = 16f
        gravity = Gravity.CENTER
        minHeight = dp(64) // comfortably above the 12 mm touch-target floor
        setOnClickListener { onClick() }
        layoutParams = LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f)
    }

    private var openedWidth = 0
    private var openedHeight = 0

    private fun openSurface() {
        if (board.width == 0 || board.height == 0) return
        if (surface != null && board.width == openedWidth && board.height == openedHeight) return
        openedWidth = board.width
        openedHeight = board.height
        surface?.close()
        val area = Rect(0, 0, board.width, board.height)
        val listener = StrokeListener { stroke ->
            strokes++
            board.addStroke(stroke)
            requestRedraw(full = false)
        }
        surface = if (onOnyx) {
            OnyxInkSurface(board, 4f * resources.displayMetrics.density).also { it.open(area, emptyList(), listener) }
        } else {
            BasicInkSurface(board).also {
                board.fallback = it
                it.open(area, emptyList(), listener)
            }
        }
        // open() leaves input disabled: enable it only when the pen may draw.
        surface?.setInputEnabled(started && !masked)
        updateStatus()
    }

    /**
     * Pause raw input and ask the board to redraw (spec section 7). The refresh runs in
     * [onFrameDrawn], after the frame is presented: a GC refresh issued earlier would publish the
     * stale one. While masked the pen stays paused, so hidden ink can never become visible.
     */
    private fun requestRedraw(full: Boolean) {
        val s = surface ?: return
        s.setInputEnabled(false)
        board.requestRedraw(full)
    }

    private fun onFrameDrawn(full: Boolean) {
        val s = surface ?: return
        if (!started) {
            s.setInputEnabled(false)
            return
        }
        s.refresh(full)
        s.setInputEnabled(!masked)
        redraws++
        updateStatus()
    }

    private fun toggleMask() {
        masked = !masked
        board.masked = masked
        hideButton.setText(if (masked) R.string.button_reveal else R.string.button_hide)
        requestRedraw(full = true)
    }

    private fun updateStatus() {
        val source = getString(if (onOnyx) R.string.source_onyx else R.string.source_fallback)
        val line = getString(R.string.status, source, strokes, redraws)
        status.text = if (masked) getString(R.string.status_masked, line) else line
    }

    private fun isOnyxTablet(): Boolean {
        val id = "${Build.MANUFACTURER} ${Build.BRAND} ${Build.MODEL}".lowercase()
        if ("onyx" in id || "boox" in id) return true
        return runCatching { EpdController.getMaxTouchPressure() > 0 }.getOrDefault(false)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
