package io.github.wdaniel1993.inkduo.games.sim

import io.github.wdaniel1993.inkduo.core.data.Json
import io.github.wdaniel1993.inkduo.core.data.StateCodec
import io.github.wdaniel1993.inkduo.core.data.arr
import io.github.wdaniel1993.inkduo.core.data.int
import io.github.wdaniel1993.inkduo.core.data.obj
import io.github.wdaniel1993.inkduo.core.data.toArea
import io.github.wdaniel1993.inkduo.core.data.toJson
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.BoardFit
import io.github.wdaniel1993.inkduo.core.game.Game
import io.github.wdaniel1993.inkduo.core.game.GameOptions
import io.github.wdaniel1993.inkduo.core.game.MoveResult
import io.github.wdaniel1993.inkduo.core.game.Outcome
import io.github.wdaniel1993.inkduo.core.game.Pt
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import io.github.wdaniel1993.inkduo.core.snap.Snap
import kotlin.math.cos
import kotlin.math.sin

/** A line between two dots of the circle (dot indices 0..5). */
data class SimEdge(val a: Int, val b: Int) {
    val pair: Int get() = SimState.pairIndex(a, b)
}

/**
 * Sim: six dots on a circle. [edges] holds the owner (0, 1 or null) of each of the 15 pairs, in
 * [SimState.PAIRS] order. [loser] is the player who completed a triangle of their own lines and
 * [triangle] its three dots; the other player has won.
 */
data class SimState(
    val area: Area,
    val edges: List<Int?>,
    val turn: Int,
    val loser: Int? = null,
    val triangle: List<Int>? = null,
    val starter: Int = 0,
) {
    /** The pixel position of dot [index] (0..5), clockwise from the top. */
    fun dot(index: Int): Pt {
        val cx = (area.left + area.right) / 2f
        val cy = (area.top + area.bottom) / 2f
        val radius = area.minSide * 0.38f
        val angle = Math.toRadians(-90.0 + index * 60.0)
        return Pt(cx + radius * cos(angle).toFloat(), cy + radius * sin(angle).toFloat())
    }

    fun has(edge: SimEdge): Boolean = edges[pairIndex(edge.a, edge.b)] != null

    fun owner(a: Int, b: Int): Int? = edges[pairIndex(a, b)]

    companion object {
        /** The 15 unordered pairs of six dots, a < b. */
        val PAIRS: List<Pair<Int, Int>> = buildList {
            for (a in 0 until 6) for (b in a + 1 until 6) add(a to b)
        }

        fun pairIndex(a: Int, b: Int): Int = PAIRS.indexOf(if (a < b) a to b else b to a)
    }
}

/** Spec: Sim on six dots. Completing a triangle with your own lines loses; the triangle is shown. */
object Sim : Game<SimState, SimEdge> {

    /** How close to a dot a stroke endpoint has to be, as a fraction of the radius. */
    const val TOLERANCE = 0.45f

    /** A circle saved on another board fitted into [to]: one scale, centred (the dots follow the area). */
    fun rescale(state: SimState, to: Area): SimState =
        state.copy(area = BoardFit.fitted(state.area, to))

    override fun start(options: GameOptions): SimState {
        val starter = options.options["starter"]?.toIntOrNull() ?: 0
        return SimState(area = options.area, edges = List(SimState.PAIRS.size) { null }, turn = starter, starter = starter)
    }

    private fun tolerance(state: SimState): Float = state.area.minSide * 0.38f * TOLERANCE

    override fun readMove(state: SimState, strokes: List<Stroke>): MoveResult<SimEdge> {
        if (outcome(state) != null) return MoveResult.Rejected("The game is over")
        val points = strokes.flatMap { it.points }
        if (points.isEmpty()) return MoveResult.Rejected("Draw a line from one dot to another")
        val nodes = (0 until 6).map { state.dot(it) }
        val a = Snap.nearest(points.first(), nodes, tolerance(state))
            ?: return MoveResult.Rejected("Start the line on a dot")
        val b = Snap.nearest(points.last(), nodes, tolerance(state))
            ?: return MoveResult.Rejected("End the line on a dot")
        if (a == b) return MoveResult.Rejected("Join two different dots")
        if (state.has(SimEdge(a, b))) return MoveResult.Rejected("That line is already drawn")
        return MoveResult.Accepted(SimEdge(a, b))
    }

    override fun play(state: SimState, move: SimEdge): SimState {
        require(outcome(state) == null) { "the game is over" }
        require(move.a in 0..5 && move.b in 0..5 && move.a != move.b) { "dots off the circle: $move" }
        require(!state.has(move)) { "that line is already drawn" }
        val edges = state.edges.toMutableList()
        edges[move.pair] = state.turn
        // A triangle of the mover's own lines: both other sides of some third dot are theirs too.
        for (third in 0 until 6) {
            if (third == move.a || third == move.b) continue
            if (state.owner(move.a, third) == state.turn && state.owner(move.b, third) == state.turn) {
                return state.copy(
                    edges = edges,
                    turn = state.turn,
                    loser = state.turn,
                    triangle = listOf(move.a, move.b, third),
                )
            }
        }
        return state.copy(edges = edges, turn = 1 - state.turn)
    }

    override fun outcome(state: SimState): Outcome? {
        val loser = state.loser
        if (loser != null) return Outcome.Winner(1 - loser)
        return if (state.edges.all { it != null }) Outcome.Draw else null
    }

    fun rematch(state: SimState): SimState =
        start(GameOptions(state.area, mapOf("starter" to (1 - state.starter).toString())))
}

object SimCodec : StateCodec<SimState> {
    override val gameId = "sim"

    override fun encode(state: SimState): Json = obj(
        "area" to state.area.toJson(),
        "edges" to arr(state.edges.map { e -> if (e == null) Json.Null else Json.Num(e.toDouble()) }),
        "turn" to Json.Num(state.turn.toDouble()),
        "loser" to (state.loser?.let { Json.Num(it.toDouble()) } ?: Json.Null),
        "triangle" to arr((state.triangle ?: emptyList()).map { Json.Num(it.toDouble()) }),
        "starter" to Json.Num(state.starter.toDouble()),
    )

    override fun decode(json: Json): SimState {
        val o = json as Json.Obj
        val state = SimState(
            area = o.obj("area").toArea(),
            edges = o.arr("edges").items.map { (it as? Json.Num)?.value?.toInt() },
            turn = o.int("turn"),
            loser = (o.fields["loser"] as? Json.Num)?.value?.toInt(),
            triangle = o.arr("triangle").items.map { (it as Json.Num).value.toInt() }.takeIf { it.isNotEmpty() },
            starter = (o.fields["starter"] as? Json.Num)?.value?.toInt() ?: 0,
        )
        require(state.edges.size == SimState.PAIRS.size) { "a sim board has 15 lines, got ${state.edges.size}" }
        require(state.edges.all { it == null || it == 0 || it == 1 }) { "a line belongs to player 0 or 1" }
        require(state.turn in 0..1) { "turn out of range: ${state.turn}" }
        require(state.loser == null || state.loser in 0..1) { "loser out of range: ${state.loser}" }
        require(state.triangle == null || (state.triangle.size == 3 && state.triangle.all { it in 0..5 } && state.triangle.distinct().size == 3)) {
            "the losing triangle needs three different dots"
        }
        require(state.loser == null || state.triangle != null) { "a loser comes with the triangle" }
        require(state.loser != null || state.triangle == null) { "a triangle comes with its loser" }
        if (state.loser != null && state.triangle != null) {
            val t = state.triangle
            for (edge in listOf(t[0] to t[1], t[1] to t[2], t[2] to t[0])) {
                val index = SimState.pairIndex(edge.first, edge.second)
                require(index >= 0 && state.edges[index] == state.loser) {
                    "the losing triangle's three lines all belong to the loser"
                }
            }
        }
        require(state.starter in 0..1) { "starter out of range: ${state.starter}" }
        return state
    }
}
