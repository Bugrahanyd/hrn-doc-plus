package com.hydrabon.murekkep

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File

/** PDF/PNG üretir; Aktar'a ya da başka uygulamaya gönderir; İndirilenler'e kaydeder. */
object Exporter {
    private const val PT_PER_UNIT = 595f / 1000f // A4 genişliği 595 pt

    /** Defterin tamamını (ya da tek sayfasını) PDF dosyasına yazar. Çizgiler vektör kalır. */
    fun writePdf(nb: Notebook, out: File, onlyPage: Int? = null, progress: (Int, Int) -> Unit = { _, _ -> }) {
        val pdf = nb.pdf?.let { runCatching { PdfSource(it) }.getOrNull() }
        val doc = PdfDocument()
        try {
            val indices = onlyPage?.let { listOf(it) } ?: nb.pages.indices.toList()
            indices.forEachIndexed { n, i ->
                val p = nb.pages[i]
                val strokes = if (p.loaded) synchronized(p.strokes) { ArrayList(p.strokes) } else nb.readStrokes(p)
                val info = PdfDocument.PageInfo.Builder((p.width * PT_PER_UNIT).toInt(), (p.height * PT_PER_UNIT).toInt(), n + 1).create()
                val page = doc.startPage(info)
                page.canvas.scale(PT_PER_UNIT, PT_PER_UNIT)
                OffscreenDraw.drawPage(page.canvas, p, strokes, pdf, 1700)
                doc.finishPage(page)
                progress(n + 1, indices.size)
            }
            out.parentFile?.mkdirs()
            out.outputStream().use { doc.writeTo(it) }
        } finally {
            doc.close()
            pdf?.close()
        }
    }

    fun pagePng(nb: Notebook, index: Int, out: File) {
        val p = nb.pages[index]
        val pdf = nb.pdf?.let { runCatching { PdfSource(it) }.getOrNull() }
        try {
            val strokes = if (p.loaded) synchronized(p.strokes) { ArrayList(p.strokes) } else nb.readStrokes(p)
            val bmp = OffscreenDraw.renderBitmap(p, strokes, pdf, 2000)
            out.parentFile?.mkdirs()
            out.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bmp.recycle()
        } finally { pdf?.close() }
    }

    fun shareDir(ctx: Context) = File(ctx.cacheDir, "paylas").also { it.mkdirs(); it.listFiles()?.forEach { f -> if (System.currentTimeMillis() - f.lastModified() > 3600_000) f.delete() } }

    fun uriFor(ctx: Context, f: File): Uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".dosyalar", f)

    /** Aktar (NW Aktar uygulaması) yüklüyse doğrudan ona, değilse paylaş menüsüne gönderir. Aktar bulunduysa true. */
    fun sendToAktar(ctx: Context, f: File, mime: String): Boolean {
        val uri = uriFor(ctx, f)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TITLE, f.name)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val pm = ctx.packageManager
        val targets = pm.queryIntentActivities(send, PackageManager.MATCH_DEFAULT_ONLY)
        val aktar = targets.firstOrNull { it.loadLabel(pm).toString().contains("aktar", ignoreCase = true) && it.activityInfo.packageName != ctx.packageName }
        if (aktar != null) {
            send.setClassName(aktar.activityInfo.packageName, aktar.activityInfo.name)
            ctx.startActivity(send.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return true
        }
        shareChooser(ctx, f, mime)
        return false
    }

    fun shareChooser(ctx: Context, f: File, mime: String) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uriFor(ctx, f))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        ctx.startActivity(Intent.createChooser(send, f.name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** İndirilenler/Mürekkep klasörüne kopyalar (izin gerekmez). Görünen yolu döner. */
    fun saveToDownloads(ctx: Context, f: File, mime: String): String {
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, f.name)
            put(MediaStore.Downloads.MIME_TYPE, mime)
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Mürekkep")
        }
        val uri = ctx.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: error("Kaydedilemedi")
        ctx.contentResolver.openOutputStream(uri)!!.use { out -> f.inputStream().use { it.copyTo(out) } }
        return "İndirilenler/Mürekkep/${f.name}"
    }

    /** Resimler/Mürekkep klasörüne (galeride görünür) kaydeder. Görünen yolu döner. */
    fun saveToGallery(ctx: Context, f: File, mime: String): String {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, f.name)
            put(MediaStore.Images.Media.MIME_TYPE, mime)
            put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Mürekkep")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val cr = ctx.contentResolver
        val uri = cr.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: error("Galeriye kaydedilemedi")
        cr.openOutputStream(uri)!!.use { out -> f.inputStream().use { it.copyTo(out) } }
        values.clear(); values.put(MediaStore.Images.Media.IS_PENDING, 0)
        cr.update(uri, values, null, null)
        return "Resimler/Mürekkep/${f.name}"
    }

    fun fileName(title: String, ext: String) = Library.safeName(title) + "." + ext
}
