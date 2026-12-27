package io.github.wdaniel1993.inkduo.games.papersoccer

import io.github.wdaniel1993.inkduo.core.TestInk.line
import io.github.wdaniel1993.inkduo.core.data.Json
import io.github.wdaniel1993.inkduo.core.data.parseJson
import io.github.wdaniel1993.inkduo.core.data.stringify
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.GameOptions
import io.github.wdaniel1993.inkduo.core.game.MoveResult
import io.github.wdaniel1993.inkduo.core.game.Outcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PaperSoccerTest {

    private val board = Area(0f, 0f, 800f, 1000f) // 8 x 10 squares: pitch points every 100 px
    private val start = PaperSoccer.start(GameOptions(board))
    private val centre = start.index(4, 5) // 49

    private fun moving(state: PaperSoccerState, name: String, toX: Int, toY: Int): MoveResult<SoccerMove> {
        val from = state.point(state.ball)
        val to = state.point(state.index(toX, toY))
        return PaperSoccer.readMove(state, listOf(line(from.x, from.y, to.x, to.y)))
    }

    private fun move(state: PaperSoccerState, toX: Int, toY: Int): PaperSoccerState {
        val result = moving(state, "move", toX, toY)
        return PaperSoccer.play(state, (result as MoveResult.Accepted).move)
    }

    @Test
    fun theBallStartsInTheCentreOnAnEightByTenPitch() {
        assertEquals(8, start.cols)
        assertEquals(10, start.rows)
        assertEquals(centre, start.ball)
        assertEquals(0, start.turn)
        assertEquals(3, start.goalFrom)
        assertEquals(5, start.goalTo)
        assertNull(PaperSoccer.outcome(start))
        assertTrue(PaperSoccer.legalMoves(start).size == 8)
    }

    @Test
    fun aStrokeFromTheBallToOneNeighbourIsAMove() {
        assertEquals(MoveResult.Accepted(SoccerMove(centre, start.index(4, 4))), moving(start, "up", 4, 4))
    }

    @Test
    fun theLineHasToStartAtTheBall() {
        val a = start.point(start.index(3, 5))
        val b = start.point(start.index(2, 5))
        val result = PaperSoccer.readMove(start, listOf(line(a.x, a.y, b.x, b.y)))
        assertEquals(MoveResult.Rejected("Start the line at the ball"), result)
    }

    @Test
    fun aPointTwoStepsAwayIsNotAMove() {
        assertEquals(true, moving(start, "too far", 2, 5) is MoveResult.Rejected)
    }

    @Test
    fun movingAlongTheBorderIsNotAllowed() {
        val onBorder = start.copy(ball = start.index(0, 3))
        assertEquals(MoveResult.Rejected("You cannot move along the border"), moving(onBorder, "along", 0, 2))
    }

    @Test
    fun aLineCanBeUsedOnlyOnce() {
        val used = start.copy(used = listOf(PaperSoccerState.key(centre, start.index(4, 4))))
        assertEquals(MoveResult.Rejected("That line is already used"), moving(used, "again", 4, 4))
    }

    @Test
    fun anOpenMoveSwitchesTheTurn() {
        val next = move(start, 4, 4)
        assertEquals(start.index(4, 4), next.ball)
        assertEquals(1, next.turn)
    }

    @Test
    fun landingOnAPointWithALineBouncesAndTheSamePlayerMovesAgain() {
        val target = start.index(4, 4)
        val line = start.index(4, 3)
        val state = start.copy(used = listOf(PaperSoccerState.key(target, line)))
        val bounced = move(state, 4, 4)
        assertEquals(target, bounced.ball)
        assertEquals("same player moves again", 0, bounced.turn)
        // ...and the next legal move from the bounce point is available.
        val chain = move(bounced, 3, 3)
        assertEquals(start.index(3, 3), chain.ball)
        assertEquals(1, chain.turn)
    }

    @Test
    fun theBorderBouncesToo() {
        val nearTop = start.copy(ball = start.index(1, 1))
        val bounced = move(nearTop, 1, 0)
        assertEquals(start.index(1, 0), bounced.ball)
        assertEquals(0, bounced.turn)
    }

    @Test
    fun aGoalScoresForThePlayerAttackingItWhoeverMovedItThere() {
        val topGoal = start.index(4, 0)
        for (turn in listOf(0, 1)) {
            val state = start.copy(ball = start.index(4, 1), turn = turn)
            val scored = move(state, 4, 0)
            assertEquals(topGoal, scored.ball)
            assertEquals("player 1 attacks the top goal", Outcome.Winner(1), PaperSoccer.outcome(scored))
        }
        val bottom = start.copy(ball = start.index(4, 9), turn = 1)
        val own = move(bottom, 4, 10)
        assertEquals(Outcome.Winner(0), PaperSoccer.outcome(own))
    }

    @Test
    fun aCornerWithNoFreeLineIsADeadEnd() {
        val corner = start.index(0, 0)
        val state = start.copy(ball = corner, used = listOf(PaperSoccerState.key(corner, start.index(1, 1))))
        assertTrue(PaperSoccer.legalMoves(state).isEmpty())
        assertEquals(Outcome.Winner(1), PaperSoccer.outcome(state)) // player 0 cannot move, player 1 wins
    }

    @Test
    fun stateSurvivesTheCodec() {
        val state = move(move(start, 4, 4), 3, 4)
        val decoded = PaperSoccerCodec.decode(parseJson(PaperSoccerCodec.encode(state).stringify()))
        assertEquals(state, decoded)
    }

    @Test
    fun aChainOfBouncesKeepsTheSamePlayerMoving() {
        // Two points ahead each already have a line, so two moves in a row bounce.
        val first = start.index(4, 4)
        val second = start.index(5, 5)
        val state = start.copy(
            used = listOf(
                PaperSoccerState.key(first, start.index(4, 3)),
                PaperSoccerState.key(second, start.index(5, 6)),
            ),
        )
        val one = move(state, 4, 4)
        assertEquals(first, one.ball)
        assertEquals("first bounce: same player", 0, one.turn)
        val two = move(one, 5, 5)
        assertEquals(second, two.ball)
        assertEquals("second bounce: still the same player", 0, two.turn)
        val three = move(two, 5, 4)
        assertEquals("a free point passes the turn", 1, three.turn)
    }

    @Test(expected = IllegalArgumentException::class)
    fun playRejectsAJumpThatIsNotANeighbour() {
        PaperSoccer.play(start, SoccerMove(centre, start.index(2, 5)))
    }

    @Test(expected = IllegalArgumentException::class)
    fun playRejectsABorderMove() {
        val onBorder = start.index(0, 3)
        PaperSoccer.play(start.copy(ball = onBorder), SoccerMove(onBorder, start.index(0, 2)))
    }

    @Test(expected = IllegalArgumentException::class)
    fun playRejectsAMoveAfterTheGoal() {
        val scored = move(start.copy(ball = start.index(4, 1)), 4, 0)
        PaperSoccer.play(scored, SoccerMove(scored.ball, start.index(4, 1)))
    }

    @Test(expected = IllegalArgumentException::class)
    fun theCodecRefusesABallOffThePitch() {
        PaperSoccerCodec.decode(parseJson(PaperSoccerCodec.encode(start.copy(ball = 99)).stringify()))
    }

    @Test
    fun aDiagonalAcrossACornerSquareIsLegal() {
        val onLeftEdge = start.index(0, 1)
        val onTopEdge = start.index(1, 0)
        val state = start.copy(ball = onLeftEdge)
        assertEquals(MoveResult.Accepted(SoccerMove(onLeftEdge, onTopEdge)), moving(state, "corner", 1, 0))
        val played = move(state, 1, 0)
        assertEquals(onTopEdge, played.ball)
        assertEquals("landing on the border bounces, so the same player moves again", 0, played.turn)
        val legal = PaperSoccer.legalMoves(played).map { it.to }
        assertTrue("along the top edge is forbidden", start.index(0, 0) !in legal)
        assertTrue("along the top edge is forbidden", start.index(2, 0) !in legal)
        assertTrue("an inward move is available", start.index(2, 1) in legal)
        assertTrue("the corner diagonal is used up", onLeftEdge !in legal)
    }

    @Test(expected = IllegalArgumentException::class)
    fun playRejectsAMoveAlongAnOuterEdge() {
        val onLeftEdge = start.index(0, 3)
        PaperSoccer.play(start.copy(ball = onLeftEdge), SoccerMove(onLeftEdge, start.index(0, 2)))
    }

    @Test
    fun everyCornerDiagonalIsLegal() {
        // Each corner square has one diagonal that is not along an outer edge: (0,1)->(1,0) and
        // its rotations (8,1)->(7,0), (0,9)->(1,10), (8,9)->(7,10).
        val diagonals = listOf(start.index(0, 1) to start.index(1, 0), start.index(8, 1) to start.index(7, 0),
            start.index(0, 9) to start.index(1, 10), start.index(8, 9) to start.index(7, 10))
        for ((ballIndex, target) in diagonals) {
            val state = start.copy(ball = ballIndex)
            val result = moving(state, "d", target % start.pointCols, target / start.pointCols)
            assertTrue("diagonal from $ballIndex to $target was $result", result is MoveResult.Accepted)
        }
    }

    @Test
    fun theStarterOptionSetsWhoMovesFirstAndSurvivesTheCodec() {
        val second = PaperSoccer.start(GameOptions(board, mapOf("starter" to "1")))
        assertEquals(1, second.turn)
        assertEquals(1, second.starter)
        assertEquals(second, PaperSoccerCodec.decode(parseJson(PaperSoccerCodec.encode(second).stringify())))
    }

    @Test
    fun aMissingOrWrongTypedStarterDecodesAsPlayerZero() {
        val second = PaperSoccer.start(GameOptions(board, mapOf("starter" to "1")))
        val encoded = PaperSoccerCodec.encode(second) as Json.Obj
        assertEquals(0, PaperSoccerCodec.decode(Json.Obj(encoded.fields - "starter")).starter)
        assertEquals(0, PaperSoccerCodec.decode(Json.Obj(encoded.fields + ("starter" to Json.Str("first")))).starter)
    }

    @Test
    fun aRematchFlipsTheStarterAndKeepsThePitch() {
        val first = PaperSoccer.start(GameOptions(board, mapOf("starter" to "1")))
        val second = PaperSoccer.rematch(first, board)
        assertEquals(0, second.starter)
        assertEquals(0, second.turn)
        assertEquals(first.cols, second.cols)
        assertEquals(first.rows, second.rows)
        assertEquals(1, PaperSoccer.rematch(second, board).starter)
    }

    @Test
    fun bouncingIsReportedAsATurnThatStaysWithTheSamePlayer() {
        val plain = PaperSoccer.play(start, SoccerMove(start.ball, start.index(3, 4)))
        assertEquals(start.ball, plain.ball.let { _ -> start.ball })
        assertFalse("an ordinary move passes the turn", PaperSoccer.bounced(start, plain))
        // Seed the ball next to the border: a line to the border point bounces.
        val nearEdge = PaperSoccerState(start.area, start.cols, start.rows, ball = start.index(1, 1), used = emptyList(), turn = 0)
        val bounce = PaperSoccer.play(nearEdge, SoccerMove(nearEdge.ball, nearEdge.index(0, 1)))
        assertTrue("a border point bounces the ball", PaperSoccer.bounced(nearEdge, bounce))
        assertEquals("the same player moves again", 0, bounce.turn)
        // A goal ends the game: not a bounce.
        val atGoal = PaperSoccerState(start.area, start.cols, start.rows, ball = start.index(4, 1), used = emptyList(), turn = 0)
        val goal = PaperSoccer.play(atGoal, SoccerMove(atGoal.ball, atGoal.index(4, 0)))
        assertFalse("a goal is not a bounce", PaperSoccer.bounced(atGoal, goal))
    }
}
