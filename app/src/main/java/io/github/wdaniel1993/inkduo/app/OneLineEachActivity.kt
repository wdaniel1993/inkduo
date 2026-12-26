package io.github.wdaniel1993.inkduo.app

import android.app.AlertDialog
import android.os.Bundle
import android.widget.EditText
import io.github.wdaniel1993.inkduo.R
import io.github.wdaniel1993.inkduo.core.data.GalleryPicture
import io.github.wdaniel1993.inkduo.core.data.OneLineEachCodec
import io.github.wdaniel1993.inkduo.core.data.OneLineSnapshot
import io.github.wdaniel1993.inkduo.core.data.Prompts
import io.github.wdaniel1993.inkduo.core.data.Session
import io.github.wdaniel1993.inkduo.core.game.DrawnStroke
import io.github.wdaniel1993.inkduo.core.game.styleFor
import io.github.wdaniel1993.inkduo.core.game.InkStyle
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import java.util.Random

/**
 * One Line Each (Together): both see the same prompt and take turns adding one line each,
 * without talking. Nothing is secret — the page stays visible and only the active player's card
 * changes. Undo takes back the last line. After twelve lines the picture is named and saved.
 */
class OneLineEachActivity : TogetherActivity() {

    private lateinit var screen: TogetherScreen
    private lateinit var prompt: String
    private val strokes = ArrayList<DrawnStroke>()
    private var asking = false
    private val random = Random()
    private var finished = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startSession()
        prompt = Prompts.next(random)
        screen = TogetherScreen(
            this,
            getString(R.string.title_onelineeach),
            gameId = "oneLineEach",
            onReady = {},
            onStroke = { stroke -> onStroke(stroke) },
            onDone = {},
            onUndo = { undo() },
            showDone = false,
        )
        screen.setPrompt(getString(R.string.prompt_line, prompt))
        screen.board.example = { canvas -> drawExample(canvas) }
        if (!restore()) {
            turn()
        }
        screen.pen.setPaused(false)
    }

    /** Restores a half-finished picture; false when there is nothing to continue. */
    private fun restore(): Boolean {
        val session = store.loadSession(GAME_ID)?.takeIf { it.game == GAME_ID }
        val snapshot = session?.let { runCatching { OneLineEachCodec.decode(it.state) }.getOrNull() } ?: return false
        if (snapshot.lines.isEmpty()) return false
        prompt = snapshot.prompt
        strokes.clear()
        snapshot.lines.forEachIndexed { index, line ->
            val drawn = DrawnStroke(styleFor(index % 2), line)
            strokes.add(drawn)
            screen.board.add(drawn)
        }
        screen.setPrompt(getString(R.string.prompt_line, prompt))
        turn()
        return true
    }

    private fun save() {
        if (finished) return
        saver.save(Session(GAME_ID, OneLineEachCodec.encode(OneLineSnapshot(prompt, strokes.map { it.stroke }))))
    }

    /** Example: a short dotted line, only until the first line of the very first game. */
    private fun drawExample(canvas: android.graphics.Canvas) {
        if (strokes.isNotEmpty() || RuleCard.exampleDone(this, "oneLineEach")) return
        val w = screen.board.width.toFloat()
        val h = screen.board.height.toFloat()
        canvas.drawLine(w * 0.42f, h * 0.5f, w * 0.58f, h * 0.44f, Design.dotted(resources.displayMetrics.density))
    }

    private fun current(): Int = strokes.size % 2

    /** The active player's card (black) carries the instruction; the status line counts lines. */
    private fun turn() {
        screen.setTurn(current(), getString(R.string.how_oneline))
        screen.setStatus(if (finished) "" else getString(R.string.oneline_progress, strokes.size + 1, TOTAL_LINES))
    }

    private fun onStroke(stroke: Stroke) {
        if (finished || asking || strokes.size >= TOTAL_LINES) return
        val exampleShown = !RuleCard.exampleDone(this, "oneLineEach")
        // Fox's lines are solid, Owl's dashed — the cards and the saved picture say whose is whose.
        val drawn = DrawnStroke(styleFor(current()), stroke)
        strokes.add(drawn)
        screen.board.add(drawn)
        if (strokes.size >= TOTAL_LINES) {
            // A full refresh clears the dotted example even if the line was drawn away from it.
            screen.pen.requestRedraw(full = false, region = null)
            askName()
        } else {
            if (exampleShown) RuleCard.markExampleDone(this, "oneLineEach")
            screen.pen.requestRedraw(full = false, region = if (exampleShown) null else stroke.bounds(24f * resources.displayMetrics.density))
            save()
            turn()
        }
    }

    private fun undo() {
        if (finished || strokes.isEmpty()) return
        strokes.removeAt(strokes.size - 1)
        screen.board.truncate(strokes.size)
        save()
        turn()
        screen.pen.requestRedraw(full = false, region = null)
    }

    private fun askName() {
        // Nothing may reach the board behind the dialog: the pen is off until the reveal/restart.
        asking = true
        screen.pen.setPaused(true)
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
        asking = false
        finished = true
        screen.pen.setPaused(true)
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
        saver.post { store.clearSession(GAME_ID) }
        screen.showReveal(RevealView(this, picture, prompt) { restart() })
    }

    private fun restart() {
        strokes.clear()
        finished = false
        prompt = Prompts.next(random)
        screen.hideReveal()
        screen.board.clearStrokes()
        screen.setPrompt(getString(R.string.prompt_line, prompt))
        turn()
        saver.post { store.clearSession(GAME_ID) }
        screen.pen.setPaused(false)
        screen.pen.requestRedraw(full = false, region = null)
    }

    override fun onStart() {
        super.onStart()
        screen.pen.onStart()
    }

    override fun onStop() {
        screen.pen.onStop()
        save()
        saver.flush()
        super.onStop()
    }

    override fun onDestroy() {
        screen.pen.onDestroy()
        super.onDestroy()
    }

    companion object {
        const val TOTAL_LINES = 12
        const val GAME_ID = "oneLineEach"
    }
}
