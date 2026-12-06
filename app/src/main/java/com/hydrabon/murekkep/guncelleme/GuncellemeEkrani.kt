package com.hydrabon.murekkep.guncelleme

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.hydrabon.murekkep.BuildConfig
import com.hydrabon.murekkep.HrnPalet
import com.hydrabon.murekkep.dosyalar.boyutYazi

/** Dosyalar ekranının üstünde: "Güncelleme var: 2.x" kartı. */
@Composable
fun GuncellemeKarti(modifier: Modifier = Modifier) {
    val b = Guncelleme.bekleyen
    AnimatedVisibility(b != null && !Guncelleme.kartKapali, modifier = modifier, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
        val v = b ?: return@AnimatedVisibility
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).clip(RoundedCornerShape(20.dp))
                .background(Brush.linearGradient(HrnPalet.BaslikDegrade)).clickable { Guncelleme.diyalog = true }
                .padding(start = 16.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(Color(0x33FFFFFF)), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.SystemUpdate, null, tint = Color.White, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Güncelleme var: ${v.versionName}", color = Color.White, style = MaterialTheme.typography.titleSmall)
                Text(v.notlar.lineSequence().firstOrNull { it.isNotBlank() } ?: "HRN DOC+'ın yeni sürümü hazır", color = Color(0xDDFFFFFF), style = MaterialTheme.typography.bodySmall, maxLines = 1)
            }
            TextButton(onClick = { Guncelleme.diyalog = true }) { Text("Güncelle", color = Color.White) }
            IconButton(onClick = { Guncelleme.kartKapali = true }) { Icon(Icons.Filled.Close, "Kapat", tint = Color(0xCCFFFFFF)) }
        }
    }
}

/** Sol paneldeki rozet satırı. */
@Composable
fun GuncellemePanelSatiri() {
    val b = Guncelleme.bekleyen ?: return
    val renk = MaterialTheme.colorScheme
    Row(
        Modifier.padding(horizontal = 12.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp))
            .background(renk.tertiary.copy(alpha = 0.14f)).clickable { Guncelleme.diyalog = true }.padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.SystemUpdate, null, tint = renk.tertiary)
        Spacer(Modifier.width(12.dp))
        Text("Güncelleme var: ${b.versionName}", style = MaterialTheme.typography.titleSmall, color = renk.tertiary, modifier = Modifier.weight(1f))
    }
}

/** Notlar → indirme ilerlemesi → doğrulama → kurulum. Kabukta tek yerde çizilir. */
@Composable
fun GuncellemeDiyalogu() {
    if (!Guncelleme.diyalog) return
    val ctx = LocalContext.current
    val b = Guncelleme.bekleyen
    val d = Guncelleme.indirme
    val calisiyor = d is Guncelleme.Indirme.Iniyor || d == Guncelleme.Indirme.Dogrulaniyor || d == Guncelleme.Indirme.Kuruluyor
    AlertDialog(
        onDismissRequest = { if (!calisiyor) { Guncelleme.diyalog = false; Guncelleme.hataTemizle() } },
        icon = { Icon(Icons.Filled.SystemUpdate, null) },
        title = { Text(if (b != null) "HRN DOC+ ${b.versionName}" else "Güncelleme") },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                if (b == null) Text("Şu an bekleyen güncelleme yok.")
                else {
                    Text("Şu anki sürüm: ${BuildConfig.VERSION_NAME}" + (if (b.boyut > 0) "  ·  İndirme: ${boyutYazi(b.boyut)}" else ""), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (b.notlar.isNotBlank()) {
                        Spacer(Modifier.height(12.dp))
                        Text("Yenilikler", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(4.dp))
                        Text(b.notlar, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                Spacer(Modifier.height(14.dp))
                when (d) {
                    is Guncelleme.Indirme.Iniyor -> {
                        val oran = if (d.toplam > 0) (d.inen.toFloat() / d.toplam).coerceIn(0f, 1f) else null
                        if (oran != null) LinearProgressIndicator(progress = { oran }, Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)))
                        else LinearProgressIndicator(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)))
                        Spacer(Modifier.height(6.dp))
                        Text("İndiriliyor: ${boyutYazi(d.inen)}" + (if (d.toplam > 0) " / ${boyutYazi(d.toplam)}" else ""), style = MaterialTheme.typography.bodySmall)
                    }
                    Guncelleme.Indirme.Dogrulaniyor -> { LinearProgressIndicator(Modifier.fillMaxWidth()); Spacer(Modifier.height(6.dp)); Text("Doğrulanıyor (SHA-256, paket adı, imza)…", style = MaterialTheme.typography.bodySmall) }
                    Guncelleme.Indirme.Kuruluyor -> { LinearProgressIndicator(Modifier.fillMaxWidth()); Spacer(Modifier.height(6.dp)); Text("Kurulum başlatılıyor; sistem onay penceresi açılacak.", style = MaterialTheme.typography.bodySmall) }
                    Guncelleme.Indirme.IzinBekleniyor -> Text("Açılan sayfada \"Bu kaynaktan izin ver\"i aç ve geri dön; kurulum kendiliğinden sürer.", style = MaterialTheme.typography.bodySmall)
                    is Guncelleme.Indirme.Hata -> Text(d.mesaj, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    Guncelleme.Indirme.Bos -> Text("Dosya indirilip doğrulanır, sonra sistemin kurulum onayı açılır. Notların ve dosyaların silinmez.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        confirmButton = {
            when {
                d is Guncelleme.Indirme.Iniyor -> TextButton(onClick = { Guncelleme.iptalEt() }) { Text("İptal") }
                calisiyor -> {}
                b != null -> Button(onClick = { Guncelleme.guncelle(ctx) }, shape = RoundedCornerShape(14.dp)) { Text(if (d is Guncelleme.Indirme.Hata) "Yeniden dene" else "Güncelle") }
                else -> {}
            }
        },
        dismissButton = {
            if (!calisiyor) TextButton(onClick = { Guncelleme.diyalog = false; Guncelleme.hataTemizle() }) { Text("Sonra") }
        },
    )
}

/** Ayarlar → Hakkında içindeki bölüm. */
@Composable
fun GuncellemeAyari() {
    if (!Guncelleme.etkin) return
    val ctx = LocalContext.current
    val renk = MaterialTheme.colorScheme
    Spacer(Modifier.height(10.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton(onClick = { Guncelleme.denetle(ctx) }, enabled = Guncelleme.denetim != Guncelleme.Denetim.Suruyor, shape = RoundedCornerShape(14.dp)) {
            Icon(Icons.Filled.SystemUpdate, null); Spacer(Modifier.width(8.dp)); Text("Güncellemeleri denetle")
        }
        Spacer(Modifier.width(12.dp))
        when (val d = Guncelleme.denetim) {
            Guncelleme.Denetim.Suruyor -> CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            Guncelleme.Denetim.Guncel -> Text("Güncelsin", style = MaterialTheme.typography.bodyMedium, color = HrnPalet.Basari)
            is Guncelleme.Denetim.Var -> TextButton(onClick = { Guncelleme.diyalog = true }) { Text("${d.bilgi.versionName} hazır · Güncelle") }
            is Guncelleme.Denetim.Hata -> Text(d.mesaj, style = MaterialTheme.typography.bodySmall, color = renk.error, modifier = Modifier.weight(1f))
            Guncelleme.Denetim.Yok -> Guncelleme.bekleyen?.let { TextButton(onClick = { Guncelleme.diyalog = true }) { Text("${it.versionName} hazır · Güncelle") } }
        }
    }
}
