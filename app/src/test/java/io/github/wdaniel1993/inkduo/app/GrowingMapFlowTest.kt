package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.content.Context
import android.content.DialogInterface
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import io.github.wdaniel1993.inkduo.R
import io.github.wdaniel1993.inkduo.core.data.Backup
import io.github.wdaniel1993.inkduo.core.data.GalleryPicture
import io.github.wdaniel1993.inkduo.core.data.GrowingMapCodec
import io.github.wdaniel1993.inkduo.core.data.GrowingMapCompose
import io.github.wdaniel1993.inkduo.core.data.GrowingMapPrompts
import io.github.wdaniel1993.inkduo.core.data.GrowingMapRules
import io.github.wdaniel1993.inkduo.core.data.GrowingMapSnapshot
import io.github.wdaniel1993.inkduo.core.data.MapPlace
import io.github.wdaniel1993.inkduo.core.data.MapStep
import io.github.wdaniel1993.inkduo.core.data.Store
import io.github.wdaniel1993.inkduo.core.game.InkStyle
import io.github.wdaniel1993.inkduo.core.ink.InkPoint
import io.github.wdaniel1993.inkduo.core.ink.Stroke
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
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowAlertDialog

/**
 * Growing Map end to end: the coast, a place and its rumour every turn, the rumour the other
 * player sees at the top, "Give me an idea", the place numbers next to the ink, eight places then
 * the name, the gallery picture with its rumours, and "Keep growing" from the gallery.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w992dp-h1323dp-300dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GrowingMapFlowTest {

    private val app get() = RuntimeEnvironment.getApplication()
    private val w get() = app.resources.displayMetrics.widthPixels
    private val h get() = app.resources.displayMetrics.heightPixels

    @Before
    fun clean() {
        val prefs = app.getSharedPreferences("inkduo", Context.MODE_PRIVATE).edit()
        prefs.putBoolean("rules_seen_" + GrowingMapActivity.GAME_ID, true)
        prefs.commit()
        Store(app).clearSession(GrowingMapActivity.GAME_ID)
        Store(app).clearGallery()
    }

    @Test
    fun coastThenEightPlacesRumoursNumbersAndTheName() {
        val c = open()
        val a = c.get()
        assertEquals("a new map starts with the coast", MapStep.COAST, a.currentStep)
        assertFalse("no handover page: nothing is secret", handoverVisible(a))
        assertTrue("the coast prompt shows", allText(a).contains(a.getString(R.string.map_step_coast)))
        val foxActive = cards(a).single { it.active }
        assertEquals("Fox draws the coast", 0, foxActive.player)

        // An open line is refused at Done: the coast is one closed line.
        val board = findBoard(a)
        stroke(board, 0.2f, 0.2f, 0.6f, 0.2f)
        frame(a)
        clickText(a, a.getString(R.string.button_done))
        frame(a)
        assertEquals("an open coast is refused", MapStep.COAST, a.currentStep)
        assertTrue("the reason shows", statusText(a).contains(a.getString(R.string.map_coast_closed)))
        clickText(a, a.getString(R.string.button_undo))
        frame(a)

        // A second coast line is refused: the coast is one closed line.
        coastStroke(board)
        frame(a)
        stroke(board, 0.2f, 0.3f, 0.6f, 0.3f)
        frame(a)
        assertEquals("the coast is one line", 1, a.currentState.coast.size)
        assertTrue("refusal shows the reason", statusText(a).contains(a.getString(R.string.map_coast_one_line)))

        clickText(a, a.getString(R.string.button_done))
        frame(a)
        assertEquals("after the coast: the first place", MapStep.PLACE, a.currentStep)
        val firstPrompt = a.currentState.places.single().prompt
        val prompts = GrowingMapPrompts.allEn
        assertTrue("the first place comes from a prompt: $firstPrompt", firstPrompt in prompts)
        assertTrue("the prompt line shows it", allText(a).contains(a.getString(R.string.prompt_line, firstPrompt)))
        assertEquals("still Fox", 0, cards(a).single { it.active }.player)
        assertFalse(handoverVisible(a))
        assertEquals("no number for a place still being drawn", listOf<Int>(), a.numberSpotsForTest.map { it.place })

        // "Give me an idea" swaps the prompt for another prompt of the list.
        clickText(a, a.getString(R.string.map_idea))
        frame(a)
        val ideaPrompt = a.currentState.places.single().prompt
        assertTrue("the idea is a real prompt", ideaPrompt in prompts)
        assertTrue("the idea differs from the prompt already used", ideaPrompt != firstPrompt)

        // Draw the place, then the rumour step opens with its ruled strip.
        stroke(board, 0.3f, 0.25f, 0.5f, 0.3f)
        frame(a)
        assertNull("no rumour strip while drawing the place", board.underlay)
        clickText(a, a.getString(R.string.button_done))
        frame(a)
        assertEquals("then the rumour", MapStep.RUMOUR, a.currentStep)
        assertNotNull("the rumour strip is ruled", board.underlay)
        assertTrue(allText(a).contains(a.getString(R.string.map_step_rumour)))
        assertEquals("the place just drawn already has its number", listOf(0), a.stateNumbered())

        stroke(board, 0.15f, 0.86f, 0.6f, 0.86f)
        frame(a)
        clickText(a, a.getString(R.string.button_done))
        frame(a)
        assertEquals("after the rumour: Owl's place", MapStep.PLACE, a.currentStep)
        assertEquals("Owl draws next", 1, cards(a).single { it.active }.player)
        assertEquals("the finished place is numbered", listOf(0), a.stateNumbered())
        val banner = find(a.window.decorView) { it is RumourBannerView }
        assertNotNull("the rumour banner is on the screen", banner)
        assertTrue("Owl sees Fox's rumour at the top", (banner as RumourBannerView).strokes.isNotEmpty())
        assertTrue("the banner is visible", banner.visibility == View.VISIBLE)
        // No prompt is given for the second place: the rumour is the idea.
        assertEquals("no prompt on the answering place", "", a.currentState.places.last().prompt)
        assertTrue(allText(a).contains(a.getString(R.string.map_step_place)))

        // Places 2..8, each: draw a place, write a rumour.
        for (place in 1 until GrowingMapRules.FIRST_ROUND) {
            assertEquals("place ${place + 1} of 8 shows its progress", a.getString(R.string.map_progress, place + 1, 8), statusText(a))
            assertEquals("player to move for place ${place + 1}", place % 2, cards(a).single { it.active }.player)
            stroke(board, 0.2f + 0.05f * place, 0.2f + 0.06f * place, 0.35f + 0.05f * place, 0.24f + 0.06f * place)
            frame(a)
            clickText(a, a.getString(R.string.button_done))
            frame(a)
            assertEquals("place $place rumour step", MapStep.RUMOUR, a.currentStep)
            stroke(board, 0.15f, 0.85f + 0.01f * place, 0.55f, 0.85f + 0.01f * place)
            frame(a)
            clickText(a, a.getString(R.string.button_done))
            frame(a)
            if (place + 1 < GrowingMapRules.FIRST_ROUND) {
                assertEquals("place ${place + 2} waiting", MapStep.PLACE, a.currentStep)
                assertEquals("places numbered so far", (0..place).toList(), a.stateNumbered())
            }
        }
        assertEquals("after eight places: the name", MapStep.NAMING, a.currentStep)
        val dialog = ShadowAlertDialog.getLatestAlertDialog()
        assertNotNull("the naming dialog opens", dialog)
        assertEquals("the map is named right after the eighth rumour, no more drawing", 8, a.currentState.places.size)
        for (place in a.currentState.places) {
            assertTrue("every place has its rumour", place.rumour.isNotEmpty())
            assertTrue("every place has its lines", place.strokes.isNotEmpty())
        }

        val input = findEditText(dialog!!.window!!.decorView)
        assertNotNull("naming has a text field", input)
        input!!.setText("My Island")
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        frame(a)

        val gallery = awaitGallery(1)
        val picture = gallery.single()
        assertEquals("saved with the map's game id", GrowingMapActivity.GAME_ID, picture.game)
        assertEquals("with the name", "My Island", picture.title)
        val map = picture.map
        assertNotNull("the map itself travels with the picture", map)
        assertEquals("eight places", 8, map!!.places.size)
        assertEquals("with their rumours", 8, map.places.count { it.rumour.isNotEmpty() })
        assertEquals("and prompts where they had one", 1, map.places.count { it.prompt.isNotEmpty() })
        assertEquals("the coast too", 1, map.coast.size)
        assertTrue("numbers are set onto the picture", picture.notes.isNotEmpty())
        assertTrue("rumour numbers too", picture.notes.any { it.text == "8" })
        assertTrue("the drawing has ink", picture.layers.isNotEmpty())
        assertTrue("lines are solid", picture.layers.all { it.style == InkStyle.SOLID })
        c.pause().stop().destroy()
    }

    @Test
    fun theEighthRumourSurvivesClosingTheApp() {
        val eight = eightPlaceMap()
        val inRumour = eight.copy(
            step = MapStep.RUMOUR,
            places = eight.places.dropLast(1) + MapPlace(
                strokes = eight.places.last().strokes,
                rumour = listOf(Stroke(listOf(InkPoint(100f, 1300f, 1f), InkPoint(400f, 1305f, 1f)))),
            ),
        )
        Store(app).saveSession(io.github.wdaniel1993.inkduo.core.data.Session(GrowingMapActivity.GAME_ID, io.github.wdaniel1993.inkduo.core.data.GrowingMapCodec.encode(inRumour)))
        val c = open()
        val a = c.get()
        assertEquals("reopens in the eighth place's rumour step", MapStep.RUMOUR, a.currentStep)
        assertEquals("with all eight places", 8, a.currentState.places.size)
        assertEquals("and the half-written rumour", 1, a.currentState.places.last().rumour.size)
        clickText(a, a.getString(R.string.button_done))
        frame(a)
        assertEquals("after the eighth rumour the map is named", MapStep.NAMING, a.currentStep)
        assertNotNull("the naming dialog opens", ShadowAlertDialog.getLatestAlertDialog())
        c.pause().stop().destroy()
    }

    /**
     * "Read rumours" during the naming step: the pen was already off (the naming dialog was
     * cancelled), so OK must not switch it back on — every stroke would be thrown away there.
     * Written so that a dialog that resumes after OK unconditionally (the old code) fails.
     */
    @Test
    fun theRumoursDialogKeepsAPausedPenOffAtTheNamingStep() {
        val eight = eightPlaceMap()
        val inRumour = eight.copy(
            step = MapStep.RUMOUR,
            places = eight.places.dropLast(1) + MapPlace(
                strokes = eight.places.last().strokes,
                rumour = listOf(Stroke(listOf(InkPoint(100f, 1300f, 1f), InkPoint(400f, 1305f, 1f)))),
            ),
        )
        Store(app).saveSession(io.github.wdaniel1993.inkduo.core.data.Session(GrowingMapActivity.GAME_ID, GrowingMapCodec.encode(inRumour)))
        val c = open()
        val a = c.get()
        clickText(a, a.getString(R.string.button_done))
        frame(a)
        assertEquals("after the eighth rumour the map is named", MapStep.NAMING, a.currentStep)
        val naming = ShadowAlertDialog.getLatestAlertDialog()
        assertNotNull("the naming dialog opens", naming)
        naming!!.getButton(DialogInterface.BUTTON_NEGATIVE).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        frame(a)
        val pen = PenSession.last
        assertNotNull("the session is alive", pen)
        assertTrue("cancelling the name leaves the pen off", pen!!.paused)

        // The menu's "Read rumours" from there: open, then OK.
        clickText(a, "≡")
        shadowOf(Looper.getMainLooper()).idle()
        val menu = ShadowAlertDialog.getLatestAlertDialog()
        assertNotNull("the menu opens", menu)
        shadowOf(menu).clickOnItem(2)
        shadowOf(Looper.getMainLooper()).idle()
        val rumours = ShadowAlertDialog.getLatestAlertDialog()
        assertNotNull("Read rumours opens", rumours)
        assertTrue("the pen is off while the dialog is up", pen.paused)
        rumours!!.getButton(DialogInterface.BUTTON_POSITIVE).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        frame(a)
        assertTrue("OK must not switch the pen on behind the naming step", pen.paused)
        assertEquals("the map is still waiting for its name", MapStep.NAMING, a.currentStep)
        c.pause().stop().destroy()
    }

    @Test
    fun undoRedoAndEraserWalkOnlyThisTurnsLines() {
        val c = open()
        val a = c.get()
        val board = findBoard(a)
        coastStroke(board)
        frame(a)
        clickText(a, a.getString(R.string.button_done))
        frame(a)
        // Fox's place: two lines.
        stroke(board, 0.3f, 0.3f, 0.5f, 0.35f)
        frame(a)
        stroke(board, 0.35f, 0.4f, 0.55f, 0.45f)
        frame(a)
        assertEquals("two lines of this turn", 2, a.currentState.places.single().strokes.size)
        clickText(a, a.getString(R.string.button_undo))
        frame(a)
        assertEquals("Undo takes the last line", 1, a.currentState.places.single().strokes.size)
        clickText(a, a.getString(R.string.button_redo))
        frame(a)
        assertEquals("Redo brings it back", 2, a.currentState.places.single().strokes.size)
        // The eraser takes own lines of this turn, one Undo brings them back.
        clickText(a, a.getString(R.string.button_eraser))
        frame(a)
        stroke(board, 0.34f, 0.38f, 0.56f, 0.47f)
        frame(a)
        assertEquals("the eraser removed the crossed line", 1, a.currentState.places.single().strokes.size)
        clickText(a, a.getString(R.string.button_eraser))
        frame(a)
        clickText(a, a.getString(R.string.button_undo))
        frame(a)
        assertEquals("Undo brings the erased line back", 2, a.currentState.places.single().strokes.size)

        // Into the rumour step: the place's lines are frozen — no Undo carries across the step.
        clickText(a, a.getString(R.string.button_done))
        frame(a)
        assertEquals(MapStep.RUMOUR, a.currentStep)
        val undo = find(a.window.decorView) { v -> v is android.widget.Button && v.contentDescription == a.getString(R.string.button_undo) } as android.widget.Button
        assertFalse("no Undo of the earlier step", undo.isEnabled)
        stroke(board, 0.15f, 0.86f, 0.5f, 0.86f)
        frame(a)
        assertEquals("the rumour line", 1, a.currentState.places.single().rumour.size)
        assertTrue("Undo of this step's line is on", undo.isEnabled)
        clickText(a, a.getString(R.string.button_undo))
        frame(a)
        assertTrue("the rumour line is undone", a.currentState.places.single().rumour.isEmpty())
        clickText(a, a.getString(R.string.button_eraser))
        frame(a)
        // Erase across the place's own lines of the previous step: nothing happens.
        stroke(board, 0.36f, 0.42f, 0.56f, 0.46f)
        frame(a)
        assertEquals("the place's lines of the earlier step stay", 2, a.currentState.places.single().strokes.size)
        clickText(a, a.getString(R.string.button_eraser))
        frame(a)
        clickText(a, a.getString(R.string.button_redo))
        frame(a)
        assertEquals("the rumour line is back", 1, a.currentState.places.single().rumour.size)
        assertEquals("and the place still has its two lines", 2, a.currentState.places.single().strokes.size)
        c.pause().stop().destroy()
    }

    @Test
    fun theMapCanBeLeftAndContinuedAtEveryStep() {
        // The coast alone, left after it is drawn: the line comes back.
        var c = open()
        var a = c.get()
        var board = findBoard(a)
        coastStroke(board)
        frame(a)
        c.pause().stop().destroy()
        shadowOf(Looper.getMainLooper()).idle()
        c = open()
        a = c.get()
        board = findBoard(a)
        assertEquals("reopens at the coast", MapStep.COAST, a.currentStep)
        assertEquals("the coast line is back", 1, a.currentState.coast.size)
        assertFalse("no handover page on reopen", handoverVisible(a))
        clickText(a, a.getString(R.string.button_done))
        frame(a)
        assertEquals(MapStep.PLACE, a.currentStep)
        for (place in 0 until 3) {
            // Draw the place, leave mid-place, come back: the half-drawn place is still there.
            stroke(board, 0.2f + 0.1f * place, 0.2f, 0.4f + 0.1f * place, 0.25f)
            frame(a)
            val linesBefore = a.currentState.places.last().strokes.size
            assertEquals("a line is on the place", 1, linesBefore)
            c.pause().stop().destroy()
            shadowOf(Looper.getMainLooper()).idle()
            c = open()
            a = c.get()
            board = findBoard(a)
            assertEquals("reopens at place step $place", MapStep.PLACE, a.currentStep)
            assertEquals("the half-drawn place is back", linesBefore, a.currentState.places.last().strokes.size)
            assertFalse("no handover page on reopen", handoverVisible(a))
            clickText(a, a.getString(R.string.button_done))
            frame(a)
            // Half a rumour, leave again.
            stroke(board, 0.15f, 0.86f, 0.45f, 0.86f)
            frame(a)
            c.pause().stop().destroy()
            shadowOf(Looper.getMainLooper()).idle()
            c = open()
            a = c.get()
            board = findBoard(a)
            assertEquals("reopens at the rumour step $place", MapStep.RUMOUR, a.currentStep)
            assertEquals("the half-written rumour is back", 1, a.currentState.places.last().rumour.size)
            clickText(a, a.getString(R.string.button_done))
            frame(a)
        }
        assertEquals("the fourth place waits", MapStep.PLACE, a.currentStep)
        assertEquals("with three finished places", 3, a.currentState.places.dropLast(1).count { it.rumour.isNotEmpty() })
        c.pause().stop().destroy()
    }

    @Test
    fun keepGrowingAddsFourPlacesAndReplacesThePictureOnlyWhenFinished() {
        // A finished eight-place map in the gallery.
        val map = eightPlaceMap()
        val composed = GrowingMapCompose.compose(map, 1200f, 1800f, heading = "Rumours")
        val picture = GalleryPicture(
            id = Store(app).nextPictureId(),
            game = GrowingMapActivity.GAME_ID,
            title = "Old Map",
            createdAt = 1_766_700_000_000L,
            width = 1200f,
            height = 1800f,
            layers = composed.layers,
            notes = composed.notes,
            map = map,
        )
        Store(app).addPicture(picture)

        val pc = Robolectric.buildActivity(
            PictureActivity::class.java,
            Intent(app, PictureActivity::class.java).putExtra(PictureActivity.EXTRA_ID, picture.id),
        ).setup()
        val pa = pc.get()
        frame(pa)
        val growButton = find(pa.window.decorView) { v -> v is android.widget.TextView && v.text.toString() == pa.getString(R.string.button_keep_growing) }
        assertNotNull("the picture page has Keep growing", growButton)
        growButton!!.performClick()
        shadowOf(Looper.getMainLooper()).idle()
        val started = shadowOf(pa).nextStartedActivity
        assertNotNull("Keep growing opens the map", started)
        assertEquals(GrowingMapActivity::class.java.name, started.component?.className)
        assertEquals(picture.id, started.getLongExtra(GrowingMapActivity.EXTRA_GROW_ID, -1L))
        pc.pause().stop().destroy()

        val c = Robolectric.buildActivity(GrowingMapActivity::class.java, started).setup()
        val a = c.get()
        frame(a)
        assertEquals("the round grows four more places", 12, a.currentState.target)
        assertEquals("with the ninth place waiting", 9, a.currentState.places.size)
        assertEquals("every old place is still there", 8, a.currentState.places.dropLast(1).count { it.strokes.isNotEmpty() })
        assertEquals("and the old name comes back", "Old Map", a.growTitleForTest)
        assertEquals(MapStep.PLACE, a.currentStep)
        assertEquals("still nothing secret", false, handoverVisible(a))

        val board = findBoard(a)
        for (i in 0 until 4) {
            frameStroke(a, board, 0.25f + 0.06f * i, 0.5f + 0.04f * i, 0.4f + 0.06f * i, 0.54f + 0.04f * i)
            frame(a)
            clickText(a, a.getString(R.string.button_done))
            frame(a)
            frameStroke(a, board, 0.2f, 0.87f, 0.4f + 0.05f * i, 0.87f)
            frame(a)
            clickText(a, a.getString(R.string.button_done))
            frame(a)
            if (i < 3) {
                assertEquals("the gallery keeps the old eight-place picture until the round is done", 8, Store(app).loadGallery().single().map?.places?.size)
                assertEquals("the next place waits", MapStep.PLACE, a.currentStep)
            }
        }
        val gallery = awaitGalleryWhere { g -> g.singleOrNull()?.map?.places?.size == 12 }
        val grown = gallery.single()
        assertEquals("the grown map replaces the old one", picture.id, grown.id)
        assertEquals("still one picture", 1, Store(app).loadGallery().size)
        assertEquals("same name", "Old Map", grown.title)
        assertEquals("twelve places", 12, grown.map!!.places.size)
        assertTrue("a grown round asks for no name", a.currentPicture != null)
        assertEquals("all twelve places have rumours", 12, grown.map!!.places.count { it.rumour.isNotEmpty() })
        assertEquals("the grown map keeps the date it had", 1_766_700_000_000L, grown.createdAt)
        assertTrue("replacing a picture that is there reports it", Store(app).replacePicture(grown))
        assertFalse("a picture deleted meanwhile reports it is gone", Store(app).replacePicture(grown.copy(id = 999_999L)))
        c.pause().stop().destroy()

        // At sixteen places the picture has no room to grow.
        val full = map.copy(places = map.places + (0 until 8).map { map.places[it] }, target = 16)
        val fullPic = GalleryPicture(
            id = Store(app).nextPictureId(), game = GrowingMapActivity.GAME_ID, title = "Full Map",
            createdAt = 1_766_700_000_000L, width = 1200f, height = 1800f,
            layers = composed.layers, notes = composed.notes, map = full,
        )
        Store(app).addPicture(fullPic)
        val pc2 = Robolectric.buildActivity(
            PictureActivity::class.java,
            Intent(app, PictureActivity::class.java).putExtra(PictureActivity.EXTRA_ID, fullPic.id),
        ).setup()
        frame(pc2.get())
        assertNull(
            "a sixteen-place map cannot grow further",
            find(pc2.get().window.decorView) { v -> v is android.widget.TextView && v.text.toString() == pc2.get().getString(R.string.button_keep_growing) },
        )
        pc2.pause().stop().destroy()
    }

    @Test
    fun theMapPictureKeepsItsNumbersAndRumoursInBackupAndDrawsThem() {
        val map = eightPlaceMap()
        val composed = GrowingMapCompose.compose(map, 1200f, 1800f, heading = "Rumours")
        val picture = GalleryPicture(
            id = 42L, game = GrowingMapActivity.GAME_ID, title = "Backup Map",
            createdAt = 1_766_700_000_000L, width = 1200f, height = 1800f,
            layers = composed.layers, notes = composed.notes, map = map,
        )
        val text = Backup.encode(listOf(picture))
        val back = Backup.decode(text)
        assertNotNull("the backup reads back", back)
        val got = back!!.single()
        assertEquals("numbers survive", composed.notes.size, got.notes.size)
        assertEquals("the map survives", 8, got.map?.places?.size)
        assertEquals("with its rumours", composed.layers.size, got.layers.size)
        assertEquals("prompt text", map.places.map { it.prompt }, got.map?.places?.map { it.prompt })
        assertEquals("coast", 1, got.map?.coast?.size)
        assertEquals("rumour ink", map.places.map { it.rumour.size }, got.map?.places?.map { it.rumour.size })
        // Merging an imported map into a gallery that already holds it keeps one picture.
        Store(app).addPicture(picture)
        val merged = Backup.merge(Store(app).loadGallery(), back!!)
        assertEquals("no duplicate of a map already there", 1, merged.first.size)
        assertEquals("the import adds nothing", 0, merged.second)

        // Rendered onto a page the numbers and rumours are visible ink.
        val bitmap = Bitmap.createBitmap(1200, 1800, Bitmap.Config.ARGB_8888)
        PictureRenderer.draw(Canvas(bitmap), picture, 0f, 0f, 1200f, 1800f, 2f, Design.typeface(app, 600))
        var dark = 0
        for (x in 0 until 1200 step 4) for (y in 0 until 1800 step 4) {
            val c = bitmap.getPixel(x, y)
            if (android.graphics.Color.red(c) < 128) dark++
        }
        assertTrue("the map, its numbers and its rumours draw ink: $dark", dark > 400)
        bitmap.recycle()
    }

    @Test
    fun aMapFittedFromAnotherWindowKeepsItsFrameThroughABackup() {
        val fitted = GrowingMapRules.rescale(eightPlaceMap(), 984f, 950f)
        val frame = fitted.frame
        assertNotNull("the map of another board keeps its own frame", frame)
        val composed = GrowingMapCompose.compose(fitted, 1200f, 1800f, heading = "Rumours")
        val picture = GalleryPicture(
            id = 43L, game = GrowingMapActivity.GAME_ID, title = "Framed Map",
            createdAt = 1_766_700_000_000L, width = 1200f, height = 1800f,
            layers = composed.layers, notes = composed.notes, map = fitted,
        )
        val text = Backup.encode(listOf(picture))
        val back = Backup.decode(text)
        assertNotNull("the backup reads back", back)
        val got = back!!.single()
        assertNotNull("the frame survives the backup", got.map?.frame)
        assertTrue("with its edges within a hundredth: ${got.map?.frame} vs $frame", got.map!!.frame!!.isCloseTo(frame!!, 0.01f))
        // Importing the same framed map again merges instead of duplicating it.
        Store(app).addPicture(picture)
        val merged = Backup.merge(Store(app).loadGallery(), back)
        assertEquals("no duplicate of a framed map", 1, merged.first.size)
        assertEquals("the import adds nothing", 0, merged.second)
    }

    @Test
    fun noColourUnderTheMapWhileDrawingAndEveryLineIsSolid() {
        val c = open()
        val a = c.get()
        val board = findBoard(a)
        coastStroke(board)
        frame(a)
        clickText(a, a.getString(R.string.button_done))
        frame(a)
        stroke(board, 0.3f, 0.4f, 0.6f, 0.45f)
        frame(a)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        a.window.decorView.draw(Canvas(bitmap))
        val loc = IntArray(2)
        board.getLocationInWindow(loc)
        var coloured = 0
        for (x in loc[0] until loc[0] + board.width step 6) for (y in loc[1] until loc[1] + board.height step 6) {
            if (x < 0 || y < 0 || x >= w || y >= h) continue
            val px = bitmap.getPixel(x, y)
            val r = android.graphics.Color.red(px)
            val g = android.graphics.Color.green(px)
            val bl = android.graphics.Color.blue(px)
            if (maxOf(r, g, bl) - minOf(r, g, bl) > 24) coloured++
        }
        assertEquals("no colour under the map while drawing", 0, coloured)
        assertTrue("every line on the board is solid", board.strokes().all { it.style == InkStyle.SOLID })
        bitmap.recycle()
        c.pause().stop().destroy()
    }

    @Test
    fun aGrowingRoundResumesWithoutTheIntentAndReplacesItsPicture() {
        val map = eightPlaceMap()
        val composed = GrowingMapCompose.compose(map, 1200f, 1800f, heading = "Rumours")
        val picture = GalleryPicture(
            id = Store(app).nextPictureId(),
            game = GrowingMapActivity.GAME_ID,
            title = "Old Map",
            createdAt = 1_766_700_000_000L,
            width = 1200f,
            height = 1800f,
            layers = composed.layers,
            notes = composed.notes,
            map = map,
        )
        Store(app).addPicture(picture)

        // Start the round from the gallery picture, draw into the ninth place and leave.
        var c = Robolectric.buildActivity(
            GrowingMapActivity::class.java,
            Intent(app, GrowingMapActivity::class.java).putExtra(GrowingMapActivity.EXTRA_GROW_ID, picture.id),
        ).setup()
        var a = c.get()
        frame(a)
        assertEquals("growing the gallery picture", picture.id, a.growPictureIdForTest)
        var board = findBoard(a)
        frameStroke(a, board, 0.3f, 0.5f, 0.45f, 0.55f)
        frame(a)
        assertEquals("a line in the ninth place", 1, a.currentState.places.last().strokes.size)
        c.pause().stop().destroy()
        shadowOf(Looper.getMainLooper()).idle()

        // Reopened with NO grow intent (Keep playing, the menu card): the round comes back, with
        // the picture it is growing, so its finish still replaces that picture.
        c = open()
        a = c.get()
        assertEquals("still the growing round", 12, a.currentState.target)
        assertEquals("with the ninth place waiting", 9, a.currentState.places.size)
        assertEquals("the half-drawn place is back", 1, a.currentState.places.last().strokes.size)
        assertEquals("the picture being grown is remembered", picture.id, a.growPictureIdForTest)
        assertEquals("and its name", "Old Map", a.growTitleForTest)
        assertEquals(MapStep.PLACE, a.currentStep)
        board = findBoard(a)

        // Finish the ninth place and its rumour, then three more places.
        clickText(a, a.getString(R.string.button_done))
        frame(a)
        assertEquals("the ninth place's rumour", MapStep.RUMOUR, a.currentStep)
        frameStroke(a, board, 0.2f, 0.87f, 0.45f, 0.87f)
        frame(a)
        clickText(a, a.getString(R.string.button_done))
        frame(a)
        for (i in 0 until 3) {
            assertEquals("place ${10 + i} waits", MapStep.PLACE, a.currentStep)
            frameStroke(a, board, 0.25f + 0.05f * i, 0.62f, 0.4f + 0.05f * i, 0.66f)
            frame(a)
            clickText(a, a.getString(R.string.button_done))
            frame(a)
            frameStroke(a, board, 0.2f, 0.86f, 0.4f + 0.05f * i, 0.86f)
            frame(a)
            clickText(a, a.getString(R.string.button_done))
            frame(a)
        }
        val gallery = awaitGalleryWhere { g -> g.singleOrNull()?.map?.places?.size == 12 }
        assertEquals("one picture, no duplicate", 1, Store(app).loadGallery().size)
        val grown = gallery.single()
        assertEquals("the old picture is replaced, same id", picture.id, grown.id)
        assertEquals("keeps its name", "Old Map", grown.title)
        assertEquals("keeps its date", 1_766_700_000_000L, grown.createdAt)
        assertEquals("twelve places", 12, grown.map!!.places.size)
        c.pause().stop().destroy()
    }

    @Test
    fun theNumbersOfFinishedPlacesAreDrawnWhileTheNextPlaceIsBeingDrawn() {
        val c = open()
        val a = c.get()
        val board = findBoard(a)
        coastStroke(board)
        frame(a)
        clickText(a, a.getString(R.string.button_done))
        frame(a)
        // Fox's place and its rumour.
        stroke(board, 0.3f, 0.3f, 0.5f, 0.35f)
        frame(a)
        clickText(a, a.getString(R.string.button_done))
        frame(a)
        stroke(board, 0.15f, 0.86f, 0.5f, 0.86f)
        frame(a)
        clickText(a, a.getString(R.string.button_done))
        frame(a)
        // Owl draws the second place: the first one already shows its number, the second none yet.
        stroke(board, 0.5f, 0.45f, 0.7f, 0.5f)
        frame(a)
        assertEquals("only the finished place carries a number", listOf(0), a.numberSpotsForTest.map { it.place })
        val spot = a.numberSpotsForTest.single()
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        a.window.decorView.draw(Canvas(bitmap))
        val loc = IntArray(2)
        board.getLocationInWindow(loc)
        var dark = 0
        val left = loc[0] + spot.x.toInt()
        val top = loc[1] + spot.y.toInt()
        for (x in left until left + spot.size.toInt()) for (y in top until top + spot.size.toInt()) {
            if (x in 0 until w && y in 0 until h && android.graphics.Color.red(bitmap.getPixel(x, y)) < 128) dark++
        }
        assertTrue("the number is inked on the board beside the place: $dark", dark > 20)
        bitmap.recycle()
        c.pause().stop().destroy()
    }

    @Test
    fun aRecreateWithTheGrowIntentKeepsTheRoundInProgress() {
        val map = eightPlaceMap()
        val composed = GrowingMapCompose.compose(map, 1200f, 1800f, heading = "Rumours")
        val picture = GalleryPicture(
            id = Store(app).nextPictureId(), game = GrowingMapActivity.GAME_ID, title = "Old Map",
            createdAt = 1_766_700_000_000L, width = 1200f, height = 1800f,
            layers = composed.layers, notes = composed.notes, map = map,
        )
        Store(app).addPicture(picture)
        val intent = Intent(app, GrowingMapActivity::class.java).putExtra(GrowingMapActivity.EXTRA_GROW_ID, picture.id)
        var c = Robolectric.buildActivity(GrowingMapActivity::class.java, intent).setup()
        var a = c.get()
        frame(a)
        stroke(findBoard(a), 0.3f, 0.5f, 0.45f, 0.55f)
        frame(a)
        assertEquals("a line in the ninth place", 1, a.currentState.places.last().strokes.size)
        c.pause().stop().destroy()
        shadowOf(Looper.getMainLooper()).idle()
        // The same grow intent again (a recreate): the round in progress continues, it is not
        // regrown from the gallery picture.
        c = Robolectric.buildActivity(GrowingMapActivity::class.java, intent).setup()
        a = c.get()
        frame(a)
        assertEquals("still the growing round", 12, a.currentState.target)
        assertEquals("with the ninth place", 9, a.currentState.places.size)
        assertEquals("and its line kept", 1, a.currentState.places.last().strokes.size)
        c.pause().stop().destroy()
    }

    @Test
    fun aRenameWhileGrowingIsKeptAndADeletedPictureIsNotBroughtBack() {
        val map = eightPlaceMap()
        val composed = GrowingMapCompose.compose(map, 1200f, 1800f, heading = "Rumours")
        fun picture(id: Long, title: String) = GalleryPicture(
            id = id, game = GrowingMapActivity.GAME_ID, title = title,
            createdAt = 1_766_700_000_000L, width = 1200f, height = 1800f,
            layers = composed.layers, notes = composed.notes, map = map,
        )
        val first = picture(Store(app).nextPictureId(), "Old Map")
        Store(app).addPicture(first)

        // Renamed while the round is open: the finished map keeps the new name.
        var c = Robolectric.buildActivity(
            GrowingMapActivity::class.java,
            Intent(app, GrowingMapActivity::class.java).putExtra(GrowingMapActivity.EXTRA_GROW_ID, first.id),
        ).setup()
        var a = c.get()
        frame(a)
        Store(app).renamePicture(first.id, "Renamed Map")
        finishTheGrowingRound(a)
        var grown = awaitGalleryWhere { g -> g.singleOrNull()?.map?.places?.size == 12 }.single()
        assertEquals("the new name wins over the name the round started with", "Renamed Map", grown.title)
        assertEquals("still the same picture", first.id, grown.id)
        c.pause().stop().destroy()
        shadowOf(Looper.getMainLooper()).idle()

        // Deleted while the round is open: the old picture stays deleted, the finished round is
        // saved as a new picture.
        val second = picture(Store(app).nextPictureId(), "Second Map")
        Store(app).addPicture(second)
        c = Robolectric.buildActivity(
            GrowingMapActivity::class.java,
            Intent(app, GrowingMapActivity::class.java).putExtra(GrowingMapActivity.EXTRA_GROW_ID, second.id),
        ).setup()
        a = c.get()
        frame(a)
        Store(app).deletePicture(second.id)
        finishTheGrowingRound(a)
        val gallery = awaitGalleryWhere { g -> g.any { it.map?.places?.size == 12 && it.title == "Second Map" } }
        assertEquals("two pictures: the renamed map and the new one", 2, gallery.size)
        val fresh = gallery.single { it.title == "Second Map" }
        assertTrue("the deleted picture is not brought back: the new one has a new date", fresh.createdAt > 1_766_700_000_000L)
        c.pause().stop().destroy()
    }

    @Test
    fun aRestoredMapOfAnotherBoardSizeIsScaledIntoThisBoard() {
        val line = listOf(Stroke(listOf(InkPoint(120f, 220f, 1f), InkPoint(420f, 240f, 1f))))
        val coast = listOf(
            Stroke(listOf(InkPoint(60f, 60f, 1f), InkPoint(840f, 60f, 1f), InkPoint(840f, 600f, 1f), InkPoint(60f, 600f, 1f), InkPoint(60f, 60f, 1f))),
        )
        val stale = GrowingMapSnapshot(
            coast = coast,
            places = listOf(MapPlace(strokes = line, rumour = line), MapPlace()),
            step = MapStep.PLACE,
            width = 900f,
            height = 1100f,
        )
        Store(app).saveSession(io.github.wdaniel1993.inkduo.core.data.Session(GrowingMapActivity.GAME_ID, io.github.wdaniel1993.inkduo.core.data.GrowingMapCodec.encode(stale)))
        val c = open()
        val a = c.get()
        assertEquals("the map is kept", MapStep.PLACE, a.currentStep)
        assertEquals("with both places", 2, a.currentState.places.size)
        val board = findBoard(a)
        assertEquals("now in this board's width", board.width.toFloat(), a.currentState.width, 1f)
        assertEquals("and height", board.height.toFloat(), a.currentState.height, 1f)
        val points = (a.currentState.coast + a.currentState.places.flatMap { it.strokes + it.rumour }).flatMap { it.points }
        assertTrue(
            "every point is scaled into this board",
            points.all { it.x >= 0f && it.x <= board.width.toFloat() && it.y >= 0f && it.y <= board.height.toFloat() },
        )
        assertTrue("the lines of the step come back scaled", a.currentState.places.first().strokes.single().points.size == 2)
        c.pause().stop().destroy()
    }

    /** Draws and rumours the four places of a growing round (from a fresh grow start). */
    private fun finishTheGrowingRound(a: GrowingMapActivity) {
        val board = findBoard(a)
        for (i in 0 until 4) {
            assertEquals("place ${9 + i} waits", MapStep.PLACE, a.currentStep)
            frameStroke(a, board, 0.25f + 0.05f * i, 0.62f, 0.4f + 0.05f * i, 0.66f)
            frame(a)
            clickText(a, a.getString(R.string.button_done))
            frame(a)
            frameStroke(a, board, 0.2f, 0.86f, 0.4f + 0.05f * i, 0.86f)
            frame(a)
            clickText(a, a.getString(R.string.button_done))
            frame(a)
        }
    }

    // ---------- fixtures and helpers ----------

    /** A pen stroke that comes back to where it started: the coast. */
    private fun coastStroke(board: InkBoardView) {
        val bw = board.width.toFloat().coerceAtLeast(100f)
        val bh = board.height.toFloat().coerceAtLeast(100f)
        val pts = listOf(
            0.15f to 0.15f, 0.75f to 0.12f, 0.80f to 0.60f, 0.18f to 0.62f, 0.15f to 0.15f,
        ).map { (fx, fy) -> bw * fx to bh * fy }
        val down = MotionEvent.obtain(1000L, 1000L, MotionEvent.ACTION_DOWN, pts.first().first, pts.first().second, 0)
        board.dispatchTouchEvent(down); down.recycle()
        for (i in 1 until pts.size) {
            val move = MotionEvent.obtain(1000L, 1000L + 10L * i, MotionEvent.ACTION_MOVE, pts[i].first, pts[i].second, 0)
            board.dispatchTouchEvent(move); move.recycle()
        }
        val up = MotionEvent.obtain(1000L, 1000L + 10L * pts.size, MotionEvent.ACTION_UP, pts.last().first, pts.last().second, 0)
        board.dispatchTouchEvent(up); up.recycle()
        shadowOf(Looper.getMainLooper()).idle()
    }

    /** A finished eight-place map with a coast, one prompt and a rumour for every place. */
    private fun eightPlaceMap(): GrowingMapSnapshot {
        fun line(y: Float) = listOf(Stroke(listOf(InkPoint(120f, y, 1f), InkPoint(420f, y + 20f, 1f))))
        val places = (0 until 8).map { i ->
            MapPlace(
                prompt = if (i == 0) GrowingMapPrompts.allEn[0] else "",
                strokes = line(220f + i * 90f),
                rumour = line(1250f + i * 40f),
            )
        }
        return GrowingMapSnapshot(
            coast = listOf(Stroke(listOf(InkPoint(60f, 60f, 1f), InkPoint(840f, 60f, 1f), InkPoint(840f, 960f, 1f), InkPoint(60f, 960f, 1f), InkPoint(60f, 60f, 1f)))),
            places = places,
            step = MapStep.NAMING,
            target = 8,
            width = 900f,
            height = 1100f,
        )
    }

    private fun open(intent: Intent = Intent(app, GrowingMapActivity::class.java)): ActivityController<GrowingMapActivity> {
        val c = Robolectric.buildActivity(GrowingMapActivity::class.java, intent).setup()
        frame(c.get())
        return c
    }

    private fun GrowingMapActivity.stateNumbered(): List<Int> =
        GrowingMapRules.numberedPlaces(currentState)

    private fun find(v: View, pred: (View) -> Boolean): View? {
        if (pred(v)) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) find(v.getChildAt(i), pred)?.let { return it }
        return null
    }

    private fun findBoard(activity: Activity): InkBoardView =
        if (activity is GrowingMapActivity) activity.boardForTest
        else find(activity.window.decorView) { it is InkBoardView } as InkBoardView

    private fun cards(activity: Activity): List<PlayerCardView> {
        val out = ArrayList<PlayerCardView>()
        fun walk(v: View) {
            if (v is PlayerCardView) out.add(v)
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(activity.window.decorView)
        return out
    }

    private fun statusText(activity: Activity): String =
        (find(activity.window.decorView) { it.tag == BoardGameActivity.STATUS_TAG } as? android.widget.TextView)?.text?.toString() ?: ""

    private fun allText(activity: Activity): String {
        val out = StringBuilder()
        fun walk(v: View) {
            if (v.visibility != View.VISIBLE) return
            if (v is android.widget.TextView) out.append(v.text).append(' ')
            if (v.contentDescription != null) out.append(v.contentDescription).append(' ')
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(activity.window.decorView)
        return out.toString()
    }

    private fun handoverVisible(activity: Activity): Boolean {
        fun walk(v: View): Boolean {
            if (v is HandoverView && v.visibility == View.VISIBLE) return true
            if (v is ViewGroup) for (i in 0 until v.childCount) if (walk(v.getChildAt(i))) return true
            return false
        }
        return walk(activity.window.decorView)
    }

    private fun findEditText(view: View): EditText? {
        if (view is EditText) return view
        if (view is ViewGroup) for (i in 0 until view.childCount) findEditText(view.getChildAt(i))?.let { return it }
        return null
    }

    private fun frame(activity: Activity) {
        val decor = activity.window.decorView
        decor.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        decor.layout(0, 0, w, h)
        decor.draw(Canvas(Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)))
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun clickText(activity: Activity, label: String) {
        val found = find(activity.window.decorView) { v ->
            v.visibility == View.VISIBLE && ((v is android.widget.TextView && v.text.toString() == label) || v.contentDescription?.toString() == label)
        }
        assertNotNull("button $label", found)
        found!!.performClick()
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun stroke(board: InkBoardView, x0f: Float, y0f: Float, x1f: Float, y1f: Float) {
        val bw = board.width.toFloat().coerceAtLeast(100f)
        val bh = board.height.toFloat().coerceAtLeast(100f)
        val x0 = bw * x0f
        val y0 = bh * y0f
        val x1 = bw * x1f
        val y1 = bh * y1f
        val down = MotionEvent.obtain(1000L, 1000L, MotionEvent.ACTION_DOWN, x0, y0, 0)
        board.dispatchTouchEvent(down); down.recycle()
        val move = MotionEvent.obtain(1000L, 1010L, MotionEvent.ACTION_MOVE, (x0 + x1) / 2f, (y0 + y1) / 2f, 0)
        board.dispatchTouchEvent(move); move.recycle()
        val up = MotionEvent.obtain(1000L, 1020L, MotionEvent.ACTION_UP, x1, y1, 0)
        board.dispatchTouchEvent(up); up.recycle()
        shadowOf(Looper.getMainLooper()).idle()
    }

    /**
     * Draws inside the map's own frame: a map grown from the gallery is fitted into this board
     * and only takes ink inside its frame (see GrowingMapActivity.onStroke).
     */
    private fun frameStroke(a: GrowingMapActivity, board: InkBoardView, x0f: Float, y0f: Float, x1f: Float, y1f: Float) {
        val f = a.currentState.frame
        if (f == null) {
            stroke(board, x0f, y0f, x1f, y1f)
            return
        }
        val x0 = f.left + f.width * x0f
        val y0 = f.top + f.height * y0f
        val x1 = f.left + f.width * x1f
        val y1 = f.top + f.height * y1f
        val down = MotionEvent.obtain(1000L, 1000L, MotionEvent.ACTION_DOWN, x0, y0, 0)
        board.dispatchTouchEvent(down); down.recycle()
        val move = MotionEvent.obtain(1000L, 1010L, MotionEvent.ACTION_MOVE, (x0 + x1) / 2f, (y0 + y1) / 2f, 0)
        board.dispatchTouchEvent(move); move.recycle()
        val up = MotionEvent.obtain(1000L, 1020L, MotionEvent.ACTION_UP, x1, y1, 0)
        board.dispatchTouchEvent(up); up.recycle()
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun awaitGallery(expected: Int): List<GalleryPicture> {
        for (i in 0 until 150) {
            val g = Store(app).loadGallery()
            if (g.size >= expected) return g
            Thread.sleep(30)
        }
        return Store(app).loadGallery()
    }

    private fun awaitGalleryWhere(pred: (List<GalleryPicture>) -> Boolean): List<GalleryPicture> {
        for (i in 0 until 150) {
            val g = Store(app).loadGallery()
            if (pred(g)) return g
            Thread.sleep(30)
        }
        return Store(app).loadGallery()
    }
}
