package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import io.github.wdaniel1993.inkduo.BuildInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.TimeZone

/** The German copy of the build stamp: "Testversion 5799da7 · PR #13", dd.MM.yyyy date. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "de-rDE-w992dp-h1323dp-300dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GermanAppVersionTest {

    private val app get() = RuntimeEnvironment.getApplication()
    private val vienna = TimeZone.getTimeZone("Europe/Vienna")
    private val commit = "5799da7deadbeef"
    private val commitSeconds = 1798534464L // 29 Dec 2026, 09:54:24 CET

    @Test
    fun theGermanTestBuildUsesTheGermanDateAndWording() {
        assertEquals(
            listOf("Testversion 5799da7 · PR #13", "29.12.2026, 09:54 · für Version 0.5.0"),
            AppVersion.aboutLines(app, testBuild = true, versionName = "0.5.0", commit = commit, commitSeconds = commitSeconds, prNumber = "13", zone = vienna),
        )
        assertEquals(
            listOf("Testversion 5799da7", "für Version 0.5.0"),
            AppVersion.aboutLines(app, testBuild = true, versionName = "0.5.0", commit = commit, commitSeconds = 0L, prNumber = "", zone = vienna),
        )
    }

    @Test
    fun theGermanReleaseLineIsTheSameInBothLanguages() {
        assertEquals(
            listOf("Version 0.5.0 (5799da7)"),
            AppVersion.aboutLines(app, testBuild = false, versionName = "0.5.0", commit = commit, commitSeconds = commitSeconds, prNumber = "13", zone = vienna),
        )
    }

    @Test
    fun theGermanSettingsScreenShowsTheGermanTestBuildLines() {
        org.junit.Assume.assumeTrue("a debug build only", AppVersion.isTestBuild(app))
        val c = Robolectric.buildActivity(SettingsActivity::class.java).setup()
        try {
            val activity = c.get()
            frame(activity)
            val version = tagged(activity.window.decorView, SettingsActivity.VERSION_TAG) as TextView
            val text = version.text.toString()
            assertTrue("German test build line: $text", text.startsWith("Testversion ${AppVersion.shortCommit(BuildInfo.COMMIT)}"))
            assertTrue("German version line: $text", text.contains("für Version ${BuildInfo.VERSION_NAME}"))
            c.pause().stop()
        } finally {
            runCatching { c.destroy() }
            idle()
        }
    }

    private fun frame(activity: Activity) {
        val metrics = app.resources.displayMetrics
        val w = metrics.widthPixels
        val h = metrics.heightPixels
        val root = activity.window.decorView
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        root.layout(0, 0, w, h)
        root.draw(Canvas(Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)))
        idle()
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private fun tagged(view: View, tag: String): View? {
        if (view.tag == tag) return view
        if (view is ViewGroup) for (i in 0 until view.childCount) tagged(view.getChildAt(i), tag)?.let { return it }
        return null
    }
}
