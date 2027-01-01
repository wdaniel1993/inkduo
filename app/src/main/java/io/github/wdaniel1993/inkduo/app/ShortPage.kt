package io.github.wdaniel1993.inkduo.app

/**
 * Short pages: a page that is only 600 x 800 dp tall — the base phone page, and the page every
 * window wider than tall is scaled to — leaves the Racetrack board too little room once the 3 x 3
 * pad and the Undo row take their 88 dp each. On such a page the pad rows and the Undo row go
 * lower: as low as that needs, down to [MIN_ROW_DP], so the board (and with it the track) keeps at
 * least [TRACK_SHARE] of the page height. Taller pages (a real phone, 376 x 844 dp) do not change
 * at all.
 */
object ShortPage {

    /** The board keeps at least this share of the page height on a short page. */
    const val TRACK_SHARE = 0.45f

    /** The normal button height; nothing changes above [PAGE_LIMIT_DP]. */
    const val ROW_DP = 88

    /** The lowest height a pad button or Undo may go down to on a short page. */
    const val MIN_ROW_DP = 56

    /** Pages shorter than this come out of the short-page saving; 800 is short, 900 is not. */
    const val PAGE_LIMIT_DP = 880f

    /** The page's own chrome on a short page: less paper above the header and below the rows. */
    const val MARGIN_TOP_DP = 16
    const val MARGIN_BOTTOM_DP = 8
    const val STATUS_DP = 56

    /** The gap between two pad rows on a short page; the normal pages keep their 8 dp. */
    const val PAD_GAP_DP = 4

    /** Room kept for the test-build timing label, which only test builds have. */
    const val TIMING_DP = 40f

    /** True when a page of [pageHeightDp] is short and its controls go lower. */
    fun isShort(pageHeightDp: Float): Boolean = pageHeightDp < PAGE_LIMIT_DP

    /**
     * The height of the pad rows and the Undo row: [ROW_DP] on a normal page, and on a short page
     * the tallest height that still leaves [TRACK_SHARE] of the page to the board, never below
     * [MIN_ROW_DP]. [chromeDp] is everything on the page that is not the board, the [rows] pad
     * rows and the Undo row: the page's margins, the header, the status line, the gap above the
     * Undo row and the timing label; [padGapDp] is the gap between two pad rows.
     */
    fun rowDp(pageHeightDp: Float, chromeDp: Float, rows: Int, padGapDp: Float): Int {
        if (!isShort(pageHeightDp)) return ROW_DP
        val free = pageHeightDp * (1f - TRACK_SHARE) - chromeDp - padGapDp * (rows - 1)
        return (free / (rows + 1)).toInt().coerceIn(MIN_ROW_DP, ROW_DP)
    }
}
