package io.github.wdaniel1993.inkduo.core.bot

import io.github.wdaniel1993.inkduo.core.game.Outcome
import io.github.wdaniel1993.inkduo.games.tictactoe.Cell
import io.github.wdaniel1993.inkduo.games.tictactoe.TicTacToe
import io.github.wdaniel1993.inkduo.games.tictactoe.TicTacToeState
import java.util.Random

/** Tic Tac Toe: Hard is exact minimax and never loses; Medium looks two plies; Easy errs. */
class TicTacToeBot : Bot<TicTacToeState, Cell> {

    override fun move(state: TicTacToeState, level: BotLevel, seed: Long, deadline: BotDeadline): Cell? {
        if (TicTacToe.outcome(state) != null) return null
        val legal = (0 until 9).filter { state.cells[it] == null }.map { Cell(it / 3, it % 3) }
        if (legal.isEmpty()) return null
        val rng = Random(seed)
        if (deadline.expired()) return legal[rng.nextInt(legal.size)]
        return when (level) {
            BotLevel.HARD -> bestFull(state, legal, rng, deadline)
            BotLevel.MEDIUM -> medium(state, legal, rng, deadline)
            BotLevel.EASY -> easy(state, legal, rng, deadline)
        }
    }

    private fun legalOf(state: TicTacToeState): List<Cell> =
        if (TicTacToe.outcome(state) != null) emptyList()
        else (0 until 9).filter { state.cells[it] == null }.map { Cell(it / 3, it % 3) }

    private fun play(state: TicTacToeState, cell: Cell): TicTacToeState = TicTacToe.play(state, cell)

    private fun winnerScore(state: TicTacToeState, me: Int, depth: Int): Int? = when (val o = TicTacToe.outcome(state)) {
        is Outcome.Winner -> if (o.player == me) 100 - depth else -100 + depth
        Outcome.Draw -> 0
        else -> null
    }

    private val memo = HashMap<String, Int>()

    private fun minimax(state: TicTacToeState, me: Int, depth: Int, deadline: BotDeadline, nodes: IntArray): Int {
        if ((nodes[0]++ and 63) == 0 && deadline.expired()) return SEARCH_ABORTED
        val key = state.cells.joinToString("") { it?.toString() ?: "." } + state.turn + ":" + me
        memo[key]?.let { return it }
        winnerScore(state, me, depth)?.let { memo[key] = it; return it }
        val moves = legalOf(state)
        var best = if (state.turn == me) -1000 else 1000
        for (m in moves) {
            val v = minimax(play(state, m), me, depth + 1, deadline, nodes)
            if (v == SEARCH_ABORTED) return SEARCH_ABORTED
            best = if (state.turn == me) maxOf(best, v) else minOf(best, v)
        }
        memo[key] = best
        return best
    }

    /** Exact search; a deadline mid-way keeps the best of the candidates already solved. */
    private fun bestFull(state: TicTacToeState, legal: List<Cell>, rng: Random, deadline: BotDeadline): Cell {
        val me = state.turn
        var best = -2000
        val picks = ArrayList<Cell>()
        val nodes = IntArray(1)
        for (m in legal) {
            if (deadline.expired()) break
            val v = minimax(play(state, m), me, 1, deadline, nodes)
            if (v == SEARCH_ABORTED) break
            if (v > best) { best = v; picks.clear(); picks.add(m) } else if (v == best) picks.add(m)
        }
        // Last resort (nothing solved in time): any quick legal move.
        if (picks.isEmpty()) return legal[rng.nextInt(legal.size)]
        return picks[rng.nextInt(picks.size)]
    }

    /** Two plies (my move, their best answer) with a small heuristic; a rare plausible slip. */
    private fun medium(state: TicTacToeState, legal: List<Cell>, rng: Random, deadline: BotDeadline): Cell {
        val me = state.turn
        val scored = ArrayList<Pair<Cell, Int>>()
        for (m in legal) {
            if (deadline.expired()) return legal[rng.nextInt(legal.size)]
            val ns = play(state, m)
            val v = winnerScore(ns, me, 0) ?: (-bestReply(ns, me, deadline) * 10)
            scored.add(m to v)
        }
        scored.sortWith(compareByDescending<Pair<Cell, Int>> { it.second }.thenBy { it.first.index })
        // A fair opponent: mostly the best two-ply move, now and then the next plausible one.
        if (scored.size > 1 && scored[0].second < 90 && rng.nextDouble() < 0.12) return scored[1].first
        return scored[0].first
    }

    private fun bestReply(state: TicTacToeState, me: Int, deadline: BotDeadline): Int {
        val opp = state.turn
        var worst = -999
        for (m in legalOf(state)) {
            if (deadline.expired()) break
            val ns = play(state, m)
            val v = when (val o = TicTacToe.outcome(ns)) {
                is Outcome.Winner -> if (o.player == opp) 30 else -30
                Outcome.Draw -> 0
                else -> heuristic(ns, opp)
            }
            if (v > worst) worst = v
        }
        return worst
    }

    private fun heuristic(state: TicTacToeState, player: Int): Int {
        var score = 0
        if (state.cells[4] == player) score += 4 else if (state.cells[4] != null) score -= 4
        for (i in listOf(0, 2, 6, 8)) if (state.cells[i] == player) score += 2 else if (state.cells[i] != null) score -= 2
        for (line in LINES) {
            val mine = line.count { state.cells[it] == player }
            val theirs = line.count { state.cells[it] != null && state.cells[it] != player }
            if (theirs == 0) score += mine * 2
            if (mine == 0) score -= theirs * 2
        }
        return score
    }

    /** Easy: still sees an immediate win or block, but picks a plausible lesser move otherwise. */
    private fun easy(state: TicTacToeState, legal: List<Cell>, rng: Random, deadline: BotDeadline): Cell {
        val me = state.turn
        val opp = 1 - me
        val win = legal.firstOrNull { play(state, it).let { ns -> TicTacToe.outcome(ns) == Outcome.Winner(me) } }
        if (win != null) return win
        val block = legal.firstOrNull { m ->
            val ns = play(state, m)
            legalOf(ns).any { reply -> TicTacToe.outcome(play(ns, reply)) == Outcome.Winner(opp) }
        }
        // Never looks random: score every legal cell, then sometimes choose the second-best.
        val ranked = ArrayList<Pair<Cell, Int>>()
        for (m in legal) {
            if (deadline.expired()) return legal[rng.nextInt(legal.size)]
            ranked.add(m to heuristic(play(state, m), me))
        }
        ranked.sortWith(compareByDescending<Pair<Cell, Int>> { it.second }.thenBy { it.first.index })
        if (block != null && rng.nextDouble() < 0.45) {
            // A real mistake: forget the block and take a different plausible cell.
            val others = ranked.filter { it.first != block }
            if (others.isNotEmpty()) return others[rng.nextInt(minOf(2, others.size))].first
        }
        if (ranked.size > 1 && rng.nextDouble() < 0.35) {
            return ranked[1 + rng.nextInt(minOf(2, ranked.size - 1))].first
        }
        return ranked[0].first
    }

    private companion object {
        val LINES = listOf(
            intArrayOf(0, 1, 2), intArrayOf(3, 4, 5), intArrayOf(6, 7, 8),
            intArrayOf(0, 3, 6), intArrayOf(1, 4, 7), intArrayOf(2, 5, 8),
            intArrayOf(0, 4, 8), intArrayOf(2, 4, 6),
        )
    }
}
