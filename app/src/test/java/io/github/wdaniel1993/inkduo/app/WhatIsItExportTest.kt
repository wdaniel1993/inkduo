package io.github.wdaniel1993.inkduo.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import io.github.wdaniel1993.inkduo.core.data.Backup
import io.github.wdaniel1993.inkduo.core.data.GalleryPicture
import io.github.wdaniel1993.inkduo.core.data.OneLineEachCodec
import io.github.wdaniel1993.inkduo.core.data.OneLineSnapshot
import io.github.wdaniel1993.inkduo.core.data.Session
import io.github.wdaniel1993.inkduo.core.data.SessionSaver
import io.github.wdaniel1993.inkduo.core.data.Store
import io.github.wdaniel1993.inkduo.core.data.WhatIsItCodec
import io.github.wdaniel1993.inkduo.core.data.WhatIsItCompose
import io.github.wdaniel1993.inkduo.core.data.WhatIsItPicture
import io.github.wdaniel1993.inkduo.core.data.WhatIsItSnapshot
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

/** PNG export and backup of the new pictures, old saved pictures, and the update from 0.3.0. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w992dp-h1323dp-300dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WhatIsItExportTest {

    private val app get() = RuntimeEnvironment.getApplication()

    @Before
    fun clean() {
        app.getSharedPreferences("inkduo", Context.MODE_PRIVATE).edit().clear().commit()
        val store = Store(app)
        store.clearSession("whatIsIt")
        store.clearSession("pictureTelephone")
        store.clearSession("oneLineEach")
        store.clearGallery()
    }

    private fun stroke(x: Float, y: Float) = Stroke(listOf(InkPoint(x, y, 1f), InkPoint(x + 40f, y + 15f, 1f)))

    private fun whatPicture(): GalleryPicture {
        val pic = WhatIsItPicture("Ein Hase brät Burger", listOf(stroke(100f, 100f), stroke(200f, 300f)), listOf(stroke(120f, 640f), stroke(200f, 820f)))
        return GalleryPicture(
            id = 501L, game = WhatIsItActivity.GAME_ID, title = pic.prompt, createdAt = 1L,
            width = 1200f, height = 1800f,
            layers = WhatIsItCompose.layers(pic, 1000f, 1000f, 1200f, 1800f),
            labels = listOf("Fuchs hat gezeichnet", "Eule hat geraten"),
        )
    }

    @Test
    fun aWhatIsItPictureSurvivesBackupWithItsCaptions() {
        val p = whatPicture()
        val text = Backup.encode(listOf(p))
        val back = Backup.decode(text)
        assertNotNull(back)
        assertEquals(1, back!!.size)
        assertEquals(p.game, back[0].game)
        assertEquals(p.title, back[0].title)
        assertEquals(listOf("Fuchs hat gezeichnet", "Eule hat geraten"), back[0].labels)
        assertEquals(p.layers.size, back[0].layers.size)
        val (merged, added) = Backup.merge(listOf(p), back)
        assertEquals(1, merged.size)
        assertEquals("importing the same picture again adds nothing", 0, added)
    }

    @Test
    fun aWhatIsItPictureExportsToPngAndRendersItsCaptions() {
        val p = whatPicture()
        val uri = PngExport.save(app, p)
        assertNotNull("the PNG export returns a URI", uri)
        assertEquals("image/png", app.contentResolver.getType(uri!!))
        val bitmap = Bitmap.createBitmap(600, 900, Bitmap.Config.ARGB_8888)
        PictureRenderer.draw(Canvas(bitmap), p, 0f, 0f, 600f, 900f, 2f, Design.typeface(app, 600))
        var dark = 0
        for (y in 0 until bitmap.height step 3) for (x in 0 until bitmap.width step 3) {
            if (android.graphics.Color.red(bitmap.getPixel(x, y)) < 100) dark++
        }
        assertTrue("the rendered picture has ink and captions: $dark", dark > 150)
    }

    @Test
    fun anOldPictureTelephonePictureStaysVisibleAndRendersItsThreeBands() {
        // A picture saved by Picture Telephone in a test build: three labels and three bands.
        val old = GalleryPicture(
            id = 600L, game = "pictureTelephone", title = "Old telephone picture", createdAt = 2L,
            width = 1200f, height = 1800f,
            layers = listOf(DrawnStroke(InkStyle.SOLID, stroke(100f, 100f)), DrawnStroke(InkStyle.SOLID, stroke(100f, 700f)), DrawnStroke(InkStyle.SOLID, stroke(100f, 1300f))),
            labels = listOf("Fox drew", "Owl wrote", "Fox drew"),
        )
        Store(app).addPicture(old)
        assertTrue("the old saved picture is still in the gallery", Store(app).loadGallery().any { it.id == 600L && it.title == "Old telephone picture" })
        val bitmap = Bitmap.createBitmap(600, 900, Bitmap.Config.ARGB_8888)
        PictureRenderer.draw(Canvas(bitmap), old, 0f, 0f, 600f, 900f, 2f, Design.typeface(app, 600))
        var dark = 0
        for (y in 0 until bitmap.height step 3) for (x in 0 until bitmap.width step 3) {
            if (android.graphics.Color.red(bitmap.getPixel(x, y)) < 100) dark++
        }
        assertTrue("the old three-band picture still renders: $dark", dark > 150)
        assertEquals(3, Backup.decode(Backup.encode(listOf(old)))!![0].labels.size)
    }

    @Test
    fun theUpdateFrom030KeepsGamesScoresAndPictures() {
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
            .commit()
        val prefs = app.getSharedPreferences("inkduo", Context.MODE_PRIVATE)
        assertEquals("Alex", prefs.getString("playerName0", null))
        assertEquals(3, prefs.getInt("duelWins_tictactoe_0", 0))
        val gallery = store.loadGallery()
        assertTrue(gallery.any { it.id == 77L && it.title == "Old picture" })
        assertNotNull(store.loadSession("oneLineEach"))
    }

    @Test
    fun anOldUnfinishedTelephoneSessionIsSimplyIgnored() {
        // Picture Telephone used the key "pictureTelephone"; the new game uses "whatIsIt".
        val dummy = WhatIsItSnapshot((0 until 4).map { WhatIsItPicture("P$it") }, 0)
        assertEquals("whatIsIt", WhatIsItActivity.GAME_ID)
        Store(app).saveSession(Session("pictureTelephone", WhatIsItCodec.encode(dummy)))
        assertTrue("the new game's key is fresh", Store(app).loadSession("whatIsIt") == null)
    }
}
