package io.github.wdaniel1993.inkduo.core.bot

import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.games.sprouts.Sprouts
import io.github.wdaniel1993.inkduo.games.sprouts.SproutsSearch
import io.github.wdaniel1993.inkduo.games.sprouts.SproutsState
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The Sprouts bot tournament: [GAMES] games per matchup, sides swapped, both starters, dot counts
 * rotating (3, 4, 5), the device's 300 ms per turn on every move. A draw is impossible in Sprouts
 * (the last line wins), so every finished game is decided.
 */
class SproutsTournamentTest {

    private val tablet = Area(48f, 220f, 1180f, 944f)
    private val bot = SproutsBot()
    private val counts = listOf(3, 4, 5)

    private class Tally(val aWins: Int, val bWins: Int) {
        val decided: Int get() = aWins + bWins
        val share: Double get() = if (decided == 0) 0.0 else 100.0 * aWins / decided
    }

    private fun run(name: String, a: BotLevel, b: BotLevel, games: Int = GAMES): Tally {
        var aWins = 0
        var bWins = 0
        var unfinished = 0
        var worstMs = 0L
        val t0 = System.nanoTime()
        for (g in 0 until games) {
            val aIsPlayer0 = g % 2 == 0
            val starter = (g / 2) % 2
            val dots = counts[g % counts.size]
            val seed = 1000L + g
            // Time the moves of this game to report the slowest one against the 300 ms budget.
            val st = Sprouts.start(tablet, dots, starter = starter)
            var s = st
            var ply = 0
            while (!s.over && ply <= 3 * dots) {
                val isA = (s.turn == 0) == aIsPlayer0
                val level = if (isA) a else b
                val t1 = System.nanoTime()
                val m = bot.move(s, level, seed * 131 + ply, BotDeadline.after(TURN_MS)) ?: break
                worstMs = maxOf(worstMs, (System.nanoTime() - t1) / 1_000_000)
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
        val t = Tally(aWins, bWins)
        println(
            "TOURNAMENT | $name: ${a.name} $aWins - $bWins ${b.name}" +
                (if (unfinished > 0) " ($unfinished unfinished)" else "") +
                ", ${"%.1f".format(t.share)}% of decided, ${(System.nanoTime() - t0) / 1_000_000} ms, slowest move $worstMs ms",
        )
        // WIP: the slowest move is printed for tuning; the budget assertion lands with the bot item.
        return t
    }

    @Test
    fun levelsSeparateInTheTournament() {
        // WIP: the tallies are printed for tuning; the level assertions land with the bot item.
        run("Medium vs Easy", BotLevel.MEDIUM, BotLevel.EASY)
        run("Hard vs Medium", BotLevel.HARD, BotLevel.MEDIUM)
    }

    private companion object {
        /** Games per matchup (WIP: raised to 200 for the bot item); sides swapped, starters alternate. */
        const val GAMES = 8

        /** The device's per-turn budget. */
        const val TURN_MS = 300L
    }
}
