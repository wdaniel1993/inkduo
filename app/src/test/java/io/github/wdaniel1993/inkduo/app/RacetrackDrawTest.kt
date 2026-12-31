package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.Pt
import io.github.wdaniel1993.inkduo.games.racetrack.Racetrack
import io.github.wdaniel1993.inkduo.games.racetrack.Track
import io.github.wdaniel1993.inkduo.games.racetrack.decodeTrack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import java.time.Duration
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * The "draw your own" page: a closed loop drawn with the pen comes back as a track (smoothed, four
 * cells wide) that the race can start on; a stroke that is not a loop is refused with its reason
 * and its ink is taken away.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w1080dp-h1440dp-mdpi")
class RacetrackDrawTest {

    private val pageWidth = 1080
    private val pageHeight = 1440
    private val app get() = RuntimeEnvironment.getApplication()

    @Test
    fun aClosedLoopComesBackAsATrack() {
        val controller = open()
        try {
            val activity = controller.get()
            val board = findBoard(activity.window.decorView)!!
            val area = Area(0f, 0f, board.width.toFloat(), board.height.toFloat())
            val loop = (0 until 48).map { i ->
                val a = Math.toRadians(360.0 * i / 48)
                val o = Racetrack.point(area, 0, 0)
                val cell = Racetrack.cell(area)
                Pt(o.x + (10.0 + 6.0 * cos(a)).toFloat() * cell, o.y + (13.0 + 8.0 * sin(a)).toFloat() * cell)
            } + listOf(
                Racetrack.point(area, 0, 0).let { o -> Pt(o.x + 16f * Racetrack.cell(area), o.y + 13f * Racetrack.cell(area)) },
            )
            draw(board, loop)

            val shadow = shadowOf(activity)
            assertTrue("the page closes on an accepted loop", activity.isFinishing)
            assertEquals(Activity.RESULT_OK, shadow.resultCode)
            val text = shadow.resultIntent?.getStringExtra(RacetrackDrawActivity.EXTRA_TRACK)
            assertNotNull("the track travels back to the race", text)
            val track: Track = decodeTrack(text!!)
            assertTrue("a loop of more than three points", track.centre.size >= 3)
            assertEquals("the loop is about the ellipse drawn: 6 x 8 cells round", ellipseLength(6f, 8f), Racetrack.loopLength(track.centre), 8f)
            assertTrue("the road is four cells wide", Racetrack.ROAD_WIDTH == 4f)
        } finally {
            close(controller)
        }
    }

    @Test
    fun aStrokeThatIsNotALoopIsRefusedWithItsReason() {
        val controller = open()
        try {
            val activity = controller.get()
            val board = findBoard(activity.window.decorView)!!
            val area = Area(0f, 0f, board.width.toFloat(), board.height.toFloat())
            val o = Racetrack.point(area, 0, 0)
            val cell = Racetrack.cell(area)
            draw(board, listOf(Pt(o.x + 4 * cell, o.y + 6 * cell), Pt(o.x + 8 * cell, o.y + 6 * cell)))
            val status = findTagged(activity.window.decorView, BoardGameActivity.STATUS_TAG) as? TextView
            assertEquals("the reason is in the status line", "Draw one closed loop", status?.text?.toString())
            assertTrue("the page stays open", !activity.isFinishing)
            assertEquals("the refused ink is gone", 0, board.strokeCount)
        } finally {
            close(controller)
        }
    }

    @Test
    fun nobodyHasATurnOnTheDrawPageSoThereAreNoPlayerCards() {
        val controller = open()
        try {
            val activity = controller.get()
            var cards = 0
            val texts = StringBuilder()
            fun walk(v: View) {
                if (v is PlayerCardView) cards++
                if (v is TextView) texts.append(v.text).append('|')
                if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
            }
            walk(activity.window.decorView)
            assertEquals("no Fox or Owl card on the draw page", 0, cards)
            assertTrue(
                "the page says the race runs the way you draw: $texts",
                texts.contains("the race runs the way you draw"),
            )
        } finally {
            close(controller)
        }
    }

    private fun ellipseLength(rx: Float, ry: Float): Float {
        // Ramanujan's approximation of an ellipse perimeter.
        val h = ((rx - ry) * (rx - ry)) / ((rx + ry) * (rx + ry))
        return (Math.PI * (rx + ry) * (1 + 3 * h / (10 + Math.sqrt(4.0 - 3 * h)))).toFloat()
    }

    private fun draw(board: InkBoardView, pts: List<Pt>) {
        val first = pts.first()
        val down = MotionEvent.obtain(1000L, 1000L, MotionEvent.ACTION_DOWN, first.x, first.y, 0)
        board.dispatchTouchEvent(down)
        down.recycle()
        pts.drop(1).forEachIndexed { i, p ->
            val e = MotionEvent.obtain(1000L, 1005L + i, MotionEvent.ACTION_MOVE, p.x, p.y, 0)
            board.dispatchTouchEvent(e)
            e.recycle()
        }
        val last = pts.last()
        val up = MotionEvent.obtain(1000L, 1005L + pts.size, MotionEvent.ACTION_UP, last.x, last.y, 0)
        board.dispatchTouchEvent(up)
        up.recycle()
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun open(): ActivityController<RacetrackDrawActivity> {
        val intent = android.content.Intent().setClass(app, RacetrackDrawActivity::class.java)
        val controller = Robolectric.buildActivity(RacetrackDrawActivity::class.java, intent).setup()
        shadowOf(Looper.getMainLooper()).idle()
        settle(controller.get())
        return controller
    }

    private fun close(controller: ActivityController<*>) {
        controller.pause().stop().destroy()
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun settle(activity: Activity) {
        val decor = activity.window.decorView
        repeat(4) {
            decor.requestLayout()
            decor.measure(
                View.MeasureSpec.makeMeasureSpec(pageWidth, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(pageHeight, View.MeasureSpec.EXACTLY),
            )
            decor.layout(0, 0, pageWidth, pageHeight)
            shadowOf(Looper.getMainLooper()).idle()
        }
        val bitmap = Bitmap.createBitmap(pageWidth, pageHeight, Bitmap.Config.ARGB_8888)
        decor.draw(Canvas(bitmap))
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun findBoard(view: View): InkBoardView? {
        if (view is InkBoardView) return view
        if (view is ViewGroup) for (i in 0 until view.childCount) findBoard(view.getChildAt(i))?.let { return it }
        return null
    }

    private fun findTagged(view: View, tag: String): View? {
        if (view.tag == tag) return view
        if (view is ViewGroup) for (i in 0 until view.childCount) findTagged(view.getChildAt(i), tag)?.let { return it }
        return null
    }
}
