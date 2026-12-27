package io.github.wdaniel1993.inkduo.core.data

import android.content.Context
import android.util.Log
import java.io.File
import java.io.IOException

/**
 * Versioned JSON in app storage: one session file per game (autosaved after every committed
 * move) and the gallery. A corrupt or foreign file reads as "nothing stored" rather than a
 * crash, and a save goes through a temp file so a kill mid-write cannot truncate it.
 */
class Store(context: Context) {

    private val appContext = context.applicationContext
    private val directory: File get() = File(appContext.filesDir, "inkduo").apply { mkdirs() }

    fun saveSession(session: Session) {
        write("session-${session.game}.json", session.toJson().stringify())
    }

    fun loadSession(game: String): Session? = read("session-$game.json")?.let { text ->
        runCatching { parseJson(text).toSession() }.getOrNull()
    }

    fun clearSession(game: String) {
        runCatching { file("session-$game.json").delete() }
    }

    fun loadGallery(): List<GalleryPicture> = read("gallery.json")?.let { text ->
        runCatching { decodeGallery(parseJson(text)) }.getOrNull()
    } ?: emptyList()

    fun addPicture(picture: GalleryPicture) {
        write("gallery.json", encodeGallery(loadGallery() + picture).stringify())
    }

    /** Renames one picture in the gallery. */
    fun renamePicture(id: Long, title: String) {
        val renamed = loadGallery().map { if (it.id == id) it.copy(title = title) else it }
        write("gallery.json", encodeGallery(renamed).stringify())
    }

    /** Deletes one picture from the gallery. */
    fun deletePicture(id: Long) {
        write("gallery.json", encodeGallery(loadGallery().filter { it.id != id }).stringify())
    }

    /** Records which game was played last (for "Keep playing"). */
    fun recordPlayed(game: String) {
        appContext.getSharedPreferences("inkduo", Context.MODE_PRIVATE).edit()
            .putString("lastPlayed", game)
            .putLong("played_$game", System.currentTimeMillis())
            .apply()
    }

    /** When a game was last played (0 when never): Keep playing orders by this. */
    fun playedAt(game: String): Long =
        appContext.getSharedPreferences("inkduo", Context.MODE_PRIVATE).getLong("played_$game", 0L)

    /** When a session file was last written (0 when there is none). */
    fun sessionSavedAt(key: String): Long = file("session-$key.json").let { if (it.exists()) it.lastModified() else 0L }

    fun lastPlayed(): String? = appContext.getSharedPreferences("inkduo", Context.MODE_PRIVATE).getString("lastPlayed", null)

    /** Drops the whole gallery (the tests' reset; the app never calls this). */
    fun clearGallery() {
        runCatching { file("gallery.json").delete() }
    }

    /** A fresh picture id, never a repeat even when two pictures are saved in the same millisecond. */
    fun nextPictureId(): Long = maxOf(System.currentTimeMillis(), (loadGallery().maxOfOrNull { it.id } ?: 0L) + 1L)

    private fun file(name: String) = File(directory, name)

    private fun read(name: String): String? = runCatching {
        file(name).takeIf { it.exists() }?.readText()
    }.getOrNull()

    private fun write(name: String, text: String) {
        try {
            val target = file(name)
            val temp = file("$name.tmp")
            temp.writeText(text)
            if (!temp.renameTo(target)) {
                target.delete()
                if (!temp.renameTo(target)) temp.delete()
            }
        } catch (e: IOException) {
            Log.w(TAG, "could not store $name", e)
        }
    }

    private companion object {
        const val TAG = "inkduo"
    }
}
