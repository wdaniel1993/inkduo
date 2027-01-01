package io.github.wdaniel1993.inkduo.games.foldedmonster

import io.github.wdaniel1993.inkduo.core.TestInk.line
import io.github.wdaniel1993.inkduo.core.data.parseJson
import io.github.wdaniel1993.inkduo.core.data.stringify
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.InkStyle
import io.github.wdaniel1993.inkduo.core.game.MoveResult
import io.github.wdaniel1993.inkduo.core.ink.MaskGeometry
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
        assertNull("the head has no fold above it", FoldedMonster.visibleStrip(start, 600))
        val afterHead = FoldedMonster.commitPart(start, strokeFor(start))
        assertEquals(MonsterPhase.HANDOVER, afterHead.phase)
        assertEquals("B draws the body", 1, afterHead.drawer)
        assertEquals(MonsterPart.BODY, afterHead.part)
        assertEquals("the body sees the first fold", MaskGeometry.Strip(185, 215), FoldedMonster.visibleStrip(afterHead, 600))
    }

    @Test
    fun everyHandoverIsMaskedAndTheRevealIsNot() {
        val drawingBody = FoldedMonster.handOver(FoldedMonster.commitPart(start, strokeFor(start)))
        assertEquals("drawing the body shows the first fold", MaskGeometry.Strip(185, 215), FoldedMonster.visibleStrip(drawingBody, 600))
        assertEquals("B draws the body", 1, drawingBody.drawer)
        val drawingLegs = FoldedMonster.handOver(FoldedMonster.commitPart(drawingBody, strokeFor(drawingBody)))
        assertEquals("drawing the legs shows the second fold", MaskGeometry.Strip(385, 415), FoldedMonster.visibleStrip(drawingLegs, 600))
        assertEquals("A draws the legs", 0, drawingLegs.drawer)
        val reveal = FoldedMonster.commitPart(drawingLegs, strokeFor(drawingLegs))
        assertEquals(MonsterPhase.REVEAL, reveal.phase)
        assertNull("the full reveal shows everything", FoldedMonster.visibleStrip(reveal, 600))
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

    @Test
    fun aMonsterFittedIntoAnotherWindowTakesInkAtItsOwnOffset() {
        // A 400 x 600 area that sits 120 px down the board: what a fitted restore from a wide window gives.
        val area = Area(60f, 120f, 460f, 720f)
        val fitted = FoldedMonster.start(area)
        val head = MonsterGeometry.band(0, area)
        assertEquals("the head band starts at the area's top", 120f, head.top, 0.01f)
        assertTrue("the head takes ink in its own band", FoldedMonster.readStroke(fitted, line(80f, 130f, 200f, 130f)) is MoveResult.Accepted)
        assertTrue("the margin above the area is not the head", FoldedMonster.readStroke(fitted, line(80f, 60f, 200f, 60f)) is MoveResult.Rejected)
        val afterHead = FoldedMonster.commitPart(fitted, listOf(line(80f, 130f, 200f, 130f)))
        assertEquals(MonsterPhase.HANDOVER, afterHead.phase)
        assertEquals("the visible fold strip sits at the area's rows", MaskGeometry.Strip(305, 335), FoldedMonster.visibleStrip(afterHead))
        val body = FoldedMonster.handOver(afterHead)
        assertTrue("the body takes ink at the fold overlap", FoldedMonster.readStroke(body, line(80f, 310f, 200f, 310f)) is MoveResult.Accepted)
        assertTrue("and not far above the fold", FoldedMonster.readStroke(body, line(80f, 200f, 200f, 200f)) is MoveResult.Rejected)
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
        assertNull("the second monster starts with a clean page", FoldedMonster.visibleStrip(named, 600))
        assertTrue(named.parts.isEmpty())
        assertEquals(listOf("Grumblebum"), named.creatures.map { it.name })
        val ready = FoldedMonster.handOver(named)
        assertEquals(MonsterPhase.DRAWING, ready.phase)
        assertNull(FoldedMonster.visibleStrip(ready, 600))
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
    fun layersKeepTheStyleOfEachDrawer() {
        val named = FoldedMonster.name(drawnThrough(start, 3), "blob")
        val layers = FoldedMonster.layers(named.creatures.single())
        assertEquals("all layers are solid, both players", listOf(InkStyle.SOLID, InkStyle.SOLID, InkStyle.SOLID), layers.map { it.style })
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
