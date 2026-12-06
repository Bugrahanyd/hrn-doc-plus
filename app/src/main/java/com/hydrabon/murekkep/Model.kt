package com.hydrabon.murekkep

import android.graphics.RectF
import androidx.ink.brush.Brush
import androidx.ink.brush.SelfOverlap
import androidx.ink.brush.StockBrushes
import androidx.ink.strokes.Stroke
import androidx.ink.strokes.StrokeInput
import java.util.concurrent.atomic.AtomicLong

/** Kalem türleri. Kod numarası dosyaya yazılır, değiştirme. */
enum class PenKind(val code: Int, val label: String) {
    DOLMA(0, "Dolma kalem"),
    TUKENMEZ(1, "Tükenmez"),
    FOSFORLU(2, "Fosforlu");

    companion object {
        fun of(code: Int) = entries.firstOrNull { it.code == code } ?: DOLMA
    }
}

enum class Tool { KALEM, FOSFORLU, SILGI, KEMENT, LAZER }

enum class EraserMode { CIZGI, KISMI }

enum class PaperTemplate(val label: String) { BOS("Boş"), CIZGILI("Çizgili"), KARELI("Kareli"), NOKTALI("Noktalı"), CORNELL("Cornell"), PDF("PDF") }

enum class PaperColor(val label: String, val argb: Int, val lineArgb: Int, val dark: Boolean) {
    BEYAZ("Beyaz", 0xFFFFFFFF.toInt(), 0xFFC5D0DE.toInt(), false),
    KREM("Krem", 0xFFFBF5E6.toInt(), 0xFFD9CDB0.toInt(), false),
    GRI("Gri", 0xFFEDEEF0.toInt(), 0xFFC4C8CF.toInt(), false),
    KOYU("Koyu", 0xFF22252A.toInt(), 0xFF3B4048.toInt(), true),
}

object Brushes {
    private val pen by lazy { StockBrushes.pressurePen() }
    private val marker by lazy { StockBrushes.marker() }
    private val highlighter by lazy { StockBrushes.highlighter(SelfOverlap.DISCARD) }

    fun make(kind: PenKind, color: Int, size: Float): Brush {
        val family = when (kind) {
            PenKind.DOLMA -> pen
            PenKind.TUKENMEZ -> marker
            PenKind.FOSFORLU -> highlighter
        }
        val c = if (kind == PenKind.FOSFORLU) (color and 0x00FFFFFF) or (0x66 shl 24) else color
        return Brush.createWithColorIntArgb(family, c, size.coerceIn(0.3f, 300f), 0.08f)
    }
}

private val seqCounter = AtomicLong(System.currentTimeMillis() * 10)

/** "Yazıya çevir" ile oluşan düz yazı satırı. size: yazı boyu (sayfa biriminde). */
class TextItem(val text: String, val size: Float)

/**
 * Bir sayfadaki tek çizgi. Koordinatlar sayfanın kendi biriminde (genişlik 1000).
 * text doluysa bu bir yazı satırıdır: stroke yalnız yazının kutusunun çevresidir (çizilmez),
 * böylece kement, taşıma, silme ve geri al yazıyla da aynı yoldan çalışır.
 */
class InkStroke(
    val stroke: Stroke,
    val kind: PenKind,
    val color: Int,
    val size: Float,
    val seq: Long = seqCounter.incrementAndGet(),
    val createdAt: Long = System.currentTimeMillis(),
    val text: TextItem? = null,
) {
    val bounds: RectF = computeBounds()
    val inputCount get() = stroke.inputs.size

    private fun computeBounds(): RectF {
        val r = RectF(Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE)
        val box = try { stroke.shape.computeBoundingBox() } catch (_: Throwable) { null }
        if (box != null) {
            r.set(box.xMin, box.yMin, box.xMax, box.yMax)
        } else {
            val tmp = StrokeInput()
            for (i in 0 until stroke.inputs.size) {
                stroke.inputs.populate(i, tmp)
                r.union(tmp.x, tmp.y)
            }
            r.inset(-size, -size)
        }
        return r
    }

    /** Yazı satırının kutusu (sol üst köşe = kutu çevresinin ilk noktası). */
    val textBox: RectF by lazy {
        val r = RectF(Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE)
        val tmp = StrokeInput()
        for (i in 0 until stroke.inputs.size) { stroke.inputs.populate(i, tmp); r.union(tmp.x, tmp.y) }
        r
    }

    fun points(): FloatArray {
        val n = stroke.inputs.size
        val out = FloatArray(n * 2)
        val tmp = StrokeInput()
        for (i in 0 until n) {
            stroke.inputs.populate(i, tmp)
            out[i * 2] = tmp.x; out[i * 2 + 1] = tmp.y
        }
        return out
    }
}

/** Sayfa: boyut, şablon ve çizgiler. */
class Page(
    val id: String,
    var width: Float,
    var height: Float,
    var template: PaperTemplate,
    var paper: PaperColor,
    var pdfIndex: Int = -1,
) {
    val strokes = ArrayList<InkStroke>()
    @Volatile var loaded = false
    @Volatile var loading = false
    var dirty = false

    fun sortStrokes() = strokes.sortBy { it.seq }
}

data class Recording(val file: String, val start: Long, var durationMs: Long)

fun newId(): String = java.lang.Long.toString(System.nanoTime() xor (Math.random() * Long.MAX_VALUE).toLong(), 36).trimStart('-').take(10)

object PageSize {
    const val W = 1000f
    const val A4H = 1414f
}
