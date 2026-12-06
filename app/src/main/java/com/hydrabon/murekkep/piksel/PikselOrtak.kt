package com.hydrabon.murekkep.piksel

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

/* Pixel+ ortak parçaları: dama zemin, piksel resmi çizme, örnek oynatıcı, Aktar girişi, paylaşma. */

fun pikselBitmap(px: IntArray, w: Int, h: Int): ImageBitmap =
    Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888).asImageBitmap()

/** Dama desenli saydam zemin. */
fun DrawScope.dama(hucre: Float = 6.dp.toPx(), sol: Float = 0f, ust: Float = 0f, gen: Float = size.width, yuk: Float = size.height) {
    drawRect(Color(0xFFF4F4F4), Offset(sol, ust), Size(gen, yuk))
    var y = 0; var yy = ust
    while (yy < ust + yuk) {
        var x = 0; var xx = sol
        while (xx < sol + gen) {
            if ((x + y) % 2 == 0) drawRect(Color(0xFFDADADA), Offset(xx, yy), Size(minOf(hucre, sol + gen - xx), minOf(hucre, ust + yuk - yy)))
            xx += hucre; x++
        }
        yy += hucre; y++
    }
}

/** Piksel resmini kutuya en yakın komşuyla (bulanıklık yok) ortalayarak çizer. [kaynak] = sprite sheet içindeki kare. */
fun DrawScope.pikselResim(img: ImageBitmap, kaynakX: Int = 0, kaynakY: Int = 0, kaynakW: Int = img.width, kaynakH: Int = img.height, alfa: Float = 1f, zemin: Boolean = true) {
    val s = minOf(size.width / kaynakW, size.height / kaynakH).let { if (it >= 1f) kotlin.math.floor(it) else it }
    val w = kaynakW * s; val h = kaynakH * s
    val ox = (size.width - w) / 2; val oy = (size.height - h) / 2
    if (zemin) dama(maxOf(3f, s / 2f).coerceAtMost(10.dp.toPx()), ox, oy, w, h)
    drawImage(
        img, IntOffset(kaynakX, kaynakY), IntSize(kaynakW, kaynakH),
        IntOffset(ox.toInt(), oy.toInt()), IntSize(w.toInt(), h.toInt()), alpha = alfa, filterQuality = FilterQuality.None,
    )
}

/**
 * Ders/rehber kartındaki küçük oynayan örnek: oynat/durdur, yavaşlat (1x, ½, ¼), kare kare, onion skin.
 */
@Composable
fun OrnekOynatici(ad: String, modifier: Modifier = Modifier, yukseklik: Int = 180) {
    val renk = MaterialTheme.colorScheme
    val ornek by produceState<PikselDepo.Ornek?>(null, ad) { value = withContext(Dispatchers.IO) { PikselDepo.ornek(ad) } }
    val o = ornek
    if (o == null) {
        Box(modifier.fillMaxWidth().height(yukseklik.dp).clip(RoundedCornerShape(16.dp)).background(renk.surfaceContainerHigh), contentAlignment = Alignment.Center) {
            Text("Örnek yükleniyor…", style = MaterialTheme.typography.bodySmall, color = renk.onSurfaceVariant)
        }
        return
    }
    val img = remember(o) { o.bitmap.asImageBitmap() }
    val n = o.kareSayisi
    var kare by remember(ad) { mutableIntStateOf(0) }
    var oynuyor by remember(ad) { mutableStateOf(n > 1) }
    var hiz by remember(ad) { mutableIntStateOf(1) } // 1, 2 (yarı), 4 (çeyrek)
    var onion by remember(ad) { mutableStateOf(false) }
    LaunchedEffect(oynuyor, hiz, ad) {
        while (oynuyor && n > 1) {
            delay((o.meta.sureMs.getOrElse(kare) { 150 } * hiz).toLong().coerceAtLeast(30))
            kare = if (kare + 1 >= n) { if (o.meta.dongu) 0 else { oynuyor = false; kare } } else kare + 1
        }
    }
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(renk.surfaceContainerHigh).padding(8.dp)) {
        Canvas(Modifier.fillMaxWidth().height(yukseklik.dp)) {
            val kw = o.meta.kareW; val kh = o.meta.kareH
            if (onion && n > 1) {
                val onceki = (kare - 1 + n) % n
                pikselResim(img, onceki * kw, 0, kw, kh, alfa = 0.3f)
                pikselResim(img, kare * kw, 0, kw, kh, zemin = false)
            } else pikselResim(img, kare * kw, 0, kw, kh)
        }
        val adi = o.meta.kareAdlari.getOrNull(kare)
        Text(
            (if (adi != null) "$adi  ·  " else "") + if (n > 1) "kare ${kare + 1}/$n" else "${o.meta.kareW}x${o.meta.kareH}",
            style = MaterialTheme.typography.labelLarge, color = renk.onSurfaceVariant, modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        if (n > 1) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            IconButton(onClick = { oynuyor = false; kare = (kare - 1 + n) % n }) { Icon(Icons.Filled.SkipPrevious, "Önceki kare") }
            IconButton(onClick = { oynuyor = !oynuyor }) { Icon(if (oynuyor) Icons.Filled.Pause else Icons.Filled.PlayArrow, if (oynuyor) "Durdur" else "Oynat") }
            IconButton(onClick = { oynuyor = false; kare = (kare + 1) % n }) { Icon(Icons.Filled.SkipNext, "Sonraki kare") }
            TextButton(onClick = { hiz = when (hiz) { 1 -> 2; 2 -> 4; else -> 1 } }) { Text(when (hiz) { 1 -> "1x"; 2 -> "½x"; else -> "¼x" }, softWrap = false) }
            IconButton(onClick = { onion = !onion }) { Icon(Icons.Filled.Layers, "Onion skin", tint = if (onion) renk.primary else renk.onSurfaceVariant) }
        }
    }
}

/** Aktar'a şifreyle bir kez giriş (çerez cihazda kalır, şifre saklanmaz). */
@Composable
fun AktarGirisDiyalogu(onKapat: () -> Unit, onTamam: () -> Unit) {
    var sifre by remember { mutableStateOf("") }
    var hata by remember { mutableStateOf<String?>(null) }
    var bekliyor by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = { if (!bekliyor) onKapat() },
        title = { Text("Aktar'a bağlan") },
        text = {
            Column {
                Text("Stüdyo şifreni bir kez yaz. Şifre saklanmaz; 30 gün geçerli oturum yalnız bu tablette kalır.", style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    sifre, { sifre = it; hata = null }, singleLine = true, label = { Text("Stüdyo şifresi") },
                    visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                )
                hata?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp)) }
                if (bekliyor) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
            }
        },
        confirmButton = {
            Button(enabled = sifre.isNotBlank() && !bekliyor, onClick = {
                bekliyor = true
                scope.launchCatching({ hata = it; bekliyor = false }) {
                    val c = withContext(Dispatchers.IO) { PikselDepo.istemci().giris(sifre) }
                    PikselDepo.aktarCerezi = c
                    bekliyor = false
                    onTamam()
                }
            }) { Text("Bağlan") }
        },
        dismissButton = { TextButton(onClick = onKapat, enabled = !bekliyor) { Text("Vazgeç") } },
    )
}

fun CoroutineScope.launchCatching(hataVar: (String) -> Unit, blok: suspend CoroutineScope.() -> Unit) = launch {
    try { blok() } catch (e: CancellationException) { throw e } catch (e: Throwable) { hataVar(e.message ?: e.javaClass.simpleName) }
}

/** Dosyaları Android paylaş menüsüyle verir. */
fun dosyalariPaylas(ctx: Context, dosyalar: List<File>, baslik: String = "Paylaş") {
    val uris = dosyalar.map { FileProvider.getUriForFile(ctx, ctx.packageName + ".dosyalar", it) }
    if (uris.isEmpty()) return
    val i = if (uris.size == 1) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
    else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
    i.type = if (dosyalar.all { it.extension == "png" }) "image/png" else "*/*"
    i.clipData = ClipData.newRawUri(null, uris[0]).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
    i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    runCatching { ctx.startActivity(Intent.createChooser(i, baslik).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

/** Paylaşım için önbellekte geçici dosya (FileProvider "paylas/" yolu). */
fun paylasimDosyasi(ctx: Context, ad: String): File = File(ctx.cacheDir, "paylas").also { it.mkdirs() }.let { File(it, ad) }

@Composable
fun Rozet(metin: String, renk: Color = MaterialTheme.colorScheme.primary) {
    Box(Modifier.clip(RoundedCornerShape(8.dp)).background(renk.copy(alpha = 0.15f)).padding(horizontal = 7.dp, vertical = 2.dp)) {
        Text(metin, style = MaterialTheme.typography.labelSmall, color = renk)
    }
}

@Composable
fun RenkKutusu(renk: Int, secili: Boolean, boyut: Int = 30, modifier: Modifier = Modifier) {
    val r = MaterialTheme.colorScheme
    Canvas(
        modifier.size(boyut.dp).clip(RoundedCornerShape(7.dp))
            .border(if (secili) 3.dp else 1.dp, if (secili) r.primary else r.outlineVariant, RoundedCornerShape(7.dp)),
    ) {
        if (renk ushr 24 == 0) {
            dama(size.width / 4)
            drawLine(Color(0xFFE5484D), Offset(size.width, 0f), Offset(0f, size.height), strokeWidth = 2.dp.toPx())
        } else drawRect(Color(renk))
    }
}
