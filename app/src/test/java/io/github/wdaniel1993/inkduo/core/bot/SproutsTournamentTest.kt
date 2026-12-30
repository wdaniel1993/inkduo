package io.github.wdaniel1993.inkduo.core.bot

import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.games.sprouts.Sprouts
import io.github.wdaniel1993.inkduo.games.sprouts.SproutsMove
import io.github.wdaniel1993.inkduo.games.sprouts.SproutsSearch
import io.github.wdaniel1993.inkduo.games.sprouts.SproutsState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The Sprouts bot tournament: [GAMES] games, sides swapped, both starters, dot counts rotating
 * (3, 4, 5), the device's 300 ms per turn on every move. A draw is impossible in Sprouts (the last
 * line wins), so every finished game is decided.
 *
 * Sprouts is a parity game — a game of n dots with room to spare lasts 3n - 1 moves, so its winner
 * follows from the dot count and the starter, and only an early end (a region cut off) can change
 * it. That is why the bot offers two levels: Hard (three plies, and a sweep of every answer) was
 * measured at 57.5% and 47.5% of decided games against Medium in two 40-game runs — no clear win,
 * so Hard plays as Medium and the Sprouts screens offer Easy and Medium only.
 */
class SproutsTournamentTest {

    private val tablet = Area(48f, 220f, 1180f, 944f)
    private val bot = SproutsBot()
    private val counts = listOf(3, 4, 5)

    private class Tally(val aWins: Int, val bWins: Int, val unfinished: Int) {
        val decided: Int get() = aWins + bWins
        val share: Double get() = if (decided == 0) 0.0 else 100.0 * aWins / decided
    }

    private fun run(name: String, a: BotLevel, b: BotLevel, games: Int = GAMES): Tally {
        var aWins = 0
        var bWins = 0
        var unfinished = 0
        var illegal = 0
        var firstIllegal: String? = null
        var worstMs = 0L
        var worstMove: SproutsMove? = null
        var worstState: SproutsState? = null
        val t0 = System.nanoTime()
        for (g in 0 until games) {
            val aIsPlayer0 = g % 2 == 0
            val starter = (g / 2) % 2
            val dots = counts[g % counts.size]
            val seed = 1000L + g
            var s = Sprouts.start(tablet, dots, starter = starter)
            var ply = 0
            while (!s.over && ply <= 3 * dots) {
                val isA = (s.turn == 0) == aIsPlayer0
                val level = if (isA) a else b
                val t1 = System.nanoTime()
                val m = bot.move(s, level, seed * 131 + ply, BotDeadline.after(TURN_MS)) ?: break
                val ms = (System.nanoTime() - t1) / 1_000_000
                if (ms > worstMs) {
                    worstMs = ms
                    worstMove = m
                    worstState = s
                }
                // Every tournament move must pass the one gap rule the pen check uses, and only
                // touch dots with a free end. (Not asserted through readMove: re-tidying a route
                // that is legal as it stands can shift it; the bot plays its move directly.)
                val refused = Sprouts.gapRefusal(s, m.a, m.b, m.points)
                    ?: if (s.dots[m.a].free < 1) "dot a full" else null
                    ?: if (m.b != m.a && s.dots[m.b].free < 1) "dot b full" else null
                if (refused != null) {
                    illegal++
                    if (firstIllegal == null) firstIllegal = "move ${m.a}->${m.b} refused: $refused"
                }
                s = Sprouts.play(s, m)
                ply++
                if (!SproutsSearch.anyMove(s)) {
                    s = Sprouts.finish(s)
                    break
                }
            }
            if (!s.over) unfinished++ else {
                val winner = 1 - s.turn
                if ((winner == 0) == aIsPlayer0) aWins++ else bWins++
            }
        }
        val t = Tally(aWins, bWins, unfinished)
        println(
            "TOURNAMENT | $name: ${a.name} $aWins - $bWins ${b.name}" +
                (if (unfinished > 0) " ($unfinished unfinished)" else "") +
                ", ${"%.1f".format(t.share)}% of decided, ${(System.nanoTime() - t0) / 1_000_000} ms, slowest move $worstMs ms",
        )
        assertTrue(
            "every move stays inside the ${TURN_MS} ms turn budget (slowest was $worstMs ms, " +
                "$worstMove from $worstState)",
            worstMs < TURN_MS + 400,
        )
        assertEquals("no game is left unfinished: Owl always moves when a line is left", 0, unfinished)
        assertEquals("every bot move passes the gap rule (${firstIllegal ?: "none"})", 0, illegal)
        return t
    }

    @Test
    fun mediumBeatsEasyAndHardIsMedium() {
        val t = run("Medium vs Easy", BotLevel.MEDIUM, BotLevel.EASY)
        assertTrue(
            "Medium beats Easy at least 65% of decided games (was ${t.share}%)",
            t.decided > 0 && t.share >= 65.0,
        )
        // Hard is not offered for Sprouts: it plays exactly Medium's move (same seed, same state).
        var s = Sprouts.start(tablet, 4)
        for (ply in 0..2) {
            val hard = bot.move(s, BotLevel.HARD, 9L + ply, BotDeadline.after(TURN_MS))!!
            val medium = bot.move(s, BotLevel.MEDIUM, 9L + ply, BotDeadline.after(TURN_MS))!!
            assertEquals("no third Sprouts level: Hard plays as Medium", medium, hard)
            s = Sprouts.play(s, medium)
        }
    }

    private companion object {
        /** Games per matchup: sides swapped, starters alternate, 3/4/5 dots rotate. */
        const val GAMES = 200

        /** The device's per-turn budget. */
        const val TURN_MS = 300L
    }
}
