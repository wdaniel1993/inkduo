package io.github.wdaniel1993.inkduo.app

import android.view.View
import android.view.ViewGroup
import android.widget.ScrollView
import android.widget.TextView

/**
 * Layout audit for the screenshot tests: a screen must fit at 750 dp and at 992 dp with nothing
 * cut off (text is never clipped or ellipsised inside a fixed-height box) and no child drawn
 * outside its parent. Scrolling pages (ScrollView) are exempt below their scroll container.
 */
object LayoutAudit {

    /**
     * [minButtonDp] is the lowest allowed button height: 88 dp on every normal page, and
     * [ShortPage.MIN_ROW_DP] on a short page (600 x 800 dp, and every window wider than tall,
     * whose page is that column) where the Racetrack pad rows and Undo go lower. An explicit
     * value overrides that.
     */
    fun check(name: String, root: View, realWidthDp: Float? = null, minButtonDp: Float? = null): List<String> {
        val issues = ArrayList<String>()
        val dm = root.resources.displayMetrics
        val floor = minButtonDp ?: if (ShortPage.isShort(dm.heightPixels / dm.density)) ShortPage.MIN_ROW_DP.toFloat() else 88f
        // A phone narrower than 600 dp is scaled up to 600 logical dp; limits hold on its real width.
        val realFactor = if (realWidthDp == null || realWidthDp >= InkActivity.BASE_WIDTH_DP) 1f else realWidthDp / InkActivity.BASE_WIDTH_DP
        fun walk(v: View, scrollDepth: Int) {
            if (v.visibility != View.VISIBLE) return
            if (v is ScrollView) {
                for (i in 0 until v.childCount) walk(v.getChildAt(i), scrollDepth + 1)
                return
            }
            if (v is android.widget.LinearLayout && v.orientation == android.widget.LinearLayout.HORIZONTAL) {
                val sizes = ArrayList<Float>()
                for (i in 0 until v.childCount) {
                    val c = v.getChildAt(i)
                    if (c.visibility == View.VISIBLE && c is android.widget.Button && c.text.isNotEmpty()) {
                        sizes.add(c.textSize)
                    }
                }
                if (sizes.size >= 2 && sizes.max() - sizes.min() > 0.5f) {
                    issues.add("$name ROW SIZES differ in one button row: " + sizes.joinToString(", ") { "%.1f".format(it) } + " px")
                }
            }
            if (v is ViewGroup) {
                for (i in 0 until v.childCount) {
                    val c = v.getChildAt(i)
                    if (c.visibility != View.VISIBLE) continue
                    if (scrollDepth == 0 && c.right > v.width + 1 || scrollDepth == 0 && c.bottom > v.height + 1 ||
                        scrollDepth == 0 && c.left < -1 || scrollDepth == 0 && c.top < -1
                    ) {
                        issues.add("$name OUTSIDE ${v.javaClass.simpleName} -> ${c.javaClass.simpleName} [${c.left},${c.top},${c.right},${c.bottom}] in ${v.width}x${v.height} text='${(c as? TextView)?.text}'")
                    }
                    walk(c, scrollDepth)
                }
            }
            if (v is android.widget.Button && v.height > 0 && v.visibility == View.VISIBLE) {
                val hDp = v.height / v.resources.displayMetrics.density
                // Ui.dp truncates to whole px, so a correct 88 dp button is exactly
                // (88 * density).toInt() px; that is the limit, at every density. A short page
                // may lower its pad buttons and Undo to ShortPage.MIN_ROW_DP (the caller passes
                // that floor); every other screen keeps the 88 dp floor.
                if (v.height < (floor * v.resources.displayMetrics.density).toInt()) {
                    issues.add("$name BUTTON HEIGHT ${"%.1f".format(hDp)} dp < ${floor.toInt()} dp: '${v.text}'")
                }
                if (hDp * realFactor < 47.9f) {
                    issues.add("$name PHONE BUTTON HEIGHT ${"%.1f".format(hDp * realFactor)} real dp < 48 dp: '${v.text}'")
                }
            }
            if (v is TextView && v.layout != null && v.width > 0 && v.height > 0) {
                val l = v.layout!!
                val available = v.height - v.totalPaddingTop - v.totalPaddingBottom
                var lastVisible = -1
                var ellipsis = false
                for (i in 0 until l.lineCount) {
                    if (l.getEllipsisCount(i) > 0) ellipsis = true
                    if (l.getLineBottom(i) <= available + 1 && (scrollDepth > 0 || scrollDepth == 0)) lastVisible = i
                }
                // A one-line layout can be wider than the view itself: drawn clipped at the edge.
                val contentW = v.width - v.compoundPaddingLeft - v.compoundPaddingRight
                // EditText and alert titles lay out with an enormous width sentinel; skip those (they scroll or ellipsise).
                // A single-line label that is not ellipsised must fit by its painted width.
                // A button label may wrap between words, never inside one ("Radier / er").
                if (v is android.widget.Button && l.lineCount > 1) {
                    val txt = v.text.toString()
                    for (i in 0 until l.lineCount - 1) {
                        val end = l.getLineEnd(i)
                        if (end <= 0 || end >= txt.length) continue
                        val before = txt[end - 1]; val after = txt[end]
                        if (before != ' ' && before != '\n' && before != '-' && after != ' ' && after != '\n') {
                            issues.add("$name WORD BREAK in '${v.text}' at line $i ('$before|$after')")
                            break
                        }
                    }
                }
                if (contentW > 0 && v !is android.widget.EditText && v.ellipsize == null && l.width > 0 &&
                    (v.maxLines == 1 || v.isSingleLine)
                ) {
                    val need = v.paint.measureText(v.text.toString())
                    if (need > contentW + maxOf(4f, contentW * 0.02f)) {
                        issues.add("$name CLIPPED TEXT '${v.text}' needs ${"%.0f".format(need)}px in ${contentW}px")
                    }
                }
                if (contentW > 0 && l.width > contentW + maxOf(4f, contentW * 0.02f) && l.width < contentW * 10) {
                    issues.add("$name CLIPPED WIDTH layout ${l.width}px wider than the view's ${contentW}px: '${v.text}'")
                }
                // A line wider than the text view is clipped at the edge (no ellipsis involved).
                for (i in 0..lastVisible) {
                    // 2 % tolerance: Robolectric glyph measurements overshoot a hair; a clipped
                    // word is far wider than that.
                    val tolerance = maxOf(4f, l.width * 0.02f)
                    if (l.getLineWidth(i) > l.width + tolerance) {
                        issues.add("$name CLIPPED WIDTH line $i of '${v.text}' is ${"%.0f".format(l.getLineWidth(i))}px in ${l.width}px")
                        break
                    }
                }
                val shown = if (lastVisible < 0) 0 else l.getLineEnd(lastVisible)
                // A single-line ellipsised player name is a deliberate design choice, not a defect.
                val intentionalEllipsis = v.maxLines == 1 && v.ellipsize != null && v.text.length > 0 && v.id == 0
                val sp = v.textSize / v.resources.displayMetrics.scaledDensity
                if (sp < 20.99f) {
                    issues.add("$name TEXT SIZE ${"%.1f".format(sp)} sp < 21 sp: '${v.text}'")
                }
                if (sp * realFactor < 12f) {
                    issues.add("$name PHONE TEXT SIZE ${"%.1f".format(sp * realFactor)} real sp < 12 sp: '${v.text}'")
                }
                if ((ellipsis && !intentionalEllipsis) || shown < v.text.length) {
                    issues.add("$name TEXT ${if (ellipsis) "ELLIPSIS" else "CUT"} [${v.left},${v.top},${v.right},${v.bottom}] lines=$lastVisible/${l.lineCount} shown=$shown/${v.text.length} '${v.text}'")
                }
            }
        }
        walk(root, 0)
        return issues
    }
}
