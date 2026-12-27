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
    fun aPhoneInLandscapeIsScaledByItsSmallestWidthNotItsCurrentOne() {
        // 844 x 376 dp at 480 dpi: 2532 x 1128 px. The current width (844 dp) would skip the
        // scaling; the smallest width (376 dp) is what counts.
        val dm = app.resources.displayMetrics
        assertEquals("the test device is a landscape phone", 2532, maxOf(dm.widthPixels, dm.heightPixels))
        assertEquals(1128, minOf(dm.widthPixels, dm.heightPixels))
        val c = Robolectric.buildActivity(MenuActivity::class.java).setup()
        try {
            val activity = c.get()
            val am = activity.resources.displayMetrics
            assertEquals("density scaled by the smallest width: 1128 px / 600 dp", 1.88f, am.density, 0.02f)
            assertEquals("the screen counts as 600 dp on its shortest side", 600f, minOf(am.widthPixels, am.heightPixels) / am.density, 1.5f)
            shadowOf(android.os.Looper.getMainLooper()).idle()
        } finally {
            c.pause().stop().destroy()
        }
    }
}
