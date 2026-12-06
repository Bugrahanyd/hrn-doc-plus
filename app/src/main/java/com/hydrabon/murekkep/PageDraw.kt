package com.hydrabon.murekkep

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.ink.geometry.MutableVec
import androidx.ink.strokes.MutableStrokeInputBatch
import androidx.ink.strokes.Stroke
import androidx.ink.strokes.StrokeInput

/** Kâğıt ve şablon çizimi; ekranda, küçük resimde ve PDF'te aynı. Tuval sayfa birimine ayarlı olmalı. */
object PaperDraw {
    const val SPACING = 34f
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)

    fun draw(c: Canvas, p: Page, visible: RectF? = null, unitPx: Float = 1f) {
        fill.color = p.paper.argb
        c.drawRect(0f, 0f, p.width, p.height, fill)
        // çizgi kalınlığı ekranda en az ~1px kalsın
        line.strokeWidth = maxOf(1.1f, 1f / unitPx)
        line.color = p.paper.lineArgb
        val top = visible?.top?.coerceAtLeast(0f) ?: 0f
        val bottom = visible?.bottom?.coerceAtMost(p.height) ?: p.height
        when (p.template) {
            PaperTemplate.BOS, PaperTemplate.PDF -> {}
            PaperTemplate.CIZGILI -> {
                var y = 120f
                while (y < p.height - 30) { if (y in top - 2..bottom + 2) c.drawLine(0f, y, p.width, y, line); y += SPACING }
                line.color = 0x66E57373; c.drawLine(110f, 0f, 110f, p.height, line)
            }
            PaperTemplate.KARELI -> {
                var y = SPACING
                while (y < p.height) { if (y in top - 2..bottom + 2) c.drawLine(0f, y, p.width, y, line); y += SPACING }
                var x = SPACING
                while (x < p.width) { c.drawLine(x, top, x, bottom, line); x += SPACING }
            }
            PaperTemplate.NOKTALI -> {
                fill.color = p.paper.lineArgb
                val r = maxOf(1.6f, 1.2f / unitPx)
                var y = SPACING
                while (y < p.height) {
                    if (y in top - 4..bottom + 4) { var x = SPACING; while (x < p.width) { c.drawCircle(x, y, r, fill); x += SPACING } }
                    y += SPACING
                }
            }
            PaperTemplate.CORNELL -> {
                val header = 130f
                val cue = p.width * 0.3f
                val summary = p.height * 0.8f
                var y = header + SPACING
                while (y < summary) { if (y in top - 2..bottom + 2) c.drawLine(cue, y, p.width, y, line); y += SPACING }
                line.strokeWidth = maxOf(2f, 1.5f / unitPx)
                c.drawLine(0f, header, p.width, header, line)
                c.drawLine(cue, header, cue, summary, line)
                c.drawLine(0f, summary, p.width, summary, line)
            }
        }
    }
}

/** Ekran dışı çizim: çizgileri kenar çizgisinden (vektör) doldurur. PDF, PNG ve küçük resimler için. */
object OffscreenDraw {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    fun strokePath(s: Stroke): Path {
        val path = Path()
        path.fillType = Path.FillType.WINDING
        val mesh = s.shape
        val v = MutableVec()
        for (g in 0 until mesh.getRenderGroupCount()) {
            for (o in 0 until mesh.getOutlineCount(g)) {
                val n = mesh.getOutlineVertexCount(g, o)
                if (n < 2) continue
                for (i in 0 until n) {
                    mesh.populateOutlinePosition(g, o, i, v)
                    if (i == 0) path.moveTo(v.x, v.y) else path.lineTo(v.x, v.y)
                }
                path.close()
            }
        }
        return path
    }

    fun drawStroke(c: Canvas, s: InkStroke) {
        if (s.text != null) { TextDraw.draw(c, s); return }
        paint.color = s.stroke.brush.colorIntArgb
        c.drawPath(strokePath(s.stroke), paint)
    }

    /** Sayfanın tamamını tuvale çizer (tuval sayfa birimine ayarlı). */
    fun drawPage(c: Canvas, p: Page, strokes: List<InkStroke>, pdf: PdfSource?, pdfWidthPx: Int) {
        PaperDraw.draw(c, p)
        if (p.pdfIndex >= 0 && pdf != null) {
            pdf.renderPage(p.pdfIndex, pdfWidthPx)?.let { bmp ->
                c.drawBitmap(bmp, null, RectF(0f, 0f, p.width, p.height), Paint(Paint.FILTER_BITMAP_FLAG))
                bmp.recycle()
            }
        }
        for (s in strokes) if (s.kind == PenKind.FOSFORLU) drawStroke(c, s)
        for (s in strokes) if (s.kind != PenKind.FOSFORLU) drawStroke(c, s)
    }

    fun renderBitmap(p: Page, strokes: List<InkStroke>, pdf: PdfSource?, widthPx: Int): Bitmap {
        val scale = widthPx / p.width
        val bmp = Bitmap.createBitmap(widthPx, (p.height * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.scale(scale, scale)
        drawPage(c, p, strokes, pdf, widthPx)
        return bmp
    }
}

/** Çizgileri taşıma, büyütme, bölme gibi işlemler (yeni Stroke üretir, sırayı korur). */
object StrokeOps {
    private fun rebuild(src: InkStroke, map: (StrokeInput) -> Unit, sizeScale: Float = 1f, color: Int = src.color): InkStroke? {
        val batch = MutableStrokeInputBatch()
        val tmp = StrokeInput()
        val n = src.stroke.inputs.size
        for (i in 0 until n) {
            src.stroke.inputs.populate(i, tmp)
            map(tmp)
            runCatching {
                batch.add(tmp.toolType, tmp.x, tmp.y, tmp.elapsedTimeMillis, tmp.strokeUnitLengthCm, tmp.pressure, tmp.tiltRadians, tmp.orientationRadians)
            }
        }
        if (batch.size == 0) return null
        val t = src.text
        val size = if (t != null) src.size else src.size * sizeScale
        val text = t?.let { TextItem(it.text, it.size * sizeScale) }
        return InkStroke(Stroke(Brushes.make(src.kind, color, size), batch), src.kind, color, size, src.seq, src.createdAt, text)
    }

    fun transform(src: InkStroke, dx: Float, dy: Float, scale: Float = 1f, ox: Float = 0f, oy: Float = 0f): InkStroke? =
        rebuild(src, { it.update(ox + (it.x - ox) * scale + dx, oy + (it.y - oy) * scale + dy, it.elapsedTimeMillis, it.toolType, it.strokeUnitLengthCm, it.pressure, it.tiltRadians, it.orientationRadians) }, scale)

    fun recolor(src: InkStroke, color: Int): InkStroke? = rebuild(src, {}, 1f, color)

    fun copyNew(src: InkStroke, dx: Float, dy: Float): InkStroke? {
        val t = transform(src, dx, dy) ?: return null
        return InkStroke(t.stroke, t.kind, t.color, t.size, text = t.text)
    }

    /** Silgi: (ax,ay)-(bx,by) parçasına r'den yakın noktaları atıp kalan parçaları yeni çizgi yapar. Değişmediyse null. */
    fun eraseSplit(src: InkStroke, ax: Float, ay: Float, bx: Float, by: Float, r: Float): List<InkStroke>? {
        if (src.text != null) return if (hits(src, ax, ay, bx, by, r)) emptyList() else null // yazı satırı bütün olarak silinir
        val n = src.stroke.inputs.size
        val tmp = StrokeInput()
        val keep = BooleanArray(n)
        var removedAny = false
        val rr = r + src.size * 0.35f
        for (i in 0 until n) {
            src.stroke.inputs.populate(i, tmp)
            keep[i] = ShapeRecognizer.segDist(tmp.x, tmp.y, ax, ay, bx, by) > rr
            if (!keep[i]) removedAny = true
        }
        if (!removedAny) return null
        val out = ArrayList<InkStroke>()
        var i = 0
        while (i < n) {
            if (!keep[i]) { i++; continue }
            val batch = MutableStrokeInputBatch()
            var first = true
            while (i < n && keep[i]) {
                src.stroke.inputs.populate(i, tmp)
                runCatching { batch.add(tmp.toolType, tmp.x, tmp.y, tmp.elapsedTimeMillis, tmp.strokeUnitLengthCm, tmp.pressure, tmp.tiltRadians, tmp.orientationRadians) }
                first = false
                i++
            }
            if (!first && batch.size >= 2) {
                out += InkStroke(Stroke(src.stroke.brush, batch), src.kind, src.color, src.size, src.seq, src.createdAt)
            }
        }
        return out
    }

    /** Maskeye göre kalan noktalardan parçalar kurar (en az 2 noktalı parçalar). */
    fun keepParts(src: InkStroke, keep: BooleanArray): List<InkStroke> {
        val n = minOf(src.stroke.inputs.size, keep.size)
        val tmp = StrokeInput()
        val out = ArrayList<InkStroke>()
        var i = 0
        while (i < n) {
            if (!keep[i]) { i++; continue }
            val batch = MutableStrokeInputBatch()
            while (i < n && keep[i]) {
                src.stroke.inputs.populate(i, tmp)
                runCatching { batch.add(tmp.toolType, tmp.x, tmp.y, tmp.elapsedTimeMillis, tmp.strokeUnitLengthCm, tmp.pressure, tmp.tiltRadians, tmp.orientationRadians) }
                i++
            }
            if (batch.size >= 2) out += InkStroke(Stroke(src.stroke.brush, batch), src.kind, src.color, src.size, src.seq, src.createdAt)
        }
        return out
    }

    /** Silgi parçasının çizgiye değip değmediği (çizgi silgisi). */
    fun hits(src: InkStroke, ax: Float, ay: Float, bx: Float, by: Float, r: Float): Boolean {
        if (src.text != null) {
            // yazı satırı: kutunun herhangi bir yerine değmesi yeter
            val box = RectF(src.textBox).apply { inset(-r, -r) }
            val len = kotlin.math.hypot(bx - ax, by - ay)
            val n = maxOf(1, (len / maxOf(1f, r * 0.5f)).toInt())
            for (i in 0..n) { val f = i.toFloat() / n; if (box.contains(ax + (bx - ax) * f, ay + (by - ay) * f)) return true }
            return false
        }
        val rr = r + src.size * 0.5f
        val b = src.bounds
        if (maxOf(ax, bx) + rr < b.left || minOf(ax, bx) - rr > b.right || maxOf(ay, by) + rr < b.top || minOf(ay, by) - rr > b.bottom) return false
        val n = src.stroke.inputs.size
        val tmp = StrokeInput()
        var px = 0f; var py = 0f
        for (i in 0 until n) {
            src.stroke.inputs.populate(i, tmp)
            if (ShapeRecognizer.segDist(tmp.x, tmp.y, ax, ay, bx, by) < rr) return true
            if (i > 0 && segSegClose(px, py, tmp.x, tmp.y, ax, ay, bx, by, rr)) return true
            px = tmp.x; py = tmp.y
        }
        return false
    }

    private fun segSegClose(x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float, x4: Float, y4: Float, r: Float): Boolean {
        if (ShapeRecognizer.segDist(x3, y3, x1, y1, x2, y2) < r || ShapeRecognizer.segDist(x4, y4, x1, y1, x2, y2) < r) return true
        // kesişim
        val d = (x2 - x1) * (y4 - y3) - (y2 - y1) * (x4 - x3)
        if (kotlin.math.abs(d) < 1e-6f) return false
        val t = ((x3 - x1) * (y4 - y3) - (y3 - y1) * (x4 - x3)) / d
        val u = ((x3 - x1) * (y2 - y1) - (y3 - y1) * (x2 - x1)) / d
        return t in 0f..1f && u in 0f..1f
    }

    fun insidePolygon(x: Float, y: Float, poly: FloatArray): Boolean {
        var inside = false
        val n = poly.size / 2
        var j = n - 1
        for (i in 0 until n) {
            val xi = poly[i * 2]; val yi = poly[i * 2 + 1]; val xj = poly[j * 2]; val yj = poly[j * 2 + 1]
            if ((yi > y) != (yj > y) && x < (xj - xi) * (y - yi) / (yj - yi) + xi) inside = !inside
            j = i
        }
        return inside
    }

    /** Kement: noktalarının yarısından fazlası içerdeyse seçilir. */
    fun inLasso(s: InkStroke, poly: FloatArray): Boolean {
        val pts = s.points()
        val n = pts.size / 2
        if (n == 0) return false
        val step = maxOf(1, n / 40)
        var inside = 0; var total = 0
        var i = 0
        while (i < n) { total++; if (insidePolygon(pts[i * 2], pts[i * 2 + 1], poly)) inside++; i += step }
        return inside * 2 > total
    }
}
