package com.hydrabon.murekkep

import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import androidx.ink.brush.InputToolType
import androidx.ink.strokes.MutableStrokeInputBatch
import androidx.ink.strokes.Stroke
import androidx.ink.strokes.StrokeInput
import com.google.android.gms.tasks.Task
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognition
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModel
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognitionModelIdentifier
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognizer
import com.google.mlkit.vision.digitalink.recognition.DigitalInkRecognizerOptions
import com.google.mlkit.vision.digitalink.recognition.Ink
import com.google.mlkit.vision.digitalink.recognition.RecognitionContext
import com.google.mlkit.vision.digitalink.recognition.WritingArea
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.max
import kotlin.math.min

/** Düz yazı satırlarının ölçüsü ve çizimi (ekran, küçük resim ve PDF'te aynı). */
object TextDraw {
    private val typeface: Typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply { this.typeface = TextDraw.typeface }

    private fun paintFor(size: Float, color: Int): Paint = paint.apply { textSize = size; this.color = color }

    /** Kutunun üstünden yazının taban çizgisine uzaklık (size boyunda). */
    fun ascent(size: Float): Float = -paintFor(size, 0).fontMetrics.ascent

    fun lineHeight(size: Float): Float { val fm = paintFor(size, 0).fontMetrics; return fm.descent - fm.ascent }

    fun width(text: String, size: Float): Float = paintFor(size, 0).measureText(text)

    /** Yazının gerçek mürekkep sınırı (taban çizgisine göre), size boyunda. */
    fun glyphBounds(text: String, size: Float): Rect = Rect().also { paintFor(size, 0).getTextBounds(text, 0, text.length, it) }

    /** Tuval sayfa birimindeyse m = null; ekrandaysa sayfa→ekran matrisi. */
    fun draw(c: Canvas, s: InkStroke, m: Matrix? = null) {
        val t = s.text ?: return
        val box = s.textBox
        c.save()
        if (m != null) c.concat(m)
        c.drawText(t.text, box.left, box.top + ascent(t.size), paintFor(t.size, s.color))
        c.restore()
    }

    /** Yazı satırı nesnesi: kutusunun çevresinden geçen görünmez bir çizgi + yazı. */
    fun makeItem(text: String, size: Float, left: Float, top: Float, color: Int, kind: PenKind = PenKind.TUKENMEZ): InkStroke? {
        val w = max(width(text, size), size * 0.3f)
        val h = lineHeight(size)
        val batch = MutableStrokeInputBatch()
        val corners = listOf(left to top, left + w to top, left + w to top + h, left to top + h, left to top)
        var t = 0L
        for (k in 0 until corners.size - 1) {
            val (x0, y0) = corners[k]; val (x1, y1) = corners[k + 1]
            val n = 10
            for (j in 0 until n) {
                val f = j.toFloat() / n
                runCatching { batch.add(InputToolType.STYLUS, x0 + (x1 - x0) * f, y0 + (y1 - y0) * f, t, StrokeInput.NO_STROKE_UNIT_LENGTH, 0.5f, StrokeInput.NO_TILT, StrokeInput.NO_ORIENTATION) }
                t += 2
            }
        }
        if (batch.size < 2) return null
        val brushSize = 0.3f
        return InkStroke(Stroke(Brushes.make(kind, color, brushSize), batch), kind, color, brushSize, text = TextItem(text, size))
    }

    /**
     * El yazısının kapladığı kutuya (sayfa biriminde) göre yazıyı yerleştirir:
     * harflerin gerçek yüksekliği kutunun yüksekliğine, alt ve sol kenarı kutunun alt ve sol kenarına oturur.
     */
    fun fitToBox(text: String, box: RectF, color: Int): InkStroke? {
        val ref = 100f
        val g = glyphBounds(text, ref)
        val gh = if (g.height() > 0) g.height().toFloat() else ref * 0.7f
        val size = (ref * box.height() / gh).coerceIn(8f, 600f)
        val k = size / ref
        val baseline = box.bottom - g.bottom * k
        val left = box.left - g.left * k
        return makeItem(text, size, left, baseline - ascent(size), color)
    }
}

/** El yazısını cihazda tanır (Google ML Kit). Model bir kez internetten iner, sonra internetsiz çalışır. */
object Handwriting {
    class NoModelException(msg: String) : Exception(msg)

    private var recognizer: DigitalInkRecognizer? = null
    var languageTag: String? = null
        private set

    private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { cont ->
        addOnSuccessListener { cont.resume(it) }
        addOnFailureListener { cont.resumeWithException(it) }
        addOnCanceledListener { cont.cancel() }
    }

    /** Önce Türkçe, olmazsa İngilizce model. Model yoksa indirir (onDownload çağrılır). */
    private suspend fun client(onDownload: () -> Unit): DigitalInkRecognizer {
        recognizer?.let { return it }
        val mgr = RemoteModelManager.getInstance()
        var lastError: Throwable? = null
        for (tag in listOf("tr", "en-US")) {
            val id = runCatching { DigitalInkRecognitionModelIdentifier.fromLanguageTag(tag) }.getOrNull() ?: continue
            val model = DigitalInkRecognitionModel.builder(id).build()
            try {
                if (!mgr.isModelDownloaded(model).await()) {
                    onDownload()
                    mgr.download(model, DownloadConditions.Builder().build()).await()
                }
                val r = DigitalInkRecognition.getClient(DigitalInkRecognizerOptions.builder(model).build())
                recognizer = r; languageTag = tag
                return r
            } catch (t: Throwable) {
                lastError = t
            }
        }
        throw NoModelException(
            "Yazı modeli indirilemedi. İlk kullanımda bir kez internet gerekiyor (yaklaşık 20 MB). İnternete bağlanıp tekrar dene." +
                (lastError?.message?.let { "\n($it)" } ?: "")
        )
    }

    /** Seçili çizgileri satırlara ayırır (yukarıdan aşağı). Fosforlu ve zaten yazı olanlar dışarıda kalır. */
    fun splitLines(strokes: List<InkStroke>): List<List<InkStroke>> {
        val ink = strokes.filter { it.text == null && it.kind != PenKind.FOSFORLU && it.inputCount > 0 }
        if (ink.isEmpty()) return emptyList()
        class Line(var top: Float, var bottom: Float) { val items = ArrayList<InkStroke>() }
        val lines = ArrayList<Line>()
        // Büyük çizgiler önce yerleşsin ki noktalar (i, ü, ş) doğru satıra düşsün.
        for (s in ink.sortedByDescending { it.bounds.height() }) {
            val b = s.bounds
            val cy = b.centerY()
            val hit = lines.firstOrNull { cy >= it.top && cy <= it.bottom }
                ?: lines.firstOrNull { l -> val ov = min(l.bottom, b.bottom) - max(l.top, b.top); ov > 0.5f * min(l.bottom - l.top, b.height()) }
            if (hit != null) {
                hit.items += s
                // Satır, yalnız orta kısmını kapsayacak kadar büyüsün (alt/üst uzantılar komşu satırı yutmasın).
                if (s.bounds.height() > 0.6f * (hit.bottom - hit.top)) { hit.top = min(hit.top, b.top); hit.bottom = max(hit.bottom, b.bottom) }
            } else lines += Line(b.top, b.bottom).also { it.items += s }
        }
        return lines.sortedBy { it.top }.map { l -> l.items.sortedWith(compareBy({ it.createdAt }, { it.seq })) }
    }

    /** Çizgilerin noktalarından (fırça kalınlığı hariç) kutu. */
    fun inkBox(strokes: List<InkStroke>): RectF {
        val r = RectF(Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE)
        for (s in strokes) { val p = s.points(); for (i in 0 until p.size / 2) r.union(p[i * 2], p[i * 2 + 1]) }
        return r
    }

    private fun toInk(strokes: List<InkStroke>): Ink {
        val ink = Ink.builder()
        val tmp = StrokeInput()
        var lastT = 0L
        for (s in strokes) {
            val sb = Ink.Stroke.builder()
            val n = s.stroke.inputs.size
            for (i in 0 until n) {
                s.stroke.inputs.populate(i, tmp)
                var t = s.createdAt + tmp.elapsedTimeMillis
                if (t <= lastT) t = lastT + 1
                lastT = t
                sb.addPoint(Ink.Point.create(tmp.x, tmp.y, t))
            }
            ink.addStroke(sb.build())
        }
        return ink.build()
    }

    /** Her satır için aday metinler (en iyisi başta). */
    suspend fun recognize(lines: List<List<InkStroke>>, onDownload: () -> Unit): List<List<String>> {
        val r = client(onDownload)
        return lines.map { line ->
            val box = inkBox(line)
            val ctx = RecognitionContext.builder().setPreContext("").setWritingArea(WritingArea(max(1f, box.width()), max(1f, box.height()))).build()
            val res = r.recognize(toInk(line), ctx).await()
            res.candidates.map { it.text }.filter { it.isNotBlank() }.distinct()
        }
    }
}
