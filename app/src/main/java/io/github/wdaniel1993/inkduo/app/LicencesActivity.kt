package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.os.Bundle
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.ScrollView
import io.github.wdaniel1993.inkduo.R

/** The licences of everything shipped in the APK, read from res/raw. */
class LicencesActivity : InkActivity() {

    private data class Entry(val title: Int, val raw: Int)

    private val entries = listOf(
        Entry(R.string.licence_inkduo_title, R.raw.licence_inkduo),
        Entry(R.string.licence_outfit_title, R.raw.licence_outfit),
        Entry(R.string.licence_onyx_title, R.raw.licence_onyx),
        Entry(R.string.licence_hiddenapi_title, R.raw.licence_hiddenapi),
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                Design.dp(this@LicencesActivity, Design.MARGIN_DP), Design.dp(this@LicencesActivity, Design.MARGIN_DP),
                Design.dp(this@LicencesActivity, Design.MARGIN_DP), Design.dp(this@LicencesActivity, Design.GAP_DP),
            )
        }
        column.addView(
            Design.header(this, getString(R.string.title_licences), onBack = { finish() }, onHelp = null),
            LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = Design.dp(this@LicencesActivity, Design.GAP_DP / 2) },
        )
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(this).apply { isVerticalScrollBarEnabled = false }
        scroll.addView(content, android.widget.FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        column.addView(scroll, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))

        for (entry in entries) {
            val title = Design.text(this, 27f, 700).apply { text = getString(entry.title) }
            content.addView(title, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                topMargin = Design.dp(this@LicencesActivity, Design.GAP_DP)
            })
            val body = Design.text(this, 21f, 500).apply {
                text = readRaw(entry.raw)
                setPadding(0, Design.dp(this@LicencesActivity, 10), 0, 0)
            }
            content.addView(body, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }
        content.addView(android.view.View(this), LinearLayout.LayoutParams(MATCH_PARENT, Design.dp(this, Design.GAP_DP)))

        setContentView(column)
        insetScreen(column)
    }

    private fun readRaw(id: Int): String =
        resources.openRawResource(id).bufferedReader().use { it.readText() }
}
