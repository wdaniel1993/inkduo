package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.text.InputFilter
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import io.github.wdaniel1993.inkduo.R

/**
 * Settings: names for the two players (Fox and Owl stay the default), show all rules again, the
 * version number and the licences. The names are stored by [PlayerNames] and read everywhere.
 */
class SettingsActivity : Activity() {

    private val fields = ArrayList<EditText>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                Design.dp(this@SettingsActivity, Design.MARGIN_DP), Design.dp(this@SettingsActivity, Design.MARGIN_DP),
                Design.dp(this@SettingsActivity, Design.MARGIN_DP), Design.dp(this@SettingsActivity, Design.GAP_DP),
            )
        }
        column.addView(
            Design.header(this, getString(R.string.title_settings), onBack = { finish() }, onHelp = null),
            LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = Design.dp(this@SettingsActivity, Design.GAP_DP / 2) },
        )

        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(this).apply { isVerticalScrollBarEnabled = false }
        scroll.addView(content, android.widget.FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        column.addView(scroll, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))

        // --- Player names --------------------------------------------------------------------
        content.addView(section(getString(R.string.settings_names)))
        content.addView(hint(getString(R.string.settings_names_hint)))
        for (player in 0..1) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val token = ImageView(this).apply { setImageResource(if (player == 0) R.drawable.token_fox else R.drawable.token_owl) }
            row.addView(token, LinearLayout.LayoutParams(Design.dp(this, 68), Design.dp(this, 68)))
            val field = EditText(this).apply {
                setText(PlayerNames.name(this@SettingsActivity, player))
                hint = PlayerNames.defaultName(this@SettingsActivity, player)
                textSize = 31f
                typeface = Design.typeface(this@SettingsActivity, 600)
                setTextColor(Design.INK)
                setHintTextColor(Design.INK)
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                filters = arrayOf(InputFilter.LengthFilter(PlayerNames.MAX_LEN))
                isSingleLine = true
                ellipsize = TextUtils.TruncateAt.END
                background = Design.rounded(this@SettingsActivity, fill = Design.PAPER, stroke = Design.INK, radiusDp = 20)
                setPadding(
                    Design.dp(this@SettingsActivity, 20), Design.dp(this@SettingsActivity, 14),
                    Design.dp(this@SettingsActivity, 20), Design.dp(this@SettingsActivity, 14),
                )
                contentDescription = getString(if (player == 0) R.string.player_a else R.string.player_b)
                tag = TAG_PREFIX + player
            }
            fields.add(field)
            row.addView(
                field,
                LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginStart = Design.dp(this@SettingsActivity, Design.GAP_DP) },
            )
            content.addView(row, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = Design.dp(this@SettingsActivity, Design.GAP_DP / 2) })
        }
        val saved = Design.text(this, 23f, 600).apply {
            text = getString(R.string.settings_names_saved)
            visibility = View.GONE
            setPadding(0, Design.dp(this@SettingsActivity, 12), 0, 0)
        }
        content.addView(saved, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        val save = Ui.primaryButton(this, getString(R.string.settings_save_names)) {
            for (player in 0..1) {
                PlayerNames.set(this, player, fields[player].text.toString())
                fields[player].setText(PlayerNames.name(this, player))
            }
            saved.visibility = View.VISIBLE
        }
        content.addView(save, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = Design.dp(this@SettingsActivity, Design.GAP_DP) })

        // --- Rules ----------------------------------------------------------------------------
        content.addView(section(getString(R.string.settings_rules)), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = Design.dp(this@SettingsActivity, Design.GAP_DP * 2) })
        val rules = Ui.button(this, getString(R.string.settings_show_all_rules)) {
            startActivity(Intent(this, RulesListActivity::class.java))
        }
        content.addView(rules, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = Design.dp(this@SettingsActivity, Design.GAP_DP / 2) })

        // --- About ----------------------------------------------------------------------------
        content.addView(section(getString(R.string.settings_about)), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = Design.dp(this@SettingsActivity, Design.GAP_DP * 2) })
        val version = Design.text(this, 27f, 600).apply {
            text = versionLine()
            tag = VERSION_TAG
            setPadding(0, Design.dp(this@SettingsActivity, 12), 0, Design.dp(this@SettingsActivity, 12))
        }
        content.addView(version, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        val licences = Ui.button(this, getString(R.string.title_licences)) {
            startActivity(Intent(this, LicencesActivity::class.java))
        }
        content.addView(licences, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = Design.dp(this@SettingsActivity, Design.GAP_DP / 2) })
        content.addView(
            hint(getString(R.string.settings_offline)),
            LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = Design.dp(this@SettingsActivity, Design.GAP_DP) },
        )
        content.addView(android.view.View(this), LinearLayout.LayoutParams(MATCH_PARENT, Design.dp(this, Design.GAP_DP)))

        setContentView(column)
        insetScreen(column)
    }

    private fun section(title: String): TextView = Design.text(this, 23f, 600).apply {
        text = title
        setPadding(0, 0, 0, Design.dp(this@SettingsActivity, 6))
    }

    private fun hint(text: String): TextView = Design.text(this, 23f, 500).apply {
        this.text = text
        setPadding(0, Design.dp(this@SettingsActivity, 6), 0, 0)
    }

    private fun versionLine(): String {
        val info = packageManager.getPackageInfo(packageName, 0)
        return getString(R.string.settings_version, info.versionName ?: "?", info.longVersionCode)
    }

    companion object {
        const val TAG_PREFIX = "settingsName"
        const val VERSION_TAG = "settingsVersion"
    }
}
