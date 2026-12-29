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

    private class Budget(var nodes: Int, val deadline: BotDeadline) {
        fun out(): Boolean = nodes <= 0 || deadline.expired()
    }

    override fun move(state: PaperSoccerState, level: BotLevel, seed: Long, deadline: BotDeadline): SoccerMove? {
        if (PaperSoccer.outcome(state) != null) return null
        val legal = PaperSoccer.legalMoves(state)
        if (legal.isEmpty()) return null
        val me = state.turn
        val goal = legal.firstOrNull { PaperSoccer.outcome(PaperSoccer.play(state, it)) == Outcome.Winner(me) }
        if (goal != null) return goal
        val rng = Random(seed)
        if (deadline.expired()) return legal[rng.nextInt(legal.size)]
        return when (level) {
            BotLevel.HARD -> hard(state, legal, me, rng, deadline)
            BotLevel.MEDIUM -> medium(state, legal, me, rng, deadline)
            BotLevel.EASY -> easy(state, legal, me, rng, deadline)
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
        if (budget.out()) return evaluate(state, me)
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
            if (budget.out() && player != me) break
        }
        return best
    }

    /** Cheap one-ply ranking used to order the candidates before the expensive search. */
    private fun ranked(state: PaperSoccerState, legal: List<SoccerMove>, me: Int, deadline: BotDeadline): List<Pair<SoccerMove, Int>> {
        val scored = ArrayList<Pair<SoccerMove, Int>>()
        for (m in legal) {
            if (deadline.expired()) break
            scored.add(m to valueOf(PaperSoccer.play(state, m), me))
        }
        // Nothing scored before the deadline: the quick-move last resort (still a legal move).
        if (scored.isEmpty()) return listOf(legal.first() to 0)
        return scored.sortedWith(compareByDescending<Pair<SoccerMove, Int>> { it.second }.thenBy { it.first.to })
    }

    private fun hard(state: PaperSoccerState, legal: List<SoccerMove>, me: Int, rng: Random, deadline: BotDeadline): SoccerMove {
        val order = ranked(state, legal, me, deadline)
        var bestV = Int.MIN_VALUE
        val ties = ArrayList<SoccerMove>()
        for ((m, _) in order) {
            if (deadline.expired()) break
            val v = search(PaperSoccer.play(state, m), me, 4, Budget(4500, deadline))
            if (v > bestV) { bestV = v; ties.clear(); ties.add(m) } else if (v == bestV) ties.add(m)
            if (deadline.expired()) break
        }
        if (ties.isEmpty()) return order[0].first
        val sorted = ties.sortedBy { it.to }
        return sorted[rng.nextInt(sorted.size)]
    }

    private fun medium(state: PaperSoccerState, legal: List<SoccerMove>, me: Int, rng: Random, deadline: BotDeadline): SoccerMove {
        val order = ranked(state, legal, me, deadline)
        val scored = ArrayList<Pair<SoccerMove, Int>>()
        for ((m, _) in order) {
            if (deadline.expired()) break
            val ns = PaperSoccer.play(state, m)
            scored.add(m to search(ns, me, 1, Budget(220, deadline)))
            if (deadline.expired()) break
        }
        if (scored.isEmpty()) return order[0].first
        val sorted = scored.sortedWith(compareByDescending<Pair<SoccerMove, Int>> { it.second }.thenBy { it.first.to })
        if (sorted.size > 1 && sorted[0].second < 95000 && rng.nextDouble() < 0.16) return sorted[1].first
        return sorted[0].first
    }

    private fun easy(state: PaperSoccerState, legal: List<SoccerMove>, me: Int, rng: Random, deadline: BotDeadline): SoccerMove {
        val ranked = ranked(state, legal, me, deadline)
        if (ranked.size > 1 && rng.nextDouble() < 0.52) {
            return ranked[1 + rng.nextInt(minOf(3, ranked.size - 1))].first
        }
        return ranked[0].first
    }
}
