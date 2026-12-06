package com.hydrabon.murekkep

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Resmi vektöre çevirir (kendi yazdığımız basit izleyici; Potrace kullanılmaz).
 * 1) Renkler azaltılır: tek renkte eşik, çok renkte k-ortalama (k-means) kümeleme.
 * 2) Her rengin piksel maskesinin kenarı izlenir (piksel kenarları boyunca kapalı yollar).
 * 3) Yollar sadeleştirilir (Douglas-Peucker) ve isteğe göre yumuşatılır (Chaikin).
 * Android'e bağımlı değil; birim testlerde de çalışır.
 */
object Tracer {
    /** colors = 1: eşik (siyah-beyaz). smooth 0..1. */
    data class Options(val colors: Int = 1, val threshold: Int = 128, val smooth: Float = 0.4f)

    class ColorLayer(val color: Int, val contours: List<FloatArray>)
    class Result(val w: Int, val h: Int, val layers: List<ColorLayer>)

    fun trace(px: IntArray, w: Int, h: Int, opt: Options): Result {
        val labels = IntArray(w * h)
        val colors: IntArray
        var bgLabel: Int
        if (opt.colors <= 1) {
            // eşik: koyu (ya da opak) pikseller mürekkep
            var sr = 0L; var sg = 0L; var sb = 0L; var cnt = 0L
            for (i in px.indices) {
                val c = px[i]
                val a = (c ushr 24) and 0xFF
                val lum = if (a < 128) 255 else lum(c)
                if (lum < opt.threshold) { labels[i] = 1; sr += (c shr 16) and 0xFF; sg += (c shr 8) and 0xFF; sb += c and 0xFF; cnt++ }
            }
            val ink = if (cnt == 0L) 0xFF000000.toInt() else (0xFF shl 24) or ((sr / cnt).toInt() shl 16) or ((sg / cnt).toInt() shl 8) or (sb / cnt).toInt()
            colors = intArrayOf(0xFFFFFFFF.toInt(), darken(ink))
            bgLabel = 0
        } else {
            colors = kmeans(px, opt.colors.coerceIn(2, 8))
            for (i in px.indices) labels[i] = if (((px[i] ushr 24) and 0xFF) < 128) -1 else nearest(colors, px[i])
            bgLabel = borderMajority(labels, w, h, colors.size)
        }
        val passes = (opt.smooth * 2.5f).toInt()
        repeat(passes) { majority(labels, w, h) }
        val eps = 0.6f + opt.smooth * 2.4f
        val minArea = 3f + opt.smooth * 40f
        val chaikin = when { opt.smooth < 0.2f -> 0; opt.smooth < 0.6f -> 1; else -> 2 }
        val out = ArrayList<Pair<Int, ColorLayer>>()
        for (k in colors.indices) {
            if (k == bgLabel) continue
            val mask = BooleanArray(w * h) { labels[it] == k }
            var area = 0
            for (b in mask) if (b) area++
            if (area == 0) continue
            val cs = contours(mask, w, h).mapNotNull { c ->
                if (abs(polyArea(c)) < minArea) return@mapNotNull null
                var s = simplifyClosed(c, eps)
                repeat(chaikin) { s = chaikinClosed(s) }
                s.takeIf { it.size >= 6 }
            }
            if (cs.isNotEmpty()) out += area to ColorLayer(colors[k], cs)
        }
        // büyük alanlar alta
        return Result(w, h, out.sortedByDescending { it.first }.map { it.second })
    }

    fun lum(c: Int): Int = (((c shr 16) and 0xFF) * 299 + ((c shr 8) and 0xFF) * 587 + (c and 0xFF) * 114) / 1000

    private fun darken(c: Int): Int {
        // mürekkep ortalaması grileşir; biraz koyulaştır
        val r = ((c shr 16) and 0xFF) * 7 / 10; val g = ((c shr 8) and 0xFF) * 7 / 10; val b = (c and 0xFF) * 7 / 10
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    private fun dist2(a: Int, b: Int): Int {
        val dr = ((a shr 16) and 0xFF) - ((b shr 16) and 0xFF)
        val dg = ((a shr 8) and 0xFF) - ((b shr 8) and 0xFF)
        val db = (a and 0xFF) - (b and 0xFF)
        return dr * dr * 3 + dg * dg * 4 + db * db * 2
    }

    fun nearest(centers: IntArray, c: Int): Int {
        var best = 0; var bd = Int.MAX_VALUE
        for (k in centers.indices) { val d = dist2(centers[k], c); if (d < bd) { bd = d; best = k } }
        return best
    }

    /** Basit, tekrarlanabilir k-ortalama: başlangıç merkezleri parlaklık sırasından eşit aralıkla seçilir. */
    fun kmeans(px: IntArray, k: Int): IntArray {
        val step = max(1, px.size / 20000)
        val sample = ArrayList<Int>()
        var i = 0
        while (i < px.size) { if (((px[i] ushr 24) and 0xFF) >= 128) sample += px[i] or 0xFF000000.toInt(); i += step }
        if (sample.isEmpty()) return IntArray(k) { 0xFF000000.toInt() }
        val sorted = sample.sortedBy { lum(it) }
        val centers = IntArray(k) { sorted[((it + 0.5f) / k * sorted.size).toInt().coerceIn(0, sorted.size - 1)] }
        repeat(10) {
            val sr = LongArray(k); val sg = LongArray(k); val sb = LongArray(k); val cnt = LongArray(k)
            for (c in sample) {
                val n = nearest(centers, c)
                sr[n] += (c shr 16) and 0xFF; sg[n] += (c shr 8) and 0xFF; sb[n] += c and 0xFF; cnt[n]++
            }
            for (n in 0 until k) if (cnt[n] > 0) centers[n] = (0xFF shl 24) or ((sr[n] / cnt[n]).toInt() shl 16) or ((sg[n] / cnt[n]).toInt() shl 8) or (sb[n] / cnt[n]).toInt()
        }
        return centers
    }

    private fun borderMajority(labels: IntArray, w: Int, h: Int, k: Int): Int {
        val cnt = IntArray(k + 1)
        fun add(i: Int) { val l = labels[i]; if (l >= 0) cnt[l]++ else cnt[k]++ }
        for (x in 0 until w) { add(x); add((h - 1) * w + x) }
        for (y in 0 until h) { add(y * w); add(y * w + w - 1) }
        var best = 0
        for (n in 0 until k) if (cnt[n] > cnt[best]) best = n
        // kenarlar çoğunlukla saydamsa arka plan yok
        return if (cnt[k] > cnt[best]) -2 else best
    }

    /** 3×3 çoğunluk süzgeci: tek tük gürültü pikselleri temizler. */
    private fun majority(labels: IntArray, w: Int, h: Int) {
        val src = labels.copyOf()
        val counts = HashMap<Int, Int>()
        for (y in 1 until h - 1) for (x in 1 until w - 1) {
            counts.clear()
            for (dy in -1..1) for (dx in -1..1) { val l = src[(y + dy) * w + x + dx]; counts[l] = (counts[l] ?: 0) + 1 }
            var best = src[y * w + x]; var bc = 0
            for ((l, c) in counts) if (c > bc) { bc = c; best = l }
            if (bc >= 5) labels[y * w + x] = best
        }
    }

    /**
     * Maskenin sınırlarını piksel kenarları boyunca kapalı yollar olarak çıkarır.
     * Yönler: 0 sağ, 1 aşağı, 2 sol, 3 yukarı. İç taraf hep yolun sağında kalır; delikler ters yönde döner.
     */
    fun contours(mask: BooleanArray, w: Int, h: Int): List<FloatArray> {
        val vw = w + 1
        val out = ByteArray(vw * (h + 1))
        fun inside(x: Int, y: Int) = x in 0 until w && y in 0 until h && mask[y * w + x]
        for (y in 0 until h) for (x in 0 until w) {
            if (!mask[y * w + x]) continue
            if (!inside(x, y - 1)) out[y * vw + x] = (out[y * vw + x].toInt() or 1).toByte()
            if (!inside(x + 1, y)) out[y * vw + x + 1] = (out[y * vw + x + 1].toInt() or 2).toByte()
            if (!inside(x, y + 1)) out[(y + 1) * vw + x + 1] = (out[(y + 1) * vw + x + 1].toInt() or 4).toByte()
            if (!inside(x - 1, y)) out[(y + 1) * vw + x] = (out[(y + 1) * vw + x].toInt() or 8).toByte()
        }
        val dx = intArrayOf(1, 0, -1, 0); val dy = intArrayOf(0, 1, 0, -1)
        val result = ArrayList<FloatArray>()
        for (start in out.indices) while (out[start].toInt() != 0) {
            val pts = ArrayList<Float>()
            var v = start
            var dir = -1
            var guard = 0
            while (guard++ < 4_000_000) {
                val bits = out[v].toInt()
                if (bits == 0) break
                val nd = if (dir < 0) (0..3).first { bits and (1 shl it) != 0 }
                else intArrayOf((dir + 1) % 4, dir, (dir + 3) % 4).firstOrNull { bits and (1 shl it) != 0 } ?: break
                if (nd != dir) { pts += (v % vw).toFloat(); pts += (v / vw).toFloat() }
                out[v] = (bits and (1 shl nd).inv()).toByte()
                dir = nd
                v = (v / vw + dy[nd]) * vw + (v % vw + dx[nd])
                if (v == start) break
            }
            if (pts.size >= 6) result += pts.toFloatArray()
        }
        return result
    }

    fun polyArea(p: FloatArray): Float {
        var a = 0f
        val n = p.size / 2
        for (i in 0 until n) { val j = (i + 1) % n; a += p[i * 2] * p[j * 2 + 1] - p[j * 2] * p[i * 2 + 1] }
        return a / 2f
    }

    private fun segDist(px: Float, py: Float, ax: Float, ay: Float, bx: Float, by: Float): Float {
        val ddx = bx - ax; val ddy = by - ay
        val l2 = ddx * ddx + ddy * ddy
        if (l2 < 1e-9f) return sqrt((px - ax) * (px - ax) + (py - ay) * (py - ay))
        val t = (((px - ax) * ddx + (py - ay) * ddy) / l2).coerceIn(0f, 1f)
        val qx = ax + t * ddx; val qy = ay + t * ddy
        return sqrt((px - qx) * (px - qx) + (py - qy) * (py - qy))
    }

    private fun dp(xs: FloatArray, ys: FloatArray, a: Int, b: Int, eps: Float, keep: BooleanArray) {
        if (b <= a + 1) return
        var md = 0f; var idx = -1
        for (i in a + 1 until b) { val d = segDist(xs[i], ys[i], xs[a], ys[a], xs[b], ys[b]); if (d > md) { md = d; idx = i } }
        if (md > eps && idx > 0) { keep[idx] = true; dp(xs, ys, a, idx, eps, keep); dp(xs, ys, idx, b, eps, keep) }
    }

    /** Kapalı yolu sadeleştirir: ilk noktaya en uzak nokta da sabitlenip iki yarı ayrı sadeleşir. */
    fun simplifyClosed(p: FloatArray, eps: Float): FloatArray {
        val n = p.size / 2
        if (n < 4) return p
        val xs = FloatArray(n + 1) { p[(it % n) * 2] }; val ys = FloatArray(n + 1) { p[(it % n) * 2 + 1] }
        var far = 0; var fd = -1f
        for (i in 1 until n) { val d = (xs[i] - xs[0]) * (xs[i] - xs[0]) + (ys[i] - ys[0]) * (ys[i] - ys[0]); if (d > fd) { fd = d; far = i } }
        val keep = BooleanArray(n + 1)
        keep[0] = true; keep[far] = true; keep[n] = true
        dp(xs, ys, 0, far, eps, keep); dp(xs, ys, far, n, eps, keep)
        val out = ArrayList<Float>()
        for (i in 0 until n) if (keep[i]) { out += xs[i]; out += ys[i] }
        return out.toFloatArray()
    }

    /** Chaikin köşe kesme: her köşe iki noktaya bölünür, köşeler yumuşar. */
    fun chaikinClosed(p: FloatArray): FloatArray {
        val n = p.size / 2
        if (n < 3) return p
        val out = FloatArray(n * 4)
        for (i in 0 until n) {
            val j = (i + 1) % n
            val ax = p[i * 2]; val ay = p[i * 2 + 1]; val bx = p[j * 2]; val by = p[j * 2 + 1]
            out[i * 4] = ax * 0.75f + bx * 0.25f; out[i * 4 + 1] = ay * 0.75f + by * 0.25f
            out[i * 4 + 2] = ax * 0.25f + bx * 0.75f; out[i * 4 + 3] = ay * 0.25f + by * 0.75f
        }
        return out
    }

    /** Sonucu belgeye yerleştirir: tuvalin %80'ine sığar, ortalanır. Her renk tek düzenlenebilir yol. */
    fun toObjects(r: Result, docW: Float, docH: Float): List<DObj> {
        val s = min(docW * 0.8f / r.w, docH * 0.8f / r.h)
        val ox = (docW - r.w * s) / 2f; val oy = (docH - r.h * s) / 2f
        return r.layers.mapNotNull { l ->
            val cs = l.contours.map { c -> FloatArray(c.size) { i -> if (i % 2 == 0) ox + c[i] * s else oy + c[i] * s } }
            VectorOps.pathObj(cs, true, Fill.solid(l.color), 0, 0f)
        }
    }
}
