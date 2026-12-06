package com.hydrabon.murekkep.dosyalar

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import com.hydrabon.murekkep.AppState
import com.hydrabon.murekkep.CopKurali
import com.hydrabon.murekkep.Kind
import com.hydrabon.murekkep.Kinds
import com.hydrabon.murekkep.Library
import com.hydrabon.murekkep.Screen
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.nio.charset.Charset
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlin.coroutines.coroutineContext

/** Dahili depolama: listeleme, arama, kategoriler, doluluk. Hepsi arka planda çağrılmalı. */
object Depo {
    /** Birim testleri geçici klasör verebilsin diye değiştirilebilir; uygulamada hep dahili depolama. */
    internal var kokSaglayici: () -> File = { Environment.getExternalStorageDirectory() }
    val kok: File get() = kokSaglayici()

    fun izinVar() = Environment.isExternalStorageManager()

    /** (toplam, boş) bayt. */
    fun doluluk(): Pair<Long, Long> = runCatching { StatFs(kok.path).let { it.totalBytes to it.availableBytes } }.getOrDefault(0L to 0L)

    fun kokMu(f: File) = f.absolutePath == kok.absolutePath

    fun listele(dir: File, gizli: Boolean): List<Oge> =
        (dir.listFiles() ?: emptyArray()).asSequence()
            .filter { gizli || !it.name.startsWith(".") }
            .filter { it.absolutePath != Cop.dir.absolutePath }
            .map { Oge.of(it) }.toList()

    fun sirala(l: List<Oge>, alan: SiraAlani, artan: Boolean): List<Oge> {
        val ad = compareBy<Oge> { it.ad.lowercase() }
        val c: Comparator<Oge> = when (alan) {
            SiraAlani.AD -> ad
            SiraAlani.TARIH -> compareBy<Oge> { it.tarih }.then(ad)
            SiraAlani.BOYUT -> compareBy<Oge> { it.boyut }.then(ad)
            SiraAlani.TUR -> compareBy<Oge> { it.uzanti }.then(ad)
        }
        val yonlu = if (artan) c else c.reversed()
        // klasörler her zaman üstte
        return l.sortedWith(compareBy<Oge> { !it.klasor }.then(yonlu))
    }

    /** Tüm depolamada ada göre arar; bulunanları parça parça yayar. */
    fun ara(sorgu: String, gizli: Boolean, sinir: Int = 3000): Flow<List<Oge>> = flow {
        val q = sorgu.trim().lowercase()
        if (q.isEmpty()) return@flow
        val parca = ArrayList<Oge>()
        var son = System.currentTimeMillis()
        var sayi = 0
        val copYol = Cop.dir.absolutePath
        val atla = setOf(File(kok, "Android/data").absolutePath, File(kok, "Android/obb").absolutePath, copYol)
        val walk = kok.walkTopDown().onEnter { d -> d.absolutePath !in atla && (gizli || !d.name.startsWith(".") || d == kok) }
        for (f in walk) {
            coroutineContext.ensureActive()
            if (f == kok) continue
            if (!gizli && f.name.startsWith(".")) continue
            if (f.name.lowercase().contains(q)) {
                parca += Oge.of(f); sayi++
                if (sayi >= sinir) break
            }
            val simdi = System.currentTimeMillis()
            if (parca.isNotEmpty() && (parca.size >= 40 || simdi - son > 150)) { emit(ArrayList(parca)); parca.clear(); son = simdi }
        }
        if (parca.isNotEmpty()) emit(parca)
    }.flowOn(Dispatchers.IO)

    // ---- MediaStore ile hızlı sorgular ----

    private val dosyalarUri: Uri get() = MediaStore.Files.getContentUri("external")
    private const val DATA = MediaStore.MediaColumns.DATA
    private const val AD = MediaStore.MediaColumns.DISPLAY_NAME
    private const val TARIH = MediaStore.MediaColumns.DATE_MODIFIED
    private const val BOYUT = MediaStore.MediaColumns.SIZE
    private const val TUR = MediaStore.Files.FileColumns.MEDIA_TYPE
    private const val MIME = MediaStore.MediaColumns.MIME_TYPE

    private fun uzantiKosulu(uzantilar: Collection<String>): Pair<String, Array<String>> =
        uzantilar.joinToString(" OR ", "(", ")") { "LOWER($AD) LIKE ?" } to uzantilar.map { "%.$it" }.toTypedArray()

    private fun kosul(k: Kategori): Pair<String, Array<String>> = when (k) {
        Kategori.RESIM -> "$TUR = ?" to arrayOf(MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE.toString())
        Kategori.VIDEO -> "$TUR = ?" to arrayOf(MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO.toString())
        Kategori.MUZIK -> "$TUR = ?" to arrayOf(MediaStore.Files.FileColumns.MEDIA_TYPE_AUDIO.toString())
        Kategori.BELGE -> uzantiKosulu(DosyaTuru.belgeKategorisi)
        Kategori.APK -> uzantiKosulu(DosyaTuru.apkler)
        Kategori.ARSIV -> uzantiKosulu(DosyaTuru.arsivler - "jar")
        Kategori.INDIRILEN -> "$DATA LIKE ?" to arrayOf(File(kok, Environment.DIRECTORY_DOWNLOADS).absolutePath + "/%")
        Kategori.FAVORI -> "0" to emptyArray<String>()
    }

    private fun sorgu(ctx: Context, secim: String, args: Array<String>, limit: Int?): List<Oge> {
        val tam = "($secim) AND $MIME IS NOT NULL AND $DATA NOT LIKE ?"
        val tumArgs = args + "%/.%"
        val b = Bundle().apply {
            putString(ContentResolver.QUERY_ARG_SQL_SELECTION, tam)
            putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, tumArgs)
            putString(ContentResolver.QUERY_ARG_SQL_SORT_ORDER, "$TARIH DESC")
            if (limit != null) putInt(ContentResolver.QUERY_ARG_LIMIT, limit)
        }
        val out = ArrayList<Oge>()
        runCatching {
            ctx.contentResolver.query(dosyalarUri, arrayOf(DATA, AD, TARIH, BOYUT), b, null)?.use { c ->
                while (c.moveToNext()) {
                    val yol = c.getString(0) ?: continue
                    val ad = c.getString(1) ?: yol.substringAfterLast('/')
                    out += Oge(yol, ad, false, c.getLong(3), c.getLong(2) * 1000)
                }
            }
        }
        return out
    }

    fun sonDosyalar(ctx: Context, gun: Int = 30, limit: Int = 400): List<Oge> {
        val sinir = (System.currentTimeMillis() / 1000) - gun * 24L * 3600
        return sorgu(ctx, "$TARIH > ?", arrayOf(sinir.toString()), limit).filter { File(it.yol).exists() }
    }

    fun kategori(ctx: Context, k: Kategori): List<Oge> =
        if (k == Kategori.FAVORI) DosyaTercih.favoriler.map { File(it) }.filter { it.exists() }.map { Oge.of(it) }
        else { val (s, a) = kosul(k); sorgu(ctx, s, a, null) }

    fun kategoriSayisi(ctx: Context, k: Kategori): Int {
        if (k == Kategori.FAVORI) return DosyaTercih.favoriler.size
        val (s, a) = kosul(k)
        val b = Bundle().apply {
            putString(ContentResolver.QUERY_ARG_SQL_SELECTION, "($s) AND $MIME IS NOT NULL AND $DATA NOT LIKE ?")
            putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, a + "%/.%")
        }
        return runCatching { ctx.contentResolver.query(dosyalarUri, arrayOf(MediaStore.MediaColumns._ID), b, null)?.use { it.count } ?: 0 }.getOrDefault(0)
    }

    /** "ad.uzt" varsa "ad (2).uzt" döner. */
    fun benzersiz(dir: File, ad: String): String {
        if (!File(dir, ad).exists()) return ad
        val nokta = ad.lastIndexOf('.')
        val (taban, uzt) = if (nokta > 0 && !File(dir, ad).isDirectory) ad.substring(0, nokta) to ad.substring(nokta) else ad to ""
        var i = 2
        while (File(dir, "$taban ($i)$uzt").exists()) i++
        return "$taban ($i)$uzt"
    }

    fun gecerliAd(ad: String): String? {
        val t = ad.trim()
        if (t.isEmpty() || t == "." || t == ".." || t.any { it in "/\\:*?\"<>|" || it.code < 32 }) return null
        return t
    }

    fun yeniKlasor(parent: File, ad: String): File? {
        val a = gecerliAd(ad) ?: return null
        val f = File(parent, benzersiz(parent, a))
        return if (f.mkdirs()) f else null
    }

    fun yenidenAdlandir(f: File, yeniAd: String): File? {
        val a = gecerliAd(yeniAd) ?: return null
        if (a == f.name) return f
        val t = File(f.parentFile, a)
        if (t.exists() && !t.name.equals(f.name, ignoreCase = true)) return null
        return if (f.renameTo(t)) t else null
    }

    /** Klasörün toplam boyutu ve dosya sayısı. */
    suspend fun olc(f: File): Pair<Long, Int> {
        if (!f.isDirectory) return f.length() to 1
        var b = 0L; var n = 0
        for (x in f.walkTopDown()) {
            coroutineContext.ensureActive()
            if (x.isFile) { b += x.length(); n++ }
        }
        return b to n
    }
}

/** Uygulamanın kendi gizli çöp kutusu: silinen 30 gün durur. */
object Cop {
    val dir: File get() = File(Depo.kok, ".hrndoc-cop")
    private val yerler: File get() = File(dir, ".yerler")

    private fun hazirla() {
        dir.mkdirs(); yerler.mkdirs()
        runCatching { File(dir, ".nomedia").createNewFile() }
    }

    class CopOge(val dosya: File, val ad: String, val eskiYol: String, val silinme: Long, val klasor: Boolean, val boyut: Long) {
        val kalanGun: Int get() = CopKurali.kalanGun(silinme)
    }

    /** Dosyayı çöpe taşır; çöpteki adını döner (geri almak için). */
    fun tasi(f: File): File? {
        if (!f.exists() || Depo.kokMu(f) || f.absolutePath.startsWith(dir.absolutePath)) return null
        hazirla()
        var stamp = System.currentTimeMillis()
        while (File(dir, "$stamp~${f.name}").exists()) stamp++
        val hedef = File(dir, "$stamp~${f.name}")
        File(yerler, hedef.name).writeText(f.absolutePath)
        if (!f.renameTo(hedef)) {
            val ok = runCatching { f.copyRecursively(hedef, overwrite = false) }.getOrDefault(false)
            if (!ok) { hedef.deleteRecursively(); File(yerler, hedef.name).delete(); return null }
            f.deleteRecursively()
        }
        return hedef
    }

    fun liste(): List<CopOge> = (dir.listFiles() ?: emptyArray())
        .filter { !it.name.startsWith(".") && it.name.contains('~') }
        .map { f ->
            val stamp = f.name.substringBefore('~').toLongOrNull() ?: f.lastModified()
            val eski = File(yerler, f.name).takeIf { it.exists() }?.readText() ?: ""
            CopOge(f, f.name.substringAfter('~'), eski, stamp, f.isDirectory, if (f.isDirectory) 0 else f.length())
        }
        .sortedByDescending { it.silinme }

    fun geriYukle(f: File): File? {
        val yer = File(yerler, f.name)
        val eski = yer.takeIf { it.exists() }?.readText()?.let { File(it) }
        val parent = eski?.parentFile?.takeIf { it.exists() || it.mkdirs() } ?: File(Depo.kok, Environment.DIRECTORY_DOWNLOADS)
        val ad = eski?.name ?: f.name.substringAfter('~')
        val hedef = File(parent, Depo.benzersiz(parent, ad))
        if (!f.renameTo(hedef)) {
            if (!runCatching { f.copyRecursively(hedef, overwrite = false) }.getOrDefault(false)) return null
            f.deleteRecursively()
        }
        yer.delete()
        return hedef
    }

    fun kaliciSil(f: File) {
        f.deleteRecursively()
        File(yerler, f.name).delete()
    }

    fun eskileriTemizle() {
        val simdi = System.currentTimeMillis()
        liste().filter { CopKurali.suresiDoldu(it.silinme, simdi) }.forEach { kaliciSil(it.dosya) }
    }
}

data class Ilerleme(val baslik: String, val ad: String, val yapilan: Long, val toplam: Long) {
    val oran: Float get() = if (toplam <= 0) 0f else (yapilan.toFloat() / toplam).coerceIn(0f, 1f)
}

class Mesaj(val yazi: String, val eylem: String? = null, val calistir: (() -> Unit)? = null)

/** Uzun dosya işleri: ekrandan bağımsız çalışır, ilerlemeyi gösterir, iptal edilebilir. */
object Isler {
    private val kapsam = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var aktif: Job? = null

    var ilerleme by mutableStateOf<Ilerleme?>(null); private set
    var mesaj by mutableStateOf<Mesaj?>(null)
    /** Her iş bitince artar; ekranlar listeyi yeniden okur. */
    var surum by mutableIntStateOf(0); private set

    fun yenile() { surum++ }

    fun iptal() { aktif?.cancel() }

    private fun basla(baslik: String, blok: suspend IlerlemeYazici.() -> String?) {
        if (aktif?.isActive == true) { mesaj = Mesaj("Önceki iş sürüyor, bitince tekrar dene."); return }
        ilerleme = Ilerleme(baslik, "", 0, 0)
        aktif = kapsam.launch {
            val y = IlerlemeYazici(baslik)
            val sonuc = try { y.blok() } catch (_: CancellationException) { "İptal edildi" } catch (t: Throwable) { "Olmadı: " + (t.message ?: t.javaClass.simpleName) }
            withContext(Dispatchers.Main) {
                ilerleme = null
                surum++
                if (sonuc != null) mesaj = Mesaj(sonuc)
            }
        }
    }

    class IlerlemeYazici(private val baslik: String) {
        var toplam = 0L
        var yapilan = 0L
        private var son = 0L
        fun yaz(ad: String, zorla: Boolean = false) {
            val simdi = System.currentTimeMillis()
            if (zorla || simdi - son > 80) { son = simdi; Isler.ilerleme = Ilerleme(baslik, ad, yapilan, toplam) }
        }
    }

    fun kopyala(kaynaklar: List<File>, hedef: File, tasi: Boolean) {
        basla(if (tasi) "Taşınıyor" else "Kopyalanıyor") {
            val hc = hedef.canonicalPath + "/"
            for (k in kaynaklar) if (k.isDirectory && hc.startsWith(k.canonicalPath + "/")) error("Bir klasör kendi içine ${if (tasi) "taşınamaz" else "kopyalanamaz"}.")
            var liste = kaynaklar
            if (tasi) {
                // aynı bölümdeyse anında taşınır
                liste = kaynaklar.filter { k ->
                    if (k.parentFile?.absolutePath == hedef.absolutePath) false
                    else !k.renameTo(File(hedef, Depo.benzersiz(hedef, k.name)))
                }
                if (liste.isEmpty()) return@basla "${kaynaklar.size} öğe taşındı"
            }
            toplam = liste.sumOf { Depo.olc(it).first }
            yaz("", true)
            for (k in liste) {
                val t = File(hedef, Depo.benzersiz(hedef, k.name))
                kopyalaOzyineli(k, t)
                if (tasi) k.deleteRecursively()
            }
            "${kaynaklar.size} öğe ${if (tasi) "taşındı" else "kopyalandı"}"
        }
    }

    private suspend fun IlerlemeYazici.kopyalaOzyineli(k: File, t: File) {
        coroutineContext.ensureActive()
        if (k.isDirectory) {
            if (!t.mkdirs() && !t.isDirectory) throw IOException("Klasör oluşturulamadı: ${t.name}")
            for (c in k.listFiles() ?: emptyArray()) kopyalaOzyineli(c, File(t, c.name))
            t.setLastModified(k.lastModified())
            return
        }
        try {
            k.inputStream().use { inp ->
                t.outputStream().use { out ->
                    val buf = ByteArray(256 * 1024)
                    while (true) {
                        coroutineContext.ensureActive()
                        val n = inp.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        yapilan += n
                        yaz(k.name)
                    }
                }
            }
            t.setLastModified(k.lastModified())
        } catch (e: Throwable) {
            t.delete()
            throw e
        }
    }

    /** Çöp kutusuna taşır; "Geri al" ile döner. */
    fun copeAt(kaynaklar: List<File>) {
        basla("Çöp kutusuna taşınıyor") {
            val tasinan = ArrayList<File>()
            kaynaklar.forEachIndexed { i, f ->
                coroutineContext.ensureActive()
                toplam = kaynaklar.size.toLong(); yapilan = i.toLong(); yaz(f.name)
                Cop.tasi(f)?.let { tasinan += it }
            }
            withContext(Dispatchers.Main) {
                mesaj = Mesaj("${tasinan.size} öğe çöp kutusuna taşındı", "Geri al") {
                    kapsam.launch { tasinan.forEach { Cop.geriYukle(it) }; withContext(Dispatchers.Main) { surum++ } }
                }
            }
            null
        }
    }

    /** Çöpe atılanları geri koyar (görüntüleyiciden "Geri al"). */
    fun geriYukle(copte: List<File>) {
        kapsam.launch { copte.forEach { runCatching { Cop.geriYukle(it) } }; withContext(Dispatchers.Main) { surum++ } }
    }

    fun kaliciSil(kaynaklar: List<File>) {
        basla("Siliniyor") {
            kaynaklar.forEachIndexed { i, f ->
                coroutineContext.ensureActive()
                toplam = kaynaklar.size.toLong(); yapilan = i.toLong(); yaz(f.name)
                if (f.absolutePath.startsWith(Cop.dir.absolutePath)) Cop.kaliciSil(f) else f.deleteRecursively()
            }
            "${kaynaklar.size} öğe kalıcı olarak silindi"
        }
    }

    fun sikistir(kaynaklar: List<File>, zip: File) {
        basla("Sıkıştırılıyor") {
            toplam = kaynaklar.sumOf { Depo.olc(it).first }
            try {
                ZipOutputStream(zip.outputStream().buffered(256 * 1024)).use { zo ->
                    val buf = ByteArray(128 * 1024)
                    for (k in kaynaklar) {
                        val taban = k.parentFile!!
                        for (f in k.walkTopDown()) {
                            coroutineContext.ensureActive()
                            if (f.absolutePath == zip.absolutePath) continue
                            val ad = f.relativeTo(taban).invariantSeparatorsPath + if (f.isDirectory) "/" else ""
                            zo.putNextEntry(ZipEntry(ad).apply { time = f.lastModified() })
                            if (f.isFile) f.inputStream().use { inp ->
                                while (true) {
                                    coroutineContext.ensureActive()
                                    val n = inp.read(buf); if (n < 0) break
                                    zo.write(buf, 0, n); yapilan += n; yaz(f.name)
                                }
                            }
                            zo.closeEntry()
                        }
                    }
                }
            } catch (e: Throwable) { zip.delete(); throw e }
            "\"${zip.name}\" oluşturuldu"
        }
    }

    fun cikar(zip: File, hedef: File) {
        basla("Çıkarılıyor") {
            val z = runCatching { ZipFile(zip) }.recoverCatching { ZipFile(zip, Charset.forName("IBM857")) }.getOrThrow()
            z.use {
                val girdiler = z.entries().toList()
                toplam = girdiler.sumOf { it.size.coerceAtLeast(0) }
                hedef.mkdirs()
                val kok = hedef.canonicalPath + File.separator
                val buf = ByteArray(128 * 1024)
                for (e in girdiler) {
                    coroutineContext.ensureActive()
                    val out = File(hedef, e.name)
                    if (!(out.canonicalPath + if (e.isDirectory) File.separator else "").startsWith(kok)) continue // zip-slip koruması
                    if (e.isDirectory) { out.mkdirs(); continue }
                    out.parentFile?.mkdirs()
                    z.getInputStream(e).use { inp ->
                        out.outputStream().use { o ->
                            while (true) {
                                coroutineContext.ensureActive()
                                val n = inp.read(buf); if (n < 0) break
                                o.write(buf, 0, n); yapilan += n; yaz(out.name)
                            }
                        }
                    }
                    if (e.time > 0) out.setLastModified(e.time)
                }
            }
            "\"${zip.name}\" çıkarıldı"
        }
    }
}

/** Dosyayı açma, paylaşma ve başka uygulamaya verme. */
object Acici {
    fun uri(ctx: Context, f: File): Uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".dosyalar", f)

    fun mime(f: File): String = MimeTypeMap.getSingleton().getMimeTypeFromExtension(f.extension.lowercase()) ?: when (f.extension.lowercase()) {
        "apk" -> "application/vnd.android.package-archive"
        else -> "*/*"
    }

    /** Uygulama içi görüntüleyici destekliyorsa onunla, yoksa sistemin "birlikte aç" seçimiyle açar. Arka planda çağrılabilir. */
    suspend fun ac(ctx: Context, f: File) {
        if (Library.isNotebook(f)) { withContext(Dispatchers.Main) { AppState.screen = Screen.Editor(f) }; return }
        if (Library.isDesign(f)) { withContext(Dispatchers.Main) { AppState.screen = Screen.Design(f) }; return }
        if (com.hydrabon.murekkep.piksel.PikselDepo.pikselMi(f)) { withContext(Dispatchers.Main) { AppState.screen = Screen.Piksel(f) }; return }
        val ext = f.extension.lowercase()
        if (ext in DosyaTuru.apkler) { withContext(Dispatchers.Main) { disaAc(ctx, f) }; return }
        // resimler: tam ekran görüntüleyici (aynı klasördeki resimler arasında kaydırılır)
        if (resimMi(f.name)) { withContext(Dispatchers.Main) { AppState.screen = Screen.Resim(f, Screen.Library) }; return }
        val bas = withContext(Dispatchers.IO) {
            runCatching { f.inputStream().use { s -> val b = ByteArray(4096); val n = s.read(b); if (n <= 0) ByteArray(0) else b.copyOf(n) } }.getOrDefault(ByteArray(0))
        }
        val kind = Kinds.detect(f.name, mime(f).takeIf { it != "*/*" }, bas)
        withContext(Dispatchers.Main) {
            if (kind == Kind.UNKNOWN) disaAc(ctx, f)
            else {
                val u = runCatching { uri(ctx, f) }.getOrNull()
                if (u == null) disaAc(ctx, f) else AppState.screen = Screen.Viewer(u, f.name, Screen.Library)
            }
        }
    }

    fun disaAc(ctx: Context, f: File) {
        val u = runCatching { uri(ctx, f) }.getOrElse { Isler.mesaj = Mesaj("Bu dosya açılamıyor."); return }
        val i = Intent(Intent.ACTION_VIEW).setDataAndType(u, mime(f)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try { ctx.startActivity(Intent.createChooser(i, "Birlikte aç").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        catch (_: ActivityNotFoundException) { Isler.mesaj = Mesaj("Bu dosyayı açabilecek uygulama bulunamadı.") }
    }

    fun paylas(ctx: Context, dosyalar: List<File>) {
        val ff = dosyalar.filter { it.isFile }
        if (ff.isEmpty()) { Isler.mesaj = Mesaj("Klasörler paylaşılamaz; önce sıkıştırabilirsin."); return }
        val uris = ff.mapNotNull { runCatching { uri(ctx, it) }.getOrNull() }
        if (uris.isEmpty()) return
        val tipler = ff.map { mime(it) }.distinct()
        val tip = if (tipler.size == 1) tipler[0] else tipler.map { it.substringBefore('/') }.distinct().singleOrNull()?.let { "$it/*" } ?: "*/*"
        val i = if (uris.size == 1) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
        else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
        i.type = tip
        i.clipData = ClipData.newRawUri(null, uris[0]).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try { ctx.startActivity(Intent.createChooser(i, "Paylaş").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        catch (_: ActivityNotFoundException) { Isler.mesaj = Mesaj("Paylaşacak uygulama bulunamadı.") }
        if (dosyalar.size != ff.size) Isler.mesaj = Mesaj("Klasörler paylaşıma eklenmedi.")
    }
}
