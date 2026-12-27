package io.github.wdaniel1993.inkduo.app

import io.github.wdaniel1993.inkduo.R
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A language without its own translation (French here) shows the English default strings, not
 * blank or German text: English is the fallback.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "fr-rFR-w992dp-h1323dp-300dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EnglishFallbackTest {

    private val app get() = RuntimeEnvironment.getApplication()

    @Test
    fun aLanguageWithoutTranslationFallsBackToEnglish() {
        assertEquals("English is the fallback", "Settings", app.getString(R.string.title_settings))
        assertEquals("buttons too", "Done", app.getString(R.string.button_done))
        assertEquals("and the player names", "Fox", PlayerNames.name(app, 0))
        assertEquals("refusals", "That cell is taken", Messages.localize(app, "That cell is taken"))
    }
}
