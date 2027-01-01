package io.github.wdaniel1993.inkduo.core.data

import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.BoardFit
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
    /** The gallery picture a growing round continues (-1 for a new map) and the name it keeps. */
    val growId: Long = -1L,
    val growTitle: String = "",
    /**
     * Where the map's own board rectangle sits in the [width] x [height] board: null while the
     * map fills its board (a fresh map), and the centred, uniformly scaled rectangle once the
     * board has another shape. Kept so fitting back and forth always starts from the saved
     * board's own shape — never from the last window.
     */
    val frame: Area? = null,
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

    /**
     * The same map scaled from its own board to a board of [width] x [height], centred: a map
     * drawn in another board (a resize, another window, a gallery map from a backup) keeps its
     * shape and its places, and no old pixel coordinate is ever reused in the new board.
     *
     * The map's own rectangle ([frame], or the whole board while it fills it) is what is fitted
     * into the new board, and the fitted rectangle is kept as the map's frame: fitting to another
     * window and back derives the same rectangle from the saved board's own shape every time, so
     * twenty window changes move no point by more than float rounding (BoardFitTest).
     */
    fun rescale(state: GrowingMapSnapshot, width: Float, height: Float): GrowingMapSnapshot {
        if (state.width <= 0f || state.height <= 0f || width <= 0f || height <= 0f) {
            return state.copy(width = width, height = height)
        }
        val from = state.frame ?: Area(0f, 0f, state.width, state.height)
        val to = Area(0f, 0f, width, height)
        if (state.width == width && state.height == height && state.frame == null) return state
        if (BoardFit.same(from, to)) return state.copy(width = width, height = height, frame = null)
        val f = BoardFit.between(from, to)
        val mapped = f.map(from)
        fun s(stroke: Stroke) = f.map(stroke)
        fun p(place: MapPlace) = place.copy(strokes = place.strokes.map { s(it) }, rumour = place.rumour.map { s(it) })
        return state.copy(
            coast = state.coast.map { s(it) },
            places = state.places.map { p(it) },
            width = width,
            height = height,
            frame = if (mapped.isCloseTo(to)) null else mapped,
        )
    }

    /** The lines of the step being played in [state], from its committed map. */
    fun stepLines(state: GrowingMapSnapshot): List<Stroke> = when (state.step) {
        MapStep.COAST -> state.coast
        MapStep.PLACE -> state.places.lastOrNull()?.strokes ?: emptyList()
        MapStep.RUMOUR -> state.places.lastOrNull()?.rumour ?: emptyList()
        MapStep.NAMING -> emptyList()
    }

    /** How far apart the two ends of the coast may be, as a share of the shorter board side. */
    const val COAST_CLOSE_SHARE = 0.04f

    /**
     * The coast is one line that comes back to where it started: the pen's last point lies within
     * [COAST_CLOSE_SHARE] of the shorter board side of its first point. Anything else is a line
     * still open and the coast is refused at Done.
     */
    fun coastClosed(strokes: List<Stroke>, width: Float, height: Float): Boolean {
        val line = strokes.singleOrNull() ?: return false
        val points = line.points
        if (points.size < 3) return false
        val a = points.first()
        val b = points.last()
        val dx = b.x - a.x
        val dy = b.y - a.y
        val tolerance = maxOf(minOf(width, height) * COAST_CLOSE_SHARE, 1f)
        return dx * dx + dy * dy <= tolerance * tolerance
    }
}

object GrowingMapCodec : StateCodec<GrowingMapSnapshot> {
    override val gameId = "growingMap"

    override fun encode(state: GrowingMapSnapshot): Json = obj(
        "step" to Json.Str(state.step.name),
        "target" to Json.Num(state.target.toDouble()),
        "width" to Json.Num(state.width.toDouble()),
        "height" to Json.Num(state.height.toDouble()),
        "growId" to Json.Num(state.growId.toDouble()),
        "growTitle" to Json.Str(state.growTitle),
        "frame" to (state.frame?.toJson() ?: Json.Null),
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
        val growId = when (val g = o.fields["growId"]) {
            null -> -1L
            is Json.Num -> {
                require(g.value == Math.floor(g.value)) { "growing picture id is not a whole number" }
                g.value.toLong()
            }
            else -> throw IllegalArgumentException("growing picture id is not a number")
        }
        val growTitle = when (val g = o.fields["growTitle"]) {
            null -> ""
            is Json.Str -> g.value
            else -> throw IllegalArgumentException("growing picture title is not text")
        }
        require(growId >= -1L) { "bad growing picture id" }
        val frame = (o.fields["frame"] as? Json.Obj)?.toArea()?.also { f ->
            require(f.width > 0f && f.height > 0f && f.left.isFinite() && f.top.isFinite() && f.right.isFinite() && f.bottom.isFinite()) {
                "bad map frame"
            }
        }
        require(GrowingMapRules.validTarget(target)) { "growing map target out of range: $target" }
        require(places.size <= target) { "more places than the round's target" }
        require(width >= 0f && height >= 0f && width.isFinite() && height.isFinite()) { "bad map size" }
        require(step == MapStep.COAST || (width > 0f && height > 0f)) { "a place needs a board size" }
        val strokes = coast + places.flatMap { it.strokes + it.rumour }
        require(strokes.all { s -> s.points.all { it.x.isFinite() && it.y.isFinite() && it.pressure.isFinite() } }) {
            "a stroke point is not a number"
        }
        // The coast is one line and comes before any place.
        require(coast.size <= GrowingMapRules.COAST_LINES) { "the coast is one line" }
        require(step == MapStep.COAST || places.isNotEmpty()) { "a place step needs a place" }
        require(step != MapStep.COAST || places.isEmpty()) { "the coast comes before any place" }
        require(step == MapStep.COAST || coast.size == 1) { "a place needs the coast" }
        require(step != MapStep.NAMING || places.size >= target) { "naming needs every place" }
        require(step != MapStep.NAMING || GrowingMapRules.coastClosed(coast, width, height)) {
            "a finished map has a closed coast"
        }
        // The last place of the round is drawn and rumoured while places.size already equals target.
        // Every place before the one being drawn has its lines and its rumour; in the rumour step
        // the place has its lines, and at naming every place has both.
        val complete = { place: MapPlace -> place.strokes.isNotEmpty() && place.rumour.isNotEmpty() }
        require(places.dropLast(1).all { complete(it) }) { "an earlier place has no lines or no rumour" }
        require(step != MapStep.RUMOUR || places.last().strokes.isNotEmpty()) { "the rumour needs a drawing" }
        require(step != MapStep.NAMING || places.all { complete(it) }) { "naming needs every place drawn and rumoured" }
        return GrowingMapSnapshot(coast, places, step, target, width, height, growId, growTitle, frame)
    }
}

/**
 * A small number in a circle set onto the map: the circle's square box in board coordinates, its
 * top-left corner [x], [y] and the box side [size] (the circle's diameter).
 */
data class NumberSpot(val place: Int, val x: Float, val y: Float, val size: Float) {
    val centreX: Float get() = x + size / 2f
    val centreY: Float get() = y + size / 2f
    val radius: Float get() = size / 2f
}

/** A place's ink in board coordinates: the smallest box that holds all of its points. */
data class InkBox(val minX: Float, val minY: Float, val maxX: Float, val maxY: Float) {
    fun centreX(): Float = (minX + maxX) / 2f
    fun centreY(): Float = (minY + maxY) / 2f
    /** How far (px, px) is from this box; 0 inside it. */
    fun distance(px: Float, py: Float): Float {
        val dx = maxOf(minX - px, 0f, px - maxX)
        val dy = maxOf(minY - py, 0f, py - maxY)
        return kotlin.math.hypot(dx.toDouble(), dy.toDouble()).toFloat()
    }
}

/**
 * Where the number of each finished place sits: inside a small white circle beside its place.
 * The circle's box is [NumberSpot.size] high and wide. Three rules hold at every spot when the
 * board allows it: the circle touches no ink, it touches no other number's circle, and its centre
 * is nearer to its own place than to any other place. Rings of candidate spots circle the place's
 * own bounding box — the eight positions right, left, above, below and the four corners — and the
 * cheapest candidate wins: leaving the board costs the most, a broken rule the next most, and the
 * distance from the own place is the tie-break.
 */
object GrowingMapNumbers {

    /** The circle's diameter for a board: 6 % of its shorter side. */
    fun sizeFor(width: Float, height: Float): Float = minOf(width, height) * 0.06f

    /** The numbered places with their spots, in board coordinates. */
    fun spots(state: GrowingMapSnapshot): List<NumberSpot> {
        val size = sizeFor(state.width, state.height)
        val ink = InkIndex(state)
        val boxes = state.places.map { inkBox(it.strokes) }
        val placed = ArrayList<NumberSpot>()
        for (index in GrowingMapRules.numberedPlaces(state)) {
            val points = state.places[index].strokes.flatMap { it.points }
            if (points.isEmpty()) {
                placed.add(NumberSpot(index, 0f, 0f, size))
                continue
            }
            val own = boxes[index] ?: continue
            val (x, y) = pick(own, boxes, placed, size, state.width, state.height, ink)
            placed.add(NumberSpot(index, x, y, size))
        }
        return placed
    }

    /** The box of one place's strokes, or null when there are none. */
    private fun inkBox(strokes: List<Stroke>): InkBox? {
        val points = strokes.flatMap { it.points }
        if (points.isEmpty()) return null
        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        for (p in points) {
            minX = minOf(minX, p.x); minY = minOf(minY, p.y)
            maxX = maxOf(maxX, p.x); maxY = maxOf(maxY, p.y)
        }
        return InkBox(minX, minY, maxX, maxY)
    }

    /**
     * The spot around [own]: every ring of [RINGS] gaps with its eight positions is tried and the
     * cheapest wins, ties going to the earlier ring. The circle is tested as its square box padded
     * by 0.3 x [size] on every side, which also covers the wider two-digit number.
     */
    fun pick(
        own: InkBox, boxes: List<InkBox?>, placed: List<NumberSpot>,
        size: Float, boardW: Float, boardH: Float, ink: InkIndex,
    ): Pair<Float, Float> {
        val cx = own.centreX()
        val cy = own.centreY()
        var bestX = own.maxX + size * 0.35f
        var bestY = cy - size / 2f
        var bestCost = Float.MAX_VALUE
        for (ring in RINGS) {
            val gap = size * ring
            val leftX = own.minX - gap - size
            val rightX = own.maxX + gap
            val aboveY = own.minY - gap - size
            val belowY = own.maxY + gap
            val midY = cy - size / 2f
            val upperY = own.minY - size * 0.5f
            val lowerY = own.maxY + size * 0.5f - size
            val midX = cx - size / 2f
            for (i in 0 until 8) {
                val x = when (i) { 0, 4, 6 -> rightX; 1, 5, 7 -> leftX; else -> midX }
                val y = when (i) { 0, 1 -> midY; 2 -> aboveY; 3 -> belowY; 4, 5 -> upperY; else -> lowerY }
                val cost = costAt(x, y, size, boardW, boardH, ink, own, boxes, placed)
                if (cost < bestCost) {
                    bestCost = cost
                    bestX = x
                    bestY = y
                }
            }
        }
        return bestX to bestY
    }

    private val RINGS = floatArrayOf(0.35f, 0.9f, 1.7f, 2.8f, 4.2f, 6f)

    /** Leaving the board costs the most, then a broken rule; the own distance breaks ties. */
    private const val OUTSIDE = 1e9f
    private const val RULE = 1e7f
    /** Two number circles stay this many diameters apart: they never touch. */
    private const val NUMBER_GAP = 1.15f

    private fun costAt(
        x: Float, y: Float, size: Float, boardW: Float, boardH: Float, ink: InkIndex,
        own: InkBox, boxes: List<InkBox?>, placed: List<NumberSpot>,
    ): Float {
        var cost = 0f
        val outX = maxOf(0f, -x) + maxOf(0f, x + size - boardW)
        val outY = maxOf(0f, -y) + maxOf(0f, y + size - boardH)
        if (boardW > 0f && boardH > 0f && (outX > 0f || outY > 0f)) cost += OUTSIDE + outX + outY
        val m = size * 0.3f
        val left = x - m; val top = y - m; val right = x + size + m; val bottom = y + size + m
        cost += ink.strokesCrossing(left, top, right, bottom) * RULE
        val cx = x + size / 2f
        val cy = y + size / 2f
        for (s in placed) {
            val dx = cx - s.centreX
            val dy = cy - s.centreY
            val need = size * NUMBER_GAP
            if (dx * dx + dy * dy < need * need) cost += RULE
        }
        // Nearer to its own place than to any other: a candidate that is closer to another
        // place's ink than to its own breaks the rule.
        val ownD = own.distance(cx, cy)
        var nearer = 0
        for (b in boxes) {
            if (b == null || b === own) continue
            if (b.distance(cx, cy) <= ownD + 1e-3f) nearer++
        }
        cost += nearer * RULE
        return cost + ownD
    }

    /**
     * Every stroke of the map once as flat segment arrays (with each segment's own bounding box),
     * so the spot search allocates nothing and skips a segment that is nowhere near the box.
     */
    class InkIndex(state: GrowingMapSnapshot) {
        private val x0: FloatArray
        private val y0: FloatArray
        private val x1: FloatArray
        private val y1: FloatArray
        private val segMinX: FloatArray
        private val segMinY: FloatArray
        private val segMaxX: FloatArray
        private val segMaxY: FloatArray
        /** Segment range [starts[s], starts[s + 1]) of stroke s. */
        private val starts: IntArray
        private val strokes: Int

        init {
            val all = state.coast + state.places.flatMap { it.strokes }
            var count = 0
            for (stroke in all) count += maxOf(1, stroke.points.size - 1)
            x0 = FloatArray(count); y0 = FloatArray(count); x1 = FloatArray(count); y1 = FloatArray(count)
            segMinX = FloatArray(count); segMinY = FloatArray(count); segMaxX = FloatArray(count); segMaxY = FloatArray(count)
            starts = IntArray(all.size + 1)
            var at = 0
            all.forEachIndexed { s, stroke ->
                starts[s] = at
                val points = stroke.points
                if (points.isNotEmpty()) {
                    if (points.size == 1) {
                        add(at++, points[0], points[0])
                    } else {
                        for (i in 1 until points.size) add(at++, points[i - 1], points[i])
                    }
                }
            }
            starts[all.size] = at
            strokes = all.size
        }

        private fun add(at: Int, a: InkPoint, b: InkPoint) {
            x0[at] = a.x; y0[at] = a.y; x1[at] = b.x; y1[at] = b.y
            segMinX[at] = minOf(a.x, b.x); segMaxX[at] = maxOf(a.x, b.x)
            segMinY[at] = minOf(a.y, b.y); segMaxY[at] = maxOf(a.y, b.y)
        }

        /** How many strokes touch the rectangle. */
        fun strokesCrossing(left: Float, top: Float, right: Float, bottom: Float): Int {
            var hits = 0
            for (s in 0 until strokes) {
                for (i in starts[s] until starts[s + 1]) {
                    if (segMaxX[i] < left || segMinX[i] > right || segMaxY[i] < top || segMinY[i] > bottom) continue
                    if (crosses(x0[i], y0[i], x1[i], y1[i], left, top, right, bottom)) { hits++; break }
                }
            }
            return hits
        }

        /** Does the segment a-b touch the rectangle (Liang-Barsky clipping)? A single point is a dot. */
        private fun crosses(ax: Float, ay: Float, bx: Float, by: Float, left: Float, top: Float, right: Float, bottom: Float): Boolean {
            if (ax == bx && ay == by) return ax >= left && ax <= right && ay >= top && ay <= bottom
            var t0 = 0f
            var t1 = 1f
            val dx = bx - ax
            val dy = by - ay
            // edge 1: -dx * t <= ax - left
            var p = -dx; var q = ax - left
            if (p == 0f) { if (q < 0f) return false } else {
                val u = q / p
                if (p < 0f) { if (u > t1) return false; if (u > t0) t0 = u } else { if (u < t0) return false; if (u < t1) t1 = u }
            }
            if (t0 > t1) return false
            // edge 2: dx * t <= right - ax
            p = dx; q = right - ax
            if (p == 0f) { if (q < 0f) return false } else {
                val u = q / p
                if (p < 0f) { if (u > t1) return false; if (u > t0) t0 = u } else { if (u < t0) return false; if (u < t1) t1 = u }
            }
            if (t0 > t1) return false
            // edge 3: -dy * t <= ay - top
            p = -dy; q = ay - top
            if (p == 0f) { if (q < 0f) return false } else {
                val u = q / p
                if (p < 0f) { if (u > t1) return false; if (u > t0) t0 = u } else { if (u < t0) return false; if (u < t1) t1 = u }
            }
            if (t0 > t1) return false
            // edge 4: dy * t <= bottom - ay
            p = dy; q = bottom - ay
            if (p == 0f) { if (q < 0f) return false } else {
                val u = q / p
                if (p < 0f) { if (u > t1) return false; if (u > t0) t0 = u } else { if (u < t0) return false; if (u < t1) t1 = u }
            }
            return t0 <= t1
        }
    }
}

/** A finished map as a gallery picture: the drawing itself, plus the small texts set onto it. */
data class MapPicture(val layers: List<DrawnStroke>, val notes: List<PictureNote>)

/**
 * Composes a finished map into a gallery picture: the map with its numbers uses the full width of
 * the picture in a band that keeps the board's own shape, and the rumours sit below it as a
 * numbered list with large handwriting. Up to eight rumours take one column; a grown map with more
 * (up to sixteen) takes two columns of eight, so every rumour keeps the same large size. The
 * numbers of the list are the places' numbers, so every rumour reads with its own place.
 */
object GrowingMapCompose {

    /** Up to this many rumours take one column; a grown map (up to 16) takes two columns of eight. */
    const val COLUMN_RUMOURS = 8

    /** The picture's side padding, as a share of its width. */
    private const val PAD = 0.015f

    /** One rumour row's height, as a share of the picture width: the handwriting gets room to read. */
    private const val ROW = 0.105f

    /** The heading's band, as a share of the picture width. */
    private const val HEADING = 0.062f

    /**
     * A board that never got a size is treated as the picture's own width square, everywhere:
     * the band height, the scale and the number circles all use this one copy.
     */
    private fun sized(state: GrowingMapSnapshot, w: Float): GrowingMapSnapshot =
        if (state.width > 0f && state.height > 0f) state else state.copy(width = w, height = w)

    /**
     * The map band's height: the board's own shape at the picture's full width, so the map fills
     * the width on every board shape (a phone's board is taller than wide) and is never stretched.
     */
    private fun mapBandHeight(state: GrowingMapSnapshot, pictureWidth: Float): Float {
        val board = sized(state, pictureWidth)
        return pictureWidth * (1f - 2f * PAD) * board.height / board.width
    }

    /**
     * Where the map band ends in a picture [pictureWidth] wide and [pictureHeight] tall (the
     * rumour list starts below it). [heading] must match what the caller passes to [compose]: a
     * heading only takes room in the list when there are rumours. The height defaults to
     * [heightFor]; pass the composed height to ask about a shorter picture.
     */
    fun mapBandBottom(
        state: GrowingMapSnapshot,
        pictureWidth: Float,
        heading: Boolean,
        pictureHeight: Float = -1f,
    ): Float {
        val h = if (pictureHeight > 0f) pictureHeight else heightFor(state, pictureWidth)
        val f = frame(state, pictureWidth, h, if (heading) "heading" else "")
        return f.areaTop + f.areaH
    }

    /** The picture height the map needs: the full-width map band and one large row per rumour. */
    fun heightFor(state: GrowingMapSnapshot, pictureWidth: Float): Float {
        val w = pictureWidth
        val rumoured = state.places.count { it.rumour.isNotEmpty() }
        val base = w * PAD * 2f + mapBandHeight(state, w)
        if (rumoured == 0) return base
        val columns = if (rumoured > COLUMN_RUMOURS) 2 else 1
        val rows = (rumoured + columns - 1) / columns
        return base + w * PAD + w * HEADING + rows * w * ROW
    }

    /** One picture's layout: the map band and how the rumour list below it divides. */
    private class Frame(
        val areaTop: Float, val areaLeft: Float, val areaW: Float, val areaH: Float,
        val headingH: Float, val columns: Int, val rows: Int,
        val rumoured: List<IndexedValue<MapPlace>>,
    )

    /**
     * The one place the band's height and the list's room are worked out, for [compose] and
     * [mapBandBottom] alike. The band is the map's full-width band unless the picture is shorter
     * than [heightFor] needs: then the rows below keep at least half a row each, and a picture
     * with no rumour list gives the band everything but the side padding.
     */
    private fun frame(state: GrowingMapSnapshot, w: Float, h: Float, heading: String): Frame {
        val rumoured = state.places.withIndex().filter { it.value.rumour.isNotEmpty() }
        val columns = if (rumoured.size > COLUMN_RUMOURS) 2 else 1
        val rows = if (rumoured.isEmpty()) 0 else (rumoured.size + columns - 1) / columns
        val headingH = if (rumoured.isNotEmpty() && heading.isNotBlank()) w * HEADING else 0f
        val listNeeds = if (rows == 0) 0f else w * PAD + headingH + rows * w * ROW * 0.5f
        val areaTop = w * PAD
        val areaH = minOf(mapBandHeight(state, w), maxOf(h - w * PAD * 2f - listNeeds, 0f))
        return Frame(areaTop, w * PAD, w * (1f - 2f * PAD), areaH, headingH, columns, rows, rumoured)
    }

    fun compose(
        state: GrowingMapSnapshot,
        pictureWidth: Float,
        pictureHeight: Float,
        heading: String = "",
    ): MapPicture {
        require(pictureWidth > 0f && pictureHeight > 0f) { "a picture needs a positive size" }
        val w = pictureWidth
        val h = pictureHeight
        // A board that never got a size is treated as the picture's own width square, everywhere
        // (band height, scale and the number circles), so the map still fills the width.
        val board = sized(state, w)
        val boardW = board.width
        val boardH = board.height
        val layers = ArrayList<DrawnStroke>()
        val notes = ArrayList<PictureNote>()

        // The map band: the full width, the board's own shape, scaled together so places keep their places.
        val f = frame(state, w, h, heading)
        val rumoured = f.rumoured
        val rows = f.rows
        val headingH = f.headingH
        val areaTop = f.areaTop
        val areaH = f.areaH
        val areaLeft = f.areaLeft
        val areaW = f.areaW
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
        for (spot in GrowingMapNumbers.spots(board)) {
            notes.add(
                PictureNote(
                    x = mapX(spot.x),
                    y = mapY(spot.y + spot.size * 0.78f),
                    text = (spot.place + 1).toString(),
                    size = spot.size * scale / h,
                ),
            )
        }

        // The rumour list below the map: one column, or two columns of eight for a grown map.
        if (rumoured.isNotEmpty()) {
            val listTop = areaTop + areaH + w * PAD
            if (heading.isNotBlank()) {
                val headingSize = w * 0.040f
                // A picture too short for the heading does not get one drawn outside itself.
                if (listTop + headingSize <= h) {
                    notes.add(
                        PictureNote(
                            x = w * 0.03f,
                            y = listTop + headingSize,
                            text = heading,
                            size = headingSize / h,
                        ),
                    )
                }
            }
            val rowsTop = listTop + headingH
            val rowH = ((h - w * PAD - rowsTop) / rows).coerceAtLeast(0f)
            val colW = w / f.columns
            // Rows with no height left (a picture far shorter than [heightFor]) are dropped:
            // their numbers would sit below the picture or on top of each other.
            if (rowH > 0f) rumoured.forEachIndexed { i, (index, place) ->
                val colLeft = (i / rows) * colW
                val top = rowsTop + (i % rows) * rowH
                val label = (index + 1).toString()
                // Two digits (places 10..16) need a narrower size and their own room in the column,
                // so the number never runs into the rumour ink beside it.
                val numberSize = maxOf(
                    0f,
                    minOf(rowH * 0.42f, w * 0.03f * if (label.length > 1) 0.72f else 1f),
                )
                val numberX = colLeft + w * 0.03f
                notes.add(
                    PictureNote(
                        x = numberX,
                        y = top + rowH * 0.5f + numberSize * 0.36f,
                        text = label,
                        size = numberSize / h,
                    ),
                )
                // Outfit digits are about 0.6 em wide; 0.78 em each leaves a gap to the handwriting.
                val numberRight = numberX + numberSize * 0.78f * label.length + w * 0.006f
                val rumourLeft = maxOf(colLeft + colW * 0.11f, numberRight)
                addFitted(
                    layers, place.rumour,
                    left = rumourLeft, top = top + rowH * 0.10f,
                    boxW = (colLeft + colW * 0.97f - rumourLeft).coerceAtLeast(0f), boxH = rowH * 0.80f,
                )
            }
        }
        return MapPicture(layers, notes)
    }

    private fun scaled(stroke: Stroke, offX: Float, offY: Float, scale: Float): Stroke =
        Stroke(stroke.points.map { p -> InkPoint(offX + p.x * scale, offY + p.y * scale, p.pressure) })

    /**
     * Draws a group of strokes fitted into a box, aligned to its left edge. A rumour row is much
     * taller than the thin handwritten line drawn on the board, so the line is scaled up to fill
     * its box width (up to 4x), never only shrunken.
     */
    private fun addFitted(layers: MutableList<DrawnStroke>, source: List<Stroke>, left: Float, top: Float, boxW: Float, boxH: Float) {
        if (boxW <= 0f || boxH <= 0f) return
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
        val scale = minOf(boxW / bw, boxH / bh, 4f)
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
