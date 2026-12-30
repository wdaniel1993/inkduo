package io.github.wdaniel1993.inkduo.app

import io.github.wdaniel1993.inkduo.R
import org.junit.Assert.assertEquals
import org.junit.Test
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@Config(sdk = [29], qualifiers = "de-rDE-w992dp-h1323dp-300dpi")
class GermanWhatIsIt992Test : WhatIsItScreensTest() {
    override val outDir: File get() = File("build/screens").apply { mkdirs() }
    override val prefix: String get() = "de-992-whatisit-"
    override val shortPrefix: String get() = "de-992-"
    override val realWidthDp: Float? = null

    /**
     * The qualifier really is German: the screen script compares against getString on both sides,
     * so dropping the de-rDE- qualifier still passed with English shots filed under de-992- (the
     * mix-up this class once had, writing de-992-menu in English).
     */
    @Test
    fun germanWhatIsIt992IsGerman() {
        val app = RuntimeEnvironment.getApplication()
        assertEquals("de", app.resources.configuration.locales[0].language)
        assertEquals("Was ist das?", app.getString(R.string.title_whatisit))
        val c = Robolectric.buildActivity(WhatIsItActivity::class.java).setup()
        val a = c.get()
        assertEquals("Was ist das?", a.getString(R.string.title_whatisit))
        c.pause().stop().destroy()
    }
}
