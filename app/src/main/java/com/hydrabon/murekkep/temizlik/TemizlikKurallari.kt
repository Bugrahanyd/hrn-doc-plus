package com.hydrabon.murekkep.temizlik

import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.attribute.BasicFileAttributes

/*
 * Temizleyici kural seti ve tarayıcı. Saf Kotlin (yalnız java.io), Android'e bağlı değil: app/src/test altında birim testi var.
 * Neyin aday, neyin korunan olduğu yalnız burada tanımlanır; ekran, arka plan taraması ve silme hep bunu kullanır.
 * Silmeden hemen önce her aday kurallara göre yeniden denetlenir ([TemizlikKurallari.silinebilir]).
 */

enum class TemizlikTuru(val baslik: String, val aciklama: String) {
    COP(
        "Galeri ve sistem çöpü",
        "Galeri uygulamalarının \"son silinenler\" kutusundaki dosyalar (.trashed-…) ve .Trash, .recycle gibi çöp klasörlerinin içi. En az 1 gün önce çöpe atılanlar listelenir. Silinirse galeriden de geri alınamaz.",
    ),
    KUCUK_RESIM(
        "Küçük resim önbelleği",
        ".thumbnails klasörlerindeki önizleme resimleri. Silmek zararsızdır: sistem ve galeri gerektiğinde yeniden üretir.",
    ),
    BOS_DOSYA(
        "Boş dosyalar",
        "0 bayt boyutunda, içinde hiçbir şey olmayan dosyalar. Gizli dosyalar ve uygulamaların işaret/ayar dosyaları listelenmez.",
    ),
    BOS_KLASOR(
        "Boş klasörler",
        "İçinde hiç dosya olmayan klasörler (yalnız boş alt klasörleri olanlar dahil). DCIM, Download gibi standart klasörler boş olsa da korunur.",
    ),
    ONBELLEK(
        "HRN DOC+ önbelleği",
        "Bu uygulamanın paylaşma, dosya açma ve kamera için tuttuğu geçici kopyalar. Başka uygulamaların önbelleğine erişilemez.",
    ),
}

/** Silinmeye aday bir dosya ya da klasör. [boyut] klasörlerde içindeki dosyaların toplamı. */
data class Aday(val yol: String, val tur: TemizlikTuru, val boyut: Long, val klasor: Boolean, val tarih: Long) {
    val dosya: File get() = File(yol)
    val ad: String get() = yol.substringAfterLast('/').substringAfterLast('\\')
}

class TaramaIptal : RuntimeException("Tarama durduruldu")

/**
 * @param kok dahili depolamanın kökü (uygulamada /storage/emulated/0).
 * @param korunanAgaclar içine hiç girilmeyen ve hiçbir şeyi listelenmeyen klasörler (Pen+ not kökü, HRN DOC+ çöpü...).
 * @param onbellekler kendi önbellek klasörlerimiz: her birinin doğrudan altındakiler [TemizlikTuru.ONBELLEK] adayı olur.
 */
class TemizlikKurallari(
    val kok: File,
    korunanAgaclar: List<File> = emptyList(),
    val onbellekler: List<File> = emptyList(),
    val simdi: Long = System.currentTimeMillis(),
) {
    companion object {
        const val GUN = 24L * 3600 * 1000

        /** Kökteki standart klasörler: boş olsalar bile asla aday olmaz (küçük/büyük harf fark etmez). */
        val STANDART = setOf(
            "dcim", "download", "documents", "pictures", "movies", "music", "alarms", "notifications",
            "podcasts", "ringtones", "audiobooks", "recordings", "android",
        )

        /** İçi [TemizlikTuru.COP] sayılan çöp klasörleri (küçük harfle). */
        val COP_KLASORLERI = setOf(".trash", ".trashes", ".recycle")
        const val KUCUK_RESIM_KLASORU = ".thumbnails"

        /** Android 11+ MediaStore çöpü: ".trashed-<bitiş zamanı (sn)>-<asıl ad>". Bitiş = çöpe atılma + 30 gün. */
        const val TRASHED = ".trashed-"
        const val MEDIASTORE_COP_SURESI = 30 * GUN
        /** .trashed- ve çöp klasörü dosyaları en az bu kadar önce çöpe atılmış olmalı. */
        const val COP_YAS = GUN

        /** Bu uzantılarla biten klasörler belge sayılır (Pen+ defteri, Creativity+ tasarımı): içleri korunur. */
        val BELGE_UZANTILARI = listOf(".defter", ".tasarim")

        /** 0 bayt olsa da dokunulmayan dosya türleri: uygulamaların kilit/işaret/ayar dosyaları. */
        val ISARET_UZANTILARI = setOf(
            "lock", "lck", "pid", "flag", "ini", "cfg", "conf", "config", "prop", "properties",
            "db", "sqlite", "sqlite3", "journal", "wal", "shm", "json", "xml", "yaml", "yml",
            "dat", "key", "keystore", "nomedia", "tmp", "temp", "part", "crdownload", "download",
        )

        /** Yeni oluşmuş boş dosya henüz yazılıyor olabilir. */
        const val BOS_DOSYA_YAS = 3600_000L
        /** Önbellekteki kopya az önce paylaşılmış olabilir (karşı uygulama hâlâ okuyor). */
        const val ONBELLEK_YAS = 10 * 60_000L

        fun icinde(f: File, ust: File): Boolean {
            val a = f.absolutePath
            val u = ust.absolutePath.trimEnd('/', '\\')
            return a == u || a.startsWith(u + File.separator) || a.startsWith("$u/")
        }

        /** ".trashed-1700000000-a.jpg" → çöpe atılma anı (ms). Biçim tutmazsa null. */
        fun trashedAtilma(ad: String): Long? {
            if (!ad.startsWith(TRASHED)) return null
            val sayi = ad.removePrefix(TRASHED).substringBefore('-').toLongOrNull() ?: return null
            val bitis = if (sayi < 100_000_000_000L) sayi * 1000 else sayi // saniye ya da milisaniye
            return bitis - MEDIASTORE_COP_SURESI
        }
    }

    private val androidKlasoru = File(kok, "Android")
    private val korunan: List<File> = korunanAgaclar + listOf(
        File(kok, "Android/data"), File(kok, "Android/obb"),
        File(kok, ".hrndoc-cop"), // Dosyalar çöpü
    )
    /** Korunan kökler, hızlı karşılaştırma için (tarayıcı her klasörde sorar). */
    private val korunanYollar: Set<String> = korunan.mapTo(HashSet()) { it.absolutePath.trimEnd('/', '\\') }

    /**
     * Tek sistem çağrısıyla (lstat) tür, boyut, tarih ve sembolik bağ bilgisi. Eskiden her öğe için isDirectory,
     * isFile, length, lastModified ve isSymbolicLink ayrı ayrı soruluyordu; depoda (FUSE) her biri ayrı gidiş-dönüş.
     * Okunamazsa null.
     */
    fun oznitelik(f: File): BasicFileAttributes? =
        runCatching { Files.readAttributes(f.toPath(), BasicFileAttributes::class.java, LinkOption.NOFOLLOW_LINKS) }.getOrNull()

    /**
     * Tarayıcı için hızlı denetim: üst klasörü korunmayan bir öğenin kendisi korunan bir kök ya da belge klasörü mü?
     * (Tarayıcı korunan ağaçlara hiç girmediği için üst klasörlere tek tek çıkmaya gerek yok; [korunanAgac] ile aynı sonucu verir.)
     */
    fun korunanKok(f: File): Boolean =
        f.absolutePath.trimEnd('/', '\\') in korunanYollar || BELGE_UZANTILARI.any { f.name.endsWith(it, ignoreCase = true) }

    fun nomedia(f: File) = f.name.equals(".nomedia", ignoreCase = true)

    /** Korunan bir ağacın içinde mi: Android/data, Android/obb, Pen+ kökü, kendi çöpümüz ya da bir defter/tasarım klasörü. */
    fun korunanAgac(f: File): Boolean {
        if (korunan.any { icinde(f, it) }) return true
        var p: File? = f
        while (p != null && p.absolutePath.length > kok.absolutePath.length) {
            if (BELGE_UZANTILARI.any { p!!.name.endsWith(it, ignoreCase = true) }) return true
            p = p.parentFile
        }
        return false
    }

    /** Klasörün kendisi silinemez: kök, kökteki standart klasörler. */
    fun korunanKlasorKendisi(d: File): Boolean {
        if (d.absolutePath.trimEnd('/', '\\') == kok.absolutePath.trimEnd('/', '\\')) return true
        val ust = d.parentFile ?: return true
        return ust.absolutePath.trimEnd('/', '\\') == kok.absolutePath.trimEnd('/', '\\') && d.name.lowercase() in STANDART
    }

    /** Android/ altında boş klasör önerilmez (uygulamalar Android/media altındaki klasörlerine güvenir). */
    fun bosKlasorYasak(d: File) = icinde(d, androidKlasoru)

    fun trashedYeterinceEski(f: File): Boolean {
        val atilma = trashedAtilma(f.name) ?: f.lastModified()
        return atilma <= simdi - COP_YAS
    }

    fun bosDosyaAdayi(f: File): Boolean = adUygunBosDosya(f.name) && f.isFile && f.length() == 0L && f.lastModified() <= simdi - BOS_DOSYA_YAS

    /** Boş dosya adayı olabilecek ad mı (dosyaya dokunmadan, önce ucuz denetim). Gizli dosya ve .nomedia hiç olmaz. */
    fun adUygunBosDosya(ad: String): Boolean {
        if (ad.startsWith(".")) return false
        val uzanti = ad.substringAfterLast('.', "").lowercase()
        return uzanti.isNotEmpty() && uzanti !in ISARET_UZANTILARI
    }

    /** Yolun bir üst klasörü çöp klasörü ([COP_KLASORLERI]) mü? */
    fun copKlasorundeMi(f: File): Boolean = ustAdlar(f).any { it.lowercase() in COP_KLASORLERI }

    fun kucukResimKlasorundeMi(f: File): Boolean = ustAdlar(f).any { it.equals(KUCUK_RESIM_KLASORU, ignoreCase = true) }

    private fun ustAdlar(f: File): List<String> {
        val l = ArrayList<String>()
        var p = f.parentFile
        while (p != null && p.absolutePath.length > kok.absolutePath.length) { l += p.name; p = p.parentFile }
        return l
    }

    /** İçinde hiç dosya yok (yalnız gizli olmayan boş alt klasörler var). */
    fun bosAgac(d: File, derinlik: Int = 0): Boolean {
        if (derinlik > 64 || !d.isDirectory || sembolikBag(d)) return false
        val c = d.listFiles() ?: return false
        return c.all { it.isDirectory && !it.name.startsWith(".") && !korunanAgac(it) && bosAgac(it, derinlik + 1) }
    }

    fun sembolikBag(f: File): Boolean = runCatching { Files.isSymbolicLink(f.toPath()) }.getOrDefault(false)

    /** Silmeden hemen önce: aday hâlâ kurallara uyuyor mu? (Tarama ile silme arasında değişen dosyaya dokunulmaz.) */
    fun silinebilir(a: Aday): Boolean {
        val f = a.dosya
        if (!f.exists() || nomedia(f) || sembolikBag(f)) return false
        if (a.tur == TemizlikTuru.ONBELLEK) return onbellekler.any { icinde(f, it) && f.absolutePath != it.absolutePath }
        if (!icinde(f, kok) || korunanAgac(f)) return false
        return when (a.tur) {
            TemizlikTuru.COP -> f.isFile && (
                (f.name.startsWith(TRASHED) && trashedYeterinceEski(f)) ||
                    (copKlasorundeMi(f) && f.lastModified() <= simdi - COP_YAS)
                )
            TemizlikTuru.KUCUK_RESIM -> f.isFile && kucukResimKlasorundeMi(f)
            TemizlikTuru.BOS_DOSYA -> bosDosyaAdayi(f)
            TemizlikTuru.BOS_KLASOR -> f.isDirectory && !korunanKlasorKendisi(f) && !bosKlasorYasak(f) && !f.name.startsWith(".") && bosAgac(f)
            TemizlikTuru.ONBELLEK -> false
        }
    }

    /** Adayı siler (yeniden denetleyerek). Silinen bayt sayısı; silinmediyse null. */
    fun sil(a: Aday): Long? {
        if (!silinebilir(a)) return null
        val f = a.dosya
        val boyut = if (f.isDirectory) f.walkTopDown().filter { it.isFile }.sumOf { it.length() } else f.length()
        val ok = if (f.isDirectory) f.deleteRecursively() else f.delete()
        return if (ok) boyut else null
    }
}

/**
 * Depoyu bir kez gezer, adayları toplar. Gizli klasörlere (çöp ve .thumbnails dışında) girilmez,
 * korunan ağaçlara hiç girilmez. [iptalMi] true dönerse [TaramaIptal] fırlatır.
 */
class TemizlikTarayici(
    private val k: TemizlikKurallari,
    private val iptalMi: () -> Boolean = { false },
    private val ilerleme: (klasor: Int) -> Unit = {},
) {
    private val sonuc = ArrayList<Aday>()
    var taranan = 0
        private set

    fun tara(): List<Aday> {
        sonuc.clear(); taranan = 0
        if (k.kok.isDirectory) gez(k.kok, bosKlasorSerbest = true, derinlik = 0)
        for (o in k.onbellekler) onbellekTara(o)
        return sonuc.toList()
    }

    private fun ekle(f: File, tur: TemizlikTuru, boyut: Long, tarih: Long, klasor: Boolean = false) {
        sonuc += Aday(f.absolutePath, tur, boyut, klasor, tarih)
    }

    /** true: klasörün kendisi bütünüyle boş ve silinebilir (karar üst klasöre kalır). */
    private fun gez(dir: File, bosKlasorSerbest: Boolean, derinlik: Int): Boolean {
        if (iptalMi()) throw TaramaIptal()
        taranan++
        if (taranan % 100 == 0) ilerleme(taranan)
        if (derinlik > 64) return false
        val cocuklar = dir.listFiles() ?: return false // okunamıyor: boş sayma
        var bos = true
        val bosAltlar = ArrayList<Pair<File, Long>>()
        for (c in cocuklar) {
            val ad = c.name
            val o = k.oznitelik(c)
            if (o == null || o.isSymbolicLink) { bos = false; continue } // okunamayan ya da bağ: dokunma, boş sayma
            if (o.isDirectory) {
                if (k.korunanKok(c)) { bos = false; continue }
                if (ad.startsWith(".")) {
                    bos = false
                    val kucuk = ad.lowercase()
                    if (kucuk in TemizlikKurallari.COP_KLASORLERI) icerikEkle(c, TemizlikTuru.COP, 0)
                    else if (kucuk == TemizlikKurallari.KUCUK_RESIM_KLASORU) icerikEkle(c, TemizlikTuru.KUCUK_RESIM, 0)
                    continue // başka gizli klasörler: uygulama ayarları, girilmez
                }
                val altSerbest = bosKlasorSerbest && !k.bosKlasorYasak(c)
                if (gez(c, altSerbest, derinlik + 1)) bosAltlar += c to o.lastModifiedTime().toMillis() else bos = false
            } else {
                bos = false
                if (!o.isRegularFile || k.nomedia(c)) continue
                val tarih = o.lastModifiedTime().toMillis()
                when {
                    ad.startsWith(TemizlikKurallari.TRASHED) -> {
                        val atilma = TemizlikKurallari.trashedAtilma(ad) ?: tarih
                        if (atilma <= k.simdi - TemizlikKurallari.COP_YAS) ekle(c, TemizlikTuru.COP, o.size(), tarih)
                    }
                    o.size() == 0L && k.adUygunBosDosya(ad) && tarih <= k.simdi - TemizlikKurallari.BOS_DOSYA_YAS ->
                        ekle(c, TemizlikTuru.BOS_DOSYA, 0, tarih)
                }
            }
        }
        if (bos && bosKlasorSerbest && !k.korunanKlasorKendisi(dir)) return true
        if (bosKlasorSerbest) for ((b, t) in bosAltlar) ekle(b, TemizlikTuru.BOS_KLASOR, 0, t, klasor = true)
        return false
    }

    /** Çöp ya da küçük resim klasörünün içindeki dosyalar (tek tek; .nomedia hariç, klasörlerin kendisi kalır). */
    private fun icerikEkle(dir: File, tur: TemizlikTuru, derinlik: Int) {
        if (iptalMi()) throw TaramaIptal()
        if (derinlik > 32) return
        for (c in dir.listFiles() ?: return) {
            val o = k.oznitelik(c) ?: continue
            if (o.isSymbolicLink || k.korunanKok(c)) continue
            if (o.isDirectory) { icerikEkle(c, tur, derinlik + 1); continue }
            if (!o.isRegularFile || k.nomedia(c)) continue
            val tarih = o.lastModifiedTime().toMillis()
            if (tur == TemizlikTuru.COP && tarih > k.simdi - TemizlikKurallari.COP_YAS) continue
            ekle(c, tur, o.size(), tarih)
        }
    }

    private fun onbellekTara(o: File) {
        for (c in o.listFiles() ?: return) {
            val ad = c.name.lowercase()
            if (ad.contains("webview") || ad.contains("chromium")) continue // açık WebView verisi
            var boyut = 0L; var enYeni = c.lastModified(); var sayi = 0
            if (c.isDirectory) {
                for (x in c.walkTopDown()) { if (x.isFile) { boyut += x.length(); sayi++ }; enYeni = maxOf(enYeni, x.lastModified()) }
            } else { boyut = c.length(); sayi = 1 }
            if (sayi == 0) continue
            if (enYeni > k.simdi - TemizlikKurallari.ONBELLEK_YAS) continue
            sonuc += Aday(c.absolutePath, TemizlikTuru.ONBELLEK, boyut, c.isDirectory, enYeni)
        }
    }
}
