package io.github.wdaniel1993.inkduo.games.foldedmonster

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
import io.github.wdaniel1993.inkduo.core.game.MoveResult
import io.github.wdaniel1993.inkduo.core.game.InkStyle
import io.github.wdaniel1993.inkduo.core.ink.MaskGeometry
import io.github.wdaniel1993.inkduo.core.ink.Stroke

enum class MonsterPhase { DRAWING, HANDOVER, REVEAL, DONE }

/** The three parts of a monster, in the order they are drawn. */
enum class MonsterPart(val label: String) { HEAD("head"), BODY("body"), LEGS("legs") }

data class MonsterCreature(val name: String, val parts: List<List<Stroke>>, val firstDrawer: Int)

/**
 * Spec 4.3. A draws the head, B the body, A the legs; the next round starts with B. After each
 * part everything except a strip at the fold is hidden, so lines can be continued but not seen.
 */
data class MonsterState(
    val area: Area,
    val round: Int,
    val phase: MonsterPhase,
    val parts: List<List<Stroke>> = emptyList(),
    val firstDrawer: Int = 0,
    val creatures: List<MonsterCreature> = emptyList(),
) {
    /** The part about to be drawn, 0..2; 3 once all parts are on the page. */
    val partIndex: Int get() = parts.size
    val drawer: Int get() = (firstDrawer + parts.size) % 2
    val part: MonsterPart get() = MonsterPart.entries[minOf(parts.size, 2)]
}

/** Folded Monster needs no `readMove`: the parts are pure ink (spec section 6). */
object FoldedMonster {

    fun start(area: Area): MonsterState = MonsterState(area, round = 0, phase = MonsterPhase.DRAWING, firstDrawer = 0)

    /**
     * A monster saved on another board fitted into [to]: the area, the parts of the monster
     * being drawn and every finished creature take the same uniform scale and centring.
     */
    fun rescale(state: MonsterState, to: Area): MonsterState {
        val f = BoardFit.between(state.area, to)
        return state.copy(
            area = f.map(state.area),
            parts = state.parts.map { part -> part.map { f.map(it) } },
            creatures = state.creatures.map { creature ->
                creature.copy(parts = creature.parts.map { part -> part.map { f.map(it) } })
            },
        )
    }

    /**
     * Ink drawn while part [state.partIndex] is active has to stay in that part's zone (plus the
     * overlap at its folds); anything else is refused before it reaches the board state.
     */
    fun readStroke(state: MonsterState, stroke: Stroke): MoveResult<Stroke> {
        if (state.phase != MonsterPhase.DRAWING) return MoveResult.Rejected("No part is being drawn")
        val band = MonsterGeometry.band(state.partIndex, state.area)
        if (stroke.points.any { it.y !in band.top..band.bottom }) {
            return MoveResult.Rejected("Stay inside your part of the page")
        }
        return MoveResult.Accepted(stroke)
    }

    /** The drawer taps Done: the part is kept, and the tablet is masked for the next player. */
    fun commitPart(state: MonsterState, strokes: List<Stroke>): MonsterState {
        require(state.phase == MonsterPhase.DRAWING) { "no part is being drawn" }
        require(strokes.isNotEmpty()) { "a part needs at least one stroke" }
        val band = MonsterGeometry.band(state.partIndex, state.area)
        require(strokes.all { stroke -> stroke.points.all { it.y >= band.top && it.y <= band.bottom } }) {
            "a part's ink has to stay inside its zone"
        }
        val parts = state.parts + listOf(strokes)
        return if (parts.size < MonsterPart.entries.size) {
            state.copy(parts = parts, phase = MonsterPhase.HANDOVER)
        } else {
            state.copy(parts = parts, phase = MonsterPhase.REVEAL)
        }
    }

    /**
     * The fold strip the page may show for this state: the fold above the part being drawn (or
     * about to be drawn after a handover). Null when everything is visible (head, reveal, end).
     */
    fun visibleStrip(state: MonsterState, height: Int): MaskGeometry.Strip? = when (state.phase) {
        MonsterPhase.DRAWING, MonsterPhase.HANDOVER -> MonsterGeometry.foldAbove(state.partIndex, height)
        MonsterPhase.REVEAL, MonsterPhase.DONE -> null
    }

    /**
     * The fold strip for this state on its own page rectangle: a monster fitted into another
     * window keeps its area's top offset, so the strip sits at the right rows on the board.
     */
    fun visibleStrip(state: MonsterState): MaskGeometry.Strip? = when (state.phase) {
        MonsterPhase.DRAWING, MonsterPhase.HANDOVER -> MonsterGeometry.foldAbove(state.partIndex, state.area)
        MonsterPhase.REVEAL, MonsterPhase.DONE -> null
    }

    /** A finished monster as gallery layers: each part in the style of the player who drew it. */
    fun layers(creature: MonsterCreature): List<DrawnStroke> = buildList {
        creature.parts.forEachIndexed { index, part ->
            val style = InkStyle.SOLID
            for (stroke in part) add(DrawnStroke(style, stroke))
        }
    }

    /** The next player taps Ready on the handover screen and starts drawing. */
    fun handOver(state: MonsterState): MonsterState {
        require(state.phase == MonsterPhase.HANDOVER) { "nothing to hand over" }
        return state.copy(phase = MonsterPhase.DRAWING)
    }

    /**
     * "Back to drawing" on the handover page: the part just committed is taken back so its drawer
     * carries on. Only possible when a part was drawn before the handover (not the first pass of
     * a new monster, where there is nothing to go back to).
     */
    fun back(state: MonsterState): MonsterState {
        require(state.phase == MonsterPhase.HANDOVER) { "nothing to go back to" }
        if (state.parts.isEmpty()) return state
        return state.copy(parts = state.parts.dropLast(1), phase = MonsterPhase.DRAWING)
    }

    /** After the full reveal the monster gets a name; a first round is followed by a second, B first. */
    fun name(state: MonsterState, name: String): MonsterState {
        require(state.phase == MonsterPhase.REVEAL) { "nothing to name" }
        val creatures = state.creatures + MonsterCreature(name.trim(), state.parts, state.firstDrawer)
        return if (state.round == 0) {
            // A second monster: B starts, and the tablet is passed to them first.
            MonsterState(state.area, round = 1, phase = MonsterPhase.HANDOVER, firstDrawer = 1, creatures = creatures)
        } else {
            MonsterState(state.area, round = 1, phase = MonsterPhase.DONE, firstDrawer = 1, creatures = creatures)
        }
    }
}

object FoldedMonsterCodec : StateCodec<MonsterState> {
    override val gameId = "foldedMonster"

    override fun encode(state: MonsterState): Json = obj(
        "area" to state.area.toJson(),
        "round" to Json.Num(state.round.toDouble()),
        "phase" to Json.Str(state.phase.name),
        "firstDrawer" to Json.Num(state.firstDrawer.toDouble()),
        "parts" to arr(state.parts.map { part -> arr(part.map { it.toJson() }) }),
        "creatures" to arr(state.creatures.map { creature ->
            obj(
                "name" to Json.Str(creature.name),
                "firstDrawer" to Json.Num(creature.firstDrawer.toDouble()),
                "parts" to arr(creature.parts.map { part -> arr(part.map { it.toJson() }) }),
            )
        }),
    )

    override fun decode(json: Json): MonsterState {
        val o = json as Json.Obj
        val state = MonsterState(
            area = o.obj("area").toArea(),
            round = o.int("round"),
            phase = MonsterPhase.valueOf(o.str("phase")),
            parts = o.arr("parts").items.map { part -> (part as Json.Arr).items.map { it.toStroke() } },
            firstDrawer = o.int("firstDrawer"),
            creatures = o.arr("creatures").items.map { item ->
                val c = item as Json.Obj
                MonsterCreature(
                    name = c.str("name"),
                    parts = c.arr("parts").items.map { part -> (part as Json.Arr).items.map { it.toStroke() } },
                    firstDrawer = c.int("firstDrawer"),
                )
            },
        )
        require(state.round in 0..1) { "round out of range: ${state.round}" }
        require(state.firstDrawer in 0..1) { "firstDrawer out of range: ${state.firstDrawer}" }
        require(state.parts.size <= MonsterPart.entries.size) { "too many parts: ${state.parts.size}" }
        when (state.phase) {
            MonsterPhase.DRAWING, MonsterPhase.HANDOVER ->
                require(state.parts.size < MonsterPart.entries.size) { "only REVEAL has all three parts" }
            MonsterPhase.REVEAL ->
                require(state.parts.size == MonsterPart.entries.size) { "REVEAL needs all three parts" }
            MonsterPhase.DONE ->
                require(state.parts.isEmpty()) { "DONE keeps its monsters, not the parts" }
        }
        for (creature in state.creatures) {
            require(creature.firstDrawer in 0..1) { "creature firstDrawer out of range" }
            require(creature.parts.size == MonsterPart.entries.size) { "a named monster has three parts" }
            require(creature.parts.all { it.isNotEmpty() }) { "a named monster has no empty part" }
        }
        when (state.phase) {
            MonsterPhase.REVEAL -> require(state.creatures.size == state.round) { "a monster is named once per round" }
            MonsterPhase.DONE -> require(state.round == 1 && state.creatures.size == 2) { "DONE needs two named monsters" }
            else -> require(state.creatures.size == state.round) { "creatures and round disagree" }
        }
        return state
    }
}
