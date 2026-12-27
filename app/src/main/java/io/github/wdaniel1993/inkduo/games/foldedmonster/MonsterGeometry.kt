package io.github.wdaniel1993.inkduo.games.foldedmonster

import io.github.wdaniel1993.inkduo.core.ink.MaskGeometry

/**
 * The page is folded into three equal zones — head, body, legs — with folds at 1/3 and 2/3 of
 * the page height. A player draws only inside their own zone plus a small overlap at the folds
 * that bound it, so a line can be picked up on the other side of a fold.
 */
object MonsterGeometry {

    const val ZONES = MaskGeometry.ZONES

    /** A horizontal band of the page in pixels. */
    data class Band(val top: Float, val bottom: Float) {
        operator fun contains(y: Float): Boolean = y >= top && y <= bottom
    }

    /** Zone [index] (0 head, 1 body, 2 legs) of a page [height] px tall. */
    fun zone(index: Int, height: Float): Band {
        require(index in 0 until ZONES) { "zone $index does not exist" }
        return Band(height * index / ZONES, height * (index + 1) / ZONES)
    }

    /**
     * The zones that get the thin fold outline around the board while [active] is the one being
     * drawn. On a narrow screen (a phone) all three zones are outlined so they visibly share the
     * full height; on a tablet only the active zone carries an outline.
     */
    fun outlinedZones(narrow: Boolean, active: Int): List<Int> =
        if (!narrow) emptyList() else (0 until ZONES).filter { it != active }

    /**
     * The zone plus the overlap at the folds it touches: all the ink allowed while drawing [index].
     * The overlap edges are the visible strip's own pixel rows, so allowed ink never reaches past
     * what the player sees (the strip is rounded to whole pixels by [MaskGeometry.foldStrip]).
     */
    fun band(index: Int, height: Float): Band {
        val zone = zone(index, height)
        val page = height.toInt()
        val top = if (index > 0) MaskGeometry.foldStrip(page, index, ZONES).top.toFloat() else zone.top
        val bottom = if (index < ZONES - 1) MaskGeometry.foldStrip(page, index + 1, ZONES).bottom.toFloat() else zone.bottom
        return Band(top, bottom)
    }

    /**
     * The only strip the drawer of part [index] may see: the photo of the fold above it
     * (fold 1 for the body, fold 2 for the legs). The head has no fold above it, so it is null.
     */
    fun foldAbove(index: Int, height: Int): MaskGeometry.Strip? =
        if (index in 1 until ZONES) MaskGeometry.foldStrip(height, index, ZONES) else null
}
