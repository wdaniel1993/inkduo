package io.github.wdaniel1993.inkduo.core.game

/**
 * Undo for the lift-to-play games (spec design rule 5): the game state and the committed ink
 * count before every move. Ink that does not change the state (the second leg of a Tic Tac Toe
 * mark) belongs to the move that claimed the cell, so undoing that move takes the extra ink with
 * it. Keeping this pure lets the undo paths of every game be tested in plain JVM tests.
 */
class UndoHistory<S>(initial: S, initialInk: Int) {

    private data class Snapshot<S>(val state: S, val ink: Int)

    private val past = ArrayList<Snapshot<S>>()
    private var current: S = initial

    /** The state after the last committed stroke. */
    var state: S = initial
        private set

    /** How many committed strokes were on the board at the last commit (or undo). */
    var ink: Int = initialInk
        private set

    val canUndo: Boolean get() = past.isNotEmpty()

    /**
     * Records one committed stroke: [next] is the state after it, [inkBefore] and [inkAfter] the
     * committed stroke count just before and after it. Returns true when the state changed (a real
     * move); a stroke that leaves the state unchanged is folded into the move before it.
     */
    fun commit(next: S, inkBefore: Int, inkAfter: Int): Boolean {
        if (next == current) {
            ink = inkAfter
            return false
        }
        past.add(Snapshot(current, inkBefore))
        current = next
        state = next
        ink = inkAfter
        return true
    }

    /** Takes back the last move: returns the state before it, or null when there is nothing to undo. */
    fun undo(): S? {
        val snapshot = past.removeLastOrNull() ?: return null
        current = snapshot.state
        state = snapshot.state
        ink = snapshot.ink
        return snapshot.state
    }
}
