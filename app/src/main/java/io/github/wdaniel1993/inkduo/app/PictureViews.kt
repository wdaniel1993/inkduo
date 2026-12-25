package io.github.wdaniel1993.inkduo.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import io.github.wdaniel1993.inkduo.core.data.GalleryPicture

/** One stored picture, fitted and centred. */
class PictureView(context: Context) : View(context) {

    var picture: GalleryPicture? = null

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(Color.WHITE)
        val picture = picture ?: return
        val box = PictureRenderer.fit(picture, 0f, 0f, width.toFloat(), height.toFloat())
        PictureRenderer.draw(canvas, picture, box[0], box[1], box[2], box[3], resources.displayMetrics.density)
    }
}

/** Two finished pictures side by side (Squiggle end, Folded Monster end). */
class PicturePairView(context: Context) : View(context) {

    var pictures: List<GalleryPicture> = emptyList()

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(Color.WHITE)
        if (pictures.isEmpty()) return
        val gap = Ui.dp(context, 12).toFloat()
        val cellWidth = (width - gap * (pictures.size + 1)) / pictures.size
        val density = resources.displayMetrics.density
        pictures.forEachIndexed { index, picture ->
            val box = PictureRenderer.fit(picture, gap + index * (cellWidth + gap), gap, cellWidth, height - gap * 2)
            PictureRenderer.draw(canvas, picture, box[0], box[1], box[2], box[3], density)
        }
    }
}
