package com.hydrabon.murekkep.piksel

import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File

/** Pixel+ araçları. */
enum class PArac(val ad: String) {
    KALEM("Kalem"), SILGI("Silgi"), KOVA("Kova"), DAMLALIK("Damlalık"),
    CIZGI("Çizgi"), DIKDORTGEN("Dikdörtgen"), ELIPS("Daire"), SECIM("Seçim"), PIVOT("Pivot"),
}

/**
 * Açık Pixel+ projesinin ekran durumu. Proje nesnesi Compose'a görünmez; her değişiklikte [surum] artar,
 * ekranlar ve tuval ona bakarak yenilenir. Değişiklikten önce [islem] ile geri al kaydı alınır.
 */
class PikselDurum(proje: PikselProje, var dosya: File) {
    var proje: PikselProje = proje
        private set
    val gecmis = GecmisYigini()
    var surum by mutableIntStateOf(0)
        private set
    var degisti = false

    var arac by mutableStateOf(PArac.KALEM)
    var renk by mutableIntStateOf(proje.palet.getOrNull(1) ?: 0xFF0E0E14.toInt())
    var kalinlik by mutableIntStateOf(1)
    var dolu by mutableStateOf(false)
    var kovaBitisik by mutableStateOf(true)
    var ayna by mutableStateOf(false)
    var izgara by mutableStateOf(true)
    var onion by mutableStateOf(false)
    var onionKare by mutableIntStateOf(1)
    var oynuyor by mutableStateOf(false)
    var pivotKareBasi by mutableStateOf(false)
    var secim by mutableStateOf<Secim?>(null)
    /** Kontrol et'in işaretlediği pikseller (kare, x, y). */
    var isaretler by mutableStateOf<List<IntArray>>(emptyList())
    var mesaj by mutableStateOf<String?>(null)
    var sigdir by mutableIntStateOf(0)

    /** Galeriden seçilen referans resmi (yan panelde; istenirse tuvalin üstünde yarı saydam). */
    var referans by mutableStateOf<Bitmap?>(null)
    var referansUstte by mutableStateOf(false)
    var referansOpaklik by mutableFloatStateOf(0.35f)

    fun yenile() { surum++ }

    fun degisiklik() { degisti = true; surum++ }

    /** Geri alınabilir değişiklik. */
    fun islem(blok: PikselProje.() -> Unit) {
        gecmis.kaydet(proje)
        proje.blok()
        isaretler = emptyList()
        degisiklik()
    }

    fun geriAl() { if (gecmis.geriAl(proje)) { secim = null; degisiklik() } }
    fun yinele() { if (gecmis.yinele(proje)) { secim = null; degisiklik() } }

    /** Başka proje aç (ödev/rehber tuvaline geçiş). */
    fun degistir(p: PikselProje, f: File) {
        proje = p; dosya = f
        gecmis.temizle(); secim = null; isaretler = emptyList(); oynuyor = false; degisti = false
        renk = p.palet.getOrNull(1) ?: renk
        sigdir++
        surum++
    }

    val aktifKatmanKilitli get() = proje.katmanlar[proje.aktifKatman].let { it.kilitli || it.iz }
}
