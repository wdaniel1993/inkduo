package io.github.wdaniel1993.inkduo.app

import android.content.Context
import android.content.pm.ApplicationInfo
import io.github.wdaniel1993.inkduo.BuildInfo
import io.github.wdaniel1993.inkduo.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.TimeZone

/**
 * What Settings' "About", the small menu stamp and the problem report say about this build.
 * A test build is a debug build (the rolling Test build installs as `Inkduo Test`): it names the
 * commit in the APK's file name, the pull request and the commit time (not the build time, so
 * builds stay repeatable). A real release shows `Version 0.5.0 (5799da7)` and carries no stamp.
 *
 * Every input is a parameter, so one debug test run covers both the test-build and the release
 * wording.
 */
object AppVersion {

    /** True for a debug build (the Test build); false for a real release. */
    fun isTestBuild(context: Context): Boolean =
        (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0

    /** The short (7-character) commit, or the "local" fallback of a build made without git. */
    fun shortCommit(commit: String): String = if (commit == LOCAL || commit.length <= 7) commit else commit.take(7)

    /**
     * The lines under "About": two for a test build — "Test build 5799da7 · PR #13" and
     * "29 Dec 2026, 09:54 · for version 0.5.0" — and one for a release, "Version 0.5.0 (5799da7)".
     */
    fun aboutLines(
        context: Context,
        testBuild: Boolean,
        versionName: String,
        commit: String,
        commitSeconds: Long,
        prNumber: String,
        zone: TimeZone = TimeZone.getDefault(),
    ): List<String> {
        val short = shortCommit(commit)
        if (!testBuild) return listOf(context.getString(R.string.settings_version_release, versionName, short))
        val first = testBuildLine(context, short, prNumber)
        val second = if (commitSeconds > 0L) {
            context.getString(
                R.string.settings_version_test_for,
                commitTime(context, commitSeconds, zone),
                versionName,
            )
        } else {
            context.getString(R.string.settings_version_test_only, versionName)
        }
        return listOf(first, second)
    }

    /** "Test build 5799da7 · PR #13", or without the PR part when the build was not a PR. */
    fun testBuildLine(context: Context, short: String, prNumber: String): String =
        if (prNumber.isNotEmpty()) {
            context.getString(R.string.settings_version_test_pr, short, prNumber)
        } else {
            context.getString(R.string.settings_version_test, short)
        }

    /** "29 Dec 2026, 09:54" in English, "29.12.2026, 09:54" in German: the commit time locally. */
    fun commitTime(context: Context, commitSeconds: Long, zone: TimeZone = TimeZone.getDefault()): String {
        val locale = context.resources.configuration.locales[0]
        val pattern = context.getString(R.string.settings_build_date_pattern)
        return SimpleDateFormat(pattern, locale).apply { timeZone = zone }.format(Date(commitSeconds * 1000L))
    }

    /** The whole text Settings shows under "About" for this build. */
    fun aboutText(context: Context): String {
        val lines = aboutLines(
            context,
            isTestBuild(context),
            BuildInfo.VERSION_NAME,
            BuildInfo.COMMIT,
            BuildInfo.COMMIT_TIME_SECONDS,
            BuildInfo.PR_NUMBER,
        )
        return lines.joinToString("\n")
    }

    /** The short commit the APK was built from, for the problem report. */
    fun commitForReport(): String = shortCommit(BuildInfo.COMMIT)

    /** The small grey stamp under the menu in test builds; null in a real release. */
    fun menuStamp(context: Context, testBuild: Boolean = isTestBuild(context)): String? {
        if (!testBuild) return null
        return testBuildLine(context, shortCommit(BuildInfo.COMMIT), BuildInfo.PR_NUMBER)
    }

    private const val LOCAL = "local"
}
