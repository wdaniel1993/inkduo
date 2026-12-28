package io.github.wdaniel1993.inkduo.core.bot

import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.GameOptions
import io.github.wdaniel1993.inkduo.core.game.Outcome
import io.github.wdaniel1993.inkduo.games.dotsandboxes.DotsAndBoxes
import io.github.wdaniel1993.inkduo.games.dotsandboxes.DotsAndBoxesState
import io.github.wdaniel1993.inkduo.games.papersoccer.PaperSoccer
import io.github.wdaniel1993.inkduo.games.papersoccer.PaperSoccerState
import io.github.wdaniel1993.inkduo.games.sim.Sim
import io.github.wdaniel1993.inkduo.games.sim.SimState
import io.github.wdaniel1993.inkduo.games.tictactoe.TicTacToe
import io.github.wdaniel1993.inkduo.games.tictactoe.TicTacToeState
import io.github.wdaniel1993.inkduo.games.ultimate.Ultimate
import io.github.wdaniel1993.inkduo.games.ultimate.UltimateState
import org.junit.Assert.assertTrue
import org.junit.Test

/** B7: at least 200 games per matchup with sides swapped; Medium beats Easy, Hard beats Medium. */
class BotBenchmarkTest {

    private val area = Area(0f, 0f, 600f, 600f)
    private val ttt = TicTacToeBot()
    private val sim = SimBot()
    private val dots = DotsAndBoxesBot()
    private val soccer = PaperSoccerBot()
    private val ultimate = UltimateBot(timeLimitMs = 12, nodeLimit = 900)

    private data class Tally(val aWins: Int, val bWins: Int, val draws: Int) {
        val decided: Int get() = aWins + bWins
        val share: Double get() = if (decided == 0) 0.0 else aWins * 100.0 / decided
    }

    private fun tttGame(a: BotLevel, b: BotLevel, aIsPlayer0: Boolean, starter: Int, seed: Long): Int {
        var st: TicTacToeState = TicTacToe.start(GameOptions(area, mapOf("starter" to starter.toString())))
        var ply = 0
        while (TicTacToe.outcome(st) == null) {
            val level = if (st.turn == 0 == aIsPlayer0) a else b
            st = TicTacToe.play(st, ttt.move(st, level, seed + ply)!!)
            ply++
        }
        return when (val o = TicTacToe.outcome(st)) {
            is Outcome.Winner -> if (o.player == 0 == aIsPlayer0) 0 else 1
            else -> 2
        }
    }

    private fun simGame(a: BotLevel, b: BotLevel, aIsPlayer0: Boolean, starter: Int, seed: Long): Int {
        var st: SimState = Sim.start(GameOptions(area, mapOf("starter" to starter.toString())))
        var ply = 0
        while (Sim.outcome(st) == null) {
            val level = if (st.turn == 0 == aIsPlayer0) a else b
            st = Sim.play(st, sim.move(st, level, seed + ply)!!)
            ply++
        }
        return when (val o = Sim.outcome(st)) {
            is Outcome.Winner -> if (o.player == 0 == aIsPlayer0) 0 else 1
            else -> 2
        }
    }

    private fun dotsGame(size: Int, a: BotLevel, b: BotLevel, aIsPlayer0: Boolean, starter: Int, seed: Long): Int {
        var st: DotsAndBoxesState = DotsAndBoxes.start(GameOptions(area, mapOf("size" to size.toString(), "starter" to starter.toString())))
        var ply = 0
        while (DotsAndBoxes.outcome(st) == null) {
            val level = if (st.turn == 0 == aIsPlayer0) a else b
            st = DotsAndBoxes.play(st, dots.move(st, level, seed + ply)!!)
            ply++
        }
        val o = DotsAndBoxes.outcome(st) as Outcome.Scored
        val aScore = if (aIsPlayer0) o.scores[0] else o.scores[1]
        val bScore = if (aIsPlayer0) o.scores[1] else o.scores[0]
        return if (aScore > bScore) 0 else if (bScore > aScore) 1 else 2
    }

    private fun soccerGame(a: BotLevel, b: BotLevel, aIsPlayer0: Boolean, starter: Int, seed: Long): Int {
        var st: PaperSoccerState = PaperSoccer.start(GameOptions(area, mapOf("starter" to starter.toString())))
        var ply = 0
        while (PaperSoccer.outcome(st) == null) {
            val level = if (st.turn == 0 == aIsPlayer0) a else b
            st = PaperSoccer.play(st, soccer.move(st, level, seed + ply)!!)
            ply++
        }
        return when (val o = PaperSoccer.outcome(st)) {
            is Outcome.Winner -> if (o.player == 0 == aIsPlayer0) 0 else 1
            else -> 2
        }
    }

    private fun ultimateGame(a: BotLevel, b: BotLevel, aIsPlayer0: Boolean, starter: Int, seed: Long): Int {
        var st: UltimateState = Ultimate.start(GameOptions(area, mapOf("starter" to starter.toString())))
        var ply = 0
        while (Ultimate.outcome(st) == null) {
            val level = if (st.turn == 0 == aIsPlayer0) a else b
            st = Ultimate.play(st, ultimate.move(st, level, seed + ply)!!)
            ply++
        }
        return when (val o = Ultimate.outcome(st)) {
            is Outcome.Winner -> if (o.player == 0 == aIsPlayer0) 0 else 1
            else -> 2
        }
    }

    private fun run(name: String, games: Int, game: (BotLevel, BotLevel, Boolean, Int, Long) -> Int, a: BotLevel, b: BotLevel): Tally {
        var aw = 0; var bw = 0; var d = 0
        for (g in 0 until games) {
            val aIs0 = g % 2 == 0
            val starter = (g / 2) % 2
            val seed = 1000L * (name.hashCode().toLong() and 0xffff) + g * 100L
            when (game(a, b, aIs0, starter, seed)) {
                0 -> aw++
                1 -> bw++
                else -> d++
            }
        }
        val t = Tally(aw, bw, d)
        println(String.format("BENCH | %-16s | %-6s vs %-6s | %3d-%3d draw %3d | %5.1f%% of decided", name, a, b, aw, bw, d, t.share))
        return t
    }

    @Test
    fun levelsSeparateOnEveryGameWithTwoHundredGamesEach() {
        val tTttMe = run("TicTacToe", 200, { a, b, a0, s, seed -> tttGame(a, b, a0, s, seed) }, BotLevel.MEDIUM, BotLevel.EASY)
        val tTttHm = run("TicTacToe", 200, { a, b, a0, s, seed -> tttGame(a, b, a0, s, seed) }, BotLevel.HARD, BotLevel.MEDIUM)
        val tSimMe = run("Sim", 200, { a, b, a0, s, seed -> simGame(a, b, a0, s, seed) }, BotLevel.MEDIUM, BotLevel.EASY)
        val tSimHm = run("Sim", 200, { a, b, a0, s, seed -> simGame(a, b, a0, s, seed) }, BotLevel.HARD, BotLevel.MEDIUM)
        val tD4Me = run("Dots4", 200, { a, b, a0, s, seed -> dotsGame(4, a, b, a0, s, seed) }, BotLevel.MEDIUM, BotLevel.EASY)
        val tD4Hm = run("Dots4", 200, { a, b, a0, s, seed -> dotsGame(4, a, b, a0, s, seed) }, BotLevel.HARD, BotLevel.MEDIUM)
        val tD6Me = run("Dots6", 200, { a, b, a0, s, seed -> dotsGame(6, a, b, a0, s, seed) }, BotLevel.MEDIUM, BotLevel.EASY)
        val tD6Hm = run("Dots6", 200, { a, b, a0, s, seed -> dotsGame(6, a, b, a0, s, seed) }, BotLevel.HARD, BotLevel.MEDIUM)
        val tSocMe = run("PaperSoccer", 200, { a, b, a0, s, seed -> soccerGame(a, b, a0, s, seed) }, BotLevel.MEDIUM, BotLevel.EASY)
        val tSocHm = run("PaperSoccer", 200, { a, b, a0, s, seed -> soccerGame(a, b, a0, s, seed) }, BotLevel.HARD, BotLevel.MEDIUM)
        val tUltMe = run("Ultimate", 200, { a, b, a0, s, seed -> ultimateGame(a, b, a0, s, seed) }, BotLevel.MEDIUM, BotLevel.EASY)
        val tUltHm = run("Ultimate", 200, { a, b, a0, s, seed -> ultimateGame(a, b, a0, s, seed) }, BotLevel.HARD, BotLevel.MEDIUM)
        for ((name, t) in listOf("TicTacToe" to tTttMe, "Sim" to tSimMe, "Dots4" to tD4Me, "Dots6" to tD6Me, "PaperSoccer" to tSocMe, "Ultimate" to tUltMe)) {
            assertTrue("$name: Medium beats Easy at least 65% of decided games (was ${t.share}%)", t.decided > 0 && t.share >= 65.0)
        }
        for ((name, t) in listOf("Sim" to tSimHm, "Dots4" to tD4Hm, "Dots6" to tD6Hm, "PaperSoccer" to tSocHm, "Ultimate" to tUltHm)) {
            assertTrue("$name: Hard beats Medium at least 65% of decided games (was ${t.share}%)", t.decided > 0 && t.share >= 65.0)
        }
        assertTrue("TicTacToe: Hard never loses to Medium (${tTttHm})", tTttHm.bWins == 0)
    }
}
