package io.github.wdaniel1993.inkduo.core.data

/**
 * Backup of the gallery: all pictures with their titles in one self-describing JSON file
 * (`app`, `kind`, `gallery`). It is written and read through the Android file picker, so no
 * storage permission is needed. Importing merges into the gallery: a picture already there
 * (same id and same content) is skipped, so the same file can be imported twice without
 * duplicates; an id clash with different content gets a fresh id.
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
            val sameId = out.firstOrNull { it.id == picture.id }
            if (sameId == null) {
                out.add(picture)
                added++
            } else if (sameId != picture) {
                // A different picture with a taken id (e.g. two devices): keep both.
                out.add(picture.copy(id = nextId))
                nextId++
                added++
            }
        }
        return out to added
    }
}
