package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.graphics.Insets
import android.os.Build
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController

/** The padding a screen owes the system, in px. */
internal data class ScreenPadding(val left: Int, val top: Int, val right: Int, val bottom: Int) {

    /** Bars and a cutout can overlap on one edge; the space to reserve is the larger of the two. */
    fun union(other: ScreenPadding): ScreenPadding = ScreenPadding(
        maxOf(left, other.left),
        maxOf(top, other.top),
        maxOf(right, other.right),
        maxOf(bottom, other.bottom),
    )

    companion object {
        val NONE = ScreenPadding(0, 0, 0, 0)
    }
}

/**
 * The system insets of [insets]: the status and navigation bars plus any display cutout.
 *
 * An app that targets SDK 35 is drawn edge to edge whatever the manifest says, so each screen has to
 * reserve this space itself. Without it the system bar — the clock, drawn by the system, not by us —
 * lands on top of the screen's own status line. Typed insets need API 30; the deprecated getters are
 * the only route on API 29, which is the minimum this app supports and the API its tests run at.
 */
internal fun screenPadding(insets: WindowInsets): ScreenPadding {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val bars = insets.getInsets(WindowInsets.Type.systemBars())
        val cutout = insets.getInsets(WindowInsets.Type.displayCutout())
        return ScreenPadding(bars.left, bars.top, bars.right, bars.bottom)
            .union(ScreenPadding(cutout.left, cutout.top, cutout.right, cutout.bottom))
    }
    // Below API 30 there is no cutout term to read: `DisplayCutout.getSafeInsets()` and its per-edge
    // getters are gone by API 35, so referencing them does not compile. None is needed — with the
    // status bar shown, the legacy system-window insets already include the cutout's area.
    @Suppress("DEPRECATION")
    val bars: Insets = insets.systemWindowInsets ?: Insets.NONE
    return ScreenPadding(bars.left, bars.top, bars.right, bars.bottom)
}

/**
 * Reserves [padding] on [view].
 *
 * The value is absolute, not additive: every screen here sets its content view to a fresh root whose
 * own padding is zero, so re-applying the same insets (a rotation, a second dispatch) is idempotent
 * rather than doubling the gap.
 */
internal fun applyScreenPadding(view: View, padding: ScreenPadding) {
    view.setPadding(padding.left, padding.top, padding.right, padding.bottom)
}

/**
 * Keeps this screen clear of the system bars and any cutout, and darkens the system bar's icons so
 * the clock stays readable on our white background.
 */
internal fun Activity.insetScreen(root: View) {
    root.setOnApplyWindowInsetsListener { view, insets ->
        applyScreenPadding(view, screenPadding(insets))
        insets
    }
    // The listener only runs on a dispatch, so ask for one: without it the first frame is unpadded.
    root.requestApplyInsets()
    darkSystemBarIcons()
}

private fun Activity.darkSystemBarIcons() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        window.insetsController?.setSystemBarsAppearance(
            WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS,
            WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS,
        )
    } else {
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
    }
}
