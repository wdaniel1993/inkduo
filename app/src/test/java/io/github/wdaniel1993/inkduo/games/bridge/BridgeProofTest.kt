package io.github.wdaniel1993.inkduo.games.bridge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

/** Proofs over the seeded search and the exhaustive smaller-design enumeration. */
class BridgeProofTest {

    private val requiredPieces = listOf(4, 5, 8, 7, 8, 8, 8)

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
                if (i <= 3) {
                    assertEquals("bridge ${i + 1}: wood alone never ink star", 0, st.woodOnly!!.inkStar)
                } else {
                    // Softer rule for bridges 5-10: wood alone may get the ink star, but never all three,
                    // and no wood-only design may reach all three stars (stronger than the ink star alone).
                    val woodWinners = BridgeSearch.winners(i, 4000, setOf(Material.WOOD))
                    assertEquals(
                        "bridge ${i + 1}: no wood-only design gets all three stars",
                        0,
                        woodWinners.count { w ->
                            BridgeSearch.inkStar(w) && BridgeRules.test(w, lv.bonus!!) is TestResult.Passed
                        },
                    )
                }
                if (lv.towers) assertEquals("bridge ${i + 1}: wood alone never wins tower bridge", 0, st.woodOnly!!.passed)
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
        val expectedTried = listOf(3, 42)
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
        val allWinners = BridgeLevels.all.indices.map { i ->
            val seeded = if (i <= 3) {
                BridgeSearch.candidates(i).filter { BridgeRules.test(it) is TestResult.Passed }
            } else {
                emptyList()
            }
            val pinned = listOfNotNull(BridgeSolutions.allStar(i), BridgeSolutions.smallest(i)).map { design ->
                var st = BridgeState(i)
                design.forEach { b -> st = (BridgeRules.tryAdd(st, b.a, b.b, b.material) as AddResult.Ok).state }
                st
            }
            seeded + pinned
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
                        "seed-search winning design of bridge ${i + 1} also wins bridge ${j + 1}",
                        BridgeRules.test(st) is TestResult.Passed,
                    )
                }
            }
        }
        // The replay counts are pinned: a regression that silently refuses every replay must fail.
        // All other pairs have no legal, road-complete replay (different grid points, materials,
        // blocks or bridge length), so these 51 are the whole cross-bridge coverage.
        assertEquals("replays of bridge 1 winners on bridge 5", 50, testedZeroToFour)
        assertEquals("replays of bridge 1 winners on bridge 6", 1, testedZeroToFive)
        assertEquals("total cross-bridge replays actually tested", 51, tested)
    }

    @Test
    fun theTableIsStable() {
        // bridge -> (solutions, designs tried in search, share %, smallest pieces, ropes in smallest, wood holds, wood ink star, recipes)
        // Re-pinned after A+B: free building lists the materials as [WOOD, ROPE] for every level with
        // rope, and the seeded search now takes them in canonical Material order, so the two-hand
        // levels (bridge 3, 5, 7) draw a different seeded set. The rules behind the pins are unchanged.
        val expected = listOf(
            listOf(266, 4854, 5.5, 4, 0, true, true, "two diagonals below"),
            listOf(886, 8113, 10.9, 5, 2, false, false, "ropes from the towers"),
            listOf(217, 5910, 3.7, 10, 0, true, false, "wooden frame above"),
            listOf(17, 4070, 0.4, 8, 2, true, false, ""),
            listOf(214, 8135, 2.6, 12, 4, true, false, ""),
            listOf(369, 16240, 2.3, 13, 1, true, true, ""),
            listOf(95, 15188, 0.6, 13, 4, true, true, ""),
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
            if (i == 2) {
                assertEquals("bridge 3 wood-only holders", 24, st.woodOnly!!.passed)
                assertEquals("bridge 3 ink-star winners", 46, st.inkStar)
                assertEquals("bridge 3 bonus failures", 206, winners.count { BridgeRules.test(it, BridgeLevels.level(i).bonus!!) !is TestResult.Passed })
            }
            if (i == 3) {
                assertEquals("bridge 4 solutions", 17, st.passed)
                assertEquals("bridge 4 designs tried", 4070, st.complete)
                assertEquals("bridge 4 smallest search design", 8, minPieces)
                assertEquals("bridge 4 wood-only holds", 1, st.woodOnly!!.passed)
                assertEquals("bridge 4 ink-star winners", 2, st.inkStar)
                assertEquals("bridge 4 bonus failures", 10, winners.count { BridgeRules.test(it, BridgeLevels.level(i).bonus!!) !is TestResult.Passed })
            }
            if (i == 4) {
                assertEquals("bridge 5 wood-only holds", 2, st.woodOnly!!.passed)
                assertEquals("bridge 5 ink-star winners", 35, st.inkStar)
                assertEquals("bridge 5 bonus failures", 180, winners.count { BridgeRules.test(it, BridgeLevels.level(i).bonus!!) !is TestResult.Passed })
                assertEquals("bridge 5 unstable designs", 144, st.collapsed)
            }
            if (i == 5) {
                assertEquals("bridge 6 wood-only holds", 234, st.woodOnly!!.passed)
                assertEquals("bridge 6 wood-only ink-star holders", 4, st.woodOnly!!.inkStar)
                assertEquals("bridge 6 ink-star winners", 130, st.inkStar)
                assertEquals("bridge 6 bonus failures", 324, winners.count { BridgeRules.test(it, BridgeLevels.level(i).bonus!!) !is TestResult.Passed })
                assertEquals("bridge 6 unstable designs", 1345, st.collapsed)
            }
            if (i == 6) {
                assertEquals("bridge 7 wood-only holds", 2, st.woodOnly!!.passed)
                assertEquals("bridge 7 wood-only ink star", 1, st.woodOnly!!.inkStar)
                assertEquals("bridge 7 ink-star winners", 81, st.inkStar)
                assertEquals("bridge 7 bonus failures", 80, winners.count { BridgeRules.test(it, BridgeLevels.level(i).bonus!!) !is TestResult.Passed })
                assertEquals("bridge 7 unstable designs", 732, st.collapsed)
            }
            println(
                "TABLE | ${i + 1} | ${st.passed} | $recipes | ${String.format(Locale.ROOT, "%.1f", share)}% | $woodHolds | $woodInkStar | $minPieces | $minRopes | ${st.complete}",
            )
        }
    }

    @Test
    fun allWoodOnlyDesignsUpToSevenPiecesNeverWinTheInkStarOrAllThreeStars() {
        // Bridge 1 is wood for both players, so wood-only is the normal game there.
        // Bridges 2-4: wood alone never reaches the ink star. Bridges 5-10 (softer rule): wood alone
        // may reach the ink star but no wood-only design gets all three stars.
        val expectedTried = mapOf(1 to 4715, 2 to 504303, 3 to 504303, 4 to 151933, 5 to 1086662, 6 to 1767342)
        for (i in 1 until BridgeLevels.all.size) {
            val lv = BridgeLevels.level(i)
            val r = if (i <= 3) {
                BridgeExhaustive.check(i, 7, onlyWood = true, maxCost = lv.ink - lv.inkTarget)
            } else {
                BridgeExhaustive.check(i, 7, onlyWood = true, maxCost = lv.ink - lv.inkTarget, bonusVehicle = lv.bonus)
            }
            assertEquals("bridge ${i + 1}: wood-only designs tried (a broken walk would try fewer)", expectedTried[i], r.tried)
            if (i <= 3) {
                assertEquals("bridge ${i + 1}: no wood-only design up to 7 pieces reaches the ink star (first ${r.firstWin})", 0, r.wins)
            } else {
                assertEquals("bridge ${i + 1}: no wood-only design up to 7 pieces gets all three stars (first ${r.firstWin})", 0, r.wins)
            }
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
