package io.github.wdaniel1993.inkduo

import android.app.Application
import android.util.Log
import com.onyx.android.sdk.rx.RxBaseAction
import com.onyx.android.sdk.utils.ResManager
import org.lsposed.hiddenapibypass.HiddenApiBypass

class InkduoApp : Application() {
    override fun onCreate() {
        super.onCreate()
        sdkReady = initBooxSdk()
    }

    private fun initBooxSdk(): Boolean = try {
        // The SDK bridge calls hidden firmware methods; exempt only the vendor namespaces.
        // Android 10 (minSdk 29) already enforces hidden-API lists, so there is no version gate.
        HiddenApiBypass.addHiddenApiExemptions(
            "Landroid/onyx/",
            "Lcom/onyx/",
            "Landroid/view/View;->postInvalidateWithUpdateMode",
            "Landroid/view/View;->invalidateWithUpdateMode",
            "Landroid/view/View;->refreshScreen",
        )
        ResManager.init(this)
        RxBaseAction.init(this)
        true
    } catch (e: RuntimeException) {
        Log.e(TAG, "BOOX SDK init failed; the Android input fallback stays available", e)
        false
    } catch (e: LinkageError) {
        Log.e(TAG, "BOOX SDK init failed; the Android input fallback stays available", e)
        false
    }

    companion object {
        const val TAG = "inkduo"

        /** True when the Onyx SDK initialised; the Activity keeps MotionEvent input otherwise. */
        var sdkReady: Boolean = false
            private set
    }
}
