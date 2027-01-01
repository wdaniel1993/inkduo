package io.github.wdaniel1993.inkduo.games.sinkfleet

import io.github.wdaniel1993.inkduo.core.data.Json
import io.github.wdaniel1993.inkduo.core.data.StateCodec
import io.github.wdaniel1993.inkduo.core.data.arr
import io.github.wdaniel1993.inkduo.core.data.int
import io.github.wdaniel1993.inkduo.core.data.obj
import io.github.wdaniel1993.inkduo.core.data.toArea
import io.github.wdaniel1993.inkduo.core.data.toJson

object SinkFleetCodec : StateCodec<SinkFleetState> {
    override val gameId = "sinkFleet"

    override fun encode(state: SinkFleetState): Json = obj(
        "area" to state.area.toJson(),
        "phase" to Json.Str(state.phase.name),
        "turn" to Json.Num(state.turn.toDouble()),
        "starter" to Json.Num(state.starter.toDouble()),
        "fleets" to arr(state.fleets.map { fleet -> arr(fleet.map { ship -> arr(ship.cells.map { Json.Num(it.toDouble()) }) }) }),
        "ready" to arr(state.ready.map { Json.Bool(it) }),
        "shots" to arr(state.shots.map { list -> arr(list.map { Json.Num(it.toDouble()) }) }),
        "pending" to arr(state.pending.map { Json.Num(it.toDouble()) }),
        "turns" to arr(state.turns.map { Json.Num(it.toDouble()) }),
        "winner" to (state.winner?.let { Json.Num(it.toDouble()) } ?: Json.Null),
    )

    override fun decode(json: Json): SinkFleetState {
        val o = json as Json.Obj
        val area = o.obj("area").toArea()
        require(area.width > 0f && area.height > 0f && area.left.isFinite() && area.top.isFinite() && area.right.isFinite() && area.bottom.isFinite()) {
            "the sea needs a real board size"
        }
        val phase = runCatching { SinkPhase.valueOf((o.fields.getValue("phase") as Json.Str).value) }.getOrElse { throw IllegalArgumentException("bad phase") }
        val turn = o.int("turn")
        val starter = (o.fields["starter"] as? Json.Num)?.value?.toInt() ?: 0
        require(turn == 0 || turn == 1) { "turn out of range: $turn" }
        require(starter == 0 || starter == 1) { "starter out of range: $starter" }
        val fleets = o.arr("fleets").items.map { fleetJson ->
            (fleetJson as Json.Arr).items.map { shipJson ->
                Ship((shipJson as Json.Arr).items.map { cell -> num(cell) })
            }
        }
        require(fleets.size == 2) { "two fleets, got ${fleets.size}" }
        for (fleet in fleets) {
            for (ship in fleet) {
                require(ship.cells.all { it in 0 until SinkFleetGeometry.CELLS }) { "a ship leaves the sea: $ship" }
                require(isStraightRun(ship.cells)) { "a ship must be a straight run of cells: $ship" }
                require(ship.cells.size in SHIP_SIZES) { "no ship of ${ship.cells.size} cells" }
            }
            for (i in fleet.indices) for (j in i + 1 until fleet.size) {
                require(!SinkFleet.touchesAny(fleet[i].cells, listOf(fleet[j].cells))) { "two ships touch" }
            }
            val sizes = fleet.map { it.size }
            require(sizes.count { it == 4 } <= 1 && sizes.count { it == 3 } <= 2 && sizes.count { it == 2 } <= 1) { "too many ships: $sizes" }
        }
        val ready = o.arr("ready").items.map { (it as Json.Bool).value }
        require(ready.size == 2) { "two ready flags, got ${ready.size}" }
        val shots = o.arr("shots").items.map { list -> (list as Json.Arr).items.map { num(it) } }
        require(shots.size == 2) { "two shot lists, got ${shots.size}" }
        for (list in shots) {
            require(list.all { it in 0 until SinkFleetGeometry.CELLS }) { "a shot leaves the sea" }
            require(list.distinct().size == list.size) { "a cell was shot twice" }
        }
        val pending = o.arr("pending").items.map { num(it) }
        require(pending.all { it in 0 until SinkFleetGeometry.CELLS }) { "a shot leaves the sea" }
        require(pending.distinct().size == pending.size) { "a cell was shot twice" }
        val turns = o.arr("turns").items.map { num(it) }
        require(turns.size == 2 && turns.all { it >= 0 }) { "two turn counts" }
        val winner = (o.fields["winner"] as? Json.Num)?.value?.toInt()
        val state = SinkFleetState(
            area = area,
            phase = phase,
            turn = turn,
            starter = starter,
            fleets = fleets,
            ready = ready,
            shots = shots,
            pending = pending,
            turns = turns,
            winner = winner,
        )
        validate(state)
        return state
    }

    private fun num(json: Json): Int = (json as? Json.Num)?.value?.toInt() ?: throw IllegalArgumentException("not a number")

    private fun isStraightRun(cells: List<Int>): Boolean {
        if (cells.isEmpty()) return false
        val sorted = cells.sorted()
        val sameRow = sorted.all { it / SinkFleetGeometry.GRID == sorted[0] / SinkFleetGeometry.GRID }
        val sameCol = sorted.all { it % SinkFleetGeometry.GRID == sorted[0] % SinkFleetGeometry.GRID }
        if (!sameRow && !sameCol) return false
        // A row runs 1 1 1, a column runs GRID GRID GRID: a vertical ship was refused here once.
        val step = if (sameRow) 1 else SinkFleetGeometry.GRID
        for (i in 1 until sorted.size) if (sorted[i] != sorted[i - 1] + step) return false
        return true
    }

    private fun validate(s: SinkFleetState) {
        require(s.turns.maxOf { it } - s.turns.minOf { it } <= 1) { "the players take turns in order" }
        when (s.phase) {
            SinkPhase.PLACE -> {
                require(!(s.ready[0] && s.ready[1])) { "both fleets ready while still placing" }
                require(s.shots[0].isEmpty() && s.shots[1].isEmpty() && s.pending.isEmpty()) { "no shots while placing" }
                require(s.turns[0] == 0 && s.turns[1] == 0 && s.winner == null) { "no turns or winner while placing" }
                if (s.ready[0]) {
                    require(s.turn == 1) { "player 1 places once player 0 is ready" }
                    require(SinkFleet.fleetComplete(s, 0)) { "a ready fleet is complete" }
                } else {
                    require(s.turn == 0) { "player 0 places first" }
                    require(s.fleets[1].isEmpty()) { "player 1 places after player 0" }
                }
            }
            SinkPhase.SHOOT, SinkPhase.RESULTS -> {
                require(s.ready[0] && s.ready[1]) { "both fleets are ready before the shooting" }
                require(SinkFleet.fleetComplete(s, 0) && SinkFleet.fleetComplete(s, 1)) { "both fleets are complete" }
                require(s.winner == null) { "no winner before the end" }
                val target = 1 - s.turn
                require(s.pending.all { it !in s.shots[target] }) { "a pending shot was already resolved" }
                if (s.phase == SinkPhase.SHOOT) {
                    require(s.pending.size < SinkFleet.shotsThisTurn(s)) { "a full turn resolves at once" }
                } else {
                    require(s.pending.isEmpty()) { "results come with no pending shot" }
                }
            }
            SinkPhase.OVER -> {
                require(s.pending.isEmpty()) { "no pending shot at the end" }
                require(s.ready[0] && s.ready[1]) { "both fleets were ready" }
                val winner = s.winner
                require(winner != null && winner in -1..1) { "a finished game names its winner or a draw" }
                if (winner == -1) {
                    require(SinkFleet.allSunk(s, 0) && SinkFleet.allSunk(s, 1)) { "a draw sinks both fleets" }
                } else if (winner != null) {
                    require(SinkFleet.allSunk(s, 1 - winner) && !SinkFleet.allSunk(s, winner)) { "the loser's fleet is sunk" }
                }
            }
        }
    }
}
