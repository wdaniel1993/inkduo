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
import io.github.wdaniel1993.inkduo.core.data.fitInto
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.DrawnStroke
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
    /** The prompt of the running game (for tests: it must stay through a language switch). */
    internal val currentPrompt: String get() = prompt
    /** The device language: German prompts on a German device, English everywhere else. */
    private val deviceLanguage: String get() = resources.configuration.locales[0].language
    private val strokes = ArrayList<DrawnStroke>()
    private val undone = ArrayList<Stroke>()
    private var asking = false
    private var boardStarted = false
    /** The rectangle a restored drawing was fitted into; a save keeps it (see BoardFit). */
    private var drawingArea: Area? = null
    private val random = Random()
    private var finished = false

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (::prompt.isInitialized) outState.putString(KEY_PROMPT, prompt)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startSession()
        // A recreate (e.g. after the language setting changed) keeps the running game's prompt;
        // only the next prompt is drawn in the new language.
        prompt = savedInstanceState?.getString(KEY_PROMPT) ?: Prompts.next(random, deviceLanguage)
        screen = TogetherScreen(
            this,
            getString(R.string.title_onelineeach),
            gameId = "oneLineEach",
            onReady = {},
            onStroke = { stroke -> onStroke(stroke) },
            onDone = { onDone() },
            onUndo = { undo() },
            onRedo = { redo() },
            showDone = true,
            doneLabel = getString(R.string.button_name_picture),
            showAnother = true,
            onRestart = { restartFromMenu() },
        )
        screen.onAnother = { anotherPrompt() }
        screen.done?.visibility = android.view.View.GONE
        screen.setPrompt(getString(R.string.prompt_line, prompt))
        screen.board.example = { canvas -> drawExample(canvas) }
        // Restored once the board has its size: a save from another window is fitted to it.
        screen.board.addOnLayoutChangeListener { _, l, t, r, b, _, _, _, _ ->
            if (!boardStarted && r - l > 0 && b - t > 0) {
                boardStarted = true
                if (!restore()) {
                    turn()
                    screen.setAnotherVisible(true)
                    screen.setTools(false, false)
                }
                // With the name dialog up (reopened at twelve lines) the pen stays off behind it.
                if (!asking) screen.pen.setPaused(false)
            }
        }
    }

    /** "Name picture": opens the name dialog (e.g. after Cancel, or after reopening at twelve). */
    private fun onDone() {
        if (finished || asking || strokes.size < TOTAL_LINES) return
        askName()
    }

    /** Restores a half-finished picture; false when there is nothing to continue. */
    private fun restore(): Boolean {
        val session = store.loadSession(GAME_ID)?.takeIf { it.game == GAME_ID }
        val boardArea = Area(0f, 0f, screen.board.width.toFloat(), screen.board.height.toFloat())
        val snapshot = session?.let { runCatching { OneLineEachCodec.decode(it.state) }.getOrNull() }
            ?.fitInto(boardArea) ?: return false
        if (snapshot.lines.isEmpty()) return false
        drawingArea = snapshot.area
        prompt = snapshot.prompt
        strokes.clear()
        snapshot.lines.forEachIndexed { index, line ->
            val drawn = DrawnStroke(InkStyle.SOLID, line)
            strokes.add(drawn)
            screen.board.add(drawn)
        }
        undone.clear()
        screen.setPrompt(getString(R.string.prompt_line, prompt))
        screen.setAnotherVisible(false)
        screen.setTools(strokes.isNotEmpty(), false)
        turn()
        if (strokes.size >= TOTAL_LINES) {
            // Closed while the name dialog was up: ask for the name again on reopening.
            screen.done?.visibility = android.view.View.VISIBLE
            askName()
        } else {
            screen.done?.visibility = android.view.View.GONE
        }
        return true
    }

    /** Restart from the header menu: at any moment; asks only when something has been drawn. */
    private fun restartFromMenu() {
        if (strokes.isEmpty() && !finished) {
            restart()
            return
        }
        GameDialogs.alert(
            screen.pen,
            android.app.AlertDialog.Builder(this).setMessage(R.string.restart_confirm),
            positive = R.string.menu_restart,
            onPositive = { restart() },
            negative = R.string.button_cancel,
        )
    }

    /** Another prompt before the first line: nothing is drawn yet. */
    private fun anotherPrompt() {
        if (strokes.isNotEmpty() || finished) return
        prompt = Prompts.next(random, deviceLanguage)
        screen.setPrompt(getString(R.string.prompt_line, prompt))
    }

    private fun save() {
        if (finished) return
        if (strokes.isEmpty()) {
            // The last line was undone: drop the old session so the line does not come back.
            saver.post { store.clearSession(GAME_ID) }
            return
        }
        saver.save(
            Session(
                GAME_ID,
                OneLineEachCodec.encode(
                    OneLineSnapshot(prompt, strokes.map { it.stroke }, drawingArea ?: Area(0f, 0f, screen.board.width.toFloat(), screen.board.height.toFloat())),
                ),
            ),
        )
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
        screen.setStatus(
            if (finished || strokes.size >= TOTAL_LINES) "" else getString(R.string.oneline_progress, strokes.size + 1, TOTAL_LINES),
        )
    }

    private fun onStroke(stroke: Stroke) {
        if (finished || asking || strokes.size >= TOTAL_LINES) {
            // At the line limit nothing is drawn; a whole-board refresh clears any ink that slipped in.
            if (strokes.size >= TOTAL_LINES) screen.pen.requestRedraw(full = false, region = null)
            return
        }
        val exampleShown = !RuleCard.exampleDone(this, "oneLineEach")
        // Fox's lines are solid, Owl's dashed — the cards and the saved picture say whose is whose.
        val drawn = DrawnStroke(InkStyle.SOLID, stroke)
        strokes.add(drawn)
        undone.clear()
        screen.board.add(drawn)
        screen.setTools(true, false)
        if (strokes.size >= TOTAL_LINES) {
            // A full refresh clears the dotted example even if the line was drawn away from it.
            screen.pen.requestRedraw(full = false, region = null)
            screen.setAnotherVisible(false)
            save() // twelve lines are saved: reopening asks for the name again
            screen.done?.visibility = android.view.View.VISIBLE
            askName()
        } else {
            screen.setAnotherVisible(false)
            if (exampleShown) RuleCard.markExampleDone(this, "oneLineEach")
            screen.pen.requestRedraw(full = false, region = if (exampleShown) null else stroke.bounds(24f * resources.displayMetrics.density))
            save()
            turn()
        }
    }

    private fun undo() {
        if (finished || strokes.isEmpty()) return
        undone.add(strokes.removeAt(strokes.size - 1).stroke)
        screen.board.truncate(strokes.size)
        save()
        turn()
        screen.done?.visibility = android.view.View.GONE
        screen.setTools(strokes.isNotEmpty(), undone.isNotEmpty())
        screen.pen.setPaused(false)
        screen.pen.requestRedraw(full = false, region = null)
    }

    /** Redo the last line taken back by Undo. */
    private fun redo() {
        if (finished || asking || undone.isEmpty() || strokes.size >= TOTAL_LINES) return
        val line = undone.removeAt(undone.size - 1)
        val drawn = DrawnStroke(InkStyle.SOLID, line)
        strokes.add(drawn)
        screen.board.add(drawn)
        save()
        turn()
        screen.setTools(true, undone.isNotEmpty())
        if (strokes.size >= TOTAL_LINES) {
            screen.done?.visibility = android.view.View.VISIBLE
            askName()
        }
        screen.pen.requestRedraw(full = false, region = null)
    }

    private fun askName() {
        // Nothing may reach the board behind the dialog: GameDialogs switches the pen off while
        // the dialog is up and restores it on Cancel; naming or Skip reveal the picture (pen off).
        // The pen is already off at twelve lines (onStroke refuses); keep it off through the dialog
        // and after Cancel, so nothing can be drawn until Undo takes a line back.
        asking = true
        screen.pen.setPaused(true)
        val input = Design.dialogField(this).apply {
            setText(prompt)
            setSelection(text.length)
        }
        GameDialogs.alert(
            screen.pen,
            AlertDialog.Builder(this).setTitle(R.string.oneline_name_prompt).setView(Design.wrapDialogField(this, input)).setCancelable(false),
            positive = R.string.button_name,
            onPositive = { reveal(input.text.toString().ifBlank { prompt }) },
            neutral = R.string.button_skip,
            onNeutral = { reveal(prompt) },
            negative = R.string.button_cancel,
            onNegative = {
                asking = false
                screen.setStatus(getString(R.string.oneline_name_prompt))
                screen.done?.visibility = android.view.View.VISIBLE
            },
        )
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
        undone.clear()
        drawingArea = null
        asking = false
        finished = false
        prompt = Prompts.next(random, deviceLanguage)
        screen.hideReveal()
        screen.board.clearStrokes()
        screen.setPrompt(getString(R.string.prompt_line, prompt))
        screen.done?.visibility = android.view.View.GONE
        screen.setAnotherVisible(true)
        screen.setTools(false, false)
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
        private const val KEY_PROMPT = "inkduo.prompt"


        const val TOTAL_LINES = 12
        const val GAME_ID = "oneLineEach"
    }
}
