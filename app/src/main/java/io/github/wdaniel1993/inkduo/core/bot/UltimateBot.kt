package io.github.wdaniel1993.inkduo.core.bot

import io.github.wdaniel1993.inkduo.core.game.Outcome
import io.github.wdaniel1993.inkduo.games.ultimate.Ultimate
import io.github.wdaniel1993.inkduo.games.ultimate.UltimateMove
import io.github.wdaniel1993.inkduo.games.ultimate.UltimateState
import java.util.Random

/**
 * Ultimate Tic Tac Toe: iterative-deepening alpha-beta with a wall-clock limit (and a node cap so
 * one turn always stays well under a second on the tablet). The turn's [BotDeadline] wins when it
 * is earlier than the bot's own limit.
 */
class UltimateBot(
    private val timeLimitMs: Long = 700,
    private val nodeLimit: Int = 30000,
) : Bot<UltimateState, UltimateMove> {

    private class Search(val deadline: BotDeadline, val maxNodes: Int) {
        var nodes = 0
        var stopped = false
        fun tick(): Boolean {
            nodes++
            if (nodes >= maxNodes || (nodes and 63) == 0 && deadline.expired()) stopped = true
            return stopped
        }
    }

    override fun move(state: UltimateState, level: BotLevel, seed: Long, deadline: BotDeadline): UltimateMove? {
        if (Ultimate.outcome(state) != null) return null
        val legal = legal(state)
        if (legal.isEmpty()) return null
        val rng = Random(seed)
        if (deadline.expired()) return legal[rng.nextInt(legal.size)]
        return when (level) {
            BotLevel.HARD -> hard(state, legal, rng, deadline)
            BotLevel.MEDIUM -> medium(state, legal, rng, deadline)
            BotLevel.EASY -> easy(state, legal, rng, deadline)
        }
    }

    private fun legal(state: UltimateState): List<UltimateMove> {
        if (Ultimate.outcome(state) != null) return emptyList()
        val boards = if (state.next == UltimateState.FREE) (0..8).filter { state.boards[it] == null } else listOf(state.next)
        val out = ArrayList<UltimateMove>()
        for (b in boards) {
            if (state.boards[b] != null) continue
            for (c in 0..8) if (state.cells[b * 9 + c] == null) out.add(UltimateMove(b, c))
        }
        return out
    }

    private fun play(state: UltimateState, m: UltimateMove): UltimateState = Ultimate.play(state, m)

    private fun terminal(state: UltimateState, me: Int, ply: Int): Int? = when (val o = Ultimate.outcome(state)) {
        is Outcome.Winner -> if (o.player == me) 100000 - ply else -100000 + ply
        Outcome.Draw -> 0
        else -> null
    }

    private val LINES = listOf(
        intArrayOf(0, 1, 2), intArrayOf(3, 4, 5), intArrayOf(6, 7, 8),
        intArrayOf(0, 3, 6), intArrayOf(1, 4, 7), intArrayOf(2, 5, 8),
        intArrayOf(0, 4, 8), intArrayOf(2, 4, 6),
    )

    private val LOCAL = LINES

    private fun evaluate(state: UltimateState, me: Int): Int {
        val opp = 1 - me
        var score = 0
        for (b in 0..8) {
            when (state.boards[b]) {
                me -> score += 120
                opp -> score -= 120
                UltimateState.DRAWN -> score -= 5
                else -> {
                    // Local lines: count our two-in-a-row and block the opponent's.
                    val local = state.cells.subList(b * 9, b * 9 + 9)
                    for (line in LOCAL) {
                        val mine = line.count { local[it] == me }
                        val theirs = line.count { local[it] == opp }
                        if (mine == 2 && theirs == 0) score += 14
                        if (theirs == 2 && mine == 0) score -= 16
                        if (mine == 1) score += 2
                    }
                }
            }
        }
        for (line in LINES) {
            val mine = line.count { state.boards[it] == me }
            val theirs = line.count { state.boards[it] == opp }
            val blocked = line.any { state.boards[it] == UltimateState.DRAWN }
            if (!blocked) {
                if (mine == 2) score += 700
                if (theirs == 2) score -= 800
            }
        }
        // Sending the opponent to a finished/weak board is good; having the free choice is good.
        if (state.next == UltimateState.FREE) score += 8
        return score
    }

    private fun alphaBeta(state: UltimateState, me: Int, depth: Int, alpha0: Int, beta0: Int, ply: Int, s: Search): Int {
        terminal(state, me, ply)?.let { return it }
        if (depth <= 0 || s.tick()) return evaluate(state, me)
        val moves = legal(state)
        if (moves.isEmpty()) return evaluate(state, me)
        var alpha = alpha0
        var beta = beta0
        if (state.turn == me) {
            var best = -200000
            for (m in moves) {
                val v = alphaBeta(play(state, m), me, depth - 1, alpha, beta, ply + 1, s)
                if (v > best) best = v
                if (best > alpha) alpha = best
                if (alpha >= beta || s.stopped) break
            }
            return best
        }
        var best = 200000
        for (m in moves) {
            val v = alphaBeta(play(state, m), me, depth - 1, alpha, beta, ply + 1, s)
            if (v < best) best = v
            if (best < beta) beta = best
            if (alpha >= beta || s.stopped) break
        }
        return best
    }

    private fun hard(state: UltimateState, legal: List<UltimateMove>, rng: Random, deadline: BotDeadline): UltimateMove {
        val me = state.turn
        val ownLimit = System.nanoTime() + timeLimitMs * 1_000_000L
        val search = Search(BotDeadline(minOf(ownLimit, deadline.endNanos)), nodeLimit)
        // A quick legal move is the last resort; depth 1 replaces it as soon as one move is scored.
        var best = legal[rng.nextInt(legal.size)]
        for (depth in 1..8) {
            var bestThis = -200000
            var bestMove: UltimateMove? = null
            var alpha = -200000
            for (m in legal) {
                val v = alphaBeta(play(state, m), me, depth - 1, alpha, 200000, 0, search)
                if (v > bestThis) { bestThis = v; bestMove = m }
                if (v > alpha) alpha = v
                if (search.stopped) break
            }
            if (bestMove != null && (depth == 1 || !search.stopped)) best = bestMove
            if (search.stopped || search.deadline.expired()) break
        }
        return best
    }

    private fun medium(state: UltimateState, legal: List<UltimateMove>, rng: Random, deadline: BotDeadline): UltimateMove {
        val me = state.turn
        val scored = ArrayList<Pair<UltimateMove, Int>>()
        for (m in legal) {
            if (deadline.expired()) return legal[rng.nextInt(legal.size)]
            val ns = play(state, m)
            scored.add(m to (terminal(ns, me, 1) ?: evaluate(ns, me)))
        }
        scored.sortWith(compareByDescending<Pair<UltimateMove, Int>> { it.second }.thenBy { it.first.board * 9 + it.first.cell })
        if (scored.size > 1 && scored[0].second < 95000 && rng.nextDouble() < 0.12) return scored[1].first
        return scored[0].first
    }

    private fun easy(state: UltimateState, legal: List<UltimateMove>, rng: Random, deadline: BotDeadline): UltimateMove {
        val me = state.turn
        val scored = ArrayList<Pair<UltimateMove, Int>>()
        for (m in legal) {
            if (deadline.expired()) return legal[rng.nextInt(legal.size)]
            scored.add(m to evaluate(play(state, m), me))
        }
        scored.sortWith(compareByDescending<Pair<UltimateMove, Int>> { it.second }.thenBy { it.first.board * 9 + it.first.cell })
        if (scored.size > 1 && rng.nextDouble() < 0.42) {
            return scored[1 + rng.nextInt(minOf(3, scored.size - 1))].first
        }
        return scored[0].first
    }
}
