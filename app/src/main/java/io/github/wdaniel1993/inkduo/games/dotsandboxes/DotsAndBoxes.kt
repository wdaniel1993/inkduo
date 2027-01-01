package io.github.wdaniel1993.inkduo.games.dotsandboxes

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
import kotlin.math.abs
import kotlin.math.min

/** A line between two neighbouring dots. */
data class Edge(val horizontal: Boolean, val row: Int, val col: Int)

/**
 * [size] is the number of dots per side (6 gives 25 boxes, 4 gives 9). [horizontal] holds
 * `size x (size - 1)` edges, [vertical] `(size - 1) x size`, [owners] the `(size - 1)^2` boxes.
 */
data class DotsAndBoxesState(
    val area: Area,
    val size: Int,
    val horizontal: List<Boolean>,
    val vertical: List<Boolean>,
    val owners: List<Int?>,
    val turn: Int,
    val starter: Int = 0,
) {
    val boxesPerSide: Int get() = size - 1

    /** Distance between two neighbouring dots (the shorter side of the board). */
    val spacing: Float get() = area.minSide / boxesPerSide

    fun hIndex(row: Int, col: Int): Int = row * boxesPerSide + col
    fun vIndex(row: Int, col: Int): Int = row * size + col

    fun has(edge: Edge): Boolean =
        if (edge.horizontal) horizontal[hIndex(edge.row, edge.col)] else vertical[vIndex(edge.row, edge.col)]

    /** The pixel position of dot (row, col); also the dot index is `row * size + col`. */
    fun dot(row: Int, col: Int): Pt = Pt(
        area.left + col * area.width / boxesPerSide,
        area.top + row * area.height / boxesPerSide,
    )

    fun nodes(): List<Pt> = (0 until size).flatMap { r -> (0 until size).map { c -> dot(r, c) } }

    /** A box is closed when all four of its edges are drawn. */
    fun closed(row: Int, col: Int): Boolean =
        horizontal[hIndex(row, col)] && horizontal[hIndex(row + 1, col)] &&
            vertical[vIndex(row, col)] && vertical[vIndex(row, col + 1)]

    /** The one or two boxes an edge touches: (row, col) pairs. */
    fun boxesTouching(edge: Edge): List<Pair<Int, Int>> = if (edge.horizontal) {
        listOfNotNull(
            if (edge.row > 0) (edge.row - 1) to edge.col else null,
            if (edge.row < boxesPerSide) edge.row to edge.col else null,
        )
    } else {
        listOfNotNull(
            if (edge.col > 0) edge.row to (edge.col - 1) else null,
            if (edge.col < boxesPerSide) edge.row to edge.col else null,
        )
    }
}

/** Spec 4.4: draw a line between two neighbouring dots; a closed box is claimed and gives a turn. */
object DotsAndBoxes : Game<DotsAndBoxesState, Edge> {

    /** 6 x 6 dots = 25 boxes, so there is no tie. */
    const val DOTS = 6

    /** 4 x 4 dots = 9 boxes for quick games. */
    const val QUICK_DOTS = 4

    /** How close to a dot an endpoint has to be, as a fraction of the dot spacing. */
    const val TOLERANCE = 0.45f

    /** A dots board saved elsewhere fitted into [to]: one scale, centred (the dots follow the area). */
    fun rescale(state: DotsAndBoxesState, to: Area): DotsAndBoxesState =
        state.copy(area = BoardFit.fitted(state.area, to))

    override fun start(options: GameOptions): DotsAndBoxesState {
        val size = options.options["size"]?.toIntOrNull() ?: DOTS
        require(size >= 2) { "a dots board needs at least two dots per side" }
        val starter = options.options["starter"]?.toIntOrNull() ?: 0
        require(starter == 0 || starter == 1) { "starter has to be player 0 or 1" }
        val boxes = size - 1
        return DotsAndBoxesState(
            area = options.area,
            size = size,
            horizontal = List(size * boxes) { false },
            vertical = List(boxes * size) { false },
            owners = List(boxes * boxes) { null },
            turn = starter,
            starter = starter,
        )
    }

    /** The session file a board of [size] dots uses; the 6 x 6 and the quick 4 x 4 game keep separate saves. */
    fun sessionKey(size: Int): String = "dotsAndBoxes-$size"

    /** How many boxes [after] has claimed that [before] did not: 0, 1 or 2 for one line. */
    fun newBoxes(before: DotsAndBoxesState, after: DotsAndBoxesState): Int =
        after.owners.count { it != null } - before.owners.count { it != null }

    /** A rematch of [state] on [area]: same board size, the other player starts. */
    fun rematch(state: DotsAndBoxesState, area: Area): DotsAndBoxesState = start(
        GameOptions(area, mapOf("size" to state.size.toString(), "starter" to (1 - state.starter).toString())),
    )

    override fun readMove(state: DotsAndBoxesState, strokes: List<Stroke>): MoveResult<Edge> {
        if (outcome(state) != null) return MoveResult.Rejected("The game is over")
        val points = strokes.flatMap { it.points }
        if (points.isEmpty()) return MoveResult.Rejected("Draw a line between two dots")
        val nodes = state.nodes()
        val tolerance = state.spacing * TOLERANCE
        val from = Snap.nearest(points.first(), nodes, tolerance)
            ?: return MoveResult.Rejected("Start the line on a dot")
        val to = Snap.nearest(points.last(), nodes, tolerance)
            ?: return MoveResult.Rejected("End the line on a dot")
        val edge = edgeBetween(state.size, from, to)
            ?: return MoveResult.Rejected("Join two neighbouring dots")
        if (state.has(edge)) return MoveResult.Rejected("That line is already drawn")
        return MoveResult.Accepted(edge)
    }

    override fun play(state: DotsAndBoxesState, move: Edge): DotsAndBoxesState {
        require(outcome(state) == null) { "the game is over" }
        require(move.row >= 0 && move.col >= 0) { "edge $move is off the board" }
        if (move.horizontal) {
            require(move.row < state.size && move.col < state.boxesPerSide) { "edge $move is off the board" }
        } else {
            require(move.row < state.boxesPerSide && move.col < state.size) { "edge $move is off the board" }
        }
        require(!state.has(move)) { "edge $move is already drawn" }
        val horizontal = if (move.horizontal) {
            state.horizontal.toMutableList().also { it[state.hIndex(move.row, move.col)] = true }
        } else {
            state.horizontal
        }
        val vertical = if (!move.horizontal) {
            state.vertical.toMutableList().also { it[state.vIndex(move.row, move.col)] = true }
        } else {
            state.vertical
        }
        val drawn = state.copy(horizontal = horizontal, vertical = vertical)
        val claimed = drawn.boxesTouching(move).filter { (row, col) ->
            drawn.owners[row * drawn.boxesPerSide + col] == null && drawn.closed(row, col)
        }
        if (claimed.isEmpty()) return drawn.copy(turn = 1 - state.turn)
        val owners = drawn.owners.toMutableList()
        for ((row, col) in claimed) owners[row * drawn.boxesPerSide + col] = state.turn
        // A claimed box gives another turn, so the player stays the same.
        return drawn.copy(owners = owners)
    }

    override fun outcome(state: DotsAndBoxesState): Outcome? {
        if (state.owners.any { it == null }) return null
        return Outcome.Scored(listOf(state.owners.count { it == 0 }, state.owners.count { it == 1 }))
    }

    /** The edge between two dot indices when they are direct neighbours, else null. */
    fun edgeBetween(size: Int, a: Int, b: Int): Edge? {
        if (a == b) return null
        val ar = a / size
        val ac = a % size
        val br = b / size
        val bc = b % size
        return when {
            ar == br && abs(ac - bc) == 1 -> Edge(horizontal = true, row = ar, col = min(ac, bc))
            ac == bc && abs(ar - br) == 1 -> Edge(horizontal = false, row = min(ar, br), col = ac)
            else -> null
        }
    }
}

object DotsAndBoxesCodec : StateCodec<DotsAndBoxesState> {
    override val gameId = "dotsAndBoxes"

    override fun encode(state: DotsAndBoxesState): Json = obj(
        "area" to state.area.toJson(),
        "size" to Json.Num(state.size.toDouble()),
        "horizontal" to arr(state.horizontal.map { Json.Bool(it) }),
        "vertical" to arr(state.vertical.map { Json.Bool(it) }),
        "owners" to arr(state.owners.map { owner -> if (owner == null) Json.Null else Json.Num(owner.toDouble()) }),
        "turn" to Json.Num(state.turn.toDouble()),
        "starter" to Json.Num(state.starter.toDouble()),
    )

    override fun decode(json: Json): DotsAndBoxesState {
        val o = json as Json.Obj
        val state = DotsAndBoxesState(
            area = o.obj("area").toArea(),
            size = o.int("size"),
            horizontal = o.arr("horizontal").items.map { (it as Json.Bool).value },
            vertical = o.arr("vertical").items.map { (it as Json.Bool).value },
            owners = o.arr("owners").items.map { (it as? Json.Num)?.value?.toInt() },
            turn = o.int("turn"),
            starter = (o.fields["starter"] as? Json.Num)?.value?.toInt() ?: 0,
        )
        require(state.size >= 2) { "a dots board needs at least two dots per side" }
        require(state.horizontal.size == state.size * state.boxesPerSide) { "horizontal edges do not fit size ${state.size}" }
        require(state.vertical.size == state.boxesPerSide * state.size) { "vertical edges do not fit size ${state.size}" }
        require(state.owners.size == state.boxesPerSide * state.boxesPerSide) { "boxes do not fit size ${state.size}" }
        require(state.owners.all { it == null || it == 0 || it == 1 }) { "a box belongs to player 0 or 1" }
        require(state.turn in 0..1) { "turn out of range: ${state.turn}" }
        require(state.starter in 0..1) { "starter out of range: ${state.starter}" }
        return state
    }
}
