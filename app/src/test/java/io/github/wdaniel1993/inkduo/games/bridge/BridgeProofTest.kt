package io.github.wdaniel1993.inkduo.games.bridge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Proofs over the seeded search: rope needed, wood-only limits, recipes, table. */
class BridgeProofTest {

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
    fun theRopeIsNeededOnEveryBridge() {
        for (i in BridgeLevels.all.indices) {
            val level = BridgeLevels.level(i)
            val hands = BridgeRules.materialsForLevel(i).toSet()
            val winners = BridgeSearch.winners(i, 300)
            assertTrue("bridge ${i + 1} has winners", winners.isNotEmpty())
            assertTrue("rope alone is never enough on bridge ${i + 1}", winners.none { st -> st.beams.all { it.material == Material.ROPE } })
            if (hands.size > 1) {
                val w = BridgeSearch.stats(i).woodOnly!!
                if (level.towers) {
                    assertEquals("bridge ${i + 1} has towers: wood alone never wins", 0, w.passed)
                } else {
                    assertTrue("bridge ${i + 1} has no towers: wood alone may hold at least once", w.passed > 0)
                    assertEquals("bridge ${i + 1} has no towers: wood alone never gets the ink star", 0, w.inkStar)
                    assertTrue("bridge ${i + 1} ink star is possible with rope", winners.any { st -> st.beams.any { it.material == Material.ROPE } && BridgeSearch.inkStar(st) })
                }
                assertTrue(
                    "bridge ${i + 1}: each player has at least two useful pieces",
                    winners.any { st ->
                        st.beams.count { it.material == Material.WOOD } >= 2 && st.beams.count { it.material == Material.ROPE } >= 2
                    },
                )
            } else {
                // Bridge 1 is wood for both players: each draws at least two wood pieces.
                assertTrue("bridge 1 has a winner with four wood pieces", winners.any { st -> st.beams.count { it.material == Material.WOOD } >= 4 })
                assertTrue("bridge 1 ink star possible", winners.any { BridgeSearch.inkStar(it) })
            }
        }
    }

    @Test
    fun theTableForTheFourBridgesIsStable() {
        val expected = listOf(
            Triple(222, 475, 46), Triple(74, 345, 21), Triple(247, 997, 24), Triple(94, 2905, 3),
        )
        for (i in BridgeLevels.all.indices) {
            val st = BridgeSearch.stats(i)
            val e = expected[i]
            assertEquals("bridge ${i + 1} solutions", e.first, st.passed)
            assertEquals("bridge ${i + 1} complete", e.second, st.complete)
            assertEquals("bridge ${i + 1} share %", e.third, st.passed * 100 / st.complete)
            val woodStats = BridgeSearch.stats(i).woodOnly
            val woodHolds = (woodStats?.passed ?: 0) > 0 || i == 0
            val woodInkStar = (woodStats?.inkStar ?: 0) > 0 || i == 0
            val recipes = BridgeSearch.Recipe.entries.filter { BridgeSearch.recipeWins(i, it) }.map { it.label }
            println("TABLE | ${i + 1} | ${st.passed} | $recipes | ${st.passed * 100 / st.complete}% | $woodHolds | $woodInkStar")
            when (i) {
                0 -> {
                    assertTrue(woodHolds); assertTrue("bridge 1 is wood for both", woodInkStar)
                    assertEquals(listOf("two diagonals below"), recipes)
                }
                1 -> {
                    assertFalse(woodHolds); assertFalse(woodInkStar)
                    assertEquals(0, woodStats!!.passed); assertEquals(23, woodStats.complete)
                    assertEquals(listOf("ropes from the towers"), recipes)
                }
                2 -> {
                    assertFalse(woodHolds); assertFalse(woodInkStar)
                    assertEquals(0, woodStats!!.passed); assertEquals(37, woodStats.complete)
                    assertEquals(listOf("ropes from the towers"), recipes)
                }
                3 -> {
                    assertTrue(woodHolds); assertFalse(woodInkStar)
                    assertEquals(4, woodStats!!.passed); assertEquals(0, woodStats.inkStar); assertEquals(1811, woodStats.complete)
                    assertTrue(recipes.isEmpty())
                }
            }
        }
    }
}
