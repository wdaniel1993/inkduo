package io.github.wdaniel1993.inkduo.app

import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The German screens at de-rDE-w376dp-h844dp-480dpi: the longer German texts must fit there too. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "de-rDE-w376dp-h844dp-480dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GermanScreens376Test : GermanScreensTest() {
    override val realWidthDp: Float? = 376f
}
