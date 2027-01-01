package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import io.github.wdaniel1993.inkduo.core.data.Session
import io.github.wdaniel1993.inkduo.core.data.Store
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.DrawnStroke
import io.github.wdaniel1993.inkduo.core.game.InkStyle
import io.github.wdaniel1993.inkduo.core.ink.InkPoint
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import io.github.wdaniel1993.inkduo.games.papersoccer.PaperSoccer
import io.github.wdaniel1993.inkduo.games.papersoccer.PaperSoccerCodec
import io.github.wdaniel1993.inkduo.games.papersoccer.PaperSoccerState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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

/** A Paper Soccer game saved by 0.3.0 (old 48 dp, 8:10 pitch inset) continues after the update. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w992dp-h1323dp-300dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PaperSoccerUpdateTest {

    private val app get() = RuntimeEnvironment.getApplication()
    private val w get() = app.resources.displayMetrics.widthPixels
    private val h get() = app.resources.displayMetrics.heightPixels

    @Before
    fun clean() {
        app.getSharedPreferences("inkduo", Context.MODE_PRIVATE).edit().clear().commit()
        Store(app).clearSession("paperSoccer")
    }

    @Test
    fun aSoccerGameSavedBy030ContinuesWithItsInk() {
        val first = Robolectric.buildActivity(PaperSoccerActivity::class.java).setup()
        shadowOf(Looper.getMainLooper()).idle()
        frame(first.get())
        val board = findBoard(first.get().window.decorView)!!
        val density = first.get().resources.displayMetrics.density
        // The 0.3.0 pitch rectangle for this board.
        val oldPitch = Ui.boardArea(Area(0f, 0f, board.width.toFloat(), board.height.toFloat()), 8f / 10f, 48f * density)
        fun id(x: Int, y: Int) = y * (PaperSoccer.COLS + 1) + x
        val ball = id(4, 5)
        val right = id(5, 5)
        val oldState = PaperSoccerState(oldPitch, PaperSoccer.COLS, PaperSoccer.ROWS, ball = right, used = listOf(PaperSoccerState.key(ball, right)), turn = 1, starter = 0)
        val p0 = oldState.point(ball)
        val p1 = oldState.point(right)
        val ink = listOf(DrawnStroke(InkStyle.SOLID, Stroke(listOf(InkPoint(p0.x, p0.y, 1f), InkPoint(p1.x, p1.y, 1f)))))
        first.pause().stop().destroy()
        Store(app).saveSession(Session("paperSoccer", PaperSoccerCodec.encode(oldState), ink = ink))

        val again = Robolectric.buildActivity(PaperSoccerActivity::class.java).setup()
        shadowOf(Looper.getMainLooper()).idle()
        frame(again.get())
        val restored = again.get().stateForTest()
        assertNotNull("the 0.3.0 soccer game is restored, not replaced", restored)
        restored as PaperSoccerState
        assertEquals("the ball is where the old game left it", right, restored.ball)
        assertTrue("the old move is still there", restored.used.contains(PaperSoccerState.key(ball, right)))
        // Since the window-fit rule the old 0.3.0 pitch is fitted into the current pitch rectangle
        // (one scale, centred), not kept at its old pixels: the points follow the pitch the painter draws.
        val b2 = findBoard(again.get().window.decorView)!!
        val boardArea = Area(0f, 0f, b2.width.toFloat(), b2.height.toFloat())
        val currentPitch = PaperSoccerActivity.pitchArea(boardArea, density)
        val fitted = io.github.wdaniel1993.inkduo.core.game.BoardFit.fitted(oldPitch, currentPitch)
        assertEquals("the pitch is fitted to the current pitch rectangle", fitted.left, restored.area.left, 0.5f)
        assertEquals(fitted.top, restored.area.top, 0.5f)
        assertEquals(fitted.width, restored.area.width, 0.5f)
        assertEquals(fitted.height, restored.area.height, 0.5f)
        assertEquals("the hand-drawn ink came back", 1, b2.strokeCount)
        val inkBack = b2.strokes().single().stroke
        val f = io.github.wdaniel1993.inkduo.core.game.BoardFit.between(oldPitch, currentPitch)
        assertEquals("and it took the same frame", f.map(ink.single().stroke).points, inkBack.points)
        again.pause().stop().destroy()
    }

    private fun findBoard(root: View): InkBoardView? {
        if (root is InkBoardView) return root
        if (root is ViewGroup) for (i in 0 until root.childCount) findBoard(root.getChildAt(i))?.let { return it }
        return null
    }

    private fun frame(activity: Activity) {
        val decor = activity.window.decorView
        decor.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        decor.layout(0, 0, w, h)
        decor.draw(Canvas(Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)))
        shadowOf(Looper.getMainLooper()).idle()
    }
}
