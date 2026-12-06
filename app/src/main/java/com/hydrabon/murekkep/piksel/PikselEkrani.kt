package com.hydrabon.murekkep.piksel

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hydrabon.murekkep.AppState
import com.hydrabon.murekkep.HrnPalet
import com.hydrabon.murekkep.Library
import com.hydrabon.murekkep.Screen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/*
 * Pixel+ girişi (sol paneldeki bölüm): yeni tuval, Fotoğraftan piksel, Rehberli Karakter, Çizim Okulu, projeler, Aktar.
 * Bir proje açılınca AppState.screen = Screen.Piksel(dosya) olur (tam ekran editör); kapanınca buraya dönülür.
 */

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PikselEkrani(onMenu: () -> Unit) {
    val renk = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val snack = remember { SnackbarHostState() }
    val tick = AppState.resumeTick
    var surum by remember { mutableIntStateOf(0) }
    var yeni by remember { mutableStateOf(false) }
    var foto by remember { mutableStateOf(false) }
    var aktarGiris by remember { mutableStateOf<(() -> Unit)?>(null) }
    var silinecek by remember { mutableStateOf<File?>(null) }
    var bagli by remember { mutableStateOf(PikselDepo.aktarCerezi != null) }
    var indiriliyor by remember { mutableStateOf(false) }
    fun mesaj(m: String) { scope.launch { snack.showSnackbar(m, withDismissAction = true) } }
    fun ac(f: File) { AppState.screen = Screen.Piksel(f) }

    val projeler by produceState<List<File>?>(null, surum, tick) { value = withContext(Dispatchers.IO) { runCatching { PikselDepo.projeler() }.getOrDefault(emptyList()) } }
    val dersler by produceState<List<Ders>>(emptyList(), surum) { value = withContext(Dispatchers.IO) { PikselDepo.dersler() } }
    val rehberler by produceState<List<Rehber>>(emptyList(), surum) { value = withContext(Dispatchers.IO) { PikselDepo.rehberler() } }

    fun rehberAc(r: Rehber) = scope.launch {
        val f = withContext(Dispatchers.IO) {
            PikselDepo.rehberDosyasi(r.id) ?: run {
                val p = Icerik.rehberProjesi(r, PikselDepo.oyunPaleti()).also { it.ad = "Rehber - ${r.karakter}" }
                PikselDepo.yeniProje(p, PikselDepo.rehberKlasoru).also { PikselDepo.rehberDosyasiSec(r.id, it) }
            }
        }
        ac(f)
    }
    fun dersAc(d: Ders) = scope.launch {
        val f = withContext(Dispatchers.IO) {
            File(PikselDepo.okulKlasoru, "Alıştırma$PIKSEL_UZANTI").also {
                // karalama tuvali: yoksa ya da açılamıyorsa yenisi
                if (!it.exists() || runCatching { PikselDepo.ac(it) }.isFailure) PikselDepo.kaydet(PikselProje.yeni("Alıştırma", 64, 64, PikselDepo.oyunPaleti()), it)
            }
        }
        PikselAcilis.ders = d.id
        ac(f)
    }

    Scaffold(containerColor = renk.background, snackbarHost = { SnackbarHost(snack) }) { pad ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(170.dp),
            modifier = Modifier.padding(pad).fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    Row(Modifier.padding(top = 6.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onMenu) { Icon(Icons.Filled.Menu, "Menü") }
                        Spacer(Modifier.width(4.dp))
                        Text("Pixel+", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(10.dp))
                        Text("Piksel karakter, animasyon, oyuna gönder", style = MaterialTheme.typography.bodyMedium, color = renk.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        GirisKarti(Icons.Filled.AddBox, "Yeni tuval", "16'dan 256'ya, serbest ölçü", Color(0xFF3B5BDB)) { yeni = true }
                        GirisKarti(Icons.Filled.PhotoCamera, "Fotoğraftan piksel", "Fotoğrafı piksele çevir, üstünden çiz", Color(0xFFFF7A59)) { foto = true }
                        GirisKarti(Icons.Filled.School, "Çizim Okulu", "${dersler.count { PikselDepo.dersBitti(it.id) }}/${dersler.size} ders", Color(0xFF2FA56A)) { dersler.firstOrNull { !PikselDepo.dersBitti(it.id) }?.let { dersAc(it) } ?: dersler.firstOrNull()?.let { dersAc(it) } }
                        GirisKarti(Icons.Filled.Face, "Rehberli Karakter", "Adım adım, kolaydan zora", Color(0xFF8E5CF7)) { rehberler.firstOrNull { !PikselDepo.rehberGonderildi(it.id) }?.let { rehberAc(it) } ?: rehberler.firstOrNull()?.let { rehberAc(it) } }
                    }
                    // Aktar
                    Row(
                        Modifier.padding(top = 14.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(renk.surfaceContainer).padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(if (bagli) Icons.Filled.CloudDone else Icons.Filled.CloudOff, null, tint = if (bagli) HrnPalet.Basari else renk.onSurfaceVariant)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(if (bagli) "Aktar bağlı" else "Aktar bağlı değil", style = MaterialTheme.typography.bodyLarge)
                            Text("Oyuna gönder → \"${AktarIstemcisi.KLASOR_OYUN}\", ödevler → \"${AktarIstemcisi.KLASOR_ODEV}\". Yeni dersler \"${AktarIstemcisi.KLASOR_DERS}\" klasöründen iner.", style = MaterialTheme.typography.bodySmall, color = renk.onSurfaceVariant)
                        }
                        if (bagli) {
                            TextButton(enabled = !indiriliyor, onClick = {
                                indiriliyor = true
                                scope.launchCatching({ indiriliyor = false; if (PikselDepo.aktarCerezi == null) bagli = false; mesaj("İndirilemedi: $it") }) {
                                    val c = PikselDepo.aktarCerezi ?: return@launchCatching
                                    val n = try { withContext(Dispatchers.IO) { PikselDepo.dersPaketiIndir(c) } } catch (e: OturumYok) { PikselDepo.aktarCerezi = null; throw e }
                                    indiriliyor = false; surum++
                                    mesaj(if (n == 0) "\"${AktarIstemcisi.KLASOR_DERS}\" klasöründe yeni dosya yok." else "$n dosya indi; dersler güncellendi.")
                                }
                            }) { Text(if (indiriliyor) "İniyor…" else "Yeni dersleri indir") }
                            TextButton(onClick = { PikselDepo.aktarCerezi = null; bagli = false }) { Text("Çıkış") }
                        } else Button(onClick = { aktarGiris = { bagli = true } }) { Text("Bağlan") }
                    }
                    // Rehberli karakterler
                    Text("Rehberli Karakter", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 4.dp, top = 22.dp, bottom = 8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        for (r in rehberler) RehberKarti(r) { rehberAc(r) }
                    }
                    Text("Çizim Okulu", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 4.dp, top = 22.dp, bottom = 8.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { for (x in dersler) key(x.id, surum) { DersSatiri(x) { dersAc(x) } } }
                    Row(Modifier.padding(start = 4.dp, top = 22.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Projelerin", style = MaterialTheme.typography.titleMedium)
                        projeler?.let { Text("  ·  ${it.size}", style = MaterialTheme.typography.titleMedium, color = renk.onSurfaceVariant) }
                    }
                    Text("Belgeler/Mürekkep/Pixel+ klasöründe; Dosyalar ekranında da açılır.", style = MaterialTheme.typography.bodySmall, color = renk.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp))
                }
            }
            val l = projeler
            if (l == null) item(span = { GridItemSpan(maxLineSpan) }) { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            else items(l, key = { it.absolutePath }) { f ->
                ProjeKarti(f, surum, onClick = { ac(f) }, onSil = { silinecek = f })
            }
        }
    }

    if (yeni) YeniTuvalDiyalogu(onKapat = { yeni = false }) { p ->
        yeni = false
        scope.launch { val f = withContext(Dispatchers.IO) { PikselDepo.yeniProje(p) }; ac(f) }
    }
    if (foto) FotoPikselDiyalogu(null, null, null, null, onKapat = { foto = false }) { s, iz ->
        foto = false
        scope.launchCatching({ mesaj("Olmadı: $it") }) {
            val f = withContext(Dispatchers.IO) {
                val p = PikselProje.yeni("Fotoğraf", s.w, s.h, PikselDepo.oyunPaleti())
                FotoPiksel.projeyeEkle(p, s, iz)
                PikselDepo.yeniProje(p)
            }
            ac(f)
        }
    }
    aktarGiris?.let { devam -> AktarGirisDiyalogu(onKapat = { aktarGiris = null }) { aktarGiris = null; devam() } }
    silinecek?.let { f ->
        AlertDialog(
            onDismissRequest = { silinecek = null },
            title = { Text("Çöpe at") },
            text = { Text("\"${PikselDepo.gorunenAd(f)}\" çöp kutusuna gitsin mi? 30 gün içinde geri alabilirsin.") },
            confirmButton = { Button(onClick = { silinecek = null; scope.launch { withContext(Dispatchers.IO) { Library.trash(f) }; surum++ } }) { Text("Çöpe at") } },
            dismissButton = { TextButton(onClick = { silinecek = null }) { Text("Vazgeç") } },
        )
    }
}

@Composable
private fun GirisKarti(ikon: ImageVector, baslik: String, alt: String, renk: Color, onClick: () -> Unit) {
    Column(
        Modifier.width(220.dp).clip(RoundedCornerShape(22.dp))
            .background(Brush.linearGradient(listOf(renk, renk.copy(alpha = 0.75f)))).clickable(onClick = onClick).padding(16.dp),
    ) {
        Icon(ikon, null, tint = Color.White, modifier = Modifier.size(30.dp))
        Spacer(Modifier.height(10.dp))
        Text(baslik, color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(alt, color = Color(0xDDFFFFFF), style = MaterialTheme.typography.bodySmall, maxLines = 2)
    }
}

@Composable
private fun RehberKarti(r: Rehber, onClick: () -> Unit) {
    val renk = MaterialTheme.colorScheme
    val gecen = PikselDepo.rehberGecen(r.id).size
    val gonderildi = PikselDepo.rehberGonderildi(r.id)
    val son = r.adimlar.lastOrNull()?.ornek
    Row(
        Modifier.width(330.dp).clip(RoundedCornerShape(20.dp)).background(renk.surfaceContainer)
            .border(1.dp, renk.outlineVariant, RoundedCornerShape(20.dp)).clickable(onClick = onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val ornek by produceState<PikselDepo.Ornek?>(null, son) { value = son?.let { withContext(Dispatchers.IO) { PikselDepo.ornek(it) } } }
        Canvas(Modifier.size(72.dp).clip(RoundedCornerShape(14.dp))) {
            ornek?.let { o -> pikselResim(o.bitmap.asImageBitmap(), 0, 0, o.meta.kareW, o.meta.kareH) }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("${r.sira}. ${r.karakter}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("${r.zorluk} · ${r.genislik}x${r.yukseklik} · ≤${r.renkSiniri} renk", style = MaterialTheme.typography.bodySmall, color = renk.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator({ gecen.toFloat() / r.adimlar.size.coerceAtLeast(1) }, Modifier.fillMaxWidth())
            Text(if (gonderildi) "Bitti, gönderildi" else "$gecen/${r.adimlar.size} adım", style = MaterialTheme.typography.labelSmall, color = if (gonderildi) HrnPalet.Basari else renk.onSurfaceVariant)
        }
    }
}

@Composable
private fun ProjeKarti(f: File, surum: Int, onClick: () -> Unit, onSil: () -> Unit) {
    val renk = MaterialTheme.colorScheme
    val onizleme by produceState<Pair<ImageBitmap, String>?>(null, f, surum, f.lastModified()) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val p = PikselDepo.ac(f)
                pikselBitmap(p.birlesik(0, izDahil = true), p.w, p.h) to "${p.w}x${p.h} · ${p.kareler.size} kare"
            }.getOrNull()
        }
    }
    var menu by remember { mutableStateOf(false) }
    Column(Modifier.clip(RoundedCornerShape(20.dp)).background(renk.surfaceContainer).clickable(onClick = onClick).padding(10.dp)) {
        Canvas(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(14.dp))) { onizleme?.first?.let { pikselResim(it) } }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(top = 6.dp)) {
                Text(PikselDepo.gorunenAd(f), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(onizleme?.second ?: "", style = MaterialTheme.typography.labelSmall, color = renk.onSurfaceVariant)
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "Menü") }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem({ Text("Çöpe at") }, { menu = false; onSil() }, leadingIcon = { Icon(Icons.Filled.DeleteOutline, null) })
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun YeniTuvalDiyalogu(onKapat: () -> Unit, onTamam: (PikselProje) -> Unit) {
    var ad by remember { mutableStateOf("Yeni çizim") }
    var boyut by remember { mutableIntStateOf(48) }
    var serbestW by remember { mutableStateOf("48") }
    var serbestH by remember { mutableStateOf("48") }
    var tur by remember { mutableStateOf("karakter") }
    val scope = rememberCoroutineScope()
    val w = if (boyut == 0) serbestW.toIntOrNull() else boyut
    val h = if (boyut == 0) serbestH.toIntOrNull() else boyut
    val gecerli = w != null && h != null && w in 1..1024 && h in 1..1024
    AlertDialog(
        onDismissRequest = onKapat,
        title = { Text("Yeni tuval") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(ad, { ad = it }, singleLine = true, label = { Text("Ad") })
                Text("Boyut", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (s in listOf(16, 32, 48, 64, 96, 128, 256)) FilterChip(boyut == s, { boyut = s }, { Text("$s") })
                    FilterChip(boyut == 0, { boyut = 0 }, { Text("Serbest") })
                }
                if (boyut == 0) Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(serbestW, { serbestW = it.filter(Char::isDigit).take(4) }, Modifier.width(100.dp), singleLine = true, label = { Text("Genişlik") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    Text("  x  ")
                    OutlinedTextField(serbestH, { serbestH = it.filter(Char::isDigit).take(4) }, Modifier.width(100.dp), singleLine = true, label = { Text("Yükseklik") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                }
                Text("Tür", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { for (t in TURLER) FilterChip(tur == t, { tur = t }, { Text(t) }) }
                Text("Oyun paleti otomatik gelir. Öneri: karakter 48x48, boss 96-192, karo 16x16.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            Button(enabled = gecerli && ad.isNotBlank(), onClick = {
                scope.launch {
                    val palet = withContext(Dispatchers.IO) { PikselDepo.oyunPaleti() }
                    onTamam(PikselProje.yeni(ad.trim(), w!!, h!!, palet).also { it.tur = tur })
                }
            }) { Text("Oluştur") }
        },
        dismissButton = { TextButton(onClick = onKapat) { Text("Vazgeç") } },
    )
}
