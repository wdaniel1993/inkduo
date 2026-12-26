package io.github.wdaniel1993.inkduo.core.ink.onyx

import android.graphics.Rect
import android.util.Log
import android.view.View
import com.onyx.android.sdk.api.device.epd.EpdController
import com.onyx.android.sdk.api.device.epd.UpdateMode

/**
 * The two panel refreshes the app uses (spec section 7). A full GC refresh clears ghosting but
 * takes long, so it is kept for the moments the spec names (game start, game end, handover,
 * reveal, and about every 15 moves); every other update is a fast 16-level partial (GU) refresh
 * of the changed region only. Both must run after the app has drawn its own frame.
 */
object OnyxRefresh {

    /** Whole-screen clean refresh: slow, no ghosting. */
    fun full(view: View) {
        call("GC") { EpdController.refreshScreen(view, UpdateMode.GC) }
    }

    /** Fast partial refresh; [region] in view pixels, null refreshes the whole view. */
    fun partial(view: View, region: Rect?) {
        val r = region?.let { clamp(view, it) }
        call(if (r == null) "GU" else "GU region") {
            if (r == null) {
                EpdController.refreshScreen(view, UpdateMode.GU)
            } else {
                EpdController.refreshScreenRegion(view, r.left, r.top, r.right, r.bottom, UpdateMode.GU)
            }
        }
    }

    /** The part of [region] inside the view; null when nothing of it is on screen. */
    private fun clamp(view: View, region: Rect): Rect? {
        val left = region.left.coerceIn(0, view.width)
        val top = region.top.coerceIn(0, view.height)
        val right = region.right.coerceIn(0, view.width)
        val bottom = region.bottom.coerceIn(0, view.height)
        return if (right > left && bottom > top) Rect(left, top, right, bottom) else null
    }

    private inline fun call(what: String, block: () -> Unit) {
        try {
            block()
        } catch (e: RuntimeException) {
            Log.w(TAG, "$what refresh failed", e)
        } catch (e: LinkageError) {
            Log.w(TAG, "$what refresh failed", e)
        }
    }

    private const val TAG = "inkduo"
}
