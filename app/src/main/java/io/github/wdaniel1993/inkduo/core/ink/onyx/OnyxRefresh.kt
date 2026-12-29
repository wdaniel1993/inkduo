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

    /**
     * Fast partial refresh; [region] in view pixels. An explicit null means the whole view; a
     * region that lies outside the view refreshes nothing rather than widening to the full view.
     */
    fun partial(view: View, region: Rect?) {
        if (region == null) {
            call("GU") { EpdController.refreshScreen(view, UpdateMode.GU) }
            return
        }
        val r = clamp(view, region) ?: return
        call("GU region") { EpdController.refreshScreenRegion(view, r.left, r.top, r.right, r.bottom, UpdateMode.GU) }
    }

    /**
     * One fast black-and-white animation frame for the bridge drive: the changed board region
     * only, 4–6 frames per second on the tablet. ANIMATION_MONO is the SDK's mono animation mode;
     * if a device refuses it, fall back to the plain fast DU mode. One clean full refresh follows
     * when the drive ends.
     */
    fun animation(view: View, region: Rect?) {
        val r = clamp(view, region ?: Rect(0, 0, view.width, view.height)) ?: return
        try {
            EpdController.refreshScreenRegion(view, r.left, r.top, r.right, r.bottom, UpdateMode.ANIMATION_MONO)
        } catch (e: RuntimeException) {
            call("DU animation fallback") { EpdController.refreshScreenRegion(view, r.left, r.top, r.right, r.bottom, UpdateMode.DU) }
        } catch (e: LinkageError) {
            call("DU animation fallback") { EpdController.refreshScreenRegion(view, r.left, r.top, r.right, r.bottom, UpdateMode.DU) }
        }
    }

    /** The part of [region] inside the view, or null when nothing of it is on screen. */
    fun clamp(view: View, region: Rect): Rect? {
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
