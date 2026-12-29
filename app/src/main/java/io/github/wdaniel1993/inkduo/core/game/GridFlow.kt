package io.github.wdaniel1993.inkduo.core.game

import io.github.wdaniel1993.inkduo.core.ink.Stroke

/** The two timers the flow can run. */
enum class FlowTimer { REDRAW, RESULT }

/** What a lifted stroke did, as the flow needs to know it (the rules stay in the `Game`). */
sealed interface StrokeOutcome {
    /**
     * Played: [moved] a real move (changes the state), [finished] the game, [changed] area besides
     * ink. [note] is a short callout for a special effect ("Box! Go again"), shown like a reason.
     */
    data class Accepted(val moved: Boolean, val finished: Boolean, val changed: Area?, val note: String? = null) : StrokeOutcome
    /** Refused: the ink is removed and [message] is shown; [changed] is the stroke's own area. */
    data class Refused(val message: String, val changed: Area?) : StrokeOutcome
    /** Nothing to do: no game yet, or a finished result is on screen. */
    data object Ignored : StrokeOutcome
}

/** Everything the flow asks the screen to do. */
sealed interface FlowEffect {
    data class SetPen(val on: Boolean) : FlowEffect
    data class Redraw(val full: Boolean, val region: Area?) : FlowEffect
    data class StartTimer(val timer: FlowTimer, val afterMs: Long) : FlowEffect
    data class CancelTimer(val timer: FlowTimer) : FlowEffect
    data object Save : FlowEffect
    data class ShowResult(val shown: Boolean) : FlowEffect
    data class ShowReason(val message: String) : FlowEffect
}

/** Everything the screen reports, each with the time it happened. */
sealed interface FlowEvent {
    val atMs: Long
    /** Screen shown or resumed; [finished] when the game is already over. */
    data class Start(override val atMs: Long, val finished: Boolean = false) : FlowEvent
    data class PenDown(override val atMs: Long) : FlowEvent
    /** The pen lifted; [stroke] is null when it drew nothing. */
    data class PenUp(override val atMs: Long, val stroke: Stroke?) : FlowEvent
    data class RedrawDue(override val atMs: Long) : FlowEvent
    data class ResultDue(override val atMs: Long) : FlowEvent
    data class FrameShown(override val atMs: Long) : FlowEvent
    data class Undo(override val atMs: Long) : FlowEvent
    data class DialogOpened(override val atMs: Long) : FlowEvent
    /** [restarted]: New game was confirmed; otherwise Cancel or Back. */
    data class DialogClosed(override val atMs: Long, val restarted: Boolean, val over: Boolean = false) : FlowEvent
    data class Stop(override val atMs: Long) : FlowEvent
}

/**
 * The pen and redraw timing of the lift-to-play grid screens as one pure state machine: the
 * Activity forwards events to [on] and carries out the returned effects, and keeps no timing
 * state of its own. One rule holds in every state: while the pen is down, the pen is never
 * switched off, nothing is redrawn and a result is never shown — those wait for the lift.
 *
 * @param redrawDelayMs wait after a lift before redrawing (0 = redraw at once)
 * @param resultDelayMs wait before a finished result is shown (0 = at once)
 * @param fullEveryMoves a move still gets a full refresh every this many moves
 * @param applyStroke plays a lifted stroke through the game and reports what it did
 */
class GridFlow(
    private val redrawDelayMs: Long,
    private val resultDelayMs: Long,
    private val fullEveryMoves: Int = 15,
    private val applyStroke: (Stroke) -> StrokeOutcome,
) {
    /** True while the pen is on the surface. */
    var penDown: Boolean = false
        private set
    /** The finished result is on screen (or there is none yet). */
    var resultVisible: Boolean = true
        private set
    /** The status note: a refusal reason or an effect callout; kept until the next accepted stroke, Undo, new game or restart. */
    var reason: String? = null
        private set

    /** True when [reason] is an effect callout ("Box! Go again"): shown big and bold. */
    var callout: Boolean = false
        private set

    private var resultPending = false
    private var pendingFull = false
    private var pendingAll = false
    private var pendingRegion: Area? = null
    private var savePending = false
    private var movesSinceFull = 0
    private val redrawPending: Boolean get() = pendingFull || pendingAll || pendingRegion != null

    fun on(event: FlowEvent): List<FlowEffect> = when (event) {
        is FlowEvent.Start -> start(event.finished)
        is FlowEvent.PenDown -> penDownEvent()
        is FlowEvent.PenUp -> penUp(event.stroke)
        is FlowEvent.RedrawDue -> if (penDown || !redrawPending) emptyList() else flushRedraw()
        is FlowEvent.ResultDue -> resultDue()
        is FlowEvent.FrameShown -> frameShown()
        is FlowEvent.Undo -> undo()
        is FlowEvent.DialogOpened -> listOf(FlowEffect.SetPen(false))
        is FlowEvent.DialogClosed -> dialogClosed(event.restarted, event.over)
        is FlowEvent.Stop -> stop()
    }

    private fun start(finished: Boolean): List<FlowEffect> {
        penDown = false
        resultVisible = true
        resultPending = false
        reason = null
        callout = false
        clearPending()
        movesSinceFull = 0
        return listOf(
            FlowEffect.CancelTimer(FlowTimer.REDRAW), FlowEffect.CancelTimer(FlowTimer.RESULT),
            FlowEffect.SetPen(!finished), FlowEffect.ShowResult(true), FlowEffect.Redraw(full = true, region = null),
        )
    }

    private fun penDownEvent(): List<FlowEffect> {
        penDown = true
        return listOf(FlowEffect.CancelTimer(FlowTimer.REDRAW), FlowEffect.CancelTimer(FlowTimer.RESULT))
    }

    private fun penUp(stroke: Stroke?): List<FlowEffect> {
        penDown = false
        val outcome = if (stroke != null) applyStroke(stroke) else StrokeOutcome.Ignored
        return when (outcome) {
            StrokeOutcome.Ignored -> waits()
            is StrokeOutcome.Refused -> {
                reason = outcome.message
                callout = false
                addRegion(false, outcome.changed)
                listOf(FlowEffect.ShowReason(outcome.message)) + waits()
            }
            is StrokeOutcome.Accepted -> {
                reason = outcome.note
                callout = outcome.note != null
                if (outcome.moved) movesSinceFull++
                if (outcome.finished) {
                    resultVisible = resultDelayMs <= 0
                    resultPending = resultDelayMs > 0
                }
                val full = (outcome.finished && resultVisible) || movesSinceFull >= fullEveryMoves
                if (full) movesSinceFull = 0
                savePending = true
                addRegion(full, outcome.changed)
                val effects = ArrayList<FlowEffect>()
                if (outcome.finished) {
                    effects += FlowEffect.ShowResult(resultVisible)
                    if (resultVisible) effects += FlowEffect.SetPen(false)
                }
                effects + waits()
            }
        }
    }

    private fun resultDue(): List<FlowEffect> {
        if (penDown || !resultPending) return emptyList()
        resultPending = false
        resultVisible = true
        clearPending()
        return listOf(
            FlowEffect.CancelTimer(FlowTimer.REDRAW), FlowEffect.ShowResult(true),
            FlowEffect.SetPen(false), FlowEffect.Redraw(full = true, region = null),
        )
    }

    private fun frameShown(): List<FlowEffect> {
        if (!savePending) return emptyList()
        savePending = false
        return listOf(FlowEffect.Save)
    }

    private fun undo(): List<FlowEffect> {
        resultVisible = true
        resultPending = false
        reason = null
        callout = false
        clearPending()
        savePending = true
        return listOf(
            FlowEffect.CancelTimer(FlowTimer.REDRAW), FlowEffect.CancelTimer(FlowTimer.RESULT),
            FlowEffect.ShowResult(false), FlowEffect.SetPen(true), FlowEffect.Redraw(full = false, region = null),
        )
    }

    private fun dialogClosed(restarted: Boolean, over: Boolean): List<FlowEffect> {
        if (!restarted) {
            // Cancel or Back: a finished game keeps its result and the pen stays off; a game still
            // in play gets the pen back (a cancelled Restart mid-game must not freeze it).
            // No SetPen(true) here: the screen switches the pen on only after this redraw is on the
            // panel (GameDialogs.afterClose asks the pen gate and calls PenSession.resumeAfterRedraw),
            // a finished game keeps the pen off.
            return if (over) listOf(FlowEffect.SetPen(false), FlowEffect.Redraw(full = false, region = null))
            else listOf(FlowEffect.Redraw(full = false, region = null))
        }
        resultVisible = true
        resultPending = false
        reason = null
        callout = false
        clearPending()
        movesSinceFull = 0
        savePending = true
        return listOf(
            FlowEffect.CancelTimer(FlowTimer.REDRAW), FlowEffect.CancelTimer(FlowTimer.RESULT),
            FlowEffect.ShowResult(false), FlowEffect.SetPen(true), FlowEffect.Redraw(full = true, region = null),
        )
    }

    /** The screen goes away: no timer may fire; a save still waiting for its frame is written now. */
    private fun stop(): List<FlowEffect> {
        penDown = false
        resultPending = false
        clearPending()
        val effects = arrayListOf<FlowEffect>(
            FlowEffect.CancelTimer(FlowTimer.REDRAW), FlowEffect.CancelTimer(FlowTimer.RESULT),
        )
        if (savePending) {
            savePending = false
            effects += FlowEffect.Save
        }
        return effects
    }

    /** The waits a lift starts: the pending redraw (with its resting wait) and a pending result. */
    private fun waits(): List<FlowEffect> {
        val effects = ArrayList<FlowEffect>()
        if (resultPending) effects += FlowEffect.StartTimer(FlowTimer.RESULT, resultDelayMs)
        if (redrawPending) {
            if (redrawDelayMs > 0) effects += FlowEffect.StartTimer(FlowTimer.REDRAW, redrawDelayMs)
            else effects += flushRedraw()
        }
        return effects
    }

    private fun addRegion(full: Boolean, area: Area?) {
        when {
            full -> { pendingFull = true; pendingAll = true }
            area != null -> pendingRegion = pendingRegion?.union(area) ?: area
        }
    }

    private fun flushRedraw(): List<FlowEffect> {
        val full = pendingFull
        val region = if (pendingAll) null else pendingRegion
        clearPending()
        return listOf(FlowEffect.Redraw(full, region))
    }

    private fun clearPending() {
        pendingFull = false
        pendingAll = false
        pendingRegion = null
    }
}
