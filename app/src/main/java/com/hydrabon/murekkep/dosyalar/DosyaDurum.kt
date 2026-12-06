package com.hydrabon.murekkep.dosyalar

import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File

enum class Sekme(val etiket: String) { SON("Son"), KLASORLER("Klasörler") }

/**
 * Dosyalar ekranının durumu. Ekran, görüntüleyici açılınca kapanıp geri gelir;
 * durum burada tutulur ki aynı klasöre, aynı kaydırma yerine dönülsün.
 */
object DosyaDurum {
    var sekme by mutableStateOf(Sekme.SON)
    var dizin by mutableStateOf<File?>(null)
    var kategori by mutableStateOf<Kategori?>(null)
    var arama by mutableStateOf("")
    val secili = mutableStateMapOf<String, Oge>()
    /** O an ekranda görünen liste ("Tümünü seç" için). */
    var gorunen: List<Oge> = emptyList()

    private val kaydirma = HashMap<String, Pair<Int, Int>>()

    // ---- bellek önbellekleri: görüntüleyiciden dönünce liste beklemeden (ve kaydırma yerinde) çizilsin ----
    /** Son sekmesi: son dosyalar ve depo doluluğu (Isler.surum ile birlikte). */
    var sonDosyalar: List<Oge>? = null
    var doluluk: Pair<Long, Long> = 0L to 0L
    var sonSurum = -1
    /** Kategori sayıları: her açılışta 7 MediaStore sorgusu yerine en fazla dakikada bir ya da bir iş bitince. */
    val kategoriSayilari = mutableStateMapOf<Kategori, Int>()
    var sayiSurum = -1
    var sayiZamani = 0L
    /** Son açılan birkaç klasörün listesi (anahtar: yol|gizli|sıra|yön). */
    private val klasorler = object : LinkedHashMap<String, List<Oge>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<Oge>>?) = size > 12
    }
    fun klasorAl(k: String): List<Oge>? = synchronized(klasorler) { klasorler[k] }
    fun klasorKoy(k: String, l: List<Oge>) { synchronized(klasorler) { klasorler[k] = l } }

    val secimVar: Boolean get() = secili.isNotEmpty()

    fun kaydirmaAl(anahtar: String): LazyGridState = kaydirma[anahtar]?.let { LazyGridState(it.first, it.second) } ?: LazyGridState()
    fun kaydirmaKaydet(anahtar: String, s: LazyGridState) { kaydirma[anahtar] = s.firstVisibleItemIndex to s.firstVisibleItemScrollOffset }

    fun klasoreGit(f: File) {
        secili.clear()
        kategori = null
        arama = ""
        dizin = f
        sekme = Sekme.KLASORLER
    }

    fun secimDegistir(o: Oge) { if (secili.containsKey(o.yol)) secili.remove(o.yol) else secili[o.yol] = o }
}
