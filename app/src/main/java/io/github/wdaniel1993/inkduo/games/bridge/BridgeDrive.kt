package io.github.wdaniel1993.inkduo.games.bridge

import io.github.wdaniel1993.inkduo.games.bridge.BridgeRules.Picture
import kotlin.math.floor

/**
 * The bridge test as one slow drive: the five known positions decide hold/break exactly as
 * before; between them the bending is interpolated. Everything is computed off the UI thread
 * before the first frame (see BridgeActivity.startDrive).
 */
object BridgeDrive {
    const val DURATION_MS = 5000L
    const val BREAK_PAUSE_MS = 250L
    const val FALL_MS = 1000L
    const val SPLASH_MS = 250L
    const val SMOOTH_FRAME_MS = 40L
    const val ONYX_FRAME_MS = 200L

    data class Plan(
        val kind: VehicleKind,
        val pictures: List<Picture>,
        val result: TestResult,
        val breakAt: Int,
        val failTimeMs: Long,
    )

    fun plan(state: BridgeState, kind: VehicleKind): Plan {
        val pictures = BridgeRules.pictures(state, kind)
        val result = BridgeRules.test(state, kind)
        val breakAt = breakIndex(result, pictures)
        val failTime = if (breakAt >= 0) ((breakAt / 4f) * DURATION_MS).toLong().coerceAtLeast(0L) else DURATION_MS
        return Plan(kind, pictures, result, breakAt, failTime)
    }

    /**
     * The picture a drive stops at: for a failure the first picture with a broken beam — the
     * same picture [BridgeRules.test] reports [TestResult.Failed] at (an earlier unstable picture
     * is only noted, the drive does not break there); for [TestResult.Unstable] the first
     * unstable picture; -1 for a pass.
     */
    fun breakIndex(result: TestResult, pictures: List<Picture>): Int = when (result) {
        is TestResult.Failed ->
            pictures.indexOfFirst { !it.unstable && it.broken.isNotEmpty() }.let { if (it < 0) pictures.lastIndex else it }
        TestResult.Unstable -> pictures.indexOfFirst { it.unstable }.coerceAtLeast(0)
        is TestResult.Passed -> -1
    }

    /** The bending at [fraction] (0..1 across the five known positions), linearly interpolated. */
    fun interpolate(pictures: List<Picture>, fraction: Float): Picture {
        if (pictures.isEmpty()) error("no pictures")
        val f = fraction.coerceIn(0f, 1f)
        val pos = f * (pictures.size - 1)
        val i = floor(pos.toDouble()).toInt().coerceIn(0, pictures.size - 1)
        if (i >= pictures.size - 1) return pictures.last().let { it.copy(broken = emptyList(), unstable = false) }
        val t = pos - i
        val a = pictures[i]
        val b = pictures[i + 1]
        fun lerp(x: Float, y: Float): Float = x + (y - x) * t
        val disp = a.displacement.mapIndexed { k, p ->
            val q = b.displacement.getOrElse(k) { p }
            Pt(lerp(p.x, q.x), lerp(p.y, q.y))
        }
        val util = a.utilisation.mapIndexed { k, u ->
            val v = b.utilisation.getOrElse(k) { u }
            u + (v - u) * t.toDouble()
        }
        val axles = a.axleXs.mapIndexed { k, x ->
            val y = b.axleXs.getOrElse(k) { x }
            lerp(x, y)
        }
        return a.copy(
            foxX = lerp(a.foxX, b.foxX),
            owlX = lerp(a.owlX, b.owlX),
            displacement = disp,
            utilisation = util,
            broken = emptyList(),
            unstable = false,
            axleXs = axles,
        )
    }
}
