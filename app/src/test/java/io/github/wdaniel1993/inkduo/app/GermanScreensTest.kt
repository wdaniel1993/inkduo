package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import io.github.wdaniel1993.inkduo.R
import io.github.wdaniel1993.inkduo.core.data.Store
import org.junit.Assert.assertEquals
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
 * German (device language): every screen renders and passes the layout audit in German, so the
 * longer texts fit. The German copy lives in res/values-de; the default res/values stays the
 * English fallback (pinned by EnglishFallbackTest).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "de-rDE-w992dp-h1323dp-300dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
open class GermanScreensTest {

    protected open val app get() = RuntimeEnvironment.getApplication()
    /** Set by the phone runs: the screen's real width in dp (the app is scaled to 600 dp). */
    protected open val realWidthDp: Float? = null
    private val pageWidth get() = app.resources.displayMetrics.widthPixels
    private val pageHeight get() = app.resources.displayMetrics.heightPixels

    @Before
    fun clean() {
        app.getSharedPreferences("inkduo", Context.MODE_PRIVATE).edit().clear().commit()
        Store(app).clearGallery()
        for (game in listOf("ticTacToe", "dotsAndBoxes-6", "dotsAndBoxes-4", "paperSoccer", "sim", "ultimate",
            "squiggle", "foldedMonster", "twoHalves", "blindPortrait", "oneLineEach", "bridgeBuilders2")) Store(app).clearSession(game)
    }

    @Test
    fun theDeviceLanguageIsGermanAndThePlayerDefaultsAreGerman() {
        assertEquals("Settings in German", "Einstellungen", app.getString(R.string.title_settings))
        assertEquals("default player name", "Fuchs", PlayerNames.name(app, 0))
        assertEquals("default player name", "Eule", PlayerNames.name(app, 1))
        assertEquals("instructions name the players", "Dran:\nzeichne ein X", app.getString(R.string.your_turn_ttt, app.getString(R.string.how_ttt_x)))
        assertEquals(
            "a rule refusal is shown in German",
            "Das Feld ist schon belegt",
            Messages.localize(app, "That cell is taken"),
        )
        assertEquals("an unknown message falls through", "something else", Messages.localize(app, "something else"))
        assertEquals("a near line is named in German", "Zu nah an einer anderen Linie", Messages.localize(app, "Too close to another line"))
        assertEquals("a near dot is named in German", "Zu nah an einem Punkt", Messages.localize(app, "Too close to a dot"))
        assertEquals("a near self is named in German", "Die Linie kommt sich selbst zu nah", Messages.localize(app, "The line is too close to itself"))
    }

    @Test
    fun everyScreenFitsInGerman() {
        val failures = ArrayList<String>()
        fun check(name: String, cls: Class<out Activity>, intent: Intent = Intent()) {
            val before = failures.size
            shot(name, cls, intent) { issue -> failures.add("$name: $issue") }
            if (failures.size == before) Unit
        }
        check("menu", MenuActivity::class.java)
        check("settings", SettingsActivity::class.java)
        check("rules-list", RulesListActivity::class.java)
        check("licences", LicencesActivity::class.java)
        check("gallery", GalleryActivity::class.java)
        for (game in MenuActivity.all) {
            check("rule-${game.id}", RulesActivity::class.java, Intent().putExtra(RulesActivity.EXTRA_GAME, game.id))
        }
        for (cls in listOf(
            TicTacToeActivity::class.java,
            DotsAndBoxesActivity::class.java,
            PaperSoccerActivity::class.java,
            SimActivity::class.java,
            UltimateActivity::class.java,
            RacetrackActivity::class.java,
            SquiggleActivity::class.java,
            MonsterActivity::class.java,
            TwoHalvesActivity::class.java,
            BlindPortraitActivity::class.java,
            OneLineEachActivity::class.java,
            BridgeActivity::class.java,
        )) {
            check(cls.simpleName, cls)
        }
        assertTrue("German screens must fit:\n" + failures.joinToString("\n"), failures.isEmpty())
    }

    private fun <T : Activity> shot(name: String, cls: Class<T>, intent: Intent = Intent(), onIssue: (String) -> Unit = {}) {
        intent.setClass(app, cls)
        val c = Robolectric.buildActivity(cls, intent).setup()
        try {
            val activity = c.get()
            // One frame so layout, cards and the status line are real.
            val decor = activity.window.decorView
            decor.measure(
                View.MeasureSpec.makeMeasureSpec(pageWidth, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(pageHeight, View.MeasureSpec.EXACTLY),
            )
            decor.layout(0, 0, pageWidth, pageHeight)
            decor.draw(Canvas(Bitmap.createBitmap(pageWidth, pageHeight, Bitmap.Config.ARGB_8888)))
            shadowOf(Looper.getMainLooper()).idle()
            LayoutAudit.check("de:$name", decor, realWidthDp).forEach(onIssue)
            c.pause().stop()
        } finally {
            runCatching { c.destroy() }
            shadowOf(Looper.getMainLooper()).idle()
        }
    }
}
