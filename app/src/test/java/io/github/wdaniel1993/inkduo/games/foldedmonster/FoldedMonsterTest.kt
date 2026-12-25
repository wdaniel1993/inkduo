package io.github.wdaniel1993.inkduo.games.foldedmonster

import io.github.wdaniel1993.inkduo.core.TestInk.line
import io.github.wdaniel1993.inkduo.core.data.parseJson
import io.github.wdaniel1993.inkduo.core.data.stringify
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.MoveResult
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FoldedMonsterTest {

    private val board = Area(0f, 0f, 400f, 600f)
    private val start = FoldedMonster.start(board)

    /** A stroke inside the zone of the part that is being drawn right now. */
    private fun strokeFor(state: MonsterState): List<Stroke> {
        val y = MonsterGeometry.band(state.partIndex, state.area.height).top + 10f
        return listOf(line(10f, y, 50f, y))
    }

    /** Commits [parts] parts, tapping Ready on every handover in between. */
    private fun drawnThrough(state: MonsterState, parts: Int): MonsterState {
        var s = state
        repeat(parts) {
            s = FoldedMonster.commitPart(s, strokeFor(s))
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
        val afterHead = FoldedMonster.commitPart(start, strokeFor(start))
        assertEquals(MonsterPhase.HANDOVER, afterHead.phase)
        assertEquals("B draws the body", 1, afterHead.drawer)
        assertEquals(MonsterPart.BODY, afterHead.part)
        assertTrue(afterHead.masked)
    }

    @Test
    fun everyHandoverIsMaskedAndTheRevealIsNot() {
        val drawingBody = FoldedMonster.handOver(FoldedMonster.commitPart(start, strokeFor(start)))
        assertTrue("drawing the body stays masked", drawingBody.masked)
        assertEquals("B draws the body", 1, drawingBody.drawer)
        val drawingLegs = FoldedMonster.handOver(FoldedMonster.commitPart(drawingBody, strokeFor(drawingBody)))
        assertTrue("drawing the legs stays masked", drawingLegs.masked)
        assertEquals("A draws the legs", 0, drawingLegs.drawer)
        val reveal = FoldedMonster.commitPart(drawingLegs, strokeFor(drawingLegs))
        assertEquals(MonsterPhase.REVEAL, reveal.phase)
        assertFalse("the full reveal shows everything", reveal.masked)
        assertEquals(3, reveal.parts.size)
    }

    @Test
    fun inkOutsideTheActiveZoneIsRefused() {
        // Head zone is 0..200 (+18 px overlap): a stroke down in the body is refused.
        assertTrue(FoldedMonster.readStroke(start, line(0f, 10f, 50f, 10f)) is MoveResult.Accepted)
        assertEquals(
            MoveResult.Rejected("Stay inside your part of the page"),
            FoldedMonster.readStroke(start, line(0f, 300f, 50f, 300f)),
        )
        // Body zone is 182..418: the overlap at fold 1 is allowed, the middle of the head is not.
        val drawingBody = FoldedMonster.handOver(FoldedMonster.commitPart(start, strokeFor(start)))
        assertTrue(FoldedMonster.readStroke(drawingBody, line(0f, 190f, 50f, 190f)) is MoveResult.Accepted)
        assertTrue(FoldedMonster.readStroke(drawingBody, line(0f, 100f, 50f, 100f)) is MoveResult.Rejected)
        // Legs zone is 382..600: drawing over the body is refused.
        val drawingLegs = FoldedMonster.handOver(FoldedMonster.commitPart(drawingBody, strokeFor(drawingBody)))
        assertTrue(FoldedMonster.readStroke(drawingLegs, line(0f, 590f, 50f, 590f)) is MoveResult.Accepted)
        assertTrue(FoldedMonster.readStroke(drawingLegs, line(0f, 250f, 50f, 250f)) is MoveResult.Rejected)
    }

    @Test(expected = IllegalArgumentException::class)
    fun aCommittedPartHasToStayInsideItsZone() {
        // A stroke crossing out of the head zone is not committed either.
        FoldedMonster.commitPart(start, listOf(line(0f, 10f, 50f, 260f)))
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
        val afterHead = FoldedMonster.handOver(FoldedMonster.commitPart(round2, strokeFor(round2)))
        assertEquals("A: body", 0, afterHead.drawer)
        val afterBody = FoldedMonster.handOver(FoldedMonster.commitPart(afterHead, strokeFor(afterHead)))
        assertEquals("B: legs", 1, afterBody.drawer)
        assertEquals(MonsterPhase.REVEAL, FoldedMonster.commitPart(afterBody, strokeFor(afterBody)).phase)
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
        val s = drawnThrough(start, 3)
        val broken = s.copy(parts = s.parts + listOf(strokeFor(start)))
        FoldedMonsterCodec.decode(parseJson(FoldedMonsterCodec.encode(broken).stringify()))
    }
}
