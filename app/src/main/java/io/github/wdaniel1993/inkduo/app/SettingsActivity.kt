package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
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
import android.widget.Switch
import android.widget.TextView
import io.github.wdaniel1993.inkduo.R
import io.github.wdaniel1993.inkduo.core.data.Backup
import io.github.wdaniel1993.inkduo.core.data.Store

/**
 * Settings: names for the two players (Fox and Owl stay the default), show all rules again, the
 * version number and the licences. The names are stored by [PlayerNames] and read everywhere.
 */
class SettingsActivity : InkActivity() {

    /** Runs the backup work off the main thread; tests replace it with a synchronous or gated runner. */
    internal var backupWork: (Runnable) -> Unit = { work -> Thread(work, "inkduo-backup").start() }

    private val fields = ArrayList<EditText>()
    private lateinit var backupStatus: TextView

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        // Only names the player typed are kept through the recreate; an untouched field keeps
        // following the default name (so Fox becomes Fuchs when switching to German).
        if (fields.size == 2) {
            for (player in 0..1) {
                val typed = fields[player].text.toString()
                if (typed != PlayerNames.name(this, player)) outState.putString(DRAFT_NAMES + player, typed)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val drafts = listOf(savedInstanceState?.getString(DRAFT_NAMES + 0), savedInstanceState?.getString(DRAFT_NAMES + 1))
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
                setText(drafts?.getOrNull(player) ?: PlayerNames.name(this@SettingsActivity, player))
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
                val typed = fields[player].text.toString().trim().take(PlayerNames.MAX_LEN)
                // An unchanged default (Fox / Fuchs) stays the default: nothing is stored as an
                // own name, so it follows the language.
                val keepAsDefault = typed.isEmpty() || typed == PlayerNames.defaultName(this, player)
                PlayerNames.set(this, player, if (keepAsDefault) "" else typed)
                fields[player].setText(PlayerNames.name(this, player))
            }
            saved.visibility = View.VISIBLE
        }
        content.addView(save, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = Design.dp(this@SettingsActivity, Design.GAP_DP) })

        // --- Language (System / English / Deutsch) ---------------------------------------------
        content.addView(section(getString(R.string.settings_language)), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = Design.dp(this@SettingsActivity, Design.GAP_DP) })
        val languageRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; isBaselineAligned = false; gravity = Gravity.CENTER_VERTICAL }
        val built = ArrayList<Pair<Button, String>>()
        listOf(
            Settings.LANGUAGE_SYSTEM to R.string.language_system,
            Settings.LANGUAGE_ENGLISH to R.string.language_english,
            Settings.LANGUAGE_GERMAN to R.string.language_deutsch,
        ).forEachIndexed { index, (value, labelRes) ->
            val pill = Ui.button(this, getString(labelRes)) { chooseLanguage(value) }.apply { tag = LANGUAGE_TAG_PREFIX + value }
            languageRow.addView(pill, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply {
                if (index > 0) marginStart = Design.dp(this@SettingsActivity, Design.GAP_DP)
            })
            languageViews.add(pill)
            built.add(pill to value)
        }
        languageChoices = built
        paintLanguageRow()
        content.addView(languageRow, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = Design.dp(this@SettingsActivity, Design.GAP_DP / 2) })

        // --- Drawing ---------------------------------------------------------------------------
        content.addView(section(getString(R.string.settings_drawing)), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = Design.dp(this@SettingsActivity, Design.GAP_DP) })
        content.addView(
            switchRow(
                Settings.KEY_TIDY_LINES,
                getString(R.string.settings_tidy_lines),
                getString(R.string.settings_tidy_lines_hint),
                Settings.tidyLines(this),
            ) { on -> Settings.setTidyLines(this, on) },
        )
        content.addView(
            switchRow(
                Settings.KEY_FINGER_DRAWING,
                getString(R.string.settings_finger_drawing),
                getString(R.string.settings_finger_drawing_hint),
                Settings.fingerDrawing(this),
            ) { on -> Settings.setFingerDrawing(this, on) },
        )
        content.addView(
            switchRow(
                Settings.KEY_SCRIBBLE_ERASE,
                getString(R.string.settings_scribble_erase),
                getString(R.string.settings_scribble_erase_hint),
                Settings.scribbleToErase(this),
            ) { on -> Settings.setScribbleToErase(this, on) },
        )

        // --- Rules ----------------------------------------------------------------------------
        content.addView(section(getString(R.string.settings_rules)), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = Design.dp(this@SettingsActivity, Design.GAP_DP) })
        val rules = Ui.button(this, getString(R.string.settings_show_all_rules)) {
            startActivity(Intent(this, RulesListActivity::class.java))
        }
        content.addView(rules, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = Design.dp(this@SettingsActivity, Design.GAP_DP / 2) })

        // --- Backup ---------------------------------------------------------------------------
        content.addView(section(getString(R.string.settings_backup)), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = Design.dp(this@SettingsActivity, Design.GAP_DP) })
        val exportButton = Ui.button(this, getString(R.string.backup_export)) { exportPictures() }
        val importButton = Ui.button(this, getString(R.string.backup_import)) { importPictures() }
        content.addView(
            Ui.buttonRow(this, Ui.CONTROL_DP, exportButton, importButton),
            LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = Design.dp(this@SettingsActivity, Design.GAP_DP / 2) },
        )
        backupStatus = Design.text(this, 23f, 600).apply {
            visibility = View.GONE
            tag = BACKUP_STATUS_TAG
            setPadding(0, Design.dp(this@SettingsActivity, 8), 0, 0)
        }
        content.addView(backupStatus, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        content.addView(
            hint(getString(R.string.settings_backup_hint)),
            LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = Design.dp(this@SettingsActivity, Design.GAP_DP / 2) },
        )

        // --- About ----------------------------------------------------------------------------
        content.addView(section(getString(R.string.settings_about)), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = Design.dp(this@SettingsActivity, Design.GAP_DP) })
        val version = Design.text(this, 27f, 600).apply {
            text = versionLine()
            tag = VERSION_TAG
            setPadding(0, Design.dp(this@SettingsActivity, 12), 0, Design.dp(this@SettingsActivity, 12))
        }
        content.addView(version, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        val copied = Design.text(this, 23f, 600).apply {
            visibility = View.GONE
            tag = REPORT_COPIED_TAG
            setPadding(0, Design.dp(this@SettingsActivity, 8), 0, 0)
        }
        content.addView(copied, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        val report = Ui.button(this, getString(R.string.settings_problem_report)) {
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText(getString(R.string.settings_problem_report_clip), ProblemReport.text(this)))
            copied.text = getString(R.string.settings_problem_report_copied)
            copied.visibility = View.VISIBLE
        }
        content.addView(report, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = Design.dp(this@SettingsActivity, Design.GAP_DP / 2) })
        content.addView(
            hint(getString(R.string.settings_problem_report_hint)),
            LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = Design.dp(this@SettingsActivity, Design.GAP_DP / 2) },
        )
        val licences = Ui.button(this, getString(R.string.title_licences)) {
            startActivity(Intent(this, LicencesActivity::class.java))
        }
        content.addView(licences, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = Design.dp(this@SettingsActivity, Design.GAP_DP) })
        content.addView(
            hint(getString(R.string.settings_offline)),
            LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = Design.dp(this@SettingsActivity, Design.GAP_DP) },
        )
        content.addView(android.view.View(this), LinearLayout.LayoutParams(MATCH_PARENT, Design.dp(this, Design.GAP_DP)))

        setContentView(column)
        insetScreen(column)
    }

    /** A labelled switch: the setting applies as soon as it is flipped (no Save button). */
    private var languageChoices: List<Pair<Button, String>>? = null
    private val languageViews = ArrayList<Button>()

    private fun paintLanguageRow() {
        val current = Settings.language(this)
        for ((pill, value) in languageChoices.orEmpty()) {
            val active = value == current
            pill.background = Design.rounded(this, fill = if (active) Design.INK else Design.PAPER, radiusDp = 32)
            pill.setTextColor(if (active) Design.PAPER else Design.INK)
        }
    }

    private fun chooseLanguage(value: String) {
        if (Settings.language(this) == value) return
        Settings.setLanguage(this, value)
        recreate()
    }

    private fun switchRow(key: String, title: String, hint: String, initial: Boolean, onChange: (Boolean) -> Unit): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        column.addView(Design.text(this@SettingsActivity, 27f, 600).apply { text = title })
        column.addView(
            Design.text(this@SettingsActivity, 21f, 500).apply {
                text = hint
                setPadding(0, Design.dp(this@SettingsActivity, 4), 0, 0)
            },
        )
        row.addView(column, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        val toggle = InkSwitch(this).apply {
            isChecked = initial
            tag = SWITCH_PREFIX + key
            contentDescription = title
            setOnCheckedChangeListener { on -> onChange(on) }
        }
        row.addView(
            toggle,
            LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { marginStart = Design.dp(this@SettingsActivity, Design.GAP_DP) },
        )
        row.setOnClickListener { toggle.isChecked = !toggle.isChecked }
        return row
    }

    private fun section(title: String): TextView = Design.text(this, 23f, 600).apply {
        text = title
        setPadding(0, 0, 0, Design.dp(this@SettingsActivity, 6))
    }

    private fun hint(text: String): TextView = Design.text(this, 23f, 500).apply {
        this.text = text
        setPadding(0, Design.dp(this@SettingsActivity, 6), 0, 0)
    }

    /** Export through the system file picker (no storage permission): the user picks the file. */
    private fun exportPictures() {
        val count = Store(this).loadGallery().size
        if (count == 0) {
            showBackupStatus(getString(R.string.backup_nothing_to_export))
            return
        }
        val name = getString(R.string.backup_file_name) + "-" +
            java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date()) + ".json"
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType("application/json")
            .putExtra(Intent.EXTRA_TITLE, name)
        startActivityForResult(intent, REQUEST_EXPORT)
    }

    /** Import through the system file picker: any file type so a .json saved as text is pickable too. */
    private fun importPictures() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType("*/*")
        startActivityForResult(intent, REQUEST_IMPORT)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        when (requestCode) {
            REQUEST_EXPORT -> {
                val gallery = Store(this).loadGallery()
                showBackupStatus(getString(R.string.backup_working))
                backupWork {
                    val written = runCatching {
                        val out = contentResolver.openOutputStream(uri) ?: error("no output stream")
                        out.use { Backup.write(gallery, it.bufferedWriter(Charsets.UTF_8)) }
                        true
                    }.getOrDefault(false)
                    runOnUiThread {
                        showBackupStatus(
                            if (written) resources.getQuantityString(R.plurals.backup_exported, gallery.size, gallery.size)
                            else getString(R.string.backup_failed),
                        )
                    }
                }
            }
            REQUEST_IMPORT -> {
                showBackupStatus(getString(R.string.backup_working))
                backupWork {
                    val result = runCatching {
                        val pictures = contentResolver.openInputStream(uri)?.use { Backup.read(it.bufferedReader(Charsets.UTF_8)) }
                        if (pictures == null) {
                            ImportOutcome.Message(R.string.backup_invalid)
                        } else if (pictures.isEmpty()) {
                            ImportOutcome.Message(R.string.backup_empty)
                        } else {
                            val before = Store(this).loadGallery().size
                            val added = Store(this).importPictures(pictures)
                            if (added > 0) ImportOutcome.Added(added)
                            else ImportOutcome.NothingNew(before)
                        }
                    }.getOrElse { e ->
                        if (e is Backup.TooBigException) ImportOutcome.Message(R.string.backup_too_big) else ImportOutcome.Message(R.string.backup_invalid)
                    }
                    runOnUiThread {
                        when (result) {
                            is ImportOutcome.Message -> showBackupStatus(getString(result.id))
                            is ImportOutcome.Added -> showBackupStatus(resources.getQuantityString(R.plurals.backup_imported, result.count, result.count))
                            is ImportOutcome.NothingNew -> showBackupStatus(resources.getQuantityString(R.plurals.backup_imported_none, result.count, result.count))
                        }
                    }
                }
            }
        }
    }

    private sealed class ImportOutcome {
        class Message(val id: Int) : ImportOutcome()
        class Added(val count: Int) : ImportOutcome()
        class NothingNew(val count: Int) : ImportOutcome()
    }

    private fun showBackupStatus(message: String) {
        backupStatus.text = message
        backupStatus.visibility = View.VISIBLE
    }

    private fun versionLine(): String {
        val info = packageManager.getPackageInfo(packageName, 0)
        return getString(R.string.settings_version, info.versionName ?: "?", info.longVersionCode)
    }

    companion object {
        private const val DRAFT_NAMES = "settingsDraftNames"
        const val LANGUAGE_TAG_PREFIX = "lang_"



        const val TAG_PREFIX = "settingsName"
        const val VERSION_TAG = "settingsVersion"
        const val SWITCH_PREFIX = "settingsSwitch:"
        const val REPORT_COPIED_TAG = "settingsReportCopied"
        const val BACKUP_STATUS_TAG = "settingsBackupStatus"
        const val REQUEST_EXPORT = 4101
        const val REQUEST_IMPORT = 4102
    }
}
