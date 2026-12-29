package io.github.wdaniel1993.inkduo.games.bridge

/**
 * Fits a level's world box into a view rectangle with one scale for both axes. World x runs
 * across the gap: the left cliff face is x = 0, the right cliff face is x = gap. World y runs
 * downward: the road is y = 0 and the valley lies below it. The box leaves room for the cliff
 * bodies on both sides, a little sky above the road and the valley floor below the depth.
 */
class BridgeGeometry(val level: BridgeLevel, val width: Float, val height: Float) {

    /** Space above the road: sky or the rows of dots and towers of the level. */
    val topUnits: Float = maxOf(TOP, level.above + 14f)
    val boxWidth: Float get() = level.gap + 2f * CLIFF
    val boxHeight: Float get() = level.depth + topUnits + BOTTOM
    val scale: Float = minOf(width / boxWidth, height / boxHeight)
    val originX: Float = (width - boxWidth * scale) / 2f
    // Tall screens have vertical slack: put the bridge near the top instead of a big empty sky.
    val originY: Float = (height - boxHeight * scale) * 0.08f

    /** World point to view pixels. */
    fun toView(p: Pt): Pt = Pt(originX + (p.x + CLIFF) * scale, originY + (p.y + topUnits) * scale)

    fun viewX(x: Float): Float = originX + (x + CLIFF) * scale
    fun viewY(y: Float): Float = originY + (y + topUnits) * scale

    /** View pixels back to world units (the pen stroke's ends are snapped after this). */
    fun toWorld(x: Float, y: Float): Pt = Pt((x - originX) / scale - CLIFF, (y - originY) / scale - topUnits)

    companion object {
        /** Cliff body drawn on each side of the gap, in world units. */
        const val CLIFF = 48f
        /** Space above the road and below the valley floor, in world units. */
        const val TOP = 28f
        const val BOTTOM = 12f
    }
}
