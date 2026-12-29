package io.github.wdaniel1993.inkduo.games.bridge

import kotlin.math.abs
import kotlin.math.hypot

/** A point in bridge units (world units, y grows downward into the gap; the road is y = 0). */
data class Pt(val x: Float, val y: Float)

/** A straight beam between node [a] and node [b]. */
data class Bar(val a: Int, val b: Int, val rope: Boolean = false)

/** A vertical point load on a bar at [along] from end a, in the bar's local +y (perpendicular). */
data class PointLoad(val along: Double, val py: Double)

/**
 * Plain-Kotlin 2D rigid-frame solver with the stiffness method: three values per joint
 * (x, y, rotation). Axial stiffness EA/L, shear 12EI/L³, bending 6EI/L² and 4EI/L. Anchors may
 * be pinned (rotation free) or fully fixed. Deterministic, no library, no Android.
 */
object Frame {

    data class Result(
        val d: DoubleArray,
        val endForces: List<DoubleArray>,
        val unstable: Boolean,
    ) {
        fun dx(node: Int) = d[3 * node]
        fun dy(node: Int) = d[3 * node + 1]
        fun rot(node: Int) = d[3 * node + 2]
    }

    /**
     * Solves the frame. [fixed] holds three flags per node (ux, uy, rotation). [uniform] is a
     * uniform global downward load per unit length on each bar (dead weight), [pointLoads] are
     * vertical point loads on bars. Returns displacements and local member end forces (the
     * forces the nodes apply to the member).
     */
    fun solve(
        points: List<Pt>,
        fixed: List<BooleanArray>,
        bars: List<Bar>,
        nodeLoads: List<DoubleArray>,
        uniform: List<Double>,
        pointLoads: List<List<PointLoad>>,
        ea: Double,
        ei: Double,
    ): Result {
        val n = points.size
        require(fixed.size == n && nodeLoads.size == n) { "one fixed mask and load per node" }
        require(uniform.size == bars.size && pointLoads.size == bars.size) { "one load set per bar" }
        // A node touched by no active bar is fixed; a node with only ropes has no rotational
        // stiffness, so its rotation is fixed too: rope points never make the solver singular.
        val touched = BooleanArray(n)
        val bendingNode = BooleanArray(n)
        for (bar in bars) {
            touched[bar.a] = true; touched[bar.b] = true
            if (!bar.rope) { bendingNode[bar.a] = true; bendingNode[bar.b] = true }
        }
        fun fixedDof(i: Int, c: Int): Boolean = fixed[i][c] || !touched[i] || (c == 2 && !bendingNode[i])
        val dof = IntArray(3 * n) { -1 }
        var free = 0
        for (i in 0 until n) for (c in 0 until 3) if (!fixedDof(i, c)) dof[3 * i + c] = free++
        val k = Array(free) { DoubleArray(free) }
        val f = DoubleArray(free)
        for (i in 0 until n) for (c in 0 until 3) {
            val idx = dof[3 * i + c]
            if (idx >= 0) f[idx] += nodeLoads[i][c]
        }
        // Points held only by ropes get a tiny stiffness in x and y (~1e-9 of EA): a point on a
        // single rope, or two ropes in a straight line, is no longer singular across the rope.
        // It is far below any real member stiffness, so the other forces do not change.
        val tiny = 1e-9 * ea
        for (i in 0 until n) {
            if (!touched[i] || bendingNode[i]) continue
            val ix = dof[3 * i]
            if (ix >= 0) k[ix][ix] += tiny
            val iy = dof[3 * i + 1]
            if (iy >= 0) k[iy][iy] += tiny
        }
        val geoms = ArrayList<DoubleArray>(bars.size)
        val eqs = ArrayList<DoubleArray>(bars.size)
        val locals = ArrayList<Array<DoubleArray>>(bars.size)
        for ((bi, bar) in bars.withIndex()) {
            require(bar.a in 0 until n && bar.b in 0 until n && bar.a != bar.b) { "bad bar $bar" }
            val pa = points[bar.a]
            val pb = points[bar.b]
            val dx = (pb.x - pa.x).toDouble()
            val dy = (pb.y - pa.y).toDouble()
            val len = hypot(dx, dy)
            require(len > 1e-6) { "zero-length beam ${bar.a}-${bar.b}" }
            val c = dx / len
            val s = dy / len
            val l2 = len * len
            val l3 = l2 * len
            val kl = if (bar.rope) {
                // Pinned bar without bending: axial stiffness only.
                arrayOf(
                    doubleArrayOf(ea / len, 0.0, 0.0, -ea / len, 0.0, 0.0),
                    doubleArrayOf(0.0, 0.0, 0.0, 0.0, 0.0, 0.0),
                    doubleArrayOf(0.0, 0.0, 0.0, 0.0, 0.0, 0.0),
                    doubleArrayOf(-ea / len, 0.0, 0.0, ea / len, 0.0, 0.0),
                    doubleArrayOf(0.0, 0.0, 0.0, 0.0, 0.0, 0.0),
                    doubleArrayOf(0.0, 0.0, 0.0, 0.0, 0.0, 0.0),
                )
            } else arrayOf(
                doubleArrayOf(ea / len, 0.0, 0.0, -ea / len, 0.0, 0.0),
                doubleArrayOf(0.0, 12 * ei / l3, 6 * ei / l2, 0.0, -12 * ei / l3, 6 * ei / l2),
                doubleArrayOf(0.0, 6 * ei / l2, 4 * ei / len, 0.0, -6 * ei / l2, 2 * ei / len),
                doubleArrayOf(-ea / len, 0.0, 0.0, ea / len, 0.0, 0.0),
                doubleArrayOf(0.0, -12 * ei / l3, -6 * ei / l2, 0.0, 12 * ei / l3, -6 * ei / l2),
                doubleArrayOf(0.0, 6 * ei / l2, 2 * ei / len, 0.0, -6 * ei / l2, 4 * ei / len),
            )
            val t = arrayOf(
                doubleArrayOf(c, s, 0.0, 0.0, 0.0, 0.0),
                doubleArrayOf(-s, c, 0.0, 0.0, 0.0, 0.0),
                doubleArrayOf(0.0, 0.0, 1.0, 0.0, 0.0, 0.0),
                doubleArrayOf(0.0, 0.0, 0.0, c, s, 0.0),
                doubleArrayOf(0.0, 0.0, 0.0, -s, c, 0.0),
                doubleArrayOf(0.0, 0.0, 0.0, 0.0, 0.0, 1.0),
            )
            // Equivalent nodal loads in local axes (forces applied to the nodes).
            val e = DoubleArray(6)
            val w = uniform[bi]
            if (w != 0.0) {
                val wx = w * s
                val wy = if (bar.rope) 0.0 else w * c
                e[0] += wx * len / 2.0
                e[3] += wx * len / 2.0
                if (!bar.rope) {
                    e[1] += wy * len / 2.0
                    e[2] += wy * l2 / 12.0
                    e[4] += wy * len / 2.0
                    e[5] += -wy * l2 / 12.0
                }
            }
            if (!bar.rope) for (pl in pointLoads[bi]) {
                val p = pl.py
                val a = pl.along.coerceIn(0.0, len)
                val b = len - a
                e[1] += p * b * b * (3 * a + b) / l3
                e[2] += p * a * b * b / l2
                e[4] += p * a * a * (a + 3 * b) / l3
                e[5] += -p * a * a * b / l2
            }
            val kg = Array(6) { i -> DoubleArray(6) { j ->
                var sum = 0.0
                for (p in 0 until 6) for (q in 0 until 6) sum += t[p][i] * kl[p][q] * t[q][j]
                sum
            } }
            val eg = DoubleArray(6) { i ->
                var sum = 0.0
                for (p in 0 until 6) sum += t[p][i] * e[p]
                sum
            }
            val map = intArrayOf(
                dof[3 * bar.a], dof[3 * bar.a + 1], dof[3 * bar.a + 2],
                dof[3 * bar.b], dof[3 * bar.b + 1], dof[3 * bar.b + 2],
            )
            for (i in 0 until 6) {
                if (map[i] < 0) continue
                f[map[i]] += eg[i]
                for (j in 0 until 6) {
                    if (map[j] < 0) continue
                    k[map[i]][map[j]] += kg[i][j]
                }
            }
            geoms.add(doubleArrayOf(c, s, len))
            eqs.add(e)
            locals.add(kl)
        }
        val d = DoubleArray(3 * n)
        if (free > 0) {
            val u = gauss(k, f) ?: return Result(d, List(bars.size) { DoubleArray(6) }, unstable = true)
            for (i in 0 until 3 * n) {
                val idx = dof[i]
                if (idx >= 0) d[i] = u[idx]
            }
        }
        val endForces = bars.indices.map { bi ->
            val g = geoms[bi]
            val c = g[0]
            val s = g[1]
            val bar = bars[bi]
            val ug = doubleArrayOf(
                d[3 * bar.a], d[3 * bar.a + 1], d[3 * bar.a + 2],
                d[3 * bar.b], d[3 * bar.b + 1], d[3 * bar.b + 2],
            )
            val ul = DoubleArray(6) { i ->
                var sum = 0.0
                for (j in 0 until 6) sum += localRow(i, c, s)[j] * ug[j]
                sum
            }
            val kl = locals[bi]
            val e = eqs[bi]
            DoubleArray(6) { i ->
                var sum = -e[i]
                for (j in 0 until 6) sum += kl[i][j] * ul[j]
                sum
            }
        }
        return Result(d, endForces, unstable = false)
    }

    private fun localRow(row: Int, c: Double, s: Double): DoubleArray = when (row) {
        0 -> doubleArrayOf(c, s, 0.0, 0.0, 0.0, 0.0)
        1 -> doubleArrayOf(-s, c, 0.0, 0.0, 0.0, 0.0)
        2 -> doubleArrayOf(0.0, 0.0, 1.0, 0.0, 0.0, 0.0)
        3 -> doubleArrayOf(0.0, 0.0, 0.0, c, s, 0.0)
        4 -> doubleArrayOf(0.0, 0.0, 0.0, -s, c, 0.0)
        else -> doubleArrayOf(0.0, 0.0, 0.0, 0.0, 0.0, 1.0)
    }

    /** Gaussian elimination with partial pivoting; null when the matrix is singular. */
    private fun gauss(a: Array<DoubleArray>, b: DoubleArray): DoubleArray? {
        val n = b.size
        val m = Array(n) { a[it].copyOf() }
        val rhs = b.copyOf()
        var scale = 0.0
        for (row in m) for (v in row) scale = maxOf(scale, abs(v))
        val eps = 1e-20 * maxOf(scale, 1.0)
        for (col in 0 until n) {
            var pivot = col
            for (row in col + 1 until n) if (abs(m[row][col]) > abs(m[pivot][col])) pivot = row
            if (abs(m[pivot][col]) <= eps) return null
            if (pivot != col) {
                val tmp = m[pivot]; m[pivot] = m[col]; m[col] = tmp
                val t = rhs[pivot]; rhs[pivot] = rhs[col]; rhs[col] = t
            }
            for (row in col + 1 until n) {
                val factor = m[row][col] / m[col][col]
                if (factor == 0.0) continue
                for (c in col until n) m[row][c] -= factor * m[col][c]
                rhs[row] -= factor * rhs[col]
            }
        }
        val x = DoubleArray(n)
        for (row in n - 1 downTo 0) {
            var sum = rhs[row]
            for (c in row + 1 until n) sum -= m[row][c] * x[c]
            x[row] = sum / m[row][row]
        }
        return x
    }
}
