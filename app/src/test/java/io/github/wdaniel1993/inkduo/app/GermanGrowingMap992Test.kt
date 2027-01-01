package io.github.wdaniel1993.inkduo.app

import io.github.wdaniel1993.inkduo.R
import org.junit.Assert.assertEquals
import org.junit.Test
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@Config(sdk = [29], qualifiers = "de-rDE-w992dp-h1323dp-300dpi")
class GermanGrowingMap992Test : GrowingMapScreensTest() {
    override val outDir: File get() = File("build/screens").apply { mkdirs() }
    override val prefix: String get() = "de-992-growingmap-"

    /** The qualifier really is German, so the shots filed as de-992- show German text. */
    @Test
    fun germanGrowingMap992IsGerman() {
        val app = RuntimeEnvironment.getApplication()
        assertEquals("de", app.resources.configuration.locales[0].language)
        assertEquals("Wachsende Karte", app.getString(R.string.title_growingmap))
        val c = Robolectric.buildActivity(GrowingMapActivity::class.java).setup()
        val a = c.get()
        assertEquals("Wachsende Karte", a.getString(R.string.title_growingmap))
        c.pause().stop().destroy()
    }
}
