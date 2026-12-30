package io.github.wdaniel1993.inkduo.games.sprouts

import io.github.wdaniel1993.inkduo.core.TestInk
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.MoveResult
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import java.util.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The search's moves are real ink: a stroke with the move's points. */
internal object SproutsTestSupport {
    fun firstMove(state: SproutsState): SproutsMove? = SproutsSearch.candidateMoves(state, 1).firstOrNull()

    fun stroke(move: SproutsMove): Stroke = Stroke(move.points.map { TestInk.pt(it.x, it.y) })
}

/**
 * Random full games: the search plays real lines until none is left, and the result is checked
 * against the Sprouts bound (a game with n dots takes at most 3n - 1 moves) and for how often
 * space cuts a game short (under 2n moves).
 */
class SproutsGamesTest {

    private val tablet = Area(48f, 220f, 1180f, 944f)
    private val phone = Area(16f, 140f, 344f, 620f)

    private fun playOut(state: SproutsState, rnd: Random): SproutsState {
        var s = state
        var guard = 0
        while (guard < 4 * state.startCount + 8) {
            val move = SproutsSearch.randomMove(s, rnd) ?: break
            s = Sprouts.play(s, move)
            guard++
        }
        return s
    }

    @Test
    fun aGameWithNDotsNeverGoesPastThreeNMinusOneMoves() {
        for (n in listOf(3, 4, 5)) {
            val rnd = Random(1000L + n)
            var shortest = Int.MAX_VALUE
            var longest = 0
            var early = 0
            val games = if (n == 5) 8 else 20
            for (g in 0 until games) {
                val s = playOut(Sprouts.start(tablet, n), rnd)
                assertTrue("game $g with $n dots took ${s.moves} moves", s.moves <= 3 * n - 1)
                if (s.moves < 2 * n) early++
                shortest = minOf(shortest, s.moves)
                longest = maxOf(longest, s.moves)
                assertFalse("no line left at the end of game $g ($n dots, ${s.moves} moves)", SproutsSearch.anyMove(s))
            }
            println("sprouts $n dots: $games random games, $shortest..$longest moves, $early under ${2 * n} moves (${100 * early / games}%)")
            assertTrue("most random games are full: $early of $games under ${2 * n} moves", early * 100 <= games * 25)
        }
    }

    @Test
    fun aFoundLineIsAcceptedByTheStrokeRule() {
        val rnd = Random(7)
        for (n in listOf(3, 4)) {
            var s = Sprouts.start(tablet, n)
            var guard = 0
            while (guard < 12) {
                val grid = SproutsSearch.FreeGrid(s)
                val links = SproutsSearch.links(s, grid)
                val move = SproutsSearch.randomMove(s, rnd, grid) ?: break
                assertTrue("the search found a link", links.isNotEmpty())
                val accepted = Sprouts.readMove(s, listOf(SproutsTestSupport.stroke(move)))
                assertTrue("search line accepted by the stroke rule: $accepted", accepted is MoveResult.Accepted)
                s = Sprouts.play(s, move)
                guard++
            }
            assertFalse("the game ended", SproutsSearch.anyMove(s))
            assertNull("no stroke is accepted once no line is left", (Sprouts.readMove(s, listOf(SproutsTestSupport.stroke(SproutsMove(0, 1, listOf(s.dot(0), s.dot(1)))))) as? MoveResult.Accepted))
        }
    }

    @Test
    fun theSearchFindsAMoveOnEveryOpenPosition() {
        val rnd = Random(42)
        var s = Sprouts.start(tablet, 3)
        var guard = 0
        while (guard < 10) {
            val move = SproutsSearch.randomMove(s, rnd) ?: break
            s = Sprouts.play(s, move)
            guard++
            if (SproutsSearch.anyMove(s)) {
                assertNotNull("a line is left, so one is found", SproutsTestSupport.firstMove(s))
            }
        }
    }

    @Test
    fun theSearchWorksOnAPhoneBoardToo() {
        val rnd = Random(3)
        var s = Sprouts.start(phone, 3)
        var guard = 0
        while (guard < 10) {
            val move = SproutsSearch.randomMove(s, rnd) ?: break
            s = Sprouts.play(s, move)
            guard++
        }
        assertTrue("a phone game is playable: ${s.moves} moves", s.moves >= 4)
    }
}
