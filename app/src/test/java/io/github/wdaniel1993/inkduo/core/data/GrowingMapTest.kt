package io.github.wdaniel1993.inkduo.core.data

import io.github.wdaniel1993.inkduo.core.game.InkStyle
import io.github.wdaniel1993.inkduo.core.ink.InkPoint
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.Random

class GrowingMapTest {

    private fun line(vararg xy: Float, pressure: Float = 0.5f): List<Stroke> =
        listOf(Stroke(xy.toList().chunked(2).map { InkPoint(it[0], it[1], pressure) }))

    private fun box(x0: Float, y0: Float, x1: Float, y1: Float): List<Stroke> =
        listOf(
            Stroke(
                listOf(
                    InkPoint(x0, y0, 0.5f), InkPoint(x1, y0, 0.5f), InkPoint(x1, y1, 0.5f),
                    InkPoint(x0, y1, 0.5f), InkPoint(x0, y0, 0.5f),
                ),
            ),
        )

    private fun snapshot(vararg places: MapPlace, step: MapStep = MapStep.NAMING, target: Int = 8): GrowingMapSnapshot =
        GrowingMapSnapshot(
            coast = box(40f, 40f, 960f, 1340f),
            places = places.toList(),
            step = step,
            target = target,
            width = 1000f,
            height = 1400f,
        )

    private fun place(strokes: List<Stroke>, rumour: List<Stroke> = emptyList(), prompt: String = "") =
        MapPlace(prompt = prompt, strokes = strokes, rumour = rumour)

    // ---------- prompts ----------

    @Test
    fun fortyPromptsInBothLanguages() {
        assertTrue("English prompts: ${GrowingMapPrompts.allEn.size}", GrowingMapPrompts.allEn.size >= 40)
        assertTrue("German prompts: ${GrowingMapPrompts.allDe.size}", GrowingMapPrompts.allDe.size >= 40)
        for (list in listOf(GrowingMapPrompts.allEn, GrowingMapPrompts.allDe)) {
            assertTrue(list.all { it.isNotBlank() })
            assertEquals("every prompt is different", list.size, list.toSet().size)
        }
        assertTrue("the German list is really German", GrowingMapPrompts.allDe.none { it in GrowingMapPrompts.allEn })
    }

    @Test
    fun oneAvoidsTheUsedPrompts() {
        val used = GrowingMapPrompts.allEn.dropLast(1).toSet()
        val last = GrowingMapPrompts.allEn.last()
        repeat(50) { assertEquals(last, GrowingMapPrompts.one(Random(it.toLong()), "en", used)) }
        // When every prompt is used the whole list is open again.
        repeat(20) { assertTrue(GrowingMapPrompts.one(Random(it.toLong()), "de", GrowingMapPrompts.allDe.toSet()) in GrowingMapPrompts.allDe) }
    }

    // ---------- rules ----------

    @Test
    fun aTurnDrawsAPlaceThenWritesItsRumour() {
        var s = GrowingMapRules.newMap(1000f, 1400f)
        assertEquals(MapStep.COAST, s.step)
        assertEquals(0, GrowingMapRules.playerToMove(s))
        assertEquals(-1, GrowingMapRules.placeInPlay(s))

        s = GrowingMapRules.startPlace(s.copy(coast = box(0f, 0f, 100f, 100f)), "A harbour")
        assertEquals(MapStep.PLACE, s.step)
        assertEquals(1, s.places.size)
        assertEquals("A harbour", s.places[0].prompt)

        s = GrowingMapRules.toRumour(s)
        assertEquals(MapStep.RUMOUR, s.step)
        assertEquals(0, GrowingMapRules.placeInPlay(s))

        s = GrowingMapRules.afterRumour(s)
        assertEquals(MapStep.PLACE, s.step)
        assertEquals(2, s.places.size)
        assertEquals("the second place is Owl's", 1, GrowingMapRules.playerToMove(s))
    }

    @Test
    fun playersTakeTurnsOverThePlaces() {
        assertEquals(0, GrowingMapRules.player(0))
        assertEquals(1, GrowingMapRules.player(1))
        assertEquals(0, GrowingMapRules.player(2))
        assertEquals(1, GrowingMapRules.player(7))
        assertEquals(0, GrowingMapRules.player(8))
    }

    @Test
    fun eightPlacesThenTheMapIsNamed() {
        var s = GrowingMapRules.startPlace(GrowingMapRules.newMap(1000f, 1400f))
        repeat(GrowingMapRules.FIRST_ROUND) { i ->
            val index = s.places.size - 1
            s = s.copy(places = s.places.dropLast(1) + s.places.last().copy(strokes = box(100f + i * 10f, 100f, 200f, 200f), rumour = line(10f, 10f, 40f, 10f)))
            s = GrowingMapRules.toRumour(s)
            assertFalse("place $index is not the end yet", GrowingMapRules.needsName(s))
            s = GrowingMapRules.afterRumour(s)
        }
        assertEquals(GrowingMapRules.FIRST_ROUND, s.places.size)
        assertEquals(MapStep.NAMING, s.step)
        assertTrue("a new map is named after eight places", GrowingMapRules.needsName(s))
    }

    @Test
    fun growingAddsFourPlacesAtATimeUpToSixteen() {
        val eight = snapshot(*(0 until 8).map { i -> place(box(100f + i * 10f, 100f, 200f, 200f), rumour = line(10f, 10f, 40f, 10f)) }.toTypedArray())
        var s = GrowingMapRules.grow(eight)
        assertEquals(MapStep.PLACE, s.step)
        assertEquals(12, s.target)
        assertEquals(9, s.places.size)
        assertEquals("place 9 is Fox's again", 0, GrowingMapRules.playerToMove(s))
        s = s.copy(places = s.places.dropLast(1) + s.places.last().copy(strokes = box(1f, 1f, 9f, 9f), rumour = line(1f, 1f, 5f, 5f)))
        s = GrowingMapRules.toRumour(s)
        s = GrowingMapRules.afterRumour(s)
        assertEquals(10, s.places.size)

        val twelve = twelvePlaces()
        val grown = GrowingMapRules.grow(twelve)
        assertEquals(16, grown.target)
        assertEquals(13, grown.places.size)
        // A growing map keeps its name: the naming step of 12 or 16 does not ask again.
        assertFalse(GrowingMapRules.needsName(twelve.copy(step = MapStep.NAMING, target = 12)))
        // Sixteen places is the end of the line.
        val sixteen = twelve.copy(places = twelve.places + (0 until 4).map { place(box(1f, 1f, 9f, 9f), rumour = line(1f, 1f, 5f, 5f)) }, target = 16)
        try {
            GrowingMapRules.grow(sixteen)
            fail("a 16-place map cannot grow further")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message!!.contains("16"))
        }
    }

    private fun twelvePlaces(): GrowingMapSnapshot {
        val places = (0 until 12).map { i -> place(box(100f + i * 10f, 100f, 200f, 200f), rumour = line(10f, 10f, 40f, 10f)) }
        return snapshot(*places.toTypedArray(), target = 12)
    }

    @Test
    fun thePlaceBeingDrawnCarriesNoNumberYet() {
        val first = place(box(100f, 100f, 200f, 200f))
        val second = place(box(300f, 100f, 400f, 200f))
        val drawing = snapshot(first, second, step = MapStep.PLACE, target = 8)
        assertEquals(listOf(0), GrowingMapRules.numberedPlaces(drawing))
        val done = drawing.copy(step = MapStep.RUMOUR)
        assertEquals(listOf(0, 1), GrowingMapRules.numberedPlaces(done))
    }

    // ---------- codec ----------

    private fun eightPlaces(): List<MapPlace> = (0 until 8).map { i ->
        place(box(100f + i * 100f, 200f + (i % 2) * 300f, 180f + i * 100f, 280f + (i % 2) * 300f), rumour = line(10f, 10f, 60f, 12f, 120f, 10f))
    }

    @Test
    fun codecRoundTripKeepsEveryStroke() {
        val named = snapshot(*eightPlaces().toTypedArray())
        assertEquals(named, GrowingMapCodec.decode(GrowingMapCodec.encode(named)))
        val drawing = snapshot(
            place(box(100f, 100f, 200f, 200f), rumour = line(10f, 20f, 60f, 25f), prompt = "A ruin"),
            place(box(300f, 100f, 400f, 200f)),
            step = MapStep.PLACE,
            target = 8,
        )
        assertEquals(drawing, GrowingMapCodec.decode(GrowingMapCodec.encode(drawing)))
        val coast = GrowingMapSnapshot(coast = box(0f, 0f, 10f, 10f), step = MapStep.COAST, width = 1000f, height = 1400f)
        assertEquals(coast, GrowingMapCodec.decode(GrowingMapCodec.encode(coast)))
        // The last place of the round is drawn and rumoured while places.size already equals target:
        // a session saved there must come back (leaving during the eighth rumour).
        val lastDrawn = (eightPlaces().dropLast(1) + place(box(100f, 300f, 200f, 400f))).toTypedArray()
        val lastPlace = snapshot(*lastDrawn, step = MapStep.PLACE, target = 8)
        assertEquals(lastPlace, GrowingMapCodec.decode(GrowingMapCodec.encode(lastPlace)))
        val lastRumour = snapshot(
            *(eightPlaces().dropLast(1) + place(box(100f, 300f, 200f, 400f), rumour = line(10f, 10f, 60f, 12f))).toTypedArray(),
            step = MapStep.RUMOUR,
            target = 8,
        )
        assertEquals(lastRumour, GrowingMapCodec.decode(GrowingMapCodec.encode(lastRumour)))
    }

    @Test
    fun codecRefusesBrokenMaps() {
        val good = snapshot(*eightPlaces().toTypedArray())
        fun refused(mutate: (Json.Obj) -> Json): Boolean = try {
            GrowingMapCodec.decode(mutate(GrowingMapCodec.encode(good) as Json.Obj))
            false
        } catch (e: RuntimeException) {
            true
        }
        fun replace(o: Json.Obj, key: String, value: Json): Json.Obj =
            obj(*o.fields.map { (k, v) -> k to if (k == key) value else v }.toTypedArray())
        val firstPlace = (good.let { GrowingMapCodec.encode(it) } as Json.Obj).arr("places").items[0]
        assertTrue("an unknown step", refused { o -> replace(o, "step", Json.Str("DANCE")) })
        assertTrue("a target that is not 8, 12 or 16", refused { o -> replace(o, "target", Json.Num(9.0)) })
        assertTrue("more places than the round's target", refused { o -> replace(o, "places", arr((0 until 9).map { firstPlace })) })
        assertTrue("naming with too few places", refused { o -> replace(o, "places", arr((0 until 7).map { firstPlace })) })
        assertTrue("a place step without a place", refused { o -> replace(o, "step", Json.Str("PLACE")).let { o2 -> replace(o2, "places", arr(emptyList())) } })
        assertTrue("a coast with places already there", refused { o -> replace(o, "step", Json.Str("COAST")) })
        assertFalse("the untouched snapshot is fine", refused { o -> o })
    }

    // ---------- numbers ----------

    @Test
    fun aNumberSitsNextToItsPlaceAndNeverOnInk() {
        val ink = box(400f, 400f, 600f, 600f) // a drawn place in the middle of the board
        val state = snapshot(place(ink, rumour = line(10f, 10f, 40f, 10f)))
        val spots = GrowingMapNumbers.spots(state)
        assertEquals(1, spots.size)
        val spot = spots[0]
        assertEquals(0, spot.place)
        assertTrue("inside the board: ${spot.x}, ${spot.y}", spot.x >= 0f && spot.y >= 0f && spot.x + spot.size <= state.width && spot.y + spot.size <= state.height)
        // No point of the map's ink lies in the number's box.
        val all = (state.coast + ink).flatMap { it.points }
        val inside = all.filter { it.x >= spot.x && it.x <= spot.x + spot.size && it.y >= spot.y && it.y <= spot.y + spot.size }
        assertTrue("the number covers no ink, found ${inside.size}", inside.isEmpty())
    }

    @Test
    fun aNumberAtTheCornerStaysInsideTheBoard() {
        val corner = box(760f, 1200f, 990f, 1390f)
        val state = snapshot(place(corner, rumour = line(10f, 10f, 40f, 10f)))
        val spots = GrowingMapNumbers.spots(state)
        val spot = spots.single()
        assertTrue("corner spot inside: ${spot.x}, ${spot.y}", spot.x >= 0f && spot.y >= 0f && spot.x + spot.size <= state.width && spot.y + spot.size <= state.height)
        val all = (state.coast + corner).flatMap { it.points }
        assertTrue(all.none { it.x >= spot.x && it.x <= spot.x + spot.size && it.y >= spot.y && it.y <= spot.y + spot.size })
    }

    @Test
    fun everyPlaceOfAMapGetsItsOwnNumberNextToIt() {
        val places = (0 until 8).map { i -> place(box(100f + i * 100f, 200f + (i % 2) * 300f, 180f + i * 100f, 280f + (i % 2) * 300f), rumour = line(10f, 10f, 40f, 10f)) }
        val state = snapshot(*places.toTypedArray())
        val spots = GrowingMapNumbers.spots(state)
        assertEquals(8, spots.size)
        assertEquals((0 until 8).toList(), spots.map { it.place })
        assertEquals("every number sits in a different spot", 8, spots.map { it.x to it.y }.toSet().size)
        val all = (state.coast + places.flatMap { it.strokes }).flatMap { it.points }
        for (spot in spots) {
            val covered = all.count { it.x >= spot.x && it.x <= spot.x + spot.size && it.y >= spot.y && it.y <= spot.y + spot.size }
            assertEquals("number ${spot.place + 1} covers no ink", 0, covered)
        }
    }

    // ---------- composition ----------

    @Test
    fun composeSetsTheNumbersAndTheRumourListBelowTheMap() {
        val state = snapshot(*snapshotPlaceList().toTypedArray())
        val w = 1200f
        val h = 1800f
        val picture = GrowingMapCompose.compose(state, w, h, heading = "Rumours")
        // Map layers: the coast plus every place's lines; the rumours come below as separate layers.
        val ink = state.coast.size + state.places.sumOf { it.strokes.size } + state.places.sumOf { it.rumour.size }
        assertEquals(ink, picture.layers.size)
        assertTrue("every layer is solid ink", picture.layers.all { it.style == InkStyle.SOLID })

        // One number per place in the map band and one per rumour in the list below it.
        val texts = picture.notes.map { it.text }
        assertTrue(texts.containsAll(listOf("1", "2", "Rumours")))
        assertTrue(picture.notes.all { it.x in 0f..w && it.y in 0f..h })
        val mapBand = h * GrowingMapCompose.MAP_BAND
        val numbers = picture.notes.filter { it.text.toIntOrNull() != null }
        assertEquals("eight places, eight numbers in the map and in the list", 16, numbers.size)
        val inMap = numbers.filter { it.y <= mapBand }
        val inList = numbers.filter { it.y > mapBand }
        assertEquals(8, inMap.size)
        assertEquals(8, inList.size)

        // Rumour layers (the last eight) all sit below the map band.
        val rumourLayers = picture.layers.takeLast(state.places.sumOf { it.rumour.size })
        val box = rumourLayers.flatMap { it.stroke.points }
        assertTrue("rumours below the map: ${box.minOf { it.y }}", box.minOf { it.y } > mapBand)
        assertTrue("rumours inside the picture: ${box.maxOf { it.y }}", box.maxOf { it.y } < h)
    }

    private fun snapshotPlaceList(): List<MapPlace> = (0 until 8).map { i ->
        place(
            box(100f + i * 100f, 200f + (i % 2) * 300f, 180f + i * 100f, 280f + (i % 2) * 300f),
            rumour = line(10f, 10f, 60f, 12f, 120f, 10f),
        )
    }

    @Test
    fun aMapWithoutRumoursHasNoList() {
        val state = snapshot(place(box(100f, 100f, 200f, 200f)))
        val picture = GrowingMapCompose.compose(state, 1200f, 1800f, heading = "Rumours")
        assertTrue(picture.notes.none { it.text == "Rumours" })
        assertEquals(1, picture.notes.size)
        assertEquals("1", picture.notes[0].text)
    }

    @Test
    fun aMapRepeatRoundComposesWithAllSixteenPlaces() {
        val places = (0 until 16).map { i ->
            place(
                box(60f + (i % 4) * 220f, 300f + (i / 4) * 250f, 160f + (i % 4) * 220f, 400f + (i / 4) * 250f),
                rumour = line(10f, 10f, 60f, 12f, 120f, 10f),
            )
        }
        val state = snapshot(*places.toTypedArray(), target = 16)
        val picture = GrowingMapCompose.compose(state, 1200f, 1800f, heading = "Rumours")
        val numbers = picture.notes.filter { it.text.toIntOrNull() != null }
        assertEquals(32, numbers.size)
        assertNotNull(picture.notes.firstOrNull { it.text == "16" })
    }
}
