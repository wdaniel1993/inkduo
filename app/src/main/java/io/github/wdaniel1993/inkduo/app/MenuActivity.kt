package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import io.github.wdaniel1993.inkduo.R
import io.github.wdaniel1993.inkduo.core.data.Store
import io.github.wdaniel1993.inkduo.games.dotsandboxes.DotsAndBoxesCodec
import io.github.wdaniel1993.inkduo.games.papersoccer.PaperSoccerCodec
import io.github.wdaniel1993.inkduo.games.sim.SimCodec
import io.github.wdaniel1993.inkduo.games.tictactoe.TicTacToeCodec
import io.github.wdaniel1993.inkduo.games.ultimate.UltimateCodec

/**
 * The start screen (docs/design): no scrolling. Two large tabs, "Duel" and "Together", each with
 * its five games plus the Gallery card, and "Keep playing" when a game is saved.
 */
class MenuActivity : InkActivity() {

    enum class Group { DUEL, TOGETHER }

    private lateinit var grid: GridLayout
    private val tabViews = ArrayList<android.widget.TextView>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                Design.dp(this@MenuActivity, Design.MARGIN_DP),
                Design.dp(this@MenuActivity, if (narrow) 32 else Design.MARGIN_DP),
                Design.dp(this@MenuActivity, Design.MARGIN_DP),
                Design.dp(this@MenuActivity, if (narrow) 16 else Design.GAP_DP),
            )
        }
        root.addView(brandRow(), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        this.root = root
        refreshKeepPlaying()

        // The two tabs are the groups themselves: the active one is black, the other outlined.
        val tabRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for (g in Group.entries) {
            val label = getString(if (g == Group.DUEL) R.string.tag_duel else R.string.tag_together)
            val tab = Design.text(this, 27f, 600).apply {
                text = label
                gravity = Gravity.CENTER
                setOnClickListener { selectTab(g) }
            }
            tabViews.add(tab)
            val params = LinearLayout.LayoutParams(0, Design.dp(this, if (narrow) 80 else 76), 1f)
            if (tabViews.size > 1) params.marginStart = Design.dp(this, Design.GAP_DP)
            tabRow.addView(tab, params)
        }
        root.addView(tabRow, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = Design.dp(this@MenuActivity, if (narrow) Design.GAP_DP / 2 else Design.GAP_DP) })

        grid = GridLayout(this).apply {
            columnCount = 2
            rowCount = 3
        }
        root.addView(grid, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f).apply { topMargin = Design.dp(this@MenuActivity, if (narrow) Design.GAP_DP / 2 else Design.GAP_DP / 2) })

        // Test builds name the commit right on the start screen (small, grey, at the bottom); a
        // real release shows nothing here.
        AppVersion.menuStamp(this)?.let { stamp ->
            val label = Design.text(this, 21f, 500, Color.DKGRAY).apply {
                text = stamp
                gravity = Gravity.CENTER
                tag = BUILD_STAMP_TAG
            }
            root.addView(label, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                topMargin = Design.dp(this@MenuActivity, if (narrow) 2 else 6)
            })
        }

        setContentView(root)
        insetScreen(root)
        selectTab(Group.DUEL)
    }

    private fun brandRow(): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = FitLabel(this, 72f, 700).apply {
            text = getString(R.string.app_name_lower)
            letterSpacing = -0.02f
        }
        row.addView(title, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        val settings = Ui.button(this, getString(R.string.title_settings)) {
            startActivity(Intent(this, SettingsActivity::class.java))
        }.apply {
            textSize = 26f
            tag = SETTINGS_TAG
        }
        settings.measure(
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
        )
        val gap = Design.dp(this, Design.GAP_DP)
        val tokenDp = Design.dp(this, 92)
        val content = resources.displayMetrics.widthPixels - 2 * Design.dp(this, Design.MARGIN_DP)
        val titleText = getString(R.string.app_name_lower)
        val titlePaint = title.paint
        val titleNeed = titlePaint.measureText(titleText) / resources.displayMetrics.density
        val settingsNeed = settings.measuredWidth / resources.displayMetrics.density
        // The title always stays on one line; if the row is too narrow, the tokens go first.
        val tokensFit = titleNeed + 2 * 92f + settingsNeed + gap / resources.displayMetrics.density <= content / resources.displayMetrics.density
        if (tokensFit) {
            for (player in 0..1) {
                val token = ImageView(this)
                token.setImageResource(if (player == 0) R.drawable.token_fox else R.drawable.token_owl)
                row.addView(token, LinearLayout.LayoutParams(tokenDp, tokenDp))
            }
        }
        row.addView(settings, LinearLayout.LayoutParams(WRAP_CONTENT, Design.dp(this, 88)).apply {
            marginStart = gap
        })
        return row
    }

    private lateinit var root: LinearLayout
    /** A phone-narrow width (600 dp): the menu tightens up so all six cards fit. */
    private val narrow: Boolean get() = resources.displayMetrics.widthPixels / resources.displayMetrics.density < 680f
    private var keepView: View? = null

    override fun onResume() {
        super.onResume()
        // Returning from Settings with a new language: rebuild the menu in that language now.
        if (languageChanged()) {
            recreate()
            return
        }
        // Returning to the menu (e.g. from a game just started): the banner is rebuilt fresh.
        if (::root.isInitialized) refreshKeepPlaying()
    }

    /** Rebuilds the "Keep playing" banner: shown only when a game with a real position is saved. */
    private fun refreshKeepPlaying() {
        keepView?.let { root.removeView(it) }
        keepView = null
        val saved = savedGame() ?: return
        val view = keepPlaying(saved)
        val params = LinearLayout.LayoutParams(MATCH_PARENT, Design.dp(this, if (narrow) 96 else 120)).apply { topMargin = Design.dp(this@MenuActivity, if (narrow) Design.GAP_DP / 2 else Design.GAP_DP) }
        root.addView(view, 1, params)
        keepView = view
    }

    /** The game saved most recently (by play time, then file time) that is unfinished and not empty. */
    private fun savedGame(): GameInfo? {
        val store = Store(this)
        var best: GameInfo? = null
        var bestAt = -1L
        for (game in all) {
            val found = continuableKey(game.id, store) ?: continue
            val at = maxOf(store.playedAt(game.id), store.sessionSavedAt(found.first))
            if (at > bestAt) {
                bestAt = at
                best = game
                keepKey = found.first
            }
        }
        return best
    }

    /** The board the Keep playing banner resumed (a quick 4x4 Dots and Boxes must reopen as 4x4). */
    private var keepKey: String? = null

    /** The saved sessions of a game, newest first: Dots and Boxes has 4x4 and 6x6 boards, and
     *  every duel grid game has its own save against Owl (`-owl`). */
    private fun savedSessions(gameId: String, store: Store): List<Pair<String, io.github.wdaniel1993.inkduo.core.data.Session>> {
        val base = if (gameId == DotsAndBoxesActivity.GAME_ID) listOf("dotsAndBoxes-4", "dotsAndBoxes-6") else listOf(gameId)
        val keys = if (gameId in DUEL_GRID_GAMES) base + base.map { "$it-owl" } else base
        return keys.mapNotNull { key ->
            store.loadSession(key)?.takeIf { it.game == key }?.let { key to it }
        }.sortedByDescending { store.sessionSavedAt(it.first) }
    }

    /** The continuable session the banner resumed (the newest save may be a finished one). */
    private fun keepSession(store: Store): Pair<String, io.github.wdaniel1993.inkduo.core.data.Session>? {
        val key = keepKey ?: return null
        val session = store.loadSession(key)?.takeIf { it.game == key } ?: return null
        return key to session
    }

    /** The newest session of a game that is unfinished and not empty (a finished 4x4 must not hide a 6x6). */
    private fun continuableKey(gameId: String, store: Store): Pair<String, io.github.wdaniel1993.inkduo.core.data.Session>? =
        savedSessions(gameId, store).firstOrNull { isContinuable(gameId, it.second) }

    /** True when the saved position has something drawn and the game is not over. */
    private fun isContinuable(gameId: String, session: io.github.wdaniel1993.inkduo.core.data.Session): Boolean {
        val state = session.state
        return runCatching {
            when (gameId) {
                "ticTacToe" -> {
                    val s = io.github.wdaniel1993.inkduo.games.tictactoe.TicTacToeCodec.decode(state)
                    (session.ink.isNotEmpty() || session.undo.isNotEmpty()) && !tttOver(s)
                }
                "ultimate" -> {
                    val s = io.github.wdaniel1993.inkduo.games.ultimate.UltimateCodec.decode(state)
                    (session.ink.isNotEmpty() || session.undo.isNotEmpty()) && !ultimateOver(s)
                }
                "dotsAndBoxes" -> {
                    val s = io.github.wdaniel1993.inkduo.games.dotsandboxes.DotsAndBoxesCodec.decode(state)
                    (session.ink.isNotEmpty() || session.undo.isNotEmpty()) && (s.horizontal.any { l -> !l } || s.vertical.any { l -> !l })
                }
                "paperSoccer" -> {
                    val s = io.github.wdaniel1993.inkduo.games.papersoccer.PaperSoccerCodec.decode(state)
                    (session.ink.isNotEmpty() || session.undo.isNotEmpty()) &&
                        io.github.wdaniel1993.inkduo.games.papersoccer.PaperSoccer.legalMoves(s).isNotEmpty()
                }
                "sim" -> {
                    val s = io.github.wdaniel1993.inkduo.games.sim.SimCodec.decode(state)
                    (session.ink.isNotEmpty() || session.undo.isNotEmpty()) && s.loser == null
                }
                "racetrack" -> {
                    val s = io.github.wdaniel1993.inkduo.games.racetrack.RacetrackCodec.decode(state)
                    (session.ink.isNotEmpty() || session.undo.isNotEmpty()) &&
                        io.github.wdaniel1993.inkduo.games.racetrack.Racetrack.outcome(s) == null
                }
                "sprouts" -> {
                    val s = io.github.wdaniel1993.inkduo.games.sprouts.SproutsCodec.decode(state)
                    (session.ink.isNotEmpty() || session.undo.isNotEmpty()) && !s.over
                }
                "sinkFleet" -> {
                    // No ink on this board: the position itself says whether anything was placed.
                    val s = io.github.wdaniel1993.inkduo.games.sinkfleet.SinkFleetCodec.decode(state)
                    s.phase != io.github.wdaniel1993.inkduo.games.sinkfleet.SinkPhase.OVER &&
                        (s.fleets[0].isNotEmpty() || s.fleets[1].isNotEmpty())
                }
                "squiggle" -> {
                    val s = io.github.wdaniel1993.inkduo.games.squiggle.SquiggleCodec.decode(state)
                    // Between the first and the second picture the game is not finished.
                    s.phase != io.github.wdaniel1993.inkduo.games.squiggle.SquigglePhase.DONE && (s.squiggle != null || s.pictures.isNotEmpty())
                }
                "foldedMonster" -> {
                    val s = io.github.wdaniel1993.inkduo.games.foldedmonster.FoldedMonsterCodec.decode(state)
                    s.phase != io.github.wdaniel1993.inkduo.games.foldedmonster.MonsterPhase.DONE &&
                        (s.parts.isNotEmpty() || session.ink.isNotEmpty() || s.creatures.isNotEmpty())
                }
                "twoHalves" -> io.github.wdaniel1993.inkduo.core.data.TwoHalvesCodec.decode(state).let { it.groups.isNotEmpty() || it.phase == 1 }
                "blindPortrait" -> io.github.wdaniel1993.inkduo.core.data.BlindPortraitCodec.decode(state).let { it.fox.isNotEmpty() || it.owl.isNotEmpty() }
                "oneLineEach" -> io.github.wdaniel1993.inkduo.core.data.OneLineEachCodec.decode(state).lines.isNotEmpty()
                "whatIsIt" -> io.github.wdaniel1993.inkduo.core.data.WhatIsItCodec.decode(state).let { s ->
                    s.turn < io.github.wdaniel1993.inkduo.core.data.WhatIsItRules.TURNS &&
                        (s.turn > 0 || s.pictures.any { it.drawing.isNotEmpty() || it.guess.isNotEmpty() })
                }
                "growingMap" -> io.github.wdaniel1993.inkduo.core.data.GrowingMapCodec.decode(state).let { s ->
                    s.coast.isNotEmpty() || s.places.any { it.strokes.isNotEmpty() || it.rumour.isNotEmpty() }
                }
                "bridgeBuilders2" -> io.github.wdaniel1993.inkduo.games.bridge.BridgeCodec.decode(state).let { s -> s.level > 0 || s.beams.isNotEmpty() }
                else -> false
            }
        }.getOrDefault(false)
    }

    private val WIN_LINES = listOf(
        listOf(0, 1, 2), listOf(3, 4, 5), listOf(6, 7, 8),
        listOf(0, 3, 6), listOf(1, 4, 7), listOf(2, 5, 8),
        listOf(0, 4, 8), listOf(2, 4, 6),
    )

    private fun tttOver(s: io.github.wdaniel1993.inkduo.games.tictactoe.TicTacToeState): Boolean =
        WIN_LINES.any { line -> line.all { s.cells[it] != null } && line.map { s.cells[it] }.distinct().size == 1 } ||
            s.cells.none { it == null }

    private fun ultimateOver(s: io.github.wdaniel1993.inkduo.games.ultimate.UltimateState): Boolean =
        WIN_LINES.any { line ->
            line.all { s.boards[it] == 0 || s.boards[it] == 1 } && line.map { s.boards[it] }.distinct().size == 1
        } || s.boards.all { it != null }

    /** The player whose turn it is (0 Fox, 1 Owl) in [session], or null when the game is over or waiting for a name. */
    private fun playerToMove(gameId: String, session: io.github.wdaniel1993.inkduo.core.data.Session): Int? {
        return runCatching {
            when (gameId) {
                "ticTacToe" -> io.github.wdaniel1993.inkduo.games.tictactoe.TicTacToeCodec.decode(session.state).let { if (tttOver(it)) null else it.turn }
                "ultimate" -> io.github.wdaniel1993.inkduo.games.ultimate.UltimateCodec.decode(session.state).let { if (ultimateOver(it)) null else it.turn }
                "dotsAndBoxes" -> io.github.wdaniel1993.inkduo.games.dotsandboxes.DotsAndBoxesCodec.decode(session.state).let {
                    if (it.horizontal.any { l -> !l } || it.vertical.any { l -> !l }) it.turn else null
                }
                "paperSoccer" -> io.github.wdaniel1993.inkduo.games.papersoccer.PaperSoccerCodec.decode(session.state).let {
                    if (io.github.wdaniel1993.inkduo.games.papersoccer.PaperSoccer.legalMoves(it).isEmpty()) null else it.turn
                }
                "sim" -> io.github.wdaniel1993.inkduo.games.sim.SimCodec.decode(session.state).let { if (it.loser == null) it.turn else null }
                "racetrack" -> io.github.wdaniel1993.inkduo.games.racetrack.RacetrackCodec.decode(session.state).let {
                    if (io.github.wdaniel1993.inkduo.games.racetrack.Racetrack.outcome(it) == null) it.turn else null
                }
                "sprouts" -> io.github.wdaniel1993.inkduo.games.sprouts.SproutsCodec.decode(session.state).let {
                    if (it.over) null else it.turn
                }
                "sinkFleet" -> io.github.wdaniel1993.inkduo.games.sinkfleet.SinkFleetCodec.decode(session.state).let {
                    if (it.phase == io.github.wdaniel1993.inkduo.games.sinkfleet.SinkPhase.OVER) null else it.turn
                }
                "squiggle" -> io.github.wdaniel1993.inkduo.games.squiggle.SquiggleCodec.decode(session.state).let { st ->
                    when (st.phase) {
                        io.github.wdaniel1993.inkduo.games.squiggle.SquigglePhase.SQUIGGLE -> st.squigglePlayer
                        io.github.wdaniel1993.inkduo.games.squiggle.SquigglePhase.HANDOVER, io.github.wdaniel1993.inkduo.games.squiggle.SquigglePhase.ADD -> st.partner
                        else -> null
                    }
                }
                "foldedMonster" -> io.github.wdaniel1993.inkduo.games.foldedmonster.FoldedMonsterCodec.decode(session.state).let { st ->
                    if (st.phase == io.github.wdaniel1993.inkduo.games.foldedmonster.MonsterPhase.DRAWING ||
                        st.phase == io.github.wdaniel1993.inkduo.games.foldedmonster.MonsterPhase.HANDOVER
                    ) st.drawer else null
                }
                "twoHalves" -> io.github.wdaniel1993.inkduo.core.data.TwoHalvesCodec.decode(session.state).let { if (it.phase == 0) 0 else 1 }
                "blindPortrait" -> io.github.wdaniel1993.inkduo.core.data.BlindPortraitCodec.decode(session.state).let { if (it.phase == 0) 0 else 1 }
                // Twelve lines wait for a name, not for a player.
                "oneLineEach" -> io.github.wdaniel1993.inkduo.core.data.OneLineEachCodec.decode(session.state).let { if (it.lines.size >= 12) null else it.lines.size % 2 }
                "whatIsIt" -> io.github.wdaniel1993.inkduo.core.data.WhatIsItCodec.decode(session.state).let {
                    if (it.turn < io.github.wdaniel1993.inkduo.core.data.WhatIsItRules.TURNS) io.github.wdaniel1993.inkduo.core.data.WhatIsItRules.player(it.turn) else null
                }
                "growingMap" -> io.github.wdaniel1993.inkduo.core.data.GrowingMapCodec.decode(session.state).let {
                    if (it.step == io.github.wdaniel1993.inkduo.core.data.MapStep.NAMING) null
                    else io.github.wdaniel1993.inkduo.core.data.GrowingMapRules.playerToMove(it)
                }
                // The bridge is built by both players together: no single player to move.
                "bridgeBuilders2" -> null
                else -> null
            }
        }.getOrNull()
    }

    private fun keepPlaying(game: GameInfo): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = Design.rounded(this@MenuActivity, fill = Design.INK, stroke = Design.INK)
            setPadding(Design.dp(this@MenuActivity, 24), 0, Design.dp(this@MenuActivity, 32), 0)
            setOnClickListener { open(game, keepKey) }
        }
        // The icon of the player to move; no token while the game waits for a name.
        val next = keepSession(Store(this@MenuActivity))?.second?.let { playerToMove(game.id, it) }
        val token = ImageView(this).apply {
            if (next != null) setImageResource(if (next == 1) R.drawable.token_owl else R.drawable.token_fox)
        }
        val tokenDp = if (narrow) 56 else 80
        card.addView(token, LinearLayout.LayoutParams(Design.dp(this, tokenDp), Design.dp(this, tokenDp)))
        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        column.addView(Design.text(this, if (narrow) 26f else 32f, 600, Design.PAPER).apply { text = getString(R.string.keep_playing) })
        column.addView(Design.text(this, if (narrow) 21f else 23f, 500, Design.PAPER).apply { text = keepPlayingLine(game); maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END })
        val columnParams = LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f)
        columnParams.marginStart = Design.dp(this, 24)
        card.addView(column, columnParams)
        card.addView(Design.text(this, 38f, 600, Design.PAPER).apply { text = "→" })
        return card
    }

    private fun selectTab(g: Group) {
        for ((index, tab) in tabViews.withIndex()) {
            val active = Group.entries[index] == g
            tab.background = Design.rounded(this, fill = if (active) Design.INK else Design.PAPER, radiusDp = 32)
            tab.setTextColor(if (active) Design.PAPER else Design.INK)
        }
        fillGrid(g)
    }

    private var threeColumnTab = false
    /** Four rows of cards in the two-column grid: cards go compact so their titles still fit. */
    private var tightGrid = false

    /** Duel: six cards in three rows of two. Together from 750 dp: rows of three, Gallery fills the last two columns. */
    private fun fillGrid(g: Group) {
        grid.removeAllViews()
        threeColumnTab = g == Group.TOGETHER && resources.displayMetrics.widthPixels / resources.displayMetrics.density >= 749f
        val gap = Design.dp(this, if (narrow) 16 else Design.GAP_DP) / 2
        if (threeColumnTab) {
            val games = gamesIn(g).map { gameCard(it) }
            val gallery = galleryCard(showTag = false)
            grid.columnCount = 1
            val rows = ArrayList<Pair<List<View>, List<Float>>>()
            var at = 0
            while (at < games.size) {
                val left = games.size - at
                if (left <= 3) {
                    if (left == 1) rows.add(listOf(games[at]) to listOf(1f))
                    else rows.add(games.subList(at, at + left) to List(left) { 1f })
                    at = games.size
                } else {
                    rows.add(games.subList(at, at + 3) to listOf(1f, 1f, 1f))
                    at += 3
                }
            }
            // The Gallery fills the last row: both its columns when that row holds one game left
            // over, otherwise a column of its own beside two games (nine cards, three rows of three).
            val last = rows.removeAt(rows.size - 1)
            if (last.first.size == 1) {
                rows.add(listOf(last.first.first(), gallery) to listOf(1f, 2f))
            } else {
                rows.add((last.first + gallery) to (List(last.first.size) { 1f } + listOf(1f)))
            }
            grid.rowCount = rows.size
            rows.forEachIndexed { r, (views, weights) ->
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(gap, gap, gap, gap)
                }
                views.forEachIndexed { ci, v ->
                    val lp = LinearLayout.LayoutParams(0, MATCH_PARENT, weights[ci])
                    if (ci > 0) lp.marginStart = gap * 2
                    row.addView(v, lp)
                }
                val params = GridLayout.LayoutParams(
                    GridLayout.spec(r, 1f),
                    GridLayout.spec(0, 1f),
                )
                params.width = 0
                params.height = 0
                grid.addView(row, params)
            }
            return
        }
        grid.columnCount = 2
        // Four rows of duel cards (six games and the Gallery) squeeze the cards: they take the
        // compact shape the phone uses — title only, tighter padding — so every title still fits.
        tightGrid = !threeColumnTab && (gamesIn(g).size + 1 + 1) / 2 > 3
        val cards = gamesIn(g).map { gameCard(it) } + galleryCard(showTag = g == Group.DUEL)
        grid.rowCount = (cards.size + 1) / 2
        cards.forEachIndexed { index, card ->
            val params = GridLayout.LayoutParams(
                GridLayout.spec(index / 2, 1f),
                GridLayout.spec(index % 2, 1f),
            )
            params.setMargins(gap, gap, gap, gap)
            params.width = 0
            params.height = 0
            grid.addView(card, params)
        }
    }

    private fun gameCard(game: GameInfo): View =
        // The tab above already says Together; only the Duel cards carry their tag.
        card(getString(game.title), if (game.group == Group.DUEL) getString(R.string.tag_duel) else "", game.title) { open(game) }

    private fun galleryCard(showTag: Boolean = true): View =
        card(getString(R.string.title_gallery), if (showTag) getString(R.string.tag_gallery) else "", R.string.title_gallery, dashed = true) {
            startActivity(Intent(this, GalleryActivity::class.java))
        }

    /** "Dots and Boxes, Fox to move" for every game that knows whose turn it is; else the title. */
    private fun keepPlayingLine(game: GameInfo): String {
        val title = getString(game.title)
        val found = keepSession(Store(this)) ?: return title
        val key = found.first
        val player = playerToMove(game.id, found.second) ?: return title
        // A game against Owl names the bot "Owl" (player 1), like the game screen does.
        val name = if (key.endsWith("-owl") && player == 1) getString(R.string.player_b) else Ui.playerName(this, player)
        return getString(R.string.keep_playing_turn, title, name)
    }

    private fun tagOf(group: Group): Int = if (group == Group.DUEL) R.string.tag_duel else R.string.tag_together

    private fun card(title: String, tag: String, artTag: Int, dashed: Boolean = false, onClick: () -> Unit): View {
        val compact = narrow || threeColumnTab || tightGrid
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = Design.rounded(this@MenuActivity, dashed = dashed)
            setPadding(
                Design.dp(this@MenuActivity, if (compact) 14 else 28),
                Design.dp(this@MenuActivity, if (compact) 12 else 16),
                Design.dp(this@MenuActivity, if (compact) 14 else 28),
                Design.dp(this@MenuActivity, if (compact) 12 else 22),
            )
            isClickable = true
            setOnClickListener { onClick() }
        }
        val art = MenuArtView(this)
        art.tag = artTag
        card.addView(art, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        // Narrow cards show the title alone: the tab above already says Duel or Together.
        val footer = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.BOTTOM }
        if (compact) {
            footer.addView(FitLabel(this, 31f, 600).apply { text = title; maxLines = 2 }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        } else {
            footer.addView(Design.text(this, 31f, 600).apply { text = title }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            if (tag.isNotEmpty()) footer.addView(Design.text(this, 21f, 500).apply { text = tag })
        }
        card.addView(footer, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        return card
    }

    private fun open(game: GameInfo, key: String? = null) {
        Store(this).recordPlayed(game.id)
        val intent = Intent(this, game.activity)
        if (game.activity == TicTacToeActivity::class.java || game.activity == UltimateActivity::class.java ||
            game.activity == DotsAndBoxesActivity::class.java || game.activity == PaperSoccerActivity::class.java ||
            game.activity == SimActivity::class.java || game.activity == RacetrackActivity::class.java ||
            game.activity == SproutsActivity::class.java || game.activity == SinkFleetActivity::class.java
        ) intent.putExtra(BoardGameActivity.EXTRA_MODE_PAGE, true)
        if (key != null && game.activity in listOf(TicTacToeActivity::class.java, UltimateActivity::class.java,
                DotsAndBoxesActivity::class.java, PaperSoccerActivity::class.java, SimActivity::class.java,
                RacetrackActivity::class.java, SproutsActivity::class.java, SinkFleetActivity::class.java)) {
            intent.putExtra(BoardGameActivity.EXTRA_FORCE_MODE, if (key.endsWith("-owl")) "owl" else "two")
            // The Keep-playing banner goes straight into the game; tapping a game card always
            // opens "Who is playing?" instead.
            intent.putExtra(BoardGameActivity.EXTRA_DIRECT_CONTINUE, true)
        }
        // Resuming a quick 4x4 Dots and Boxes opens that board, not the 6x6 one (also against Owl).
        if (game.id == DotsAndBoxesActivity.GAME_ID && key?.startsWith("dotsAndBoxes-4") == true) {
            intent.putExtra(DotsAndBoxesActivity.EXTRA_QUICK, true)
        }
        startActivity(intent)
    }

    private fun gamesIn(g: Group): List<GameInfo> = all.filter { it.group == g }

    /** One entry per game: title, rules text, the activity that plays it and its menu tab. */
    data class GameInfo(val id: String, val title: Int, val rules: Int, val activity: Class<*>, val group: Group)

    companion object {
        const val SETTINGS_TAG = "menuSettings"
        const val BUILD_STAMP_TAG = "menuBuildStamp"

        /** Games with a separate "Against Owl" save per board (`<key>-owl`). */
        val DUEL_GRID_GAMES = setOf("ticTacToe", "ultimate", "dotsAndBoxes", "paperSoccer", "sim", "racetrack", "sprouts", "sinkFleet")

        val all: List<GameInfo> = listOf(
            GameInfo("ticTacToe", R.string.title_tictactoe, R.string.rules_tictactoe, TicTacToeActivity::class.java, Group.DUEL),
            GameInfo("ultimate", R.string.title_ultimate, R.string.rules_ultimate, UltimateActivity::class.java, Group.DUEL),
            GameInfo("dotsAndBoxes", R.string.title_dotsandboxes, R.string.rules_dotsandboxes, DotsAndBoxesActivity::class.java, Group.DUEL),
            GameInfo("paperSoccer", R.string.title_papersoccer, R.string.rules_papersoccer, PaperSoccerActivity::class.java, Group.DUEL),
            GameInfo("sim", R.string.title_sim, R.string.rules_sim, SimActivity::class.java, Group.DUEL),
            GameInfo("racetrack", R.string.title_racetrack, R.string.rules_racetrack, RacetrackActivity::class.java, Group.DUEL),
            GameInfo("sprouts", R.string.title_sprouts, R.string.rules_sprouts, SproutsActivity::class.java, Group.DUEL),
            GameInfo("sinkFleet", R.string.title_sinkfleet, R.string.rules_sinkfleet, SinkFleetActivity::class.java, Group.DUEL),
            GameInfo("squiggle", R.string.title_squiggle, R.string.rules_squiggle, SquiggleActivity::class.java, Group.TOGETHER),
            GameInfo("foldedMonster", R.string.title_monster, R.string.rules_monster, MonsterActivity::class.java, Group.TOGETHER),
            GameInfo("twoHalves", R.string.title_twohalves, R.string.rules_twohalves, TwoHalvesActivity::class.java, Group.TOGETHER),
            GameInfo("blindPortrait", R.string.title_blindportrait, R.string.rules_blindportrait, BlindPortraitActivity::class.java, Group.TOGETHER),
            GameInfo("oneLineEach", R.string.title_onelineeach, R.string.rules_onelineeach, OneLineEachActivity::class.java, Group.TOGETHER),
            GameInfo("whatIsIt", R.string.title_whatisit, R.string.rules_whatisit, WhatIsItActivity::class.java, Group.TOGETHER),
            GameInfo("growingMap", R.string.title_growingmap, R.string.rules_growingmap, GrowingMapActivity::class.java, Group.TOGETHER),
            GameInfo("bridgeBuilders2", R.string.title_bridge, R.string.rules_bridge, BridgeActivity::class.java, Group.TOGETHER),
        )

        fun find(id: String): GameInfo = all.first { it.id == id }
    }
}

/**
 * The small drawing on each menu card: the design's own drawings for the five original games and
 * the gallery (docs/design/targets/menu.html, 340 x 156 units), the newer games in the same
 * 340 x 156 frame and line weight, each with a watercolour wash behind it.
 */
class MenuArtView(context: Context) : View(context) {

    var tag: Int = 0

    private val art = Design.Art(context)
    private val density = resources.displayMetrics.density

    // Paint for the design drawings: widths in design units (the canvas is scaled to them).
    private val dLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Design.INK; style = Paint.Style.STROKE; strokeWidth = 5f
        strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    private val dThin = Paint(dLine).apply { strokeWidth = 3.5f }
    private val dHeavy = Paint(dLine).apply { strokeWidth = 7f }
    private val dDash = Paint(dLine).apply {
        strokeWidth = 2.5f
        pathEffect = android.graphics.DashPathEffect(floatArrayOf(2f, 10f), 0f)
    }
    private val dFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Design.INK; style = Paint.Style.FILL }
    private val dWhite = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.FILL }

    // Pixel paints for the newer games; their widths follow the same 5-unit weight.
    private val line = Paint(dLine).apply { strokeWidth = 6f * density }
    private val thick = Paint(dLine).apply { strokeWidth = 9f * density }
    private val thin = Paint(dLine).apply { strokeWidth = 4f * density }
    private val dash = Paint(line).apply { pathEffect = android.graphics.DashPathEffect(floatArrayOf(6f * density, 5f * density), 0f) }
    // Finer dashes for a short curved loop, so the loop still reads as one closed shape.
    private val dashLoop = Paint(line).apply { pathEffect = android.graphics.DashPathEffect(floatArrayOf(4f * density, 4f * density), 0f) }
    private val fill = Paint(dFill)

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(Color.WHITE)
        val w = width.toFloat()
        val h = height.toFloat()
        // One unit scale for every card: the design drawings sit in 340 x 156 units.
        val k = minOf(w / 340f, h / 156f)
        val tx = (w - 340f * k) / 2f
        val ty = (h - 156f * k) / 2f
        val design = when (tag) {
            R.string.title_squiggle, R.string.title_tictactoe, R.string.title_monster,
            R.string.title_dotsandboxes, R.string.title_papersoccer, R.string.title_gallery -> true
            else -> false
        }
        if (design) {
            canvas.save()
            canvas.translate(tx, ty)
            canvas.scale(k, k)
            when (tag) {
                R.string.title_squiggle -> dSquiggle(canvas)
                R.string.title_tictactoe -> dTicTacToe(canvas)
                R.string.title_monster -> dMonster(canvas)
                R.string.title_dotsandboxes -> dDotsAndBoxes(canvas)
                R.string.title_papersoccer -> dSoccer(canvas)
                R.string.title_gallery -> dGallery(canvas)
            }
            canvas.restore()
            return
        }
        line.strokeWidth = 5f * k
        thick.strokeWidth = 7f * k
        thin.strokeWidth = 2.5f * k
        // The dashed paint follows the same weight as the line, with square ends and a gap wider than the
        // stroke: round ends burned half a stroke at each dash and closed the gaps into a solid line.
        dash.strokeWidth = 5f * k
        dash.strokeCap = Paint.Cap.BUTT
        dash.pathEffect = android.graphics.DashPathEffect(floatArrayOf(7f * k, 6f * k), 0f)
        dashLoop.strokeWidth = 4f * k
        dashLoop.strokeCap = Paint.Cap.BUTT
        dashLoop.pathEffect = android.graphics.DashPathEffect(floatArrayOf(4f * k, 4f * k), 0f)
        val cx = w / 2f
        val cy = h / 2f
        val s = minOf(w, h)
        when (tag) {
            R.string.title_ultimate -> ultimate(canvas, cx, cy, s)
            R.string.title_sim -> sim(canvas, cx, cy, s)
            R.string.title_racetrack -> racetrackArt(canvas, cx, cy, s)
            R.string.title_sprouts -> sproutsArt(canvas, cx, cy, s)
            R.string.title_sinkfleet -> sinkFleetArt(canvas, cx, cy, s)
            R.string.title_twohalves -> twoHalves(canvas, cx, cy, s)
            R.string.title_blindportrait -> blindPortrait(canvas, cx, cy, s)
            R.string.title_onelineeach -> oneLineEach(canvas, cx, cy, s)
            R.string.title_whatisit -> whatIsItArt(canvas, cx, cy, s)
            R.string.title_growingmap -> growingMapArt(canvas, cx, cy, s)
            R.string.title_bridge -> bridgeArt(canvas, cx, cy, s)
        }
    }

    /** Bridge Builders: two cliff blocks with a braced beam bridge across the gap. */
    private fun bridgeArt(canvas: Canvas, cx: Float, cy: Float, s: Float) {
        wash(canvas, art.leaf(1), cx - s * 0.40f, cy - s * 0.16f, cx + s * 0.40f, cy + s * 0.36f)
        val left = cx - s * 0.44f
        val right = cx + s * 0.44f
        val road = cy - s * 0.16f
        val floor = cy + s * 0.32f
        val cliff = s * 0.16f
        canvas.drawRect(left, road, left + cliff, floor, line)
        canvas.drawRect(right - cliff, road, right, floor, line)
        val a = left + cliff
        val b = right - cliff
        val j1 = a + (b - a) * 0.25f
        val j2 = b - (b - a) * 0.25f
        canvas.drawLine(a, road, j1, road, thick)
        canvas.drawLine(j1, road, j2, road, thick)
        canvas.drawLine(j2, road, b, road, thick)
        canvas.drawLine(a, road + s * 0.22f, j1, road, thick)
        canvas.drawLine(b, road + s * 0.22f, j2, road, thick)
        for (x in listOf(a, b)) {
            canvas.drawCircle(x, road, s * 0.022f, fill)
            canvas.drawCircle(x, road + s * 0.22f, s * 0.022f, fill)
        }
    }

    /** Racetrack: an oval road with a start line, the arrow inside the loop, both cars driving its way. */
    private fun racetrackArt(canvas: Canvas, cx: Float, cy: Float, s: Float) {
        wash(canvas, art.playerWash(0, 1), cx - s * 0.44f, cy - s * 0.34f, cx + s * 0.40f, cy + s * 0.26f)
        val rx = s * 0.40f
        val ry = s * 0.30f
        canvas.drawOval(RectF(cx - rx, cy - ry, cx + rx, cy + ry), line)
        val inset = s * 0.14f
        canvas.drawOval(RectF(cx - rx + inset, cy - ry + inset, cx + rx - inset, cy + ry - inset), line)
        canvas.drawLine(cx, cy - ry, cx, cy - ry + inset, thick)
        // Both cars start on the line and drive the way the arrow points: Fox outer lane, Owl inner.
        val foxStart = cx to cy - s * 0.272f
        val owlStart = cx to cy - s * 0.182f
        canvas.drawCircle(foxStart.first, foxStart.second, s * 0.020f, fill)
        canvas.drawCircle(owlStart.first, owlStart.second, s * 0.020f, fill)
        val fox2 = cx + s * 0.210f to cy - s * 0.228f
        val owl = cx + s * 0.150f to cy - s * 0.192f
        canvas.drawLine(foxStart.first, foxStart.second, fox2.first, fox2.second, thick)
        canvas.drawLine(owlStart.first, owlStart.second, owl.first, owl.second, dash)
        canvas.drawCircle(fox2.first, fox2.second, s * 0.026f, fill)
        canvas.drawCircle(owl.first, owl.second, s * 0.026f, fill)
        racetrackArrow(canvas, cx, cy - s * 0.095f, s * 0.18f, s * 0.075f)
    }

    /** A solid arrow pointing right: a shaft and a filled head. */
    private fun racetrackArrow(canvas: Canvas, cx: Float, cy: Float, length: Float, head: Float) {
        val tip = cx + length / 2f
        val base = tip - head
        canvas.drawLine(cx - length / 2f, cy, base, cy, thick)
        val half = head * 0.62f
        canvas.drawPath(
            android.graphics.Path().apply {
                moveTo(tip, cy)
                lineTo(base, cy - half)
                lineTo(base, cy + half)
                close()
            },
            fill,
        )
    }

    /** Sink the Fleet: a small sea with two ship outlines, a Fox cross (solid) and an Owl cross (dashed). */
    private fun sinkFleetArt(canvas: Canvas, cx: Float, cy: Float, s: Float) {
        wash(canvas, art.playerWash(1, 1), cx - s * 0.34f, cy - s * 0.30f, cx + s * 0.30f, cy + s * 0.34f)
        val side = s * 0.58f
        val left = cx - side / 2f
        val top = cy - side / 2f
        val cell = side / 4f
        canvas.drawRect(left, top, left + side, top + side, line)
        for (i in 1 until 4) {
            canvas.drawLine(left + i * cell, top, left + i * cell, top + side, thin)
            canvas.drawLine(left, top + i * cell, left + side, top + i * cell, thin)
        }
        // A four-cell ship in the top row (Fox's solid outline) and a two-cell ship below it (Owl's dashed).
        val inset = cell * 0.16f
        canvas.drawRoundRect(RectF(left + inset, top + inset, left + 4 * cell - inset, top + cell - inset), cell * 0.24f, cell * 0.24f, thick)
        canvas.drawRoundRect(RectF(left + inset, top + 2 * cell + inset, left + 2 * cell - inset, top + 3 * cell - inset), cell * 0.24f, cell * 0.24f, dash)
        // Fox's hit (solid cross and dot) and Owl's miss (dashed cross).
        cross(canvas, left + 2.5f * cell, top + 2.5f * cell, cell * 0.26f, thick)
        canvas.drawCircle(left + 2.5f * cell, top + 2.5f * cell, cell * 0.11f, fill)
        cross(canvas, left + 3.5f * cell, top + 3.5f * cell, cell * 0.26f, dash)
    }

    private fun cross(canvas: Canvas, x: Float, y: Float, r: Float, paint: Paint) {
        canvas.drawLine(x - r, y - r, x + r, y + r, paint)
        canvas.drawLine(x + r, y - r, x - r, y + r, paint)
    }

    /** Sprouts: Fox's solid line with its new dot, Owl's dashed line and loop — only the dot with three ends is black. */
    private fun sproutsArt(canvas: Canvas, cx: Float, cy: Float, s: Float) {
        wash(canvas, art.playerWash(0, 1), cx - s * 0.30f, cy - s * 0.30f, cx + s * 0.26f, cy + s * 0.30f)
        val r = s * 0.28f
        // The triangle sits a little above the middle so the loop under dot 2 stays inside the card.
        val ay = cy - s * 0.06f
        val pts = (0 until 3).map { i ->
            val a = Math.toRadians(-90.0 + i * 120.0)
            Pair(cx + r * kotlin.math.cos(a).toFloat(), ay + r * kotlin.math.sin(a).toFloat())
        }
        // Fox joins dot 0 and dot 1 (solid) with a new dot on the line; Owl's dashed line goes to dot 2,
        // then a dashed loop at dot 2: three ends there, so dot 2 is full and the others are open rings.
        val mid = Pair((pts[0].first + pts[1].first) / 2f, (pts[0].second + pts[1].second) / 2f)
        canvas.drawLine(pts[0].first, pts[0].second, mid.first, mid.second, thick)
        canvas.drawLine(mid.first, mid.second, pts[1].first, pts[1].second, thick)
        canvas.drawLine(pts[1].first, pts[1].second, pts[2].first, pts[2].second, dash)
        // A round teardrop loop below-left of the dot, wide enough that the dashes leave a clear hole in it.
        canvas.drawPath(
            android.graphics.Path().apply {
                moveTo(pts[2].first, pts[2].second)
                cubicTo(
                    pts[2].first - s * 0.24f, pts[2].second + s * 0.06f,
                    pts[2].first - s * 0.10f, pts[2].second + s * 0.34f,
                    pts[2].first, pts[2].second,
                )
            },
            dashLoop,
        )
        val dot = s * 0.032f
        val white = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.FILL }
        for (p in listOf(pts[0], pts[1], mid)) {
            canvas.drawCircle(p.first, p.second, dot, white)
            canvas.drawCircle(p.first, p.second, dot, line)
        }
        // A full dot (three ends) turns solid black.
        canvas.drawCircle(pts[2].first, pts[2].second, dot * 1.1f, fill)
    }

    /** What Is It?: a small drawing with a big question mark. */
    private fun whatIsItArt(canvas: Canvas, cx: Float, cy: Float, s: Float) {
        wash(canvas, art.playerWash(0, 1), cx - s * 0.46f, cy - s * 0.28f, cx - s * 0.02f, cy + s * 0.28f)
        val left = cx - s * 0.42f
        val top = cy - s * 0.24f
        val bw = s * 0.34f
        val bh = s * 0.42f
        canvas.drawRect(left, top, left + bw, top + bh, line)
        canvas.drawLine(left + bw * 0.18f, top + bh * 0.72f, left + bw * 0.45f, top + bh * 0.30f, thick)
        canvas.drawLine(left + bw * 0.45f, top + bh * 0.30f, left + bw * 0.82f, top + bh * 0.66f, thick)
        canvas.drawCircle(left + bw * 0.78f, top + bh * 0.24f, bw * 0.11f, fill)
        val q = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Design.INK
            textSize = s * 0.42f
            typeface = Design.typeface(context, 700)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("?", cx + s * 0.20f, cy + s * 0.16f, q)
    }

    /** Growing Map: a closed coast with numbered places and a small rumour line underneath. */
    private fun growingMapArt(canvas: Canvas, cx: Float, cy: Float, s: Float) {
        wash(canvas, art.leaf(1), cx - s * 0.30f, cy - s * 0.30f, cx + s * 0.30f, cy + s * 0.20f)
        val coast = Path().apply {
            moveTo(cx - s * 0.26f, cy - s * 0.04f)
            cubicTo(cx - s * 0.30f, cy - s * 0.28f, cx + s * 0.04f, cy - s * 0.34f, cx + s * 0.14f, cy - s * 0.18f)
            cubicTo(cx + s * 0.26f, cy - s * 0.02f, cx + s * 0.22f, cy + s * 0.14f, cx + s * 0.02f, cy + s * 0.16f)
            cubicTo(cx - s * 0.16f, cy + s * 0.18f, cx - s * 0.24f, cy + s * 0.12f, cx - s * 0.26f, cy - s * 0.04f)
        }
        canvas.drawPath(coast, line)
        // Three small places inside the coast: a tower, a hut and a tree.
        val a = cx - s * 0.14f to cy + s * 0.02f
        canvas.drawRect(a.first - s * 0.05f, a.second - s * 0.12f, a.first + s * 0.05f, a.second, line)
        canvas.drawLine(a.first, a.second - s * 0.12f, a.first, a.second - s * 0.19f, line)
        val b = cx + s * 0.08f to cy - s * 0.06f
        canvas.drawRect(b.first - s * 0.06f, b.second - s * 0.08f, b.first + s * 0.06f, b.second, line)
        canvas.drawLine(b.first - s * 0.07f, b.second - s * 0.08f, b.first, b.second - s * 0.16f, line)
        canvas.drawLine(b.first + s * 0.07f, b.second - s * 0.08f, b.first, b.second - s * 0.16f, line)
        val c = cx - s * 0.02f to cy + s * 0.16f
        canvas.drawLine(c.first, c.second, c.first, c.second - s * 0.10f, line)
        canvas.drawCircle(c.first, c.second - s * 0.14f, s * 0.05f, line)
        // The small numbers next to them.
        val num = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Design.INK
            textSize = s * 0.11f
            typeface = Design.typeface(context, 700)
        }
        canvas.drawText("1", a.first + s * 0.07f, a.second + s * 0.01f, num)
        canvas.drawText("2", b.first + s * 0.08f, b.second + s * 0.01f, num)
        canvas.drawText("3", c.first + s * 0.06f, c.second + s * 0.01f, num)
        // A handwritten rumour line below the coast.
        val rumour = Path().apply {
            moveTo(cx - s * 0.34f, cy + s * 0.32f)
            cubicTo(cx - s * 0.18f, cy + s * 0.24f, cx - s * 0.08f, cy + s * 0.38f, cx + s * 0.04f, cy + s * 0.31f)
            cubicTo(cx + s * 0.14f, cy + s * 0.25f, cx + s * 0.24f, cy + s * 0.36f, cx + s * 0.34f, cy + s * 0.30f)
        }
        canvas.drawPath(rumour, thin)
    }

    private fun wash(canvas: Canvas, res: Int, left: Float, top: Float, right: Float, bottom: Float) {
        art.wash(canvas, res, RectF(left, top, right, bottom))
    }

    private fun dTicTacToe(canvas: Canvas) {
        wash(canvas, art.playerWash(0, 1), 56f, 12f, 180f, 88f)
        wash(canvas, art.playerWash(1, 2), 160f, 66f, 284f, 142f)
        canvas.drawLine(144f, 8f, 142f, 148f, dLine)
        canvas.drawLine(197f, 9f, 199f, 147f, dLine)
        canvas.drawLine(98f, 53f, 243f, 51f, dLine)
        canvas.drawLine(97f, 103f, 244f, 105f, dLine)
        canvas.drawLine(108f, 18f, 132f, 42f, dHeavy)
        canvas.drawLine(132f, 17f, 109f, 43f, dHeavy)
        val o = android.graphics.Path().apply {
            moveTo(221f, 113f)
            cubicTo(207f, 113f, 207f, 139f, 222f, 139f)
            cubicTo(237f, 139f, 236f, 112f, 221f, 113f)
        }
        canvas.drawPath(o, dHeavy)
    }

    private fun dSquiggle(canvas: Canvas) {
        wash(canvas, art.sun(0), 50f, 28f, 300f, 132f)
        val path = android.graphics.Path().apply {
            moveTo(60f, 112f)
            cubicTo(80f, 20f, 130f, 30f, 138f, 78f)
            cubicTo(146f, 126f, 182f, 140f, 206f, 84f)
            cubicTo(230f, 28f, 262f, 26f, 288f, 66f)
        }
        canvas.drawPath(path, dLine)
        canvas.drawLine(288f, 66f, 310f, 54f, dThin)
        canvas.drawLine(288f, 66f, 308f, 80f, dThin)
        canvas.drawLine(60f, 112f, 42f, 132f, dThin)
        canvas.drawLine(60f, 112f, 64f, 138f, dThin)
        canvas.drawCircle(268f, 48f, 4f, dFill)
    }

    private fun dMonster(canvas: Canvas) {
        wash(canvas, art.leaf(1), 86f, 16f, 254f, 148f)
        val top = android.graphics.Path().apply {
            moveTo(142f, 50f)
            cubicTo(138f, 12f, 202f, 12f, 198f, 50f)
        }
        canvas.drawPath(top, dLine)
        canvas.drawLine(150f, 19f, 136f, 5f, dLine)
        canvas.drawLine(190f, 19f, 204f, 5f, dLine)
        canvas.drawCircle(170f, 32f, 10f, dWhite)
        canvas.drawCircle(170f, 32f, 10f, dLine)
        canvas.drawCircle(172f, 33f, 3f, dFill)
        val body = android.graphics.Path().apply {
            moveTo(142f, 50f)
            cubicTo(116f, 66f, 120f, 96f, 140f, 104f)
            lineTo(200f, 104f)
            cubicTo(220f, 96f, 224f, 66f, 198f, 50f)
            moveTo(126f, 72f)
            lineTo(94f, 58f)
            moveTo(214f, 72f)
            lineTo(246f, 58f)
            moveTo(150f, 74f)
            quadTo(170f, 92f, 190f, 74f)
        }
        canvas.drawPath(body, dLine)
        canvas.drawLine(148f, 104f, 148f, 138f, dLine)
        canvas.drawLine(148f, 138f, 132f, 138f, dLine)
        canvas.drawLine(170f, 104f, 170f, 138f, dLine)
        canvas.drawLine(170f, 138f, 156f, 138f, dLine)
        canvas.drawLine(192f, 104f, 192f, 138f, dLine)
        canvas.drawLine(192f, 138f, 208f, 138f, dLine)
        canvas.drawLine(56f, 52f, 284f, 52f, dDash)
        canvas.drawLine(56f, 104f, 284f, 104f, dDash)
    }

    private fun dDotsAndBoxes(canvas: Canvas) {
        wash(canvas, art.playerWash(0, 1), 103f, 16f, 165f, 76f)
        wash(canvas, art.playerWash(1, 2), 168f, 78f, 230f, 138f)
        val frame = android.graphics.Path().apply {
            moveTo(104f, 16f); lineTo(167f, 17f); lineTo(166f, 78f); lineTo(104f, 77f); close()
            moveTo(167f, 78f); lineTo(230f, 77f); lineTo(231f, 139f); lineTo(168f, 138f); close()
            moveTo(230f, 77f); lineTo(231f, 16f)
        }
        canvas.drawPath(frame, dLine)
        val xs = floatArrayOf(104f, 167f, 230f)
        val ys = floatArrayOf(16f, 78f, 139f)
        for (y in ys) for (x in xs) canvas.drawCircle(x, y, 7.5f, dFill)
    }

    private fun dSoccer(canvas: Canvas) {
        wash(canvas, art.leaf(0), 58f, 18f, 282f, 138f)
        val pitch = android.graphics.Path().apply {
            moveTo(60f, 18f); lineTo(280f, 18f); lineTo(280f, 138f); lineTo(60f, 138f); close()
            moveTo(60f, 52f); lineTo(40f, 52f); lineTo(40f, 104f); lineTo(60f, 104f)
            moveTo(280f, 52f); lineTo(300f, 52f); lineTo(300f, 104f); lineTo(280f, 104f)
        }
        canvas.drawPath(pitch, dThin)
        val zigzag = android.graphics.Path().apply {
            moveTo(92f, 108f); lineTo(128f, 78f); lineTo(164f, 108f); lineTo(200f, 48f); lineTo(232f, 78f)
        }
        canvas.drawPath(zigzag, dLine)
        canvas.drawCircle(236f, 78f, 16f, dWhite)
        canvas.drawCircle(236f, 78f, 16f, dLine)
        val ball = android.graphics.Path().apply {
            moveTo(236f, 70f); lineTo(243f, 76f); lineTo(240f, 84f); lineTo(232f, 84f); lineTo(229f, 76f); close()
        }
        canvas.drawPath(ball, dFill)
    }

    private fun dGallery(canvas: Canvas) {
        canvas.save()
        canvas.rotate(-7f, 130f, 80f)
        canvas.drawRoundRect(RectF(82f, 26f, 178f, 138f), 8f, 8f, dWhite)
        canvas.drawRoundRect(RectF(82f, 26f, 178f, 138f), 8f, 8f, dThin)
        wash(canvas, art.sun(0), 94f, 38f, 166f, 102f)
        val squiggle = android.graphics.Path().apply {
            moveTo(100f, 88f)
            quadTo(112f, 54f, 126f, 78f)
            quadTo(140f, 102f, 158f, 64f)
        }
        canvas.drawPath(squiggle, dThin)
        canvas.restore()
        canvas.save()
        canvas.rotate(8f, 215f, 80f)
        canvas.drawRoundRect(RectF(166f, 24f, 262f, 136f), 8f, 8f, dWhite)
        canvas.drawRoundRect(RectF(166f, 24f, 262f, 136f), 8f, 8f, dThin)
        wash(canvas, art.playerWash(1, 0), 178f, 36f, 250f, 100f)
        canvas.drawLine(196f, 90f, 196f, 68f, dThin)
        canvas.drawArc(RectF(196f, 50f, 232f, 86f), 180f, 180f, false, dThin)
        canvas.drawLine(232f, 68f, 232f, 90f, dThin)
        canvas.drawCircle(206f, 68f, 1.8f, dFill)
        canvas.drawCircle(222f, 68f, 1.8f, dFill)
        canvas.restore()
    }

    // The newer games: the same 340 x 156 frame and 5-unit weight, drawn in pixels.

    private fun ultimate(canvas: Canvas, cx: Float, cy: Float, s: Float) {
        wash(canvas, art.playerWash(1, 1), cx - s * 0.18f, cy - s * 0.14f, cx + s * 0.12f, cy + s * 0.12f)
        val g = s * 0.76f
        val x0 = cx - g / 2
        val y0 = cy - g / 2
        for (i in 1..2) {
            canvas.drawLine(x0 + g * i / 3f, y0, x0 + g * i / 3f, y0 + g, line)
            canvas.drawLine(x0, y0 + g * i / 3f, x0 + g, y0 + g * i / 3f, line)
        }
        val cell = g / 3f
        canvas.drawRect(x0, y0, x0 + g, y0 + g, line)
        canvas.drawRect(x0 + cell, y0, x0 + cell * 2, y0 + cell, thick)
        canvas.drawLine(x0 + cell * 1.2f, y0 + cell * 0.2f, x0 + cell * 1.8f, y0 + cell * 0.8f, line)
        canvas.drawLine(x0 + cell * 1.8f, y0 + cell * 0.2f, x0 + cell * 1.2f, y0 + cell * 0.8f, line)
    }

    private fun sim(canvas: Canvas, cx: Float, cy: Float, s: Float) {
        wash(canvas, art.sun(0), cx - s * 0.36f, cy - s * 0.34f, cx + s * 0.36f, cy + s * 0.34f)
        val r = s * 0.36f
        val pts = (0 until 6).map {
            val a = Math.toRadians(-90.0 + it * 60.0)
            Pair(cx + r * kotlin.math.cos(a).toFloat(), cy + r * kotlin.math.sin(a).toFloat())
        }
        for (i in pts.indices) {
            val a = pts[i]
            val b = pts[(i + 1) % 6]
            canvas.drawLine(a.first, a.second, b.first, b.second, line)
        }
        canvas.drawLine(pts[0].first, pts[0].second, pts[2].first, pts[2].second, dash)
        canvas.drawLine(pts[0].first, pts[0].second, pts[4].first, pts[4].second, dash)
        for (p in pts) canvas.drawCircle(p.first, p.second, 6f * density, fill)
    }

    private fun twoHalves(canvas: Canvas, cx: Float, cy: Float, s: Float) {
        wash(canvas, art.sun(0), cx - s * 0.44f, cy - s * 0.3f, cx, cy + s * 0.3f)
        wash(canvas, art.playerWash(1, 2), cx, cy - s * 0.3f, cx + s * 0.44f, cy + s * 0.3f)
        val half = s * 0.36f
        canvas.drawRect(cx - half, cy - half * 0.8f, cx + half, cy + half * 0.8f, line)
        canvas.drawLine(cx, cy - half * 0.8f, cx, cy + half * 0.8f, dash)
        canvas.drawLine(cx - half * 0.6f, cy + half * 0.3f, cx - half * 0.15f, cy - half * 0.3f, line)
    }

    private fun blindPortrait(canvas: Canvas, cx: Float, cy: Float, s: Float) {
        wash(canvas, art.sun(1), cx - s * 0.4f, cy - s * 0.24f, cx - s * 0.04f, cy + s * 0.24f)
        wash(canvas, art.playerWash(1, 0), cx + s * 0.04f, cy - s * 0.24f, cx + s * 0.4f, cy + s * 0.24f)
        val half = s * 0.36f
        canvas.drawRect(cx - half, cy - half * 0.8f, cx - half * 0.08f, cy + half * 0.8f, line)
        canvas.drawRect(cx + half * 0.08f, cy - half * 0.8f, cx + half, cy + half * 0.8f, line)
        canvas.drawCircle(cx - half * 0.54f, cy - half * 0.1f, half * 0.3f, line)
        canvas.drawCircle(cx + half * 0.54f, cy - half * 0.1f, half * 0.3f, line)
    }

    private fun oneLineEach(canvas: Canvas, cx: Float, cy: Float, s: Float) {
        wash(canvas, art.leaf(2), cx - s * 0.4f, cy - s * 0.3f, cx + s * 0.4f, cy + s * 0.3f)
        canvas.drawLine(cx - s * 0.3f, cy + s * 0.1f, cx - s * 0.1f, cy - s * 0.2f, line)
        canvas.drawLine(cx - s * 0.1f, cy - s * 0.2f, cx + s * 0.1f, cy + s * 0.16f, line)
        canvas.drawLine(cx + s * 0.1f, cy + s * 0.16f, cx + s * 0.3f, cy - s * 0.08f, line)
    }
}
