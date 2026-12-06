package com.hydrabon.murekkep

import com.hydrabon.murekkep.dosyalar.Cop
import com.hydrabon.murekkep.dosyalar.Depo
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** İki çöp kutusu: sil → çöpte görün → geri al → kalıcı sil → 30 gün temizliği. */
class CopTest {
    @get:Rule val tmp = TemporaryFolder()

    private val gun = 24L * 3600 * 1000
    private fun benzersiz(dir: File, ad: String): String {
        if (!File(dir, ad).exists()) return ad
        var i = 2
        while (File(dir, "$ad ($i)").exists()) i++
        return "$ad ($i)"
    }

    // ---------------- ortak kural ----------------

    @Test fun kural() {
        val simdi = 1_000_000_000_000L
        assertEquals(30, CopKurali.kalanGun(simdi, simdi))
        assertEquals(1, CopKurali.kalanGun(simdi - 29 * gun, simdi))
        assertEquals(0, CopKurali.kalanGun(simdi - 40 * gun, simdi))
        assertFalse(CopKurali.suresiDoldu(simdi - 29 * gun, simdi))
        assertTrue(CopKurali.suresiDoldu(simdi - 31 * gun, simdi))
        assertEquals(123L, CopKurali.damga("123~Not.defter"))
        assertNull(CopKurali.damga("Not.defter"))
        assertEquals("Not~1.defter", CopKurali.asilAd("123~Not~1.defter"))
    }

    // ---------------- Pen+ çöpü (Library biçimi: kök/.cop/<zaman>~<ad> + .yer) ----------------

    private fun penDefteri(kok: File, klasor: String, ad: String): File =
        File(File(kok, klasor).apply { mkdirs() }, ad).apply { mkdirs(); File(this, "defter.json").writeText("{}") }

    @Test fun penSilGeriAl() {
        val kok = tmp.newFolder("Mürekkep")
        val cop = DefterCopu(File(kok, ".cop"), kok, ::benzersiz)
        val f = penDefteri(kok, "Okul", "Fizik.defter")

        val copte = cop.tasi(f)
        assertNotNull(copte)
        assertFalse(f.exists())
        assertEquals(listOf(copte), cop.liste())
        assertEquals("Fizik.defter", CopKurali.asilAd(copte!!.name))
        assertEquals(File(kok, "Okul").absolutePath, cop.eskiYer(copte)!!.absolutePath)
        // eski biçim: yer kaydı çöp klasöründe "<ad>.yer" düz metin
        assertEquals(File(kok, "Okul").absolutePath, File(kok, ".cop/${copte.name}.yer").readText())
        assertEquals(30, CopKurali.kalanGun(cop.silinme(copte)))

        val geri = cop.geriAl(copte)
        assertEquals(File(kok, "Okul/Fizik.defter").absolutePath, geri!!.absolutePath)
        assertTrue(File(geri, "defter.json").exists())
        assertTrue(cop.liste().isEmpty())
        assertFalse(File(kok, ".cop/${copte.name}.yer").exists())
    }

    @Test fun penAyniAdVarsaIkinciAd() {
        val kok = tmp.newFolder("k")
        val cop = DefterCopu(File(kok, ".cop"), kok, ::benzersiz)
        val f = penDefteri(kok, "A", "Not.defter")
        val copte = cop.tasi(f)!!
        penDefteri(kok, "A", "Not.defter") // aynı adla yenisi açıldı
        val geri = cop.geriAl(copte)!!
        assertEquals("Not.defter (2)", geri.name)
    }

    @Test fun penEskiKlasorYoksaKoke() {
        val kok = tmp.newFolder("k")
        val cop = DefterCopu(File(kok, ".cop"), kok, ::benzersiz)
        val f = penDefteri(kok, "Silinecek", "Not.defter")
        val copte = cop.tasi(f)!!
        File(kok, "Silinecek").deleteRecursively()
        assertEquals(File(kok, "Not.defter").absolutePath, cop.geriAl(copte)!!.absolutePath)
    }

    @Test fun penKaliciSilVeOtuzGun() {
        val kok = tmp.newFolder("k")
        val copDir = File(kok, ".cop")
        val cop = DefterCopu(copDir, kok, ::benzersiz)
        val a = cop.tasi(penDefteri(kok, "x", "A.defter"))!!
        cop.kaliciSil(a)
        assertFalse(a.exists())
        assertFalse(File(copDir, a.name + ".yer").exists())

        // 31 gün önce silinmiş gibi: eski damgalı kayıt
        val simdi = System.currentTimeMillis()
        val eski = File(copDir, "${simdi - 31 * gun}~Eski.defter").apply { mkdirs() }
        File(copDir, eski.name + ".yer").writeText(kok.absolutePath)
        val yeni = cop.tasi(penDefteri(kok, "x", "Yeni.defter"))!!
        File(copDir, "999~Sahipsiz.defter.yer").writeText("x")
        cop.eskileriTemizle(simdi)
        assertFalse(eski.exists())
        assertFalse(File(copDir, eski.name + ".yer").exists())
        assertFalse(File(copDir, "999~Sahipsiz.defter.yer").exists())
        assertTrue(yeni.exists())
        assertEquals(listOf(yeni), cop.liste())
    }

    // ---------------- Dosyalar çöpü (.hrndoc-cop) ----------------

    private var eskiKok: (() -> File)? = null
    @Before fun kur() { eskiKok = Depo.kokSaglayici }
    @After fun bitir() { eskiKok?.let { Depo.kokSaglayici = it } }

    @Test fun dosyalarSilGeriAlKaliciSil() {
        val kok = tmp.newFolder("depo")
        Depo.kokSaglayici = { kok }
        val f = File(File(kok, "Download").apply { mkdirs() }, "rapor.pdf").apply { writeText("pdf") }

        val copte = Cop.tasi(f)
        assertNotNull(copte)
        assertFalse(f.exists())
        val l = Cop.liste()
        assertEquals(1, l.size)
        assertEquals("rapor.pdf", l[0].ad)
        assertEquals(f.absolutePath, l[0].eskiYol)
        assertEquals(30, l[0].kalanGun)

        val geri = Cop.geriYukle(copte!!)
        assertEquals(f.absolutePath, geri!!.absolutePath)
        assertEquals("pdf", geri.readText())
        assertTrue(Cop.liste().isEmpty())

        val tekrar = Cop.tasi(geri)!!
        Cop.kaliciSil(tekrar)
        assertFalse(tekrar.exists())
        assertTrue(Cop.liste().isEmpty())
    }

    @Test fun dosyalarOtuzGun() {
        val kok = tmp.newFolder("depo2")
        Depo.kokSaglayici = { kok }
        Cop.tasi(File(kok, "yeni.txt").apply { writeText("a") })
        val eski = File(Cop.dir, "${System.currentTimeMillis() - 31 * gun}~eski.txt").apply { writeText("b") }
        Cop.eskileriTemizle()
        assertFalse(eski.exists())
        assertEquals(listOf("yeni.txt"), Cop.liste().map { it.ad })
    }
}
