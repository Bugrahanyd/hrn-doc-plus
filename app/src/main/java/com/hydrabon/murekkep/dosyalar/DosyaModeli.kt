package com.hydrabon.murekkep.dosyalar

import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.automirrored.filled.TextSnippet
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.hydrabon.murekkep.DESIGN_EXT
import com.hydrabon.murekkep.HrnPalet
import com.hydrabon.murekkep.Library
import com.hydrabon.murekkep.NOTEBOOK_EXT
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Listede gösterilen bir dosya ya da klasör (diskten bir kez okunur, sonra değişmez). */
data class Oge(val yol: String, val ad: String, val klasor: Boolean, val boyut: Long, val tarih: Long) {
    val dosya: File get() = File(yol)
    val uzanti: String get() = if (klasor) "" else ad.substringAfterLast('.', "").lowercase()
    val tur: DosyaTuru get() = DosyaTuru.bul(this)

    companion object {
        /** Tek stat çağrısıyla (eskiden isDirectory + length + lastModified = 3 çağrı). */
        fun of(f: File): Oge = runCatching {
            val a = java.nio.file.Files.readAttributes(f.toPath(), java.nio.file.attribute.BasicFileAttributes::class.java)
            Oge(f.absolutePath, f.name, a.isDirectory, if (a.isDirectory) 0L else a.size(), a.lastModifiedTime().toMillis())
        }.getOrElse {
            val d = f.isDirectory
            Oge(f.absolutePath, f.name, d, if (d) 0L else f.length(), f.lastModified())
        }
    }
}

enum class DosyaTuru(val etiket: String, val ikon: ImageVector, val renk: Color) {
    KLASOR("Klasör", Icons.Filled.Folder, HrnPalet.Klasor),
    DEFTER("Pen+ defteri", Icons.Filled.Draw, HrnPalet.Mercan),
    TASARIM("Creativity+ tasarımı", Icons.Filled.AutoAwesome, HrnPalet.Video),
    PIKSEL("Pixel+ çizimi", Icons.Filled.GridOn, HrnPalet.Basari),
    RESIM("Görsel", Icons.Filled.Image, HrnPalet.Resim),
    VIDEO("Video", Icons.Filled.Movie, HrnPalet.Video),
    MUZIK("Ses", Icons.Filled.Audiotrack, HrnPalet.Muzik),
    PDF("PDF", Icons.Filled.PictureAsPdf, Color(0xFFE5484D)),
    BELGE("Belge", Icons.Filled.Description, HrnPalet.Belge),
    TABLO("Tablo", Icons.Filled.TableChart, Color(0xFF1FA463)),
    SUNUM("Sunum", Icons.Filled.Slideshow, Color(0xFFF26B1D)),
    METIN("Metin", Icons.AutoMirrored.Filled.TextSnippet, Color(0xFF6B7A90)),
    APK("Uygulama paketi", Icons.Filled.Android, HrnPalet.Apk),
    ARSIV("Arşiv", Icons.Filled.Archive, HrnPalet.Arsiv),
    DIGER("Dosya", Icons.AutoMirrored.Filled.InsertDriveFile, HrnPalet.Diger);

    companion object {
        val resimler = setOf("png", "jpg", "jpeg", "webp", "gif", "bmp", "heic", "heif", "avif", "svg", "ico", "dng", "raw")
        val videolar = setOf("mp4", "m4v", "mkv", "webm", "mov", "3gp", "avi", "wmv", "flv", "ts", "mpg", "mpeg")
        val sesler = setOf("mp3", "m4a", "aac", "wav", "ogg", "oga", "flac", "opus", "amr", "mid", "midi", "wma", "3ga")
        val belgeler = setOf("doc", "docx", "docm", "dot", "dotx", "odt", "ott", "rtf", "epub", "pages")
        val tablolar = setOf("xls", "xlsx", "xlsm", "ods", "csv", "tsv", "numbers")
        val sunumlar = setOf("ppt", "pptx", "pps", "ppsx", "odp", "key")
        val metinler = setOf("txt", "md", "markdown", "log", "json", "xml", "html", "htm", "ini", "cfg", "yaml", "yml", "srt", "vtt")
        val arsivler = setOf("zip", "rar", "7z", "tar", "gz", "tgz", "bz2", "xz", "zst", "jar")
        val apkler = setOf("apk", "apks", "xapk", "apkm")

        /** Belgeler kategorisinde sayılan uzantılar. */
        val belgeKategorisi = belgeler + tablolar + sunumlar + setOf("pdf", "txt", "md")

        fun bul(o: Oge): DosyaTuru = if (o.klasor) { if (o.ad.endsWith(NOTEBOOK_EXT)) DEFTER else if (o.ad.endsWith(DESIGN_EXT)) TASARIM else KLASOR } else uzantidan(o.uzanti)

        fun uzantidan(e: String): DosyaTuru = when (e) {
            in resimler -> RESIM
            in videolar -> VIDEO
            in sesler -> MUZIK
            "pdf" -> PDF
            "hrnpix" -> PIKSEL
            in belgeler -> BELGE
            in tablolar -> TABLO
            in sunumlar -> SUNUM
            in metinler -> METIN
            in apkler -> APK
            in arsivler -> ARSIV
            else -> DIGER
        }
    }
}

enum class Kategori(val etiket: String, val ikon: ImageVector, val renk: Color) {
    RESIM("Resimler", Icons.Filled.Image, HrnPalet.Resim),
    VIDEO("Videolar", Icons.Filled.Movie, HrnPalet.Video),
    MUZIK("Müzik", Icons.Filled.Audiotrack, HrnPalet.Muzik),
    BELGE("Belgeler", Icons.Filled.Description, HrnPalet.Belge),
    APK("APK", Icons.Filled.Android, HrnPalet.Apk),
    ARSIV("Arşivler", Icons.Filled.Archive, HrnPalet.Arsiv),
    INDIRILEN("İndirilenler", Icons.Filled.Download, HrnPalet.Indirilen),
    FAVORI("Sık kullanılanlar", Icons.Filled.Star, HrnPalet.Favori);

    /** Görsel ağırlıklı kategoriler varsayılan olarak ızgarada gösterilir. */
    val izgara: Boolean get() = this == RESIM || this == VIDEO
}

enum class SiraAlani(val etiket: String) { AD("Ad"), TARIH("Tarih"), BOYUT("Boyut"), TUR("Tür") }

/** Dosyalar ekranının kalıcı tercihleri. */
object DosyaTercih {
    private val sp get() = Library.appContext.getSharedPreferences("hrndoc", Context.MODE_PRIVATE)
    private var yuklendi = false

    var gizliGoster by mutableStateOf(false); private set
    var izgara by mutableStateOf(false); private set
    var sira by mutableStateOf(SiraAlani.AD); private set
    var artan by mutableStateOf(true); private set
    var favoriler by mutableStateOf<List<String>>(emptyList()); private set
    /** Her satırda "sık kullanılan mı" bakılıyor: liste yerine küme (O(1)). */
    private var favoriKume by mutableStateOf<Set<String>>(emptySet())

    fun yukle() {
        if (yuklendi) return
        yuklendi = true
        gizliGoster = sp.getBoolean("gizliGoster", false)
        izgara = sp.getBoolean("izgara", false)
        sira = runCatching { SiraAlani.valueOf(sp.getString("sira", "AD")!!) }.getOrDefault(SiraAlani.AD)
        artan = sp.getBoolean("artan", true)
        favoriler = sp.getString("favoriler", "")!!.split('\n').filter { it.isNotBlank() }
        favoriKume = favoriler.toHashSet()
    }

    fun gizliSec(v: Boolean) { gizliGoster = v; sp.edit().putBoolean("gizliGoster", v).apply() }
    fun izgaraSec(v: Boolean) { izgara = v; sp.edit().putBoolean("izgara", v).apply() }
    fun siraSec(a: SiraAlani, art: Boolean) { sira = a; artan = art; sp.edit().putString("sira", a.name).putBoolean("artan", art).apply() }

    fun favoriMi(yol: String) = yol in favoriKume
    fun favoriEkle(yollar: List<String>) { favoriKaydet((favoriler + yollar).distinct()) }
    fun favoriCikar(yollar: List<String>) { favoriKaydet(favoriler - yollar.toSet()) }
    private fun favoriKaydet(l: List<String>) { favoriler = l; favoriKume = l.toHashSet(); sp.edit().putString("favoriler", l.joinToString("\n")).apply() }
}

private val tr = Locale.forLanguageTag("tr")

fun boyutYazi(b: Long): String = when {
    b < 0 -> ""
    b < 1024 -> "$b B"
    b < 1024L * 1024 -> "%.0f KB".format(tr, b / 1024.0)
    b < 1024L * 1024 * 1024 -> "%.1f MB".format(tr, b / 1048576.0)
    else -> "%.2f GB".format(tr, b / 1073741824.0)
}

fun tarihYazi(ms: Long): String {
    val simdi = Calendar.getInstance()
    val c = Calendar.getInstance().apply { timeInMillis = ms }
    val ayniYil = simdi.get(Calendar.YEAR) == c.get(Calendar.YEAR)
    return SimpleDateFormat(if (ayniYil) "d MMM HH:mm" else "d MMM yyyy", tr).format(Date(ms))
}

fun tamTarihYazi(ms: Long): String = SimpleDateFormat("d MMMM yyyy, HH:mm", tr).format(Date(ms))

/** Son dosyaları gruplamak için: Bugün, Dün, Bu hafta, Bu ay, ay adı. */
fun gunGrubu(ms: Long): String {
    val gunBasi = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
    val gun = 24L * 3600 * 1000
    return when {
        ms >= gunBasi -> "Bugün"
        ms >= gunBasi - gun -> "Dün"
        ms >= gunBasi - 6 * gun -> "Bu hafta"
        ms >= gunBasi - 30 * gun -> "Bu ay"
        else -> SimpleDateFormat("MMMM yyyy", tr).format(Date(ms)).replaceFirstChar { it.titlecase(tr) }
    }
}
