package io.github.wdaniel1993.inkduo.core.data

import io.github.wdaniel1993.inkduo.core.ink.Stroke

/** Saved progress of the Together games: a half-finished picture survives closing the app. */

/** Two Halves: the prompt, who is drawing, the accepted strokes in pieces, and the Fox boundary. */
data class TwoHalvesSnapshot(
    val prompt: String,
    val phase: Int,
    val groups: List<List<Stroke>>,
    val foxGroups: Int,
    val leftLayers: Int,
) {
    /** Fox's groups, then Owl's; all layers in drawing order. */
    val layers: List<Stroke> get() = groups.flatten()
}

object TwoHalvesCodec : StateCodec<TwoHalvesSnapshot> {
    override val gameId = "twoHalves"

    override fun encode(state: TwoHalvesSnapshot): Json = obj(
        "prompt" to Json.Str(state.prompt),
        "phase" to Json.Num(state.phase.toDouble()),
        "groups" to arr(state.groups.map { g -> arr(g.map { it.toJson() }) }),
        "foxGroups" to Json.Num(state.foxGroups.toDouble()),
        "leftLayers" to Json.Num(state.leftLayers.toDouble()),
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
data class OneLineSnapshot(val prompt: String, val lines: List<Stroke>) {
    val layerCount: Int get() = lines.size
}

object OneLineEachCodec : StateCodec<OneLineSnapshot> {
    override val gameId = "oneLineEach"

    override fun encode(state: OneLineSnapshot): Json = obj(
        "prompt" to Json.Str(state.prompt),
        "lines" to arr(state.lines.map { it.toJson() }),
    )

    override fun decode(json: Json): OneLineSnapshot {
        val o = json as Json.Obj
        val snapshot = OneLineSnapshot(o.str("prompt"), o.arr("lines").items.map { it.toStroke() })
        require(snapshot.prompt.isNotBlank()) { "a one line each session needs a prompt" }
        require(snapshot.lines.size <= 12) { "one line each has at most twelve lines" }
        return snapshot
    }
}

/** Blind Portrait: who is drawing and both sets of strokes, all hidden on the page. */
data class PortraitSnapshot(val phase: Int, val fox: List<Stroke>, val owl: List<Stroke>)

object BlindPortraitCodec : StateCodec<PortraitSnapshot> {
    override val gameId = "blindPortrait"

    override fun encode(state: PortraitSnapshot): Json = obj(
        "phase" to Json.Num(state.phase.toDouble()),
        "fox" to arr(state.fox.map { it.toJson() }),
        "owl" to arr(state.owl.map { it.toJson() }),
    )

    override fun decode(json: Json): PortraitSnapshot {
        val o = json as Json.Obj
        val snapshot = PortraitSnapshot(
            phase = o.int("phase"),
            fox = o.arr("fox").items.map { it.toStroke() },
            owl = o.arr("owl").items.map { it.toStroke() },
        )
        require(snapshot.phase in 0..1) { "blind portrait phase out of range: ${snapshot.phase}" }
        // Phase 1 is Owl's turn: Fox must have drawn. Phase 0 means Owl has not drawn yet.
        require(snapshot.phase != 1 || snapshot.fox.isNotEmpty()) { "Owl's turn needs Fox's portrait first" }
        require(snapshot.phase != 0 || snapshot.owl.isEmpty()) { "Fox's turn has no Owl portrait yet" }
        return snapshot
    }
}
