package com.hydrabon.murekkep

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** Renk uyumu modları (renk çarkındaki dizilişe göre). */
enum class Harmony(val label: String, val why: String) {
    TAMAMLAYICI("Tamamlayıcı", "Çarkta tam karşıdaki renk: en güçlü zıtlık, vurgu için."),
    ANALOG("Analog", "Çarkta yan yana renkler: sakin, doğal bir uyum."),
    UCLU("Üçlü", "Çarkta eşit aralıklı üç renk: canlı ama dengeli."),
    TEK("Tek renk tonları", "Aynı rengin açık-koyu tonları: sade ve şık."),
}

/** Saf renk hesapları (Android'e bağımlı değil). */
object ColorMath {
    fun hsv(c: Int): FloatArray {
        val r = ((c shr 16) and 0xFF) / 255f; val g = ((c shr 8) and 0xFF) / 255f; val b = (c and 0xFF) / 255f
        val mx = maxOf(r, g, b); val mn = minOf(r, g, b); val d = mx - mn
        var h = when {
            d == 0f -> 0f
            mx == r -> 60f * (((g - b) / d) % 6f)
            mx == g -> 60f * ((b - r) / d + 2f)
            else -> 60f * ((r - g) / d + 4f)
        }
        if (h < 0) h += 360f
        return floatArrayOf(h, if (mx == 0f) 0f else d / mx, mx)
    }

    fun fromHsv(h0: Float, s: Float, v: Float, alpha: Int = 255): Int {
        val h = ((h0 % 360f) + 360f) % 360f
        val c = v.coerceIn(0f, 1f) * s.coerceIn(0f, 1f)
        val x = c * (1 - kotlin.math.abs((h / 60f) % 2f - 1))
        val m = v.coerceIn(0f, 1f) - c
        val (r, g, b) = when ((h / 60f).toInt()) {
            0 -> Triple(c, x, 0f); 1 -> Triple(x, c, 0f); 2 -> Triple(0f, c, x)
            3 -> Triple(0f, x, c); 4 -> Triple(x, 0f, c); else -> Triple(c, 0f, x)
        }
        fun ch(f: Float) = ((f + m) * 255f + 0.5f).toInt().coerceIn(0, 255)
        return (alpha shl 24) or (ch(r) shl 16) or (ch(g) shl 8) or ch(b)
    }

    /** Temel renk + uyum modu → uyumlu renkler (temel dahil, ilk eleman temel). */
    fun harmony(base: Int, mode: Harmony): List<Int> {
        val (h, s, v) = hsv(base).let { Triple(it[0], it[1], it[2]) }
        return when (mode) {
            Harmony.TAMAMLAYICI -> listOf(base, fromHsv(h + 180, s, v))
            Harmony.ANALOG -> listOf(base, fromHsv(h - 30, s, v), fromHsv(h + 30, s, v))
            Harmony.UCLU -> listOf(base, fromHsv(h + 120, s, v), fromHsv(h + 240, s, v))
            Harmony.TEK -> listOf(base, fromHsv(h, s * 0.55f, minOf(1f, v + 0.25f)), fromHsv(h, s, v * 0.6f), fromHsv(h, s * 0.25f, minOf(1f, v + 0.4f)))
        }
    }

    fun hueOffsets(mode: Harmony): FloatArray = when (mode) {
        Harmony.TAMAMLAYICI -> floatArrayOf(0f, 180f)
        Harmony.ANALOG -> floatArrayOf(0f, -30f, 30f)
        Harmony.UCLU -> floatArrayOf(0f, 120f, 240f)
        Harmony.TEK -> floatArrayOf(0f)
    }

    /**
     * Palet üretici: 5 renk. Kilitli olanlar (null olmayan) korunur; diğerleri rastgele bir temel ton ve
     * uyum moduna göre yeniden üretilir: koyu, ana, uyum 1, uyum 2, açık.
     */
    fun generate(locked: List<Int?>, rnd: Random = Random.Default): List<Int> {
        val anchor = locked.firstOrNull { it != null }
        val baseH = anchor?.let { hsv(it)[0] } ?: rnd.nextFloat() * 360f
        val mode = Harmony.entries[rnd.nextInt(Harmony.entries.size)]
        val offs = when (mode) {
            Harmony.TAMAMLAYICI -> listOf(0f, 180f, 200f)
            Harmony.ANALOG -> listOf(0f, -30f, 30f)
            Harmony.UCLU -> listOf(0f, 120f, 240f)
            Harmony.TEK -> listOf(0f, 0f, 0f)
        }
        val s = 0.55f + rnd.nextFloat() * 0.35f
        val fresh = listOf(
            fromHsv(baseH + offs[0], 0.35f + rnd.nextFloat() * 0.3f, 0.16f + rnd.nextFloat() * 0.12f),
            fromHsv(baseH + offs[0], s, 0.75f + rnd.nextFloat() * 0.2f),
            fromHsv(baseH + offs[1], s * (if (mode == Harmony.TEK) 0.5f else 1f), 0.7f + rnd.nextFloat() * 0.25f),
            fromHsv(baseH + offs[2], s * (if (mode == Harmony.TEK) 0.3f else 0.8f), 0.85f + rnd.nextFloat() * 0.15f),
            fromHsv(baseH + offs[0], 0.04f + rnd.nextFloat() * 0.1f, 0.95f + rnd.nextFloat() * 0.05f),
        )
        return List(5) { locked.getOrNull(it) ?: fresh[it] }
    }

    /** Göreli parlaklık (WCAG kontrast için). */
    fun luminance(c: Int): Double {
        fun ch(v: Int): Double { val s = v / 255.0; return if (s <= 0.03928) s / 12.92 else Math.pow((s + 0.055) / 1.055, 2.4) }
        return 0.2126 * ch((c shr 16) and 0xFF) + 0.7152 * ch((c shr 8) and 0xFF) + 0.0722 * ch(c and 0xFF)
    }

    fun contrast(a: Int, b: Int): Double { val la = luminance(a); val lb = luminance(b); return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05) }
}

/**
 * Renk çarkı: açı = ton, merkeze uzaklık = doygunluk. Uyum modu varsa uyumlu tonlar da küçük halkalarla gösterilir.
 * Parlaklık ayrı kaydırıcıdadır.
 */
@Composable
fun ColorWheel(hue: Float, sat: Float, value: Float, harmony: Harmony?, size: Dp, onChange: (Float, Float) -> Unit) {
    fun pick(o: Offset, w: Float, h: Float) {
        val cx = w / 2; val cy = h / 2; val r = min(w, h) / 2
        val dx = o.x - cx; val dy = o.y - cy
        var a = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
        if (a < 0) a += 360f
        onChange(a, (hypot(dx, dy) / r).coerceIn(0f, 1f))
    }
    Canvas(
        Modifier.size(size)
            .pointerInput(Unit) { detectTapGestures { pick(it, this.size.width.toFloat(), this.size.height.toFloat()) } }
            .pointerInput(Unit) { detectDragGestures { ch, _ -> ch.consume(); pick(ch.position, this.size.width.toFloat(), this.size.height.toFloat()) } }
    ) {
        val r = min(this.size.width, this.size.height) / 2
        val c = Offset(this.size.width / 2, this.size.height / 2)
        drawCircle(Brush.sweepGradient((0..6).map { Color.hsv((it * 60f) % 360f, 1f, 1f) }, c), r, c)
        drawCircle(Brush.radialGradient(listOf(Color.White, Color.White.copy(alpha = 0f)), c, r), r, c)
        if (value < 1f) drawCircle(Color.Black.copy(alpha = 1f - value), r, c)
        fun mark(h: Float, s: Float, main: Boolean) {
            val a = Math.toRadians(h.toDouble())
            val p = Offset(c.x + (cos(a) * s * r).toFloat(), c.y + (sin(a) * s * r).toFloat())
            drawCircle(Color.White, if (main) 11f * density / 1.5f else 8f * density / 1.5f, p, style = Stroke(3f * density / 1.5f))
            drawCircle(Color.Black.copy(alpha = 0.5f), if (main) 13f * density / 1.5f else 10f * density / 1.5f, p, style = Stroke(1f * density / 1.5f))
        }
        if (harmony != null) for (off in ColorMath.hueOffsets(harmony).drop(1)) mark(hue + off, sat, false)
        mark(hue, sat, true)
    }
}
