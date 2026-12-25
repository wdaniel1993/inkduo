package io.github.wdaniel1993.inkduo.core.ink

/**
 * Fold geometry for masked drawing (spec 4.3): the page is folded into three equal zones and
 * only a thin strip around the fold above the zone being drawn is shown.
 */
object MaskGeometry {

    /** Height of the visible strip around a fold, as a fraction of the page height (about 5%). */
    const val FOLD_FRACTION = 0.05f

    /** The page is folded into three equal zones: head, body, legs. */
    const val ZONES = 3

    data class Strip(val top: Int, val bottom: Int)

    /** Pixel row of the fold after zone [fold] (1-based: fold 1 at 1/3, fold 2 at 2/3). */
    fun foldRow(height: Int, fold: Int, zones: Int = ZONES): Int {
        if (height <= 0 || zones <= 0 || fold !in 1 until zones) return 0
        return (height * fold.toDouble() / zones + 0.5).toInt()
    }

    /** The visible band around the fold after zone [fold]: about 5% of the page height. */
    fun foldStrip(height: Int, fold: Int, zones: Int = ZONES): Strip {
        if (height <= 0 || zones <= 0 || fold !in 1 until zones) return Strip(0, 0)
        // Rounds to the nearest pixel: truncation lost a row on a 399 px page and left 2.6% at 39.
        val band = maxOf(1, (height * FOLD_FRACTION + 0.5f).toInt()).coerceAtMost(height)
        val top = (foldRow(height, fold, zones) - band / 2).coerceIn(0, height - band)
        return Strip(top, top + band)
    }
}
