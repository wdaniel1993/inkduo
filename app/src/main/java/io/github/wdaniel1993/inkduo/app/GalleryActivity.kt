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
import io.github.wdaniel1993.inkduo.core.data.GrowingMapRules
import io.github.wdaniel1993.inkduo.core.data.Store
import java.text.DateFormat
import java.util.Date

/** The in-app gallery: every finished picture, newest first; tap to view and export as PNG. */
class GalleryActivity : InkActivity() {

    private lateinit var root: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                Design.dp(this@GalleryActivity, Design.MARGIN_DP), Design.dp(this@GalleryActivity, Design.MARGIN_DP),
                Design.dp(this@GalleryActivity, Design.MARGIN_DP), Design.dp(this@GalleryActivity, Design.MARGIN_DP),
            )
        }
        setContentView(root)
        insetScreen(root)
    }

    override fun onResume() {
        super.onResume()
        // Rebuilt every time: Rename and Delete on the Picture page must show here at once.
        fillGallery()
    }

    private fun fillGallery() {
        val store = Store(this)
        root.removeAllViews()
        root.addView(
            Design.header(this, getString(R.string.gallery_title), onBack = { finish() }, onHelp = null),
            LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT),
        )
        val pictures = store.loadGallery().sortedByDescending { it.createdAt }
        if (pictures.isEmpty()) {
            root.addView(
                Design.text(this, 27f, 500).apply {
                    text = getString(R.string.gallery_empty)
                    setPadding(Design.dp(this@GalleryActivity, 12), Design.dp(this@GalleryActivity, 24), 0, 0)
                },
                LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT),
            )
        } else {
            // Two columns of thumbnails, each with the picture's title and date underneath.
            val grid = android.widget.GridLayout(this).apply {
                columnCount = 2
                rowCount = (pictures.size + 1) / 2
            }
            val format = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
            val gap = Design.dp(this, Design.GAP_DP) / 2
            for ((index, picture) in pictures.withIndex()) {
                val card = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    background = Design.rounded(this@GalleryActivity)
                    setPadding(Design.dp(this@GalleryActivity, 12), Design.dp(this@GalleryActivity, 12), Design.dp(this@GalleryActivity, 12), Design.dp(this@GalleryActivity, 12))
                    isClickable = true
                    setOnClickListener {
                        startActivity(Intent(this@GalleryActivity, PictureActivity::class.java).putExtra(PictureActivity.EXTRA_ID, picture.id))
                    }
                }
                val thumb = PictureView(this).apply { this.picture = picture }
                card.addView(thumb, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
                card.addView(FitLabel(this, 26f, 600).apply { text = picture.title })
                card.addView(Design.text(this, 21f, 500).apply { text = format.format(Date(picture.createdAt)) })
                val params = android.widget.GridLayout.LayoutParams(
                    android.widget.GridLayout.spec(index / 2, 1f),
                    android.widget.GridLayout.spec(index % 2, 1f),
                )
                params.setMargins(gap, gap, gap, gap)
                params.width = 0
                params.height = 0
                grid.addView(card, params)
            }
            // Always two columns: an empty cell keeps a single picture at half width.
            if (pictures.size % 2 == 1) {
                val filler = android.view.View(this)
                val params = android.widget.GridLayout.LayoutParams(
                    android.widget.GridLayout.spec(pictures.size / 2, 1f),
                    android.widget.GridLayout.spec(1, 1f),
                )
                params.setMargins(gap, gap, gap, gap)
                params.width = 0
                params.height = 0
                grid.addView(filler, params)
            }
            root.addView(grid, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f).apply { topMargin = Design.dp(this@GalleryActivity, Design.GAP_DP / 2) })
        }
    }
}

/** One picture full screen, with the PNG export and Android share. */
class PictureActivity : InkActivity() {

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

        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                Design.dp(this@PictureActivity, Design.MARGIN_DP), Design.dp(this@PictureActivity, Design.MARGIN_DP),
                Design.dp(this@PictureActivity, Design.MARGIN_DP), Design.dp(this@PictureActivity, Design.MARGIN_DP),
            )
        }
        val header = Design.header(this, picture.title, onBack = { finish() }, onHelp = null)
        column.addView(header)

        // `found` (a local) — inside apply, a bare `picture` would be the view's own null property.
        // A Growing Map fills the page width, its rumours read large below the map; the page scrolls.
        val view = PictureView(this).apply {
            this.picture = found
            fillWidth = found.map != null
        }
        if (found.map != null) {
            val scroll = android.widget.ScrollView(this).apply {
                addView(view, android.view.ViewGroup.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            }
            column.addView(scroll, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        } else {
            column.addView(view, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        }

        val share = Ui.button(this, getString(R.string.button_share)) {
            val uri = PngExport.save(this, picture)
            if (uri != null) PngExport.share(this, uri)
            else Toast.makeText(this, R.string.share_failed, Toast.LENGTH_SHORT).show()
        }
        val rename = Ui.button(this, getString(R.string.button_rename)) {
            val input = Design.dialogField(this).apply {
                setText(picture.title)
                setSelection(text.length)
            }
            GameDialogs.alert(
                null,
                android.app.AlertDialog.Builder(this).setTitle(R.string.picture_rename_prompt).setView(Design.wrapDialogField(this, input)),
                positive = R.string.button_rename,
                onPositive = {
                    val title = input.text.toString().trim().ifBlank { picture.title }
                    Store(this).renamePicture(picture.id, title)
                    picture = picture.copy(title = title)
                    (header.getChildAt(1) as? android.widget.TextView)?.text = title
                },
                negative = R.string.button_cancel,
            )
        }
        val delete = Ui.button(this, getString(R.string.button_delete)) {
            GameDialogs.alert(
                null,
                android.app.AlertDialog.Builder(this).setMessage(R.string.picture_delete_confirm),
                positive = R.string.button_delete,
                onPositive = {
                    Store(this).deletePicture(picture.id)
                    finish()
                },
                negative = R.string.button_cancel,
            )
        }
        // On a narrow screen three buttons share the row: the German "Umbenennen" only stays on
        // one line at 21 sp with the tighter 8 dp side padding (like the four-button tool rows).
        if (resources.displayMetrics.widthPixels / resources.displayMetrics.density < InkActivity.NARROW_WIDTH_DP) {
            for (b in listOf(share, rename, delete)) {
                val side = Design.dp(this, 8)
                b.setPadding(side, 0, side, 0)
            }
        }
        // A map from the gallery can keep growing while it has room for more places.
        val map = picture.map
        if (picture.game == GrowingMapActivity.GAME_ID && map != null && map.places.size < GrowingMapRules.MAX_PLACES) {
            val grow = Ui.primaryButton(this, getString(R.string.button_keep_growing)) {
                startActivity(
                    Intent(this, GrowingMapActivity::class.java).putExtra(GrowingMapActivity.EXTRA_GROW_ID, picture.id),
                )
                finish()
            }
            column.addView(
                grow,
                LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = Design.dp(this@PictureActivity, Design.GAP_DP) },
            )
        }
        column.addView(
            Ui.buttonRow(this, 120, share, rename, delete),
            LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = Design.dp(this@PictureActivity, Design.GAP_DP) },
        )
        setContentView(column)
        insetScreen(column)
    }

    companion object {
        const val EXTRA_ID = "pictureId"
    }
}
