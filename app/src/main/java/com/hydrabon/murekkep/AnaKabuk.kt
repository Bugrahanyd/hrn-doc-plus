package com.hydrabon.murekkep

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MovieFilter
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.hydrabon.murekkep.dosyalar.CopEkrani
import com.hydrabon.murekkep.dosyalar.DosyaTercih
import com.hydrabon.murekkep.dosyalar.DosyalarEkrani
import com.hydrabon.murekkep.temizlik.TaramaSikligi
import com.hydrabon.murekkep.temizlik.TemizleyiciEkrani
import com.hydrabon.murekkep.temizlik.TemizlikTercih
import kotlinx.coroutines.launch

/*
 * HRN DOC+ kabuğu: sol panel (ModalNavigationDrawer) ve bölümler.
 * MainActivity'de tek bağlantı:  AnaKabuk(settings) { App(settings) }
 * Kabuk yalnız AppState.screen == Screen.Library iken görünür; defter, tasarım, görüntüleyici ve kalem testi tam ekran açılır,
 * kapanınca (Screen.Library'ye dönünce) kullanıcı en son hangi bölümdeyse oraya döner.
 * Creativity+ = Tasarım Atölyesi (CreativityEkrani.kt). Pixel+ = piksel çizim/animasyon (piksel/PikselEkrani.kt).
 */

enum class KabukBolum(val etiket: String, val ikon: ImageVector) {
    DOSYALAR("Dosyalar", Icons.Filled.Folder),
    PEN("Pen+", Icons.Filled.Draw),
    CREATIVITY("Creativity+", Icons.Filled.AutoAwesome),
    PIXEL("Pixel+", Icons.Filled.GridOn),
    STUDIO("Studio+", Icons.Filled.MovieFilter),
    COP("Çöp kutusu", Icons.Filled.DeleteOutline),
    TEMIZLEYICI("Temizleyici", Icons.Filled.CleaningServices),
    AYARLAR("Ayarlar", Icons.Filled.Settings),
}

object Kabuk {
    var bolum by mutableStateOf(KabukBolum.DOSYALAR)

    /** Pen+ ekranındaki ☰ düğmesi bunu çağırır (kabuk yoksa null). */
    var menuAc by mutableStateOf<(() -> Unit)?>(null)

    /** Çöp kutusu açılınca hangi sekme seçili gelsin (Pen+ menüsünden gelince Pen+ sekmesi). */
    var copPen by mutableStateOf(false)

    fun copaGit(pen: Boolean) { copPen = pen; bolum = KabukBolum.COP }
}

/**
 * MainActivity'deki dış kutunun (durum çubuğu arkası) zemin rengi: her yerde HrnTema zemini;
 * yalnız hep koyu kalan tam ekranlar (Creativity+ tasarım editörü, kalem testi) eski koyu zemin.
 */
@Composable
fun kabukZemini(): Color = when (AppState.screen) {
    is Screen.Design, is Screen.PenTest -> Bg
    is Screen.Resim -> Color.Black
    is Screen.Viewer -> if (AppState.blackViewer) Color.Black else hrnRenkler(hrnKoyuMu()).background
    else -> hrnRenkler(hrnKoyuMu()).background
}

/** Pen+ (eski Mürekkep kütüphanesi) üst çubuğundaki ☰ düğmesi. Kabuk yoksa hiçbir şey çizmez. */
@Composable
fun KabukMenuDugmesi() {
    val ac = Kabuk.menuAc ?: return
    IconButton(onClick = ac) { Icon(Icons.Filled.Menu, "Menü") }
}

@Composable
fun AnaKabuk(settings: Settings, penIcerik: @Composable () -> Unit) {
    val ekran = AppState.screen
    val koyu = hrnKoyuMu()
    val kabukGorunur = ekran is Screen.Library
    DurumCubugu(kabukZemini())

    // Dışarıdan PDF gelince Pen+ işler (App içindeki pendingPdf akışı)
    LaunchedEffect(AppState.pendingPdf) { if (AppState.pendingPdf != null) Kabuk.bolum = KabukBolum.PEN }

    if (!kabukGorunur) { penIcerik(); return }

    val cekmece = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val menuAc: () -> Unit = remember { { scope.launch { cekmece.open() }; Unit } }
    DisposableEffect(Unit) { Kabuk.menuAc = menuAc; onDispose { if (Kabuk.menuAc === menuAc) Kabuk.menuAc = null } }

    HrnTema(koyu) {
        ModalNavigationDrawer(
            drawerState = cekmece,
            gesturesEnabled = true,
            drawerContent = {
                KabukPaneli(Kabuk.bolum) { b ->
                    scope.launch { cekmece.close() }
                    Kabuk.bolum = b
                }
            },
        ) {
            AnimatedContent(
                Kabuk.bolum,
                transitionSpec = { (fadeIn(HrnHareket.yumusak()) + scaleIn(HrnHareket.yumusak(), initialScale = 0.98f)) togetherWith fadeOut(HrnHareket.yumusak(HrnHareket.KISA)) },
                label = "bolum",
            ) { b -> BolumIcerigi(b, settings, menuAc, penIcerik) }
        }
        BackHandler(enabled = cekmece.isOpen) { scope.launch { cekmece.close() } }
        com.hydrabon.murekkep.guncelleme.GuncellemeDiyalogu()

        // App (Pen+) çizilmiyorken gelen hata mesajları burada gösterilir (ör. Creativity+'tan açılamayan tasarım)
        if (Kabuk.bolum != KabukBolum.PEN) AppState.error?.let { msg ->
            AlertDialog(
                onDismissRequest = { AppState.error = null },
                confirmButton = { TextButton(onClick = { AppState.error = null }) { Text("Tamam") } },
                text = { Text(msg) },
            )
        }
    }
}

@Composable
private fun BolumIcerigi(b: KabukBolum, settings: Settings, onMenu: () -> Unit, penIcerik: @Composable () -> Unit) {
    when (b) {
        KabukBolum.DOSYALAR -> DosyalarEkrani(onMenu = onMenu, onCop = { Kabuk.bolum = KabukBolum.COP })
        KabukBolum.PEN -> penIcerik()
        KabukBolum.CREATIVITY -> CreativityEkrani(onMenu)
        KabukBolum.PIXEL -> com.hydrabon.murekkep.piksel.PikselEkrani(onMenu)
        KabukBolum.STUDIO -> YakindaEkrani(KabukBolum.STUDIO, onMenu)
        KabukBolum.COP -> {
            val pen = remember { Kabuk.copPen.also { Kabuk.copPen = false } }
            CopEkrani(onMenu, ilkSekmePen = pen)
        }
        KabukBolum.TEMIZLEYICI -> TemizleyiciEkrani(onMenu)
        KabukBolum.AYARLAR -> AyarlarEkrani(settings, onMenu)
    }
}

/** Durum ve gezinme çubuğu renkleri: açık zeminde koyu simgeler. */
@Composable
private fun DurumCubugu(zemin: Color) {
    val view = LocalView.current
    val acikSimge = zemin.luminance() > 0.5f
    SideEffect {
        val w = (view.context as? Activity)?.window ?: return@SideEffect
        @Suppress("DEPRECATION")
        run { w.statusBarColor = zemin.toArgb(); w.navigationBarColor = zemin.toArgb() }
        WindowCompat.getInsetsController(w, view).apply {
            isAppearanceLightStatusBars = acikSimge
            isAppearanceLightNavigationBars = acikSimge
        }
    }
}

// =====================================================================
// Sol panel
// =====================================================================

@Composable
private fun KabukPaneli(secili: KabukBolum, onSec: (KabukBolum) -> Unit) {
    val renk = MaterialTheme.colorScheme
    ModalDrawerSheet(
        drawerContainerColor = renk.surfaceContainerLow,
        drawerShape = RoundedCornerShape(topEnd = 28.dp, bottomEnd = 28.dp),
        modifier = Modifier.width(320.dp),
    ) {
        Column(Modifier.fillMaxHeight().verticalScroll(rememberScrollState())) {
            PanelBasligi()
            com.hydrabon.murekkep.guncelleme.GuncellemePanelSatiri()
            Spacer(Modifier.height(12.dp))
            for (b in listOf(KabukBolum.DOSYALAR, KabukBolum.PEN, KabukBolum.CREATIVITY, KabukBolum.PIXEL, KabukBolum.STUDIO)) {
                val rozet = if (b == KabukBolum.STUDIO) "Yakında" else null
                PanelOgesi(b, b == secili, rozet) { onSec(b) }
            }
            HorizontalDivider(Modifier.padding(horizontal = 28.dp, vertical = 12.dp), color = renk.outlineVariant)
            for (b in listOf(KabukBolum.COP, KabukBolum.TEMIZLEYICI, KabukBolum.AYARLAR)) PanelOgesi(b, b == secili, null) { onSec(b) }
            Spacer(Modifier.height(24.dp))
            Text(
                "Reklamsız · Dosyaların cihazında kalır",
                style = MaterialTheme.typography.labelSmall, color = renk.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 28.dp, vertical = 20.dp),
            )
        }
    }
}

@Composable
private fun PanelBasligi() {
    Box(
        Modifier.padding(12.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(HrnPalet.BaslikDegrade)).padding(20.dp),
    ) {
        Column {
            // HydRaboN logosu: turuncu, degradenin mercan ucunda kaybolmasın diye koyu yarı saydam kutuda
            Box(Modifier.size(52.dp).clip(RoundedCornerShape(16.dp)).background(Color(0x990D1017)), contentAlignment = Alignment.Center) {
                Image(painterResource(R.drawable.hrn_logo), "HydRaboN", Modifier.size(42.dp))
            }
            Spacer(Modifier.height(14.dp))
            Text("HRN DOC+", color = Color.White, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text("Dosyalar · Pen+ · Creativity+ · Pixel+ · Studio+", color = Color(0xDDFFFFFF), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun PanelOgesi(b: KabukBolum, secili: Boolean, rozet: String?, onClick: () -> Unit) {
    val rozetIcerik: (@Composable () -> Unit)? = if (rozet == null) null else {
        {
            Box(Modifier.clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.tertiary.copy(alpha = 0.16f)).padding(horizontal = 8.dp, vertical = 3.dp)) {
                Text(rozet, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
            }
        }
    }
    NavigationDrawerItem(
        label = { Text(b.etiket, style = MaterialTheme.typography.titleSmall) },
        icon = { Icon(b.ikon, null) },
        selected = secili,
        onClick = onClick,
        badge = rozetIcerik,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
    )
}

// =====================================================================
// Yakında (Studio+)
// =====================================================================

@Composable
private fun YakindaEkrani(b: KabukBolum, onMenu: () -> Unit) {
    val renk = MaterialTheme.colorScheme
    val sonsuz = rememberInfiniteTransition(label = "yakinda")
    val nefes by sonsuz.animateFloat(0.94f, 1.06f, infiniteRepeatable(tween(1600), RepeatMode.Reverse), label = "nefes")
    val donus by sonsuz.animateFloat(0f, 360f, infiniteRepeatable(tween(9000, easing = LinearEasing)), label = "donus")
    val parilti by sonsuz.animateFloat(0.35f, 1f, infiniteRepeatable(tween(1400), RepeatMode.Reverse), label = "parilti")
    Box(Modifier.fillMaxSize().background(renk.background)) {
        IconButton(onClick = onMenu, modifier = Modifier.padding(8.dp)) { Icon(Icons.Filled.Menu, "Menü") }
        Column(Modifier.align(Alignment.Center).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(150.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(150.dp).graphicsLayer { alpha = 0.35f; rotationZ = donus }.clip(CircleShape).background(Brush.sweepGradient(HrnPalet.BaslikDegrade + HrnPalet.BaslikDegrade.first())))
                Box(
                    Modifier.size(112.dp).scale(nefes).clip(RoundedCornerShape(34.dp)).background(Brush.linearGradient(HrnPalet.BaslikDegrade)),
                    contentAlignment = Alignment.Center,
                ) { Icon(b.ikon, null, tint = Color.White, modifier = Modifier.size(54.dp)) }
            }
            Spacer(Modifier.height(28.dp))
            Text(b.etiket, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            Box(Modifier.clip(RoundedCornerShape(50)).background(renk.primary.copy(alpha = 0.12f)).padding(horizontal = 18.dp, vertical = 7.dp)) {
                Text("Yakında", style = MaterialTheme.typography.labelLarge, color = renk.primary.copy(alpha = parilti))
            }
        }
    }
}

// =====================================================================
// Ayarlar
// =====================================================================

@Composable
private fun AyarlarEkrani(settings: Settings, onMenu: () -> Unit) {
    val ctx = LocalContext.current
    val renk = MaterialTheme.colorScheme
    DosyaTercih.yukle()
    val surum = remember { runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "" }
    Column(Modifier.fillMaxSize().background(renk.background)) {
        Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp, top = 10.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onMenu) { Icon(Icons.Filled.Menu, "Menü") }
            Spacer(Modifier.width(8.dp))
            Text("Ayarlar", style = MaterialTheme.typography.titleLarge)
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp).widthIn(max = 760.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            AyarKarti("Görünüm") {
                Text("Tema", style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(8.dp))
                Row(Modifier.clip(RoundedCornerShape(22.dp)).background(renk.surfaceContainerHigh).padding(4.dp)) {
                    for (t in TemaSecimi.entries) {
                        val sec = HrnTercih.tema == t
                        val zemin by animateColorAsState(if (sec) renk.primary else Color.Transparent, label = "tema")
                        Box(Modifier.clip(RoundedCornerShape(18.dp)).background(zemin).clickable { HrnTercih.temaSec(t) }.padding(horizontal = 20.dp, vertical = 9.dp)) {
                            Text(t.etiket, style = MaterialTheme.typography.labelLarge, color = if (sec) renk.onPrimary else renk.onSurfaceVariant)
                        }
                    }
                }
                Text("Tema Dosyalar, Pen+ (kütüphane, defter araç çubukları, görüntüleyici), Creativity+ girişi ve sol panelde geçerli. Defter sayfaları ve tasarım tuvali kendi renginde kalır.", style = MaterialTheme.typography.bodySmall, color = renk.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
            }
            AyarKarti("Dosyalar") {
                AyarAnahtari("Gizli dosyaları göster", "Adı nokta ile başlayan dosya ve klasörler", DosyaTercih.gizliGoster) { DosyaTercih.gizliSec(it) }
                Text("Silinen dosyalar çöp kutusunda 30 gün durur, sonra kendiliğinden temizlenir.", style = MaterialTheme.typography.bodySmall, color = renk.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
            }
            AyarKarti("Temizleyici") {
                TemizlikTercih.yukle(ctx)
                val bildirimIzni = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { }
                AyarAnahtari("Otomatik tarama", "Arka planda tarar, bulursa bildirim atar. Kendi kendine hiçbir şey silmez.", TemizlikTercih.otomatik) { acik ->
                    TemizlikTercih.otomatikSec(ctx, acik)
                    if (acik && android.os.Build.VERSION.SDK_INT >= 33 && !com.hydrabon.murekkep.temizlik.Temizleyici.bildirimIzniVar(ctx)) runCatching { bildirimIzni.launch(android.Manifest.permission.POST_NOTIFICATIONS) }
                }
                if (TemizlikTercih.otomatik) Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (s in TaramaSikligi.entries) FilterChip(TemizlikTercih.siklik == s, { TemizlikTercih.siklikSec(ctx, s) }, { Text(s.etiket) }, shape = RoundedCornerShape(12.dp))
                }
                Text("Tarama için \"Tüm dosyalara erişim\" izni gerekir; izin yoksa arka plan taraması sessizce atlanır.", style = MaterialTheme.typography.bodySmall, color = renk.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
            }
            AyarKarti("Pen+") {
                AyarAnahtari("Parmakla da çiz", "Kapalıyken parmak yalnız kaydırır", settings.fingerDraws) { settings.fingerDraws = it }
                AyarAnahtari("Şekle çevir", "Çizip kalemi bekletince düz şekle dönüşür", settings.shapeHold) { settings.shapeHold = it }
                AyarAnahtari("Parmak hareketleri", "İki parmak dokun = geri al, üç parmak = ileri al", settings.twoFingerUndo) { settings.twoFingerUndo = it }
                Spacer(Modifier.height(8.dp))
                Text("Kalem düğmesi", style = MaterialTheme.typography.bodyLarge)
                for (a in PenButtonAction.entries) {
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { settings.choosePenButton(a) }, verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(settings.penButton == a, { settings.choosePenButton(a) })
                        Text(a.label, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                Spacer(Modifier.height(4.dp))
                OutlinedButton(onClick = { AppState.screen = Screen.PenTest }, shape = RoundedCornerShape(14.dp)) {
                    Icon(Icons.Filled.TouchApp, null); Spacer(Modifier.width(8.dp)); Text("Kalem testi (düğmeler, basınç, eğim)")
                }
                Text("Defterlerin yeri: " + runCatching { Library.root.absolutePath.removePrefix("/storage/emulated/0/") }.getOrDefault(""), style = MaterialTheme.typography.bodySmall, color = renk.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
            }
            AyarKarti("Hakkında") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(44.dp).clip(RoundedCornerShape(13.dp)).background(Color(0xFF0D1017)), contentAlignment = Alignment.Center) {
                        Image(painterResource(R.drawable.hrn_logo), "HydRaboN", Modifier.size(36.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("HRN DOC+ $surum", style = MaterialTheme.typography.bodyLarge)
                        Text("Reklamsız dosya yöneticisi, Pen+ kalem defteri, Creativity+ tasarım ve Pixel+ piksel çizim.", style = MaterialTheme.typography.bodySmall, color = renk.onSurfaceVariant)
                    }
                }
                com.hydrabon.murekkep.guncelleme.GuncellemeAyari()
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun AyarKarti(baslik: String, icerik: @Composable ColumnScope.() -> Unit) {
    val renk = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(renk.surfaceContainer).border(1.dp, renk.outlineVariant, RoundedCornerShape(22.dp)).padding(18.dp)) {
        Text(baslik, style = MaterialTheme.typography.titleSmall, color = renk.primary)
        Spacer(Modifier.height(10.dp))
        icerik()
    }
}

@Composable
private fun AyarAnahtari(baslik: String, alt: String, deger: Boolean, onDegis: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onDegis(!deger) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(baslik, style = MaterialTheme.typography.bodyLarge)
            Text(alt, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(deger, onDegis)
    }
}
