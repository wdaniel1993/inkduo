package io.github.wdaniel1993.inkduo.games.bridge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pinned all-three-star designs, hints and the one on-foot weight value. */
class BridgeStarTest {

    @Test
    fun everyBridgeHasAPinnedAllThreeStarDesign() {
        for (i in BridgeLevels.all.indices) {
            val design = BridgeSolutions.allStar(i)
            assertNotNull("bridge ${i + 1} has a pinned all-star design", design)
            var st = BridgeState(i)
            for (b in design!!) {
                val r = BridgeRules.tryAdd(st, b.a, b.b, b.material, enforceHand = false)
                assertTrue("bridge ${i + 1} piece ${b.a}->${b.b} is legal: $r", r is AddResult.Ok)
                st = (r as AddResult.Ok).state
            }
            assertTrue("bridge ${i + 1}: road complete", BridgeRules.roadComplete(st))
            assertTrue("bridge ${i + 1}: main vehicle crosses", BridgeRules.test(st) is TestResult.Passed)
            assertTrue("bridge ${i + 1}: ink target reached", BridgeRules.inkStar(st))
            val bonus = BridgeLevels.level(i).bonus
            assertNotNull("bridge ${i + 1} has a bonus vehicle", bonus)
            assertTrue("bridge ${i + 1}: bonus ${bonus!!.name} crosses too", BridgeRules.test(st, bonus) is TestResult.Passed)
            assertTrue("bridge ${i + 1}: bonus differs from main", bonus != BridgeLevels.level(i).vehicle)
        }
    }

    @Test
    fun aHintMarksTwoDotsOfALegalPieceFromTheGoodDesign() {
        for (i in BridgeLevels.all.indices) {
            val st = BridgeState(i)
            val hint = BridgeRules.hintPair(st)
            assertNotNull("bridge ${i + 1}: a hint exists on the empty board", hint)
            val targets = BridgeRules.snapTargets(BridgeLevels.level(i))
            assertTrue("hint dot 1 is a dot", hint!!.first in targets)
            assertTrue("hint dot 2 is a dot", hint.second in targets)
            val design = BridgeSolutions.allStar(i)!!
            assertTrue("the hint is a piece of the pinned design", design.any { it.a == hint.first && it.b == hint.second })
            val piece = design.first { it.a == hint.first && it.b == hint.second }
            assertTrue("the hinted piece fits the empty board", BridgeRules.tryAdd(st, piece.a, piece.b, piece.material, enforceHand = false) is AddResult.Ok)
            // After placing the hinted piece the hint moves on to another missing piece.
            val placed = (BridgeRules.tryAdd(st, piece.a, piece.b, piece.material, enforceHand = false) as AddResult.Ok).state
            val next = BridgeRules.hintPair(placed)
            assertNotNull("a next hint exists", next)
            assertTrue("the hint does not repeat the placed piece", !(next!!.first == hint.first && next.second == hint.second))
        }
    }

    @Test
    fun theOnFootVehicleUsesOneWeightValue() {
        assertEquals("on-foot weight is 24", 24f, Vehicles.foot.weight, 0f)
        for (pic in BridgeRules.pictures(BridgeState(0))) {
            // Pictures solve with the same 24 split over the two walking faces; a pure load check
            // is covered by the pinned all-star design and the force tests, so just ensure the
            // pictures carry the two faces at the on-foot gap.
            assertEquals(VehicleKind.ON_FOOT, pic.vehicle)
            assertEquals(2, pic.axleXs.size)
        }
    }
}
