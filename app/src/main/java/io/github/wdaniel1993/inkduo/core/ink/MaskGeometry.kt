package io.github.wdaniel1993.inkduo.core.ink

/**
 * The visible strip at the fold: a centred horizontal band of about 5% of the page height,
 * so a handover partner can continue lines without seeing the rest (spec section 4.3).
 */
object MaskGeometry {
    const val FOLD_FRACTION = 0.05f

    data class Strip(val top: Int, val bottom: Int)

    /** Pixel rows [top, bottom) of the strip inside a view of [height] pixels; empty for height <= 0. */
    fun strip(height: Int): Strip {
        if (height <= 0) return Strip(0, 0)
        // Rounds to the nearest pixel: truncation lost a row on a 399 px page and left 2.6% at 39.
        val band = maxOf(1, (height * FOLD_FRACTION + 0.5f).toInt()).coerceAtMost(height)
        val top = (height - band) / 2
        return Strip(top, top + band)
    }
}
