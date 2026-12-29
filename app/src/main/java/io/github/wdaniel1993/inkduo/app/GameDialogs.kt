package io.github.wdaniel1993.inkduo.app

import android.app.AlertDialog
import android.content.Context
import android.content.DialogInterface

/**
 * Every dialog of the ten games goes through here. While a dialog is up the pen is switched off:
 * a Boox does not refresh its screen while raw drawing is on, so the dialog could stay invisible
 * or ink could land behind it. Cancelling, tapping outside, Back or picking a menu item restores
 * the pen state from before the dialog — but never before the screen has refreshed: the pen stays
 * off, the whole board is redrawn, and the pen switches on only after that frame
 * ([PenSession.resumeAfterRedraw]). A dialog opened right after (a menu item that asks for
 * confirmation) keeps the state from before the first dialog. Positive answers run their own
 * handler, which decides (handover, naming and reveal keep the pen off).
 */
object GameDialogs {

    private fun enter(pen: PenSession?) {
        if (pen == null) return
        if (pen.dialogOuterPaused == null) pen.dialogOuterPaused = pen.paused
        pen.dialogDepth++
        pen.setPaused(true)
    }

    /** The dialog closed: [restore] = cancelled/negative/picked; then the action decides further. */
    private fun afterClose(pen: PenSession?, restore: Boolean, action: (() -> Unit)?) {
        if (pen == null) {
            action?.invoke()
            return
        }
        val was = pen.dialogOuterPaused ?: pen.paused
        pen.dialogDepth--
        if (restore) {
            // A screen with its own pen gate (`PenSession.penGate`) is asked now, when the dialog
            // closes: Owl may have answered while the menu was up, so the state captured at open
            // can be stale. Every other screen restores the state captured at open.
            val resume = pen.penGate?.invoke() ?: !was
            if (resume) pen.resumeAfterRedraw() else pen.setPaused(true)
        }
        // A dialog the action opens (Restart -> confirm) inherits was, so its cancel restores right.
        pen.dialogOuterPaused = was
        action?.invoke()
        if (pen.dialogDepth <= 0) {
            pen.dialogDepth = 0
            pen.dialogOuterPaused = null
        }
    }

    fun alert(
        pen: PenSession?,
        builder: AlertDialog.Builder,
        positive: Int? = null,
        onPositive: (() -> Unit)? = null,
        neutral: Int? = null,
        onNeutral: (() -> Unit)? = null,
        negative: Int? = null,
        onNegative: (() -> Unit)? = null,
        onCancel: (() -> Unit)? = null,
    ): AlertDialog {
        enter(pen)
        if (positive != null) builder.setPositiveButton(positive, null)
        if (neutral != null) builder.setNeutralButton(neutral, null)
        if (negative != null) builder.setNegativeButton(negative, null)
        val dialog = builder.create()
        dialog.setOnShowListener {
            Design.styleDialog(dialog)
            dialog.getButton(DialogInterface.BUTTON_POSITIVE)?.setOnClickListener {
                dialog.dismiss()
                afterClose(pen, restore = false, action = onPositive)
            }
            dialog.getButton(DialogInterface.BUTTON_NEUTRAL)?.setOnClickListener {
                dialog.dismiss()
                afterClose(pen, restore = false, action = onNeutral)
            }
            dialog.getButton(DialogInterface.BUTTON_NEGATIVE)?.setOnClickListener {
                dialog.dismiss()
                afterClose(pen, restore = true, action = onNegative)
            }
        }
        dialog.setOnCancelListener {
            afterClose(pen, restore = true, action = onCancel)
        }
        dialog.show()
        return dialog
    }

    /** A one-item-per-row menu (the header menu): the pen is off while it is open, restored after a pick or cancel. */
    fun items(pen: PenSession?, context: Context, items: Array<CharSequence>, onPick: (Int) -> Unit): AlertDialog {
        enter(pen)
        val dialog = AlertDialog.Builder(context).setItems(items, null).create()
        dialog.setOnShowListener {
            Design.styleDialog(dialog)
            // Every row in the inkduo look: Outfit, large, the same height (the list recycles its rows).
            dialog.listView.adapter = object : android.widget.BaseAdapter() {
                override fun getCount(): Int = items.size

                override fun getItem(position: Int): Any = items[position]

                override fun getItemId(position: Int): Long = position.toLong()

                override fun getView(position: Int, convertView: android.view.View?, parent: android.view.ViewGroup?): android.view.View =
                    Design.text(context, 32f, 600, Design.INK).apply {
                        text = items[position]
                        gravity = android.view.Gravity.CENTER_VERTICAL
                        minHeight = Design.dp(context, 104)
                        setPadding(Design.dp(context, 24), Design.dp(context, 16), Design.dp(context, 24), Design.dp(context, 16))
                    }
            }
            dialog.listView.setOnItemClickListener { _, _, position, _ ->
                dialog.dismiss()
                afterClose(pen, restore = true, action = { onPick(position) })
            }
        }
        dialog.setOnCancelListener { afterClose(pen, restore = true, action = null) }
        dialog.show()
        return dialog
    }
}
