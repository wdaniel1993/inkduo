package io.github.wdaniel1993.inkduo.games.foldedmonster

import io.github.wdaniel1993.inkduo.core.ink.MaskGeometry

/**
 * The page is folded into three equal zones — head, body, legs — with folds at 1/3 and 2/3 of
 * the page height. A player draws only inside their own zone plus a small overlap at the folds
 * that bound it, so a line can be picked up on the other side of a fold.
 */
object MonsterGeometry {

    const val ZONES = MaskGeometry.ZONES

    /** How far a zone reaches past a fold: half the visible strip, so it never exceeds what is shown. */
    const val OVERLAP_FRACTION = MaskGeometry.FOLD_FRACTION / 2f

    /** A horizontal band of the page in pixels. */
    data class Band(val top: Float, val bottom: Float) {
        operator fun contains(y: Float): Boolean = y >= top && y <= bottom
    }

    /** Zone [index] (0 head, 1 body, 2 legs) of a page [height] px tall. */
    fun zone(index: Int, height: Float): Band {
        require(index in 0 until ZONES) { "zone $index does not exist" }
        return Band(height * index / ZONES, height * (index + 1) / ZONES)
    }

    /** The zone plus the overlap at the folds it touches: all the ink allowed while drawing [index]. */
    fun band(index: Int, height: Float): Band {
        val zone = zone(index, height)
        val overlap = height * OVERLAP_FRACTION
        return Band(
            if (index > 0) zone.top - overlap else zone.top,
            if (index < ZONES - 1) zone.bottom + overlap else zone.bottom,
        )
    }

    /**
     * The only strip the drawer of part [index] may see: the photo of the fold above it
     * (fold 1 for the body, fold 2 for the legs). The head has no fold above it, so it is null.
     */
    fun foldAbove(index: Int, height: Int): MaskGeometry.Strip? =
        if (index in 1 until ZONES) MaskGeometry.foldStrip(height, index, ZONES) else null
}
