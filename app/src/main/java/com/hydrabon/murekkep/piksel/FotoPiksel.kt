package com.hydrabon.murekkep.piksel

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/*
 * "Fotoğraftan piksel" çevirici (saf Kotlin, Android'siz, birim testli).
 * Sıra: kırp → bölge ortalamasıyla küçült (bulanıklık yok, her hedef piksel kaynağındaki alanın ortalaması)
 *       → parlaklık/kontrast/doygunluk → arka planı temizle (köşe rengine yakın, kenara bağlı bölge saydam)
 *       → renk azalt (median-cut ya da verilen palete eşle; isteğe bağlı Floyd-Steinberg dither)
 *       → isteğe bağlı 1 px koyu kenar (paletin en koyu rengi, renk sayısını artırmaz).
 * Yarı saydamlık kalmaz: her piksel ya tam opak ya tam saydam.
 */

class FotoAyar(
    /** Sonucun sığacağı kutu (ör. 32x32); oran korunur. */
    val kutuW: Int,
    val kutuH: Int,
    /** 2-32 (palet verilmezse). */
    val renkSayisi: Int = 16,
    /** Verilirse renkler yalnız bu palete eşlenir (saydam hariç). */
    val palet: List<Int>? = null,
    val dither: Boolean = false,
    /** -1..1 */
    val parlaklik: Float = 0f,
    val kontrast: Float = 0f,
    val doygunluk: Float = 0f,
    val arkaPlanTemizle: Boolean = false,
    /** 0..100 */
    val tolerans: Int = 30,
    val disHat: Boolean = false,
)

class FotoSonuc(val px: IntArray, val w: Int, val h: Int, val palet: List<Int>)

object FotoPiksel {
    const val EN_AZ_RENK = 2
    const val EN_FAZLA_RENK = 32

    /** Kırpılan alanı [kutuW]x[kutuH] içine oranı koruyarak sığdıran hedef ölçü. */
    fun hedefOlcu(kw: Int, kh: Int, kutuW: Int, kutuH: Int): Pair<Int, Int> {
        val s = min(kutuW.toDouble() / kw, kutuH.toDouble() / kh)
        return max(1, (kw * s).roundToInt()).coerceAtMost(kutuW) to max(1, (kh * s).roundToInt()).coerceAtMost(kutuH)
    }

    /**
     * [src] (sw x sh, ARGB) içindeki [kx],[ky],[kw],[kh] alanını tw x th'ye bölge ortalamasıyla küçültür.
     * Kesirli örtüşme ağırlıklandırılır; renkler alfa ile ağırlıklı (önçarpımlı) ortalanır.
     */
    fun kucult(src: IntArray, sw: Int, sh: Int, kx: Int, ky: Int, kw: Int, kh: Int, tw: Int, th: Int): IntArray {
        // yatay geçiş: sh satır x tw sütun, kanal başına float (önçarpımlı)
        val ax = kx.coerceIn(0, sw - 1); val ay = ky.coerceIn(0, sh - 1)
        val aw = kw.coerceIn(1, sw - ax); val ah = kh.coerceIn(1, sh - ay)
        val ara = FloatArray(ah * tw * 4)
        val sx = aw.toDouble() / tw
        for (y in 0 until ah) {
            val satir = (ay + y) * sw
            for (t in 0 until tw) {
                val x0 = t * sx; val x1 = (t + 1) * sx
                var a = 0.0; var r = 0.0; var g = 0.0; var b = 0.0; var top = 0.0
                var x = x0.toInt()
                while (x < x1 && x < aw) {
                    val ag = min(x + 1.0, x1) - max(x.toDouble(), x0)
                    if (ag > 0) {
                        val c = src[satir + ax + x]
                        val al = (c ushr 24) / 255.0
                        a += al * ag; r += Renk.r(c) * al * ag; g += Renk.g(c) * al * ag; b += Renk.b(c) * al * ag; top += ag
                    }
                    x++
                }
                val o = (y * tw + t) * 4
                if (top > 0) { ara[o] = (a / top).toFloat(); ara[o + 1] = (r / top).toFloat(); ara[o + 2] = (g / top).toFloat(); ara[o + 3] = (b / top).toFloat() }
            }
        }
        val out = IntArray(tw * th)
        val sy = ah.toDouble() / th
        for (t in 0 until th) {
            val y0 = t * sy; val y1 = (t + 1) * sy
            for (x in 0 until tw) {
                var a = 0.0; var r = 0.0; var g = 0.0; var b = 0.0; var top = 0.0
                var y = y0.toInt()
                while (y < y1 && y < ah) {
                    val ag = min(y + 1.0, y1) - max(y.toDouble(), y0)
                    if (ag > 0) { val o = (y * tw + x) * 4; a += ara[o] * ag; r += ara[o + 1] * ag; g += ara[o + 2] * ag; b += ara[o + 3] * ag; top += ag }
                    y++
                }
                if (top <= 0) continue
                a /= top
                // yarı saydamlık kalmaz: yarıdan az örtülü piksel saydam
                if (a < 0.5) continue
                out[t * tw + x] = Renk.argb(255, (r / top / a).roundToInt().coerceIn(0, 255), (g / top / a).roundToInt().coerceIn(0, 255), (b / top / a).roundToInt().coerceIn(0, 255))
            }
        }
        return out
    }

    /** Parlaklık, kontrast, doygunluk (-1..1). */
    fun ayarla(px: IntArray, parlaklik: Float, kontrast: Float, doygunluk: Float) {
        if (parlaklik == 0f && kontrast == 0f && doygunluk == 0f) return
        val kk = if (kontrast >= 0) 1 + kontrast * 2 else 1 + kontrast // 0..3
        val dd = 1 + doygunluk
        for (i in px.indices) {
            val c = px[i]
            if (c ushr 24 == 0) continue
            var r = Renk.r(c) / 255.0; var g = Renk.g(c) / 255.0; var b = Renk.b(c) / 255.0
            r += parlaklik; g += parlaklik; b += parlaklik
            r = (r - 0.5) * kk + 0.5; g = (g - 0.5) * kk + 0.5; b = (b - 0.5) * kk + 0.5
            val l = 0.299 * r + 0.587 * g + 0.114 * b
            r = l + (r - l) * dd; g = l + (g - l) * dd; b = l + (b - l) * dd
            px[i] = Renk.argb(255, (r * 255).roundToInt().coerceIn(0, 255), (g * 255).roundToInt().coerceIn(0, 255), (b * 255).roundToInt().coerceIn(0, 255))
        }
    }

    fun uzaklik(a: Int, b: Int): Double {
        // "redmean": insan gözüne düz RGB'den yakın, ucuz
        val rm = (Renk.r(a) + Renk.r(b)) / 2.0
        val dr = (Renk.r(a) - Renk.r(b)).toDouble(); val dg = (Renk.g(a) - Renk.g(b)).toDouble(); val db = (Renk.b(a) - Renk.b(b)).toDouble()
        return sqrt((2 + rm / 256) * dr * dr + 4 * dg * dg + (2 + (255 - rm) / 256) * db * db) / 3.0
    }

    /** Köşe renklerine [tolerans] (0-100) içinde yakın ve tuval kenarına bağlı bölgeyi saydam yapar. */
    fun arkaPlanTemizle(px: IntArray, w: Int, h: Int, tolerans: Int) {
        val koseler = listOf(0, w - 1, (h - 1) * w, h * w - 1).map { px[it] }.filter { it ushr 24 != 0 }.distinct()
        if (koseler.isEmpty()) return
        val esik = tolerans.coerceIn(0, 100) * 2.2
        fun yakin(c: Int) = c ushr 24 != 0 && koseler.any { uzaklik(it, c) <= esik }
        val gezildi = BooleanArray(w * h)
        val yigin = IntArray(w * h + 8); var n = 0
        fun ekle(p: Int) { if (!gezildi[p] && yakin(px[p])) { gezildi[p] = true; yigin[n++] = p } }
        for (x in 0 until w) { ekle(x); ekle((h - 1) * w + x) }
        for (y in 0 until h) { ekle(y * w); ekle(y * w + w - 1) }
        while (n > 0) {
            val p = yigin[--n]; val x = p % w; val y = p / w
            if (x > 0) ekle(p - 1); if (x < w - 1) ekle(p + 1); if (y > 0) ekle(p - w); if (y < h - 1) ekle(p + w)
        }
        for (p in px.indices) if (gezildi[p]) px[p] = SAYDAM
    }

    /** Median-cut: opak piksellerden en çok [k] renk. Farklı renk sayısı k'dan azsa olduğu gibi döner. */
    fun medianCut(px: IntArray, k: Int): List<Int> {
        val renkler = px.filter { it ushr 24 != 0 }
        if (renkler.isEmpty()) return emptyList()
        val farkli = renkler.distinct()
        if (farkli.size <= k) return farkli
        val kutular = ArrayList<MutableList<Int>>()
        kutular += renkler.toMutableList()
        while (kutular.size < k) {
            // en geniş aralıklı (piksel sayısıyla ağırlıklı) kutuyu böl
            var enI = -1; var enA = -1.0; var enK = 0
            for ((i, b) in kutular.withIndex()) {
                if (b.size < 2) continue
                val (kanal, aralik) = enGenisKanal(b)
                val puan = aralik * sqrt(b.size.toDouble())
                if (aralik > 0 && puan > enA) { enA = puan; enI = i; enK = kanal }
            }
            if (enI < 0) break
            val b = kutular.removeAt(enI)
            b.sortBy { kanalDegeri(it, enK) }
            val orta = b.size / 2
            kutular += b.subList(0, orta).toMutableList()
            kutular += b.subList(orta, b.size).toMutableList()
        }
        return kutular.filter { it.isNotEmpty() }.map { ortalama(it) }.distinct()
    }

    private fun kanalDegeri(c: Int, k: Int) = when (k) { 0 -> Renk.r(c); 1 -> Renk.g(c); else -> Renk.b(c) }

    private fun enGenisKanal(b: List<Int>): Pair<Int, Int> {
        var rn = 255; var rx = 0; var gn = 255; var gx = 0; var bn = 255; var bx = 0
        for (c in b) {
            val r = Renk.r(c); val g = Renk.g(c); val bl = Renk.b(c)
            if (r < rn) rn = r; if (r > rx) rx = r; if (g < gn) gn = g; if (g > gx) gx = g; if (bl < bn) bn = bl; if (bl > bx) bx = bl
        }
        val ar = rx - rn; val ag = gx - gn; val ab = bx - bn
        return if (ag >= ar && ag >= ab) 1 to ag else if (ar >= ab) 0 to ar else 2 to ab
    }

    private fun ortalama(b: List<Int>): Int {
        var r = 0L; var g = 0L; var bl = 0L
        for (c in b) { r += Renk.r(c); g += Renk.g(c); bl += Renk.b(c) }
        val n = b.size
        return Renk.argb(255, (r / n).toInt(), (g / n).toInt(), (bl / n).toInt())
    }

    fun enYakin(c: Int, palet: List<Int>): Int {
        var en = palet[0]; var d = Double.MAX_VALUE
        for (p in palet) { val u = uzaklik(c, p); if (u < d) { d = u; en = p } }
        return en
    }

    /** Opak pikselleri palete eşler (yerinde). [dither]: Floyd-Steinberg, hata yalnız opak komşulara dağılır. */
    fun esle(px: IntArray, w: Int, h: Int, palet: List<Int>, dither: Boolean) {
        if (palet.isEmpty()) return
        if (!dither) { for (i in px.indices) if (px[i] ushr 24 != 0) px[i] = enYakin(px[i], palet); return }
        val r = FloatArray(px.size); val g = FloatArray(px.size); val b = FloatArray(px.size)
        for (i in px.indices) { r[i] = Renk.r(px[i]).toFloat(); g[i] = Renk.g(px[i]).toFloat(); b[i] = Renk.b(px[i]).toFloat() }
        fun dagit(i: Int, er: Float, eg: Float, eb: Float, k: Float) {
            if (px[i] ushr 24 == 0) return
            r[i] += er * k; g[i] += eg * k; b[i] += eb * k
        }
        for (y in 0 until h) for (x in 0 until w) {
            val i = y * w + x
            if (px[i] ushr 24 == 0) continue
            val eski = Renk.argb(255, r[i].roundToInt().coerceIn(0, 255), g[i].roundToInt().coerceIn(0, 255), b[i].roundToInt().coerceIn(0, 255))
            val yeni = enYakin(eski, palet)
            px[i] = yeni
            val er = r[i] - Renk.r(yeni); val eg = g[i] - Renk.g(yeni); val eb = b[i] - Renk.b(yeni)
            if (x + 1 < w) dagit(i + 1, er, eg, eb, 7 / 16f)
            if (y + 1 < h) {
                if (x > 0) dagit(i + w - 1, er, eg, eb, 3 / 16f)
                dagit(i + w, er, eg, eb, 5 / 16f)
                if (x + 1 < w) dagit(i + w + 1, er, eg, eb, 1 / 16f)
            }
        }
    }

    /** Saydama (4 yönde) değen opak pikselleri paletin en koyu rengi yapar: şekil büyümez, renk sayısı artmaz. */
    fun disHat(px: IntArray, w: Int, h: Int, palet: List<Int>) {
        if (palet.isEmpty()) return
        val koyu = palet.minByOrNull { Renk.parlaklik(it) }!!
        val kenar = ArrayList<Int>()
        for (y in 0 until h) for (x in 0 until w) {
            val i = y * w + x
            if (px[i] ushr 24 == 0) continue
            val bos = (x > 0 && px[i - 1] ushr 24 == 0) || (x < w - 1 && px[i + 1] ushr 24 == 0) || (y > 0 && px[i - w] ushr 24 == 0) || (y < h - 1 && px[i + w] ushr 24 == 0)
            if (bos) kenar += i
        }
        for (i in kenar) px[i] = koyu
    }

    /** Bütün akış. [kirp] = x, y, genişlik, yükseklik (kaynak pikseli). */
    fun cevir(src: IntArray, sw: Int, sh: Int, kirp: IntArray, a: FotoAyar): FotoSonuc {
        val kw = kirp[2].coerceIn(1, sw); val kh = kirp[3].coerceIn(1, sh)
        val (tw, th) = hedefOlcu(kw, kh, a.kutuW, a.kutuH)
        val px = kucult(src, sw, sh, kirp[0], kirp[1], kw, kh, tw, th)
        ayarla(px, a.parlaklik, a.kontrast, a.doygunluk)
        if (a.arkaPlanTemizle) arkaPlanTemizle(px, tw, th, a.tolerans)
        val palet = a.palet?.filter { it != SAYDAM && it ushr 24 == 255 }?.distinct()?.takeIf { it.isNotEmpty() }
            ?: medianCut(px, a.renkSayisi.coerceIn(EN_AZ_RENK, EN_FAZLA_RENK))
        esle(px, tw, th, palet, a.dither)
        if (a.disHat) disHat(px, tw, th, palet)
        val kullanilan = LinkedHashSet<Int>()
        for (c in px) if (c ushr 24 != 0) kullanilan += c
        return FotoSonuc(px, tw, th, kullanilan.toList())
    }

    /** Sonucu W x H tuvalin ortasına yerleştirir (taşan kısım kesilir). */
    fun yerlestir(s: FotoSonuc, w: Int, h: Int): IntArray {
        val out = IntArray(w * h)
        val ox = (w - s.w) / 2; val oy = (h - s.h) / 2
        for (y in 0 until s.h) for (x in 0 until s.w) {
            val tx = x + ox; val ty = y + oy
            if (tx in 0 until w && ty in 0 until h) out[ty * w + tx] = s.px[y * s.w + x]
        }
        return out
    }

    /**
     * Sonucu projeye koyar. [iz]: yarı saydam, kilitli, çıktıya girmeyen "İz katmanı" (bütün karelerde) + üstüne boş çizim katmanı;
     * değilse düzenlenebilir yeni katman (yalnız etkin karede). Renkler palete eklenir (palet 64'ü geçmez).
     */
    fun projeyeEkle(p: PikselProje, s: FotoSonuc, iz: Boolean) {
        val px = yerlestir(s, p.w, p.h)
        val bos = EN_FAZLA_KATMAN - p.katmanlar.size
        require(bos >= if (iz) 2 else 1) { "Katman sınırı dolu; önce bir katman sil ya da birleştir." }
        if (iz) {
            val i = p.katmanEkle("İz (fotoğraf)", p.aktifKatman + 1)
            p.katmanlar[i].apply { this.iz = true; kilitli = true; opaklik = 120 }
            for (k in p.kareler) k.hucreler[i] = px
            p.aktifKatman = p.katmanEkle("Çizim", i + 1)
        } else {
            val i = p.katmanEkle("Fotoğraf", p.aktifKatman + 1)
            p.kareler[p.aktifKare].hucreler[i] = px
            p.aktifKatman = i
        }
        for (c in s.palet) if (c !in p.palet && p.palet.size < 64) p.palet += c
    }
}
