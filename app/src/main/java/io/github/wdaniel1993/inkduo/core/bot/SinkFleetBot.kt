package io.github.wdaniel1993.inkduo.core.bot

import io.github.wdaniel1993.inkduo.games.sinkfleet.SHIP_SIZES
import io.github.wdaniel1993.inkduo.games.sinkfleet.SinkFleet
import io.github.wdaniel1993.inkduo.games.sinkfleet.SinkFleetGeometry
import io.github.wdaniel1993.inkduo.games.sinkfleet.SinkFleetPlayerView
import io.github.wdaniel1993.inkduo.games.sinkfleet.SinkFleetState
import io.github.wdaniel1993.inkduo.games.sinkfleet.SinkMove
import io.github.wdaniel1993.inkduo.games.sinkfleet.SinkPhase
import java.util.Random

/**
 * Owl in Sink the Fleet. Everything it decides comes from a [SinkFleetPlayerView] — its own fleet,
 * its own shots and the results it was shown — never from the full state, so it cannot see the
 * hidden ships. Hard shoots where the most possible ships still fit, Medium follows up its hits,
 * Easy often misses that chance and shoots at random.
 */
class SinkFleetBot : Bot<SinkFleetState, SinkMove> {

    override fun move(state: SinkFleetState, level: BotLevel, seed: Long, deadline: BotDeadline): SinkMove? {
        if (state.phase != SinkPhase.SHOOT || state.turn != 1) return null
        val view = SinkFleet.viewFor(state, 1)
        // The seed the runner hands over hashes the whole state, hidden fleets included; Owl
        // must only ever decide from what it may see, so its own seed comes from the view alone:
        // two games that differ only in the hidden ships give the same shots.
        return SinkMove.Shoot(shoot(view, level, Random(31L * view.hashCode().toLong())))
    }

    companion object {

        /** Easy follows up a hit only this often; the rest of the time it shoots at random. */
        const val EASY_FOLLOW_UP = 0.25

        /**
         * One shot, decided from what the shooting player may see. [view]'s pending shots are
         * this turn's shots that are not resolved yet: they are never shot at twice and their
         * results are not known.
         */
        fun shoot(view: SinkFleetPlayerView, level: BotLevel, random: Random): Int {
            val taken = HashSet<Int>(view.shotsFired.size + view.pending.size)
            taken.addAll(view.shotsFired)
            taken.addAll(view.pending)
            val unshot = (0 until SinkFleetGeometry.CELLS).filter { it !in taken }
            if (unshot.isEmpty()) return 0
            return when (level) {
                BotLevel.EASY ->
                    if (random.nextDouble() < EASY_FOLLOW_UP) followUp(view, unshot, random) ?: unshot[random.nextInt(unshot.size)]
                    else unshot[random.nextInt(unshot.size)]
                BotLevel.MEDIUM -> followUp(view, unshot, random) ?: unshot[random.nextInt(unshot.size)]
                BotLevel.HARD -> densest(view, unshot, random) ?: unshot[random.nextInt(unshot.size)]
            }
        }

        /** Unshot cells beside a hit whose ship has not sunk yet; null when there is no hit open. */
        private fun followUp(view: SinkFleetPlayerView, unshot: List<Int>, random: Random): Int? {
            val sunkCells = view.sunkShips.flatten().toSet()
            val openHits = view.hits.filter { it !in sunkCells }
            if (openHits.isEmpty()) return null
            val open = HashSet(unshot)
            val candidates = ArrayList<Int>()
            for (hit in openHits) {
                val r = hit / SinkFleetGeometry.GRID
                val c = hit % SinkFleetGeometry.GRID
                for ((dr, dc) in listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)) {
                    val nr = r + dr
                    val nc = c + dc
                    if (nr !in 0 until SinkFleetGeometry.GRID || nc !in 0 until SinkFleetGeometry.GRID) continue
                    val cell = nr * SinkFleetGeometry.GRID + nc
                    if (cell in open && cell !in candidates) candidates.add(cell)
                }
            }
            if (candidates.isEmpty()) return null
            return candidates[random.nextInt(candidates.size)]
        }

        /**
         * The unshot cell covered by the most placements of the ships the player knows are still
         * afloat, counting only placements that leave out every missed cell, every sunk ship and
         * the cells touching a sunk ship (ships never touch). Null when no placement fits.
         */
        private fun densest(view: SinkFleetPlayerView, unshot: List<Int>, random: Random): Int? {
            val hitSet = view.hits.toSet()
            val missed = view.shotsFired.filter { it !in hitSet }
            val sunkCells = view.sunkShips.flatten().toSet()
            val blocked = HashSet<Int>(missed.size + sunkCells.size * 9)
            blocked.addAll(missed)
            blocked.addAll(sunkCells)
            for (cell in sunkCells) {
                val r = cell / SinkFleetGeometry.GRID
                val c = cell % SinkFleetGeometry.GRID
                for (dr in -1..1) for (dc in -1..1) {
                    val nr = r + dr
                    val nc = c + dc
                    if (nr in 0 until SinkFleetGeometry.GRID && nc in 0 until SinkFleetGeometry.GRID) {
                        blocked.add(nr * SinkFleetGeometry.GRID + nc)
                    }
                }
            }
            val sizes = SHIP_SIZES.toMutableList()
            for (ship in view.sunkShips) sizes.remove(ship.size)
            if (sizes.isEmpty()) return null
            val counts = IntArray(SinkFleetGeometry.CELLS)
            for (size in sizes) {
                for (placement in SinkFleet.placements(size)) {
                    var ok = true
                    for (cell in placement) {
                        if (cell in blocked) {
                            ok = false
                            break
                        }
                    }
                    if (!ok) continue
                    for (cell in placement) counts[cell]++
                }
            }
            var best = 0
            var bestCells = ArrayList<Int>()
            for (cell in unshot) {
                val n = counts[cell]
                if (n > best) {
                    best = n
                    bestCells = arrayListOf(cell)
                } else if (n == best && n > 0) {
                    bestCells.add(cell)
                }
            }
            if (bestCells.isEmpty()) return null
            return bestCells[random.nextInt(bestCells.size)]
        }
    }
}
