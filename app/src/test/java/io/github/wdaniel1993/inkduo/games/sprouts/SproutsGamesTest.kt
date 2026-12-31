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
    fun aLinkPathCanBeSearchedWithTheFirstPathBlocked() {
        val s = Sprouts.start(tablet, 3)
        val grid = SproutsSearch.FreeGrid(s)
        val link = SproutsSearch.links(s, grid).first { it.a != it.b }
        val from = grid.exits[link.a].filter { grid.comp[it] == link.comp }
        val to = grid.exits[link.b].filter { grid.comp[it] == link.comp }.toSet()
        val first = SproutsSearch.path(grid, from, to, link.comp)
        assertNotNull("a fresh board has a path for the link", first)
        val blockedSet = first!!.toSet()
        // With the first path blocked the search either finds a different route or none at all.
        val alternate = SproutsSearch.path(grid, from, to, link.comp, blocked = blockedSet)
        assertTrue("a blocked path is never returned again", alternate == null || alternate.any { it !in blockedSet })
    }

    @Test
    fun aLoopIsFoundAndTheHintOfAFreshBoardPrefersTwoDots() {
        // The first link of a fresh board is a loop, and the first exit cell used to give a tight
        // arc that crossed itself: the search returned no line for it at all.
        for (area in listOf(tablet, phone)) {
            val s = Sprouts.start(area, 3)
            val grid = SproutsSearch.FreeGrid(s)
            for (loop in SproutsSearch.links(s, grid).filter { it.a == it.b }) {
                val move = SproutsSearch.line(s, loop, grid)
                assertNotNull("a loop is found at dot ${loop.a}", move)
                assertEquals("the line comes back to the same dot", move!!.a, move.b)
                val accepted = Sprouts.readMove(s, listOf(SproutsTestSupport.stroke(move)))
                assertTrue("the loop is accepted by the stroke rule: $accepted", accepted is MoveResult.Accepted)
            }
            val hint = SproutsSearch.hintMove(s)
            assertNotNull("a hint on a fresh board", hint)
            assertTrue("the hint joins two different dots while such a line is left", hint!!.a != hint.b)
        }
    }

    @Test
    fun everyPositionWithALineLeftHasAMoveToShow() {
        // Whatever the grid that finds it: a line the fine grid closes can be free at the doubled
        // one, so anyMove, the hint and a random move agree on every position of a game.
        val rnd = Random(2025)
        for (n in listOf(3, 4, 5)) {
            var s = Sprouts.start(tablet, n)
            var guard = 0
            while (guard++ < 3 * n + 6) {
                val move = SproutsSearch.randomMove(s, rnd) ?: break
                s = Sprouts.play(s, move)
                if (SproutsSearch.anyMove(s)) {
                    assertNotNull("a hint at move ${s.moves} of a $n-dot game", SproutsSearch.hintMove(s))
                    assertNotNull("and a random move", SproutsSearch.randomMove(s, rnd))
                }
            }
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
