package io.github.wdaniel1993.inkduo.core.ink.onyx

import android.graphics.Color
import android.graphics.Rect
import android.util.Log
import android.view.View
import com.onyx.android.sdk.api.device.epd.EpdController
import com.onyx.android.sdk.api.device.epd.UpdateMode
import com.onyx.android.sdk.data.note.TouchPoint
import com.onyx.android.sdk.pen.RawInputCallback
import com.onyx.android.sdk.pen.TouchHelper
import com.onyx.android.sdk.pen.data.TouchPointList
import io.github.wdaniel1993.inkduo.core.ink.InkPoint
import io.github.wdaniel1993.inkduo.core.ink.InkSurface
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import io.github.wdaniel1993.inkduo.core.ink.StrokeListener

/**
 * Raw pen input and live ink through the Onyx Pen SDK 1.5.4.4.
 *
 * Findings from SadPaint (MIT, same tablet and SDK version) that this class relies on:
 * - `setRawDrawingEnabled(true)` enables BOTH input and native rendering in 1.5.4.4, so the
 *   render flag must be applied after it, every time raw input is (re)enabled.
 * - `onRawDrawingTouchPointListReceived` repeats the samples already delivered by the
 *   begin/move/end callbacks, so the stroke is built from those and the list is ignored.
 */
class OnyxInkSurface(
    private val view: View,
    private val strokeWidthPx: Float,
) : InkSurface {

    private var helper: TouchHelper? = null
    private var listener: StrokeListener? = null
    private var points = ArrayList<InkPoint>()
    private var inkVisible = true

    /** Leaves input disabled until the caller enables it (see [setInputEnabled]). */
    override fun open(area: Rect, excluded: List<Rect>, listener: StrokeListener) {
        close()
        this.listener = listener
        helper = TouchHelper.create(view, callback()).apply {
            setStrokeWidth(strokeWidthPx)
            setLimitRect(area, excluded)
            openRawDrawing()
            setStrokeStyle(TouchHelper.STROKE_STYLE_FOUNTAIN)
            setStrokeColor(Color.BLACK)
            enableFingerTouch(false) // palm and finger never draw
            enableSideBtnErase(false)
        }
    }

    override fun setInputEnabled(enabled: Boolean) {
        val h = helper ?: return
        h.setRawDrawingEnabled(enabled)
        if (enabled) h.setRawDrawingRenderEnabled(inkVisible)
    }

    override fun setInkVisible(visible: Boolean) {
        inkVisible = visible
        helper?.setRawDrawingRenderEnabled(visible)
    }

    /**
     * Called after the app's own copy has been drawn (the caller invalidates while raw input is
     * paused). A partial refresh is that draw; a full refresh asks the panel for a clean GC
     * update, which is what clears ghosting. A failure is logged, never cached: one transient
     * error must not disable GC for the rest of the session.
     */
    override fun refresh(full: Boolean) {
        if (!full) return
        try {
            EpdController.refreshScreen(view, UpdateMode.GC)
        } catch (e: RuntimeException) {
            Log.w(TAG, "GC refresh failed", e)
        } catch (e: LinkageError) {
            Log.w(TAG, "GC refresh failed", e)
        }
    }

    override fun close() {
        val h = helper ?: return
        helper = null
        listener = null
        runCatching { h.setRawDrawingEnabled(false) }
        runCatching { h.closeRawDrawing() }
    }

    private fun callback() = object : RawInputCallback() {
        override fun onBeginRawDrawing(pressed: Boolean, point: TouchPoint?) {
            points = ArrayList()
            add(point)
        }

        override fun onRawDrawingTouchPointMoveReceived(point: TouchPoint?) = add(point)

        override fun onEndRawDrawing(pressed: Boolean, point: TouchPoint?) {
            add(point)
            if (points.isNotEmpty()) listener?.onStroke(Stroke(points))
            points = ArrayList()
        }

        override fun onRawDrawingTouchPointListReceived(list: TouchPointList?) = Unit
        override fun onBeginRawErasing(pressed: Boolean, point: TouchPoint?) = Unit
        override fun onEndRawErasing(pressed: Boolean, point: TouchPoint?) = Unit
        override fun onRawErasingTouchPointMoveReceived(point: TouchPoint?) = Unit
        override fun onRawErasingTouchPointListReceived(list: TouchPointList?) = Unit
    }

    private fun add(point: TouchPoint?) {
        if (point != null) points.add(InkPoint(point.x, point.y, point.pressure))
    }

    private companion object {
        const val TAG = "inkduo"
    }
}
