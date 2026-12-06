package com.hydrabon.murekkep.dosyalar

import android.content.Intent
import android.net.Uri
import android.provider.Settings as SistemAyarlari
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hydrabon.murekkep.AppState
import com.hydrabon.murekkep.HrnPalet
import com.hydrabon.murekkep.Library
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Açılış ekranı: arama, Son / Klasörler sekmeleri, kategoriler, seçim ve dosya işleri. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DosyalarEkrani(onMenu: () -> Unit, onCop: () -> Unit) {
    DosyaTercih.yukle()
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val d = DosyaDurum
    var izin by remember { mutableStateOf(Depo.izinVar()) }
    val tick = AppState.resumeTick
    LaunchedEffect(tick) {
        val yeni = Depo.izinVar()
        if (yeni != izin) izin = yeni
        if (yeni) withContext(Dispatchers.IO) { runCatching { Cop.eskileriTemizle() } }
        Isler.yenile()
    }

    // diyalog durumları
    var hedefSec by remember { mutableStateOf<Pair<List<File>, Boolean>?>(null) }
    var adDegistir by remember { mutableStateOf<Oge?>(null) }
    var silOnay by remember { mutableStateOf<List<File>?>(null) }
    var ayrinti by remember { mutableStateOf<List<Oge>?>(null) }
    var yeniKlasor by remember { mutableStateOf(false) }
    var zipSor by remember { mutableStateOf<Oge?>(null) }
    var sikistir by remember { mutableStateOf<List<File>?>(null) }

    val dizin = d.dizin?.takeIf { it.exists() } ?: Depo.kok
    val aramaVar = d.arama.isNotBlank()

    fun dokun(o: Oge) {
        if (d.secimVar) { d.secimDegistir(o); return }
        val f = o.dosya
        when {
            o.klasor && !Library.isDoc(f) -> d.klasoreGit(f)
            o.uzanti == "zip" -> zipSor = o
            else -> scope.launch { Acici.ac(ctx, f) }
        }
    }
    fun uzunBas(o: Oge) { focus.clearFocus(); d.secimDegistir(o) }

    BackHandler(enabled = d.sekme == Sekme.KLASORLER && !Depo.kokMu(dizin) && !aramaVar && d.kategori == null && !d.secimVar) {
        d.secili.clear(); d.dizin = dizin.parentFile
    }
    BackHandler(enabled = d.kategori != null && !aramaVar && !d.secimVar) { d.kategori = null }
    BackHandler(enabled = aramaVar && !d.secimVar) { d.arama = ""; focus.clearFocus() }
    BackHandler(enabled = d.secimVar) { d.secili.clear() }

    val snack = remember { SnackbarHostState() }
    IsMesajlari(snack)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            AnimatedContent(d.secimVar, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "ust") { secim ->
                if (secim) SecimUstCubugu() else Column {
                    UstCubuk(onMenu, onCop, izin, onYeniKlasor = { yeniKlasor = true })
                    com.hydrabon.murekkep.guncelleme.GuncellemeKarti()
                }
            }
        },
        bottomBar = {
            AnimatedVisibility(d.secimVar, enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
                EylemCubugu(
                    onKopyala = { hedefSec = d.secili.values.map { it.dosya } to false },
                    onTasi = { hedefSec = d.secili.values.map { it.dosya } to true },
                    onAdDegistir = { adDegistir = d.secili.values.singleOrNull() },
                    onSil = { silOnay = d.secili.values.map { it.dosya } },
                    onPaylas = { Acici.paylas(ctx, d.secili.values.map { it.dosya }) },
                    onFavori = {
                        val yollar = d.secili.keys.toList()
                        if (yollar.all { DosyaTercih.favoriMi(it) }) { DosyaTercih.favoriCikar(yollar); Isler.mesaj = Mesaj("Sık kullanılanlardan çıkarıldı") }
                        else { DosyaTercih.favoriEkle(yollar); Isler.mesaj = Mesaj("Sık kullanılanlara eklendi") }
                        d.secili.clear()
                    },
                    onSikistir = { sikistir = d.secili.values.map { it.dosya } },
                    onAyrinti = { ayrinti = d.secili.values.toList() },
                )
            }
        },
        floatingActionButton = {
            AnimatedVisibility(izin && d.sekme == Sekme.KLASORLER && !d.secimVar && !aramaVar && d.kategori == null, enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut()) {
                FloatingActionButton(onClick = { yeniKlasor = true }, shape = RoundedCornerShape(18.dp), containerColor = MaterialTheme.colorScheme.primary) {
                    Icon(Icons.Filled.Add, "Yeni klasör")
                }
            }
        },
        snackbarHost = { SnackbarHost(snack) },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when {
                !izin -> IzinKarti()
                aramaVar -> AramaSonuclari(d.arama, ::dokun, ::uzunBas)
                d.kategori != null -> KategoriListesi(d.kategori!!, ::dokun, ::uzunBas)
                else -> Column(Modifier.fillMaxSize()) {
                    SekmeSatiri()
                    AnimatedContent(
                        d.sekme,
                        transitionSpec = {
                            val yon = if (targetState.ordinal > initialState.ordinal) 1 else -1
                            (slideInHorizontally(com.hydrabon.murekkep.HrnHareket.yumusak()) { it / 6 * yon } + fadeIn()) togetherWith
                                (slideOutHorizontally(com.hydrabon.murekkep.HrnHareket.yumusak()) { -it / 6 * yon } + fadeOut())
                        },
                        label = "sekme",
                    ) { s ->
                        when (s) {
                            Sekme.SON -> SonSekmesi(::dokun, ::uzunBas)
                            Sekme.KLASORLER -> KlasorSekmesi(dizin, ::dokun, ::uzunBas)
                        }
                    }
                }
            }
        }
    }

    Isler.ilerleme?.let { IlerlemeDiyalogu(it) }

    hedefSec?.let { (kaynaklar, tasi) ->
        KlasorSecici(
            baslangic = dizin,
            baslik = if (tasi) "Nereye taşınsın?" else "Nereye kopyalansın?",
            dugme = if (tasi) "Buraya taşı" else "Buraya kopyala",
            yasak = kaynaklar.filter { it.isDirectory },
            onVazgec = { hedefSec = null },
        ) { hedef ->
            hedefSec = null
            d.secili.clear()
            Isler.kopyala(kaynaklar, hedef, tasi)
        }
    }
    adDegistir?.let { o ->
        AdDiyalogu("Yeniden adlandır", o.ad, secimSonu = if (o.klasor) o.ad.length else o.ad.lastIndexOf('.').takeIf { it > 0 } ?: o.ad.length, onVazgec = { adDegistir = null }) { yeni ->
            adDegistir = null
            scope.launch {
                val r = withContext(Dispatchers.IO) { Depo.yenidenAdlandir(o.dosya, yeni) }
                if (r == null) Isler.mesaj = Mesaj("Ad değiştirilemedi (geçersiz ad ya da aynı adda öğe var).")
                else {
                    if (DosyaTercih.favoriMi(o.yol)) { DosyaTercih.favoriCikar(listOf(o.yol)); DosyaTercih.favoriEkle(listOf(r.absolutePath)) }
                    d.secili.clear(); Isler.yenile()
                }
            }
        }
    }
    silOnay?.let { liste ->
        AlertDialog(
            onDismissRequest = { silOnay = null },
            icon = { Icon(Icons.Filled.DeleteOutline, null) },
            title = { Text(if (liste.size == 1) "\"${liste[0].name}\" silinsin mi?" else "${liste.size} öğe silinsin mi?") },
            text = { Text("Çöp kutusuna taşınır, 30 gün içinde geri alabilirsin.") },
            confirmButton = { Button(onClick = { silOnay = null; d.secili.clear(); Isler.copeAt(liste) }) { Text("Çöp kutusuna taşı") } },
            dismissButton = {
                Row {
                    TextButton(onClick = { silOnay = null; d.secili.clear(); Isler.kaliciSil(liste) }) { Text("Kalıcı sil", color = MaterialTheme.colorScheme.error) }
                    TextButton(onClick = { silOnay = null }) { Text("Vazgeç") }
                }
            },
        )
    }
    ayrinti?.let { AyrintiDiyalogu(it) { ayrinti = null } }
    if (yeniKlasor) AdDiyalogu("Yeni klasör", "Yeni klasör", onVazgec = { yeniKlasor = false }) { ad ->
        yeniKlasor = false
        scope.launch {
            val f = withContext(Dispatchers.IO) { Depo.yeniKlasor(dizin, ad) }
            if (f == null) Isler.mesaj = Mesaj("Klasör oluşturulamadı.") else Isler.yenile()
        }
    }
    zipSor?.let { o ->
        ZipDiyalogu(
            o,
            onKapat = { zipSor = null },
            onBak = { zipSor = null; scope.launch { Acici.ac(ctx, o.dosya) } },
            onBuraya = { zipSor = null; Isler.cikar(o.dosya, o.dosya.parentFile!!) },
            onKlasore = { zipSor = null; val p = o.dosya.parentFile!!; Isler.cikar(o.dosya, File(p, Depo.benzersiz(p, o.ad.substringBeforeLast('.')))) },
        )
    }
    sikistir?.let { liste ->
        val oneri = (if (liste.size == 1) liste[0].nameWithoutExtension.ifBlank { liste[0].name } else "Arşiv") + ".zip"
        AdDiyalogu("Sıkıştır", oneri, secimSonu = oneri.length - 4, onVazgec = { sikistir = null }) { ad ->
            sikistir = null
            d.secili.clear()
            val hedefDizin = liste[0].parentFile ?: dizin
            val zipAd = if (ad.endsWith(".zip", true)) ad else "$ad.zip"
            Isler.sikistir(liste, File(hedefDizin, Depo.benzersiz(hedefDizin, Depo.gecerliAd(zipAd) ?: "Arşiv.zip")))
        }
    }
}

/** İş mesajlarını alttaki bildirimde gösterir ("Geri al" gibi eylemlerle). */
@Composable
fun IsMesajlari(snack: SnackbarHostState) {
    val m = Isler.mesaj
    LaunchedEffect(m) {
        m ?: return@LaunchedEffect
        val r = snack.showSnackbar(m.yazi, m.eylem, withDismissAction = m.eylem == null, duration = if (m.eylem != null) SnackbarDuration.Long else SnackbarDuration.Short)
        if (r == SnackbarResult.ActionPerformed) m.calistir?.invoke()
        if (Isler.mesaj === m) Isler.mesaj = null
    }
}

// =====================================================================
// Üst kısım
// =====================================================================

@Composable
private fun UstCubuk(onMenu: () -> Unit, onCop: () -> Unit, izin: Boolean, onYeniKlasor: () -> Unit) {
    val d = DosyaDurum
    val focus = LocalFocusManager.current
    val renk = MaterialTheme.colorScheme
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 10.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onMenu) { Icon(Icons.Filled.Menu, "Menü") }
        Spacer(Modifier.width(4.dp))
        Row(
            Modifier.weight(1f).height(50.dp).clip(RoundedCornerShape(25.dp)).background(renk.surfaceContainerHigh).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.Search, null, tint = renk.onSurfaceVariant)
            Spacer(Modifier.width(12.dp))
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (d.arama.isEmpty()) Text("Dosyalarda ara", color = renk.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
                BasicTextField(
                    value = d.arama,
                    onValueChange = { d.arama = it; d.secili.clear() },
                    enabled = izin,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = renk.onSurface),
                    cursorBrush = SolidColor(renk.primary),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            AnimatedVisibility(d.arama.isNotEmpty()) {
                IconButton(onClick = { d.arama = ""; focus.clearFocus() }, modifier = Modifier.size(36.dp)) { Icon(Icons.Filled.Close, "Temizle", tint = renk.onSurfaceVariant) }
            }
        }
        Spacer(Modifier.width(4.dp))
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "Seçenekler") }
            DropdownMenu(menu, { menu = false }, shape = RoundedCornerShape(16.dp)) {
                if (d.sekme == Sekme.KLASORLER && izin) DropdownMenuItem(text = { Text("Yeni klasör") }, leadingIcon = { Icon(Icons.Filled.CreateNewFolder, null) }, onClick = { menu = false; onYeniKlasor() })
                DropdownMenuItem(
                    text = { Text("Gizli dosyaları göster") },
                    leadingIcon = { Icon(if (DosyaTercih.gizliGoster) Icons.Filled.Visibility else Icons.Filled.VisibilityOff, null) },
                    trailingIcon = { Checkbox(DosyaTercih.gizliGoster, null) },
                    onClick = { DosyaTercih.gizliSec(!DosyaTercih.gizliGoster) },
                )
                DropdownMenuItem(text = { Text("Çöp kutusu") }, leadingIcon = { Icon(Icons.Filled.DeleteOutline, null) }, onClick = { menu = false; onCop() })
            }
        }
    }
}

@Composable
private fun SecimUstCubugu() {
    val d = DosyaDurum
    Row(Modifier.fillMaxWidth().height(66.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { d.secili.clear() }) { Icon(Icons.Filled.Close, "Seçimi bırak") }
        Text("${d.secili.size} seçildi", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f).padding(start = 8.dp))
        val hepsi = d.gorunen.isNotEmpty() && d.gorunen.all { d.secili.containsKey(it.yol) }
        TextButton(onClick = { if (hepsi) d.secili.clear() else d.gorunen.forEach { d.secili[it.yol] = it } }) {
            Icon(if (hepsi) Icons.Filled.Deselect else Icons.Filled.SelectAll, null)
            Spacer(Modifier.width(6.dp))
            Text(if (hepsi) "Seçimi kaldır" else "Tümünü seç")
        }
    }
}

@Composable
private fun SekmeSatiri() {
    val d = DosyaDurum
    val renk = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.clip(RoundedCornerShape(22.dp)).background(renk.surfaceContainerHigh).padding(4.dp)) {
            for (s in Sekme.entries) {
                val secili = d.sekme == s
                val zemin by animateColorAsState(if (secili) renk.primary else Color.Transparent, label = "sekmeZemin")
                val yazi by animateColorAsState(if (secili) renk.onPrimary else renk.onSurfaceVariant, label = "sekmeYazi")
                Box(
                    Modifier.clip(RoundedCornerShape(18.dp)).background(zemin).clickable { if (d.sekme != s) { d.secili.clear(); d.sekme = s } }
                        .padding(horizontal = 22.dp, vertical = 9.dp),
                ) { Text(s.etiket, color = yazi, style = MaterialTheme.typography.labelLarge) }
            }
        }
        Spacer(Modifier.weight(1f))
        AnimatedVisibility(d.sekme == Sekme.KLASORLER, enter = fadeIn(), exit = fadeOut()) {
            Row {
                SiralaDugmesi()
                IconButton(onClick = { DosyaTercih.izgaraSec(!DosyaTercih.izgara) }) {
                    Icon(if (DosyaTercih.izgara) Icons.AutoMirrored.Filled.ViewList else Icons.Filled.GridView, if (DosyaTercih.izgara) "Liste görünümü" else "Izgara görünümü")
                }
            }
        }
    }
}

@Composable
private fun SiralaDugmesi() {
    var acik by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { acik = true }) { Icon(Icons.AutoMirrored.Filled.Sort, "Sırala") }
        DropdownMenu(acik, { acik = false }, shape = RoundedCornerShape(16.dp)) {
            Text("Sırala", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
            for (a in SiraAlani.entries) DropdownMenuItem(
                text = { Text(a.etiket) },
                leadingIcon = { RadioButton(DosyaTercih.sira == a, null) },
                onClick = { DosyaTercih.siraSec(a, DosyaTercih.artan) },
            )
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            DropdownMenuItem(text = { Text("Artan") }, leadingIcon = { Icon(Icons.Filled.ArrowUpward, null) }, trailingIcon = { if (DosyaTercih.artan) Icon(Icons.Filled.Check, null) }, onClick = { DosyaTercih.siraSec(DosyaTercih.sira, true) })
            DropdownMenuItem(text = { Text("Azalan") }, leadingIcon = { Icon(Icons.Filled.ArrowDownward, null) }, trailingIcon = { if (!DosyaTercih.artan) Icon(Icons.Filled.Check, null) }, onClick = { DosyaTercih.siraSec(DosyaTercih.sira, false) })
        }
    }
}

// =====================================================================
// İzin
// =====================================================================

@Composable
private fun IzinKarti() {
    val ctx = LocalContext.current
    val renk = MaterialTheme.colorScheme
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = 520.dp).clip(RoundedCornerShape(28.dp)).background(renk.surfaceContainer)
                .border(1.dp, renk.outlineVariant, RoundedCornerShape(28.dp)).padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.size(84.dp).clip(CircleShape).background(Brush.linearGradient(HrnPalet.BaslikDegrade)), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.FolderOpen, null, tint = Color.White, modifier = Modifier.size(42.dp))
            }
            Spacer(Modifier.height(20.dp))
            Text("HRN DOC+'a hoş geldin", style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
            Spacer(Modifier.height(10.dp))
            Text(
                "Dosyalarını gösterebilmek, kopyalayıp taşıyabilmek için \"Tüm dosyalara erişim\" izni gerekiyor. Dosyaların cihazında kalır, hiçbir yere gönderilmez.",
                style = MaterialTheme.typography.bodyMedium, color = renk.onSurfaceVariant, textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(24.dp))
            Button(
                onClick = {
                    val i = Intent(SistemAyarlari.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + ctx.packageName))
                    runCatching { ctx.startActivity(i) }.onFailure { runCatching { ctx.startActivity(Intent(SistemAyarlari.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) } }
                },
                shape = RoundedCornerShape(16.dp),
                contentPadding = PaddingValues(horizontal = 28.dp, vertical = 14.dp),
            ) { Icon(Icons.Filled.LockOpen, null); Spacer(Modifier.width(8.dp)); Text("İzin ver") }
            Spacer(Modifier.height(8.dp))
            Text("İzni verip geri döndüğünde ekran kendiliğinden yenilenir.", style = MaterialTheme.typography.bodySmall, color = renk.onSurfaceVariant, textAlign = TextAlign.Center)
        }
    }
}

// =====================================================================
// Son sekmesi
// =====================================================================

@Composable
private fun SonSekmesi(onDokun: (Oge) -> Unit, onUzun: (Oge) -> Unit) {
    val ctx = LocalContext.current
    val surum = Isler.surum
    // önbellekteki liste hemen çizilir (kaydırma yeri korunur), arkada yenilenir
    var son by remember { mutableStateOf(DosyaDurum.sonDosyalar) }
    var doluluk by remember { mutableStateOf(DosyaDurum.doluluk) }
    LaunchedEffect(surum) {
        val (d, l) = withContext(Dispatchers.IO) { Depo.doluluk() to Depo.sonDosyalar(ctx) }
        doluluk = d; son = l
        DosyaDurum.doluluk = d; DosyaDurum.sonDosyalar = l; DosyaDurum.sonSurum = surum
    }
    val liste = son ?: emptyList()
    SideEffect { DosyaDurum.gorunen = liste }
    val gruplar = remember(liste) { liste.groupBy { gunGrubu(it.tarih) } }
    val durum = remember { DosyaDurum.kaydirmaAl("son") }
    DisposableEffect(Unit) { onDispose { DosyaDurum.kaydirmaKaydet("son", durum) } }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(112.dp),
        state = durum,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "depo", span = { GridItemSpan(maxLineSpan) }) { DepolamaKarti(doluluk) { DosyaDurum.klasoreGit(Depo.kok) } }
        item(key = "kategoriler", span = { GridItemSpan(maxLineSpan) }) { KategoriIzgarasi() }
        item(key = "sonBaslik", span = { GridItemSpan(maxLineSpan) }) {
            Text("Son dosyalar", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 8.dp))
        }
        if (son == null) item(key = "yukleniyor", span = { GridItemSpan(maxLineSpan) }) {
            Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else if (liste.isEmpty()) item(key = "bos", span = { GridItemSpan(maxLineSpan) }) {
            BosDurum(Icons.Filled.History, "Son 30 günde değişen dosya yok")
        }
        for ((grup, ogeler) in gruplar) {
            item(key = "g:$grup", span = { GridItemSpan(maxLineSpan) }) {
                Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.Bottom) {
                    Text(grup, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text("${ogeler.size} dosya", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            items(ogeler, key = { it.yol }) { o -> SonKutusu(o, Modifier.animateItem(), onDokun, onUzun) }
        }
    }
}

@Composable
private fun DepolamaKarti(doluluk: Pair<Long, Long>, onTikla: () -> Unit) {
    val (toplam, bos) = doluluk
    val kullanilan = (toplam - bos).coerceAtLeast(0)
    val oran = if (toplam > 0) kullanilan.toFloat() / toplam else 0f
    val animOran by animateFloatAsState(oran, com.hydrabon.murekkep.HrnHareket.yumusak(700), label = "doluluk")
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Brush.linearGradient(HrnPalet.BaslikDegrade))
            .clickable(onClick = onTikla).padding(20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(Color(0x33FFFFFF)), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Smartphone, null, tint = Color.White)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("Dahili depolama", color = Color.White, style = MaterialTheme.typography.titleMedium)
                Text(if (toplam > 0) "${boyutYazi(kullanilan)} / ${boyutYazi(toplam)} kullanılıyor" else "Hesaplanıyor…", color = Color(0xDDFFFFFF), style = MaterialTheme.typography.bodyMedium)
            }
            Text("%${(oran * 100).toInt()}", color = Color.White, style = MaterialTheme.typography.headlineSmall)
        }
        Spacer(Modifier.height(16.dp))
        Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(Color(0x40FFFFFF))) {
            Box(Modifier.fillMaxWidth(animOran).fillMaxHeight().clip(RoundedCornerShape(5.dp)).background(Color.White))
        }
        Spacer(Modifier.height(8.dp))
        Text("${boyutYazi(bos)} boş", color = Color(0xCCFFFFFF), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun KategoriIzgarasi() {
    val ctx = LocalContext.current
    val surum = Isler.surum
    val sayilar = DosyaDurum.kategoriSayilari
    LaunchedEffect(surum, DosyaTercih.favoriler) {
        sayilar[Kategori.FAVORI] = DosyaTercih.favoriler.size
        val d = DosyaDurum
        if (d.sayiSurum == surum && System.currentTimeMillis() - d.sayiZamani < 60_000) return@LaunchedEffect
        // tek arka plan geçişinde hepsi
        val yeni = withContext(Dispatchers.IO) { Kategori.entries.filter { it != Kategori.FAVORI }.associateWith { Depo.kategoriSayisi(ctx, it) } }
        sayilar.putAll(yeni)
        d.sayiSurum = surum; d.sayiZamani = System.currentTimeMillis()
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val sutun = if (maxWidth > 640.dp) 8 else 4
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (satir in Kategori.entries.chunked(sutun)) {
                Row(Modifier.fillMaxWidth()) {
                    for (k in satir) {
                        Column(
                            Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).clickable { DosyaDurum.secili.clear(); DosyaDurum.kategori = k }.padding(vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(Modifier.size(54.dp).clip(RoundedCornerShape(18.dp)).background(k.renk.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
                                Icon(k.ikon, null, tint = k.renk, modifier = Modifier.size(28.dp))
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(k.etiket, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(sayilar[k]?.let { "$it öğe" } ?: " ", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    repeat(sutun - satir.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SonKutusu(o: Oge, modifier: Modifier, onDokun: (Oge) -> Unit, onUzun: (Oge) -> Unit) {
    val secili = DosyaDurum.secili.containsKey(o.yol)
    val olcek by animateFloatAsState(if (secili) 0.92f else 1f, label = "secOlcek")
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).combinedClickable(onClick = { onDokun(o) }, onLongClick = { onUzun(o) }).padding(4.dp),
    ) {
        Box {
            OgeSimgesi(o, Modifier.fillMaxWidth().aspectRatio(1f).scale(olcek), RoundedCornerShape(14.dp), buyuk = true)
            SecimIsareti(secili, Modifier.align(Alignment.TopEnd).padding(6.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text(o.ad, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(tarihYazi(o.tarih), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SecimIsareti(secili: Boolean, modifier: Modifier = Modifier) {
    if (!DosyaDurum.secimVar) return
    val renk = MaterialTheme.colorScheme
    Box(modifier.size(24.dp).clip(CircleShape).background(if (secili) renk.primary else Color(0x66000000)).border(1.5.dp, Color.White, CircleShape), contentAlignment = Alignment.Center) {
        if (secili) Icon(Icons.Filled.Check, null, tint = renk.onPrimary, modifier = Modifier.size(16.dp))
    }
}

// =====================================================================
// Klasörler sekmesi
// =====================================================================

@Composable
private fun KlasorSekmesi(dizin: File, onDokun: (Oge) -> Unit, onUzun: (Oge) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        YolKirintisi(dizin) { DosyaDurum.klasoreGit(it) }
        AnimatedContent(
            dizin,
            transitionSpec = {
                val ileri = targetState.absolutePath.length > initialState.absolutePath.length
                (slideInHorizontally(com.hydrabon.murekkep.HrnHareket.yumusak()) { if (ileri) it / 5 else -it / 5 } + fadeIn()) togetherWith fadeOut(com.hydrabon.murekkep.HrnHareket.yumusak(120))
            },
            label = "klasor",
        ) { d -> KlasorIcerigi(d, onDokun, onUzun) }
    }
}

@Composable
private fun KlasorIcerigi(dizin: File, onDokun: (Oge) -> Unit, onUzun: (Oge) -> Unit) {
    val surum = Isler.surum
    val gizli = DosyaTercih.gizliGoster
    val sira = DosyaTercih.sira
    val artan = DosyaTercih.artan
    val anahtar = "${dizin.absolutePath}|$gizli|$sira|$artan"
    var liste by remember(anahtar) { mutableStateOf(DosyaDurum.klasorAl(anahtar)) }
    LaunchedEffect(dizin, surum, gizli, sira, artan) {
        val l = withContext(Dispatchers.Default) { Depo.sirala(withContext(Dispatchers.IO) { Depo.listele(dizin, gizli) }, sira, artan) }
        liste = l
        DosyaDurum.klasorKoy(anahtar, l)
    }
    val l = liste
    SideEffect { if (l != null) DosyaDurum.gorunen = l }
    when {
        l == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) { LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) }
        l.isEmpty() -> BosDurum(Icons.Filled.FolderOpen, "Bu klasör boş")
        else -> {
            val durum = remember(dizin) { DosyaDurum.kaydirmaAl(dizin.absolutePath) }
            DisposableEffect(dizin) { onDispose { DosyaDurum.kaydirmaKaydet(dizin.absolutePath, durum) } }
            OgeIzgarasi(l, DosyaTercih.izgara, durum, yolGoster = false, onDokun, onUzun)
        }
    }
}

@Composable
private fun YolKirintisi(dizin: File, onGit: (File) -> Unit) {
    val kok = Depo.kok
    val zincir = remember(dizin) {
        val l = ArrayList<File>()
        var f: File? = dizin
        while (f != null) { l.add(0, f); if (f.absolutePath == kok.absolutePath) break; f = f.parentFile }
        if (l.firstOrNull()?.absolutePath != kok.absolutePath) l.add(0, kok)
        l
    }
    val durum = rememberLazyListState()
    LaunchedEffect(zincir.size) { if (zincir.isNotEmpty()) durum.animateScrollToItem(zincir.lastIndex) }
    val renk = MaterialTheme.colorScheme
    LazyRow(state = durum, modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        itemsIndexed(zincir, key = { _, f -> f.absolutePath }) { i, f ->
            val son = i == zincir.lastIndex
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (i > 0) Icon(Icons.Filled.ChevronRight, null, tint = renk.onSurfaceVariant, modifier = Modifier.size(18.dp))
                Row(
                    Modifier.clip(RoundedCornerShape(12.dp)).background(if (son) renk.secondaryContainer else Color.Transparent)
                        .clickable { onGit(f) }.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (i == 0) { Icon(Icons.Filled.Smartphone, null, Modifier.size(16.dp), tint = if (son) renk.onSecondaryContainer else renk.primary); Spacer(Modifier.width(6.dp)) }
                    Text(
                        if (i == 0) "Dahili depolama" else f.name,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (son) renk.onSecondaryContainer else renk.primary,
                        fontWeight = if (son) FontWeight.SemiBold else FontWeight.Medium,
                    )
                }
            }
        }
    }
}

// =====================================================================
// Ortak liste / ızgara
// =====================================================================

/** Liste görünümünde geniş ekranda iki sütun, ızgarada uyarlanır kutular. Binlerce öğede tembel çizilir. */
@Composable
fun OgeIzgarasi(ogeler: List<Oge>, izgara: Boolean, durum: LazyGridState, yolGoster: Boolean, onDokun: (Oge) -> Unit, onUzun: (Oge) -> Unit, ust: (@Composable () -> Unit)? = null) {
    LazyVerticalGrid(
        columns = if (izgara) GridCells.Adaptive(118.dp) else GridCells.Adaptive(380.dp),
        state = durum,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 96.dp),
        horizontalArrangement = Arrangement.spacedBy(if (izgara) 10.dp else 8.dp),
        verticalArrangement = Arrangement.spacedBy(if (izgara) 10.dp else 2.dp),
    ) {
        if (ust != null) item(key = "ust", span = { GridItemSpan(maxLineSpan) }) { ust() }
        items(ogeler, key = { it.yol }) { o ->
            if (izgara) OgeKutusu(o, Modifier.animateItem(), onDokun, onUzun) else OgeSatiri(o, Modifier.animateItem(), yolGoster, onDokun, onUzun)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun OgeSatiri(o: Oge, modifier: Modifier, yolGoster: Boolean, onDokun: (Oge) -> Unit, onUzun: (Oge) -> Unit) {
    val renk = MaterialTheme.colorScheme
    val secili = DosyaDurum.secili.containsKey(o.yol)
    val zemin by animateColorAsState(if (secili) renk.primaryContainer else Color.Transparent, label = "satirZemin")
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(zemin)
            .combinedClickable(onClick = { onDokun(o) }, onLongClick = { onUzun(o) })
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OgeSimgesi(o, Modifier.size(46.dp), RoundedCornerShape(13.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(o.ad, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(altYazi(o, yolGoster), style = MaterialTheme.typography.bodySmall, color = renk.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (DosyaTercih.favoriMi(o.yol)) Icon(Icons.Filled.Star, "Sık kullanılan", tint = HrnPalet.Favori, modifier = Modifier.padding(start = 6.dp).size(18.dp))
        if (DosyaDurum.secimVar) {
            Spacer(Modifier.width(8.dp))
            Icon(if (secili) Icons.Filled.CheckCircle else Icons.Outlined.RadioButtonUnchecked, null, tint = if (secili) renk.primary else renk.outline)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun OgeKutusu(o: Oge, modifier: Modifier, onDokun: (Oge) -> Unit, onUzun: (Oge) -> Unit) {
    val renk = MaterialTheme.colorScheme
    val secili = DosyaDurum.secili.containsKey(o.yol)
    val zemin by animateColorAsState(if (secili) renk.primaryContainer else renk.surfaceContainer, label = "kutuZemin")
    Column(
        modifier.clip(RoundedCornerShape(18.dp)).background(zemin)
            .combinedClickable(onClick = { onDokun(o) }, onLongClick = { onUzun(o) }).padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box {
            val medya = KucukResimler.destekler(o.tur) && o.tur != DosyaTuru.APK
            if (medya) OgeSimgesi(o, Modifier.fillMaxWidth().aspectRatio(1f), RoundedCornerShape(12.dp), buyuk = true)
            else Box(Modifier.fillMaxWidth().aspectRatio(1f), contentAlignment = Alignment.Center) { OgeSimgesi(o, Modifier.fillMaxSize(0.62f), RoundedCornerShape(18.dp)) }
            SecimIsareti(secili, Modifier.align(Alignment.TopEnd).padding(4.dp))
            if (DosyaTercih.favoriMi(o.yol)) Icon(Icons.Filled.Star, null, tint = HrnPalet.Favori, modifier = Modifier.align(Alignment.TopStart).padding(4.dp).size(16.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text(o.ad, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, minLines = 2)
    }
}

@Composable
private fun altYazi(o: Oge, yolGoster: Boolean): String {
    val ek = if (yolGoster) "  ·  " + (o.dosya.parentFile?.absolutePath?.removePrefix(Depo.kok.absolutePath)?.ifEmpty { "/" } ?: "") else ""
    if (!o.klasor) return tarihYazi(o.tarih) + "  ·  " + boyutYazi(o.boyut) + ek
    if (o.tur == DosyaTuru.DEFTER || o.tur == DosyaTuru.TASARIM) return o.tur.etiket + "  ·  " + tarihYazi(o.tarih) + ek
    // klasördeki öğe sayısı yalnız görünen satırlar için, arka planda sayılır
    val sayi by produceState<Int?>(null, o.yol, Isler.surum) { value = withContext(Dispatchers.IO) { File(o.yol).list()?.size } }
    return (sayi?.let { "$it öğe  ·  " } ?: "") + tarihYazi(o.tarih) + ek
}

@Composable
fun BosDurum(ikon: ImageVector, yazi: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = 64.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(88.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh), contentAlignment = Alignment.Center) {
            Icon(ikon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(40.dp))
        }
        Spacer(Modifier.height(14.dp))
        Text(yazi, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
    }
}

// =====================================================================
// Arama ve kategori
// =====================================================================

@Composable
private fun AramaSonuclari(sorgu: String, onDokun: (Oge) -> Unit, onUzun: (Oge) -> Unit) {
    val sonuclar = remember { mutableStateListOf<Oge>() }
    var suruyor by remember { mutableStateOf(false) }
    val gizli = DosyaTercih.gizliGoster
    LaunchedEffect(sorgu, gizli, Isler.surum) {
        sonuclar.clear()
        delay(280)
        suruyor = true
        try { Depo.ara(sorgu, gizli).collect { sonuclar.addAll(it) } } finally { suruyor = false }
    }
    SideEffect { DosyaDurum.gorunen = sonuclar.toList() }
    val durum = remember { LazyGridState() }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (suruyor) "Aranıyor…  ${sonuclar.size} sonuç" else "${sonuclar.size} sonuç",
                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        AnimatedVisibility(suruyor) { LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) }
        if (!suruyor && sonuclar.isEmpty()) BosDurum(Icons.Filled.SearchOff, "\"$sorgu\" bulunamadı")
        else OgeIzgarasi(sonuclar, false, durum, yolGoster = true, onDokun, onUzun)
    }
}

@Composable
private fun KategoriListesi(k: Kategori, onDokun: (Oge) -> Unit, onUzun: (Oge) -> Unit) {
    val ctx = LocalContext.current
    var liste by remember(k) { mutableStateOf<List<Oge>?>(null) }
    var izgara by remember(k) { mutableStateOf(k.izgara) }
    LaunchedEffect(k, Isler.surum, DosyaTercih.favoriler) { liste = withContext(Dispatchers.IO) { Depo.kategori(ctx, k) } }
    val l = liste
    SideEffect { if (l != null) DosyaDurum.gorunen = l }
    val durum = remember(k) { DosyaDurum.kaydirmaAl("k:" + k.name) }
    DisposableEffect(k) { onDispose { DosyaDurum.kaydirmaKaydet("k:" + k.name, durum) } }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { DosyaDurum.secili.clear(); DosyaDurum.kategori = null }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri") }
            Box(Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(k.renk.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
                Icon(k.ikon, null, tint = k.renk, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(k.etiket, style = MaterialTheme.typography.titleLarge)
                if (l != null) Text("${l.size} öğe · ${boyutYazi(l.sumOf { it.boyut })}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = { izgara = !izgara }) { Icon(if (izgara) Icons.AutoMirrored.Filled.ViewList else Icons.Filled.GridView, "Görünüm") }
        }
        when {
            l == null -> LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 16.dp))
            l.isEmpty() -> BosDurum(if (k == Kategori.FAVORI) Icons.Outlined.StarOutline else k.ikon, if (k == Kategori.FAVORI) "Uzun basıp ★ ile sık kullanılanlara ekleyebilirsin" else "Burada dosya yok")
            else -> OgeIzgarasi(l, izgara, durum, yolGoster = !izgara, onDokun, onUzun)
        }
    }
}

// =====================================================================
// Alt eylem çubuğu
// =====================================================================

@Composable
private fun EylemCubugu(
    onKopyala: () -> Unit, onTasi: () -> Unit, onAdDegistir: () -> Unit, onSil: () -> Unit,
    onPaylas: () -> Unit, onFavori: () -> Unit, onSikistir: () -> Unit, onAyrinti: () -> Unit,
) {
    val d = DosyaDurum
    val tek = d.secili.size == 1
    val hepsiFavori = d.secili.isNotEmpty() && d.secili.keys.all { DosyaTercih.favoriMi(it) }
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 3.dp, shadowElevation = 12.dp, shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth().navigationBarsPadding().padding(vertical = 6.dp)) {
            val genis = maxWidth > 680.dp
            val icerik: @Composable RowScope.() -> Unit = {
                EylemDugmesi(Icons.Filled.ContentCopy, "Kopyala", genis, onClick = onKopyala)
                EylemDugmesi(Icons.AutoMirrored.Filled.DriveFileMove, "Taşı", genis, onClick = onTasi)
                EylemDugmesi(Icons.Filled.DriveFileRenameOutline, "Yeniden adlandır", genis, enabled = tek, onClick = onAdDegistir)
                EylemDugmesi(Icons.Filled.DeleteOutline, "Sil", genis, onClick = onSil)
                EylemDugmesi(Icons.Filled.Share, "Paylaş", genis, onClick = onPaylas)
                EylemDugmesi(if (hepsiFavori) Icons.Outlined.StarOutline else Icons.Filled.Star, if (hepsiFavori) "Sık kul. çıkar" else "Sık kullanılan", genis, onClick = onFavori)
                EylemDugmesi(Icons.Filled.FolderZip, "Sıkıştır", genis, onClick = onSikistir)
                EylemDugmesi(Icons.Filled.Info, "Ayrıntılar", genis, onClick = onAyrinti)
            }
            if (genis) Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), content = icerik)
            else Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp), content = icerik)
        }
    }
}

@Composable
private fun RowScope.EylemDugmesi(ikon: ImageVector, yazi: String, genis: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    val renk = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
    Column(
        (if (genis) Modifier.weight(1f) else Modifier.width(84.dp)).clip(RoundedCornerShape(14.dp)).clickable(enabled = enabled, onClick = onClick).padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(ikon, yazi, tint = renk)
        Spacer(Modifier.height(4.dp))
        Text(yazi, style = MaterialTheme.typography.labelSmall, color = renk, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 11.sp)
    }
}
