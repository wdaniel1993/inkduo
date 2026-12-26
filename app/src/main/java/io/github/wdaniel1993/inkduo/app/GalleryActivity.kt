package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast
import io.github.wdaniel1993.inkduo.R
import io.github.wdaniel1993.inkduo.core.data.GalleryPicture
import io.github.wdaniel1993.inkduo.core.data.Store
import java.text.DateFormat
import java.util.Date

/** The in-app gallery: every finished picture, newest first; tap to view and export as PNG. */
class GalleryActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = Store(this)
        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        column.addView(Design.header(this, getString(R.string.gallery_title), onBack = { finish() }, onHelp = null))

        val pictures = store.loadGallery().sortedByDescending { it.createdAt }
        if (pictures.isEmpty()) {
            column.addView(Design.text(this, 27f, 500).apply { text = getString(R.string.gallery_empty); setPadding(Design.dp(this@GalleryActivity, 12), Design.dp(this@GalleryActivity, 24), 0, 0) })
        }
        val format = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
        for (picture in pictures) {
            val when_ = format.format(Date(picture.createdAt))
            val label = getString(R.string.gallery_entry, picture.title, when_)
            val button = Ui.button(this, label) {
                startActivity(
                    Intent(this, PictureActivity::class.java).putExtra(PictureActivity.EXTRA_ID, picture.id),
                )
            }
            column.addView(button, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                setMargins(Ui.dp(this@GalleryActivity, 14), Ui.dp(this@GalleryActivity, 4), Ui.dp(this@GalleryActivity, 14), Ui.dp(this@GalleryActivity, 4))
            })
        }
        val scroll = ScrollView(this).apply { addView(column) }
        setContentView(scroll)
        insetScreen(scroll)
    }
}

/** One picture full screen, with the PNG export and Android share. */
class PictureActivity : Activity() {

    private lateinit var picture: GalleryPicture

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getLongExtra(EXTRA_ID, -1L)
        val found = Store(this).loadGallery().firstOrNull { it.id == id }
        if (found == null) {
            finish()
            return
        }
        picture = found

        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        column.addView(Design.header(this, picture.title, onBack = { finish() }, onHelp = null))

        val view = PictureView(this).apply { this.picture = picture }
        column.addView(view, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))

        val share = Ui.button(this, getString(R.string.button_share)) {
            val uri = PngExport.save(this, picture)
            if (uri != null) PngExport.share(this, uri)
            else Toast.makeText(this, R.string.share_failed, Toast.LENGTH_SHORT).show()
        }
        column.addView(share, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        setContentView(column)
        insetScreen(column)
    }

    companion object {
        const val EXTRA_ID = "pictureId"
    }
}
