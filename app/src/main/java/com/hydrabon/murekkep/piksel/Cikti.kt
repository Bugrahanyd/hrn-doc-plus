package com.hydrabon.murekkep.piksel

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.util.zip.CRC32
import java.util.zip.Deflater
import kotlin.math.ceil
import kotlin.math.sqrt

/*
 * "Oyuna gönder" çıktısı (istek listesi §6): saydam sprite sheet PNG (1x) + aynı adla JSON.
 * PNG kodlayıcı saf Kotlin (java.util.zip): birim testlerinde de çalışır, Android'e bağlı değil.
 */

class SpriteSayfasi(val png: ByteArray, val json: String, val genislik: Int, val yukseklik: Int, val sutun: Int)

object Cikti {
    /** Satır düzeni bu genişliği geçerse ızgaraya geçilir (oyun motorları çok geniş dokuda zorlanır). */
    const val EN_GENIS_SATIR = 4096

    fun sutunSayisi(p: PikselProje): Int {
        val n = p.kareler.size
        return if (p.duzen == "izgara" || p.w * n > EN_GENIS_SATIR) ceil(sqrt(n.toDouble())).toInt().coerceAtLeast(1) else n
    }

    fun duzenAdi(p: PikselProje): String = if (sutunSayisi(p) == p.kareler.size) "satir" else "izgara"

    /** Bütün kareler, görünen katmanlar birleşik, 1x. */
    fun sayfaPikselleri(p: PikselProje): Triple<IntArray, Int, Int> {
        val n = p.kareler.size
        val sutun = sutunSayisi(p)
        val satir = (n + sutun - 1) / sutun
        val gw = p.w * sutun; val gh = p.h * satir
        val out = IntArray(gw * gh)
        val tmp = IntArray(p.w * p.h)
        for (k in 0 until n) {
            p.birlesik(k, tmp)
            val ox = (k % sutun) * p.w; val oy = (k / sutun) * p.h
            for (y in 0 until p.h) System.arraycopy(tmp, y * p.w, out, (oy + y) * gw + ox, p.w)
        }
        return Triple(out, gw, gh)
    }

    /**
     * §6 JSON'u. Etiket yoksa bütün kareler tek animasyon ("bekle" ya da proje adı) olur.
     * Ek alanlar yalnız gerektiğinde yazılır: "sutun" (ızgara), animasyon "pivot" ve "karePivot".
     */
    fun meta(p: PikselProje, ad: String, surum: Int): String {
        val m = LinkedHashMap<String, Any?>()
        m["ad"] = ad
        m["tur"] = p.tur
        m["kareGenislik"] = p.w
        m["kareYukseklik"] = p.h
        val sutun = sutunSayisi(p)
        m["duzen"] = duzenAdi(p)
        if (sutun != p.kareler.size) m["sutun"] = sutun
        m["pivot"] = (p.pivot ?: intArrayOf(p.w / 2, p.h - 1)).toList()
        val etiketler = p.etiketler.sortedBy { it.ilk }.ifEmpty { listOf(Etiket("bekle", 0, p.kareler.size - 1, true)) }
        m["animasyonlar"] = etiketler.map { e ->
            val a = LinkedHashMap<String, Any?>()
            a["ad"] = e.ad
            a["ilk"] = e.ilk
            a["son"] = e.son
            a["sureMs"] = (e.ilk..e.son).map { p.kareler[it].sureMs }
            a["dongu"] = e.dongu
            e.pivot?.let { a["pivot"] = it.toList() }
            val karePivot = (e.ilk..e.son).map { p.kareler[it].pivot?.toList() }
            if (karePivot.any { it != null }) a["karePivot"] = karePivot.map { v -> v ?: (e.pivot ?: p.pivot ?: intArrayOf(p.w / 2, p.h - 1)).toList() }
            a
        }
        m["palet"] = p.paletAdi
        m["surum"] = surum
        return Json.yaz(m, 2)
    }

    fun spriteSayfasi(p: PikselProje, ad: String, surum: Int): SpriteSayfasi {
        val (px, gw, gh) = sayfaPikselleri(p)
        return SpriteSayfasi(Png.kodla(px, gw, gh), meta(p, ad, surum), gw, gh, sutunSayisi(p))
    }

    /** Tek kare, [kat] kez büyütülmüş (en yakın komşu, bulanıklık yok). */
    fun buyutulmusKare(p: PikselProje, kare: Int, kat: Int): ByteArray {
        val (b, bw, bh) = buyut(p.birlesik(kare), p.w, p.h, kat)
        return Png.kodla(b, bw, bh)
    }

    fun buyut(px: IntArray, w: Int, h: Int, kat: Int): Triple<IntArray, Int, Int> {
        val bw = w * kat; val bh = h * kat
        val out = IntArray(bw * bh)
        for (y in 0 until bh) for (x in 0 until bw) out[y * bw + x] = px[(y / kat) * w + x / kat]
        return Triple(out, bw, bh)
    }

    /** Dosya adı için güvenli ad: küçük harf, Türkçe harfler sadeleşir, boşluk tire olur. */
    fun dosyaAdi(ad: String): String {
        val t = ad.trim().lowercase()
            .replace('ç', 'c').replace('ğ', 'g').replace('ı', 'i').replace('ö', 'o').replace('ş', 's').replace('ü', 'u')
            .replace(Regex("[^a-z0-9_-]+"), "-").replace(Regex("-{2,}"), "-").trim('-')
        return t.ifEmpty { "cizim" }.take(60)
    }
}

/** Saf Kotlin PNG kodlayıcı (RGBA 8 bit, filtre yok). */
object Png {
    fun kodla(px: IntArray, w: Int, h: Int): ByteArray {
        val ham = ByteArray(h * (1 + w * 4))
        var o = 0
        for (y in 0 until h) {
            ham[o++] = 0
            for (x in 0 until w) {
                val c = px[y * w + x]
                val a = c ushr 24
                if (a == 0) { o += 4; continue }
                ham[o++] = (c shr 16).toByte(); ham[o++] = (c shr 8).toByte(); ham[o++] = c.toByte(); ham[o++] = a.toByte()
            }
        }
        val d = Deflater(Deflater.BEST_COMPRESSION)
        d.setInput(ham); d.finish()
        val z = ByteArrayOutputStream()
        val buf = ByteArray(16384)
        while (!d.finished()) { val n = d.deflate(buf); z.write(buf, 0, n) }
        d.end()
        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(), 0x0D, 0x0A, 0x1A, 0x0A))
        val ihdr = ByteArrayOutputStream().also { DataOutputStream(it).apply { writeInt(w); writeInt(h); writeByte(8); writeByte(6); writeByte(0); writeByte(0); writeByte(0) } }.toByteArray()
        parca(out, "IHDR", ihdr)
        parca(out, "IDAT", z.toByteArray())
        parca(out, "IEND", ByteArray(0))
        return out.toByteArray()
    }

    private fun parca(out: ByteArrayOutputStream, tur: String, veri: ByteArray) {
        val d = DataOutputStream(out)
        d.writeInt(veri.size)
        val t = tur.toByteArray(Charsets.US_ASCII)
        d.write(t); d.write(veri)
        val crc = CRC32(); crc.update(t); crc.update(veri)
        d.writeInt(crc.value.toInt())
    }

    /** Yalnız bu kodlayıcının ve tools/piksel-ornekler betiğinin yazdığı PNG'leri okur (RGBA 8 bit, filtre 0-4). Testler için. */
    fun coz(b: ByteArray): Triple<IntArray, Int, Int> {
        val inp = java.io.DataInputStream(b.inputStream())
        inp.skipBytes(8)
        var w = 0; var h = 0
        val idat = ByteArrayOutputStream()
        while (true) {
            val n = inp.readInt()
            val t = ByteArray(4).also { inp.readFully(it) }.toString(Charsets.US_ASCII)
            val v = ByteArray(n).also { inp.readFully(it) }
            inp.readInt()
            when (t) {
                "IHDR" -> { val d = java.io.DataInputStream(v.inputStream()); w = d.readInt(); h = d.readInt(); require(d.readByte().toInt() == 8 && d.readByte().toInt() == 6) { "Yalnız RGBA 8 bit" } }
                "IDAT" -> idat.write(v)
                "IEND" -> break
            }
        }
        val inf = java.util.zip.Inflater()
        inf.setInput(idat.toByteArray())
        val satir = 1 + w * 4
        val ham = ByteArray(h * satir)
        var o = 0
        while (o < ham.size && !inf.finished()) { val k = inf.inflate(ham, o, ham.size - o); if (k == 0 && inf.needsInput()) break; o += k }
        inf.end()
        val px = IntArray(w * h)
        val onceki = ByteArray(w * 4); val simdi = ByteArray(w * 4)
        for (y in 0 until h) {
            val f = ham[y * satir].toInt()
            for (i in 0 until w * 4) {
                val x = ham[y * satir + 1 + i].toInt() and 0xFF
                val a = if (i >= 4) simdi[i - 4].toInt() and 0xFF else 0
                val bb = onceki[i].toInt() and 0xFF
                val c = if (i >= 4) onceki[i - 4].toInt() and 0xFF else 0
                val v = when (f) {
                    0 -> x; 1 -> x + a; 2 -> x + bb; 3 -> x + (a + bb) / 2
                    4 -> { val p = a + bb - c; val pa = kotlin.math.abs(p - a); val pb = kotlin.math.abs(p - bb); val pc = kotlin.math.abs(p - c); x + if (pa <= pb && pa <= pc) a else if (pb <= pc) bb else c }
                    else -> x
                }
                simdi[i] = v.toByte()
            }
            for (x in 0 until w) {
                val r = simdi[x * 4].toInt() and 0xFF; val g = simdi[x * 4 + 1].toInt() and 0xFF; val bl = simdi[x * 4 + 2].toInt() and 0xFF; val al = simdi[x * 4 + 3].toInt() and 0xFF
                px[y * w + x] = if (al == 0) 0 else Renk.argb(al, r, g, bl)
            }
            System.arraycopy(simdi, 0, onceki, 0, simdi.size)
        }
        return Triple(px, w, h)
    }
}
