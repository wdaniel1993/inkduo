package io.github.wdaniel1993.inkduo.app

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import android.provider.MediaStore
import io.github.wdaniel1993.inkduo.R
import io.github.wdaniel1993.inkduo.core.data.GalleryPicture

/** Draws a stored picture into any rectangle: on a page, in the gallery, or into a PNG. */
object PictureRenderer {

    /** Renders [picture] scaled into the rectangle (left, top, width, height). */
    fun draw(
        canvas: Canvas, picture: GalleryPicture,
        left: Float, top: Float, width: Float, height: Float, density: Float,
    ) {
        if (picture.width <= 0f || picture.height <= 0f) return
        canvas.save()
        canvas.translate(left, top)
        canvas.scale(width / picture.width, height / picture.height)
        val palette = InkPalette(density)
        for (layer in picture.layers) palette.draw(canvas, layer)
        canvas.restore()
    }

    /** Fits the picture inside a box keeping its aspect ratio; returns (x, y, width, height). */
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

    private const val WIDTH = 1400
    private const val RENDER_DENSITY = 2f

    fun save(context: Context, picture: GalleryPicture): Uri {
        val width = WIDTH
        val height = maxOf(1, (width * picture.height / picture.width).toInt())
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        PictureRenderer.draw(canvas, picture, 0f, 0f, width.toFloat(), height.toFloat(), RENDER_DENSITY)

        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "inkduo-${picture.id}.png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Inkduo")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: error("MediaStore did not accept the image")
        resolver.openOutputStream(uri)?.use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, out) }
            ?: error("MediaStore gave no output stream")
        values.clear()
        values.put(MediaStore.Images.Media.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        bitmap.recycle()
        return uri
    }

    fun share(context: Context, uri: Uri) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, context.getString(R.string.share_picture)))
    }
}
