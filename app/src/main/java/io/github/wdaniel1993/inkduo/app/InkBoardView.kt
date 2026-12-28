package io.github.wdaniel1993.inkduo.app

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.view.MotionEvent
import android.view.View
import io.github.wdaniel1993.inkduo.core.game.DrawnStroke
import io.github.wdaniel1993.inkduo.core.game.InkStyle
import io.github.wdaniel1993.inkduo.core.ink.MaskGeometry
import io.github.wdaniel1993.inkduo.core.ink.basic.BasicInkSurface

/**
 * The app's own copy of the page ink: every committed stroke, redrawn as a still image
 * (design rule 4). Raw native ink never stays on screen: the pen is paused after each stroke and
 * the page is redrawn from here.
 */
@SuppressLint("ClickableViewAccessibility") // a drawing surface: touches are ink, not clicks
class InkBoardView(context: Context) : View(context) {

    /** Non-null only on the MotionEvent fallback; raw input goes through the Onyx SDK instead. */
    var fallback: BasicInkSurface? = null

    /** Board artwork under the ink (grid, dots, owned-box patterns, ball ring, ticks). */
    var underlay: ((Canvas) -> Unit)? = null

    /** The dotted example move, drawn under the ink until the first valid move (guidance). */
    var example: ((Canvas) -> Unit)? = null

    /** Drawn above all ink (the Paper Soccer ball stays visible on top of the played lines). */
    var overlay: ((Canvas) -> Unit)? = null

    /**
     * Masking (spec 4.3). While a fold [maskStrip] is set, strokes before [visibleFrom] are
     * clipped to that strip and strokes from [visibleFrom] on stay visible; with [visibleFrom] at
     * the stroke count everything is hidden except the strip. Null shows every stroke.
     */
    var maskStrip: MaskGeometry.Strip? = null
    var visibleFrom = 0

    /** Style the fallback's live preview is drawn in. */
    var liveStyle: InkStyle = InkStyle.SOLID

    /** Blind drawing: the page shows the underlay only; committed ink stays hidden. */
    var hideInk: Boolean = false

    /**
     * Tidy lines (duels): when non-null, this list is drawn instead of the committed strokes.
     * The stored strokes stay untouched, so the switch can be flipped at any time.
     */
    var tidy: List<DrawnStroke>? = null

    /**
     * Vertical-strip masking (Two Halves): strokes before [revealFrom] show only inside
     * [revealStrip], strokes from [revealFrom] on show whole. Null shows every stroke.
     */
    var revealStrip: Rect? = null
    var revealFrom: Int = 0

    /** Called once per presented frame: requests coalesce and a full refresh is never downgraded. */
    var onFrameDrawn: ((full: Boolean, region: Rect?) -> Unit)? = null

    private val strokes = ArrayList<DrawnStroke>()
    private val palette = InkPalette(resources.displayMetrics.density)
    private val guidePaint = Paint().apply {
        color = Color.GRAY
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * resources.displayMetrics.density
    }
    private var generation = 0
    private var pending = false
    private var pendingFull = false
    private var pendingRegion: Rect? = null
    private var pendingAll = false
    private var drawn = false
    private var scheduled = false
    private var retries = 0

    val strokeCount: Int get() = strokes.size

    /** A snapshot of the committed ink, e.g. to save a session. */
    fun strokes(): List<DrawnStroke> = strokes.toList()

    fun add(stroke: DrawnStroke) {
        strokes.add(stroke)
    }

    fun truncate(count: Int) {
        while (strokes.size > count) strokes.removeAt(strokes.size - 1)
    }

    fun clearStrokes() {
        strokes.clear()
    }

    /**
     * Ask for a redraw; [onFrameDrawn] fires once the new frame has been drawn and committed.
     * [region] (view pixels) is the changed area when [full] is false; null there means the whole
     * board. Overlapping requests union their regions and a full refresh wins over a partial one.
     */
    /** The last region a redraw was requested for (null = whole board), for tests. */
    var lastRequestedRegion: Rect? = null
        private set

    fun requestRedraw(full: Boolean, region: Rect? = null) {
        lastRequestedRegion = region?.let { Rect(it) }
        generation++
        retries = 0
        scheduled = false
        pending = true
        drawn = false
        pendingFull = pendingFull || full
        if (region == null) {
            pendingAll = true
        } else if (!pendingAll) {
            val known = pendingRegion
            pendingRegion = if (known == null) Rect(region) else Rect(known).apply { union(region) }
        }
        if (width == 0 || height == 0 || !isAttachedToWindow) {
            // Nothing will be drawn: deliver now rather than leaving the pen paused.
            deliver(generation, force = true)
            return
        }
        invalidate()
    }

    /** Drop a pending delivery, e.g. when the Activity stops; stale callbacks are ignored. */
    fun cancelPending() {
        generation++
        pending = false
        pendingFull = false
        pendingRegion = null
        pendingAll = false
        drawn = false
        scheduled = false
        retries = 0
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val fallback = fallback
        if (fallback != null && fallback.onTouchEvent(event)) return true
        return super.onTouchEvent(event)
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(Color.WHITE)
        underlay?.invoke(canvas)
        example?.invoke(canvas)
        if (hideInk) {
            overlay?.invoke(canvas)
            drawn = true
            if (pending) scheduleDelivery()
            return
        }
        val tidyNow = tidy
        if (tidyNow != null) {
            for (s in tidyNow) palette.draw(canvas, s)
            val tidyLive = fallback?.liveStroke()
            if (tidyLive != null && tidyLive.isNotEmpty()) palette.drawPath(canvas, tidyLive, liveStyle)
            overlay?.invoke(canvas)
            drawn = true
            if (pending) scheduleDelivery()
            return
        }
        val inner = revealStrip
        if (inner != null) {
            val seamSplit = minOf(revealFrom, strokes.size)
            canvas.save()
            canvas.clipRect(inner)
            for (i in 0 until seamSplit) palette.draw(canvas, strokes[i])
            canvas.restore()
            // One faint guide at the outer edge of the revealed strip; the seam itself is the
            // underlay's dashed line, so no second line sits on the middle of the board.
            canvas.drawLine(inner.left.toFloat(), 0f, inner.left.toFloat(), height.toFloat(), guidePaint)
            for (i in seamSplit until strokes.size) palette.draw(canvas, strokes[i])
            val seamLive = fallback?.liveStroke()
            if (seamLive != null && seamLive.isNotEmpty()) palette.drawPath(canvas, seamLive, liveStyle)
            overlay?.invoke(canvas)
            drawn = true
            if (pending) scheduleDelivery()
            return
        }
        val split = minOf(visibleFrom, strokes.size)
        val strip = maskStrip
        if (strip != null) {
            canvas.save()
            canvas.clipRect(0f, strip.top.toFloat(), width.toFloat(), strip.bottom.toFloat())
            for (i in 0 until split) palette.draw(canvas, strokes[i])
            canvas.restore()
            if (strip.bottom > strip.top) {
                canvas.drawLine(0f, strip.top.toFloat(), width.toFloat(), strip.top.toFloat(), guidePaint)
                canvas.drawLine(0f, strip.bottom.toFloat(), width.toFloat(), strip.bottom.toFloat(), guidePaint)
            }
        } else {
            for (i in 0 until split) palette.draw(canvas, strokes[i])
        }
        for (i in split until strokes.size) palette.draw(canvas, strokes[i])
        val live = fallback?.liveStroke()
        if (live != null && live.isNotEmpty()) palette.drawPath(canvas, live, liveStyle)
        overlay?.invoke(canvas)
        drawn = true
        if (pending) scheduleDelivery()
    }

    /**
     * Deliver after the frame has been committed (API 29+), with a posted fallback in case no
     * commit callback arrives. Both paths call [deliver], which only fires for the current
     * generation and only after the view has really drawn the new frame.
     */
    private fun scheduleDelivery() {
        if (scheduled) return
        scheduled = true
        val gen = generation
        val observer = viewTreeObserver
        if (observer.isAlive) observer.registerFrameCommitCallback { deliver(gen) }
        post { deliver(gen) }
    }

    private fun deliver(gen: Int, force: Boolean = false) {
        if (gen != generation) return // cancelled or superseded by a newer request
        scheduled = false
        if (!pending) return
        if (!drawn && !force) {
            // The posted fallback can run before the draw; wait for it to land (bounded).
            if (retries < MAX_RETRIES) {
                retries++
                scheduled = true
                post { deliver(gen) }
                return
            }
        }
        val full = pendingFull
        val region = if (pendingAll) null else pendingRegion
        pending = false
        pendingFull = false
        pendingRegion = null
        pendingAll = false
        drawn = false
        onFrameDrawn?.invoke(full, region)
    }

    private companion object {
        const val MAX_RETRIES = 5
    }
}
