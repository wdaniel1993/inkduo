package io.github.wdaniel1993.inkduo.app

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import android.provider.MediaStore
import android.util.Log
import io.github.wdaniel1993.inkduo.R
import io.github.wdaniel1993.inkduo.core.data.GalleryPicture
import java.io.IOException
import kotlin.math.roundToInt

/** Draws a stored picture into any rectangle: on a page, in the gallery, or into a PNG. */
object PictureRenderer {

    /** Renders [picture] scaled into the rectangle (left, top, width, height). */
    fun draw(
        canvas: Canvas, picture: GalleryPicture,
        left: Float, top: Float, width: Float, height: Float, density: Float,
        typeface: android.graphics.Typeface? = null,
    ) {
        if (picture.width <= 0f || picture.height <= 0f) return
        canvas.save()
        canvas.translate(left, top)
        canvas.scale(width / picture.width, height / picture.height)
        if (picture.labels.isNotEmpty()) drawCaptions(canvas, picture, typeface)
        val palette = InkPalette(density)
        for (layer in picture.layers) palette.draw(canvas, layer)
        if (picture.notes.isNotEmpty()) drawNotes(canvas, picture, typeface)
        canvas.restore()
    }

    /** The small texts set onto the picture (the Growing Map numbers) in the app font. */
    private fun drawNotes(canvas: Canvas, picture: GalleryPicture, typeface: android.graphics.Typeface? = null) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            this.typeface = typeface ?: android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
        }
        for (note in picture.notes) {
            paint.textSize = (note.size * picture.height).coerceAtLeast(1f)
            canvas.drawText(note.text, note.x, note.y, paint)
        }
    }

    /** Thin lines between the bands and a small caption who made each one. */
    private fun drawCaptions(canvas: Canvas, picture: GalleryPicture, typeface: android.graphics.Typeface? = null) {
        val sep = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(120, 120, 120); style = Paint.Style.STROKE; strokeWidth = 3f
        }
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK; textSize = picture.height * 0.034f
            this.typeface = typeface ?: android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
        }
        val bands = picture.labels.size.coerceAtLeast(1)
        val band = picture.height / bands
        for (i in 1 until bands) {
            val y = band * i
            canvas.drawLine(picture.width * 0.05f, y, picture.width * 0.95f, y, sep)
        }
        for (i in picture.labels.indices) {
            val label = picture.labels[i]
            if (label.isEmpty()) continue
            canvas.drawText(label, picture.width * 0.06f, band * i + band * 0.125f, text)
        }
    }

    /** Fits the picture inside a box keeping its aspect ratio: (x, y, width, height). */
    fun fit(picture: GalleryPicture, boxLeft: Float, boxTop: Float, boxWidth: Float, boxHeight: Float): FloatArray {
        if (picture.width <= 0f || picture.height <= 0f) return floatArrayOf(boxLeft, boxTop, 0f, 0f)
        val scale = minOf(boxWidth / picture.width, boxHeight / picture.height)
        val width = picture.width * scale
        val height = picture.height * scale
        return floatArrayOf(
            boxLeft + (boxWidth - width) / 2f,
            boxTop + (boxHeight - height) / 2f,
            width,
            height,
        )
    }
}

/** PNG export: saves into Pictures/Inkduo through MediaStore, which needs no permission (API 29+). */
object PngExport {

    private const val TAG = "inkduo"
    private const val WIDTH = 1400
    private const val RENDER_DENSITY = 2f

    /** Renders the picture to a PNG in Pictures/Inkduo; null when the picture or the write fails. */
    fun save(context: Context, picture: GalleryPicture): Uri? {
        if (!(picture.width > 0f && picture.height > 0f)) return null
        val (width, height) = pngSize(picture)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val resolver = context.contentResolver
        var uri: Uri? = null
        try {
            val canvas = Canvas(bitmap)
            canvas.drawColor(Color.WHITE)
            PictureRenderer.draw(canvas, picture, 0f, 0f, width.toFloat(), height.toFloat(), RENDER_DENSITY, Design.typeface(context, 600))
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "inkduo-${picture.id}.png")
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Inkduo")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
            val out = resolver.openOutputStream(uri) ?: throw IOException("MediaStore gave no output stream")
            out.use { stream -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream) }
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            return uri
        } catch (e: IOException) {
            Log.w(TAG, "PNG export failed", e)
        } catch (e: RuntimeException) {
            Log.w(TAG, "PNG export failed", e)
        } finally {
            bitmap.recycle()
        }
        // Only reached on failure: remove the pending row so no broken image is left behind.
        uri?.let { runCatching { resolver.delete(it, null, null) } }
        return null
    }

    fun share(context: Context, uri: Uri) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, context.getString(R.string.share_picture)))
    }

    /** An 8 x 10 board at 1400 px wide is 1750 px tall; anything far beyond that is corrupt data. */
    private const val MAX_HEIGHT = 6000

    /**
     * The PNG's pixel size: 1400 px wide, the picture's own shape kept. A picture so tall that
     * 1400 px wide would pass [MAX_HEIGHT] narrows instead of being squashed — the renderer scales
     * x and y independently, so a clamped height alone would distort it.
     */
    fun pngSize(picture: GalleryPicture): Pair<Int, Int> {
        val ratio = picture.height / picture.width
        var width = WIDTH
        var height = (width * ratio).roundToInt().coerceAtLeast(1)
        if (height > MAX_HEIGHT) {
            height = MAX_HEIGHT
            width = ((MAX_HEIGHT / ratio).roundToInt()).coerceIn(1, WIDTH)
        }
        return width to height
    }
}
