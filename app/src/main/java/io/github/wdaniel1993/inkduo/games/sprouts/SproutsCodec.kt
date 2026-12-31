package io.github.wdaniel1993.inkduo.games.sprouts

import io.github.wdaniel1993.inkduo.core.data.Json
import io.github.wdaniel1993.inkduo.core.data.StateCodec
import io.github.wdaniel1993.inkduo.core.data.arr
import io.github.wdaniel1993.inkduo.core.data.bool
import io.github.wdaniel1993.inkduo.core.data.int
import io.github.wdaniel1993.inkduo.core.data.obj
import io.github.wdaniel1993.inkduo.core.data.toArea
import io.github.wdaniel1993.inkduo.core.data.toJson
import io.github.wdaniel1993.inkduo.core.game.Game
import io.github.wdaniel1993.inkduo.core.game.GameOptions
import io.github.wdaniel1993.inkduo.core.game.MoveResult
import io.github.wdaniel1993.inkduo.core.game.Outcome
import io.github.wdaniel1993.inkduo.core.game.Pt
import io.github.wdaniel1993.inkduo.core.ink.Stroke

/** The Sprouts rules as the duel screen's `Game`: lines from dot to dot on a board that grows. */
object SproutsGame : Game<SproutsState, SproutsMove> {

    override fun start(options: GameOptions): SproutsState =
        Sprouts.start(options.area, options.options["dots"]?.toIntOrNull() ?: Sprouts.DEFAULT_DOTS)

    override fun readMove(state: SproutsState, strokes: List<Stroke>): MoveResult<SproutsMove> =
        Sprouts.readMove(state, strokes)

    override fun play(state: SproutsState, move: SproutsMove): SproutsState = Sprouts.play(state, move)

    override fun outcome(state: SproutsState): Outcome? = Sprouts.outcome(state)
}

/**
 * The saved Sprouts game: the board, the dots with the number of line ends used, the lines as the
 * routes the pen drew, whose turn it is, who started, the move count and whether the game is
 * over. A snapshot that does not describe a real position is refused.
 */
object SproutsCodec : StateCodec<SproutsState> {
    override val gameId = "sprouts"

    override fun encode(state: SproutsState): Json = obj(
        "area" to state.area.toJson(),
        "dots" to arr(state.dots.map { d ->
            obj(
                "x" to Json.Num(d.x.toDouble()),
                "y" to Json.Num(d.y.toDouble()),
                "ends" to Json.Num(d.ends.toDouble()),
            )
        }),
        "lines" to arr(state.lines.map { l ->
            obj(
                "a" to Json.Num(l.a.toDouble()),
                "b" to Json.Num(l.b.toDouble()),
                "points" to arr(l.points.flatMap { p -> listOf(Json.Num(p.x.toDouble()), Json.Num(p.y.toDouble())) }),
            )
        }),
        "turn" to Json.Num(state.turn.toDouble()),
        "starter" to Json.Num(state.starter.toDouble()),
        "moves" to Json.Num(state.moves.toDouble()),
        "over" to Json.Bool(state.over),
        "startCount" to Json.Num(state.startCount.toDouble()),
    )

    override fun decode(json: Json): SproutsState {
        val o = json as Json.Obj
        val dots = o.fields.getValue("dots").let { d -> (d as Json.Arr).items }.map { item ->
            val d = item as Json.Obj
            SproutDot(d.floatOf("x"), d.floatOf("y"), d.int("ends"))
        }
        val lines = o.fields.getValue("lines").let { l -> (l as Json.Arr).items }.map { item ->
            val l = item as Json.Obj
            val nums = (l.fields.getValue("points") as Json.Arr).items.map { (it as Json.Num).value.toFloat() }
            require(nums.size >= 4 && nums.size % 2 == 0) { "a line needs an even, non-empty point list" }
            val pts = (nums.indices step 2).map { i -> Pt(nums[i], nums[i + 1]) }
            for (p in pts) require(p.x.isFinite() && p.y.isFinite()) { "not a number in a line" }
            SproutLine(l.int("a"), l.int("b"), pts)
        }
        val state = SproutsState(
            area = o.obj("area").toArea(),
            dots = dots,
            lines = lines,
            turn = o.int("turn"),
            starter = o.int("starter"),
            moves = o.int("moves"),
            over = o.bool("over"),
            startCount = o.int("startCount"),
        )
        require(state.dots.size >= Sprouts.DOT_COUNTS.first()) { "too few dots" }
        require(state.turn in 0..1) { "turn out of range: ${state.turn}" }
        require(state.starter in 0..1) { "starter out of range: ${state.starter}" }
        require(state.startCount in Sprouts.DOT_COUNTS) { "start count out of range: ${state.startCount}" }
        require(state.moves >= 0) { "negative move count" }
        for (d in state.dots) {
            require(d.x.isFinite() && d.y.isFinite()) { "not a number in a dot" }
            require(d.ends in 0..Sprouts.ENDS_PER_DOT) { "dot ends out of range: ${d.ends}" }
        }
        for (l in state.lines) {
            require(l.a in state.dots.indices && l.b in state.dots.indices) { "a line is not on a dot" }
        }
        return state
    }

    private fun Json.Obj.floatOf(key: String): Float = (fields.getValue(key) as Json.Num).value.toFloat()
}
