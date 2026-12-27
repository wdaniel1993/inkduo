package io.github.wdaniel1993.inkduo.core.data

import io.github.wdaniel1993.inkduo.core.ink.InkPoint
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Together games' saved progress: round trip and refusal of broken files. */
class TogetherCodecTest {

    private fun line(vararg pts: Pair<Float, Float>) = Stroke(pts.map { (x, y) -> InkPoint(x, y, 1f) })

    @Test
    fun twoHalvesRoundTripsGroupsAndRefusesBrokenSnapshots() {
        val snapshot = TwoHalvesSnapshot(
            prompt = "a cat asleep in a teacup",
            phase = 1,
            groups = listOf(listOf(line(10f to 10f, 20f to 20f)), listOf(line(500f to 10f, 520f to 30f), line(510f to 40f, 520f to 60f))),
            foxGroups = 1,
            leftLayers = 1,
        )
        assertEquals(snapshot, TwoHalvesCodec.decode(TwoHalvesCodec.encode(snapshot)))
        assertTrue(TwoHalvesCodec.decode(TwoHalvesCodec.encode(snapshot)).layers.size == 3)
        assertTrue("phase out of range is refused", runCatching { TwoHalvesCodec.decode(TwoHalvesCodec.encode(snapshot.copy(phase = 2))) }.isFailure)
        assertTrue("foxGroups beyond the groups is refused", runCatching { TwoHalvesCodec.decode(TwoHalvesCodec.encode(snapshot.copy(foxGroups = 5))) }.isFailure)
        assertTrue("leftLayers beyond the layers is refused", runCatching { TwoHalvesCodec.decode(TwoHalvesCodec.encode(snapshot.copy(leftLayers = 9))) }.isFailure)
        assertTrue("a blank prompt is refused", runCatching { TwoHalvesCodec.decode(TwoHalvesCodec.encode(snapshot.copy(prompt = " "))) }.isFailure)
    }

    @Test
    fun oneLineEachRoundTripsAndRefusesTwelveLinesOrBlankPrompt() {
        val snapshot = OneLineSnapshot("a paper bird", listOf(line(1f to 1f, 2f to 2f), line(3f to 3f, 4f to 4f)))
        assertEquals(snapshot, OneLineEachCodec.decode(OneLineEachCodec.encode(snapshot)))
        val twelve = OneLineSnapshot("a paper bird", List(12) { line(1f to 1f, 2f to 2f) })
        assertEquals("twelve lines save (to ask for the name on reopening)", twelve, OneLineEachCodec.decode(OneLineEachCodec.encode(twelve)))
        val thirteen = OneLineSnapshot("a paper bird", List(13) { line(1f to 1f, 2f to 2f) })
        assertTrue("more than twelve lines is refused", runCatching { OneLineEachCodec.decode(OneLineEachCodec.encode(thirteen)) }.isFailure)
        assertTrue(runCatching { OneLineEachCodec.decode(OneLineEachCodec.encode(snapshot.copy(prompt = ""))) }.isFailure)
    }

    @Test
    fun blindPortraitRoundTripsBothSetsAndRefusesBadPhase() {
        val snapshot = PortraitSnapshot(1, listOf(line(1f to 1f, 2f to 2f)), listOf(line(3f to 3f, 4f to 4f), line(5f to 5f, 6f to 6f)))
        assertEquals(snapshot, BlindPortraitCodec.decode(BlindPortraitCodec.encode(snapshot)))
        assertTrue(runCatching { BlindPortraitCodec.decode(BlindPortraitCodec.encode(snapshot.copy(phase = 3))) }.isFailure)
    }
}
