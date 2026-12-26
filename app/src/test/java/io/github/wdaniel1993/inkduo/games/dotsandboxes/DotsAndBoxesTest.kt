package io.github.wdaniel1993.inkduo.games.dotsandboxes

import io.github.wdaniel1993.inkduo.core.TestInk.line
import io.github.wdaniel1993.inkduo.core.data.Json
import io.github.wdaniel1993.inkduo.core.data.parseJson
import io.github.wdaniel1993.inkduo.core.data.stringify
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.GameOptions
import io.github.wdaniel1993.inkduo.core.game.MoveResult
import io.github.wdaniel1993.inkduo.core.game.Outcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DotsAndBoxesTest {

    private val board = Area(0f, 0f, 500f, 500f) // 6 dots: 100 px spacing
    private val start = DotsAndBoxes.start(GameOptions(board))
    private val quick = DotsAndBoxes.start(GameOptions(board, mapOf("size" to "2"))) // 2 x 2 dots = 1 box

    /** Draws the edge between dot indices a and b, with the hand-drawn ink a few pixels off the dots. */
    private fun draw(state: DotsAndBoxesState, a: Int, b: Int): DotsAndBoxesState {
        val pa = state.dot(a / state.size, a % state.size)
        val pb = state.dot(b / state.size, b % state.size)
        val move = DotsAndBoxes.readMove(state, listOf(line(pa.x + 4f, pa.y - 3f, pb.x - 2f, pb.y + 5f)))
        return DotsAndBoxes.play(state, (move as MoveResult.Accepted).move)
    }

    @Test
    fun theDefaultBoardIsSixDotsWithTwentyFiveBoxes() {
        assertEquals(6, start.size)
        assertEquals(25, start.owners.size)
        assertEquals(30, start.horizontal.size)
        assertEquals(30, start.vertical.size)
        assertEquals(0, start.turn)
        assertNull(DotsAndBoxes.outcome(start))
    }

    @Test
    fun aStrokeNearTwoNeighbouringDotsIsThatEdge() {
        val a = start.dot(1, 2)
        val b = start.dot(1, 3)
        val result = DotsAndBoxes.readMove(start, listOf(line(a.x + 10f, a.y, b.x - 10f, b.y + 6f)))
        assertEquals(MoveResult.Accepted(Edge(horizontal = true, row = 1, col = 2)), result)
    }

    @Test
    fun diagonalOrDistantDotsAreRefused() {
        val a = start.dot(0, 0)
        val diagonal = start.dot(1, 1)
        assertTrue(DotsAndBoxes.readMove(start, listOf(line(a.x, a.y, diagonal.x, diagonal.y))) is MoveResult.Rejected)
    }

    @Test
    fun aLineThatIsAlreadyDrawnIsRefused() {
        val drawn = draw(start, 0, 1)
        val a = drawn.dot(0, 0)
        val b = drawn.dot(0, 1)
        val result = DotsAndBoxes.readMove(drawn, listOf(line(a.x, a.y, b.x, b.y)))
        assertEquals(MoveResult.Rejected("That line is already drawn"), result)
    }

    @Test
    fun anOpenLineSwitchesTheTurnAndClaimsNothing() {
        val next = draw(start, 0, 1)
        assertEquals(1, next.turn)
        assertEquals(0, next.owners.count { it != null })
    }

    @Test
    fun closingABoxClaimsItAndGivesAnotherTurn() {
        // 2 x 2 dots: dots 0,1 / 2,3. Three open edges alternate the turn, the fourth closes.
        var s = quick
        s = draw(s, 0, 1) // top, player 0
        s = draw(s, 1, 3) // right, player 1
        s = draw(s, 0, 2) // left, player 0
        assertEquals(1, s.turn)
        s = draw(s, 2, 3) // bottom: player 1 closes the box
        assertEquals(listOf(1), s.owners)
        assertEquals("a claimed box gives another turn", 1, s.turn)
        assertEquals(Outcome.Scored(listOf(0, 1)), DotsAndBoxes.outcome(s))
    }

    @Test
    fun oneLineCanCloseTwoBoxes() {
        // 3 x 3 dots: boxes (0,0) and (0,1) share the vertical edge 1-4 (dots numbered row by row).
        var s = DotsAndBoxes.start(GameOptions(board, mapOf("size" to "3")))
        s = draw(s, 0, 1) // h(0,0)
        s = draw(s, 1, 2) // h(0,1)
        s = draw(s, 3, 4) // h(1,0)
        s = draw(s, 4, 5) // h(1,1)
        s = draw(s, 0, 3) // v(0,0)
        s = draw(s, 2, 5) // v(0,2)
        assertEquals("no box is closed yet", 0, s.owners.count { it != null })
        val closer = s.turn
        s = draw(s, 1, 4) // v(0,1): closes box (0,0) and box (0,1) at once
        assertEquals(listOf(closer, closer), listOf(s.owners[0], s.owners[1]))
        assertEquals("two boxes still give one extra turn", closer, s.turn)
    }

    @Test
    fun everyBoxClaimedEndsWithTheScore() {
        var s = quick
        s = draw(s, 0, 1)
        s = draw(s, 1, 3)
        s = draw(s, 2, 3)
        assertEquals(1, s.turn)
        s = draw(s, 0, 2)
        assertEquals(Outcome.Scored(listOf(0, 1)), DotsAndBoxes.outcome(s))
        assertTrue(DotsAndBoxes.readMove(s, listOf(line(0f, 0f, 100f, 0f))) is MoveResult.Rejected)
    }

    @Test
    fun stateSurvivesTheCodec() {
        var s = draw(draw(start, 0, 1), 1, 2)
        s = draw(s, 5, 11)
        val decoded = DotsAndBoxesCodec.decode(parseJson(DotsAndBoxesCodec.encode(s).stringify()))
        assertEquals(s, decoded)
    }

    @Test
    fun theQuickBoardHasNineBoxesAndTheyAllGetClaimed() {
        val n = DotsAndBoxes.QUICK_DOTS
        var s = DotsAndBoxes.start(GameOptions(board, mapOf("size" to n.toString())))
        assertEquals(9, s.owners.size)
        for (r in 0 until n) for (c in 0 until n - 1) s = draw(s, r * n + c, r * n + c + 1)
        for (r in 0 until n - 1) for (c in 0 until n) s = draw(s, r * n + c, (r + 1) * n + c)
        val outcome = DotsAndBoxes.outcome(s) as Outcome.Scored
        assertEquals(9, outcome.scores.sum())
        assertEquals(25, DotsAndBoxes.start(GameOptions(board)).owners.size)
    }

    @Test(expected = IllegalArgumentException::class)
    fun playRejectsAnEdgeOffTheBoard() {
        DotsAndBoxes.play(start, Edge(horizontal = true, row = 0, col = 5))
    }

    @Test(expected = IllegalArgumentException::class)
    fun playRejectsAMoveAfterTheGameIsOver() {
        var s = quick
        s = draw(s, 0, 1)
        s = draw(s, 1, 3)
        s = draw(s, 2, 3)
        s = draw(s, 0, 2)
        DotsAndBoxes.play(s, Edge(horizontal = true, row = 0, col = 0))
    }

    @Test(expected = IllegalArgumentException::class)
    fun theCodecRefusesEdgesThatDoNotFitTheBoard() {
        val broken = start.copy(horizontal = start.horizontal.drop(1))
        DotsAndBoxesCodec.decode(parseJson(DotsAndBoxesCodec.encode(broken).stringify()))
    }

    @Test
    fun theStarterOptionSetsWhoMovesFirstAndSurvivesTheCodec() {
        val second = DotsAndBoxes.start(GameOptions(board, mapOf("size" to "4", "starter" to "1")))
        assertEquals(1, second.turn)
        assertEquals(1, second.starter)
        val decoded = DotsAndBoxesCodec.decode(parseJson(DotsAndBoxesCodec.encode(second).stringify()))
        assertEquals(second, decoded)
    }

    @Test
    fun theTwoBoardSizesKeepSeparateSessions() {
        assertTrue(DotsAndBoxes.sessionKey(DotsAndBoxes.DOTS) != DotsAndBoxes.sessionKey(DotsAndBoxes.QUICK_DOTS))
    }

    @Test
    fun outerDotsStillSnapOnAnInsetBoard() {
        val inset = Area(64f, 64f, 1000f, 1000f)
        val s = DotsAndBoxes.start(GameOptions(inset))
        val a = s.dot(0, 0)
        val b = s.dot(0, 1)
        val result = DotsAndBoxes.readMove(s, listOf(line(a.x + 3f, a.y + 2f, b.x - 4f, b.y + 3f)))
        assertEquals(MoveResult.Accepted(Edge(horizontal = true, row = 0, col = 0)), result)
    }

    @Test
    fun aMissingOrWrongTypedStarterDecodesAsPlayerZero() {
        val second = DotsAndBoxes.start(GameOptions(board, mapOf("size" to "4", "starter" to "1")))
        val encoded = DotsAndBoxesCodec.encode(second) as Json.Obj
        assertEquals(0, DotsAndBoxesCodec.decode(Json.Obj(encoded.fields - "starter")).starter)
        assertEquals(0, DotsAndBoxesCodec.decode(Json.Obj(encoded.fields + ("starter" to Json.Str("first")))).starter)
    }

    @Test
    fun aRematchFlipsTheStarterAndKeepsTheBoardSize() {
        val first = DotsAndBoxes.start(GameOptions(board, mapOf("size" to "4")))
        val second = DotsAndBoxes.rematch(first, board)
        assertEquals(1, second.starter)
        assertEquals(1, second.turn)
        assertEquals(4, second.size)
        assertEquals(0, DotsAndBoxes.rematch(second, board).starter)
    }

    @Test
    fun aClosingLineReportsTheBoxesItClaims() {
        var s = DotsAndBoxes.play(start, Edge(true, 0, 0))
        s = DotsAndBoxes.play(s, Edge(false, 0, 0))
        s = DotsAndBoxes.play(s, Edge(false, 0, 1))
        val before = s
        assertEquals(0, DotsAndBoxes.newBoxes(before, DotsAndBoxes.play(before, Edge(true, 2, 0))))
        assertEquals(1, DotsAndBoxes.newBoxes(before, DotsAndBoxes.play(before, Edge(true, 1, 0))))
        // Both boxes around the shared edge: the left column is closed on both sides.
        // Both boxes of the top row share the vertical edge (0, 1): drawing it closes both.
        var both = start
        for (edge in listOf(
            Edge(true, 0, 0), Edge(true, 1, 0), Edge(false, 0, 0),
            Edge(true, 0, 1), Edge(true, 1, 1), Edge(false, 0, 2),
        )) both = DotsAndBoxes.play(both, edge)
        assertEquals(2, DotsAndBoxes.newBoxes(both, DotsAndBoxes.play(both, Edge(false, 0, 1))))
    }
}
