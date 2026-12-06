package com.hydrabon.murekkep

import com.hydrabon.murekkep.temizlik.DenetimKurali
import com.hydrabon.murekkep.temizlik.Kaynak
import com.hydrabon.murekkep.temizlik.KaynakTuru
import com.hydrabon.murekkep.temizlik.RiskSeviyesi
import com.hydrabon.murekkep.temizlik.UygulamaVerisi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Uygulama denetimi puanlaması. */
class DenetimTest {
    private val play = Kaynak(KaynakTuru.PLAY, "Google Play Store")
    private val disari = Kaynak(KaynakTuru.PAKET_YUKLEYICI, "Bilinmeyen kaynak")
    private val p = "android.permission."

    private fun seviye(u: UygulamaVerisi) = DenetimKurali.degerlendir(u).seviye

    @Test fun kaynakSiniflama() {
        assertEquals(KaynakTuru.PLAY, DenetimKurali.kaynakSinifla("com.android.vending", "com.android.vending", false).tur)
        assertEquals(KaynakTuru.MAGAZA, DenetimKurali.kaynakSinifla("com.sec.android.app.samsungapps", null, false).tur)
        assertEquals(KaynakTuru.SISTEM, DenetimKurali.kaynakSinifla(null, null, true).tur)
        assertEquals(KaynakTuru.BILINMIYOR, DenetimKurali.kaynakSinifla(null, null, false).tur)
        val k = DenetimKurali.kaynakSinifla("com.google.android.packageinstaller", "com.android.chrome", false) { if (it == "com.android.chrome") "Chrome" else it }
        assertEquals(KaynakTuru.PAKET_YUKLEYICI, k.tur)
        assertTrue(k.ad, k.ad.contains("Chrome"))
        assertEquals(KaynakTuru.BASKA_UYGULAMA, DenetimKurali.kaynakSinifla("com.ornek.indirici", null, false).tur)
        // eski Play sürümlerinin yükleyen adı
        assertEquals(KaynakTuru.PLAY, DenetimKurali.kaynakSinifla("com.google.android.feedback", null, false).tur)
        // kendi güncellemesini kuran uygulama "Başka uygulama: kendisi" diye yazılmaz
        val kendi = DenetimKurali.kaynakSinifla("org.ornek.app", null, false, paket = "org.ornek.app")
        assertEquals(KaynakTuru.BASKA_UYGULAMA, kendi.tur)
        assertTrue(kendi.ad, kendi.ad.contains("kendisi"))
    }

    @Test fun playUygulamasiIzinsizDusuk() {
        val d = DenetimKurali.degerlendir(UygulamaVerisi("a", "A", play))
        assertEquals(RiskSeviyesi.DUSUK, d.seviye)
        assertEquals(1, d.nedenler.size)
    }

    @Test fun istenenAmaVerilmeyenSmsDusukKalir() {
        assertEquals(RiskSeviyesi.DUSUK, seviye(UygulamaVerisi("a", "A", play, istenen = setOf(p + "READ_SMS"))))
        assertEquals(RiskSeviyesi.DIKKAT, seviye(UygulamaVerisi("a", "A", play, istenen = setOf(p + "READ_SMS"), verilen = setOf(p + "READ_SMS"))))
    }

    @Test fun disaridanErisilebilirlikYuksek() {
        val d = DenetimKurali.degerlendir(UygulamaVerisi("a", "A", disari, erisilebilirlikEtkin = true))
        assertEquals(RiskSeviyesi.YUKSEK, d.seviye)
        assertEquals(2, d.nedenler.size)
    }

    @Test fun disaridanYoneticiVeSmsYuksek() {
        assertEquals(RiskSeviyesi.YUKSEK, seviye(UygulamaVerisi("a", "A", disari, yoneticiEtkin = true)))
        assertEquals(RiskSeviyesi.YUKSEK, seviye(UygulamaVerisi("a", "A", disari, istenen = setOf(p + "SEND_SMS"), verilen = setOf(p + "SEND_SMS"))))
    }

    @Test fun mikrofonKameraBirlikte() {
        val ikisi = setOf(p + "RECORD_AUDIO", p + "CAMERA")
        val d = DenetimKurali.degerlendir(UygulamaVerisi("a", "A", play, istenen = ikisi, verilen = ikisi))
        assertEquals(1, d.puan)
        assertTrue(d.nedenler.single().contains("Mikrofon"))
        assertEquals(0, DenetimKurali.degerlendir(UygulamaVerisi("a", "A", play, istenen = ikisi, verilen = setOf(p + "CAMERA"))).puan)
    }

    @Test fun apkDosyasiIstenenleriSayarVeImzaFarkiYuksek() {
        val apk = Kaynak(KaynakTuru.APK_DOSYASI, "APK dosyası")
        val d = DenetimKurali.degerlendir(UygulamaVerisi("a", "A", apk, istenen = setOf(p + "READ_SMS"), apk = true))
        assertEquals(RiskSeviyesi.DIKKAT, d.seviye)
        assertTrue(d.nedenler.single().contains("istiyor"))
        assertEquals(RiskSeviyesi.YUKSEK, seviye(UygulamaVerisi("a", "A", apk, apk = true, imzaFarkli = true)))
        assertEquals(RiskSeviyesi.DUSUK, seviye(UygulamaVerisi("a", "A", apk, apk = true, imzaFarkli = false)))
    }

    @Test fun surumKarsilastirma() {
        assertEquals("Kurulu değil", DenetimKurali.surumKarsilastir(3, null))
        assertEquals("Kurulu sürümle aynı", DenetimKurali.surumKarsilastir(3, 3))
        assertEquals("Kurulu sürümden yeni", DenetimKurali.surumKarsilastir(4, 3))
        assertEquals("Kurulu sürümden eski", DenetimKurali.surumKarsilastir(2, 3))
    }
}
