package io.github.wdaniel1993.inkduo.app

import android.content.Intent
import android.graphics.Insets
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.FrameLayout
import io.github.wdaniel1993.inkduo.core.data.GalleryPicture
import io.github.wdaniel1993.inkduo.core.data.Store
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The system bar is drawn by the system, over our status line, because an app targeting SDK 35 is
 * edge to edge. These tests drive the padding with faked insets: what the app must reserve for a
 * status bar, a navigation bar and a cutout, and that the reservation reaches every screen's root
 * when the window dispatches insets.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w1080dp-h1440dp-mdpi")
class ScreenInsetsTest {

    /** Asymmetric on purpose: a status bar 72 px, a navigation bar 48 px, a cutout 24 px on the left. */
    private val fake = Insets.of(24, 72, 0, 48)

    private fun fakedInsets(): WindowInsets {
        @Suppress("DEPRECATION")
        return WindowInsets.Builder()
            .setSystemWindowInsets(fake)
            .build()
    }

    @Test
    fun `the status and navigation bars are reserved on every side`() {
        assertEquals(ScreenPadding(left = 24, top = 72, right = 0, bottom = 48), screenPadding(fakedInsets()))
    }

    @Test
    fun `a window with no system bars reserves nothing`() {
        @Suppress("DEPRECATION")
        val none = WindowInsets.Builder().setSystemWindowInsets(Insets.NONE).build()
        assertEquals(ScreenPadding.NONE, screenPadding(none))
    }

    @Test
    fun `the typed API 30 path unions bars and cutout, the deeper one winning per edge`() {
        // The Robolectric SDK jar here is API 29, so the typed WindowInsets path cannot run; the
        // pure combination that path feeds is driven directly instead.
        val bars = Insets.of(0, 72, 0, 48)
        val cutout = Insets.of(24, 120, 0, 0)
        assertEquals(ScreenPadding(left = 24, top = 120, right = 0, bottom = 48), typedScreenPadding(bars, cutout))
        assertEquals(ScreenPadding(0, 72, 0, 48), typedScreenPadding(bars, Insets.NONE))
        assertEquals(ScreenPadding(24, 120, 0, 0), typedScreenPadding(Insets.NONE, cutout))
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
    fun `every screen pads its root and darkens the system bar icons`() {
        // Seed a picture so PictureActivity has something to show.
        Store(RuntimeEnvironment.getApplication()).addPicture(
            GalleryPicture(77L, "squiggle", "a picture", 7L, 300f, 300f, emptyList()),
        )
        val screens: List<Pair<String, Intent?>> = listOf(
            "Menu" to null,
            "Rules" to null,
            "Squiggle" to null,
            "Folded Monster" to null,
            "Gallery" to null,
            "Picture" to Intent().putExtra(PictureActivity.EXTRA_ID, 77L),
            "Tic Tac Toe" to null,
            "Dots and Boxes" to null,
            "Paper Soccer" to null,
        )
        for ((name, intent) in screens) {
            val cls = when (name) {
                "Menu" -> MenuActivity::class.java
                "Rules" -> RulesActivity::class.java
                "Squiggle" -> SquiggleActivity::class.java
                "Folded Monster" -> MonsterActivity::class.java
                "Gallery" -> GalleryActivity::class.java
                "Picture" -> PictureActivity::class.java
                "Tic Tac Toe" -> TicTacToeActivity::class.java
                "Dots and Boxes" -> DotsAndBoxesActivity::class.java
                else -> PaperSoccerActivity::class.java
            }
            val controller = Robolectric.buildActivity(cls, intent ?: Intent()).create()
            try {
                val activity = controller.get()
                val content = activity.window.decorView.findViewById<ViewGroup>(android.R.id.content)
                val root = content.getChildAt(0)
                assertNotNull("$name has no content root", root)
                // The root's own padding (the design margin) is kept; the insets are added to it.
                val base = listOf(root.paddingLeft, root.paddingTop, root.paddingRight, root.paddingBottom)
                content.dispatchApplyWindowInsets(fakedInsets())
                assertEquals(
                    "$name did not reserve the system bars on top of its own margin",
                    base.mapIndexed { i, v -> v + listOf(24, 72, 0, 48)[i] },
                    listOf(root.paddingLeft, root.paddingTop, root.paddingRight, root.paddingBottom),
                )
                content.dispatchApplyWindowInsets(fakedInsets())
                assertEquals(
                    "$name doubled the gap on a second dispatch",
                    base.mapIndexed { i, v -> v + listOf(24, 72, 0, 48)[i] },
                    listOf(root.paddingLeft, root.paddingTop, root.paddingRight, root.paddingBottom),
                )
                @Suppress("DEPRECATION")
                val flags = activity.window.decorView.systemUiVisibility
                assertTrue("$name did not ask for a light status bar", flags and View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR != 0)
                assertTrue("$name did not ask for a light navigation bar", flags and View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR != 0)
            } finally {
                controller.destroy()
            }
        }
    }

    @Test
    fun `a design margin on the root is kept and the insets are added to it`() {
        val controller = Robolectric.buildActivity(MenuActivity::class.java).create()
        try {
            val content = controller.get().window.decorView.findViewById<ViewGroup>(android.R.id.content)
            val root = content.getChildAt(0)
            val margin = Design.dp(controller.get(), Design.MARGIN_DP)
            assertEquals("Menu opens with the design margin", margin, root.paddingLeft)
            val base = listOf(root.paddingLeft, root.paddingTop, root.paddingRight, root.paddingBottom)
            content.dispatchApplyWindowInsets(fakedInsets())
            assertEquals(base.mapIndexed { i, v -> v + listOf(24, 72, 0, 48)[i] },
                listOf(root.paddingLeft, root.paddingTop, root.paddingRight, root.paddingBottom))
        } finally {
            controller.destroy()
        }
    }
}
