package io.github.wdaniel1993.inkduo.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import io.github.wdaniel1993.inkduo.core.data.GalleryPicture

/**
 * One stored picture, fitted and centred — or, with [fillWidth] (a Growing Map), drawn at the
 * view's full width with its height following the picture's own shape, for a scrolling page.
 */
class PictureView(context: Context) : View(context) {

    var picture: GalleryPicture? = null
    var fillWidth: Boolean = false

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val p = picture
        if (fillWidth && p != null && p.width > 0f && p.height > 0f) {
            val full = MeasureSpec.getSize(widthMeasureSpec)
            val w = full - paddingLeft - paddingRight
            val h = kotlin.math.ceil(w * p.height / p.width).toInt() + paddingTop + paddingBottom
            setMeasuredDimension(full, maxOf(1, h))
        } else {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        }
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(Color.WHITE)
        val picture = picture ?: return
        val box = if (fillWidth) floatArrayOf(0f, 0f, width.toFloat(), height.toFloat())
        else PictureRenderer.fit(picture, 0f, 0f, width.toFloat(), height.toFloat())
        PictureRenderer.draw(canvas, picture, box[0], box[1], box[2], box[3], resources.displayMetrics.density, Design.typeface(context, 600))
    }
}

/** A page-wide sun wash, used behind reveal titles. */
class WashBackdrop(context: Context) : View(context) {
    private val art = Design.Art(context)
    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(Color.WHITE)
        art.wash(canvas, art.sun(0), android.graphics.RectF(width * 0.04f, height * 0.05f, width * 0.96f, height * 0.95f))
    }
}

/** A full-bleed white page with a sun wash behind a big centred title (reveal and win screens). */
class RevealTitleView(context: Context) : View(context) {

    var title: String = ""
    private val art = Design.Art(context)
    private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = Design.INK
        textAlign = android.graphics.Paint.Align.CENTER
        textSize = 56f * resources.displayMetrics.density
        typeface = Design.typeface(context, 700)
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(Color.WHITE)
        val cy = height / 2f
        val dstSec = android.graphics.RectF(width * 0.08f, cy - height * 0.42f, width * 0.92f, cy + height * 0.42f)
        art.wash(canvas, art.sun(0), dstSec)
        val y = cy - (paint.ascent() + paint.descent()) / 2f
        canvas.drawText(title, width / 2f, y, paint)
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
            PictureRenderer.draw(canvas, picture, box[0], box[1], box[2], box[3], density, Design.typeface(context, 600))
        }
    }
}
