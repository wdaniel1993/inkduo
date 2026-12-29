package io.github.wdaniel1993.inkduo.app

import io.github.wdaniel1993.inkduo.R
import org.junit.Assert.assertEquals
import org.junit.Test
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@Config(sdk = [29], qualifiers = "de-rDE-w992dp-h1323dp-300dpi")
class GermanBridge992Test : GermanBridgeTest() {
    override val outDir: File get() = File("build/screens").apply { mkdirs() }
    override val namePrefix: String get() = "de-992-"

    /**
     * The qualifier really is German: the screen script compares the status against getString on
     * both sides, so dropping the de-rDE- qualifier would still pass with English shots filed here.
     */
    @Test
    fun germanBridge992IsGerman() {
        val app = RuntimeEnvironment.getApplication()
        assertEquals("de", app.resources.configuration.locales[0].language)
        assertEquals("Die Brücke hält!", app.getString(R.string.bridge_holds))
        val c = Robolectric.buildActivity(BridgeActivity::class.java).setup()
        val a = c.get()
        assertEquals("Die Brücke hält!", a.getString(R.string.bridge_holds))
        c.pause().stop().destroy()
    }
}
