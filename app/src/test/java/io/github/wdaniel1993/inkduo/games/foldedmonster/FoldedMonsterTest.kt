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
    fun theNextRoundStartsWithB() {
        val revealed = drawnThrough(start, 3)
        val round2 = FoldedMonster.name(revealed, "  Grumblebum ")
        assertEquals(1, round2.round)
        assertEquals("B starts the second monster", 1, round2.firstDrawer)
        assertEquals("B draws the head", 1, round2.drawer)
        assertEquals(MonsterPhase.DRAWING, round2.phase)
        assertTrue(round2.parts.isEmpty())
        assertFalse(round2.masked)
        assertEquals(listOf("Grumblebum"), round2.creatures.map { it.name })
    }

    @Test
    fun bothRoundsEndTheGame() {
        val first = FoldedMonster.name(drawnThrough(start, 3), "first")
        val second = FoldedMonster.name(drawnThrough(first, 3), "second")
        assertEquals(MonsterPhase.DONE, second.phase)
        assertEquals(listOf("first", "second"), second.creatures.map { it.name })
        assertEquals("round 2 parts belong to B, A, B", listOf(1, 0, 1), second.creatures[1].parts.indices.map { (second.creatures[1].firstDrawer + it) % 2 })
    }

    @Test(expected = IllegalArgumentException::class)
    fun aPartNeedsAtLeastOneStroke() {
        FoldedMonster.commitPart(start, emptyList())
    }

    @Test
    fun stateSurvivesTheCodec() {
        val state = FoldedMonster.name(drawnThrough(start, 3), "blob")
        val decoded = FoldedMonsterCodec.decode(parseJson(FoldedMonsterCodec.encode(state).stringify()))
        assertEquals(state, decoded)
    }
}
