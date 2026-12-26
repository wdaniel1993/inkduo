package io.github.wdaniel1993.inkduo.app

import android.graphics.Rect
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import kotlin.math.ceil
import kotlin.math.floor

/** The view-pixel rectangle a stroke covers, with [pad] px on every side (room for its width). */
fun Stroke.bounds(pad: Float): Rect? {
    if (points.isEmpty()) return null
    var left = points[0].x
    var right = left
    var top = points[0].y
    var bottom = top
    for (p in points) {
        left = minOf(left, p.x)
        right = maxOf(right, p.x)
        top = minOf(top, p.y)
        bottom = maxOf(bottom, p.y)
    }
    return Rect(
        floor(left - pad).toInt(),
        floor(top - pad).toInt(),
        ceil(right + pad).toInt(),
        ceil(bottom + pad).toInt(),
    )
}

/** This rectangle unioned with [other]; a null [other] changes nothing. */
fun Rect.unionWith(other: Rect?): Rect = if (other == null) this else Rect(this).apply { union(other) }

/** The same rectangle as a layout-free [Area] (what the flow and its tests use). */
fun Rect.toArea(): Area = Area(left.toFloat(), top.toFloat(), right.toFloat(), bottom.toFloat())

/** The view-pixel rect of an [Area]. */
fun Area.toRect(): Rect = Rect(left.toInt(), top.toInt(), right.toInt(), bottom.toInt())
