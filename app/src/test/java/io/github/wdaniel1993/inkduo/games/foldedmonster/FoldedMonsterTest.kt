package io.github.wdaniel1993.inkduo.games.foldedmonster

import io.github.wdaniel1993.inkduo.core.TestInk.line
import io.github.wdaniel1993.inkduo.core.data.parseJson
import io.github.wdaniel1993.inkduo.core.data.stringify
import io.github.wdaniel1993.inkduo.core.game.Area
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FoldedMonsterTest {

    private val board = Area(0f, 0f, 400f, 600f)
    private val start = FoldedMonster.start(board)
    private val part = listOf(line(0f, 0f, 10f, 10f))

    /** Commits [parts] parts, tapping Ready on every handover in between. */
    private fun drawnThrough(state: MonsterState, parts: Int): MonsterState {
        var s = state
        repeat(parts) {
            s = FoldedMonster.commitPart(s, part)
            if (s.phase == MonsterPhase.HANDOVER) s = FoldedMonster.handOver(s)
        }
        return s
    }

    @Test
    fun aDrawsTheHeadUnmaskedAndThePartsAlternate() {
        assertEquals(MonsterPhase.DRAWING, start.phase)
        assertEquals(MonsterPart.HEAD, start.part)
        assertEquals("A draws the head", 0, start.drawer)
        assertFalse(start.masked)
        val afterHead = FoldedMonster.commitPart(start, part)
        assertEquals(MonsterPhase.HANDOVER, afterHead.phase)
        assertEquals("B draws the body", 1, afterHead.drawer)
        assertEquals(MonsterPart.BODY, afterHead.part)
        assertTrue(afterHead.masked)
    }

    @Test
    fun everyHandoverIsMaskedAndTheRevealIsNot() {
        val drawingBody = FoldedMonster.handOver(FoldedMonster.commitPart(start, part))
        assertTrue("drawing the body stays masked", drawingBody.masked)
        assertEquals("B draws the body", 1, drawingBody.drawer)
        val drawingLegs = FoldedMonster.handOver(FoldedMonster.commitPart(drawingBody, part))
        assertTrue("drawing the legs stays masked", drawingLegs.masked)
        assertEquals("A draws the legs", 0, drawingLegs.drawer)
        val reveal = FoldedMonster.commitPart(drawingLegs, part)
        assertEquals(MonsterPhase.REVEAL, reveal.phase)
        assertFalse("the full reveal shows everything", reveal.masked)
        assertEquals(3, reveal.parts.size)
    }

    @Test
    fun theNextRoundStartsWithBAfterAHandover() {
        val named = FoldedMonster.name(drawnThrough(start, 3), "  Grumblebum ")
        assertEquals(1, named.round)
        assertEquals(MonsterPhase.HANDOVER, named.phase)
        assertEquals("the tablet is passed to B before the second monster", 1, named.firstDrawer)
        assertEquals("B draws the head", 1, named.drawer)
        assertTrue(named.masked)
        assertTrue(named.parts.isEmpty())
        assertEquals(listOf("Grumblebum"), named.creatures.map { it.name })
        val ready = FoldedMonster.handOver(named)
        assertEquals(MonsterPhase.DRAWING, ready.phase)
        assertFalse(ready.masked)
        assertEquals(1, ready.drawer)
    }

    @Test
    fun theSecondRoundAlternatesBThenAThenB() {
        val round2 = FoldedMonster.handOver(FoldedMonster.name(drawnThrough(start, 3), "first"))
        assertEquals("B: head", 1, round2.drawer)
        val afterHead = FoldedMonster.handOver(FoldedMonster.commitPart(round2, part))
        assertEquals("A: body", 0, afterHead.drawer)
        val afterBody = FoldedMonster.handOver(FoldedMonster.commitPart(afterHead, part))
        assertEquals("B: legs", 1, afterBody.drawer)
        assertEquals(MonsterPhase.REVEAL, FoldedMonster.commitPart(afterBody, part).phase)
    }

    @Test
    fun bothRoundsEndTheGame() {
        val firstNamed = FoldedMonster.name(drawnThrough(start, 3), "first")
        val secondNamed = FoldedMonster.name(drawnThrough(FoldedMonster.handOver(firstNamed), 3), "second")
        assertEquals(MonsterPhase.DONE, secondNamed.phase)
        assertEquals(listOf("first", "second"), secondNamed.creatures.map { it.name })
    }

    @Test(expected = IllegalArgumentException::class)
    fun aPartNeedsAtLeastOneStroke() {
        FoldedMonster.commitPart(start, emptyList())
    }

    @Test(expected = IllegalArgumentException::class)
    fun readyIsOnlyAcceptedAfterAPartWasCommitted() {
        FoldedMonster.handOver(start)
    }

    @Test
    fun stateSurvivesTheCodec() {
        val state = FoldedMonster.name(drawnThrough(start, 3), "blob")
        val decoded = FoldedMonsterCodec.decode(parseJson(FoldedMonsterCodec.encode(state).stringify()))
        assertEquals(state, decoded)
    }

    @Test(expected = IllegalArgumentException::class)
    fun tooManyPartsAreRefusedByTheCodec() {
        var s = drawnThrough(start, 3)
        val broken = s.copy(parts = s.parts + listOf(part))
        FoldedMonsterCodec.decode(parseJson(FoldedMonsterCodec.encode(broken).stringify()))
    }
}
