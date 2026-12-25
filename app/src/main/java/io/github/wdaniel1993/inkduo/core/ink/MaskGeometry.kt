package io.github.wdaniel1993.inkduo.core.ink

/**
 * The visible strip at the fold: a centred horizontal band of about 5% of the page height,
 * so a handover partner can continue lines without seeing the rest (spec section 4.3).
 */
object MaskGeometry {
    const val FOLD_FRACTION = 0.05f

    data class Strip(val top: Int, val bottom: Int)

    /** Pixel rows [top, bottom) of the strip inside a view of [height] pixels. */
    fun strip(height: Int): Strip {
        require(height > 0) { "height must be positive" }
        val band = maxOf(1, (height * FOLD_FRACTION).toInt())
        val top = (height - band) / 2
        return Strip(top, top + band)
    }
}
