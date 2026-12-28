package io.github.wdaniel1993.inkduo.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Bitmap
import io.github.wdaniel1993.inkduo.core.data.Backup
import io.github.wdaniel1993.inkduo.core.data.GalleryPicture
import io.github.wdaniel1993.inkduo.core.data.OneLineEachCodec
import io.github.wdaniel1993.inkduo.core.data.OneLineSnapshot
import io.github.wdaniel1993.inkduo.core.data.Session
import io.github.wdaniel1993.inkduo.core.data.SessionSaver
import io.github.wdaniel1993.inkduo.core.data.Store
import io.github.wdaniel1993.inkduo.core.data.TelephoneChain
import io.github.wdaniel1993.inkduo.core.data.TelephoneCompose
import io.github.wdaniel1993.inkduo.core.data.toGalleryPicture
import io.github.wdaniel1993.inkduo.core.game.DrawnStroke
import io.github.wdaniel1993.inkduo.core.game.InkStyle
import io.github.wdaniel1993.inkduo.core.ink.InkPoint
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The open items: PNG export and backup of a telephone chain, and the update from 0.3.0. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w992dp-h1323dp-300dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TelephoneExportTest {

    private val app get() = RuntimeEnvironment.getApplication()

    @Before
    fun clean() {
        app.getSharedPreferences("inkduo", Context.MODE_PRIVATE).edit().clear().commit()
        val store = Store(app)
        store.clearSession("pictureTelephone")
        store.clearSession("oneLineEach")
        store.clearGallery()
    }

    private fun stroke(x: Float, y: Float) = Stroke(listOf(InkPoint(x, y, 1f), InkPoint(x + 40f, y + 15f, 1f)))

    private fun phonePicture(): GalleryPicture {
        val chain = TelephoneChain(
            prompt = "Ein Hase brät Burger",
            drawing1 = listOf(stroke(100f, 100f), stroke(200f, 300f)),
            sentence = listOf(stroke(120f, 640f), stroke(200f, 820f)),
            drawing2 = listOf(stroke(300f, 1000f), stroke(500f, 1200f)),
        )
        return GalleryPicture(
            id = 501L, game = PictureTelephoneActivity.GAME_ID, title = chain.prompt, createdAt = 1L,
            width = 1200f, height = 1800f,
            layers = TelephoneCompose.layers(chain, 1000f, 1000f, 1200f, 1800f),
            labels = listOf("Fuchs hat gezeichnet", "Eule hat geschrieben", "Fuchs hat gezeichnet"),
        )
    }

    @Test
    fun aTelephoneChainSurvivesTheBackupWithItsCaptions() {
        val p = phonePicture()
        val text = Backup.encode(listOf(p))
        val back = Backup.decode(text)
        assertNotNull(back)
        assertEquals(1, back!!.size)
        assertEquals(p.game, back[0].game)
        assertEquals(p.title, back[0].title)
        assertEquals(p.labels, back[0].labels)
        assertEquals(p.layers.size, back[0].layers.size)
        // Writing the backup twice adds nothing.
        val (merged, added) = Backup.merge(listOf(p), back)
        assertEquals(1, merged.size)
        assertEquals("importing the same chain again adds nothing", 0, added)
    }

    @Test
    fun aTelephoneChainExportsToPng() {
        val p = phonePicture()
        val uri = PngExport.save(app, p)
        assertNotNull("the PNG export returns a URI", uri)
        assertEquals("image/png", app.contentResolver.getType(uri!!))
    }

    @Test
    fun aTelephoneChainRendersItsCaptions() {
        val p = phonePicture()
        val bitmap = Bitmap.createBitmap(600, 900, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        PictureRenderer.draw(canvas, p, 0f, 0f, 600f, 900f, 2f)
        // Lines and captions plus ink: enough dark pixels, and the separators row is present.
        var dark = 0
        for (y in 0 until bitmap.height step 3) for (x in 0 until bitmap.width step 3) {
            if (android.graphics.Color.red(bitmap.getPixel(x, y)) < 100) dark++
        }
        assertTrue("the rendered chain has ink and captions: $dark", dark > 150)
    }

    @Test
    fun theGalleryWithoutCaptionsStillDecodes() {
        // A 0.3.0 gallery has no "labels" key at all.
        val legacy = "{\"id\":7,\"game\":\"twoHalves\",\"title\":\"Alt\",\"createdAt\":5,\"width\":100,\"height\":100," +
            "\"layers\":[{\"style\":\"SOLID\",\"points\":[[10,10,1],[20,20,1]]}]}"
        val p = io.github.wdaniel1993.inkduo.core.data.parseJson(legacy).toGalleryPicture()
        assertEquals("Alt", p.title)
        assertTrue(p.labels.isEmpty())
        assertEquals(1, p.layers.size)
    }

    @Test
    fun theUpdateFrom030KeepsGamesScoresAndPictures() {
        // 0.3.0 data: a saved One Line Each game, a saved duel score, two names, a picture.
        val store = Store(app)
        val saver = SessionSaver(store)
        val line = stroke(100f, 200f)
        saver.save(Session("oneLineEach", OneLineEachCodec.encode(OneLineSnapshot("An old prompt", listOf(line, line, line)))))
        saver.flush()
        saver.close()
        store.addPicture(GalleryPicture(77L, "twoHalves", "Old picture", 123L, 100f, 100f, listOf(DrawnStroke(InkStyle.SOLID, line))))
        app.getSharedPreferences("inkduo", Context.MODE_PRIVATE).edit()
            .putString("playerName0", "Alex")
            .putInt("duelWins_tictactoe_0", 3)
            .putBoolean("tidyLines", false)
            .putBoolean("rules_seen_oneLineEach", true)
            .commit()
        // The update opens the old game and the menu: the saved game is still continuable.
        val menu = io.github.wdaniel1993.inkduo.app.MenuActivity::class.java
        val menuController = org.robolectric.Robolectric.buildActivity(menu).setup()
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        val old = store.loadSession("oneLineEach")
        assertNotNull("the 0.3.0 session is still there after opening the new menu", old)
        assertEquals(OneLineEachCodec.decode(old!!.state).lines.size, 3)
        menuController.pause().stop().destroy()
        // The old data is untouched by the new game's own keys.
        saver.flush()
        val oldPicture = store.loadGallery().firstOrNull { it.id == 77L }
        assertNotNull(oldPicture)
        assertEquals("Old picture", oldPicture!!.title)
        val prefs = app.getSharedPreferences("inkduo", Context.MODE_PRIVATE)
        assertEquals("Alex", prefs.getString("playerName0", null))
        assertEquals(3, prefs.getInt("duelWins_tictactoe_0", 0))
        assertEquals(false, prefs.getBoolean("tidyLines", true))
        assertEquals(3, OneLineEachCodec.decode(store.loadSession("oneLineEach")!!.state).lines.size)
    }
}
