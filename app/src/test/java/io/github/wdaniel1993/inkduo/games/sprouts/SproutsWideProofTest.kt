package io.github.wdaniel1993.inkduo.games.sprouts

import io.github.wdaniel1993.inkduo.core.game.Area
import java.util.Random
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The space test with lines the way a real hand draws them: 48 random games with short, direct
 * lines say little about real players, so 300 games per dot count are played with wide detours
 * and big loops (`SproutsSearch.wideLine`). A game that ends under 2n moves had its room cut
 * short; at most 5% may. Heavy — the same 300 games take about four minutes, so this class runs
 * in the `bridgeProofs` task, not in the normal unit tests.
 */
class SproutsWideProofTest {

    private val tablet = Area(48f, 220f, 1180f, 944f)

    /**
     * A legal line the long way round: a big loop when one is there, otherwise a wide detour round
     * the shortest route; both grids are tried, exactly as the search itself does when it looks
     * for a line. When no wide line is found the search's own random move takes over, so a game is
     * never stopped while a line is still left.
     */
    private fun wideMove(state: SproutsState, rnd: Random): SproutsMove? {
        for (grid in listOf(SproutsSearch.FreeGrid(state), SproutsSearch.FreeGrid(state, SproutsSearch.SIDE * 2))) {
            val links = SproutsSearch.links(state, grid)
            val loops = links.filter { it.a == it.b }.shuffled(rnd)
            val pairs = links.filter { it.a != it.b }.shuffled(rnd)
            val order = if (loops.isNotEmpty() && rnd.nextInt(100) < 60) loops.take(2) + pairs.take(4) else pairs.take(4) + loops.take(1)
            for (link in order) SproutsSearch.wideLine(state, link, grid, rnd)?.let { return it }
        }
        return SproutsSearch.randomMove(state, rnd)
    }

    @Test
    fun wideDetoursAndBigLoopsRarelyEndUnderTwoNMoves() {
        for (n in listOf(3, 4, 5)) {
            val rnd = Random(7000L + n)
            val games = 300
            var early = 0
            var shortest = Int.MAX_VALUE
            var longest = 0
            var totalMoves = 0
            val t0 = System.nanoTime()
            for (g in 0 until games) {
                var s = Sprouts.start(tablet, n)
                var guard = 0
                while (guard < 4 * n + 8) {
                    val move = wideMove(s, rnd) ?: break
                    s = Sprouts.play(s, move)
                    guard++
                }
                assertTrue("game $g with $n dots took ${s.moves} moves", s.moves <= 3 * n - 1)
                assertFalse("no line left at the end of game $g", SproutsSearch.anyMove(s))
                if (s.moves < 2 * n) early++
                shortest = minOf(shortest, s.moves)
                longest = maxOf(longest, s.moves)
                totalMoves += s.moves
            }
            val ms = (System.nanoTime() - t0) / 1_000_000
            println(
                "sprouts $n dots, wide play: $games games, $shortest..$longest moves (mean ${"%.1f".format(totalMoves.toDouble() / games)}), " +
                    "$early under ${2 * n} moves (${"%.1f".format(100.0 * early / games)}%), $ms ms",
            )
            assertTrue(
                "at most 5% end under ${2 * n} moves: $early of $games",
                early * 100 <= games * 5,
            )
        }
    }
}
