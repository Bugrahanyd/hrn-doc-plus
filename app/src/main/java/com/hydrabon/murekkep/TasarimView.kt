package com.hydrabon.murekkep

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.RectF
import android.graphics.Shader
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.LruCache
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class DTool(val label: String, val tip: String) {
    SEC("Seç", "Seç: nesneye dokun, sürükle; köşelerden boyutlandır, üstteki yuvarlakla döndür."),
    KALEM("Kalem", "Kalem: serbest çiz. Çizip kalemi bekletirsen şekil düzgün vektöre döner."),
    SEKIL("Şekil", "Şekil: sürükleyerek çiz. Shift basılıyken kare/daire olur, Alt ile ortadan büyür."),
    YAZI("Yazı", "Yazı: tuvale dokun, yaz. Var olan yazıya dokunursan düzenlenir."),
    DAMLALIK("Damlalık", "Damlalık: tuvalden renk alır. Seçili nesne varsa o renge boyanır."),
    INSA("Şekil oluşturucu", "Şekil oluşturucu: üst üste binen şekilleri seç, kalemle parçaların üstünden geç: birleşir. Alt basılıyken geçersen o parça silinir."),
}

enum class ShapeType(val label: String) { RECT("Dikdörtgen"), ELLIPSE("Elips"), POLYGON("Çokgen"), STAR("Yıldız"), LINE("Çizgi") }
enum class Overlay(val label: String) { YOK("Kapalı"), ALTIN("Altın oran"), LOGO("Logo ızgarası") }

/** Yazı penceresi isteği: yeni yazı (x,y) ya da var olanı düzenle (id). */
data class TextReq(val id: String?, val x: Float, val y: Float)

/** Compose'un izlediği tasarım durumu. */
class DesignUi {
    var tool by mutableStateOf(DTool.SEC)
    var shapeType by mutableStateOf(ShapeType.RECT)
    var fillColor by mutableIntStateOf(0xFF3D8BFF.toInt())
    var strokeColor by mutableIntStateOf(0)
    var strokeW by mutableFloatStateOf(0f)
    var penColor by mutableIntStateOf(0xFF1B1B1F.toInt())
    var penSize by mutableFloatStateOf(10f)
    var streamline by mutableFloatStateOf(0.45f)
    var grid by mutableStateOf(false)
    var overlay by mutableStateOf(Overlay.YOK)
    var showGuides by mutableStateOf(true)
    var canUndo by mutableStateOf(false)
    var canRedo by mutableStateOf(false)
    var version by mutableIntStateOf(0)
    var selVersion by mutableIntStateOf(0)
    var activeLayer by mutableStateOf("")
    var message by mutableStateOf<String?>(null)
    var textReq by mutableStateOf<TextReq?>(null)
    var shift by mutableStateOf(false)
    var alt by mutableStateOf(false)
    var zoomPct by mutableIntStateOf(100)
}

@SuppressLint("ViewConstructor")
class DesignView(
    context: Context,
    val doc: DesignDoc,
    private val settings: Settings,
    val ui: DesignUi,
) : View(context) {
    private val density = resources.displayMetrics.density
    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    @Volatile private var released = false
    var onEvent: (String) -> Unit = {}

    // --- görünüm: ekran = dünya * zoom + off ---
    private var zoom = 1f
    private var offX = 0f
    private var offY = 0f
    private var initialized = false
    private fun wx(sx: Float) = (sx - offX) / zoom
    private fun wy(sy: Float) = (sy - offY) / zoom
    private fun sx(wx: Float) = wx * zoom + offX
    private fun sy(wy: Float) = wy * zoom + offY

    // --- geçmiş ---
    private val undoStack = ArrayDeque<DSnap>()
    private val redoStack = ArrayDeque<DSnap>()
    private var mergeKey: String? = null
    private var mergeTime = 0L

    // --- seçim ---
    val selection = LinkedHashSet<String>()

    // --- resimler ---
    private val images = object : LruCache<String, Bitmap>(64 * 1024 * 1024) { override fun sizeOf(key: String, value: Bitmap) = value.byteCount }
    val imageFn: (String) -> Bitmap? = { name -> images.get(name) ?: DRender.loadImage(doc, name)?.also { images.put(name, it) } }

    init {
        setBackgroundColor(0xFF2A2D33.toInt())
        isFocusable = true
        ui.activeLayer = doc.layers.last().id
    }

    // ================= belge yardımcıları =================

    private fun layerIndex(id: String) = doc.layers.indexOfFirst { it.id == id }
    val activeLayer: DLayer get() = doc.layers.firstOrNull { it.id == ui.activeLayer } ?: doc.layers.last()
    fun layerOfObj(id: String): DLayer? = doc.layers.firstOrNull { l -> l.objects.any { it.id == id } }

    /** Seçili nesneler, alttan üste sırayla. */
    fun selectedObjs(): List<DObj> = if (selection.isEmpty()) emptyList() else doc.layers.flatMap { l -> l.objects.filter { it.id in selection } }

    private fun editable(l: DLayer) = l.visible && !l.locked

    private fun snap() = DSnap(doc.layers, doc.bg, ui.activeLayer)

    /** Belgeyi değiştirir; tek adımda geri alınır. merge: aynı anahtarla 1,5 sn içinde gelenler tek adım sayılır (kaydırıcılar). */
    fun commit(layers: List<DLayer>, bg: Int? = doc.bg, event: String? = null, merge: String? = null) {
        val now = SystemClock.uptimeMillis()
        if (!(merge != null && merge == mergeKey && now - mergeTime < 1500)) {
            undoStack.addLast(snap())
            if (undoStack.size > 200) undoStack.removeFirst()
        }
        mergeKey = merge; mergeTime = now
        redoStack.clear()
        doc.layers = layers; doc.bg = bg
        afterChange()
        event?.let { onEvent(it) }
    }

    private fun afterChange() {
        // silinmiş nesneleri seçimden çıkar
        val ids = doc.layers.flatMap { l -> l.objects.map { it.id } }.toHashSet()
        selection.retainAll(ids)
        if (doc.layers.none { it.id == ui.activeLayer }) ui.activeLayer = doc.layers.last().id
        ui.canUndo = undoStack.isNotEmpty(); ui.canRedo = redoStack.isNotEmpty()
        ui.version++; ui.selVersion++
        piecesKey = -1
        scheduleSave()
        invalidate()
    }

    fun undo() {
        val s = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(snap())
        doc.layers = s.layers; doc.bg = s.bg; ui.activeLayer = s.active
        mergeKey = null
        afterChange()
        performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
        onEvent("geri")
    }

    fun redo() {
        val s = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(snap())
        doc.layers = s.layers; doc.bg = s.bg; ui.activeLayer = s.active
        mergeKey = null
        afterChange()
        performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
        onEvent("ileri")
    }

    private fun replaceObjs(map: Map<String, DObj>): List<DLayer> =
        doc.layers.map { l -> if (l.objects.none { it.id in map }) l else l.copy(objects = l.objects.map { map[it.id] ?: it }) }

    fun updateSelected(event: String? = null, merge: String? = null, f: (DObj) -> DObj) {
        val sel = selectedObjs()
        if (sel.isEmpty()) return
        commit(replaceObjs(sel.associate { it.id to f(it) }), event = event, merge = merge)
    }

    /** Etkin katmana nesne ekler. Katman kilitliyse ya da gizliyse uyarır. */
    fun addObjects(objs: List<DObj>, event: String? = null, select: Boolean = true): Boolean {
        if (objs.isEmpty()) return false
        val l = activeLayer
        if (!editable(l)) { ui.message = if (l.locked) "\"${l.name}\" kilitli. Katmanlar panelinden kilidi aç ya da başka katman seç." else "\"${l.name}\" gizli. Önce göster."; return false }
        val add = if (l.alphaLock && l.objects.isNotEmpty()) objs.map { it.copy(atop = true) } else objs
        commit(doc.layers.map { if (it.id == l.id) it.copy(objects = it.objects + add) else it }, event = event)
        if (select) { selection.clear(); add.forEach { selection += it.id }; ui.selVersion++ }
        return true
    }

    fun addObject(o: DObj, event: String? = null) = addObjects(listOf(o), event)

    fun deleteSelection() {
        if (selection.isEmpty()) return
        val ids = selection.toSet()
        commit(doc.layers.map { l -> l.copy(objects = l.objects.filter { it.id !in ids }) })
        selection.clear(); ui.selVersion++
    }

    fun duplicateSelection() {
        val ids = selection.toSet()
        if (ids.isEmpty()) return
        val newIds = ArrayList<String>()
        val off = min(doc.w, doc.h) * 0.03f
        commit(doc.layers.map { l ->
            if (l.objects.none { it.id in ids }) l else l.copy(objects = l.objects.flatMap { o ->
                if (o.id in ids) { val c = o.copy(id = newId(), x = o.x + off, y = o.y + off); newIds += c.id; listOf(o, c) } else listOf(o)
            })
        })
        selection.clear(); selection.addAll(newIds); ui.selVersion++
    }

    fun arrange(front: Boolean) {
        val ids = selection.toSet()
        if (ids.isEmpty()) return
        commit(doc.layers.map { l ->
            val (sel, rest) = l.objects.partition { it.id in ids }
            if (sel.isEmpty()) l else l.copy(objects = if (front) rest + sel else sel + rest)
        })
    }

    fun selectAll() {
        selection.clear()
        doc.layers.filter { editable(it) }.forEach { l -> l.objects.forEach { selection += it.id } }
        ui.selVersion++; invalidate()
    }

    fun clearSelection() { if (selection.isEmpty()) return; selection.clear(); ui.selVersion++; invalidate() }

    fun select(id: String) {
        selection.clear(); selection += id
        layerOfObj(id)?.let { ui.activeLayer = it.id }
        ui.selVersion++; invalidate()
    }

    // ---------- hizala / dağıt ----------
    fun align(mode: Geo.Align) {
        val sel = selectedObjs()
        if (sel.isEmpty()) { ui.message = "Önce hizalanacak nesneleri seç"; return }
        val target = if (sel.size == 1) Bx(0f, 0f, doc.w, doc.h) else Geo.union(sel)!!
        val out = Geo.align(sel, mode, target)
        commit(replaceObjs(out.associateBy { it.id }), event = "hizala:${mode.name}:${sel.size}")
    }

    fun distribute(horizontal: Boolean) {
        val sel = selectedObjs()
        if (sel.size < 3) { ui.message = "Dağıtmak için en az 3 nesne seç"; return }
        commit(replaceObjs(Geo.distribute(sel, horizontal).associateBy { it.id }), event = "dagit:${if (horizontal) "Y" else "D"}")
    }

    // ---------- katmanlar ----------
    fun addLayer() {
        val idx = layerIndex(ui.activeLayer).coerceAtLeast(doc.layers.size - 1)
        val n = DLayer(newId(), "Katman ${doc.layers.size + 1}")
        val list = doc.layers.toMutableList(); list.add(idx + 1, n)
        commit(list)
        ui.activeLayer = n.id
    }

    fun deleteLayer(id: String) {
        if (doc.layers.size <= 1) { ui.message = "Son katman silinemez"; return }
        commit(doc.layers.filter { it.id != id })
    }

    fun duplicateLayer(id: String) {
        val i = layerIndex(id); if (i < 0) return
        val src = doc.layers[i]
        val list = doc.layers.toMutableList()
        list.add(i + 1, src.copy(id = newId(), name = src.name + " kopya", objects = src.objects.map { it.copy(id = newId()) }))
        commit(list)
    }

    /** Katman listesinde (alttan üste sıra) taşır. */
    fun moveLayer(from: Int, to: Int) {
        if (from !in doc.layers.indices || to !in doc.layers.indices || from == to) return
        val list = doc.layers.toMutableList()
        val l = list.removeAt(from); list.add(to, l)
        commit(list, event = "katman:sira")
    }

    fun setLayer(id: String, event: String? = null, merge: String? = null, f: (DLayer) -> DLayer) {
        commit(doc.layers.map { if (it.id == id) f(it) else it }, event = event, merge = merge)
    }

    fun setActiveLayer(id: String) { ui.activeLayer = id; ui.selVersion++ }

    fun setBackground(c: Int?) { commit(doc.layers, bg = c, event = "arka") }

    // ---------- boolean / şekil oluşturucu ----------
    fun booleanOp(op: VectorOps.Op) {
        val sel = selectedObjs()
        if (sel.size < 2) { ui.message = "Bu işlem için en az iki şekil seç"; return }
        val res = runCatching { VectorOps.combine(sel, op) }.getOrNull()
        if (res == null) { ui.message = "Sonuç boş çıktı (şekiller üst üste binmiyor olabilir)"; return }
        replaceSelectionWith(listOf(res), "bool:${op.name}")
    }

    /** Seçili nesneleri kaldırıp yerine yenilerini, en alttaki seçilinin yerine koyar. */
    private fun replaceSelectionWith(objs: List<DObj>, event: String) {
        val ids = selection.toSet()
        val firstLayer = doc.layers.firstOrNull { l -> l.objects.any { it.id in ids } } ?: return
        val insertAt = firstLayer.objects.indexOfFirst { it.id in ids }
        commit(doc.layers.map { l ->
            val kept = l.objects.filter { it.id !in ids }
            if (l.id == firstLayer.id) {
                val before = l.objects.take(insertAt).filter { it.id !in ids }
                l.copy(objects = before + objs + kept.drop(before.size))
            } else l.copy(objects = kept)
        }, event = event)
        selection.clear(); objs.forEach { selection += it.id }; ui.selVersion++
    }

    // ---------- renk ----------
    /** Renk damlası bırakıldı (görünüm koordinatı). Nesneye düşerse içi dolar, boş yere düşerse arka plan olur. */
    fun colorDropAt(sxp: Float, syp: Float, color: Int) {
        val x = wx(sxp); val y = wy(syp)
        if (x < 0 || y < 0 || x > doc.w || y > doc.h) return
        val hit = hitTop(x, y, false)
        if (hit == null) { setBackground(color); onEvent("damla:arka"); ui.message = "Arka plan boyandı"; return }
        val n = when {
            hit.kind == DKind.IMAGE -> hit.copy(stroke = color, strokeW = max(hit.strokeW, min(doc.w, doc.h) * 0.01f))
            hit.kind == DKind.PATH && !hit.closed -> hit.copy(stroke = color)
            else -> hit.copy(fill = Fill.solid(color))
        }
        commit(replaceObjs(mapOf(hit.id to n)), event = "damla:nesne")
        select(hit.id)
        performHapticFeedback(HapticFeedbackConstants.CONFIRM)
    }

    fun applyColorToSelection(color: Int) {
        if (selection.isEmpty()) return
        updateSelected(event = "renk:secim", merge = "renk") { o ->
            when {
                o.kind == DKind.PATH && !o.closed -> o.copy(stroke = color)
                o.kind == DKind.IMAGE -> o
                else -> o.copy(fill = if (o.fill.type == FillType.LINEAR || o.fill.type == FillType.RADIAL) o.fill.copy(c1 = color) else Fill.solid(color))
            }
        }
    }

    fun docColors(): List<Int> {
        val set = LinkedHashSet<Int>()
        doc.bg?.let { set += it }
        for (l in doc.layers) for (o in l.objects) {
            if (o.fill.type != FillType.NONE || o.kind == DKind.PEN) set += o.fill.c1
            if (o.fill.type == FillType.LINEAR || o.fill.type == FillType.RADIAL) set += o.fill.c2
            if (o.stroke != 0) set += o.stroke
        }
        return set.take(18)
    }

    /** Belgede (x,y) noktasındaki rengi verir (arka plan dahil). */
    fun sampleAt(x: Float, y: Float): Int {
        val b = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.translate(-x, -y)
        DRender.drawDoc(c, doc.layers, doc.w, doc.h, doc.bg ?: Color.WHITE, imageFn)
        val px = b.getPixel(0, 0); b.recycle()
        return px or 0xFF000000.toInt()
    }

    // ---------- yazı ----------
    fun applyText(req: TextReq, text: String, font: String, size: Float?) {
        if (text.isBlank()) return
        if (req.id != null) {
            val o = selectedOrFind(req.id) ?: return
            commit(replaceObjs(mapOf(o.id to DRender.fitText(o.copy(text = text, font = font, fontSize = size ?: o.fontSize)))), event = "yazi:duzen")
            select(o.id)
        } else {
            val fs = size ?: (min(doc.w, doc.h) * 0.08f).roundToInt().toFloat()
            var o = DObj(newId(), DKind.TEXT, req.x, req.y, 1f, 1f, fill = Fill.solid(ui.fillColor), text = text, font = font, fontSize = fs)
            o = DRender.fitText(o, keepCenter = false)
            o = o.copy(x = req.x - o.w / 2f, y = req.y - o.h / 2f)
            addObject(o, "yazi:yeni")
        }
    }

    private fun selectedOrFind(id: String) = doc.layers.firstNotNullOfOrNull { l -> l.objects.firstOrNull { it.id == id } }

    fun findObj(id: String) = selectedOrFind(id)

    fun addImage(name: String, bw: Int, bh: Int) {
        val s = min(doc.w * 0.6f / bw, doc.h * 0.6f / bh)
        val w = bw * s; val h = bh * s
        addObject(DObj(newId(), DKind.IMAGE, (doc.w - w) / 2, (doc.h - h) / 2, w, h, image = name), "resim")
    }

    /** Dış nesneleri (logo, izleme) yeni bir katmanda ya da etkin katmanda ortalanmış ekler. */
    fun insertGroup(objs: List<DObj>, layerName: String?, fitFraction: Float?, event: String) {
        if (objs.isEmpty()) return
        var list = objs.map { it.copy(id = newId(), atop = false) }
        if (fitFraction != null) {
            val b = Geo.union(list)!!
            val s = min(doc.w * fitFraction / b.w.coerceAtLeast(1f), doc.h * fitFraction / b.h.coerceAtLeast(1f))
            val dx = doc.w / 2 - b.cx * s; val dy = doc.h / 2 - b.cy * s
            list = list.map { o ->
                val n = o.copy(x = o.x * s + dx, y = o.y * s + dy, w = o.w * s, h = o.h * s, strokeW = o.strokeW * s, corner = o.corner * s)
                if (o.kind == DKind.TEXT) n.copy(fontSize = o.fontSize * s) else n
            }
        }
        if (layerName != null) {
            val nl = DLayer(newId(), layerName, list)
            val idx = layerIndex(ui.activeLayer).coerceAtLeast(0)
            val ls = doc.layers.toMutableList(); ls.add(idx + 1, nl)
            commit(ls, event = event)
            ui.activeLayer = nl.id
            selection.clear(); list.forEach { selection += it.id }; ui.selVersion++
        } else addObjects(list, event)
    }

    fun applyBrand(kit: BrandKit) { commit(BrandKit.apply(doc.layers, kit), event = "marka") ; ui.message = "Marka uygulandı" }

    // ================= kayıt =================
    private val saveRunnable = Runnable { saveAsync() }

    private fun scheduleSave() { if (released) return; main.removeCallbacks(saveRunnable); main.postDelayed(saveRunnable, 900) }

    private fun copyForSave() = DesignDoc(doc.dir).also {
        it.title = doc.title; it.w = doc.w; it.h = doc.h; it.presetId = doc.presetId; it.bg = doc.bg
        it.layers = doc.layers; it.palette = doc.palette; it.lesson = doc.lesson; it.lessonStep = doc.lessonStep; it.created = doc.created
    }

    private fun saveAsync() {
        if (released) return
        val c = copyForSave()
        io.execute { runCatching { c.save() }.onFailure { main.post { ui.message = "Kaydedilemedi: ${it.message}" } } }
    }

    fun requestSave() = scheduleSave()

    fun flush() {
        if (released) return
        main.removeCallbacks(saveRunnable)
        val c = copyForSave()
        runCatching { io.submit { runCatching { c.save() } }.get() }
    }

    fun release() {
        if (released) return
        flush()
        released = true
        val c = copyForSave()
        io.execute {
            runCatching {
                val s = 360f / max(c.w, c.h)
                val bmp = DRender.renderBitmap(c, s, true, null, imageFn)
                Notebook.atomicWrite(c.coverFile, java.io.ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.PNG, 90, it) }.toByteArray())
                bmp.recycle()
            }
        }
        io.shutdown()
        runCatching { io.awaitTermination(5, java.util.concurrent.TimeUnit.SECONDS) }
    }

    // ================= yerleşim =================

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w == 0 || h == 0) return
        if (!initialized) { initialized = true; zoomToFit() }
        else if (oldw > 0 && oldh > 0 && (abs(w - oldw) > oldw * 0.15f || abs(h - oldh) > oldh * 0.15f)) {
            // ekran döndü ya da panel açıldı/kapandı: belge sığmıyorsa yeniden sığdır
            if (doc.w * zoom > w || doc.h * zoom > h) zoomToFit()
            else { val cx = (oldw / 2f - offX) / zoom; val cy = (oldh / 2f - offY) / zoom; offX = w / 2f - cx * zoom; offY = h / 2f - cy * zoom }
        } else {
            val cx = (oldw / 2f - offX) / zoom; val cy = (oldh / 2f - offY) / zoom
            offX = w / 2f - cx * zoom; offY = h / 2f - cy * zoom
        }
    }

    private fun fitZoom() = min((width - 140 * density) / doc.w, (height - 60 * density) / doc.h).coerceAtLeast(0.01f)

    fun zoomToFit() {
        zoom = fitZoom()
        offX = (width - doc.w * zoom) / 2f; offY = (height - doc.h * zoom) / 2f
        ui.zoomPct = (zoom * 100).roundToInt()
        invalidate()
    }

    private fun clampView() {
        val m = 80 * density
        offX = offX.coerceIn(m - doc.w * zoom, width - m)
        offY = offY.coerceIn(m - doc.h * zoom, height - m)
        ui.zoomPct = (zoom * 100).roundToInt()
    }

    // ================= dokunma =================

    private enum class Mode { NONE, MOVE, RESIZE, ROTATE, MARQUEE, PEN, SHAPE, PICK, BUILD }

    private var mode = Mode.NONE
    private var penPointer = -1
    private var penIsStylus = true
    private var startWX = 0f
    private var startWY = 0f
    private var curWX = 0f
    private var curWY = 0f
    private var startSel: List<DObj> = emptyList()
    private var startFrame: Frame? = null
    private var handleIdx = -1
    private var preview: List<DLayer>? = null
    private var dupOnMove = false
    private val guidesX = ArrayList<Float>()
    private val guidesY = ArrayList<Float>()
    private var lastTapId: String? = null
    private var lastTapTime = 0L

    // kalem
    private var ptsX = FloatArray(512)
    private var ptsY = FloatArray(512)
    private var ptsP = FloatArray(512)
    private var ptsN = 0
    private var smX = 0f
    private var smY = 0f
    private var lastMoveTime = 0L
    private var anchorSX = 0f
    private var anchorSY = 0f
    private var shapePreview: DObj? = null
    private var pickColor = 0

    // şekil oluşturucu
    private var pieces: List<VectorOps.Piece> = emptyList()
    private var pieceObjs: List<DObj> = emptyList()
    private var piecesKey = -1
    private val hitPieces = LinkedHashSet<VectorOps.Piece>()
    private var buildStyle: DObj? = null
    private var buildDelete = false

    // değiştirici tuşlar (ekranda)
    private val modPointers = HashMap<Int, Int>() // pointer -> 0 shift, 1 alt
    private fun modRect(i: Int): RectF {
        val r = 30 * density
        val cx = 40 * density
        val cy = height / 2f + (if (i == 0) -42 else 42) * density
        return RectF(cx - r, cy - r, cx + r, cy + r)
    }
    private var keyMeta = 0
    private val shiftOn get() = ui.shift || (keyMeta and KeyEvent.META_SHIFT_ON) != 0
    private val altOn get() = ui.alt || (keyMeta and KeyEvent.META_ALT_ON) != 0

    // parmaklar
    private val fingers = LinkedHashMap<Int, PointF>()
    private var prevCx = Float.NaN
    private var prevCy = 0f
    private var prevSpan = 0f
    private var gestureStart = 0L
    private var gestureMaxPointers = 0
    private var gestureMoved = 0f
    private var lastHover = 0L
    private var lastPenUp = 0L

    /** Seçim çerçevesi (döndürülmüş kutu). */
    private data class Frame(val x: Float, val y: Float, val w: Float, val h: Float, val rot: Float) {
        val cx get() = x + w / 2; val cy get() = y + h / 2
    }

    private fun frameOf(sel: List<DObj>): Frame? {
        if (sel.isEmpty()) return null
        if (sel.size == 1) { val o = sel[0]; return Frame(o.x, o.y, o.w, o.h, o.rot) }
        val b = Geo.union(sel)!!
        return Frame(b.l, b.t, b.w, b.h, 0f)
    }

    /** Çerçevenin 8 tutamacı + döndürme tutamacı (ekran koordinatı). */
    private fun handlePoints(f: Frame): Array<PointF> {
        val loc = arrayOf(0f to 0f, 0.5f to 0f, 1f to 0f, 1f to 0.5f, 1f to 1f, 0.5f to 1f, 0f to 1f, 0f to 0.5f)
        val pts = loc.map { (u, v) ->
            val (x, y) = Geo.rotatePoint(f.x + u * f.w, f.y + v * f.h, f.cx, f.cy, f.rot)
            PointF(sx(x), sy(y))
        }.toMutableList()
        // döndürme tutamacı: üst kenarın 32dp dışında
        val top = pts[1]
        val a = Math.toRadians(f.rot.toDouble() - 90)
        pts += PointF(top.x + (32 * density * kotlin.math.cos(a)).toFloat(), top.y + (32 * density * kotlin.math.sin(a)).toFloat())
        return pts.toTypedArray()
    }

    private fun handleAt(x: Float, y: Float): Int {
        val f = frameOf(selectedObjs()) ?: return -1
        val pts = handlePoints(f)
        val small = f.w * zoom < 44 * density || f.h * zoom < 44 * density
        var best = -1; var bd = 22 * density
        for (i in pts.indices) {
            if (small && i in listOf(1, 3, 5, 7)) continue
            val d = hypot(x - pts[i].x, y - pts[i].y)
            if (d < bd) { bd = d; best = i }
        }
        return best
    }

    private fun frameContains(f: Frame, wx: Float, wy: Float): Boolean {
        val (lx, ly) = Geo.rotatePoint(wx, wy, f.cx, f.cy, -f.rot)
        return lx >= f.x && lx <= f.x + f.w && ly >= f.y && ly <= f.y + f.h
    }

    /** Noktadaki en üstteki nesne (gizli/kilitli katmanlar hariç). */
    private fun hitTop(x: Float, y: Float, onlyEditable: Boolean = true): DObj? {
        val tol = 8 * density / zoom
        for (l in doc.layers.asReversed()) {
            if (!l.visible || (onlyEditable && l.locked) || l.locked) continue
            for (o in l.objects.asReversed()) if (DRender.hit(o, x, y, tol)) return o
        }
        return null
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean { keyMeta = event.metaState; return super.onKeyDown(keyCode, event) }
    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean { keyMeta = event.metaState; return super.onKeyUp(keyCode, event) }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        keyMeta = e.metaState
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val idx = e.actionIndex
                val id = e.getPointerId(idx)
                val x = e.getX(idx); val y = e.getY(idx)
                val tool = e.getToolType(idx)
                val isPen = tool == MotionEvent.TOOL_TYPE_STYLUS || tool == MotionEvent.TOOL_TYPE_ERASER || tool == MotionEvent.TOOL_TYPE_MOUSE
                // ekrandaki Shift / Alt tuşları
                for (k in 0..1) if (modRect(k).contains(x, y) && !(isPen && penPointer != -1)) {
                    modPointers[id] = k
                    if (k == 0) ui.shift = true else ui.alt = true
                    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    onEvent(if (k == 0) "tus:shift" else "tus:alt")
                    invalidate(); return true
                }
                if (isPen) {
                    if (penPointer != -1) return true
                    cancelGesture()
                    penDown(e, idx, true)
                } else {
                    if (penPointer != -1 && penIsStylus) return true
                    val now = SystemClock.uptimeMillis()
                    if (fingers.isEmpty() && penPointer == -1 && (now - lastHover < 350 || now - lastPenUp < 250)) return true
                    if (penPointer != -1 && !penIsStylus) {
                        val first = penPointer
                        val fi = e.findPointerIndex(first)
                        cancelPen()
                        if (fi >= 0) fingerDown(e, fi)
                        fingerDown(e, idx); return true
                    }
                    if (settings.fingerDraws && fingers.isEmpty() && e.actionMasked == MotionEvent.ACTION_DOWN) penDown(e, idx, false)
                    else fingerDown(e, idx)
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (penPointer != -1) penMove(e)
                if (fingers.isNotEmpty()) gestureMove(e)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val idx = e.actionIndex
                val id = e.getPointerId(idx)
                modPointers.remove(id)?.let { k ->
                    if (modPointers.values.none { it == k }) { if (k == 0) ui.shift = false else ui.alt = false }
                    invalidate(); return true
                }
                if (id == penPointer) { if ((e.flags and MotionEvent.FLAG_CANCELED) != 0) cancelPen() else penUp(e, idx) }
                else if (fingers.containsKey(id)) fingerUp(e, idx)
            }
            MotionEvent.ACTION_CANCEL -> { cancelPen(); cancelGesture(); modPointers.clear(); ui.shift = false; ui.alt = false }
        }
        return true
    }

    override fun onHoverEvent(e: MotionEvent): Boolean {
        lastHover = SystemClock.uptimeMillis()
        return true
    }

    // ---------- birincil işlem (kalem / fare) ----------

    private fun penDown(e: MotionEvent, idx: Int, stylus: Boolean) {
        penPointer = e.getPointerId(idx); penIsStylus = stylus
        val x = e.getX(idx); val y = e.getY(idx)
        startWX = wx(x); startWY = wy(y); curWX = startWX; curWY = startWY
        guidesX.clear(); guidesY.clear()
        requestUnbufferedDispatch(e)
        when (ui.tool) {
            DTool.SEC -> beginSelect(x, y)
            DTool.KALEM -> beginPen(e, idx)
            DTool.SEKIL -> { if (!checkLayer()) return; mode = Mode.SHAPE }
            DTool.YAZI -> { mode = Mode.NONE; textAt(startWX, startWY) }
            DTool.DAMLALIK -> { mode = Mode.PICK; pickColor = sampleAt(startWX, startWY); invalidate() }
            DTool.INSA -> beginBuild()
        }
    }

    private fun checkLayer(): Boolean {
        val l = activeLayer
        if (editable(l)) return true
        ui.message = if (l.locked) "\"${l.name}\" kilitli" else "\"${l.name}\" gizli"
        mode = Mode.NONE
        return false
    }

    private fun beginSelect(x: Float, y: Float) {
        val h = if (selection.isNotEmpty()) handleAt(x, y) else -1
        if (h >= 0) {
            startSel = selectedObjs(); startFrame = frameOf(startSel); handleIdx = h
            mode = if (h == 8) Mode.ROTATE else Mode.RESIZE
            return
        }
        val hit = hitTop(startWX, startWY)
        val frame = frameOf(selectedObjs())
        if (hit != null && shiftOn) {
            if (!selection.remove(hit.id)) selection += hit.id
            ui.selVersion++; invalidate(); mode = Mode.NONE
            onEvent("secim:${selection.size}")
            return
        }
        if (hit != null && hit.id !in selection && !(frame != null && selection.size > 1 && frameContains(frame, startWX, startWY))) {
            select(hit.id)
            onEvent("secim:1")
        }
        if (hit != null || (frame != null && frameContains(frame, startWX, startWY))) {
            // çift dokunuş: yazıyı düzenle
            val now = SystemClock.uptimeMillis()
            if (hit != null && hit.kind == DKind.TEXT && hit.id == lastTapId && now - lastTapTime < 400) {
                ui.textReq = TextReq(hit.id, hit.cx, hit.cy); mode = Mode.NONE; return
            }
            lastTapId = hit?.id; lastTapTime = now
            startSel = selectedObjs(); startFrame = frameOf(startSel)
            dupOnMove = altOn
            mode = Mode.MOVE
            return
        }
        if (!shiftOn) clearSelection()
        mode = Mode.MARQUEE
    }

    private fun beginPen(e: MotionEvent, idx: Int) {
        if (!checkLayer()) return
        clearSelection()
        mode = Mode.PEN
        ptsN = 0
        smX = startWX; smY = startWY
        addPt(startWX, startWY, e.getPressure(idx))
        anchorSX = e.getX(idx); anchorSY = e.getY(idx); lastMoveTime = SystemClock.uptimeMillis()
        shapePreview = null
        main.removeCallbacks(holdCheck)
        if (settings.shapeHold) main.postDelayed(holdCheck, 120)
    }

    private fun addPt(x: Float, y: Float, p: Float) {
        if (ptsN == ptsX.size) { ptsX = ptsX.copyOf(ptsN * 2); ptsY = ptsY.copyOf(ptsN * 2); ptsP = ptsP.copyOf(ptsN * 2) }
        ptsX[ptsN] = x; ptsY[ptsN] = y; ptsP[ptsN] = p.coerceIn(0.05f, 1f); ptsN++
    }

    private val holdCheck = object : Runnable {
        override fun run() {
            if (mode != Mode.PEN || shapePreview != null) return
            val now = SystemClock.uptimeMillis()
            if (now - lastMoveTime >= 550 && ptsN >= 6) {
                val shape = ShapeRecognizer.recognize(ptsX, ptsY, ptsN)
                val o = shape?.let { shapeToObj(it) }
                if (o != null) {
                    shapePreview = o
                    performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    invalidate(); return
                }
                lastMoveTime = now + 100000
                return
            }
            main.postDelayed(this, 80)
        }
    }

    /** Tanınan elle çizim şeklini düzenlenebilir vektör şekle çevirir. */
    private fun shapeToObj(s: Shape): DObj? {
        val stroke = ui.penColor; val sw = ui.penSize
        return when (s) {
            is Shape.Ellipse -> DObj(newId(), DKind.ELLIPSE, s.cx - s.rx, s.cy - s.ry, s.rx * 2, s.ry * 2, rot = Math.toDegrees(s.angle.toDouble()).toFloat(), stroke = stroke, strokeW = sw)
            is Shape.Poly -> {
                val p = s.pts
                val minX = p.minOf { it.first }; val maxX = p.maxOf { it.first }; val minY = p.minOf { it.second }; val maxY = p.maxOf { it.second }
                val axisRect = s.closed && p.size == 4 && p.all { (x, y) -> (x == minX || x == maxX) && (y == minY || y == maxY) }
                if (axisRect) DObj(newId(), DKind.RECT, minX, minY, maxX - minX, maxY - minY, stroke = stroke, strokeW = sw)
                else {
                    val w = max(1f, maxX - minX); val h = max(1f, maxY - minY)
                    val ox = minX - (w - (maxX - minX)) / 2; val oy = minY - (h - (maxY - minY)) / 2
                    val arr = FloatArray(p.size * 2)
                    p.forEachIndexed { i, (x, y) -> arr[i * 2] = x - ox; arr[i * 2 + 1] = y - oy }
                    DObj(newId(), DKind.PATH, ox, oy, w, h, stroke = stroke, strokeW = sw, pts = arr, nw = w, nh = h, closed = s.closed)
                }
            }
        }
    }

    private fun beginBuild() {
        val sel = selectedObjs()
        if (sel.size < 2) { ui.message = "Önce üst üste binen en az iki şekli seç (Seç aracı, Shift ile)"; mode = Mode.NONE; return }
        ensurePieces()
        hitPieces.clear()
        buildDelete = altOn
        buildStyle = sel.lastOrNull { DRender.hit(it, startWX, startWY, 2f) }
        mode = Mode.BUILD
        collectPieces(startWX, startWY)
    }

    private fun ensurePieces() {
        val key = ui.version * 31 + selection.hashCode()
        if (key == piecesKey) return
        val sel = selectedObjs()
        pieceObjs = sel.take(8)
        pieces = if (sel.size >= 2) runCatching { VectorOps.pieces(pieceObjs) }.getOrDefault(emptyList()) else emptyList()
        piecesKey = key
    }

    private fun collectPieces(x: Float, y: Float) {
        for (p in pieces) if (p !in hitPieces && p.region.contains(x.toInt(), y.toInt())) hitPieces += p
    }

    private fun penMove(e: MotionEvent) {
        val idx = e.findPointerIndex(penPointer)
        if (idx < 0) return
        val x = e.getX(idx); val y = e.getY(idx)
        curWX = wx(x); curWY = wy(y)
        when (mode) {
            Mode.PEN -> {
                if (shapePreview != null) return
                for (h in 0 until e.historySize) {
                    val (a, b) = Geo.streamline(smX, smY, wx(e.getHistoricalX(idx, h)), wy(e.getHistoricalY(idx, h)), ui.streamline)
                    smX = a; smY = b; addPt(a, b, e.getHistoricalPressure(idx, h))
                }
                val (a, b) = Geo.streamline(smX, smY, curWX, curWY, ui.streamline)
                smX = a; smY = b; addPt(a, b, e.getPressure(idx))
                if (hypot(x - anchorSX, y - anchorSY) > 7 * density) { anchorSX = x; anchorSY = y; lastMoveTime = SystemClock.uptimeMillis() }
            }
            Mode.MOVE -> updateMove()
            Mode.RESIZE -> updateResize()
            Mode.ROTATE -> updateRotate()
            Mode.PICK -> pickColor = sampleAt(curWX, curWY)
            Mode.BUILD -> {
                for (h in 0 until e.historySize) collectPieces(wx(e.getHistoricalX(idx, h)), wy(e.getHistoricalY(idx, h)))
                collectPieces(curWX, curWY)
            }
            else -> {}
        }
        invalidate()
    }

    private fun penUp(e: MotionEvent, idx: Int) {
        main.removeCallbacks(holdCheck)
        when (mode) {
            Mode.PEN -> finishPen()
            Mode.SHAPE -> finishShape()
            Mode.MOVE -> finishMove()
            Mode.RESIZE, Mode.ROTATE -> preview?.let { p -> commit(p, event = if (mode == Mode.ROTATE) "dondur" else "boyut") }
            Mode.MARQUEE -> finishMarquee()
            Mode.PICK -> {
                ui.fillColor = pickColor
                if (selection.isNotEmpty()) applyColorToSelection(pickColor)
                ui.message = "Renk alındı: #%06X".format(pickColor and 0xFFFFFF)
                onEvent("damlalik")
            }
            Mode.BUILD -> finishBuild()
            Mode.NONE -> {}
        }
        if (penIsStylus) lastPenUp = SystemClock.uptimeMillis()
        resetPen()
    }

    private fun resetPen() {
        penPointer = -1
        mode = Mode.NONE
        preview = null
        shapePreview = null
        hitPieces.clear()
        guidesX.clear(); guidesY.clear()
        ptsN = 0
        invalidate()
    }

    private fun cancelPen() {
        main.removeCallbacks(holdCheck)
        resetPen()
    }

    // ---------- taşı ----------
    private val snapPx get() = 7 * density / zoom
    private fun gridStep(): Float {
        val base = min(doc.w, doc.h) / 24f
        var s = 8f
        while (s * 2 <= base) s *= 2
        return s
    }

    private fun candidates(exclude: Set<String>): Pair<FloatArray, FloatArray> {
        val xs = arrayListOf(0f, doc.w / 2, doc.w); val ys = arrayListOf(0f, doc.h / 2, doc.h)
        for (l in doc.layers) if (l.visible) for (o in l.objects) if (o.id !in exclude) {
            val b = Geo.aabb(o); xs += b.l; xs += b.cx; xs += b.r; ys += b.t; ys += b.cy; ys += b.b
        }
        if (ui.showGuides) for (g in doc.preset.guides) { xs += g.box.l; xs += g.box.r; ys += g.box.t; ys += g.box.b }
        return xs.toFloatArray() to ys.toFloatArray()
    }

    private fun updateMove() {
        var dx = curWX - startWX; var dy = curWY - startWY
        if (shiftOn) { if (abs(dx) > abs(dy)) dy = 0f else dx = 0f }
        val b = Geo.union(startSel) ?: return
        guidesX.clear(); guidesY.clear()
        val ids = startSel.map { it.id }.toSet()
        val (cxs, cys) = candidates(if (dupOnMove || altOn) emptySet() else ids)
        val mb = b.offset(dx, dy)
        if (!(shiftOn && dx == 0f)) Geo.snap(floatArrayOf(mb.l, mb.cx, mb.r), cxs, snapPx)?.let { (d, g) -> dx += d; guidesX += g }
            ?: run { if (ui.grid) { val s = gridStep(); dx += (Math.round(mb.l / s) * s) - mb.l } }
        if (!(shiftOn && dy == 0f)) Geo.snap(floatArrayOf(mb.t, mb.cy, mb.b), cys, snapPx)?.let { (d, g) -> dy += d; guidesY += g }
            ?: run { if (ui.grid) { val s = gridStep(); dy += (Math.round(mb.t / s) * s) - mb.t } }
        val moved = startSel.associate { it.id to Geo.moved(it, dx, dy) }
        val dup = dupOnMove || altOn
        preview = doc.layers.map { l ->
            if (l.objects.none { it.id in moved }) l
            else l.copy(objects = l.objects.flatMap { o -> val m = moved[o.id]; if (m == null) listOf(o) else if (dup) listOf(o, m) else listOf(m) })
        }
    }

    private fun finishMove() {
        val dx = curWX - startWX; val dy = curWY - startWY
        val p = preview
        if (p == null || hypot(dx, dy) * zoom < 3 * density) { preview = null; return }
        val dup = dupOnMove || altOn
        if (dup) {
            // kopyalar: önizlemede aynı kimlikle ikinci kez duruyorlar, yenilerine kimlik ver
            val seen = HashSet<String>()
            val newIds = ArrayList<String>()
            val fixed = p.map { l -> l.copy(objects = l.objects.map { o -> if (!seen.add(o.id)) o.copy(id = newId()).also { newIds += it.id } else o }) }
            // önizlemede asıl nesne önce, taşınmış kopya sonra geliyor: kopya yeni kimliği aldı ama asıl yerinde kalmalı
            commit(fixed, event = "kopyala")
            selection.clear(); selection.addAll(newIds); ui.selVersion++
        } else commit(p, event = "tasindi")
    }

    private fun finishMarquee() {
        val b = Bx(min(startWX, curWX), min(startWY, curWY), max(startWX, curWX), max(startWY, curWY))
        if (b.w * zoom < 4 * density && b.h * zoom < 4 * density) { if (!shiftOn) clearSelection(); return }
        for (l in doc.layers) if (editable(l)) for (o in l.objects) if (Geo.aabb(o).intersects(b)) selection += o.id
        ui.selVersion++
        onEvent("secim:${selection.size}")
    }

    // ---------- boyutlandır / döndür ----------
    private fun updateResize() {
        val f = startFrame ?: return
        val (lxw, lyw) = Geo.rotatePoint(curWX, curWY, f.cx, f.cy, -f.rot)
        val lx = lxw - f.x; val ly = lyw - f.y
        var l = 0f; var t = 0f; var r = f.w; var b = f.h
        val h = handleIdx
        val left = h == 0 || h == 6 || h == 7; val right = h == 2 || h == 3 || h == 4
        val top = h == 0 || h == 1 || h == 2; val bottom = h == 4 || h == 5 || h == 6
        guidesX.clear(); guidesY.clear()
        var nx = lx; var ny = ly
        if (f.rot == 0f) {
            val (cxs, cys) = candidates(startSel.map { it.id }.toSet())
            if (left || right) Geo.snap(floatArrayOf(f.x + nx), cxs, snapPx)?.let { (d, g) -> nx += d; guidesX += g }
            if (top || bottom) Geo.snap(floatArrayOf(f.y + ny), cys, snapPx)?.let { (d, g) -> ny += d; guidesY += g }
        }
        val alt = altOn
        if (left) { l = nx; if (alt) r = f.w - nx }
        if (right) { r = nx; if (alt) l = f.w - nx }
        if (top) { t = ny; if (alt) b = f.h - ny }
        if (bottom) { b = ny; if (alt) t = f.h - ny }
        val minS = 2f / zoom
        if (r - l < minS) { if (left) l = r - minS else r = l + minS }
        if (b - t < minS) { if (top) t = b - minS else b = t + minS }
        val aspect = shiftOn || startSel.any { it.kind == DKind.TEXT }
        if (aspect && f.w > 0 && f.h > 0) {
            val sxr = (r - l) / f.w; val syr = (b - t) / f.h
            val s = if ((left || right) && (top || bottom)) (if (abs(sxr - 1) > abs(syr - 1)) sxr else syr) else if (left || right) sxr else syr
            val nw = f.w * s; val nh = f.h * s
            if (left || right) { if (!(top || bottom)) { t = f.h / 2 - nh / 2; b = f.h / 2 + nh / 2 } }
            if (top || bottom) { if (!(left || right)) { l = f.w / 2 - nw / 2; r = f.w / 2 + nw / 2 } }
            if ((left || right) && (top || bottom)) {
                if (alt) { l = f.w / 2 - nw / 2; r = f.w / 2 + nw / 2; t = f.h / 2 - nh / 2; b = f.h / 2 + nh / 2 }
                else {
                    if (left) l = r - nw else r = l + nw
                    if (top) t = b - nh else b = t + nh
                }
            }
        }
        val nw = r - l; val nh = b - t
        val (ocx, ocy) = Geo.rotatePoint(f.x + (l + r) / 2, f.y + (t + b) / 2, f.cx, f.cy, f.rot)
        val sxr = nw / f.w.coerceAtLeast(0.001f); val syr = nh / f.h.coerceAtLeast(0.001f)
        val out = HashMap<String, DObj>()
        if (startSel.size == 1) {
            val o = startSel[0]
            var n = o.copy(x = ocx - nw / 2, y = ocy - nh / 2, w = nw, h = nh)
            if (o.kind == DKind.TEXT) n = n.copy(fontSize = o.fontSize * sxr)
            out[o.id] = n
        } else {
            val nl = ocx - nw / 2; val nt = ocy - nh / 2
            for (o in startSel) {
                val ccx = nl + (o.cx - f.x) * sxr; val ccy = nt + (o.cy - f.y) * syr
                val w = o.w * sxr; val hh = o.h * syr
                var n = o.copy(x = ccx - w / 2, y = ccy - hh / 2, w = w, h = hh)
                if (o.kind == DKind.TEXT) n = n.copy(fontSize = o.fontSize * sxr)
                out[o.id] = n
            }
        }
        preview = replaceObjs(out)
    }

    private fun updateRotate() {
        val f = startFrame ?: return
        val a0 = Math.toDegrees(atan2((startWY - f.cy).toDouble(), (startWX - f.cx).toDouble())).toFloat()
        val a1 = Math.toDegrees(atan2((curWY - f.cy).toDouble(), (curWX - f.cx).toDouble())).toFloat()
        var d = a1 - a0
        val out = HashMap<String, DObj>()
        if (startSel.size == 1) {
            val o = startSel[0]
            var nr = o.rot + d
            nr = if (shiftOn) (nr / 15f).roundToInt() * 15f else snapAngle(nr)
            nr = ((nr % 360f) + 360f) % 360f
            out[o.id] = o.copy(rot = nr)
        } else {
            if (shiftOn) d = (d / 15f).roundToInt() * 15f
            for (o in startSel) {
                val (ncx, ncy) = Geo.rotatePoint(o.cx, o.cy, f.cx, f.cy, d)
                out[o.id] = o.copy(x = ncx - o.w / 2, y = ncy - o.h / 2, rot = ((o.rot + d) % 360f + 360f) % 360f)
            }
        }
        preview = replaceObjs(out)
    }

    private fun snapAngle(a: Float): Float { val n = (a / 90f).roundToInt() * 90f; return if (abs(a - n) < 3f) n else a }

    // ---------- kalem / şekil bitir ----------
    private fun finishPen() {
        shapePreview?.let { addObject(it, "sekil:${it.kind.name}:el"); return }
        if (ptsN == 0) return
        // kalem ucunun kendisi de çizgiye girsin
        if (ptsN == 1) addPt(ptsX[0] + 0.01f, ptsY[0] + 0.01f, ptsP[0])
        val pad = ui.penSize / 2 + 2
        var l = Float.MAX_VALUE; var t = Float.MAX_VALUE; var r = -Float.MAX_VALUE; var b = -Float.MAX_VALUE
        for (i in 0 until ptsN) { l = min(l, ptsX[i]); r = max(r, ptsX[i]); t = min(t, ptsY[i]); b = max(b, ptsY[i]) }
        l -= pad; t -= pad; r += pad; b += pad
        val arr = FloatArray(ptsN * 3)
        for (i in 0 until ptsN) { arr[i * 3] = ptsX[i] - l; arr[i * 3 + 1] = ptsY[i] - t; arr[i * 3 + 2] = ptsP[i] }
        addObject(DObj(newId(), DKind.PEN, l, t, r - l, b - t, fill = Fill.solid(ui.penColor), strokeW = ui.penSize, pts = arr, nw = r - l, nh = b - t), "kalem")
        clearSelection()
    }

    private fun shapeBox(): Bx {
        var x0 = startWX; var y0 = startWY; var x1 = curWX; var y1 = curWY
        if (shiftOn && ui.shapeType != ShapeType.LINE) {
            val s = max(abs(x1 - x0), abs(y1 - y0))
            x1 = x0 + s * (if (x1 >= x0) 1 else -1); y1 = y0 + s * (if (y1 >= y0) 1 else -1)
        }
        if (altOn) { x0 = 2 * startWX - x1; y0 = 2 * startWY - y1 }
        return Bx(min(x0, x1), min(y0, y1), max(x0, x1), max(y0, y1))
    }

    private fun buildShape(): DObj? {
        val st = ui.shapeType
        if (st == ShapeType.LINE) {
            var x1 = curWX; var y1 = curWY
            if (shiftOn) {
                val a = Math.toDegrees(atan2((y1 - startWY).toDouble(), (x1 - startWX).toDouble()))
                val sa = Math.toRadians((a / 15.0).roundToInt() * 15.0)
                val len = hypot(x1 - startWX, y1 - startWY)
                x1 = startWX + (len * kotlin.math.cos(sa)).toFloat(); y1 = startWY + (len * kotlin.math.sin(sa)).toFloat()
            }
            val x0 = if (altOn) 2 * startWX - x1 else startWX; val y0 = if (altOn) 2 * startWY - y1 else startWY
            val l = min(x0, x1); val t = min(y0, y1)
            val w = max(1f, abs(x1 - x0)); val h = max(1f, abs(y1 - y0))
            val ox = l - (w - abs(x1 - x0)) / 2; val oy = t - (h - abs(y1 - y0)) / 2
            if (hypot(x1 - x0, y1 - y0) * zoom < 4 * density) return null
            return DObj(newId(), DKind.PATH, ox, oy, w, h, stroke = if (ui.strokeColor != 0) ui.strokeColor else ui.fillColor,
                strokeW = max(ui.strokeW, min(doc.w, doc.h) * 0.008f), pts = floatArrayOf(x0 - ox, y0 - oy, x1 - ox, y1 - oy), nw = w, nh = h, closed = false)
        }
        var b = shapeBox()
        if (b.w * zoom < 6 * density && b.h * zoom < 6 * density) {
            val s = min(doc.w, doc.h) * 0.25f
            b = Bx(startWX - s / 2, startWY - s / 2, startWX + s / 2, startWY + s / 2)
        }
        val kind = when (st) { ShapeType.RECT -> DKind.RECT; ShapeType.ELLIPSE -> DKind.ELLIPSE; ShapeType.POLYGON -> DKind.POLYGON; else -> DKind.STAR }
        return DObj(newId(), kind, b.l, b.t, max(1f, b.w), max(1f, b.h), fill = Fill.solid(ui.fillColor), stroke = ui.strokeColor, strokeW = ui.strokeW,
            sides = if (kind == DKind.POLYGON) 6 else 5)
    }

    private fun finishShape() { buildShape()?.let { addObject(it, "sekil:${it.kind.name}") } }

    private fun finishBuild() {
        if (hitPieces.isEmpty()) return
        val res = runCatching { VectorOps.build(pieceObjs, pieces, hitPieces.toSet(), buildDelete, buildStyle) }.getOrNull() ?: return
        // seçimde 8'den fazla nesne varsa fazlası dokunulmadan kalır
        val extra = selection.toList().drop(pieceObjs.size).toSet()
        val keepSel = selection.toSet()
        selection.clear(); selection.addAll(pieceObjs.map { it.id })
        replaceSelectionWith(res, if (buildDelete) "insa:sil" else "insa:birlestir")
        if (extra.isNotEmpty()) { selection.addAll(extra.filter { it in keepSel }); ui.selVersion++ }
    }

    private fun textAt(x: Float, y: Float) {
        val hit = hitTop(x, y)
        ui.textReq = if (hit != null && hit.kind == DKind.TEXT) TextReq(hit.id, hit.cx, hit.cy) else TextReq(null, x, y)
    }

    /** Parmakla tek dokunuş: araca göre seç / yazı / damlalık. */
    private fun fingerTap(x: Float, y: Float) {
        val wxp = wx(x); val wyp = wy(y)
        when (ui.tool) {
            DTool.SEC, DTool.INSA -> {
                val hit = hitTop(wxp, wyp)
                if (hit == null) { if (!shiftOn) clearSelection() }
                else if (shiftOn) { if (!selection.remove(hit.id)) selection += hit.id; ui.selVersion++; invalidate() }
                else select(hit.id)
            }
            DTool.YAZI -> textAt(wxp, wyp)
            DTool.DAMLALIK -> { val c = sampleAt(wxp, wyp); ui.fillColor = c; if (selection.isNotEmpty()) applyColorToSelection(c); ui.message = "Renk alındı"; onEvent("damlalik") }
            else -> {}
        }
    }

    // ---------- parmak: kaydır, yakınlaştır, iki parmakla geri al ----------
    private fun fingerDown(e: MotionEvent, idx: Int) {
        if (fingers.isEmpty()) { gestureStart = SystemClock.uptimeMillis(); gestureMaxPointers = 0; gestureMoved = 0f }
        fingers[e.getPointerId(idx)] = PointF(e.getX(idx), e.getY(idx))
        gestureMaxPointers = max(gestureMaxPointers, fingers.size)
        prevCx = Float.NaN
    }

    private fun gestureMove(e: MotionEvent) {
        var cx = 0f; var cy = 0f; var n = 0
        for ((id, pt) in fingers) {
            val i = e.findPointerIndex(id); if (i < 0) continue
            pt.set(e.getX(i), e.getY(i)); cx += pt.x; cy += pt.y; n++
        }
        if (n == 0) return
        cx /= n; cy /= n
        var span = 0f
        if (n >= 2) { for ((_, pt) in fingers) span += hypot(pt.x - cx, pt.y - cy); span /= n }
        if (prevCx.isNaN()) { prevCx = cx; prevCy = cy; prevSpan = span; return }
        val dx = cx - prevCx; val dy = cy - prevCy
        gestureMoved += abs(dx) + abs(dy)
        offX += dx; offY += dy
        if (n >= 2 && prevSpan > 10f && span > 10f) {
            gestureMoved += abs(span - prevSpan)
            val nz = (zoom * span / prevSpan).coerceIn(fitZoom() * 0.2f, max(fitZoom() * 20f, 8f))
            val k = nz / zoom
            offX = cx - (cx - offX) * k; offY = cy - (cy - offY) * k
            zoom = nz
        }
        prevCx = cx; prevCy = cy; prevSpan = span
        clampView()
        invalidate()
    }

    private fun fingerUp(e: MotionEvent, idx: Int) {
        val pt = fingers.remove(e.getPointerId(idx))
        prevCx = Float.NaN
        if (fingers.isNotEmpty()) return
        val dur = SystemClock.uptimeMillis() - gestureStart
        if (gestureMoved < 30 * density && dur < 380) {
            if (gestureMaxPointers == 2 && settings.twoFingerUndo) { undo(); return }
            if (gestureMaxPointers >= 3 && settings.twoFingerUndo) { redo(); return }
            if (gestureMaxPointers == 1 && gestureMoved < 10 * density && pt != null) fingerTap(pt.x, pt.y)
        }
    }

    private fun cancelGesture() { fingers.clear(); prevCx = Float.NaN }

    // ================= çizim =================

    private val checker: Paint by lazy {
        val s = (8 * density).toInt().coerceAtLeast(4)
        val b = Bitmap.createBitmap(s * 2, s * 2, Bitmap.Config.ARGB_8888)
        val c = Canvas(b); c.drawColor(0xFFFFFFFF.toInt())
        val p = Paint().apply { color = 0xFFD9DCE1.toInt() }
        c.drawRect(0f, 0f, s.toFloat(), s.toFloat(), p); c.drawRect(s.toFloat(), s.toFloat(), 2f * s, 2f * s, p)
        Paint().apply { shader = BitmapShader(b, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT) }
    }
    private val shadow = Paint().apply { color = 0x55000000 }
    private val selPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = 0xFF3D8BFF.toInt(); strokeWidth = 1.5f * resources.displayMetrics.density }
    private val selThin = Paint(selPaint).apply { strokeWidth = 1f * resources.displayMetrics.density; alpha = 160 }
    private val handleFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val guidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFF2D8A.toInt(); strokeWidth = 1.2f * resources.displayMetrics.density }
    private val marqueePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = 0xFF3D8BFF.toInt(); strokeWidth = 1.2f * resources.displayMetrics.density; pathEffect = DashPathEffect(floatArrayOf(10f, 8f), 0f) }
    private val marqueeFill = Paint().apply { color = 0x223D8BFF }
    private val gridPaint = Paint().apply { color = 0x2A3D8BFF; strokeWidth = 1f }
    private val overlayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = 0xCCFF9F1C.toInt(); strokeWidth = 1.2f * resources.displayMetrics.density }
    private val safePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = 0xDD00C2D1.toInt(); strokeWidth = 1.5f * resources.displayMetrics.density; pathEffect = DashPathEffect(floatArrayOf(14f, 9f), 0f) }
    private val forbidFill = Paint().apply { color = 0x33FF5252 }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 11 * resources.displayMetrics.density }
    private val labelBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xCC1F2227.toInt() }
    private val penPreview = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val modPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val modText = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textAlign = Paint.Align.CENTER; isFakeBoldText = true }
    private val pieceFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x66FF2D8A }
    private val pieceDel = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x88FF5252.toInt() }
    private val pieceLine = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = 0xAAFF2D8A.toInt(); strokeWidth = 1f; pathEffect = DashPathEffect(floatArrayOf(6f, 6f), 0f) }

    override fun onDraw(c: Canvas) {
        val dw = doc.w * zoom; val dh = doc.h * zoom
        c.drawRect(offX + 4, offY + 6, offX + dw + 4, offY + dh + 6, shadow)
        c.save()
        c.clipRect(offX, offY, offX + dw, offY + dh)
        if (doc.bg == null || Color.alpha(doc.bg!!) < 255) c.drawRect(offX, offY, offX + dw, offY + dh, checker)
        c.translate(offX, offY)
        c.scale(zoom, zoom)
        val layers = preview ?: doc.layers
        DRender.drawDoc(c, layers, doc.w, doc.h, doc.bg, imageFn)
        if (mode == Mode.SHAPE) buildShape()?.let { DRender.drawObj(c, it, imageFn) }
        shapePreview?.let { DRender.drawObj(c, it, imageFn) }
        if (mode == Mode.PEN && shapePreview == null && ptsN > 0) {
            penPreview.color = ui.penColor
            for (i in 1 until ptsN) {
                penPreview.strokeWidth = ui.penSize * (0.35f + 0.65f * ptsP[i])
                c.drawLine(ptsX[i - 1], ptsY[i - 1], ptsX[i], ptsY[i], penPreview)
            }
            if (ptsN == 1) { penPreview.strokeWidth = ui.penSize; c.drawPoint(ptsX[0], ptsY[0], penPreview) }
        }
        // şekil oluşturucu parçaları
        if (ui.tool == DTool.INSA && selection.size >= 2) {
            ensurePieces()
            pieceLine.strokeWidth = 1f / zoom
            for (p in pieces) c.drawPath(p.path, if (p in hitPieces) (if (buildDelete) pieceDel else pieceFill) else pieceLine)
        }
        c.restore()

        // ızgara ve kılavuzlar (ekran koordinatında)
        if (ui.grid) drawGrid(c)
        if (ui.overlay != Overlay.YOK) drawOverlay(c)
        if (ui.showGuides) drawSafe(c)

        // seçim
        val sel = if (preview != null) { val ids = selection; layers.flatMap { l -> l.objects.filter { it.id in ids } } } else selectedObjs()
        if (sel.isNotEmpty() && mode != Mode.PEN) {
            if (sel.size > 1) for (o in sel) drawBox(c, Frame(o.x, o.y, o.w, o.h, o.rot), selThin)
            frameOf(sel)?.let { f ->
                drawBox(c, f, selPaint)
                if (mode == Mode.NONE || mode == Mode.RESIZE || mode == Mode.ROTATE) {
                    val pts = handlePoints(f)
                    val small = f.w * zoom < 44 * density || f.h * zoom < 44 * density
                    c.drawLine(pts[1].x, pts[1].y, pts[8].x, pts[8].y, selPaint)
                    for (i in pts.indices) {
                        if (small && i in listOf(1, 3, 5, 7)) continue
                        val r = if (i == 8) 7 * density else 5.5f * density
                        c.drawCircle(pts[i].x, pts[i].y, r, handleFill); c.drawCircle(pts[i].x, pts[i].y, r, selPaint)
                    }
                }
                // boyut etiketi
                val b = Geo.union(sel)!!
                val text = if (mode == Mode.ROTATE && sel.size == 1) "${sel[0].rot.roundToInt()}°" else "${b.w.roundToInt()} × ${b.h.roundToInt()}"
                pill(c, text, sx(b.cx), sy(b.b) + 22 * density)
            }
        }
        // akıllı kılavuzlar
        for (g in guidesX) c.drawLine(sx(g), offY - 2000, sx(g), offY + dh + 2000, guidePaint)
        for (g in guidesY) c.drawLine(offX - 2000, sy(g), offX + dw + 2000, sy(g), guidePaint)
        if (mode == Mode.MARQUEE) {
            val r = RectF(sx(min(startWX, curWX)), sy(min(startWY, curWY)), sx(max(startWX, curWX)), sy(max(startWY, curWY)))
            c.drawRect(r, marqueeFill); c.drawRect(r, marqueePaint)
        }
        if (mode == Mode.PICK) {
            val px = sx(curWX); val py = sy(curWY) - 70 * density
            modPaint.color = pickColor
            c.drawCircle(px, py, 30 * density, modPaint)
            c.drawCircle(px, py, 30 * density, selPaint)
            pill(c, "#%06X".format(pickColor and 0xFFFFFF), px, py + 48 * density)
        }
        drawModifiers(c)
    }

    private fun pill(c: Canvas, text: String, cx: Float, cy: Float) {
        val tw = labelPaint.measureText(text) / 2 + 8 * density
        c.drawRoundRect(cx - tw, cy - 11 * density, cx + tw, cy + 9 * density, 10 * density, 10 * density, labelBg)
        c.drawText(text, cx - tw + 8 * density, cy + 3 * density, labelPaint)
    }

    private fun drawBox(c: Canvas, f: Frame, p: Paint) {
        val path = Path()
        val loc = arrayOf(0f to 0f, 1f to 0f, 1f to 1f, 0f to 1f)
        loc.forEachIndexed { i, (u, v) ->
            val (x, y) = Geo.rotatePoint(f.x + u * f.w, f.y + v * f.h, f.cx, f.cy, f.rot)
            if (i == 0) path.moveTo(sx(x), sy(y)) else path.lineTo(sx(x), sy(y))
        }
        path.close()
        c.drawPath(path, p)
    }

    private fun drawGrid(c: Canvas) {
        var s = gridStep()
        while (s * zoom < 10 * density) s *= 2
        var x = 0f
        while (x <= doc.w) { c.drawLine(sx(x), offY, sx(x), sy(doc.h), gridPaint); x += s }
        var y = 0f
        while (y <= doc.h) { c.drawLine(offX, sy(y), sx(doc.w), sy(y), gridPaint); y += s }
    }

    private fun drawOverlay(c: Canvas) {
        val w = doc.w; val h = doc.h
        when (ui.overlay) {
            Overlay.ALTIN -> {
                val a = 0.381966f; val b = 0.618034f
                for (f in floatArrayOf(a, b)) { c.drawLine(sx(w * f), sy(0f), sx(w * f), sy(h), overlayPaint); c.drawLine(sx(0f), sy(h * f), sx(w), sy(h * f), overlayPaint) }
                // altın sarmal: belgeye sığan en büyük altın dikdörtgende çeyrek yaylar
                val phi = 1.618034f
                var rw: Float; var rh: Float
                if (w >= h) { rh = min(h, w / phi); rw = rh * phi } else { rw = min(w, h / phi); rh = rw * phi }
                var x = (w - rw) / 2; var y = (h - rh) / 2
                val path = Path()
                for (i in 0 until 9) {
                    val landscape = rw >= rh
                    val s = if (landscape) rh else rw
                    val sq: RectF
                    val arc: RectF; val start: Float
                    when (i % 4) {
                        0 -> { sq = RectF(x, y, x + s, y + s); arc = RectF(x, y, x + 2 * s, y + 2 * s); start = 180f; if (landscape) { x += s; rw -= s } else { y += s; rh -= s } }
                        1 -> { sq = RectF(x + rw - s, y, x + rw, y + s); arc = RectF(x + rw - 2 * s, y, x + rw, y + 2 * s); start = 270f; if (landscape) rw -= s else { y += s; rh -= s } }
                        2 -> { sq = RectF(x + rw - s, y + rh - s, x + rw, y + rh); arc = RectF(x + rw - 2 * s, y + rh - 2 * s, x + rw, y + rh); start = 0f; if (landscape) rw -= s else rh -= s }
                        else -> { sq = RectF(x, y + rh - s, x + s, y + rh); arc = RectF(x, y + rh - 2 * s, x + 2 * s, y + rh); start = 90f; if (landscape) { x += s; rw -= s } else rh -= s }
                    }
                    c.drawRect(sx(sq.left), sy(sq.top), sx(sq.right), sy(sq.bottom), overlayPaint)
                    path.arcTo(RectF(sx(arc.left), sy(arc.top), sx(arc.right), sy(arc.bottom)), start, 90f, i == 0)
                    if (rw < 2 || rh < 2) break
                }
                c.drawPath(path, overlayPaint)
            }
            Overlay.LOGO -> {
                val cx = sx(w / 2); val cy = sy(h / 2); val r = min(w, h) / 2 * zoom
                c.drawLine(cx, sy(0f), cx, sy(h), overlayPaint); c.drawLine(sx(0f), cy, sx(w), cy, overlayPaint)
                c.drawLine(cx - r, cy - r, cx + r, cy + r, overlayPaint); c.drawLine(cx - r, cy + r, cx + r, cy - r, overlayPaint)
                for (f in floatArrayOf(1f, 0.618f, 0.382f)) c.drawCircle(cx, cy, r * f, overlayPaint)
                val k = r * 0.7071f
                c.drawRect(cx - k, cy - k, cx + k, cy + k, overlayPaint)
                for (f in floatArrayOf(1f / 3, 2f / 3)) { c.drawLine(sx(w * f), sy(0f), sx(w * f), sy(h), overlayPaint); c.drawLine(sx(0f), sy(h * f), sx(w), sy(h * f), overlayPaint) }
            }
            Overlay.YOK -> {}
        }
    }

    private fun drawSafe(c: Canvas) {
        for (g in doc.preset.guides) {
            val r = RectF(sx(g.box.l), sy(g.box.t), sx(g.box.r), sy(g.box.b))
            if (!g.inside) c.drawRect(r, forbidFill)
            if (g.circle) c.drawOval(r, safePaint) else c.drawRect(r, safePaint)
            if (zoom * min(g.box.w, g.box.h) > 60 * density) {
                val tw = labelPaint.measureText(g.label) + 12 * density
                c.drawRoundRect(r.left + 4 * density, r.top + 4 * density, r.left + 4 * density + tw, r.top + 22 * density, 6 * density, 6 * density, labelBg)
                c.drawText(g.label, r.left + 10 * density, r.top + 17 * density, labelPaint)
            }
        }
    }

    private fun drawModifiers(c: Canvas) {
        val labels = arrayOf("⇧" to "Shift", "⌥" to "Alt")
        for (k in 0..1) {
            val r = modRect(k)
            val on = if (k == 0) shiftOn else altOn
            modPaint.color = if (on) 0xFF3D8BFF.toInt() else 0xCC1F2227.toInt()
            c.drawCircle(r.centerX(), r.centerY(), r.width() / 2, modPaint)
            modText.textSize = 20 * density
            c.drawText(labels[k].first, r.centerX(), r.centerY() + 2 * density, modText)
            modText.textSize = 10 * density
            c.drawText(labels[k].second, r.centerX(), r.centerY() + 16 * density, modText)
        }
    }

    // ================= ders yardımcıları =================
    fun allObjects(): List<DObj> = doc.layers.filter { it.visible }.flatMap { it.objects }
}
