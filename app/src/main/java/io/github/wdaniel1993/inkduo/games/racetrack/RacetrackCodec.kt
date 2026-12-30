package io.github.wdaniel1993.inkduo.games.racetrack

import io.github.wdaniel1993.inkduo.core.data.Json
import io.github.wdaniel1993.inkduo.core.data.StateCodec
import io.github.wdaniel1993.inkduo.core.data.bool
import io.github.wdaniel1993.inkduo.core.data.int
import io.github.wdaniel1993.inkduo.core.data.obj
import io.github.wdaniel1993.inkduo.core.data.str
import io.github.wdaniel1993.inkduo.core.data.toArea
import io.github.wdaniel1993.inkduo.core.data.toJson
import io.github.wdaniel1993.inkduo.core.game.Game
import io.github.wdaniel1993.inkduo.core.game.GameOptions
import io.github.wdaniel1993.inkduo.core.game.MoveResult
import io.github.wdaniel1993.inkduo.core.game.Outcome
import io.github.wdaniel1993.inkduo.core.game.Pt
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import kotlin.math.abs

/** The Racetrack rules as the duel screen's `Game`: a lap round the chosen track, dot to dot. */
object RacetrackGame : Game<RacetrackState, RacetrackMove> {

    override fun start(options: GameOptions): RacetrackState =
        Racetrack.start(options.area, options.options["track"]?.let { decodeTrack(it) } ?: RacetrackTracks.oval)

    override fun readMove(state: RacetrackState, strokes: List<Stroke>): MoveResult<RacetrackMove> = Racetrack.readMove(state, strokes)

    override fun play(state: RacetrackState, move: RacetrackMove): RacetrackState = Racetrack.play(state, move) ?: state

    override fun outcome(state: RacetrackState): Outcome? = Racetrack.outcome(state)
}

/**
 * The saved race: the board, the track, both cars with their speed, whose turn it is, the
 * crossing counts and the last-move flags. A ready track is saved by its name, a drawn one as
 * its own points; a snapshot that does not describe a real race is refused.
 */
object RacetrackCodec : StateCodec<RacetrackState> {
    override val gameId = "racetrack"

    override fun encode(state: RacetrackState): Json = obj(
        "area" to state.area.toJson(),
        "track" to Json.Str(encodeTrack(state.track)),
        "fox" to carJson(state.fox),
        "owl" to carJson(state.owl),
        "turn" to Json.Num(state.turn.toDouble()),
        "foxCrossings" to Json.Num(state.foxCrossings.toDouble()),
        "owlCrossings" to Json.Num(state.owlCrossings.toDouble()),
        "lastChance" to Json.Bool(state.lastChance),
        "over" to Json.Bool(state.over),
    )

    private fun carJson(car: Car): Json = obj(
        "x" to Json.Num(car.x.toDouble()),
        "y" to Json.Num(car.y.toDouble()),
        "dx" to Json.Num(car.dx.toDouble()),
        "dy" to Json.Num(car.dy.toDouble()),
    )

    override fun decode(json: Json): RacetrackState {
        val o = json as Json.Obj
        val state = RacetrackState(
            area = o.obj("area").toArea(),
            track = decodeTrack(o.str("track")),
            fox = carOf(o.obj("fox")),
            owl = carOf(o.obj("owl")),
            turn = o.int("turn"),
            foxCrossings = o.int("foxCrossings"),
            owlCrossings = o.int("owlCrossings"),
            lastChance = o.bool("lastChance"),
            over = o.bool("over"),
        )
        require(state.turn in 0..1) { "turn out of range: ${state.turn}" }
        for (car in listOf(state.fox, state.owl)) {
            require(Racetrack.onGrid(car.x, car.y)) { "a car stands off the grid" }
            require(Racetrack.onTrack(state.track, Pt(car.x.toFloat(), car.y.toFloat()))) { "a car stands off the track" }
            require(abs(car.dx) <= Racetrack.COLS && abs(car.dy) <= Racetrack.ROWS) { "car speed out of range: ${car.dx}, ${car.dy}" }
        }
        require(state.fox.x != state.owl.x || state.fox.y != state.owl.y) { "the two cars share a dot" }
        return state
    }

    private fun carOf(o: Json.Obj): Car = Car(o.int("x"), o.int("y"), o.int("dx"), o.int("dy"))
}

/** A ready track as its name ("oval", "circuit", "kidney"), a drawn one as its own points. */
fun encodeTrack(track: Track): String {
    RacetrackTracks.nameOf(track)?.let { return it }
    val points = track.centre.joinToString(";") { "${it.x},${it.y}" }
    return "drawn:${track.start.x},${track.start.y}|$points"
}

/** The track [text] names: a ready one by name, or the closed loop the pen drew. */
fun decodeTrack(text: String): Track {
    RacetrackTracks.named(text)?.let { return it }
    require(text.startsWith("drawn:")) { "unknown track: $text" }
    val body = text.removePrefix("drawn:")
    val bar = body.indexOf('|')
    require(bar > 0) { "a drawn track needs a start and a centreline" }
    val start = pointOf(body.substring(0, bar))
    val centre = body.substring(bar + 1).split(';').map { pointOf(it) }
    require(centre.size >= 3) { "a track needs at least three centre points" }
    Racetrack.trackRefusal(centre)?.let { throw IllegalArgumentException("refused track: $it") }
    val track = Track(centre, start)
    require(Racetrack.distanceTo(track, start) <= 0.01f) { "the start is not on the track" }
    return track
}

private fun pointOf(text: String): Pt {
    val xy = text.split(',')
    require(xy.size == 2) { "a point is x,y: $text" }
    val x = xy[0].trim().toFloatOrNull() ?: throw IllegalArgumentException("not a number: $text")
    val y = xy[1].trim().toFloatOrNull() ?: throw IllegalArgumentException("not a number: $text")
    require(x.isFinite() && y.isFinite()) { "not a number: $text" }
    return Pt(x, y)
}
