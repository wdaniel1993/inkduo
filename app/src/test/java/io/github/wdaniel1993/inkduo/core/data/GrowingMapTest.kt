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
    fun theCoastIsOneClosedLine() {
        val closed = box(40f, 40f, 960f, 1340f)
        assertTrue("a closed line is a coast", GrowingMapRules.coastClosed(closed, 1000f, 1400f))
        assertFalse("an open line is not a coast", GrowingMapRules.coastClosed(line(40f, 40f, 900f, 1340f), 1000f, 1400f))
        assertFalse("two lines are not a coast", GrowingMapRules.coastClosed(closed + line(1f, 1f, 5f, 5f), 1000f, 1400f))
        assertFalse("no line at all", GrowingMapRules.coastClosed(emptyList(), 1000f, 1400f))
        // A small gap at the end is fine: within 4 % of the shorter side.
        val tinyGap = listOf(Stroke(listOf(InkPoint(100f, 100f, 0.5f), InkPoint(500f, 100f, 0.5f), InkPoint(500f, 500f, 0.5f), InkPoint(100f, 130f, 0.5f))))
        assertTrue("a nearly closed line counts", GrowingMapRules.coastClosed(tinyGap, 1000f, 1400f))
        val wideGap = listOf(Stroke(listOf(InkPoint(100f, 100f, 0.5f), InkPoint(500f, 100f, 0.5f), InkPoint(500f, 500f, 0.5f), InkPoint(100f, 250f, 0.5f))))
        assertFalse("a wide gap does not", GrowingMapRules.coastClosed(wideGap, 1000f, 1400f))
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
    fun codecRoundTripsGrowingRoundsUpToSixteen() {
        val twelve = twelvePlaces()
        assertEquals("a 12-place map", twelve, GrowingMapCodec.decode(GrowingMapCodec.encode(twelve)))
        // A growing round in the middle: eight finished places and the ninth being drawn.
        val eight = snapshot(*(0 until 8).map { i -> place(box(100f + i * 10f, 100f, 200f, 200f), rumour = line(10f, 10f, 40f, 10f)) }.toTypedArray())
        val growing = GrowingMapRules.grow(eight).copy(growId = 7L, growTitle = "Keep me")
        assertEquals("the round grew", 12, growing.target)
        assertEquals(9, growing.places.size)
        assertEquals(
            "the picture being grown travels in the session",
            growing, GrowingMapCodec.decode(GrowingMapCodec.encode(growing)),
        )
        val sixteen = twelve.copy(
            step = MapStep.NAMING,
            target = 16,
            places = twelve.places + (0 until 4).map { place(box(1f, 1f, 9f, 9f), rumour = line(1f, 1f, 5f, 5f)) },
        )
        assertEquals("a 16-place map", sixteen, GrowingMapCodec.decode(GrowingMapCodec.encode(sixteen)))
        // An old save without the grow fields still decodes (a new map).
        val named = snapshot(*eightPlaces().toTypedArray())
        val encoded = GrowingMapCodec.encode(named) as Json.Obj
        val old = obj(*encoded.fields.filter { it.key != "growId" && it.key != "growTitle" }.map { it.key to it.value }.toTypedArray())
        assertEquals("a save from before the grow fields", named, GrowingMapCodec.decode(old))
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
        val encodedPlaces = (GrowingMapCodec.encode(good) as Json.Obj).arr("places").items
        assertTrue("an unknown step", refused { o -> replace(o, "step", Json.Str("DANCE")) })
        assertTrue("a target that is not 8, 12 or 16", refused { o -> replace(o, "target", Json.Num(9.0)) })
        assertTrue("more places than the round's target", refused { o -> replace(o, "places", arr((0 until 9).map { firstPlace })) })
        assertTrue("naming with too few places", refused { o -> replace(o, "places", arr((0 until 7).map { firstPlace })) })
        assertTrue("a place step without a place", refused { o -> replace(o, "step", Json.Str("PLACE")).let { o2 -> replace(o2, "places", arr(emptyList())) } })
        assertTrue("a coast with places already there", refused { o -> replace(o, "step", Json.Str("COAST")) })
        // A coast is exactly one line, before any place, and every finished place has both its
        // lines and its rumour: the screen writes nothing else.
        val coastLine = (GrowingMapCodec.encode(good) as Json.Obj).arr("coast").items[0]
        assertTrue("a coast of two lines", refused { o -> replace(o, "coast", arr(listOf(coastLine, coastLine))) })
        assertTrue("places without a coast", refused { o -> replace(o, "coast", arr(emptyList())) })
        assertTrue("an earlier place without a rumour", refused { o ->
            replace(o, "places", arr(encodedPlaces.mapIndexed { i, p -> if (i == 0) replace(p as Json.Obj, "rumour", arr(emptyList())) else p }))
        })
        assertTrue("naming with the last place undrawn", refused { o ->
            replace(o, "places", arr(encodedPlaces.dropLast(1) + replace(encodedPlaces.last() as Json.Obj, "strokes", arr(emptyList()))))
        })
        assertTrue("a rumour step without a drawing", refused { o ->
            val bare = replace(replace(encodedPlaces.last() as Json.Obj, "strokes", arr(emptyList())), "rumour", arr(emptyList()))
            replace(replace(o, "step", Json.Str("RUMOUR")), "places", arr(encodedPlaces.dropLast(1) + bare))
        })
        assertTrue("a finished map with an open coast", refused { o ->
            replace(o, "coast", arr(line(40f, 40f, 900f, 1340f).map { it.toJson() }))
        })
        assertTrue("places in a board without a size", refused { o -> replace(o, "width", Json.Num(0.0)) })
        val nanStroke = arr(
            listOf(
                arr(listOf(Json.Num(Double.NaN), Json.Num(1.0), Json.Num(0.5))),
                arr(listOf(Json.Num(1.0), Json.Num(1.0), Json.Num(0.5))),
            ),
        )
        assertTrue("a point that is not a number", refused { o -> replace(o, "coast", arr(listOf(nanStroke))) })
        assertTrue("a grow id that is not a number", refused { o -> replace(o, "growId", Json.Str("7")) })
        assertTrue("a fractional grow id", refused { o -> replace(o, "growId", Json.Num(7.5)) })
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

    @Test
    fun aCrowdedPlaceStillGetsANumberOffTheInk() {
        // A little place walled in by a box of ink: every spot of the nearest ring touches the
        // wall (by segment, not only by point), a wider ring has a free spot — and the number
        // takes it.
        val tight = box(700f, 700f, 760f, 760f)
        val wall = listOf(
            Stroke(
                listOf(
                    InkPoint(680f, 680f, 0.5f), InkPoint(820f, 680f, 0.5f), InkPoint(820f, 820f, 0.5f),
                    InkPoint(680f, 820f, 0.5f), InkPoint(680f, 680f, 0.5f),
                ),
            ),
        )
        val state = snapshot(place(tight, rumour = line(10f, 10f, 40f, 10f))).copy(coast = wall)
        val spot = GrowingMapNumbers.spots(state).single()
        val ink = GrowingMapNumbers.InkIndex(state)
        assertEquals(
            "the number touches no stroke of the map, the wall included",
            0, ink.strokesCrossing(spot.x, spot.y, spot.x + spot.size, spot.y + spot.size),
        )
        assertTrue("and stays inside the board", spot.x >= 0f && spot.y >= 0f && spot.x + spot.size <= state.width && spot.y + spot.size <= state.height)
        // The nearest ring right of the place is on the wall: a single-ring search would have put it there.
        assertTrue(
            "the free spot is not the nearest one: ${spot.x}, ${spot.y}",
            ink.strokesCrossing(760f + spot.size * 0.35f, 700f, 760f + spot.size * 0.35f + spot.size, 700f + spot.size) > 0,
        )
    }

    @Test
    fun sixteenClosePlacesGetCirclesThatTouchNoInkAndNoOtherNumber() {
        // Sixteen small places packed on a 4 x 4 grid — 90 px between two boxes, the circles are
        // 60 px wide on this board — the crowded case where two numbers used to run together.
        val places = (0 until 16).map { i ->
            val x = 150f + (i % 4) * 120f
            val y = 150f + (i / 4) * 160f
            place(box(x, y, x + 30f, y + 30f), rumour = line(10f, 10f, 40f, 10f))
        }
        val state = snapshot(*places.toTypedArray(), target = 16)
        val spots = GrowingMapNumbers.spots(state)
        assertEquals(16, spots.size)
        assertEquals((0 until 16).toList(), spots.map { it.place })
        val ink = GrowingMapNumbers.InkIndex(state)
        fun boxDistance(px: Float, py: Float, i: Int): Float {
            val pts = places[i].strokes.flatMap { it.points }
            val minX = pts.minOf { it.x }; val maxX = pts.maxOf { it.x }
            val minY = pts.minOf { it.y }; val maxY = pts.maxOf { it.y }
            val dx = maxOf(minX - px, 0f, px - maxX)
            val dy = maxOf(minY - py, 0f, py - maxY)
            return kotlin.math.hypot(dx.toDouble(), dy.toDouble()).toFloat()
        }
        for (spot in spots) {
            val n = spot.place + 1
            assertTrue("number $n inside the board: ${spot.x}, ${spot.y}", spot.x >= 0f && spot.y >= 0f && spot.x + spot.size <= state.width && spot.y + spot.size <= state.height)
            assertEquals(
                "number $n touches no ink",
                0, ink.strokesCrossing(spot.x, spot.y, spot.x + spot.size, spot.y + spot.size),
            )
            val own = boxDistance(spot.centreX, spot.centreY, spot.place)
            for (j in 0 until 16) {
                if (j == spot.place) continue
                assertTrue(
                    "number $n is nearer its own place ($own px) than place ${j + 1} (${boxDistance(spot.centreX, spot.centreY, j)} px)",
                    own < boxDistance(spot.centreX, spot.centreY, j),
                )
            }
        }
        // No two number circles touch.
        for (a in spots.indices) for (b in a + 1 until spots.size) {
            val dx = spots[a].centreX - spots[b].centreX
            val dy = spots[a].centreY - spots[b].centreY
            val d = kotlin.math.hypot(dx.toDouble(), dy.toDouble()).toFloat()
            assertTrue(
                "numbers ${spots[a].place + 1} and ${spots[b].place + 1} do not touch: $d px apart, radii ${spots[a].radius} + ${spots[b].radius}",
                d >= spots[a].radius + spots[b].radius,
            )
        }
        assertEquals("every number sits in its own spot", 16, spots.map { it.centreX to it.centreY }.toSet().size)
    }

    // ---------- composition ----------

    @Test
    fun composeSetsTheNumbersAndTheRumourListBelowTheMap() {
        val state = snapshot(*snapshotPlaceList().toTypedArray())
        val w = 1200f
        val h = GrowingMapCompose.heightFor(state, w)
        val picture = GrowingMapCompose.compose(state, w, h, heading = "Rumours")
        // Map layers: the coast plus every place's lines; the rumours come below as separate layers.
        val ink = state.coast.size + state.places.sumOf { it.strokes.size } + state.places.sumOf { it.rumour.size }
        assertEquals(ink, picture.layers.size)
        assertTrue("every layer is solid ink", picture.layers.all { it.style == InkStyle.SOLID })

        // One number per place in the map band and one per rumour in the list below it.
        val texts = picture.notes.map { it.text }
        assertTrue(texts.containsAll(listOf("1", "2", "Rumours")))
        assertTrue(picture.notes.all { it.x in 0f..w && it.y in 0f..h })
        val mapBand = GrowingMapCompose.mapBandBottom(state, w, heading = true)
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

    @Test
    fun theMapUsesTheFullWidthAndTheRumoursAreLargeBelowIt() {
        // A board as wide as the phone's: 504 x 129 dp.
        val places = (0 until 8).map { i ->
            place(box(60f + (i % 4) * 240f, 30f + (i / 4) * 60f, 140f + (i % 4) * 240f, 70f + (i / 4) * 60f), rumour = line(40f, 40f, 90f, 44f, 200f, 41f))
        }
        val state = snapshot(*places.toTypedArray()).copy(width = 1512f, height = 387f, coast = box(20f, 20f, 1492f, 367f))
        val w = 1200f
        val h = GrowingMapCompose.heightFor(state, w)
        val picture = GrowingMapCompose.compose(state, w, h, heading = "Rumours")
        // The map band keeps the board's shape at the full width: 0.97 x 1200 x 387/1512 = 298 px.
        val band = GrowingMapCompose.mapBandBottom(state, w, heading = true)
        assertEquals(w * 0.015f + w * 0.97f * 387f / 1512f, band, 0.5f)
        // The coast spans the picture's full width (only the small side padding is left).
        val coastInk = picture.layers.take(state.coast.size).flatMap { it.stroke.points }
        val span = coastInk.maxOf { it.x } - coastInk.minOf { it.x }
        assertTrue("the map uses the full width: ${span / w}", span >= w * 0.92f)
        // Every rumour row is tall (a share of the picture width), so the handwriting reads large.
        val rowsArea = h - w * 0.015f - (GrowingMapCompose.mapBandBottom(state, w, heading = true) + w * 0.015f + w * 0.062f)
        assertEquals("row height", w * 0.105f * 8, rowsArea, 1f)
    }

    @Test
    fun sixteenRumoursUseTwoColumnsAndKeepTheSameRowHeight() {
        fun places(n: Int) = (0 until n).map { i ->
            place(
                box(60f + (i % 4) * 240f, 30f + (i / 4) * 60f, 140f + (i % 4) * 240f, 70f + (i / 4) * 60f),
                rumour = line(40f, 40f, 90f, 44f, 200f, 41f),
            )
        }
        val w = 1200f
        val eight = snapshot(*places(8).toTypedArray()).copy(width = 1512f, height = 387f)
        val sixteen = snapshot(*places(16).toTypedArray(), target = 16).copy(width = 1512f, height = 387f)
        val h8 = GrowingMapCompose.heightFor(eight, w)
        val h16 = GrowingMapCompose.heightFor(sixteen, w)
        assertEquals("a grown map with two columns is as tall as one round", h8, h16, 0.5f)
        val picture = GrowingMapCompose.compose(sixteen, w, h16, heading = "Rumours")
        val band = GrowingMapCompose.mapBandBottom(sixteen, w, heading = true)
        val listNumbers = picture.notes.filter { it.text.toIntOrNull() != null && it.y > band }
        assertEquals(16, listNumbers.size)
        // Two columns: the numbers 1..8 share the left x, 9..16 the right; eight rows of the same height.
        val left = listNumbers.filter { it.x < w / 2f }
        val right = listNumbers.filter { it.x >= w / 2f }
        assertEquals(8, left.size)
        assertEquals(8, right.size)
        assertEquals("numbers stay in their own column", 1, left.map { it.x }.distinct().size)
        assertEquals(1, right.map { it.x }.distinct().size)
        assertEquals("left column carries 1..8", (1..8).map { it.toString() }.toSet(), left.map { it.text }.toSet())
        assertEquals("right column carries 9..16", (9..16).map { it.toString() }.toSet(), right.map { it.text }.toSet())
        val rowsOneColumn = picture.notes.filter { it.text.toIntOrNull() != null && it.y > band }.map { it.y }.sorted()
        // Every column has eight rows inside the picture, none overlapping.
        assertTrue(rowsOneColumn.all { it > band && it < h16 })
    }

    @Test
    fun twoDigitRumourNumbersLeaveRoomForTheHandwriting() {
        val places = (0 until 16).map { i ->
            place(
                box(60f + (i % 4) * 240f, 30f + (i / 4) * 60f, 140f + (i % 4) * 240f, 70f + (i / 4) * 60f),
                rumour = line(40f, 40f, 90f, 44f, 200f, 41f),
            )
        }
        val state = snapshot(*places.toTypedArray(), target = 16)
        val w = 1200f
        val h = GrowingMapCompose.heightFor(state, w)
        val picture = GrowingMapCompose.compose(state, w, h, heading = "Rumours")
        val band = GrowingMapCompose.mapBandBottom(state, w, heading = true)
        val numbers = picture.notes.filter { it.text.toIntOrNull() != null && it.y > band }
        val mapCount = state.coast.size + state.places.sumOf { it.strokes.size }
        var at = mapCount
        val rumoured = state.places.withIndex().filter { it.value.rumour.isNotEmpty() }
        rumoured.forEach { (index, place) ->
            val group = picture.layers.subList(at, at + place.rumour.size)
            at += place.rumour.size
            val note = numbers.first { it.text == (index + 1).toString() }
            val digits = (index + 1).toString().length
            val inkLeft = group.flatMap { it.stroke.points }.minOf { it.x }
            // Outfit digits advance about 0.6 em each: the number must end before the handwriting.
            assertTrue(
                "number ${index + 1} clears its rumour (number at ${note.x}, size ${note.size * h}, ink at $inkLeft)",
                note.x + note.size * h * 0.6f * digits <= inkLeft,
            )
        }
        // At sixteen places the two-digit numbers in the right column take real room: the handwriting
        // there starts further right than the old 0.11 x column slot ever did.
        val ten = numbers.first { it.text == "10" }
        val colW = w / 2f
        assertTrue("number 10 sits in the right column", ten.x >= w / 2f)
        val tenInk = picture.layers.subList(mapCount, mapCount + state.places.sumOf { it.rumour.size })
        var seen = 0
        var tenRowLeft = Float.MAX_VALUE
        rumoured.forEach { (index, place) ->
            if (index + 1 == 10) {
                tenRowLeft = picture.layers.subList(mapCount + seen, mapCount + seen + place.rumour.size)
                    .flatMap { it.stroke.points }.minOf { it.x }
            }
            seen += place.rumour.size
        }
        val oldSlot = w / 2f + colW * 0.11f
        assertTrue("the handwriting of a two-digit row starts past the old slot ($tenRowLeft vs $oldSlot)", tenRowLeft > oldSlot + 1f)
        assertTrue("and stays inside the right column", tenInk.isNotEmpty())
    }

    @Test
    fun theMapBandBottomIsTheSameLineComposeLaysOutAtEveryHeight() {
        val places = (0 until 8).map { i ->
            place(
                box(60f + (i % 4) * 240f, 30f + (i / 4) * 60f, 140f + (i % 4) * 240f, 70f + (i / 4) * 60f),
                rumour = line(40f, 40f, 90f, 44f, 200f, 41f),
            )
        }
        val state = snapshot(*places.toTypedArray())
        val w = 1200f
        val h = GrowingMapCompose.heightFor(state, w)
        val mapCount = state.coast.size + state.places.sumOf { it.strokes.size }
        for (height in listOf(h, h * 0.8f, h * 0.5f, h * 1.4f)) {
            val picture = GrowingMapCompose.compose(state, w, height, heading = "Rumours")
            val band = GrowingMapCompose.mapBandBottom(state, w, heading = true, pictureHeight = height)
            val mapInk = picture.layers.take(mapCount).flatMap { it.stroke.points }
            assertTrue("the map stays inside its band at height $height", mapInk.all { it.y <= band + 0.5f })
            val listNumbers = picture.notes.filter { it.text.toIntOrNull() != null && it.y > band }
            assertEquals("all eight list numbers sit below the band at height $height", 8, listNumbers.size)
        }
    }

    @Test
    fun aMapWithoutRumoursUsesItsWholeBand() {
        val state = snapshot(place(box(100f, 100f, 200f, 200f)))
        val w = 1200f
        val h = GrowingMapCompose.heightFor(state, w)
        val band = GrowingMapCompose.mapBandBottom(state, w, heading = false, pictureHeight = h)
        assertEquals("no list: the band is the map's own band", w * 0.015f + w * 0.97f * state.height / state.width, band, 0.5f)
        val picture = GrowingMapCompose.compose(state, w, h, heading = "Rumours")
        val coastInk = picture.layers.take(state.coast.size).flatMap { it.stroke.points }
        val ySpan = coastInk.maxOf { it.y } - coastInk.minOf { it.y }
        val boardSpan = state.coast.flatMap { it.points }.let { pts -> pts.maxOf { it.y } - pts.minOf { it.y } }
        // A picture as tall as [heightFor] gives the band its full height: the map is scaled by the
        // width's scale, not shrunk by a padding that only exists when there is a list below.
        assertEquals("the coast fills the band at the width's scale", boardSpan * (w * 0.97f / state.width), ySpan, 1f)
    }

    @Test
    fun aBoardWithoutASizeComposesLikeThePictureWidthSquare() {
        val places = listOf(place(box(100f, 100f, 200f, 200f), rumour = line(10f, 10f, 60f, 12f, 120f, 10f)))
        val state = snapshot(*places.toTypedArray()).copy(width = 0f, height = 0f)
        val w = 1200f
        val h = GrowingMapCompose.heightFor(state, w)
        val sized = state.copy(width = w, height = w)
        assertEquals("one height rule for a board without a size", GrowingMapCompose.heightFor(sized, w), h, 0.5f)
        val picture = GrowingMapCompose.compose(state, w, h, heading = "Rumours")
        val ref = GrowingMapCompose.compose(sized, w, h, heading = "Rumours")
        assertEquals("the same layers as a w x w board", ref.layers.size, picture.layers.size)
        val a = ref.layers.first().stroke.points
        val b = picture.layers.first().stroke.points
        for (i in a.indices) {
            assertEquals("x of point $i", a[i].x, b[i].x, 0.01f)
            assertEquals("y of point $i", a[i].y, b[i].y, 0.01f)
        }
        assertTrue("its number still has a size", picture.notes.first { it.text == "1" }.size > 0f)
    }

    @Test
    fun aVeryShortPictureNeverDrawsInvertedOrNegativeText() {
        val places = (0 until 16).map { i ->
            place(
                box(60f + (i % 4) * 240f, 30f + (i / 4) * 60f, 140f + (i % 4) * 240f, 70f + (i / 4) * 60f),
                rumour = line(40f, 40f, 90f, 44f, 200f, 41f),
            )
        }
        val state = snapshot(*places.toTypedArray(), target = 16).copy(width = 1512f, height = 387f)
        for (h in listOf(120f, 100f, 60f)) {
            val picture = GrowingMapCompose.compose(state, 1200f, h, heading = "Rumours")
            assertTrue("no negative note size at h=$h", picture.notes.all { it.size >= 0f })
            assertTrue("every note stays inside the picture at h=$h", picture.notes.all { it.y in 0f..h + 0.5f })
            // Rumours that get no room are dropped rather than drawn inverted over the heading.
            val spread = picture.layers.flatMap { it.stroke.points }
            assertTrue("nothing is drawn upside down at h=$h", spread.all { p -> spread.all { q -> q.y - p.y <= h } })
        }
    }

    @Test
    fun aPartlySizedBoardIsNormalizedLikeAMissingOne() {
        val places = listOf(place(box(100f, 100f, 200f, 200f), rumour = line(10f, 10f, 60f, 12f, 120f, 10f)))
        val base = snapshot(*places.toTypedArray())
        val w = 1200f
        val ref = base.copy(width = w, height = w)
        val h = GrowingMapCompose.heightFor(ref, w)
        val expected = GrowingMapCompose.compose(ref, w, h, heading = "Rumours")
        for (broken in listOf(base.copy(width = 1000f, height = 0f), base.copy(width = 0f, height = 1400f))) {
            assertEquals("heightFor of a partly sized board", h, GrowingMapCompose.heightFor(broken, w), 0.5f)
            val picture = GrowingMapCompose.compose(broken, w, h, heading = "Rumours")
            val a = expected.layers.first().stroke.points
            val b = picture.layers.first().stroke.points
            assertEquals("same layout as a w x w board", expected.layers.size, picture.layers.size)
            for (i in a.indices) {
                assertEquals("x of point $i", a[i].x, b[i].x, 0.01f)
                assertEquals("y of point $i", a[i].y, b[i].y, 0.01f)
            }
        }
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
