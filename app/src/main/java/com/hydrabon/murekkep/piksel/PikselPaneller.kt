package com.hydrabon.murekkep.piksel

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hydrabon.murekkep.HrnPalet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/*
 * Tuvalin yanındaki paneller: Çizim Okulu dersi (kartlar → prova → ödev) ve rehberli karakter (adım adım + Kontrol et).
 * Çizerken açık kalır; kartlar kısa, her kartta oynayan örnek ve dokunarak cevaplanan soru var.
 */

// =====================================================================
// Ortak: soru kutusu, kontrol sonucu
// =====================================================================

@Composable
fun SoruKutusu(s: Soru, anahtar: String) {
    val renk = MaterialTheme.colorScheme
    var secilen by remember(anahtar) { mutableStateOf(-1) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(renk.surfaceContainerHigh).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.HelpOutline, null, tint = renk.primary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(s.soru, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        }
        s.secenekler.forEachIndexed { i, sec ->
            val dogru = i == s.dogru
            val zemin by animateColorAsState(
                when { secilen < 0 -> renk.surfaceContainer; dogru -> HrnPalet.Basari.copy(alpha = 0.22f); i == secilen -> renk.error.copy(alpha = 0.18f); else -> renk.surfaceContainer },
                label = "secenek",
            )
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(zemin).clickable(enabled = secilen < 0) { secilen = i }.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("${'A' + i}", style = MaterialTheme.typography.labelLarge, color = renk.primary, modifier = Modifier.width(20.dp))
                Text(sec, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                if (secilen >= 0 && dogru) Icon(Icons.Filled.Check, "Doğru", tint = HrnPalet.Basari)
                if (secilen == i && !dogru) Icon(Icons.Filled.Close, "Yanlış", tint = renk.error)
            }
        }
        if (secilen >= 0) {
            Text(if (secilen == s.dogru) "Doğru! " + s.aciklama else s.aciklama, style = MaterialTheme.typography.bodySmall, color = renk.onSurfaceVariant)
            TextButton(onClick = { secilen = -1 }) { Text("Yeniden dene") }
        }
    }
}

@Composable
fun KontrolListesi(s: KontrolSonucu) {
    val renk = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .background(if (s.gecti) HrnPalet.Basari.copy(alpha = 0.12f) else renk.error.copy(alpha = 0.10f)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(if (s.gecti) "Geçti!" else "Biraz daha", style = MaterialTheme.typography.titleSmall, color = if (s.gecti) HrnPalet.Basari else renk.error)
        for (m in s.maddeler.sortedBy { when (it.seviye) { Seviye.HATA -> 0; Seviye.UYARI -> 1; Seviye.TAMAM -> 2 } }) {
            Row(verticalAlignment = Alignment.Top) {
                Icon(
                    when (m.seviye) { Seviye.HATA -> Icons.Filled.Error; Seviye.UYARI -> Icons.Filled.Warning; Seviye.TAMAM -> Icons.Filled.CheckCircle },
                    null, Modifier.size(18.dp),
                    tint = when (m.seviye) { Seviye.HATA -> renk.error; Seviye.UYARI -> Color(0xFFE0A100); Seviye.TAMAM -> HrnPalet.Basari },
                )
                Spacer(Modifier.width(6.dp))
                Text(m.metin + if (m.pikseller.isNotEmpty()) " (tuvalde kırmızıyla işaretli)" else "", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

/** Kontrol et: sonucu döndürür, sorunlu pikselleri tuvalde işaretler ve ilk sorunlu kareye gider. */
fun kontrolEt(d: PikselDurum, k: KontrolKurali): KontrolSonucu {
    val s = Kontrol.calistir(d.proje, k)
    d.isaretler = s.isaretler
    s.isaretler.firstOrNull()?.let { if (it[0] in d.proje.kareler.indices && s.isaretler.none { m -> m[0] == d.proje.aktifKare }) d.proje.aktifKare = it[0] }
    d.yenile()
    return s
}

/** Açık projeyi kaydedip başka Pixel+ dosyasına geçer. */
private suspend fun projeyeGec(d: PikselDurum, p: PikselProje, f: File) {
    if (d.degisti) PikselDepo.kaydetSirayla(d.proje.kaydetMetin(), d.dosya)
    if (!f.exists()) { val m = p.kaydetMetin(); withContext(Dispatchers.IO) { PikselDepo.kaydetSirayla(m, f) } }
    d.degistir(p, f)
}

// =====================================================================
// Çizim Okulu
// =====================================================================

@Composable
fun DersPaneli(d: PikselDurum, dersId: String?, onDersSec: (String?) -> Unit, onAktarGiris: ((() -> Unit) -> Unit), onMesaj: (String) -> Unit) {
    val renk = MaterialTheme.colorScheme
    val dersler by produceState<List<Ders>?>(null) { value = withContext(Dispatchers.IO) { PikselDepo.dersler() } }
    val liste = dersler ?: run { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }; return }
    val ders = liste.firstOrNull { it.id == dersId }
    if (ders == null) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Çizim Okulu", style = MaterialTheme.typography.titleMedium)
            Text("Bir ders seç; kartlar burada, tuvalin yanında açık kalır.", style = MaterialTheme.typography.bodySmall, color = renk.onSurfaceVariant)
            for (x in liste) DersSatiri(x) { onDersSec(x.id) }
        }
        return
    }
    DersIcerigi(d, ders, onGeri = { onDersSec(null) }, onAktarGiris = onAktarGiris, onMesaj = onMesaj)
}

@Composable
fun DersSatiri(x: Ders, onClick: () -> Unit) {
    val renk = MaterialTheme.colorScheme
    val bitti = PikselDepo.dersBitti(x.id); val gonderildi = PikselDepo.odevGonderildi(x.id)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(renk.surfaceContainer).clickable(onClick = onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(34.dp).clip(CircleShape).background(if (bitti) HrnPalet.Basari else renk.primary.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
            if (bitti) Icon(Icons.Filled.Check, null, tint = Color.White) else Text("${x.sira}", color = renk.primary, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(x.baslik, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            Text(x.hedef, style = MaterialTheme.typography.bodySmall, color = renk.onSurfaceVariant, maxLines = 2)
        }
        if (gonderildi) Rozet("ödev gönderildi", HrnPalet.Basari)
        else { val k = PikselDepo.dersKart(x.id); if (k > 0 && !bitti) Rozet("${k + 1}/${x.kartlar.size + 2}") }
    }
}

@Composable
private fun DersIcerigi(d: PikselDurum, ders: Ders, onGeri: () -> Unit, onAktarGiris: ((() -> Unit) -> Unit), onMesaj: (String) -> Unit) {
    val renk = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val toplam = ders.kartlar.size + 2 // kartlar + prova + ödev
    var i by remember(ders.id) { mutableIntStateOf(PikselDepo.dersKart(ders.id).coerceIn(0, toplam - 1)) }
    var sonuc by remember(ders.id) { mutableStateOf<KontrolSonucu?>(null) }
    var gonderiliyor by remember { mutableStateOf(false) }
    var gonderildi by remember(ders.id) { mutableStateOf(PikselDepo.odevGonderildi(ders.id)) }
    fun git(j: Int) {
        i = j.coerceIn(0, toplam - 1); PikselDepo.dersKartSec(ders.id, i)
        if (i == toplam - 1) PikselDepo.dersBittiSec(ders.id, true)
    }
    val kaydirma = rememberScrollState()
    LaunchedEffect(i) { kaydirma.scrollTo(0) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 8.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onGeri) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Ders listesi") }
            Column(Modifier.weight(1f)) {
                Text("Ders ${ders.sira}", style = MaterialTheme.typography.labelSmall, color = renk.primary)
                Text(ders.baslik, style = MaterialTheme.typography.titleSmall, maxLines = 2)
            }
            Text("${i + 1}/$toplam", style = MaterialTheme.typography.labelMedium, color = renk.onSurfaceVariant)
        }
        LinearProgressIndicator({ (i + 1f) / toplam }, Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp))
        Column(Modifier.weight(1f).verticalScroll(kaydirma).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            when {
                i < ders.kartlar.size -> {
                    val k = ders.kartlar[i]
                    Text(k.baslik, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    for (m in k.metin) Row { Text("•  ", color = renk.primary); Text(m, style = MaterialTheme.typography.bodyLarge) }
                    OrnekOynatici(k.ornek, yukseklik = 170)
                    k.soru?.let { SoruKutusu(it, "${ders.id}-$i") }
                }
                i == ders.kartlar.size -> {
                    Text("Prova", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("Dersin özeti tek soruda. Cevabı hatırlıyor musun?", style = MaterialTheme.typography.bodyMedium, color = renk.onSurfaceVariant)
                    ders.prova?.let { SoruKutusu(it, "${ders.id}-prova") }
                }
                else -> {
                    val o = ders.odev
                    if (o == null) Text("Bu dersin ödevi yok.")
                    else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Assignment, null, tint = renk.primary); Spacer(Modifier.width(6.dp))
                            Text("Ödev: ${o.baslik}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        for (m in o.metin) Row { Text("•  ", color = renk.primary); Text(m, style = MaterialTheme.typography.bodyLarge) }
                        Text(
                            "${o.genislik}x${o.yukseklik} · ${o.kareSayisi} kare · ${o.sureMs} ms" + if (o.etiketler.isNotEmpty()) " · " + o.etiketler.joinToString { it.ad } else "",
                            style = MaterialTheme.typography.labelMedium, color = renk.onSurfaceVariant,
                        )
                        val odevAcik = d.proje.gorev == "ders:${ders.id}"
                        if (!odevAcik) Button(onClick = {
                            scope.launch {
                                val f = PikselDepo.odevDosyasi(ders.id)
                                val (p, dosya) = withContext(Dispatchers.IO) {
                                    if (f != null) runCatching { PikselDepo.ac(f) to f }.getOrNull() else null
                                } ?: run {
                                    val yeni = Icerik.odevProjesi(ders, o, withContext(Dispatchers.IO) { PikselDepo.oyunPaleti() })
                                    val yf = withContext(Dispatchers.IO) { PikselDepo.yeniDosya("Ödev ${ders.sira} - ${o.baslik}", PikselDepo.okulKlasoru) }
                                    yeni.ad = "Ödev ${ders.sira} - ${o.baslik}"
                                    yeni to yf
                                }
                                PikselDepo.odevDosyasiSec(ders.id, dosya)
                                projeyeGec(d, p, dosya)
                                onMesaj("Ödev tuvali açıldı: ${o.genislik}x${o.yukseklik}, ${o.kareSayisi} kare")
                            }
                        }, shape = RoundedCornerShape(14.dp)) { Icon(Icons.Filled.OpenInNew, null); Text(" Ödevi aç") }
                        else {
                            Rozet("Ödev tuvali açık", HrnPalet.Basari)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { sonuc = kontrolEt(d, o.kontrol) }) { Icon(Icons.Filled.FactCheck, null); Text(" Kontrol et") }
                                Button(enabled = !gonderiliyor, onClick = {
                                    gonderiliyor = true
                                    val p = d.proje
                                    scope.launchCatching({ gonderiliyor = false; onMesaj("Gönderilemedi: $it (dosyalar Pixel+/Çıktı'da)") }) {
                                        val (png, json) = withContext(Dispatchers.IO) { PikselDepo.ciktiUret(p, o.ad) }
                                        val bitince = { PikselDepo.odevGonderildiSec(ders.id); gonderildi = true; gonderiliyor = false }
                                        val c = PikselDepo.aktarCerezi
                                        if (c == null) { gonderiliyor = false; onAktarGiris { gonderTekrar(scope, listOf(png, json), AktarIstemcisi.KLASOR_ODEV, onMesaj) { bitince() } }; return@launchCatching }
                                        try {
                                            withContext(Dispatchers.IO) { PikselDepo.aktaraYukle(c, listOf(png, json), AktarIstemcisi.KLASOR_ODEV) }
                                            bitince(); onMesaj("Ödev gönderildi: Aktar → \"${AktarIstemcisi.KLASOR_ODEV}\"")
                                        } catch (e: OturumYok) {
                                            PikselDepo.aktarCerezi = null; gonderiliyor = false
                                            onAktarGiris { gonderTekrar(scope, listOf(png, json), AktarIstemcisi.KLASOR_ODEV, onMesaj) { bitince() } }
                                        }
                                    }
                                }) { Icon(Icons.Filled.Send, null); Text(" Ödevi gönder") }
                            }
                            if (gonderiliyor) LinearProgressIndicator(Modifier.fillMaxWidth())
                            sonuc?.let { KontrolListesi(it) }
                        }
                        if (gonderildi) Rozet("Ödev gönderildi", HrnPalet.Basari)
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { PikselDepo.dersSifirla(ders.id); git(0) }) { Icon(Icons.Filled.Replay, null); Text(" Baştan") }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = { git(i - 1) }, enabled = i > 0) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Önceki kart") }
            Button(onClick = { git(i + 1) }, enabled = i < toplam - 1, shape = RoundedCornerShape(14.dp)) { Text(if (i < ders.kartlar.size) "Geç" else "Ödeve geç"); Icon(Icons.AutoMirrored.Filled.ArrowForward, null) }
        }
    }
}

// =====================================================================
// Rehberli karakter
// =====================================================================

@Composable
fun RehberPaneli(
    d: PikselDurum, rehberId: String, onReferans: () -> Unit, onPiksele: () -> Unit,
    onAktarGiris: ((() -> Unit) -> Unit), onMesaj: (String) -> Unit,
) {
    val renk = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val r by produceState<Rehber?>(null, rehberId) { value = withContext(Dispatchers.IO) { PikselDepo.rehber(rehberId) } }
    val rr = r ?: run { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }; return }
    val n = rr.adimlar.size
    var adim by remember(rehberId) { mutableIntStateOf(PikselDepo.rehberAdim(rehberId).coerceIn(0, n - 1)) }
    var gecen by remember(rehberId) { mutableStateOf(PikselDepo.rehberGecen(rehberId)) }
    var sonuc by remember(rehberId, adim) { mutableStateOf<KontrolSonucu?>(null) }
    var gonderiliyor by remember { mutableStateOf(false) }
    var gonderildi by remember(rehberId) { mutableStateOf(PikselDepo.rehberGonderildi(rehberId)) }
    fun git(j: Int) { adim = j.coerceIn(0, n - 1); PikselDepo.rehberAdimSec(rehberId, adim); d.isaretler = emptyList(); d.yenile() }
    val a = rr.adimlar[adim]
    val kaydirma = rememberScrollState()
    LaunchedEffect(adim) { kaydirma.scrollTo(0) }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(rr.karakter, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Rozet("${rr.zorluk} · ${rr.genislik}x${rr.yukseklik} · ≤${rr.renkSiniri} renk")
            }
            Row(Modifier.padding(vertical = 8.dp).horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                rr.adimlar.forEachIndexed { j, x ->
                    val gecti = j in gecen
                    Box(
                        Modifier.padding(end = 6.dp).clip(RoundedCornerShape(10.dp))
                            .background(when { j == adim -> renk.primary; gecti -> HrnPalet.Basari.copy(alpha = 0.2f); else -> renk.surfaceContainerHigh })
                            .clickable { git(j) }.padding(horizontal = 9.dp, vertical = 5.dp),
                    ) {
                        Text((if (gecti) "✓ " else "${j + 1}. ") + x.baslik, style = MaterialTheme.typography.labelMedium, color = if (j == adim) renk.onPrimary else renk.onSurface)
                    }
                }
            }
        }
        Column(Modifier.weight(1f).verticalScroll(kaydirma).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Adım ${adim + 1}/$n: ${a.baslik}", style = MaterialTheme.typography.labelLarge, color = renk.primary)
            Text(a.yonerge, style = MaterialTheme.typography.titleMedium)
            if (a.tarif.isNotBlank()) Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(renk.tertiary.copy(alpha = 0.10f)).padding(10.dp),
            ) {
                Icon(Icons.Filled.Person, null, tint = renk.tertiary, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
                Text(a.tarif, style = MaterialTheme.typography.bodyMedium)
            }
            if (a.kontrol.kareSayisi != null && a.kontrol.kareSayisi.last > 1) Text("Alttaki şeritte \"Kareyi kopyala\" ile kare ekle, sonra kopyada değişikliği yap. Onion skin önceki kareyi soluk gösterir.", style = MaterialTheme.typography.bodySmall, color = renk.onSurfaceVariant)
            if (a.kontrol.paletRenk != null) Text("Palet şeridindeki \"+\" ile renk ekle. Uzun basınca düzenle/sırala/sil.", style = MaterialTheme.typography.bodySmall, color = renk.onSurfaceVariant)
            sonuc?.let { KontrolListesi(it) }
            Text("Örnek: ${rr.ornekAd}", style = MaterialTheme.typography.labelMedium, color = renk.onSurfaceVariant)
            OrnekOynatici(a.ornek, yukseklik = 190)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onReferans) { Icon(Icons.Filled.Image, null); Text(" Referans resmi") }
                OutlinedButton(onClick = onPiksele) { Icon(Icons.Filled.GridOn, null); Text(" Piksele çevir") }
            }
            if (adim == n - 1 && (adim in gecen)) {
                HorizontalDivider()
                Text("Karakter bitti!", style = MaterialTheme.typography.titleSmall, color = HrnPalet.Basari)
                Button(enabled = !gonderiliyor, onClick = {
                    gonderiliyor = true
                    val p = d.proje
                    scope.launchCatching({ gonderiliyor = false; onMesaj("Gönderilemedi: $it (dosyalar Pixel+/Çıktı'da)") }) {
                        val (png, json) = withContext(Dispatchers.IO) { PikselDepo.ciktiUret(p, "rehber-" + rr.karakter) }
                        val bitince = { PikselDepo.rehberGonderildiSec(rehberId); gonderildi = true; gonderiliyor = false }
                        val c = PikselDepo.aktarCerezi
                        if (c == null) { gonderiliyor = false; onAktarGiris { gonderTekrar(scope, listOf(png, json), AktarIstemcisi.KLASOR_ODEV, onMesaj) { bitince() } }; return@launchCatching }
                        try {
                            withContext(Dispatchers.IO) { PikselDepo.aktaraYukle(c, listOf(png, json), AktarIstemcisi.KLASOR_ODEV) }
                            bitince(); onMesaj("Gönderildi: Aktar → \"${AktarIstemcisi.KLASOR_ODEV}\"")
                        } catch (e: OturumYok) {
                            PikselDepo.aktarCerezi = null; gonderiliyor = false
                            onAktarGiris { gonderTekrar(scope, listOf(png, json), AktarIstemcisi.KLASOR_ODEV, onMesaj) { bitince() } }
                        }
                    }
                }) { Icon(Icons.Filled.Send, null); Text(" Gönder (Çizim Okulu Ödev)") }
                if (gonderildi) Rozet("Gönderildi", HrnPalet.Basari)
            }
            Spacer(Modifier.height(4.dp))
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = {
                    val s = kontrolEt(d, a.kontrol)
                    sonuc = s
                    if (s.gecti) { PikselDepo.rehberGecti(rehberId, adim); gecen = gecen + adim }
                }, Modifier.weight(1f), shape = RoundedCornerShape(14.dp)) { Icon(Icons.Filled.FactCheck, null); Text(" Kontrol et") }
                Spacer(Modifier.width(8.dp))
                OutlinedButton(onClick = { git(adim + 1) }, enabled = adim < n - 1, shape = RoundedCornerShape(14.dp)) {
                    Text(if (adim in gecen) "Sonraki" else "Geç"); Icon(Icons.AutoMirrored.Filled.ArrowForward, null)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { PikselDepo.rehberSifirla(rehberId); PikselDepo.rehberDosyasiSec(rehberId, d.dosya); gecen = emptySet(); gonderildi = false; git(0) }) { Icon(Icons.Filled.Replay, null); Text(" Baştan başla") }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { git(adim - 1) }, enabled = adim > 0) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null); Text(" Önceki adım") }
            }
        }
    }
}
