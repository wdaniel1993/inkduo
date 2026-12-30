package io.github.wdaniel1993.inkduo.core.bot

import io.github.wdaniel1993.inkduo.games.sprouts.Sprouts
import io.github.wdaniel1993.inkduo.games.sprouts.SproutsMove
import io.github.wdaniel1993.inkduo.games.sprouts.SproutsSearch
import io.github.wdaniel1993.inkduo.games.sprouts.SproutsState
import java.util.Random
import kotlin.math.hypot

/**
 * Sprouts against Owl. Every move is a real line from [SproutsSearch] (the same search that
 * decides whether a line is left), so the bot plans exactly the lines a player could draw.
 *
 * Sprouts is a parity game: every move uses two line ends and gives one back, so with no space
 * lost a game of n dots lasts 3n - 1 moves — the last line decides, and the only way to change
 * that is to cut free ends off where they can never be joined (the game ends early). The value of
 * a position ([evaluate]) therefore counts, per free-space component, how many line ends can
 * still leave their dots into it: a component with e usable ends carries e - 1 more lines, and
 * whose turn it is when those run out says who makes the last line.
 *
 * - **Hard** searches three plies (its own line, the answer, the answer's answer) with that value
 *   at the leaves, so it sees an immediate win (a line that leaves the other player none) and a
 *   trap the other player would spring on it. A node budget and the deadline keep it inside the
 *   turn.
 * - **Medium** looks two plies: it takes an immediate win and values the position after the
 *   answer, but cannot see a trap one move further out.
 * - **Easy** mostly just draws one of a few lines and only now and then ([EASY_CAREFUL]) looks
 *   one move ahead; it never sees a trap or an ending.
 *
 * The search builds only the free-space raster of the position ([SproutsSearch.FreeGrid]); which
 * components a dot can leave into is read off the ring of cells around it, not the stroke-accurate
 * stub check, and every line it hands back is a real [SproutsSearch.line] checked by the gap rule.
 */
class SproutsBot : Bot<SproutsState, SproutsMove> {

    /** One position as the bot sees it: the raster, the cells beside every dot, the usable links. */
    private class Position(val state: SproutsState, val side: Float = SproutsSearch.SIDE) {
        val grid = SproutsSearch.FreeGrid(state, side)

        /** Component id of every free cell within reach of each dot (repeats kept for the loop count). */
        val cells: List<List<Int>> = state.dots.indices.map { dotCells(it) }

        val links: List<SproutsSearch.Link> = buildLinks()

        private fun dotCells(d: Int): List<Int> {
            val dot = state.dots[d]
            val reach = Sprouts.attach(state.area) + 2.2f * grid.cell
            val c0 = (((dot.x - reach - state.area.left) / grid.cell).toInt()).coerceIn(0, grid.cols - 1)
            val c1 = (((dot.x + reach - state.area.left) / grid.cell).toInt()).coerceIn(0, grid.cols - 1)
            val r0 = (((dot.y - reach - state.area.top) / grid.cell).toInt()).coerceIn(0, grid.rows - 1)
            val r1 = (((dot.y + reach - state.area.top) / grid.cell).toInt()).coerceIn(0, grid.rows - 1)
            val out = ArrayList<Int>()
            for (r in r0..r1) {
                val y = grid.cy(r)
                if (kotlin.math.abs(y - dot.y) > reach) continue
                for (c in c0..c1) {
                    val id = grid.comp[r * grid.cols + c]
                    if (id < 0) continue
                    if (hypot(grid.cx(c) - dot.x, y - dot.y) <= reach) out.add(id)
                }
            }
            return out
        }

        private fun buildLinks(): List<SproutsSearch.Link> {
            val out = ArrayList<SproutsSearch.Link>()
            for (a in state.dots.indices) {
                if (state.dots[a].free < 1 || cells[a].isEmpty()) continue
                val compsA = cells[a].distinct()
                for (b in a until state.dots.size) {
                    if (state.dots[b].free < 1) continue
                    if (a == b) {
                        if (state.dots[a].free < 2) continue
                        for (c in compsA) if (cells[a].count { it == c } >= 2) out.add(SproutsSearch.Link(a, b, c))
                    } else {
                        val compsB = cells[b].toSet()
                        for (c in compsA) if (c in compsB) out.add(SproutsSearch.Link(a, b, c))
                    }
                }
            }
            return out
        }

        /**
         * Whose turn it is when the joinable line ends run out: per component the usable ends are
         * the free ends of the dots that can leave into it; e ends carry e - 1 more lines. Trapped
         * ends (a dot with no free cell beside it) count for nothing, so a cut region ends the game
         * early. Returns the value for [me]: a win if the last line is [me]'s.
         */
        fun value(me: Int): Int {
            val endsByComp = HashMap<Int, Int>()
            for (i in state.dots.indices) {
                val free = state.dots[i].free
                if (free <= 0) continue
                val comps = cells[i].distinct()
                if (comps.isEmpty()) continue
                val base = free / comps.size
                val extra = free % comps.size
                for ((k, c) in comps.withIndex()) {
                    endsByComp[c] = (endsByComp[c] ?: 0) + base + if (k < extra) 1 else 0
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
         * Stops at the deadline; a position the fine grid closes is looked at on the doubled grid.
         */
        fun options(rng: Random, limit: Int, deadline: BotDeadline): List<SproutsMove> {
            val out = lines(rng, limit, deadline)
            if (out.isNotEmpty()) return out
            if (side > SproutsSearch.SIDE) return out
            return Position(state, SproutsSearch.SIDE * 2).lines(rng, limit, deadline)
        }

        private fun lines(rng: Random, limit: Int, deadline: BotDeadline): List<SproutsMove> {
            val out = ArrayList<SproutsMove>(limit)
            if (links.isEmpty()) return out
            // Two dots first: a loop is the dearest line to find and the odd one out, so it is only
            // looked at when no line between two dots is left.
            val order = links.shuffled(rng).sortedBy { if (it.a == it.b) 1 else 0 }
            var tried = 0
            for (link in order) {
                if (out.size >= limit || tried >= limit * 3 || deadline.expired()) break
                tried++
                SproutsSearch.line(state, link, grid)?.let { out.add(it) }
            }
            return out
        }
    }

    override fun move(state: SproutsState, level: BotLevel, seed: Long, deadline: BotDeadline): SproutsMove? {
        if (state.over) return null
        val rng = Random(seed)
        val pos = Position(state)
        // Quick legal line first, never cut by the deadline: whatever happens, Owl moves.
        val quick = pos.options(rng, 1, BotDeadline.NONE).firstOrNull() ?: return null
        if (deadline.expired()) return quick
        val pick = when (level) {
            BotLevel.HARD -> root(pos, HARD_DEPTH, HARD_BRANCH, HARD_INNER, rng, deadline)
            BotLevel.MEDIUM -> root(pos, MEDIUM_DEPTH, MEDIUM_BRANCH, MEDIUM_BRANCH, rng, deadline)
            BotLevel.EASY -> easy(pos, rng, deadline)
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
        val moves = pos.options(rng, branch, deadline)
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
        val moves = pos.options(rng, EASY_BRANCH, deadline)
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

        /** What one usable link is worth to the player to move (on top of the parity verdict). */
        const val MOBILITY_WEIGHT = 2

        /** Hard looks three plies ahead (line, answer, answer's answer). */
        const val HARD_DEPTH = 3

        /** Lines looked at from the start position and deeper, for Hard. */
        const val HARD_BRANCH = 3
        const val HARD_INNER = 2

        /** Medium looks two plies ahead. */
        const val MEDIUM_DEPTH = 2
        const val MEDIUM_BRANCH = 3

        /** Easy's lines and how often it takes the best of them by the one-ply value. */
        const val EASY_BRANCH = 4
        const val EASY_CAREFUL = 0.35
    }
}
