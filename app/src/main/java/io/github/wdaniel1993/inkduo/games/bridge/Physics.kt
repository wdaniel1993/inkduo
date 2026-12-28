package io.github.wdaniel1993.inkduo.games.bridge

import kotlin.math.hypot

/** A point in bridge units (world units, y grows downward into the gap; the road is y = 0). */
data class Pt(val x: Float, val y: Float)

/** A straight beam between node [a] and node [b]. */
data class Bar(val a: Int, val b: Int)

/**
 * Plain-Kotlin static truss solved with the stiffness method: no library, no Android, fully
 * deterministic. Tension is positive, compression negative.
 */
object Truss {

    data class Result(
        val displacement: List<Pt>,
        val forces: List<Double>,
        val unstable: Boolean = false,
    )

    /**
     * Solves K u = f for the free degrees of freedom; fixed nodes have no degrees of freedom.
     * A singular (or near-singular) stiffness matrix means the frame is a mechanism: unstable.
     */
    fun solve(points: List<Pt>, fixed: List<Boolean>, bars: List<Bar>, loads: List<Pt>, ea: Double = 1000.0): Result {
        val n = points.size
        require(fixed.size == n && loads.size == n) { "one fixed flag and one load per node" }
        for (bar in bars) require(bar.a in 0 until n && bar.b in 0 until n && bar.a != bar.b) { "bad bar $bar" }
        val dof = IntArray(n) { -1 }
        var free = 0
        for (i in 0 until n) if (!fixed[i]) dof[i] = 2 * free++
        if (free == 0) return Result(List(n) { Pt(0f, 0f) }, List(bars.size) { 0.0 })
        val size = 2 * free
        val k = Array(size) { DoubleArray(size) }
        val f = DoubleArray(size)
        for (i in 0 until n) if (!fixed[i]) {
            f[dof[i]] += loads[i].x.toDouble()
            f[dof[i] + 1] += loads[i].y.toDouble()
        }
        val geoms = ArrayList<DoubleArray>(bars.size)
        for (bar in bars) {
            val pa = points[bar.a]
            val pb = points[bar.b]
            val dx = (pb.x - pa.x).toDouble()
            val dy = (pb.y - pa.y).toDouble()
            val len = hypot(dx, dy)
            require(len > 1e-6) { "zero-length beam ${bar.a}-${bar.b}" }
            val c = dx / len
            val s = dy / len
            geoms.add(doubleArrayOf(c, s, len))
            val kk = ea / len
            val dirs = DoubleArray(4) { index ->
                when (index) { 0 -> -c; 1 -> -s; 2 -> c; else -> s }
            }
            val map = intArrayOf(
                if (dof[bar.a] >= 0) dof[bar.a] else -1,
                if (dof[bar.a] >= 0) dof[bar.a] + 1 else -1,
                if (dof[bar.b] >= 0) dof[bar.b] else -1,
                if (dof[bar.b] >= 0) dof[bar.b] + 1 else -1,
            )
            for (i in 0 until 4) {
                if (map[i] < 0) continue
                for (j in 0 until 4) {
                    if (map[j] < 0) continue
                    k[map[i]][map[j]] += kk * dirs[i] * dirs[j]
                }
            }
        }
        val u = gauss(k, f) ?: return Result(List(n) { Pt(0f, 0f) }, List(bars.size) { 0.0 }, unstable = true)
        val disp = List(n) { i ->
            if (fixed[i]) Pt(0f, 0f) else Pt(u[dof[i]].toFloat(), u[dof[i] + 1].toFloat())
        }
        val forces = bars.mapIndexed { index, bar ->
            val g = geoms[index]
            val ua = if (dof[bar.a] >= 0) u[dof[bar.a]] else 0.0
            val va = if (dof[bar.a] >= 0) u[dof[bar.a] + 1] else 0.0
            val ub = if (dof[bar.b] >= 0) u[dof[bar.b]] else 0.0
            val vb = if (dof[bar.b] >= 0) u[dof[bar.b] + 1] else 0.0
            val strain = (ub - ua) * g[0] + (vb - va) * g[1]
            ea / g[2] * strain
        }
        return Result(disp, forces, unstable = false)
    }

    /** Gaussian elimination with partial pivoting; null when the matrix is singular. */
    private fun gauss(a: Array<DoubleArray>, b: DoubleArray): DoubleArray? {
        val n = b.size
        val m = Array(n) { a[it].copyOf() }
        val rhs = b.copyOf()
        var scale = 0.0
        for (row in m) for (v in row) scale = maxOf(scale, kotlin.math.abs(v))
        val eps = 1e-9 * maxOf(scale, 1.0)
        for (col in 0 until n) {
            var pivot = col
            for (row in col + 1 until n) if (kotlin.math.abs(m[row][col]) > kotlin.math.abs(m[pivot][col])) pivot = row
            if (kotlin.math.abs(m[pivot][col]) <= eps) return null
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
