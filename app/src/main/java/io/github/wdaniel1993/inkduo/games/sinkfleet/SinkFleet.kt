package io.github.wdaniel1993.inkduo.games.sinkfleet

import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.BoardFit
import io.github.wdaniel1993.inkduo.core.game.Game
import io.github.wdaniel1993.inkduo.core.game.GameOptions
import io.github.wdaniel1993.inkduo.core.game.MoveResult
import io.github.wdaniel1993.inkduo.core.game.Outcome
import io.github.wdaniel1993.inkduo.core.game.Pt
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import java.util.Random
import kotlin.math.floor

/**
 * Sink the Fleet (duel): an 8 x 8 sea per player, ships of 4, 3, 3 and 2 cells that may not touch
 * (not even at the corners); a turn is three shots, their results shown together after the third.
 * The screen keeps the same two-sea layout for the whole game: one big sea (own sea while
 * placing, the other sea while shooting) and the small own sea below it (during play).
 */
object SinkFleetGeometry {

    const val GRID = 8
    const val CELLS = GRID * GRID

    /** The small own sea below is this fraction of the big sea's side. */
    const val SMALL_SCALE = 0.42f

    /** The gap between the two seas, relative to the big sea's side. */
    const val GAP_SCALE = 0.05f

    /**
     * Room kept free at the top and bottom of the board (a share of its height), so the seas
     * never rest on the board's edge — on a short page the buttons sit right below it.
     */
    const val EDGE_PAD = 0.02f

    /** The two seas of the board: [big] on top and [small] below it, both square. */
    data class Seas(val big: Area, val small: Area)

    fun seas(area: Area): Seas {
        val total = 1f + GAP_SCALE + SMALL_SCALE
        val room = (area.height * (1f - 2f * EDGE_PAD)).coerceAtLeast(0f)
        val side = minOf(area.width, room / total).coerceAtLeast(0f)
        val small = side * SMALL_SCALE
        val gap = side * GAP_SCALE
        val used = side + gap + small
        val top = area.top + (area.height - used) / 2f
        val x = area.left + (area.width - side) / 2f
        val big = Area(x, top, x + side, top + side)
        val smallTop = top + side + gap
        val sx = area.left + (area.width - small) / 2f
        return Seas(big, Area(sx, smallTop, sx + small, smallTop + small))
    }

    fun cellSize(sea: Area): Float = sea.width / GRID

    fun cellRect(sea: Area, cell: Int): Area {
        val size = cellSize(sea)
        val left = sea.left + (cell % GRID) * size
        val top = sea.top + (cell / GRID) * size
        return Area(left, top, left + size, top + size)
    }

    fun cellCenter(sea: Area, cell: Int): Pt {
        val size = cellSize(sea)
        return Pt(sea.left + (cell % GRID + 0.5f) * size, sea.top + (cell / GRID + 0.5f) * size)
    }

    /**
     * The cell of [sea] that point ([x], [y]) falls in, with half a cell of slack around the
     * outside so a stroke that starts or ends just on the border still counts.
     */
    fun cellAt(sea: Area, x: Float, y: Float): Int? {
        if (sea.width <= 0f) return null
        val size = cellSize(sea)
        val slack = size * 0.5f
        if (x < sea.left - slack || x > sea.right + slack || y < sea.top - slack || y > sea.bottom + slack) return null
        val c = floor((x - sea.left) / size).toInt().coerceIn(0, GRID - 1)
        val r = floor((y - sea.top) / size).toInt().coerceIn(0, GRID - 1)
        return r * GRID + c
    }

    /** The column index for an x coordinate (clamped into 0..7), or null far outside the sea. */
    fun colAt(sea: Area, x: Float): Int? {
        val size = cellSize(sea)
        val slack = size * 0.5f
        if (x < sea.left - slack || x > sea.right + slack) return null
        return floor((x - sea.left) / size).toInt().coerceIn(0, GRID - 1)
    }

    fun rowAt(sea: Area, y: Float): Int? {
        val size = cellSize(sea)
        val slack = size * 0.5f
        if (y < sea.top - slack || y > sea.bottom + slack) return null
        return floor((y - sea.top) / size).toInt().coerceIn(0, GRID - 1)
    }
}

/** One ship: the cells it covers, in order along its row or column. */
data class Ship(val cells: List<Int>) {
    val size: Int get() = cells.size
}

/** A move: a ship laid on the placer's own sea, or a shot at one cell of the other sea. */
sealed interface SinkMove {
    data class Place(val cells: List<Int>) : SinkMove
    data class Shoot(val cell: Int) : SinkMove
}

enum class SinkPhase { PLACE, SHOOT, RESULTS, OVER }

/**
 * The whole game: [fleets] holds each player's placed ships, [shots] the resolved shots at each
 * player's sea (the index is the TARGET player), [pending] the shots of the current turn whose
 * results are not shown yet, [turns] the turns each player has finished, and [winner] is 0, 1 or
 * -1 (draw) once the game is over.
 */
data class SinkFleetState(
    val area: Area,
    val phase: SinkPhase,
    val turn: Int,
    val starter: Int = 0,
    val fleets: List<List<Ship>>,
    val ready: List<Boolean> = listOf(false, false),
    val shots: List<List<Int>> = listOf(emptyList(), emptyList()),
    val pending: List<Int> = emptyList(),
    val turns: List<Int> = listOf(0, 0),
    val winner: Int? = null,
)

/**
 * What a player may know: their own fleet, the shots they fired and the results they were shown
 * (hits, sunk ships), and the shots the other player fired at their own sea. The bot only ever
 * gets this, so it cannot look at the hidden ships.
 */
data class SinkFleetPlayerView(
    val ownShips: List<List<Int>>,
    val shotsReceived: List<Int>,
    val shotsFired: List<Int>,
    val pending: List<Int>,
    val hits: List<Int>,
    val sunkShips: List<List<Int>>,
)

/** The sizes of the four ships of one fleet. */
val SHIP_SIZES: List<Int> = listOf(4, 3, 3, 2)

object SinkFleet : Game<SinkFleetState, SinkMove> {

    const val SHOTS_PER_TURN = 3

    const val MSG_OVER = "The game is over"
    const val MSG_DONE_FIRST = "Tap Done first"
    const val MSG_EMPTY = "Draw a line or a cross"
    const val MSG_INSIDE = "Draw inside the sea"
    const val MSG_STRAIGHT = "Draw a straight line along a row or a column"
    const val MSG_SHIP_LENGTH = "A ship is 2, 3 or 4 cells long"
    const val MSG_NO_SHIP = "No ship of that size left"
    const val MSG_TOUCH = "Ships may not touch, not even at the corners"
    const val MSG_ONE_CELL = "Draw a cross in one cell"
    const val MSG_ALREADY_SHOT = "That cell was already shot"

    /** Two seas saved on another board fitted into [to]: one scale, centred (the cells follow the area). */
    fun rescale(state: SinkFleetState, to: Area): SinkFleetState =
        state.copy(area = BoardFit.fitted(state.area, to))

    override fun start(options: GameOptions): SinkFleetState {
        val starter = options.options["starter"]?.toIntOrNull()?.takeIf { it == 0 || it == 1 } ?: 0
        return SinkFleetState(
            area = options.area,
            phase = SinkPhase.PLACE,
            turn = 0,
            starter = starter,
            fleets = listOf(emptyList(), emptyList()),
        )
    }

    fun rematch(state: SinkFleetState): SinkFleetState =
        start(GameOptions(state.area, mapOf("starter" to (1 - state.starter).toString())))

    /** The sizes still to be placed for [player], one entry per ship. */
    fun remainingSizes(state: SinkFleetState, player: Int): List<Int> {
        val left = SHIP_SIZES.toMutableList()
        for (ship in state.fleets[player]) left.remove(ship.size)
        return left
    }

    fun fleetComplete(state: SinkFleetState, player: Int): Boolean =
        state.fleets[player].size == SHIP_SIZES.size && remainingSizes(state, player).isEmpty()

    /** How many shots the current turn still may fire for: three, or the cells left on the sea. */
    fun shotsThisTurn(state: SinkFleetState): Int {
        val target = 1 - state.turn
        return minOf(SHOTS_PER_TURN, SinkFleetGeometry.CELLS - state.shots[target].size)
    }

    /** The ships of [player] that are fully hit. */
    fun sunkShips(state: SinkFleetState, player: Int): List<Ship> =
        state.fleets[player].filter { ship -> ship.cells.all { it in state.shots[player] } }

    fun allSunk(state: SinkFleetState, player: Int): Boolean =
        state.fleets[player].isNotEmpty() && state.fleets[player].all { ship -> ship.cells.all { it in state.shots[player] } }

    override fun readMove(state: SinkFleetState, strokes: List<Stroke>): MoveResult<SinkMove> {
        if (state.phase == SinkPhase.OVER) return MoveResult.Rejected(MSG_OVER)
        if (state.phase == SinkPhase.RESULTS) return MoveResult.Rejected(MSG_DONE_FIRST)
        val points = strokes.flatMap { it.points }
        if (points.isEmpty()) return MoveResult.Rejected(MSG_EMPTY)
        val sea = SinkFleetGeometry.seas(state.area).big
        if (sea.width <= 0f) return MoveResult.Rejected(MSG_INSIDE)
        return when (state.phase) {
            SinkPhase.PLACE -> readPlace(state, sea, points)
            SinkPhase.SHOOT -> readShot(state, sea, points)
            else -> MoveResult.Rejected(MSG_OVER)
        }
    }

    private fun readPlace(state: SinkFleetState, sea: Area, points: List<io.github.wdaniel1993.inkduo.core.ink.InkPoint>): MoveResult<SinkMove> {
        val cs = SinkFleetGeometry.cellSize(sea)
        val slack = cs * 0.5f
        if (points.any { it.x < sea.left - slack || it.x > sea.right + slack || it.y < sea.top - slack || it.y > sea.bottom + slack }) {
            return MoveResult.Rejected(MSG_INSIDE)
        }
        val xmin = points.minOf { it.x }
        val xmax = points.maxOf { it.x }
        val ymin = points.minOf { it.y }
        val ymax = points.maxOf { it.y }
        val horizontal = (xmax - xmin) >= (ymax - ymin)
        val cells: List<Int>
        if (horizontal) {
            if (ymax - ymin > cs * 0.8f) return MoveResult.Rejected(MSG_STRAIGHT)
            val row = SinkFleetGeometry.rowAt(sea, (ymin + ymax) / 2f) ?: return MoveResult.Rejected(MSG_INSIDE)
            val c0 = SinkFleetGeometry.colAt(sea, xmin) ?: return MoveResult.Rejected(MSG_INSIDE)
            val c1 = SinkFleetGeometry.colAt(sea, xmax) ?: return MoveResult.Rejected(MSG_INSIDE)
            cells = (minOf(c0, c1)..maxOf(c0, c1)).map { row * SinkFleetGeometry.GRID + it }
        } else {
            if (xmax - xmin > cs * 0.8f) return MoveResult.Rejected(MSG_STRAIGHT)
            val col = SinkFleetGeometry.colAt(sea, (xmin + xmax) / 2f) ?: return MoveResult.Rejected(MSG_INSIDE)
            val r0 = SinkFleetGeometry.rowAt(sea, ymin) ?: return MoveResult.Rejected(MSG_INSIDE)
            val r1 = SinkFleetGeometry.rowAt(sea, ymax) ?: return MoveResult.Rejected(MSG_INSIDE)
            cells = (minOf(r0, r1)..maxOf(r0, r1)).map { it * SinkFleetGeometry.GRID + col }
        }
        if (cells.size !in SHIP_SIZES) return MoveResult.Rejected(MSG_SHIP_LENGTH)
        if (cells.size !in remainingSizes(state, state.turn)) return MoveResult.Rejected(MSG_NO_SHIP)
        if (touchesAny(cells, state.fleets[state.turn].map { it.cells })) return MoveResult.Rejected(MSG_TOUCH)
        return MoveResult.Accepted(SinkMove.Place(cells))
    }

    private fun readShot(state: SinkFleetState, sea: Area, points: List<io.github.wdaniel1993.inkduo.core.ink.InkPoint>): MoveResult<SinkMove> {
        val cells = points.map { SinkFleetGeometry.cellAt(sea, it.x, it.y) }
        if (cells.any { it == null }) return MoveResult.Rejected(MSG_INSIDE)
        val distinct = cells.filterNotNull().distinct()
        if (distinct.size != 1) return MoveResult.Rejected(MSG_ONE_CELL)
        val cell = distinct.first()
        val target = 1 - state.turn
        if (cell in state.shots[target] || cell in state.pending) return MoveResult.Rejected(MSG_ALREADY_SHOT)
        return MoveResult.Accepted(SinkMove.Shoot(cell))
    }

    override fun play(state: SinkFleetState, move: SinkMove): SinkFleetState = when (move) {
        is SinkMove.Place -> {
            require(state.phase == SinkPhase.PLACE) { "a ship is only placed while placing" }
            require(move.cells.size in remainingSizes(state, state.turn)) { "no ship of ${move.cells.size} cells left" }
            require(!touchesAny(move.cells, state.fleets[state.turn].map { it.cells })) { "ships may not touch" }
            val fleets = state.fleets.toMutableList()
            fleets[state.turn] = fleets[state.turn] + Ship(move.cells.sorted())
            state.copy(fleets = fleets)
        }
        is SinkMove.Shoot -> {
            require(state.phase == SinkPhase.SHOOT) { "shots are only fired while shooting" }
            val target = 1 - state.turn
            require(move.cell in 0 until SinkFleetGeometry.CELLS) { "cell off the sea: ${move.cell}" }
            require(move.cell !in state.shots[target] && move.cell !in state.pending) { "that cell was already shot" }
            val pending = state.pending + move.cell
            if (pending.size >= shotsThisTurn(state)) {
                val shots = state.shots.toMutableList()
                shots[target] = shots[target] + pending
                state.copy(shots = shots, pending = emptyList(), phase = SinkPhase.RESULTS)
            } else {
                state.copy(pending = pending)
            }
        }
    }

    /** The placer has placed the whole fleet: the other player places, or the shooting starts. */
    fun ready(state: SinkFleetState): SinkFleetState {
        require(state.phase == SinkPhase.PLACE) { "not placing" }
        require(fleetComplete(state, state.turn)) { "the fleet is not complete yet" }
        val ready = state.ready.toMutableList()
        ready[state.turn] = true
        return if (ready.all { it }) {
            state.copy(ready = ready, phase = SinkPhase.SHOOT, turn = state.starter, pending = emptyList())
        } else {
            state.copy(ready = ready, turn = 1 - state.turn)
        }
    }

    /**
     * The shooter has seen the results of their three shots: the other player's turn, or the
     * game is over. Both players get the same number of turns: when the starter sinks the other
     * fleet first, the other player still gets one last turn; both fleets sunk is a draw.
     */
    fun done(state: SinkFleetState): SinkFleetState {
        require(state.phase == SinkPhase.RESULTS) { "no results to close" }
        val shooter = state.turn
        val target = 1 - shooter
        val turns = state.turns.toMutableList()
        turns[shooter] = turns[shooter] + 1
        val targetSunk = allSunk(state, target)
        val shooterSunk = allSunk(state, shooter)
        return when {
            targetSunk && shooterSunk -> state.copy(phase = SinkPhase.OVER, turns = turns, winner = -1)
            // The shooter's own fleet was already sunk: this was the one last turn, and it did
            // not sink the other fleet too.
            shooterSunk -> state.copy(phase = SinkPhase.OVER, turns = turns, winner = target)
            // The starter sank the other fleet first: the other player still gets one last turn.
            targetSunk && shooter == state.starter && turns[target] < turns[shooter] ->
                state.copy(phase = SinkPhase.SHOOT, turn = target, pending = emptyList(), turns = turns)
            targetSunk -> state.copy(phase = SinkPhase.OVER, turns = turns, winner = shooter)
            else -> state.copy(phase = SinkPhase.SHOOT, turn = target, pending = emptyList(), turns = turns)
        }
    }

    override fun outcome(state: SinkFleetState): Outcome? {
        if (state.phase != SinkPhase.OVER) return null
        val winner = state.winner ?: return null
        return if (winner == -1) Outcome.Draw else Outcome.Winner(winner)
    }

    /** Whether [cells] touches (or overlaps) any of [ships], corners included. */
    fun touchesAny(cells: List<Int>, ships: List<List<Int>>): Boolean {
        if (cells.isEmpty()) return false
        val occupied = HashSet<Int>(ships.sumOf { it.size } * 2)
        for (ship in ships) for (c in ship) {
            val r = c / SinkFleetGeometry.GRID
            val col = c % SinkFleetGeometry.GRID
            for (dr in -1..1) for (dc in -1..1) {
                val nr = r + dr
                val nc = col + dc
                if (nr in 0 until SinkFleetGeometry.GRID && nc in 0 until SinkFleetGeometry.GRID) occupied.add(nr * SinkFleetGeometry.GRID + nc)
            }
        }
        return cells.any { it in occupied }
    }

    /** All placements of a ship of [size] cells on an empty sea (row by row, horizontal then vertical). */
    fun placements(size: Int): List<List<Int>> {
        val out = ArrayList<List<Int>>()
        if (size < 2 || size > SinkFleetGeometry.GRID) return out
        for (r in 0 until SinkFleetGeometry.GRID) {
            for (c in 0..SinkFleetGeometry.GRID - size) {
                out.add((0 until size).map { r * SinkFleetGeometry.GRID + c + it })
            }
        }
        for (c in 0 until SinkFleetGeometry.GRID) {
            for (r in 0..SinkFleetGeometry.GRID - size) {
                out.add((0 until size).map { (r + it) * SinkFleetGeometry.GRID + c })
            }
        }
        return out
    }

    /** Fills the remaining ships of the current placer at random; the player keeps the ships already laid. */
    fun autoPlace(state: SinkFleetState, random: Random): SinkFleetState {
        require(state.phase == SinkPhase.PLACE) { "not placing" }
        val existing = state.fleets[state.turn].map { it.cells }
        val left = remainingSizes(state, state.turn)
        val ships = fillFleet(existing, left, random) ?: return state
        val fleets = state.fleets.toMutableList()
        fleets[state.turn] = state.fleets[state.turn] + ships.map { Ship(it) }
        return state.copy(fleets = fleets)
    }

    /** A whole random fleet on an empty sea. */
    fun randomFleet(random: Random): List<Ship> =
        (fillFleet(emptyList(), SHIP_SIZES, random) ?: error("no fleet fits")).map { Ship(it) }

    private fun fillFleet(existing: List<List<Int>>, sizes: List<Int>, random: Random): List<List<Int>>? {
        if (sizes.isEmpty()) return emptyList()
        val head = sizes.first()
        val rest = sizes.drop(1)
        val options = placements(head).filter { !touchesAny(it, existing) }
        if (options.isEmpty()) return null
        val shuffled = options.shuffled(random)
        for (option in shuffled.take(MAX_TRIES)) {
            val done = fillFleet(existing + listOf(option), rest, random) ?: continue
            return listOf(option) + done
        }
        return null
    }

    private const val MAX_TRIES = 400

    /**
     * What [player] may see of [state]: nothing of the other fleet except the cells their own
     * shots hit and the ships that sank. Pending shots are included as fired but not resolved.
     */
    fun viewFor(state: SinkFleetState, player: Int): SinkFleetPlayerView {
        val other = 1 - player
        val fired = state.shots[other]
        val otherCells = state.fleets[other].map { it.cells }
        val hits = fired.filter { cell -> otherCells.any { cell in it } }
        val sunk = state.fleets[other].filter { ship -> ship.cells.all { it in fired } }.map { it.cells }
        return SinkFleetPlayerView(
            ownShips = state.fleets[player].map { it.cells },
            shotsReceived = state.shots[player],
            shotsFired = fired,
            pending = if (state.turn == player && state.phase == SinkPhase.SHOOT) state.pending else emptyList(),
            hits = hits,
            sunkShips = sunk,
        )
    }
}
