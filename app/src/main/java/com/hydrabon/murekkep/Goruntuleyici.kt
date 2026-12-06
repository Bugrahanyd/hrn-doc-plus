package com.hydrabon.murekkep

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AColor
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.SystemClock
import android.util.LruCache
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.NavigateBefore
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Flare
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.Executors
import java.util.zip.ZipFile

/** Görüntüleyicide gösterilecek hazır içerik. */
sealed class Shown {
    class Web(val html: String?, val url: String?, val zip: ZipFile?, val book: Epub.Book? = null, val res: Map<String, Pair<String, ByteArray>> = emptyMap()) : Shown()
    class Deck(val deck: SlideDeck, val pdfFile: File? = null) : Shown()
    /** Resim: çözülmez, tam ekran resim görüntüleyiciye (dosyalar/ResimEkrani.kt) verilir. */
    data object Picture : Shown()
    class Media(val uri: Uri, val video: Boolean) : Shown()
    class Archive(val zip: ZipFile, val entries: List<java.util.zip.ZipEntry>) : Shown()
}

class Opened(val uri: Uri, val name: String, val mime: String?, val kind: Kind, val file: File?, val shown: Shown)

private val renderPool = Executors.newSingleThreadExecutor().asCoroutineDispatcher()

object Opener {
    private const val MAX_TEXT = 8 * 1024 * 1024

    fun cacheRoot(ctx: Context) = File(ctx.cacheDir, "acilan").apply { mkdirs() }

    /** Bir günden eski açılmış kopyaları siler. */
    fun cleanOld(ctx: Context) = runCatching {
        val limit = System.currentTimeMillis() - 24 * 3600_000L
        cacheRoot(ctx).listFiles()?.forEach { if (it.lastModified() < limit) it.deleteRecursively() }
    }

    fun safe(name: String) = name.replace(Regex("[\\\\/:*?\"<>|\\u0000-\\u001F]"), "_").take(120).ifBlank { "dosya" }

    fun copyToCache(ctx: Context, uri: Uri, name: String): File {
        if (uri.scheme == "file") uri.path?.let { val f = File(it); if (f.exists()) return f }
        val dir = File(cacheRoot(ctx), System.nanoTime().toString(36)).apply { mkdirs() }
        val f = File(dir, safe(name))
        ctx.contentResolver.openInputStream(uri)!!.use { input -> f.outputStream().use { input.copyTo(it) } }
        return f
    }

    fun head(ctx: Context, uri: Uri): ByteArray = runCatching {
        ctx.contentResolver.openInputStream(uri)!!.use { s -> val b = ByteArray(4096); val n = s.read(b); if (n <= 0) ByteArray(0) else b.copyOf(n) }
    }.getOrDefault(ByteArray(0))

    fun decodeText(b: ByteArray): String {
        if (b.size >= 2 && b[0] == 0xFF.toByte() && b[1] == 0xFE.toByte()) return String(b, 2, b.size - 2, Charsets.UTF_16LE)
        if (b.size >= 2 && b[0] == 0xFE.toByte() && b[1] == 0xFF.toByte()) return String(b, 2, b.size - 2, Charsets.UTF_16BE)
        val start = if (b.size >= 3 && b[0] == 0xEF.toByte() && b[1] == 0xBB.toByte() && b[2] == 0xBF.toByte()) 3 else 0
        val dec = Charsets.UTF_8.newDecoder().onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
        return runCatching { dec.decode(java.nio.ByteBuffer.wrap(b, start, b.size - start)).toString() }.getOrElse { String(b, java.nio.charset.Charset.forName("windows-1254")) }
    }

    private fun readText(ctx: Context, uri: Uri): String = ctx.contentResolver.openInputStream(uri)!!.use { s ->
        val out = java.io.ByteArrayOutputStream(); val buf = ByteArray(65536)
        while (true) { val n = s.read(buf); if (n < 0 || out.size() > MAX_TEXT) break; out.write(buf, 0, n) }
        decodeText(out.toByteArray())
    }

    fun open(ctx: Context, uri: Uri, givenName: String?): Opened {
        val name = givenName ?: displayNameOf(ctx, uri) ?: "dosya"
        val mime = runCatching { ctx.contentResolver.getType(uri) }.getOrNull()
        val kind = Kinds.detect(name, mime, head(ctx, uri))
        fun zipOf(): Pair<File, ZipFile> { val f = copyToCache(ctx, uri, name); return f to ZipFile(f) }
        return when (kind) {
            Kind.PDF -> { val f = copyToCache(ctx, uri, name); val d = PdfDeck(f); if (d.count == 0) error("PDF açılamadı (bozuk ya da şifreli olabilir)"); Opened(uri, name, mime, kind, f, Shown.Deck(d, f)) }
            Kind.PPTX -> { val (f, z) = zipOf(); Opened(uri, name, mime, kind, f, Shown.Deck(PptxDeck(z))) }
            Kind.ODP -> { val (f, z) = zipOf(); Opened(uri, name, mime, kind, f, Shown.Deck(OdpDeck(z))) }
            Kind.DOCX -> { val (f, z) = zipOf(); Opened(uri, name, mime, kind, f, Shown.Web(Docx.toHtml(z), null, z)) }
            Kind.ODT -> { val (f, z) = zipOf(); Opened(uri, name, mime, kind, f, Shown.Web(Odt.toHtml(z), null, z)) }
            Kind.XLSX -> { val (f, z) = zipOf(); Opened(uri, name, mime, kind, f, Shown.Web(Sheets.html(Sheets.xlsx(z)), null, z)) }
            Kind.ODS -> { val (f, z) = zipOf(); Opened(uri, name, mime, kind, f, Shown.Web(Sheets.html(Sheets.ods(z)), null, z)) }
            Kind.EPUB -> { val (f, z) = zipOf(); val book = Epub.read(z); if (book.chapters.isEmpty()) error("E-kitapta bölüm yok"); Opened(uri, name, mime, kind, f, Shown.Web(null, DOC_ZIP + book.chapters[0].second, z, book)) }
            Kind.DOC -> { val f = copyToCache(ctx, uri, name); Opened(uri, name, mime, kind, f, Shown.Web(OldOffice.docHtml(Cfb(f)), null, null)) }
            Kind.PPT -> { val f = copyToCache(ctx, uri, name); Opened(uri, name, mime, kind, f, Shown.Web(OldOffice.pptHtml(Cfb(f)), null, null)) }
            Kind.XLS -> { val f = copyToCache(ctx, uri, name); Opened(uri, name, mime, kind, f, Shown.Web(Sheets.html(OldOffice.xlsSheets(Cfb(f)), "Eski Excel biçimi: değerler gösteriliyor, formüller ve biçimler gösterilemiyor."), null, null)) }
            Kind.CSV -> Opened(uri, name, mime, kind, null, Shown.Web(Sheets.html(Sheets.csv(readText(ctx, uri))), null, null))
            Kind.MARKDOWN -> Opened(uri, name, mime, kind, null, Shown.Web(TextDocs.markdown(readText(ctx, uri)), null, null))
            Kind.RTF -> Opened(uri, name, mime, kind, null, Shown.Web(TextDocs.rtf(readText(ctx, uri)), null, null))
            Kind.TEXT -> Opened(uri, name, mime, kind, null, Shown.Web(TextDocs.plain(readText(ctx, uri)), null, null))
            Kind.HTML -> Opened(uri, name, mime, kind, null, Shown.Web(readText(ctx, uri), null, null))
            Kind.SVG -> {
                val svg = readText(ctx, uri).replace(Regex("(?is)<script.*?</script>"), "")
                Opened(uri, name, mime, kind, null, Shown.Web("<!doctype html><html><head><meta name='viewport' content='width=device-width'><style>body{margin:0;background:#2a2d33;text-align:center;color:#9aa3af;font:13px sans-serif}img{width:92vw;max-height:88vh;object-fit:contain;margin:4vh auto 8px;display:block;background:#fff}</style></head><body><img src='${DOC_BASE}r/cizim.svg' alt='SVG çizilemedi'><div>SVG çizim</div></body></html>", null, null, res = mapOf("cizim.svg" to ("image/svg+xml" to svg.toByteArray()))))
            }
            Kind.IMAGE -> Opened(uri, name, mime, kind, null, Shown.Picture)
            Kind.AUDIO, Kind.VIDEO -> Opened(uri, name, mime, kind, null, Shown.Media(uri, kind == Kind.VIDEO))
            Kind.ZIP -> { val (f, z) = zipOf(); val list = z.entries().toList().filter { !it.isDirectory && !it.name.startsWith("__MACOSX") }.sortedBy { it.name.lowercase() }; Opened(uri, name, mime, kind, f, Shown.Archive(z, list)) }
            Kind.UNKNOWN -> error("Bu dosya türü tanınmadı.")
        }
    }

    /** Arşivin içindeki bir dosyayı çıkarıp açılabilir adres verir. */
    fun extract(ctx: Context, z: ZipFile, e: java.util.zip.ZipEntry): Pair<Uri, String> {
        val name = safe(e.name.substringAfterLast('/'))
        val dir = File(cacheRoot(ctx), System.nanoTime().toString(36)).apply { mkdirs() }
        val f = File(dir, name)
        if (e.size > 2L * 1024 * 1024 * 1024) error("Dosya çok büyük")
        z.getInputStream(e).use { input -> f.outputStream().use { input.copyTo(it) } }
        return FileProvider.getUriForFile(ctx, ctx.packageName + ".dosyalar", f) to name
    }

    fun openElsewhere(ctx: Context, uri: Uri, file: File?, mime: String?) {
        val target = file?.let { runCatching { FileProvider.getUriForFile(ctx, ctx.packageName + ".dosyalar", it) }.getOrNull() } ?: uri
        val type = mime ?: file?.let { android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(it.extension.lowercase()) } ?: "*/*"
        val i = Intent(Intent.ACTION_VIEW).setDataAndType(target, type).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try { ctx.startActivity(Intent.createChooser(i, "Başka uygulamada aç").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        catch (_: ActivityNotFoundException) { AppState.error = "Bu dosyayı açabilecek başka uygulama bulunamadı." }
    }
}

// =====================================================================
// Ekran
// =====================================================================

@Composable
fun ViewerScreen(uri: Uri, givenName: String?, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    BackHandler { onBack() }
    var opened by remember(uri) { mutableStateOf<Opened?>(null) }
    var failure by remember(uri) { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf<String?>(null) }
    var present by remember(uri) { mutableStateOf<Int?>(null) }
    val webRef = remember { arrayOfNulls<WebView>(1) }
    var chapter by remember(uri) { mutableIntStateOf(0) }
    var showChapters by remember { mutableStateOf(false) }

    LaunchedEffect(uri) {
        withContext(Dispatchers.IO) { Opener.cleanOld(ctx) }
        val r = runCatching { withContext(Dispatchers.IO) { Opener.open(ctx, uri, givenName) } }
        r.onSuccess { opened = it }.onFailure { failure = friendly(it) }
    }
    DisposableEffect(uri) {
        onDispose {
            when (val s = opened?.shown) {
                is Shown.Deck -> s.deck.close()
                is Shown.Web -> runCatching { s.zip?.close() }
                is Shown.Archive -> runCatching { s.zip.close() }
                else -> {}
            }
        }
    }

    val o = opened
    val title = o?.name ?: givenName ?: displayNameOf(ctx, uri) ?: "Dosya"

    // Resim ve ses/video: siyah zeminli tam ekran (durum çubuğu da siyah)
    val tamEkran = failure == null && (o?.shown is Shown.Picture || o?.shown is Shown.Media)
    DisposableEffect(tamEkran) { AppState.blackViewer = tamEkran; onDispose { AppState.blackViewer = false } }
    if (failure == null && o != null) {
        when (val s = o.shown) {
            is Shown.Picture -> {
                val k = remember(uri) { com.hydrabon.murekkep.dosyalar.ResimKaynagi(null, uri, title, -1, 0, o.mime) }
                com.hydrabon.murekkep.dosyalar.ResimGezgini(listOf(k), 0, onBack)
                return
            }
            is Shown.Media -> {
                MediaShell(s, title, onBack, onOther = { Opener.openElsewhere(ctx, uri, o.file, o.mime) }) { failure = it }
                return
            }
            else -> {}
        }
    }

    fun exportToNotebook() {
        val op = opened ?: return
        busy = "Deftere aktarılıyor…"
        scope.launch {
            val res = runCatching {
                val base = op.name.substringBeforeLast('.').ifBlank { "Belge" }
                val pdf: File = when (val s = op.shown) {
                    is Shown.Deck -> s.pdfFile ?: withContext(renderPool) { deckToPdf(ctx, s.deck) }
                    is Shown.Web -> { val w = webRef[0] ?: error("Sayfa hazır değil"); webToPdf(ctx, w) }
                    else -> error("Bu dosya deftere aktarılamaz")
                }
                withContext(Dispatchers.IO) { pdf.inputStream().use { Library.importPdf(AppState.libraryDir ?: Library.root, base, it) } }
            }
            busy = null
            res.onSuccess { AppState.screen = Screen.Editor(it) }.onFailure { AppState.error = "Deftere aktarılamadı: ${friendly(it)}" }
        }
    }

    val renk = MaterialTheme.colorScheme
    Box(Modifier.fillMaxSize().background(renk.background)) {
        Column(Modifier.fillMaxSize()) {
            Surface(color = renk.background, contentColor = renk.onSurface) {
                Row(Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri") }
                    Column(Modifier.weight(1f)) {
                        Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        o?.let { Text(Kinds.label(it.kind) + ((it.shown as? Shown.Deck)?.let { d -> " · ${d.deck.count} sayfa" } ?: ""), color = renk.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) }
                    }
                    val shown = o?.shown
                    if (shown is Shown.Web && shown.book != null) {
                        IconButton(onClick = { if (chapter > 0) { chapter--; webRef[0]?.loadUrl(DOC_ZIP + shown.book.chapters[chapter].second) } }, enabled = chapter > 0) { Icon(Icons.AutoMirrored.Filled.NavigateBefore, "Önceki bölüm") }
                        Box {
                            TextButton(onClick = { showChapters = true }) { Icon(Icons.Filled.MenuBook, null); Spacer(Modifier.width(4.dp)); Text("${chapter + 1}/${shown.book.chapters.size}") }
                            DropdownMenu(showChapters, { showChapters = false }) {
                                shown.book.chapters.forEachIndexed { i, (t, p) -> DropdownMenuItem(text = { Text(t, maxLines = 1) }, onClick = { showChapters = false; chapter = i; webRef[0]?.loadUrl(DOC_ZIP + p) }) }
                            }
                        }
                        IconButton(onClick = { if (chapter < shown.book.chapters.size - 1) { chapter++; webRef[0]?.loadUrl(DOC_ZIP + shown.book.chapters[chapter].second) } }, enabled = chapter < shown.book.chapters.size - 1) { Icon(Icons.AutoMirrored.Filled.NavigateNext, "Sonraki bölüm") }
                    }
                    if (shown is Shown.Deck) TextButton(onClick = { present = 0 }) { Icon(Icons.Filled.Slideshow, null); Spacer(Modifier.width(4.dp)); Text("Sunum") }
                    if (shown is Shown.Deck || (shown is Shown.Web && shown.book == null)) TextButton(onClick = { exportToNotebook() }) { Icon(Icons.Filled.NoteAdd, null); Spacer(Modifier.width(4.dp)); Text("Deftere aktar") }
                    IconButton(onClick = { Opener.openElsewhere(ctx, uri, o?.file, o?.mime) }) { Icon(Icons.AutoMirrored.Filled.OpenInNew, "Başka uygulamada aç") }
                }
            }
            HorizontalDivider(color = renk.outlineVariant)
            Box(Modifier.fillMaxSize()) {
                when {
                    failure != null -> FailureView(failure!!) { Opener.openElsewhere(ctx, uri, null, null) }
                    o == null -> Loading("Açılıyor…")
                    else -> when (val s = o.shown) {
                        is Shown.Web -> WebDoc(s, webRef)
                        is Shown.Deck -> DeckList(s.deck) { present = it }
                        is Shown.Picture, is Shown.Media -> {} // yukarıda tam ekran
                        is Shown.Archive -> ArchiveList(s) { e ->
                            scope.launch {
                                val r = runCatching { withContext(Dispatchers.IO) { Opener.extract(ctx, s.zip, e) } }
                                r.onSuccess { (u, n) -> val back = AppState.screen; AppState.screen = Screen.Viewer(u, n, back) }.onFailure { AppState.error = "Açılamadı: ${friendly(it)}" }
                            }
                        }
                    }
                }
            }
        }
        val deck = (o?.shown as? Shown.Deck)?.deck
        if (present != null && deck != null) Presenter(deck, present!!) { present = null }
        busy?.let {
            Box(Modifier.fillMaxSize().background(Color(0x99000000)), contentAlignment = Alignment.Center) {
                Box(Modifier.widthIn(max = 420.dp).height(180.dp).clip(RoundedCornerShape(24.dp)).background(renk.surfaceContainerHigh)) { Loading(it) }
            }
        }
    }
}

private fun friendly(t: Throwable): String = when (t) {
    is OutOfMemoryError -> "Dosya bu cihaz için çok büyük."
    is java.util.zip.ZipException -> "Dosya bozuk ya da şifreli görünüyor."
    is SecurityException -> "Bu dosyayı okuma izni yok."
    is java.io.FileNotFoundException -> "Dosya bulunamadı."
    else -> t.message?.takeIf { it.isNotBlank() && it.length < 160 && !it.contains("Exception") } ?: "Dosya okunamadı."
}

@Composable
private fun Loading(text: String) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(12.dp))
        Text(text, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun FailureView(msg: String, onOther: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(88.dp).clip(RoundedCornerShape(44.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.InsertDriveFile, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(40.dp))
        }
        Spacer(Modifier.height(14.dp))
        Text("Bu dosya burada açılamadı.", style = MaterialTheme.typography.titleMedium)
        Text(msg, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
        Spacer(Modifier.height(16.dp))
        TextButton(onClick = onOther) { Icon(Icons.AutoMirrored.Filled.OpenInNew, null); Spacer(Modifier.width(6.dp)); Text("Başka uygulamada aç") }
    }
}

// ---------- web tabanlı belgeler ----------

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun WebDoc(s: Shown.Web, ref: Array<WebView?>) {
    val ctx = LocalContext.current
    AndroidView(modifier = Modifier.fillMaxSize(), factory = { c ->
        webHazirla()
        WebView(c).apply {
            setBackgroundColor(0xFFE9EBEF.toInt())
            settings.javaScriptEnabled = false
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.builtInZoomControls = true
            settings.displayZoomControls = false
            settings.loadWithOverviewMode = false
            settings.textZoom = 100
            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(view: WebView, req: WebResourceRequest): WebResourceResponse? {
                    val url = req.url.toString()
                    if (url.startsWith(DOC_ZIP)) {
                        val path = Uri.decode(url.removePrefix(DOC_ZIP).substringBefore('#').substringBefore('?'))
                        val bytes = runCatching { s.zip?.bytes(path) }.getOrNull()
                        if (bytes != null) return WebResourceResponse(mimeOf(path), null, bytes.inputStream())
                    }
                    if (url.startsWith(DOC_BASE + "r/")) s.res[url.removePrefix(DOC_BASE + "r/")]?.let { (m, b) -> return WebResourceResponse(m, "utf-8", b.inputStream()) }
                    if (url.startsWith("data:")) return null
                    // internet yok: dış adresler yüklenmez
                    return WebResourceResponse("text/plain", "utf-8", 404, "Yok", emptyMap(), ByteArray(0).inputStream())
                }
                override fun shouldOverrideUrlLoading(view: WebView, req: WebResourceRequest): Boolean {
                    val url = req.url.toString()
                    if (url.startsWith(DOC_ZIP) && s.book != null) return false
                    if (url.startsWith(DOC_BASE)) return true
                    if (url.startsWith("http") || url.startsWith("mailto:") || url.startsWith("tel:")) runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, req.url).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    return true
                }
            }
            if (s.url != null) loadUrl(s.url) else loadDataWithBaseURL(DOC_BASE, s.html ?: "", "text/html", "utf-8", null)
            ref[0] = this
        }
    }, onRelease = { it.destroy(); if (ref[0] === it) ref[0] = null })
}

private fun mimeOf(path: String): String = when (path.substringAfterLast('.').lowercase()) {
    "png" -> "image/png"; "jpg", "jpeg" -> "image/jpeg"; "gif" -> "image/gif"; "webp" -> "image/webp"; "svg" -> "image/svg+xml"; "bmp" -> "image/bmp"
    "css" -> "text/css"; "xhtml", "xht" -> "application/xhtml+xml"; "html", "htm" -> "text/html"; "ttf", "otf" -> "font/ttf"; "woff" -> "font/woff"; "woff2" -> "font/woff2"
    "jpe" -> "image/jpeg"; "tif", "tiff" -> "image/tiff"
    else -> "application/octet-stream"
}

// ---------- sayfa/slayt listesi ----------

@Composable
private fun DeckList(deck: SlideDeck, onPresent: (Int) -> Unit) {
    val cache = remember(deck) { LruCache<Int, Bitmap>(12) }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val scope = rememberCoroutineScope()
    val pos by remember(deck) {
        androidx.compose.runtime.derivedStateOf {
            val info = listState.layoutInfo.visibleItemsInfo.firstOrNull()
            if (info == null) listState.firstVisibleItemIndex.toFloat()
            else info.index + (-info.offset.toFloat() / info.size.coerceAtLeast(1)).coerceIn(0f, 0.999f)
        }
    }
    Box(Modifier.fillMaxSize()) {
    LazyColumn(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerHighest), state = listState, verticalArrangement = Arrangement.spacedBy(14.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        items((0 until deck.count).toList()) { i ->
            val bmp by produceState(cache.get(i), deck, i) {
                if (value == null) value = runCatching { withContext(renderPool) { deck.render(i, 1400) } }.getOrNull()?.also { cache.put(i, it) }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.widthIn(max = 1000.dp).fillMaxWidth().aspectRatio(deck.aspect(i)).clip(RoundedCornerShape(6.dp)).background(Color.White).clickable { onPresent(i) }, contentAlignment = Alignment.Center) {
                    bmp?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) } ?: CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
                Text("${i + 1}", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
    FastScroller(
        pageCount = deck.count, position = pos, hideWhenIdle = false,
        aspect = { deck.aspect(it) },
        loadThumb = { i -> withContext(renderPool) { deck.render(i, 200) } },
        onScrollTo = { p ->
            val i = p.toInt().coerceIn(0, deck.count - 1)
            val size = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == i }?.size ?: listState.layoutInfo.visibleItemsInfo.firstOrNull()?.size ?: 0
            scope.launch { listState.scrollToItem(i, ((p - i) * size).toInt()) }
        },
        onRelease = { i -> scope.launch { listState.animateScrollToItem(i) } },
        modifier = Modifier.padding(vertical = 8.dp),
    )
    }
}

// ---------- arşiv ----------

@Composable
private fun ArchiveList(s: Shown.Archive, onOpen: (java.util.zip.ZipEntry) -> Unit) {
    LazyColumn(Modifier.fillMaxSize()) {
        item { Text("${s.entries.size} dosya · dokununca açılır", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp)) }
        items(s.entries) { e ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp).clip(RoundedCornerShape(16.dp)).clickable { onOpen(e) }.padding(horizontal = 10.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                    Icon(if (e.name.endsWith(".zip", true)) Icons.Filled.FolderZip else Icons.Filled.InsertDriveFile, null, tint = MaterialTheme.colorScheme.primary)
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(e.name.substringAfterLast('/'), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val dir = e.name.substringBeforeLast('/', "")
                    Text((if (dir.isNotEmpty()) "$dir · " else "") + size(e.size), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, maxLines = 1)
                }
            }
        }
    }
}

private fun size(b: Long): String = when { b < 0 -> ""; b < 1024 -> "$b B"; b < 1024 * 1024 -> "${b / 1024} KB"; else -> "%.1f MB".format(b / 1048576.0) }

// ---------- ses / video ----------

/** İlk WebView'dan önce bir kez: "Deftere aktar" web sayfasının tamamını çizebilsin. (Eskiden açılışta çağrılıyor, Chromium'u boşuna yüklüyordu.) */
private var webHazir = false
private fun webHazirla() {
    if (webHazir) return
    webHazir = true
    runCatching { WebView.enableSlowWholeDocumentDraw() }
}

/** Ses ve video: siyah tam ekran oynatıcı; üst çubuk oynatıcı denetimleriyle birlikte gizlenip görünür. */
@Composable
private fun MediaShell(s: Shown.Media, title: String, onBack: () -> Unit, onOther: () -> Unit, onError: (String) -> Unit) {
    val ctx = LocalContext.current
    var ust by remember { mutableStateOf(true) }
    val player = remember(s.uri) {
        ExoPlayer.Builder(ctx).build().apply {
            setMediaItem(MediaItem.fromUri(s.uri))
            addListener(object : Player.Listener {
                override fun onPlayerError(error: PlaybackException) { onError("Bu ${if (s.video) "video" else "ses"} biçimi bu cihazda oynatılamıyor (${error.errorCodeName.removePrefix("ERROR_CODE_").lowercase().replace('_', ' ')}).") }
            })
            prepare(); playWhenReady = true
        }
    }
    DisposableEffect(player) { onDispose { player.release() } }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (!s.video) Column(Modifier.align(Alignment.Center).padding(bottom = 140.dp, start = 24.dp, end = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(168.dp).clip(RoundedCornerShape(44.dp)).background(Brush.linearGradient(HrnPalet.BaslikDegrade)), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Audiotrack, null, tint = Color.White, modifier = Modifier.size(76.dp))
            }
            Spacer(Modifier.height(20.dp))
            Text(title, color = Color.White, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        AndroidView(modifier = Modifier.fillMaxSize(), factory = { c ->
            PlayerView(c).apply {
                this.player = player
                if (!s.video) {
                    controllerShowTimeoutMs = 0; controllerHideOnTouch = false; useArtwork = true; defaultArtwork = null
                    setShutterBackgroundColor(AColor.TRANSPARENT); setBackgroundColor(AColor.TRANSPARENT)
                    showController()
                }
                setShowNextButton(false); setShowPreviousButton(false)
                keepScreenOn = s.video
                setControllerVisibilityListener(PlayerView.ControllerVisibilityListener { v -> ust = v == View.VISIBLE })
            }
        })
        AnimatedVisibility(ust || !s.video, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.TopCenter)) {
            Row(
                Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color(0xCC000000), Color.Transparent))).padding(start = 4.dp, end = 8.dp, top = 6.dp, bottom = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri", tint = Color.White) }
                Text(title, color = Color.White, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = 4.dp))
                IconButton(onClick = onOther) { Icon(Icons.AutoMirrored.Filled.OpenInNew, "Birlikte aç", tint = Color.White) }
            }
        }
    }
}

// ---------- deftere aktarma ----------

private fun newPdfFile(ctx: Context) = File(File(Opener.cacheRoot(ctx), System.nanoTime().toString(36)).apply { mkdirs() }, "aktar.pdf")

private fun deckToPdf(ctx: Context, deck: SlideDeck): File {
    val doc = PdfDocument()
    try {
        for (i in 0 until deck.count) {
            val bmp = deck.render(i, 1600)
            val w = 842; val h = (842 / deck.aspect(i)).toInt().coerceAtLeast(1)
            val page = doc.startPage(PdfDocument.PageInfo.Builder(w, h, i + 1).create())
            page.canvas.drawBitmap(bmp, null, RectF(0f, 0f, w.toFloat(), h.toFloat()), Paint(Paint.FILTER_BITMAP_FLAG))
            doc.finishPage(page)
            bmp.recycle()
        }
        val f = newPdfFile(ctx); f.outputStream().use { doc.writeTo(it) }; return f
    } finally { doc.close() }
}

/** Ekrandaki web sayfasını A4 oranlı sayfalara bölerek PDF yapar (ana iş parçacığında çizilmeli). */
@Suppress("DEPRECATION")
private suspend fun webToPdf(ctx: Context, web: WebView): File {
    web.scrollTo(0, 0)
    delay(150)
    val w = web.width.coerceAtLeast(1)
    val total = (web.contentHeight * web.scale).toInt().coerceAtLeast(web.height)
    val pageH = (w * 1.4142f).toInt()
    val pdfW = 595; val k = pdfW.toFloat() / w
    val doc = PdfDocument()
    try {
        var top = 0; var n = 1
        while (top < total && n <= 400) {
            val h = minOf(pageH, total - top)
            val page = doc.startPage(PdfDocument.PageInfo.Builder(pdfW, (pageH * k).toInt(), n).create())
            val c = page.canvas
            c.drawColor(AColor.WHITE)
            c.scale(k, k)
            c.clipRect(0, 0, w, h)
            c.translate(0f, -top.toFloat())
            web.draw(c)
            doc.finishPage(page)
            top += pageH; n++
        }
        val f = newPdfFile(ctx)
        withContext(Dispatchers.IO) { f.outputStream().use { doc.writeTo(it) } }
        return f
    } finally { doc.close() }
}

// =====================================================================
// Sunum modu
// =====================================================================

@Composable
private fun Presenter(deck: SlideDeck, start: Int, onClose: () -> Unit) {
    BackHandler { onClose() }
    var index by remember { mutableIntStateOf(start) }
    var laser by remember { mutableStateOf(false) }
    val viewRef = remember { arrayOfNulls<PresenterView>(1) }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(modifier = Modifier.fillMaxSize(), factory = { c ->
            PresenterView(c, deck, start) { index = it }.also { viewRef[0] = it; it.requestFocus() }
        }, update = { it.laser = laser })
        Row(Modifier.align(Alignment.BottomEnd).padding(12.dp).clip(RoundedCornerShape(24.dp)).background(Color(0x99202228)).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { viewRef[0]?.go(-1) }) { Icon(Icons.AutoMirrored.Filled.NavigateBefore, "Önceki", tint = Color.White) }
            Text("${index + 1} / ${deck.count}", color = Color.White, fontSize = 14.sp)
            IconButton(onClick = { viewRef[0]?.go(1) }) { Icon(Icons.AutoMirrored.Filled.NavigateNext, "Sonraki", tint = Color.White) }
            IconButton(onClick = { laser = false }) { Icon(Icons.Filled.Draw, "Kalem", tint = if (!laser) HrnPalet.CivitAcik else Color.White) }
            IconButton(onClick = { laser = true }) { Icon(Icons.Filled.Flare, "Lazer", tint = if (laser) HrnPalet.CivitAcik else Color.White) }
            IconButton(onClick = { viewRef[0]?.clearInk() }) { Icon(Icons.Filled.Delete, "Çizimleri sil", tint = Color.White) }
            IconButton(onClick = onClose) { Icon(Icons.Filled.Close, "Sunumdan çık", tint = Color.White) }
        }
    }
}

/**
 * Tam ekran slayt: parmakla kaydır ya da kenarlara dokun; kalemle slaytın üstüne geçici çiz (slayt değişince silinir) ya da lazer.
 * Klavye/sunum kumandası: ok tuşları, sayfa yukarı/aşağı, boşluk.
 */
@SuppressLint("ViewConstructor")
class PresenterView(ctx: Context, private val deck: SlideDeck, start: Int, private val onIndex: (Int) -> Unit) : View(ctx) {
    var laser = false
    private var index = start
    private val cache = LruCache<Int, Bitmap>(5)
    private val pending = HashSet<Int>()
    private val worker = Executors.newSingleThreadExecutor()
    private val ink = ArrayList<Path>()
    private var current: Path? = null
    private val inkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = 0xFFE53935.toInt(); strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND; strokeWidth = 4 * resources.displayMetrics.density }
    private val laserPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val trail = ArrayList<Pair<PointF, Long>>()
    private val bmpPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val dst = RectF()
    private var downX = 0f; private var downY = 0f; private var downT = 0L; private var finger = false

    init { isFocusable = true; isFocusableInTouchMode = true; setBackgroundColor(AColor.BLACK); onIndex(index) }

    private fun want(i: Int) {
        if (i !in 0 until deck.count || cache.get(i) != null || !pending.add(i) || width == 0) return
        val w = minOf(width, 2400)
        worker.execute {
            val b = runCatching { deck.render(i, w) }.getOrNull()
            post { pending.remove(i); if (b != null) { cache.put(i, b); invalidate() } }
        }
    }

    fun go(d: Int) {
        val n = (index + d).coerceIn(0, deck.count - 1)
        if (n == index) return
        index = n; ink.clear(); current = null; trail.clear(); onIndex(index); invalidate()
    }

    fun clearInk() { ink.clear(); current = null; invalidate() }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); active = this }
    override fun onDetachedFromWindow() { super.onDetachedFromWindow(); if (active === this) active = null; worker.shutdownNow() }

    /** Klavye ve sunum kumandası tuşları (etkinlik düzeyinden gelir). */
    fun handleKey(keyCode: Int): Boolean = when (keyCode) {
        KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_PAGE_DOWN, KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_MEDIA_NEXT -> { go(1); true }
        KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_PAGE_UP, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DEL, KeyEvent.KEYCODE_MEDIA_PREVIOUS -> { go(-1); true }
        else -> false
    }

    companion object { @Volatile var active: PresenterView? = null }

    override fun onDraw(c: Canvas) {
        want(index); want(index + 1); want(index - 1)
        val b = cache.get(index)
        if (b != null) {
            val s = minOf(width / b.width.toFloat(), height / b.height.toFloat())
            val w = b.width * s; val h = b.height * s
            dst.set((width - w) / 2, (height - h) / 2, (width + w) / 2, (height + h) / 2)
            c.drawBitmap(b, null, dst, bmpPaint)
        }
        for (p in ink) c.drawPath(p, inkPaint)
        current?.let { c.drawPath(it, inkPaint) }
        if (trail.isNotEmpty()) {
            val now = SystemClock.uptimeMillis()
            trail.removeAll { now - it.second > 700 }
            for (k in 1 until trail.size) {
                val a = 1f - (now - trail[k].second) / 700f
                laserPaint.color = AColor.argb((a * 255).toInt().coerceIn(0, 255), 255, 50, 50)
                laserPaint.strokeWidth = 6 * resources.displayMetrics.density
                c.drawLine(trail[k - 1].first.x, trail[k - 1].first.y, trail[k].first.x, trail[k].first.y, laserPaint)
            }
            if (trail.isNotEmpty()) postInvalidateOnAnimation()
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val stylus = e.getToolType(0) == MotionEvent.TOOL_TYPE_STYLUS || e.getToolType(0) == MotionEvent.TOOL_TYPE_ERASER
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                finger = !stylus; downX = e.x; downY = e.y; downT = e.eventTime
                if (stylus) {
                    if (e.getToolType(0) == MotionEvent.TOOL_TYPE_ERASER) { clearInk(); return true }
                    if (laser) trail += PointF(e.x, e.y) to SystemClock.uptimeMillis() else current = Path().apply { moveTo(e.x, e.y) }
                    invalidate()
                }
            }
            MotionEvent.ACTION_MOVE -> if (!finger) {
                for (h in 0 until e.historySize) { val x = e.getHistoricalX(h); val y = e.getHistoricalY(h); if (laser) trail += PointF(x, y) to SystemClock.uptimeMillis() else current?.lineTo(x, y) }
                if (laser) trail += PointF(e.x, e.y) to SystemClock.uptimeMillis() else current?.lineTo(e.x, e.y)
                invalidate()
            }
            MotionEvent.ACTION_UP -> {
                if (finger) {
                    val dx = e.x - downX; val dy = e.y - downY
                    if (kotlin.math.abs(dx) > 60 * resources.displayMetrics.density && kotlin.math.abs(dx) > kotlin.math.abs(dy)) go(if (dx < 0) 1 else -1)
                    else if (kotlin.math.abs(dx) < 20 && kotlin.math.abs(dy) < 20 && e.eventTime - downT < 300) go(if (e.x > width * 0.4f) 1 else -1)
                } else { current?.let { ink += it }; current = null; invalidate() }
            }
            MotionEvent.ACTION_CANCEL -> { current = null }
        }
        return true
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean = handleKey(keyCode) || super.onKeyDown(keyCode, event)
}
