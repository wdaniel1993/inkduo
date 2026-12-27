package io.github.wdaniel1993.inkduo.core.data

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

    fun encode(pictures: List<GalleryPicture>): String = obj(
        "app" to Json.Str(APP),
        "kind" to Json.Str(KIND),
        "gallery" to encodeGallery(pictures),
    ).stringify()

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

    /** The same drawing: everything except the id and the title. */
    private fun sameDrawing(a: GalleryPicture, b: GalleryPicture): Boolean =
        a.game == b.game && a.createdAt == b.createdAt && a.width == b.width && a.height == b.height && a.layers == b.layers
}
