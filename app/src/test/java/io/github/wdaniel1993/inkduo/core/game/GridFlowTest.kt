package io.github.wdaniel1993.inkduo.core.game

import io.github.wdaniel1993.inkduo.core.TestInk.stroke
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The grid games' pen and redraw timing with a fake clock and event sequences (no Android). Each
 * timing bug found in PR #5 has a sequence here.
 */
class GridFlowTest {

    private val changed = Area(0f, 0f, 100f, 100f)
    private val other = Area(50f, 50f, 150f, 150f)

    /** A fake clock around the flow: arms and fires timers from its effects. */
    private inner class Rig(
        redrawDelayMs: Long = 400,
        resultDelayMs: Long = 1000,
        fullEveryMoves: Int = 15,
        outcomes: ArrayDeque<StrokeOutcome> = ArrayDeque(),
    ) {
        val applied = ArrayList<Stroke>()
        val flow = GridFlow(redrawDelayMs, resultDelayMs, fullEveryMoves) { s ->
            applied += s
            if (outcomes.isEmpty()) StrokeOutcome.Accepted(moved = true, finished = false, changed = changed)
            else outcomes.removeFirst()
        }
        private val timers = mutableMapOf<FlowTimer, Long>()

        fun fire(event: FlowEvent): List<FlowEffect> {
            val out = flow.on(event)
            for (e in out) when (e) {
                is FlowEffect.StartTimer -> timers[e.timer] = event.atMs + e.afterMs
                is FlowEffect.CancelTimer -> timers.remove(e.timer)
                else -> Unit
            }
            return out
        }

        /** Fires every timer due at or before [to], in order. */
        fun advance(to: Long): List<FlowEffect> {
            val out = ArrayList<FlowEffect>()
            while (true) {
                val due = timers.entries.filter { it.value <= to }.minByOrNull { it.value } ?: break
                val at = due.value
                val timer = due.key
                timers.remove(timer)
                out += fire(if (timer == FlowTimer.REDRAW) FlowEvent.RedrawDue(at) else FlowEvent.ResultDue(at))
            }
            return out
        }
    }

    private fun stroke1(): Stroke = stroke(0f, 0f, 10f, 10f)

    @Test
    fun startMakesOneCleanFullRefreshAndTheStrokeWaitsForItsRestThenSaves() {
        val rig = Rig()
        val start = rig.fire(FlowEvent.Start(0, finished = false))
        assertEquals(
            listOf(
                FlowEffect.CancelTimer(FlowTimer.REDRAW), FlowEffect.CancelTimer(FlowTimer.RESULT),
                FlowEffect.SetPen(true), FlowEffect.ShowResult(true), FlowEffect.Redraw(true, null),
            ),
            start,
        )
        assertEquals(
            listOf(FlowEffect.CancelTimer(FlowTimer.REDRAW), FlowEffect.CancelTimer(FlowTimer.RESULT)),
            rig.fire(FlowEvent.PenDown(50)),
        )
        assertEquals(listOf(FlowEffect.StartTimer(FlowTimer.REDRAW, 400)), rig.fire(FlowEvent.PenUp(60, stroke1())))
        assertEquals("nothing is saved before the frame is on screen", emptyList<FlowEffect>(), rig.advance(100))
        assertEquals(listOf(FlowEffect.Redraw(false, changed)), rig.advance(460))
        assertEquals(listOf(FlowEffect.Save), rig.fire(FlowEvent.FrameShown(480)))
        assertEquals("saved once", emptyList<FlowEffect>(), rig.fire(FlowEvent.FrameShown(500)))
    }

    @Test
    fun aSecondStrokeThatStartsAt300MsAndEndsAt700MsIsNotCutByTheRedraw() {
        val rig = Rig()
        rig.fire(FlowEvent.Start(0))
        rig.fire(FlowEvent.PenDown(10))
        rig.fire(FlowEvent.PenUp(20, stroke1()))
        // The pen goes down again 300 ms after the first stroke and stays down until 700 ms.
        assertEquals(
            listOf(FlowEffect.CancelTimer(FlowTimer.REDRAW), FlowEffect.CancelTimer(FlowTimer.RESULT)),
            rig.fire(FlowEvent.PenDown(320)),
        )
        assertEquals("a redraw due while the pen is down does nothing", emptyList<FlowEffect>(), rig.fire(FlowEvent.RedrawDue(420)))
        assertEquals(listOf(FlowEffect.StartTimer(FlowTimer.REDRAW, 400)), rig.fire(FlowEvent.PenUp(720, stroke(20f, 20f, 40f, 40f))))
        assertEquals(2, rig.applied.size)
        assertEquals(listOf(FlowEffect.Redraw(false, changed.union(changed))), rig.advance(1120))
    }

    @Test
    fun theSecondLegOfAWinningMarkAt300To700MsKeepsBothStrokesAndRestartsTheResult() {
        val rig = Rig(outcomes = ArrayDeque(listOf(
            StrokeOutcome.Accepted(moved = true, finished = true, changed = changed),
            StrokeOutcome.Accepted(moved = false, finished = true, changed = changed),
        )))
        rig.fire(FlowEvent.Start(0))
        rig.fire(FlowEvent.PenDown(10))
        val first = rig.fire(FlowEvent.PenUp(20, stroke1()))
        assertEquals(FlowEffect.ShowResult(false), first.first())
        assertTrue(first.contains(FlowEffect.StartTimer(FlowTimer.RESULT, 1000)))
        assertTrue(first.contains(FlowEffect.StartTimer(FlowTimer.REDRAW, 400)))
        assertFalse("the pen stays on while the result waits", first.contains(FlowEffect.SetPen(false)))
        rig.fire(FlowEvent.PenDown(320))
        val second = rig.fire(FlowEvent.PenUp(720, stroke(20f, 20f, 40f, 40f)))
        assertEquals(2, rig.applied.size)
        assertTrue(second.contains(FlowEffect.StartTimer(FlowTimer.RESULT, 1000)))
        assertEquals("the redraw comes at 720 + 400", listOf(FlowEffect.Redraw(false, changed.union(changed))), rig.advance(1120))
        assertEquals("the result is not shown yet", emptyList<FlowEffect>(), rig.advance(1600))
        assertEquals(
            listOf(
                FlowEffect.CancelTimer(FlowTimer.REDRAW), FlowEffect.ShowResult(true),
                FlowEffect.SetPen(false), FlowEffect.Redraw(true, null),
            ),
            rig.advance(1720),
        )
        assertTrue(rig.flow.resultVisible)
        assertFalse(rig.flow.penDown)
    }

    @Test
    fun aRefusedStrokeRestartsTheWaitsToo() {
        val rig = Rig(outcomes = ArrayDeque(listOf(
            StrokeOutcome.Accepted(moved = true, finished = true, changed = changed),
            StrokeOutcome.Refused("That cell is taken", other),
        )))
        rig.fire(FlowEvent.Start(0))
        rig.fire(FlowEvent.PenDown(10))
        rig.fire(FlowEvent.PenUp(20, stroke1()))
        rig.fire(FlowEvent.PenDown(320))
        val refused = rig.fire(FlowEvent.PenUp(720, stroke(20f, 20f, 40f, 40f)))
        assertEquals(
            listOf(
                FlowEffect.ShowReason("That cell is taken"),
                FlowEffect.StartTimer(FlowTimer.RESULT, 1000),
                FlowEffect.StartTimer(FlowTimer.REDRAW, 400),
            ),
            refused,
        )
        assertEquals("covers the winning stroke's pending area too", listOf(FlowEffect.Redraw(false, changed.union(other))), rig.advance(1120))
        assertTrue(rig.advance(1720).contains(FlowEffect.ShowResult(true)))
    }

    @Test
    fun aResultNeverShowsAndARedrawNeverFiresWhileThePenIsDown() {
        val rig = Rig(outcomes = ArrayDeque(listOf(
            StrokeOutcome.Accepted(moved = true, finished = true, changed = changed),
            StrokeOutcome.Accepted(moved = false, finished = true, changed = changed),
        )))
        rig.fire(FlowEvent.Start(0))
        rig.fire(FlowEvent.PenDown(10))
        rig.fire(FlowEvent.PenUp(20, stroke1()))
        rig.fire(FlowEvent.PenDown(300))
        assertEquals("a late result due while the pen is down is ignored", emptyList<FlowEffect>(), rig.fire(FlowEvent.ResultDue(1020)))
        assertFalse(rig.flow.resultVisible)
        assertTrue(rig.fire(FlowEvent.PenUp(1200, stroke(20f, 20f, 40f, 40f))).contains(FlowEffect.StartTimer(FlowTimer.RESULT, 1000)))
        assertTrue(rig.advance(2220).contains(FlowEffect.ShowResult(true)))
    }

    @Test
    fun stopWritesAMoveThatIsStillWaitingForItsFrame() {
        val rig = Rig()
        rig.fire(FlowEvent.Start(0))
        rig.fire(FlowEvent.PenDown(10))
        rig.fire(FlowEvent.PenUp(20, stroke1()))
        assertEquals(
            listOf(FlowEffect.CancelTimer(FlowTimer.REDRAW), FlowEffect.CancelTimer(FlowTimer.RESULT), FlowEffect.Save),
            rig.fire(FlowEvent.Stop(100)),
        )
        assertEquals("nothing left to save", emptyList<FlowEffect>(), rig.fire(FlowEvent.FrameShown(200)))
        // A stop with nothing pending saves nothing.
        val clean = Rig()
        clean.fire(FlowEvent.Start(0))
        clean.fire(FlowEvent.FrameShown(10))
        assertEquals(
            listOf(FlowEffect.CancelTimer(FlowTimer.REDRAW), FlowEffect.CancelTimer(FlowTimer.RESULT)),
            clean.fire(FlowEvent.Stop(20)),
        )
    }

    @Test
    fun cancelInTheDialogKeepsThePenOffAndRestartTurnsItOn() {
        val rig = Rig()
        rig.fire(FlowEvent.Start(0, finished = true))
        assertTrue(rig.flow.resultVisible)
        assertEquals(listOf(FlowEffect.SetPen(false)), rig.fire(FlowEvent.DialogOpened(10)))
        val cancelled = rig.fire(FlowEvent.DialogClosed(20, restarted = false, over = true))
        assertEquals(listOf(FlowEffect.SetPen(false), FlowEffect.Redraw(false, null)), cancelled)
        assertFalse("the pen is never switched back on for a finished game", cancelled.contains(FlowEffect.SetPen(true)))
        val restarted = rig.fire(FlowEvent.DialogClosed(30, restarted = true))
        assertTrue(restarted.contains(FlowEffect.SetPen(true)))
        assertTrue(restarted.contains(FlowEffect.Redraw(true, null)))
        assertTrue(restarted.contains(FlowEffect.ShowResult(false)))
        assertEquals(listOf(FlowEffect.Save), rig.fire(FlowEvent.FrameShown(40)))
    }

    @Test
    fun cancelMidGameGivesThePenBackAndRedrawsTheBoard() {
        val rig = Rig()
        rig.fire(FlowEvent.Start(0))
        rig.fire(FlowEvent.DialogOpened(10))
        val cancelled = rig.fire(FlowEvent.DialogClosed(20, restarted = false, over = false))
        assertEquals(
            "a cancelled Restart mid-game redraws and emits no SetPen (the screen resumes the pen after the frame)",
            listOf(FlowEffect.Redraw(false, null)),
            cancelled,
        )
        assertFalse("no immediate SetPen(true) before the refresh", cancelled.contains(FlowEffect.SetPen(true)))
    }

    @Test
    fun undoClearsTheTimersAndTheResultAndSavesAfterTheFrame() {
        val rig = Rig(outcomes = ArrayDeque(listOf(StrokeOutcome.Accepted(moved = true, finished = true, changed = changed))))
        rig.fire(FlowEvent.Start(0))
        rig.fire(FlowEvent.PenDown(10))
        rig.fire(FlowEvent.PenUp(20, stroke1()))
        rig.advance(1020)
        assertTrue(rig.flow.resultVisible)
        assertEquals(
            listOf(
                FlowEffect.CancelTimer(FlowTimer.REDRAW), FlowEffect.CancelTimer(FlowTimer.RESULT),
                FlowEffect.ShowResult(false), FlowEffect.SetPen(true), FlowEffect.Redraw(false, null),
            ),
            rig.fire(FlowEvent.Undo(1100)),
        )
        assertEquals(emptyList<FlowEffect>(), rig.advance(5000))
        assertEquals(listOf(FlowEffect.Save), rig.fire(FlowEvent.FrameShown(1120)))
    }

    @Test
    fun aFinishedGameWithoutADelayShowsItsResultAtOnceAndPausesThePen() {
        val rig = Rig(resultDelayMs = 0, outcomes = ArrayDeque(listOf(StrokeOutcome.Accepted(moved = true, finished = true, changed = changed))))
        rig.fire(FlowEvent.Start(0))
        rig.fire(FlowEvent.PenDown(10))
        assertEquals(
            listOf(
                FlowEffect.ShowResult(true), FlowEffect.SetPen(false),
                FlowEffect.StartTimer(FlowTimer.REDRAW, 400),
            ),
            rig.fire(FlowEvent.PenUp(20, stroke1())),
        )
        assertEquals(listOf(FlowEffect.Redraw(true, null)), rig.advance(420))
    }

    @Test
    fun everyFifteenthMoveGetsAFullRefresh() {
        val rig = Rig(redrawDelayMs = 0)
        rig.fire(FlowEvent.Start(0))
        var at = 10L
        var last: List<FlowEffect> = emptyList()
        repeat(15) {
            rig.fire(FlowEvent.PenDown(at))
            last = rig.fire(FlowEvent.PenUp(at + 5, stroke(0f, 0f, 10f, 10f)))
            at += 100
        }
        assertEquals("the 15th move gets a full refresh", listOf(FlowEffect.Redraw(true, null)), last)
    }

    @Test
    fun aStartOnARunningGameLeavesThePenOn() {
        val rig = Rig()
        val start = rig.fire(FlowEvent.Start(0, finished = false))
        assertTrue(start.contains(FlowEffect.SetPen(true)))
    }

    @Test
    fun aRefusedReasonStaysUntilTheNextAcceptedStroke() {
        val rig = Rig(outcomes = ArrayDeque(listOf(
            StrokeOutcome.Refused("Start the line on a dot", other),
            StrokeOutcome.Accepted(moved = true, finished = false, changed = changed),
        )))
        rig.fire(FlowEvent.Start(0))
        rig.fire(FlowEvent.PenDown(10))
        assertEquals(FlowEffect.ShowReason("Start the line on a dot"), rig.fire(FlowEvent.PenUp(20, stroke1())).first())
        assertEquals("Start the line on a dot", rig.flow.reason)
        assertEquals(listOf(FlowEffect.Redraw(false, other)), rig.advance(420))
        assertEquals("still in the status line after the redraw", "Start the line on a dot", rig.flow.reason)
        rig.fire(FlowEvent.PenDown(500))
        rig.fire(FlowEvent.PenUp(510, stroke(0f, 0f, 10f, 10f)))
        assertNull("an accepted stroke clears the reason", rig.flow.reason)
    }

    @Test
    fun theReasonIsClearedByUndoANewGameAndARestart() {
        fun refused(): Rig {
            val rig = Rig(outcomes = ArrayDeque(listOf(StrokeOutcome.Refused("That line is already drawn", other))))
            rig.fire(FlowEvent.Start(0))
            rig.fire(FlowEvent.PenDown(10))
            rig.fire(FlowEvent.PenUp(20, stroke1()))
            assertEquals("That line is already drawn", rig.flow.reason)
            return rig
        }
        val undo = refused()
        undo.fire(FlowEvent.Undo(1000))
        assertNull("Undo clears the reason", undo.flow.reason)
        val newGame = refused()
        newGame.fire(FlowEvent.DialogClosed(1000, restarted = true))
        assertNull("a new game clears the reason", newGame.flow.reason)
        val cancel = refused()
        cancel.fire(FlowEvent.DialogClosed(1000, restarted = false))
        assertEquals("Cancel keeps the reason", "That line is already drawn", cancel.flow.reason)
        val restart = refused()
        restart.fire(FlowEvent.Start(1000, finished = false))
        assertNull("a restart clears the reason", restart.flow.reason)
    }
}
