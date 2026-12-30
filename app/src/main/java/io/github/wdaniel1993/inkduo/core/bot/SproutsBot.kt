package io.github.wdaniel1993.inkduo.core.bot

import io.github.wdaniel1993.inkduo.games.sprouts.Sprouts
import io.github.wdaniel1993.inkduo.games.sprouts.SproutsMove
import io.github.wdaniel1993.inkduo.games.sprouts.SproutsSearch
import io.github.wdaniel1993.inkduo.games.sprouts.SproutsState
import java.util.Random

/**
 * Sprouts against Owl. Every move is a real line from [SproutsSearch] (the same search that
 * decides whether a line is left), so the bot plans exactly the lines a player could draw.
 *
 * Sprouts is a parity game: every move uses two line ends and gives one back, so with no space
 * lost a game of n dots lasts 3n - 1 moves — the last line decides, and the only way to change
 * that is to cut free ends off where they can never be joined (the game ends early). The value of
 * a position ([Position.value]) therefore counts, per free-space component, how many line ends can
 * still leave their dots into it: a component with e usable ends carries e - 1 more lines, and
 * whose turn it is when those run out says who makes the last line.
 *
 * Sprouts is a parity game, and no search depth changed that in the tournament: a game of n dots
 * with space to spare lasts 3n - 1 moves, so the winner is decided by the dot count and the
 * starter, and **Hard** (three plies, and a full sweep of the other player's answers) did not
 * beat **Medium** clearly (57.5% and 47.5% of decided games in two 40-game runs, both starters,
 * sides swapped). The bot therefore offers **two levels**:
 *
 * - **Medium** looks two plies: it takes an immediate win and values the position after the
 *   answer, but cannot see a trap one move further out.
 * - **Easy** mostly just draws one of a few lines and only now and then ([EASY_CAREFUL]) looks
 *   one move ahead; it never sees a trap or an ending.
 *
 * [BotLevel.HARD] plays as Medium, so the shared level enum never gives a Sprouts player a
 * random bot; the Sprouts screens do not offer it.
 *
 * Positions it looks at are the search's own raster ([SproutsSearch.FreeGrid]) and its own links,
 * so the bot never believes in a line the game does not have, and never faces a position with a
 * line left and no move to give.
 */
class SproutsBot : Bot<SproutsState, SproutsMove> {

    /** One position as the bot sees it: the raster, the links, the value. */
    private class Position(val state: SproutsState) {
        val grid = SproutsSearch.FreeGrid(state)

        /** The pairs of dots that can still be joined (loops last), from the game's own search. */
        val links: List<SproutsSearch.Link> = SproutsSearch.links(state, grid)

        /** Per dot: how many exit cells it has in each free component. */
        private val exitsByComp: List<Map<Int, Int>> = state.dots.indices.map { d ->
            val counts = HashMap<Int, Int>()
            for (cell in grid.exits[d]) {
                val id = grid.comp[cell]
                if (id >= 0) counts[id] = (counts[id] ?: 0) + 1
            }
            counts
        }

        /**
         * Whose turn it is when the joinable line ends run out: per component the usable ends are
         * the free ends of the dots that can leave into it; e ends carry e - 1 more lines. Trapped
         * ends (a dot with no free cell beside it) count for nothing, so a cut region ends the game
         * early. A dot that can reach two components gives its ends to the one with more room (the
         * larger number of exit cells), the rest to the other. Returns the value for [me]: a win if
         * the last line is [me]'s.
         */
        fun value(me: Int): Int {
            val endsByComp = HashMap<Int, Int>()
            for (i in state.dots.indices) {
                val free = state.dots[i].free
                if (free <= 0) continue
                val counts = exitsByComp[i]
                if (counts.isEmpty()) continue
                val order = counts.entries.sortedWith(
                    compareByDescending<Map.Entry<Int, Int>> { it.value }.thenBy { it.key },
                )
                val base = free / order.size
                val extra = free % order.size
                for ((k, e) in order.withIndex()) {
                    endsByComp[e.key] = (endsByComp[e.key] ?: 0) + base + if (k < extra) 1 else 0
                }
            }
            var moves = 0
            for (e in endsByComp.values) moves += maxOf(0, e - 1)
            // With `moves` lines left the side to move makes the last one iff the count is odd.
            val winner = if (moves % 2 == 1) state.turn else 1 - state.turn
            val edge = minOf(moves, 24)
            val base = if (winner == me) WIN + edge else -WIN - edge
            // Room to play: own choices count for the mover, the other player's against.
            val mob = minOf(links.size, 40) * MOBILITY_WEIGHT
            return base + if (state.turn == me) mob else -mob
        }

        /**
         * Up to [limit] real lines (each checked by the gap rule), the links shuffled by [rng].
         * Two dots first: a loop is the dearest line to find and the odd one out, so it is only
         * looked at when no line between two dots is left. Stops at the deadline. [wide] draws the
         * lines the way Owl plays them — through open space, as soft curves — which costs more, so
         * the search inside the tree uses the cheap shortest path.
         */
        fun options(rng: Random, limit: Int, deadline: BotDeadline, wide: Boolean = false): List<SproutsMove> {
            val out = ArrayList<SproutsMove>(limit)
            if (links.isEmpty()) return out
            val order = links.shuffled(rng).sortedBy { if (it.a == it.b) 1 else 0 }
            var tried = 0
            for (link in order) {
                if (out.size >= limit || tried >= limit * 3 || deadline.expired()) break
                tried++
                SproutsSearch.line(state, link, grid, wide = wide)?.let { out.add(it) }
            }
            return out
        }
    }

    override fun move(state: SproutsState, level: BotLevel, seed: Long, deadline: BotDeadline): SproutsMove? {
        if (state.over) return null
        val rng = Random(seed)
        val pos = Position(state)
        // Quick legal line first, never cut by the deadline: whatever happens, Owl moves. A line
        // the fine raster misses is looked for on the coarser one by the game's own random move.
        val quick = pos.options(rng, 1, BotDeadline.NONE, wide = true).firstOrNull()
            ?: SproutsSearch.randomMove(state, rng, deadlineNanos = deadline.endNanos)
            ?: return null
        if (deadline.expired()) return quick
        // A candidate's own work (one line, one position) runs a few ms past the last check, so
        // the search stops a little early: what comes back is inside the turn, not just near it.
        val search = BotDeadline(deadline.endNanos - SEARCH_MARGIN_NANOS)
        if (deadline.endNanos != Long.MAX_VALUE && search.expired()) return quick
        val pick = if (level == BotLevel.EASY) {
            easy(pos, rng, search)
        } else {
            // Two levels only: Hard plays as Medium (see the class comment).
            root(pos, DEPTH, BRANCH, INNER, rng, search)
        }
        return pick ?: quick
    }

    /** The root of a search: every candidate line is valued; ties are picked by the seed. */
    private fun root(
        pos: Position,
        depth: Int,
        branch: Int,
        inner: Int,
        rng: Random,
        deadline: BotDeadline,
    ): SproutsMove? {
        val state = pos.state
        val me = state.turn
        val moves = pos.options(rng, branch, deadline, wide = true)
        if (moves.isEmpty()) return null
        var best = Int.MIN_VALUE
        val ties = ArrayList<SproutsMove>()
        for (m in moves) {
            if (deadline.expired()) break
            val v = search(Sprouts.play(state, m), me, depth - 1, inner, rng, deadline)
            if (v == SEARCH_ABORTED) break
            if (v > best) {
                best = v
                ties.clear()
                ties.add(m)
            } else if (v == best) {
                ties.add(m)
            }
        }
        if (ties.isEmpty()) return moves[rng.nextInt(moves.size)]
        return ties[rng.nextInt(ties.size)]
    }

    /** Maximise for [me], minimise for the other player; the side to move with no line loses. */
    private fun search(
        s: SproutsState,
        me: Int,
        depth: Int,
        branch: Int,
        rng: Random,
        deadline: BotDeadline,
    ): Int {
        if (deadline.expired()) return SEARCH_ABORTED
        val pos = Position(s)
        if (depth <= 0) return pos.value(me)
        val moves = pos.options(rng, branch, deadline)
        if (moves.isEmpty()) return if (s.turn == me) -WIN else WIN
        val player = s.turn
        var best = if (player == me) -WIN else WIN
        for (m in moves) {
            if (deadline.expired()) return SEARCH_ABORTED
            val v = search(Sprouts.play(s, m), me, depth - 1, branch, rng, deadline)
            if (v == SEARCH_ABORTED) return SEARCH_ABORTED
            if (player == me) {
                if (v > best) best = v
                if (best >= WIN) break
            } else {
                if (v < best) best = v
                if (best <= -WIN) break
            }
        }
        return best
    }

    /**
     * Easy: a beginner's line — any of a few lines will do (now and then it finds the best one of
     * them by the one-ply value, mostly it just draws).
     */
    private fun easy(pos: Position, rng: Random, deadline: BotDeadline): SproutsMove? {
        val state = pos.state
        val me = state.turn
        val moves = pos.options(rng, EASY_BRANCH, deadline, wide = true)
        if (moves.isEmpty()) return null
        if (rng.nextDouble() >= EASY_CAREFUL) return moves[rng.nextInt(moves.size)]
        var best = Int.MIN_VALUE
        var bestMove = moves[0]
        for (m in moves) {
            if (deadline.expired()) break
            val v = Position(Sprouts.play(state, m)).value(me)
            if (v > best) {
                best = v
                bestMove = m
            }
        }
        return bestMove
    }

    private companion object {
        /** A position whose last line is the bot's own, inside the search and at the root. */
        const val WIN = 100_000

        /** Kept free at the end of the turn: one candidate's work can run a few ms past a check. */
        const val SEARCH_MARGIN_NANOS = 30_000_000L

        /** What one usable link is worth to the player to move (on top of the parity verdict). */
        const val MOBILITY_WEIGHT = 2

        /** The searching level (Medium, and Hard with it) looks two plies ahead. */
        const val DEPTH = 2

        /** Lines looked at from the start position and at the answer. */
        const val BRANCH = 6
        const val INNER = 3

        /** Easy's lines and how often it takes the best of them by the one-ply value. */
        const val EASY_BRANCH = 4
        const val EASY_CAREFUL = 0.35
    }
}
