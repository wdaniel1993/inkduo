package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.content.pm.ApplicationInfo
import android.graphics.Rect
import android.os.SystemClock
import android.util.Log
import android.view.View
import io.github.wdaniel1993.inkduo.R
import io.github.wdaniel1993.inkduo.core.ink.InkSurface
import io.github.wdaniel1993.inkduo.core.ink.MaskGeometry
import io.github.wdaniel1993.inkduo.core.ink.StrokeListener
import io.github.wdaniel1993.inkduo.core.ink.basic.BasicInkSurface
import io.github.wdaniel1993.inkduo.core.ink.onyx.OnyxInkSurface
import io.github.wdaniel1993.inkduo.core.ink.onyx.OnyxRefresh

/**
 * Owns the pen surface for one Activity: open/close, pause → redraw → refresh → resume
 * (spec section 7), fold-strip masking, the "screen is covered" pause and the refresh budget:
 * a clean GC refresh only when the caller asks (game start, game end, handover, reveal, every
 * 15 moves), every other frame a fast partial refresh of the board's changed [Rect] plus the
 * [chrome] views (the status line).
 *
 * The pen is never switched off while it is down: a redraw or pause that is asked for between
 * pen-down and pen-up waits until the pen is up again. Both surfaces report pen-down and pen-up
 * (the game screens stop their wait timers while the pen is down).
 *
 * Every state change follows the same rule: pause raw input, let the app draw its own copy, and
 * only then refresh — a refresh issued before the draw would publish the stale frame. In a
 * debuggable (test) build the time the pen was off (from the pause for the frame to being ready
 * again, without any deliberate wait before it) is logged as `pen lift to ready: N ms`.
 */
class PenSession(private val activity: Activity, private val board: InkBoardView) {

    init {
        last = this
    }

    /** A finished stroke, in view pixels. */
    var onStroke: ((io.github.wdaniel1993.inkduo.core.ink.Stroke) -> Unit)? = null

    /** An erase gesture from the pen's own eraser or side button. */
    var onEraseStroke: ((io.github.wdaniel1993.inkduo.core.ink.Stroke) -> Unit)? = null

    /** The last side-button eraser setting: re-applied whenever a new surface is opened. */
    var sideButtonEraseOn: Boolean = false
        private set

    /** How many GameDialogs are open on this screen, and the pen state before the first one. */
    internal var dialogDepth: Int = 0
    internal var dialogOuterPaused: Boolean? = null

    /** Called after every presented frame (e.g. to update a redraw counter). */
    var onRedrawn: (() -> Unit)? = null

    /** Called with the pen-off time of a frame (milliseconds), debug builds only. */
    var onTiming: ((Long) -> Unit)? = null

    /** The pen touched the surface; a game screen holds its wait timers while the pen is down. */
    var onPenDown: (() -> Unit)? = null

    /**
     * One event per lift: the finished [stroke], or null when the pen drew nothing. Set by the
     * lift-to-play screens (the grid games); Squiggle and Folded Monster keep using [onStroke].
     */
    var onPenLift: ((io.github.wdaniel1993.inkduo.core.ink.Stroke?) -> Unit)? = null

    /** Small views outside the board refreshed whole (fast) with every partial redraw. */
    var chrome: List<View> = emptyList()

    /** The fold strip the view may show while masking (spec 4.3), or null when nothing is hidden. */
    var maskStrip: MaskGeometry.Strip? = null
        private set

    /** Paused: a full-screen sheet (handover) covers the board, so the pen must not draw. */
    var paused = false
        private set

    private var surface: InkSurface? = null
    private var onOnyx = false
    private var started = false
    private var openedWidth = 0
    private var openedHeight = 0

    /** True between the pen touching the surface and leaving it. */
    private var penDown = false
    private var liftOpen = false
    private var liftResolved = false

    /** A redraw asked for while the pen was down: it runs once the pen is up again. */
    private var deferredPending = false
    private var deferredFull = false
    private var deferredAll = false
    private var deferredRegion: Rect? = null

    /** Uptime of the pen being switched off for the frame being prepared, 0 when not measuring. */
    private var penOffAt = 0L
    private val logTiming = (activity.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0

    fun onCreate() {
        onOnyx = Settings.isOnyx()
        board.onFrameDrawn = { full, region -> onFrameDrawn(full, region) }
        board.addOnLayoutChangeListener { _, l, t, r, b, ol, ot, or, ob ->
            // A moved board matters as much as a resized one: the raw surface is bound to the
            // view's window position (a centred landscape page, an inset shift).
            if (l != ol || t != ot || r - l != or - ol || b - t != ob - ot) openSurface()
        }
        board.post { openSurface() }
    }

    fun onStart() {
        started = true
        applyFingerDrawing() // the Settings page may have changed it while away
        if (surface != null) requestRedraw(full = true)
    }

    fun onStop() {
        started = false
        penOffAt = 0L
        penDown = false
        clearDeferred()
        board.cancelPending()
        surface?.setInputEnabled(false)
    }

    fun onDestroy() {
        if (last === this) last = null
        surface?.close()
        surface = null
        penOffAt = 0L
        penDown = false
    }

    /** True when raw pen input comes from the BOOX SDK, false on the MotionEvent fallback. */
    val rawPen: Boolean get() = onOnyx

    fun sourceName(): String =
        activity.getString(if (onOnyx) R.string.source_onyx else R.string.source_fallback)

    fun setMask(strip: MaskGeometry.Strip?) {
        if (maskStrip == strip) return
        maskStrip = strip
        board.maskStrip = strip
        requestRedraw(full = true)
    }

    /**
     * Pause or resume pen input (a sheet or dialog covers the board, or a game is over). It only
     * switches input; the caller asks for the redraw that shows what is under the sheet. A pause
     * that arrives while the pen is down takes effect when the pen lifts.
     */
    /** Set by resumeAfterRedraw(): the pen switches on once the next frame is on the screen. */
    private var pendingResume = false

    /**
     * Keeps the pen off, refreshes the whole board and switches the pen on only after that frame:
     * a Boox does not refresh while raw drawing is on, so enabling the pen before the refresh
     * can leave a closed dialog or a new page visible on the panel.
     */
    fun resumeAfterRedraw() {
        setPaused(true)
        pendingResume = true
        requestRedraw(full = false, region = null)
    }

    fun setPaused(on: Boolean) {
        if (on) pendingResume = false
        // The screen's own gate (e.g. Owl's turn) keeps the pen off even when a dialog or a
        // redraw resume asks for it; the screen turns the gate open and calls setPaused(false).
        if (!on && !penMayBeOn()) return
        if (paused == on) return
        paused = on
        if (on) {
            if (!penDown) surface?.setInputEnabled(false)
        } else if (started && !penDown) {
            surface?.setInputEnabled(true)
        }
    }

    /**
     * The screen's own condition for the pen being on (e.g. "it is not Owl's turn"), checked
     * wherever the pen would switch on — a dialog restore or a redraw resume cannot bypass it.
     * null = no extra condition.
     */
    var penGate: (() -> Boolean)? = null

    private fun penMayBeOn(): Boolean = dialogDepth == 0 && (penGate?.invoke() ?: true)

    /** Show or hide the live raw ink (Blind Portrait draws blind: input on, ink hidden). */
    /** The last ink-visibility request; for tests (the raw surface cannot be inspected there). */
    var inkVisible: Boolean = true
        private set

    /** Turns the pen's own eraser / side button on for the games that have an Eraser. */
    fun setSideButtonErase(enabled: Boolean) {
        sideButtonEraseOn = enabled
        surface?.setSideButtonErase(enabled)
    }

    /** Test hook: an erase gesture as the pen's own eraser / side button reports it. */
    internal fun eraseGestureForTest(stroke: io.github.wdaniel1993.inkduo.core.ink.Stroke) {
        if (!paused) onEraseStroke?.invoke(stroke)
    }

    fun setInkVisible(visible: Boolean) {
        inkVisible = visible
        surface?.setInkVisible(visible)
    }

    /** Refresh one small view now (whole, fast); used for the test-build timing label. */
    fun refreshView(view: View) {
        if (!onOnyx) return
        if (view.isAttachedToWindow && view.width > 0 && view.height > 0) {
            OnyxRefresh.partial(view, Rect(0, 0, view.width, view.height))
        }
    }

    /**
     * Pause the pen and ask for a redraw; the refresh happens in [onFrameDrawn]. [full] asks for a
     * clean GC refresh; otherwise only [region] (board view pixels) is refreshed, or the whole
     * board when [region] is null. While the pen is down the request waits for the pen to lift.
     */
    fun requestRedraw(full: Boolean, region: Rect? = null) {
        if (penDown) {
            defer(full, region)
            return
        }
        var f = full
        var all = region == null
        var r = region
        if (deferredPending) {
            f = f || deferredFull
            if (deferredAll) {
                all = true
            } else {
                val d = deferredRegion
                r = if (d == null) r else if (r == null) d else Rect(r).apply { union(d) }
            }
            clearDeferred()
        }
        issue(f, if (all) null else r)
    }

    private fun issue(full: Boolean, region: Rect?) {
        surface?.setInputEnabled(false)
        if (penOffAt == 0L && !paused) penOffAt = SystemClock.uptimeMillis()
        board.requestRedraw(full, region)
    }

    private fun defer(full: Boolean, region: Rect?) {
        deferredPending = true
        deferredFull = deferredFull || full
        if (region == null) {
            deferredAll = true
        } else if (!deferredAll) {
            deferredRegion = deferredRegion?.let { Rect(it).apply { union(region) } } ?: Rect(region)
        }
    }

    private fun clearDeferred() {
        deferredPending = false
        deferredFull = false
        deferredAll = false
        deferredRegion = null
    }

    private fun onPenDownEvent() {
        penDown = true
        liftOpen = false
        liftResolved = false
        onPenDown?.invoke()
    }

    private fun onPenUpEvent() {
        penDown = false
        liftOpen = true
        liftResolved = false
        if (paused) surface?.setInputEnabled(false)
        // Posted: a stroke of this lift resolves the lift first; only an ink-less lift reaches here.
        board.post {
            resolveLift(null)
            flushDeferred()
        }
    }

    /** Delivers the lift once, with its stroke when it drew one; true when it was delivered. */
    private fun resolveLift(stroke: io.github.wdaniel1993.inkduo.core.ink.Stroke?): Boolean {
        if (!liftOpen || liftResolved) return false
        liftResolved = true
        liftOpen = false
        val lift = onPenLift ?: return false
        lift.invoke(stroke)
        return true
    }

    private fun flushDeferred() {
        if (penDown || !deferredPending) return
        val f = deferredFull
        val r = if (deferredAll) null else deferredRegion
        clearDeferred()
        issue(f, r)
    }

    private fun onFrameDrawn(full: Boolean, region: Rect?) {
        val s = surface ?: return
        if (!started) {
            penOffAt = 0L
            s.setInputEnabled(false)
            return
        }
        if (full) {
            s.refresh(full = true, region = null)
        } else {
            s.refresh(full = false, region = region)
            if (onOnyx) for (view in chrome) refreshView(view)
        }
        s.setInputEnabled(!paused && penMayBeOn())
        reportPenOff(full, region)
        onRedrawn?.invoke()
        if (pendingResume) {
            pendingResume = false
            setPaused(false)
        }
    }

    /** Debug/test builds: how long the pen was off for this frame (the deliberate wait excluded). */
    private fun reportPenOff(full: Boolean, region: Rect?) {
        val at = penOffAt
        if (at == 0L) return
        penOffAt = 0L
        if (paused) return
        val ms = SystemClock.uptimeMillis() - at
        if (logTiming) {
            val mode = if (full) "GC" else if (region != null) "partial" else "partial all"
            Log.i(TAG, "pen lift to ready: $ms ms ($mode)")
        }
        onTiming?.invoke(ms)
    }

    private fun openSurface() {
        if (board.width == 0 || board.height == 0) return
        if (surface != null && board.width == openedWidth && board.height == openedHeight) return
        openedWidth = board.width
        openedHeight = board.height
        surface?.close()
        val area = Rect(0, 0, board.width, board.height)
        val listener = object : StrokeListener {
            override fun onPenDown() = onPenDownEvent()
            override fun onPenUp() = onPenUpEvent()
            override fun onStroke(stroke: io.github.wdaniel1993.inkduo.core.ink.Stroke) {
                if (resolveLift(stroke)) return
                onStroke?.invoke(stroke)
            }

            override fun onEraseStroke(stroke: io.github.wdaniel1993.inkduo.core.ink.Stroke) {
                if (paused) return
                onEraseStroke?.invoke(stroke)
            }
        }
        surface = if (onOnyx) {
            OnyxInkSurface(board, 4f * activity.resources.displayMetrics.density).also {
                it.open(area, emptyList(), listener)
            }
        } else {
            BasicInkSurface(board) {
                // A pen was used here: remember it and re-read the finger-drawing default
                // (the player's explicit switch still wins).
                Settings.rememberPen(activity)
                applyFingerDrawing()
            }.also {
                board.fallback = it
                it.open(area, emptyList(), listener)
            }
        }
        // A new surface starts with the settings this screen already asked for (hiding the ink of
        // Blind Portrait, or the side-button eraser of a drawing game, must survive it).
        surface?.setInkVisible(inkVisible)
        surface?.setSideButtonErase(sideButtonEraseOn)
        applyFingerDrawing()
        if (started) requestRedraw(full = true) else surface?.setInputEnabled(false)
        listenerForTest = listener
    }

    /** The stroke listener this session handed to the surface (tests drive erase gestures through it). */
    internal var listenerForTest: StrokeListener? = null

    /** The last finger-drawing setting handed to the surface (mirror for tests). */
    var fingerDrawing: Boolean = false
        private set

    /** Read the preference afresh and tell the surface; finger drawing is on by default without a pen. */
    private fun applyFingerDrawing() {
        fingerDrawing = Settings.fingerDrawing(activity)
        surface?.setFingerDrawing(fingerDrawing)
    }

    companion object {
        const val TAG = "inkduo"

        /** The session created last; the tests read its paused and ink state. */
        @Volatile
        var last: PenSession? = null
    }
}
