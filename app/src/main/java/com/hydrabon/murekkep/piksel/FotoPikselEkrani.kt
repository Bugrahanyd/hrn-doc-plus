package com.hydrabon.murekkep.piksel

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

/*
 * "Fotoğraftan piksel": resim seç (galeri/kamera) → kırp (serbest/kare) → hedef boyut → renk sayısı ya da palete eşle
 * → ayarlar (dither, parlaklık/kontrast/doygunluk, arka planı temizle + tolerans, dış hat) → canlı önizleme (yan yana)
 * → "İz katmanı" (varsayılan) ya da "Çizim olarak". Çevirme saf Kotlin (FotoPiksel.kt).
 * [tuvalW]/[tuvalH] null ise (Pixel+ girişinden) sonuç yeni tuval olur ve "tuval boyutu" seçeneği yoktur.
 */

private enum class PaletKipi(val ad: String) { SERBEST("Renk sayısı"), MEVCUT("Mevcut palet"), OYUN("Oyun paleti") }

@Composable
fun FotoPikselDiyalogu(
    kaynak: Bitmap?, tuvalW: Int?, tuvalH: Int?, mevcutPalet: List<Int>?,
    onKapat: () -> Unit, onSonuc: (FotoSonuc, Boolean) -> Unit,
) {
    val ctx = LocalContext.current
    val renk = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var bm by remember { mutableStateOf(kaynak) }
    var hata by remember { mutableStateOf<String?>(null) }
    val galeri = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { u: Uri? ->
        if (u != null) scope.launch { bm = withContext(Dispatchers.IO) { runCatching { resimOku(ctx, u, 1024) }.getOrNull() }; if (bm == null) hata = "Resim açılamadı." }
    }
    val kameraDosyasi = remember { File(File(ctx.cacheDir, "kamera").also { it.mkdirs() }, "piksel.jpg") }
    val kamera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) scope.launch { bm = withContext(Dispatchers.IO) { runCatching { resimOku(ctx, Uri.fromFile(kameraDosyasi), 1024) }.getOrNull() }; if (bm == null) hata = "Fotoğraf okunamadı." }
    }

    Dialog(onDismissRequest = onKapat, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize().padding(16.dp), shape = RoundedCornerShape(24.dp), color = renk.surface) {
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Fotoğraftan piksel", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    if (bm != null) {
                        TextButton(onClick = { galeri.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { Text("Başka resim") }
                    }
                    IconButton(onClick = onKapat) { Icon(Icons.Filled.Close, "Kapat") }
                }
                val b = bm
                if (b == null) {
                    Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Text("Kendi fotoğrafını ya da bir nesneyi (ör. elma) seç; piksele çevrilsin, sen de üstünden çiz.", style = MaterialTheme.typography.bodyLarge)
                        Spacer(Modifier.height(20.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            Button(onClick = { galeri.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, shape = RoundedCornerShape(16.dp)) {
                                Icon(Icons.Filled.Image, null); Text("  Galeriden seç")
                            }
                            FilledTonalButton(onClick = {
                                runCatching { kamera.launch(FileProvider.getUriForFile(ctx, ctx.packageName + ".dosyalar", kameraDosyasi)) }.onFailure { hata = "Kamera açılamadı." }
                            }, shape = RoundedCornerShape(16.dp)) { Icon(Icons.Filled.PhotoCamera, null); Text("  Kamerayla çek") }
                        }
                        hata?.let { Text(it, color = renk.error, modifier = Modifier.padding(top = 12.dp)) }
                    }
                } else key(b) { Cevirici(b, tuvalW, tuvalH, mevcutPalet, onKapat, onSonuc) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Cevirici(b: Bitmap, tuvalW: Int?, tuvalH: Int?, mevcutPalet: List<Int>?, onKapat: () -> Unit, onSonuc: (FotoSonuc, Boolean) -> Unit) {
    val renk = MaterialTheme.colorScheme
    val img = remember(b) { b.asImageBitmap() }
    val px = remember(b) { IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) } }
    val bw = b.width; val bh = b.height
    // kırpma (kaynak pikseli): x, y, genişlik, yükseklik
    var kare by remember { mutableStateOf(true) }
    var kirp by remember { mutableStateOf(kareKirp(bw, bh)) }
    val boyutlar = listOf(16, 32, 48, 64, 96, 128)
    var boyut by remember { mutableIntStateOf(if (tuvalW != null) -1 else 32) } // -1 = tuval boyutu
    var renkSayisi by remember { mutableFloatStateOf(12f) }
    var paletKipi by remember { mutableStateOf(PaletKipi.SERBEST) }
    var dither by remember { mutableStateOf(false) }
    var parlak by remember { mutableFloatStateOf(0f) }
    var kontrast by remember { mutableFloatStateOf(0f) }
    var doygun by remember { mutableFloatStateOf(0f) }
    var arka by remember { mutableStateOf(false) }
    var tolerans by remember { mutableFloatStateOf(30f) }
    var hat by remember { mutableStateOf(false) }
    var iz by remember { mutableStateOf(true) }
    var sonuc by remember { mutableStateOf<FotoSonuc?>(null) }
    var oyunPaleti by remember { mutableStateOf<List<Int>?>(null) }
    LaunchedEffect(Unit) { oyunPaleti = withContext(Dispatchers.IO) { PikselDepo.oyunPaleti() } }

    val kutuW = if (boyut == -1) tuvalW ?: 32 else boyut
    val kutuH = if (boyut == -1) tuvalH ?: 32 else boyut
    LaunchedEffect(kirp, kutuW, kutuH, renkSayisi.roundToInt(), paletKipi, dither, parlak, kontrast, doygun, arka, tolerans.roundToInt(), hat, oyunPaleti) {
        delay(120)
        val palet = when (paletKipi) { PaletKipi.SERBEST -> null; PaletKipi.MEVCUT -> mevcutPalet; PaletKipi.OYUN -> oyunPaleti }
        val a = FotoAyar(kutuW, kutuH, renkSayisi.roundToInt(), palet, dither, parlak, kontrast, doygun, arka, tolerans.roundToInt(), hat)
        val k = intArrayOf(kirp[0].roundToInt(), kirp[1].roundToInt(), kirp[2].roundToInt().coerceAtLeast(1), kirp[3].roundToInt().coerceAtLeast(1))
        sonuc = withContext(Dispatchers.Default) { runCatching { FotoPiksel.cevir(px, bw, bh, k, a) }.getOrNull() }
    }

    Row(Modifier.fillMaxSize().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        // ---- sol: kırpma + önizleme
        Column(Modifier.weight(1.2f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("1. Kırp", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                FilterChip(kare, { kare = true; kirp = kareyeCevir(kirp, bw, bh) }, { Text("Kare") })
                Spacer(Modifier.width(6.dp))
                FilterChip(!kare, { kare = false }, { Text("Serbest") })
                Spacer(Modifier.width(6.dp))
                TextButton(onClick = { kirp = if (kare) kareKirp(bw, bh) else floatArrayOf(0f, 0f, bw.toFloat(), bh.toFloat()) }) { Text("Sıfırla") }
            }
            KirpmaAlani(img, bw, bh, kirp, kare, Modifier.weight(1f).fillMaxWidth()) { kirp = it }
            Text("Önizleme: orijinal · piksel", style = MaterialTheme.typography.titleSmall)
            Row(Modifier.fillMaxWidth().height(200.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Canvas(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(14.dp)).background(renk.surfaceContainerHigh)) {
                    val k = kirp
                    val s = minOf(size.width / k[2], size.height / k[3])
                    val w = k[2] * s; val h = k[3] * s
                    drawImage(
                        img, IntOffset(k[0].roundToInt(), k[1].roundToInt()), IntSize(k[2].roundToInt().coerceAtLeast(1), k[3].roundToInt().coerceAtLeast(1)),
                        IntOffset(((size.width - w) / 2).roundToInt(), ((size.height - h) / 2).roundToInt()), IntSize(w.roundToInt(), h.roundToInt()),
                    )
                }
                val s = sonuc
                val simg = remember(s) { s?.let { pikselBitmap(it.px, it.w, it.h) } }
                Canvas(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(14.dp)).background(renk.surfaceContainerHigh)) { simg?.let { pikselResim(it) } }
            }
            sonuc?.let { Text("${it.w}x${it.h} · ${it.palet.size} renk", style = MaterialTheme.typography.labelMedium, color = renk.onSurfaceVariant) }
        }
        // ---- sağ: ayarlar
        Column(Modifier.weight(1f).fillMaxHeight()) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("2. Hedef boyut", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (tuvalW != null) FilterChip(boyut == -1, { boyut = -1 }, { Text("Tuval ${tuvalW}x$tuvalH") })
                    for (s in boyutlar) FilterChip(boyut == s, { boyut = s }, { Text("$s") })
                }
                Text("3. Renkler", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (k in PaletKipi.entries) if (k != PaletKipi.MEVCUT || (mevcutPalet?.size ?: 0) > 1) FilterChip(paletKipi == k, { paletKipi = k }, { Text(k.ad) })
                }
                if (paletKipi == PaletKipi.SERBEST) Kaydirici("Renk sayısı: ${renkSayisi.roundToInt()}", renkSayisi, 2f..32f, 29) { renkSayisi = it }
                Anahtar("Dither (desenle karıştırma)", dither) { dither = it }
                Text("4. Ayarlar", style = MaterialTheme.typography.titleSmall)
                Kaydirici("Parlaklık", parlak, -0.5f..0.5f) { parlak = it }
                Kaydirici("Kontrast", kontrast, -0.5f..0.5f) { kontrast = it }
                Kaydirici("Doygunluk", doygun, -1f..1f) { doygun = it }
                Anahtar("Arka planı temizle (köşe rengine yakın yer saydam)", arka) { arka = it }
                if (arka) Kaydirici("Tolerans: ${tolerans.roundToInt()}", tolerans, 0f..100f) { tolerans = it }
                Anahtar("Otomatik dış hat (1 px koyu kenar)", hat) { hat = it }
                Text("5. Nereye?", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(iz, { iz = true }, { Text("İz katmanı") })
                    FilterChip(!iz, { iz = false }, { Text("Çizim olarak") })
                }
                Text(
                    if (iz) "Yarı saydam, kilitli, çıktıya girmeyen katman; üstündeki yeni katmana sen çizersin."
                    else "Pikseller düzenlenebilir katmana gelir; buradan temizlersin.",
                    style = MaterialTheme.typography.bodySmall, color = renk.onSurfaceVariant,
                )
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onKapat) { Text("Vazgeç") }
                Spacer(Modifier.width(8.dp))
                Button(onClick = { sonuc?.let { onSonuc(it, iz) } }, enabled = sonuc != null, shape = RoundedCornerShape(14.dp)) { Text("Uygula") }
            }
        }
    }
}

@Composable
private fun Kaydirici(ad: String, deger: Float, aralik: ClosedFloatingPointRange<Float>, adim: Int = 0, onDegis: (Float) -> Unit) {
    Column {
        Text(ad, style = MaterialTheme.typography.labelMedium)
        Slider(deger, onDegis, valueRange = aralik, steps = adim)
    }
}

@Composable
private fun Anahtar(ad: String, deger: Boolean, onDegis: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(ad, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(deger, onDegis)
    }
}

private fun kareKirp(bw: Int, bh: Int): FloatArray {
    val s = minOf(bw, bh).toFloat()
    return floatArrayOf((bw - s) / 2, (bh - s) / 2, s, s)
}

private fun kareyeCevir(k: FloatArray, bw: Int, bh: Int): FloatArray {
    val s = minOf(k[2], k[3])
    val cx = k[0] + k[2] / 2; val cy = k[1] + k[3] / 2
    return floatArrayOf((cx - s / 2).coerceIn(0f, bw - s), (cy - s / 2).coerceIn(0f, bh - s), s, s)
}

/** Resmin üstünde sürüklenebilir kırpma çerçevesi: köşeden boyutlandır, içinden taşı. */
@Composable
private fun KirpmaAlani(img: ImageBitmap, bw: Int, bh: Int, kirp: FloatArray, kare: Boolean, modifier: Modifier, onDegis: (FloatArray) -> Unit) {
    val guncel by rememberUpdatedState(kirp)
    val kareGuncel by rememberUpdatedState(kare)
    val geo = remember { floatArrayOf(1f, 0f, 0f) } // ölçek, ox, oy (çizimde hesaplanır, dokunmada okunur)
    Canvas(
        modifier.clip(RoundedCornerShape(14.dp)).background(Color(0xFF1B1D22)).pointerInput(bw, bh) {
            var tutamak = -1 // 0 sol üst, 1 sağ üst, 2 sol alt, 3 sağ alt, 4 taşı
            detectDragGestures(
                onDragStart = { o ->
                    val k = guncel
                    val kx = (o.x - geo[1]) / geo[0]; val ky = (o.y - geo[2]) / geo[0]
                    val esik = 36.dp.toPx() / geo[0]
                    val koseler = listOf(k[0] to k[1], k[0] + k[2] to k[1], k[0] to k[1] + k[3], k[0] + k[2] to k[1] + k[3])
                    tutamak = koseler.indexOfFirst { (x, y) -> abs(x - kx) < esik && abs(y - ky) < esik }
                    if (tutamak < 0 && kx in k[0]..k[0] + k[2] && ky in k[1]..k[1] + k[3]) tutamak = 4
                },
                onDrag = { ch, m ->
                    ch.consume()
                    val dx = m.x / geo[0]; val dy = m.y / geo[0]
                    val k = guncel.copyOf()
                    val enAz = 8f
                    when (tutamak) {
                        4 -> { k[0] = (k[0] + dx).coerceIn(0f, bw - k[2]); k[1] = (k[1] + dy).coerceIn(0f, bh - k[3]) }
                        in 0..3 -> {
                            var x0 = k[0]; var y0 = k[1]; var x1 = k[0] + k[2]; var y1 = k[1] + k[3]
                            if (tutamak == 0 || tutamak == 2) x0 = (x0 + dx).coerceIn(0f, x1 - enAz) else x1 = (x1 + dx).coerceIn(x0 + enAz, bw.toFloat())
                            if (tutamak == 0 || tutamak == 1) y0 = (y0 + dy).coerceIn(0f, y1 - enAz) else y1 = (y1 + dy).coerceIn(y0 + enAz, bh.toFloat())
                            if (kareGuncel) {
                                val s = minOf(x1 - x0, y1 - y0)
                                if (tutamak == 0 || tutamak == 2) x0 = x1 - s else x1 = x0 + s
                                if (tutamak == 0 || tutamak == 1) y0 = y1 - s else y1 = y0 + s
                            }
                            k[0] = x0; k[1] = y0; k[2] = x1 - x0; k[3] = y1 - y0
                        }
                        else -> return@detectDragGestures
                    }
                    onDegis(k)
                },
            )
        },
    ) {
        val olcek = minOf(size.width / bw, size.height / bh)
        val w = bw * olcek; val h = bh * olcek
        val ox = (size.width - w) / 2; val oy = (size.height - h) / 2
        geo[0] = olcek; geo[1] = ox; geo[2] = oy
        drawImage(img, IntOffset.Zero, IntSize(bw, bh), IntOffset(ox.roundToInt(), oy.roundToInt()), IntSize(w.roundToInt(), h.roundToInt()))
        val k = kirp
        val x0 = ox + k[0] * olcek; val y0 = oy + k[1] * olcek; val x1 = x0 + k[2] * olcek; val y1 = y0 + k[3] * olcek
        val koyu = Color(0x99000000)
        drawRect(koyu, Offset(ox, oy), Size(w, y0 - oy))
        drawRect(koyu, Offset(ox, y1), Size(w, oy + h - y1))
        drawRect(koyu, Offset(ox, y0), Size(x0 - ox, y1 - y0))
        drawRect(koyu, Offset(x1, y0), Size(ox + w - x1, y1 - y0))
        drawRect(Color.White, Offset(x0, y0), Size(x1 - x0, y1 - y0), style = Stroke(2.dp.toPx()))
        val t = 14.dp.toPx()
        for ((x, y) in listOf(x0 to y0, x1 to y0, x0 to y1, x1 to y1)) drawRect(Color.White, Offset(x - t / 2, y - t / 2), Size(t, t))
    }
}
