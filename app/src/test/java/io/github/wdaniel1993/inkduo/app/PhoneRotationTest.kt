package io.github.wdaniel1993.inkduo.app

import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** A phone turned sideways is still a phone: kept in portrait, and scaled by its smallest width. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w844dp-h376dp-480dpi")
class PhoneRotationTest {

    private val app get() = RuntimeEnvironment.getApplication()

    @Test
    fun everyScreenLocksAPhoneToPortrait() {
        val info = app.packageManager.getPackageInfo(app.packageName, PackageManager.GET_ACTIVITIES)
        val activities = info.activities!!.filter { it.name.startsWith("io.github.wdaniel1993.inkduo") }
        assertTrue("the app has its screens registered (${activities.size})", activities.size >= 17)
        for (a in activities) {
            assertEquals("${a.name} keeps the phone in portrait", ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, a.screenOrientation)
        }
    }

    @Test
    fun aPhoneInLandscapeKeepsTheCentredPortraitPage() {
        // 844 x 376 dp at 480 dpi: 2532 x 1128 px. A window wider than tall lays out the portrait
        // page: 3/4 of the window's height wide (846 px), 600 x 800 dp, centred on paper.
        val dm = app.resources.displayMetrics
        assertEquals("the test device is a landscape phone", 2532, maxOf(dm.widthPixels, dm.heightPixels))
        assertEquals(1128, minOf(dm.widthPixels, dm.heightPixels))
        val c = Robolectric.buildActivity(MenuActivity::class.java).setup()
        try {
            val activity = c.get()
            val am = activity.resources.displayMetrics
            val frame = Math.round(InkActivity.BASE_WIDTH_DP * (1128 / InkActivity.PORTRAIT_HEIGHT_DP.toFloat()))
            assertEquals("the page counts as 600 dp wide", 600f, am.widthPixels / am.density, 1f)
            assertEquals("and 800 dp tall", 800f, am.heightPixels / am.density, 1.5f)
            assertEquals("density follows the page width", frame / 600f, am.density, 0.01f)
            shadowOf(android.os.Looper.getMainLooper()).idle()
        } finally {
            c.pause().stop().destroy()
        }
    }
}
