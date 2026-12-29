package io.github.wdaniel1993.inkduo.games.bridge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/** Pinned all-three-star designs, hints and the one on-foot weight value. */
class BridgeStarTest {

    @Test
    fun everyBridgeHasAPinnedAllThreeStarDesign() {
        for (i in BridgeLevels.all.indices) {
            val design = BridgeSolutions.allStar(i)
            assertNotNull("bridge ${i + 1} has a pinned all-star design", design)
            var st = BridgeState(i)
            for (b in design!!) {
                val r = BridgeRules.tryAdd(st, b.a, b.b, b.material)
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
    fun theHintOffersWoodBeforeTheRopeThatNeedsIt() {
        val design = BridgeSolutions.allStar(1)!!
        val support = design.last { it.material == Material.WOOD && (it.a.y == -100f || it.b.y == -100f) }
        var st = BridgeState(1)
        for (b in design) {
            if (b == support || b.material != Material.WOOD) continue
            st = (BridgeRules.tryAdd(st, b.a, b.b, b.material) as AddResult.Ok).state
        }
        val hint = BridgeRules.hintPair(st)
        assertNotNull("a hint exists for the missing tower post", hint)
        assertEquals("the hint is the missing wood, not a rope in mid-air", support.a to support.b, hint)
        assertTrue("the hinted wood can be built", BridgeRules.hintPair(st) != null &&
            BridgeRules.tryAdd(st, hint!!.first, hint.second, Material.WOOD) is AddResult.Ok)
    }

    @Test
    fun followingTheHintsFromAnEmptyBoardBuildsEveryBridge() {
        for (i in BridgeLevels.all.indices) {
            val level = BridgeLevels.level(i)
            var st = BridgeState(i)
            val seen = HashSet<Pair<Pt, Pt>>()
            var steps = 0
            while (BridgeRules.test(st) !is TestResult.Passed) {
                steps++
                assertTrue("bridge ${i + 1}: hints stop before the bridge holds", steps <= 100)
                val hint = BridgeRules.hintPair(st)
                assertNotNull("bridge ${i + 1}: a hint exists at step $steps", hint)
                assertTrue("bridge ${i + 1}: hint $hint repeated at step $steps", seen.add(hint!!.first to hint.second))
                var built = false
                for (m in BridgeRules.materialsForLevel(i)) {
                    val pts = if (m == Material.WOOD) {
                        val dx = hint.second.x - hint.first.x
                        val dy = hint.second.y - hint.first.y
                        val len2 = dx * dx + dy * dy
                        BridgeRules.snapTargets(level).filter { p ->
                            val t = ((p.x - hint.first.x) * dx + (p.y - hint.first.y) * dy) / len2
                            if (t < -1e-3f || t > 1f + 1e-3f) return@filter false
                            val px = hint.first.x + t * dx
                            val py = hint.first.y + t * dy
                            hypot((p.x - px).toDouble(), (p.y - py).toDouble()) <= 0.75
                        }.sortedBy { p ->
                            ((p.x - hint.first.x) * dx + (p.y - hint.first.y) * dy) / len2
                        }.ifEmpty { listOf(hint.first, hint.second) }
                    } else {
                        listOf(hint.first, hint.second)
                    }
                    val r = BridgeRules.tryAddLine(st, pts, m)
                    if (r is AddResult.Ok) {
                        st = r.state
                        built = true
                        break
                    }
                }
                assertTrue("bridge ${i + 1}: hint $hint cannot be built", built)
            }
            assertTrue("bridge ${i + 1}: the followed hints build a holding bridge", BridgeRules.test(st) is TestResult.Passed)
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
            assertTrue("the hinted piece fits the empty board", BridgeRules.tryAdd(st, piece.a, piece.b, piece.material) is AddResult.Ok)
            // After placing the hinted piece the hint moves on to another missing piece.
            val placed = (BridgeRules.tryAdd(st, piece.a, piece.b, piece.material) as AddResult.Ok).state
            val next = BridgeRules.hintPair(placed)
            assertNotNull("a next hint exists", next)
            assertTrue("the hint does not repeat the placed piece", !(next!!.first == hint.first && next.second == hint.second))
        }
    }

    @Test
    fun aHintOnADifferentBrokenBridgeReinforcesTheBrokenSpot() {
        var st = BridgeState(0)
        val road = listOf(Triple(Pt(0f,0f), Pt(100f,0f), Material.WOOD), Triple(Pt(100f,0f), Pt(200f,0f), Material.WOOD), Triple(Pt(200f,0f), Pt(250f,0f), Material.WOOD))
        for ((a,b,m) in road) st = (BridgeRules.tryAdd(st, a, b, m) as AddResult.Ok).state
        val result = BridgeRules.test(st)
        assertTrue("plain road fails", result is TestResult.Failed)
        result as TestResult.Failed
        val hint = BridgeRules.hintPair(st, result.broken, result.weakest)
        assertNotNull("a hint for the broken bridge exists", hint)
        val brokenBeam = st.beams[result.broken.firstOrNull() ?: result.weakest]
        assertTrue("the hinted piece touches the broken beam's spot", hint!!.first == brokenBeam.a || hint.first == brokenBeam.b || hint.second == brokenBeam.a || hint.second == brokenBeam.b)
        val targets = BridgeRules.snapTargets(BridgeLevels.level(0))
        assertTrue("hint dot 1 exists", hint.first in targets)
        assertTrue("hint dot 2 exists", hint.second in targets)
        val legal = BridgeRules.materialsForLevel(0).any { m -> BridgeRules.tryAdd(st, hint.first, hint.second, m) is AddResult.Ok }
        assertTrue("the hinted piece is missing and fits", legal)
        assertTrue("the hinted piece is not already there", st.beams.none { it.a == hint.first && it.b == hint.second })
        assertTrue("the hinted piece does not lie on an existing piece", !BridgeRules.overlapsExisting(st, hint.first, hint.second))
    }

    @Test
    fun theBonusIsHeavierAndMostWinnersFailWithIt() {
        for (i in BridgeLevels.all.indices) {
            val lv = BridgeLevels.level(i)
            val bonus = lv.bonus!!
            val requiredW = Vehicles.of(lv.vehicle).weight
            val bonusW = Vehicles.of(bonus).weight
            assertTrue("bridge ${i + 1}: bonus ($bonusW) must be heavier than required ($requiredW)", bonusW > requiredW)
            val winners = BridgeSearch.winners(i, 4000)
            val fail = winners.count { BridgeRules.test(it, bonus) !is TestResult.Passed }
            assertTrue(
                "bridge ${i + 1}: at least half of ${winners.size} winners fail with the bonus (failing $fail)",
                fail * 2 >= winners.size,
            )
        }
    }


    @Test
    fun ropesTiedOnlyToFreeDotsDoNotStiffenTheRoad() {
        for (i in BridgeLevels.all.indices) {
            if (Material.ROPE !in BridgeRules.materialsForLevel(i)) continue
            val design = BridgeSolutions.allStar(i)!!
            var st = BridgeState(i)
            for (b in design) st = (BridgeRules.tryAdd(st, b.a, b.b, b.material) as AddResult.Ok).state
            val level = BridgeLevels.level(i)
            val original = st.beams.size
            val used = st.beams.flatMap { listOf(it.a, it.b) }.toSet()
            val anchors = BridgeRules.anchors(level).toSet()
            val free = BridgeRules.snapTargets(level).filter { it !in used && it !in anchors }
            val existing = st.beams.flatMap { listOf(it.a, it.b) }.distinct()
            val addedIndices = ArrayList<Int>()
            val freeSet = free.toMutableSet()
            for (f in free) {
                if (addedIndices.size >= 3) break
                val near = existing.filter { e ->
                    val len = hypot((e.x - f.x).toDouble(), (e.y - f.y).toDouble())
                    len <= BridgeRules.maxLength(Material.ROPE) && !(e == f) && e !in anchors
                }.sortedBy { e -> hypot((e.x - f.x).toDouble(), (e.y - f.y).toDouble()) }.firstOrNull() ?: continue
                if (f in anchors && near in anchors) continue
                val r = BridgeRules.tryAdd(st, f, near, Material.ROPE, enforceRopeSupport = false)
                if (r is AddResult.Ok) {
                    st = r.state
                    addedIndices.add(st.beams.size - 1)
                    freeSet.remove(f)
                }
            }
            assertTrue("bridge ${i + 1}: free-dot ropes were added (${addedIndices.size})", addedIndices.isNotEmpty())
            val kinds = listOf(level.vehicle) + listOfNotNull(level.bonus)
            val basePics = kinds.associateWith { BridgeRules.pictures(BridgeState(i, beams = design), it) }
            val withPics = kinds.associateWith { BridgeRules.pictures(st, it) }
            val taut = addedIndices.count { idx ->
                kinds.any { k -> withPics[k]!!.any { p -> !p.unstable && !p.slack.getOrElse(idx) { true } } }
            }
            assertTrue("bridge ${i + 1}: at least one added free-dot rope is taut in a picture", taut >= 1)
            for (kind in kinds) for (k in 0 until original) {
                val b = basePics[kind]!!.filter { !it.unstable }.maxOfOrNull { it.utilisation.getOrElse(k) { 0.0 } } ?: continue
                val a = withPics[kind]!!.filter { !it.unstable }.maxOfOrNull { it.utilisation.getOrElse(k) { 0.0 } } ?: continue
                val diff = kotlin.math.abs(a - b)
                assertTrue(
                    "bridge ${i + 1} $kind: free-dot rope changed beam ${k + 1} strain $b -> $a",
                    diff <= 0.01 * kotlin.math.abs(b) + 1e-9,
                )
            }
        }
    }

    @Test
    fun thePinnedDesignsOnBridgesFiveToSevenMatchTheDocumentedCostAndInkLeft() {
        // bridge -> (allStar pieces, allStar cost, allStar ink left); smallest -> (pieces, cost, ink left)
        val allStars = mapOf(
            4 to Triple(15, 832.3, 167.7),
            5 to Triple(14, 840.0, 160.0),
            6 to Triple(18, 1011.6, 388.4),
        )
        val smallests = mapOf(
            4 to Triple(8, 596.9, 403.1),
            5 to Triple(8, 573.8, 426.2),
            6 to Triple(8, 649.5, 750.5),
        )
        fun build(i: Int, design: List<Beam>): BridgeState {
            var st = BridgeState(i, turn = 0)
            for (b in design) st = (BridgeRules.tryAdd(st, b.a, b.b, b.material) as AddResult.Ok).state
            return st
        }
        for ((i, e) in allStars) {
            val st = build(i, BridgeSolutions.allStar(i)!!)
            assertEquals("bridge ${i + 1} all-star pieces", e.first, st.beams.size)
            assertEquals("bridge ${i + 1} all-star cost", e.second, BridgeRules.usedInk(st).toDouble(), 0.06)
            assertEquals("bridge ${i + 1} all-star ink left", e.third, BridgeRules.inkLeft(st).toDouble(), 0.06)
        }
        for ((i, e) in smallests) {
            val st = build(i, BridgeSolutions.smallest(i)!!)
            assertEquals("bridge ${i + 1} smallest pieces", e.first, st.beams.size)
            assertEquals("bridge ${i + 1} smallest cost", e.second, BridgeRules.usedInk(st).toDouble(), 0.06)
            assertEquals("bridge ${i + 1} smallest ink left", e.third, BridgeRules.inkLeft(st).toDouble(), 0.06)
        }
    }

    @Test
    fun theOnFootVehicleUsesOneWeightValue() {
        assertEquals("on-foot weight is 24", 24f, Vehicles.foot.weight, 0f)
        assertEquals("the two walking faces share 12 + 12 = 24", 12.0, BridgeRules.onFootHalfWeight(), 0.0)
        assertEquals(24.0, BridgeRules.onFootHalfWeight() * 2.0, 0.0)
        for (pic in BridgeRules.pictures(BridgeState(0))) {
            // Pictures solve with the same 24 split over the two walking faces; a pure load check
            // is covered by the pinned all-star design and the force tests, so just ensure the
            // pictures carry the two faces at the on-foot gap.
            assertEquals(VehicleKind.ON_FOOT, pic.vehicle)
            assertEquals(2, pic.axleXs.size)
        }
    }
}
