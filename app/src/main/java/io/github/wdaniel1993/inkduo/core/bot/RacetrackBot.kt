package io.github.wdaniel1993.inkduo.core.bot

import io.github.wdaniel1993.inkduo.core.game.Outcome
import io.github.wdaniel1993.inkduo.games.racetrack.Racetrack
import io.github.wdaniel1993.inkduo.games.racetrack.RacetrackMove
import io.github.wdaniel1993.inkduo.games.racetrack.RacetrackState
import java.util.Random

/**
 * Racetrack against Owl.
 *
 * - **Hard** plays off the moves-left-to-the-finish table ([RacetrackTable]): every legal move is
 *   scored by the moves the bot's own car still needs minus the moves the other car still needs,
 *   and a finish that leaves the other car unable to answer is taken at once. The table is the
 *   exact shortest lap from every dot, speed and crossing state, so Hard brakes and turns as
 *   early as a perfect lap requires.
 * - **Medium** looks only a few moves ahead: a depth-limited minimax over the next few turns
 *   with the simple progress round the loop as its value (no table).
 * - **Easy** steers by the same progress but one move at a time, and brakes too late now and
 *   then: with a seeded share of its turns it takes the fastest dot even when it leaves no dot to
 *   drive to next time, so the car crashes there.
 */
class RacetrackBot : Bot<RacetrackState, RacetrackMove> {

    override fun move(state: RacetrackState, level: BotLevel, seed: Long, deadline: BotDeadline): RacetrackMove? {
        if (Racetrack.outcome(state) != null) return null
        val legal = Racetrack.moves(state, state.turn)
        if (legal.isEmpty()) return null
        val rng = Random(seed)
        // The moves-left table is built on a background thread at race start; a bot turn never
        // builds it itself, so a turn inside the deadline stays inside the deadline.
        val table = RacetrackDistances.cached(state.track)
        if (table == null || deadline.expired()) return legal[rng.nextInt(legal.size)]
        val pick = when (level) {
            BotLevel.HARD -> hard(state, legal, table, rng, deadline)
            BotLevel.MEDIUM -> medium(state, legal, table, rng, deadline)
            BotLevel.EASY -> easy(state, legal, table, rng)
        }
        // The game's own rules are the authority: never hand back a move Racetrack.moves does not offer.
        return if (legal.contains(pick)) pick else legal[rng.nextInt(legal.size)]
    }

    // ---------- Hard: the moves-left table ----------

    private fun hard(
        state: RacetrackState,
        legal: List<RacetrackMove>,
        table: RacetrackTable,
        rng: Random,
        deadline: BotDeadline,
    ): RacetrackMove {
        val me = state.turn
        var best = Int.MIN_VALUE
        val ties = ArrayList<RacetrackMove>()
        for (m in legal) {
            if (deadline.expired()) break
            val after = table.play(state, m) ?: continue
            val v = value(after, me, table, 0)
            if (v > best) {
                best = v
                ties.clear()
                ties.add(m)
            } else if (v == best) {
                ties.add(m)
            }
        }
        if (ties.isEmpty()) return legal[rng.nextInt(legal.size)]
        return ties[rng.nextInt(ties.size)]
    }

    /**
     * The table's value of [s] for [me]: how many moves the other car still needs minus how many
     * mine needs, doubled, with one point for having the move. A decided race is worth [WIN].
     */
    internal fun value(s: RacetrackState, me: Int, table: RacetrackTable, depth: Int = 0): Int {
        val out = Racetrack.outcome(s)
        if (out != null) return when (out) {
            is Outcome.Winner -> if (out.player == me) WIN else -WIN
            else -> 0
        }
        if (s.lastChance) {
            // My car has finished; the other player takes one last move and picks it for their
            // own sake, so the value is the worst of their replies for me.
            val enemy = 1 - me
            var worst = WIN
            for (m in Racetrack.moves(s, enemy)) {
                val next = table.play(s, m) ?: continue
                val v = value(next, me, table, depth + 1)
                if (v < worst) worst = v
                if (worst <= -WIN) break
            }
            return worst
        }
        val mine = table.movesLeft(s.car(me), s.crossings(me))
        val theirs = table.movesLeft(s.car(1 - me), s.crossings(1 - me))
        if (mine >= RacetrackTable.INF) return -WIN
        if (theirs >= RacetrackTable.INF) return WIN
        return 2 * (theirs - mine) + if (s.turn == me) 1 else 0
    }

    // ---------- Medium: a few moves ahead, steered by progress round the loop ----------

    private class Budget(var nodes: Int, val deadline: BotDeadline) {
        fun out(): Boolean = nodes <= 0 || deadline.expired()
    }

    private fun medium(
        state: RacetrackState,
        legal: List<RacetrackMove>,
        table: RacetrackTable,
        rng: Random,
        deadline: BotDeadline,
    ): RacetrackMove {
        val me = state.turn
        val budget = Budget(MEDIUM_NODES, deadline)
        var best = Int.MIN_VALUE
        val ties = ArrayList<RacetrackMove>()
        for (m in legal) {
            if (budget.out()) break
            val after = table.play(state, m) ?: continue
            val v = search(after, me, MEDIUM_DEPTH - 1, table, budget)
            if (v > best) {
                best = v
                ties.clear()
                ties.add(m)
            } else if (v == best) {
                ties.add(m)
            }
        }
        if (ties.isEmpty()) return legal[rng.nextInt(legal.size)]
        return ties[rng.nextInt(ties.size)]
    }

    /** Depth-limited minimax: [me] maximises, the other player minimises. */
    private fun search(s: RacetrackState, me: Int, depth: Int, table: RacetrackTable, budget: Budget): Int {
        val out = Racetrack.outcome(s)
        if (out != null) return when (out) {
            is Outcome.Winner -> if (out.player == me) WIN else -WIN
            else -> 0
        }
        if (depth <= 0 || budget.out()) return evaluate(s, me, table)
        val player = s.turn
        val moves = table.moves(s, player)
        if (moves.isEmpty()) return evaluate(s, me, table)
        budget.nodes--
        var best = if (player == me) -WIN else WIN
        for (m in moves) {
            val next = table.play(s, m) ?: continue
            val v = search(next, me, depth - 1, table, budget)
            if (player == me) {
                if (v > best) best = v
                if (best >= WIN) break
            } else {
                if (v < best) best = v
                if (best <= -WIN) break
            }
            if (budget.out()) break
        }
        return best
    }

    /** Progress round the loop, mine minus the other car's, with a small bonus for the move. */
    private fun evaluate(s: RacetrackState, me: Int, table: RacetrackTable): Int {
        val mine = table.progress(s.car(me), s.crossings(me))
        val theirs = table.progress(s.car(1 - me), s.crossings(1 - me))
        var v = ((mine - theirs) * 10f).toInt()
        if (s.turn == me) v += 4
        // No dot left for the player to move: that car loses its next turn (it crashes).
        if (table.moves(s, s.turn).isEmpty()) v += if (s.turn == me) -CRASH_PENALTY else CRASH_PENALTY
        return v
    }

    // ---------- Easy: one move at a time, braking too late now and then ----------

    private class Option(val move: RacetrackMove, val mine: Float, val after: RacetrackState?)

    private fun easy(
        state: RacetrackState,
        legal: List<RacetrackMove>,
        table: RacetrackTable,
        rng: Random,
    ): RacetrackMove {
        val me = state.turn
        val options = ArrayList<Option>(legal.size)
        for (m in legal) {
            val s = table.play(state, m)
            val mine = if (s != null) table.progress(s.car(me), s.crossings(me)) else -Float.MAX_VALUE
            options.add(Option(m, mine, s))
        }
        options.sortWith(compareByDescending<Option> { it.mine }.thenBy { it.move.y }.thenBy { it.move.x })
        val fastest = options[0].move
        // Brakes too late now and then: takes the fastest dot without looking at what comes next.
        if (rng.nextDouble() < EASY_LATE_BRAKE) return fastest
        // Otherwise it looks one turn ahead and keeps a dot it can still drive on from.
        val safe = options.firstOrNull { o -> o.after != null && table.moves(o.after, me).isNotEmpty() }
        return safe?.move ?: fastest
    }

    private companion object {
        /** A decided race outweighs any moves-left difference. */
        const val WIN = 1_000_000

        /** Medium looks this many plies ahead (its own move, the answer, and one more). */
        const val MEDIUM_DEPTH = 3

        /** Node cap for one Medium move, on top of the deadline. */
        const val MEDIUM_NODES = 400

        /** What a lost turn (a crash: no dot left) is worth to Medium's value. */
        const val CRASH_PENALTY = 120

        /** Easy's share of turns where it takes the fastest dot even if it has nowhere to go next. */
        const val EASY_LATE_BRAKE = 0.35
    }
}
