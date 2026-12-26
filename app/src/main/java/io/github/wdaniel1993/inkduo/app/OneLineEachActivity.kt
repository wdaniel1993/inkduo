package io.github.wdaniel1993.inkduo.app

import android.app.AlertDialog
import android.os.Bundle
import android.widget.EditText
import io.github.wdaniel1993.inkduo.R
import io.github.wdaniel1993.inkduo.core.data.GalleryPicture
import io.github.wdaniel1993.inkduo.core.data.Prompts
import io.github.wdaniel1993.inkduo.core.game.DrawnStroke
import io.github.wdaniel1993.inkduo.core.game.InkStyle
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import java.util.Random

/**
 * One Line Each (Together): both see the same prompt and take turns adding one line each, without
 * talking. After twelve lines the picture is revealed, named and saved to the gallery.
 */
class OneLineEachActivity : TogetherActivity() {

    private lateinit var screen: TogetherScreen
    private lateinit var prompt: String
    private val strokes = ArrayList<DrawnStroke>()
    private val random = Random()
    private var drawing = false
    private var finished = false
    private val total = TOTAL_LINES

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startSession()
        prompt = Prompts.next(random)
        screen = TogetherScreen(
            this,
            getString(R.string.title_onelineeach),
            gameId = "oneLineEach",
            onReady = { onReady() },
            onStroke = { stroke -> onStroke(stroke) },
            onDone = {},
            onUndo = null,
            showDone = false,
        )
        screen.setPrompt(getString(R.string.prompt_line, prompt))
        screen.board.example = { canvas -> drawExample(canvas) }
        showHandover()
    }

    /** Example: a short dotted line, only until the first line of the very first game. */
    private fun drawExample(canvas: android.graphics.Canvas) {
        if (!drawing || strokes.isNotEmpty() || RuleCard.exampleDone(this, "oneLineEach")) return
        val w = canvas.width.toFloat()
        val h = canvas.height.toFloat()
        canvas.drawLine(w * 0.42f, h * 0.5f, w * 0.58f, h * 0.44f, Design.dotted(resources.displayMetrics.density))
    }

    private fun current(): Int = strokes.size % 2

    private fun showHandover() {
        drawing = false
        val player = current()
        screen.showHandover(
            getString(R.string.handover_to, Ui.playerName(this, player)),
            getString(R.string.oneline_handover_line),
            player,
            getString(R.string.title_onelineeach),
        )
    }

    private fun onReady() {
        drawing = true
        screen.hideHandover()
        showStatus()
        screen.pen.requestRedraw(full = false, region = null)
    }

    private fun showStatus() {
        screen.setStatus(
            getString(R.string.oneline_status, Ui.playerName(this, current()), getString(R.string.how_oneline), prompt, strokes.size + 1),
        )
    }

    private fun onStroke(stroke: Stroke) {
        if (!drawing || finished) return
        val drawn = DrawnStroke(InkStyle.SOLID, stroke)
        strokes.add(drawn)
        screen.board.add(drawn)
        drawing = false
        if (strokes.isNotEmpty() && !RuleCard.exampleDone(this, "oneLineEach")) RuleCard.markExampleDone(this, "oneLineEach")
        screen.pen.requestRedraw(full = false, region = stroke.bounds(24f * resources.displayMetrics.density))
        if (strokes.size >= total) askName() else showHandover()
    }

    private fun askName() {
        val input = EditText(this).apply {
            setText(prompt)
            setSelection(text.length)
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.oneline_name_prompt)
            .setView(input)
            .setCancelable(false)
            .setPositiveButton(R.string.button_name) { _, _ -> reveal(input.text.toString().ifBlank { prompt }) }
            .setNegativeButton(R.string.button_cancel) { _, _ -> reveal(prompt) }
            .show()
    }

    private fun reveal(title: String) {
        finished = true
        val board = screen.board
        val picture = GalleryPicture(
            id = store.nextPictureId(),
            game = "oneLineEach",
            title = title,
            createdAt = System.currentTimeMillis(),
            width = board.width.toFloat(),
            height = board.height.toFloat(),
            layers = strokes.toList(),
        )
        saver.post { store.addPicture(picture) }
        screen.showReveal(RevealView(this, getString(R.string.oneline_reveal, title), picture, prompt) { restart() })
    }

    private fun restart() {
        strokes.clear()
        finished = false
        drawing = false
        prompt = Prompts.next(random)
        screen.hideReveal()
        screen.board.clearStrokes()
        screen.setPrompt(getString(R.string.prompt_line, prompt))
        showHandover()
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
        const val TOTAL_LINES = 12
    }
}
