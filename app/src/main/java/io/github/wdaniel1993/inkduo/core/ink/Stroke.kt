package io.github.wdaniel1993.inkduo.core.ink

/** One pen sample in view pixels. [pressure] is the raw value reported by the input source. */
data class InkPoint(val x: Float, val y: Float, val pressure: Float)

/** One continuous pen-down .. pen-up stroke, kept exactly as drawn (spec rule 2). */
data class Stroke(val points: List<InkPoint>) {
    init {
        require(points.isNotEmpty()) { "a stroke needs at least one point" }
    }
}
