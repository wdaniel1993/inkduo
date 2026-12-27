package io.github.wdaniel1993.inkduo.games.squiggle

import io.github.wdaniel1993.inkduo.core.TestInk.line
import io.github.wdaniel1993.inkduo.core.data.parseJson
import io.github.wdaniel1993.inkduo.core.data.stringify
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.InkStyle
import io.github.wdaniel1993.inkduo.core.game.MoveResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SquiggleTest {

    private val board = Area(0f, 0f, 400f, 300f) // min side 300: shortest squiggle 36 px
    private val start = Squiggle.start(board)

    /** A squiggle of the given length, drawn horizontally. */
    private fun longEnough(length: Float) = line(10f, 10f, 10f + length, 10f)

    /** An accepted squiggle plus the handover Ready tap. */
    private fun handedOver(state: SquiggleState): SquiggleState =
        Squiggle.ready(
            (Squiggle.done((Squiggle.addSquiggle(state, longEnough(60f)) as MoveResult.Accepted).move) as MoveResult.Accepted).move,
        )

    @Test
    fun aStartsWithTheSquiggleAndBAdds() {
        assertEquals(0, start.squigglePlayer)
        assertEquals(1, start.partner)
        assertEquals(SquigglePhase.SQUIGGLE, start.phase)
    }

    @Test
    fun aStrokeThatIsTooShortIsRejectedWithGoABitWilder() {
        val result = Squiggle.addSquiggle(start, longEnough(20f))
        assertEquals(MoveResult.Rejected("Go a bit wilder"), result)
        val accepted = Squiggle.addSquiggle(start, longEnough(60f))
        assertTrue(accepted is MoveResult.Accepted)
    }

    @Test
    fun liftingThePenDoesNotEndTheSquiggleTurnUndoAndDoneDecide() {
        val drawn = (Squiggle.addSquiggle(start, longEnough(60f)) as MoveResult.Accepted).move
        // Still the same player's turn, one line only.
        assertEquals(SquigglePhase.SQUIGGLE, drawn.phase)
        assertEquals(MoveResult.Rejected("One line only — Undo or Done"), Squiggle.addSquiggle(drawn, longEnough(80f)))
        // Undo takes the line back, so it can be drawn again.
        val back = Squiggle.undoSquiggle(drawn)
        assertEquals(SquigglePhase.SQUIGGLE, back.phase)
        assertNull(back.squiggle)
        assertTrue(Squiggle.addSquiggle(back, longEnough(80f)) is MoveResult.Accepted)
        // Done without a line is refused with a hint; Done with a line hands over.
        assertEquals(MoveResult.Rejected("Draw one squiggle first"), Squiggle.done(back))
        val handed = (Squiggle.done(drawn) as MoveResult.Accepted).move
        assertEquals(SquigglePhase.HANDOVER, handed.phase)
        assertTrue(handed.additions.isEmpty())
        // "Back to drawing" on the handover page returns to the same squiggle.
        val returned = Squiggle.back(handed)
        assertEquals(SquigglePhase.SQUIGGLE, returned.phase)
        assertEquals(drawn.squiggle, returned.squiggle)
        assertEquals(SquigglePhase.ADD, Squiggle.ready(handed).phase)
        assertTrue(Squiggle.addSquiggle(Squiggle.ready(handed), longEnough(80f)) is MoveResult.Rejected)
    }

    @Test
    fun thePartnerAddsManyStrokesThenTitlesThePicture() {
        var s = handedOver(start)
        s = Squiggle.add(s, line(0f, 0f, 5f, 5f))
        s = Squiggle.add(s, line(5f, 5f, 10f, 10f))
        assertEquals(2, s.additions.size)
        s = Squiggle.finish(s, "  A very odd cat ")
        assertEquals(1, s.pictures.size)
        assertEquals("A very odd cat", s.pictures[0].title)
        assertEquals(2, s.pictures[0].additions.size)
    }

    @Test
    fun theSecondPictureSwapsTheRolesAndThenTheGameIsDone() {
        var s = Squiggle.finish(handedOver(start), "first")
        assertEquals(1, s.round)
        assertEquals(SquigglePhase.SQUIGGLE, s.phase)
        assertEquals("round 1: B draws the squiggle", 1, s.squigglePlayer)
        assertEquals(0, s.partner)
        assertNull(s.squiggle)
        s = Squiggle.finish(handedOver(s), "second")
        assertEquals(SquigglePhase.DONE, s.phase)
        assertEquals(listOf("first", "second"), s.pictures.map { it.title })
    }

    @Test
    fun layersKeepTheSquiggleHeavier() {
        val s = Squiggle.finish(Squiggle.add(handedOver(start), line(0f, 0f, 5f, 5f)), "cat")
        val layers = Squiggle.layers(s.pictures.single())
        assertEquals(2, layers.size)
        assertEquals(InkStyle.HEAVY, layers[0].style)
        assertEquals(InkStyle.SOLID, layers[1].style)
    }

    @Test
    fun stateSurvivesTheCodec() {
        var s = Squiggle.add(handedOver(start), line(1f, 2f, 3f, 4f))
        s = Squiggle.finish(s, "cat")
        s = (Squiggle.addSquiggle(s, longEnough(70f)) as MoveResult.Accepted).move
        val decoded = SquiggleCodec.decode(parseJson(SquiggleCodec.encode(s).stringify()))
        assertEquals(s, decoded)
    }

    @Test(expected = IllegalArgumentException::class)
    fun aPictureInProgressWithoutItsSquiggleIsNotDecoded() {
        val broken = SquiggleState(board, round = 0, phase = SquigglePhase.ADD, squiggle = null)
        SquiggleCodec.decode(parseJson(SquiggleCodec.encode(broken).stringify()))
    }
}
