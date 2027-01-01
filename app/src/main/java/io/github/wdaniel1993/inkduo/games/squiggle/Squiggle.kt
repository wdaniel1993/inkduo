package io.github.wdaniel1993.inkduo.games.squiggle

import io.github.wdaniel1993.inkduo.core.data.Json
import io.github.wdaniel1993.inkduo.core.data.StateCodec
import io.github.wdaniel1993.inkduo.core.data.arr
import io.github.wdaniel1993.inkduo.core.data.int
import io.github.wdaniel1993.inkduo.core.data.obj
import io.github.wdaniel1993.inkduo.core.data.str
import io.github.wdaniel1993.inkduo.core.data.toArea
import io.github.wdaniel1993.inkduo.core.data.toJson
import io.github.wdaniel1993.inkduo.core.data.toStroke
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.BoardFit
import io.github.wdaniel1993.inkduo.core.game.DrawnStroke
import io.github.wdaniel1993.inkduo.core.game.InkStyle
import io.github.wdaniel1993.inkduo.core.game.MoveResult
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import kotlin.math.sqrt

enum class SquigglePhase { SQUIGGLE, HANDOVER, ADD, DONE }

data class SquigglePicture(val squiggle: Stroke, val additions: List<Stroke>, val title: String)

/**
 * Spec 4.1. Round 0: A draws one squiggle, B adds to it and titles it. Round 1 the same with the
 * roles swapped; then both pictures are shown side by side.
 */
data class SquiggleState(
    val area: Area,
    val round: Int,
    val phase: SquigglePhase,
    val squiggle: Stroke? = null,
    val additions: List<Stroke> = emptyList(),
    val pictures: List<SquigglePicture> = emptyList(),
) {
    /** Round 0 the first player draws the squiggle, round 1 the second one. */
    val squigglePlayer: Int get() = round % 2
    val partner: Int get() = 1 - squigglePlayer
}

/** Squiggle needs no `readMove`: the ink is the game (spec section 6). */
object Squiggle {

    /** Shortest squiggle that counts, as a fraction of the board's shorter side. */
    const val MIN_STROKE_FRACTION = 0.12f

    fun start(area: Area): SquiggleState = SquiggleState(area, round = 0, phase = SquigglePhase.SQUIGGLE)

    /**
     * A Squiggle saved on another board fitted into [to]: the area and every line drawn so far
     * (the squiggle, additions and both finished pictures) take the same uniform scale and
     * centring, so the segments of every piece still meet where they met.
     */
    fun rescale(state: SquiggleState, to: Area): SquiggleState {
        val f = BoardFit.between(state.area, to)
        return state.copy(
            area = f.map(state.area),
            squiggle = state.squiggle?.let { f.map(it) },
            additions = state.additions.map { f.map(it) },
            pictures = state.pictures.map { p ->
                SquigglePicture(f.map(p.squiggle), p.additions.map { f.map(it) }, p.title)
            },
        )
    }

    fun minLength(area: Area): Float = area.minSide * MIN_STROKE_FRACTION

    /**
     * The opening squiggle: one continuous stroke, long enough to build on ("Go a bit wilder").
     * Lifting the pen does not end the turn: the player may Undo it and draw again, or tap Done.
     */
    fun addSquiggle(state: SquiggleState, stroke: Stroke): MoveResult<SquiggleState> {
        if (state.phase != SquigglePhase.SQUIGGLE) return MoveResult.Rejected("It is not time for a new squiggle")
        if (state.squiggle != null) return MoveResult.Rejected("One line only — Undo or Done")
        if (length(stroke) < minLength(state.area)) return MoveResult.Rejected("Go a bit wilder")
        return MoveResult.Accepted(state.copy(squiggle = stroke, additions = emptyList()))
    }

    /** Undo in the squiggle phase: takes the one line back so it can be drawn again. */
    fun undoSquiggle(state: SquiggleState): SquiggleState {
        if (state.phase != SquigglePhase.SQUIGGLE) return state
        return state.copy(squiggle = null)
    }

    /** Done in the squiggle phase: only with a line drawn; the tablet is passed to the partner. */
    fun done(state: SquiggleState): MoveResult<SquiggleState> {
        if (state.phase != SquigglePhase.SQUIGGLE) return MoveResult.Rejected("It is not time for a new squiggle")
        if (state.squiggle == null) return MoveResult.Rejected("Draw one squiggle first")
        return MoveResult.Accepted(state.copy(phase = SquigglePhase.HANDOVER))
    }

    /** "Back to drawing" on the handover page: returns to the squiggle that is still there. */
    fun back(state: SquiggleState): SquiggleState {
        if (state.phase != SquigglePhase.HANDOVER) return state
        return state.copy(phase = SquigglePhase.SQUIGGLE)
    }

    /** The partner tapped Ready on the handover screen. */
    fun ready(state: SquiggleState): SquiggleState {
        require(state.phase == SquigglePhase.HANDOVER) { "nothing to hand over" }
        return state.copy(phase = SquigglePhase.ADD)
    }

    /** The partner's ink: as many strokes as they like until they are happy. */
    fun add(state: SquiggleState, stroke: Stroke): SquiggleState {
        require(state.phase == SquigglePhase.ADD) { "there is no picture to add to" }
        return state.copy(additions = state.additions + stroke)
    }

    /** The partner titles the picture; the next picture swaps the roles, the second one ends the game. */
    fun finish(state: SquiggleState, title: String): SquiggleState {
        require(state.phase == SquigglePhase.ADD) { "there is no picture to title" }
        val picture = SquigglePicture(checkNotNull(state.squiggle), state.additions, title.trim())
        val pictures = state.pictures + picture
        return if (state.round == 0) {
            SquiggleState(state.area, round = 1, phase = SquigglePhase.SQUIGGLE, pictures = pictures)
        } else {
            SquiggleState(state.area, round = 1, phase = SquigglePhase.DONE, pictures = pictures)
        }
    }

    /** A finished picture as gallery layers: the squiggle stays visibly heavier (spec 4.1). */
    fun layers(picture: SquigglePicture): List<DrawnStroke> = buildList {
        add(DrawnStroke(InkStyle.HEAVY, picture.squiggle))
        for (addition in picture.additions) add(DrawnStroke(InkStyle.SOLID, addition))
    }

    fun length(stroke: Stroke): Float {
        var total = 0f
        val points = stroke.points
        for (i in 1 until points.size) {
            val dx = points[i].x - points[i - 1].x
            val dy = points[i].y - points[i - 1].y
            total += sqrt(dx * dx + dy * dy)
        }
        return total
    }
}

object SquiggleCodec : StateCodec<SquiggleState> {
    override val gameId = "squiggle"

    override fun encode(state: SquiggleState): Json = obj(
        "area" to state.area.toJson(),
        "round" to Json.Num(state.round.toDouble()),
        "phase" to Json.Str(state.phase.name),
        "squiggle" to (state.squiggle?.toJson() ?: Json.Null),
        "additions" to arr(state.additions.map { it.toJson() }),
        "pictures" to arr(state.pictures.map { picture ->
            obj(
                "squiggle" to picture.squiggle.toJson(),
                "additions" to arr(picture.additions.map { it.toJson() }),
                "title" to Json.Str(picture.title),
            )
        }),
    )

    override fun decode(json: Json): SquiggleState {
        val o = json as Json.Obj
        val squiggle = o.fields.getValue("squiggle").takeIf { it != Json.Null }?.toStroke()
        val state = SquiggleState(
            area = o.obj("area").toArea(),
            round = o.int("round"),
            phase = SquigglePhase.valueOf(o.str("phase")),
            squiggle = squiggle,
            additions = o.arr("additions").items.map { it.toStroke() },
            pictures = o.arr("pictures").items.map { item ->
                val p = item as Json.Obj
                SquigglePicture(
                    p.fields.getValue("squiggle").toStroke(),
                    p.arr("additions").items.map { it.toStroke() },
                    p.str("title"),
                )
            },
        )
        require(state.round in 0..1) { "round out of range: ${state.round}" }
        require(state.phase != SquigglePhase.ADD && state.phase != SquigglePhase.HANDOVER || state.squiggle != null) {
            "a picture in progress needs its squiggle"
        }
        return state
    }
}
