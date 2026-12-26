package io.github.wdaniel1993.inkduo.core.game

import io.github.wdaniel1993.inkduo.core.ink.Stroke

/** A point in board coordinates, kept free of Android types so the rules run in JVM tests. */
data class Pt(val x: Float, val y: Float)

/** A rectangle in board coordinates. */
data class Area(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
    val minSide: Float get() = minOf(width, height)

    /** This rectangle with [by] taken off every side. */
    fun inset(by: Float): Area = Area(left + by, top + by, right - by, bottom - by)

    /** The smallest rectangle covering both this and [other]. */
    fun union(other: Area): Area = Area(minOf(left, other.left), minOf(top, other.top), maxOf(right, other.right), maxOf(bottom, other.bottom))

    /** Whether every side matches [other] within [tolerance] px (a restored board's saved area). */
    fun isCloseTo(other: Area, tolerance: Float = 2f): Boolean =
        kotlin.math.abs(left - other.left) <= tolerance && kotlin.math.abs(top - other.top) <= tolerance &&
            kotlin.math.abs(right - other.right) <= tolerance && kotlin.math.abs(bottom - other.bottom) <= tolerance

    /**
     * The largest rectangle of the given width/height [aspect] centred in this one. The grid games
     * use it so the dot or point spacing is the same on both axes (one snap tolerance fits both).
     */
    fun fitAspect(aspect: Float): Area {
        val fittedWidth = minOf(width, height * aspect)
        val fittedHeight = fittedWidth / aspect
        val x = left + (width - fittedWidth) / 2f
        val y = top + (height - fittedHeight) / 2f
        return Area(x, y, x + fittedWidth, y + fittedHeight)
    }
}

/** Board geometry plus game-specific options, as strings so they survive JSON storage. */
data class GameOptions(val area: Area, val options: Map<String, String> = emptyMap())

/** The answer to "is this ink a move?". A refusal carries the text the player reads. */
sealed interface MoveResult<out M> {
    data class Accepted<M>(val move: M) : MoveResult<M>
    data class Rejected(val message: String) : MoveResult<Nothing>
}

/** How a game ends; a game that is still running has no outcome yet (null). */
sealed interface Outcome {
    data class Winner(val player: Int) : Outcome
    data object Draw : Outcome
    data class Scored(val scores: List<Int>) : Outcome
}

/** Spec section 6: game rules are plain Kotlin, no Android or Onyx imports. */
interface Game<S, M> {
    fun start(options: GameOptions): S
    fun readMove(state: S, strokes: List<Stroke>): MoveResult<M>
    fun play(state: S, move: M): S
    fun outcome(state: S): Outcome?
}

/** Design rule 3: no colour needed. Players differ by line style (or weight for a heavy squiggle). */
enum class InkStyle { SOLID, DASHED, HEAVY }

/** Player 0 draws solid ink, player 1 dashed ink. */
fun styleFor(player: Int): InkStyle = if (player == 0) InkStyle.SOLID else InkStyle.DASHED

/** A committed stroke as the player drew it, with the style it is rendered in (rule 2: your ink stays). */
data class DrawnStroke(val style: InkStyle, val stroke: Stroke)
