package io.github.wdaniel1993.inkduo

import android.app.Application
import android.os.Build
import android.util.Log
import com.onyx.android.sdk.rx.RxBaseAction
import com.onyx.android.sdk.utils.ResManager
import org.lsposed.hiddenapibypass.HiddenApiBypass

class InkduoApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // The Onyx SDK bridge goes through hidden firmware APIs; exempt only the vendor namespaces.
        if (Build.VERSION.SDK_INT >= 30) {
            HiddenApiBypass.addHiddenApiExemptions(
                "Landroid/onyx/",
                "Lcom/onyx/",
                "Landroid/view/View;->postInvalidateWithUpdateMode",
                "Landroid/view/View;->invalidateWithUpdateMode",
            )
        }
        try {
            ResManager.init(this)
            RxBaseAction.init(this)
        } catch (e: RuntimeException) {
            Log.e(TAG, "BOOX init failed; the Android input fallback stays available", e)
        } catch (e: LinkageError) {
            Log.e(TAG, "BOOX init failed; the Android input fallback stays available", e)
        }
    }

    private companion object {
        const val TAG = "inkduo"
    }
}
