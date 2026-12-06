package com.hydrabon.murekkep

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Eski sabit koyu renkler: yalnız hep koyu kalan tam ekranlar (Creativity+ tasarım editörü, kalem testi) kullanır.
// Pen+ kütüphanesi, editör çubukları, görüntüleyici ve pencereler HrnTema'dan (MaterialTheme.colorScheme) renk alır.
val Bg = Color(0xFF16181C)
val Bar = Color(0xFF1F2227)
val Accent = Color(0xFF6EA8FF)
val Muted = Color(0xFF9AA3AF)

/** Şu anki tema koyu mu (arayüz kabuğu için; defter sayfasını etkilemez). */
@Composable
fun temaKoyu(): Boolean = MaterialTheme.colorScheme.background.luminance() < 0.5f

/** Kendi çizdiğimiz silgi simgesi (Material setinde yok). */
val EraserIcon: ImageVector by lazy {
    ImageVector.Builder("silgi", 24.dp, 24.dp, 24f, 24f).addPath(
        pathData = addPathNodes("M15.1,3.3L20.7,8.9C21.3,9.5 21.3,10.4 20.7,11L11.6,20H6.6L3.3,16.7C2.7,16.1 2.7,15.2 3.3,14.6L13,3.3C13.6,2.7 14.5,2.7 15.1,3.3ZM5,15.6L8,18.6H10.8L14,15.4L9.1,10.5ZM13,20H21V22H11Z"),
        fill = SolidColor(Color.White),
    ).build()
}

val Palette = listOf(
    0xFF000000, 0xFF424242, 0xFF9E9E9E, 0xFFFFFFFF, 0xFF1B1B1F, 0xFF5D4037,
    0xFFD32F2F, 0xFFE91E63, 0xFFFF80AB, 0xFFEF6C00, 0xFFFFAB40, 0xFFFFEB3B,
    0xFF2E7D32, 0xFF7CFC5A, 0xFF00897B, 0xFF4FC3F7, 0xFF1F4FD1, 0xFF283593,
    0xFF7B1FA2, 0xFFB388FF, 0xFF795548, 0xFFC0A060, 0xFF00BCD4, 0xFF8BC34A,
).map { it.toInt() }

@Composable
fun ColorDot(color: Int, selected: Boolean, size: Int = 26, onClick: () -> Unit) {
    Box(
        Modifier.size((size + 10).dp).clip(CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(size.dp).clip(CircleShape).background(Color(color))
                .border(if (selected) 2.5.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape)
        )
    }
}

/** HSV seçicili renk penceresi. */
@Composable
fun ColorPickerDialog(initial: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val hsv = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(initial, it) } }
    var h by remember { mutableFloatStateOf(hsv[0]) }
    var s by remember { mutableFloatStateOf(hsv[1]) }
    var v by remember { mutableFloatStateOf(hsv[2]) }
    var picked by remember { mutableStateOf(initial) }
    fun fromHsv() { picked = android.graphics.Color.HSVToColor(floatArrayOf(h, s, v)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { Button(onClick = { onPick(picked) }, shape = RoundedCornerShape(14.dp)) { Text("Seç") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } },
        title = { Text("Renk") },
        text = {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(56.dp).clip(RoundedCornerShape(16.dp)).background(Color(picked)).border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp)))
                    Spacer(Modifier.width(12.dp))
                    Text("#%06X".format(picked and 0xFFFFFF), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(10.dp))
                for (row in Palette.chunked(8)) {
                    Row { for (c in row) ColorDot(c, c == picked, 24) { picked = c; android.graphics.Color.colorToHSV(c, hsv); h = hsv[0]; s = hsv[1]; v = hsv[2] } }
                }
                Spacer(Modifier.height(8.dp))
                Text("Ton", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(Brush.horizontalGradient((0..6).map { Color.hsv(it * 60f % 360f, 1f, 1f) })))
                Slider(value = h, onValueChange = { h = it; fromHsv() }, valueRange = 0f..359f)
                Text("Doygunluk", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Slider(value = s, onValueChange = { s = it; fromHsv() })
                Text("Parlaklık", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Slider(value = v, onValueChange = { v = it; fromHsv() })
            }
        },
    )
}

/** Kalınlık penceresi: canlı önizleme. */
@Composable
fun SizeDialog(title: String, initial: Float, range: ClosedFloatingPointRange<Float>, color: Int, onDismiss: () -> Unit, onPick: (Float) -> Unit) {
    var value by remember { mutableFloatStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { Button(onClick = { onPick(value) }, shape = RoundedCornerShape(14.dp)) { Text("Tamam") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } },
        title = { Text(title) },
        text = {
            Column {
                Box(Modifier.fillMaxWidth().height(70.dp).clip(RoundedCornerShape(16.dp)).background(Color.White).border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.fillMaxWidth().height(70.dp)) {
                        val px = value * 0.6f * density
                        drawLine(Color(color), Offset(30f, size.height / 2), Offset(size.width - 30f, size.height / 2), strokeWidth = px.coerceAtLeast(1f), cap = androidx.compose.ui.graphics.StrokeCap.Round)
                    }
                }
                Text("%.1f".format(value), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
                Slider(value = value, onValueChange = { value = it }, valueRange = range)
            }
        },
    )
}

@Composable
fun SizeDot(size: Float, max: Float, selected: Boolean, color: Int, onClick: () -> Unit) {
    val koyu = temaKoyu()
    Box(
        Modifier.size(36.dp).clip(CircleShape).clickable(onClick = onClick)
            .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent),
        contentAlignment = Alignment.Center,
    ) {
        val d = (4 + 16 * (size / max).coerceIn(0f, 1f)).dp
        // yalnız önizleme noktası: zeminde kaybolacak renkler gri gösterilir (kalemin rengi değişmez)
        val c = Color(color or 0xFF000000.toInt())
        val l = c.luminance()
        Box(Modifier.size(d).clip(CircleShape).background(if (koyu && l < 0.15f) Color(0xFFDDDDDD) else if (!koyu && l > 0.9f) Color(0xFF9AA3B2) else c))
    }
}

fun Int.asColor() = Color(this)
fun Color.argb() = toArgb()

@Composable
fun SectionDivider() {
    Box(Modifier.padding(horizontal = 6.dp).width(1.dp).height(28.dp).background(MaterialTheme.colorScheme.outlineVariant))
}

@Composable
fun Pill(text: String, modifier: Modifier = Modifier, color: Color = Color.Unspecified, onClick: (() -> Unit)? = null) {
    val renk = MaterialTheme.colorScheme
    val zemin = if (color == Color.Unspecified) renk.surfaceContainerHigh.copy(alpha = 0.94f) else color
    Box(
        modifier.shadow(3.dp, RoundedCornerShape(50)).clip(RoundedCornerShape(50)).background(zemin)
            .let { if (onClick != null) it.clickable(onClick = onClick) else it }
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) { Text(text, color = if (color == Color.Unspecified) renk.onSurface else Color.White, fontSize = 13.sp, style = MaterialTheme.typography.labelLarge) }
}

val RowGap = Arrangement.spacedBy(2.dp)
