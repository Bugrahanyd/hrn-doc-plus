package com.hydrabon.murekkep

import com.hydrabon.murekkep.temizlik.Aday
import com.hydrabon.murekkep.temizlik.TemizlikKurallari
import com.hydrabon.murekkep.temizlik.TemizlikTarayici
import com.hydrabon.murekkep.temizlik.TemizlikTuru
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Temizleyici kural seti: neyin aday, neyin korunan olduğu. */
class TemizlikTest {
    @get:Rule val tmp = TemporaryFolder()

    private val gun = TemizlikKurallari.GUN
    private val simdi = 1_800_000_000_000L
    private lateinit var kok: File
    private lateinit var penKok: File

    @Before fun kur() {
        kok = tmp.newFolder("depo")
        penKok = File(kok, "Documents/Mürekkep").apply { mkdirs() }
    }

    private fun kurallar(onbellek: List<File> = emptyList()) = TemizlikKurallari(kok, listOf(penKok), onbellek, simdi)
    private fun tara(k: TemizlikKurallari = kurallar()) = TemizlikTarayici(k).tara()
    private fun yollar(l: List<Aday>, t: TemizlikTuru? = null) = l.filter { t == null || it.tur == t }.map { File(it.yol).relativeTo(kok).invariantSeparatorsPath }.toSet()

    private fun dosya(yol: String, icerik: String = "", yas: Long = 10 * gun): File =
        File(kok, yol).apply { parentFile!!.mkdirs(); writeText(icerik); setLastModified(simdi - yas) }

    private fun klasor(yol: String) = File(kok, yol).apply { mkdirs() }

    @Test fun nomediaKorunur() {
        dosya("DCIM/Kamera/.nomedia")              // 0 bayt ama korunur
        dosya("Pictures/Ekran/.nomedia")
        dosya("Pictures/Ekran/.thumbnails/.nomedia")
        val l = tara()
        assertTrue(l.none { it.dosya.name == ".nomedia" })
        // .nomedia olan klasör boş sayılmaz
        assertFalse("DCIM/Kamera" in yollar(l, TemizlikTuru.BOS_KLASOR))
        assertFalse(kurallar().silinebilir(Aday(File(kok, "DCIM/Kamera/.nomedia").path, TemizlikTuru.BOS_DOSYA, 0, false, 0)))
    }

    @Test fun androidDataVeObbAtlanir() {
        dosya("Android/data/com.ornek/bos.txt")
        klasor("Android/data/com.ornek/bosklasor")
        dosya("Android/obb/com.ornek/.trashed-1-a.jpg", "x")
        klasor("Android/media/com.ornek/bos")      // Android altında boş klasör önerilmez
        val l = tara()
        assertTrue(l.toString(), l.none { it.yol.contains("Android") })
        assertFalse(kurallar().silinebilir(Aday(File(kok, "Android/data/com.ornek/bos.txt").path, TemizlikTuru.BOS_DOSYA, 0, false, 0)))
    }

    @Test fun penKokuAtlanir() {
        klasor("Documents/Mürekkep/Ders/Not.defter/sayfalar")
        dosya("Documents/Mürekkep/Ders/Not.defter/sayfalar/p1.mrk")   // 0 baytlık sayfa dosyası
        klasor("Documents/Mürekkep/BosKlasor")
        dosya("Documents/Mürekkep/.cop/123~Eski.defter/defter.json")
        // Pen+ kökü dışındaki defter/tasarım klasörleri de korunur
        klasor("Download/Kopya.defter/sayfalar")
        klasor("Pictures/Afis.tasarim/varliklar")
        val l = tara()
        assertTrue(l.toString(), l.none { it.yol.contains("Mürekkep") || it.yol.contains(".defter") || it.yol.contains(".tasarim") })
    }

    @Test fun standartKlasorlerBosOlsaDaKorunur() {
        for (ad in listOf("DCIM", "Download", "Documents", "Pictures", "Movies", "Music", "Alarms", "Notifications", "Podcasts", "Ringtones", "Audiobooks", "Recordings")) klasor(ad)
        klasor("Download/EskiKlasor")
        klasor("BosUygulamaKlasoru")
        val bos = yollar(tara(), TemizlikTuru.BOS_KLASOR)
        assertEquals(setOf("Download/EskiKlasor", "BosUygulamaKlasoru"), bos)
        assertFalse(kurallar().silinebilir(Aday(File(kok, "Music").path, TemizlikTuru.BOS_KLASOR, 0, true, 0)))
    }

    @Test fun icIceBosKlasorlerBulunur() {
        klasor("A/B/C")                 // hepsi boş: yalnız en üstteki A önerilir
        klasor("D/E/F")
        dosya("D/dolu.txt", "merhaba")  // D dolu: yalnız E önerilir
        klasor("G/.gizli")              // gizli alt klasör: G boş sayılmaz
        val bos = yollar(tara(), TemizlikTuru.BOS_KLASOR)
        assertEquals(setOf("A", "D/E"), bos)
    }

    @Test fun trashedYasSarti() {
        val yeni = (simdi + 30 * gun - 3600_000) / 1000   // 1 saat önce çöpe atılmış
        val eski = (simdi + 25 * gun) / 1000               // 5 gün önce çöpe atılmış
        dosya("DCIM/Camera/.trashed-$yeni-yeni.jpg", "x")
        dosya("DCIM/Camera/.trashed-$eski-eski.jpg", "xx")
        val cop = yollar(tara(), TemizlikTuru.COP)
        assertEquals(setOf("DCIM/Camera/.trashed-$eski-eski.jpg"), cop)
        assertEquals(simdi - 5 * gun, TemizlikKurallari.trashedAtilma(".trashed-$eski-eski.jpg"))
        assertNull(TemizlikKurallari.trashedAtilma("normal.jpg"))
    }

    @Test fun copVeKucukResimKlasorleri() {
        dosya("Pictures/.Trash/a.png", "x")
        dosya("Pictures/.Trash/.nomedia")
        dosya("Pictures/.Trash/taze.png", "x", yas = 3600_000)   // 1 günden yeni: listelenmez
        dosya("DCIM/.thumbnails/123.jpg", "xxx", yas = 0)
        dosya("DCIM/.thumbnails/.nomedia")
        dosya(".gizliUygulama/ayar.cfg")                           // başka gizli klasörlere girilmez
        val l = tara()
        assertEquals(setOf("Pictures/.Trash/a.png"), yollar(l, TemizlikTuru.COP))
        assertEquals(setOf("DCIM/.thumbnails/123.jpg"), yollar(l, TemizlikTuru.KUCUK_RESIM))
        assertTrue(l.none { it.yol.contains(".gizliUygulama") })
    }

    @Test fun bosDosyalarTemkinli() {
        dosya("Download/bos.pdf")                       // aday
        dosya("Download/dolu.pdf", "veri")
        dosya("Download/.gizli.txt")                    // gizli: hayır
        dosya("Download/kilit.lock")                    // işaret dosyası: hayır
        dosya("Download/uzantisiz")                     // uzantısız: hayır
        dosya("Download/ayar.json")                     // ayar: hayır
        dosya("Download/yeni.txt", yas = 60_000)        // 1 saatten yeni: hayır
        assertEquals(setOf("Download/bos.pdf"), yollar(tara(), TemizlikTuru.BOS_DOSYA))
    }

    @Test fun onbellekYasVeIcerik() {
        val cache = tmp.newFolder("cache")
        File(cache, "acilan/x1").mkdirs()
        File(cache, "acilan/x1/belge.pdf").apply { writeText("pdf"); setLastModified(simdi - gun) }
        File(cache, "acilan/x1").setLastModified(simdi - gun); File(cache, "acilan").setLastModified(simdi - gun)
        File(cache, "paylas").mkdirs()
        File(cache, "paylas/taze.pdf").apply { writeText("p"); setLastModified(simdi - 60_000) } // az önce paylaşıldı
        File(cache, "WebView/Default").mkdirs()
        File(cache, "WebView/Default/x").apply { writeText("w"); setLastModified(simdi - gun) }
        val l = tara(kurallar(listOf(cache)))
        assertEquals(listOf("acilan"), l.filter { it.tur == TemizlikTuru.ONBELLEK }.map { it.dosya.name })
    }

    @Test fun silmedenOnceYenidenDenetlenir() {
        klasor("Download/BosAma")
        val k = kurallar()
        val aday = tara(k).single { it.tur == TemizlikTuru.BOS_KLASOR }
        dosya("Download/BosAma/simdi-dolu.txt", "veri")   // tarama ile silme arasında içine dosya geldi
        assertNull(k.sil(aday))
        assertTrue(File(kok, "Download/BosAma/simdi-dolu.txt").exists())

        dosya("Download/bos.pdf")
        val bosDosya = tara(k).single { it.tur == TemizlikTuru.BOS_DOSYA }
        File(kok, "Download/bos.pdf").writeText("artık dolu")
        assertNull(k.sil(bosDosya))
        assertTrue(File(kok, "Download/bos.pdf").exists())
    }

    @Test fun silmeCalisir() {
        klasor("X/Y")
        dosya("DCIM/.thumbnails/a.jpg", "1234")
        val k = kurallar()
        val l = tara(k)
        val silinen = l.mapNotNull { k.sil(it) }
        assertEquals(2, silinen.size)
        assertEquals(4L, silinen.sum())
        assertFalse(File(kok, "X").exists())
        assertTrue(File(kok, "DCIM/.thumbnails").exists()) // klasörün kendisi kalır
    }
}
