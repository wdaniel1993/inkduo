package io.github.wdaniel1993.inkduo.app

import android.content.Context
import android.os.Build
import io.github.wdaniel1993.inkduo.R

/**
 * The text the Settings page copies to the clipboard: version, package (the Test build installs
 * as `.test`), device model, Android version and whether a pen was found. Nothing personal —
 * no player names, no saved picture titles, no identifiers of the device beyond its model.
 */
object ProblemReport {

    fun text(context: Context): String {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        val device = "${Build.MANUFACTURER} ${Build.MODEL}".trim().ifEmpty { "unknown" }
        val pen = context.getString(if (Settings.hasPen(context)) R.string.problem_report_pen else R.string.problem_report_no_pen)
        return context.getString(
            R.string.problem_report,
            info.versionName ?: "?",
            info.longVersionCode,
            AppVersion.commitForReport(),
            context.packageName,
            device,
            Build.VERSION.RELEASE ?: "?",
            Build.VERSION.SDK_INT,
            pen,
        )
    }
}
