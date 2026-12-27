package io.github.wdaniel1993.inkduo.app

import org.robolectric.annotation.Config

/** The language setting on an English phone at 360 x 800 dp. */
@Config(sdk = [29], qualifiers = "w360dp-h800dp-480dpi")
class LanguageSettingPhoneTest : LanguageSettingTest()
