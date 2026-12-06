package com.hydrabon.murekkep

import com.hydrabon.murekkep.piksel.Cikti
import com.hydrabon.murekkep.piksel.Etiket
import com.hydrabon.murekkep.piksel.FotoAyar
import com.hydrabon.murekkep.piksel.FotoPiksel
import com.hydrabon.murekkep.piksel.GecmisYigini
import com.hydrabon.murekkep.piksel.HexPalet
import com.hydrabon.murekkep.piksel.Icerik
import com.hydrabon.murekkep.piksel.Json
import com.hydrabon.murekkep.piksel.Kontrol
import com.hydrabon.murekkep.piksel.KontrolKurali
import com.hydrabon.murekkep.piksel.PikselProje
import com.hydrabon.murekkep.piksel.Png
import com.hydrabon.murekkep.piksel.Renk
import com.hydrabon.murekkep.piksel.SAYDAM
import com.hydrabon.murekkep.piksel.Seviye
import com.hydrabon.murekkep.piksel.SiraliKayit
import com.hydrabon.murekkep.piksel.Tuval
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PikselTest {
    private val KIRMIZI = 0xFFE5484D.toInt()
    private val MAVI = 0xFF3B5BDB.toInt()
    private val SIYAH = 0xFF0E0E14.toInt()
    private val SARI = 0xFFF5B36B.toInt()

    private fun proje(w: Int = 16, h: Int = 16) = PikselProje.yeni("deneme", w, h)

    private fun daire(p: PikselProje, renk: Int, kare: Int = 0) {
        val c = p.hucreYazilabilir(kare, 0)
        Tuval(c, p.w, p.h).elips(2, 2, p.w - 3, p.h - 3, renk, dolu = true)
    }

    // ---------------------------------------------------------------- proje dosyası
    @Test fun projeKaydetAc() {
        val p = proje()
        p.palet += listOf(KIRMIZI, MAVI)
        daire(p, KIRMIZI)
        p.katmanEkle("ust")
        p.kareKopyala(0)
        p.etiketler += Etiket("bekle", 0, 1, true)
        p.pivot = intArrayOf(8, 15)
        p.katmanlar[1].iz = true; p.katmanlar[1].kilitli = true
        val q = PikselProje.ac(p.kaydetMetin())
        assertEquals(16, q.w); assertEquals(2, q.katmanlar.size); assertEquals(2, q.kareler.size)
        assertTrue(q.katmanlar[1].iz && q.katmanlar[1].kilitli)
        assertEquals(listOf(SAYDAM, KIRMIZI, MAVI), q.palet)
        assertTrue(p.hucre(1, 0).contentEquals(q.hucre(1, 0)))
        assertEquals("bekle", q.etiketler[0].ad); assertEquals(1, q.etiketler[0].son)
        assertEquals(listOf(8, 15), q.pivot!!.toList())
    }

    @Test fun izKatmaniCiktiyaGirmez() {
        val p = proje()
        daire(p, KIRMIZI)
        val iz = p.katmanEkle("İz")
        p.katmanlar[iz].iz = true
        java.util.Arrays.fill(p.hucreYazilabilir(0, iz), MAVI)
        assertFalse(p.birlesik(0).any { it == MAVI })
        assertTrue(p.birlesik(0, izDahil = true).any { it == MAVI })
    }

    @Test fun geriAlYuzAdim() {
        val p = proje()
        val g = GecmisYigini()
        repeat(150) { i -> g.kaydet(p); p.hucreYazilabilir()[i % 256] = KIRMIZI }
        var n = 0
        while (g.geriAl(p)) n++
        assertTrue("en az 100 adım geri alınmalı ($n)", n >= 100)
        assertTrue(g.yinele(p))
    }

    @Test fun kovaVeAyna() {
        val p = proje(8, 8)
        val t = Tuval(p.hucreYazilabilir(), 8, 8)
        t.dikdortgen(0, 0, 7, 7, SIYAH, dolu = false)
        t.doldur(3, 3, KIRMIZI)
        assertEquals(KIRMIZI, t.al(4, 4)); assertEquals(SIYAH, t.al(0, 0))
        t.ayna = true
        t.koy(1, 1, MAVI)
        assertEquals(MAVI, t.al(6, 1))
        t.doldur(0, 0, SARI, bitisik = false)
        assertEquals(SARI, t.al(7, 7))
    }

    @Test fun daireSimetrikVeTemizHat() {
        val dolu = Tuval.elipsNoktalari(2, 2, 13, 13, dolu = true).toSet()
        for ((x, y) in dolu) { assertTrue((15 - x to y) in dolu); assertTrue((x to 15 - y) in dolu) }
        val c = IntArray(256)
        for ((x, y) in Tuval.elipsNoktalari(2, 2, 13, 13, dolu = false)) c[y * 16 + x] = SIYAH
        val (blok, lk) = Kontrol.ciftHat(c, 16, 16)
        assertTrue("2x2 yok", blok.isEmpty()); assertTrue("L köşe yok: ${lk.size}", lk.isEmpty())
        assertTrue("kapalı halka", Kontrol.kapaliBosluklar(c, 16, 16).isNotEmpty())
    }

    @Test fun hexPalet() {
        val l = HexPalet.oku("1a1c2c\n#ff0000\n; yorum\n\nzz\n")
        assertEquals(SAYDAM, l[0]); assertEquals(3, l.size)
        assertEquals("1a1c2c\nff0000\n", HexPalet.yaz(l))
    }

    // ---------------------------------------------------------------- çıktı (§6)
    @Test fun spriteSayfasiVeJson() {
        val p = proje(48, 48)
        p.tur = "karakter"
        daire(p, KIRMIZI)
        repeat(5) { p.kareKopyala(p.kareler.size - 1) }
        for (k in 0..3) p.kareler[k].sureMs = 150
        for (k in 4..9.coerceAtMost(p.kareler.size - 1)) p.kareler[k].sureMs = 60
        p.etiketler += Etiket("bekle", 0, 3, true)
        p.etiketler += Etiket("saldiri1", 4, 5, false)
        p.pivot = intArrayOf(24, 46)
        val s = Cikti.spriteSayfasi(p, "kahraman", 3)
        val (px, w, h) = Png.coz(s.png)
        assertEquals(48 * 6, w); assertEquals(48, h)
        assertTrue(px.contentEquals(Cikti.sayfaPikselleri(p).first))
        val m = Json.nesne(s.json)
        assertEquals(listOf("ad", "tur", "kareGenislik", "kareYukseklik", "duzen", "pivot", "animasyonlar", "palet", "surum"), m.keys.toList())
        assertEquals("kahraman", m["ad"]); assertEquals("satir", m["duzen"]); assertEquals(3L, m["surum"])
        assertEquals(listOf(24L, 46L), m["pivot"])
        @Suppress("UNCHECKED_CAST") val a = m["animasyonlar"] as List<Map<String, Any?>>
        assertEquals("bekle", a[0]["ad"]); assertEquals(0L, a[0]["ilk"]); assertEquals(3L, a[0]["son"])
        assertEquals(listOf(150L, 150L, 150L, 150L), a[0]["sureMs"]); assertEquals(true, a[0]["dongu"])
        assertEquals(listOf(60L, 60L), a[1]["sureMs"]); assertEquals(false, a[1]["dongu"])
        assertEquals("oyun-paleti", m["palet"])
    }

    @Test fun buyutulmusKareBulaniklikYok() {
        val p = proje(4, 4)
        p.hucreYazilabilir()[0] = KIRMIZI
        val (px, w, _) = Png.coz(Cikti.buyutulmusKare(p, 0, 8))
        assertEquals(32, w)
        assertEquals(KIRMIZI, px[7 * 32 + 7]); assertEquals(0, px[8 * 32 + 8])
        assertEquals(2, px.toSet().size)
    }

    @Test fun dosyaAdi() {
        assertEquals("rehber-kirby", Cikti.dosyaAdi("Rehber - Kirby"))
        assertEquals("odev-1-kucuk-nesne", Cikti.dosyaAdi("Ödev 1 - Küçük nesne"))
    }

    @Test fun genisSatirIzgarayaGecer() {
        val p = proje(256, 8)
        repeat(19) { p.kareEkle() }
        val m = Json.nesne(Cikti.meta(p, "genis", 1))
        assertEquals("izgara", m["duzen"]); assertEquals(5L, m["sutun"])
    }

    // ---------------------------------------------------------------- kontrol
    @Test fun kontrolTuvalOlcusu() {
        val p = proje(32, 32); daire(p, KIRMIZI)
        val s = Kontrol.calistir(p, KontrolKurali(genislik = 16, yukseklik = 16))
        assertFalse(s.gecti)
    }

    @Test fun kontrolBosTuval() {
        assertFalse(Kontrol.calistir(proje(), KontrolKurali(16, 16, tekRenk = true)).gecti)
    }

    @Test fun kontrolRenkSayisi() {
        val p = proje(); daire(p, KIRMIZI)
        val c = p.hucreYazilabilir(); c[8 * 16 + 8] = MAVI; c[8 * 16 + 9] = SARI; c[9 * 16 + 8] = SIYAH; c[9 * 16 + 9] = 0xFF00FF00.toInt()
        assertFalse(Kontrol.calistir(p, KontrolKurali(16, 16, enFazlaRenk = 4)).gecti)
        assertTrue(Kontrol.calistir(p, KontrolKurali(16, 16, enFazlaRenk = 5, yetim = Seviye.TAMAM)).gecti)
        assertFalse(Kontrol.calistir(p, KontrolKurali(16, 16, enAzRenk = 6)).gecti)
    }

    @Test fun kontrolYetimUyariAmaGecer() {
        val p = proje(); daire(p, KIRMIZI)
        p.hucreYazilabilir()[6 * 16 + 6] = SIYAH // göz parıltısı gibi tek piksel
        val s = Kontrol.calistir(p, KontrolKurali(16, 16))
        assertTrue(s.gecti)
        val m = s.maddeler.first { it.seviye == Seviye.UYARI }
        assertEquals(listOf(0, 6, 6), m.pikseller.single().toList())
        assertFalse(Kontrol.calistir(p, KontrolKurali(16, 16, yetim = Seviye.HATA)).gecti)
    }

    @Test fun kontrolSiluetTekRenkVeBoy() {
        val p = proje(); daire(p, SIYAH)
        assertTrue(Kontrol.calistir(p, KontrolKurali(16, 16, tekRenk = true, boy = 10..14)).gecti)
        assertFalse(Kontrol.calistir(p, KontrolKurali(16, 16, boy = 14..16)).gecti)
        p.hucreYazilabilir()[8 * 16 + 8] = KIRMIZI
        val s = Kontrol.calistir(p, KontrolKurali(16, 16, tekRenk = true, yetim = Seviye.TAMAM))
        assertFalse(s.gecti)
        assertEquals(listOf(0, 8, 8), s.isaretler.single().toList())
    }

    @Test fun kontrolCiftHat() {
        val p = proje(); daire(p, KIRMIZI)
        val c = p.hucre()
        // temiz 1 px hat: dairenin kenarı siyah
        val kenar = Kontrol.halkaRenkleri(c, 16, 16)
        assertEquals(setOf(KIRMIZI), kenar)
        val y = p.hucreYazilabilir()
        for (i in y.indices) if (y[i] != 0) {
            val x = i % 16; val yy = i / 16
            val dis = listOf(x - 1 to yy, x + 1 to yy, x to yy - 1, x to yy + 1).any { (a, b) -> a !in 0..15 || b !in 0..15 || c[b * 16 + a] == 0 }
            if (dis) y[i] = SIYAH
        }
        val temiz = Kontrol.ciftHat(y, 16, 16)
        assertTrue("temiz hatta 2x2 blok olmamalı", temiz.first.isEmpty())
        assertTrue(Kontrol.hatVarMi(y, 16, 16))
        assertFalse("hatsız dolu daire", Kontrol.hatVarMi(c, 16, 16))
        // üst kenarı iki kat kalın yap
        for (x in 5..10) { y[3 * 16 + x] = SIYAH; y[4 * 16 + x] = SIYAH }
        val s = Kontrol.calistir(p, KontrolKurali(16, 16, ciftHat = true, yetim = Seviye.TAMAM))
        assertFalse(s.gecti)
    }

    @Test fun kontrolKapaliBosAlan() {
        val p = proje(); daire(p, KIRMIZI)
        p.hucreYazilabilir()[8 * 16 + 8] = SAYDAM
        val s = Kontrol.calistir(p, KontrolKurali(16, 16, bosAlan = Seviye.UYARI))
        assertTrue(s.gecti)
        assertEquals(listOf(0, 8, 8), s.isaretler.single().toList())
        assertFalse(Kontrol.calistir(p, KontrolKurali(16, 16, bosAlan = Seviye.HATA)).gecti)
    }

    @Test fun kontrolAnimasyon() {
        val p = proje(); daire(p, KIRMIZI)
        p.kareKopyala(0)
        val k = KontrolKurali(16, 16, kareSayisi = 2..2, farkliKareler = true, sureMs = 100..300)
        assertFalse("aynı kareler", Kontrol.calistir(p, k).gecti)
        com.hydrabon.murekkep.piksel.SecimIslem.kaydir(p.hucreYazilabilir(1, 0), 16, 16, 0, 1)
        assertTrue(Kontrol.calistir(p, k).gecti)
        p.kareler[1].sureMs = 900
        assertFalse(Kontrol.calistir(p, k).gecti)
        p.kareler[1].sureMs = 120; p.kareEkle()
        assertFalse(Kontrol.calistir(p, k).gecti)
    }

    @Test fun kontrolPaletVeSeciciHat() {
        val p = proje(); p.palet += listOf(KIRMIZI, MAVI)
        assertFalse(Kontrol.calistir(p, KontrolKurali(16, 16, paletRenk = 6..10)).gecti)
        p.palet += listOf(SIYAH, SARI, 0xFF112233.toInt(), 0xFF445566.toInt())
        assertTrue(Kontrol.calistir(p, KontrolKurali(16, 16, paletRenk = 6..10)).gecti)
        daire(p, KIRMIZI)
        assertFalse(Kontrol.calistir(p, KontrolKurali(16, 16, halkaEnAzRenk = 2)).gecti)
    }

    @Test fun kontrolKuraliJsondan() {
        val k = KontrolKurali.oku(Json.nesne("""{"enFazlaRenk":4,"yetim":"hata","ciftHat":true,"kareSayisi":[3,3],"boy":[12,16],"bosAlan":"uyari"}"""), 16, 16)
        assertEquals(4, k.enFazlaRenk); assertEquals(Seviye.HATA, k.yetim); assertTrue(k.ciftHat)
        assertEquals(3..3, k.kareSayisi); assertEquals(12..16, k.boy); assertEquals(Seviye.UYARI, k.bosAlan)
    }

    // ---------------------------------------------------------------- fotoğraftan piksel
    /** Gürültülü, renkli "fotoğraf": düz arka plan üstünde degrade bir daire. */
    private fun foto(w: Int = 200, h: Int = 150): IntArray {
        val r = java.util.Random(7)
        return IntArray(w * h) { i ->
            val x = i % w; val y = i / w
            val dx = x - 100.0; val dy = y - 75.0
            if (dx * dx + dy * dy < 55.0 * 55.0) Renk.argb(255, (x + r.nextInt(20)).coerceIn(0, 255), (y + 60).coerceIn(0, 255), 255 - x.coerceIn(0, 255))
            else Renk.argb(255, 240 + r.nextInt(6), 240 + r.nextInt(6), 236 + r.nextInt(6))
        }
    }

    @Test fun fotoRenkSiniriVeBoyut() {
        for (k in listOf(2, 5, 16, 32)) {
            val s = FotoPiksel.cevir(foto(), 200, 150, intArrayOf(0, 0, 200, 150), FotoAyar(32, 32, renkSayisi = k))
            assertEquals(32, s.w); assertEquals(24, s.h); assertEquals(32 * 24, s.px.size)
            val renk = s.px.filter { it ushr 24 != 0 }.toSet()
            assertTrue("$k renk sınırı aşıldı: ${renk.size}", renk.size <= k)
            assertTrue(s.px.all { it ushr 24 == 0 || it ushr 24 == 255 })
        }
        // kare kırpma → kare sonuç
        val kare = FotoPiksel.cevir(foto(), 200, 150, intArrayOf(25, 0, 150, 150), FotoAyar(48, 48, renkSayisi = 8, dither = true))
        assertEquals(48, kare.w); assertEquals(48, kare.h)
        assertTrue(kare.px.filter { it ushr 24 != 0 }.toSet().size <= 8)
    }

    @Test fun fotoBolgeOrtalamasi() {
        // 2x2 dama → 1x1: ortalama gri (bulanık değil, tam ortalama)
        val src = intArrayOf(0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt(), 0xFF000000.toInt())
        val o = FotoPiksel.kucult(src, 2, 2, 0, 0, 2, 2, 1, 1)
        assertTrue(kotlin.math.abs(Renk.r(o[0]) - 128) <= 1)
    }

    @Test fun fotoArkaPlanSaydamVeHat() {
        val s = FotoPiksel.cevir(foto(), 200, 150, intArrayOf(0, 0, 200, 150), FotoAyar(40, 40, renkSayisi = 6, arkaPlanTemizle = true, tolerans = 20, disHat = true))
        assertEquals(0, s.px[0]); assertEquals(0, s.px[s.w - 1]); assertEquals(0, s.px[s.px.size - 1])
        val orta = s.px[(s.h / 2) * s.w + s.w / 2]
        assertTrue("ortadaki nesne opak kalmalı", orta ushr 24 == 255)
        assertTrue(s.px.filter { it ushr 24 != 0 }.toSet().size <= 6)
        // dış hat: saydama değen her opak piksel en koyu renk
        val koyu = s.palet.minByOrNull { Renk.parlaklik(it) }
        for (y in 0 until s.h) for (x in 0 until s.w) {
            val c = s.px[y * s.w + x]
            if (c == 0) continue
            val kenar = listOf(x - 1 to y, x + 1 to y, x to y - 1, x to y + 1).any { (a, b) -> a in 0 until s.w && b in 0 until s.h && s.px[b * s.w + a] == 0 }
            if (kenar) assertEquals(koyu, c)
        }
    }

    @Test fun fotoPaleteEsler() {
        val palet = listOf(SAYDAM, KIRMIZI, MAVI, SIYAH)
        val s = FotoPiksel.cevir(foto(), 200, 150, intArrayOf(0, 0, 200, 150), FotoAyar(64, 64, palet = palet, dither = true))
        assertTrue(s.px.all { it == 0 || it in palet })
        val yer = FotoPiksel.yerlestir(s, 96, 96)
        assertEquals(96 * 96, yer.size)
        assertEquals(s.px.count { it != 0 }, yer.count { it != 0 })
    }

    @Test fun fotoIzKatmaniVeCizimOlarak() {
        val s = FotoPiksel.cevir(foto(), 200, 150, intArrayOf(25, 0, 150, 150), FotoAyar(32, 32, renkSayisi = 6))
        val p = proje(32, 32); p.kareEkle()
        FotoPiksel.projeyeEkle(p, s, iz = true)
        assertEquals(3, p.katmanlar.size)
        assertTrue(p.katmanlar[1].iz && p.katmanlar[1].kilitli); assertEquals(2, p.aktifKatman)
        assertTrue("iz katmanı çıktıya girmez", Cikti.sayfaPikselleri(p).first.all { it == 0 })
        assertTrue(p.hucre(1, 1).any { it != 0 })
        val q = proje(32, 32)
        FotoPiksel.projeyeEkle(q, s, iz = false)
        assertEquals(s.px.count { it != 0 }, q.birlesik(0).count { it != 0 })
        assertTrue(s.palet.all { it in q.palet })
    }

    // ---------------------------------------------------------------- içerik dosyaları
    private fun assetKoku(): File = listOf(File("src/main/assets/pixel"), File("app/src/main/assets/pixel")).first { it.isDirectory }

    @Test fun derslerVeRehberlerOkunur() {
        val kok = assetKoku()
        val ornekler = File(kok, "ornekler").list()!!.filter { it.endsWith(".json") }.map { it.removeSuffix(".json") }.toSet()
        val dersler = File(kok, "dersler").listFiles()!!.filter { it.name.endsWith(".json") }.map { Icerik.ders(it.readText()) }
        assertEquals(6, dersler.size)
        for (d in dersler) {
            assertTrue(d.kartlar.size in 4..6)
            for (k in d.kartlar) { assertTrue("${d.id}: ${k.ornek}", k.ornek in ornekler); assertNotNull(k.soru); assertTrue(k.metin.size in 1..3) }
            val o = d.odev!!
            val p = Icerik.odevProjesi(d, o, HexPalet.VARSAYILAN)
            assertEquals(o.kareSayisi, p.kareler.size); assertEquals(o.genislik, p.w)
            assertEquals(o.etiketler.size, p.etiketler.size)
        }
        val rehberler = File(kok, "rehber").listFiles()!!.filter { it.name.endsWith(".json") }.map { Icerik.rehber(it.readText()) }.sortedBy { it.sira }
        assertEquals(listOf(16, 32, 48), rehberler.map { it.genislik })
        for (r in rehberler) for (a in r.adimlar) assertTrue("${r.id}/${a.id}", a.ornek in ornekler)
    }

    /** Rehberin her adımı, kendi özgün örnek çizimiyle kontrolden geçmeli (örnek doğruysa kontrol de doğru). */
    @Test fun rehberOrnekleriKendiKontrolundenGecer() {
        val kok = assetKoku()
        for (f in File(kok, "rehber").listFiles()!!.filter { it.name.endsWith(".json") }) {
            val r = Icerik.rehber(f.readText())
            for (a in r.adimlar) {
                if (a.kontrol.paletRenk != null) continue // palet adımının örneği şerit görseli
                val meta = Icerik.ornekMeta(File(kok, "ornekler/${a.ornek}.json").readText())
                val (px, w, _) = Png.coz(File(kok, "ornekler/${a.ornek}.png").readBytes())
                val n = w / meta.kareW
                // tek kareli adımda örneğin son karesi sonuçtur (öncekiler "önce" hâli)
                val kareler = if (a.kontrol.kareSayisi == null) listOf(n - 1) else (0 until n).toList()
                val p = PikselProje.yeni("ornek", meta.kareW, meta.kareH)
                for ((j, k) in kareler.withIndex()) {
                    if (j > 0) p.kareEkle()
                    p.kareler[j].sureMs = meta.sureMs.getOrElse(k) { 150 }
                    val c = p.hucreYazilabilir(j, 0)
                    for (y in 0 until meta.kareH) System.arraycopy(px, y * w + k * meta.kareW, c, y * meta.kareW, meta.kareW)
                }
                val s = Kontrol.calistir(p, a.kontrol)
                assertTrue("${r.id}/${a.id}: " + s.maddeler.filter { it.seviye == Seviye.HATA }.joinToString { it.metin }, s.gecti)
            }
        }
    }

    // ---------------------------------------------------------------- 2.2.1: katman silme / kayıt
    /** Katman başına ayırt edilir renk: kat i'nin (i,i) pikseli boyanır, birleşimde hangi katmanın üstte olduğu görünür. */
    private fun katmanliProje(): PikselProje {
        val p = proje(8, 8)
        p.katmanlar[0].ad = "alt"
        p.katmanEkle("orta"); p.katmanEkle("ust")
        p.kareKopyala(0)
        val renkler = listOf(KIRMIZI, MAVI, SARI)
        for (k in p.kareler.indices) for (l in 0..2) {
            val c = p.hucreYazilabilir(k, l)
            c[l * 8 + l] = renkler[l]
            c[63] = renkler[l] // aynı piksel her katmanda: birleşimde en üstteki görünmeli
        }
        return p
    }

    @Test fun katmanSilEskiNumaraCokertmez() {
        val p = katmanliProje()
        p.aktifKatman = 2
        p.katmanSil(2)
        // ekran yenilenmeden gelen ikinci dokunuş / eski önizleme numarası: çökmemeli, bir şey silmemeli
        p.katmanSil(2)
        p.katmanSil(-1)
        assertEquals(listOf("alt", "orta"), p.katmanlar.map { it.ad })
        assertTrue(p.kareler.all { it.hucreler.size == 2 })
        assertEquals(1, p.aktifKatman)
        assertNull(p.hucreVarsa(0, 2))
        assertNull(p.hucreVarsa(5, 0))
        assertNotNull(p.hucreVarsa(1, 1))
        p.kareSil(9) // geçersiz kare de çökertmez
        assertEquals(2, p.kareler.size)
        p.katmanSil(0); p.katmanSil(0) // son katman silinmez
        assertEquals(listOf("orta"), p.katmanlar.map { it.ad })
    }

    @Test fun katmanSilGeriAl() {
        val p = katmanliProje()
        val g = GecmisYigini()
        g.kaydet(p); p.katmanSil(1)
        assertEquals(listOf("alt", "ust"), p.katmanlar.map { it.ad })
        assertEquals(SARI, p.birlesik(0)[63])
        assertTrue(g.geriAl(p))
        assertEquals(listOf("alt", "orta", "ust"), p.katmanlar.map { it.ad })
        assertEquals(MAVI, p.hucre(1, 1)[9])
    }

    /** Editör akışı: değişiklik kuyruğa yazılır, hemen ardından dosya yeniden açılır (çık-gir), katman silinir, yine kaydet-aç. */
    @Test fun kaydetYukleSilAkisi() {
        val klasor = kotlin.io.path.createTempDirectory("pikselkayit").toFile()
        try {
            val f = File(klasor, "deneme.hrnpix")
            val kayit = SiraliKayit()
            val p = katmanliProje()
            kayit.kaydet(PikselProje.yeni("deneme", 8, 8).kaydetMetin(), f) // eski, tek katmanlı kayıt
            // büyük bir kayıt kuyruğa girer ve beklenmeden okunur: okuma eski (tek katmanlı) dosyayı değil bunu görmeli
            repeat(5) { kayit.sirala(p.kaydetMetin(), f) }
            val q = kayit.ac(f)
            assertEquals(listOf("alt", "orta", "ust"), q.katmanlar.map { it.ad })
            assertEquals(2, q.kareler.size)
            for (k in 0..1) for (l in 0..2) assertTrue("kare $k katman $l", p.hucre(k, l).contentEquals(q.hucre(k, l)))
            assertEquals("en üst katman üstte kalmalı", SARI, q.birlesik(0)[63])

            // açılan projede orta katmanı sil, kaydet, yeniden aç
            q.aktifKatman = 1
            q.katmanSil(1)
            kayit.sirala(q.kaydetMetin(), f)
            val r = kayit.ac(f)
            assertEquals(listOf("alt", "ust"), r.katmanlar.map { it.ad })
            assertTrue(r.kareler.all { it.hucreler.size == 2 })
            assertEquals(KIRMIZI, r.hucre(1, 0)[0])
            assertEquals(SARI, r.hucre(1, 1)[18])
            assertEquals(0, r.hucre(1, 1)[9]) // orta katmanın pikseli gitti
            assertEquals(SARI, r.birlesik(1)[63])
            assertEquals(1, r.aktifKatman)

            // yeni katman eklenip üstte çizilir, kaydedilir: sırası korunur
            r.katmanEkle("yeni", 2).also { r.hucreYazilabilir(0, it)[63] = SIYAH }
            kayit.sirala(r.kaydetMetin(), f)
            val s = kayit.ac(f)
            assertEquals(listOf("alt", "ust", "yeni"), s.katmanlar.map { it.ad })
            assertEquals(SIYAH, s.birlesik(0)[63])
            assertFalse(File(klasor, ".deneme.hrnpix.yaziliyor").exists())
        } finally { klasor.deleteRecursively() }
    }

    // ---------------------------------------------------------------- 2.2.2: katman paneli
    @Test fun katmanCogalt() {
        val p = katmanliProje()
        p.katmanlar[1].opaklik = 128; p.katmanlar[1].gorunur = false
        val j = p.katmanCogalt(1)
        assertEquals(2, j); assertEquals(2, p.aktifKatman)
        assertEquals(listOf("alt", "orta", "orta kopya", "ust"), p.katmanlar.map { it.ad })
        assertEquals(128, p.katmanlar[2].opaklik); assertFalse(p.katmanlar[2].gorunur)
        for (k in p.kareler.indices) {
            assertEquals(4, p.kareler[k].hucreler.size)
            assertTrue(p.hucre(k, 1).contentEquals(p.hucre(k, 2)))
            assertFalse("kopya ayrı dizi olmalı", p.hucre(k, 1) === p.hucre(k, 2))
        }
        p.hucre(0, 2)[0] = SIYAH
        assertEquals(KIRMIZI, p.hucre(0, 0)[0]); assertEquals(0, p.hucre(0, 1)[0]) // kopyaya çizim aslını değiştirmez
        p.katmanCogalt(2)
        assertEquals("orta kopya 2", p.katmanlar[3].ad)
        while (p.katmanlar.size < 16) p.katmanEkle()
        assertTrue(runCatching { p.katmanCogalt(0) }.isFailure) // sınır
        assertEquals(16, p.katmanlar.size)
    }

    @Test fun etkinKatmanSiraDegisinceAyniKalir() {
        val p = katmanliProje() // alt, orta, ust
        p.aktifKatman = 1 // orta
        p.katmanTasi(0, 2) // alt en üste
        assertEquals(listOf("orta", "ust", "alt"), p.katmanlar.map { it.ad })
        assertEquals("orta", p.katmanlar[p.aktifKatman].ad)
        p.katmanTasi(0, 1)
        assertEquals("orta", p.katmanlar[p.aktifKatman].ad)
        // etkin katmanın altındaki silinir: etkin aynı kalır
        p.aktifKatman = p.katmanlar.indexOfFirst { it.ad == "alt" }
        p.katmanSil(0)
        assertEquals("alt", p.katmanlar[p.aktifKatman].ad)
        // altına katman eklenir: etkin aynı kalır
        p.katmanEkle("yeni", 0)
        assertEquals("alt", p.katmanlar[p.aktifKatman].ad)
        assertEquals(listOf("yeni", "orta", "alt"), p.katmanlar.map { it.ad })
        assertTrue(p.kareler.all { it.hucreler.size == 3 })
        assertEquals(MAVI, p.hucre(1, 1)[9]) // hücreler katmanlarıyla birlikte taşınır
    }

    @Test fun yeniKatmanAdiTekrarlanmaz() {
        val p = proje()
        p.katmanEkle(); p.katmanEkle() // Katman 2, Katman 3
        p.katmanSil(1)
        p.katmanEkle()
        assertEquals(p.katmanlar.size, p.katmanlar.map { it.ad }.toSet().size)
    }

    /** Katman panelindeki her işlem (d.islem ile) tek adımda geri alınır ve yinelenir. */
    @Test fun katmanIslemleriGeriAlinir() {
        val islemler: List<Pair<String, PikselProje.() -> Unit>> = listOf(
            "gizle" to { katmanlar[1].gorunur = false },
            "kilit" to { katmanlar[1].kilitli = true },
            "ad" to { katmanlar[1].ad = "yeni ad" },
            "saydamlık" to { katmanlar[1].opaklik = 40 },
            "çoğalt" to { katmanCogalt(1) },
            "yukarı" to { katmanTasi(1, 2) },
            "aşağı" to { katmanTasi(1, 0) },
            "birleştir" to { asagiBirlestir(1) },
            "sil" to { katmanSil(1) },
            "ekle" to { katmanEkle(konum = 2) },
        )
        for ((ad, islem) in islemler) {
            val p = katmanliProje(); p.aktifKatman = 1
            val once = p.kaydetMetin()
            val g = GecmisYigini()
            g.kaydet(p); p.islem()
            val sonra = p.kaydetMetin()
            assertFalse("$ad bir şey değiştirmeli", once == sonra)
            assertTrue(g.geriAl(p))
            assertEquals("$ad geri alınmalı", once, p.kaydetMetin())
            assertTrue(g.yinele(p))
            assertEquals("$ad yinelenmeli", sonra, p.kaydetMetin())
        }
    }

    /** 2.2'de kaydedilmiş dosya (aynı biçim) ve alanları eksik eski/elle yazılmış dosya açılmaya devam eder. */
    @Test fun eskiDosyalarAcilir() {
        val dolu = PikselProje.hucreKodla(IntArray(4) { if (it == 0) KIRMIZI else 0 })
        val surum22 = """
            {
             "bicim": "hrnpix", "surum": 1, "ad": "eski", "tur": "karakter", "genislik": 2, "yukseklik": 2, "duzen": "satir",
             "pivot": null, "paletAdi": "oyun-paleti", "palet": ["e5484d"], "gorev": null, "aktifKare": 0, "aktifKatman": 1,
             "katmanlar": [
              {"ad": "Katman 1", "gorunur": true, "opaklik": 255, "iz": false, "kilitli": false},
              {"ad": "Katman 2", "gorunur": false, "opaklik": 100, "iz": false, "kilitli": true}
             ],
             "etiketler": [{"ad": "bekle", "ilk": 0, "son": 1, "dongu": true}],
             "kareler": [{"sureMs": 120, "hucreler": ["$dolu", ""]}, {"sureMs": 90, "hucreler": ["", "$dolu"]}]
            }
        """.trimIndent()
        val a = PikselProje.ac(surum22)
        assertEquals(listOf("Katman 1", "Katman 2"), a.katmanlar.map { it.ad })
        assertFalse(a.katmanlar[1].gorunur); assertTrue(a.katmanlar[1].kilitli); assertEquals(100, a.katmanlar[1].opaklik)
        assertEquals(1, a.aktifKatman)
        assertEquals(KIRMIZI, a.hucre(0, 0)[0]); assertEquals(KIRMIZI, a.hucre(1, 1)[0])
        assertEquals(90, a.kareler[1].sureMs)
        // yeni sürümün işlemleri eski dosyada çalışır, kaydedilip yine açılır
        a.katmanCogalt(0); a.katmanSil(2)
        val b = PikselProje.ac(a.kaydetMetin())
        assertEquals(listOf("Katman 1", "Katman 1 kopya"), b.katmanlar.map { it.ad })
        assertEquals(KIRMIZI, b.hucre(0, 1)[0])

        // alanları eksik (iz/kilitli/aktifKatman yok, bir karede hücre eksik) dosya
        val eksik = """{"bicim":"hrnpix","genislik":2,"yukseklik":2,"katmanlar":[{"ad":"A"},{"ad":"B"}],"kareler":[{"hucreler":["$dolu"]}]}"""
        val c = PikselProje.ac(eksik)
        assertEquals(2, c.katmanlar.size); assertTrue(c.katmanlar.all { it.gorunur && !it.kilitli && !it.iz && it.opaklik == 255 })
        assertEquals(2, c.kareler[0].hucreler.size); assertEquals(0, c.aktifKatman)
        assertEquals(KIRMIZI, c.birlesik(0)[0])
    }
}
