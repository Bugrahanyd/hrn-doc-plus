package com.hydrabon.murekkep.dosyalar

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.LruCache
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.NoteAdd
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hydrabon.murekkep.AppState
import com.hydrabon.murekkep.Library
import com.hydrabon.murekkep.Opener
import com.hydrabon.murekkep.Screen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

/** Görüntüleyicide gösterilen bir resim: depodan dosya ya da dışarıdan gelen adres. */
data class ResimKaynagi(val file: File?, val uri: Uri, val ad: String, val boyut: Long, val tarih: Long, val mime: String? = null) {
    val anahtar: String get() = file?.absolutePath ?: uri.toString()

    companion object {
        fun of(o: Oge) = ResimKaynagi(o.dosya, Uri.fromFile(o.dosya), o.ad, o.boyut, o.tarih)
    }
}

/** Uygulama içi görüntüleyicinin açtığı resim uzantıları (SVG web görüntüleyicide kalır). */
fun resimMi(ad: String) = ad.substringAfterLast('.', "").lowercase().let { it in DosyaTuru.resimler && it != "svg" }

/** Aynı klasördeki resimler, Dosyalar'daki sıralamayla. */
private fun kardesResimler(baslangic: File): List<ResimKaynagi> {
    val dir = baslangic.parentFile ?: return listOf(ResimKaynagi.of(Oge.of(baslangic)))
    DosyaTercih.yukle()
    val gizli = DosyaTercih.gizliGoster
    val l = (dir.listFiles() ?: emptyArray()).asSequence()
        .filter { resimMi(it.name) && (gizli || !it.name.startsWith(".") || it == baslangic) }
        .map { Oge.of(it) }.filter { !it.klasor }.toList()
    val s = Depo.sirala(l, DosyaTercih.sira, DosyaTercih.artan)
    return if (s.any { it.yol == baslangic.absolutePath }) s.map { ResimKaynagi.of(it) } else listOf(ResimKaynagi.of(Oge.of(baslangic)))
}

/** Dosyalar'dan açılan resim: önce tek resim hemen görünür, klasördeki diğerleri arkadan eklenir. */
@Composable
fun ResimEkrani(baslangic: File, onBack: () -> Unit) {
    var liste by remember { mutableStateOf<List<ResimKaynagi>?>(null) }
    LaunchedEffect(baslangic) { liste = withContext(Dispatchers.IO) { runCatching { kardesResimler(baslangic) }.getOrElse { listOf(ResimKaynagi.of(Oge.of(baslangic))) } } }
    val l = liste
    if (l == null) {
        // tarih aynı olsun ki çözülen resim bellekte bulunsun (liste gelince yeniden çözülmez)
        val tek = remember(baslangic) { ResimKaynagi.of(Oge.of(baslangic)) }
        ResimGezgini(listOf(tek), 0, onBack)
    } else key(l) {
        ResimGezgini(l, l.indexOfFirst { it.file?.absolutePath == baslangic.absolutePath }.coerceAtLeast(0), onBack)
    }
}

/**
 * Tam ekran resim görüntüleyici: siyah zemin, iki parmakla yakınlaştırma/kaydırma, çift dokunuşla yakınlaştırma,
 * sağa/sola kaydırarak önceki/sonraki resim, dokununca gizlenip görünen üst/alt çubuk.
 */
@Composable
fun ResimGezgini(ogeler: List<ResimKaynagi>, ilk: Int, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val liste = remember(ogeler) { ogeler.toMutableStateList() }
    val pager = rememberPagerState(ilk.coerceIn(0, (ogeler.size - 1).coerceAtLeast(0))) { liste.size }
    var arayuz by remember { mutableStateOf(true) }
    var yakin by remember { mutableStateOf(false) }
    var bilgi by remember { mutableStateOf<ResimKaynagi?>(null) }
    var silOnay by remember { mutableStateOf<ResimKaynagi?>(null) }
    var mesgul by remember { mutableStateOf<String?>(null) }
    val cozunurluk = remember { mutableStateMapOf<String, Pair<Int, Int>>() }
    val snack = remember { SnackbarHostState() }
    BackHandler { onBack() }
    LaunchedEffect(pager.currentPage) { yakin = false }

    val simdiki = liste.getOrNull(pager.currentPage)

    fun sil(k: ResimKaynagi) = scope.launch {
        val f = k.file ?: return@launch
        val hedef = withContext(Dispatchers.IO) { runCatching { Cop.tasi(f) }.getOrNull() }
        if (hedef == null) { snack.showSnackbar("Çöp kutusuna taşınamadı"); return@launch }
        val yer = liste.indexOf(k)
        liste.remove(k)
        Isler.yenile()
        if (liste.isEmpty()) {
            Isler.mesaj = Mesaj("\"${k.ad}\" çöp kutusuna taşındı", "Geri al") { Isler.geriYukle(listOf(hedef)) }
            onBack(); return@launch
        }
        val r = snack.showSnackbar("\"${k.ad}\" çöp kutusuna taşındı", "Geri al", duration = SnackbarDuration.Short)
        if (r == SnackbarResult.ActionPerformed) {
            val g = withContext(Dispatchers.IO) { runCatching { Cop.geriYukle(hedef) }.getOrNull() }
            if (g != null) {
                val yeni = k.copy(file = g, uri = Uri.fromFile(g), ad = g.name)
                liste.add(yer.coerceIn(0, liste.size), yeni)
                pager.scrollToPage(yer.coerceIn(0, liste.size - 1))
                Isler.yenile()
            }
        }
    }

    fun deftereAktar(k: ResimKaynagi) {
        mesgul = "Deftere aktarılıyor…"
        scope.launch {
            val r = runCatching {
                withContext(Dispatchers.IO) {
                    val pdf = resimdenPdf(ctx, k)
                    pdf.inputStream().use { Library.importPdf(AppState.libraryDir ?: Library.root, k.ad.substringBeforeLast('.').ifBlank { "Resim" }, it) }
                }
            }
            mesgul = null
            r.onSuccess { AppState.screen = Screen.Editor(it) }.onFailure { snack.showSnackbar("Deftere aktarılamadı") }
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        HorizontalPager(
            pager, Modifier.fillMaxSize(),
            beyondViewportPageCount = 1,
            userScrollEnabled = !yakin,
            key = { liste.getOrNull(it)?.anahtar ?: it },
        ) { i ->
            val k = liste.getOrNull(i) ?: return@HorizontalPager
            ResimSayfasi(
                k, aktif = pager.currentPage == i,
                onDokun = { arayuz = !arayuz },
                onYakin = { if (pager.currentPage == i) yakin = it },
                onCozunurluk = { cozunurluk[k.anahtar] = it },
            )
        }

        AnimatedVisibility(arayuz, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.TopCenter)) {
            Row(
                Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color(0xCC000000), Color.Transparent))).padding(start = 4.dp, end = 16.dp, top = 6.dp, bottom = 28.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri", tint = Color.White) }
                Column(Modifier.weight(1f).padding(start = 4.dp)) {
                    Text(simdiki?.ad ?: "", color = Color.White, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val alt = simdiki?.let { k -> listOfNotNull(k.boyut.takeIf { it >= 0 }?.let { boyutYazi(it) }, k.tarih.takeIf { it > 0 }?.let { tarihYazi(it) }, cozunurluk[k.anahtar]?.let { "${it.first} × ${it.second}" }).joinToString("  ·  ") } ?: ""
                    if (alt.isNotEmpty()) Text(alt, color = Color(0xCCFFFFFF), style = MaterialTheme.typography.bodySmall, maxLines = 1)
                }
                if (liste.size > 1) Text("${pager.currentPage + 1} / ${liste.size}", color = Color(0xDDFFFFFF), style = MaterialTheme.typography.labelLarge)
            }
        }

        AnimatedVisibility(arayuz && simdiki != null, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.BottomCenter)) {
            val k = simdiki ?: return@AnimatedVisibility
            Row(
                Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000)))).navigationBarsPadding().padding(top = 28.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                CubukDugmesi(Icons.Filled.Share, "Paylaş") { paylas(ctx, k) }
                if (k.file != null) CubukDugmesi(Icons.Filled.DeleteOutline, "Sil") { silOnay = k }
                CubukDugmesi(Icons.AutoMirrored.Filled.OpenInNew, "Birlikte aç") {
                    if (k.file != null) Acici.disaAc(ctx, k.file) else Opener.openElsewhere(ctx, k.uri, null, k.mime)
                }
                CubukDugmesi(Icons.AutoMirrored.Filled.NoteAdd, "Deftere aktar") { deftereAktar(k) }
                CubukDugmesi(Icons.Filled.Info, "Bilgi") { bilgi = k }
            }
        }

        SnackbarHost(snack, Modifier.align(Alignment.BottomCenter).padding(bottom = 96.dp))

        mesgul?.let {
            Box(Modifier.fillMaxSize().background(Color(0x99000000)).clickable(enabled = true) {}, contentAlignment = Alignment.Center) {
                Row(Modifier.clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(24.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
                    Spacer(Modifier.width(16.dp))
                    Text(it, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }

    silOnay?.let { k ->
        AlertDialog(
            onDismissRequest = { silOnay = null },
            icon = { Icon(Icons.Filled.DeleteOutline, null) },
            title = { Text("\"${k.ad}\" silinsin mi?") },
            text = { Text("Çöp kutusuna taşınır, 30 gün içinde geri alabilirsin.") },
            confirmButton = { Button(onClick = { silOnay = null; sil(k) }, shape = RoundedCornerShape(14.dp)) { Text("Çöp kutusuna taşı") } },
            dismissButton = { TextButton(onClick = { silOnay = null }) { Text("Vazgeç") } },
        )
    }
    bilgi?.let { k ->
        AlertDialog(
            onDismissRequest = { bilgi = null },
            icon = { Icon(Icons.Filled.Info, null) },
            title = { Text(k.ad, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    k.file?.parentFile?.let { BilgiSatiri("Konum", it.absolutePath.removePrefix(Depo.kok.absolutePath).ifEmpty { "/" }) }
                    if (k.boyut >= 0) BilgiSatiri("Boyut", boyutYazi(k.boyut))
                    cozunurluk[k.anahtar]?.let { BilgiSatiri("Çözünürlük", "${it.first} × ${it.second} piksel") }
                    if (k.tarih > 0) BilgiSatiri("Değiştirilme", tamTarihYazi(k.tarih))
                    BilgiSatiri("Tür", (k.mime ?: k.file?.let { Acici.mime(it) } ?: "").ifEmpty { k.ad.substringAfterLast('.', "").uppercase() })
                }
            },
            confirmButton = { TextButton(onClick = { bilgi = null }) { Text("Tamam") } },
        )
    }
}

@Composable
private fun BilgiSatiri(baslik: String, deger: String) {
    Column {
        Text(baslik, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(deger, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun CubukDugmesi(ikon: ImageVector, yazi: String, onClick: () -> Unit) {
    Column(
        Modifier.widthIn(min = 72.dp).clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(ikon, yazi, tint = Color.White)
        Spacer(Modifier.height(4.dp))
        Text(yazi, color = Color.White, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
    }
}

private fun paylas(ctx: Context, k: ResimKaynagi) {
    if (k.file != null) { Acici.paylas(ctx, listOf(k.file)); return }
    val i = Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, k.uri).setType(k.mime ?: "image/*")
    i.clipData = ClipData.newRawUri(null, k.uri)
    i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    try { ctx.startActivity(Intent.createChooser(i, "Paylaş").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: ActivityNotFoundException) {}
}

// =====================================================================
// Tek sayfa: yükleme ve yakınlaştırma
// =====================================================================

/** Çözülmüş resim: durağan ise bitmap, hareketli (GIF/WebP) ise çizilebilir. */
private class Yuklenen(val bitmap: ImageBitmap?, val anim: AnimatedImageDrawable?, val en: Int, val boy: Int, val hedef: Int, val hata: String? = null) {
    val oran: Float get() = if (boy > 0) en.toFloat() / boy else 1f
}

/** Son açılan birkaç resim bellekte: kaydırıp geri dönünce yeniden çözülmez. Ekran boyutuna örneklenerek çözülür. */
private object ResimBellek {
    private val bellek = LruCache<String, Yuklenen>(5)

    private fun anahtar(k: ResimKaynagi, hedef: Int) = "${k.anahtar}|${k.tarih}|$hedef"
    fun hazir(k: ResimKaynagi, hedef: Int): Yuklenen? = bellek.get(anahtar(k, hedef))

    fun yukle(ctx: Context, k: ResimKaynagi, hedef: Int): Yuklenen {
        hazir(k, hedef)?.let { return it }
        return try {
            val src = if (k.file != null) ImageDecoder.createSource(k.file) else ImageDecoder.createSource(ctx.contentResolver, k.uri)
            var w = 0; var h = 0
            val d = ImageDecoder.decodeDrawable(src) { dec, info, _ ->
                w = info.size.width; h = info.size.height
                val uzun = max(w, h)
                if (uzun > hedef) {
                    val o = hedef.toFloat() / uzun
                    dec.setTargetSize(max(1, (w * o).roundToInt()), max(1, (h * o).roundToInt()))
                }
            }
            val y = if (d is AnimatedImageDrawable) Yuklenen(null, d, d.intrinsicWidth, d.intrinsicHeight, hedef)
            else {
                val b = (d as BitmapDrawable).bitmap
                // EXIF yönü uygulanmış olabilir: çözünürlüğü çözülen resmin yönüne göre yaz
                val (ow, oh) = if ((b.width > b.height) != (w > h) && w != h) h to w else w to h
                Yuklenen(b.asImageBitmap(), null, ow, oh, hedef)
            }
            if (y.anim == null) bellek.put(anahtar(k, hedef), y)
            y
        } catch (e: OutOfMemoryError) {
            Yuklenen(null, null, 0, 0, hedef, "Resim bu cihaz için çok büyük.")
        } catch (e: Exception) {
            Yuklenen(null, null, 0, 0, hedef, if (e is java.io.FileNotFoundException) "Dosya bulunamadı." else "Bu resim çözülemedi (biçim desteklenmiyor ya da dosya bozuk).")
        }
    }
}

/** GIF/WebP animasyonlarını Compose'da oynatan basit ressam. */
private class AnimRessam(private val d: Drawable) : Painter() {
    private var tik by mutableIntStateOf(0)
    private val ana = Handler(Looper.getMainLooper())
    // Drawable geri çağrıyı zayıf tutar: burada güçlü tutulur
    private val geri = object : Drawable.Callback {
        override fun invalidateDrawable(who: Drawable) { tik++ }
        override fun scheduleDrawable(who: Drawable, what: Runnable, `when`: Long) { ana.postAtTime(what, `when`) }
        override fun unscheduleDrawable(who: Drawable, what: Runnable) { ana.removeCallbacks(what) }
    }
    init { d.callback = geri }
    override val intrinsicSize: Size get() = Size(d.intrinsicWidth.toFloat(), d.intrinsicHeight.toFloat())
    override fun DrawScope.onDraw() {
        tik // değişince yeniden çiz
        drawIntoCanvas { c -> d.setBounds(0, 0, size.width.roundToInt(), size.height.roundToInt()); d.draw(c.nativeCanvas) }
    }
}

@Composable
private fun ResimSayfasi(k: ResimKaynagi, aktif: Boolean, onDokun: () -> Unit, onYakin: (Boolean) -> Unit, onCozunurluk: (Pair<Int, Int>) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val kapW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val kapH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val ekran = max(constraints.maxWidth, constraints.maxHeight).coerceIn(720, 4096)
        var olcek by remember { mutableFloatStateOf(1f) }
        var kayma by remember { mutableStateOf(Offset.Zero) }
        var keskin by remember { mutableStateOf(false) }
        // yakınlaşınca daha keskin (en çok 4096 px) sürüm çözülür
        val hedef = if (keskin) (ekran * 2.5f).toInt().coerceAtMost(4096).coerceAtLeast(ekran) else ekran
        val yuk by produceState(ResimBellek.hazir(k, hedef) ?: ResimBellek.hazir(k, ekran), k, hedef) {
            if (value?.hedef == hedef) return@produceState
            val y = withContext(Dispatchers.IO) { ResimBellek.yukle(ctx, k, hedef) }
            if (y.hata == null || value == null) value = y
        }
        val y = yuk
        LaunchedEffect(y) { if (y != null && y.hata == null && y.en > 0) onCozunurluk(y.en to y.boy) }
        DisposableEffect(y?.anim) { y?.anim?.start(); onDispose { y?.anim?.stop() } }

        // sığdırılmış resmin ekrandaki boyutu
        val oran = y?.oran ?: 1f
        val sigW = if (kapW / kapH > oran) kapH * oran else kapW
        val sigH = if (kapW / kapH > oran) kapH else kapW / oran
        fun sinirla(t: Offset, s: Float): Offset {
            val mx = max(0f, (sigW * s - kapW) / 2); val my = max(0f, (sigH * s - kapH) / 2)
            return Offset(t.x.coerceIn(-mx, mx), t.y.coerceIn(-my, my))
        }
        val merkez = Offset(kapW / 2, kapH / 2)

        LaunchedEffect(aktif) { if (!aktif) { olcek = 1f; kayma = Offset.Zero; keskin = false } }
        val yakin = olcek > 1.01f
        LaunchedEffect(yakin, aktif) { if (aktif) onYakin(yakin) }
        LaunchedEffect(olcek > 1.8f, aktif) { if (aktif && olcek > 1.8f) keskin = true }

        Box(
            Modifier.fillMaxSize()
                .pointerInput(k, kapW, kapH, oran) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        do {
                            val ev = awaitPointerEvent()
                            val basili = ev.changes.count { it.pressed }
                            if (basili >= 2 || olcek > 1.01f) {
                                val z = ev.calculateZoom()
                                val pan = ev.calculatePan()
                                val c = ev.calculateCentroid(useCurrent = true)
                                val eski = olcek
                                val yeni = (eski * z).coerceIn(1f, 8f)
                                var t = kayma
                                if (c != Offset.Unspecified) t = (c - merkez) - ((c - merkez) - t) * (yeni / eski)
                                t += pan
                                olcek = yeni
                                kayma = sinirla(t, yeni)
                                ev.changes.forEach { if (it.positionChanged()) it.consume() }
                            }
                        } while (ev.changes.any { it.pressed })
                        if (olcek < 1.02f) { olcek = 1f; kayma = Offset.Zero }
                    }
                }
                .pointerInput(k, kapW, kapH, oran) {
                    detectTapGestures(
                        onTap = { onDokun() },
                        onDoubleTap = { p ->
                            val basS = olcek; val basT = kayma
                            val sonS = if (olcek > 1.05f) 1f else 2.5f
                            val sonT = if (sonS == 1f) Offset.Zero else sinirla((p - merkez) * (1 - sonS), sonS)
                            scope.launch {
                                animate(0f, 1f, animationSpec = tween(220)) { v, _ ->
                                    olcek = basS + (sonS - basS) * v
                                    kayma = basT + (sonT - basT) * v
                                }
                            }
                        },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            val katman = Modifier.fillMaxSize().graphicsLayer { scaleX = olcek; scaleY = olcek; translationX = kayma.x; translationY = kayma.y }
            when {
                y == null -> CircularProgressIndicator(color = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(36.dp))
                y.hata != null -> Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                    Icon(Icons.Filled.BrokenImage, null, tint = Color(0x99FFFFFF), modifier = Modifier.size(56.dp))
                    Spacer(Modifier.height(10.dp))
                    Text(y.hata, color = Color.White, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(10.dp))
                    TextButton(onClick = { if (k.file != null) Acici.disaAc(ctx, k.file) else Opener.openElsewhere(ctx, k.uri, null, k.mime) }) {
                        Text("Birlikte aç", color = Color.White)
                    }
                }
                y.anim != null -> {
                    val ressam = remember(y.anim) { AnimRessam(y.anim) }
                    Image(ressam, k.ad, katman, contentScale = ContentScale.Fit)
                }
                y.bitmap != null -> Image(y.bitmap, k.ad, katman, contentScale = ContentScale.Fit)
            }
        }
    }
}

// =====================================================================
// Deftere aktar (Pen+)
// =====================================================================

/** Resmi A4 genişliğinde tek sayfalık PDF yapar (yazılım bitmap'iyle: PDF tuvali donanım bitmap'i çizemez). */
private fun resimdenPdf(ctx: Context, k: ResimKaynagi): File {
    val src = if (k.file != null) ImageDecoder.createSource(k.file) else ImageDecoder.createSource(ctx.contentResolver, k.uri)
    val bmp: Bitmap = ImageDecoder.decodeBitmap(src) { dec, info, _ ->
        dec.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        val uzun = max(info.size.width, info.size.height)
        if (uzun > 2480) { val o = 2480f / uzun; dec.setTargetSize(max(1, (info.size.width * o).roundToInt()), max(1, (info.size.height * o).roundToInt())) }
    }
    val w = 595; val h = (595f * bmp.height / bmp.width.coerceAtLeast(1)).roundToInt().coerceAtLeast(1)
    val doc = PdfDocument()
    try {
        val sayfa = doc.startPage(PdfDocument.PageInfo.Builder(w, h, 1).create())
        sayfa.canvas.drawBitmap(bmp, null, RectF(0f, 0f, w.toFloat(), h.toFloat()), Paint(Paint.FILTER_BITMAP_FLAG))
        doc.finishPage(sayfa)
        val f = File(File(Opener.cacheRoot(ctx), SystemClock.elapsedRealtimeNanos().toString(36)).apply { mkdirs() }, "aktar.pdf")
        f.outputStream().use { doc.writeTo(it) }
        return f
    } finally { doc.close(); bmp.recycle() }
}
