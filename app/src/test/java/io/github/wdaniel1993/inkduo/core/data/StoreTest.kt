package io.github.wdaniel1993.inkduo.core.data

import android.app.Application
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/** The on-disk side of the new session logic: separate files per session key, old formats kept. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class StoreTest {

    private val app: Application get() = RuntimeEnvironment.getApplication()
    private lateinit var store: Store

    private val directory: File get() = File(app.filesDir, "inkduo")

    @Before
    fun setUp() {
        store = Store(app)
        directory.deleteRecursively()
    }

    @Test
    fun twoBoardSizesKeepSeparateSessionFiles() {
        store.saveSession(Session("dotsAndBoxes-6", obj("size" to Json.Num(6.0))))
        store.saveSession(Session("dotsAndBoxes-4", obj("size" to Json.Num(4.0))))
        assertEquals(6, (store.loadSession("dotsAndBoxes-6")!!.state as Json.Obj).int("size"))
        assertEquals(4, (store.loadSession("dotsAndBoxes-4")!!.state as Json.Obj).int("size"))
        store.clearSession("dotsAndBoxes-6")
        assertNull(store.loadSession("dotsAndBoxes-6"))
        assertEquals(4, (store.loadSession("dotsAndBoxes-4")!!.state as Json.Obj).int("size"))
    }

    @Test
    fun anOldGalleryFileStillLoadsAndKeepsItsPicturesOnANewSave() {
        directory.mkdirs()
        File(directory, "gallery.json").writeText(
            "{\"version\":1,\"pictures\":[{\"id\":1,\"game\":\"squiggle\",\"title\":\"old\",\"createdAt\":2," +
                "\"width\":100,\"height\":200,\"layers\":[]}]}",
        )
        val old = store.loadGallery()
        assertEquals(1, old.size)
        assertEquals("old", old[0].title)
        store.addPicture(GalleryPicture(2L, "squiggle", "new", 3L, 100f, 200f, emptyList()))
        assertEquals(listOf("old", "new"), store.loadGallery().map { it.title })
    }

    @Test
    fun anOldSessionAndACorruptFileReadAsNothingStored() {
        directory.mkdirs()
        File(directory, "session-dotsAndBoxes.json").writeText("{\"version\":1,\"game\":\"dotsAndBoxes\",\"state\":{},\"ink\":[]}")
        assertNull(store.loadSession("dotsAndBoxes"))
        File(directory, "session-ticTacToe.json").writeText("{not json")
        assertNull(store.loadSession("ticTacToe"))
        File(directory, "gallery.json").writeText("[]")
        assertTrue(store.loadGallery().isEmpty())
    }

    @Test
    fun theSaverWritesTheLatestSessionAndFlushesBeforeOnStopReturns() {
        val saver = SessionSaver(store)
        saver.save(Session("dotsAndBoxes-6", obj("size" to Json.Num(6.0))))
        saver.save(Session("dotsAndBoxes-6", obj("size" to Json.Num(7.0))))
        saver.flush()
        assertEquals(7, (store.loadSession("dotsAndBoxes-6")!!.state as Json.Obj).int("size"))
        saver.close()
    }

    @Test
    fun aSaveAfterCloseStillWritesInsteadOfThrowing() {
        val saver = SessionSaver(store)
        saver.save(Session("dotsAndBoxes-6", obj("size" to Json.Num(6.0))))
        saver.close()
        saver.save(Session("dotsAndBoxes-6", obj("size" to Json.Num(9.0))))
        assertEquals(9, (store.loadSession("dotsAndBoxes-6")!!.state as Json.Obj).int("size"))
    }
}
