package io.github.wdaniel1993.inkduo.app

import android.os.Bundle
import android.view.View
import io.github.wdaniel1993.inkduo.R
import io.github.wdaniel1993.inkduo.core.data.GalleryPicture
import io.github.wdaniel1993.inkduo.core.data.Prompts
import io.github.wdaniel1993.inkduo.core.game.DrawnStroke
import io.github.wdaniel1993.inkduo.core.game.styleFor
import io.github.wdaniel1993.inkduo.core.game.InkStyle
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import java.util.Random

/**
 * Two Halves (Together): both get the same prompt. Fox draws the left half, Owl the right half,
 * seeing only a strip at the seam of Fox's half. Then the two halves are revealed as one picture
 * and saved to the gallery.
 */
class TwoHalvesActivity : TogetherActivity() {

    private enum class Phase { FOX_DRAW, OWL_DRAW, REVEAL }

    private lateinit var screen: TogetherScreen
    private lateinit var prompt: String
    private var phase = Phase.FOX_DRAW
    private val strokes = ArrayList<DrawnStroke>()
    private var leftCount = 0
    private val random = Random()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startSession()
        prompt = Prompts.next(random)
        screen = TogetherScreen(
            this,
            getString(R.string.title_twohalves),
            gameId = "twoHalves",
            onReady = { onReady() },
            onStroke = { stroke -> onStroke(stroke) },
            onDone = { onDone() },
            onUndo = { undo() },
        )
        screen.setPrompt(getString(R.string.prompt_line, prompt))
        screen.board.underlay = { canvas -> drawSeam(canvas) }
        screen.board.example = { canvas -> drawExample(canvas) }
        handoverFox()
    }

    private fun drawSeam(canvas: android.graphics.Canvas) {
        val x = screen.board.width / 2f
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.GRAY
            style = android.graphics.Paint.Style.STROKE
            strokeWidth = 2f * resources.displayMetrics.density
            pathEffect = android.graphics.DashPathEffect(floatArrayOf(8f, 8f), 0f)
        }
        canvas.drawLine(x, 0f, x, screen.board.height.toFloat(), paint)
    }

    /** Example: a dotted line inside the half of the player who is about to draw. */
    private fun drawExample(canvas: android.graphics.Canvas) {
        if (strokes.isNotEmpty() || RuleCard.exampleDone(this, "twoHalves")) return
        val w = screen.board.width.toFloat()
        val h = screen.board.height.toFloat()
        val paint = Design.dotted(resources.displayMetrics.density)
        if (phase == Phase.FOX_DRAW) {
            canvas.drawLine(w * 0.12f, h * 0.5f, w * 0.36f, h * 0.32f, paint)
        } else {
            canvas.drawLine(w * 0.64f, h * 0.32f, w * 0.88f, h * 0.5f, paint)
        }
    }

    private fun handoverFox() {
        screen.showHandover(
            getString(R.string.handover_to, Ui.playerName(this, 0)),
            getString(R.string.handover_prompt, getString(R.string.how_twohalves_left), prompt),
            0,
            getString(R.string.title_twohalves),
        )
    }

    private fun handoverOwl() {
        screen.showHandover(
            getString(R.string.handover_to, Ui.playerName(this, 1)),
            getString(R.string.handover_prompt, getString(R.string.how_twohalves_right), prompt),
            1,
            getString(R.string.title_twohalves),
        )
    }

    private fun onReady() {
        screen.hideHandover()
        if (phase == Phase.OWL_DRAW) beginOwlView()
        val who = if (phase == Phase.FOX_DRAW) 0 else 1
        val how = getString(if (phase == Phase.FOX_DRAW) R.string.how_twohalves_left else R.string.how_twohalves_right)
        screen.setTurn(who, how)
        screen.setStatus("")
        screen.pen.requestRedraw(full = false, region = null)
    }

    private fun beginOwlView() {
        // Owl sees only a strip of Fox's half at the seam; his own strokes show in full.
        val strip = Design.dp(this, 40)
        screen.board.revealStrip = android.graphics.Rect(screen.board.width / 2 - strip, 0, screen.board.width / 2, screen.board.height)
        screen.board.revealFrom = leftCount
    }

    private fun onStroke(stroke: Stroke) {
        if (phase == Phase.REVEAL) return
        val board = screen.board
        val seam = board.width / 2f
        val fox = phase == Phase.FOX_DRAW
        val start = stroke.points.first()
        // A stroke has to start in the player's own half; it may run over the seam and is cut
        // there, so a line drawn on both halves can connect at the fold.
        val startsOwn = if (fox) start.x <= seam else start.x >= seam
        if (!startsOwn) {
            screen.setStatus(getString(R.string.twohalves_wrong_half))
            screen.pen.requestRedraw(full = false, region = stroke.bounds(24f * resources.displayMetrics.density))
            return
        }
        val exampleShown = !RuleCard.exampleDone(this, "twoHalves")
        val clipped = Stroke(
            stroke.points.map { p -> if (fox) p.copy(x = minOf(p.x, seam)) else p.copy(x = maxOf(p.x, seam)) },
        )
        val drawn = DrawnStroke(styleFor(if (fox) 0 else 1), clipped)
        strokes.add(drawn)
        board.add(drawn)
        screen.setStatus("")
        if (exampleShown) {
            RuleCard.markExampleDone(this, "twoHalves")
            screen.pen.requestRedraw(full = false, region = null)
        } else {
            screen.pen.requestRedraw(full = false, region = stroke.bounds(24f * resources.displayMetrics.density))
        }
    }

    private fun onDone() {
        when (phase) {
            Phase.FOX_DRAW -> {
                leftCount = strokes.size
                phase = Phase.OWL_DRAW
                handoverOwl()
            }
            Phase.OWL_DRAW -> reveal()
            Phase.REVEAL -> Unit
        }
    }

    private fun undo() {
        if (phase == Phase.FOX_DRAW && strokes.isEmpty()) return
        if (phase == Phase.OWL_DRAW && strokes.size <= leftCount) return
        if (strokes.isEmpty()) return
        strokes.removeAt(strokes.size - 1)
        screen.board.truncate(strokes.size)
        screen.pen.requestRedraw(full = false, region = null)
    }

    private fun reveal() {
        phase = Phase.REVEAL
        val board = screen.board
        val picture = GalleryPicture(
            id = store.nextPictureId(),
            game = "twoHalves",
            title = prompt,
            createdAt = System.currentTimeMillis(),
            width = board.width.toFloat(),
            height = board.height.toFloat(),
            layers = strokes.toList(),
        )
        saver.post { store.addPicture(picture) }
        screen.board.revealStrip = null
        screen.showReveal(RevealView(this, picture, prompt) { restart() })
    }

    private fun restart() {
        strokes.clear()
        leftCount = 0
        phase = Phase.FOX_DRAW
        prompt = Prompts.next(random)
        screen.hideReveal()
        screen.board.clearStrokes()
        screen.board.revealStrip = null
        screen.setPrompt(getString(R.string.prompt_line, prompt))
        // The example belongs to the first game of a session only.
        handoverFox()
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
}
