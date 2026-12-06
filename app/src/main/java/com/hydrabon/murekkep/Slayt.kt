package com.hydrabon.murekkep

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.AbsoluteSizeSpan
import android.text.style.ForegroundColorSpan
import android.text.style.StrikethroughSpan
import android.text.style.StyleSpan
import android.text.style.UnderlineSpan
import org.w3c.dom.Element
import java.util.zip.ZipFile
import kotlin.math.max
import kotlin.math.min

/** Sunum: slayt sayısı, oran ve istenen genişlikte resim. */
interface SlideDeck {
    val count: Int
    fun aspect(i: Int): Float          // genişlik / yükseklik
    fun render(i: Int, widthPx: Int): Bitmap
    fun close() {}
}

class PdfDeck(file: java.io.File) : SlideDeck {
    private val src = PdfSource(file)
    private val sizes = PdfSource.pageSizes(file)
    override val count get() = sizes.size
    override fun aspect(i: Int) = sizes.getOrNull(i)?.let { it.first / it.second } ?: 0.707f
    override fun render(i: Int, widthPx: Int): Bitmap = src.renderPage(i, widthPx) ?: Bitmap.createBitmap(widthPx, (widthPx / aspect(i)).toInt(), Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
    override fun close() = src.close()
}

/**
 * PowerPoint (PPTX) slaytlarını internetsiz çizer: arka plan, şekiller, yazılar, resimler, tablolar, gruplar.
 * Birebir PowerPoint görünümü değildir (yazı tipleri, efektler, grafikler yaklaşık).
 */
class PptxDeck(private val z: ZipFile) : SlideDeck {
    private val slidePaths: List<String>
    private val cx: Long
    private val cy: Long
    private val lock = Any()

    init {
        val pres = z.xml("ppt/presentation.xml") ?: error("Sunum okunamadı")
        val rels = z.rels("ppt/presentation.xml")
        val sz = pres.kid("sldSz")
        cx = sz?.attr("cx")?.toLongOrNull() ?: 12192000L
        cy = sz?.attr("cy")?.toLongOrNull() ?: 6858000L
        slidePaths = pres.kid("sldIdLst")?.kids("sldId")?.mapNotNull { rels[it.rid() ?: ""] }?.filter { z.getEntry(it) != null } ?: emptyList()
        if (slidePaths.isEmpty()) error("Sunumda slayt yok")
    }

    override val count get() = slidePaths.size
    override fun aspect(i: Int) = cx.toFloat() / cy

    // ---- parça önbelleği ----
    private class Part(val path: String, val root: Element, val rels: Map<String, String>)
    private val parts = HashMap<String, Part?>()
    private fun part(path: String?): Part? = path?.let { p -> parts.getOrPut(p) { z.xml(p)?.let { Part(p, it, z.rels(p)) } } }
    private fun relPart(of: Part, type: String): Part? {
        val relFile = of.path.substringBeforeLast('/') + "/_rels/" + of.path.substringAfterLast('/') + ".rels"
        val r = z.xml(relFile) ?: return null
        val target = r.kids("Relationship").firstOrNull { it.attr("Type")?.endsWith("/$type") == true }?.attr("Target") ?: return null
        return part(resolvePath(of.path.substringBeforeLast('/'), target))
    }

    // ---- tema renkleri ----
    private inner class Theme(master: Part?) {
        val colors = HashMap<String, Int>()
        val map = HashMap<String, String>()
        var majorFont: String? = null
        var minorFont: String? = null
        init {
            val th = master?.let { relPart(it, "theme") }
            th?.root?.find("clrScheme")?.kids()?.forEach { c ->
                val v = c.kid("srgbClr")?.attr("val") ?: c.kid("sysClr")?.attr("lastClr")
                v?.let { colors[c.local()] = parseHex(it) }
            }
            majorFont = th?.root?.find("majorFont")?.kid("latin")?.attr("typeface")
            minorFont = th?.root?.find("minorFont")?.kid("latin")?.attr("typeface")
            master?.root?.kid("clrMap")?.let { cm -> val a = cm.attributes; for (k in 0 until a.length) map[a.item(k).local()] = a.item(k).nodeValue }
            if (map.isEmpty()) map.putAll(mapOf("bg1" to "lt1", "tx1" to "dk1", "bg2" to "lt2", "tx2" to "dk2"))
        }
        fun scheme(name: String): Int = colors[map[name] ?: name] ?: colors[name] ?: when (name) { "bg1", "lt1" -> Color.WHITE; else -> Color.BLACK }
    }

    private fun parseHex(s: String): Int = runCatching { (0xFF000000.toInt()) or s.toInt(16) }.getOrDefault(Color.BLACK)

    /** a:srgbClr / a:schemeClr / a:prstClr + lumMod, lumOff, tint, shade, alpha. */
    private fun color(el: Element?, th: Theme, ph: Int? = null): Int? {
        el ?: return null
        val c = el.kids().firstOrNull { it.local() in setOf("srgbClr", "schemeClr", "sysClr", "prstClr", "scrgbClr", "hslClr") } ?: return null
        var base = when (c.local()) {
            "srgbClr" -> parseHex(c.attr("val") ?: "000000")
            "sysClr" -> parseHex(c.attr("lastClr") ?: "000000")
            "schemeClr" -> if (c.attr("val") == "phClr" && ph != null) ph else th.scheme(c.attr("val") ?: "tx1")
            "prstClr" -> runCatching { Color.parseColor(c.attr("val") ?: "black") }.getOrDefault(Color.BLACK)
            else -> Color.GRAY
        }
        val hsv = FloatArray(3)
        for (m in c.kids()) {
            val v = (m.attr("val")?.toIntOrNull() ?: 100000) / 100000f
            when (m.local()) {
                "alpha" -> base = (base and 0x00FFFFFF) or ((v * 255).toInt().coerceIn(0, 255) shl 24)
                "lumMod", "lumOff", "tint", "shade" -> {
                    val a = Color.alpha(base)
                    var r = Color.red(base) / 255f; var g = Color.green(base) / 255f; var b = Color.blue(base) / 255f
                    when (m.local()) {
                        "lumMod" -> { val hsl = rgbToHsl(r, g, b); hsl[2] = (hsl[2] * v).coerceIn(0f, 1f); hslToRgb(hsl).let { r = it[0]; g = it[1]; b = it[2] } }
                        "lumOff" -> { val hsl = rgbToHsl(r, g, b); hsl[2] = (hsl[2] + v).coerceIn(0f, 1f); hslToRgb(hsl).let { r = it[0]; g = it[1]; b = it[2] } }
                        "tint" -> { r += (1 - r) * (1 - v); g += (1 - g) * (1 - v); b += (1 - b) * (1 - v) }
                        "shade" -> { r *= v; g *= v; b *= v }
                    }
                    base = Color.argb(a, (r * 255).toInt().coerceIn(0, 255), (g * 255).toInt().coerceIn(0, 255), (b * 255).toInt().coerceIn(0, 255))
                }
            }
        }
        Color.colorToHSV(base, hsv)
        return base
    }

    private fun rgbToHsl(r: Float, g: Float, b: Float): FloatArray {
        val mx = max(r, max(g, b)); val mn = min(r, min(g, b)); val l = (mx + mn) / 2
        if (mx == mn) return floatArrayOf(0f, 0f, l)
        val d = mx - mn
        val s = if (l > 0.5f) d / (2 - mx - mn) else d / (mx + mn)
        val h = when (mx) { r -> (g - b) / d + (if (g < b) 6 else 0); g -> (b - r) / d + 2; else -> (r - g) / d + 4 } / 6
        return floatArrayOf(h, s, l)
    }

    private fun hslToRgb(hsl: FloatArray): FloatArray {
        val (h, s, l) = Triple(hsl[0], hsl[1], hsl[2])
        if (s == 0f) return floatArrayOf(l, l, l)
        val q = if (l < 0.5f) l * (1 + s) else l + s - l * s; val p = 2 * l - q
        fun hue(t0: Float): Float { var t = t0; if (t < 0) t += 1; if (t > 1) t -= 1; return when { t < 1f / 6 -> p + (q - p) * 6 * t; t < 0.5f -> q; t < 2f / 3 -> p + (q - p) * (2f / 3 - t) * 6; else -> p } }
        return floatArrayOf(hue(h + 1f / 3), hue(h), hue(h - 1f / 3))
    }

    // ---- resimler ----
    private val images = HashMap<String, Bitmap?>()
    private fun image(path: String, maxW: Int): Bitmap? = images.getOrPut("$path@$maxW") {
        val b = z.bytes(path) ?: return@getOrPut null
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(b, 0, b.size, o)
        if (o.outWidth <= 0) return@getOrPut null
        var sample = 1
        while (o.outWidth / (sample * 2) >= maxW) sample *= 2
        BitmapFactory.decodeByteArray(b, 0, b.size, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    // ---- yer tutucular ----
    private data class PhKey(val type: String, val idx: String?)
    private fun phOf(sp: Element): PhKey? = sp.find("nvPr")?.kid("ph")?.let { PhKey(it.attr("type") ?: "body", it.attr("idx")) }
    private fun findPh(part: Part?, key: PhKey): Element? {
        val tree = part?.root?.find("spTree") ?: return null
        val all = tree.findAll("sp")
        return all.firstOrNull { s -> phOf(s)?.let { (key.idx != null && it.idx == key.idx) } == true }
            ?: all.firstOrNull { s -> phOf(s)?.type == key.type }
            ?: if (key.type in setOf("ctrTitle", "subTitle")) all.firstOrNull { s -> phOf(s)?.type == (if (key.type == "ctrTitle") "title" else "body") } else null
    }

    private class Ctx(val th: Theme, val layout: Part?, val master: Part?, val scale: Float, val part: Part)

    override fun render(i: Int, widthPx: Int): Bitmap = synchronized(lock) {
        val h = (widthPx * cy / cx).toInt().coerceAtLeast(1)
        val bmp = Bitmap.createBitmap(widthPx, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.WHITE)
        val slide = part(slidePaths[i]) ?: return bmp
        val layout = relPart(slide, "slideLayout")
        val master = layout?.let { relPart(it, "slideMaster") }
        val th = Theme(master)
        val scale = widthPx.toFloat() / cx
        // arka plan: slayt -> düzen -> ana slayt
        val bg = listOfNotNull(slide, layout, master).firstNotNullOfOrNull { it.root.find("cSld")?.kid("bg")?.let { b -> it to b } }
        if (bg != null) drawBackground(c, bg.second, Ctx(th, layout, master, scale, bg.first), widthPx, h)
        runCatching {
            if (slide.root.attr("showMasterSp") != "0" && layout?.root?.attr("showMasterSp") != "0") master?.let { drawTree(c, it.root.find("spTree"), Ctx(th, layout, master, scale, it), true) }
            if (slide.root.attr("showMasterSp") != "0") layout?.let { drawTree(c, it.root.find("spTree"), Ctx(th, layout, master, scale, it), true) }
            drawTree(c, slide.root.find("spTree"), Ctx(th, layout, master, scale, slide), false)
        }
        bmp
    }

    private fun drawBackground(c: Canvas, bg: Element, ctx: Ctx, w: Int, h: Int) {
        val pr = bg.kid("bgPr")
        val ref = bg.kid("bgRef")
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        if (pr != null) {
            if (fill(pr, ctx, p, RectF(0f, 0f, w.toFloat(), h.toFloat()), null)) c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
            pr.kid("blipFill")?.let { bf -> blip(bf, ctx, w)?.let { c.drawBitmap(it, null, RectF(0f, 0f, w.toFloat(), h.toFloat()), p) } }
        } else if (ref != null) {
            color(ref, ctx.th)?.let { c.drawColor(it) }
        }
    }

    private fun blip(blipFill: Element, ctx: Ctx, maxW: Int): Bitmap? {
        val id = blipFill.kid("blip")?.attr("embed") ?: return null
        val path = ctx.part.rels[id] ?: return null
        return image(path, maxW.coerceAtMost(2400))
    }

    /** spPr içindeki dolguyu boyaya koyar; dolgu yoksa false. */
    private fun fill(spPr: Element?, ctx: Ctx, p: Paint, r: RectF, styleFill: Int?): Boolean {
        p.shader = null; p.style = Paint.Style.FILL
        val f = spPr?.kids()?.firstOrNull { it.local() in setOf("solidFill", "gradFill", "noFill", "pattFill", "grpFill") }
        when (f?.local()) {
            "noFill" -> return false
            "solidFill" -> { p.color = color(f, ctx.th) ?: return false; return true }
            "gradFill" -> {
                val stops = f.kid("gsLst")?.kids("gs")?.mapNotNull { gs -> color(gs, ctx.th)?.let { (gs.attr("pos")?.toFloatOrNull() ?: 0f) / 100000f to it } }?.sortedBy { it.first } ?: return false
                if (stops.isEmpty()) return false
                if (stops.size == 1) { p.color = stops[0].second; return true }
                val ang = (f.kid("lin")?.attr("ang")?.toFloatOrNull() ?: 5400000f) / 60000f
                val rad = Math.toRadians(ang.toDouble())
                val dx = (Math.cos(rad) * r.width() / 2).toFloat(); val dy = (Math.sin(rad) * r.height() / 2).toFloat()
                p.color = Color.BLACK
                p.shader = LinearGradient(r.centerX() - dx, r.centerY() - dy, r.centerX() + dx, r.centerY() + dy, stops.map { it.second }.toIntArray(), stops.map { it.first }.toFloatArray(), Shader.TileMode.CLAMP)
                return true
            }
            "pattFill" -> { p.color = color(f.kid("fgClr"), ctx.th) ?: return false; return true }
        }
        if (styleFill != null) { p.color = styleFill; return true }
        return false
    }

    private class Xf(var x: Float, var y: Float, var w: Float, var h: Float, var rot: Float, var flipH: Boolean, var flipV: Boolean)

    private fun xfrmOf(e: Element?, ctx: Ctx): Xf? {
        val x = e?.kid("xfrm") ?: return null
        val off = x.kid("off") ?: return null; val ext = x.kid("ext") ?: return null
        return Xf((off.attr("x")?.toFloatOrNull() ?: 0f) * ctx.scale, (off.attr("y")?.toFloatOrNull() ?: 0f) * ctx.scale,
            (ext.attr("cx")?.toFloatOrNull() ?: 0f) * ctx.scale, (ext.attr("cy")?.toFloatOrNull() ?: 0f) * ctx.scale,
            (x.attr("rot")?.toFloatOrNull() ?: 0f) / 60000f, x.attr("flipH") == "1", x.attr("flipV") == "1")
    }

    private fun drawTree(c: Canvas, tree: Element?, ctx: Ctx, decorOnly: Boolean) {
        tree ?: return
        for (e in tree.kids()) runCatching {
            when (e.local()) {
                "sp", "cxnSp" -> { if (decorOnly && phOf(e) != null) return@runCatching; drawShape(c, e, ctx) }
                "pic" -> { if (decorOnly && phOf(e) != null) return@runCatching; drawPic(c, e, ctx) }
                "grpSp" -> drawGroup(c, e, ctx, decorOnly)
                "graphicFrame" -> if (!decorOnly) drawFrame(c, e, ctx)
                "AlternateContent" -> (e.kid("Choice") ?: e.kid("Fallback"))?.let { drawTree(c, it, ctx, decorOnly) }
            }
        }
    }

    private fun drawGroup(c: Canvas, g: Element, ctx: Ctx, decorOnly: Boolean) {
        val x = g.kid("grpSpPr")?.kid("xfrm")
        val off = x?.kid("off"); val ext = x?.kid("ext"); val chOff = x?.kid("chOff"); val chExt = x?.kid("chExt")
        c.save()
        if (off != null && ext != null && chOff != null && chExt != null) {
            val sx = (ext.attr("cx")?.toFloatOrNull() ?: 1f) / max(1f, chExt.attr("cx")?.toFloatOrNull() ?: 1f)
            val sy = (ext.attr("cy")?.toFloatOrNull() ?: 1f) / max(1f, chExt.attr("cy")?.toFloatOrNull() ?: 1f)
            c.translate((off.attr("x")?.toFloatOrNull() ?: 0f) * ctx.scale, (off.attr("y")?.toFloatOrNull() ?: 0f) * ctx.scale)
            c.scale(sx, sy)
            c.translate(-(chOff.attr("x")?.toFloatOrNull() ?: 0f) * ctx.scale, -(chOff.attr("y")?.toFloatOrNull() ?: 0f) * ctx.scale)
        }
        drawTree(c, g, ctx, decorOnly)
        c.restore()
    }

    private fun withXf(c: Canvas, xf: Xf, block: () -> Unit) {
        c.save()
        if (xf.rot != 0f || xf.flipH || xf.flipV) {
            c.translate(xf.x + xf.w / 2, xf.y + xf.h / 2)
            c.rotate(xf.rot)
            c.scale(if (xf.flipH) -1f else 1f, if (xf.flipV) -1f else 1f)
            c.translate(-(xf.x + xf.w / 2), -(xf.y + xf.h / 2))
        }
        block()
        c.restore()
    }

    private fun drawPic(c: Canvas, pic: Element, ctx: Ctx) {
        val key = phOf(pic)
        val xf = xfrmOf(pic.kid("spPr"), ctx) ?: key?.let { k -> xfrmOf(findPh(ctx.layout, k)?.kid("spPr"), ctx) ?: xfrmOf(findPh(ctx.master, k)?.kid("spPr"), ctx) } ?: return
        val bf = pic.kid("blipFill") ?: return
        val bmp = blip(bf, ctx, xf.w.toInt().coerceAtLeast(64))
        val dst = RectF(xf.x, xf.y, xf.x + xf.w, xf.y + xf.h)
        withXf(c, xf) {
            if (bmp == null) {
                val p = Paint().apply { color = 0x22000000 }
                c.drawRect(dst, p)
                return@withXf
            }
            val src = bf.kid("srcRect")?.let { s ->
                val l = (s.attr("l")?.toFloatOrNull() ?: 0f) / 100000f; val t = (s.attr("t")?.toFloatOrNull() ?: 0f) / 100000f
                val r = (s.attr("r")?.toFloatOrNull() ?: 0f) / 100000f; val b = (s.attr("b")?.toFloatOrNull() ?: 0f) / 100000f
                android.graphics.Rect((l * bmp.width).toInt(), (t * bmp.height).toInt(), ((1 - r) * bmp.width).toInt(), ((1 - b) * bmp.height).toInt())
            }
            val path = geomPath(pic.kid("spPr"), dst)
            if (path != null) { c.save(); c.clipPath(path) }
            c.drawBitmap(bmp, src, dst, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
            if (path != null) c.restore()
            stroke(pic.kid("spPr"), null, ctx, xf)?.let { p -> c.drawPath(path ?: Path().apply { addRect(dst, Path.Direction.CW) }, p) }
        }
    }

    private fun geomPath(spPr: Element?, r: RectF): Path? {
        val prst = spPr?.kid("prstGeom")?.attr("prst") ?: return if (spPr?.kid("custGeom") != null) custPath(spPr.kid("custGeom")!!, r) else null
        val p = Path()
        when (prst) {
            "rect", "flowChartProcess", "snip1Rect", "frame" -> p.addRect(r, Path.Direction.CW)
            "roundRect", "flowChartAlternateProcess", "round2SameRect" -> { val rad = min(r.width(), r.height()) * 0.1667f; p.addRoundRect(r, rad, rad, Path.Direction.CW) }
            "ellipse", "flowChartConnector", "donut" -> p.addOval(r, Path.Direction.CW)
            "triangle", "flowChartExtract" -> { p.moveTo(r.centerX(), r.top); p.lineTo(r.right, r.bottom); p.lineTo(r.left, r.bottom); p.close() }
            "rtTriangle" -> { p.moveTo(r.left, r.top); p.lineTo(r.right, r.bottom); p.lineTo(r.left, r.bottom); p.close() }
            "diamond", "flowChartDecision" -> { p.moveTo(r.centerX(), r.top); p.lineTo(r.right, r.centerY()); p.lineTo(r.centerX(), r.bottom); p.lineTo(r.left, r.centerY()); p.close() }
            "parallelogram", "flowChartInputOutput" -> { val o = r.width() * 0.25f; p.moveTo(r.left + o, r.top); p.lineTo(r.right, r.top); p.lineTo(r.right - o, r.bottom); p.lineTo(r.left, r.bottom); p.close() }
            "trapezoid" -> { val o = r.width() * 0.25f; p.moveTo(r.left + o, r.top); p.lineTo(r.right - o, r.top); p.lineTo(r.right, r.bottom); p.lineTo(r.left, r.bottom); p.close() }
            "hexagon" -> { val o = r.width() * 0.25f; p.moveTo(r.left + o, r.top); p.lineTo(r.right - o, r.top); p.lineTo(r.right, r.centerY()); p.lineTo(r.right - o, r.bottom); p.lineTo(r.left + o, r.bottom); p.lineTo(r.left, r.centerY()); p.close() }
            "rightArrow" -> { val hx = r.right - min(r.width() * 0.5f, r.height()); val t = r.top + r.height() * 0.25f; val b = r.bottom - r.height() * 0.25f; p.moveTo(r.left, t); p.lineTo(hx, t); p.lineTo(hx, r.top); p.lineTo(r.right, r.centerY()); p.lineTo(hx, r.bottom); p.lineTo(hx, b); p.lineTo(r.left, b); p.close() }
            "leftArrow" -> { val hx = r.left + min(r.width() * 0.5f, r.height()); val t = r.top + r.height() * 0.25f; val b = r.bottom - r.height() * 0.25f; p.moveTo(r.right, t); p.lineTo(hx, t); p.lineTo(hx, r.top); p.lineTo(r.left, r.centerY()); p.lineTo(hx, r.bottom); p.lineTo(hx, b); p.lineTo(r.right, b); p.close() }
            "chevron", "homePlate" -> { val o = min(r.width() * 0.5f, r.height() * 0.5f); p.moveTo(r.left, r.top); p.lineTo(r.right - o, r.top); p.lineTo(r.right, r.centerY()); p.lineTo(r.right - o, r.bottom); p.lineTo(r.left, r.bottom); if (prst == "chevron") p.lineTo(r.left + o, r.centerY()); p.close() }
            "line", "straightConnector1", "bentConnector2", "bentConnector3", "curvedConnector3" -> { p.moveTo(r.left, r.top); p.lineTo(r.right, r.bottom) }
            "star5" -> { val cxp = r.centerX(); val cyp = r.centerY(); for (k in 0 until 10) { val rad = if (k % 2 == 0) 1f else 0.4f; val a = Math.toRadians(-90.0 + k * 36); val x = cxp + (Math.cos(a) * r.width() / 2 * rad).toFloat(); val y = cyp + (Math.sin(a) * r.height() / 2 * rad).toFloat(); if (k == 0) p.moveTo(x, y) else p.lineTo(x, y) }; p.close() }
            else -> p.addRect(r, Path.Direction.CW)
        }
        return p
    }

    private fun custPath(g: Element, r: RectF): Path? {
        val out = Path()
        g.kid("pathLst")?.kids("path")?.forEach { pe ->
            val w = pe.attr("w")?.toFloatOrNull()?.takeIf { it > 0 } ?: return@forEach
            val h = pe.attr("h")?.toFloatOrNull()?.takeIf { it > 0 } ?: return@forEach
            fun pt(e: Element?): Pair<Float, Float>? = e?.let { r.left + (it.attr("x")?.toFloatOrNull() ?: 0f) / w * r.width() to r.top + (it.attr("y")?.toFloatOrNull() ?: 0f) / h * r.height() }
            for (cmd in pe.kids()) when (cmd.local()) {
                "moveTo" -> pt(cmd.kid("pt"))?.let { out.moveTo(it.first, it.second) }
                "lnTo" -> pt(cmd.kid("pt"))?.let { out.lineTo(it.first, it.second) }
                "cubicBezTo" -> { val ps = cmd.kids("pt").mapNotNull { pt(it) }; if (ps.size == 3) out.cubicTo(ps[0].first, ps[0].second, ps[1].first, ps[1].second, ps[2].first, ps[2].second) }
                "quadBezTo" -> { val ps = cmd.kids("pt").mapNotNull { pt(it) }; if (ps.size == 2) out.quadTo(ps[0].first, ps[0].second, ps[1].first, ps[1].second) }
                "close" -> out.close()
            }
        }
        return out
    }

    private fun stroke(spPr: Element?, style: Element?, ctx: Ctx, xf: Xf): Paint? {
        val ln = spPr?.kid("ln")
        if (ln?.kid("noFill") != null) return null
        val col = color(ln?.kid("solidFill"), ctx.th) ?: style?.kid("lnRef")?.let { r -> if ((r.attr("idx")?.toIntOrNull() ?: 0) > 0) color(r, ctx.th) else null } ?: return null
        val w = (ln?.attr("w")?.toFloatOrNull() ?: 12700f) * ctx.scale
        return Paint(Paint.ANTI_ALIAS_FLAG).apply { this.style = Paint.Style.STROKE; color = col; strokeWidth = max(1f, w); strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    }

    private fun drawShape(c: Canvas, sp: Element, ctx: Ctx) {
        val key = phOf(sp)
        val layoutPh = key?.let { findPh(ctx.layout, it) }
        val masterPh = key?.let { findPh(ctx.master, it) }
        val spPr = sp.kid("spPr")
        val xf = xfrmOf(spPr, ctx) ?: xfrmOf(layoutPh?.kid("spPr"), ctx) ?: xfrmOf(masterPh?.kid("spPr"), ctx) ?: return
        val r = RectF(xf.x, xf.y, xf.x + xf.w, xf.y + xf.h)
        val style = sp.kid("style")
        val styleFill = style?.kid("fillRef")?.let { f -> if ((f.attr("idx")?.toIntOrNull() ?: 0) > 0) color(f, ctx.th) else null }
        withXf(c, xf) {
            val path = geomPath(spPr, r) ?: if (spPr?.kid("custGeom") == null) Path().apply { addRect(r, Path.Direction.CW) } else null
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            val isLine = spPr?.kid("prstGeom")?.attr("prst")?.let { it.contains("line") || it.contains("Connector") } == true || sp.local() == "cxnSp"
            if (!isLine && path != null) {
                if (fill(spPr, ctx, p, r, styleFill)) c.drawPath(path, p)
                spPr?.kid("blipFill")?.let { bf -> blip(bf, ctx, r.width().toInt().coerceAtLeast(64))?.let { b -> c.save(); c.clipPath(path); c.drawBitmap(b, null, r, Paint(Paint.FILTER_BITMAP_FLAG)); c.restore() } }
            }
            stroke(spPr, style, ctx, xf)?.let { s -> path?.let { c.drawPath(it, s) } }
            sp.kid("txBody")?.let { drawText(c, it, r, ctx, key, layoutPh, masterPh, style) }
        }
    }

    // ---- yazı ----
    private class RunStyle(var size: Float = 18f, var color: Int = Color.BLACK, var bold: Boolean = false, var italic: Boolean = false, var underline: Boolean = false, var strike: Boolean = false, var font: String? = null, var caps: Boolean = false)
    private class ParaStyle(var algn: String = "l", var bullet: String? = null, var marL: Float = 0f, var indent: Float = 0f, var spcBef: Float = 0f, var lnSpc: Float = 1f)

    private fun applyRPr(rp: Element?, rs: RunStyle, th: Theme) {
        rp ?: return
        rp.attr("sz")?.toFloatOrNull()?.let { rs.size = it / 100f }
        rp.attr("b")?.let { rs.bold = it == "1" || it == "true" }
        rp.attr("i")?.let { rs.italic = it == "1" || it == "true" }
        rp.attr("u")?.let { rs.underline = it != "none" }
        rp.attr("strike")?.let { rs.strike = it != "noStrike" }
        rp.attr("cap")?.let { rs.caps = it == "all" }
        color(rp.kid("solidFill"), th)?.let { rs.color = it }
        rp.kid("latin")?.attr("typeface")?.let { rs.font = it }
    }

    private fun applyPPr(pp: Element?, ps: ParaStyle, scale: Float) {
        pp ?: return
        pp.attr("algn")?.let { ps.algn = it }
        pp.attr("marL")?.toFloatOrNull()?.let { ps.marL = it * scale }
        pp.attr("indent")?.toFloatOrNull()?.let { ps.indent = it * scale }
        if (pp.kid("buNone") != null) ps.bullet = null
        pp.kid("buChar")?.attr("char")?.let { ps.bullet = it }
        if (pp.kid("buAutoNum") != null) ps.bullet = "#"
        pp.kid("lnSpc")?.kid("spcPct")?.attr("val")?.toFloatOrNull()?.let { ps.lnSpc = it / 100000f }
        pp.kid("spcBef")?.kid("spcPts")?.attr("val")?.toFloatOrNull()?.let { ps.spcBef = it / 100f }
    }

    /** Yazı biçimi zinciri: ana slayt metin stilleri -> ana yer tutucu -> düzen yer tutucu -> şeklin kendi listesi. */
    private fun levelStyles(lvl: Int, key: PhKey?, layoutPh: Element?, masterPh: Element?, own: Element?, ctx: Ctx): Pair<RunStyle, ParaStyle> {
        val rs = RunStyle(color = ctx.th.scheme("tx1")); val ps = ParaStyle()
        val tag = "lvl${lvl + 1}pPr"
        val txStyles = ctx.master?.root?.kid("txStyles")
        val group = when (key?.type) { "title", "ctrTitle" -> txStyles?.kid("titleStyle"); null -> txStyles?.kid("otherStyle"); "body", "subTitle", "obj" -> txStyles?.kid("bodyStyle"); else -> if (key.idx != null) txStyles?.kid("bodyStyle") else txStyles?.kid("otherStyle") }
        if (key == null) { rs.size = 18f }
        val chain = listOfNotNull(group, masterPh?.kid("txBody")?.kid("lstStyle"), layoutPh?.kid("txBody")?.kid("lstStyle"), own)
        for (lst in chain) {
            val l = lst.kid(tag) ?: continue
            applyPPr(l, ps, ctx.scale)
            applyRPr(l.kid("defRPr"), rs, ctx.th)
        }
        if (key?.type == "title" || key?.type == "ctrTitle") rs.font = rs.font ?: ctx.th.majorFont else rs.font = rs.font ?: ctx.th.minorFont
        if (rs.font?.startsWith("+mj") == true) rs.font = ctx.th.majorFont
        if (rs.font?.startsWith("+mn") == true) rs.font = ctx.th.minorFont
        return rs to ps
    }

    private fun typeface(font: String?, bold: Boolean, italic: Boolean): Typeface {
        val f = font?.lowercase() ?: ""
        val fam = when {
            f.contains("mono") || f.contains("courier") || f.contains("consol") -> Typeface.MONOSPACE
            f.contains("times") || f.contains("georgia") || f.contains("garamond") || f.contains("cambria") || f.contains("serif") && !f.contains("sans") -> Typeface.SERIF
            else -> Typeface.SANS_SERIF
        }
        val st = (if (bold) Typeface.BOLD else 0) or (if (italic) Typeface.ITALIC else 0)
        return Typeface.create(fam, st)
    }

    private fun drawText(c: Canvas, tx: Element, r: RectF, ctx: Ctx, key: PhKey?, layoutPh: Element?, masterPh: Element?, style: Element?) {
        val body = tx.kid("bodyPr")
        val lBody = layoutPh?.kid("txBody")?.kid("bodyPr"); val mBody = masterPh?.kid("txBody")?.kid("bodyPr")
        fun bAttr(n: String) = body?.attr(n) ?: lBody?.attr(n) ?: mBody?.attr(n)
        val lIns = (bAttr("lIns")?.toFloatOrNull() ?: 91440f) * ctx.scale; val rIns = (bAttr("rIns")?.toFloatOrNull() ?: 91440f) * ctx.scale
        val tIns = (bAttr("tIns")?.toFloatOrNull() ?: 45720f) * ctx.scale; val bIns = (bAttr("bIns")?.toFloatOrNull() ?: 45720f) * ctx.scale
        val anchor = bAttr("anchor") ?: if (key?.type == "title" || key?.type == "ctrTitle") "ctr" else "t"
        val vert = bAttr("vert")
        val fontScale = (body?.kid("normAutofit") ?: lBody?.kid("normAutofit"))?.attr("fontScale")?.toFloatOrNull()?.div(100000f) ?: 1f
        val autoShrink = (body?.kid("normAutofit") ?: lBody?.kid("normAutofit")) != null
        val fontRefColor = style?.kid("fontRef")?.let { color(it, ctx.th) }
        val width = (r.width() - lIns - rIns).coerceAtLeast(1f)
        val paras = tx.kids("p")
        if (paras.all { it.findAll("t").all { t -> t.textContent.isEmpty() } }) return

        fun build(shrink: Float): List<Pair<StaticLayout, ParaStyle>> {
            val out = ArrayList<Pair<StaticLayout, ParaStyle>>()
            val autoNum = HashMap<Int, Int>()
            for (p in paras) {
                val pPr = p.kid("pPr")
                val lvl = pPr?.attr("lvl")?.toIntOrNull() ?: 0
                val (baseRs, ps) = levelStyles(lvl, key, layoutPh, masterPh, tx.kid("lstStyle"), ctx)
                fontRefColor?.let { if (key == null) baseRs.color = it }
                applyPPr(pPr, ps, ctx.scale)
                val sb = SpannableStringBuilder()
                var firstSize = baseRs.size
                var firstColor = baseRs.color
                var any = false
                for (k in p.kids()) {
                    val text = when (k.local()) { "r", "fld" -> k.kid("t")?.textContent ?: ""; "br" -> "\n"; else -> continue }
                    val rs = RunStyle(baseRs.size, baseRs.color, baseRs.bold, baseRs.italic, baseRs.underline, baseRs.strike, baseRs.font, baseRs.caps)
                    applyRPr(k.kid("rPr"), rs, ctx.th)
                    if (!any) { firstSize = rs.size; firstColor = rs.color; any = true }
                    val s = sb.length
                    sb.append(if (rs.caps) text.uppercase() else text)
                    val e = sb.length
                    if (e == s) continue
                    val px = (rs.size * shrink * 12700f * ctx.scale).toInt().coerceAtLeast(1)
                    sb.setSpan(AbsoluteSizeSpan(px), s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    sb.setSpan(ForegroundColorSpan(rs.color), s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    val st = (if (rs.bold) Typeface.BOLD else 0) or (if (rs.italic) Typeface.ITALIC else 0)
                    if (st != 0) sb.setSpan(StyleSpan(st), s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    if (rs.underline) sb.setSpan(UnderlineSpan(), s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    if (rs.strike) sb.setSpan(StrikethroughSpan(), s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                val endSize = p.kid("endParaRPr")?.attr("sz")?.toFloatOrNull()?.div(100f) ?: firstSize
                if (sb.isEmpty()) {
                    sb.append(" ")
                    sb.setSpan(AbsoluteSizeSpan((endSize * shrink * 12700f * ctx.scale).toInt().coerceAtLeast(1)), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                } else if (ps.bullet != null) {
                    val bullet = if (ps.bullet == "#") { val n = (autoNum[lvl] ?: 0) + 1; autoNum[lvl] = n; "$n. " } else ps.bullet + "  "
                    sb.insert(0, bullet)
                    sb.setSpan(AbsoluteSizeSpan((firstSize * shrink * 12700f * ctx.scale).toInt().coerceAtLeast(1)), 0, bullet.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    sb.setSpan(ForegroundColorSpan(firstColor), 0, bullet.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = typeface(baseRs.font, false, false); color = firstColor; textSize = firstSize * shrink * 12700f * ctx.scale }
                val align = when (ps.algn) { "ctr" -> Layout.Alignment.ALIGN_CENTER; "r" -> Layout.Alignment.ALIGN_OPPOSITE; else -> Layout.Alignment.ALIGN_NORMAL }
                val w = (width - ps.marL.coerceAtLeast(0f)).coerceAtLeast(1f).toInt()
                val layout = StaticLayout.Builder.obtain(sb, 0, sb.length, tp, w).setAlignment(align)
                    .setLineSpacing(0f, (ps.lnSpc * 0.98f).coerceIn(0.6f, 3f)).setIncludePad(false)
                    .setJustificationMode(if (ps.algn == "just") Layout.JUSTIFICATION_MODE_INTER_WORD else Layout.JUSTIFICATION_MODE_NONE).build()
                out += layout to ps
            }
            return out
        }

        var shrink = fontScale
        var layouts = build(shrink)
        fun total() = layouts.sumOf { (l, ps) -> (l.height + ps.spcBef * 12700f * ctx.scale).toDouble() }.toFloat()
        val avail = r.height() - tIns - bIns
        if (autoShrink) { var tries = 0; while (total() > avail && tries++ < 6) { shrink *= 0.88f; layouts = build(shrink) } }
        c.save()
        if (vert == "vert" || vert == "eaVert") { c.rotate(90f, r.centerX(), r.centerY()) }
        val th = total()
        var y = when (anchor) { "ctr" -> r.top + tIns + (avail - th) / 2; "b" -> r.bottom - bIns - th; else -> r.top + tIns }
        for ((l, ps) in layouts) {
            y += ps.spcBef * 12700f * ctx.scale
            c.save(); c.translate(r.left + lIns + ps.marL.coerceAtLeast(0f), y); l.draw(c); c.restore()
            y += l.height
        }
        c.restore()
    }

    private fun drawFrame(c: Canvas, gf: Element, ctx: Ctx) {
        val xf = xfrmOf(gf, ctx) ?: return
        val tbl = gf.find("tbl")
        if (tbl == null) {
            // grafik, SmartArt vb.: yerine not
            val r = RectF(xf.x, xf.y, xf.x + xf.w, xf.y + xf.h)
            c.drawRect(r, Paint().apply { color = 0x10000000 })
            val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF777777.toInt(); textSize = max(12f, xf.h / 14); textAlign = Paint.Align.CENTER }
            val kind = if (gf.find("chart") != null) "Grafik" else if (gf.find("relIds") != null) "Şema (SmartArt)" else "Nesne"
            c.drawText("[$kind burada: bu görüntüleyicide çizilemiyor]", r.centerX(), r.centerY(), tp)
            return
        }
        val cols = tbl.kid("tblGrid")?.kids("gridCol")?.map { (it.attr("w")?.toFloatOrNull() ?: 0f) * ctx.scale } ?: return
        var y = xf.y
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = 0xFF9AA0A8.toInt(); strokeWidth = max(1f, 9525f * ctx.scale) }
        val fillP = Paint(Paint.ANTI_ALIAS_FLAG)
        tbl.kids("tr").forEachIndexed { ri, tr ->
            val h = (tr.attr("h")?.toFloatOrNull() ?: 370840f) * ctx.scale
            var x = xf.x
            tr.kids("tc").forEachIndexed { ci, tc ->
                val span = tc.attr("gridSpan")?.toIntOrNull() ?: 1
                val w = (ci until ci + span).sumOf { (cols.getOrNull(it) ?: 0f).toDouble() }.toFloat()
                if (tc.attr("hMerge") == "1" || tc.attr("vMerge") == "1") { x += cols.getOrNull(ci) ?: 0f; return@forEachIndexed }
                val cell = RectF(x, y, x + w, y + h)
                val tcPr = tc.kid("tcPr")
                if (fill(tcPr, ctx, fillP, cell, if (ri == 0) ctx.th.scheme("accent1") else if (ri % 2 == 1) 0xFFE9EEF6.toInt() else null)) c.drawRect(cell, fillP)
                c.drawRect(cell, line)
                tc.kid("txBody")?.let { body ->
                    drawText(c, body, cell, ctx, null, null, null, null)
                }
                x += cols.getOrNull(ci) ?: w
            }
            y += h
        }
    }

    override fun close() { runCatching { z.close() } }
}

/** OpenDocument sunumu (ODP): kutular, yazılar ve resimler. */
class OdpDeck(private val z: ZipFile) : SlideDeck {
    private val pages: List<Element>
    private val pw: Float
    private val ph: Float
    private val styles = HashMap<String, Element>()

    init {
        val c = z.xml("content.xml") ?: error("Sunum okunamadı")
        pages = c.findAll("page").filter { it.namespaceURI?.contains("drawing") == true }
        if (pages.isEmpty()) error("Sunumda slayt yok")
        val st = z.xml("styles.xml")
        val pl = st?.findAll("page-layout-properties")?.firstOrNull()
        pw = cm(pl?.attr("page-width")) ?: 28f
        ph = cm(pl?.attr("page-height")) ?: 15.75f
        (st?.findAll("style").orEmpty() + c.findAll("style")).forEach { s -> s.attr("name")?.let { styles[it] = s } }
    }

    private fun cm(v: String?): Float? {
        v ?: return null
        val n = v.filter { it.isDigit() || it == '.' || it == '-' }.toFloatOrNull() ?: return null
        return when { v.endsWith("mm") -> n / 10; v.endsWith("in") -> n * 2.54f; v.endsWith("pt") -> n * 2.54f / 72; else -> n }
    }

    override val count get() = pages.size
    override fun aspect(i: Int) = pw / ph

    override fun render(i: Int, widthPx: Int): Bitmap {
        val h = (widthPx * ph / pw).toInt().coerceAtLeast(1)
        val bmp = Bitmap.createBitmap(widthPx, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.WHITE)
        val s = widthPx / pw
        for (f in pages[i].kids()) runCatching { drawFrame(c, f, s) }
        return bmp
    }

    private fun drawFrame(c: Canvas, f: Element, s: Float) {
        val x = (cm(f.attr("x")) ?: 0f) * s; val y = (cm(f.attr("y")) ?: 0f) * s
        val w = (cm(f.attr("width")) ?: 0f) * s; val h = (cm(f.attr("height")) ?: 0f) * s
        val r = RectF(x, y, x + w, y + h)
        val gp = f.attr("style-name")?.let { styles[it] }?.kid("graphic-properties")
        gp?.attr("fill-color")?.let { if (gp.attr("fill") != "none") c.drawRect(r, Paint().apply { color = runCatching { Color.parseColor(it) }.getOrDefault(Color.TRANSPARENT) }) }
        when (f.local()) {
            "frame" -> {
                f.kid("image")?.attr("href")?.let { href ->
                    z.bytes(href.removePrefix("./"))?.let { b -> BitmapFactory.decodeByteArray(b, 0, b.size)?.let { bm -> c.drawBitmap(bm, null, r, Paint(Paint.FILTER_BITMAP_FLAG)) } }
                }
                f.kid("text-box")?.let { drawText(c, it, r, s, f.attr("class")) }
            }
            "custom-shape", "rect", "ellipse" -> {
                val stroke = gp?.attr("stroke-color")
                if (stroke != null && gp.attr("stroke") != "none") c.drawRect(r, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = runCatching { Color.parseColor(stroke) }.getOrDefault(Color.BLACK) })
                drawText(c, f, r, s, null)
            }
            "g" -> f.kids().forEach { drawFrame(c, it, s) }
        }
    }

    private fun drawText(c: Canvas, box: Element, r: RectF, s: Float, cls: String?) {
        val sb = SpannableStringBuilder()
        val title = cls == "title"
        fun para(p: Element, bullet: Boolean) {
            if (sb.isNotEmpty()) sb.append("\n")
            if (bullet) sb.append("•  ")
            val start = sb.length
            sb.append(p.textContent)
            p.findAll("span").forEach { sp ->
                val tp = sp.attr("style-name")?.let { styles[it] }?.kid("text-properties") ?: return@forEach
                val txt = sp.textContent; val at = sb.indexOf(txt, start); if (at < 0) return@forEach
                if (tp.attr("font-weight") == "bold") sb.setSpan(StyleSpan(Typeface.BOLD), at, at + txt.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                tp.attr("color")?.let { col -> runCatching { sb.setSpan(ForegroundColorSpan(Color.parseColor(col)), at, at + txt.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) } }
            }
        }
        for (k in box.kids()) when (k.local()) {
            "p", "h" -> para(k, false)
            "list" -> k.findAll("p").forEach { para(it, true) }
        }
        if (sb.isBlank()) return
        val size = if (title) 40f else 22f
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; textSize = size * 0.0353f * s; if (title) typeface = Typeface.DEFAULT_BOLD }
        var l = StaticLayout.Builder.obtain(sb, 0, sb.length, tp, r.width().toInt().coerceAtLeast(1)).setAlignment(if (title) Layout.Alignment.ALIGN_CENTER else Layout.Alignment.ALIGN_NORMAL).build()
        var tries = 0
        while (l.height > r.height() && tries++ < 6) { tp.textSize *= 0.88f; l = StaticLayout.Builder.obtain(sb, 0, sb.length, tp, r.width().toInt().coerceAtLeast(1)).setAlignment(if (title) Layout.Alignment.ALIGN_CENTER else Layout.Alignment.ALIGN_NORMAL).build() }
        c.save(); c.translate(r.left, if (title) r.top + (r.height() - l.height) / 2 else r.top); l.draw(c); c.restore()
    }

    override fun close() { runCatching { z.close() } }
}
