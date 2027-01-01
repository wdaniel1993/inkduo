package io.github.wdaniel1993.inkduo.core.data

import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.DrawnStroke
import io.github.wdaniel1993.inkduo.core.game.InkStyle
import io.github.wdaniel1993.inkduo.core.ink.InkPoint
import io.github.wdaniel1993.inkduo.core.ink.Stroke

/**
 * Stored format versions; a file carrying another version is refused (read as "nothing stored").
 * Sessions: 2 — the grid games inset their boards, so a stored board area from version 1 no
 * longer fits. Gallery: 1 — the picture format has never changed, so old galleries keep loading.
 */
const val SESSION_VERSION = 2
const val GALLERY_VERSION = 1

/** A game's own state <-> JSON. Kept apart so the Game interface stays the four methods of the spec. */
interface StateCodec<S> {
    val gameId: String
    fun encode(state: S): Json
    fun decode(json: Json): S
}

fun Area.toJson(): Json = obj(
    "left" to Json.Num(left.toDouble()),
    "top" to Json.Num(top.toDouble()),
    "right" to Json.Num(right.toDouble()),
    "bottom" to Json.Num(bottom.toDouble()),
)

fun Json.Obj.toArea(): Area = Area(float("left"), float("top"), float("right"), float("bottom"))

fun Stroke.toJson(): Json = arr(points.map { p ->
    arr(listOf(Json.Num(p.x.toDouble()), Json.Num(p.y.toDouble()), Json.Num(p.pressure.toDouble())))
})

fun Json.toStroke(): Stroke {
    val points = (this as Json.Arr).items.map { item ->
        val p = (item as Json.Arr).items
        InkPoint((p[0] as Json.Num).value.toFloat(), (p[1] as Json.Num).value.toFloat(), (p[2] as Json.Num).value.toFloat())
    }
    return Stroke(points)
}

fun DrawnStroke.toJson(): Json = obj("style" to Json.Str(style.name), "points" to stroke.toJson())

fun Json.toDrawnStroke(): DrawnStroke {
    val o = this as Json.Obj
    return DrawnStroke(InkStyle.valueOf(o.str("style")), o.fields.getValue("points").toStroke())
}

fun List<DrawnStroke>.toJson(): Json = arr(map { it.toJson() })

fun Json.toDrawnStrokes(): List<DrawnStroke> = (this as Json.Arr).items.map { it.toDrawnStroke() }

/** One undo step as stored: the game state before a move and the committed stroke count then. */
data class UndoSnapshot(val state: Json, val ink: Int)

/**
 * What survives a restart: the game in progress, its logical state, the committed ink, and for
 * the lift-to-play games the undo history (absent in sessions saved before undo was stored).
 */
data class Session(
    val game: String,
    val state: Json,
    val ink: List<DrawnStroke> = emptyList(),
    val undo: List<UndoSnapshot> = emptyList(),
    /** True when the win point of this stored finished position is already in the running score. */
    val winCounted: Boolean = false,
    /** The Owl strength of a running game against Owl (null for two players and drawing games). */
    val level: String? = null,
)

/** The drawing games: their ink is always solid (dashed lines belong to the duels only). */
val DRAWING_GAMES = setOf("squiggle", "foldedMonster", "twoHalves", "blindPortrait", "oneLineEach", "growingMap")

/** Keeps the dashes of the duels, but shows an old dashed line of a drawing game as solid. */
fun solidInDrawingGames(game: String, layers: List<DrawnStroke>): List<DrawnStroke> =
    if (game in DRAWING_GAMES) layers.map { if (it.style == InkStyle.DASHED) it.copy(style = InkStyle.SOLID) else it } else layers

fun Session.toJson(): Json = obj(*buildList {
    add("version" to Json.Num(SESSION_VERSION.toDouble()))
    add("game" to Json.Str(game))
    add("state" to state)
    add("ink" to ink.toJson())
    add("undo" to arr(undo.map { obj("state" to it.state, "ink" to Json.Num(it.ink.toDouble())) }))
    add("winCounted" to Json.Bool(winCounted))
    level?.let { add("level" to Json.Str(it)) }
}.toTypedArray())

fun Json.toSession(): Session {
    val o = this as Json.Obj
    val version = o.int("version")
    require(version == SESSION_VERSION) { "unsupported session version $version" }
    val game = o.str("game")
    val ink = solidInDrawingGames(game, o.arr("ink").toDrawnStrokes())
    // A snapshot that does not decode (or whose ink count is out of range) is dropped, not fatal.
    val undo = (o.fields["undo"] as? Json.Arr)?.items?.mapNotNull { item ->
        val entry = item as? Json.Obj ?: return@mapNotNull null
        runCatching { UndoSnapshot(entry.obj("state"), entry.int("ink")) }
            .getOrNull()
            ?.takeIf { it.ink in 0..ink.size }
    } ?: emptyList()
    val winCounted = (o.fields["winCounted"] as? Json.Bool)?.value ?: false
    val level = (o.fields["level"] as? Json.Str)?.value
    return Session(game, o.obj("state"), ink, undo, winCounted, level)
}

/**
 * A small text set onto a gallery picture (the place numbers and rumour numbers of a Growing
 * Map): [x], [y] is the start of the text's baseline in picture pixels, [size] its height as a
 * fraction of the picture height.
 */
data class PictureNote(val x: Float, val y: Float, val text: String, val size: Float = 0.03f)

/**
 * A finished picture in the gallery. [width] and [height] are the board size it was drawn on,
 * so the same strokes can be rendered on a page, in the gallery or into a PNG.
 */
data class GalleryPicture(
    val id: Long,
    val game: String,
    val title: String,
    val createdAt: Long,
    val width: Float,
    val height: Float,
    val layers: List<DrawnStroke>,
    /** Optional small captions per band (What Is It?: who drew, who guessed). */
    val labels: List<String> = emptyList(),
    /** Small texts set onto the picture (the numbers of a Growing Map). */
    val notes: List<PictureNote> = emptyList(),
    /** The map behind a Growing Map picture, kept so the map can keep growing from the gallery. */
    val map: GrowingMapSnapshot? = null,
)

fun GalleryPicture.toJson(): Json = obj(
    "id" to Json.Num(id.toDouble()),
    "game" to Json.Str(game),
    "title" to Json.Str(title),
    "createdAt" to Json.Num(createdAt.toDouble()),
    "width" to Json.Num(width.toDouble()),
    "height" to Json.Num(height.toDouble()),
    "layers" to layers.toJson(),
    "labels" to arr(labels.map { Json.Str(it) }),
    "notes" to arr(notes.map { note ->
        obj(
            "x" to Json.Num(note.x.toDouble()),
            "y" to Json.Num(note.y.toDouble()),
            "text" to Json.Str(note.text),
            "size" to Json.Num(note.size.toDouble()),
        )
    }),
    "map" to (map?.let { GrowingMapCodec.encode(it) } ?: Json.Null),
)

fun Json.toGalleryPicture(): GalleryPicture {
    val o = this as Json.Obj
    val labels = ((o.fields["labels"] as? Json.Arr)?.items ?: emptyList()).mapNotNull { (it as? Json.Str)?.value }
    val notes = ((o.fields["notes"] as? Json.Arr)?.items ?: emptyList()).map { item ->
        val n = item as Json.Obj
        PictureNote(n.float("x"), n.float("y"), n.str("text"), n.float("size"))
    }
    val map = (o.fields["map"] as? Json.Obj)?.let { GrowingMapCodec.decode(it) }
    val picture = GalleryPicture(
        id = o.long("id"),
        game = o.str("game"),
        title = o.str("title"),
        createdAt = o.long("createdAt"),
        width = o.float("width"),
        height = o.float("height"),
        layers = o.arr("layers").toDrawnStrokes(),
        labels = labels,
        notes = notes,
        map = map,
    ).let { picture -> picture.copy(layers = solidInDrawingGames(picture.game, picture.layers)) }
    require(picture.width > 0f && picture.height > 0f && picture.width.isFinite() && picture.height.isFinite()) {
        "a picture needs a positive canvas size"
    }
    return picture
}

fun encodeGallery(pictures: List<GalleryPicture>): Json = obj(
    "version" to Json.Num(GALLERY_VERSION.toDouble()),
    "pictures" to arr(pictures.map { it.toJson() }),
)

fun decodeGallery(json: Json): List<GalleryPicture> {
    val o = json as Json.Obj
    val version = o.int("version")
    require(version == GALLERY_VERSION) { "unsupported gallery version $version" }
    return o.arr("pictures").items.map { it.toGalleryPicture() }
}
