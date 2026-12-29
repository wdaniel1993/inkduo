package io.github.wdaniel1993.inkduo.games.racetrack

import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.InkStyle
import io.github.wdaniel1993.inkduo.core.game.MoveResult
import io.github.wdaniel1993.inkduo.core.game.Pt
import io.github.wdaniel1993.inkduo.core.game.styleFor
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * A car on the dot grid: the dot it stands on and the move (in dots) that brought it there.
 * A car that has not moved yet stands still, its speed is zero.
 */
data class Car(val x: Int, val y: Int, val dx: Int = 0, val dy: Int = 0)

/**
 * A dot the car may draw to. [sameAgain] marks the dot reached by repeating the last move
 * unchanged; a car still standing still has no such dot.
 */
data class RacetrackMove(val x: Int, val y: Int, val sameAgain: Boolean)

/**
 * Racetrack on the same 20 x 26 grid of cells on every device: dots at x 0..[Racetrack.COLS]
 * and y 0..[Racetrack.ROWS]. Fox is player 0, Owl player 1; [turn] is the player to move next.
 * Cars stand on dots and move from dot to dot, so a move is the car's new speed.
 */
data class RacetrackState(
    val area: Area,
    val fox: Car,
    val owl: Car,
    val turn: Int = 0,
) {
    fun car(player: Int): Car = if (player == 0) fox else owl

    fun with(player: Int, car: Car): RacetrackState =
        if (player == 0) copy(fox = car) else copy(owl = car)
}

object Racetrack {
    /** Cells across. Fixed: the same 20 x 26 grid on every device, never scaled by screen size. */
    const val COLS = 20
    /** Cells down. */
    const val ROWS = 26

    /** Whether (x, y) is a dot of the grid. */
    fun onGrid(x: Int, y: Int): Boolean = x in 0..COLS && y in 0..ROWS

    /** Side of one cell in board pixels: the grid fits [area] with square cells, centred. */
    fun cell(area: Area): Float = min(area.width / COLS, area.height / ROWS)

    /** Where the dot (0, 0) sits in board pixels: the grid is centred inside [area]. */
    fun origin(area: Area): Pt {
        val s = cell(area)
        return Pt(area.left + (area.width - s * COLS) / 2f, area.top + (area.height - s * ROWS) / 2f)
    }

    /** The dot (x, y) in board pixels. */
    fun point(area: Area, x: Int, y: Int): Pt {
        val s = cell(area)
        val o = origin(area)
        return Pt(o.x + x * s, o.y + y * s)
    }

    /** Every dot of the grid, row by row. */
    fun dots(area: Area): List<Pt> = (0..ROWS).flatMap { y -> (0..COLS).map { x -> point(area, x, y) } }

    /** Fox solid, Owl dashed, as in every duel. */
    fun inkStyle(player: Int): InkStyle = styleFor(player)

    /**
     * The dots [player] may draw to from the car's dot: the last move repeated, changed by at most
     * one dot sideways and one up or down. A car standing still starts from zero, so its first move
     * is one dot at most in each direction. Dots off the grid are not offered; the car cannot stay
     * where it is. A car with no dot left cannot move.
     */
    fun moves(state: RacetrackState, player: Int): List<RacetrackMove> {
        val car = state.car(player)
        val out = ArrayList<RacetrackMove>(9)
        for (side in -1..1) {
            for (up in -1..1) {
                val speedX = car.dx + side
                val speedY = car.dy + up
                if (speedX == 0 && speedY == 0) continue
                val x = car.x + speedX
                val y = car.y + speedY
                if (!onGrid(x, y)) continue
                out.add(RacetrackMove(x, y, sameAgain = side == 0 && up == 0))
            }
        }
        return out.sortedWith(compareBy({ it.y }, { it.x }))
    }

    /**
     * Move the player's car from its dot to the dot ([toX], [toY]). The move it made is its new
     * speed and the turn passes to the other player. Null when that dot is not one of the
     * [moves] offered to the player.
     */
    fun move(state: RacetrackState, player: Int, toX: Int, toY: Int): RacetrackState? {
        if (moves(state, player).none { it.x == toX && it.y == toY }) return null
        val car = state.car(player)
        val next = Car(toX, toY, toX - car.x, toY - car.y)
        return state.with(player, next).copy(turn = 1 - player)
    }

    /** How close to a dot an endpoint has to be, as a fraction of the dot spacing. */
    const val TOLERANCE = 0.45f

    /** The dot nearest to [p] when it lies within [maxDistance] px, or null. */
    fun dotNear(area: Area, p: Pt, maxDistance: Float = TOLERANCE * cell(area)): Pair<Int, Int>? {
        val s = cell(area)
        if (s <= 0f || maxDistance <= 0f) return null
        val o = origin(area)
        val x = ((p.x - o.x) / s).roundToInt()
        val y = ((p.y - o.y) / s).roundToInt()
        if (!onGrid(x, y)) return null
        val dot = point(area, x, y)
        return if (hypot(dot.x - p.x, dot.y - p.y) <= maxDistance) x to y else null
    }

    /**
     * The move the ink stands for, lifted to play: one line drawn from the car's dot to one of the
     * dots [moves] offers. The move is the dot drawn to; the line itself is painted by the screen.
     */
    fun readMove(state: RacetrackState, strokes: List<Stroke>): MoveResult<RacetrackMove> {
        if (strokes.isEmpty()) return MoveResult.Rejected("Draw from your car to a dot")
        val player = state.turn
        val car = state.car(player)
        val area = state.area
        val first = strokes.first().points.first()
        val last = strokes.last().points.last()
        val from = dotNear(area, Pt(first.x, first.y))
        if (from == null || from.first != car.x || from.second != car.y) return MoveResult.Rejected("Start the line at your car")
        val to = dotNear(area, Pt(last.x, last.y)) ?: return MoveResult.Rejected("End the line on a dot")
        val move = moves(state, player).firstOrNull { it.x == to.first && it.y == to.second }
            ?: return MoveResult.Rejected("Draw to one of the marked dots")
        return MoveResult.Accepted(move)
    }

    /** Play the accepted [step] of the player to move, or null when it is no longer one of [moves]. */
    fun play(state: RacetrackState, step: RacetrackMove): RacetrackState? = move(state, state.turn, step.x, step.y)
}
