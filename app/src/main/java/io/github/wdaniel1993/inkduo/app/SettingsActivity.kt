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
class SettingsActivity : Activity() {

    private val fields = ArrayList<EditText>()
    private lateinit var backupStatus: TextView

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

    /** Reads the picked backup file, refusing anything larger than the cap (no huge file can freeze the app). */
    private fun readBackupText(uri: android.net.Uri): String? = runCatching {
        contentResolver.openInputStream(uri)?.use { input ->
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                out.write(buf, 0, n)
                if (out.size() > MAX_BACKUP_BYTES) return null
            }
            out.toString("UTF-8")
        }
    }.getOrNull()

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
                val store = Store(this)
                val text = Backup.encode(store.loadGallery())
                val written = runCatching {
                    val out = contentResolver.openOutputStream(uri) ?: error("no output stream")
                    out.use { it.write(text.toByteArray(Charsets.UTF_8)) }
                    true
                }.getOrDefault(false)
                val exported = store.loadGallery().size
                showBackupStatus(
                    if (written) resources.getQuantityString(R.plurals.backup_exported, exported, exported)
                    else getString(R.string.backup_failed),
                )
            }
            REQUEST_IMPORT -> {
                val text = readBackupText(uri)
                val pictures = text?.let { Backup.decode(it) }
                if (pictures == null) {
                    showBackupStatus(getString(R.string.backup_invalid))
                    return
                }
                if (pictures.isEmpty()) {
                    showBackupStatus(getString(R.string.backup_empty))
                    return
                }
                val store = Store(this)
                val before = store.loadGallery().size
                val added = store.importPictures(pictures)
                showBackupStatus(
                    if (added > 0) resources.getQuantityString(R.plurals.backup_imported, added, added)
                    else resources.getQuantityString(R.plurals.backup_imported_none, before, before),
                )
            }
        }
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
        /** Backups above this size are refused as invalid rather than read into memory. */
        const val MAX_BACKUP_BYTES = 16 * 1024 * 1024

        const val TAG_PREFIX = "settingsName"
        const val VERSION_TAG = "settingsVersion"
        const val SWITCH_PREFIX = "settingsSwitch:"
        const val REPORT_COPIED_TAG = "settingsReportCopied"
        const val BACKUP_STATUS_TAG = "settingsBackupStatus"
        const val REQUEST_EXPORT = 4101
        const val REQUEST_IMPORT = 4102
    }
}
