package com.hydrabon.murekkep

import android.content.Context
import android.os.Environment
import androidx.ink.storage.decode
import androidx.ink.storage.encode
import androidx.ink.strokes.Stroke
import androidx.ink.strokes.StrokeInputBatch
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File

const val NOTEBOOK_EXT = ".defter"
private const val TRASH = ".cop"
private const val MAGIC = 0x4D524B31 // "MRK1"

/** Notların durduğu kök klasör: izin varsa Belgeler/Mürekkep, yoksa uygulamanın kendi klasörü. */
object Library {
    lateinit var appContext: Context

    val publicRoot: File get() = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), "Mürekkep")
    val privateRoot: File get() = File(appContext.getExternalFilesDir(null) ?: appContext.filesDir, "Mürekkep")

    fun hasPublicAccess() = Environment.isExternalStorageManager()

    val root: File
        get() {
            val r = if (hasPublicAccess()) publicRoot else privateRoot
            r.mkdirs()
            return r
        }

    /** İzin sonradan verildiyse eski notları görünür klasöre taşır. */
    fun migrateIfNeeded() {
        if (!hasPublicAccess()) return
        val old = privateRoot
        val kids = old.listFiles() ?: return
        if (kids.isEmpty()) return
        publicRoot.mkdirs()
        for (f in kids) {
            var target = File(publicRoot, f.name)
            if (target.exists()) target = File(publicRoot, uniqueName(publicRoot, f.name))
            if (!f.renameTo(target)) { f.copyRecursively(target, overwrite = false); f.deleteRecursively() }
        }
    }

    fun isNotebook(f: File) = f.isDirectory && f.name.endsWith(NOTEBOOK_EXT)
    fun isDesign(f: File) = f.isDirectory && f.name.endsWith(DESIGN_EXT)
    /** Defter ya da tasarım: kütüphanede açılan belge (klasör değil). */
    fun isDoc(f: File) = isNotebook(f) || isDesign(f)
    fun displayName(f: File) = when {
        f.name.endsWith(NOTEBOOK_EXT) -> f.name.removeSuffix(NOTEBOOK_EXT)
        f.name.endsWith(DESIGN_EXT) -> f.name.removeSuffix(DESIGN_EXT)
        else -> f.name
    }

    fun list(dir: File): List<File> {
        val all = dir.listFiles()?.filter { it.isDirectory && !it.name.startsWith(".") } ?: emptyList()
        val folders = all.filter { !isDoc(it) }.sortedBy { it.name.lowercase() }
        val books = all.filter { isDoc(it) }.sortedByDescending { lastModified(it) }
        return folders + books
    }

    fun searchAll(query: String): List<File> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return emptyList()
        return root.walkTopDown().onEnter { !it.name.startsWith(".") || it == root }
            .filter { isDoc(it) && displayName(it).lowercase().contains(q) }
            .sortedByDescending { lastModified(it) }.toList()
    }

    fun lastModified(book: File): Long {
        val meta = File(book, if (isDesign(book)) "tasarim.json" else "defter.json")
        return if (meta.exists()) meta.lastModified() else book.lastModified()
    }

    fun safeName(name: String) = name.trim().replace(Regex("[\\\\/:*?\"<>|]"), "-").ifBlank { "Adsız" }.take(80)

    fun uniqueName(dir: File, name: String): String {
        if (!File(dir, name).exists()) return name
        val ext = when { name.endsWith(NOTEBOOK_EXT) -> NOTEBOOK_EXT; name.endsWith(DESIGN_EXT) -> DESIGN_EXT; else -> "" }
        val base = name.removeSuffix(ext)
        var i = 2
        while (File(dir, "$base ($i)$ext").exists()) i++
        return "$base ($i)$ext"
    }

    fun createFolder(parent: File, name: String): File {
        val f = File(parent, uniqueName(parent, safeName(name)))
        f.mkdirs()
        return f
    }

    fun createNotebook(parent: File, name: String, template: PaperTemplate, paper: PaperColor, landscape: Boolean): File {
        val dir = File(parent, uniqueName(parent, safeName(name) + NOTEBOOK_EXT))
        dir.mkdirs()
        val nb = Notebook(dir)
        nb.title = displayName(dir)
        nb.pages += Page(newId(), if (landscape) PageSize.A4H else PageSize.W, if (landscape) PageSize.W else PageSize.A4H, template, paper)
        nb.pages[0].loaded = true
        nb.saveMeta()
        return dir
    }

    fun importPdf(parent: File, name: String, input: java.io.InputStream): File {
        val dir = File(parent, uniqueName(parent, safeName(name) + NOTEBOOK_EXT))
        dir.mkdirs()
        try {
        val pdf = File(dir, "kaynak.pdf")
        pdf.outputStream().use { input.copyTo(it) }
        if (pdf.length() == 0L) throw IllegalStateException("PDF dosyası boş ya da okunamadı")
        val nb = Notebook(dir)
        nb.title = displayName(dir)
        nb.pdfFile = "kaynak.pdf"
        val sizes = PdfSource.pageSizes(pdf)
        if (sizes.isEmpty()) { dir.deleteRecursively(); throw IllegalStateException("PDF açılamadı") }
        sizes.forEachIndexed { i, (w, h) ->
            val pw = PageSize.W
            val ph = PageSize.W * h / w
            nb.pages += Page(newId(), pw, ph, PaperTemplate.PDF, PaperColor.BEYAZ, i).also { it.loaded = true }
        }
        nb.saveMeta()
        } catch (t: Throwable) {
            dir.deleteRecursively()
            throw t
        }
        return dir
    }

    fun rename(f: File, newName: String): File {
        val ext = when { isNotebook(f) -> NOTEBOOK_EXT; isDesign(f) -> DESIGN_EXT; else -> "" }
        val target = File(f.parentFile, uniqueName(f.parentFile!!, safeName(newName) + ext))
        if (f.renameTo(target)) {
            if (isNotebook(target)) runCatching { val nb = Notebook(target); nb.loadMeta(); nb.title = displayName(target); nb.saveMeta() }
            if (isDesign(target)) runCatching { val d = DesignDoc.open(target); d.title = displayName(target); d.save() }
            return target
        }
        return f
    }

    fun move(f: File, toDir: File): Boolean {
        if (toDir.absolutePath.startsWith(f.absolutePath)) return false
        return f.renameTo(File(toDir, uniqueName(toDir, f.name)))
    }

    fun allFolders(): List<File> = listOf(root) + root.walkTopDown().onEnter { !it.name.startsWith(".") && !isDoc(it) }
        .filter { it != root && it.isDirectory && !isDoc(it) && !it.name.startsWith(".") }.toList()

    /** Kökün altındaki bütün tasarımlar (Creativity+ listesi), en son değişen önce. Gizli klasörlere ve defterlerin içine girmez. */
    fun allDesigns(): List<File> {
        val out = ArrayList<File>()
        fun gez(d: File) {
            d.listFiles()?.forEach { f ->
                if (f.isDirectory && !f.name.startsWith(".")) { if (isDesign(f)) out += f else if (!isNotebook(f)) gez(f) }
            }
        }
        gez(root)
        return out.sortedByDescending { lastModified(it) }
    }

    // Çöp kutusu: silinen 30 gün durur. Biçim ve yer (kök/.cop) eskisiyle aynı; mantık DefterCopu.kt'de.
    val trashDir: File get() = File(root, TRASH).also { it.mkdirs() }
    private val cop: DefterCopu get() = DefterCopu(trashDir, root, ::uniqueName)

    /** Çöpe taşır; olmazsa false (dosya yerinde kalır). */
    fun trash(f: File): Boolean = cop.tasi(f) != null

    fun trashItems(): List<File> = cop.liste()

    fun trashDisplay(f: File) = displayName(File(CopKurali.asilAd(f.name)))
    fun trashedAt(f: File) = cop.silinme(f)
    /** Silinmeden önceki klasör (kayıt yoksa null). */
    fun trashOrigin(f: File): File? = cop.eskiYer(f)

    /** Geri getirir; olmazsa null. */
    fun restore(f: File): File? = cop.geriAl(f)

    fun deleteForever(f: File) = cop.kaliciSil(f)

    fun purgeOldTrash() = cop.eskileriTemizle()
}

/** Bir defter: klasör içinde defter.json + sayfalar/<id>.mrk + isteğe bağlı kaynak.pdf ve ses/. */
class Notebook(val dir: File) {
    var title: String = Library.displayName(dir)
    var pdfFile: String? = null
    val pages = ArrayList<Page>()
    val recordings = ArrayList<Recording>()
    var lastPage = 0
    var created = System.currentTimeMillis()

    private val metaFile get() = File(dir, "defter.json")
    private val pagesDir get() = File(dir, "sayfalar").also { it.mkdirs() }
    fun pageFile(p: Page) = File(pagesDir, p.id + ".mrk")
    val pdf: File? get() = pdfFile?.let { File(dir, it) }?.takeIf { it.exists() }
    val audioDir: File get() = File(dir, "ses").also { it.mkdirs() }
    val coverFile get() = File(dir, "kapak.png")

    fun loadMeta() {
        val o = JSONObject(metaFile.readText())
        title = o.optString("ad", title)
        pdfFile = if (o.isNull("pdf")) null else o.optString("pdf", "").ifBlank { null }
        lastPage = o.optInt("sonSayfa", 0)
        created = o.optLong("olusturma", created)
        pages.clear()
        val arr = o.getJSONArray("sayfalar")
        for (i in 0 until arr.length()) {
            val p = arr.getJSONObject(i)
            pages += Page(
                p.getString("id"),
                p.optDouble("w", PageSize.W.toDouble()).toFloat(),
                p.optDouble("h", PageSize.A4H.toDouble()).toFloat(),
                runCatching { PaperTemplate.valueOf(p.optString("sablon", "BOS")) }.getOrDefault(PaperTemplate.BOS),
                runCatching { PaperColor.valueOf(p.optString("renk", "BEYAZ")) }.getOrDefault(PaperColor.BEYAZ),
                p.optInt("pdf", -1),
            )
        }
        recordings.clear()
        val recs = o.optJSONArray("kayitlar") ?: JSONArray()
        for (i in 0 until recs.length()) {
            val r = recs.getJSONObject(i)
            recordings += Recording(r.getString("dosya"), r.getLong("baslangic"), r.optLong("sure", 0))
        }
    }

    fun saveMeta() {
        val o = JSONObject()
        o.put("surum", 1)
        o.put("ad", title)
        o.put("pdf", pdfFile ?: JSONObject.NULL)
        o.put("sonSayfa", lastPage)
        o.put("olusturma", created)
        o.put("degisiklik", System.currentTimeMillis())
        val arr = JSONArray()
        for (p in pages) {
            arr.put(JSONObject().apply {
                put("id", p.id); put("w", p.width.toDouble()); put("h", p.height.toDouble())
                put("sablon", p.template.name); put("renk", p.paper.name); put("pdf", p.pdfIndex)
            })
        }
        o.put("sayfalar", arr)
        val recs = JSONArray()
        for (r in recordings) recs.put(JSONObject().apply { put("dosya", r.file); put("baslangic", r.start); put("sure", r.durationMs) })
        o.put("kayitlar", recs)
        atomicWrite(metaFile, o.toString(1).toByteArray())
    }

    /** Sayfanın çizgilerini diskten okur (arka planda çağrılabilir). */
    fun readStrokes(p: Page): List<InkStroke> {
        val f = pageFile(p)
        if (!f.exists()) return emptyList()
        val out = ArrayList<InkStroke>()
        DataInputStream(f.inputStream().buffered()).use { inp ->
            if (inp.readInt() != MAGIC) return emptyList()
            val version = inp.readInt() // 1: yalnız çizgi, 2: her kaydın sonunda yazı bilgisi
            val n = inp.readInt()
            repeat(n) {
                val kind = PenKind.of(inp.readByte().toInt())
                val color = inp.readInt()
                val size = inp.readFloat()
                val seq = inp.readLong()
                val created = inp.readLong()
                val len = inp.readInt()
                val bytes = ByteArray(len)
                inp.readFully(bytes)
                var text: TextItem? = null
                if (version >= 2 && inp.readByte().toInt() == 1) {
                    val str = inp.readUTF()
                    val tSize = inp.readFloat()
                    text = TextItem(str, tSize)
                }
                runCatching {
                    val batch = StrokeInputBatch.decode(ByteArrayInputStream(bytes))
                    if (batch.size > 0) out += InkStroke(Stroke(Brushes.make(kind, color, size), batch), kind, color, size, seq, created, text)
                }
            }
        }
        return out
    }

    fun writeStrokes(p: Page, strokes: List<InkStroke>) {
        val bos = ByteArrayOutputStream()
        DataOutputStream(bos).use { out ->
            // Yazı yoksa eski biçim (1) kalır; böylece yazısız sayfalar eski sürümle de açılır.
            val version = if (strokes.any { it.text != null }) 2 else 1
            out.writeInt(MAGIC); out.writeInt(version); out.writeInt(strokes.size)
            val tmp = ByteArrayOutputStream()
            for (s in strokes) {
                tmp.reset()
                s.stroke.inputs.encode(tmp)
                out.writeByte(s.kind.code); out.writeInt(s.color); out.writeFloat(s.size)
                out.writeLong(s.seq); out.writeLong(s.createdAt)
                out.writeInt(tmp.size()); tmp.writeTo(out)
                if (version >= 2) {
                    val t = s.text
                    if (t == null) out.writeByte(0) else { out.writeByte(1); out.writeUTF(t.text); out.writeFloat(t.size) }
                }
            }
        }
        atomicWrite(pageFile(p), bos.toByteArray())
    }

    fun deletePageFile(p: Page) { pageFile(p).delete() }

    companion object {
        fun open(dir: File): Notebook = Notebook(dir).also { it.loadMeta() }

        fun atomicWrite(f: File, bytes: ByteArray) {
            f.parentFile?.mkdirs()
            val tmp = File(f.parentFile, f.name + ".tmp")
            tmp.outputStream().use { it.write(bytes); it.fd.sync() }
            if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
        }
    }
}
