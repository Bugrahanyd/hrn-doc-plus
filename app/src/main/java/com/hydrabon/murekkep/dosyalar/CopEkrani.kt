package com.hydrabon.murekkep.dosyalar

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hydrabon.murekkep.CopKurali
import com.hydrabon.murekkep.Library
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private enum class CopSekme(val etiket: String) { DOSYALAR("Dosyalar"), DEFTERLER("Pen+ defterleri") }

/** [pen]: Pen+ çöpünden mi (Library, kök/.cop), Dosyalar çöpünden mi (Cop, .hrndoc-cop). İşlem hep satırın kendi çöpünde yapılır. */
private class CopSatir(val dosya: File, val ad: String, val yer: String, val silinme: Long, val kalanGun: Int, val oge: Oge, val pen: Boolean)

/** Çöp kutusu: Dosyalar'dan silinenler (30 gün) ve Pen+ defter çöpü. Geri yükleme ve kalıcı silme. */
@Composable
fun CopEkrani(onMenu: () -> Unit, ilkSekmePen: Boolean = false) {
    val scope = rememberCoroutineScope()
    var sekme by remember { mutableStateOf(if (ilkSekmePen) CopSekme.DEFTERLER else CopSekme.DOSYALAR) }
    var surum by remember { mutableIntStateOf(0) }
    var bosaltOnay by remember { mutableStateOf(false) }
    val snack = remember { SnackbarHostState() }
    IsMesajlari(snack)
    val liste by produceState<List<CopSatir>?>(null, sekme, surum, Isler.surum) {
        value = withContext(Dispatchers.IO) {
            when (sekme) {
                CopSekme.DOSYALAR -> runCatching { Cop.eskileriTemizle(); Cop.liste() }.getOrDefault(emptyList()).map {
                    CopSatir(it.dosya, it.ad, it.eskiYol.substringBeforeLast('/').removePrefix(Depo.kok.absolutePath).ifEmpty { "/" }, it.silinme, it.kalanGun,
                        Oge(it.dosya.absolutePath, it.ad, it.klasor, it.boyut, it.dosya.lastModified()), pen = false)
                }
                // Pen+ çöpü: LibraryScreen'in kullandığı Library.trash*/restore/deleteForever yolları (kök/.cop)
                CopSekme.DEFTERLER -> runCatching { Library.purgeOldTrash(); Library.trashItems() }.getOrDefault(emptyList()).map {
                    val t = Library.trashedAt(it)
                    val kok = runCatching { Library.root.absolutePath }.getOrDefault("")
                    val yer = Library.trashOrigin(it)?.absolutePath?.removePrefix(kok)?.trim('/')?.replace("/", " › ")
                    CopSatir(it, Library.trashDisplay(it), "Pen+" + (if (yer.isNullOrEmpty()) "" else " › $yer"), t, CopKurali.kalanGun(t),
                        Oge(it.absolutePath, CopKurali.asilAd(it.name), true, 0, t), pen = true)
                }
            }
        }
    }
    fun geriYukle(s: CopSatir) = scope.launch {
        val ok = withContext(Dispatchers.IO) { runCatching { if (s.pen) Library.restore(s.dosya) != null else Cop.geriYukle(s.dosya) != null }.getOrDefault(false) }
        Isler.mesaj = Mesaj(if (ok) "\"${s.ad}\" geri yüklendi" else "Geri yüklenemedi")
        surum++; Isler.yenile()
    }
    fun kaliciSil(l: List<CopSatir>) = scope.launch {
        withContext(Dispatchers.IO) { l.forEach { runCatching { if (it.pen) Library.deleteForever(it.dosya) else Cop.kaliciSil(it.dosya) } } }
        Isler.mesaj = Mesaj("${l.size} öğe kalıcı olarak silindi")
        surum++
    }

    Scaffold(containerColor = MaterialTheme.colorScheme.background, snackbarHost = { SnackbarHost(snack) }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp, top = 10.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onMenu) { Icon(Icons.Filled.Menu, "Menü") }
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text("Çöp kutusu", style = MaterialTheme.typography.titleLarge)
                    Text("Silinenler 30 gün durur, sonra kendiliğinden temizlenir.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                val l = liste
                if (!l.isNullOrEmpty()) TextButton(onClick = { bosaltOnay = true }) {
                    Icon(Icons.Filled.DeleteForever, null, tint = MaterialTheme.colorScheme.error); Spacer(Modifier.width(6.dp))
                    Text("Çöpü boşalt", color = MaterialTheme.colorScheme.error)
                }
            }
            Row(Modifier.padding(horizontal = 16.dp, vertical = 6.dp).clip(RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(4.dp)) {
                for (s in CopSekme.entries) {
                    val secili = s == sekme
                    val zemin by animateColorAsState(if (secili) MaterialTheme.colorScheme.primary else Color.Transparent, label = "copSekme")
                    Box(Modifier.clip(RoundedCornerShape(18.dp)).background(zemin).clickable { sekme = s }.padding(horizontal = 18.dp, vertical = 9.dp)) {
                        Text(s.etiket, style = MaterialTheme.typography.labelLarge, color = if (secili) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            AnimatedContent(liste, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "cop") { l ->
                when {
                    l == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) { LinearProgressIndicator(Modifier.fillMaxWidth().padding(16.dp)) }
                    l.isEmpty() -> BosDurum(Icons.Filled.DeleteOutline, "Çöp kutusu boş")
                    else -> LazyVerticalGrid(
                        columns = GridCells.Adaptive(420.dp),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(l, key = { it.dosya.absolutePath }) { s ->
                            Row(
                                Modifier.animateItem().fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                OgeSimgesi(s.oge, Modifier.size(44.dp), RoundedCornerShape(13.dp))
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(s.ad, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${s.yer}  ·  ${s.kalanGun} gün kaldı", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                IconButton(onClick = { geriYukle(s) }) { Icon(Icons.Filled.Restore, "Geri yükle", tint = MaterialTheme.colorScheme.primary) }
                                IconButton(onClick = { kaliciSil(listOf(s)) }) { Icon(Icons.Filled.DeleteForever, "Kalıcı sil", tint = MaterialTheme.colorScheme.error) }
                            }
                        }
                    }
                }
            }
        }
    }
    if (bosaltOnay) AlertDialog(
        onDismissRequest = { bosaltOnay = false },
        icon = { Icon(Icons.Filled.DeleteForever, null) },
        title = { Text("Çöp kutusu boşaltılsın mı?") },
        text = { Text("\"${sekme.etiket}\" bölümündeki her şey kalıcı olarak silinir, geri gelmez.") },
        confirmButton = { Button(onClick = { bosaltOnay = false; liste?.let { kaliciSil(it) } }, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) { Text("Kalıcı sil") } },
        dismissButton = { TextButton(onClick = { bosaltOnay = false }) { Text("Vazgeç") } },
    )
}
