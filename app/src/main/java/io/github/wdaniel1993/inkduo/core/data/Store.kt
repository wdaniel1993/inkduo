package io.github.wdaniel1993.inkduo.core.data

import android.content.Context
import java.io.File

/**
 * Versioned JSON in app storage: one session file per game (autosaved after every committed
 * move) and the gallery. A corrupt or foreign file reads as "nothing stored" rather than a crash.
 */
class Store(context: Context) {

    private val appContext = context.applicationContext
    private val directory: File get() = File(appContext.filesDir, "inkduo").apply { mkdirs() }

    fun saveSession(session: Session) {
        file("session-${session.game}.json").writeText(session.toJson().stringify())
    }

    fun loadSession(game: String): Session? = read("session-$game.json")?.let { text ->
        runCatching { parseJson(text).toSession() }.getOrNull()
    }

    fun clearSession(game: String) {
        file("session-$game.json").delete()
    }

    fun loadGallery(): List<GalleryPicture> = read("gallery.json")?.let { text ->
        runCatching { decodeGallery(parseJson(text)) }.getOrNull()
    } ?: emptyList()

    fun addPicture(picture: GalleryPicture) {
        file("gallery.json").writeText(encodeGallery(loadGallery() + picture).stringify())
    }

    private fun file(name: String) = File(directory, name)

    private fun read(name: String): String? = file(name).takeIf { it.exists() }?.readText()
}
