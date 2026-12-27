package io.github.wdaniel1993.inkduo.games.sim

import io.github.wdaniel1993.inkduo.core.TestInk.line
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.GameOptions
import io.github.wdaniel1993.inkduo.core.game.MoveResult
import io.github.wdaniel1993.inkduo.core.game.Outcome
import io.github.wdaniel1993.inkduo.core.ink.InkPoint
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Rules of Sim on six dots. */
class SimTest {

    private val area = Area(0f, 0f, 600f, 600f)
    private val start = Sim.start(GameOptions(area))

    private fun stroke(state: SimState, a: Int, b: Int): List<Stroke> {
        val pa = state.dot(a)
        val pb = state.dot(b)
        return listOf(Stroke(listOf(InkPoint(pa.x, pa.y, 1f), InkPoint(pb.x, pb.y, 1f))))
    }

    private fun play(state: SimState, a: Int, b: Int): SimState {
        val result = Sim.readMove(state, stroke(state, a, b))
        assertTrue("line $a-$b should be accepted, was $result", result is MoveResult.Accepted)
        return Sim.play(state, (result as MoveResult.Accepted).move)
    }

    @Test
    fun theCircleStartsEmptyWithFifteenLines() {
        assertTrue(start.edges.all { it == null })
        assertEquals(15, SimState.PAIRS.size)
        assertEquals(0, start.turn)
        assertNull(start.loser)
        assertNull(Sim.outcome(start))
    }

    @Test
    fun aLineBetweenTwoDotsIsClaimedAndTheTurnPasses() {
        val result = Sim.readMove(start, stroke(start, 0, 2))
        assertEquals(MoveResult.Accepted(SimEdge(0, 2)), result)
        val next = Sim.play(start, SimEdge(0, 2))
        assertEquals(0, next.owner(0, 2))
        assertEquals(1, next.turn)
        assertTrue(next.has(SimEdge(2, 0)))
    }

    @Test
    fun linesOffTheDotsToTheSameDotOrAlreadyDrawnAreRefused() {
        assertEquals(MoveResult.Rejected("Start the line on a dot"), Sim.readMove(start, listOf(line(5f, 5f, 300f, 300f))))
        assertEquals(
            MoveResult.Rejected("End the line on a dot"),
            Sim.readMove(start, listOf(Stroke(listOf(InkPoint(start.dot(0).x, start.dot(0).y, 1f), InkPoint(5f, 5f, 1f))))),
        )
        assertEquals(MoveResult.Rejected("Join two different dots"), Sim.readMove(start, listOf(
            Stroke(listOf(InkPoint(start.dot(1).x, start.dot(1).y, 1f), InkPoint(start.dot(1).x + 1f, start.dot(1).y + 1f, 1f))),
        )))
        val used = Sim.play(start, SimEdge(0, 1))
        assertEquals(MoveResult.Rejected("That line is already drawn"), Sim.readMove(used, stroke(used, 1, 0)))
    }

    @Test
    fun completingATriangleWithYourOwnLinesLosesAndTheTriangleIsShown() {
        // Fox draws 0-1 and 1-2; Owl draws 0-3 and 3-4; Fox draws 0-2 and closes his own triangle.
        var s = play(start, 0, 1)
        s = play(s, 0, 3)
        s = play(s, 1, 2)
        s = play(s, 3, 4)
        assertNull(s.loser)
        s = play(s, 0, 2)
        assertEquals("Fox completed the triangle 0-1-2", 0, s.loser)
        assertEquals(setOf(0, 1, 2), s.triangle?.toSet())
        assertEquals("the turn does not pass after the loss", 0, s.turn)
        assertEquals(Outcome.Winner(1), Sim.outcome(s))
        assertEquals(MoveResult.Rejected("The game is over"), Sim.readMove(s, stroke(s, 4, 5)))
    }

    @Test
    fun aTriangleOfMixedOwnersIsHarmless() {
        // 0-1, 1-2 Fox; 0-2 Owl: each has two lines, nobody has a triangle.
        var s = play(start, 0, 1)
        s = play(s, 0, 2)
        s = play(s, 1, 2)
        assertNull(s.loser)
        assertNull(Sim.outcome(s))
    }

    @Test
    fun everyGameOnSixDotsEndsInATriangle() {
        // Ramsey: K6 cannot be two-coloured without a monochromatic triangle. Play every line in
        // turn until someone loses; it must happen on or before the 15th line.
        var s = start
        var linesDrawn = 0
        outer@ for ((a, b) in SimState.PAIRS) {
            if (Sim.outcome(s) != null) break
            s = play(s, a, b)
            linesDrawn++
            if (s.loser != null) break@outer
        }
        assertTrue("a triangle must appear", s.loser != null)
        assertEquals("and the game is over", true, Sim.outcome(s) is Outcome.Winner)
        assertTrue(linesDrawn <= 15)
    }

    @Test
    fun rematchSwapsTheStarterAndEmptiesTheCircle() {
        val again = Sim.rematch(play(start, 0, 1))
        assertEquals(1, again.starter)
        assertEquals(1, again.turn)
        assertTrue(again.edges.all { it == null })
        assertNull(again.loser)
    }

    private fun triangleOfTheOthersCheck(s: SimState): SimState = s

    @Test
    fun theCodecRoundTripsAndRefusesBrokenStates() {
        var s = play(start, 0, 1) // Fox
        s = play(s, 4, 5) // Owl
        s = play(s, 1, 3) // Fox
        s = play(s, 2, 4) // Owl
        s = play(s, 0, 3) // Fox closes 0-1-3 and loses
        assertEquals(0, s.loser)
        assertEquals(s, SimCodec.decode(SimCodec.encode(s)))
        val tooFew = SimCodec.encode(s).let { json ->
            val o = json as io.github.wdaniel1993.inkduo.core.data.Json.Obj
            io.github.wdaniel1993.inkduo.core.data.obj(
                "area" to o.fields.getValue("area"),
                "edges" to io.github.wdaniel1993.inkduo.core.data.arr(List(14) { io.github.wdaniel1993.inkduo.core.data.Json.Null }),
                "turn" to o.fields.getValue("turn"),
                "loser" to io.github.wdaniel1993.inkduo.core.data.Json.Null,
                "triangle" to io.github.wdaniel1993.inkduo.core.data.arr(emptyList()),
                "starter" to o.fields.getValue("starter"),
            )
        }
        assertTrue("14 lines is not a Sim board", runCatching { SimCodec.decode(tooFew) }.isFailure)
        val loserWithoutTriangle = s.copy(triangle = null)
        assertTrue("a loser needs the triangle", runCatching { SimCodec.decode(SimCodec.encode(loserWithoutTriangle)) }.isFailure)
        val triangleWithoutLoser = s.copy(loser = null)
        assertTrue("a triangle needs its loser", runCatching { SimCodec.decode(SimCodec.encode(triangleWithoutLoser)) }.isFailure)
        val triangleOfTheOther = s.copy(loser = 1)
        assertTrue("the triangle's lines must belong to the loser", runCatching { SimCodec.decode(SimCodec.encode(triangleOfTheOthersCheck(s))) }.let {
            // edges stay Fox's while loser says Owl
            runCatching { SimCodec.decode(SimCodec.encode(triangleOfTheOther)) }.isFailure
        })
        val noLoss = s.copy(loser = null, triangle = null)
        assertEquals("a finished-without-a-loss board is fine", noLoss, SimCodec.decode(SimCodec.encode(noLoss)))
    }
}
