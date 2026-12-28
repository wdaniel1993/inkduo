package io.github.wdaniel1993.inkduo.games.bridge
import org.junit.Test
class BridgeStarProbeTest {
    @Test fun probe() {
        val kinds = listOf(VehicleKind.ON_FOOT, VehicleKind.BICYCLE, VehicleKind.CART, VehicleKind.BUS, VehicleKind.ELEPHANT)
        for (i in BridgeLevels.all.indices) {
            val s = BridgeSearch.stats(i)
            val winners = BridgeSearch.winners(i, 4000)
            val minPieces = winners.minOfOrNull { it.beams.size }
            println("L${i+1} ink=${BridgeLevels.level(i).ink} target=${BridgeLevels.level(i).inkTarget} passed=${s.passed} minPieces=$minPieces")
            val bonus = BridgeLevels.level(i).bonus!!
            val all = winners.filter { BridgeRules.test(it, bonus) is TestResult.Passed && BridgeSearch.inkStar(it) }
            val pick = all.minByOrNull { it.beams.size }
            println("  bonus=$bonus allStar=${all.size} pick=${pick?.beams?.joinToString(";") { b -> "${b.material.name[0]}(${b.a.x.toInt()},${b.a.y.toInt()})-(${b.b.x.toInt()},${b.b.y.toInt()})" }} inkLeft=${pick?.let { BridgeRules.inkLeft(it).toInt() }}")
        }
    }
}
