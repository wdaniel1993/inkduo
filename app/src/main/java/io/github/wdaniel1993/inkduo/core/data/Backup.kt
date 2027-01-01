package io.github.wdaniel1993.inkduo.core.data

import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.DrawnStroke
import io.github.wdaniel1993.inkduo.core.ink.InkPoint
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import java.io.PushbackReader
import java.io.Reader
import java.io.Writer

/**
 * Backup of the gallery: all pictures with their titles in one self-describing JSON file
 * (`app`, `kind`, `gallery`). It is written and read through the Android file picker, so no
 * storage permission is needed.
 *
 * Export rounds every coordinate to 2 decimals and writes that decimal text (so a point is about
 * 20 characters, not 57). Import reads the file as a stream, one picture at a time. Merging
 * compares the drawing itself — id and title are ignored — with the same rounding, so a renamed
 * picture is the same picture and a changed id does not make it new; the title on the tablet is
 * kept. Anything the app exports is importable; a file past [MAX_CHARS] is reported as too big.
 */
object Backup {
    const val APP = "inkduo"
    const val KIND = "pictures"

    /** A file above this size is refused with the "too big" message, not "not a backup". */
    const val MAX_CHARS = 64L * 1024 * 1024

    class TooBigException : java.io.IOException("the backup file is too big")

    // ---------- export ----------

    /** Writes the backup as a stream: wrapper and pictures one after another; nothing holds the file. */
    fun write(pictures: List<GalleryPicture>, out: Writer) {
        val w = if (out is java.io.BufferedWriter) out else out.buffered()
        w.write("{\"app\":\"")
        w.write(APP)
        w.write("\",\"kind\":\"")
        w.write(KIND)
        w.write("\",\"gallery\":{\"version\":")
        w.write(GALLERY_VERSION.toString())
        w.write(",\"pictures\":[")
        pictures.forEachIndexed { i, picture ->
            if (i > 0) w.write(",")
            w.write(pictureJson(picture))
        }
        w.write("]}}")
        w.flush()
    }

    fun encode(pictures: List<GalleryPicture>): String {
        val sw = java.io.StringWriter()
        write(pictures, sw)
        return sw.toString()
    }

    /** A point coordinate rounded to 2 decimals (the precision the export keeps). */
    private fun r2(v: Float): Float = Math.round(v * 100.0).toFloat() / 100f

    /** Note sizes are fractions of the picture height: 4 decimals keep their rounding exact. */
    private fun r4(v: Float): Float = Math.round(v * 10000.0).toFloat() / 10000f

    /** The rounded value as clean decimal text: 512.34, 12, 0.12 — never 512.3400268554688. */
    internal fun decimal(v: Float): String {
        val hundredths = Math.round(v * 100.0)
        if (hundredths == 0L) return "0"
        val sign = if (hundredths < 0) "-" else ""
        val abs = Math.abs(hundredths)
        val whole = abs / 100
        val frac = (abs % 100).toInt()
        return if (frac == 0) "$sign$whole" else "$sign$whole.${if (frac < 10) "0$frac" else "$frac"}"
    }

    /** A note's size as clean decimal text to 4 places: 0.0175, 0.03, 0.25. */
    internal fun decimal4(v: Float): String {
        val units = Math.round(v * 10000.0)
        if (units == 0L) return "0"
        val sign = if (units < 0) "-" else ""
        val abs = Math.abs(units)
        val whole = abs / 10000
        val frac = (abs % 10000).toInt()
        if (frac == 0) return "$sign$whole"
        val digits = frac.toString().padStart(4, '0').trimEnd('0')
        return "$sign$whole.$digits"
    }

    /** One picture as JSON text, coordinates written as rounded decimals. */
    private fun pictureJson(p: GalleryPicture, w: java.lang.StringBuilder = java.lang.StringBuilder(256)): String {
        val sb = w
        sb.setLength(0)
        sb.append("{\"id\":").append(p.id)
        sb.append(",\"game\":").append(Json.Str(p.game).stringify())
        sb.append(",\"title\":").append(Json.Str(p.title).stringify())
        sb.append(",\"createdAt\":").append(p.createdAt)
        sb.append(",\"width\":").append(decimal(r2(p.width)))
        sb.append(",\"height\":").append(decimal(r2(p.height)))
        if (p.labels.isNotEmpty()) {
            sb.append(",\"labels\":[")
            p.labels.forEachIndexed { i, l ->
                if (i > 0) sb.append(',')
                sb.append(Json.Str(l).stringify())
            }
            sb.append("]")
        }
        if (p.notes.isNotEmpty()) {
            sb.append(",\"notes\":[")
            p.notes.forEachIndexed { i, note ->
                if (i > 0) sb.append(',')
                sb.append("{\"x\":").append(decimal(note.x))
                sb.append(",\"y\":").append(decimal(note.y))
                sb.append(",\"text\":").append(Json.Str(note.text).stringify())
                sb.append(",\"size\":").append(decimal4(note.size)).append('}')
            }
            sb.append("]")
        }
        p.map?.let { map ->
            sb.append(",\"map\":")
            mapJson(map, sb)
        }
        sb.append(",\"layers\":[")
        p.layers.forEachIndexed { li, layer ->
            if (li > 0) sb.append(',')
            sb.append("{\"style\":").append(Json.Str(layer.style.name).stringify()).append(",\"points\":[")
            layer.stroke.points.forEachIndexed { pi, pt ->
                if (pi > 0) sb.append(',')
                sb.append('[').append(decimal(pt.x)).append(',').append(decimal(pt.y)).append(',').append(decimal(pt.pressure)).append(']')
            }
            sb.append("]}")
        }
        sb.append("]}")
        return sb.toString()
    }

    /** The shared map of a Growing Map picture with rounded coordinates, as compact JSON text. */
    private fun mapJson(map: GrowingMapSnapshot, sb: java.lang.StringBuilder) {
        sb.append("{\"step\":").append(Json.Str(map.step.name).stringify())
        sb.append(",\"target\":").append(map.target)
        sb.append(",\"width\":").append(decimal(map.width))
        sb.append(",\"height\":").append(decimal(map.height))
        sb.append(",\"frame\":")
        map.frame?.let { f ->
            sb.append("{\"left\":").append(decimal(f.left))
            sb.append(",\"top\":").append(decimal(f.top))
            sb.append(",\"right\":").append(decimal(f.right))
            sb.append(",\"bottom\":").append(decimal(f.bottom)).append('}')
        } ?: sb.append("null")
        sb.append(",\"coast\":[")
        plainStrokes(map.coast, sb)
        sb.append("],\"places\":[")
        map.places.forEachIndexed { i, place ->
            if (i > 0) sb.append(',')
            sb.append("{\"prompt\":").append(Json.Str(place.prompt).stringify()).append(",\"strokes\":[")
            plainStrokes(place.strokes, sb)
            sb.append("],\"rumour\":[")
            plainStrokes(place.rumour, sb)
            sb.append("]}")
        }
        sb.append("]}")
    }

    private fun plainStrokes(strokes: List<Stroke>, sb: java.lang.StringBuilder) {
        strokes.forEachIndexed { i, stroke ->
            if (i > 0) sb.append(',')
            sb.append('[')
            stroke.points.forEachIndexed { pi, pt ->
                if (pi > 0) sb.append(',')
                sb.append('[').append(decimal(pt.x)).append(',').append(decimal(pt.y)).append(',').append(decimal(pt.pressure)).append(']')
            }
            sb.append(']')
        }
    }

    /** The picture as it is exported: points (and the canvas size) rounded to 2 decimals. */
    fun rounded(p: GalleryPicture): GalleryPicture = p.copy(
        width = r2(p.width),
        height = r2(p.height),
        layers = p.layers.map { ds ->
            DrawnStroke(ds.style, Stroke(ds.stroke.points.map { InkPoint(r2(it.x), r2(it.y), r2(it.pressure)) }))
        },
        notes = p.notes.map { n -> n.copy(x = r2(n.x), y = r2(n.y), size = r4(n.size)) },
        map = p.map?.let { map ->
            fun round(stroke: Stroke) = Stroke(stroke.points.map { InkPoint(r2(it.x), r2(it.y), r2(it.pressure)) })
            map.copy(
                width = r2(map.width),
                frame = map.frame?.let { f -> Area(r2(f.left), r2(f.top), r2(f.right), r2(f.bottom)) },
                height = r2(map.height),
                coast = map.coast.map { round(it) },
                places = map.places.map { place ->
                    place.copy(strokes = place.strokes.map { round(it) }, rumour = place.rumour.map { round(it) })
                },
            )
        },
    )

    // ---------- import ----------

    /** Null when the text is not an inkduo picture backup (never throws). */
    fun decode(text: String): List<GalleryPicture>? = runCatching {
        val o = parseJson(text) as Json.Obj
        require(o.str("app") == APP && o.str("kind") == KIND) { "not an inkduo picture backup" }
        decodeGallery(o.obj("gallery"))
    }.getOrNull()

    /**
     * Reads the backup as a stream, one picture at a time, so a large file never sits in memory
     * as one string. Throws [TooBigException] past [maxChars]; null when it is not a backup.
     */
    fun read(input: Reader, maxChars: Long = MAX_CHARS): List<GalleryPicture>? {
        val r = PushbackReader(input.buffered(), 8)
        val c = Cursor(r, maxChars)
        return runCatching { readBackup(c) }.getOrElse { e -> if (e is TooBigException) throw e else null }
    }

    private class Cursor(private val r: PushbackReader, private val max: Long) {
        private var count = 0L
            private set
        /** Raw chars handed out (plus anything pushed back) — the size guard. */
        fun read(): Int {
            val ch = r.read()
            if (ch >= 0) {
                count++
                if (count > max) throw TooBigException()
            }
            return ch
        }

        fun unread(ch: Int) {
            r.unread(ch)
            count--
        }

        fun unread(s: String) {
            for (ch in s.reversed()) r.unread(ch.code)
            count -= s.length
        }

        fun skipWs(): Int {
            while (true) {
                val ch = read()
                if (ch != ' '.code && ch != '\n'.code && ch != '\r'.code && ch != '\t'.code) return ch
            }
        }

        /** Reads a JSON string (opening quote already consumed). */
        fun string(): String? {
            val sb = StringBuilder()
            while (true) {
                val ch = read()
                if (ch < 0) return null
                when (ch.toChar()) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        val e = read()
                        if (e < 0) return null
                        when (e.toChar()) {
                            'n' -> sb.append('\n')
                            't' -> sb.append('\t')
                            'r' -> sb.append('\r')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'u' -> {
                                val hex = buildString { repeat(4) { read().also { if (it >= 0) append(it.toChar()) } } }
                                sb.append(hex.toInt(16).toChar())
                            }
                            else -> sb.append(e.toChar())
                        }
                    }
                    else -> sb.append(ch.toChar())
                }
            }
        }

        /** Captures one JSON value as text (balanced braces/brackets, strings respected). */
        fun captureValue(): String? {
            val sb = StringBuilder()
            var depth = 0
            var inString = false
            var escape = false
            var first = true
            while (true) {
                val ch = if (first) skipWs() else read()
                first = false
                if (ch < 0) return if (sb.isEmpty()) null else sb.toString()
                val t = ch.toChar()
                if (inString) {
                    sb.append(t)
                    if (escape) escape = false
                    else if (t == '\\') escape = true
                    else if (t == '"') {
                        inString = false
                        if (depth == 0) return sb.toString()
                    }
                    continue
                }
                when (t) {
                    '"' -> { inString = true; sb.append(t) }
                    '{', '[' -> { depth++; sb.append(t) }
                    '}', ']' -> {
                        if (depth == 0) { unread(t.code); return sb.toString() }
                        sb.append(t); depth--
                        if (depth == 0) return sb.toString()
                    }
                    ',' -> {
                        if (depth == 0) { unread(','.code); return sb.toString() }
                        sb.append(t)
                    }
                    ' ', '\n', '\r', '\t' -> {
                        if (depth == 0) return sb.toString()
                        sb.append(t)
                    }
                    else -> sb.append(t)
                }
            }
        }
    }

    private fun readBackup(c: Cursor): List<GalleryPicture>? {
        if (c.skipWs() != '{'.code) return null
        var app: String? = null
        var kind: String? = null
        var versionOk = false
        var pictures: MutableList<GalleryPicture>? = null
        while (true) {
            when (val ch = c.skipWs()) {
                '}'.code -> break
                ','.code -> continue
                '"'.code -> {
                    val key = c.string() ?: return null
                    if (c.skipWs() != ':'.code) return null
                    when (key) {
                        "app" -> { if (c.skipWs() != '"'.code) return null; app = c.string() ?: return null }
                        "kind" -> { if (c.skipWs() != '"'.code) return null; kind = c.string() ?: return null }
                        "gallery" -> {
                            val r = readGallery(c) ?: return null
                            versionOk = r.first
                            pictures = r.second
                        }
                        else -> c.captureValue() ?: return null
                    }
                }
                else -> if (ch < 0) return null else return null
            }
        }
        if (app != APP || kind != KIND || !versionOk || pictures == null) return null
        return pictures
    }

    private fun readGallery(c: Cursor): Pair<Boolean, MutableList<GalleryPicture>>? {
        if (c.skipWs() != '{'.code) return null
        var versionOk = false
        val pictures = ArrayList<GalleryPicture>()
        var seenPictures = false
        while (true) {
            when (val ch = c.skipWs()) {
                '}'.code -> break
                ','.code -> continue
                '"'.code -> {
                    val key = c.string() ?: return null
                    if (c.skipWs() != ':'.code) return null
                    when (key) {
                        "version" -> {
                            val v = c.captureValue() ?: return null
                            if (v.trim() != GALLERY_VERSION.toString()) return null
                            versionOk = true
                        }
                        "pictures" -> {
                            if (c.skipWs() != '['.code) return null
                            seenPictures = true
                            while (true) {
                                var ch = c.skipWs()
                                if (ch == ']'.code) break
                                if (ch == ','.code) {
                                    ch = c.skipWs()
                                    if (ch == ']'.code) break
                                }
                                c.unread(ch)
                                val raw = c.captureValue() ?: return null
                                val pic = runCatching { (parseJson(raw) as Json.Obj).toGalleryPicture() }.getOrNull() ?: return null
                                pictures.add(pic)
                            }
                        }
                    else -> c.captureValue() ?: return null
                    }
                }
                else -> if (ch < 0) return null else return null
            }
        }
        if (!seenPictures || !versionOk) return null
        return versionOk to pictures
    }

    // ---------- merge ----------

    /** Existing pictures plus the imported ones not already there; returns the list and how many were added. */
    fun merge(existing: List<GalleryPicture>, incoming: List<GalleryPicture>): Pair<List<GalleryPicture>, Int> {
        val out = existing.toMutableList()
        var nextId = maxOf(out.maxOfOrNull { it.id } ?: 0L, incoming.maxOfOrNull { it.id } ?: 0L) + 1L
        var added = 0
        // Bucketed by game and createdAt, and each drawing is rounded once, never per pair.
        val normalized = HashMap<Pair<String, Long>, MutableSet<GalleryPicture>>()
        fun bucket(p: GalleryPicture): MutableSet<GalleryPicture> = normalized.getOrPut(p.game to p.createdAt) {
            out.filter { it.game == p.game && it.createdAt == p.createdAt }
                .map { rounded(it).copy(id = 0L, title = "") }
                .toMutableSet()
        }
        for (picture in incoming) {
            val set = bucket(picture)
            val norm = rounded(picture).copy(id = 0L, title = "")
            if (norm in set) continue
            set.add(norm)
            val fresh = if (out.any { it.id == picture.id }) picture.copy(id = nextId).also { nextId++ } else picture
            out.add(fresh)
            added++
        }
        return out to added
    }
}
