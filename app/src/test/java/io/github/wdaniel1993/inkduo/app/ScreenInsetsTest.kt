package io.github.wdaniel1993.inkduo.app

import android.graphics.Insets
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.FrameLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The system bar is drawn by the system, over our status line, because an app targeting SDK 35 is
 * edge to edge. These tests drive the padding with faked insets: what the app must reserve for a
 * status bar, a navigation bar and a cutout, and that the reservation reaches a screen's root when
 * the window dispatches insets.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w1080dp-h1440dp-mdpi")
class ScreenInsetsTest {

    /** A status bar 72 px tall and a navigation bar 48 px, as a window with both bars shown. */
    private fun fakedInsets(): WindowInsets {
        @Suppress("DEPRECATION")
        return WindowInsets.Builder()
            .setSystemWindowInsets(Insets.of(0, 72, 0, 48))
            .build()
    }

    @Test
    fun `the status and navigation bars are reserved`() {
        // API 29 has no typed cutout term, and needs none: a shown status bar already spans the
        // cutout, so the legacy insets carry it. The 35 case below is where the cutout is read.
        assertEquals(ScreenPadding(left = 0, top = 72, right = 0, bottom = 48), screenPadding(fakedInsets()))
    }

    @Test
    fun `a window with no system bars reserves nothing`() {
        @Suppress("DEPRECATION")
        val none = WindowInsets.Builder().setSystemWindowInsets(Insets.NONE).build()
        assertEquals(ScreenPadding.NONE, screenPadding(none))
    }

    @Test
    fun `applying twice does not double the gap`() {
        val view = View(Robolectric.buildActivity(MenuActivity::class.java).get())
        val padding = screenPadding(fakedInsets())
        applyScreenPadding(view, padding)
        applyScreenPadding(view, padding)
        assertEquals(listOf(padding.left, padding.top, padding.right, padding.bottom),
            listOf(view.paddingLeft, view.paddingTop, view.paddingRight, view.paddingBottom))
    }

    @Test
    fun `every screen pads its root when the window dispatches insets`() {
        val screens = listOf(
            MenuActivity::class.java,
            RulesActivity::class.java,
            SquiggleActivity::class.java,
            MonsterActivity::class.java,
            GalleryActivity::class.java,
            TicTacToeActivity::class.java,
            DotsAndBoxesActivity::class.java,
            PaperSoccerActivity::class.java,
        )
        for (screen in screens) {
            val controller = Robolectric.buildActivity(screen).create()
            try {
                val window = controller.get().window
                val content = window.decorView.findViewById<ViewGroup>(android.R.id.content)
                val root = content.getChildAt(0)
                assertTrue("${screen.simpleName} has no content root", root != null)
                root.dispatchApplyWindowInsets(fakedInsets())
                assertEquals(
                    "${screen.simpleName} did not reserve the status bar",
                    72,
                    root.paddingTop,
                )
            } finally {
                controller.destroy()
            }
        }
    }

    @Test
    fun `bars and a cutout are unioned per edge, the deeper one winning`() {
        // The typed API-35 path needs a Robolectric SDK jar this project does not carry, so the
        // union that path feeds is tested directly instead of through a faked window.
        val bars = ScreenPadding(left = 0, top = 72, right = 0, bottom = 48)
        val cutout = ScreenPadding(left = 24, top = 120, right = 0, bottom = 0)
        assertEquals(ScreenPadding(left = 24, top = 120, right = 0, bottom = 48), bars.union(cutout))
        assertEquals(bars, bars.union(ScreenPadding.NONE))
    }

    @Test
    fun `the root is a plain container, so absolute padding is the whole padding`() {
        val controller = Robolectric.buildActivity(MenuActivity::class.java).create()
        try {
            val root = controller.get().window.decorView
                .findViewById<ViewGroup>(android.R.id.content).getChildAt(0)
            assertTrue(root is FrameLayout || root is android.widget.ScrollView)
        } finally {
            controller.destroy()
        }
    }
}
