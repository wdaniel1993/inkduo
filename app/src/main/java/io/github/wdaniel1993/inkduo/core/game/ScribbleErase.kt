package io.github.wdaniel1993.inkduo.core.game

import io.github.wdaniel1993.inkduo.core.ink.Stroke
import kotlin.math.acos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Scribble to erase (off unless the Settings switch is on): recognises a tight back-and-forth
 * zigzag, the way a finger rubs a line out on paper. A stroke counts as a scribble when the pen
 * turns back at least [MIN_REVERSALS] times, every sweep between two turns is short
 * ([MAX_LEG_DP], about a centimetre) and the whole scrub is a deliberate movement
 * ([MIN_LENGTH_DP]). Shading, hatching and fur strokes are longer sweeps or turn back too
 * rarely, so they stay ordinary ink; and the game screens only erase when the scribble actually
 * touches lines of this turn — on empty paper it is ink too.
 */
object ScribbleErase {

    /** A turn back counts from this angle between the incoming and outgoing movement. */
    const val REVERSAL_DEG = 110f

    /** The longest sweep (between two turns) of a tight zigzag, in dp. */
    const val MAX_LEG_DP = 60f

    /** Turns back needed for a scribble: four turns is five sweeps back and forth. */
    const val MIN_REVERSALS = 4

    /** The whole scrub must be deliberate, not one small flick; in dp of path length. */
    const val MIN_LENGTH_DP = 120f

    /** A line is only scribbled out when the zigzag really crosses it at least this many times. */
    const val MIN_CROSSINGS = 3

    /** Pen jitter under this step does not move the direction. */
    private const val STEP_DP = 3f

    /** How fast the sweep's direction follows a curving stroke (the rest remembers the sweep). */
    private const val FOLLOW = 0.4f

    fun isScribble(stroke: Stroke, density: Float): Boolean {
        val pts = stroke.points
        if (pts.size < 3) return false
        val step = STEP_DP * density
        val maxLeg = MAX_LEG_DP * density
        var total = 0f
        var prevX = pts[0].x
        var prevY = pts[0].y
        var sweepX = 0f
        var sweepY = 0f
        var haveSweep = false
        var legLen = 0f
        var reversals = 0
        val legs = ArrayList<Float>()
        for (i in 1 until pts.size) {
            val x = pts[i].x
            val y = pts[i].y
            val dx = x - prevX
            val dy = y - prevY
            val d = hypot(dx, dy)
            if (d < step) continue
            prevX = x
            prevY = y
            total += d
            val ux = dx / d
            val uy = dy / d
            if (!haveSweep) {
                sweepX = ux
                sweepY = uy
                legLen = d
                haveSweep = true
                continue
            }
            val cos = sweepX * ux + sweepY * uy
            val angle = Math.toDegrees(acos(max(-1f, min(1f, cos)).toDouble())).toFloat()
            if (angle >= REVERSAL_DEG) {
                // Turned back: the sweep just finished is one leg; the next one starts here.
                reversals++
                legs.add(legLen)
                if (legLen > maxLeg) return false
                sweepX = ux
                sweepY = uy
                legLen = d
            } else {
                legLen += d
                // A curving sweep rotates its direction slowly; a zigzag reverses it at once.
                val nx = sweepX * (1f - FOLLOW) + ux * FOLLOW
                val ny = sweepY * (1f - FOLLOW) + uy * FOLLOW
                val n = hypot(nx, ny)
                if (n > 0f) {
                    sweepX = nx / n
                    sweepY = ny / n
                }
            }
        }
        if (haveSweep) legs.add(legLen)
        if (reversals < MIN_REVERSALS) return false
        if (legs.any { it > maxLeg }) return false
        if (total < MIN_LENGTH_DP * density) return false
        return true
    }
}
