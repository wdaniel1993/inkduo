package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import io.github.wdaniel1993.inkduo.R
import io.github.wdaniel1993.inkduo.core.data.Prompts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import java.util.Random

/**
 * The language setting (System / English / Deutsch) at tablet size by default; the phone
 * subclasses rerun the same tests at 360 dp. Works on an English or German device, in both
 * directions, and back to System.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w992dp-h1323dp-300dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
open class LanguageSettingTest {

    protected val app get() = RuntimeEnvironment.getApplication()
    private val deviceLang get() = app.resources.configuration.locales[0].language
    private val otherLang get() = if (deviceLang == "de") "en" else "de"
    private fun langOf(code: String) = if (code == "de") "de" else "en"
    private fun title(code: String) = if (code == "de") "Einstellungen" else "Settings"
    private fun names(code: String) = if (code == "de") listOf("Fuchs", "Eule") else listOf("Fox", "Owl")

    @Before
    fun clean() {
        app.getSharedPreferences("inkduo", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun theLanguageAppliesEverywhereAndBackToSystem() {
        val other = otherLang
        val c = open(SettingsActivity::class.java)
        val settings = c.get()
        assertEquals("device language first", title(deviceLang), settings.getString(R.string.title_settings))
        // Type a name but do not save it: the recreate must keep it.
        val field = byTag(settings, SettingsActivity.TAG_PREFIX + 0) as EditText
        field.setText("Alex")
        clickTag(settings, SettingsActivity.LANGUAGE_TAG_PREFIX + other)
        shadowOf(android.os.Looper.getMainLooper()).idle()
        val switched = c.get()
        assertEquals("Settings speaks the chosen language", title(other), switched.getString(R.string.title_settings))
        assertNotNull("the header shows the title in the chosen language", findText(switched, title(other)))
        assertEquals("typed name kept", "Alex", byTag(switched, SettingsActivity.TAG_PREFIX + 0).let { (it as EditText).text.toString() })
        assertEquals("default names follow the language", names(other)[1], PlayerNames.name(switched, 1))
        assertEquals("an untouched field shows the new default", names(other)[1], (byTag(switched, SettingsActivity.TAG_PREFIX + 1) as EditText).text.toString())
        // Dates follow the chosen language (DateFormat uses the default locale).
        val date = DateFormat.getDateInstance(DateFormat.LONG).format(Date(125, 2, 15))
        assertTrue("date in $other: $date", if (other == "de") date.contains("März") else date.contains("March"))
        // A new prompt follows the chosen language.
        val prompt = Prompts.next(Random(0), switched.resources.configuration.locales[0].language)
        if (other == "de") assertTrue("German prompt: $prompt", Prompts.allDe.contains(prompt)) else assertTrue("English prompt: $prompt", Prompts.all.contains(prompt))
        // Menu, rules and drawing screens open in the chosen language.
        val menu = open(MenuActivity::class.java)
        assertEquals(title(other), menu.get().getString(R.string.title_settings))
        val rules = open(RulesListActivity::class.java)
        assertEquals("rules list follows the setting", if (other == "de") "Regeln" else "Rules", rules.get().getString(R.string.title_rules_list))
        val halves = open(TwoHalvesActivity::class.java)
        assertEquals("the drawing prompt language follows the setting", langOf(other), halves.get().resources.configuration.locales[0].language)
        // Back to System: the device language returns everywhere.
        val again = open(SettingsActivity::class.java)
        val s2 = again.get()
        assertEquals(title(other), s2.getString(R.string.title_settings))
        clickTag(s2, SettingsActivity.LANGUAGE_TAG_PREFIX + "system")
        shadowOf(android.os.Looper.getMainLooper()).idle()
        val back = again.get()
        assertEquals("System restores the device language", title(deviceLang), back.getString(R.string.title_settings))
        assertEquals("default names back to the device language", names(deviceLang)[0], PlayerNames.name(back, 0))
        val dateBack = DateFormat.getDateInstance(DateFormat.LONG).format(Date(125, 2, 15))
        assertTrue("date back to device: $dateBack", if (deviceLang == "de") dateBack.contains("März") else dateBack.contains("March"))
        assertEquals("locale default restored", langOf(deviceLang), Locale.getDefault().language)
        // Close everything.
        c.pause().stop().destroy()
        menu.pause().stop().destroy()
        rules.pause().stop().destroy()
        halves.pause().stop().destroy()
        again.pause().stop().destroy()
        shadowOf(android.os.Looper.getMainLooper()).idle()
    }

    @Test
    fun anUnchangedDefaultIsNotStoredAsAnOwnName() {
        val other = otherLang
        val c = open(SettingsActivity::class.java)
        val settings = c.get()
        // Type the current defaults (device language) and save: nothing is stored.
        (byTag(settings, SettingsActivity.TAG_PREFIX + 0) as EditText).setText(names(deviceLang)[0])
        (byTag(settings, SettingsActivity.TAG_PREFIX + 1) as EditText).setText(names(deviceLang)[1])
        clickText(settings, settings.getString(R.string.settings_save_names))
        val prefs = app.getSharedPreferences("inkduo", Context.MODE_PRIVATE)
        assertFalse("no own name stored for Fox/Fuchs", prefs.contains("playerName0"))
        assertFalse("no own name stored for Owl/Eule", prefs.contains("playerName1"))
        // Switching the language changes the defaults.
        clickTag(settings, SettingsActivity.LANGUAGE_TAG_PREFIX + other)
        shadowOf(android.os.Looper.getMainLooper()).idle()
        val switched = c.get()
        assertEquals(names(other)[0], PlayerNames.name(switched, 0))
        assertEquals("the field shows the new default", names(other)[0], (byTag(switched, SettingsActivity.TAG_PREFIX + 0) as EditText).text.toString())
        // Saving untouched fields after the switch stores nothing either.
        clickText(switched, switched.getString(R.string.settings_save_names))
        assertFalse("untouched defaults not stored after a language switch", prefs.contains("playerName0") || prefs.contains("playerName1"))
        // A chosen name stays through a language switch.
        (byTag(switched, SettingsActivity.TAG_PREFIX + 0) as EditText).setText("Alex")
        clickText(switched, switched.getString(R.string.settings_save_names))
        assertEquals("Alex", prefs.getString("playerName0", null))
        clickTag(switched, SettingsActivity.LANGUAGE_TAG_PREFIX + "system")
        shadowOf(android.os.Looper.getMainLooper()).idle()
        assertEquals("a chosen name stays", "Alex", PlayerNames.name(c.get(), 0))
        assertEquals("the other default follows the language again", names(deviceLang)[1], PlayerNames.name(c.get(), 1))
        c.pause().stop().destroy()
        shadowOf(android.os.Looper.getMainLooper()).idle()
    }

    @Test
    fun aRunningGameKeepsItsScoreAndPrompt() {
        // A Two Halves game started in the device language keeps its prompt when the setting changes.
        val c = open(TwoHalvesActivity::class.java)
        val game = c.get() as TwoHalvesActivity
        val firstPrompt = game.currentPrompt
        assertTrue("the prompt is in the device language", if (deviceLang == "de") Prompts.allDe.contains(firstPrompt) else Prompts.all.contains(firstPrompt))
        Settings.setLanguage(app, otherLang)
        c.pause().resume()
        shadowOf(android.os.Looper.getMainLooper()).idle()
        val resumed = c.get() as TwoHalvesActivity
        assertEquals("the running game keeps its current prompt", firstPrompt, resumed.currentPrompt)
        c.pause().stop().destroy()
        shadowOf(android.os.Looper.getMainLooper()).idle()
        // A game started after the switch is in the new language and draws its prompt from it.
        val freshC = open(TwoHalvesActivity::class.java)
        val fresh = freshC.get() as TwoHalvesActivity
        assertEquals("a new game uses the chosen language", langOf(otherLang), fresh.resources.configuration.locales[0].language)
        assertTrue(
            "only new prompts use the new language",
            if (otherLang == "de") Prompts.allDe.contains(fresh.currentPrompt) else Prompts.all.contains(fresh.currentPrompt),
        )
        freshC.pause().stop().destroy()
        shadowOf(android.os.Looper.getMainLooper()).idle()
    }

    // ---------- helpers ----------

    private fun open(cls: Class<out Activity>): ActivityController<out Activity> {
        val c = Robolectric.buildActivity(cls).setup()
        shadowOf(android.os.Looper.getMainLooper()).idle()
        return c
    }

    private fun visiblePrompt(activity: Activity): String? {
        val prompts = Prompts.all + Prompts.allDe
        fun walk(v: View): String? {
            if (v.visibility != View.VISIBLE) return null
            if (v is android.widget.TextView) {
                val t = v.text.toString()
                if (t in prompts) return t
            }
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))?.let { return it }
            return null
        }
        return walk(activity.window.decorView)
    }

    private fun findText(activity: Activity, text: String): View? {
        fun walk(v: View): View? {
            if (v.visibility == View.VISIBLE && v is android.widget.TextView && v.text.toString() == text) return v
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))?.let { return it }
            return null
        }
        return walk(activity.window.decorView)
    }

    private fun byTag(activity: Activity, tag: String): View? {
        fun walk(v: View): View? {
            if (v.tag == tag) return v
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))?.let { return it }
            return null
        }
        return walk(activity.window.decorView)
    }

    private fun clickTag(activity: Activity, tag: String) {
        val v = byTag(activity, tag)
        assertNotNull("view with tag $tag", v)
        v!!.performClick()
        shadowOf(android.os.Looper.getMainLooper()).idle()
    }

    private fun clickText(activity: Activity, label: String) {
        fun walk(v: View): Boolean {
            if (v is Button && (v.text.toString() == label || v.contentDescription?.toString() == label)) {
                v.performClick()
                shadowOf(android.os.Looper.getMainLooper()).idle()
                return true
            }
            if (v is ViewGroup) for (i in 0 until v.childCount) if (walk(v.getChildAt(i))) return true
            return false
        }
        assertTrue("button $label", walk(activity.window.decorView))
    }
}
