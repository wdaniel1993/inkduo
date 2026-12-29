package io.github.wdaniel1993.inkduo.core.bot

import io.github.wdaniel1993.inkduo.core.game.Outcome
import io.github.wdaniel1993.inkduo.games.dotsandboxes.DotsAndBoxes
import io.github.wdaniel1993.inkduo.games.dotsandboxes.DotsAndBoxesState
import io.github.wdaniel1993.inkduo.games.dotsandboxes.Edge
import java.util.Random

/**
 * Dots and Boxes: takes safe boxes, avoids the third side, hands out two boxes when a chain must
 * be opened, and solves the last few lines exactly.
 */
class DotsAndBoxesBot : Bot<DotsAndBoxesState, Edge> {

    companion object {
        const val EXACT_LEFT = 6
    }

    override fun move(state: DotsAndBoxesState, level: BotLevel, seed: Long, deadline: BotDeadline): Edge? {
        if (DotsAndBoxes.outcome(state) != null) return null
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

    private fun quick(legal: List<Edge>, rng: Random): Edge = legal[rng.nextInt(legal.size)]

    private fun legal(state: DotsAndBoxesState): List<Edge> {
        if (DotsAndBoxes.outcome(state) != null) return emptyList()
        val out = ArrayList<Edge>()
        val b = state.boxesPerSide
        for (r in 0 until state.size) for (c in 0 until b) {
            val e = Edge(true, r, c)
            if (!state.has(e)) out.add(e)
        }
        for (r in 0 until b) for (c in 0 until state.size) {
            val e = Edge(false, r, c)
            if (!state.has(e)) out.add(e)
        }
        return out
    }

    private fun play(state: DotsAndBoxesState, m: Edge): DotsAndBoxesState = DotsAndBoxes.play(state, m)

    private fun left(state: DotsAndBoxesState): Int =
        state.horizontal.count { !it } + state.vertical.count { !it }

    private fun sides(state: DotsAndBoxesState, row: Int, col: Int): Int =
        (if (state.horizontal[state.hIndex(row, col)]) 1 else 0) +
            (if (state.horizontal[state.hIndex(row + 1, col)]) 1 else 0) +
            (if (state.vertical[state.vIndex(row, col)]) 1 else 0) +
            (if (state.vertical[state.vIndex(row, col + 1)]) 1 else 0)

    private fun gained(state: DotsAndBoxesState, next: DotsAndBoxesState): Int =
        DotsAndBoxes.newBoxes(state, next)

    private fun thirdSides(state: DotsAndBoxesState): Int {
        var n = 0
        for (r in 0 until state.boxesPerSide) for (c in 0 until state.boxesPerSide) {
            if (state.owners[r * state.boxesPerSide + c] == null && sides(state, r, c) == 3) n++
        }
        return n
    }

    private fun safeMoves(state: DotsAndBoxesState, legal: List<Edge>): List<Edge> =
        legal.filter { e -> val ns = play(state, e); gained(state, ns) == 0 && thirdSides(ns) == 0 }

    /** Boxes the opponent takes greedily after [move] before being forced to open again. */
    private fun handoutCost(state: DotsAndBoxesState, move: Edge): Int {
        var ns = play(state, move)
        if (ns.turn == state.turn) return -100 // we kept the turn / took a box
        var taken = 0
        while (true) {
            val grabs = legal(ns).map { e -> val after = play(ns, e); e to after }
                .filter { (_, after) -> gained(ns, after) > 0 }
            if (grabs.isEmpty()) break
            val best = grabs.maxByOrNull { (_, after) -> gained(ns, after) }!!
            taken += gained(ns, best.second)
            ns = best.second
            if (DotsAndBoxes.outcome(ns) != null) break
        }
        return taken
    }

    private fun chainLengths(state: DotsAndBoxesState): List<Int> {
        // Connected groups of unowned boxes linked through missing internal edges.
        val b = state.boxesPerSide
        val seen = BooleanArray(b * b)
        val out = ArrayList<Int>()
        fun openBoxes(): List<Pair<Int, Int>> = (0 until b * b).map { it / b to it % b }
            .filter { (r, c) -> state.owners[r * b + c] == null }
        for ((sr, sc) in openBoxes()) {
            if (seen[sr * b + sc]) continue
            var count = 0
            val q = ArrayDeque<Pair<Int, Int>>()
            q.add(sr to sc); seen[sr * b + sc] = true
            while (q.isNotEmpty()) {
                val (r, c) = q.removeFirst(); count++
                val neigh = listOfNotNull(
                    if (c + 1 < b && state.owners[r * b + c + 1] == null) r to c + 1 else null,
                    if (r + 1 < b && state.owners[(r + 1) * b + c] == null) r + 1 to c else null,
                    if (c - 1 >= 0 && state.owners[r * b + c - 1] == null) r to c - 1 else null,
                    if (r - 1 >= 0 && state.owners[(r - 1) * b + c] == null) r - 1 to c else null,
                )
                for ((nr, nc) in neigh) if (!seen[nr * b + nc]) { seen[nr * b + nc] = true; q.add(nr to nc) }
            }
            if (count >= 2) out.add(count)
        }
        return out
    }

    /** Exact score difference (boxes for the mover minus boxes for the other) from this state. */
    private val exactMemo = HashMap<String, Int>()

    private fun exact(state: DotsAndBoxesState, deadline: BotDeadline, nodes: IntArray): Int {
        if ((nodes[0]++ and 63) == 0 && deadline.expired()) return SEARCH_ABORTED
        when (val o = DotsAndBoxes.outcome(state)) {
            is Outcome.Scored -> return o.scores[state.turn] - o.scores[1 - state.turn]
            else -> {}
        }
        val k = (if (state.turn == 0) "0" else "1") + state.horizontal.joinToString("") { if (it) "1" else "0" } +
            state.vertical.joinToString("") { if (it) "1" else "0" } + state.owners.joinToString("") { it?.toString() ?: "." }
        exactMemo[k]?.let { return it }
        val moves = legal(state)
        var best = Int.MIN_VALUE / 4
        val who = state.turn
        for (m in moves) {
            val ns = play(state, m)
            val got = gained(state, ns)
            val rest = exact(ns, deadline, nodes)
            if (rest == SEARCH_ABORTED) return SEARCH_ABORTED
            val v = if (ns.turn == who) got + rest else got - rest
            if (v > best) best = v
        }
        exactMemo[k] = best
        return best
    }

    private fun hard(state: DotsAndBoxesState, legal: List<Edge>, rng: Random, deadline: BotDeadline): Edge {
        if (left(state) <= EXACT_LEFT) {
            val who = state.turn
            val nodes = IntArray(1)
            var bestV = Int.MIN_VALUE
            var best: Edge? = null
            for (m in legal.sortedBy { edgeKey(it) }) {
                if (deadline.expired()) break
                val ns = play(state, m)
                val got = gained(state, ns)
                val rest = exact(ns, deadline, nodes)
                if (rest == SEARCH_ABORTED) break
                val v = if (ns.turn == who) got + rest else got - rest
                if (v > bestV) { bestV = v; best = m }
            }
            return best ?: quick(legal, rng)
        }
        val take = legal.map { m -> m to play(state, m) }.map { (m, ns) -> Triple(m, ns, gained(state, ns)) }
            .filter { it.third > 0 }
        if (take.isNotEmpty()) {
            val best = take.maxByOrNull { it.third }!!
            return best.first
        }
        val safe = safeMoves(state, legal)
        if (safe.isNotEmpty()) {
            // Prefer a safe move that leaves the opponent the fewest safe continuations.
            var best = Int.MIN_VALUE
            val ties = ArrayList<Edge>()
            for (m in safe.sortedBy { edgeKey(it) }) {
                if (deadline.expired()) break
                val ns = play(state, m)
                val v = -safeMoves(ns, legal(ns)).size
                if (v > best) { best = v; ties.clear(); ties.add(m) } else if (v == best) ties.add(m)
            }
            if (ties.isEmpty()) return quick(legal, rng)
            return ties.sortedBy { edgeKey(it) }.let { it[rng.nextInt(it.size)] }
        }
        // Forced to open: count chains, hand out as few boxes as possible (two when a chain
        // needs the double-cross); the chain count decides between equal handouts.
        val costs = ArrayList<Pair<Edge, Int>>()
        for (m in legal.sortedBy { edgeKey(it) }) {
            if (deadline.expired()) break
            costs.add(m to handoutCost(state, m))
        }
        if (costs.isEmpty()) return quick(legal, rng)
        val chains = chainLengths(state)
        val minCost = costs.minOf { it.second }
        val choose = if (chains.isNotEmpty()) {
            val two = costs.filter { it.second == 2 }
            if (minCost >= 3 && two.isNotEmpty()) two else costs.filter { it.second == minCost }
        } else costs.filter { it.second == minCost }
        return choose.first().first
    }

    private fun medium(state: DotsAndBoxesState, legal: List<Edge>, rng: Random, deadline: BotDeadline): Edge {
        if (left(state) <= 2) {
            val who = state.turn
            val nodes = IntArray(1)
            var bestV = Int.MIN_VALUE
            var best: Edge? = null
            for (m in legal.sortedBy { edgeKey(it) }) {
                if (deadline.expired()) break
                val ns = play(state, m)
                val got = gained(state, ns)
                val rest = exact(ns, deadline, nodes)
                if (rest == SEARCH_ABORTED) break
                val v = if (ns.turn == who) got + rest else got - rest
                if (v > bestV) { bestV = v; best = m }
            }
            return best ?: quick(legal, rng)
        }
        val take = legal.map { m -> m to play(state, m) }.map { (m, ns) -> m to gained(state, ns) }.filter { it.second > 0 }
        if (take.isNotEmpty()) return take.maxByOrNull { it.second }!!.first
        val safe = safeMoves(state, legal)
        if (safe.isNotEmpty()) return safe.sortedBy { edgeKey(it) }[rng.nextInt(minOf(5, safe.size))]
        // Fair, not a chain counter: it avoids the third side but opens without counting.
        return legal.sortedBy { edgeKey(it) }[rng.nextInt(minOf(4, legal.size))]
    }

    private fun easy(state: DotsAndBoxesState, legal: List<Edge>, rng: Random, deadline: BotDeadline): Edge {
        val ranked = ArrayList<Pair<Edge, Int>>()
        for (m in legal) {
            if (deadline.expired()) return quick(legal, rng)
            val ns = play(state, m)
            val g = gained(state, ns)
            val third = if (g == 0) -thirdSides(ns) * 5 else 20
            ranked.add(m to (g * 50 + third))
        }
        ranked.sortWith(compareByDescending<Pair<Edge, Int>> { it.second }.thenBy { edgeKey(it.first) })
        // Real mistakes: skip the clear best move for a plausible lesser one now and then.
        if (ranked.size > 1 && rng.nextDouble() < 0.55) {
            return ranked[1 + rng.nextInt(minOf(2, ranked.size - 1))].first
        }
        return ranked[0].first
    }

    private fun edgeKey(e: Edge): String = (if (e.horizontal) "H" else "V") + e.row + ":" + e.col
}
