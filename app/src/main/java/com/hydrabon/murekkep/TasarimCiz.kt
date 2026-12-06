package com.hydrabon.murekkep

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Region
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.LruCache
import androidx.core.content.res.ResourcesCompat
import androidx.ink.brush.InputToolType
import androidx.ink.geometry.MutableVec
import androidx.ink.strokes.MutableStrokeInputBatch
import androidx.ink.strokes.Stroke
import androidx.ink.strokes.StrokeInput
import java.util.WeakHashMap
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

/** Tasarım nesnelerini çizer; ekranda, dışa aktarmada ve küçük resimde aynı kod. */
object DRender {
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND }
    private val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val atopPaint = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP) }
    private val tmpRect = RectF()

    // ---------- yazı ----------
    private val typefaces = HashMap<String, Typeface>()

    /** Değişken yazı tiplerinde ağırlık (400 / 700) yüklerken sabitlenir; böylece her yerde aynı kalınlık. */
    fun typeface(fontId: String, bold: Boolean): Typeface {
        val spec = Fonts.byId(fontId)
        val res = if (bold && spec.boldRes != null) spec.boldRes else spec.res
        val weight = if (bold && (spec.variable || spec.boldRes != null)) 700 else 400
        val key = "$res/$weight"
        return typefaces.getOrPut(key) {
            runCatching {
                val b = android.graphics.fonts.Font.Builder(Library.appContext.resources, res).setWeight(weight)
                if (spec.variable) b.setFontVariationSettings("'wght' $weight")
                val fam = android.graphics.fonts.FontFamily.Builder(b.build()).build()
                Typeface.CustomFallbackBuilder(fam).build()
            }.getOrNull() ?: runCatching { ResourcesCompat.getFont(Library.appContext, res) }.getOrNull() ?: Typeface.DEFAULT
        }
    }

    fun textPaint(o: DObj): TextPaint {
        val spec = Fonts.byId(o.font)
        return TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = typeface(o.font, o.bold)
            textSize = o.fontSize.coerceAtLeast(1f)
            letterSpacing = o.tracking
            if (o.bold && !spec.variable && spec.boldRes == null) isFakeBoldText = true
        }
    }

    private val layouts = LruCache<String, StaticLayout>(96)

    private fun layoutKey(o: DObj) = "${o.text}\u0000${o.font}|${o.fontSize}|${o.bold}|${o.tracking}|${o.leading}|${o.align}"

    fun layout(o: DObj): StaticLayout {
        val key = layoutKey(o)
        layouts.get(key)?.let { return it }
        val p = textPaint(o)
        val text = o.text.ifEmpty { " " }
        val width = text.split('\n').maxOf { p.measureText(it) }.let { kotlin.math.ceil(it).toInt() + 2 }.coerceAtLeast(1)
        val al = when (o.align) { 1 -> Layout.Alignment.ALIGN_CENTER; 2 -> Layout.Alignment.ALIGN_OPPOSITE; else -> Layout.Alignment.ALIGN_NORMAL }
        val l = StaticLayout.Builder.obtain(text, 0, text.length, p, width).setAlignment(al)
            .setLineSpacing(0f, o.leading.coerceIn(0.5f, 3f)).setIncludePad(false).build()
        layouts.put(key, l)
        return l
    }

    /** Yazı nesnesinin kutusunu yazıya göre yeniden ölçer (ortası yerinde kalır). */
    fun fitText(o: DObj, keepCenter: Boolean = true): DObj {
        if (o.kind != DKind.TEXT) return o
        val l = layout(o)
        val w = l.width.toFloat(); val h = l.height.toFloat().coerceAtLeast(1f)
        return if (keepCenter) o.copy(x = o.cx - w / 2f, y = o.cy - h / 2f, w = w, h = h) else o.copy(w = w, h = h)
    }

    // ---------- kalem çizgisi (androidx.ink ile kenar çizgisi) ----------
    private class PenKey(val pts: FloatArray, val size: Float)
    private val penOutlines = WeakHashMap<FloatArray, Pair<Float, List<FloatArray>>>()

    fun penOutline(o: DObj): List<FloatArray> {
        val pts = o.pts ?: return emptyList()
        synchronized(penOutlines) { penOutlines[pts]?.let { if (it.first == o.strokeW) return it.second } }
        val out = runCatching {
            val batch = MutableStrokeInputBatch()
            var t = 0L
            var i = 0
            while (i + 2 < pts.size) {
                runCatching { batch.add(InputToolType.STYLUS, pts[i], pts[i + 1], t, StrokeInput.NO_STROKE_UNIT_LENGTH, pts[i + 2].coerceIn(0.05f, 1f), StrokeInput.NO_TILT, StrokeInput.NO_ORIENTATION) }
                t += 8; i += 3
            }
            if (batch.size == 0) return@runCatching emptyList<FloatArray>()
            val stroke = Stroke(Brushes.make(PenKind.DOLMA, 0xFF000000.toInt(), o.strokeW.coerceIn(0.5f, 300f)), batch)
            val mesh = stroke.shape
            val v = MutableVec()
            val list = ArrayList<FloatArray>()
            for (g in 0 until mesh.getRenderGroupCount()) for (ol in 0 until mesh.getOutlineCount(g)) {
                val n = mesh.getOutlineVertexCount(g, ol)
                if (n < 2) continue
                val arr = FloatArray(n * 2)
                for (k in 0 until n) { mesh.populateOutlinePosition(g, ol, k, v); arr[k * 2] = v.x; arr[k * 2 + 1] = v.y }
                list += arr
            }
            list
        }.getOrDefault(emptyList())
        synchronized(penOutlines) { penOutlines[pts] = o.strokeW to out }
        return out
    }

    // ---------- yollar ----------
    fun matrix(o: DObj): Matrix = Matrix().apply {
        setTranslate(o.x, o.y)
        if (o.rot != 0f) preRotate(o.rot, o.w / 2f, o.h / 2f)
    }

    private fun polyPath(p: FloatArray, sx: Float, sy: Float, closed: Boolean, path: Path = Path()): Path {
        for (i in 0 until p.size / 2) { val x = p[i * 2] * sx; val y = p[i * 2 + 1] * sy; if (i == 0) path.moveTo(x, y) else path.lineTo(x, y) }
        if (closed) path.close()
        return path
    }

    /** Nesnenin yerel (0..w, 0..h) yolu; yazı ve resim hariç (onlar için kutu). */
    fun localPath(o: DObj): Path {
        val path = Path()
        when (o.kind) {
            DKind.RECT -> { val r = o.corner.coerceIn(0f, minOf(o.w, o.h) / 2f); tmpRect.set(0f, 0f, o.w, o.h); if (r > 0f) path.addRoundRect(tmpRect, r, r, Path.Direction.CW) else path.addRect(tmpRect, Path.Direction.CW) }
            DKind.ELLIPSE -> { tmpRect.set(0f, 0f, o.w, o.h); path.addOval(tmpRect, Path.Direction.CW) }
            DKind.POLYGON -> polyPath(Geo.polygonUnit(o.sides), o.w, o.h, true, path)
            DKind.STAR -> polyPath(Geo.starUnit(o.sides, o.inner), o.w, o.h, true, path)
            DKind.PATH -> {
                val p = o.pts ?: return path
                val sx = o.w / o.nw.coerceAtLeast(0.001f); val sy = o.h / o.nh.coerceAtLeast(0.001f)
                val br = o.breaks
                if (br == null || br.isEmpty()) polyPath(p, sx, sy, o.closed, path)
                else for (k in br.indices) {
                    val s = br[k] * 2; val e = if (k + 1 < br.size) br[k + 1] * 2 else p.size
                    if (e - s >= 4) polyPath(p.copyOfRange(s, e), sx, sy, o.closed, path)
                }
                if (o.evenOdd) path.fillType = Path.FillType.EVEN_ODD
            }
            DKind.PEN -> {
                val sx = o.w / o.nw.coerceAtLeast(0.001f); val sy = o.h / o.nh.coerceAtLeast(0.001f)
                for (c in penOutline(o)) polyPath(c, sx, sy, true, path)
            }
            DKind.TEXT -> {
                val l = layout(o)
                val p = textPaint(o)
                val sx = o.w / l.width.coerceAtLeast(1); val sy = o.h / l.height.coerceAtLeast(1)
                val tmp = Path()
                for (i in 0 until l.lineCount) {
                    val s = l.getLineStart(i); var e = l.getLineEnd(i)
                    while (e > s && (l.text[e - 1] == '\n' || l.text[e - 1] == ' ')) e--
                    if (e <= s) continue
                    tmp.reset()
                    p.getTextPath(l.text.toString(), s, e, l.getLineLeft(i), l.getLineBaseline(i).toFloat(), tmp)
                    path.addPath(tmp)
                }
                path.transform(Matrix().apply { setScale(sx, sy) })
            }
            DKind.IMAGE -> path.addRect(0f, 0f, o.w, o.h, Path.Direction.CW)
        }
        return path
    }

    /** Belge koordinatında yol. Dolgusu olmayan nesnede kontur (ya da kalem) alanı kullanılır. */
    fun worldPath(o: DObj): Path {
        val local = localPath(o)
        val area = if (o.fillable && o.fill.type == FillType.NONE && o.stroke != 0 && o.strokeW > 0f) {
            Path().also { strokePaint.strokeWidth = o.strokeW; @Suppress("DEPRECATION") strokePaint.getFillPath(local, it) }
        } else if (!o.fillable && o.kind == DKind.PATH) {
            Path().also { strokePaint.strokeWidth = max(1f, o.strokeW); @Suppress("DEPRECATION") strokePaint.getFillPath(local, it) }
        } else local
        area.transform(matrix(o))
        return area
    }

    // ---------- boya ----------
    fun shader(f: Fill, w: Float, h: Float): Shader? = when (f.type) {
        FillType.LINEAR -> {
            val a = Math.toRadians(f.angle.toDouble())
            val dx = cos(a).toFloat(); val dy = sin(a).toFloat()
            val half = (abs(dx) * w + abs(dy) * h) / 2f
            LinearGradient(w / 2 - dx * half, h / 2 - dy * half, w / 2 + dx * half, h / 2 + dy * half, f.c1, f.c2, Shader.TileMode.CLAMP)
        }
        FillType.RADIAL -> RadialGradient(w / 2, h / 2, max(1f, max(w, h) / 2f), f.c1, f.c2, Shader.TileMode.CLAMP)
        else -> null
    }

    private fun setupFill(p: Paint, f: Fill, w: Float, h: Float) {
        p.shader = shader(f, w, h)
        p.color = if (f.type == FillType.SOLID) f.c1 else Color.BLACK
    }

    /** Tek nesne (tuval belge koordinatında). */
    fun drawObj(c: Canvas, o: DObj, images: (String) -> Bitmap?) {
        c.save()
        c.concat(matrix(o))
        when (o.kind) {
            DKind.TEXT -> {
                val l = layout(o)
                val sx = o.w / l.width.coerceAtLeast(1); val sy = o.h / l.height.coerceAtLeast(1)
                c.scale(sx, sy)
                val tp = l.paint
                if (o.stroke != 0 && o.strokeW > 0f) {
                    tp.style = Paint.Style.STROKE; tp.strokeWidth = o.strokeW; tp.strokeJoin = Paint.Join.ROUND; tp.shader = null; tp.color = o.stroke
                    l.draw(c)
                }
                tp.style = Paint.Style.FILL
                val f = if (o.fill.type == FillType.NONE) Fill.solid(0xFF000000.toInt()) else o.fill
                tp.shader = shader(f, l.width.toFloat(), l.height.toFloat()); tp.color = if (f.type == FillType.SOLID) f.c1 else Color.BLACK
                l.draw(c)
                tp.shader = null
            }
            DKind.IMAGE -> {
                val b = o.image?.let(images)
                tmpRect.set(0f, 0f, o.w, o.h)
                if (b != null) c.drawBitmap(b, null, tmpRect, bmpPaint)
                else { fillPaint.shader = null; fillPaint.color = 0x33888888; c.drawRect(tmpRect, fillPaint) }
                if (o.stroke != 0 && o.strokeW > 0f) { strokePaint.color = o.stroke; strokePaint.strokeWidth = o.strokeW; c.drawRect(tmpRect, strokePaint) }
            }
            DKind.PEN -> {
                setupFill(fillPaint, if (o.fill.type == FillType.NONE) Fill.solid(0xFF000000.toInt()) else o.fill, o.w, o.h)
                c.drawPath(localPath(o), fillPaint)
            }
            else -> {
                val path = localPath(o)
                if (o.fillable && o.fill.type != FillType.NONE) { setupFill(fillPaint, o.fill, o.w, o.h); c.drawPath(path, fillPaint) }
                if (o.stroke != 0 && o.strokeW > 0f) { strokePaint.shader = null; strokePaint.color = o.stroke; strokePaint.strokeWidth = o.strokeW; c.drawPath(path, strokePaint) }
            }
        }
        fillPaint.shader = null
        c.restore()
    }

    private fun drawLayerObjects(c: Canvas, l: DLayer, w: Float, h: Float, images: (String) -> Bitmap?) {
        for (o in l.objects) {
            if (o.atop) {
                atopPaint.alpha = 255
                c.saveLayer(0f, 0f, w, h, atopPaint)
                drawObj(c, o, images)
                c.restore()
            } else drawObj(c, o, images)
        }
    }

    private val layerPaint = Paint()
    private val clipLayerPaint = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP) }

    /** Belgeyi çizer (arka plan hariç). Katman saydamlığı, kırpma maskesi ve saydamlık kilidi uygulanır. */
    fun drawLayers(c: Canvas, layers: List<DLayer>, w: Float, h: Float, images: (String) -> Bitmap?) {
        var i = 0
        while (i < layers.size) {
            val base = layers[i]
            var j = i + 1
            while (j < layers.size && layers[j].clip) j++
            val clipped = layers.subList(i + 1, j)
            i = j
            if (!base.visible || base.objects.isEmpty()) continue
            val visClipped = clipped.filter { it.visible && it.objects.isNotEmpty() }
            val isolate = base.opacity < 0.999f || visClipped.isNotEmpty() || base.objects.any { it.atop }
            if (!isolate) { drawLayerObjects(c, base, w, h, images); continue }
            c.saveLayer(0f, 0f, w, h, null)
            layerPaint.alpha = (base.opacity.coerceIn(0f, 1f) * 255).toInt()
            c.saveLayer(0f, 0f, w, h, layerPaint)
            drawLayerObjects(c, base, w, h, images)
            c.restore()
            for (cl in visClipped) {
                clipLayerPaint.alpha = (cl.opacity.coerceIn(0f, 1f) * 255).toInt()
                c.saveLayer(0f, 0f, w, h, clipLayerPaint)
                drawLayerObjects(c, cl, w, h, images)
                c.restore()
            }
            c.restore()
        }
    }

    fun drawDoc(c: Canvas, layers: List<DLayer>, w: Float, h: Float, bg: Int?, images: (String) -> Bitmap?) {
        if (bg != null) { fillPaint.shader = null; fillPaint.color = bg; c.drawRect(0f, 0f, w, h, fillPaint) }
        drawLayers(c, layers, w, h, images)
    }

    /** Dışa aktarma / küçük resim için bitmap. */
    fun renderBitmap(doc: DesignDoc, scale: Float, withBg: Boolean, forceBg: Int? = null, images: (String) -> Bitmap?): Bitmap {
        val bw = (doc.w * scale).toInt().coerceAtLeast(1); val bh = (doc.h * scale).toInt().coerceAtLeast(1)
        val bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.scale(scale, scale)
        val bg = if (withBg) (doc.bg ?: forceBg) else forceBg
        drawDoc(c, doc.layers, doc.w, doc.h, bg, images)
        return bmp
    }

    fun loadImage(doc: DesignDoc, name: String, maxSide: Int = 2048): Bitmap? = runCatching {
        val f = java.io.File(doc.imageDir, name).takeIf { it.exists() } ?: java.io.File(BrandKit.imageDir, name).takeIf { it.exists() } ?: return null
        val opts = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeFile(f.absolutePath, opts)
        var sample = 1
        while (max(opts.outWidth, opts.outHeight) / sample > maxSide) sample *= 2
        android.graphics.BitmapFactory.decodeFile(f.absolutePath, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample })
    }.getOrNull()

    // ---------- isabet ----------
    fun hit(o: DObj, px: Float, py: Float, tol: Float): Boolean {
        val (lx, ly) = Geo.toLocal(o, px, py)
        if (lx < -tol - o.strokeW || ly < -tol - o.strokeW || lx > o.w + tol + o.strokeW || ly > o.h + tol + o.strokeW) return false
        return when (o.kind) {
            DKind.TEXT, DKind.IMAGE, DKind.RECT -> true
            DKind.ELLIPSE -> {
                val rx = o.w / 2 + tol; val ry = o.h / 2 + tol
                val dx = (lx - o.w / 2) / rx; val dy = (ly - o.h / 2) / ry
                dx * dx + dy * dy <= 1f
            }
            DKind.PEN, DKind.PATH -> {
                if (o.kind == DKind.PATH && o.closed && o.fill.type != FillType.NONE) {
                    val r = Region(); r.setPath(localPath(o), Region(-1, -1, (o.w + 2).toInt(), (o.h + 2).toInt()))
                    if (r.contains(lx.toInt(), ly.toInt())) return true
                }
                val p = o.pts ?: return false
                val step = if (o.kind == DKind.PEN) 3 else 2
                val sx = o.w / o.nw.coerceAtLeast(0.001f); val sy = o.h / o.nh.coerceAtLeast(0.001f)
                val r = tol + max(o.strokeW, 2f) / 2f
                var k = 0
                var px0 = Float.NaN; var py0 = 0f
                while (k + 1 < p.size) {
                    val x = p[k] * sx; val y = p[k + 1] * sy
                    if (!px0.isNaN() && ShapeRecognizer.segDist(lx, ly, px0, py0, x, y) <= r) return true
                    if (px0.isNaN() && hypot(lx - x, ly - y) <= r) return true
                    px0 = x; py0 = y; k += step
                }
                if (o.kind == DKind.PATH && o.closed && p.size >= 4) {
                    if (ShapeRecognizer.segDist(lx, ly, px0, py0, p[0] * sx, p[1] * sy) <= r) return true
                }
                false
            }
            else -> {
                val r = Region(); r.setPath(localPath(o), Region(-1, -1, (o.w + 2).toInt(), (o.h + 2).toInt()))
                r.contains(lx.toInt(), ly.toInt()) || o.fill.type == FillType.NONE && (lx < tol || ly < tol || lx > o.w - tol || ly > o.h - tol)
            }
        }
    }
}

// ======================================================================
// Vektör boolean işlemleri ve Shape Builder (Android'in Path.op'u ile)
// ======================================================================

object VectorOps {
    enum class Op(val label: String) { UNION("Birleşim"), DIFFERENCE("Fark"), INTERSECT("Kesişim"), XOR("Hariç tut") }

    /** Yolu çizgi parçalarına böler. Dönen: alt yollar (x,y çiftleri). */
    fun contours(p: Path, err: Float = 0.35f): List<FloatArray> {
        val a = p.approximate(err)
        val out = ArrayList<FloatArray>()
        var cur = ArrayList<Float>()
        var prevF = -1f; var px = Float.NaN; var py = Float.NaN
        var i = 0
        while (i + 2 < a.size) {
            val f = a[i]; val x = a[i + 1]; val y = a[i + 2]
            if (i > 0 && f == prevF) {
                if (x != px || y != py) { if (cur.size >= 6) out += cur.toFloatArray(); cur = ArrayList() }
                else { i += 3; continue }
            }
            if (cur.size < 2 || cur[cur.size - 2] != x || cur[cur.size - 1] != y) { cur += x; cur += y }
            prevF = f; px = x; py = y
            i += 3
        }
        if (cur.size >= 6) out += cur.toFloatArray()
        return out
    }

    /** Alt yollardan (belge koordinatında) düzenlenebilir PATH nesnesi kurar. */
    fun pathObj(cs: List<FloatArray>, evenOdd: Boolean, fill: Fill, stroke: Int, strokeW: Float, id: String = newId()): DObj? {
        if (cs.isEmpty()) return null
        var l = Float.MAX_VALUE; var t = Float.MAX_VALUE; var r = -Float.MAX_VALUE; var b = -Float.MAX_VALUE
        for (c in cs) for (k in 0 until c.size / 2) { l = minOf(l, c[k * 2]); r = maxOf(r, c[k * 2]); t = minOf(t, c[k * 2 + 1]); b = maxOf(b, c[k * 2 + 1]) }
        val w = (r - l).coerceAtLeast(0.5f); val h = (b - t).coerceAtLeast(0.5f)
        val total = cs.sumOf { it.size }
        val pts = FloatArray(total)
        val breaks = IntArray(cs.size)
        var n = 0
        cs.forEachIndexed { ci, c ->
            breaks[ci] = n / 2
            for (k in 0 until c.size / 2) { pts[n++] = c[k * 2] - l; pts[n++] = c[k * 2 + 1] - t }
        }
        return DObj(id, DKind.PATH, l, t, w, h, fill = fill, stroke = stroke, strokeW = strokeW, pts = pts,
            breaks = if (cs.size > 1) breaks else null, nw = w, nh = h, closed = true, evenOdd = evenOdd)
    }

    fun fromPath(p: Path, style: DObj, id: String = newId()): DObj? {
        val fill = if (style.kind == DKind.PEN) Fill.solid(style.fill.c1)
        else if (style.fill.type == FillType.NONE || !style.fillable) Fill.solid(if (style.stroke != 0) style.stroke else 0xFF000000.toInt()) else style.fill
        val stroke = if (style.fillable && style.fill.type != FillType.NONE) style.stroke else 0
        return pathObj(contours(p), p.fillType == Path.FillType.EVEN_ODD || p.fillType == Path.FillType.INVERSE_EVEN_ODD, fill, stroke, style.strokeW, id)
    }

    /** Seçili nesneleri birleştirir. Fark: en alttakinden üsttekiler çıkarılır. objs alttan üste sıralı olmalı. */
    fun combine(objs: List<DObj>, op: Op): DObj? {
        if (objs.size < 2) return null
        val paths = objs.map { DRender.worldPath(it) }
        val res = Path(paths[0])
        val aop = when (op) { Op.UNION -> Path.Op.UNION; Op.DIFFERENCE -> Path.Op.DIFFERENCE; Op.INTERSECT -> Path.Op.INTERSECT; Op.XOR -> Path.Op.XOR }
        for (k in 1 until paths.size) res.op(paths[k], aop)
        val style = if (op == Op.DIFFERENCE) objs.first() else objs.last()
        return fromPath(res, style)
    }

    // ---------- Shape Builder ----------
    /** Üst üste binen şekillerin oluşturduğu parça: hangi şekillerin içinde olduğu (bit maskesi) ve yolu. */
    class Piece(val mask: Int, val path: Path, val region: Region)

    private val bigClip = Region(-30000, -30000, 30000, 30000)

    /** En fazla 8 şekil için parçaları üretir (alttan üste sıralı). */
    fun pieces(objs: List<DObj>): List<Piece> {
        val n = minOf(objs.size, 8)
        val paths = objs.take(n).map { DRender.worldPath(it) }
        val out = ArrayList<Piece>()
        for (mask in 1 until (1 shl n)) {
            var p: Path? = null
            for (k in 0 until n) if (mask and (1 shl k) != 0) {
                p = if (p == null) Path(paths[k]) else Path(p).also { it.op(paths[k], Path.Op.INTERSECT) }
            }
            val acc = p ?: continue
            for (k in 0 until n) if (mask and (1 shl k) == 0) acc.op(paths[k], Path.Op.DIFFERENCE)
            if (acc.isEmpty) continue
            val r = Region(); r.setPath(acc, bigClip)
            if (r.isEmpty) continue
            out += Piece(mask, acc, r)
        }
        return out
    }

    /**
     * Shape Builder sonucu. hit: kalemin geçtiği parçalar. delete=false: bunlar tek şekilde birleşir;
     * delete=true: bunlar silinir. Kalan parçalar en üstteki sahiplerine göre gruplanıp ayrı şekil olur.
     */
    fun build(objs: List<DObj>, pcs: List<Piece>, hit: Set<Piece>, delete: Boolean, styleFrom: DObj?): List<DObj> {
        val n = minOf(objs.size, 8)
        val out = ArrayList<DObj>()
        val rest = pcs.filter { it !in hit }
        // kalanlar: sahibi (parçayı içeren en üstteki şekil) aynı olanlar birleşir
        val byOwner = rest.groupBy { p -> (n - 1 downTo 0).first { p.mask and (1 shl it) != 0 } }
        for ((owner, list) in byOwner.toSortedMap()) {
            val u = Path()
            for (p in list) u.op(p.path, Path.Op.UNION)
            fromPath(u, objs[owner])?.let { out += it }
        }
        if (!delete && hit.isNotEmpty()) {
            val u = Path()
            for (p in hit) u.op(p.path, Path.Op.UNION)
            val owner = (n - 1 downTo 0).first { k -> hit.any { it.mask and (1 shl k) != 0 } }
            fromPath(u, styleFrom ?: objs[owner])?.let { out += it }
        }
        return out
    }
}

// ======================================================================
// SVG
// ======================================================================

object SvgWriter {
    private fun hex(c: Int) = "#%06X".format(c and 0xFFFFFF)
    private fun alpha(c: Int) = ((c ushr 24) and 0xFF) / 255f
    private fun n(v: Float) = if (v == v.toInt().toFloat()) v.toInt().toString() else "%.2f".format(java.util.Locale.US, v)
    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    private class Ctx(val sb: StringBuilder, val defs: StringBuilder, var gid: Int = 0, val fonts: HashMap<String, String> = HashMap())

    private fun paintAttrs(x: Ctx, f: Fill, w: Float, h: Float, prefix: String = "fill"): String {
        return when (f.type) {
            FillType.NONE -> "$prefix=\"none\""
            FillType.SOLID -> "$prefix=\"${hex(f.c1)}\"" + if (alpha(f.c1) < 1f) " $prefix-opacity=\"${n(alpha(f.c1))}\"" else ""
            FillType.LINEAR, FillType.RADIAL -> {
                val id = "g${x.gid++}"
                val stops = "<stop offset=\"0\" stop-color=\"${hex(f.c1)}\" stop-opacity=\"${n(alpha(f.c1))}\"/><stop offset=\"1\" stop-color=\"${hex(f.c2)}\" stop-opacity=\"${n(alpha(f.c2))}\"/>"
                if (f.type == FillType.LINEAR) {
                    val a = Math.toRadians(f.angle.toDouble())
                    val dx = cos(a).toFloat(); val dy = sin(a).toFloat()
                    val half = (abs(dx) * w + abs(dy) * h) / 2f
                    x.defs.append("<linearGradient id=\"$id\" gradientUnits=\"userSpaceOnUse\" x1=\"${n(w / 2 - dx * half)}\" y1=\"${n(h / 2 - dy * half)}\" x2=\"${n(w / 2 + dx * half)}\" y2=\"${n(h / 2 + dy * half)}\">$stops</linearGradient>")
                } else {
                    x.defs.append("<radialGradient id=\"$id\" gradientUnits=\"userSpaceOnUse\" cx=\"${n(w / 2)}\" cy=\"${n(h / 2)}\" r=\"${n(max(1f, max(w, h) / 2))}\">$stops</radialGradient>")
                }
                "$prefix=\"url(#$id)\""
            }
        }
    }

    private fun strokeAttrs(o: DObj) = if (o.stroke != 0 && o.strokeW > 0f) " stroke=\"${hex(o.stroke)}\" stroke-width=\"${n(o.strokeW)}\" stroke-linejoin=\"round\" stroke-linecap=\"round\"" + (if (alpha(o.stroke) < 1f) " stroke-opacity=\"${n(alpha(o.stroke))}\"" else "") else ""

    private fun pathD(cs: List<FloatArray>, sx: Float, sy: Float, closed: Boolean): String = buildString {
        for (c in cs) {
            for (k in 0 until c.size / 2) { append(if (k == 0) "M" else "L"); append(n(c[k * 2] * sx)); append(' '); append(n(c[k * 2 + 1] * sy)) }
            if (closed) append('Z')
        }
    }

    private fun splitPts(o: DObj): List<FloatArray> {
        val p = o.pts ?: return emptyList()
        val br = o.breaks
        if (br == null || br.isEmpty()) return listOf(p)
        return br.indices.map { k -> p.copyOfRange(br[k] * 2, if (k + 1 < br.size) br[k + 1] * 2 else p.size) }
    }

    private fun fontData(id: String, bold: Boolean): Pair<String, ByteArray>? = runCatching {
        val spec = Fonts.byId(id)
        val res = if (bold && spec.boldRes != null) spec.boldRes else spec.res
        val bytes = Library.appContext.resources.openRawResource(res).use { it.readBytes() }
        ("M_" + id + if (res == spec.boldRes) "_b" else "") to bytes
    }.getOrNull()

    private fun obj(x: Ctx, o: DObj, textAsPath: Boolean, images: (String) -> Bitmap?) {
        val tr = "translate(${n(o.x)} ${n(o.y)})" + if (o.rot != 0f) " rotate(${n(o.rot)} ${n(o.w / 2)} ${n(o.h / 2)})" else ""
        val sb = x.sb
        sb.append("<g transform=\"$tr\">")
        val st = strokeAttrs(o)
        when (o.kind) {
            DKind.RECT -> { val r = o.corner.coerceIn(0f, minOf(o.w, o.h) / 2); sb.append("<rect width=\"${n(o.w)}\" height=\"${n(o.h)}\"" + (if (r > 0) " rx=\"${n(r)}\"" else "") + " ${paintAttrs(x, o.fill, o.w, o.h)}$st/>") }
            DKind.ELLIPSE -> sb.append("<ellipse cx=\"${n(o.w / 2)}\" cy=\"${n(o.h / 2)}\" rx=\"${n(o.w / 2)}\" ry=\"${n(o.h / 2)}\" ${paintAttrs(x, o.fill, o.w, o.h)}$st/>")
            DKind.POLYGON, DKind.STAR -> sb.append("<path d=\"${pathD(listOf(if (o.kind == DKind.POLYGON) Geo.polygonUnit(o.sides) else Geo.starUnit(o.sides, o.inner)), o.w, o.h, true)}\" ${paintAttrs(x, o.fill, o.w, o.h)}$st/>")
            DKind.PATH -> {
                val sx = o.w / o.nw.coerceAtLeast(0.001f); val sy = o.h / o.nh.coerceAtLeast(0.001f)
                val fill = if (o.closed) paintAttrs(x, o.fill, o.w, o.h) else "fill=\"none\""
                sb.append("<path d=\"${pathD(splitPts(o), sx, sy, o.closed)}\" $fill$st" + (if (o.evenOdd) " fill-rule=\"evenodd\"" else "") + "/>")
            }
            DKind.PEN -> {
                val sx = o.w / o.nw.coerceAtLeast(0.001f); val sy = o.h / o.nh.coerceAtLeast(0.001f)
                sb.append("<path d=\"${pathD(DRender.penOutline(o), sx, sy, true)}\" ${paintAttrs(x, if (o.fill.type == FillType.NONE) Fill.solid(0xFF000000.toInt()) else o.fill, o.w, o.h)}/>")
            }
            DKind.TEXT -> {
                val f = if (o.fill.type == FillType.NONE) Fill.solid(0xFF000000.toInt()) else o.fill
                if (textAsPath) {
                    val p = DRender.localPath(o)
                    sb.append("<path d=\"${pathD(VectorOps.contours(p, 0.25f), 1f, 1f, true)}\" ${paintAttrs(x, f, o.w, o.h)}$st/>")
                } else {
                    val l = DRender.layout(o)
                    val sx = o.w / l.width.coerceAtLeast(1); val sy = o.h / l.height.coerceAtLeast(1)
                    val fd = fontData(o.font, o.bold)
                    val fam = fd?.first ?: "sans-serif"
                    if (fd != null && !x.fonts.containsKey(fd.first)) x.fonts[fd.first] = android.util.Base64.encodeToString(fd.second, android.util.Base64.NO_WRAP)
                    val spec = Fonts.byId(o.font)
                    val weight = if (o.bold) 700 else 400
                    val anchor = when (o.align) { 1 -> "middle"; 2 -> "end"; else -> "start" }
                    val ax = when (o.align) { 1 -> l.width / 2f; 2 -> l.width.toFloat(); else -> 0f }
                    sb.append("<g transform=\"scale(${n(sx)} ${n(sy)})\"><text font-family=\"'$fam'\" font-size=\"${n(o.fontSize)}\" font-weight=\"$weight\"" +
                        (if (o.bold && spec.boldRes == null && !spec.variable) " style=\"font-synthesis:weight\"" else "") +
                        (if (o.tracking != 0f) " letter-spacing=\"${n(o.tracking * o.fontSize)}\"" else "") +
                        " text-anchor=\"$anchor\" ${paintAttrs(x, f, l.width.toFloat(), l.height.toFloat())}$st xml:space=\"preserve\">")
                    for (i in 0 until l.lineCount) {
                        val s = l.getLineStart(i); var e = l.getLineEnd(i)
                        while (e > s && l.text[e - 1] == '\n') e--
                        sb.append("<tspan x=\"${n(ax)}\" y=\"${l.getLineBaseline(i)}\">${esc(l.text.substring(s, e))}</tspan>")
                    }
                    sb.append("</text></g>")
                }
            }
            DKind.IMAGE -> {
                val b = o.image?.let(images)
                if (b != null) {
                    val bos = java.io.ByteArrayOutputStream(); b.compress(Bitmap.CompressFormat.PNG, 100, bos)
                    sb.append("<image width=\"${n(o.w)}\" height=\"${n(o.h)}\" preserveAspectRatio=\"none\" href=\"data:image/png;base64,${android.util.Base64.encodeToString(bos.toByteArray(), android.util.Base64.NO_WRAP)}\"/>")
                }
            }
        }
        sb.append("</g>")
    }

    /** Nesneleri beyaz maske olarak yazar (kırpma maskesi ve saydamlık kilidi için). */
    private fun mask(x: Ctx, objs: List<DObj>, textAsPath: Boolean, images: (String) -> Bitmap?): String {
        val id = "m${x.gid++}"
        val save = x.sb.length
        objs.forEach { obj(x, it, textAsPath, images) }
        val body = x.sb.substring(save); x.sb.setLength(save)
        x.defs.append("<mask id=\"$id\" maskUnits=\"userSpaceOnUse\"><g filter=\"url(#beyaz)\">$body</g></mask>")
        return id
    }

    private fun layerObjs(x: Ctx, l: DLayer, textAsPath: Boolean, images: (String) -> Bitmap?) {
        val done = ArrayList<DObj>()
        for (o in l.objects) {
            if (o.atop && done.isNotEmpty()) {
                val m = mask(x, done.toList(), textAsPath, images)
                x.sb.append("<g mask=\"url(#$m)\">"); obj(x, o, textAsPath, images); x.sb.append("</g>")
            } else obj(x, o, textAsPath, images)
            done += o
        }
    }

    fun write(doc: DesignDoc, withBg: Boolean, textAsPath: Boolean, images: (String) -> Bitmap?): String {
        val body = StringBuilder(); val defs = StringBuilder()
        val x = Ctx(body, defs)
        defs.append("<filter id=\"beyaz\"><feColorMatrix type=\"matrix\" values=\"0 0 0 0 1  0 0 0 0 1  0 0 0 0 1  0 0 0 1 0\"/></filter>")
        if (withBg && doc.bg != null) body.append("<rect width=\"${n(doc.w)}\" height=\"${n(doc.h)}\" fill=\"${hex(doc.bg!!)}\"/>")
        val ls = doc.layers
        var i = 0
        while (i < ls.size) {
            val base = ls[i]
            var j = i + 1
            while (j < ls.size && ls[j].clip) j++
            val clipped = ls.subList(i + 1, j).filter { it.visible }
            i = j
            if (!base.visible) continue
            body.append("<g id=\"${esc(base.name)}\"" + (if (base.opacity < 0.999f) " opacity=\"${n(base.opacity)}\"" else "") + ">")
            layerObjs(x, base, textAsPath, images)
            body.append("</g>")
            if (clipped.isNotEmpty()) {
                val m = mask(x, base.objects, textAsPath, images)
                for (cl in clipped) {
                    body.append("<g mask=\"url(#$m)\"" + (if (cl.opacity < 0.999f) " opacity=\"${n(cl.opacity)}\"" else "") + ">")
                    layerObjs(x, cl, textAsPath, images)
                    body.append("</g>")
                }
            }
        }
        val style = if (x.fonts.isEmpty()) "" else "<style>" + x.fonts.entries.joinToString("") { (fam, b64) ->
            "@font-face{font-family:'$fam';src:url(data:font/ttf;base64,$b64) format('truetype');font-weight:100 900;}"
        } + "</style>"
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"${n(doc.w)}\" height=\"${n(doc.h)}\" viewBox=\"0 0 ${n(doc.w)} ${n(doc.h)}\">" +
            "<defs>$defs$style</defs>$body</svg>\n"
    }
}
