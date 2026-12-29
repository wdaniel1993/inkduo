package io.github.wdaniel1993.inkduo.app

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import io.github.wdaniel1993.inkduo.core.data.Store
import io.github.wdaniel1993.inkduo.games.bridge.BridgeCodec
import io.github.wdaniel1993.inkduo.games.bridge.BridgeState
import io.github.wdaniel1993.inkduo.games.tictactoe.TicTacToeState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * 0.4.0 → 0.5.0: saved games, running scores and gallery pictures survive the upgrade.
 * The only thing that starts again is an unfinished 0.4.0 bridge, whose old session key and
 * 4-column beam format the new bridge leaves alone (`bridgeBuilders` vs `bridgeBuilders2`).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w992dp-h1323dp-300dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class UpgradeFrom040Test {
    private val app get() = RuntimeEnvironment.getApplication()
    private val directory get() = File(app.filesDir, "inkduo")

    @Before
    fun clean() {
        app.getSharedPreferences("inkduo", Context.MODE_PRIVATE).edit().clear().commit()
        directory.deleteRecursively()
        directory.mkdirs()
    }

    private fun frame(a: android.app.Activity) {
        val w = app.resources.displayMetrics.widthPixels
        val h = app.resources.displayMetrics.heightPixels
        val decor = a.window.decorView
        decor.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        decor.layout(0, 0, w, h)
        decor.draw(Canvas(Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)))
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun allText(v: View): List<String> {
        val out = ArrayList<String>()
        if (v is TextView) out.add(v.text.toString())
        if (v is ViewGroup) for (i in 0 until v.childCount) out.addAll(allText(v.getChildAt(i)))
        return out
    }

    @Test
    fun upgradeFrom040KeepsGamesScoresAndPicturesAndOnlyTheUnfinishedBridgeStartsAgain() {
        // A fresh screen gives the board area the phone/tablet uses; the 0.4.0 session below is
        // the same 0.4.0 JSON shape (version 2, no Owl level field).
        val fresh = Robolectric.buildActivity(TicTacToeActivity::class.java).setup()
        frame(fresh.get())
        val area = (fresh.get().stateForTest() as TicTacToeState).area
        fresh.pause().stop().destroy()

        val initial = "{\"area\":{\"left\":${area.left},\"top\":${area.top},\"right\":${area.right},\"bottom\":${area.bottom}}," +
            "\"cells\":[null,null,null,null,null,null,null,null,null],\"turn\":0,\"starter\":0,\"open\":null}"
        File(directory, "session-ticTacToe.json").writeText(
            "{\"version\":2,\"game\":\"ticTacToe\",\"state\":{\"area\":{\"left\":${area.left},\"top\":${area.top},\"right\":${area.right},\"bottom\":${area.bottom}}," +
                "\"cells\":[0,null,null,null,null,null,null,null,null],\"turn\":1,\"starter\":0,\"open\":null}," +
                "\"ink\":[{\"style\":\"SOLID\",\"points\":[[100.0,100.0,1.0],[200.0,200.0,1.0]]}]," +
                "\"undo\":[{\"state\":$initial,\"ink\":0}],\"winCounted\":false}",
        )
        // 0.4.0 saved scores.
        app.getSharedPreferences("inkduo", Context.MODE_PRIVATE).edit()
            .putInt("duelWins_ticTacToe_0", 3).putInt("duelWins_ticTacToe_1", 2).commit()
        // A 0.4.0 gallery (version 1).
        File(directory, "gallery.json").writeText(
            "{\"version\":1,\"pictures\":[{\"id\":40,\"game\":\"squiggle\",\"title\":\"Old 0.4 drawing\",\"createdAt\":400," +
                "\"width\":992.0,\"height\":800.0," +
                "\"layers\":[{\"style\":\"SOLID\",\"points\":[[20.0,20.0,1.0],[80.0,80.0,1.0]]}]," +
                "\"labels\":[\"Fox drew\",\"Owl guessed\"]}]}",
        )
        // A 0.4.0 unfinished bridge: old key and 4-column beams without materials.
        File(directory, "session-bridgeBuilders.json").writeText(
            "{\"version\":2,\"game\":\"bridgeBuilders\",\"state\":{\"level\":0,\"passed\":false,\"turn\":0," +
                "\"beams\":[[0.0,0.0,50.0,0.0]]},\"ink\":[],\"undo\":[],\"winCounted\":false}",
        )

        val store = Store(app)
        val oldBridge = store.loadSession("bridgeBuilders")!!
        assertFalse("an old 4-column bridge state is not loaded as a new bridge", runCatching { BridgeCodec.decode(oldBridge.state) is BridgeState }.getOrDefault(false))
        assertNull("the new bridge has its own session key, so 0.4.0 starts again", store.loadSession("bridgeBuilders2"))

        // A 0.4.0 unfinished bridge file is not loaded by the new bridge; opening it starts fresh
        // and leaves the old file alone (it is not deleted or migrated).
        val b = Robolectric.buildActivity(BridgeActivity::class.java).setup()
        try {
            frame(b.get())
            assertTrue("the old 0.4.0 bridge starts again empty", b.get().beamsForTest.isEmpty())
            assertTrue("on its start page", b.get().showingStartForTest)
            b.pause().stop()
        } finally {
            runCatching { b.destroy() }
            shadowOf(Looper.getMainLooper()).idle()
        }
        assertTrue("the old bridge session file is left untouched", File(directory, "session-bridgeBuilders.json").exists())
        assertNull("the new bridge session was not created by merely opening it", store.loadSession("bridgeBuilders2"))

        // Saved game + running score still show up in this version, through the real menu intent.
        val intent = Intent(app, TicTacToeActivity::class.java).putExtra(BoardGameActivity.EXTRA_MODE_PAGE, true)
        val c = Robolectric.buildActivity(TicTacToeActivity::class.java, intent).setup()
        try {
            frame(c.get())
            assertTrue("the saved game opens the choice page", c.get().showingModePageForTest)
            assertEquals("Continue", c.get().modeButtonTextForTest())
            c.get().modeView("modeStart")!!.performClick()
            shadowOf(Looper.getMainLooper()).idle(); frame(c.get())
            val state = c.get().stateForTest() as TicTacToeState
            assertEquals("the 0.4.0 saved move is still there", 0, state.cells[0])
            assertEquals("the 0.4.0 saved turn is still there", 1, state.turn)
            val texts = allText(c.get().window.decorView)
            assertTrue("the 0.4.0 score is kept: $texts", texts.any { it == "Fox 3 : 2 Owl" })
            c.pause().stop()
        } finally {
            runCatching { c.destroy() }
            shadowOf(Looper.getMainLooper()).idle()
        }
        assertEquals(3 to 2, store.duelWins("ticTacToe"))

        // The 0.4.0 gallery picture is still in the gallery.
        assertEquals(listOf("Old 0.4 drawing"), store.loadGallery().map { it.title })
        assertEquals(listOf("Fox drew", "Owl guessed"), store.loadGallery()[0].labels)
        val g = Robolectric.buildActivity(GalleryActivity::class.java).setup()
        try {
            frame(g.get())
            assertNotNull("the 0.4.0 picture shows in the gallery", allText(g.get().window.decorView).firstOrNull { it == "Old 0.4 drawing" })
            g.pause().stop()
        } finally {
            runCatching { g.destroy() }
            shadowOf(Looper.getMainLooper()).idle()
        }
    }
}
