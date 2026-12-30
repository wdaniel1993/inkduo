package io.github.wdaniel1993.inkduo.app

import android.content.Intent
import android.os.Bundle
import io.github.wdaniel1993.inkduo.R
import io.github.wdaniel1993.inkduo.app.boards.BoardPaints
import io.github.wdaniel1993.inkduo.app.boards.RacetrackPainter
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.MoveResult
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import io.github.wdaniel1993.inkduo.games.racetrack.Racetrack
import io.github.wdaniel1993.inkduo.games.racetrack.encodeTrack

/**
 * "Draw your own" track: one closed loop with the pen, lift to check it. The app smooths the loop
 * and builds a track about four cells wide around it; a loop that crosses itself, is too short,
 * leaves the page or comes back too close to itself is refused with the reason in the status line
 * and the ink is taken away. An accepted loop goes back to the race screen as [EXTRA_TRACK].
 */
class RacetrackDrawActivity : TogetherActivity() {

    private lateinit var screen: TogetherScreen
    private val paints by lazy { BoardPaints(resources.displayMetrics.density, Design.Art(this), this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startSession()
        screen = TogetherScreen(
            this,
            getString(R.string.racetrack_draw_title),
            gameId = "racetrack",
            onReady = {},
            onStroke = { stroke -> loop(stroke) },
            onDone = {},
            onUndo = null,
            showDone = false,
        )
        screen.setPrompt(getString(R.string.racetrack_draw_how))
        screen.setTurn(0, getString(R.string.how_racetrack_draw))
        screen.setStatus("")
        // The guide under the ink: the dot grid and the box the loop has to stay inside.
        screen.board.underlay = { canvas ->
            RacetrackPainter.drawGuide(canvas, Area(0f, 0f, screen.board.width.toFloat(), screen.board.height.toFloat()), paints)
        }
        screen.pen.setPaused(false)
    }

    private fun loop(stroke: Stroke) {
        val board = screen.board
        val area = Area(0f, 0f, board.width.toFloat(), board.height.toFloat())
        when (val result = Racetrack.trackFromStrokes(area, listOf(stroke))) {
            is MoveResult.Accepted -> {
                setResult(RESULT_OK, Intent().putExtra(EXTRA_TRACK, encodeTrack(result.move)))
                finish()
            }
            is MoveResult.Rejected -> {
                // Not a track: the ink goes again and the reason stays in the status line.
                board.clearStrokes()
                screen.setStatus(Messages.localize(this, result.message))
                screen.pen.setPaused(false)
                screen.pen.requestRedraw(full = false, region = null)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        screen.pen.onStart()
    }

    override fun onStop() {
        screen.pen.onStop()
        super.onStop()
    }

    override fun onDestroy() {
        screen.pen.onDestroy()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_TRACK = "racetrack.track"
    }
}
