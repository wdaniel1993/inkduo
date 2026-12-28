package io.github.wdaniel1993.inkduo.games.bridge

import io.github.wdaniel1993.inkduo.core.data.parseJson
import io.github.wdaniel1993.inkduo.core.data.stringify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The bridge session format and the view geometry, both pure Kotlin. */
class BridgeCodecTest {

    @Test
    fun theSessionRoundTripsLevelAndBeams() {
        val state = BridgeState(
            level = 1,
            beams = listOf(
                Beam.of(Pt(0f, 0f), Pt(100f, 0f)),
                Beam.of(Pt(100f, 0f), Pt(200f, 0f)),
                Beam.of(Pt(0f, 50f), Pt(100f, 0f)),
            ),
        )
        val json = BridgeCodec.encode(state).stringify()
        val back = BridgeCodec.decode(parseJson(json))
        assertEquals(state, back)
        assertEquals("bridgeBuilders", BridgeCodec.gameId)
    }

    @Test
    fun aBrokenBridgeFileIsRefused() {
        // A level that does not exist.
        assertNull(runCatching { BridgeCodec.decode(parseJson("""{"level":9,"beams":[]}""")) }.getOrNull())
        // A beam whose end is not a dot on the grid.
        assertNull(runCatching { BridgeCodec.decode(parseJson("""{"level":0,"beams":[[7,3,100,0]]}""")) }.getOrNull())
        // The same beam twice.
        assertNull(
            runCatching {
                BridgeCodec.decode(parseJson("""{"level":0,"beams":[[0,0,100,0],[100,0,0,0]]}"""))
            }.getOrNull(),
        )
        // A beam without two ends.
        assertNull(runCatching { BridgeCodec.decode(parseJson("""{"level":0,"beams":[[0,0,100]]}""")) }.getOrNull())
    }

    @Test
    fun geometryFitsTheLevelIntoTheViewAndMapsBothWays() {
        for (index in BridgeLevels.all.indices) {
            val level = BridgeLevels.level(index)
            for ((w, h) in listOf(1000f to 700f, 600f to 900f, 1600f to 1400f)) {
                val geo = BridgeGeometry(level, w, h)
                val left = geo.toView(Pt(0f, 0f))
                val right = geo.toView(Pt(level.gap, 0f))
                val bottom = geo.toView(Pt(0f, level.depth))
                assertTrue("level $index fits $w x $h", left.x >= 0f && right.x <= w && left.y >= 0f && bottom.y <= h)
                assertTrue("the road is horizontal", left.y == right.y)
                assertTrue("the gap is drawn left to right", right.x > left.x)
                assertTrue("the valley goes downward", bottom.y > left.y)
                // Every dot on the grid comes back from the view exactly.
                for (p in BridgeRules.snapTargets(level)) {
                    val v = geo.toView(p)
                    val back = geo.toWorld(v.x, v.y)
                    assertEquals("x round trip of $p", p.x, back.x, 1e-3f)
                    assertEquals("y round trip of $p", p.y, back.y, 1e-3f)
                }
            }
        }
    }

    @Test
    fun geometryKeepsOneScaleForBothAxes() {
        val level = BridgeLevels.level(1)
        val geo = BridgeGeometry(level, 1200f, 700f)
        val a = geo.toView(Pt(0f, 0f))
        val b = geo.toView(Pt(100f, 0f))
        val c = geo.toView(Pt(0f, 50f))
        assertEquals("100 across", 100f * geo.scale, b.x - a.x, 1e-3f)
        assertEquals("50 down", 50f * geo.scale, c.y - a.y, 1e-3f)
    }
}
