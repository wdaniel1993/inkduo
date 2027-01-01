package io.github.wdaniel1993.inkduo.core.data

import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.BoardFit
import io.github.wdaniel1993.inkduo.core.game.BoardFrame
import io.github.wdaniel1993.inkduo.core.ink.Stroke

/** Saved progress of the Together games: a half-finished picture survives closing the app. */

/**
 * The frame that fits a saved board rectangle into the board it is opened on: null when the
 * save has no rectangle (a file from before window fitting) or already is this board.
 */
internal fun frameFor(from: Area?, to: Area): BoardFrame? {
    if (from == null || from.width <= 0f || from.height <= 0f || to.width <= 0f || to.height <= 0f) return null
    if (from.isCloseTo(to)) return null
    return BoardFit.between(from, to)
}

/** Two Halves: the prompt, who is drawing, the accepted strokes in pieces, and the Fox boundary. */
data class TwoHalvesSnapshot(
    val prompt: String,
    val phase: Int,
    val groups: List<List<Stroke>>,
    val foxGroups: Int,
    val leftLayers: Int,
    /** The board rectangle the lines were drawn on; null in saves from before window fitting. */
    val area: Area? = null,
) {
    /** Fox's groups, then Owl's; all layers in drawing order. */
    val layers: List<Stroke> get() = groups.flatten()
}

/** A save from another window fitted into [target]: one uniform scale, centred, never stretched. */
fun TwoHalvesSnapshot.fitInto(target: Area): TwoHalvesSnapshot {
    val f = frameFor(area, target) ?: return this
    return copy(groups = groups.map { g -> g.map { f.map(it) } }, area = f.map(checkNotNull(area)))
}

object TwoHalvesCodec : StateCodec<TwoHalvesSnapshot> {
    override val gameId = "twoHalves"

    override fun encode(state: TwoHalvesSnapshot): Json = obj(
        "prompt" to Json.Str(state.prompt),
        "phase" to Json.Num(state.phase.toDouble()),
        "groups" to arr(state.groups.map { g -> arr(g.map { it.toJson() }) }),
        "foxGroups" to Json.Num(state.foxGroups.toDouble()),
        "leftLayers" to Json.Num(state.leftLayers.toDouble()),
        "area" to (state.area?.toJson() ?: Json.Null),
    )

    override fun decode(json: Json): TwoHalvesSnapshot {
        val o = json as Json.Obj
        val groups = o.arr("groups").items.map { item -> (item as Json.Arr).items.map { it.toStroke() } }
            .filter { it.isNotEmpty() }
        val snapshot = TwoHalvesSnapshot(
            prompt = o.str("prompt"),
            phase = o.int("phase"),
            groups = groups,
            foxGroups = o.int("foxGroups"),
            leftLayers = o.int("leftLayers"),
            area = (o.fields["area"] as? Json.Obj)?.toArea(),
        )
        require(snapshot.phase in 0..1) { "two halves phase out of range: ${snapshot.phase}" }
        require(snapshot.foxGroups in 0..groups.size) { "foxGroups out of range" }
        require(snapshot.leftLayers in 0..snapshot.layers.size) { "leftLayers out of range" }
        // Phase 0 is Fox's turn: every group must be Fox's. Phase 1 needs at least one Fox group first.
        require(snapshot.phase != 0 || snapshot.foxGroups == groups.size) { "Fox's turn has only Fox groups" }
        require(snapshot.phase != 1 || snapshot.foxGroups >= 1) { "Owl's turn needs Fox groups first" }
        require(snapshot.prompt.isNotBlank()) { "a two halves session needs a prompt" }
        return snapshot
    }
}

/** One Line Each: the prompt and the lines drawn so far (Fox's are even indices). */
data class OneLineSnapshot(val prompt: String, val lines: List<Stroke>, val area: Area? = null) {
    val layerCount: Int get() = lines.size
}

/** A save from another window fitted into [target]: one uniform scale, centred, never stretched. */
fun OneLineSnapshot.fitInto(target: Area): OneLineSnapshot {
    val f = frameFor(area, target) ?: return this
    return copy(lines = lines.map { f.map(it) }, area = f.map(checkNotNull(area)))
}

object OneLineEachCodec : StateCodec<OneLineSnapshot> {
    override val gameId = "oneLineEach"

    override fun encode(state: OneLineSnapshot): Json = obj(
        "prompt" to Json.Str(state.prompt),
        "lines" to arr(state.lines.map { it.toJson() }),
        "area" to (state.area?.toJson() ?: Json.Null),
    )

    override fun decode(json: Json): OneLineSnapshot {
        val o = json as Json.Obj
        val snapshot = OneLineSnapshot(
            o.str("prompt"),
            o.arr("lines").items.map { it.toStroke() },
            (o.fields["area"] as? Json.Obj)?.toArea(),
        )
        require(snapshot.prompt.isNotBlank()) { "a one line each session needs a prompt" }
        require(snapshot.lines.size <= 12) { "one line each has at most twelve lines" }
        return snapshot
    }
}

/** Blind Portrait: who is drawing and both sets of strokes, all hidden on the page. */
data class PortraitSnapshot(val phase: Int, val fox: List<Stroke>, val owl: List<Stroke>, val area: Area? = null)

/** A save from another window fitted into [target]: one uniform scale, centred, never stretched. */
fun PortraitSnapshot.fitInto(target: Area): PortraitSnapshot {
    val f = frameFor(area, target) ?: return this
    return copy(fox = fox.map { f.map(it) }, owl = owl.map { f.map(it) }, area = f.map(checkNotNull(area)))
}

object BlindPortraitCodec : StateCodec<PortraitSnapshot> {
    override val gameId = "blindPortrait"

    override fun encode(state: PortraitSnapshot): Json = obj(
        "phase" to Json.Num(state.phase.toDouble()),
        "fox" to arr(state.fox.map { it.toJson() }),
        "owl" to arr(state.owl.map { it.toJson() }),
        "area" to (state.area?.toJson() ?: Json.Null),
    )

    override fun decode(json: Json): PortraitSnapshot {
        val o = json as Json.Obj
        val snapshot = PortraitSnapshot(
            phase = o.int("phase"),
            fox = o.arr("fox").items.map { it.toStroke() },
            owl = o.arr("owl").items.map { it.toStroke() },
            area = (o.fields["area"] as? Json.Obj)?.toArea(),
        )
        require(snapshot.phase in 0..1) { "blind portrait phase out of range: ${snapshot.phase}" }
        // Phase 1 is Owl's turn: Fox must have drawn. Phase 0 means Owl has not drawn yet.
        require(snapshot.phase != 1 || snapshot.fox.isNotEmpty()) { "Owl's turn needs Fox's portrait first" }
        require(snapshot.phase != 0 || snapshot.owl.isEmpty()) { "Fox's turn has no Owl portrait yet" }
        return snapshot
    }
}
