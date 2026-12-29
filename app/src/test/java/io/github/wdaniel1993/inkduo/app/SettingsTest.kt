package io.github.wdaniel1993.inkduo.app

import io.github.wdaniel1993.inkduo.R
import android.app.Activity
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Build
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import io.github.wdaniel1993.inkduo.core.data.GalleryPicture
import io.github.wdaniel1993.inkduo.core.data.Store
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The Settings page: opened from the menu, player names saved and used everywhere, long names
 * kept to one line, all rules again, version and licences.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w992dp-h1323dp-300dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SettingsTest {

    private val app get() = RuntimeEnvironment.getApplication()

    @Before
    fun clean() {
        app.getSharedPreferences("inkduo", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun theMenuHasASettingsButton() {
        val c = Robolectric.buildActivity(MenuActivity::class.java).setup()
        try {
            frame(c.get())
            val button = tagged(c.get().window.decorView, MenuActivity.SETTINGS_TAG)
            assertNotNull("the menu shows a Settings button", button)
            button!!.performClick()
            idle()
            val started = shadowOf(app).nextStartedActivity
            assertEquals("the button opens Settings", SettingsActivity::class.java.name, started.component?.className)
            c.pause().stop()
        } finally {
            runCatching { c.destroy() }
            idle()
        }
    }

    @Test
    fun settingsShowsTheVersionAndSavesNamesWithADefaultAndACap() {
        val c = Robolectric.buildActivity(SettingsActivity::class.java).setup()
        try {
            val activity = c.get()
            frame(activity)
            val decor = activity.window.decorView
            val version = tagged(decor, SettingsActivity.VERSION_TAG) as? TextView
            assertNotNull("the version line is shown", version)
            val versionText = version!!.text.toString()
            val commit = AppVersion.shortCommit(io.github.wdaniel1993.inkduo.BuildInfo.COMMIT)
            val versionName = io.github.wdaniel1993.inkduo.BuildInfo.VERSION_NAME
            if (AppVersion.isTestBuild(app)) {
                // A debug build is a test build: it names the commit and the version it belongs to.
                assertTrue("a test build names its commit: $versionText", versionText.startsWith("Test build $commit"))
                assertTrue("and the version it belongs to: $versionText", versionText.contains("version $versionName"))
            } else {
                assertEquals("a release names version and commit", "Version $versionName ($commit)", versionText)
            }
            assertEquals("Fox by default", "Fox", PlayerNames.name(app, 0))
            assertEquals("Owl by default", "Owl", PlayerNames.name(app, 1))

            val first = tagged(decor, SettingsActivity.TAG_PREFIX + 0) as EditText
            val second = tagged(decor, SettingsActivity.TAG_PREFIX + 1) as EditText
            first.setText("Alexandria-Maria") // 16 characters: the filter keeps 14
            second.setText("Bo")
            clickButton(activity, app.getString(R.string.settings_save_names))
            idle()
            assertEquals("names are capped at 14 characters", "Alexandria-Mar", PlayerNames.name(app, 0))
            assertEquals("the second name is saved", "Bo", PlayerNames.name(app, 1))
            assertTrue("the page confirms the save", hasText(activity, app.getString(R.string.settings_names_saved)))
            assertEquals("the field shows the trimmed name", "Alexandria-Mar", first.text.toString())

            // A blank name goes back to the default.
            first.setText("   ")
            clickButton(activity, app.getString(R.string.settings_save_names))
            idle()
            assertEquals("a blank field restores Fox", "Fox", PlayerNames.name(app, 0))
            c.pause().stop()
        } finally {
            runCatching { c.destroy() }
            idle()
        }
    }

    @Test
    fun aLongNameStaysOnOneLineInThePlayerCardAndAppearsInTheTexts() {
        PlayerNames.set(app, 0, "Maximilian-Ale")
        PlayerNames.set(app, 1, "O")
        // The texts name the players through placeholders, never by replacing "Fox" / "Owl".
        assertTrue("the rule text uses the new names", app.getString(R.string.rules_squiggle, "Maximilian-Ale", "O").startsWith("Maximilian-Ale draws one continuous squiggle"))
        assertEquals("static labels too", "Draw O", app.getString(R.string.how_portrait_owl, "O"))
        assertEquals("and the reveal captions", "Maximilian-Ale, drawn by O", app.getString(R.string.portrait_reveal_fox, "Maximilian-Ale", "O"))
        assertEquals(
            "a name that contains a default name is not mangled",
            "Owlbert is X, Bo is O. Three in a row wins.",
            app.getString(R.string.rules_tictactoe, "Owlbert", "Bo").substringAfter("finish the mark. "),
        )

        // The card: a narrow card must not grow a second line.
        val card = PlayerCardView(app)
        card.bind(0, true, "Your turn: draw an X", null)
        card.measure(
            View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.AT_MOST),
        )
        card.layout(0, 0, 400, card.measuredHeight)
        val nameView = textViews(card).firstOrNull { it.text.toString() == "Maximilian-Ale" }
        assertNotNull("the card shows the new name", nameView)
        assertEquals("one line only", 1, nameView!!.maxLines)
        assertEquals("ellipsised, not wrapped", android.text.TextUtils.TruncateAt.END, nameView.ellipsize)
        assertTrue("the name keeps its single line inside the card", nameView.lineCount <= 1)
        assertTrue("the card is no taller than the design card", card.measuredHeight <= Design.dp(app, 140))
    }

    @Test
    fun theInstructionLineAllowsTwoLinesAndIsNeverShortened() {
        val card = PlayerCardView(app)
        card.bind(0, true, app.getString(R.string.your_turn, "Choose any board"), null)
        // The card's real width in a duel: (992 dp - 2 * 48 dp margin - 24 dp gap) / 2, 132 dp high.
        val widthPx = ((992 - 2 * Design.MARGIN_DP - Design.GAP_DP) / 2f * app.resources.displayMetrics.density).toInt()
        val heightPx = Design.dp(app, 132)
        card.measure(View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.AT_MOST))
        card.layout(0, 0, widthPx, card.measuredHeight)
        val line = textViews(card).firstOrNull { it.text.toString() == "Your turn: Choose any board" }
        assertNotNull("the instruction is on the card", line)
        assertEquals("it may use two lines", 2, line!!.maxLines)
        assertTrue("it is not ellipsised", line.ellipsize == null)
        val layout = line.layout
        assertNotNull("the line is laid out", layout)
        assertTrue("it uses at most two lines", line.lineCount <= 2)
        assertEquals("the whole instruction is shown", line.text.length, layout!!.getLineEnd(line.lineCount - 1))
        for (i in 0 until line.lineCount) {
            assertEquals("no line is shortened", 0, layout.getEllipsisCount(i))
        }
        assertTrue("the card still fits its 132 dp height", card.measuredHeight <= heightPx)
    }

    @Test
    fun theRuleCardShowsTheSavedNameInItsText() {
        PlayerNames.set(app, 0, "Ada")
        val c = Robolectric.buildActivity(RulesActivity::class.java, android.content.Intent(app, RulesActivity::class.java).putExtra(RulesActivity.EXTRA_GAME, "squiggle")).setup()
        try {
            frame(c.get())
            assertTrue("the rule text says Ada", hasText(c.get(), "Ada draws one continuous squiggle"))
            assertTrue("not the default name", !hasText(c.get(), "Fox draws"))
            c.pause().stop()
        } finally {
            runCatching { c.destroy() }
            idle()
        }
    }

    @Test
    fun showAllRulesListsEveryGameAndOpensItsRuleCard() {
        val c = Robolectric.buildActivity(RulesListActivity::class.java).setup()
        try {
            val activity = c.get()
            frame(activity)
            for (game in MenuActivity.all) {
                assertNotNull("a row for ${game.id}", tagged(activity.window.decorView, RulesListActivity.TAG_PREFIX + game.id))
            }
            val row = tagged(activity.window.decorView, RulesListActivity.TAG_PREFIX + "sim")!!
            row.performClick()
            idle()
            val started = shadowOf(app).nextStartedActivity
            assertEquals(RulesActivity::class.java.name, started.component?.className)
            assertEquals("sim", started.getStringExtra(RulesActivity.EXTRA_GAME))
            c.pause().stop()
        } finally {
            runCatching { c.destroy() }
            idle()
        }
    }

    @Test
    fun theDrawingSwitchesShowTheDeviceDefaultsAndEveryFlipIsSavedAtOnce() {
        // Robolectric has no pen: finger drawing on, tidy lines on, scribble to erase off.
        assertTrue("tidy lines default on", Settings.tidyLines(app))
        assertTrue("finger drawing defaults on without a pen", Settings.fingerDrawing(app))
        assertFalse("scribble to erase defaults off", Settings.scribbleToErase(app))

        val c = Robolectric.buildActivity(SettingsActivity::class.java).setup()
        try {
            val activity = c.get()
            frame(activity)
            val decor = activity.window.decorView
            fun toggleSwitch(key: String) = tagged(decor, SettingsActivity.SWITCH_PREFIX + key) as InkSwitch
            val tidy = toggleSwitch(Settings.KEY_TIDY_LINES)
            val finger = toggleSwitch(Settings.KEY_FINGER_DRAWING)
            val scribble = toggleSwitch(Settings.KEY_SCRIBBLE_ERASE)
            assertTrue("the tidy switch starts on", tidy.isChecked)
            assertTrue("the finger switch starts on without a pen", finger.isChecked)
            assertFalse("the scribble switch starts off", scribble.isChecked)
            for (label in listOf("Tidy lines in duels", "Finger drawing", "Scribble to erase")) {
                assertTrue("the row is labelled '$label'", hasText(activity, label))
            }

            tidy.performClick(); idle()
            finger.performClick(); idle()
            scribble.performClick(); idle()
            val prefs = app.getSharedPreferences("inkduo", Context.MODE_PRIVATE)
            assertFalse("tidy lines saved off", Settings.tidyLines(app))
            assertFalse("finger drawing saved off", Settings.fingerDrawing(app))
            assertTrue("scribble to erase saved on", Settings.scribbleToErase(app))
            assertFalse(prefs.getBoolean(Settings.KEY_TIDY_LINES, true))
            assertFalse(prefs.getBoolean(Settings.KEY_FINGER_DRAWING, true))
            assertTrue(prefs.getBoolean(Settings.KEY_SCRIBBLE_ERASE, false))
            c.pause().stop()
        } finally {
            runCatching { c.destroy() }
            idle()
        }
        // Reopening shows the saved choice, not the device default.
        val c2 = Robolectric.buildActivity(SettingsActivity::class.java).setup()
        try {
            val decor = c2.get().window.decorView
            frame(c2.get())
            assertFalse((tagged(decor, SettingsActivity.SWITCH_PREFIX + Settings.KEY_TIDY_LINES) as InkSwitch).isChecked)
            assertFalse((tagged(decor, SettingsActivity.SWITCH_PREFIX + Settings.KEY_FINGER_DRAWING) as InkSwitch).isChecked)
            assertTrue((tagged(decor, SettingsActivity.SWITCH_PREFIX + Settings.KEY_SCRIBBLE_ERASE) as InkSwitch).isChecked)
            c2.pause().stop()
        } finally {
            runCatching { c2.destroy() }
            idle()
        }
    }

    @Test
    fun theFingerSwitchDefaultsOffOnceAPenWasUsed() {
        Settings.rememberPen(app)
        assertFalse("a remembered pen turns the finger default off", Settings.fingerDrawing(app))
        val c = Robolectric.buildActivity(SettingsActivity::class.java).setup()
        try {
            frame(c.get())
            val finger = tagged(c.get().window.decorView, SettingsActivity.SWITCH_PREFIX + Settings.KEY_FINGER_DRAWING) as InkSwitch
            assertFalse("the switch shows the pen default", finger.isChecked)
            // Turning it on is the player's choice and sticks.
            finger.performClick(); idle()
            assertTrue(Settings.fingerDrawing(app))
            c.pause().stop()
        } finally {
            runCatching { c.destroy() }
            idle()
        }
    }

    @Test
    fun theProblemReportCopiesVersionDeviceAndAndroidWithNoPersonalData() {
        PlayerNames.set(app, 0, "Zaphod-Bee")
        PlayerNames.set(app, 1, "Trillian")
        Store(app).clearGallery()
        Store(app).addPicture(GalleryPicture(9001L, "squiggle", "Private Monster Cat", 1_766_700_000_000L, 800f, 800f, emptyList()))
        try {
            val c = Robolectric.buildActivity(SettingsActivity::class.java).setup()
            try {
                val activity = c.get()
                frame(activity)
                clickButton(activity, app.getString(R.string.settings_problem_report))
                idle()
                val clipboard = app.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val text = clipboard.primaryClip?.getItemAt(0)?.text?.toString()
                assertNotNull("the report is on the clipboard", text)
                assertTrue("names the app and version: $text", text!!.startsWith("inkduo "))
                assertTrue("carries the build number", text.contains("(build "))
                assertTrue(
                    "carries the commit the APK was built from",
                    text.contains("commit ${AppVersion.shortCommit(io.github.wdaniel1993.inkduo.BuildInfo.COMMIT)}"),
                )
                assertTrue("carries the package", text.contains("Package: " + app.packageName))
                assertTrue("carries the device model", text.contains("Device: ") && text.contains(Build.MODEL))
                assertTrue(
                    "carries the Android version and SDK",
                    text.contains("Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})"),
                )
                assertTrue("says whether a pen was found", text.contains("Pen: "))
                assertTrue("no player name on it", !text.contains("Zaphod-Bee") && !text.contains("Trillian"))
                assertTrue("no saved picture title on it", !text.contains("Private Monster Cat"))
                assertTrue(
                    "the page confirms the copy",
                    tagged(activity.window.decorView, SettingsActivity.REPORT_COPIED_TAG)?.visibility == View.VISIBLE,
                )
                c.pause().stop()
            } finally {
                runCatching { c.destroy() }
                idle()
            }
        } finally {
            Store(app).clearGallery()
        }
    }

    @Test
    fun theLicencesPageListsEveryShippedLicence() {
        val c = Robolectric.buildActivity(LicencesActivity::class.java).setup()
        try {
            val activity = c.get()
            frame(activity)
            for (expected in listOf("Apache License", "SIL Open Font License", "BSD 3-Clause", "Onyx Pen SDK", "hiddenapibypass")) {
                assertTrue("licences mention $expected", hasText(activity, expected))
            }
            c.pause().stop()
        } finally {
            runCatching { c.destroy() }
            idle()
        }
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

    private fun hasText(activity: Activity, text: String): Boolean =
        textViews(activity.window.decorView).any { it.text.toString().contains(text) }

    private fun clickButton(activity: Activity, label: String) {
        val button = textViews(activity.window.decorView).filterIsInstance<Button>().firstOrNull { it.text.toString() == label }
        assertNotNull("button '$label'", button)
        button!!.performClick()
    }
}
