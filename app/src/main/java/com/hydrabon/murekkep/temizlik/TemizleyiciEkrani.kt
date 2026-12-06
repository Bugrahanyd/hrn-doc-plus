package com.hydrabon.murekkep.temizlik

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.hydrabon.murekkep.AppState
import com.hydrabon.murekkep.HrnPalet
import com.hydrabon.murekkep.Kabuk
import com.hydrabon.murekkep.KabukBolum
import com.hydrabon.murekkep.dosyalar.BosDurum
import com.hydrabon.murekkep.dosyalar.Depo
import com.hydrabon.murekkep.dosyalar.DosyaDurum
import com.hydrabon.murekkep.dosyalar.Oge
import com.hydrabon.murekkep.dosyalar.OgeSimgesi
import com.hydrabon.murekkep.dosyalar.boyutYazi
import com.hydrabon.murekkep.dosyalar.tarihYazi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private enum class TemizSekme(val etiket: String) { TEMIZLIK("Temizlik"), DENETIM("Uygulama denetimi") }

private fun TemizlikTuru.ikon(): ImageVector = when (this) {
    TemizlikTuru.COP -> Icons.Filled.DeleteSweep
    TemizlikTuru.KUCUK_RESIM -> Icons.Filled.PhotoLibrary
    TemizlikTuru.BOS_DOSYA -> Icons.AutoMirrored.Filled.InsertDriveFile
    TemizlikTuru.BOS_KLASOR -> Icons.Filled.FolderOff
    TemizlikTuru.ONBELLEK -> Icons.Filled.Cached
}

private fun TemizlikTuru.renk(): Color = when (this) {
    TemizlikTuru.COP -> HrnPalet.Tehlike
    TemizlikTuru.KUCUK_RESIM -> HrnPalet.Resim
    TemizlikTuru.BOS_DOSYA -> HrnPalet.Diger
    TemizlikTuru.BOS_KLASOR -> HrnPalet.Klasor
    TemizlikTuru.ONBELLEK -> HrnPalet.Indirilen
}

fun RiskSeviyesi.renk(): Color = when (this) {
    RiskSeviyesi.DUSUK -> HrnPalet.Basari
    RiskSeviyesi.DIKKAT -> Color(0xFFE09A00)
    RiskSeviyesi.YUKSEK -> HrnPalet.Tehlike
}

/** Sol paneldeki "Temizleyici" bölümü: depo temizliği ve uygulama denetimi. */
@Composable
fun TemizleyiciEkrani(onMenu: () -> Unit) {
    val ctx = LocalContext.current
    val renk = MaterialTheme.colorScheme
    var sekme by rememberSaveable { mutableStateOf(TemizSekme.TEMIZLIK) }

    // Android 13+: bildirim izni Temizleyici ilk açıldığında bir kez sorulur
    val bildirimIzni = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 && !TemizlikTercih.bildirimSoruldu(ctx) && !Temizleyici.bildirimIzniVar(ctx)) {
            TemizlikTercih.bildirimSoruldu(ctx, true)
            runCatching { bildirimIzni.launch(Manifest.permission.POST_NOTIFICATIONS) }
        }
    }

    Column(Modifier.fillMaxSize().background(renk.background)) {
        Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp, top = 10.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onMenu) { Icon(Icons.Filled.Menu, "Menü") }
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text("Temizleyici", style = MaterialTheme.typography.titleLarge)
                Text("Önce listeler, sen onaylamadan hiçbir şey silmez.", style = MaterialTheme.typography.bodySmall, color = renk.onSurfaceVariant)
            }
        }
        Row(Modifier.padding(horizontal = 16.dp, vertical = 6.dp).clip(RoundedCornerShape(22.dp)).background(renk.surfaceContainerHigh).padding(4.dp)) {
            for (s in TemizSekme.entries) {
                val secili = s == sekme
                val zemin by animateColorAsState(if (secili) renk.primary else Color.Transparent, label = "temizSekme")
                Box(Modifier.clip(RoundedCornerShape(18.dp)).background(zemin).clickable { sekme = s }.padding(horizontal = 18.dp, vertical = 9.dp)) {
                    Text(s.etiket, style = MaterialTheme.typography.labelLarge, color = if (secili) renk.onPrimary else renk.onSurfaceVariant)
                }
            }
        }
        AnimatedContent(sekme, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "temizSekmeIcerik", modifier = Modifier.weight(1f)) { s ->
            when (s) {
                TemizSekme.TEMIZLIK -> TemizlikSekmesi()
                TemizSekme.DENETIM -> DenetimSekmesi()
            }
        }
    }
}

// =====================================================================
// Temizlik
// =====================================================================

@Composable
private fun TemizlikSekmesi() {
    val ctx = LocalContext.current
    val renk = MaterialTheme.colorScheme
    val izin = remember(AppState.resumeTick) { Depo.izinVar() }
    val durum = Temizleyici.durum
    val adaylar = Temizleyici.adaylar
    val gruplar = remember(adaylar) { adaylar.groupBy { it.tur } }
    val acik = remember { mutableStateListOf<TemizlikTuru>() }
    var onay by remember { mutableStateOf(false) }
    val secimDisi = Temizleyici.secimDisi
    val kapali = Temizleyici.kapali
    val secilen = remember(adaylar, secimDisi, kapali) { Temizleyici.seciliAdaylar() }
    val secilenBayt = remember(secilen) { secilen.sumOf { it.boyut } }
    val toplamBayt = remember(adaylar) { adaylar.sumOf { it.boyut } }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "ust") {
                if (!izin) IzinGerekli() else TaramaKarti(durum, adaylar.size, toplamBayt)
            }
            Temizleyici.sonuc?.let { (n, b) ->
                item(key = "sonuc") {
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(HrnPalet.Basari.copy(alpha = 0.14f)).padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Filled.CheckCircle, null, tint = HrnPalet.Basari)
                        Spacer(Modifier.width(12.dp))
                        Text("$n dosya, ${boyutYazi(b)} temizlendi", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        IconButton(onClick = { Temizleyici.sonuc = null }) { Icon(Icons.Filled.Close, "Kapat") }
                    }
                }
            }
            if (izin && durum == Temizleyici.Durum.Hazir && adaylar.isEmpty()) item(key = "bos") {
                BosDurum(Icons.Filled.CheckCircle, "Temizlenecek bir şey bulunamadı")
            }
            if (izin && durum !is Temizleyici.Durum.Taraniyor) for (t in TemizlikTuru.entries) {
                val l = gruplar[t] ?: continue
                kategori(t, l, t in acik, kapali, secimDisi) { if (t in acik) acik.remove(t) else acik.add(t) }
            }
            item(key = "korunan") { KorunanBilgisi() }
        }

        // alt çubuk: Temizle
        AnimatedVisibility(
            izin && adaylar.isNotEmpty() && durum == Temizleyici.Durum.Hazir,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut(),
        ) {
            Surface(color = renk.surfaceContainer, tonalElevation = 3.dp, shadowElevation = 12.dp, shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)) {
                Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${secilen.size} öğe seçili", style = MaterialTheme.typography.titleSmall)
                        Text(boyutYazi(secilenBayt) + " yer açılacak", style = MaterialTheme.typography.bodySmall, color = renk.onSurfaceVariant)
                    }
                    Button(
                        onClick = { onay = true }, enabled = secilen.isNotEmpty(), shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = renk.error, contentColor = renk.onError),
                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
                    ) { Icon(Icons.Filled.CleaningServices, null); Spacer(Modifier.width(8.dp)); Text("Temizle") }
                }
            }
        }
    }

    if (onay) AlertDialog(
        onDismissRequest = { onay = false },
        icon = { Icon(Icons.Filled.DeleteForever, null, tint = MaterialTheme.colorScheme.error) },
        title = { Text("${secilen.size} öğe silinsin mi?") },
        text = { Text("Bu dosyalar kalıcı silinir, geri gelmez. Çöp kutusuna gitmez.\n\nToplam ${boyutYazi(secilenBayt)}.") },
        confirmButton = {
            Button(
                onClick = { onay = false; Temizleyici.temizle(ctx) },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
                shape = RoundedCornerShape(14.dp),
            ) { Text("Kalıcı sil") }
        },
        dismissButton = { TextButton(onClick = { onay = false }) { Text("Vazgeç") } },
    )
}

@Composable
private fun TaramaKarti(durum: Temizleyici.Durum, sayi: Int, bayt: Long) {
    val ctx = LocalContext.current
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Brush.linearGradient(HrnPalet.BaslikDegrade)).padding(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(15.dp)).background(Color(0x33FFFFFF)), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.CleaningServices, null, tint = Color.White)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                val baslik = when (durum) {
                    is Temizleyici.Durum.Taraniyor -> "Taranıyor…"
                    is Temizleyici.Durum.Temizleniyor -> "Temizleniyor…"
                    Temizleyici.Durum.Hazir -> if (sayi == 0) "Her şey temiz" else "${boyutYazi(bayt)} temizlenebilir"
                    Temizleyici.Durum.Bos -> "Depoyu tara"
                }
                val alt = when (durum) {
                    is Temizleyici.Durum.Taraniyor -> "${durum.klasor} klasöre bakıldı"
                    is Temizleyici.Durum.Temizleniyor -> "${durum.yapilan} / ${durum.toplam}"
                    Temizleyici.Durum.Hazir -> "$sayi öğe bulundu" + if (Temizleyici.sonTarama > 0) " · ${tarihYazi(Temizleyici.sonTarama)}" else ""
                    Temizleyici.Durum.Bos -> "Çöp, boş dosya ve klasörler, önizleme önbelleği"
                }
                Text(baslik, color = Color.White, style = MaterialTheme.typography.titleLarge)
                Text(alt, color = Color(0xDDFFFFFF), style = MaterialTheme.typography.bodyMedium)
            }
            when (durum) {
                is Temizleyici.Durum.Taraniyor -> FilledTonalButton(onClick = { Temizleyici.durdur() }, shape = RoundedCornerShape(14.dp)) { Text("Durdur") }
                is Temizleyici.Durum.Temizleniyor -> {}
                else -> Button(
                    onClick = { Temizleyici.tara(ctx) }, shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = HrnPalet.Civit),
                ) { Icon(Icons.Filled.Search, null); Spacer(Modifier.width(6.dp)); Text(if (durum == Temizleyici.Durum.Bos) "Tara" else "Yeniden tara") }
            }
        }
        if (durum is Temizleyici.Durum.Taraniyor || durum is Temizleyici.Durum.Temizleniyor) {
            Spacer(Modifier.height(16.dp))
            val oran = (durum as? Temizleyici.Durum.Temizleniyor)?.let { if (it.toplam == 0) 0f else it.yapilan.toFloat() / it.toplam }
            if (oran != null) LinearProgressIndicator(progress = { oran }, Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)), color = Color.White, trackColor = Color(0x40FFFFFF))
            else LinearProgressIndicator(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)), color = Color.White, trackColor = Color(0x40FFFFFF))
        }
    }
}

private fun LazyListScope.kategori(t: TemizlikTuru, l: List<Aday>, acik: Boolean, kapaliKume: Set<TemizlikTuru>, secimDisi: Set<String>, onAcKapa: () -> Unit) {
    item(key = "k:" + t.name) {
        val renk = MaterialTheme.colorScheme
        val kapali = t in kapaliKume
        val seciliSayi = remember(l, kapali, secimDisi) { if (kapali) 0 else l.count { it.yol !in secimDisi } }
        val toplam = remember(l) { l.sumOf { it.boyut } }
        val durum = when (seciliSayi) { 0 -> ToggleableState.Off; l.size -> ToggleableState.On; else -> ToggleableState.Indeterminate }
        val donus by animateFloatAsState(if (acik) 180f else 0f, label = "ok")
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(renk.surfaceContainer).border(1.dp, renk.outlineVariant, RoundedCornerShape(20.dp))) {
            Row(Modifier.fillMaxWidth().clickable(onClick = onAcKapa).padding(start = 4.dp, end = 12.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                TriStateCheckbox(durum, onClick = { Temizleyici.kategoriDegistir(t, hepsiSecili = durum == ToggleableState.On) })
                Box(Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(t.renk().copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
                    Icon(t.ikon(), null, tint = t.renk())
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(t.baslik, style = MaterialTheme.typography.titleMedium)
                    Text("${l.size} öğe · ${boyutYazi(toplam)}" + (if (seciliSayi in 1 until l.size) " · $seciliSayi seçili" else ""), style = MaterialTheme.typography.bodySmall, color = renk.primary, fontWeight = FontWeight.Medium)
                }
                Icon(Icons.Filled.ExpandMore, if (acik) "Kapat" else "Aç", Modifier.rotate(donus), tint = renk.onSurfaceVariant)
            }
            Text(t.aciklama, style = MaterialTheme.typography.bodySmall, color = renk.onSurfaceVariant, modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp))
        }
    }
    if (acik) items(l, key = { "a:" + it.yol }) { a -> AdaySatiri(a) }
}

@Composable
private fun AdaySatiri(a: Aday) {
    val renk = MaterialTheme.colorScheme
    val secili = Temizleyici.secili(a)
    val oge = remember(a) { Oge(a.yol, a.ad, a.klasor, a.boyut, a.tarih) }
    Row(
        Modifier.fillMaxWidth().padding(start = 12.dp).clip(RoundedCornerShape(14.dp))
            .clickable { Temizleyici.adayDegistir(a) }
            .padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(secili, onCheckedChange = null, modifier = Modifier.padding(horizontal = 8.dp))
        OgeSimgesi(oge, Modifier.size(38.dp), RoundedCornerShape(11.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(onbellekAdi(a), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                goreliYol(a.yol).substringBeforeLast('/').ifEmpty { "/" } + (if (a.boyut > 0) "  ·  " + boyutYazi(a.boyut) else ""),
                style = MaterialTheme.typography.bodySmall, color = renk.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun onbellekAdi(a: Aday): String = if (a.tur != TemizlikTuru.ONBELLEK) a.ad else when (a.ad) {
    "acilan" -> "Açılan dosya kopyaları"
    "paylas" -> "Paylaşım kopyaları"
    "kamera" -> "Kamera taslakları"
    else -> a.ad
}

@Composable
private fun KorunanBilgisi() {
    val renk = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(top = 6.dp).clip(RoundedCornerShape(18.dp)).background(renk.surfaceContainerHigh).padding(16.dp)) {
        Icon(Icons.Filled.Shield, null, tint = renk.primary)
        Spacer(Modifier.width(12.dp))
        Text(
            "Hiç dokunulmayanlar: .nomedia dosyaları, Android/data ve Android/obb, Pen+ defterleri ve Creativity+ tasarımları, HRN DOC+ çöp kutuları, DCIM/Download gibi standart klasörler ve başka uygulamaların gizli ayar klasörleri. Galeri çöpü 1 günden yeni ise listelenmez. Arka plan taraması yalnız sayar ve bildirim atar, kendi kendine hiçbir şey silmez.",
            style = MaterialTheme.typography.bodySmall, color = renk.onSurfaceVariant,
        )
    }
}

@Composable
private fun IzinGerekli() {
    val ctx = LocalContext.current
    val renk = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(renk.surfaceContainer).border(1.dp, renk.outlineVariant, RoundedCornerShape(24.dp)).padding(22.dp)) {
        Text("Tüm dosyalara erişim izni gerekiyor", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        Text("Temizleyici depoyu tarayabilmek için bu izne ihtiyaç duyar. Dosyaların cihazında kalır.", style = MaterialTheme.typography.bodyMedium, color = renk.onSurfaceVariant)
        Spacer(Modifier.height(14.dp))
        Button(onClick = {
            val i = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + ctx.packageName))
            runCatching { ctx.startActivity(i) }.onFailure { runCatching { ctx.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) } }
        }, shape = RoundedCornerShape(14.dp)) { Icon(Icons.Filled.LockOpen, null); Spacer(Modifier.width(8.dp)); Text("İzin ver") }
    }
}

// =====================================================================
// Uygulama denetimi
// =====================================================================

private enum class DenetimListe(val etiket: String) { UYGULAMA("Kurulu uygulamalar"), APK("APK dosyaları") }

@Composable
private fun DenetimSekmesi() {
    val ctx = LocalContext.current
    val renk = MaterialTheme.colorScheme
    var liste by rememberSaveable { mutableStateOf(DenetimListe.UYGULAMA) }
    var sistemGoster by rememberSaveable { mutableStateOf(false) }
    val playProtect = remember { UygulamaDenetimi.playProtectVar(ctx) }
    // ilk açılışta ve uygulama bilgisi / Dosyalar'dan dönünce (liste eskidiyse) denetler
    LaunchedEffect(AppState.resumeTick) { UygulamaDenetimi.gerekirseDenetle(ctx) }

    val uygulamalar = UygulamaDenetimi.uygulamalar
    val gorunen = remember(uygulamalar, sistemGoster) { uygulamalar?.filter { sistemGoster || (!it.sistem && !it.bizim) } }
    val apkler = UygulamaDenetimi.apkler

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 48.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "uyari") {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(renk.primaryContainer).padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Policy, null, tint = renk.onPrimaryContainer)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        "Bu bir virüs tarayıcısı değildir; riskli izin ve kaynakları gösterir. Asıl koruma için Google Play Protect açık kalsın.",
                        style = MaterialTheme.typography.bodyMedium, color = renk.onPrimaryContainer, modifier = Modifier.weight(1f),
                    )
                }
                Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (playProtect) FilledTonalButton(onClick = { UygulamaDenetimi.playProtectAc(ctx) }, shape = RoundedCornerShape(14.dp)) {
                        Icon(Icons.Filled.VerifiedUser, null); Spacer(Modifier.width(6.dp)); Text("Play Protect ayarları")
                    }
                    OutlinedButton(onClick = { UygulamaDenetimi.denetle(ctx) }, enabled = !UygulamaDenetimi.calisiyor, shape = RoundedCornerShape(14.dp)) {
                        Icon(Icons.Filled.Refresh, null); Spacer(Modifier.width(6.dp)); Text("Yeniden denetle")
                    }
                }
                Text("Denetim cihazda yapılır, hiçbir bilgi gönderilmez.", style = MaterialTheme.typography.labelSmall, color = renk.onPrimaryContainer.copy(alpha = 0.75f), modifier = Modifier.padding(top = 8.dp))
            }
        }
        item(key = "secim") {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                for (l in DenetimListe.entries) {
                    val sayi = if (l == DenetimListe.UYGULAMA) gorunen?.size else apkler?.size
                    FilterChip(liste == l, { liste = l }, { Text(l.etiket + (sayi?.let { " ($it)" } ?: "")) }, shape = RoundedCornerShape(12.dp), modifier = Modifier.padding(end = 8.dp))
                }
                Spacer(Modifier.weight(1f))
            }
            if (liste == DenetimListe.UYGULAMA) Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { sistemGoster = !sistemGoster }.padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Sistem uygulamalarını ve HRN DOC+'ı göster", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Switch(sistemGoster, { sistemGoster = it })
            }
        }
        if (UygulamaDenetimi.calisiyor) item(key = "yukleniyor") { LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 8.dp)) }
        UygulamaDenetimi.hata?.let { h -> item(key = "hata") { Text(h, color = renk.error, style = MaterialTheme.typography.bodySmall) } }

        if (liste == DenetimListe.UYGULAMA) {
            val l = gorunen
            if (l != null) {
                item(key = "ozet") { SeviyeOzeti(remember(l) { l.map { it.sonuc.seviye } }) }
                items(l, key = { "u:" + it.veri.paket }) { u -> UygulamaSatiri(u) }
            }
        } else {
            val l = apkler
            if (l != null) {
                if (l.isEmpty()) item(key = "apkBos") { BosDurum(Icons.Filled.Android, "Cihazda APK dosyası bulunamadı") }
                else {
                    item(key = "apkOzet") { SeviyeOzeti(remember(l) { l.map { it.sonuc.seviye } }) }
                    items(l, key = { "a:" + it.dosya.absolutePath }) { a -> ApkSatiri(a) }
                }
            }
        }
    }
}

@Composable
private fun SeviyeOzeti(l: List<RiskSeviyesi>) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (s in RiskSeviyesi.entries.reversed()) {
            val n = l.count { it == s }
            Row(Modifier.clip(RoundedCornerShape(12.dp)).background(s.renk().copy(alpha = 0.13f)).padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(s.renk()))
                Spacer(Modifier.width(6.dp))
                Text("${s.etiket}: $n", style = MaterialTheme.typography.labelLarge, color = s.renk())
            }
        }
    }
}

@Composable
private fun SeviyeRozeti(s: RiskSeviyesi) {
    Box(Modifier.clip(RoundedCornerShape(10.dp)).background(s.renk().copy(alpha = 0.15f)).padding(horizontal = 10.dp, vertical = 4.dp)) {
        Text(s.etiket, style = MaterialTheme.typography.labelMedium, color = s.renk(), fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun Nedenler(l: List<String>) {
    Column(Modifier.padding(top = 6.dp)) {
        for (n in l) Row(Modifier.padding(vertical = 1.dp)) {
            Text("•", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(14.dp))
            Text(n, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun UygulamaSatiri(u: UygulamaSonucu) {
    val ctx = LocalContext.current
    val renk = MaterialTheme.colorScheme
    val simge by produceState<ImageBitmap?>(UygulamaSimgeleri.hazir(u.veri.paket), u.veri.paket) {
        if (value == null) value = withContext(Dispatchers.IO) { UygulamaSimgeleri.al(ctx, u.veri.paket) }
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(renk.surfaceContainer)
            .clickable { UygulamaDenetimi.uygulamaBilgisi(ctx, u.veri.paket) }.padding(14.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
            simge?.let { Image(it, null, Modifier.fillMaxSize()) } ?: Icon(Icons.Filled.Android, null, tint = HrnPalet.Apk)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(u.veri.ad, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                Spacer(Modifier.width(8.dp))
                SeviyeRozeti(u.sonuc.seviye)
            }
            Text(u.veri.kaynak.ad + (if (u.surum.isNotBlank()) "  ·  " + u.surum else ""), style = MaterialTheme.typography.bodySmall, color = renk.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Nedenler(u.sonuc.nedenler)
        }
        Icon(Icons.Filled.ChevronRight, "Uygulama bilgisi", tint = renk.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp))
    }
}

@Composable
private fun ApkSatiri(a: ApkSonucu) {
    val renk = MaterialTheme.colorScheme
    val oge = remember(a) { Oge(a.dosya.absolutePath, a.dosya.name, false, a.boyut, a.tarih) }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(renk.surfaceContainer)
            .clickable {
                // dosyanın klasörünü Dosyalar'da aç: oradan silebilir ya da taşıyabilir (dönünce liste yenilenir)
                UygulamaDenetimi.bayat = true
                a.dosya.parentFile?.let { DosyaDurum.klasoreGit(it) }
                Kabuk.bolum = KabukBolum.DOSYALAR
            }.padding(14.dp),
        verticalAlignment = Alignment.Top,
    ) {
        OgeSimgesi(oge, Modifier.size(44.dp), RoundedCornerShape(12.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(a.veri?.ad ?: a.dosya.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                Spacer(Modifier.width(8.dp))
                SeviyeRozeti(a.sonuc.seviye)
            }
            Text(
                listOfNotNull(a.dosya.name, a.surum.takeIf { it.isNotBlank() }, a.kuruluDurum.takeIf { it.isNotBlank() }, boyutYazi(a.boyut)).joinToString("  ·  "),
                style = MaterialTheme.typography.bodySmall, color = renk.primary, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(goreliYol(a.dosya.absolutePath).substringBeforeLast('/'), style = MaterialTheme.typography.bodySmall, color = renk.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Nedenler(a.sonuc.nedenler)
        }
        Icon(Icons.Filled.FolderOpen, "Klasörünü aç", tint = renk.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp))
    }
}

/** Uygulama simgeleri: bellekte küçük önbellek. */
private object UygulamaSimgeleri {
    private val onbellek = android.util.LruCache<String, ImageBitmap>(160)
    fun hazir(paket: String): ImageBitmap? = onbellek.get(paket)
    fun al(ctx: android.content.Context, paket: String): ImageBitmap? = onbellek.get(paket) ?: runCatching {
        val px = (44 * ctx.resources.displayMetrics.density).toInt().coerceAtLeast(48)
        ctx.packageManager.getApplicationIcon(paket).toBitmap(px, px).asImageBitmap()
    }.getOrNull()?.also { onbellek.put(paket, it) }
}
