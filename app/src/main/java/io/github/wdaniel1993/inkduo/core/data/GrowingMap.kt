package io.github.wdaniel1993.inkduo.core.data

import io.github.wdaniel1993.inkduo.core.game.DrawnStroke
import io.github.wdaniel1993.inkduo.core.game.InkStyle
import io.github.wdaniel1993.inkduo.core.ink.InkPoint
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import java.util.Random

/**
 * One place on the shared map of "Growing Map": the lines drawn for it, the prompt it answered
 * (empty when the player had an idea of their own) and the rumour written about it.
 */
data class MapPlace(
    val prompt: String = "",
    val strokes: List<Stroke> = emptyList(),
    val rumour: List<Stroke> = emptyList(),
)

/** The steps of Growing Map: the coast, a place, the rumour about it, the name. */
enum class MapStep { COAST, PLACE, RUMOUR, NAMING }

/**
 * The shared map: the coast line, every place with its rumour, the step being played and how many
 * places this round ends at — 8 for a new map, then 12 and 16 when a map from the gallery keeps
 * growing. Every stroke sits in board pixels of [width] x [height].
 */
data class GrowingMapSnapshot(
    val coast: List<Stroke> = emptyList(),
    val places: List<MapPlace> = emptyList(),
    val step: MapStep = MapStep.COAST,
    val target: Int = GrowingMapRules.FIRST_ROUND,
    val width: Float = 0f,
    val height: Float = 0f,
)

/**
 * One shared map, two players, nothing secret. Fox draws the coast (one closed line), then every
 * turn has two steps: draw a place, then write a rumour about it. The other sees the rumour and
 * answers it. Eight places, then the map is named; from the gallery it can keep growing, four
 * more places at a time, up to sixteen.
 */
object GrowingMapRules {
    const val FIRST_ROUND = 8
    const val MORE = 4
    const val MAX_PLACES = 16
    const val COAST_LINES = 1

    /** Place 0 is Fox's, place 1 Owl's, and so on. */
    fun player(place: Int): Int = ((place % 2) + 2) % 2

    /** The place whose turn it is (the last one), or -1 while the coast is being drawn. */
    fun placeInPlay(state: GrowingMapSnapshot): Int =
        if (state.step == MapStep.COAST) -1 else state.places.size - 1

    /** Whose pen it is now. */
    fun playerToMove(state: GrowingMapSnapshot): Int =
        if (state.step == MapStep.COAST) 0 else player(placeInPlay(state))

    /** A new map starts with the coast. */
    fun newMap(width: Float, height: Float): GrowingMapSnapshot =
        GrowingMapSnapshot(step = MapStep.COAST, width = width, height = height)

    /** After the coast: a first place, from a prompt. */
    fun startPlace(state: GrowingMapSnapshot, prompt: String = ""): GrowingMapSnapshot =
        state.copy(places = state.places + MapPlace(prompt = prompt), step = MapStep.PLACE)

    /** A map from the gallery keeps growing: four more places, up to sixteen in total. */
    fun grow(state: GrowingMapSnapshot, prompt: String = ""): GrowingMapSnapshot {
        require(state.places.size < MAX_PLACES) { "a map holds at most $MAX_PLACES places" }
        val target = minOf(state.places.size + MORE, MAX_PLACES)
        return startPlace(state.copy(target = target), prompt)
    }

    /** A place is drawn: the rumour about it is written next. */
    fun toRumour(state: GrowingMapSnapshot): GrowingMapSnapshot = state.copy(step = MapStep.RUMOUR)

    /** After the rumour: the next empty place, or the naming step at this round's target. */
    fun afterRumour(state: GrowingMapSnapshot): GrowingMapSnapshot =
        if (state.places.size >= state.target) state.copy(step = MapStep.NAMING) else startPlace(state)

    /** A new map is named once, after its first eight places; a growing map keeps its name. */
    fun needsName(state: GrowingMapSnapshot): Boolean =
        state.step == MapStep.NAMING && state.target == FIRST_ROUND

    /** The places that already carry a number: every place with lines, but not one still being drawn. */
    fun numberedPlaces(state: GrowingMapSnapshot): List<Int> =
        state.places.withIndex()
            .filter { (index, place) ->
                place.strokes.isNotEmpty() && !(state.step == MapStep.PLACE && index == state.places.size - 1)
            }
            .map { it.index }

    /** The target sizes a map may have: 8, 12 and 16. */
    fun validTarget(target: Int): Boolean =
        target in FIRST_ROUND..MAX_PLACES && (target - FIRST_ROUND) % MORE == 0
}

object GrowingMapCodec : StateCodec<GrowingMapSnapshot> {
    override val gameId = "growingMap"

    override fun encode(state: GrowingMapSnapshot): Json = obj(
        "step" to Json.Str(state.step.name),
        "target" to Json.Num(state.target.toDouble()),
        "width" to Json.Num(state.width.toDouble()),
        "height" to Json.Num(state.height.toDouble()),
        "coast" to arr(state.coast.map { it.toJson() }),
        "places" to arr(state.places.map { place ->
            obj(
                "prompt" to Json.Str(place.prompt),
                "strokes" to arr(place.strokes.map { it.toJson() }),
                "rumour" to arr(place.rumour.map { it.toJson() }),
            )
        }),
    )

    override fun decode(json: Json): GrowingMapSnapshot {
        val o = json as Json.Obj
        val step = MapStep.entries.firstOrNull { it.name == o.str("step") }
            ?: throw IllegalArgumentException("unknown growing map step")
        val target = o.int("target")
        val width = o.float("width")
        val height = o.float("height")
        val coast = o.arr("coast").items.map { it.toStroke() }
        val places = o.arr("places").items.map { item ->
            val p = item as Json.Obj
            MapPlace(
                prompt = p.str("prompt"),
                strokes = p.arr("strokes").items.map { it.toStroke() },
                rumour = p.arr("rumour").items.map { it.toStroke() },
            )
        }
        require(GrowingMapRules.validTarget(target)) { "growing map target out of range: $target" }
        require(places.size <= target) { "more places than the round's target" }
        require(width >= 0f && height >= 0f && width.isFinite() && height.isFinite()) { "bad map size" }
        require(step == MapStep.COAST || places.isNotEmpty()) { "a place step needs a place" }
        require(step != MapStep.COAST || places.isEmpty()) { "the coast comes before any place" }
        require(step != MapStep.NAMING || places.size >= target) { "naming needs every place" }
        require(step == MapStep.NAMING || places.size < target) { "a full map is in the naming step" }
        // Every place but the one being drawn has lines.
        val drawing = step == MapStep.PLACE || step == MapStep.RUMOUR
        require(places.dropLast(1).all { it.strokes.isNotEmpty() }) { "an earlier place has no lines" }
        require(!drawing || places.last().strokes.isNotEmpty() || step == MapStep.PLACE) { "the rumour needs a drawing" }
        return GrowingMapSnapshot(coast, places, step, target, width, height)
    }
}

/** A small number set onto the map: its box in board coordinates, top-left corner and side length. */
data class NumberSpot(val place: Int, val x: Float, val y: Float, val size: Float)

/**
 * Where the small number of each place sits: next to the place and never on ink. The box of a
 * number is a square of [NumberSpot.size]; the candidates circle the place's own bounding box and
 * the one with the least ink (and inside the board) wins.
 */
object GrowingMapNumbers {

    fun sizeFor(width: Float, height: Float): Float = minOf(width, height) * 0.06f

    /** The numbered places with their spots, in board coordinates. */
    fun spots(state: GrowingMapSnapshot): List<NumberSpot> {
        val size = sizeFor(state.width, state.height)
        val ink: List<List<InkPoint>> = (state.coast + state.places.flatMap { it.strokes }).map { it.points }
        return GrowingMapRules.numberedPlaces(state).map { index ->
            val points = state.places[index].strokes.flatMap { it.points }
            if (points.isEmpty()) return@map NumberSpot(index, 0f, 0f, size)
            var minX = Float.MAX_VALUE
            var minY = Float.MAX_VALUE
            var maxX = -Float.MAX_VALUE
            var maxY = -Float.MAX_VALUE
            for (p in points) {
                minX = minOf(minX, p.x); minY = minOf(minY, p.y)
                maxX = maxOf(maxX, p.x); maxY = maxOf(maxY, p.y)
            }
            val (x, y) = pick(minX, minY, maxX, maxY, size, state.width, state.height, ink)
            NumberSpot(index, x, y, size)
        }
    }

    /** The best of eight spots around the box: right, left, above, below, then the four corners. */
    fun pick(
        minX: Float, minY: Float, maxX: Float, maxY: Float,
        size: Float, boardW: Float, boardH: Float, ink: List<List<InkPoint>>,
    ): Pair<Float, Float> {
        val gap = size * 0.35f
        val cx = (minX + maxX) / 2f
        val cy = (minY + maxY) / 2f
        val candidates = listOf(
            (maxX + gap) to (cy - size / 2f),
            (minX - gap - size) to (cy - size / 2f),
            (cx - size / 2f) to (minY - gap - size),
            (cx - size / 2f) to (maxY + gap),
            (maxX + gap) to (minY - size * 0.5f),
            (minX - gap - size) to (minY - size * 0.5f),
            (maxX + gap) to (maxY + size * 0.5f - size),
            (minX - gap - size) to (maxY + size * 0.5f - size),
        )
        var best = candidates.first()
        var bestCost = Float.MAX_VALUE
        for ((x, y) in candidates) {
            var cost = 0f
            val outX = maxOf(0f, -x) + maxOf(0f, x + size - boardW)
            val outY = maxOf(0f, -y) + maxOf(0f, y + size - boardH)
            if (boardW > 0f && boardH > 0f && (outX > 0f || outY > 0f)) {
                // Any spot inside the board beats any spot outside it.
                cost += 1_000_000f + outX + outY
            }
            val m = size * 0.3f
            val left = x - m; val top = y - m; val right = x + size + m; val bottom = y + size + m
            for (points in ink) {
                for (i in 1 until points.size) {
                    if (crossesBox(points[i - 1], points[i], left, top, right, bottom)) { cost += 1f; break }
                }
            }
            if (cost < bestCost) {
                bestCost = cost
                best = x to y
            }
        }
        return best
    }

    /** Does the segment a-b touch the rectangle (Liang-Barsky clipping)? A single point is a dot. */
    private fun crossesBox(a: InkPoint, b: InkPoint, left: Float, top: Float, right: Float, bottom: Float): Boolean {
        if (a.x == b.x && a.y == b.y) return a.x >= left && a.x <= right && a.y >= top && a.y <= bottom
        var t0 = 0f
        var t1 = 1f
        val dx = b.x - a.x
        val dy = b.y - a.y
        val p = floatArrayOf(-dx, dx, -dy, dy)
        val q = floatArrayOf(a.x - left, right - a.x, a.y - top, bottom - a.y)
        for (i in 0 until 4) {
            val pi = p[i]
            val qi = q[i]
            if (pi == 0f) {
                if (qi < 0f) return false
            } else {
                val u = qi / pi
                if (pi < 0f) {
                    if (u > t1) return false
                    if (u > t0) t0 = u
                } else {
                    if (u < t0) return false
                    if (u < t1) t1 = u
                }
            }
            if (t0 > t1) return false
        }
        return true
    }
}

/** A finished map as a gallery picture: the drawing itself, plus the small texts set onto it. */
data class MapPicture(val layers: List<DrawnStroke>, val notes: List<PictureNote>)

/**
 * Composes a finished map into a gallery picture: the map with its numbers in the upper band,
 * the rumours as a numbered list below it. The numbers of the list are the places' numbers, so
 * every rumour reads with its own place.
 */
object GrowingMapCompose {

    /** The map takes this much of the picture height; the rumours fill the rest below. */
    const val MAP_BAND = 0.56f

    fun compose(
        state: GrowingMapSnapshot,
        pictureWidth: Float,
        pictureHeight: Float,
        heading: String = "",
    ): MapPicture {
        require(pictureWidth > 0f && pictureHeight > 0f) { "a picture needs a positive size" }
        val w = pictureWidth
        val h = pictureHeight
        val boardW = if (state.width > 0f) state.width else w
        val boardH = if (state.height > 0f) state.height else h
        val layers = ArrayList<DrawnStroke>()
        val notes = ArrayList<PictureNote>()

        // The map band: everything drawn inside the coast, scaled together so places keep their places.
        val areaLeft = w * 0.045f
        val areaTop = h * 0.025f
        val areaW = w * 0.91f
        val areaH = h * MAP_BAND - areaTop - h * 0.01f
        val scale = minOf(areaW / boardW, areaH / boardH)
        val offX = areaLeft + (areaW - boardW * scale) / 2f
        val offY = areaTop + (areaH - boardH * scale) / 2f
        fun mapX(x: Float) = offX + x * scale
        fun mapY(y: Float) = offY + y * scale
        for (stroke in state.coast) layers.add(DrawnStroke(InkStyle.SOLID, scaled(stroke, offX, offY, scale)))
        for (place in state.places) {
            for (stroke in place.strokes) layers.add(DrawnStroke(InkStyle.SOLID, scaled(stroke, offX, offY, scale)))
        }
        // The small numbers next to the places, placed as on the board so no number covers ink.
        for (spot in GrowingMapNumbers.spots(state)) {
            notes.add(
                PictureNote(
                    x = mapX(spot.x),
                    y = mapY(spot.y + spot.size * 0.78f),
                    text = (spot.place + 1).toString(),
                    size = spot.size * scale / h,
                ),
            )
        }

        // The rumour list below the map.
        val rumoured = state.places.withIndex().filter { it.value.rumour.isNotEmpty() }
        if (rumoured.isNotEmpty()) {
            val listTop = h * (MAP_BAND + 0.01f)
            val listBottom = h * 0.975f
            val headingH = if (heading.isNotBlank()) h * 0.045f else 0f
            if (heading.isNotBlank()) {
                val headingSize = h * 0.03f
                notes.add(
                    PictureNote(
                        x = w * 0.05f,
                        y = listTop + headingSize,
                        text = heading,
                        size = 0.03f,
                    ),
                )
            }
            val rowsTop = listTop + headingH
            val rowH = (listBottom - rowsTop) / rumoured.size
            rumoured.forEachIndexed { row, (index, place) ->
                val top = rowsTop + row * rowH
                val numberSize = minOf(rowH * 0.5f, w * 0.03f)
                notes.add(
                    PictureNote(
                        x = w * 0.05f,
                        y = top + rowH * 0.5f + numberSize * 0.36f,
                        text = (index + 1).toString(),
                        size = numberSize / h,
                    ),
                )
                addFitted(
                    layers, place.rumour,
                    left = w * 0.12f, top = top + rowH * 0.12f,
                    boxW = w * 0.84f, boxH = rowH * 0.76f,
                )
            }
        }
        return MapPicture(layers, notes)
    }

    private fun scaled(stroke: Stroke, offX: Float, offY: Float, scale: Float): Stroke =
        Stroke(stroke.points.map { p -> InkPoint(offX + p.x * scale, offY + p.y * scale, p.pressure) })

    /** Draws a group of strokes fitted into a box, aligned to its left edge and never blown up. */
    private fun addFitted(layers: MutableList<DrawnStroke>, source: List<Stroke>, left: Float, top: Float, boxW: Float, boxH: Float) {
        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        for (stroke in source) for (p in stroke.points) {
            minX = minOf(minX, p.x); minY = minOf(minY, p.y)
            maxX = maxOf(maxX, p.x); maxY = maxOf(maxY, p.y)
        }
        if (minX > maxX) return
        val bw = (maxX - minX).coerceAtLeast(1f)
        val bh = (maxY - minY).coerceAtLeast(1f)
        val scale = minOf(boxW / bw, boxH / bh, 1.5f)
        val offX = left
        val offY = top + (boxH - bh * scale) / 2f
        for (stroke in source) {
            layers.add(DrawnStroke(InkStyle.SOLID, scaled(stroke, offX - minX * scale, offY - minY * scale, scale)))
        }
    }
}

/** Place prompts for a Growing Map: a place to draw inside the coast, at least forty per language. */
object GrowingMapPrompts {
    val allEn: List<String> = listOf(
        "A harbour with two boats",
        "A ruin of an old tower",
        "A strange tree",
        "A lighthouse",
        "A bridge over a river",
        "A market square",
        "A tower on a hill",
        "A well in the village",
        "A castle with three towers",
        "A forest with a path",
        "A cave by the sea",
        "A windmill",
        "A fishing village",
        "A farm with one cow",
        "A lake with an island",
        "A road that ends nowhere",
        "A stone circle",
        "A volcano",
        "A swamp with a hut",
        "A mine entrance",
        "A waterfall",
        "A shipwreck on the shore",
        "A hermit's house",
        "A great wall",
        "A watchtower",
        "A town with a wall",
        "A monastery on a mountain",
        "A camp with a fire",
        "A garden with statues",
        "A giant stone",
        "A dragon's cave",
        "A desert oasis",
        "A shipyard",
        "A rope bridge",
        "A haunted house",
        "A giant mushroom",
        "A sunken temple",
        "A field of standing stones",
        "A village on stilts",
        "A lighthouse keeper's hut",
        "A dead forest",
        "A river delta",
        "A fortress in the sea",
        "A hidden bay",
    )

    val allDe: List<String> = listOf(
        "Ein Hafen mit zwei Booten",
        "Die Ruine eines alten Turms",
        "Ein seltsamer Baum",
        "Ein Leuchtturm",
        "Eine Brücke über einen Fluss",
        "Ein Marktplatz",
        "Ein Turm auf einem Hügel",
        "Ein Brunnen im Dorf",
        "Eine Burg mit drei Türmen",
        "Ein Wald mit einem Pfad",
        "Eine Höhle am Meer",
        "Eine Windmühle",
        "Ein Fischerdorf",
        "Ein Bauernhof mit einer Kuh",
        "Ein See mit einer Insel",
        "Eine Straße, die nirgendwo endet",
        "Ein Steinkreis",
        "Ein Vulkan",
        "Ein Sumpf mit einer Hütte",
        "Ein Mineneingang",
        "Ein Wasserfall",
        "Ein Schiffswrack am Strand",
        "Das Haus eines Einsiedlers",
        "Eine große Mauer",
        "Ein Wachturm",
        "Eine Stadt mit einer Mauer",
        "Ein Kloster auf einem Berg",
        "Ein Lager mit einem Feuer",
        "Ein Garten mit Statuen",
        "Ein riesiger Stein",
        "Die Höhle eines Drachen",
        "Eine Oase in der Wüste",
        "Eine Werft",
        "Eine Seilbrücke",
        "Ein Spukhaus",
        "Ein riesiger Pilz",
        "Ein versunkener Tempel",
        "Ein Feld voller Steine",
        "Ein Dorf auf Pfählen",
        "Die Hütte des Leuchtturmwärters",
        "Ein toter Wald",
        "Ein Flussdelta",
        "Eine Festung im Meer",
        "Eine verborgene Bucht",
        "Ein Kloster im Wald",
    )

    fun all(language: String): List<String> = if (language == "de") allDe else allEn

    /** One prompt this language has not used yet in the map; the whole list when all are used. */
    fun one(random: Random, language: String, used: Set<String> = emptySet()): String {
        val base = all(language)
        val pool = base.filter { it !in used }.ifEmpty { base }
        return pool[random.nextInt(pool.size)]
    }
}
