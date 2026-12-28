package io.github.wdaniel1993.inkduo.games.bridge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

/** Proofs over the seeded search and the exhaustive smaller-design enumeration. */
class BridgeProofTest {

    private val requiredPieces = listOf(4, 5, 8, 9)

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
                for (b in pin) s = (BridgeRules.tryAdd(s, b.a, b.b, b.material, enforceHand = false) as AddResult.Ok).state
                assertEquals("bridge ${i + 1}: pinned smallest design has ${requiredPieces[i]} pieces", requiredPieces[i], s.beams.size)
                assertTrue("bridge ${i + 1}: pinned smallest design crosses", BridgeRules.test(s) is TestResult.Passed)
            }
            if (i >= 1) {
                val lv = BridgeLevels.level(i)
                assertEquals("bridge ${i + 1}: wood alone never ink star", 0, st.woodOnly!!.inkStar)
                if (lv.towers) assertEquals("bridge ${i + 1}: wood alone never wins tower bridge", 0, st.woodOnly.passed)
                // Rope alone never wins, and a two-rope design exists from bridge 2 on.
                // Bridge 3 allows wood-only holders (never ink star), so a wood-heavy design with
                // one token rope is allowed there; tower and bridge 4 keep the two-rope rule.
                assertEquals("bridge ${i + 1}: rope alone never wins", 0, st.ropeOnly)
                assertTrue("bridge ${i + 1}: a two-rope winner exists", winners.any { w -> w.beams.count { it.material == Material.ROPE } >= 2 })
                if (lv.towers || i == 3) {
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
        val allWinners = BridgeLevels.all.indices.map { i ->
            val seeded = BridgeSearch.candidates(i).filter { BridgeRules.test(it) is TestResult.Passed }
            val pinned = BridgeSolutions.allStar(i)?.let { design ->
                var st = BridgeState(i)
                design.forEach { b -> st = (BridgeRules.tryAdd(st, b.a, b.b, b.material, enforceHand = false) as AddResult.Ok).state }
                st
            }
            if (pinned != null) seeded + pinned else seeded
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
                        val r = BridgeRules.tryAdd(st, b.a, b.b, b.material, enforceHand = false)
                        if (r !is AddResult.Ok) { valid = false; break }
                        st = r.state
                    }
                    if (!valid || !BridgeRules.roadComplete(st)) continue
                    assertFalse(
                        "seed-search winning design of bridge ${i + 1} also wins bridge ${j + 1}",
                        BridgeRules.test(st) is TestResult.Passed,
                    )
                }
            }
        }
    }

    @Test
    fun theTableIsStable() {
        // bridge -> (solutions, designs tried in search, share %, smallest pieces, ropes in smallest, wood holds, wood ink star, recipes)
        val expected = listOf(
            listOf(266, 4854, 5.5, 4, 0, true, true, "two diagonals below"),
            listOf(886, 8113, 10.9, 5, 2, false, false, "ropes from the towers"),
            listOf(234, 5953, 3.9, 10, 0, true, false, "wooden frame above"),
            listOf(12, 7778, 0.2, 13, 4, false, false, ""),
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
                assertEquals("bridge 3 ink-star winners", 49, st.inkStar)
                assertEquals("bridge 3 bonus failures", 227, winners.count { BridgeRules.test(it, BridgeLevels.level(i).bonus!!) !is TestResult.Passed })
            }
            if (i == 3) {
                assertEquals("bridge 4 ink-star winners", 2, st.inkStar)
                assertEquals("bridge 4 bonus failures", 10, winners.count { BridgeRules.test(it, BridgeLevels.level(i).bonus!!) !is TestResult.Passed })
            }
            println(
                "TABLE | ${i + 1} | ${st.passed} | $recipes | ${String.format(Locale.ROOT, "%.1f", share)}% | $woodHolds | $woodInkStar | $minPieces | $minRopes | ${st.complete}",
            )
        }
    }
}
