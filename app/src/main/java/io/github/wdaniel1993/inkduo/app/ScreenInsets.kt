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

/** The typed sides (API 30+) of [bars] and [cutout], the deeper one winning per edge. */
internal fun typedScreenPadding(bars: Insets, cutout: Insets): ScreenPadding =
    ScreenPadding(bars.left, bars.top, bars.right, bars.bottom)
        .union(ScreenPadding(cutout.left, cutout.top, cutout.right, cutout.bottom))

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
        return typedScreenPadding(
            insets.getInsets(WindowInsets.Type.systemBars()),
            insets.getInsets(WindowInsets.Type.displayCutout()),
        )
    }
    // Below API 30 the bars come from the legacy getters; the cutout is a separate term there
    // (the legacy window insets cover the bars only), so its per-edge safe insets are unioned in.
    @Suppress("DEPRECATION")
    val bars = insets.systemWindowInsets ?: Insets.NONE
    val padded = ScreenPadding(bars.left, bars.top, bars.right, bars.bottom)
    @Suppress("DEPRECATION")
    val cutout = insets.displayCutout ?: return padded
    @Suppress("DEPRECATION")
    return padded.union(
        ScreenPadding(
            cutout.safeInsetLeft,
            cutout.safeInsetTop,
            cutout.safeInsetRight,
            cutout.safeInsetBottom,
        ),
    )
}

/** Sets exactly [padding] on [view]. */
internal fun applyScreenPadding(view: View, padding: ScreenPadding) {
    view.setPadding(padding.left, padding.top, padding.right, padding.bottom)
}

/**
 * Keeps this screen clear of the system bars and any cutout, and darkens the system bar's icons so
 * the clock and the navigation glyphs stay readable on our white background.
 *
 * The root's own padding at install time (the design margin) is kept as a base and the insets are
 * added to it, so re-applying the same insets (a rotation, a second dispatch) is idempotent.
 */
internal fun Activity.insetScreen(root: View) {
    val base = ScreenPadding(root.paddingLeft, root.paddingTop, root.paddingRight, root.paddingBottom)
    root.setOnApplyWindowInsetsListener { view, insets ->
        val inset = screenPadding(insets)
        applyScreenPadding(
            view,
            ScreenPadding(base.left + inset.left, base.top + inset.top, base.right + inset.right, base.bottom + inset.bottom),
        )
        insets
    }
    // The listener only runs on a dispatch, so ask for one: without it the first frame is unpadded.
    root.requestApplyInsets()
    darkSystemBarIcons()
}

/** Dark icons on light bars: the status bar (clock) and the navigation bar or gesture handle. */
private fun Activity.darkSystemBarIcons() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
            WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        window.insetsController?.setSystemBarsAppearance(light, light)
    } else {
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or
            View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
    }
}
