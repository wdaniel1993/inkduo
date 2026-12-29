package io.github.wdaniel1993.inkduo.core.bot

import io.github.wdaniel1993.inkduo.core.game.Outcome
import io.github.wdaniel1993.inkduo.games.sim.Sim
import io.github.wdaniel1993.inkduo.games.sim.SimEdge
import io.github.wdaniel1993.inkduo.games.sim.SimState
import java.util.Random

/**
 * Sim: exact search once at most [EXACT_LEFT] lines are left; before that a safe-move heuristic
 * that never completes a triangle and leaves the opponent as few safe lines as possible.
 */
class SimBot : Bot<SimState, SimEdge> {

    companion object {
        const val EXACT_LEFT = 8
    }

    private val memo = HashMap<Long, Int>()

    override fun move(state: SimState, level: BotLevel, seed: Long, deadline: BotDeadline): SimEdge? {
        if (Sim.outcome(state) != null) return null
        val legal = legal(state)
        if (legal.isEmpty()) return null
        val rng = Random(seed)
        if (deadline.expired()) return quick(legal, rng)
        return when (level) {
            BotLevel.HARD -> hard(state, legal, rng, deadline)
            BotLevel.MEDIUM -> medium(state, legal, rng, deadline)
            BotLevel.EASY -> easy(state, legal, rng, deadline)
        }
    }

    private fun quick(legal: List<SimEdge>, rng: Random): SimEdge = legal[rng.nextInt(legal.size)]

    /** Scores every legal line with the heuristic, best first; null as soon as the deadline expires. */
    private fun rank(state: SimState, legal: List<SimEdge>, me: Int, deadline: BotDeadline): List<Pair<SimEdge, Int>>? {
        val scored = ArrayList<Pair<SimEdge, Int>>()
        for (m in legal) {
            if (deadline.expired()) return null
            scored.add(m to heuristic(state, m, me))
        }
        return scored.sortedWith(compareByDescending<Pair<SimEdge, Int>> { it.second }.thenBy { it.first.pair })
    }

    private fun legal(state: SimState): List<SimEdge> {
        if (Sim.outcome(state) != null) return emptyList()
        return SimState.PAIRS.mapIndexedNotNull { idx, (a, b) -> if (state.edges[idx] == null) SimEdge(a, b) else null }
    }

    private fun play(state: SimState, m: SimEdge): SimState = Sim.play(state, m)

    private fun left(state: SimState): Int = state.edges.count { it == null }

    private fun key(state: SimState): Long {
        var k = 0L
        for (e in state.edges) k = k * 3 + (e?.plus(1) ?: 0)
        return k * 2 + state.turn
    }

    private fun exact(state: SimState, me: Int, deadline: BotDeadline, nodes: IntArray): Int {
        if ((nodes[0]++ and 63) == 0 && deadline.expired()) return SEARCH_ABORTED
        when (val o = Sim.outcome(state)) {
            is Outcome.Winner -> return if (o.player == me) 1000 + left(state) else -1000 - left(state)
            Outcome.Draw -> return 0
            else -> {}
        }
        val k = key(state)
        memo[k]?.let { return it }
        val moves = legal(state)
        var best = if (state.turn == me) -10000 else 10000
        for (m in moves) {
            val v = exact(play(state, m), me, deadline, nodes)
            if (v == SEARCH_ABORTED) return SEARCH_ABORTED
            best = if (state.turn == me) maxOf(best, v) else minOf(best, v)
        }
        memo[k] = best
        return best
    }

    /** A move's value before exact search: never lose now, then constrain the opponent. */
    private fun heuristic(state: SimState, move: SimEdge, me: Int): Int {
        val ns = play(state, move)
        when (val o = Sim.outcome(ns)) {
            is Outcome.Winner -> return if (o.player == me) 10000 else -10000
            else -> {}
        }
        val opponent = 1 - me
        val replies = legal(ns)
        var safe = 0
        var losingForOpp = 0
        for (r in replies) {
            val after = play(ns, r)
            when (val o = Sim.outcome(after)) {
                is Outcome.Winner -> if (o.player != opponent) losingForOpp++ else safe += 3
                else -> {
                    if (after.turn == opponent) {
                        // Count how many safe lines remain after their safe reply on average.
                        safe += 1
                    } else safe += 1
                }
            }
        }
        // Fewer safe replies for the opponent and more forced losing replies are better.
        var score = -safe * 4 + losingForOpp * 25
        // Prefer lines that do not leave two of our own edges sharing a triangle.
        val myCopy = ns.copy(turn = me)
        var danger = 0
        for (i in 0 until 6) for (j in i + 1 until 6) for (k in j + 1 until 6) {
            val tri = listOf(i, j, k)
            val mine = tri.count { a -> tri.any { b -> a != b && myCopy.owner(a, b) == me } }
            if (mine >= 2) danger++
        }
        score -= danger * 3
        return score
    }

    private fun hard(state: SimState, legal: List<SimEdge>, rng: Random, deadline: BotDeadline): SimEdge {
        val me = state.turn
        val nodes = IntArray(1)
        if (left(state) <= EXACT_LEFT) {
            var bestV = Int.MIN_VALUE
            val ties = ArrayList<SimEdge>()
            for (m in legal) {
                if (deadline.expired()) break
                val v = exact(play(state, m), me, deadline, nodes)
                if (v == SEARCH_ABORTED) break
                if (v > bestV) { bestV = v; ties.clear(); ties.add(m) } else if (v == bestV) ties.add(m)
            }
            if (ties.isEmpty()) return quick(legal, rng)
            return ties.sortedBy { it.pair }.let { it[rng.nextInt(it.size)] }
        }
        var bestV = Int.MIN_VALUE
        val ties = ArrayList<SimEdge>()
        for (m in legal) {
            if (deadline.expired()) break
            val v = hardValue(state, m, me, deadline, nodes)
            if (v == SEARCH_ABORTED) break
            if (v > bestV) { bestV = v; ties.clear(); ties.add(m) } else if (v == bestV) ties.add(m)
        }
        if (ties.isEmpty()) return quick(legal, rng)
        return ties.sortedBy { it.pair }.let { it[rng.nextInt(it.size)] }
    }

    /** Two plies before the exact end: my move, then the opponent's best safe reply. */
    private fun hardValue(state: SimState, m: SimEdge, me: Int, deadline: BotDeadline, nodes: IntArray): Int {
        val ns = play(state, m)
        val immediate = heuristic(state, m, me)
        if (immediate >= 9000 || immediate <= -9000) return immediate
        if (left(ns) <= EXACT_LEFT) return exact(ns, me, deadline, nodes)
        val opp = 1 - me
        val replies = legal(ns)
        if (replies.isEmpty()) return 9000
        var worst = 100000
        for (r in replies) {
            if (deadline.expired()) return SEARCH_ABORTED
            val v = heuristic(ns, r, opp)
            // heuristic() is from the opponent's point of view; negate for me.
            if (-v < worst) worst = -v
        }
        return worst - left(ns)
    }

    private fun medium(state: SimState, legal: List<SimEdge>, rng: Random, deadline: BotDeadline): SimEdge {
        val me = state.turn
        if (left(state) <= 4) {
            val nodes = IntArray(1)
            var bestV = Int.MIN_VALUE
            var best: SimEdge? = null
            for (m in legal.sortedBy { it.pair }) {
                if (deadline.expired()) break
                val v = exact(play(state, m), me, deadline, nodes)
                if (v == SEARCH_ABORTED) break
                if (v > bestV) { bestV = v; best = m }
            }
            return best ?: quick(legal, rng)
        }
        val scored = rank(state, legal, me, deadline) ?: return quick(legal, rng)
        if (scored.size > 1 && scored[0].second < 5000 && rng.nextDouble() < 0.10) return scored[1].first
        return scored[0].first
    }

    private fun easy(state: SimState, legal: List<SimEdge>, rng: Random, deadline: BotDeadline): SimEdge {
        val me = state.turn
        val scored = rank(state, legal, me, deadline) ?: return quick(legal, rng)
        // Real mistakes: choose a plausible lesser safe move; never a uniformly random edge.
        if (scored.size > 1 && scored[0].second > -9000 && rng.nextDouble() < 0.42) {
            return scored[1 + rng.nextInt(minOf(2, scored.size - 1))].first
        }
        return scored[0].first
    }
}
