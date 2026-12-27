package io.github.wdaniel1993.inkduo.core.ink.basic

import android.graphics.Rect
import android.view.MotionEvent
import android.view.View
import io.github.wdaniel1993.inkduo.core.ink.InkPoint
import io.github.wdaniel1993.inkduo.core.ink.InkSurface
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import io.github.wdaniel1993.inkduo.core.ink.StrokeListener
import io.github.wdaniel1993.inkduo.core.ink.StrokeTracker

/**
 * MotionEvent fallback for the emulator and non-BOOX devices: stylus and mouse draw, and a
 * finger draws too once finger drawing is on (the default where there is no pen); otherwise
 * fingers are left to the UI. The view forwards its touch events here via [onTouchEvent].
 *
 * A Galaxy Tab S6 S Pen reports its eraser tip as [MotionEvent.TOOL_TYPE_ERASER] and its side
 * button in [MotionEvent.getButtonState] ([MotionEvent.BUTTON_STYLUS_PRIMARY] /
 * [MotionEvent.BUTTON_STYLUS_SECONDARY]). Both erase only where the game has an Eraser
 * ([setSideButtonErase]); in the other games they do nothing — never ink, never a change.
 * While an erase gesture is in progress the live preview is empty, so no ink shows on the way.
 *
 * A pen always wins over a finger: it cancels a finger stroke and takes over; a second finger
 * cancels the finger stroke. Every gesture is consumed, so the board keeps receiving events
 * when a palm rests down first and a pen arrives second; the pointer rules live in
 * [StrokeTracker] and are unit tested. [onPenSeen] tells the caller a pen was used on this
 * device (remembered so the finger-drawing default stays off).
 * shortcut: no area/excluded clipping — the board view is the only input surface in this app.
 */
class BasicInkSurface(
    private val view: View,
    private val onPenSeen: () -> Unit = {},
) : InkSurface {

    private var listener: StrokeListener? = null
    private var enabled = false
    private var fingerDrawing = false
    private var sideErase = false
    private var eraseGesture = false
    private var inkVisible = true
    private val tracker = StrokeTracker()
    private var downReported = false

    /** Points of the live preview; empty while erasing (an erase gesture never shows as ink). */
    fun liveStroke(): List<InkPoint> =
        if (eraseGesture || !inkVisible) emptyList() else tracker.live

    /** Leaves input disabled until the caller enables it (see [setInputEnabled]). */
    override fun open(area: Rect, excluded: List<Rect>, listener: StrokeListener) {
        this.listener = listener
        eraseGesture = false
        tracker.cancel()
    }

    override fun setInputEnabled(enabled: Boolean) {
        this.enabled = enabled
        if (!enabled) {
            if (downReported) reportUp() // a pause mid-stroke ends it: the caller loses nothing else
            eraseGesture = false
            tracker.cancel()
        }
    }

    /** The app's own copy is the only thing drawn; hiding it also hides the fallback preview. */
    override fun setInkVisible(visible: Boolean) {
        inkVisible = visible
    }

    override fun setFingerDrawing(enabled: Boolean) {
        fingerDrawing = enabled
    }

    /** The pen's own eraser / side button erases only where the game has an Eraser. */
    override fun setSideButtonErase(enabled: Boolean) {
        sideErase = enabled
    }

    /** The caller has already redrawn its own copy; a full refresh is that draw again. */
    override fun refresh(full: Boolean, region: Rect?) {
        if (full) view.invalidate()
    }

    override fun close() {
        listener = null
        enabled = false
        eraseGesture = false
        tracker.cancel()
    }

    fun onTouchEvent(event: MotionEvent): Boolean {
        if (!enabled) return false
        when (normalAction(event)) {
            MotionEvent.ACTION_DOWN -> {
                seePen(event, 0)
                eraseGesture = erases(event, 0)
                tracker.down(
                    event.getPointerId(0), draws(event, 0),
                    event.getX(0), event.getY(0), event.getPressure(0), isPen(event, 0),
                )
                if (tracker.active == null) eraseGesture = false
                else if (!eraseGesture) reportDown()
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                val i = event.actionIndex
                seePen(event, i)
                val result = tracker.pointerDown(
                    event.getPointerId(i), draws(event, i),
                    event.getX(i), event.getY(i), event.getPressure(i), isPen(event, i),
                )
                when (result) {
                    StrokeTracker.PointerResult.STARTED -> {
                        eraseGesture = erases(event, i)
                        if (!eraseGesture) reportDown()
                    }
                    StrokeTracker.PointerResult.REPLACED -> {
                        // The pen took over a finger stroke. An erase takeover must close the
                        // reported finger stroke first; a drawing takeover simply continues it.
                        eraseGesture = erases(event, i)
                        if (eraseGesture) {
                            if (downReported) reportUp()
                        } else if (!downReported) {
                            reportDown()
                        }
                    }
                    StrokeTracker.PointerResult.CANCELLED -> {
                        // A second finger cancelled the finger stroke: the lift drew nothing.
                        eraseGesture = false
                        reportUp()
                    }
                    StrokeTracker.PointerResult.IGNORED -> Unit
                }
            }
            MotionEvent.ACTION_MOVE -> {
                val id = tracker.active ?: return true // a finger-only gesture: consumed and ignored
                val index = event.findPointerIndex(id)
                if (index < 0) {
                    if (downReported) reportUp()
                    tracker.cancel()
                    eraseGesture = false
                } else {
                    val history = ArrayList<InkPoint>(event.historySize)
                    for (h in 0 until event.historySize) {
                        history.add(
                            InkPoint(
                                event.getHistoricalX(h, index),
                                event.getHistoricalY(h, index),
                                event.getHistoricalPressure(h, index),
                            ),
                        )
                    }
                    tracker.move(history, event.getX(index), event.getY(index), event.getPressure(index))
                }
            }
            MotionEvent.ACTION_UP -> {
                val id = tracker.active
                if (id != null) {
                    val index = event.findPointerIndex(id)
                    if (index >= 0) {
                        if (!eraseGesture) reportUp()
                        emit(tracker.up(event.getX(index), event.getY(index), event.getPressure(index)))
                    } else {
                        if (!eraseGesture) reportUp()
                        tracker.cancel()
                    }
                } else {
                    // The last pointer went up: clears a cancelled multi-finger gesture.
                    tracker.up(event.getX(), event.getY(), event.getPressure())
                }
                eraseGesture = false
            }
            MotionEvent.ACTION_POINTER_UP -> {
                val id = tracker.active
                val stroke = tracker.pointerUp(event.getPointerId(event.actionIndex))
                if (id != null && tracker.active == null && !eraseGesture) reportUp()
                emit(stroke)
                if (tracker.active == null) eraseGesture = false
            }
            MotionEvent.ACTION_CANCEL -> {
                if (downReported) reportUp()
                tracker.cancel()
                eraseGesture = false
            }
            else -> return false
        }
        view.invalidate()
        return true
    }

    private fun reportDown() {
        if (downReported) return
        downReported = true
        listener?.onPenDown()
    }

    private fun reportUp() {
        if (!downReported) return
        downReported = false
        listener?.onPenUp()
    }

    private fun emit(stroke: Stroke?) {
        if (stroke == null) return
        if (eraseGesture) listener?.onEraseStroke(stroke) else listener?.onStroke(stroke)
    }

    /** A pen was used here (stylus or eraser tip, not a finger or mouse). */
    private fun seePen(event: MotionEvent, index: Int) {
        val tool = event.getToolType(index)
        if (tool == MotionEvent.TOOL_TYPE_STYLUS || tool == MotionEvent.TOOL_TYPE_ERASER) onPenSeen()
    }

    /** A stylus/eraser (or mouse) is a pen pointer; a finger or unknown tool is not. */
    private fun isPen(event: MotionEvent, index: Int): Boolean {
        val tool = event.getToolType(index)
        return tool == MotionEvent.TOOL_TYPE_STYLUS ||
            tool == MotionEvent.TOOL_TYPE_ERASER ||
            tool == MotionEvent.TOOL_TYPE_MOUSE
    }

    /** The pen's eraser tip or a held stylus side button. */
    private fun isEraserGesture(event: MotionEvent, index: Int): Boolean {
        if (event.getToolType(index) == MotionEvent.TOOL_TYPE_ERASER) return true
        // Android 13 and older: the Tab S6 S Pen sends its own button-held actions (211-214),
        // with buttonState empty. They count as the button being pressed.
        if (isSamsungButtonAction(event.actionMasked)) return true
        val buttons = event.buttonState
        return (buttons and (MotionEvent.BUTTON_STYLUS_PRIMARY or MotionEvent.BUTTON_STYLUS_SECONDARY)) != 0
    }

    /** Samsung's own button-held actions (211-214) treated as the normal touch actions. */
    private fun normalAction(event: MotionEvent): Int = when (event.actionMasked) {
        ACTION_SPEN_BUTTON_DOWN -> MotionEvent.ACTION_DOWN
        ACTION_SPEN_BUTTON_UP -> MotionEvent.ACTION_UP
        ACTION_SPEN_BUTTON_MOVE -> MotionEvent.ACTION_MOVE
        ACTION_SPEN_BUTTON_CANCEL -> MotionEvent.ACTION_CANCEL
        else -> event.actionMasked
    }

    private fun isSamsungButtonAction(action: Int): Boolean =
        action in ACTION_SPEN_BUTTON_DOWN..ACTION_SPEN_BUTTON_CANCEL

    /** An eraser gesture erases only where the game has an Eraser (side-button eraser on). */
    private fun erases(event: MotionEvent, index: Int): Boolean =
        sideErase && isEraserGesture(event, index)

    /**
     * Whether this pointer produces a tracked gesture: an enabled eraser gesture erases, an
     * eraser tip or held side button in a game without an Eraser does nothing, and otherwise
     * stylus, mouse and (when on) finger draw.
     */
    private fun draws(event: MotionEvent, index: Int): Boolean {
        if (erases(event, index)) return true
        if (isEraserGesture(event, index)) return false
        return event.getToolType(index) != MotionEvent.TOOL_TYPE_FINGER || fingerDrawing
    }

    companion object {
        /** Galaxy Tab S6 (Android 13 and older) S Pen button-held actions. */
        const val ACTION_SPEN_BUTTON_DOWN = 211
        const val ACTION_SPEN_BUTTON_UP = 212
        const val ACTION_SPEN_BUTTON_MOVE = 213
        const val ACTION_SPEN_BUTTON_CANCEL = 214
    }
}
