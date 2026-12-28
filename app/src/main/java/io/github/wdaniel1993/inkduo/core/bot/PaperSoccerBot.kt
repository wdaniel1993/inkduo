package io.github.wdaniel1993.inkduo.core.bot

import io.github.wdaniel1993.inkduo.core.game.Outcome
import io.github.wdaniel1993.inkduo.games.papersoccer.PaperSoccer
import io.github.wdaniel1993.inkduo.games.papersoccer.PaperSoccerState
import io.github.wdaniel1993.inkduo.games.papersoccer.SoccerMove
import java.util.Random
import kotlin.math.abs

/**
 * Paper Soccer: plans the whole turn (bounces continue the same player's move), searches a few
 * opposing turns ahead to see traps, and heads for the goal. Hard gets a larger search budget.
 */
class PaperSoccerBot : Bot<PaperSoccerState, SoccerMove> {

    private class Budget(var nodes: Int)

    override fun move(state: PaperSoccerState, level: BotLevel, seed: Long): SoccerMove? {
        if (PaperSoccer.outcome(state) != null) return null
        val legal = PaperSoccer.legalMoves(state)
        if (legal.isEmpty()) return null
        val me = state.turn
        val goal = legal.firstOrNull { PaperSoccer.outcome(PaperSoccer.play(state, it)) == Outcome.Winner(me) }
        if (goal != null && level != BotLevel.EASY || goal != null && level == BotLevel.EASY) return goal
        val rng = Random(seed)
        return when (level) {
            BotLevel.HARD -> hard(state, legal, me, rng)
            BotLevel.MEDIUM -> medium(state, legal, me, rng)
            BotLevel.EASY -> easy(state, legal, me, rng)
        }
    }

    private fun valueOf(state: PaperSoccerState, me: Int): Int = when (val o = PaperSoccer.outcome(state)) {
        is Outcome.Winner -> if (o.player == me) 100000 else -100000
        Outcome.Draw -> 0
        else -> evaluate(state, me)
    }

    private fun evaluate(state: PaperSoccerState, me: Int): Int {
        val targetY = if (me == 0) state.rows else 0
        val goalX = (state.goalFrom + state.goalTo) / 2.0
        val by = state.py(state.ball)
        val bx = state.px(state.ball)
        val dist = abs(by - targetY) * 4 + abs(bx - goalX) * 2
        val mobility = PaperSoccer.legalMoves(state).size
        var score = 80 - (dist * 3).toInt() + mobility * 3
        // Balls next to our attacking goal and a wide choice of bounces are good.
        if (abs(by - targetY) <= 1) score += 25
        if (state.hasLine(state.ball)) score += 2
        return score
    }

    private fun search(state: PaperSoccerState, me: Int, turns: Int, budget: Budget): Int {
        val terminal = PaperSoccer.outcome(state)
        if (terminal != null) return valueOf(state, me)
        if (budget.nodes <= 0) return evaluate(state, me)
        val moves = PaperSoccer.legalMoves(state)
        if (moves.isEmpty()) return valueOf(state, me)
        budget.nodes--
        val player = state.turn
        if (turns <= 0 && player != me) return evaluate(state, me)
        var best = if (player == me) -200000 else 200000
        for (m in moves) {
            val ns = PaperSoccer.play(state, m)
            val sameTurn = ns.turn == player && PaperSoccer.outcome(ns) == null
            val nextTurns = if (sameTurn) turns else turns - 1
            val v = search(ns, me, nextTurns, budget)
            best = if (player == me) maxOf(best, v) else minOf(best, v)
            if (budget.nodes <= 0 && player != me) break
        }
        return best
    }

    private fun ranked(state: PaperSoccerState, legal: List<SoccerMove>, me: Int): List<Pair<SoccerMove, Int>> =
        legal.map { m -> m to valueOf(PaperSoccer.play(state, m), me) }
            .sortedWith(compareByDescending<Pair<SoccerMove, Int>> { it.second }.thenBy { it.first.to })

    private fun hard(state: PaperSoccerState, legal: List<SoccerMove>, me: Int, rng: Random): SoccerMove {
        val scored = legal.map { m ->
            val ns = PaperSoccer.play(state, m)
            val budget = Budget(4500)
            val v = search(ns, me, 4, budget)
            m to v
        }.sortedWith(compareByDescending<Pair<SoccerMove, Int>> { it.second }.thenBy { it.first.to })
        val best = scored[0].second
        val ties = scored.filter { it.second == best }.map { it.first }
        return ties[rng.nextInt(ties.size)]
    }

    private fun medium(state: PaperSoccerState, legal: List<SoccerMove>, me: Int, rng: Random): SoccerMove {
        val scored = legal.map { m ->
            val ns = PaperSoccer.play(state, m)
            val budget = Budget(220)
            val v = search(ns, me, 1, budget)
            m to v
        }.sortedWith(compareByDescending<Pair<SoccerMove, Int>> { it.second }.thenBy { it.first.to })
        if (scored.size > 1 && scored[0].second < 95000 && rng.nextDouble() < 0.16) return scored[1].first
        return scored[0].first
    }

    private fun easy(state: PaperSoccerState, legal: List<SoccerMove>, me: Int, rng: Random): SoccerMove {
        val ranked = ranked(state, legal, me)
        if (ranked.size > 1 && rng.nextDouble() < 0.52) {
            return ranked[1 + rng.nextInt(minOf(3, ranked.size - 1))].first
        }
        return ranked[0].first
    }
}
