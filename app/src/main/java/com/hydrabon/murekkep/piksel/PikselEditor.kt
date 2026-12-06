package com.hydrabon.murekkep.piksel

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import com.hydrabon.murekkep.ColorPickerDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

/*
 * Pixel+ editörü (tam ekran): üst çubuk, sol araç sütunu, tuval (PikselView), sağ panel
 * (Katmanlar / Animasyon / Ders / Rehber / Referans), altta palet şeridi ve kare şeridi.
 * Proje 2 sn hareketsizlikte ve çıkışta kendiliğinden kaydedilir.
 */

/** Editör açılırken yapılacak iş (Pixel+ girişinden): ders paneli, fotoğraf akışı. */
object PikselAcilis {
    var ders: String? = null
    var foto: Boolean = false
}

private enum class Sekme(val ad: String) { KATMAN("Katman"), ANIM("Animasyon"), DERS("Ders"), REHBER("Rehber"), REFERANS("Referans") }

@Composable
fun PikselEditorEkrani(dosya: File, onKapat: () -> Unit) {
    val ilk by produceState<Result<PikselProje>?>(null, dosya) { value = withContext(Dispatchers.IO) { runCatching { PikselDepo.ac(dosya) } } }
    val sonuc = ilk
    when {
        sonuc == null -> Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        sonuc.isFailure -> {
            LaunchedEffect(Unit) {
                com.hydrabon.murekkep.AppState.error = "\"${PikselDepo.gorunenAd(dosya)}\" açılamadı: ${sonuc.exceptionOrNull()?.message ?: "dosya bozuk"}."
                onKapat()
            }
        }
        else -> {
            val d = remember { PikselDurum(sonuc.getOrThrow(), dosya) }
            Editor(d, onKapat)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Editor(d: PikselDurum, onKapat: () -> Unit) {
    val ctx = LocalContext.current
    val renk = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val snack = remember { SnackbarHostState() }
    val surum = d.surum // tüm ekran proje değişiminde yenilenir
    val p = d.proje
    val gorev = p.gorev
    val rehberId = gorev?.removePrefix("rehber:")?.takeIf { gorev.startsWith("rehber:") }
    var dersId by remember { mutableStateOf(PikselAcilis.ders.also { PikselAcilis.ders = null } ?: gorev?.removePrefix("ders:")?.takeIf { gorev.startsWith("ders:") }) }
    var sekme by remember { mutableStateOf(if (rehberId != null) Sekme.REHBER else if (dersId != null) Sekme.DERS else Sekme.KATMAN) }
    var fotoAc by remember { mutableStateOf(PikselAcilis.foto.also { PikselAcilis.foto = false }) }
    var fotoKaynak by remember { mutableStateOf<Bitmap?>(null) }
    var gonderAc by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var adDegistir by remember { mutableStateOf(false) }
    var renkSec by remember { mutableStateOf<Int?>(null) } // düzenlenecek palet kutusu (-1 = yeni)
    var aktarGiris by remember { mutableStateOf<(() -> Unit)?>(null) }

    // yeni mesaj eskisini kapatır (art arda işlemlerde mesajlar sıraya girip dakikalarca birikmesin)
    fun mesaj(m: String) { scope.launch { snack.currentSnackbarData?.dismiss(); snack.showSnackbar(m, withDismissAction = true) } }
    LaunchedEffect(d.mesaj) { d.mesaj?.let { mesaj(it); d.mesaj = null } }

    fun kaydet() {
        if (!d.degisti) return
        d.degisti = false
        PikselDepo.kaydetSirayla(d.proje.kaydetMetin(), d.dosya) { e -> if (e != null) scope.launch(Dispatchers.Main) { mesaj("Kaydedilemedi: ${e.message}") } }
    }
    LaunchedEffect(surum) { if (d.degisti) { delay(2000); kaydet() } }
    DisposableEffect(Unit) { onDispose { if (d.degisti) { d.degisti = false; PikselDepo.kaydetSirayla(d.proje.kaydetMetin(), d.dosya) } } }
    // uygulama arka plana geçince (ekran kapanır, başka uygulamaya geçilir) 2 sn beklemeden kaydet: sistem uygulamayı kapatırsa iş kaybolmasın
    val yasam = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(yasam) {
        val g = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_STOP) kaydet() }
        yasam.lifecycle.addObserver(g)
        onDispose { yasam.lifecycle.removeObserver(g) }
    }
    val kapat = { d.oynuyor = false; onKapat() }
    BackHandler { kapat() }

    // oynatma
    LaunchedEffect(d.oynuyor) {
        while (d.oynuyor) {
            val k = d.proje.aktifKare
            delay(d.proje.kareler.getOrNull(k)?.sureMs?.toLong() ?: 120)
            val e = d.proje.etiketBul(k)
            val sonraki = when {
                e != null && k + 1 > e.son -> if (e.dongu) e.ilk else { d.oynuyor = false; k }
                e == null && k + 1 >= d.proje.kareler.size -> 0
                else -> k + 1
            }
            d.proje.aktifKare = sonraki.coerceIn(0, d.proje.kareler.size - 1)
            d.yenile()
        }
    }

    // dosya seçiciler
    val referansSec = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { u: Uri? ->
        if (u != null) scope.launch {
            val b = withContext(Dispatchers.IO) { runCatching { resimOku(ctx, u, 1600) }.getOrNull() }
            if (b == null) mesaj("Resim açılamadı.") else { d.referans = b; sekme = Sekme.REFERANS; PikselDepo.panelAcik = true }
        }
    }
    val hexKaydet = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { u: Uri? ->
        if (u != null) runCatching { ctx.contentResolver.openOutputStream(u)!!.use { it.write(HexPalet.yaz(d.proje.palet).toByteArray()) } }
            .onSuccess { mesaj("Palet kaydedildi") }.onFailure { mesaj("Palet kaydedilemedi") }
    }
    val hexYukle = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u: Uri? ->
        if (u != null) runCatching { ctx.contentResolver.openInputStream(u)!!.use { it.readBytes().toString(Charsets.UTF_8) } }
            .onSuccess { t -> val l = HexPalet.oku(t); if (l.size <= 1) mesaj("Dosyada renk bulunamadı") else d.islem { palet.clear(); palet += l } }
            .onFailure { mesaj("Palet okunamadı") }
    }

    Scaffold(containerColor = renk.background, snackbarHost = { SnackbarHost(snack) }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            // ---------------------------------------------------------------- üst çubuk
            Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = kapat) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri") }
                Column(Modifier.weight(1f).clickable { adDegistir = true }.padding(horizontal = 6.dp)) {
                    Text(p.ad, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${p.w}x${p.h} · ${p.katmanlar.size} katman · ${p.kareler.size} kare · ${p.tur}", style = MaterialTheme.typography.labelSmall, color = renk.onSurfaceVariant, maxLines = 1)
                }
                IconButton(onClick = { d.geriAl() }, enabled = d.gecmis.geriAlinabilir) { Icon(Icons.AutoMirrored.Filled.Undo, "Geri al") }
                IconButton(onClick = { d.yinele() }, enabled = d.gecmis.yinelenebilir) { Icon(Icons.AutoMirrored.Filled.Redo, "Yinele") }
                FilledTonalIconButton(onClick = { d.oynuyor = !d.oynuyor }) { Icon(if (d.oynuyor) Icons.Filled.Stop else Icons.Filled.PlayArrow, if (d.oynuyor) "Durdur" else "Oynat") }
                Spacer(Modifier.width(6.dp))
                Button(onClick = { gonderAc = true }, shape = RoundedCornerShape(14.dp)) { Icon(Icons.Filled.SportsEsports, null); Spacer(Modifier.width(6.dp)); Text("Oyuna gönder") }
                IconButton(onClick = { PikselDepo.panelAcik = !PikselDepo.panelAcik }) { Icon(Icons.Filled.ViewSidebar, if (PikselDepo.panelAcik) "Paneli kapat" else "Paneli aç", tint = if (PikselDepo.panelAcik) renk.primary else renk.onSurfaceVariant) }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "Menü") }
                    DropdownMenu(menu, { menu = false }, shape = RoundedCornerShape(16.dp)) {
                        DropdownMenuItem({ Text("Fotoğraftan piksel") }, { menu = false; fotoKaynak = null; fotoAc = true }, leadingIcon = { Icon(Icons.Filled.PhotoCamera, null) })
                        DropdownMenuItem({ Text("Referans resmi") }, { menu = false; referansSec.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, leadingIcon = { Icon(Icons.Filled.Image, null) })
                        HorizontalDivider()
                        DropdownMenuItem({ Text("Kareyi paylaş (4x)") }, { menu = false; kareyiPaylas(ctx, d, 4) }, leadingIcon = { Icon(Icons.Filled.Share, null) })
                        DropdownMenuItem({ Text("Kareyi paylaş (8x)") }, { menu = false; kareyiPaylas(ctx, d, 8) }, leadingIcon = { Icon(Icons.Filled.Share, null) })
                        HorizontalDivider()
                        DropdownMenuItem({ Text("Paleti .hex kaydet") }, { menu = false; hexKaydet.launch(Cikti.dosyaAdi(p.ad) + ".hex") }, leadingIcon = { Icon(Icons.Filled.Save, null) })
                        DropdownMenuItem({ Text("Palet yükle (.hex)") }, { menu = false; hexYukle.launch(arrayOf("text/*", "application/octet-stream")) }, leadingIcon = { Icon(Icons.Filled.FileOpen, null) })
                        DropdownMenuItem({ Text("Paleti Oyun paleti yap") }, {
                            menu = false
                            scope.launch(Dispatchers.IO) { runCatching { PikselDepo.oyunPaletiKaydet(d.proje.palet) } }
                            mesaj("Oyun paleti güncellendi; yeni tuvaller bununla açılır.")
                        }, leadingIcon = { Icon(Icons.Filled.Palette, null) })
                        DropdownMenuItem({ Text("Oyun paletini yükle") }, {
                            menu = false
                            scope.launch { val l = withContext(Dispatchers.IO) { PikselDepo.oyunPaleti() }; d.islem { palet.clear(); palet += SAYDAM; palet += l } }
                        }, leadingIcon = { Icon(Icons.Filled.Palette, null) })
                        HorizontalDivider()
                        DropdownMenuItem({ Text("Ders paneli") }, { menu = false; sekme = Sekme.DERS; PikselDepo.panelAcik = true }, leadingIcon = { Icon(Icons.Filled.School, null) })
                        DropdownMenuItem({ Text("Şimdi kaydet") }, { menu = false; d.degisti = true; kaydet(); mesaj("Kaydedildi") }, leadingIcon = { Icon(Icons.Filled.Done, null) })
                    }
                }
            }
            // ---------------------------------------------------------------- orta
            Row(Modifier.weight(1f).fillMaxWidth()) {
                AracSutunu(d)
                // Tuval kendi alanına kırpılır: AndroidView, View.draw ile sınır dışına da çizer; kırpılmazsa büyütüp
                // kaydırınca soldaki araç sütununun ve üst çubuğun üstüne çıkıp onları örtüyordu (2.2.3).
                Box(Modifier.weight(1f).fillMaxHeight().clipToBounds()) {
                    AndroidView(
                        factory = { PikselView(it, d) { PikselDepo.parmakCizer } },
                        // update, içinde okunan durumlardan biri değişince yeniden çalışır: hepsi okunur, tuval yeniden çizilir
                        update = { v ->
                            listOf(d.surum, d.izgara, d.onion, d.onionKare, d.ayna, d.secim, d.isaretler, d.arac, d.referansUstte, d.referansOpaklik, d.referans, d.sigdir, d.oynuyor)
                            v.invalidate()
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                    if (d.arac == PArac.SECIM && d.secim != null) SecimCubugu(d, Modifier.align(Alignment.TopCenter).padding(top = 8.dp))
                }
                PanelTutamagi(PikselDepo.panelAcik) { PikselDepo.panelAcik = it }
                AnimatedVisibility(
                    PikselDepo.panelAcik,
                    enter = expandHorizontally(expandFrom = Alignment.Start) + fadeIn(),
                    exit = shrinkHorizontally(shrinkTowards = Alignment.Start) + fadeOut(),
                ) {
                    Column(Modifier.width(384.dp).fillMaxHeight().background(renk.surfaceContainerLow)) {
                        val sekmeler = buildList {
                            add(Sekme.KATMAN); add(Sekme.ANIM)
                            if (rehberId != null) add(Sekme.REHBER) else add(Sekme.DERS)
                            add(Sekme.REFERANS)
                        }
                        if (sekme !in sekmeler) sekme = sekmeler[0]
                        PrimaryTabRow(sekmeler.indexOf(sekme), containerColor = renk.surfaceContainerLow) {
                            sekmeler.forEach { s -> Tab(s == sekme, { sekme = s }, text = { Text(s.ad, maxLines = 1, style = MaterialTheme.typography.labelMedium, softWrap = false) }) }
                        }
                        Box(Modifier.weight(1f)) {
                            when (sekme) {
                                Sekme.KATMAN -> KatmanPaneli(d)
                                Sekme.ANIM -> AnimasyonPaneli(d)
                                Sekme.DERS -> DersPaneli(d, dersId, onDersSec = { dersId = it }, onAktarGiris = { aktarGiris = it }, onMesaj = ::mesaj)
                                Sekme.REHBER -> RehberPaneli(
                                    d, rehberId!!, onReferans = { referansSec.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                    onPiksele = { fotoKaynak = d.referans; fotoAc = true }, onAktarGiris = { aktarGiris = it }, onMesaj = ::mesaj,
                                )
                                Sekme.REFERANS -> ReferansPaneli(
                                    d, onSec = { referansSec.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                    onPiksele = { fotoKaynak = d.referans; fotoAc = true },
                                )
                            }
                        }
                    }
                }
            }
            // ---------------------------------------------------------------- palet ve kareler
            PaletSeridi(d, onDuzenle = { renkSec = it })
            KareSeridi(d)
        }
    }

    if (adDegistir) MetinDiyalogu("Adı değiştir", p.ad, onKapat = { adDegistir = false }) { yeni ->
        adDegistir = false
        if (yeni.isNotBlank() && yeni != p.ad) {
            d.islem { ad = yeni.trim() }
            val hedef = PikselDepo.yeniDosya(yeni, d.dosya.parentFile ?: PikselDepo.kok)
            val eski = d.dosya
            d.dosya = hedef; d.degisti = false
            rehberId?.let { PikselDepo.rehberDosyasiSec(it, hedef) }
            PikselDepo.kaydetSirayla(d.proje.kaydetMetin(), hedef) { e -> if (e == null && hedef != eski) { eski.delete(); File(eski.parentFile, "." + eski.name + ".yedek").delete() } }
        }
    }
    renkSec?.let { i ->
        val ilk = if (i >= 1) p.palet.getOrElse(i) { d.renk } else d.renk.takeIf { it != SAYDAM } ?: 0xFF3B5BDB.toInt()
        ColorPickerDialog(ilk, onDismiss = { renkSec = null }) { c ->
            renkSec = null
            val opak = c or (0xFF shl 24)
            if (i >= 1) d.islem { if (i < palet.size) palet[i] = opak } else d.islem { if (opak !in palet) palet += opak }
            d.renk = opak
        }
    }
    if (gonderAc) OyunaGonderDiyalogu(d, onKapat = { gonderAc = false }, onAktarGiris = { aktarGiris = it }, onMesaj = ::mesaj)
    aktarGiris?.let { devam -> AktarGirisDiyalogu(onKapat = { aktarGiris = null }) { aktarGiris = null; devam() } }
    if (fotoAc) FotoPikselDiyalogu(
        kaynak = fotoKaynak, tuvalW = p.w, tuvalH = p.h, mevcutPalet = p.palet,
        onKapat = { fotoAc = false; fotoKaynak = null },
    ) { s, iz ->
        fotoAc = false; fotoKaynak = null
        runCatching { d.islem { FotoPiksel.projeyeEkle(this, s, iz) } }
            .onSuccess { sekme = Sekme.KATMAN; mesaj(if (iz) "İz katmanı eklendi; üstündeki \"Çizim\" katmanına çiz." else "Fotoğraf yeni katmana kondu.") }
            .onFailure { mesaj(it.message ?: "Eklenemedi") }
    }
}

// =====================================================================
// Sağ panel tutamağı
// =====================================================================

/**
 * Tuval ile sağ panel arasındaki ince şerit: dokununca panel içeri girer / çıkar; sağa kaydırınca kapanır,
 * sola kaydırınca açılır. Panel kapalıyken de ekranın sağ kenarında durur, böylece panel hep geri açılabilir.
 */
@Composable
private fun PanelTutamagi(acik: Boolean, onDegis: (Boolean) -> Unit) {
    val renk = MaterialTheme.colorScheme
    val esik = with(LocalDensity.current) { 24.dp.toPx() }
    val guncelAcik by rememberUpdatedState(acik)
    Box(
        Modifier.width(24.dp).fillMaxHeight().background(renk.surfaceContainerLow)
            .pointerInput(Unit) {
                var toplam = 0f
                detectHorizontalDragGestures(
                    onDragStart = { toplam = 0f },
                    onHorizontalDrag = { ch, m -> ch.consume(); toplam += m },
                    onDragEnd = { if (toplam > esik && guncelAcik) onDegis(false) else if (toplam < -esik && !guncelAcik) onDegis(true) },
                )
            }
            .clickable { onDegis(!acik) },
        contentAlignment = Alignment.Center,
    ) {
        // Panel kapalıyken şerit ekranın sağ kenarında: sistemin "geri" kaydırması tutamağı yemesin (emülatörde
        // sağ kenardan kaydırınca editörden çıkıyordu). Sistem dışlamayı kenar başına ~200dp ile sınırlar: yalnız tutamak.
        Box(
            Modifier.size(24.dp, 120.dp).systemGestureExclusion(),
            contentAlignment = Alignment.Center,
        ) {
          Box(
            Modifier.size(20.dp, 72.dp).clip(RoundedCornerShape(10.dp)).background(renk.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
                if (acik) Icons.Filled.ChevronRight else Icons.Filled.ChevronLeft,
                if (acik) "Paneli içeri al" else "Paneli aç", tint = renk.onSurfaceVariant, modifier = Modifier.size(20.dp),
            )
          }
        }
    }
}

// =====================================================================
// Sol araç sütunu
// =====================================================================

@Composable
private fun AracSutunu(d: PikselDurum) {
    val renk = MaterialTheme.colorScheme
    Column(
        Modifier.width(64.dp).fillMaxHeight().background(renk.surfaceContainerLow).verticalScroll(rememberScrollState()).padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val araclar = listOf(
            PArac.KALEM to Icons.Filled.Edit, PArac.SILGI to Icons.Filled.AutoFixNormal, PArac.KOVA to Icons.Filled.FormatColorFill,
            PArac.DAMLALIK to Icons.Filled.Colorize, PArac.CIZGI to Icons.Filled.HorizontalRule, PArac.DIKDORTGEN to Icons.Filled.CropSquare,
            PArac.ELIPS to Icons.Filled.RadioButtonUnchecked, PArac.SECIM to Icons.Filled.HighlightAlt, PArac.PIVOT to Icons.Filled.CenterFocusStrong,
        )
        for ((a, ikon) in araclar) AracDugmesi(ikon, a.ad, d.arac == a) { d.arac = a; if (a != PArac.SECIM) d.secim = null }
        HorizontalDivider(Modifier.padding(vertical = 6.dp, horizontal = 10.dp))
        // araca göre seçenekler
        when (d.arac) {
            PArac.KALEM, PArac.SILGI, PArac.CIZGI -> for (k in 1..3) KalinlikDugmesi(k, d.kalinlik == k) { d.kalinlik = k }
            PArac.DIKDORTGEN, PArac.ELIPS -> AracDugmesi(if (d.dolu) Icons.Filled.Square else Icons.Filled.CheckBoxOutlineBlank, if (d.dolu) "Dolu" else "Boş", d.dolu) { d.dolu = !d.dolu }
            PArac.KOVA -> AracDugmesi(if (d.kovaBitisik) Icons.Filled.FormatColorFill else Icons.Filled.SelectAll, if (d.kovaBitisik) "Bitişik" else "Tüm renk", !d.kovaBitisik) { d.kovaBitisik = !d.kovaBitisik }
            PArac.PIVOT -> AracDugmesi(Icons.Filled.Filter1, if (d.pivotKareBasi) "Bu kare" else "Animasyon", d.pivotKareBasi) { d.pivotKareBasi = !d.pivotKareBasi }
            else -> {}
        }
        HorizontalDivider(Modifier.padding(vertical = 6.dp, horizontal = 10.dp))
        AracDugmesi(Icons.Filled.Flip, "Ayna", d.ayna) { d.ayna = !d.ayna }
        AracDugmesi(Icons.Filled.Grid4x4, "Izgara", d.izgara) { d.izgara = !d.izgara }
        AracDugmesi(Icons.Filled.Layers, "Onion", d.onion) { d.onion = !d.onion }
        AracDugmesi(Icons.Filled.TouchApp, "Parmak", PikselDepo.parmakCizer) { PikselDepo.parmakCizer = !PikselDepo.parmakCizer }
        AracDugmesi(Icons.Filled.FitScreen, "Sığdır", false) { d.sigdir++ ; d.yenile() }
    }
}

@Composable
private fun AracDugmesi(ikon: ImageVector, ad: String, secili: Boolean, onClick: () -> Unit) {
    val renk = MaterialTheme.colorScheme
    Column(
        Modifier.padding(vertical = 2.dp).width(56.dp).clip(RoundedCornerShape(14.dp))
            .background(if (secili) renk.primary.copy(alpha = 0.16f) else Color.Transparent).clickable(onClick = onClick).padding(vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(ikon, ad, tint = if (secili) renk.primary else renk.onSurfaceVariant, modifier = Modifier.size(22.dp))
        Text(ad, style = MaterialTheme.typography.labelSmall, color = if (secili) renk.primary else renk.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Clip)
    }
}

@Composable
private fun KalinlikDugmesi(k: Int, secili: Boolean, onClick: () -> Unit) {
    val renk = MaterialTheme.colorScheme
    Box(
        Modifier.padding(2.dp).size(44.dp, 34.dp).clip(RoundedCornerShape(10.dp))
            .background(if (secili) renk.primary.copy(alpha = 0.16f) else Color.Transparent).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size((4 * k).dp).background(if (secili) renk.primary else renk.onSurfaceVariant))
            Text(" ${k}px", style = MaterialTheme.typography.labelSmall, color = if (secili) renk.primary else renk.onSurfaceVariant)
        }
    }
}

@Composable
private fun SecimCubugu(d: PikselDurum, modifier: Modifier) {
    val renk = MaterialTheme.colorScheme
    Row(modifier.clip(RoundedCornerShape(16.dp)).background(renk.surfaceContainerHighest).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        fun hucreIslem(blok: (IntArray) -> Unit) {
            if (d.aktifKatmanKilitli) { d.mesaj = "Bu katmana çizilmez."; return }
            d.islem { blok(hucreYazilabilir()) }
        }
        TextButton(onClick = { hucreIslem { SecimIslem.cevir(it, d.proje.w, d.proje.h, d.secim, yatay = true) } }) { Icon(Icons.Filled.SwapHoriz, null); Text(" Yatay çevir") }
        TextButton(onClick = { hucreIslem { SecimIslem.cevir(it, d.proje.w, d.proje.h, d.secim, yatay = false) } }) { Icon(Icons.Filled.SwapVert, null); Text(" Dikey çevir") }
        TextButton(onClick = { d.secim?.let { s -> hucreIslem { SecimIslem.temizle(it, d.proje.w, d.proje.h, s) } } }) { Icon(Icons.Filled.Delete, null); Text(" Sil") }
        IconButton(onClick = { d.secim = null; d.yenile() }) { Icon(Icons.Filled.Close, "Seçimi kaldır") }
    }
    Text("Seçimin içinden sürükleyerek taşı", style = MaterialTheme.typography.labelSmall, color = renk.onSurfaceVariant)
}

// =====================================================================
// Palet şeridi
// =====================================================================

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PaletSeridi(d: PikselDurum, onDuzenle: (Int) -> Unit) {
    val renk = MaterialTheme.colorScheme
    d.surum
    val p = d.proje
    var menuKutu by remember { mutableStateOf(-1) }
    Row(
        Modifier.fillMaxWidth().background(renk.surfaceContainer).padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // seçili renk
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            RenkKutusu(d.renk, secili = true, boyut = 40)
            if (d.renk != SAYDAM && d.renk !in p.palet) TextButton(onClick = { d.islem { palet += d.renk } }, contentPadding = PaddingValues(0.dp)) { Text("+ ekle", style = MaterialTheme.typography.labelSmall) }
        }
        Spacer(Modifier.width(8.dp))
        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
            p.palet.forEachIndexed { i, c ->
                Box {
                    RenkKutusu(
                        c, secili = c == d.renk, boyut = 32,
                        modifier = Modifier.padding(2.dp).combinedClickable(onClick = { d.renk = c }, onLongClick = { if (i > 0) menuKutu = i }),
                    )
                    DropdownMenu(menuKutu == i, { menuKutu = -1 }) {
                        DropdownMenuItem({ Text("Rengi düzenle") }, { menuKutu = -1; onDuzenle(i) })
                        if (i > 1) DropdownMenuItem({ Text("Sola taşı") }, { menuKutu = -1; d.islem { palet.add(i - 1, palet.removeAt(i)) } })
                        if (i < p.palet.size - 1) DropdownMenuItem({ Text("Sağa taşı") }, { menuKutu = -1; d.islem { palet.add(i + 1, palet.removeAt(i)) } })
                        DropdownMenuItem({ Text("Sil") }, { menuKutu = -1; d.islem { palet.removeAt(i) } })
                    }
                }
            }
            IconButton(onClick = { onDuzenle(-1) }) { Icon(Icons.Filled.Add, "Renk ekle") }
        }
        Text("${p.palet.size - 1} renk", style = MaterialTheme.typography.labelSmall, color = renk.onSurfaceVariant)
    }
}

// =====================================================================
// Kare şeridi (animasyon)
// =====================================================================

private val kareOnbellek = object : LinkedHashMap<String, androidx.compose.ui.graphics.ImageBitmap>(64, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, androidx.compose.ui.graphics.ImageBitmap>?) = size > 300
}

/**
 * Kare şeridi küçük resmi. Önbellek anahtarı hücre dizilerinin kimliği: çizim, etkin karenin hücresini yerinde
 * değiştirdiği için etkin karede [ek] (ekran sürümü) da anahtara girer; yoksa yarım çizgi önbellekte kalırdı.
 * Kare bir önceki çizimden kalan sıra numarasıyla istenirse (silinmişse) null döner, çökmez.
 */
private fun kareResmi(p: PikselProje, i: Int, ek: Int): androidx.compose.ui.graphics.ImageBitmap? {
    val k = p.kareler.getOrNull(i) ?: return null
    if (k.hucreler.size != p.katmanlar.size) return null
    val anahtar = buildString {
        append(p.w).append('x').append(p.h).append('#').append(ek)
        k.hucreler.forEachIndexed { li, c -> val l = p.katmanlar[li]; append(':').append(System.identityHashCode(c)).append(l.gorunur).append(l.opaklik).append(l.iz) }
    }
    return kareOnbellek.getOrPut(anahtar) { pikselBitmap(p.birlesik(i), p.w, p.h) }
}

@Composable
private fun KareSeridi(d: PikselDurum) {
    val renk = MaterialTheme.colorScheme
    d.surum
    val p = d.proje
    val liste = rememberLazyListState()
    val yogunluk = LocalDensity.current
    val ogeGen = with(yogunluk) { 70.dp.toPx() }
    var surukle by remember { mutableStateOf(-1) }
    var kayma by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(p.aktifKare) { if (!d.oynuyor) runCatching { liste.animateScrollToItem(p.aktifKare.coerceAtMost(p.kareler.size - 1)) } }
    Row(Modifier.fillMaxWidth().height(96.dp).background(renk.surfaceContainerLow).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column {
            IconButton(onClick = { runCatching { d.islem { aktifKare = kareEkle(aktifKare + 1) } } }) { Icon(Icons.Filled.AddBox, "Kare ekle") }
            IconButton(onClick = { runCatching { d.islem { aktifKare = kareKopyala(aktifKare) } } }) { Icon(Icons.Filled.ContentCopy, "Kareyi kopyala") }
        }
        LazyRow(Modifier.weight(1f), state = liste, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            // d.surum burada okunur: liste içeriği her proje değişiminde yeniden kurulsun (okunmazsa yeni kareler şeritte görünmüyordu).
            // Listenin kopyası verilir: kare silinince bir sonraki çizime kadar eski sıra numaraları geçersiz olmasın.
            d.surum
            itemsIndexed(p.kareler.toList(), key = { i, k -> System.identityHashCode(k).toString() + ":" + i }) { i, kare ->
                val img = remember(d.surum, i) { kareResmi(p, i, if (i == p.aktifKare) d.surum else 0) }
                val e = p.etiketBul(i)
                val secili = i == p.aktifKare
                Column(
                    Modifier.width(64.dp)
                        .zIndex(if (surukle == i) 1f else 0f)
                        .offset { androidx.compose.ui.unit.IntOffset(if (surukle == i) kayma.roundToInt() else 0, 0) }
                        .pointerInput(i, p.kareler.size) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { surukle = i; kayma = 0f },
                                onDrag = { ch, m -> ch.consume(); kayma += m.x },
                                onDragEnd = {
                                    val hedef = (i + (kayma / ogeGen).roundToInt()).coerceIn(0, p.kareler.size - 1)
                                    surukle = -1; kayma = 0f
                                    if (hedef != i) d.islem { kareTasi(i, hedef) }
                                },
                                onDragCancel = { surukle = -1; kayma = 0f },
                            )
                        }
                        .clickable { if (i in p.kareler.indices) { d.oynuyor = false; p.aktifKare = i; d.yenile() } },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Canvas(
                        Modifier.size(56.dp).clip(RoundedCornerShape(8.dp))
                            .border(if (secili) 3.dp else 1.dp, if (secili) renk.primary else renk.outlineVariant, RoundedCornerShape(8.dp)),
                    ) { img?.let { pikselResim(it) } }
                    Box(Modifier.fillMaxWidth().height(4.dp).padding(horizontal = 2.dp).background(if (e != null) etiketRengi(p.etiketler.indexOf(e)) else Color.Transparent))
                    Text("${i + 1} · ${kare.sureMs}", style = MaterialTheme.typography.labelSmall, color = if (secili) renk.primary else renk.onSurfaceVariant, maxLines = 1)
                }
            }
        }
        Column {
            IconButton(onClick = { if (p.kareler.size > 1) d.islem { kareSil(aktifKare) } }, enabled = p.kareler.size > 1) { Icon(Icons.Filled.Delete, "Kareyi sil") }
            Row {
                IconButton(onClick = { if (p.aktifKare > 0) d.islem { kareTasi(aktifKare, aktifKare - 1) } }, Modifier.size(36.dp)) { Icon(Icons.Filled.ChevronLeft, "Sola taşı") }
                IconButton(onClick = { if (p.aktifKare < p.kareler.size - 1) d.islem { kareTasi(aktifKare, aktifKare + 1) } }, Modifier.size(36.dp)) { Icon(Icons.Filled.ChevronRight, "Sağa taşı") }
            }
        }
    }
}

fun etiketRengi(i: Int): Color = listOf(Color(0xFF3B5BDB), Color(0xFFFF7A59), Color(0xFF2FA56A), Color(0xFF8E5CF7), Color(0xFFE0A100), Color(0xFFF2557A), Color(0xFF14B8A6))[((i % 7) + 7) % 7]

// =====================================================================
// Katmanlar
// =====================================================================

@Composable
private fun KatmanPaneli(d: PikselDurum) {
    val renk = MaterialTheme.colorScheme
    d.surum
    val p = d.proje
    var adDegistir by remember { mutableStateOf<Katman?>(null) }
    // sürükle-bırak sıralama (tutamaktan)
    var surukle by remember { mutableStateOf<Katman?>(null) }
    var kayma by remember { mutableFloatStateOf(0f) }
    val satirPx = with(LocalDensity.current) { (KATMAN_SATIR + 6).dp.toPx() }
    // Düğmeler katmanı sıra numarasıyla değil nesnesiyle bulur: tıklama, ekran yenilenmeden önce gelirse
    // (ör. art arda iki dokunuş) eski numara yanlış katmanı silmez ya da çökertmez. Hepsi geri alınabilir (d.islem).
    fun katmanIslem(l: Katman, blok: PikselProje.(Int) -> Unit) {
        val j = d.proje.katmanlar.indexOfFirst { it === l }
        if (j >= 0) runCatching { d.islem { blok(j) } }.onFailure { d.mesaj = it.message }
    }
    val n = p.katmanlar.size
    val aktif = p.katmanlar.getOrNull(p.aktifKatman)
    Column(Modifier.fillMaxSize()) {
        // ---------------------------------------------------------------- üst: sayı, ekle, çoğalt
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("$n/$EN_FAZLA_KATMAN katman", style = MaterialTheme.typography.labelLarge)
                Text("Kare ${p.aktifKare + 1} önizlemesi", style = MaterialTheme.typography.labelSmall, color = renk.onSurfaceVariant)
            }
            FilledTonalButton(onClick = { runCatching { d.islem { aktifKatman = katmanEkle(konum = aktifKatman + 1) } } }, enabled = n < EN_FAZLA_KATMAN, contentPadding = PaddingValues(horizontal = 12.dp)) {
                Icon(Icons.Filled.Add, null); Text(" Yeni")
            }
            Spacer(Modifier.width(6.dp))
            OutlinedButton(onClick = { aktif?.let { l -> katmanIslem(l) { katmanCogalt(it) } } }, enabled = n < EN_FAZLA_KATMAN && aktif != null, contentPadding = PaddingValues(horizontal = 12.dp)) {
                Icon(Icons.Filled.ContentCopy, null, Modifier.size(18.dp)); Text(" Çoğalt")
            }
        }
        // ---------------------------------------------------------------- liste (üstteki katman en üstte)
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 8.dp)) {
            for (i in p.katmanlar.indices.reversed()) {
                val l = p.katmanlar[i]
                val secili = i == p.aktifKatman
                val surukleniyor = surukle === l
                // Önizleme çizimde değil burada (yeniden oluşturmada) üretilir. Eskiden çizim bloğu p.hucre(.., i) okuyordu:
                // katman silinince ekran yenilenmeden gelen bir çizim (ör. düğme dalgası) eski i ile dizinin dışına
                // çıkıp uygulamayı çökertiyordu; ayrıca blok değişmediği için önizleme yenilenmiyordu (çizim görünmüyordu).
                val hucre = p.hucreVarsa(p.aktifKare, i)
                val onizleme = remember(hucre, p.w, p.h, if (secili) d.surum else 0) { hucre?.let { pikselBitmap(it, p.w, p.h) } }
                Row(
                    Modifier.padding(vertical = 3.dp).fillMaxWidth().height(KATMAN_SATIR.dp)
                        .zIndex(if (surukleniyor) 1f else 0f)
                        .offset { androidx.compose.ui.unit.IntOffset(0, if (surukleniyor) kayma.roundToInt() else 0) }
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (secili) renk.primaryContainer else renk.surfaceContainer)
                        .border(if (secili) 2.dp else 0.dp, if (secili) renk.primary else Color.Transparent, RoundedCornerShape(14.dp))
                        .clickable { val j = d.proje.katmanlar.indexOfFirst { it === l }; if (j >= 0) { d.proje.aktifKatman = j; d.yenile() } }
                        .padding(start = 2.dp, end = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { katmanIslem(l) { katmanlar[it].gorunur = !katmanlar[it].gorunur } }, Modifier.size(48.dp)) {
                        Icon(
                            if (l.gorunur) Icons.Filled.Visibility else Icons.Filled.VisibilityOff, if (l.gorunur) "Gizle" else "Göster",
                            tint = if (l.gorunur) renk.onSurface else renk.onSurfaceVariant.copy(alpha = 0.6f),
                        )
                    }
                    Canvas(
                        Modifier.size(56.dp).clip(RoundedCornerShape(8.dp))
                            .border(1.dp, if (secili) renk.primary else renk.outlineVariant, RoundedCornerShape(8.dp)),
                    ) { onizleme?.let { pikselResim(it, alfa = if (l.gorunur) (l.opaklik / 255f).coerceAtLeast(0.15f) else 0.25f) } }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            l.ad, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            fontWeight = if (secili) FontWeight.Bold else null,
                            color = if (secili) renk.onPrimaryContainer else if (l.gorunur) renk.onSurface else renk.onSurfaceVariant,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (l.iz) Rozet("İz", renk.tertiary)
                            if (!l.gorunur) Rozet("Gizli", renk.onSurfaceVariant)
                            if (l.opaklik < 255) Rozet("%${l.opaklik * 100 / 255}")
                        }
                    }
                    IconButton(onClick = { katmanIslem(l) { katmanlar[it].kilitli = !katmanlar[it].kilitli } }, Modifier.size(48.dp), enabled = !l.iz) {
                        Icon(
                            if (l.kilitli || l.iz) Icons.Filled.Lock else Icons.Filled.LockOpen, if (l.kilitli) "Kilidi aç" else "Kilitle",
                            tint = if (l.kilitli || l.iz) renk.error else renk.onSurfaceVariant,
                        )
                    }
                    // tutamak: basılı tutup yukarı/aşağı sürükle
                    Box(
                        Modifier.size(40.dp, KATMAN_SATIR.dp).pointerInput(l, n) {
                            detectDragGestures(
                                onDragStart = { surukle = l; kayma = 0f },
                                onDrag = { ch, m -> ch.consume(); kayma += m.y },
                                onDragEnd = {
                                    val adim = (kayma / satirPx).roundToInt()
                                    surukle = null; kayma = 0f
                                    // liste ters sırada: ekranda aşağı = alttaki katman (küçük sıra)
                                    if (adim != 0) katmanIslem(l) { katmanTasi(it, (it - adim).coerceIn(0, katmanlar.size - 1)) }
                                },
                                onDragCancel = { surukle = null; kayma = 0f },
                            )
                        },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Filled.DragHandle, "Sürükleyerek sırala", tint = renk.onSurfaceVariant) }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "Arka plan saydam. Sırayı sağdaki tutamaktan sürükleyerek ya da aşağıdaki oklarla değiştir. İz katmanı (Fotoğraftan piksel) yalnız ekranda görünür.",
                style = MaterialTheme.typography.bodySmall, color = renk.onSurfaceVariant, modifier = Modifier.padding(4.dp),
            )
        }
        // ---------------------------------------------------------------- seçili katman
        if (aktif != null) {
            val i = p.aktifKatman
            HorizontalDivider()
            Column(Modifier.fillMaxWidth().background(renk.surfaceContainer).padding(horizontal = 12.dp, vertical = 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(aktif.ad, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    TextButton(onClick = { adDegistir = aktif }) { Icon(Icons.Filled.Edit, null, Modifier.size(18.dp)); Text(" Yeniden adlandır") }
                }
                // saydamlık: sürükleme boyunca tek geri al adımı
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Saydamlık", style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(76.dp))
                    var suruyor by remember(aktif) { mutableStateOf(false) }
                    var deger by remember(aktif, d.surum) { mutableFloatStateOf(aktif.opaklik / 255f) }
                    Slider(
                        deger,
                        onValueChange = {
                            if (!suruyor) { suruyor = true; d.gecmis.kaydet(d.proje) }
                            deger = it; aktif.opaklik = (it * 255).roundToInt(); d.degisiklik()
                        },
                        onValueChangeFinished = { suruyor = false; d.degisiklik() },
                        modifier = Modifier.weight(1f),
                    )
                    Text("%${aktif.opaklik * 100 / 255}", style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(44.dp))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    KatmanDugmesi(Icons.Filled.ArrowUpward, "Yukarı", i < n - 1) { katmanIslem(aktif) { katmanTasi(it, it + 1) } }
                    KatmanDugmesi(Icons.Filled.ArrowDownward, "Aşağı", i > 0) { katmanIslem(aktif) { katmanTasi(it, it - 1) } }
                    KatmanDugmesi(Icons.Filled.MergeType, "Birleştir", i > 0 && !aktif.iz && !p.katmanlar[i - 1].iz) { katmanIslem(aktif) { asagiBirlestir(it) } }
                    KatmanDugmesi(Icons.Filled.Delete, "Sil", n > 1, renk.error) {
                        katmanIslem(aktif) { katmanSil(it) }
                        d.mesaj = "\"${aktif.ad}\" silindi; geri al ile döner."
                    }
                }
            }
        }
    }
    adDegistir?.let { l ->
        MetinDiyalogu("Katman adı", l.ad, onKapat = { adDegistir = null }) { a ->
            adDegistir = null
            if (a.isNotBlank()) katmanIslem(l) { katmanlar[it].ad = a.trim().take(40) }
        }
    }
}

private const val KATMAN_SATIR = 64

@Composable
private fun KatmanDugmesi(ikon: ImageVector, ad: String, etkin: Boolean, renk: Color = MaterialTheme.colorScheme.primary, onClick: () -> Unit) {
    val r = MaterialTheme.colorScheme
    val c = if (etkin) renk else r.onSurfaceVariant.copy(alpha = 0.38f)
    Column(
        Modifier.width(80.dp).clip(RoundedCornerShape(14.dp)).clickable(enabled = etkin, onClick = onClick).padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(ikon, ad, tint = c, modifier = Modifier.size(24.dp))
        Text(ad, style = MaterialTheme.typography.labelMedium, color = c, maxLines = 1)
    }
}

// =====================================================================
// Animasyon: süre, FPS, etiketler, pivot, tür
// =====================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AnimasyonPaneli(d: PikselDurum) {
    val renk = MaterialTheme.colorScheme
    d.surum
    val p = d.proje
    val k = p.kareler[p.aktifKare]
    var yeniEtiket by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Kare ${p.aktifKare + 1}/${p.kareler.size}", style = MaterialTheme.typography.titleSmall)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Süre", modifier = Modifier.width(48.dp))
            IconButton(onClick = { d.islem { kareler[aktifKare].sureMs = (k.sureMs - 10).coerceAtLeast(10) } }) { Icon(Icons.Filled.Remove, "Azalt") }
            Text("${k.sureMs} ms", style = MaterialTheme.typography.titleMedium, modifier = Modifier.width(80.dp))
            IconButton(onClick = { d.islem { kareler[aktifKare].sureMs = (k.sureMs + 10).coerceAtMost(10_000) } }) { Icon(Icons.Filled.Add, "Artır") }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (ms in listOf(60, 80, 100, 120, 150, 200)) FilterChip(k.sureMs == ms, { d.islem { kareler[aktifKare].sureMs = ms } }, { Text("$ms") })
        }
        val e = p.etiketBul(p.aktifKare)
        Text(if (e != null) "Sabit FPS (\"${e.ad}\" kareleri)" else "Sabit FPS (bütün kareler)", style = MaterialTheme.typography.labelMedium, color = renk.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (fps in listOf(6, 8, 10, 12, 15, 24)) AssistChip({
                val ms = (1000.0 / fps).roundToInt()
                d.islem { val r = e?.let { it.ilk..it.son } ?: kareler.indices; for (i in r) kareler[i].sureMs = ms }
            }, { Text("$fps FPS") })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Onion skin", modifier = Modifier.weight(1f))
            for (n in 1..3) FilterChip(d.onion && d.onionKare == n, { d.onion = true; d.onionKare = n; d.yenile() }, { Text("$n kare") }, modifier = Modifier.padding(start = 4.dp))
            Switch(d.onion, { d.onion = it; d.yenile() }, Modifier.padding(start = 6.dp))
        }
        HorizontalDivider()
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Animasyonlar (etiketler)", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            TextButton(onClick = { yeniEtiket = true }) { Icon(Icons.Filled.Add, null); Text(" Etiket") }
        }
        if (p.etiketler.isEmpty()) Text("Etiket yok: bütün kareler tek animasyon (\"bekle\") olarak gider. Aynı dosyada bekle, kos, zipla… için kare aralıklarını etiketle.", style = MaterialTheme.typography.bodySmall, color = renk.onSurfaceVariant)
        for ((i, et) in p.etiketler.withIndex()) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(renk.surfaceContainer).clickable { p.aktifKare = et.ilk; d.yenile() }.padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(12.dp).clip(RoundedCornerShape(3.dp)).background(etiketRengi(i)))
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(et.ad, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    Text("kare ${et.ilk + 1}–${et.son + 1}" + (et.pivot?.let { " · pivot ${it[0]},${it[1]}" } ?: ""), style = MaterialTheme.typography.labelSmall, color = renk.onSurfaceVariant)
                }
                FilterChip(et.dongu, { d.islem { etiketler[i].dongu = !etiketler[i].dongu } }, { Text("döngü") })
                IconButton(onClick = { d.islem { etiketler.removeAt(i) } }) { Icon(Icons.Filled.Close, "Etiketi sil") }
            }
        }
        HorizontalDivider()
        Text("Pivot (ayak noktası)", style = MaterialTheme.typography.titleSmall)
        val pv = p.pivotBul(p.aktifKare)
        Text("Bu karede: ${pv[0]}, ${pv[1]}" + when { k.pivot != null -> " (kareye özel)"; e?.pivot != null -> " (\"${e.ad}\" animasyonunun)"; p.pivot != null -> " (projenin)"; else -> " (varsayılan: alt orta)" }, style = MaterialTheme.typography.bodySmall)
        Row {
            OutlinedButton(onClick = { d.arac = PArac.PIVOT; d.yenile() }) { Icon(Icons.Filled.CenterFocusStrong, null); Text(" Pivot aracı") }
            Spacer(Modifier.width(8.dp))
            if (k.pivot != null) TextButton(onClick = { d.islem { kareler[aktifKare].pivot = null } }) { Text("Kare pivotunu kaldır") }
        }
        Text("Pivot aracıyla tuvalde ayağın bastığı piksele dokun. Varsayılan: animasyon başına; araç sütunundan \"Bu kare\" seçilirse yalnız o kareye.", style = MaterialTheme.typography.bodySmall, color = renk.onSurfaceVariant)
        HorizontalDivider()
        Text("Tür", style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { for (t in TURLER) FilterChip(p.tur == t, { d.islem { tur = t } }, { Text(t) }) }
        Text("Sprite sheet düzeni", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(p.duzen == "satir", { d.islem { duzen = "satir" } }, { Text("Tek satır") })
            FilterChip(p.duzen == "izgara", { d.islem { duzen = "izgara" } }, { Text("Izgara") })
        }
    }
    if (yeniEtiket) EtiketDiyalogu(p, onKapat = { yeniEtiket = false }) { ad, ilk, son, dongu ->
        yeniEtiket = false
        d.islem {
            etiketler.removeAll { it.ilk <= son && it.son >= ilk } // çakışan aralıklar kalkar
            etiketler += Etiket(ad, ilk, son, dongu)
            etiketler.sortBy { it.ilk }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EtiketDiyalogu(p: PikselProje, onKapat: () -> Unit, onTamam: (String, Int, Int, Boolean) -> Unit) {
    var ad by remember { mutableStateOf(HAZIR_ETIKETLER.firstOrNull { h -> p.etiketler.none { it.ad == h } } ?: "bekle") }
    var ilk by remember { mutableIntStateOf(p.aktifKare) }
    var son by remember { mutableIntStateOf(p.kareler.size - 1) }
    var dongu by remember { mutableStateOf(true) }
    val n = p.kareler.size
    AlertDialog(
        onDismissRequest = onKapat,
        title = { Text("Animasyon etiketi") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(ad, { ad = it.lowercase().replace(' ', '-') }, singleLine = true, label = { Text("Ad") })
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { for (h in HAZIR_ETIKETLER) FilterChip(ad == h, { ad = h; dongu = h in listOf("bekle", "kos", "yuru", "dus") }, { Text(h) }) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("İlk kare", Modifier.width(70.dp))
                    IconButton(onClick = { ilk = (ilk - 1).coerceAtLeast(0) }) { Icon(Icons.Filled.Remove, null) }
                    Text("${ilk + 1}", Modifier.width(32.dp))
                    IconButton(onClick = { ilk = (ilk + 1).coerceAtMost(n - 1); if (son < ilk) son = ilk }) { Icon(Icons.Filled.Add, null) }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Son kare", Modifier.width(70.dp))
                    IconButton(onClick = { son = (son - 1).coerceAtLeast(ilk) }) { Icon(Icons.Filled.Remove, null) }
                    Text("${son + 1}", Modifier.width(32.dp))
                    IconButton(onClick = { son = (son + 1).coerceAtMost(n - 1) }) { Icon(Icons.Filled.Add, null) }
                }
                Row(verticalAlignment = Alignment.CenterVertically) { Text("Döngü", Modifier.weight(1f)); Switch(dongu, { dongu = it }) }
                Text("Bu aralıkla çakışan eski etiket kaldırılır.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { Button(onClick = { onTamam(ad.ifBlank { "bekle" }, ilk, son, dongu) }, enabled = ad.isNotBlank()) { Text("Ekle") } },
        dismissButton = { TextButton(onClick = onKapat) { Text("Vazgeç") } },
    )
}

// =====================================================================
// Referans paneli
// =====================================================================

@Composable
fun ReferansPaneli(d: PikselDurum, onSec: () -> Unit, onPiksele: () -> Unit) {
    val renk = MaterialTheme.colorScheme
    val ref = d.referans
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Referans resmi", style = MaterialTheme.typography.titleSmall)
        Text("Kendi galerinden bir resim seç; tuvalin yanında dursun, istersen tuvalin üstünde yarı saydam görünsün. Resim yalnız bu ekranda kullanılır, projeye kaydedilmez.", style = MaterialTheme.typography.bodySmall, color = renk.onSurfaceVariant)
        if (ref != null) {
            val img = remember(ref) { ref.asImageBitmap() }
            androidx.compose.foundation.Image(img, "Referans", Modifier.fillMaxWidth().heightIn(max = 320.dp).clip(RoundedCornerShape(14.dp)))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Tuvalin üstünde göster", Modifier.weight(1f))
                Switch(d.referansUstte, { d.referansUstte = it; d.yenile() })
            }
            if (d.referansUstte) Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Saydamlık", style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(64.dp))
                Slider(d.referansOpaklik, { d.referansOpaklik = it; d.yenile() }, valueRange = 0.1f..0.9f, modifier = Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onSec) { Text("Değiştir") }
                Button(onClick = onPiksele) { Icon(Icons.Filled.GridOn, null); Text(" Piksele çevir") }
            }
            TextButton(onClick = { d.referans = null; d.referansUstte = false; d.yenile() }) { Text("Kaldır") }
        } else Button(onClick = onSec) { Icon(Icons.Filled.Image, null); Text(" Galeriden seç") }
    }
}

// =====================================================================
// Oyuna gönder
// =====================================================================

@Composable
private fun OyunaGonderDiyalogu(d: PikselDurum, onKapat: () -> Unit, onAktarGiris: (() -> Unit) -> Unit, onMesaj: (String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var ad by remember { mutableStateOf(Cikti.dosyaAdi(d.proje.ad)) }
    var bekliyor by remember { mutableStateOf(false) }
    var sonuc by remember { mutableStateOf<String?>(null) }
    var dosyalar by remember { mutableStateOf<List<File>>(emptyList()) }
    fun gonder() {
        bekliyor = true; sonuc = null
        val p = d.proje
        scope.launchCatching({ m -> bekliyor = false; sonuc = "Aktar'a gidemedi: $m\nDosyalar tablette Pixel+/Çıktı klasöründe; paylaş menüsüyle de gönderebilirsin." }) {
            val (png, json) = withContext(Dispatchers.IO) { PikselDepo.ciktiUret(p, Cikti.dosyaAdi(ad)) }
            dosyalar = listOf(png, json)
            val cerez = PikselDepo.aktarCerezi
            if (cerez == null) { bekliyor = false; onAktarGiris { gonderTekrar(scope, dosyalar, AktarIstemcisi.KLASOR_OYUN, onMesaj) }; sonuc = "Dosyalar hazır (Pixel+/Çıktı). Aktar'a bağlanınca gönderilecek."; return@launchCatching }
            try {
                withContext(Dispatchers.IO) { PikselDepo.aktaraYukle(cerez, dosyalar, AktarIstemcisi.KLASOR_OYUN) }
                bekliyor = false
                sonuc = "Gönderildi: Aktar → \"${AktarIstemcisi.KLASOR_OYUN}\" (${png.name} + ${json.name})."
            } catch (e: OturumYok) {
                PikselDepo.aktarCerezi = null; bekliyor = false
                onAktarGiris { gonderTekrar(scope, dosyalar, AktarIstemcisi.KLASOR_OYUN, onMesaj) }
                sonuc = "Aktar oturumu bitmiş; yeniden bağlanınca gönderilecek."
            }
        }
    }
    AlertDialog(
        onDismissRequest = { if (!bekliyor) onKapat() },
        title = { Text("Oyuna gönder") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Saydam sprite sheet (1x, ${d.proje.kareler.size} kare) + aynı adla JSON üretilir, Aktar'daki \"${AktarIstemcisi.KLASOR_OYUN}\" klasörüne gider. Aynı adla yeniden gönderince sürüm bir artar.", style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(ad, { ad = it }, singleLine = true, label = { Text("Ad") }, supportingText = { Text("Dosya: ${Cikti.dosyaAdi(ad)}.png + .json") })
                if (bekliyor) LinearProgressIndicator(Modifier.fillMaxWidth())
                sonuc?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                if (dosyalar.isNotEmpty() && !bekliyor) TextButton(onClick = { dosyalariPaylas(ctx, dosyalar) }) { Icon(Icons.Filled.Share, null); Text(" Paylaş menüsüyle gönder") }
            }
        },
        confirmButton = { Button(onClick = { gonder() }, enabled = !bekliyor && ad.isNotBlank()) { Text(if (sonuc == null) "Gönder" else "Yeniden gönder") } },
        dismissButton = { TextButton(onClick = onKapat, enabled = !bekliyor) { Text("Kapat") } },
    )
}

/** Giriş sonrası yüklemeyi yeniden dener. */
fun gonderTekrar(scope: kotlinx.coroutines.CoroutineScope, dosyalar: List<File>, klasor: String, onMesaj: (String) -> Unit, sonra: () -> Unit = {}) {
    val c = PikselDepo.aktarCerezi ?: return
    scope.launchCatching({ onMesaj("Aktar'a gidemedi: $it") }) {
        withContext(Dispatchers.IO) { PikselDepo.aktaraYukle(c, dosyalar, klasor) }
        onMesaj("Gönderildi: Aktar → \"$klasor\"")
        sonra()
    }
}

private fun kareyiPaylas(ctx: android.content.Context, d: PikselDurum, kat: Int) {
    val p = d.proje
    val f = paylasimDosyasi(ctx, "${Cikti.dosyaAdi(p.ad)}-kare${p.aktifKare + 1}-${kat}x.png")
    runCatching { f.writeBytes(Cikti.buyutulmusKare(p, p.aktifKare, kat)); dosyalariPaylas(ctx, listOf(f)) }
        .onFailure { d.mesaj = "Paylaşılamadı: ${it.message}" }
}

// =====================================================================
// Ortak küçük diyaloglar ve resim okuma
// =====================================================================

@Composable
fun MetinDiyalogu(baslik: String, ilk: String, onKapat: () -> Unit, onTamam: (String) -> Unit) {
    // metin baştan seçili gelir: yazınca eski ad değişir (imleç başta kalıp yeni adın başa eklenmesi yerine)
    var t by remember { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(ilk, androidx.compose.ui.text.TextRange(0, ilk.length))) }
    val odak = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(Unit) { runCatching { odak.requestFocus() } }
    AlertDialog(
        onDismissRequest = onKapat,
        title = { Text(baslik) },
        text = { OutlinedTextField(t, { t = it }, singleLine = true, modifier = Modifier.focusRequester(odak)) },
        confirmButton = { Button(onClick = { onTamam(t.text) }, enabled = t.text.isNotBlank()) { Text("Tamam") } },
        dismissButton = { TextButton(onClick = onKapat) { Text("Vazgeç") } },
    )
}

/** Galeriden/kameradan resmi, uzun kenarı en çok [enFazla] px olacak biçimde yazılımsal bitmap olarak okur (EXIF dönüşü uygulanır). */
fun resimOku(ctx: android.content.Context, u: Uri, enFazla: Int): Bitmap {
    val kaynak = ImageDecoder.createSource(ctx.contentResolver, u)
    return ImageDecoder.decodeBitmap(kaynak) { dec, info, _ ->
        dec.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        val w = info.size.width; val h = info.size.height
        val s = minOf(1f, enFazla.toFloat() / maxOf(w, h))
        if (s < 1f) dec.setTargetSize((w * s).roundToInt().coerceAtLeast(1), (h * s).roundToInt().coerceAtLeast(1))
    }.let { if (it.config != Bitmap.Config.ARGB_8888) it.copy(Bitmap.Config.ARGB_8888, false) else it }
}
