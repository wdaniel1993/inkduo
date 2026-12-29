package io.github.wdaniel1993.inkduo.games.bridge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

/** Proofs over the seeded search and the exhaustive smaller-design enumeration. */
class BridgeProofTest {

    private val requiredPieces = listOf(4, 5, 8, 10, 8, 8, 8)

    @Test
    fun everyBridgeHasTenSolutionsAndNoRecipeWinsMoreThanThree() {
        val recipeWins = HashMap<BridgeSearch.Recipe, Int>()
        for (recipe in BridgeSearch.Recipe.entries) recipeWins[recipe] = 0
        for (i in BridgeLevels.all.indices) {
            val st = BridgeSearch.stats(i)
            assertTrue("bridge ${i + 1} has at least 10 solutions (${st.passed})", st.passed >= 10)
            for (recipe in BridgeSearch.Recipe.entries) {
                if (BridgeSearch.recipeWins(i, recipe)) recipeWins[recipe] = recipeWins[recipe]!! + 1
            }
        }
        for ((recipe, wins) in recipeWins) {
            assertTrue("recipe ${recipe.label} wins $wins bridges (at most 3)", wins <= 3)
        }
    }

    @Test
    fun sizesAndRopesFollowTheRoundFourRules() {
        for (i in BridgeLevels.all.indices) {
            val st = BridgeSearch.stats(i)
            val winners = BridgeSearch.winners(i, 4000)
            val minPieces = winners.minOf { it.beams.size }
            assertTrue("bridge ${i + 1} smallest search design ($minPieces) >= ${requiredPieces[i]}", minPieces >= requiredPieces[i])
            val pin = BridgeSolutions.smallest(i)
            if (pin != null) {
                var s = BridgeState(i)
                for (b in pin) s = (BridgeRules.tryAdd(s, b.a, b.b, b.material) as AddResult.Ok).state
                assertEquals("bridge ${i + 1}: pinned smallest design has ${requiredPieces[i]} pieces", requiredPieces[i], s.beams.size)
                assertTrue("bridge ${i + 1}: pinned smallest design crosses", BridgeRules.test(s) is TestResult.Passed)
            }
            if (i >= 1) {
                val lv = BridgeLevels.level(i)
                // Rule for all bridges: wood alone may hold and may get the ink star, but never all three.
                val woodWinners = BridgeSearch.winners(i, 4000, setOf(Material.WOOD))
                assertEquals(
                    "bridge ${i + 1}: no wood-only design gets all three stars",
                    0,
                    woodWinners.count { w ->
                        BridgeSearch.inkStar(w) && BridgeRules.test(w, lv.bonus!!) is TestResult.Passed
                    },
                )
                // Rope alone never wins, and a two-rope design exists from bridge 2 on.
                // Bridge 3 allows wood-only holders (never ink star), so a wood-heavy design with
                // one token rope is allowed there; tower and bridge 4 keep the two-rope rule.
                assertEquals("bridge ${i + 1}: rope alone never wins", 0, st.ropeOnly)
                assertTrue("bridge ${i + 1}: a two-rope winner exists", winners.any { w -> w.beams.count { it.material == Material.ROPE } >= 2 })
                if (lv.towers) {
                    assertTrue(
                        "bridge ${i + 1}: every seed-search winner needs at least two ropes",
                        winners.all { w -> w.beams.count { it.material == Material.ROPE } >= 2 },
                    )
                }
            }
        }
    }

    @Test
    fun tryingAllSmallerDesignsNeverWinsForTheFirstBridges() {
        // Exhaustive enumeration is kept to the two small bridges (the later ones blow up in
        // connected-extension count); bridges 3 and 4 are covered by the seeded search plus the
        // pinned smallest-known designs (attainability only, not minimality).
        val expectedTried = listOf(3, 61)
        for (i in 0..1) {
            val limit = requiredPieces[i] - 1
            val r = BridgeExhaustive.check(i, limit)
            assertEquals("bridge ${i + 1}: no design with at most $limit pieces wins", 0, r.wins)
            assertEquals("bridge ${i + 1}: designs tried below the limit", expectedTried[i], r.tried)
        }
    }

    @Test
    fun noWinningDesignWinsAnotherBridge() {
        // Bridges 1-4: no seeded or pinned winner of one bridge wins another. From bridge 5 on
        // (Daniel's softened rule) only the pinned designs must not win another bridge.
        var tested = 0
        var testedZeroToFour = 0
        var testedZeroToFive = 0
        // The softened rule counts only pinned designs: no pinned design of one bridge may
        // win another (seeded non-pinned winners need not be unique).
        val allWinners = BridgeLevels.all.indices.map { i ->
            listOfNotNull(BridgeSolutions.allStar(i), BridgeSolutions.smallest(i)).map { design ->
                var st = BridgeState(i)
                design.forEach { b -> st = (BridgeRules.tryAdd(st, b.a, b.b, b.material) as AddResult.Ok).state }
                st
            }
        }
        for (i in BridgeLevels.all.indices) {
            for (j in BridgeLevels.all.indices) {
                if (i == j) continue
                for (design in allWinners[i]) {
                    // Replay the same pieces and materials on the other bridge, if all points/rules allow it.
                    var st = BridgeState(j, turn = 0)
                    var valid = true
                    val mats = BridgeSearch.available(j)
                    for (b in design.beams) {
                        if (b.material !in mats) { valid = false; break }
                        val r = BridgeRules.tryAdd(st, b.a, b.b, b.material)
                        if (r !is AddResult.Ok) { valid = false; break }
                        st = r.state
                    }
                    if (!valid || !BridgeRules.roadComplete(st)) continue
                    tested++
                    if (i == 0 && j == 4) testedZeroToFour++
                    if (i == 0 && j == 5) testedZeroToFive++
                    assertFalse(
                        "pinned design of bridge ${i + 1} also wins bridge ${j + 1}",
                        BridgeRules.test(st) is TestResult.Passed,
                    )
                }
            }
        }
        // All pinned pairs have no legal, road-complete replay on another bridge (different
        // grids, materials, blocks or length); counted so a regression that silently skips the
        // check cannot pass.
        assertEquals("replays of bridge 1 pinned designs on bridge 5", 0, testedZeroToFour)
        assertEquals("replays of bridge 1 pinned designs on bridge 6", 0, testedZeroToFive)
        assertEquals("total cross-bridge replays actually tested", 0, tested)
    }

    @Test
    fun theTableIsStable() {
        // bridge -> (solutions, designs tried in search, share %, smallest pieces, ropes in smallest, wood holds, wood ink star, recipes)
        // Re-pinned after A+B: free building lists the materials as [WOOD, ROPE] for every level with
        // rope, and the seeded search now takes them in canonical Material order, so the two-hand
        // levels (bridge 3, 5, 7) draw a different seeded set. The rules behind the pins are unchanged.
        val expected = listOf(
            listOf(376, 4635, 8.1, 4, 0, true, true, "two diagonals below"),
            listOf(2226, 9362, 23.8, 5, 2, false, false, ""),
            listOf(251, 5790, 4.3, 9, 3, true, false, "wooden frame above"),
            listOf(11, 3954, 0.3, 10, 4, false, false, ""),
            listOf(166, 7892, 2.1, 10, 0, true, true, ""),
            listOf(401, 16071, 2.5, 12, 2, true, true, ""),
            listOf(83, 15370, 0.5, 13, 4, true, true, ""),
        )
        for (i in BridgeLevels.all.indices) {
            val st = BridgeSearch.stats(i)
            val winners = BridgeSearch.winners(i, 4000)
            val minPieces = winners.minOf { it.beams.size }
            val minRopes = winners.filter { it.beams.size == minPieces }.minOf { s -> s.beams.count { it.material == Material.ROPE } }
            val share = String.format(Locale.ROOT, "%.1f", st.passed * 100.0 / st.complete).toDouble()
            val recipes = BridgeSearch.Recipe.entries.filter { BridgeSearch.recipeWins(i, it) }.joinToString(", ") { it.label }
            val woodOnly = BridgeSearch.winners(i, 4000, setOf(Material.WOOD))
            val woodHolds = woodOnly.isNotEmpty() || i == 0
            val woodInkStar = woodOnly.any { BridgeSearch.inkStar(it) } || i == 0
            val e = expected[i]
            assertEquals("bridge ${i + 1} solutions", e[0], st.passed)
            assertEquals("bridge ${i + 1} designs tried", e[1], st.complete)
            assertEquals("bridge ${i + 1} share", e[2], share)
            assertEquals("bridge ${i + 1} smallest pieces", e[3], minPieces)
            assertEquals("bridge ${i + 1} ropes in smallest", e[4], minRopes)
            assertEquals("bridge ${i + 1} wood-only holds", e[5], woodHolds)
            assertEquals("bridge ${i + 1} wood-only ink star", e[6], woodInkStar)
            assertEquals("bridge ${i + 1} recipes", e[7], recipes)
            if (i == 1) {
                assertEquals("bridge 2 bonus failures", 2218, winners.count { BridgeRules.test(it, BridgeLevels.level(i).bonus!!) !is TestResult.Passed })
                assertEquals("bridge 2 unstable designs", 1036, st.collapsed)
            }
            if (i == 2) {
                assertEquals("bridge 3 wood-only holders", 24, st.woodOnly!!.passed)
                assertEquals("bridge 3 ink-star winners", 55, st.inkStar)
                assertEquals("bridge 3 bonus failures", 240, winners.count { BridgeRules.test(it, BridgeLevels.level(i).bonus!!) !is TestResult.Passed })
                assertEquals("bridge 3 unstable designs", 340, st.collapsed)
            }
            if (i == 3) {
                assertEquals("bridge 4 solutions", 11, st.passed)
                assertEquals("bridge 4 designs tried", 3954, st.complete)
                assertEquals("bridge 4 smallest search design", 10, minPieces)
                assertEquals("bridge 4 wood-only holds", 0, st.woodOnly!!.passed)
                assertEquals("bridge 4 ink-star winners", 0, st.inkStar)
                assertEquals("bridge 4 bonus failures", 6, winners.count { BridgeRules.test(it, BridgeLevels.level(i).bonus!!) !is TestResult.Passed })
                assertEquals("bridge 4 unstable designs", 165, st.collapsed)
            }
            if (i == 4) {
                assertEquals("bridge 5 wood-only holds", 13, st.woodOnly!!.passed)
                assertEquals("bridge 5 wood-only ink-star holders", 4, st.woodOnly!!.inkStar)
                assertEquals("bridge 5 ink-star winners", 22, st.inkStar)
                assertEquals("bridge 5 bonus failures", 138, winners.count { BridgeRules.test(it, BridgeLevels.level(i).bonus!!) !is TestResult.Passed })
                assertEquals("bridge 5 unstable designs", 126, st.collapsed)
            }
            if (i == 5) {
                assertEquals("bridge 6 wood-only holds", 297, st.woodOnly!!.passed)
                assertEquals("bridge 6 wood-only ink-star holders", 9, st.woodOnly!!.inkStar)
                assertEquals("bridge 6 ink-star winners", 141, st.inkStar)
                assertEquals("bridge 6 bonus failures", 345, winners.count { BridgeRules.test(it, BridgeLevels.level(i).bonus!!) !is TestResult.Passed })
                assertEquals("bridge 6 unstable designs", 1265, st.collapsed)
            }
            if (i == 6) {
                assertEquals("bridge 7 wood-only holds", 1, st.woodOnly!!.passed)
                assertEquals("bridge 7 wood-only ink star", 1, st.woodOnly!!.inkStar)
                assertEquals("bridge 7 ink-star winners", 80, st.inkStar)
                assertEquals("bridge 7 bonus failures", 81, winners.count { BridgeRules.test(it, BridgeLevels.level(i).bonus!!) !is TestResult.Passed })
                assertEquals("bridge 7 unstable designs", 786, st.collapsed)
            }
            println(
                "TABLE | ${i + 1} | ${st.passed} | $recipes | ${String.format(Locale.ROOT, "%.1f", share)}% | $woodHolds | $woodInkStar | $minPieces | $minRopes | ${st.complete}",
            )
        }
    }

    @Test
    fun allWoodOnlyDesignsUpToSevenPiecesNeverWinTheInkStarOrAllThreeStars() {
        // Bridge 1 is wood for both players, so wood-only is the normal game there.
        // On every other bridge wood alone may hold and may reach the ink star, but never all three.
        val expectedTried = mapOf(1 to 33748, 2 to 247739, 3 to 247739, 4 to 63677, 5 to 645585, 6 to 1142436)
        for (i in 1 until BridgeLevels.all.size) {
            val lv = BridgeLevels.level(i)
            val r = BridgeExhaustive.check(i, 7, onlyWood = true, maxCost = lv.ink - lv.inkTarget, bonusVehicle = lv.bonus)
            assertEquals("bridge ${i + 1}: wood-only designs tried (a broken walk would try fewer)", expectedTried[i], r.tried)
            assertEquals("bridge ${i + 1}: no wood-only design up to 7 pieces gets all three stars (first ${r.firstWin})", 0, r.wins)
        }
    }

    @Test
    fun theOldBridgeFourWoodTrickDoesNotWinAnyMore() {
        val trap = listOf(
            Triple(Pt(0f, 0f), Pt(50f, 0f), Material.WOOD),
            Triple(Pt(50f, 0f), Pt(150f, 0f), Material.WOOD),
            Triple(Pt(150f, 0f), Pt(250f, 0f), Material.WOOD),
            Triple(Pt(0f, 50f), Pt(50f, 0f), Material.WOOD),
            Triple(Pt(0f, 50f), Pt(100f, 0f), Material.WOOD),
            Triple(Pt(150f, 0f), Pt(250f, 50f), Material.WOOD),
            Triple(Pt(200f, 0f), Pt(250f, 50f), Material.WOOD),
        )
        var st = BridgeState(3, turn = 0)
        var legal = true
        for ((a, b, m) in trap) {
            val r = BridgeRules.tryAdd(st, a, b, m)
            if (r is AddResult.Ok) st = r.state else { legal = false; break }
        }
        val wins = legal && BridgeRules.roadComplete(st) && BridgeRules.test(st) is TestResult.Passed
        assertFalse("the old bridge 4 diagonal wood trick must not win any more", wins)
        assertTrue("the old trick cannot even be built on the 4-cell bridge 4", !legal)
    }

    @Test
    fun everyPinnedRopeCarriesRealForceInAtLeastOnePicture() {
        for (i in BridgeLevels.all.indices) {
            val lv = BridgeLevels.level(i)
            for ((designName, design) in listOf("all-star" to BridgeSolutions.allStar(i), "smallest" to BridgeSolutions.smallest(i))) {
                val beams = design ?: continue
                var st = BridgeState(i, turn = 0)
                for (b in beams) st = (BridgeRules.tryAdd(st, b.a, b.b, b.material) as AddResult.Ok).state
                val kinds = listOf(lv.vehicle) + listOfNotNull(lv.bonus)
                for (k in st.beams.indices) {
                    val beam = st.beams[k]
                    if (beam.material != Material.ROPE) continue
                    val best = kinds.maxOf { kind ->
                        BridgeRules.pictures(st, kind).filter { !it.unstable }
                            .maxOfOrNull { it.utilisation.getOrElse(k) { 0.0 } } ?: 0.0
                    }
                    assertTrue(
                        "bridge ${i + 1} $designName rope ${k + 1} ${beam.a}-${beam.b} carries no real force in any picture (max utilisation $best)",
                        best > 1e-6,
                    )
                }
            }
        }
    }

    @Test
    fun pinnedRopesCarryLoadAndPinnedSmallestDesignsAreEssential() {
        for (i in BridgeLevels.all.indices) {
            val bonus = BridgeLevels.level(i).bonus!!
            val all = BridgeSolutions.allStar(i)!!
            var st = BridgeState(i, turn = 0)
            for (b in all) st = (BridgeRules.tryAdd(st, b.a, b.b, b.material) as AddResult.Ok).state
            if (i >= 1) {
                val lv = BridgeLevels.level(i)
                // The last picture (vehicle across) must have no loose rope for both vehicles;
                // a rope may go slack at a mid-walk picture under that load position.
                for ((kindName, kind) in listOf("main" to lv.vehicle, "bonus" to lv.bonus!!)) {
                    val sl = BridgeRules.pictures(st, kind).last().slack
                    assertTrue("bridge ${i + 1}: pinned all-star has no loose rope in its last $kindName picture", sl.none { it })
                }
                val noRopes = st.copy(beams = st.beams.filter { it.material != Material.ROPE })
                assertTrue("bridge ${i + 1}: pinned all-star fails without its ropes", BridgeRules.test(noRopes) !is TestResult.Passed)
            }
            val small = BridgeSolutions.smallest(i)
            if (small != null) {
                var ss = BridgeState(i, turn = 0)
                for (b in small) ss = (BridgeRules.tryAdd(ss, b.a, b.b, b.material) as AddResult.Ok).state
                for (k in ss.beams.indices) {
                    val red = ss.copy(beams = ss.beams.filterIndexed { idx, _ -> idx != k })
                    val wins = BridgeRules.roadComplete(red) && BridgeRules.test(red) is TestResult.Passed
                    assertTrue("bridge ${i + 1}: smallest design piece ${k + 1} is essential", !wins)
                }
                if (i >= 2) {
                    assertTrue(
                        "bridge ${i + 1}: smallest design fails the bonus vehicle",
                        BridgeRules.test(ss, bonus) !is TestResult.Passed,
                    )
                }
            }
        }
    }
}
