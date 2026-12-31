package io.github.wdaniel1993.inkduo.core.game

/**
 * Undo for the lift-to-play games (spec design rule 5): the game state and the committed ink
 * count before every move. Ink that does not change the state (the second leg of a Tic Tac Toe
 * mark) belongs to the move that claimed the cell, so undoing that move takes the extra ink with
 * it. Keeping this pure lets the undo paths of every game be tested in plain JVM tests, and
 * [snapshots] lets a session carry its undo history across a restart.
 */
class UndoHistory<S>(initial: S, initialInk: Int, past: List<Snapshot<S>> = emptyList()) {

    /** The state before a move and the committed stroke count at that point. */
    data class Snapshot<S>(val state: S, val ink: Int)

    private val entries = ArrayList<Snapshot<S>>(past)
    private var current: S = initial

    /** The state after the last committed stroke. */
    var state: S = initial
        private set

    /** How many committed strokes were on the board at the last commit (or undo). */
    var ink: Int = initialInk
        private set

    val canUndo: Boolean get() = entries.isNotEmpty()

    /** The undo steps, oldest first, e.g. to store them with the session. */
    val snapshots: List<Snapshot<S>> get() = entries.toList()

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
        entries.add(Snapshot(current, inkBefore))
        current = next
        state = next
        ink = inkAfter
        return true
    }

    /**
     * A state change the game itself makes, not a move (Sprouts marks a position over once its
     * background search finds no line left): the current state is replaced and the undo steps
     * stay as they were, so Undo still takes back the last line.
     */
    fun settle(next: S) {
        current = next
        state = next
    }

    /** Takes back the last move: returns the state before it, or null when there is nothing to undo. */
    fun undo(): S? {
        val snapshot = entries.removeLastOrNull() ?: return null
        current = snapshot.state
        state = snapshot.state
        ink = snapshot.ink
        return snapshot.state
    }
}
