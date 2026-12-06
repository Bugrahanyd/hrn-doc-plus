package com.hydrabon.murekkep.piksel

import kotlin.math.abs
import kotlin.math.roundToInt

/*
 * Pixel+ çizim işlemleri (saf Kotlin, kenar yumuşatma yok): kalem, çizgi, dikdörtgen, elips,
 * kova (bitişik ya da tüm aynı renk), seçimi taşıma ve çevirme, ayna (dikey eksen).
 * Hepsi bir hücre (IntArray, w*h, ARGB) üstünde çalışır.
 */
class Tuval(val c: IntArray, val w: Int, val h: Int) {
    /** Ayna çizimi: her pikselin dikey eksene göre eşi de boyanır. */
    var ayna = false
    /** Kalem kalınlığı (1-3 px kare). */
    var kalinlik = 1

    fun icinde(x: Int, y: Int) = x in 0 until w && y in 0 until h
    fun al(x: Int, y: Int): Int = if (icinde(x, y)) c[y * w + x] else SAYDAM

    fun koy(x: Int, y: Int, renk: Int) {
        nokta(x, y, renk)
        if (ayna) nokta(w - 1 - x - (kalinlik - 1), y, renk)
    }

    private fun nokta(x: Int, y: Int, renk: Int) {
        val bas = -(kalinlik - 1) / 2
        for (dy in 0 until kalinlik) for (dx in 0 until kalinlik) {
            val px = x + bas + dx; val py = y + bas + dy
            if (icinde(px, py)) c[py * w + px] = renk
        }
    }

    /** Bresenham çizgisi. */
    fun cizgi(x0: Int, y0: Int, x1: Int, y1: Int, renk: Int) {
        for ((x, y) in cizgiNoktalari(x0, y0, x1, y1)) koy(x, y, renk)
    }

    fun dikdortgen(x0: Int, y0: Int, x1: Int, y1: Int, renk: Int, dolu: Boolean) {
        val ax = minOf(x0, x1); val bx = maxOf(x0, x1); val ay = minOf(y0, y1); val by = maxOf(y0, y1)
        if (dolu) { for (y in ay..by) for (x in ax..bx) koy(x, y, renk); return }
        for (x in ax..bx) { koy(x, ay, renk); koy(x, by, renk) }
        for (y in ay..by) { koy(ax, y, renk); koy(bx, y, renk) }
    }

    /** Kutuya oturan elips (orta nokta algoritması, 1 px temiz kenar). */
    fun elips(x0: Int, y0: Int, x1: Int, y1: Int, renk: Int, dolu: Boolean) {
        for ((x, y) in elipsNoktalari(x0, y0, x1, y1, dolu)) koy(x, y, renk)
    }

    /** Kova. [bitisik] false ise tuvaldeki aynı renkli bütün pikseller boyanır. */
    fun doldur(x: Int, y: Int, renk: Int, bitisik: Boolean = true) {
        if (!icinde(x, y)) return
        val hedef = c[y * w + x]
        if (hedef == renk) return
        if (!bitisik) {
            for (i in c.indices) if (c[i] == hedef) c[i] = renk
            if (ayna) Unit // tüm renk zaten iki yanı kapsar
            return
        }
        bitisikDoldur(x, y, hedef, renk)
        if (ayna) { val mx = w - 1 - x; if (al(mx, y) == hedef) bitisikDoldur(mx, y, hedef, renk) }
    }

    private fun bitisikDoldur(x: Int, y: Int, hedef: Int, renk: Int) {
        val yigin = IntArray(w * h + 4)
        var n = 0
        yigin[n++] = y * w + x
        while (n > 0) {
            val p = yigin[--n]
            if (c[p] != hedef) continue
            c[p] = renk
            val px = p % w; val py = p / w
            if (px > 0 && c[p - 1] == hedef) yigin[n++] = p - 1
            if (px < w - 1 && c[p + 1] == hedef) yigin[n++] = p + 1
            if (py > 0 && c[p - w] == hedef) yigin[n++] = p - w
            if (py < h - 1 && c[p + w] == hedef) yigin[n++] = p + w
            if (n >= yigin.size - 4) break
        }
    }

    companion object {
        fun cizgiNoktalari(x0: Int, y0: Int, x1: Int, y1: Int): List<Pair<Int, Int>> {
            val l = ArrayList<Pair<Int, Int>>()
            var x = x0; var y = y0
            val dx = abs(x1 - x0); val dy = -abs(y1 - y0)
            val sx = if (x0 < x1) 1 else -1; val sy = if (y0 < y1) 1 else -1
            var err = dx + dy
            while (true) {
                l += x to y
                if (x == x1 && y == y1) break
                val e2 = 2 * err
                if (e2 >= dy) { err += dy; x += sx }
                if (e2 <= dx) { err += dx; y += sy }
            }
            return l
        }

        /**
         * Kutuya oturan elipsin pikselleri. Her satırda yarı genişlik ölçülüp yuvarlanır;
         * kenar, satırlar arası boşluk kalmayacak biçimde birleştirilir (yetim/kırık piksel olmaz).
         */
        fun elipsNoktalari(x0: Int, y0: Int, x1: Int, y1: Int, dolu: Boolean): List<Pair<Int, Int>> {
            val ax = minOf(x0, x1); val bx = maxOf(x0, x1); val ay = minOf(y0, y1); val by = maxOf(y0, y1)
            if (bx - ax < 2 || by - ay < 2) { val l = ArrayList<Pair<Int, Int>>(); for (y in ay..by) for (x in ax..bx) l += x to y; return l }
            // piksel merkezleri (x+0.5) elipsin içindeyse dolu; merkez ve yarıçap kutunun tam ortasından (simetrik)
            val cx = (ax + bx + 1) / 2.0; val cy = (ay + by + 1) / 2.0
            val rx = (bx - ax + 1) / 2.0; val ry = (by - ay + 1) / 2.0
            val dolulari = HashSet<Pair<Int, Int>>()
            for (y in ay..by) {
                val t = (y + 0.5 - cy) / ry
                val yari = rx * kotlin.math.sqrt((1 - t * t).coerceAtLeast(0.0))
                var sol = kotlin.math.ceil(cx - yari - 0.5).toInt(); var sag = kotlin.math.floor(cx + yari - 0.5).toInt()
                if (sag < sol) { sol = kotlin.math.floor(cx - 0.5).toInt(); sag = kotlin.math.ceil(cx - 0.5).toInt() }
                for (x in sol.coerceAtLeast(ax)..sag.coerceAtMost(bx)) dolulari += x to y
            }
            if (dolu) return dolulari.sortedWith(compareBy({ it.second }, { it.first }))
            // kenar: dört komşusundan biri dışarıda kalan dolu pikseller
            val kenar = LinkedHashSet<Pair<Int, Int>>()
            for (p in dolulari.sortedWith(compareBy({ it.second }, { it.first }))) {
                val (x, y) = p
                if ((x - 1 to y) !in dolulari || (x + 1 to y) !in dolulari || (x to y - 1) !in dolulari || (x to y + 1) !in dolulari) kenar += p
            }
            // "piksel temiz": hem yatay hem dikey kenar komşusu olan köşe pikseli (L) atılır; çizgi çapraz bağlı kalır, kalınlaşmaz
            var degisti = true
            while (degisti) {
                degisti = false
                for (p in kenar.toList()) {
                    val (x, y) = p
                    val yat = listOf(x - 1 to y, x + 1 to y).filter { it in kenar }
                    val dik = listOf(x to y - 1, x to y + 1).filter { it in kenar }
                    if (yat.size == 1 && dik.size == 1) { kenar.remove(p); degisti = true }
                }
            }
            return kenar.toList()
        }
    }
}

/** Dikdörtgen seçim (dahil sınırlar). */
data class Secim(val x0: Int, val y0: Int, val x1: Int, val y1: Int) {
    val sol get() = minOf(x0, x1)
    val sag get() = maxOf(x0, x1)
    val ust get() = minOf(y0, y1)
    val alt get() = maxOf(y0, y1)
    val gen get() = sag - sol + 1
    val yuk get() = alt - ust + 1
    fun icerir(x: Int, y: Int) = x in sol..sag && y in ust..alt
    fun kaydir(dx: Int, dy: Int) = Secim(sol + dx, ust + dy, sag + dx, alt + dy)
    fun kirp(w: Int, h: Int): Secim? {
        val a = sol.coerceAtLeast(0); val b = ust.coerceAtLeast(0); val c = sag.coerceAtMost(w - 1); val d = alt.coerceAtMost(h - 1)
        return if (a > c || b > d) null else Secim(a, b, c, d)
    }
}

object SecimIslem {
    /** [kaynak] hücresindeki seçimi (dx, dy) kadar taşınmış olarak [hedef]'e yazar; eski yer saydam olur. */
    fun tasi(kaynak: IntArray, hedef: IntArray, w: Int, h: Int, s: Secim, dx: Int, dy: Int) {
        System.arraycopy(kaynak, 0, hedef, 0, kaynak.size)
        for (y in s.ust..s.alt) for (x in s.sol..s.sag) if (x in 0 until w && y in 0 until h) hedef[y * w + x] = SAYDAM
        for (y in s.ust..s.alt) for (x in s.sol..s.sag) {
            if (x !in 0 until w || y !in 0 until h) continue
            val v = kaynak[y * w + x]
            if (v == SAYDAM) continue
            val nx = x + dx; val ny = y + dy
            if (nx in 0 until w && ny in 0 until h) hedef[ny * w + nx] = v
        }
    }

    /** Seçimi (yoksa bütün hücreyi) yatay ya da dikey çevirir. */
    fun cevir(c: IntArray, w: Int, h: Int, s: Secim?, yatay: Boolean) {
        val r = s?.kirp(w, h) ?: Secim(0, 0, w - 1, h - 1)
        val kopya = c.copyOf()
        for (y in r.ust..r.alt) for (x in r.sol..r.sag) {
            val kx = if (yatay) r.sol + r.sag - x else x
            val ky = if (yatay) y else r.ust + r.alt - y
            c[y * w + x] = kopya[ky * w + kx]
        }
    }

    fun temizle(c: IntArray, w: Int, h: Int, s: Secim) {
        val r = s.kirp(w, h) ?: return
        for (y in r.ust..r.alt) for (x in r.sol..r.sag) c[y * w + x] = SAYDAM
    }

    /** Hücreyi (dx, dy) kadar kaydırır (kenardan çıkan kaybolur). */
    fun kaydir(c: IntArray, w: Int, h: Int, dx: Int, dy: Int) {
        val k = c.copyOf()
        java.util.Arrays.fill(c, SAYDAM)
        for (y in 0 until h) for (x in 0 until w) {
            val nx = x + dx; val ny = y + dy
            if (nx in 0 until w && ny in 0 until h) c[ny * w + nx] = k[y * w + x]
        }
    }
}
