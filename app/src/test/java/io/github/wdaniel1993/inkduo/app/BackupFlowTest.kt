package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import io.github.wdaniel1993.inkduo.R
import io.github.wdaniel1993.inkduo.core.data.Backup
import io.github.wdaniel1993.inkduo.core.data.GalleryPicture
import io.github.wdaniel1993.inkduo.core.data.Store
import io.github.wdaniel1993.inkduo.core.game.DrawnStroke
import io.github.wdaniel1993.inkduo.core.game.InkStyle
import io.github.wdaniel1993.inkduo.core.ink.InkPoint
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Backup through Settings: Export writes all pictures with titles through the system file
 * picker (ACTION_CREATE_DOCUMENT), Import reads a picked file back (ACTION_OPEN_DOCUMENT),
 * importing the same file twice adds no duplicates, and a foreign file is refused.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w992dp-h1323dp-300dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BackupFlowTest {

    private val app get() = RuntimeEnvironment.getApplication()

    @Before
    fun clean() {
        app.getSharedPreferences("inkduo", android.content.Context.MODE_PRIVATE).edit().clear().commit()
        Store(app).clearGallery()
    }

    private fun picture(id: Long, title: String): GalleryPicture = GalleryPicture(
        id = id,
        game = "squiggle",
        title = title,
        createdAt = 1_766_700_000_000L + id,
        width = 800f,
        height = 600f,
        layers = listOf(
            DrawnStroke(InkStyle.SOLID, Stroke(listOf(InkPoint(10f, 20f, 1f), InkPoint(31f, 44f, 1f)))),
        ),
    )

    @Test
    fun exportThenImportRestoresThePicturesAndImportingTwiceMakesNoDuplicates() {
        Store(app).addPicture(picture(11L, "Cat in a Teacup"))
        Store(app).addPicture(picture(12L, "Folded Wizard"))
        val file = File(app.filesDir, "inkduo-backup-flow-test.json")
        file.delete()
        val c = Robolectric.buildActivity(SettingsActivity::class.java).setup()
        try {
            val activity = c.get()
            activity.backupWork = { it.run() } // run the backup inline for this flow test
            frame(activity)
            clickButton(activity, app.getString(R.string.backup_export))
            idle()
            val exportIntent = shadowOf(activity).nextStartedActivityForResult?.intent
            assertNotNull("Export opens the system save dialog", exportIntent)
            assertEquals(Intent.ACTION_CREATE_DOCUMENT, exportIntent!!.action)
            assertEquals("application/json", exportIntent.type)
            assertTrue(
                "the suggested file name is an inkduo pictures backup",
                exportIntent.getStringExtra(Intent.EXTRA_TITLE)!!.startsWith("inkduo-pictures-"),
            )
            shadowOf(activity).receiveResult(exportIntent, Activity.RESULT_OK, Intent().setData(Uri.fromFile(file)))
            idle()
            assertTrue("the backup file was written", file.exists())
            val back = Backup.decode(file.readText())
            assertNotNull("the file is an inkduo backup", back)
            assertEquals("both pictures are in the file", 2, back!!.size)
            assertEquals(setOf("Cat in a Teacup", "Folded Wizard"), back.map { it.title }.toSet())
            assertTrue("the page confirms the export", statusText(activity).contains("Backup saved: 2 pictures."))

            // An empty gallery: Import brings both pictures back with their titles.
            Store(app).clearGallery()
            clickButton(activity, app.getString(R.string.backup_import))
            idle()
            val importIntent = shadowOf(activity).nextStartedActivityForResult?.intent
            assertNotNull("Import opens the system picker", importIntent)
            assertEquals(Intent.ACTION_OPEN_DOCUMENT, importIntent!!.action)
            shadowOf(activity).receiveResult(importIntent, Activity.RESULT_OK, Intent().setData(Uri.fromFile(file)))
            idle()
            val restored = Store(app).loadGallery()
            assertEquals("both pictures are back", 2, restored.size)
            assertEquals(setOf("Cat in a Teacup", "Folded Wizard"), restored.map { it.title }.toSet())
            assertEquals("the ink is back too", 2, restored[0].layers[0].stroke.points.size)
            assertTrue("the page reports the import", statusText(activity).contains("Imported 2 new pictures."))

            // Importing the same file again: no duplicates.
            clickButton(activity, app.getString(R.string.backup_import))
            idle()
            val again = shadowOf(activity).nextStartedActivityForResult!!.intent
            shadowOf(activity).receiveResult(again, Activity.RESULT_OK, Intent().setData(Uri.fromFile(file)))
            idle()
            assertEquals("no duplicates from a second import", 2, Store(app).loadGallery().size)
            assertTrue(
                "the page says nothing new",
                statusText(activity).contains("Nothing new: all 2 pictures are already in the gallery."),
            )

            // A file that is not a backup: refused, the gallery is untouched.
            val junk = File(app.filesDir, "not-a-backup.json").apply { writeText("hello there") }
            clickButton(activity, app.getString(R.string.backup_import))
            idle()
            val junkIntent = shadowOf(activity).nextStartedActivityForResult!!.intent
            shadowOf(activity).receiveResult(junkIntent, Activity.RESULT_OK, Intent().setData(Uri.fromFile(junk)))
            idle()
            assertEquals("the gallery is untouched by a foreign file", 2, Store(app).loadGallery().size)
            assertTrue("the page says it is not a backup", statusText(activity).contains("not an inkduo backup"))
            c.pause().stop()
        } finally {
            runCatching { c.destroy() }
            file.delete()
            idle()
            Store(app).clearGallery()
        }
    }

    @Test
    fun exportWithAnEmptyGallerySaysThereIsNothingToExport() {
        val c = Robolectric.buildActivity(SettingsActivity::class.java).setup()
        try {
            val activity = c.get()
            frame(activity)
            clickButton(activity, app.getString(R.string.backup_export))
            idle()
            assertNull("no file dialog when there is nothing to export", shadowOf(activity).nextStartedActivityForResult)
            assertTrue(
                "the page says nothing to export yet",
                statusText(activity).contains("Nothing to export yet"),
            )
            c.pause().stop()
        } finally {
            runCatching { c.destroy() }
            idle()
        }
    }

    // ---------- helpers ----------

    private fun statusText(activity: Activity): String {
        fun walk(v: View): View? {
            if (v.tag == SettingsActivity.BACKUP_STATUS_TAG) return v
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))?.let { return it }
            return null
        }
        return (walk(activity.window.decorView) as? TextView)?.text?.toString() ?: ""
    }

    private fun frame(activity: Activity) {
        val metrics = app.resources.displayMetrics
        val w = metrics.widthPixels
        val h = metrics.heightPixels
        val root = activity.window.decorView
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        root.layout(0, 0, w, h)
        root.draw(Canvas(Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)))
        idle()
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private fun clickButton(activity: Activity, label: String) {
        fun walk(v: View): Button? {
            if (v is Button && (v.text.toString() == label || v.contentDescription?.toString() == label)) return v
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))?.let { return it }
            return null
        }
        val button = walk(activity.window.decorView)
        assertNotNull("button '$label'", button)
        button!!.performClick()
        idle()
    }

    @Test
    fun theBackupRunsOffTheMainThreadAndShowsWorkingUntilItIsDone() {
        Store(app).addPicture(picture(21L, "Slow Cat"))
        val file = File(app.filesDir, "inkduo-backup-async-test.json")
        file.delete()
        val c = Robolectric.buildActivity(SettingsActivity::class.java).setup()
        try {
            val activity = c.get()
            val queued = ArrayList<Runnable>()
            activity.backupWork = { r -> queued.add(r) } // hold the background work back
            frame(activity)
            clickButton(activity, app.getString(R.string.backup_export))
            idle()
            val exportIntent = shadowOf(activity).nextStartedActivityForResult!!.intent
            // The dialog result comes back: the main thread only shows "Working…" and returns.
            shadowOf(activity).receiveResult(exportIntent, Activity.RESULT_OK, Intent().setData(Uri.fromFile(file)))
            idle()
            assertFalse("nothing is written on the main thread", file.exists())
            assertTrue("the page says it is working", statusText(activity).contains("Working"))
            assertEquals("one piece of background work was queued", 1, queued.size)
            // Now the background work runs and posts the result back.
            queued.removeAt(0).run()
            idle()
            assertTrue("the file is written off the main thread", file.exists())
            assertTrue("and the page then confirms it", statusText(activity).contains("Backup saved: 1 picture."))
            c.pause().stop()
        } finally {
            runCatching { c.destroy() }
            file.delete()
        }
    }
}
