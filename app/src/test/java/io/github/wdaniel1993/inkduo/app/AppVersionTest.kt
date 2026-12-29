package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import io.github.wdaniel1993.inkduo.BuildInfo
import io.github.wdaniel1993.inkduo.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.TimeZone

/**
 * The build stamp (v0.5.0): a test build (debug) names the commit from the APK's file name, the
 * pull request and the commit time under Settings > About and as a small grey line at the bottom
 * of the menu, and puts the commit in the problem report. A real release shows
 * "Version 0.5.0 (5799da7)" and no stamp. The wording is a pure function of its inputs, so this
 * debug test run covers the release variant too; the activity checks run the real debug build.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w992dp-h1323dp-300dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AppVersionTest {

    private val app get() = RuntimeEnvironment.getApplication()
    private val vienna = TimeZone.getTimeZone("Europe/Vienna")
    private val commit = "5799da7deadbeef"
    private val commitSeconds = 1798534464L // 29 Dec 2026, 09:54:24 CET (the 5799da7 commit)

    @Test
    fun aTestBuildNamesTheCommitThePrTheCommitTimeAndTheVersion() {
        assertEquals(
            listOf("Test build 5799da7 · PR #13", "29 Dec 2026, 09:54 · for version 0.5.0"),
            AppVersion.aboutLines(app, testBuild = true, versionName = "0.5.0", commit = commit, commitSeconds = commitSeconds, prNumber = "13", zone = vienna),
        )
    }

    @Test
    fun aReleaseShowsVersionAndCommitAndNoMenuStamp() {
        assertEquals(
            listOf("Version 0.5.0 (5799da7)"),
            AppVersion.aboutLines(app, testBuild = false, versionName = "0.5.0", commit = commit, commitSeconds = commitSeconds, prNumber = "13", zone = vienna),
        )
        assertNull("a real release carries no stamp in the menu", AppVersion.menuStamp(app, testBuild = false))
    }

    @Test
    fun aTestBuildWithoutAPrOrAClockStillNamesItsCommit() {
        assertEquals(
            listOf("Test build 5799da7", "for version 0.5.0"),
            AppVersion.aboutLines(app, testBuild = true, versionName = "0.5.0", commit = commit, commitSeconds = 0L, prNumber = "", zone = vienna),
        )
    }

    @Test
    fun aBuildWithoutGitSaysLocal() {
        assertEquals(
            listOf("Version 0.5.0 (local)"),
            AppVersion.aboutLines(app, testBuild = false, versionName = "0.5.0", commit = "local", commitSeconds = 0L, prNumber = "", zone = vienna),
        )
        assertEquals("local", AppVersion.shortCommit("local"))
        assertEquals("seven characters of the commit", "5799da7", AppVersion.shortCommit(commit))
    }

    @Test
    fun theDebugBuildShowsTheTestStampInSettingsTheMenuAndTheReport() {
        assumeTrue("a debug build only (the release variant shows no test stamp)", AppVersion.isTestBuild(app))
        val short = AppVersion.shortCommit(BuildInfo.COMMIT)
        val expectedLine = AppVersion.testBuildLine(app, short, BuildInfo.PR_NUMBER)

        // Settings > About: the same two lines AppVersion builds for this build.
        val s = Robolectric.buildActivity(SettingsActivity::class.java).setup()
        try {
            val activity = s.get()
            frame(activity)
            val version = tagged(activity.window.decorView, SettingsActivity.VERSION_TAG) as TextView
            val lines = version.text.toString().split("\n")
            assertEquals("test build line with the generated commit", expectedLine, lines[0])
            assertTrue("commit time and version on the second line: ${lines[1]}", lines[1].endsWith("version ${BuildInfo.VERSION_NAME}"))
            assertEquals("the whole About text", AppVersion.aboutText(app), version.text.toString())

            // The problem report carries the commit too.
            clickButton(activity, app.getString(R.string.settings_problem_report))
            idle()
            val clipboard = app.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val report = clipboard.primaryClip?.getItemAt(0)?.text?.toString()
            assertNotNull("the report is on the clipboard", report)
            assertTrue("the report names the commit: $report", report!!.contains("commit $short"))
            s.pause().stop()
        } finally {
            runCatching { s.destroy() }
            idle()
        }

        // The menu shows the stamp small and grey at the bottom.
        val m = Robolectric.buildActivity(MenuActivity::class.java).setup()
        try {
            val activity = m.get()
            frame(activity)
            val stamp = tagged(activity.window.decorView, MenuActivity.BUILD_STAMP_TAG) as? TextView
            assertNotNull("the menu shows the build stamp in a test build", stamp)
            assertEquals("it is the same line", expectedLine, stamp!!.text.toString())
            val root = activity.window.decorView.findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as ViewGroup
            assertTrue("the stamp sits at the bottom of the menu", root.getChildAt(root.childCount - 1) === stamp.parent || root.getChildAt(root.childCount - 1) === stamp)
            m.pause().stop()
        } finally {
            runCatching { m.destroy() }
            idle()
        }
    }

    @Test
    fun theApkAssetCarriesTheSameBuildStampTheUiShows() {
        val text = app.assets.open("build-info.txt").bufferedReader().use { it.readText() }
        val fields = text.lines().filter { it.contains('=') }.associate { it.substringBefore('=') to it.substringAfter('=') }
        assertEquals("asset commit", BuildInfo.COMMIT, fields["commit"])
        assertEquals("asset version", BuildInfo.VERSION_NAME, fields["version"])
        assertEquals("asset versionCode", BuildInfo.VERSION_CODE.toString(), fields["versionCode"])
        assertEquals("asset commit time", BuildInfo.COMMIT_TIME_SECONDS.toString(), fields["commitTime"])
        assertEquals("asset PR", BuildInfo.PR_NUMBER, fields["pr"])
    }

    // ---------- helpers ----------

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

    private fun textViews(view: View): List<TextView> {
        val out = ArrayList<TextView>()
        fun walk(v: View) {
            if (v is TextView) out.add(v)
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(view)
        return out
    }

    private fun clickButton(activity: Activity, label: String) {
        val button = textViews(activity.window.decorView).filterIsInstance<Button>().firstOrNull { it.text.toString() == label }
        assertNotNull("button '$label'", button)
        button!!.performClick()
    }
}
