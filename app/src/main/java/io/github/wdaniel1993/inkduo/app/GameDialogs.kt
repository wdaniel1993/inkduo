package io.github.wdaniel1993.inkduo.app

import android.app.AlertDialog
import android.content.Context
import android.content.DialogInterface

/**
 * Every dialog of the ten games goes through here. While a dialog is up the pen is switched off:
 * a Boox does not refresh its screen while raw drawing is on, so the dialog could stay invisible
 * or ink could land behind it. Cancel, tapping outside or Back restore the pen state from before
 * the dialog; a positive answer runs its own handler (handover, naming and reveal keep the pen
 * off themselves).
 */
object GameDialogs {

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
        val wasPaused = pen?.paused ?: true
        pen?.setPaused(true)
        if (positive != null) builder.setPositiveButton(positive, null)
        if (neutral != null) builder.setNeutralButton(neutral, null)
        if (negative != null) builder.setNegativeButton(negative, null)
        val dialog = builder.create()
        dialog.setOnShowListener {
            dialog.getButton(DialogInterface.BUTTON_POSITIVE)?.setOnClickListener {
                dialog.dismiss()
                onPositive?.invoke()
            }
            dialog.getButton(DialogInterface.BUTTON_NEUTRAL)?.setOnClickListener {
                dialog.dismiss()
                onNeutral?.invoke()
            }
            dialog.getButton(DialogInterface.BUTTON_NEGATIVE)?.setOnClickListener {
                dialog.dismiss()
                pen?.setPaused(wasPaused)
                onNegative?.invoke()
            }
        }
        dialog.setOnCancelListener {
            pen?.setPaused(wasPaused)
            onCancel?.invoke()
        }
        dialog.show()
        return dialog
    }

    /** A one-item-per-row menu (the header menu): the pen is off while it is open, restored after a pick or cancel. */
    fun items(pen: PenSession?, context: Context, items: Array<CharSequence>, onPick: (Int) -> Unit): AlertDialog {
        val wasPaused = pen?.paused ?: true
        pen?.setPaused(true)
        val dialog = AlertDialog.Builder(context).setItems(items, null).create()
        dialog.setOnShowListener {
            dialog.listView.setOnItemClickListener { _, _, position, _ ->
                dialog.dismiss()
                pen?.setPaused(wasPaused)
                onPick(position)
            }
        }
        dialog.setOnCancelListener { pen?.setPaused(wasPaused) }
        dialog.show()
        return dialog
    }
}
