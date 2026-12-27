package io.github.wdaniel1993.inkduo.app

import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The same German screens at a 750 dp wide tablet: the longer German texts must fit there too. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "de-rDE-w750dp-h1000dp-300dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GermanScreens750Test : GermanScreensTest()
