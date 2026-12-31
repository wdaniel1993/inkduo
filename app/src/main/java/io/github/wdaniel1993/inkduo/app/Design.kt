package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.SparseArray
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import io.github.wdaniel1993.inkduo.R

/**
 * The design language of docs/design/DESIGN.md: tokens, Outfit type, cards, the two players and
 * the pre-rendered watercolour washes. Black ink first, watercolour as the reward: while playing
 * ink stays black; colour appears when a box is claimed, a game is won or a picture is revealed.
 * Everything here must also read in pure black and white (hatching and dots, never colour alone).
 */
object Design {

    val INK = Color.rgb(0x11, 0x11, 0x11)
    val PAPER = Color.WHITE
    val FOX = Color.parseColor("#F07A2E")
    val OWL = Color.parseColor("#2F8FC9")
    val SUN = Color.parseColor("#F4B63F")
    val LEAF = Color.parseColor("#4FA66A")

    /** Design units are dp on the tablet (density ~1.875, ~992 dp wide): 48, 24, 32, 3. */
    const val MARGIN_DP = 48
    const val GAP_DP = 24
    const val RADIUS_DP = 32
    const val BORDER_DP = 3

    fun dp(context: Context, value: Int): Int = Ui.dp(context, value)

    fun typeface(context: Context, weight: Int): Typeface = context.resources.getFont(
        when (weight) {
            700 -> R.font.outfit_700
            600 -> R.font.outfit_600
            else -> R.font.outfit_500
        },
    )

    fun text(context: Context, sizeSp: Float, weight: Int = 500, color: Int = INK): TextView = TextView(context).apply {
        textSize = sizeSp
        typeface = typeface(context, weight)
        setTextColor(color)
        includeFontPadding = false
    }

    /** A card or button outline: white (or black) fill, solid ink border, rounded corners. */
    fun rounded(context: Context, fill: Int = PAPER, stroke: Int = INK, radiusDp: Int = RADIUS_DP, dashed: Boolean = false): GradientDrawable =
        GradientDrawable().apply {
            setColor(fill)
            cornerRadius = dp(context, radiusDp).toFloat()
            if (dashed) {
                setStroke(dp(context, BORDER_DP), stroke, dp(context, 4).toFloat(), dp(context, 4).toFloat())
            } else {
                setStroke(dp(context, BORDER_DP), stroke)
            }
        }

    /** A round still button for the header: back arrow or "?". */
    /**
     * The inkduo look for every dialog: Outfit type, a rounded paper card with the ink border and
     * large rows/buttons, like the screens behind it.
     */
    /** The rounded text field of the naming dialogs: Outfit about 28 sp, like the Settings names. */
    fun dialogField(context: Context): android.widget.EditText = android.widget.EditText(context).apply {
        textSize = 28f
        typeface = typeface(context, 600)
        setTextColor(INK)
        setHintTextColor(INK)
        inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        isSingleLine = true
        background = rounded(context, fill = PAPER, stroke = INK, radiusDp = 20)
        setPadding(dp(context, 20), dp(context, 14), dp(context, 20), dp(context, 14))
    }

    /** Wraps a dialog field so it lines up with the dialog title and message. */
    fun wrapDialogField(context: Context, field: android.view.View): android.view.View =
        android.widget.FrameLayout(context).apply {
            setPadding(dp(context, 24), dp(context, 20), dp(context, 24), dp(context, 8))
            addView(field, android.widget.FrameLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT))
        }

    /** A pill button for dialogs: the filled black one for the main action, outlined for the others. */
    private fun stylePillButton(button: Button, filled: Boolean) {
        val context = button.context
        button.typeface = typeface(context, 600)
        button.textSize = 28f
        button.isAllCaps = false
        button.setTextColor(if (filled) PAPER else INK)
        button.minHeight = dp(context, 88)
        button.minWidth = dp(context, 132)
        button.setPadding(dp(context, 26), dp(context, 14), dp(context, 26), dp(context, 14))
        button.background = rounded(context, fill = if (filled) INK else PAPER, stroke = INK, radiusDp = 44)
        (button.layoutParams as? android.view.ViewGroup.MarginLayoutParams)?.let { lp ->
            lp.marginStart = dp(context, GAP_DP)
            button.layoutParams = lp
        }
    }

    fun styleDialog(dialog: android.app.AlertDialog) {
        applyDialogStyle(dialog)
        // The platform applies its own title appearance while the window comes up, after the
        // show listener; apply ours again once the decor is attached so it sticks.
        dialog.window?.decorView?.post { applyDialogStyle(dialog) }
    }

    private fun applyDialogStyle(dialog: android.app.AlertDialog) {
        val context = dialog.context
        val narrowDialog = context.resources.displayMetrics.widthPixels / context.resources.displayMetrics.density < InkActivity.NARROW_WIDTH_DP
        val extra = dp(context, if (narrowDialog) 16 else 24)
        dialog.window?.setBackgroundDrawable(rounded(context, fill = PAPER, stroke = INK, radiusDp = RADIUS_DP))
        val decor = dialog.window?.decorView ?: return
        if (decor.paddingLeft != extra) decor.setPadding(extra, extra, extra, extra)
        val titleId = context.resources.getIdentifier("alertTitle", "id", "android")
        dialog.findViewById<TextView>(titleId)?.let { title ->
            title.typeface = typeface(context, 700)
            title.textSize = 34f
            title.setTextColor(INK)
            title.setPadding(extra, extra, extra, extra / 2)
        }
        dialog.findViewById<TextView>(android.R.id.message)?.let { message ->
            message.typeface = typeface(context, 500)
            message.textSize = 27f
            message.setTextColor(INK)
            message.setPadding(extra, extra / 2, extra, extra / 2)
        }
        dialog.findViewById<Button>(android.R.id.button1)?.let { stylePillButton(it, filled = true) }
        for (id in intArrayOf(android.R.id.button2, android.R.id.button3)) {
            dialog.findViewById<Button>(id)?.let { stylePillButton(it, filled = false) }
        }
        if (narrowDialog) layoutDialogButtons(dialog)
    }

    /**
     * The dialog's pill buttons: one row when all labels fit side by side (English and German),
     * otherwise stacked with 12 dp between them — never touching.
     */
    internal fun layoutDialogButtons(dialog: android.app.AlertDialog) {
        val context = dialog.context
        val buttons = listOfNotNull(android.R.id.button1, android.R.id.button2, android.R.id.button3)
            .mapNotNull { dialog.findViewById<Button>(it) }
            .filter { it.visibility == View.VISIBLE }
        if (buttons.size < 2) return
        val oldParent = buttons[0].parent as? android.view.ViewGroup ?: return
        val gapTag = "inkduo.dialogButtons"
        // The platform's button bar (ButtonBarLayout) packs the buttons and can stack them
        // touching: swap it for our own row, laid out here on every style pass.
        val row: LinearLayout = if (oldParent.tag == gapTag) oldParent as LinearLayout else {
            val grandParent = oldParent.parent as? android.view.ViewGroup ?: return
            val index = grandParent.indexOfChild(oldParent)
            val oldParams = oldParent.layoutParams
            val container = LinearLayout(context).apply {
                tag = gapTag
                isBaselineAligned = false
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = oldParams
            }
            for (b in buttons) {
                oldParent.removeView(b)
                container.addView(b, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            }
            grandParent.removeView(oldParent)
            grandParent.addView(container, index, oldParams)
            container
        }
        val narrow = context.resources.displayMetrics.widthPixels / context.resources.displayMetrics.density < InkActivity.NARROW_WIDTH_DP
        val side = dp(context, if (narrow) 16 else 24)
        val decorW = dialog.window?.decorView?.width ?: 0
        val available = if (decorW > 0) decorW - 2 * side
        else context.resources.displayMetrics.widthPixels - 4 * side
        val gap = dp(context, GAP_DP)
        val minGap = dp(context, 12)
        val needed = buttons.sumOf { b ->
            val text = b.paint.measureText(b.text.toString()).toInt() + b.paddingLeft + b.paddingRight
            maxOf(b.minWidth, text)
        } + gap * (buttons.size - 1)
        val fitsRow = needed <= available
        row.orientation = if (fitsRow) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
        row.gravity = if (fitsRow) Gravity.END or Gravity.CENTER_VERTICAL else Gravity.CENTER_HORIZONTAL
        buttons.forEach { b ->
            val lp = (b.layoutParams as? LinearLayout.LayoutParams) ?: LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            if (fitsRow) {
                lp.marginStart = gap
                lp.topMargin = 0
            } else {
                lp.marginStart = 0
                lp.topMargin = minGap
            }
            b.layoutParams = lp
        }
    }

    /** Styles the rows of a list dialog (the header menu) to the inkduo look. */
    fun styleDialogRows(dialog: android.app.AlertDialog) {
        val context = dialog.context
        val list = dialog.listView ?: return
        for (i in 0 until list.childCount) {
            val row = list.getChildAt(i) as? TextView ?: continue
            row.typeface = typeface(context, 600)
            row.textSize = 32f
            row.setTextColor(INK)
            row.gravity = Gravity.CENTER_VERTICAL
            row.minHeight = dp(context, 104)
            row.setPadding(dp(context, 24), dp(context, 16), dp(context, 24), dp(context, 16))
        }
    }

    fun circleButton(context: Context, label: CharSequence, onClick: () -> Unit): Button = Button(context).apply {
        text = label
        textSize = 34f
        isAllCaps = false
        gravity = Gravity.CENTER
        typeface = typeface(context, 700)
        setTextColor(INK)
        setPadding(0, 0, 0, 0)
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(PAPER)
            setStroke(dp(context, BORDER_DP), INK)
        }
        minHeight = 0
        minWidth = 0
        stateListAnimator = null
        elevation = 0f
        setOnClickListener { onClick() }
    }

    /**
     * The game menu in the header: Restart, Rules, Back to games; the pen is off while it is open.
     * [extra] are the game's own items (label and action), listed right below Rules.
     */
    fun gameMenu(
        context: Context, pen: PenSession?, onRestart: (() -> Unit)?, onRules: (() -> Unit)?, onBack: (() -> Unit)?,
        onResetScore: (() -> Unit)? = null, onMode: (() -> Unit)? = null,
        extra: List<Pair<String, () -> Unit>> = emptyList(),
    ) {
        val items = ArrayList<String>()
        val actions = ArrayList<() -> Unit>()
        if (onRestart != null) {
            items.add(context.getString(R.string.menu_restart))
            actions.add(onRestart)
        }
        if (onRules != null) {
            items.add(context.getString(R.string.menu_rules))
            actions.add(onRules)
        }
        for ((label, action) in extra) {
            items.add(label)
            actions.add(action)
        }
        if (onMode != null) {
            items.add(context.getString(R.string.menu_change_opponent))
            actions.add(onMode)
        }
        if (onResetScore != null) {
            items.add(context.getString(R.string.menu_reset_score))
            actions.add(onResetScore)
        }
        items.add(context.getString(R.string.menu_back_to_games))
        actions.add({ onBack?.invoke() ?: (context as? Activity)?.finish() })
        GameDialogs.items(pen, context, items.toTypedArray()) { which -> actions[which].invoke() }
    }

    /** "←  Title  ?" — the header of every game and card screen. */
    /**
     * The header row: back, title, and a menu button with Restart, Rules and Back to games in the
     * ten games (the "?" button stays for the pages without a game menu, or when [onMenu] is off).
     */
    fun header(
        context: Context,
        title: String,
        onBack: (() -> Unit)?,
        onHelp: (() -> Unit)?,
        onRestart: (() -> Unit)? = null,
        onRules: (() -> Unit)? = null,
        onMenu: (() -> Unit)? = null,
    ): LinearLayout {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isBaselineAligned = false
        }
        val size = dp(context, 88)
        if (onBack != null) {
            row.addView(circleButton(context, "←", onBack), LinearLayout.LayoutParams(size, size))
        } else {
            row.addView(View(context), LinearLayout.LayoutParams(size, size))
        }
        val narrowHeader = context.resources.displayMetrics.widthPixels / context.resources.displayMetrics.density < 680f
        val label = FitLabel(context, 40f, 700).apply {
            text = title
            gravity = Gravity.CENTER
            if (narrowHeader) setPadding(dp(context, 8), 0, dp(context, 8), 0)
        }
        row.addView(label, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        if (onMenu != null) {
            row.addView(circleButton(context, "≡", onMenu), LinearLayout.LayoutParams(size, size))
        } else if (onRestart != null || onRules != null) {
            row.addView(circleButton(context, "≡", { gameMenu(context, null, onRestart, onRules, onBack) }), LinearLayout.LayoutParams(size, size))
        } else if (onHelp != null) {
            row.addView(circleButton(context, "?", onHelp), LinearLayout.LayoutParams(size, size))
        } else {
            row.addView(View(context), LinearLayout.LayoutParams(size, size))
        }
        return row
    }

    /** The pre-rendered watercolour washes (three variants per colour) and the player tokens. */
    class Art(private val context: Context) {
        private val washes = SparseArray<Bitmap>()

        private fun bitmap(res: Int): Bitmap = washes[res] ?: BitmapFactory.decodeResource(context.resources, res).also {
            washes.put(res, it)
        }

        /** The wash variants of a player: Fox orange for player 0, Owl blue for player 1. */
        fun playerWash(player: Int, variant: Int): Int {
            val base = if (player == 0) R.drawable.wash_fox_1 else R.drawable.wash_owl_1
            return base + Math.floorMod(variant, 3)
        }

        fun sun(variant: Int): Int = R.drawable.wash_sun_1 + Math.floorMod(variant, 3)
        fun leaf(variant: Int): Int = R.drawable.wash_leaf_1 + Math.floorMod(variant, 3)

        /** Square washes that fill their rectangle (claimed boxes, the pitch). */
        fun playerFill(player: Int, variant: Int): Int =
            (if (player == 0) R.drawable.wash_sq_fox_1 else R.drawable.wash_sq_owl_1) + Math.floorMod(variant, 3)
        fun leafFill(variant: Int): Int = R.drawable.wash_sq_leaf_1 + Math.floorMod(variant, 3)
        fun sunFill(variant: Int): Int = R.drawable.wash_sq_sun_1 + Math.floorMod(variant, 3)

        /** Draws a wash bitmap scaled into [dst]; a no-op on a zero rect. */
        fun wash(canvas: Canvas, res: Int, dst: RectF) {
            if (dst.width() <= 0f || dst.height() <= 0f) return
            canvas.drawBitmap(bitmap(res), null, dst, null)
        }
    }

    /** A paint for the dotted example move shown until the first valid move. */
    fun dotted(density: Float, widthDp: Float = 3f): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(0x11, 0x11, 0x11)
        style = Paint.Style.STROKE
        strokeWidth = widthDp * density
        strokeCap = Paint.Cap.ROUND
        pathEffect = android.graphics.DashPathEffect(floatArrayOf(3f * density, 7f * density), 0f)
    }
}

/**
 * One player's card (design: "two player cards, the active one black and saying 'Your turn'").
 * Shows the animal, its name, the turn line and an optional badge (Tic Tac Toe's symbol, a score).
 */
class PlayerCardView(context: Context) : LinearLayout(context) {

    /** The player this card currently shows (0 Fox, 1 Owl); for tests. */
    var player: Int = -1
        private set

    /** True when this card is the black "your turn" card. */
    var active: Boolean = false
        private set

    /** The turn line currently shown ("Your turn: draw an X"). */
    var lineText: String = ""
        private set

    /** The badge currently shown (Tic Tac Toe's X / O, or a score); for tests. */
    var badgeText: String = ""
        private set

    private val token = ImageView(context)
    /** A 600 dp screen gives each of the two cards ~240 dp: the chrome tightens a little. */
    private val narrow = context.resources.displayMetrics.widthPixels / context.resources.displayMetrics.density < 680f
    private val name: TextView = if (narrow) {
        // Narrow: shrink to fit on one line inside the room the tighter chrome made.
        FitLabel(context, 32f, 600).apply { wrapAtFloor = false }
    } else {
        Design.text(context, 32f, 600).apply {
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setAutoSizeTextTypeUniformWithConfiguration(21, 32, 1, android.util.TypedValue.COMPLEX_UNIT_SP)
        }
    }
    private val line = Design.text(context, 23f, 500)
    private val badge = Design.text(context, 68f, 700)

    /** Badge sizes: a single mark (X / O) or a score is big; a word ("Wood") must not squeeze the line. */
    private val badgeBigSp: Float
    private val badgeWordSp: Float

    init {
        // The design tokens are sized for the 992 dp tablet. A narrower screen (750 dp) scales
        // the card's chrome and text with its width; the instruction keeps its 21 sp floor and
        // wraps to two lines, never shortened. On the 600 dp narrow card the chrome tightens so
        // the instruction still reads at its 21 sp floor.
        val widthDp = resources.displayMetrics.widthPixels / resources.displayMetrics.density
        val scale = minOf(1f, widthDp / 992f)
        val tokenDp = if (narrow) 36 else maxOf(56, Math.round(92 * scale).toInt())
        val padStart = if (narrow) 6 else maxOf(10, Math.round(18 * scale).toInt())
        val padEnd = if (narrow) 8 else maxOf(14, Math.round(28 * scale).toInt())
        line.textSize = maxOf(21f, 23f * scale)
        badgeBigSp = if (narrow) 26f else maxOf(28f, 68f * scale)
        badgeWordSp = if (narrow) 21f else maxOf(21f, 27f * scale)
        badge.textSize = badgeBigSp
        // An instruction is never shortened: a long one ("Choose any board") wraps, up to three
        // lines on a narrow card.
        line.maxLines = if (narrow) 4 else 2

        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(Design.dp(context, padStart), 0, Design.dp(context, padEnd), 0)
        addView(token, LayoutParams(Design.dp(context, tokenDp), Design.dp(context, tokenDp)))
        val column = LinearLayout(context).apply { orientation = VERTICAL }
        if (narrow) column.addView(name, LayoutParams(MATCH_PARENT, WRAP_CONTENT)) else column.addView(name)
        column.addView(line)
        addView(column, LayoutParams(0, WRAP_CONTENT, 1f))
        addView(badge)
    }

    fun bind(player: Int, active: Boolean, turnLine: String, badgeText: String?, nameText: String? = null) {
        this.player = player
        this.active = active
        this.lineText = turnLine
        this.badgeText = badgeText ?: ""
        val ink = if (active) Design.PAPER else Design.INK
        background = Design.rounded(context, fill = if (active) Design.INK else Design.PAPER)
        token.setImageResource(if (player == 0) R.drawable.token_fox else R.drawable.token_owl)
        name.text = nameText ?: Ui.playerName(context, player)
        name.setTextColor(ink)
        line.text = turnLine
        line.setTextColor(ink)
        line.visibility = if (turnLine.isEmpty()) GONE else VISIBLE
        badge.text = badgeText ?: ""
        badge.textSize = if ((badgeText?.length ?: 0) > 2) badgeWordSp else badgeBigSp
        badge.setTextColor(ink)
        badge.visibility = if (badgeText.isNullOrEmpty()) GONE else VISIBLE
    }
}

/** A card with a title, optional body and a click, used by the menu and the rule cards. */
class DesignCard(context: Context, onClick: (() -> Unit)? = null) : LinearLayout(context) {

    val title: TextView = Design.text(context, 31f, 600)
    val body: TextView = Design.text(context, 23f, 500)
    val tag: TextView = Design.text(context, 21f, 500)

    init {
        orientation = VERTICAL
        background = Design.rounded(context)
        if (onClick != null) {
            isClickable = true
            setOnClickListener { onClick() }
        }
    }
}

/** Lays [views] out in equal columns with the design gap between them. */
fun rowOf(context: Context, vararg views: View): LinearLayout = LinearLayout(context).apply {
    orientation = LinearLayout.HORIZONTAL
    views.forEachIndexed { index, view ->
        val params = LinearLayout.LayoutParams(0, MATCH_PARENT, 1f)
        if (index > 0) params.marginStart = Design.dp(context, Design.GAP_DP)
        addView(view, params)
    }
}

/** First-run rule card: the first time a game is opened its rule card shows, the "?" brings it back. */
object RuleCard {
    private const val PREFS = "inkduo"
    private const val KEY = "rules_seen_"

    fun seen(context: Context, gameId: String): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY + gameId, false)

    fun markSeen(context: Context, gameId: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY + gameId, true).commit()
    }

    /** Opens the rule card for [gameId] when it has never been seen; returns true when it opened. */
    fun maybeShow(activity: Activity, gameId: String): Boolean {
        if (seen(activity, gameId)) return false
        markSeen(activity, gameId)
        activity.startActivity(
            android.content.Intent(activity, RulesActivity::class.java)
                .putExtra(RulesActivity.EXTRA_GAME, gameId)
                .putExtra(RulesActivity.EXTRA_RETURN, true),
        )
        return true
    }

    private const val EXAMPLE_KEY = "example_done_"

    /** True once the dotted example move of [gameId] has been used (the first move of its first game). */
    fun exampleDone(context: Context, gameId: String): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(EXAMPLE_KEY + gameId, false)

    fun markExampleDone(context: Context, gameId: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(EXAMPLE_KEY + gameId, true).apply()
    }

    /** The rule card again, from the "?" button. */
    fun show(activity: Activity, gameId: String) {
        activity.startActivity(
            android.content.Intent(activity, RulesActivity::class.java)
                .putExtra(RulesActivity.EXTRA_GAME, gameId)
                .putExtra(RulesActivity.EXTRA_RETURN, true),
        )
    }
}
