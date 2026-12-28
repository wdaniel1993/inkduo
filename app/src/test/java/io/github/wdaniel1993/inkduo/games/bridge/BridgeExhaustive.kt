package io.github.wdaniel1993.inkduo.games.bridge

/** Tries ALL designs up to [maxPieces] that have a closed road (connected through cliff anchors). */
object BridgeExhaustive {
    data class Result(val tried: Int, val wins: Int, val firstWin: Set<Beam>?)

    fun check(levelIndex: Int, maxPieces: Int, stopAtFirstWin: Boolean = false): Result {
        val level = BridgeLevels.level(levelIndex)
        val mats = BridgeSearch.available(levelIndex)
        val worldTargets = BridgeRules.snapTargets(level)
        val targets = worldTargets.distinct()
        // All individually legal pieces.
        val empty = BridgeState(levelIndex)
        val pieces = ArrayList<Beam>()
        for (i in targets.indices) for (j in i + 1 until targets.size) {
            val a = targets[i]; val b = targets[j]
            for (m in mats) {
                if (m == Material.ROPE && a.y == 0f && b.y == 0f) continue
                if (BridgeRules.sameCliffAnchors(level, a, b)) continue
                val r = BridgeRules.tryAdd(empty, a, b, m, enforceHand = false)
                if (r is AddResult.Ok) pieces.add(r.state.beams.last())
            }
        }
        val roadWood = pieces.filter { it.material == Material.WOOD && it.a.y == 0f && it.b.y == 0f }
        val supports = pieces.filter { !(it.material == Material.WOOD && it.a.y == 0f && it.b.y == 0f) }
        val anchors = BridgeRules.anchors(level).distinct()
        var tried = 0
        var wins = 0
        var first: Set<Beam>? = null

        fun roadComplete(set: Collection<Beam>): Boolean {
            val xs = set.filter { it.material == Material.WOOD && it.a.y == 0f && it.b.y == 0f }
                .flatMap { listOf(it.a.x, it.b.x) }.distinct().sorted()
            if (0f !in xs || level.gap !in xs) return false
            val parent = xs.indices.toMutableList()
            fun find(i: Int): Int { var x = i; while (parent[x] != x) { parent[x] = parent[parent[x]]; x = parent[x] }; return x }
            for (b in set) if (b.material == Material.WOOD && b.a.y == 0f && b.b.y == 0f) {
                val ia = xs.indexOf(b.a.x); val ib = xs.indexOf(b.b.x)
                if (ia >= 0 && ib >= 0) parent[find(ia)] = find(ib)
            }
            return find(0) == find(xs.indexOf(level.gap))
        }

        // Enumerate all subsets of road wood pieces (the exact set of road pieces in a design).
        val roadSets = ArrayList<Set<Beam>>()
        fun chooseRoad(start: Int, cur: LinkedHashSet<Beam>) {
            if (cur.isNotEmpty() && roadComplete(cur)) {
                roadSets.add(LinkedHashSet(cur))
                // More road beams can still be added to a complete set; keep enumerating.
            }
            if (cur.size >= maxPieces) return
            for (i in start until roadWood.size) {
                cur.add(roadWood[i]); chooseRoad(i + 1, cur); cur.remove(roadWood[i])
            }
        }
        chooseRoad(0, LinkedHashSet())

        fun testDesign(set: Set<Beam>) {
            tried++
            val st = BridgeState(levelIndex, beams = set.sortedWith(compareBy({ it.a.x }, { it.a.y }, { it.b.x }, { it.b.y }, { it.material.ordinal })), turn = 0)
            val r = BridgeRules.test(st)
            if (r is TestResult.Passed) {
                wins++
                if (first == null) first = set
            }
        }

        for (roadSet in roadSets) {
            val remaining = maxPieces - roadSet.size
            // BFS connected extensions attached to anchors or already used nodes.
            var frontier = setOf(roadSet)
            val seen = HashSet<Set<Beam>>(); seen.add(roadSet)
            testDesign(roadSet)
            if (stopAtFirstWin && wins > 0) return Result(tried, wins, first)
            for (step in 0 until remaining) {
                val next = LinkedHashSet<Set<Beam>>()
                for (state in frontier) {
                    val active = HashSet<Pt>(anchors)
                    val st = BridgeState(levelIndex, state.toList(), turn = 0)
                    for (sub in BridgeRules.subdivide(st, level)) { active.add(sub.a); active.add(sub.b) }
                    for (p in supports) {
                        if (p in state) continue
                        if (p.a !in active && p.b !in active) continue
                        val ns = LinkedHashSet(state); ns.add(p)
                        if (!seen.add(ns)) continue
                        next.add(ns)
                        testDesign(ns)
                        if (stopAtFirstWin && wins > 0) return Result(tried, wins, first)
                    }
                }
                frontier = next
                if (frontier.isEmpty()) break
            }
        }
        return Result(tried, wins, first)
    }
}
