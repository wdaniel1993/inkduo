package io.github.wdaniel1993.inkduo.app

import io.github.wdaniel1993.inkduo.games.bridge.BridgeGeometry
import io.github.wdaniel1993.inkduo.games.bridge.BridgeLevels
import io.github.wdaniel1993.inkduo.games.bridge.VehicleKind
import io.github.wdaniel1993.inkduo.games.bridge.Vehicles
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The vehicle that must cross stands on the left cliff before building; it is centred on the
 * cliff body and shrunk only when it is wider than that cliff, so it is never cut off by the
 * board edge (the long bus was clipped at 992 dp and cut in half at 360 dp).
 */
class BridgeVehiclePreviewTest {

    private val density = 1.875f
    private val widthsDp = listOf(360f, 376f, 600f, 750f, 992f)

    @Test
    fun vehiclePreviewFitsInsideTheLeftCliffOnEveryBoardWidth() {
        for (i in BridgeLevels.all.indices) {
            val level = BridgeLevels.level(i)
            if (level.vehicle == VehicleKind.ON_FOOT) continue
            val vehicle = Vehicles.of(level.vehicle)
            for (dp in widthsDp) {
                // The board is the page width less the 48 dp margins on both sides.
                val boardW = (dp - 96f) * density
                val geo = BridgeGeometry(level, boardW, (dp * 1.4f) * density)
                val (l, r) = BridgePainter.previewExtent(geo, vehicle, density)
                assertTrue(
                    "bridge ${i + 1} ${level.vehicle} at ${dp}dp: left $l < board edge ${geo.originX}",
                    l >= geo.originX - 0.01f,
                )
                assertTrue(
                    "bridge ${i + 1} ${level.vehicle} at ${dp}dp: right $r passes the cliff face ${geo.viewX(0f)}",
                    r <= geo.viewX(0f) + 0.01f,
                )
            }
        }
    }

    @Test
    fun aShortVehicleIsNotShrunk() {
        val geo = BridgeGeometry(BridgeLevels.level(1), 896f * density, 1200f * density)
        val pv = BridgePainter.preBuildPreview(geo, Vehicles.of(VehicleKind.BICYCLE), density)
        assertTrue("the bicycle fits: no shrink (${pv.scaleK})", pv.scaleK == 1f)
    }
}
