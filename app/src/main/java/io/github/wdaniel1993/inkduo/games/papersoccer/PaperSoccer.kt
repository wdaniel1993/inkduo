package io.github.wdaniel1993.inkduo.games.papersoccer

import io.github.wdaniel1993.inkduo.core.data.Json
import io.github.wdaniel1993.inkduo.core.data.StateCodec
import io.github.wdaniel1993.inkduo.core.data.arr
import io.github.wdaniel1993.inkduo.core.data.int
import io.github.wdaniel1993.inkduo.core.data.ints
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
import kotlin.math.max
import kotlin.math.min

/** A move from the ball to a neighbouring point. */
data class SoccerMove(val from: Int, val to: Int)

/**
 * The pitch is [cols] x [rows] squares; the ball sits on one of the (cols + 1) * (rows + 1)
 * grid points, indexed `y * (cols + 1) + x`. [used] holds one key per drawn line: `lo * 128 + hi`
 * with `lo < hi`; the point count stays below 128 for every board in the app.
 *
 * Player 0 (A) attacks the bottom goal (y == rows), player 1 (B) attacks the top goal (y == 0).
 */
data class PaperSoccerState(
    val area: Area,
    val cols: Int,
    val rows: Int,
    val ball: Int,
    val used: List<Int>,
    val turn: Int,
    val starter: Int = 0,
) {
    val pointCols: Int get() = cols + 1
    val pointCount: Int get() = (cols + 1) * (rows + 1)

    /** Two squares wide, centred on the short end: points [goalFrom] .. [goalTo]. */
    val goalFrom: Int get() = (cols - PaperSoccerState.GOAL_WIDTH) / 2
    val goalTo: Int get() = goalFrom + PaperSoccerState.GOAL_WIDTH

    val spacing: Float get() = min(area.width / cols, area.height / rows)

    fun px(point: Int): Int = point % pointCols
    fun py(point: Int): Int = point / pointCols
    fun index(x: Int, y: Int): Int = y * pointCols + x

    fun point(p: Int): Pt = Pt(area.left + px(p) * area.width / cols, area.top + py(p) * area.height / rows)

    fun nodes(): List<Pt> = (0 until pointCount).map { point(it) }

    fun isBorder(p: Int): Boolean = px(p) == 0 || px(p) == cols || py(p) == 0 || py(p) == rows

    /** The two goal mouths: the boundary points between the posts on the top and bottom edges. */
    fun isGoalPoint(p: Int): Boolean = (py(p) == 0 || py(p) == rows) && px(p) in goalFrom..goalTo

    /**
     * True only when the edge from [a] to [b] runs along one of the four outer edges (both points
     * on the same top, bottom, left or right line). A diagonal across a corner square, such as
     * (0,1) to (1,0), is not along an edge and stays legal.
     */
    fun isBorderEdge(a: Int, b: Int): Boolean {
        if (!isBorder(a) || !isBorder(b)) return false
        return (px(a) == 0 && px(b) == 0) || (px(a) == cols && px(b) == cols) ||
            (py(a) == 0 && py(b) == 0) || (py(a) == rows && py(b) == rows)
    }

    /** True when a line already ends at [p]; the pitch outline counts for border points. */
    fun hasLine(p: Int): Boolean {
        if (isBorder(p)) return true
        for (key in used) {
            if (key / KEY_STRIDE == p || key % KEY_STRIDE == p) return true
        }
        return false
    }

    companion object {
        /** Edge keys pack two point indices below 128: `lo * 128 + hi`. */
        const val KEY_STRIDE = 128
        const val GOAL_WIDTH = 2

        fun key(a: Int, b: Int): Int = min(a, b) * KEY_STRIDE + max(a, b)
    }
}

/**
 * Spec 4.5. Rules as on paper:
 * - a line can be used only once, and a move along an outer edge of the pitch is not allowed;
 * - landing on a border point or on a point that already has a line bounces the ball, and the
 *   same player moves again;
 * - a ball in a goal scores for the player attacking that goal, whoever moved it there;
 * - a player who cannot move loses.
 */
object PaperSoccer : Game<PaperSoccerState, SoccerMove> {

    const val COLS = 8
    const val ROWS = 10

    /** How close to a point a stroke endpoint has to be, as a fraction of the point spacing. */
    const val TOLERANCE = 0.45f

    /** A pitch saved on another board fitted into [to]: one scale, centred (the points follow the area). */
    fun rescale(state: PaperSoccerState, to: Area): PaperSoccerState =
        state.copy(area = BoardFit.fitted(state.area, to))

    override fun start(options: GameOptions): PaperSoccerState {
        val cols = options.options["cols"]?.toIntOrNull() ?: COLS
        val rows = options.options["rows"]?.toIntOrNull() ?: ROWS
        require(cols >= PaperSoccerState.GOAL_WIDTH + 2 && rows >= 2) { "paper soccer needs room for the goals" }
        require(cols % 2 == 0 && rows % 2 == 0) { "the ball starts on a centre point, so both sides are even" }
        require((cols + 1) * (rows + 1) < PaperSoccerState.KEY_STRIDE) { "too many points for the edge key" }
        val starter = options.options["starter"]?.toIntOrNull() ?: 0
        require(starter == 0 || starter == 1) { "starter has to be player 0 or 1" }
        val ball = (rows / 2) * (cols + 1) + cols / 2
        return PaperSoccerState(options.area, cols, rows, ball, emptyList(), turn = starter, starter = starter)
    }

    /** A rematch of [state] on [area]: same pitch, the other player starts. */
    fun rematch(state: PaperSoccerState, area: Area): PaperSoccerState = start(
        GameOptions(area, mapOf("cols" to state.cols.toString(), "rows" to state.rows.toString(), "starter" to (1 - state.starter).toString())),
    )

    override fun readMove(state: PaperSoccerState, strokes: List<Stroke>): MoveResult<SoccerMove> {
        if (outcome(state) != null) return MoveResult.Rejected("The game is over")
        if (strokes.isEmpty()) return MoveResult.Rejected("Draw from the ball to a neighbouring point")
        val start = strokes.first().points.first()
        val end = strokes.last().points.last()
        val nodes = state.nodes()
        val tolerance = state.spacing * TOLERANCE
        val from = Snap.nearest(start, nodes, tolerance)
        if (from != state.ball) return MoveResult.Rejected("Start the line at the ball")
        val to = Snap.nearest(end, nodes, tolerance) ?: return MoveResult.Rejected("End the line on a point")
        if (to == state.ball) return MoveResult.Rejected("Draw to a neighbouring point")
        if (!neighbours(state, state.ball).contains(to)) return MoveResult.Rejected("Move to one of the 8 neighbouring points")
        if (state.isBorderEdge(state.ball, to)) return MoveResult.Rejected("You cannot move along the border")
        if (state.used.contains(PaperSoccerState.key(state.ball, to))) return MoveResult.Rejected("That line is already used")
        return MoveResult.Accepted(SoccerMove(state.ball, to))
    }

    override fun play(state: PaperSoccerState, move: SoccerMove): PaperSoccerState {
        require(outcome(state) == null) { "the game is over" }
        require(move.from == state.ball) { "the move has to start at the ball" }
        require(move.to in 0 until state.pointCount) { "point ${move.to} is off the pitch" }
        require(move.to in neighbours(state, state.ball)) { "point ${move.to} is not a neighbour of the ball" }
        require(!state.isBorderEdge(move.from, move.to)) { "no moves along the border" }
        val key = PaperSoccerState.key(move.from, move.to)
        require(!state.used.contains(key)) { "that line is already used" }
        // A bounce is decided by the board as it was before the new line; the outline counts as lines.
        val bounced = state.hasLine(move.to)
        val next = state.copy(used = state.used + key, ball = move.to)
        return when {
            next.isGoalPoint(move.to) -> next // a goal: outcome() reads it from the ball position
            bounced -> next // the same player moves again
            else -> next.copy(turn = 1 - state.turn)
        }
    }

    /** True when the ball bounced: the game runs on and the same player moves again. */
    fun bounced(before: PaperSoccerState, after: PaperSoccerState): Boolean =
        outcome(after) == null && after.turn == before.turn

    override fun outcome(state: PaperSoccerState): Outcome? {
        if (state.isGoalPoint(state.ball)) {
            // The ball in the top goal is the one player 1 attacks, the bottom goal belongs to player 0.
            return Outcome.Winner(if (state.py(state.ball) == 0) 1 else 0)
        }
        if (legalMoves(state).isEmpty()) return Outcome.Winner(1 - state.turn) // the player to move loses
        return null
    }

    /** The moves the player to move may draw from the ball. */
    fun legalMoves(state: PaperSoccerState): List<SoccerMove> {
        if (state.isGoalPoint(state.ball)) return emptyList()
        return neighbours(state, state.ball)
            .filter { to ->
                !state.used.contains(PaperSoccerState.key(state.ball, to)) &&
                    !state.isBorderEdge(state.ball, to)
            }
            .map { to -> SoccerMove(state.ball, to) }
    }

    /** The up to eight neighbouring points of [point] on the board. */
    fun neighbours(state: PaperSoccerState, point: Int): List<Int> {
        val out = ArrayList<Int>(8)
        val x = state.px(point)
        val y = state.py(point)
        for (dy in -1..1) {
            for (dx in -1..1) {
                if (dx == 0 && dy == 0) continue
                val nx = x + dx
                val ny = y + dy
                if (nx < 0 || nx > state.cols || ny < 0 || ny > state.rows) continue
                out.add(state.index(nx, ny))
            }
        }
        return out
    }
}

object PaperSoccerCodec : StateCodec<PaperSoccerState> {
    override val gameId = "paperSoccer"

    override fun encode(state: PaperSoccerState): Json = obj(
        "area" to state.area.toJson(),
        "cols" to Json.Num(state.cols.toDouble()),
        "rows" to Json.Num(state.rows.toDouble()),
        "ball" to Json.Num(state.ball.toDouble()),
        "used" to arr(state.used.map { Json.Num(it.toDouble()) }),
        "turn" to Json.Num(state.turn.toDouble()),
        "starter" to Json.Num(state.starter.toDouble()),
    )

    override fun decode(json: Json): PaperSoccerState {
        val o = json as Json.Obj
        val state = PaperSoccerState(
            area = o.obj("area").toArea(),
            cols = o.int("cols"),
            rows = o.int("rows"),
            ball = o.int("ball"),
            used = o.arr("used").ints(),
            turn = o.int("turn"),
            starter = (o.fields["starter"] as? Json.Num)?.value?.toInt() ?: 0,
        )
        require(state.cols >= PaperSoccerState.GOAL_WIDTH + 2 && state.rows >= 2) { "pitch too small: ${state.cols} x ${state.rows}" }
        require(state.cols % 2 == 0 && state.rows % 2 == 0) { "pitch sides must be even: ${state.cols} x ${state.rows}" }
        require(state.pointCount < PaperSoccerState.KEY_STRIDE) { "too many points for the edge key" }
        require(state.ball in 0 until state.pointCount) { "ball point out of range: ${state.ball}" }
        require(state.used.all { it >= 0 && it / PaperSoccerState.KEY_STRIDE < state.pointCount &&
            it % PaperSoccerState.KEY_STRIDE < state.pointCount && it / PaperSoccerState.KEY_STRIDE < it % PaperSoccerState.KEY_STRIDE }) {
            "a drawn line key does not fit the pitch"
        }
        require(state.turn in 0..1) { "turn out of range: ${state.turn}" }
        require(state.starter in 0..1) { "starter out of range: ${state.starter}" }
        return state
    }
}
