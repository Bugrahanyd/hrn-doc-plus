package com.hydrabon.murekkep.dosyalar

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Ad sorma penceresi (yeni klasör, yeniden adlandırma, zip adı). Uzantıdan önceki kısım seçili gelir. */
@Composable
fun AdDiyalogu(baslik: String, ilk: String, secimSonu: Int = ilk.length, onVazgec: () -> Unit, onTamam: (String) -> Unit) {
    var deger by remember { mutableStateOf(TextFieldValue(ilk, TextRange(0, secimSonu.coerceIn(0, ilk.length)))) }
    val odak = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { odak.requestFocus() } }
    val gecerli = Depo.gecerliAd(deger.text) != null
    AlertDialog(
        onDismissRequest = onVazgec,
        title = { Text(baslik) },
        text = {
            OutlinedTextField(
                deger, { deger = it }, singleLine = true, shape = RoundedCornerShape(14.dp),
                isError = !gecerli && deger.text.isNotEmpty(),
                supportingText = { if (!gecerli && deger.text.isNotEmpty()) Text("Ad şu işaretleri içeremez: / \\ : * ? \" < > |") },
                modifier = Modifier.fillMaxWidth().focusRequester(odak),
            )
        },
        confirmButton = { Button(onClick = { if (gecerli) onTamam(deger.text.trim()) }, enabled = gecerli) { Text("Tamam") } },
        dismissButton = { TextButton(onClick = onVazgec) { Text("Vazgeç") } },
    )
}

@Composable
fun IlerlemeDiyalogu(i: Ilerleme) {
    AlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
        title = { Text(i.baslik + "…") },
        text = {
            Column {
                if (i.toplam > 0) {
                    LinearProgressIndicator(progress = { i.oran }, modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)))
                    Spacer(Modifier.height(10.dp))
                    Row {
                        Text(i.ad, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Text("%${(i.oran * 100).toInt()}", style = MaterialTheme.typography.labelLarge)
                    }
                    if (i.toplam > 1024) Text("${boyutYazi(i.yapilan)} / ${boyutYazi(i.toplam)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    LinearProgressIndicator(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)))
                    Spacer(Modifier.height(10.dp))
                    Text("Hazırlanıyor…", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = { TextButton(onClick = { Isler.iptal() }) { Text("İptal") } },
    )
}

/** Kopyala/taşı için hedef klasör seçme: klasörler arasında gezilir, "Buraya ..." ile onaylanır. */
@Composable
fun KlasorSecici(baslangic: File, baslik: String, dugme: String, yasak: List<File>, onVazgec: () -> Unit, onSec: (File) -> Unit) {
    var dizin by remember { mutableStateOf(baslangic) }
    var yeni by remember { mutableStateOf(false) }
    var surum by remember { mutableIntStateOf(0) }
    val gizli = DosyaTercih.gizliGoster
    val klasorler by produceState<List<Oge>?>(null, dizin, surum) {
        value = withContext(Dispatchers.IO) { Depo.sirala(Depo.listele(dizin, gizli).filter { it.klasor }, SiraAlani.AD, true) }
    }
    fun yasakMi(f: File) = yasak.any { y -> f.absolutePath == y.absolutePath || f.absolutePath.startsWith(y.absolutePath + "/") }
    val renk = MaterialTheme.colorScheme
    Dialog(onDismissRequest = onVazgec, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = RoundedCornerShape(28.dp), color = renk.surfaceContainerLow, tonalElevation = 6.dp,
            modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(0.92f).fillMaxHeight(0.85f),
        ) {
            Column(Modifier.fillMaxSize().padding(vertical = 16.dp)) {
                Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { dizin.parentFile?.let { if (!Depo.kokMu(dizin)) dizin = it } }, enabled = !Depo.kokMu(dizin)) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Üst klasör") }
                    Column(Modifier.weight(1f)) {
                        Text(baslik, style = MaterialTheme.typography.titleLarge)
                        Text(
                            "Dahili depolama" + dizin.absolutePath.removePrefix(Depo.kok.absolutePath).replace("/", " › "),
                            style = MaterialTheme.typography.bodySmall, color = renk.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.StartEllipsis,
                        )
                    }
                    IconButton(onClick = { yeni = true }) { Icon(Icons.Filled.CreateNewFolder, "Yeni klasör") }
                }
                HorizontalDivider(Modifier.padding(top = 8.dp), color = renk.outlineVariant)
                Box(Modifier.weight(1f)) {
                    val l = klasorler
                    when {
                        l == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
                        l.isEmpty() -> BosDurum(Icons.Filled.FolderOpen, "Alt klasör yok")
                        else -> LazyColumn(contentPadding = PaddingValues(8.dp)) {
                            items(l, key = { it.yol }) { o ->
                                val kapali = yasakMi(o.dosya)
                                Row(
                                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(enabled = !kapali) { dizin = o.dosya }.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    OgeSimgesi(o, Modifier.size(38.dp), RoundedCornerShape(11.dp))
                                    Spacer(Modifier.width(14.dp))
                                    Text(o.ad, style = MaterialTheme.typography.bodyLarge, color = if (kapali) renk.onSurface.copy(alpha = 0.4f) else renk.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                    Icon(Icons.Filled.ChevronRight, null, tint = renk.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
                HorizontalDivider(color = renk.outlineVariant)
                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = onVazgec) { Text("Vazgeç") }
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = { onSec(dizin) }, enabled = !yasakMi(dizin), shape = RoundedCornerShape(14.dp)) { Text(dugme) }
                }
            }
        }
    }
    if (yeni) AdDiyalogu("Yeni klasör", "Yeni klasör", onVazgec = { yeni = false }) { ad ->
        yeni = false
        Depo.yeniKlasor(dizin, ad)?.let { dizin = it }
        surum++
        Isler.yenile()
    }
}

@Composable
fun AyrintiDiyalogu(ogeler: List<Oge>, onKapat: () -> Unit) {
    val olcum by produceState<Pair<Long, Int>?>(null, ogeler) {
        value = withContext(Dispatchers.IO) {
            var b = 0L; var n = 0
            for (o in ogeler) { val (x, y) = Depo.olc(o.dosya); b += x; n += y }
            b to n
        }
    }
    AlertDialog(
        onDismissRequest = onKapat,
        icon = { Icon(Icons.Filled.Info, null) },
        title = { Text(if (ogeler.size == 1) ogeler[0].ad else "${ogeler.size} öğe") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val o = ogeler.singleOrNull()
                if (o != null) {
                    AyrintiSatiri("Tür", o.tur.etiket + if (!o.klasor && o.uzanti.isNotEmpty()) " (.${o.uzanti})" else "")
                    AyrintiSatiri("Konum", o.dosya.parent ?: "")
                    AyrintiSatiri("Değiştirilme", tamTarihYazi(o.tarih))
                }
                AyrintiSatiri("Boyut", olcum?.let { boyutYazi(it.first) } ?: "Hesaplanıyor…")
                if (ogeler.any { it.klasor }) AyrintiSatiri("İçerik", olcum?.let { "${it.second} dosya" } ?: "Hesaplanıyor…")
            }
        },
        confirmButton = { TextButton(onClick = onKapat) { Text("Kapat") } },
    )
}

@Composable
private fun AyrintiSatiri(ad: String, deger: String) {
    Column {
        Text(ad, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(deger, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun ZipDiyalogu(o: Oge, onKapat: () -> Unit, onBak: () -> Unit, onBuraya: () -> Unit, onKlasore: () -> Unit) {
    AlertDialog(
        onDismissRequest = onKapat,
        icon = { OgeSimgesi(o, Modifier.size(52.dp), RoundedCornerShape(16.dp)) },
        title = { Text(o.ad, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(boyutYazi(o.boyut) + "  ·  " + tarihYazi(o.tarih), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                ZipSecenegi(Icons.Filled.Visibility, "İçine bak", onBak)
                ZipSecenegi(Icons.Filled.Unarchive, "Buraya çıkar", onBuraya)
                ZipSecenegi(Icons.Filled.CreateNewFolder, "\"${o.ad.substringBeforeLast('.')}\" klasörüne çıkar", onKlasore)
            }
        },
        confirmButton = { TextButton(onClick = onKapat) { Text("Vazgeç") } },
    )
}

@Composable
private fun ZipSecenegi(ikon: androidx.compose.ui.graphics.vector.ImageVector, yazi: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).clickable(onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(ikon, null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(14.dp))
        Text(yazi, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
