package com.hydrabon.murekkep.piksel

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.util.Base64
import java.util.zip.Deflater
import java.util.zip.Inflater

/*
 * Pixel+ proje modeli (saf Kotlin): katmanlar, kareler, etiketli animasyonlar, pivot, palet.
 * Her kare, her katman için bir hücre (IntArray, ARGB, genişlik*yükseklik) taşır.
 * Hücreler "yazarken kopyala" ile kullanılır: geri al anlık görüntüleri dizileri paylaşır,
 * çizim başlamadan önce [hucreYazilabilir] hücrenin kopyasını koyar (GecmisYigini.kt).
 *
 * Dosya: <ad>.hrnpix (tek JSON dosyası; hücreler sıkıştırılmış ARGB, base64).
 */

const val PIKSEL_UZANTI = ".hrnpix"
const val SAYDAM = 0
const val EN_FAZLA_KATMAN = 16
const val EN_FAZLA_KARE = 256

val TURLER = listOf("karakter", "boss", "karo", "portre", "efekt", "arka-plan")
val HAZIR_ETIKETLER = listOf("bekle", "kos", "yuru", "zipla", "dus", "saldiri1", "saldiri2", "hasar", "olum")

/**
 * [iz] = "İz katmanı" (Fotoğraftan piksel): yarı saydam görünür, kilitlidir, çıktıya (sprite sheet, kontrol) girmez.
 * [kilitli] katmana çizilmez.
 */
class Katman(var ad: String, var gorunur: Boolean = true, var opaklik: Int = 255, var iz: Boolean = false, var kilitli: Boolean = false) {
    fun kopya() = Katman(ad, gorunur, opaklik, iz, kilitli)
}

/** [pivot] kare başına isteğe bağlı ayak noktası (null = animasyonun/projenin pivotu). */
class Kare(var sureMs: Int, val hucreler: MutableList<IntArray>, var pivot: IntArray? = null) {
    /** Yüzeysel kopya: hücre dizileri paylaşılır (geri al için). */
    fun yuzeysel() = Kare(sureMs, hucreler.toMutableList(), pivot?.copyOf())
    fun derin() = Kare(sureMs, hucreler.map { it.copyOf() }.toMutableList(), pivot?.copyOf())
}

class Etiket(var ad: String, var ilk: Int, var son: Int, var dongu: Boolean = true, var pivot: IntArray? = null) {
    fun kopya() = Etiket(ad, ilk, son, dongu, pivot?.copyOf())
    fun icerir(k: Int) = k in ilk..son
}

class PikselProje(var ad: String, val w: Int, val h: Int) {
    var tur: String = "karakter"
    var duzen: String = "satir"
    val katmanlar = ArrayList<Katman>()
    val kareler = ArrayList<Kare>()
    val etiketler = ArrayList<Etiket>()
    var pivot: IntArray? = null
    /** Renkler; ilk kutu her zaman saydam (0). */
    val palet = ArrayList<Int>().apply { add(SAYDAM) }
    var paletAdi: String = "oyun-paleti"
    /** Ödev ya da rehber bağlamı: "ders:ders-01", "rehber:1-yuvarlak" (yoksa null). */
    var gorev: String? = null
    var aktifKatman = 0
    var aktifKare = 0

    val boyut get() = w * h

    fun bosHucre() = IntArray(w * h)

    fun katmanEkle(ad: String = yeniKatmanAdi(), konum: Int = katmanlar.size): Int {
        require(katmanlar.size < EN_FAZLA_KATMAN) { "En fazla $EN_FAZLA_KATMAN katman" }
        val k = konum.coerceIn(0, katmanlar.size)
        katmanlar.add(k, Katman(ad))
        for (kare in kareler) kare.hucreler.add(k, bosHucre())
        if (aktifKatman >= k && katmanlar.size > 1) aktifKatman++ // etkin katman aynı katman kalsın
        return k
    }

    /** "Katman N": kullanılmayan ilk numara (silinip eklenince aynı ad iki kez çıkmasın). */
    fun yeniKatmanAdi(): String {
        var n = katmanlar.size + 1
        while (katmanlar.any { it.ad == "Katman $n" }) n++
        return "Katman $n"
    }

    /** [i] katmanının (bütün kareleriyle) kopyasını hemen üstüne koyar; yeni katmanın sırasını döndürür. */
    fun katmanCogalt(i: Int): Int {
        require(katmanlar.size < EN_FAZLA_KATMAN) { "En fazla $EN_FAZLA_KATMAN katman" }
        require(i in katmanlar.indices)
        val kopya = katmanlar[i].kopya().also { it.ad = kopyaAdi(it.ad) }
        katmanlar.add(i + 1, kopya)
        for (k in kareler) k.hucreler.add(i + 1, k.hucreler[i].copyOf())
        aktifKatman = i + 1
        return i + 1
    }

    private fun kopyaAdi(ad: String): String {
        val kok = ad.replace(Regex(" kopya( [0-9]+)?$"), "")
        var aday = "$kok kopya"
        var n = 2
        while (katmanlar.any { it.ad == aday }) aday = "$kok kopya ${n++}"
        return aday
    }

    /** Geçersiz [i] (ör. ekranda bir önceki çizimden kalan sıra numarası) sessizce yok sayılır. */
    fun katmanSil(i: Int) {
        if (katmanlar.size <= 1 || i !in katmanlar.indices) return
        katmanlar.removeAt(i)
        for (k in kareler) k.hucreler.removeAt(i)
        // silinen etkin katmansa yerine aynı sıradaki (en üstteyse altındaki) geçer; altta bir katman silinirse etkin katman aynı kalır
        if (aktifKatman > i) aktifKatman--
        aktifKatman = aktifKatman.coerceIn(0, katmanlar.size - 1)
    }

    /** Katmanı [i]'den [j]'ye taşır; etkin katman (hangisiyse) etkin kalır. */
    fun katmanTasi(i: Int, j: Int) {
        if (i == j || i !in katmanlar.indices || j !in katmanlar.indices) return
        val aktif = katmanlar.getOrNull(aktifKatman)
        katmanlar.add(j, katmanlar.removeAt(i))
        for (k in kareler) k.hucreler.add(j, k.hucreler.removeAt(i))
        aktifKatman = katmanlar.indexOfFirst { it === aktif }.coerceAtLeast(0)
    }

    /** [i] katmanını altındaki (i-1) katmanla birleştirir (saydamlık uygulanır). */
    fun asagiBirlestir(i: Int) {
        if (i <= 0 || i >= katmanlar.size || katmanlar[i].iz || katmanlar[i - 1].iz) return
        val ust = katmanlar[i]
        val alt = katmanlar[i - 1]
        for (k in kareler) {
            val a = k.hucreler[i - 1].copyOf()
            val u = k.hucreler[i]
            for (p in a.indices) {
                // alt katmanın kendi saydamlığı birleşimde piksele işlenir
                val altP = carpAlfa(a[p], alt.opaklik)
                a[p] = if (ust.gorunur) Renk.ustuneKoy(altP, carpAlfa(u[p], ust.opaklik)) else altP
            }
            k.hucreler[i - 1] = a
            k.hucreler.removeAt(i)
        }
        alt.opaklik = 255
        katmanlar.removeAt(i)
        aktifKatman = i - 1
    }

    fun kareEkle(konum: Int = kareler.size, sureMs: Int = kareler.getOrNull(aktifKare)?.sureMs ?: 120): Int {
        require(kareler.size < EN_FAZLA_KARE) { "En fazla $EN_FAZLA_KARE kare" }
        kareler.add(konum, Kare(sureMs, MutableList(katmanlar.size) { bosHucre() }))
        etiketleriKaydir(konum, +1)
        return konum
    }

    fun kareKopyala(i: Int): Int {
        require(kareler.size < EN_FAZLA_KARE) { "En fazla $EN_FAZLA_KARE kare" }
        kareler.add(i + 1, kareler[i].derin())
        etiketleriKaydir(i + 1, +1, genislet = true)
        return i + 1
    }

    fun kareSil(i: Int) {
        if (kareler.size <= 1 || i !in kareler.indices) return
        kareler.removeAt(i)
        val kalan = ArrayList<Etiket>()
        for (e in etiketler) {
            if (e.ilk == i && e.son == i) continue // tek karelik etiket kareyle gider
            if (e.ilk > i) e.ilk--
            if (e.son >= i) e.son--
            kalan += e
        }
        etiketler.clear(); etiketler += kalan
        aktifKare = aktifKare.coerceIn(0, kareler.size - 1)
    }

    /** Kareyi [i]'den [j]'ye taşır. Etiket aralıkları kare numarasıyla kalır (içerik kayar). */
    fun kareTasi(i: Int, j: Int) {
        if (i == j || i !in kareler.indices || j !in kareler.indices) return
        kareler.add(j, kareler.removeAt(i))
        aktifKare = j
    }

    private fun etiketleriKaydir(konum: Int, d: Int, genislet: Boolean = false) {
        for (e in etiketler) {
            if (e.ilk >= konum) { e.ilk += d; e.son += d }
            else if (e.son >= konum - (if (genislet) 1 else 0)) e.son += d
        }
    }

    fun hucre(kare: Int = aktifKare, katman: Int = aktifKatman): IntArray = kareler[kare].hucreler[katman]

    /** Hücre ya da (katman/kare silinmişse) null; ekran önizlemeleri bununla okur, eski sıra numarası çökertmez. */
    fun hucreVarsa(kare: Int, katman: Int): IntArray? = kareler.getOrNull(kare)?.hucreler?.getOrNull(katman)

    /** Çizimden önce: hücreyi kopyasıyla değiştirir (geri al anlık görüntüsü eskisini tutar). */
    fun hucreYazilabilir(kare: Int = aktifKare, katman: Int = aktifKatman): IntArray {
        val y = kareler[kare].hucreler[katman].copyOf()
        kareler[kare].hucreler[katman] = y
        return y
    }

    /** Görünen katmanların birleşimi (katman saydamlıkları uygulanmış). İz katmanları yalnız [izDahil] ise (ekranda) girer. */
    fun birlesik(kare: Int, cikis: IntArray = IntArray(w * h), izDahil: Boolean = false): IntArray {
        java.util.Arrays.fill(cikis, 0)
        val k = kareler[kare]
        for (li in katmanlar.indices) {
            val l = katmanlar[li]
            if (!l.gorunur || l.opaklik <= 0 || (l.iz && !izDahil)) continue
            val c = k.hucreler[li]
            if (l.opaklik >= 255) { for (p in cikis.indices) if (c[p] != 0) cikis[p] = Renk.ustuneKoy(cikis[p], c[p]) }
            else for (p in cikis.indices) if (c[p] != 0) cikis[p] = Renk.ustuneKoy(cikis[p], carpAlfa(c[p], l.opaklik))
        }
        return cikis
    }

    fun etiketBul(kare: Int): Etiket? = etiketler.firstOrNull { it.icerir(kare) }

    /** Kare için geçerli pivot: kare > etiket > proje > varsayılan (alt orta). */
    fun pivotBul(kare: Int): IntArray = kareler.getOrNull(kare)?.pivot ?: etiketBul(kare)?.pivot ?: pivot ?: intArrayOf(w / 2, h - 1)

    fun kullanilanRenkler(): Set<Int> {
        val s = HashSet<Int>()
        val tmp = IntArray(w * h)
        for (k in kareler.indices) for (p in birlesik(k, tmp)) if (p ushr 24 != 0) s += p
        return s
    }

    // ------------------------------------------------------------------ dosya
    fun kaydetMetin(): String {
        val m = LinkedHashMap<String, Any?>()
        m["bicim"] = "hrnpix"
        m["surum"] = 1
        m["ad"] = ad
        m["tur"] = tur
        m["genislik"] = w
        m["yukseklik"] = h
        m["duzen"] = duzen
        m["pivot"] = pivot?.toList()
        m["paletAdi"] = paletAdi
        m["palet"] = palet.drop(1).map { Renk.hex(it) }
        m["gorev"] = gorev
        m["aktifKare"] = aktifKare
        m["aktifKatman"] = aktifKatman
        m["katmanlar"] = katmanlar.map { mapOf("ad" to it.ad, "gorunur" to it.gorunur, "opaklik" to it.opaklik, "iz" to it.iz, "kilitli" to it.kilitli) }
        m["etiketler"] = etiketler.map { e ->
            linkedMapOf<String, Any?>("ad" to e.ad, "ilk" to e.ilk, "son" to e.son, "dongu" to e.dongu).also { x -> e.pivot?.let { x["pivot"] = it.toList() } }
        }
        m["kareler"] = kareler.map { k ->
            linkedMapOf<String, Any?>("sureMs" to k.sureMs, "hucreler" to k.hucreler.map { hucreKodla(it) }).also { x -> k.pivot?.let { x["pivot"] = it.toList() } }
        }
        return Json.yaz(m, 1)
    }

    companion object {
        /** Yeni boş proje: tek katman, tek kare. */
        fun yeni(ad: String, w: Int, h: Int, palet: List<Int> = emptyList()): PikselProje {
            require(w in 1..1024 && h in 1..1024) { "Tuval boyutu 1-1024 olmalı" }
            val p = PikselProje(ad, w, h)
            p.katmanlar += Katman("Katman 1")
            p.kareler += Kare(120, mutableListOf(p.bosHucre()))
            p.palet += palet.filter { it != SAYDAM }.distinct()
            return p
        }

        fun ac(metin: String): PikselProje {
            val m = Json.nesne(metin)
            if (m.dizgiAl("bicim") != "hrnpix") throw IllegalArgumentException("Pixel+ dosyası değil")
            val w = m.sayiAl("genislik"); val h = m.sayiAl("yukseklik")
            require(w in 1..1024 && h in 1..1024) { "Tuval boyutu bozuk" }
            val p = PikselProje(m.dizgiAl("ad", "Adsız"), w, h)
            p.tur = m.dizgiAl("tur", "karakter")
            p.duzen = m.dizgiAl("duzen", "satir")
            p.pivot = m.diziAl("pivot").sayilar().takeIf { it.size == 2 }?.toIntArray()
            p.paletAdi = m.dizgiAl("paletAdi", "oyun-paleti")
            for (s in m.diziAl("palet")) (s as? String)?.let { Renk.hexOku(it) }?.let { if (it != SAYDAM) p.palet += it }
            p.gorev = m["gorev"] as? String
            for (k in m.diziAl("katmanlar").nesneler()) p.katmanlar += Katman(k.dizgiAl("ad", "Katman"), k.mantikAl("gorunur", true), k.sayiAl("opaklik", 255).coerceIn(0, 255), k.mantikAl("iz"), k.mantikAl("kilitli"))
            if (p.katmanlar.isEmpty()) p.katmanlar += Katman("Katman 1")
            for (k in m.diziAl("kareler").nesneler()) {
                val hucreler = k.diziAl("hucreler").map { (it as? String)?.let { s -> hucreCoz(s, w * h) } ?: IntArray(w * h) }.toMutableList()
                while (hucreler.size < p.katmanlar.size) hucreler += IntArray(w * h)
                while (hucreler.size > p.katmanlar.size) hucreler.removeAt(hucreler.size - 1)
                p.kareler += Kare(k.sayiAl("sureMs", 120).coerceIn(10, 10_000), hucreler, k.diziAl("pivot").sayilar().takeIf { it.size == 2 }?.toIntArray())
            }
            if (p.kareler.isEmpty()) p.kareler += Kare(120, MutableList(p.katmanlar.size) { IntArray(w * h) })
            for (e in m.diziAl("etiketler").nesneler()) {
                val ilk = e.sayiAl("ilk").coerceIn(0, p.kareler.size - 1)
                val son = e.sayiAl("son", ilk).coerceIn(ilk, p.kareler.size - 1)
                p.etiketler += Etiket(e.dizgiAl("ad", "bekle"), ilk, son, e.mantikAl("dongu", true), e.diziAl("pivot").sayilar().takeIf { it.size == 2 }?.toIntArray())
            }
            p.aktifKare = m.sayiAl("aktifKare").coerceIn(0, p.kareler.size - 1)
            p.aktifKatman = m.sayiAl("aktifKatman").coerceIn(0, p.katmanlar.size - 1)
            return p
        }

        fun hucreKodla(c: IntArray): String {
            if (c.all { it == 0 }) return ""
            val bb = ByteBuffer.allocate(c.size * 4)
            bb.asIntBuffer().put(c)
            val d = Deflater(Deflater.BEST_COMPRESSION)
            d.setInput(bb.array()); d.finish()
            val out = ByteArrayOutputStream()
            val buf = ByteArray(8192)
            while (!d.finished()) { val n = d.deflate(buf); out.write(buf, 0, n) }
            d.end()
            return Base64.getEncoder().encodeToString(out.toByteArray())
        }

        fun hucreCoz(s: String, n: Int): IntArray {
            if (s.isEmpty()) return IntArray(n)
            val inf = Inflater()
            inf.setInput(Base64.getDecoder().decode(s))
            val ham = ByteArray(n * 4)
            var o = 0
            while (o < ham.size && !inf.finished()) { val k = inf.inflate(ham, o, ham.size - o); if (k == 0 && (inf.needsInput() || inf.needsDictionary())) break; o += k }
            inf.end()
            val c = IntArray(n)
            ByteBuffer.wrap(ham).asIntBuffer().get(c)
            return c
        }
    }
}

/** ARGB'nin alfasını katman saydamlığıyla çarpar. */
fun carpAlfa(c: Int, opaklik: Int): Int {
    if (opaklik >= 255) return c
    val a = (c ushr 24) * opaklik / 255
    return if (a == 0) 0 else (a shl 24) or (c and 0xFFFFFF)
}

object Renk {
    fun a(c: Int) = c ushr 24
    fun r(c: Int) = (c shr 16) and 0xFF
    fun g(c: Int) = (c shr 8) and 0xFF
    fun b(c: Int) = c and 0xFF
    fun argb(a: Int, r: Int, g: Int, b: Int) = (a shl 24) or (r shl 16) or (g shl 8) or b

    /** src'yi dst'nin üstüne koyar (normal karışım). */
    fun ustuneKoy(dst: Int, src: Int): Int {
        val sa = src ushr 24
        if (sa == 255) return src
        if (sa == 0) return dst
        val da = dst ushr 24
        if (da == 0) return src
        val oa = sa + da * (255 - sa) / 255
        fun kanal(s: Int, d: Int) = ((s * sa + d * da * (255 - sa) / 255) / oa).coerceIn(0, 255)
        return argb(oa, kanal(r(src), r(dst)), kanal(g(src), g(dst)), kanal(b(src), b(dst)))
    }

    fun hex(c: Int): String = if (a(c) == 255) "%06x".format(c and 0xFFFFFF) else "%08x".format(c.toLong() and 0xFFFFFFFFL).let { it.substring(2) + it.substring(0, 2) }

    /** "1a1c2c", "#1a1c2c" ya da "1a1c2cff" (RRGGBBAA). */
    fun hexOku(s: String): Int? {
        val t = s.trim().removePrefix("#").lowercase()
        return when (t.length) {
            6 -> t.toLongOrNull(16)?.let { (0xFF000000L or it).toInt() }
            8 -> t.toLongOrNull(16)?.let { val rgb = (it ushr 8).toInt(); val al = (it and 0xFF).toInt(); if (al == 0) SAYDAM else (al shl 24) or rgb }
            else -> null
        }
    }

    /** Algısal parlaklık 0..1. */
    fun parlaklik(c: Int): Double = (0.299 * r(c) + 0.587 * g(c) + 0.114 * b(c)) / 255.0

    /** HSV: ton 0..360, doygunluk 0..1, değer 0..1. */
    fun hsv(c: Int): DoubleArray {
        val rr = r(c) / 255.0; val gg = g(c) / 255.0; val bb = b(c) / 255.0
        val mx = maxOf(rr, gg, bb); val mn = minOf(rr, gg, bb); val d = mx - mn
        val ton = when {
            d == 0.0 -> 0.0
            mx == rr -> 60 * (((gg - bb) / d) % 6)
            mx == gg -> 60 * ((bb - rr) / d + 2)
            else -> 60 * ((rr - gg) / d + 4)
        }.let { if (it < 0) it + 360 else it }
        return doubleArrayOf(ton, if (mx == 0.0) 0.0 else d / mx, mx)
    }

    fun hsvdan(ton: Double, s: Double, v: Double): Int {
        val c = v * s; val x = c * (1 - kotlin.math.abs((ton / 60) % 2 - 1)); val m = v - c
        val (r1, g1, b1) = when ((ton / 60).toInt().coerceIn(0, 5)) {
            0 -> Triple(c, x, 0.0); 1 -> Triple(x, c, 0.0); 2 -> Triple(0.0, c, x)
            3 -> Triple(0.0, x, c); 4 -> Triple(x, 0.0, c); else -> Triple(c, 0.0, x)
        }
        fun k(v: Double) = ((v + m) * 255).toInt().coerceIn(0, 255)
        return argb(255, k(r1), k(g1), k(b1))
    }

    /** İki ton arasındaki en kısa açı farkı. */
    fun tonFarki(a: Double, b: Double): Double { val d = kotlin.math.abs(a - b) % 360; return if (d > 180) 360 - d else d }
}

/** .hex palet dosyası: her satır bir renk (ör. 1a1c2c). Saydam yazılmaz; okurken ilk kutuya saydam konur. */
object HexPalet {
    fun yaz(palet: List<Int>): String = palet.filter { it != SAYDAM }.joinToString("\n") { Renk.hex(it) } + "\n"
    fun oku(metin: String): List<Int> {
        val l = ArrayList<Int>()
        l += SAYDAM
        for (s in metin.lineSequence()) {
            val t = s.substringBefore(';').trim()
            if (t.isEmpty()) continue
            Renk.hexOku(t)?.let { if (it != SAYDAM && it !in l) l += it }
        }
        return l
    }

    /** Pixel+ ilk açılışta oyun paleti yoksa bunu kullanır: 4 rampalı, ton kaydırmalı 32 renk (HRN için çizildi). */
    val VARSAYILAN: List<Int> = listOf(
        "0e0e14", "2a2433", "4b4559", "7c7891", "b3b1c4", "f2f0eb",          // gri-mor nötr
        "3b1d1a", "6e2c22", "a8452c", "e07a3a", "f5b36b", "fde3a7",          // sıcak (turuncu)
        "1a2140", "283a73", "3b5bdb", "5c8de6", "93c5f2", "d4ecfa",          // soğuk (mavi)
        "1d2e24", "2f5236", "4c7d3a", "86b34a", "c6dc78",                    // yeşil
        "3a1838", "6a2c5e", "a84a8c", "e48fc6",                              // mor-pembe
        "5a2a1e", "8f5a3c", "c48a5c", "e8c39e",                              // ten
        "e5484d",                                                            // kırmızı vurgu
    ).map { Renk.hexOku(it)!! }
}
