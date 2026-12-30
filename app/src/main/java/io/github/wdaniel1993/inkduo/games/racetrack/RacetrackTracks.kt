package io.github.wdaniel1993.inkduo.games.racetrack

import io.github.wdaniel1993.inkduo.core.game.Pt
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * The three ready tracks. Each is a closed loop in grid units with the road about four cells wide
 * (two cells either side of the centreline) and the start line on a straight at the top; a perfect
 * lap takes 16 to 22 moves on each.
 */
object RacetrackTracks {
    /** An oval, 17 moves for a perfect lap. */
    val oval: Track = ellipseTrack(cx = 10f, cy = 13f, rx = 7.5f, ry = 10f, count = 72, startNear = Pt(10f, 3f))

    /** A rounded rectangle, 18 moves for a perfect lap. */
    val circuit: Track = trackOf(
        roundedPolygon(listOf(Pt(3f, 3f), Pt(17f, 3f), Pt(17f, 23f), Pt(3f, 23f)), radius = 4f),
        startNear = Pt(10f, 3f),
    )

    /** A kidney shape with a dent on the right, 17 moves for a perfect lap. */
    val kidney: Track = trackOf(
        roundedPolygon(
            listOf(Pt(4f, 4f), Pt(14f, 4f), Pt(17f, 10f), Pt(11f, 14f), Pt(16f, 20f), Pt(8f, 22f), Pt(3f, 16f), Pt(6f, 10f)),
            radius = 3f,
        ),
        startNear = Pt(10f, 4f),
    )

    /** The three ready tracks, in the order the choice page offers them. */
    val ready: List<Track> = listOf(oval, circuit, kidney)

    /** The names the save file and the screen know the ready tracks by, in the same order. */
    val names: List<String> = listOf("oval", "circuit", "kidney")

    /** The ready track called [name], or null when the name is not one of the three. */
    fun named(name: String): Track? = names.indexOf(name).takeIf { it >= 0 }?.let { ready[it] }

    /** The name of [track] when it is one of the three ready tracks, else null (a drawn track). */
    fun nameOf(track: Track): String? = ready.indexOf(track).takeIf { it >= 0 }?.let { names[it] }

    private fun trackOf(pts: List<Pt>, startNear: Pt): Track {
        val start = pts.minByOrNull { hypot(it.x - startNear.x, it.y - startNear.y) } ?: error("empty loop")
        return Track(pts, start)
    }

    /** An ellipse with the first point at the top. */
    private fun ellipseTrack(cx: Float, cy: Float, rx: Float, ry: Float, count: Int, startNear: Pt): Track {
        val pts = (0 until count).map { i ->
            val a = Math.toRadians(-90.0 + 360.0 * i / count)
            Pt((cx + rx * cos(a)).toFloat(), (cy + ry * sin(a)).toFloat())
        }
        return trackOf(pts, startNear)
    }

    /**
     * A polygon whose corners are rounded with [radius]: each corner is a small quadratic curve
     * with the corner itself as its control point, and the straight parts are sampled every half cell.
     */
    private fun roundedPolygon(verts: List<Pt>, radius: Float, step: Float = 0.5f): List<Pt> {
        val n = verts.size
        fun unit(a: Pt, b: Pt): Pt {
            val dx = b.x - a.x
            val dy = b.y - a.y
            val len = hypot(dx, dy)
            return Pt(dx / len, dy / len)
        }
        val arcStart = List(n) { i ->
            val p0 = verts[(i - 1 + n) % n]
            val p1 = verts[i]
            val u0 = unit(p0, p1)
            Pt(p1.x - u0.x * radius, p1.y - u0.y * radius)
        }
        val arcEnd = List(n) { i ->
            val p1 = verts[i]
            val p2 = verts[(i + 1) % n]
            val u1 = unit(p1, p2)
            Pt(p1.x + u1.x * radius, p1.y + u1.y * radius)
        }
        val out = ArrayList<Pt>()
        for (i in 0 until n) {
            val p1 = verts[i]
            val a = arcStart[i]
            val b = arcEnd[i]
            for (k in 0..8) {
                val t = k / 8f
                val w = 1f - t
                out.add(Pt(w * w * a.x + 2f * w * t * p1.x + t * t * b.x, w * w * a.y + 2f * w * t * p1.y + t * t * b.y))
            }
            val c = arcStart[(i + 1) % n]
            val len = hypot(c.x - b.x, c.y - b.y)
            val parts = maxOf(1, (len / step).toInt())
            for (j in 1 until parts) {
                val t = j.toFloat() / parts
                out.add(Pt(b.x + (c.x - b.x) * t, b.y + (c.y - b.y) * t))
            }
        }
        return out.filterIndexed { i, p -> i == 0 || hypot(p.x - out[i - 1].x, p.y - out[i - 1].y) > 0.0001f }
    }
}
