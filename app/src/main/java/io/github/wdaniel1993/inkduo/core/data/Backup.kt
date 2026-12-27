package io.github.wdaniel1993.inkduo.core.data

import io.github.wdaniel1993.inkduo.core.game.DrawnStroke
import io.github.wdaniel1993.inkduo.core.ink.InkPoint
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import java.io.Reader
import java.io.Writer

/**
 * Backup of the gallery: all pictures with their titles in one self-describing JSON file
 * (`app`, `kind`, `gallery`). It is written and read through the Android file picker, so no
 * storage permission is needed. Importing merges into the gallery: the drawing itself decides
 * whether a picture is already there — id and title are ignored, so a renamed picture is the
 * same picture and a changed id does not make it new. The title that is on the tablet is kept.
 * Importing the same file twice adds nothing; an id clash with a different drawing gets a fresh
 * id.
 */
object Backup {
    const val APP = "inkduo"
    const val KIND = "pictures"

    /** A file above this size is refused with the "too big" message, not "not a backup". */
    const val MAX_CHARS = 64L * 1024 * 1024

    class TooBigException : java.io.IOException("the backup file is too big")

    /**
     * Writes the backup as a stream: the wrapper and each picture one after another, so nothing
     * builds the whole file in memory. Points are rounded to 2 decimals, which keeps detailed
     * drawings small and makes every exported file importable.
     */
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
            w.write(rounded(picture).toJson().stringify())
        }
        w.write("]}}")
        w.flush()
    }

    fun encode(pictures: List<GalleryPicture>): String {
        val sw = java.io.StringWriter()
        write(pictures, sw)
        return sw.toString()
    }

    /** Reads the backup as a stream; past [MAX_CHARS] it throws [TooBigException]. */
    fun read(input: Reader, maxChars: Long = MAX_CHARS): List<GalleryPicture>? {
        val sb = StringBuilder()
        val buf = CharArray(64 * 1024)
        var total = 0L
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            total += n
            if (total > maxChars) throw TooBigException()
            sb.append(buf, 0, n)
        }
        return decode(sb.toString())
    }

    /** A point coordinate rounded to 2 decimals (the precision the export keeps). */
    private fun r2(v: Float): Float = Math.round(v * 100.0) / 100f

    /** The picture as it is exported: points (and the canvas size) rounded to 2 decimals. */
    fun rounded(p: GalleryPicture): GalleryPicture = p.copy(
        width = r2(p.width),
        height = r2(p.height),
        layers = p.layers.map { ds ->
            DrawnStroke(ds.style, Stroke(ds.stroke.points.map { InkPoint(r2(it.x), r2(it.y), r2(it.pressure)) }))
        },
    )

    /** Null when the text is not an inkduo picture backup (never throws). */
    fun decode(text: String): List<GalleryPicture>? = runCatching {
        val o = parseJson(text) as Json.Obj
        require(o.str("app") == APP && o.str("kind") == KIND) { "not an inkduo picture backup" }
        decodeGallery(o.obj("gallery"))
    }.getOrNull()

    /** Existing pictures plus the imported ones not already there; returns the list and how many were added. */
    fun merge(existing: List<GalleryPicture>, incoming: List<GalleryPicture>): Pair<List<GalleryPicture>, Int> {
        val out = existing.toMutableList()
        var nextId = maxOf(out.maxOfOrNull { it.id } ?: 0L, incoming.maxOfOrNull { it.id } ?: 0L) + 1L
        var added = 0
        for (picture in incoming) {
            // The drawing decides (id and title are ignored): a renamed picture is the same picture
            // and a changed id is not a new one; the title already on the tablet stays.
            if (out.any { sameDrawing(it, picture) }) continue
            val fresh = if (out.any { it.id == picture.id }) picture.copy(id = nextId).also { nextId++ } else picture
            out.add(fresh)
            added++
        }
        return out to added
    }

    /** The same drawing: everything except the id and the title, at export precision (2 decimals). */
    private fun sameDrawing(a: GalleryPicture, b: GalleryPicture): Boolean =
        drawingKey(a) == drawingKey(b)

    private fun drawingKey(p: GalleryPicture): GalleryPicture =
        rounded(p).copy(id = 0L, title = "")
}
