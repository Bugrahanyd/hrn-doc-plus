package com.hydrabon.murekkep

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/*
 * Creativity+ girişi (eski adıyla Tasarım Atölyesi): tasarım listesi, yeni tasarım, dersler, marka kiti.
 * Yeni tasarım / ders / marka kiti pencereleri ve tasarım editörü 1.5'teki kodun kendisidir (TasarimEkran.kt);
 * burada yalnız giriş ekranı var. Bir tasarım açılınca AppState.screen = Screen.Design(dir) olur, kabuk gizlenir;
 * kapanınca Screen.Library'ye dönülür ve Kabuk.bolum hâlâ CREATIVITY olduğu için kullanıcı buraya geri gelir.
 * Tasarımlar Pen+ kökünde (Library.root) durur; Pen+ kütüphanesinde de görünürler.
 */

@Composable
fun CreativityEkrani(onMenu: () -> Unit) {
    val renk = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val tick = AppState.resumeTick
    var surum by remember { mutableIntStateOf(0) }
    var arama by remember { mutableStateOf("") }
    var yeniTasarim by remember { mutableStateOf(false) }
    var dersler by remember { mutableStateOf(false) }
    var marka by remember { mutableStateOf(false) }
    var adDegistir by remember { mutableStateOf<File?>(null) }
    var sil by remember { mutableStateOf<File?>(null) }
    val snack = remember { SnackbarHostState() }
    fun mesaj(m: String) { scope.launch { snack.showSnackbar(m, withDismissAction = true) } }
    fun ac(f: File) { focus.clearFocus(); AppState.screen = Screen.Design(f) }

    LaunchedEffect(tick) { withContext(Dispatchers.IO) { runCatching { Library.migrateIfNeeded() } }; surum++ }
    androidx.activity.compose.BackHandler(enabled = arama.isNotEmpty()) { arama = ""; focus.clearFocus() }

    val tasarimlar by produceState<List<File>?>(null, surum) {
        value = withContext(Dispatchers.IO) { runCatching { Library.allDesigns() }.getOrDefault(emptyList()) }
    }
    val gorunen = remember(tasarimlar, arama) {
        val q = arama.trim().lowercase()
        tasarimlar?.let { l -> if (q.isEmpty()) l else l.filter { Library.displayName(it).lowercase().contains(q) } }
    }
    val bitenDers = remember(surum) { Lessons.all.count { DesignPrefs.lessonDone(it.id) } }

    Scaffold(containerColor = renk.background, snackbarHost = { SnackbarHost(snack) }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 10.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onMenu) { Icon(Icons.Filled.Menu, "Menü") }
                Spacer(Modifier.width(4.dp))
                AramaKutusu(arama, "Tasarımlarda ara", Modifier.weight(1f)) { arama = it }
                Spacer(Modifier.width(4.dp))
                IconButton(onClick = { marka = true }) { Icon(Icons.Filled.Verified, "Marka kiti") }
            }
            LazyVerticalGrid(
                columns = GridCells.Adaptive(170.dp),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item(key = "baslik", span = { GridItemSpan(maxLineSpan) }) {
                    Column {
                        Row(Modifier.padding(start = 4.dp, top = 2.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Creativity+", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.width(10.dp))
                            Text("Tasarım, logo, afiş, sosyal medya", style = MaterialTheme.typography.bodyMedium, color = renk.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        GirisKartlari(
                            bitenDers = bitenDers, toplamDers = Lessons.all.size,
                            onYeni = { yeniTasarim = true }, onDersler = { dersler = true }, onMarka = { marka = true },
                        )
                        Row(Modifier.padding(start = 4.dp, top = 22.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Tasarımların", style = MaterialTheme.typography.titleMedium)
                            gorunen?.let { Text("  ·  ${it.size}", style = MaterialTheme.typography.titleMedium, color = renk.onSurfaceVariant) }
                        }
                    }
                }
                val l = gorunen
                when {
                    l == null -> item(key = "yukleniyor", span = { GridItemSpan(maxLineSpan) }) {
                        LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 16.dp))
                    }
                    l.isEmpty() -> item(key = "bos", span = { GridItemSpan(maxLineSpan) }) {
                        if (arama.isNotBlank()) BosBilgi(Icons.Filled.SearchOff, "\"$arama\" bulunamadı", null)
                        else BosBilgi(Icons.Filled.AutoAwesome, "Henüz tasarım yok", "\"Yeni tasarım\" ile boş bir tuval aç ya da bir dersle adım adım başla.")
                    }
                    else -> items(l, key = { it.absolutePath }) { f ->
                        var menu by remember { mutableStateOf(false) }
                        Box(Modifier.animateItem()) {
                            BelgeKarti(f, onClick = { ac(f) }, onMenu = { menu = true })
                            DropdownMenu(menu, { menu = false }, shape = RoundedCornerShape(16.dp)) {
                                DropdownMenuItem(text = { Text("Yeniden adlandır") }, leadingIcon = { Icon(Icons.Filled.DriveFileRenameOutline, null) }, onClick = { menu = false; adDegistir = f })
                                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                                DropdownMenuItem(text = { Text("Çöpe at", color = renk.error) }, leadingIcon = { Icon(Icons.Filled.DeleteOutline, null, tint = renk.error) }, onClick = { menu = false; sil = f })
                            }
                        }
                    }
                }
            }
        }
    }

    // 1.5'teki akışların aynısı: yeni tasarım ve ders DesignDoc.create ile açılır
    if (yeniTasarim) NewDesignDialog(onDismiss = { yeniTasarim = false }) { p, ad ->
        yeniTasarim = false
        runCatching { DesignDoc.create(Library.root, ad, p) }.onSuccess { ac(it) }.onFailure { mesaj("Oluşturulamadı: ${it.message}") }
    }
    if (dersler) LessonsDialog(onDismiss = { dersler = false }) { ders ->
        dersler = false
        val p = Presets.byId(ders.presetId) ?: Presets.all[0]
        runCatching { DesignDoc.create(Library.root, "Ders - ${ders.title}", p, ders.id) }.onSuccess { ac(it) }.onFailure { mesaj("Oluşturulamadı: ${it.message}") }
    }
    if (marka) BrandDialog(null, null, onDismiss = { marka = false })
    adDegistir?.let { f ->
        NameDialog("Yeniden adlandır", Library.displayName(f), onDismiss = { adDegistir = null }) { ad ->
            adDegistir = null
            scope.launch { withContext(Dispatchers.IO) { Library.rename(f, ad) }; surum++ }
        }
    }
    sil?.let { f ->
        CopeAtDiyalogu(f, onDismiss = { sil = null }) {
            sil = null
            scope.launch {
                val ok = withContext(Dispatchers.IO) { runCatching { Library.trash(f) }.getOrDefault(false) }
                mesaj(if (ok) "Çöp kutusuna taşındı" else "Çöpe atılamadı.")
                surum++
            }
        }
    }
}

/** Üstteki üç giriş: yeni tasarım (degrade), dersler (ilerleme), marka kiti. Dar ekranda alt alta. */
@Composable
private fun GirisKartlari(bitenDers: Int, toplamDers: Int, onYeni: () -> Unit, onDersler: () -> Unit, onMarka: () -> Unit) {
    val renk = MaterialTheme.colorScheme
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
        val genis = maxWidth > 640.dp
        val yeni: @Composable (Modifier) -> Unit = { m ->
            Row(
                m.heightIn(min = 112.dp).clip(RoundedCornerShape(24.dp)).background(Brush.linearGradient(HrnPalet.BaslikDegrade)).clickable(onClick = onYeni).padding(20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(52.dp).clip(RoundedCornerShape(16.dp)).background(Color(0x33FFFFFF)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Add, null, tint = Color.White, modifier = Modifier.size(30.dp))
                }
                Spacer(Modifier.width(16.dp))
                Column {
                    Text("Yeni tasarım", color = Color.White, style = MaterialTheme.typography.titleLarge)
                    Text("Instagram, YouTube, logo, afiş ya da özel boyut", color = Color(0xDDFFFFFF), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        val ders: @Composable (Modifier) -> Unit = { m ->
            GirisKarti(m, Icons.Filled.School, "Dersler", "$bitenDers / $toplamDers tamamlandı", onDersler) {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { if (toplamDers == 0) 0f else bitenDers.toFloat() / toplamDers },
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                    color = HrnPalet.Basari, trackColor = renk.surfaceContainerHighest,
                )
            }
        }
        val kit: @Composable (Modifier) -> Unit = { m -> GirisKarti(m, Icons.Filled.Verified, "Marka kiti", "Renkler, yazı tipleri, logolar", onMarka) {} }
        if (genis) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            yeni(Modifier.weight(1.4f)); ders(Modifier.weight(1f)); kit(Modifier.weight(1f))
        } else Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            yeni(Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { ders(Modifier.weight(1f)); kit(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun GirisKarti(m: Modifier, ikon: ImageVector, baslik: String, alt: String, onClick: () -> Unit, ek: @Composable () -> Unit) {
    val renk = MaterialTheme.colorScheme
    Column(m.heightIn(min = 112.dp).clip(RoundedCornerShape(24.dp)).background(renk.surfaceContainer).clickable(onClick = onClick).padding(18.dp)) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(renk.primary.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
            Icon(ikon, null, tint = renk.primary, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.height(10.dp))
        Text(baslik, style = MaterialTheme.typography.titleMedium)
        Text(alt, style = MaterialTheme.typography.bodySmall, color = renk.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        ek()
    }
}
