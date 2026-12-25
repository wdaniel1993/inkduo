package io.github.wdaniel1993.inkduo.app

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import io.github.wdaniel1993.inkduo.core.data.GalleryPicture
import io.github.wdaniel1993.inkduo.core.data.Session
import io.github.wdaniel1993.inkduo.core.data.Store
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.DrawnStroke
import io.github.wdaniel1993.inkduo.core.game.InkStyle
import io.github.wdaniel1993.inkduo.core.ink.InkPoint
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import io.github.wdaniel1993.inkduo.games.foldedmonster.FoldedMonster
import io.github.wdaniel1993.inkduo.games.foldedmonster.FoldedMonsterCodec
import io.github.wdaniel1993.inkduo.games.foldedmonster.MonsterGeometry
import io.github.wdaniel1993.inkduo.games.foldedmonster.MonsterPhase
import io.github.wdaniel1993.inkduo.games.foldedmonster.MonsterState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Opens every Activity on the JVM (Robolectric), lays the page out at tablet size and draws a
 * frame, plus a Folded Monster session saved in each phase. A crash in a field initialiser or a
 * broken restore path then fails CI before an APK reaches a tablet.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class ActivitySmokeTest {

    private val pageWidth = 1080
    private val pageHeight = 1440

    private val app: Application get() = RuntimeEnvironment.getApplication()

    @Test
    fun everyActivityOpensAndDrawsAFrame() {
        Store(app).addPicture(samplePicture())
        val pictureId = Store(app).loadGallery().first().id
        val launches = listOf(
            MenuActivity::class.java to Intent(),
            RulesActivity::class.java to Intent().putExtra(RulesActivity.EXTRA_GAME, "squiggle"),
            RulesActivity::class.java to Intent().putExtra(RulesActivity.EXTRA_GAME, "ticTacToe"),
            RulesActivity::class.java to Intent().putExtra(RulesActivity.EXTRA_GAME, "foldedMonster"),
            RulesActivity::class.java to Intent().putExtra(RulesActivity.EXTRA_GAME, "dotsAndBoxes"),
            RulesActivity::class.java to Intent().putExtra(RulesActivity.EXTRA_GAME, "paperSoccer"),
            SquiggleActivity::class.java to Intent(),
            MonsterActivity::class.java to Intent(),
            TicTacToeActivity::class.java to Intent(),
            DotsAndBoxesActivity::class.java to Intent(),
            DotsAndBoxesActivity::class.java to Intent().putExtra(DotsAndBoxesActivity.EXTRA_QUICK, true),
            PaperSoccerActivity::class.java to Intent(),
            GalleryActivity::class.java to Intent(),
            PictureActivity::class.java to Intent().putExtra(PictureActivity.EXTRA_ID, pictureId),
        )
        for ((activityClass, intent) in launches) {
            openAndDraw(activityClass, intent, "${activityClass.simpleName}")
        }
    }

    @Test
    fun everySavedFoldedMonsterPhaseOpensAndDraws() {
        val states = monsterPhases(Area(0f, 0f, pageWidth.toFloat(), pageHeight.toFloat()))
        assertEquals(8, states.size)
        for ((name, state) in states) {
            Store(app).saveSession(Session(FoldedMonsterCodec.gameId, FoldedMonsterCodec.encode(state)))
            openAndDraw(MonsterActivity::class.java, Intent(), "Folded Monster at '$name'")
        }
    }

    private fun <T : android.app.Activity> openAndDraw(activityClass: Class<T>, intent: Intent, what: String) {
        intent.setClass(app, activityClass)
        val activity = Robolectric.buildActivity(activityClass, intent).setup().get()
        shadowOf(Looper.getMainLooper()).idle()
        val decor = activity.window.decorView
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(pageWidth, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(pageHeight, View.MeasureSpec.EXACTLY),
        )
        decor.layout(0, 0, pageWidth, pageHeight)
        shadowOf(Looper.getMainLooper()).idle()
        val bitmap = Bitmap.createBitmap(pageWidth, pageHeight, Bitmap.Config.ARGB_8888)
        decor.draw(Canvas(bitmap))
        assertNotEquals("$what drew no frame at all", 0, bitmap.getPixel(pageWidth / 2, pageHeight / 2))
    }

    private fun samplePicture(): GalleryPicture = GalleryPicture(
        id = 1L,
        game = "squiggle",
        title = "smoke",
        createdAt = 1L,
        width = 1080f,
        height = 1200f,
        layers = listOf(
            DrawnStroke(InkStyle.HEAVY, line(100f, 100f, 400f, 300f)),
            DrawnStroke(InkStyle.SOLID, line(400f, 300f, 700f, 200f)),
        ),
    )

    private fun line(x0: Float, y0: Float, x1: Float, y1: Float): Stroke =
        Stroke(listOf(InkPoint(x0, y0, 1f), InkPoint(x1, y1, 1f)))

    /** A stroke inside the zone of the part that is being drawn in [state]. */
    private fun strokeIn(state: MonsterState): List<Stroke> {
        val y = MonsterGeometry.band(state.partIndex, state.area.height).top + 20f
        return listOf(line(100f, y, 300f, y + 40f))
    }

    /** Every phase a Folded Monster session can be saved in, including a finished second monster. */
    private fun monsterPhases(area: Area): List<Pair<String, MonsterState>> {
        val start = FoldedMonster.start(area)
        val afterHead = FoldedMonster.commitPart(start, strokeIn(start))
        val drawingBody = FoldedMonster.handOver(afterHead)
        val afterBody = FoldedMonster.commitPart(drawingBody, strokeIn(drawingBody))
        val drawingLegs = FoldedMonster.handOver(afterBody)
        val reveal = FoldedMonster.commitPart(drawingLegs, strokeIn(drawingLegs))
        val roundTwo = FoldedMonster.name(reveal, "first")
        return listOf(
            "drawing head" to start,
            "handover to body" to afterHead,
            "drawing body" to drawingBody,
            "handover to legs" to afterBody,
            "drawing legs" to drawingLegs,
            "reveal" to reveal,
            "round two handover" to roundTwo,
            "done" to finishMonster(roundTwo, "second"),
        )
    }

    private fun finishMonster(state: MonsterState, name: String): MonsterState {
        var s = state
        var guard = 0
        while (s.phase != MonsterPhase.REVEAL && guard++ < 10) {
            s = if (s.phase == MonsterPhase.HANDOVER) FoldedMonster.handOver(s) else FoldedMonster.commitPart(s, strokeIn(s))
        }
        return FoldedMonster.name(s, name)
    }
}
