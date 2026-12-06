package com.hydrabon.murekkep

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Region
import android.graphics.RenderNode
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.widget.FrameLayout
import android.widget.OverScroller
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.ink.authoring.InProgressStrokeId
import androidx.ink.authoring.InProgressStrokesFinishedListener
import androidx.ink.authoring.InProgressStrokesView
import androidx.ink.rendering.android.canvas.CanvasStrokeRenderer
import androidx.ink.strokes.Stroke
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.max
import kotlin.math.min

/** Compose'un izlediği editör durumu. */
class EditorUiState {
    var canUndo by mutableStateOf(false)
    var canRedo by mutableStateOf(false)
    var currentPage by mutableIntStateOf(0)
    var pageCount by mutableIntStateOf(1)
    var hasSelection by mutableStateOf(false)
    var hasClipboard by mutableStateOf(false)
    var seekMode by mutableStateOf(false)
    var rulerOn by mutableStateOf(false)
    var pagesVersion by mutableIntStateOf(0)
    /** Sürekli sayfa konumu (hızlı kaydırma tutamacı için): 2.5 = 3. sayfanın ortası. */
    var scrollPos by androidx.compose.runtime.mutableFloatStateOf(0f)
    var message by mutableStateOf<String?>(null)
    var onSeek: (Long) -> Unit = {}
}

private class Action(val pageId: String, val removed: List<InkStroke>, val added: List<InkStroke>)
private class PendingStroke(val pageId: String, val kind: PenKind, val color: Int, val size: Float)
private class LaserTrail { val pts = ArrayList<PointF>(); var end = 0L }
/** Bir silgi sürüklemesinde dokunulan özgün çizgi: kalan noktaların maskesi ve sayfadaki güncel parçaları. */
private class EraseTrack(val orig: InkStroke, val pts: FloatArray) {
    val keep = BooleanArray(pts.size / 2) { true }
    var current: List<InkStroke> = listOf(orig)
    var touched = false
}

private enum class PenMode { NONE, DRAW, ERASE, LASSO_DRAW, LASSO_MOVE, LASSO_SCALE, LASER, SEEK }

@SuppressLint("ViewConstructor")
class EditorView(
    context: Context,
    val nb: Notebook,
    private val settings: Settings,
    val ui: EditorUiState,
) : FrameLayout(context), InProgressStrokesFinishedListener {

    private val density = resources.displayMetrics.density
    private val inkView = InProgressStrokesView(context)
    private val layer = Layer(context)
    private val renderer = CanvasStrokeRenderer.create()
    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    private val loader = Executors.newFixedThreadPool(2)
    var pdf: PdfSource? = nb.pdf?.let { runCatching { PdfSource(it) }.getOrNull() }
        private set

    // --- görünüm dönüşümü: ekran = dünya * zoom + off ---
    private var zoom = 1f
    private var offX = 0f
    private var offY = 0f
    private var initialized = false
    private val GAP = 36f
    private var pageTop = FloatArray(0)
    private var pageLeft = FloatArray(0)
    private var contentW = PageSize.W
    private var contentH = PageSize.A4H

    // --- geçmiş ---
    private val undoStack = ArrayDeque<Action>()
    private val redoStack = ArrayDeque<Action>()

    // --- kalem durumu ---
    private var penPointer = -1
    private var penIsStylus = true
    private var penMode = PenMode.NONE
    private var penPage = -1
    private var strokeId: InProgressStrokeId? = null
    private val pending = HashMap<InProgressStrokeId, PendingStroke>()
    private var ptsX = FloatArray(512)
    private var ptsY = FloatArray(512)
    private var ptsN = 0
    private var pressureSum = 0f
    private var anchorX = 0f
    private var anchorY = 0f
    private var lastMoveTime = 0L
    private var shapePreview: InkStroke? = null
    private var lastPx = 0f
    private var lastPy = 0f
    private var penX = 0f
    private var penY = 0f
    private var currentBrushKind = PenKind.DOLMA
    private var currentColor = 0
    private var currentSize = 0f

    // silgi işlemi: hareketler biriktirilir, kare başına bir kez işlenir
    private val eraseTracks = HashMap<InkStroke, EraseTrack>()  // özgün çizgi -> iz
    private val eraseOwner = HashMap<InkStroke, EraseTrack>()   // sayfadaki parça -> iz
    private var eraseSegs = FloatArray(64)
    private var eraseSegN = 0
    private var eraseScheduled = false
    private val eraseFrame = Runnable { eraseScheduled = false; processErase() }
    private var eraseRadius = 20f
    private val eraseDirty = Region()   // bu sürüklemede değişen yer (sayfa birimi)
    private val eraseRect = Rect()

    // cetvel (ekran koordinatında; açı derece)
    private var rulerCx = 0f
    private var rulerCy = 0f
    private var rulerAngle = 0f
    private var rulerRawAngle = 0f
    private var rulerPlaced = false
    private var rulerGesture = false
    private var rulerPrevFingerAngle = Float.NaN
    private val rulerW get() = 84 * density
    private var ruled = false          // bu çizgi cetvele yapışık
    private var rulerSide = 1f
    private var rulerT0 = 0f
    private var rulerT1 = 0f
    private var rulerPressSum = 0f
    private var rulerPressN = 0
    private var rulerPreview: InkStroke? = null
    private var rulerPreviewScheduled = false
    private val rulerPreviewFrame = Runnable { rulerPreviewScheduled = false; if (ruled && penMode == PenMode.DRAW) { rulerPreview = rulerStroke(); layer.invalidate() } }

    // kement
    private val lassoPath = ArrayList<PointF>()
    private var selPage = -1
    private var selection: List<InkStroke> = emptyList()
    private var selSet: Set<InkStroke> = emptySet()
    private val selBounds = RectF()
    private var dragDx = 0f
    private var dragDy = 0f
    private var dragScale = 1f
    private var dragStartX = 0f
    private var dragStartY = 0f
    private var clipboard: List<InkStroke> = emptyList()
    private val clipBounds = RectF()

    // lazer
    private val laser = ArrayList<LaserTrail>()

    // üzerinde gezinme (hover)
    private var hoverX = -1f
    private var hoverY = -1f
    private var hoverButton = false

    // ses oynatma: bu andan sonra yazılanlar soluk
    var fadeAfter: Long? = null
        set(v) { field = v; layer.invalidate() }

    // --- parmak hareketleri ---
    private val fingers = LinkedHashMap<Int, PointF>()
    private var prevCx = Float.NaN
    private var prevCy = 0f
    private var prevSpan = 0f
    private var gestureStart = 0L
    private var gestureMaxPointers = 0
    private var gestureMoved = 0f
    private var velocity: VelocityTracker? = null
    private val scroller = OverScroller(context)
    private var lastFingerUp = 0L
    private var lastHover = 0L
    private var lastPenUp = 0L
    @Volatile private var released = false

    init {
        setBackgroundColor(0xFF2A2D33.toInt())
        addView(layer, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(inkView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        inkView.addFinishedStrokesListener(this)
        inkView.eagerInit()
        relayout()
        ui.pageCount = nb.pages.size
        isFocusable = true
    }

    // ================= yerleşim =================

    fun relayout() {
        val n = nb.pages.size
        pageTop = FloatArray(n)
        pageLeft = FloatArray(n)
        contentW = nb.pages.maxOfOrNull { it.width } ?: PageSize.W
        var y = 0f
        for (i in 0 until n) {
            val p = nb.pages[i]
            pageTop[i] = y
            pageLeft[i] = (contentW - p.width) / 2f
            y += p.height + GAP
        }
        contentH = max(0f, y - GAP)
        ui.pageCount = n
        ui.pagesVersion++
        layer.invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w == 0) return
        if (!initialized) {
            initialized = true
            zoom = fitZoom()
            offX = (w - contentW * zoom) / 2f
            offY = 16 * density
            val target = nb.lastPage.coerceIn(0, max(0, nb.pages.size - 1))
            if (target > 0) offY = 16 * density - pageTop[target] * zoom
        } else {
            val cxWorld = (oldw / 2f - offX) / zoom
            val cyWorld = (oldh / 2f - offY) / zoom
            val ratio = zoom / fitZoom(oldw)
            zoom = fitZoom() * ratio
            offX = w / 2f - cxWorld * zoom
            offY = h / 2f - cyWorld * zoom
        }
        clampOffsets()
    }

    private fun fitZoom(w: Int = width) = (w - 24 * density) / contentW

    private fun clampOffsets() {
        val w = width.toFloat(); val h = height.toFloat()
        val cw = contentW * zoom
        offX = if (cw <= w) (w - cw) / 2f else offX.coerceIn(w - cw - 12 * density, 12 * density)
        val ch = contentH * zoom
        val minY = min(16 * density, h - ch - 120 * density)
        offY = offY.coerceIn(minY, 16 * density)
        updateCurrentPage()
        updateScrollPos()
    }

    private fun updateScrollPos() {
        if (pageTop.isEmpty()) return
        val wy = (16 * density - offY) / zoom
        var i = 0
        for (k in pageTop.indices) if (pageTop[k] <= wy) i = k
        val h = nb.pages[i].height + GAP
        val f = ((wy - pageTop[i]) / h).coerceIn(0f, 0.999f)
        val pos = (i + f).coerceIn(0f, (pageTop.size - 1).toFloat())
        if (kotlin.math.abs(pos - ui.scrollPos) > 0.0005f) ui.scrollPos = pos
    }

    /** Hızlı kaydırma: sürekli sayfa konumuna atlar. */
    fun scrollToPos(pos: Float) {
        if (pageTop.isEmpty()) return
        val i = pos.toInt().coerceIn(0, pageTop.size - 1)
        val f = (pos - i).coerceIn(0f, 1f)
        scroller.forceFinished(true)
        offY = 16 * density - (pageTop[i] + f * (nb.pages[i].height + GAP)) * zoom
        clampOffsets()
        layer.invalidate()
    }

    fun pageAspect(i: Int): Float = nb.pages.getOrNull(i)?.let { it.width / it.height } ?: 0.707f

    private fun updateCurrentPage() {
        val cy = (height * 0.4f - offY) / zoom
        var cur = 0
        for (i in pageTop.indices) if (pageTop[i] <= cy) cur = i
        if (cur != ui.currentPage) { ui.currentPage = cur; nb.lastPage = cur }
    }

    fun scrollToPage(i: Int) {
        if (i !in pageTop.indices) return
        scroller.forceFinished(true)
        offY = 16 * density - pageTop[i] * zoom
        clampOffsets()
        layer.invalidate()
    }

    /** Ekran noktasının altındaki sayfa (yoksa -1). */
    private fun pageAt(sx: Float, sy: Float, slack: Float = 0f): Int {
        val wx = (sx - offX) / zoom; val wy = (sy - offY) / zoom
        for (i in pageTop.indices) {
            val p = nb.pages[i]
            if (wx >= pageLeft[i] - slack && wx <= pageLeft[i] + p.width + slack && wy >= pageTop[i] - slack && wy <= pageTop[i] + p.height + slack) return i
        }
        return -1
    }

    private fun nearestPage(sy: Float): Int {
        val wy = (sy - offY) / zoom
        var best = 0
        for (i in pageTop.indices) if (pageTop[i] <= wy) best = i
        return best
    }

    private fun toPageX(sx: Float, page: Int) = (sx - offX) / zoom - pageLeft[page]
    private fun toPageY(sy: Float, page: Int) = (sy - offY) / zoom - pageTop[page]

    private fun screenToPageMatrix(page: Int): Matrix = Matrix().apply {
        setTranslate(-offX, -offY)
        postScale(1f / zoom, 1f / zoom)
        postTranslate(-pageLeft[page], -pageTop[page])
    }

    private fun pageToScreenMatrix(page: Int): Matrix = Matrix().apply {
        setTranslate(pageLeft[page], pageTop[page])
        postScale(zoom, zoom)
        postTranslate(offX, offY)
    }

    // ================= yükleme / kayıt =================

    private fun ensureLoaded(i: Int) {
        val p = nb.pages.getOrNull(i) ?: return
        if (p.loaded || p.loading || released) return
        p.loading = true
        loader.execute {
            val list = runCatching { nb.readStrokes(p) }.getOrDefault(emptyList())
            main.post {
                synchronized(p.strokes) { p.strokes.clear(); p.strokes.addAll(list); p.sortStrokes() }
                p.loaded = true; p.loading = false
                bump(p)
                layer.invalidate()
            }
        }
    }

    private val saveRunnable = Runnable { saveDirty() }

    /** Sayfanın çizgileri her değiştiğinde artar; ekrandaki hazır çizim buna göre yenilenir. */
    private val pageVer = HashMap<String, Int>()
    private fun bump(p: Page) { pageVer[p.id] = (pageVer[p.id] ?: 0) + 1 }

    private fun markDirty(p: Page) {
        bump(p)
        p.dirty = true
        main.removeCallbacks(saveRunnable)
        main.postDelayed(saveRunnable, 1200)
    }

    private fun saveDirty() {
        if (released) return
        for (p in nb.pages) {
            if (!p.dirty || !p.loaded) continue
            p.dirty = false
            val snap = synchronized(p.strokes) { ArrayList(p.strokes) }
            io.execute { runCatching { nb.writeStrokes(p, snap) }.onFailure { main.post { ui.message = "Kaydedilemedi: ${it.message}" } } }
        }
    }

    fun saveMetaAsync() { if (!released) io.execute { runCatching { nb.saveMeta() } } }

    /** Bekleyen her şeyi hemen yazar ve bitmesini bekler. */
    fun flush() {
        if (released) return
        main.removeCallbacks(saveRunnable)
        saveDirty()
        io.submit { runCatching { nb.saveMeta() } }.get()
    }

    fun release() {
        if (released) return
        flush()
        released = true
        io.execute {
            runCatching {
                val p0 = nb.pages.firstOrNull() ?: return@runCatching
                val strokes = if (p0.loaded) synchronized(p0.strokes) { ArrayList(p0.strokes) } else nb.readStrokes(p0)
                val bmp = OffscreenDraw.renderBitmap(p0, strokes, pdf, 360)
                Notebook.atomicWrite(nb.coverFile, java.io.ByteArrayOutputStream().also { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 90, it) }.toByteArray())
                bmp.recycle()
            }
        }
        io.shutdown()
        io.awaitTermination(5, java.util.concurrent.TimeUnit.SECONDS)
        loader.shutdownNow()
        pdf?.close()
        pdf = null
    }

    // ================= geçmiş =================

    private fun pageById(id: String) = nb.pages.firstOrNull { it.id == id }

    private fun applyChange(p: Page, remove: Collection<InkStroke>, add: Collection<InkStroke>) {
        synchronized(p.strokes) {
            if (remove.isNotEmpty()) { val set = remove.toHashSet(); p.strokes.removeAll { it in set } }
            p.strokes.addAll(add)
            p.sortStrokes()
        }
        markDirty(p)
    }

    private fun commit(p: Page, removed: List<InkStroke>, added: List<InkStroke>, alreadyApplied: Boolean = false) {
        if (removed.isEmpty() && added.isEmpty()) return
        if (!alreadyApplied) applyChange(p, removed, added) else markDirty(p)
        undoStack.addLast(Action(p.id, removed, added))
        if (undoStack.size > 300) undoStack.removeFirst()
        redoStack.clear()
        updateHistory()
        layer.invalidate()
    }

    private fun updateHistory() { ui.canUndo = undoStack.isNotEmpty(); ui.canRedo = redoStack.isNotEmpty() }

    fun undo() {
        val a = undoStack.removeLastOrNull() ?: return
        clearSelection()
        pageById(a.pageId)?.let { applyChange(it, a.added, a.removed) }
        redoStack.addLast(a)
        updateHistory(); layer.invalidate()
        performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
    }

    fun redo() {
        val a = redoStack.removeLastOrNull() ?: return
        clearSelection()
        pageById(a.pageId)?.let { applyChange(it, a.removed, a.added) }
        undoStack.addLast(a)
        updateHistory(); layer.invalidate()
        performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
    }

    // ================= ink geri çağrısı =================

    override fun onStrokesFinished(strokes: Map<InProgressStrokeId, Stroke>) {
        for ((id, stroke) in strokes) {
            val info = pending.remove(id) ?: continue
            val p = pageById(info.pageId) ?: continue
            commit(p, emptyList(), listOf(InkStroke(stroke, info.kind, info.color, info.size)))
        }
        inkView.removeFinishedStrokes(strokes.keys)
        layer.invalidate()
    }

    // ================= dokunma =================

    override fun onInterceptTouchEvent(ev: MotionEvent) = true
    override fun onInterceptHoverEvent(event: MotionEvent) = true

    private fun stylusButton(e: MotionEvent): Boolean {
        val b = e.buttonState
        return (b and (MotionEvent.BUTTON_STYLUS_PRIMARY or MotionEvent.BUTTON_STYLUS_SECONDARY or MotionEvent.BUTTON_SECONDARY or MotionEvent.BUTTON_TERTIARY)) != 0
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val idx = e.actionIndex
                val tool = e.getToolType(idx)
                val isPen = tool == MotionEvent.TOOL_TYPE_STYLUS || tool == MotionEvent.TOOL_TYPE_ERASER
                if (isPen) {
                    if (penPointer != -1) return true
                    cancelGesture()
                    beginPen(e, idx, true)
                } else {
                    if (penPointer != -1 && penIsStylus) return true // avuç içi
                    val now = SystemClock.uptimeMillis()
                    // kalem ekranın üstündeyken ya da yeni kalkmışken gelen dokunuş büyük ihtimalle avuç içi
                    if (fingers.isEmpty() && penPointer == -1 && (now - lastHover < 350 || now - lastPenUp < 250)) return true
                    if (penPointer != -1 && !penIsStylus) {
                        // parmakla çizerken ikinci parmak: çizimi iptal et, harekete geç
                        val firstId = penPointer
                        val fi = e.findPointerIndex(firstId)
                        cancelPen()
                        if (fi >= 0) fingerDown(e, fi)
                        fingerDown(e, idx)
                        return true
                    }
                    if (settings.fingerDraws && fingers.isEmpty() && e.actionMasked == MotionEvent.ACTION_DOWN && SystemClock.uptimeMillis() - lastFingerUp > 120 && !onRuler(e.getX(idx), e.getY(idx))) {
                        beginPen(e, idx, false)
                    } else {
                        fingerDown(e, idx)
                    }
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (penPointer != -1) penMove(e)
                if (fingers.isNotEmpty()) gestureMove(e)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val idx = e.actionIndex
                val id = e.getPointerId(idx)
                val canceled = (e.flags and MotionEvent.FLAG_CANCELED) != 0
                if (id == penPointer) {
                    if (canceled) cancelPen() else penUp(e, idx)
                } else if (fingers.containsKey(id)) fingerUp(e, idx)
            }
            MotionEvent.ACTION_CANCEL -> { cancelPen(); cancelGesture() }
        }
        return true
    }

    override fun onHoverEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_HOVER_ENTER, MotionEvent.ACTION_HOVER_MOVE -> { hoverX = e.x; hoverY = e.y; hoverButton = stylusButton(e); lastHover = SystemClock.uptimeMillis() }
            MotionEvent.ACTION_HOVER_EXIT -> { hoverX = -1f; hoverY = -1f }
        }
        layer.invalidate()
        return true
    }

    // ---------- kalem ----------

    private fun beginPen(e: MotionEvent, idx: Int, stylus: Boolean) {
        val id = e.getPointerId(idx)
        val x = e.getX(idx); val y = e.getY(idx)
        penPointer = id; penIsStylus = stylus
        penX = x; penY = y
        val button = stylus && (stylusButton(e) || e.getToolType(idx) == MotionEvent.TOOL_TYPE_ERASER)
        var tool = settings.tool
        if (button) {
            when (settings.penButton) {
                PenButtonAction.SILGI -> tool = Tool.SILGI
                PenButtonAction.KEMENT -> tool = Tool.KEMENT
                PenButtonAction.YOK -> {}
            }
            if (e.getToolType(idx) == MotionEvent.TOOL_TYPE_ERASER) tool = Tool.SILGI
        }
        if (ui.seekMode && !button) { penMode = PenMode.SEEK; return }
        requestUnbufferedDispatch(e)
        when (tool) {
            Tool.KALEM, Tool.FOSFORLU -> startDraw(e, idx, tool)
            Tool.SILGI -> {
                val page = pageAt(x, y, 20f).takeIf { it >= 0 } ?: nearestPage(y)
                if (!nb.pages[page].loaded) { penMode = PenMode.NONE; return }
                penMode = PenMode.ERASE; penPage = page
                resetErase()
                eraseRadius = settings.eraserRadius
                lastPx = toPageX(x, page); lastPy = toPageY(y, page)
                eraseAt(lastPx, lastPy, lastPx, lastPy)
            }
            Tool.KEMENT -> startLasso(x, y)
            Tool.LAZER -> { penMode = PenMode.LASER; laser += LaserTrail().also { it.pts += PointF(x, y) }; layer.invalidate() }
        }
    }

    private fun startDraw(e: MotionEvent, idx: Int, tool: Tool) {
        val x = e.getX(idx); val y = e.getY(idx)
        val page = pageAt(x, y)
        if (page < 0 || !nb.pages[page].loaded) { penMode = PenMode.NONE; if (page >= 0) ensureLoaded(page); return }
        clearSelection()
        penMode = PenMode.DRAW; penPage = page
        currentBrushKind = if (tool == Tool.FOSFORLU) PenKind.FOSFORLU else settings.penKind
        currentColor = settings.currentColor
        currentSize = settings.currentSize
        ruled = false; rulerPreview = null
        if (ui.rulerOn) {
            val across = rulerAcross(x, y)
            if (abs(across) <= rulerW / 2 + 28 * density) {
                // cetvelin üstünde ya da kenarına yakın: çizgi en yakın kenara yapışır
                ruled = true
                rulerSide = if (across < 0) -1f else 1f
                rulerT0 = rulerAlong(x, y); rulerT1 = rulerT0
                rulerPressSum = e.getPressure(idx); rulerPressN = 1
                shapePreview = null
                main.removeCallbacks(holdCheck)
                return
            }
        }
        val brush = Brushes.make(currentBrushKind, currentColor, currentSize)
        val id = inkView.startStroke(e, e.getPointerId(idx), brush, screenToPageMatrix(page), Matrix())
        strokeId = id
        pending[id] = PendingStroke(nb.pages[page].id, currentBrushKind, currentColor, currentSize)
        ptsN = 0; pressureSum = 0f
        addPoint(toPageX(x, page), toPageY(y, page), e.getPressure(idx))
        anchorX = x; anchorY = y; lastMoveTime = SystemClock.uptimeMillis()
        shapePreview = null
        main.removeCallbacks(holdCheck)
        if (settings.shapeHold) main.postDelayed(holdCheck, 120)
    }

    private fun addPoint(x: Float, y: Float, p: Float) {
        if (ptsN == ptsX.size) { ptsX = ptsX.copyOf(ptsN * 2); ptsY = ptsY.copyOf(ptsN * 2) }
        ptsX[ptsN] = x; ptsY[ptsN] = y; ptsN++
        pressureSum += p
    }

    private val holdCheck = object : Runnable {
        override fun run() {
            if (penMode != PenMode.DRAW || shapePreview != null) return
            val now = SystemClock.uptimeMillis()
            if (now - lastMoveTime >= 550 && ptsN >= 6) {
                val shape = ShapeRecognizer.recognize(ptsX, ptsY, ptsN)
                if (shape != null) {
                    val brush = Brushes.make(currentBrushKind, currentColor, currentSize)
                    val st = ShapeRecognizer.toStroke(shape, brush, pressureSum / max(1, ptsN))
                    if (st != null) {
                        strokeId?.let { pending.remove(it); inkView.cancelStroke(it) }
                        strokeId = null
                        shapePreview = InkStroke(st, currentBrushKind, currentColor, currentSize)
                        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        layer.invalidate()
                        return
                    }
                }
                lastMoveTime = now + 100000 // bu çizgide bir daha deneme
                return
            }
            main.postDelayed(this, 80)
        }
    }

    private fun penMove(e: MotionEvent) {
        val idx = e.findPointerIndex(penPointer)
        if (idx < 0) return
        val x = e.getX(idx); val y = e.getY(idx)
        penX = x; penY = y
        when (penMode) {
            PenMode.DRAW -> {
                if (ruled) {
                    for (h in 0 until e.historySize) { rulerPressSum += e.getHistoricalPressure(idx, h); rulerPressN++ }
                    rulerPressSum += e.getPressure(idx); rulerPressN++
                    rulerT1 = rulerAlong(x, y)
                    if (!rulerPreviewScheduled) { rulerPreviewScheduled = true; postOnAnimation(rulerPreviewFrame) }
                    return
                }
                val id = strokeId
                if (id != null) {
                    inkView.addToStroke(e, penPointer, id)
                    for (h in 0 until e.historySize) addPoint(toPageX(e.getHistoricalX(idx, h), penPage), toPageY(e.getHistoricalY(idx, h), penPage), e.getHistoricalPressure(idx, h))
                    addPoint(toPageX(x, penPage), toPageY(y, penPage), e.getPressure(idx))
                    if (hypot(x - anchorX, y - anchorY) > 7 * density) { anchorX = x; anchorY = y; lastMoveTime = SystemClock.uptimeMillis() }
                }
            }
            PenMode.ERASE -> {
                for (h in 0 until e.historySize) {
                    val px = toPageX(e.getHistoricalX(idx, h), penPage); val py = toPageY(e.getHistoricalY(idx, h), penPage)
                    eraseAt(lastPx, lastPy, px, py); lastPx = px; lastPy = py
                }
                val px = toPageX(x, penPage); val py = toPageY(y, penPage)
                eraseAt(lastPx, lastPy, px, py); lastPx = px; lastPy = py
                layer.invalidate()
            }
            PenMode.LASSO_DRAW -> {
                for (h in 0 until e.historySize) lassoPath += PointF(e.getHistoricalX(idx, h), e.getHistoricalY(idx, h))
                lassoPath += PointF(x, y); layer.invalidate()
            }
            PenMode.LASSO_MOVE -> { dragDx = (x - dragStartX) / zoom; dragDy = (y - dragStartY) / zoom; layer.invalidate() }
            PenMode.LASSO_SCALE -> {
                val ox = selBounds.left; val oy = selBounds.top
                val sx0 = toPageX(dragStartX, selPage) - ox; val sy0 = toPageY(dragStartY, selPage) - oy
                val sx1 = toPageX(x, selPage) - ox; val sy1 = toPageY(y, selPage) - oy
                dragScale = (((sx1 / max(1f, sx0)) + (sy1 / max(1f, sy0))) / 2f).coerceIn(0.15f, 8f)
                layer.invalidate()
            }
            PenMode.LASER -> { laser.lastOrNull()?.pts?.add(PointF(x, y)); layer.invalidate() }
            else -> {}
        }
    }

    private fun penUp(e: MotionEvent, idx: Int) {
        val x = e.getX(idx); val y = e.getY(idx)
        main.removeCallbacks(holdCheck)
        when (penMode) {
            PenMode.DRAW -> {
                val sp = shapePreview
                if (ruled) {
                    removeCallbacks(rulerPreviewFrame); rulerPreviewScheduled = false
                    rulerT1 = rulerAlong(x, y)
                    rulerStroke()?.let { commit(nb.pages[penPage], emptyList(), listOf(it)) }
                    ruled = false; rulerPreview = null
                } else if (sp != null) {
                    commit(nb.pages[penPage], emptyList(), listOf(sp))
                    shapePreview = null
                } else strokeId?.let { inkView.finishStroke(e, penPointer, it) }
            }
            PenMode.ERASE -> finishErase()
            PenMode.LASSO_DRAW -> finishLasso()
            PenMode.LASSO_MOVE, PenMode.LASSO_SCALE -> finishDrag()
            PenMode.LASER -> { laser.lastOrNull()?.end = SystemClock.uptimeMillis(); layer.invalidate() }
            PenMode.SEEK -> seekAt(x, y)
            PenMode.NONE -> {}
        }
        strokeId = null
        if (penIsStylus) lastPenUp = SystemClock.uptimeMillis()
        penPointer = -1
        penMode = PenMode.NONE
        layer.invalidate()
    }

    private fun cancelPen() {
        main.removeCallbacks(holdCheck)
        strokeId?.let { pending.remove(it); inkView.cancelStroke(it) }
        strokeId = null
        shapePreview = null
        removeCallbacks(rulerPreviewFrame); rulerPreviewScheduled = false
        ruled = false; rulerPreview = null
        if (penMode == PenMode.ERASE) finishErase()
        if (penMode == PenMode.LASSO_DRAW) lassoPath.clear()
        if (penMode == PenMode.LASSO_MOVE || penMode == PenMode.LASSO_SCALE) { dragDx = 0f; dragDy = 0f; dragScale = 1f }
        penPointer = -1
        penMode = PenMode.NONE
        layer.invalidate()
    }

    // ---------- silgi ----------

    /** Silgi parçasını biriktirir; asıl iş kare başına bir kez [processErase]'de yapılır. */
    private fun eraseAt(ax: Float, ay: Float, bx: Float, by: Float) {
        if (eraseSegN + 4 > eraseSegs.size) eraseSegs = eraseSegs.copyOf(eraseSegs.size * 2)
        eraseSegs[eraseSegN++] = ax; eraseSegs[eraseSegN++] = ay; eraseSegs[eraseSegN++] = bx; eraseSegs[eraseSegN++] = by
        if (!eraseScheduled) { eraseScheduled = true; postOnAnimation(eraseFrame) }
    }

    private fun resetErase() {
        removeCallbacks(eraseFrame); eraseScheduled = false
        eraseTracks.clear(); eraseOwner.clear(); eraseSegN = 0
        eraseDirty.setEmpty()
    }

    private fun segsHit(s: InkStroke, r: Float): Boolean {
        var k = 0
        while (k < eraseSegN) {
            if (StrokeOps.hits(s, eraseSegs[k], eraseSegs[k + 1], eraseSegs[k + 2], eraseSegs[k + 3], r)) return true
            k += 4
        }
        return false
    }

    private fun processErase() {
        if (eraseSegN == 0 || penPage !in nb.pages.indices) { eraseSegN = 0; return }
        val p = nb.pages[penPage]
        val r = eraseRadius
        val onlyHl = settings.eraseOnlyHighlighter
        val partial = settings.eraserMode == EraserMode.KISMI
        var minX = Float.MAX_VALUE; var minY = Float.MAX_VALUE; var maxX = -Float.MAX_VALUE; var maxY = -Float.MAX_VALUE
        var k = 0
        while (k < eraseSegN) {
            minX = min(minX, min(eraseSegs[k], eraseSegs[k + 2])); maxX = max(maxX, max(eraseSegs[k], eraseSegs[k + 2]))
            minY = min(minY, min(eraseSegs[k + 1], eraseSegs[k + 3])); maxY = max(maxY, max(eraseSegs[k + 1], eraseSegs[k + 3]))
            k += 4
        }
        // değişebilecek yer: yalnız burası yeniden çizilir, gerisi hazır çizimden gelir
        val margin = r + 60f
        k = 0
        while (k < eraseSegN) {
            eraseRect.set(
                kotlin.math.floor(min(eraseSegs[k], eraseSegs[k + 2]) - margin).toInt(), kotlin.math.floor(min(eraseSegs[k + 1], eraseSegs[k + 3]) - margin).toInt(),
                kotlin.math.ceil(max(eraseSegs[k], eraseSegs[k + 2]) + margin).toInt(), kotlin.math.ceil(max(eraseSegs[k + 1], eraseSegs[k + 3]) + margin).toInt())
            eraseDirty.op(eraseRect, Region.Op.UNION)
            k += 4
        }
        val candidates = synchronized(p.strokes) { ArrayList(p.strokes) }
        val seen = HashSet<EraseTrack>()
        var changed = false
        for (s in candidates) {
            if (onlyHl && s.kind != PenKind.FOSFORLU) continue
            val pad = r + s.size
            val b = s.bounds
            if (b.right < minX - pad || b.left > maxX + pad || b.bottom < minY - pad || b.top > maxY + pad) continue
            val tr = eraseOwner[s] ?: eraseTracks[s]
            if (!partial || s.text != null) {
                // çizgi silgisi ya da yazı satırı: değdiği parça bütün olarak gider
                if (!segsHit(s, r)) continue
                val t = tr ?: EraseTrack(s, FloatArray(0)).also { eraseTracks[s] = it; eraseOwner[s] = it }
                if (t.current.isEmpty()) continue
                replaceParts(p, t, t.current.filter { it !== s })
                changed = true
                continue
            }
            if (tr != null && !seen.add(tr)) continue
            val t = tr ?: EraseTrack(s, s.points()).also { eraseTracks[s] = it; eraseOwner[s] = it; seen += it }
            if (t.current.isEmpty()) continue
            val rr = r + t.orig.size * 0.35f
            val pts = t.pts
            var any = false
            for (i in t.keep.indices) {
                if (!t.keep[i]) continue
                val px = pts[i * 2]; val py = pts[i * 2 + 1]
                if (px < minX - rr || px > maxX + rr || py < minY - rr || py > maxY + rr) continue
                var j = 0
                while (j < eraseSegN) {
                    if (ShapeRecognizer.segDist(px, py, eraseSegs[j], eraseSegs[j + 1], eraseSegs[j + 2], eraseSegs[j + 3]) <= rr) { t.keep[i] = false; any = true; break }
                    j += 4
                }
            }
            if (any) { replaceParts(p, t, StrokeOps.keepParts(t.orig, t.keep)); changed = true }
        }
        eraseSegN = 0
        if (changed) layer.invalidate()
    }

    /** İzin sayfadaki parçalarını yenileriyle değiştirir; sıra bozulmaz (parçalar özgünün sırasını taşır). */
    private fun replaceParts(p: Page, t: EraseTrack, parts: List<InkStroke>) {
        synchronized(p.strokes) {
            val old = t.current
            var idx = if (old.isEmpty()) -1 else p.strokes.indexOf(old[0])
            if (old.isNotEmpty()) { val set = old.toHashSet(); p.strokes.removeAll { it in set } }
            if (idx < 0 || idx > p.strokes.size) idx = p.strokes.size
            p.strokes.addAll(idx, parts)
        }
        for (o in t.current) if (o !== t.orig) eraseOwner.remove(o)
        for (n in parts) eraseOwner[n] = t
        t.current = parts
        t.touched = true
    }

    private fun finishErase() {
        removeCallbacks(eraseFrame); eraseScheduled = false
        processErase()
        val touched = eraseTracks.values.filter { it.touched }
        if (touched.isNotEmpty() && penPage in nb.pages.indices) {
            commit(nb.pages[penPage], touched.map { it.orig }, touched.flatMap { it.current }, alreadyApplied = true)
        }
        eraseTracks.clear(); eraseOwner.clear(); eraseSegN = 0
        eraseDirty.setEmpty()
    }

    // ---------- cetvel ----------

    fun toggleRuler() {
        ui.rulerOn = !ui.rulerOn
        if (ui.rulerOn && !rulerPlaced) {
            rulerCx = width / 2f; rulerCy = height * 0.45f; rulerAngle = 0f; rulerRawAngle = 0f
            rulerPlaced = true
        }
        layer.invalidate()
    }

    private fun rulerAlong(x: Float, y: Float): Float {
        val a = Math.toRadians(rulerAngle.toDouble())
        return (x - rulerCx) * cos(a).toFloat() + (y - rulerCy) * sin(a).toFloat()
    }

    private fun rulerAcross(x: Float, y: Float): Float {
        val a = Math.toRadians(rulerAngle.toDouble())
        return -(x - rulerCx) * sin(a).toFloat() + (y - rulerCy) * cos(a).toFloat()
    }

    private fun onRuler(x: Float, y: Float) = ui.rulerOn && abs(rulerAcross(x, y)) <= rulerW / 2

    /** Cetvel kenarı boyunca, kalemin başladığı yerden şimdiki yerine dümdüz çizgi. */
    private fun rulerStroke(): InkStroke? {
        val page = penPage
        if (page !in nb.pages.indices) return null
        if (abs(rulerT1 - rulerT0) < 2 * density) return null
        val a = Math.toRadians(rulerAngle.toDouble())
        val ux = cos(a).toFloat(); val uy = sin(a).toFloat()
        val off = rulerSide * (rulerW / 2 + currentSize * zoom / 2 + 1.5f * density)
        val ax = rulerCx + ux * rulerT0 - uy * off; val ay = rulerCy + uy * rulerT0 + ux * off
        val bx = rulerCx + ux * rulerT1 - uy * off; val by = rulerCy + uy * rulerT1 + ux * off
        val pax = toPageX(ax, page); val pay = toPageY(ay, page)
        val pbx = toPageX(bx, page); val pby = toPageY(by, page)
        val len = hypot(pbx - pax, pby - pay)
        val n = max(2, (len / 3f).toInt() + 1)
        val pressure = (rulerPressSum / max(1, rulerPressN)).coerceIn(0.05f, 1f)
        val batch = androidx.ink.strokes.MutableStrokeInputBatch()
        for (i in 0 until n) {
            val f = i.toFloat() / (n - 1)
            runCatching {
                batch.add(androidx.ink.brush.InputToolType.STYLUS, pax + (pbx - pax) * f, pay + (pby - pay) * f, i * 4L,
                    androidx.ink.strokes.StrokeInput.NO_STROKE_UNIT_LENGTH, pressure, androidx.ink.strokes.StrokeInput.NO_TILT, androidx.ink.strokes.StrokeInput.NO_ORIENTATION)
            }
        }
        if (batch.size < 2) return null
        return InkStroke(Stroke(Brushes.make(currentBrushKind, currentColor, currentSize), batch), currentBrushKind, currentColor, currentSize)
    }

    /** 0, 45, 90... derecelere 3 dereceden yakınsa oraya yapışır. */
    private fun snapAngle(a: Float): Float {
        val near = (a / 45f).roundToInt() * 45f
        return if (abs(a - near) <= 3f) near else a
    }

    // ---------- kement ----------

    private fun selectionScreenRect(): RectF? {
        if (selection.isEmpty() || selPage < 0) return null
        val m = pageToScreenMatrix(selPage)
        val r = RectF(selBounds)
        m.mapRect(r)
        r.inset(-8 * density, -8 * density)
        return r
    }

    private fun startLasso(x: Float, y: Float) {
        val r = selectionScreenRect()
        if (r != null) {
            val hx = r.right; val hy = r.bottom
            if (hypot(x - hx, y - hy) < 28 * density) {
                penMode = PenMode.LASSO_SCALE; dragStartX = x; dragStartY = y; dragScale = 1f; return
            }
            if (r.contains(x, y)) {
                penMode = PenMode.LASSO_MOVE; dragStartX = x; dragStartY = y; dragDx = 0f; dragDy = 0f; return
            }
        }
        clearSelection()
        penMode = PenMode.LASSO_DRAW
        lassoPath.clear(); lassoPath += PointF(x, y)
        penPage = pageAt(x, y).takeIf { it >= 0 } ?: nearestPage(y)
    }

    private fun finishLasso() {
        val page = penPage
        if (lassoPath.size < 3 || page < 0) { lassoPath.clear(); return }
        val poly = FloatArray(lassoPath.size * 2)
        lassoPath.forEachIndexed { i, pt -> poly[i * 2] = toPageX(pt.x, page); poly[i * 2 + 1] = toPageY(pt.y, page) }
        lassoPath.clear()
        var minX = Float.MAX_VALUE; var minY = Float.MAX_VALUE; var maxX = -Float.MAX_VALUE; var maxY = -Float.MAX_VALUE
        for (i in 0 until poly.size / 2) { minX = min(minX, poly[i * 2]); maxX = max(maxX, poly[i * 2]); minY = min(minY, poly[i * 2 + 1]); maxY = max(maxY, poly[i * 2 + 1]) }
        val p = nb.pages[page]
        val sel = synchronized(p.strokes) { ArrayList(p.strokes) }.filter { s ->
            val b = s.bounds
            b.right >= minX && b.left <= maxX && b.bottom >= minY && b.top <= maxY && StrokeOps.inLasso(s, poly)
        }
        setSelection(page, sel)
    }

    private fun setSelection(page: Int, sel: List<InkStroke>) {
        selPage = page
        selection = sel
        selSet = sel.toHashSet()
        selBounds.setEmpty()
        sel.forEachIndexed { i, s -> if (i == 0) selBounds.set(s.bounds) else selBounds.union(s.bounds) }
        ui.hasSelection = sel.isNotEmpty()
        layer.invalidate()
    }

    fun clearSelection() {
        if (selection.isEmpty()) return
        selection = emptyList(); selSet = emptySet(); selPage = -1
        ui.hasSelection = false
        layer.invalidate()
    }

    private fun finishDrag() {
        val p = nb.pages.getOrNull(selPage) ?: return
        val moved = if (penMode == PenMode.LASSO_MOVE) abs(dragDx) > 0.5f || abs(dragDy) > 0.5f else abs(dragScale - 1f) > 0.01f
        if (moved) {
            val ox = selBounds.left; val oy = selBounds.top
            val out = selection.mapNotNull {
                if (penMode == PenMode.LASSO_MOVE) StrokeOps.transform(it, dragDx, dragDy) else StrokeOps.transform(it, 0f, 0f, dragScale, ox, oy)
            }
            commit(p, selection, out)
            dragDx = 0f; dragDy = 0f; dragScale = 1f
            setSelection(selPage, out)
        }
        dragDx = 0f; dragDy = 0f; dragScale = 1f
    }

    fun deleteSelection() {
        val p = nb.pages.getOrNull(selPage) ?: return
        commit(p, selection, emptyList())
        clearSelection()
    }

    fun recolorSelection(color: Int) {
        val p = nb.pages.getOrNull(selPage) ?: return
        val out = selection.mapNotNull { StrokeOps.recolor(it, color) }
        commit(p, selection, out)
        setSelection(selPage, out)
    }

    // ---------- yazıya çevir ----------

    /** Seçimdeki el yazısı, satır satır. */
    fun selectionLines(): List<List<InkStroke>> = Handwriting.splitLines(selection)

    /**
     * Seçili el yazısını düz yazıyla değiştirir. Her satır kendi el yazısının yerine oturur;
     * kullanıcı satır sayısını artırdıysa fazlası alt alta eklenir. Tek adımda geri alınır.
     */
    fun replaceWithText(lines: List<List<InkStroke>>, text: String) {
        val p = nb.pages.getOrNull(selPage) ?: return
        if (lines.isEmpty()) return
        val texts = text.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
        if (texts.isEmpty()) return
        val removed = lines.flatten()
        val removedSet = removed.toHashSet()
        val added = ArrayList<InkStroke>()
        var lastBox = RectF()
        texts.forEachIndexed { i, t ->
            val src = lines.getOrNull(i)
            val box = if (src != null) Handwriting.inkBox(src) else RectF(lastBox).apply { offset(0f, height() * 1.5f) }
            if (box.height() < 4f) box.inset(0f, -(4f - box.height()) / 2f)
            val color = src?.groupingBy { it.color }?.eachCount()?.maxByOrNull { it.value }?.key ?: added.lastOrNull()?.color ?: removed.first().color
            TextDraw.fitToBox(t, box, color)?.let { added += it }
            lastBox = RectF(box)
        }
        if (added.isEmpty()) return
        val keep = selection.filter { it !in removedSet }
        commit(p, removed, added)
        setSelection(selPage, keep + added)
    }

    fun copySelection() {
        if (selection.isEmpty()) return
        clipboard = selection
        clipBounds.set(selBounds)
        ui.hasClipboard = true
        ui.message = "Kopyalandı"
    }

    fun duplicateSelection() {
        val p = nb.pages.getOrNull(selPage) ?: return
        val out = selection.mapNotNull { StrokeOps.copyNew(it, 30f, 30f) }
        commit(p, emptyList(), out)
        setSelection(selPage, out)
    }

    fun paste() {
        if (clipboard.isEmpty()) return
        val page = ui.currentPage.coerceIn(0, nb.pages.size - 1)
        val p = nb.pages[page]
        if (!p.loaded) return
        val cx = toPageX(width / 2f, page); val cy = toPageY(height / 2f, page)
        val dx = cx - clipBounds.centerX(); val dy = cy - clipBounds.centerY()
        val out = clipboard.mapNotNull { StrokeOps.copyNew(it, dx, dy) }
        commit(p, emptyList(), out)
        setSelection(page, out)
    }

    // ---------- ses: yazıya dokun, o ana git ----------

    private fun seekAt(x: Float, y: Float) {
        val page = pageAt(x, y)
        if (page < 0) return
        val p = nb.pages[page]
        val px = toPageX(x, page); val py = toPageY(y, page)
        val r = 18f / zoom * density
        val hit = synchronized(p.strokes) { ArrayList(p.strokes) }.lastOrNull { StrokeOps.hits(it, px, py, px, py, r) }
        if (hit != null) ui.onSeek(hit.createdAt) else ui.message = "Orada yazı yok"
    }

    // ---------- parmak: kaydır, yakınlaştır, iki parmakla geri al ----------

    private fun fingerDown(e: MotionEvent, idx: Int) {
        if (fingers.isEmpty()) {
            gestureStart = SystemClock.uptimeMillis()
            gestureMaxPointers = 0
            gestureMoved = 0f
            rulerGesture = onRuler(e.getX(idx), e.getY(idx))
            rulerRawAngle = rulerAngle
            scroller.forceFinished(true)
            velocity?.recycle(); velocity = VelocityTracker.obtain()
        }
        fingers[e.getPointerId(idx)] = PointF(e.getX(idx), e.getY(idx))
        gestureMaxPointers = max(gestureMaxPointers, fingers.size)
        prevCx = Float.NaN
        velocity?.addMovement(e)
    }

    private fun gestureMove(e: MotionEvent) {
        velocity?.addMovement(e)
        var cx = 0f; var cy = 0f; var n = 0
        for ((id, pt) in fingers) {
            val i = e.findPointerIndex(id)
            if (i < 0) continue
            pt.set(e.getX(i), e.getY(i))
            cx += pt.x; cy += pt.y; n++
        }
        if (n == 0) return
        cx /= n; cy /= n
        var span = 0f
        if (n >= 2) { for ((_, pt) in fingers) span += hypot(pt.x - cx, pt.y - cy); span /= n }
        val fingerAngle = if (n >= 2) fingers.values.take(2).let { (a, b) -> Math.toDegrees(kotlin.math.atan2((b.y - a.y).toDouble(), (b.x - a.x).toDouble())).toFloat() } else Float.NaN
        if (prevCx.isNaN()) { prevCx = cx; prevCy = cy; prevSpan = span; rulerPrevFingerAngle = fingerAngle; return }
        val dx = cx - prevCx; val dy = cy - prevCy
        gestureMoved += abs(dx) + abs(dy)
        if (rulerGesture) {
            // cetvel: sürükle, iki parmakla döndür
            if (!fingerAngle.isNaN() && !rulerPrevFingerAngle.isNaN()) {
                var d = fingerAngle - rulerPrevFingerAngle
                if (d > 180f) d -= 360f
                if (d < -180f) d += 360f
                rulerRawAngle += d
                val newAngle = snapAngle(rulerRawAngle)
                val turn = Math.toRadians((newAngle - rulerAngle).toDouble())
                val rx = rulerCx - cx; val ry = rulerCy - cy
                rulerCx = cx + rx * cos(turn).toFloat() - ry * sin(turn).toFloat()
                rulerCy = cy + rx * sin(turn).toFloat() + ry * cos(turn).toFloat()
                rulerAngle = newAngle
            }
            rulerCx += dx; rulerCy += dy
            rulerCx = rulerCx.coerceIn(0f, width.toFloat()); rulerCy = rulerCy.coerceIn(0f, height.toFloat())
            prevCx = cx; prevCy = cy; prevSpan = span; rulerPrevFingerAngle = fingerAngle
            layer.invalidate()
            return
        }
        offX += dx; offY += dy
        if (n >= 2 && prevSpan > 10f && span > 10f) {
            val f = span / prevSpan
            gestureMoved += abs(span - prevSpan)
            val nz = (zoom * f).coerceIn(fitZoom() * 0.35f, fitZoom() * 8f)
            val k = nz / zoom
            offX = cx - (cx - offX) * k
            offY = cy - (cy - offY) * k
            zoom = nz
        }
        prevCx = cx; prevCy = cy; prevSpan = span; rulerPrevFingerAngle = fingerAngle
        clampOffsets()
        layer.invalidate()
    }

    private fun fingerUp(e: MotionEvent, idx: Int) {
        velocity?.addMovement(e)
        fingers.remove(e.getPointerId(idx))
        prevCx = Float.NaN
        if (fingers.isNotEmpty()) return
        lastFingerUp = SystemClock.uptimeMillis()
        if (rulerGesture) { rulerGesture = false; layer.invalidate(); return }
        val dur = lastFingerUp - gestureStart
        if (gestureMoved < 30 * density && dur < 380 && settings.twoFingerUndo) {
            if (gestureMaxPointers == 2) { undo(); return }
            if (gestureMaxPointers >= 3) { redo(); return }
        }
        if (gestureMaxPointers == 1 && gestureMoved > 10) {
            velocity?.let { v ->
                v.computeCurrentVelocity(1000)
                val w = width; val h = height
                val cw = contentW * zoom; val ch = contentH * zoom
                val minX = if (cw <= w) offX.toInt() else (w - cw - 12 * density).toInt()
                val maxX = if (cw <= w) offX.toInt() else (12 * density).toInt()
                val minY = min(16 * density, h - ch - 120 * density).toInt()
                scroller.fling(offX.toInt(), offY.toInt(), v.xVelocity.toInt(), v.yVelocity.toInt(), minX, maxX, minY, (16 * density).toInt())
                layer.postInvalidateOnAnimation()
            }
        }
    }

    private fun cancelGesture() {
        fingers.clear()
        rulerGesture = false
        prevCx = Float.NaN
        velocity?.recycle(); velocity = null
    }

    // ================= sayfa işlemleri =================

    fun addPageAfter(i: Int, template: PaperTemplate? = null, paper: PaperColor? = null) {
        val ref = nb.pages.getOrNull(i) ?: nb.pages.last()
        val t = template ?: if (ref.template == PaperTemplate.PDF) PaperTemplate.BOS else ref.template
        val w = if (ref.template == PaperTemplate.PDF) PageSize.W else ref.width
        val h = if (ref.template == PaperTemplate.PDF) PageSize.A4H else ref.height
        val np = Page(newId(), w, h, t, paper ?: ref.paper).also { it.loaded = true }
        nb.pages.add((i + 1).coerceAtMost(nb.pages.size), np)
        relayout(); saveMetaAsync()
        scrollToPage(i + 1)
    }

    fun duplicatePage(i: Int) {
        val src = nb.pages.getOrNull(i) ?: return
        if (!src.loaded) { ensureLoaded(i); ui.message = "Sayfa yükleniyor, tekrar dene"; return }
        val np = Page(newId(), src.width, src.height, src.template, src.paper, src.pdfIndex).also { it.loaded = true }
        val copies = synchronized(src.strokes) { src.strokes.mapNotNull { StrokeOps.copyNew(it, 0f, 0f) } }
        np.strokes.addAll(copies)
        nb.pages.add(i + 1, np)
        markDirty(np)
        relayout(); saveMetaAsync()
    }

    fun deletePage(i: Int) {
        if (nb.pages.size <= 1) { ui.message = "Son sayfa silinemez"; return }
        val p = nb.pages.removeAt(i)
        clearSelection()
        if (!released) io.execute { nb.deletePageFile(p) }
        undoStack.removeAll { it.pageId == p.id }; redoStack.removeAll { it.pageId == p.id }
        updateHistory()
        relayout(); saveMetaAsync(); clampOffsets()
    }

    fun movePage(from: Int, to: Int) {
        if (from !in nb.pages.indices || to !in nb.pages.indices || from == to) return
        val p = nb.pages.removeAt(from)
        nb.pages.add(to, p)
        clearSelection()
        relayout(); saveMetaAsync()
    }

    fun setPageStyle(i: Int, template: PaperTemplate, paper: PaperColor, all: Boolean) {
        val targets = if (all) nb.pages else listOfNotNull(nb.pages.getOrNull(i))
        for (p in targets) { if (p.template != PaperTemplate.PDF) p.template = template; p.paper = paper }
        relayout(); saveMetaAsync()
    }

    /** Sayfa yöneticisi için küçük resim (arka planda çağır). */
    fun thumbnail(i: Int, widthPx: Int): android.graphics.Bitmap? {
        val p = nb.pages.getOrNull(i) ?: return null
        val strokes = if (p.loaded) synchronized(p.strokes) { ArrayList(p.strokes) } else runCatching { nb.readStrokes(p) }.getOrDefault(emptyList())
        return runCatching { OffscreenDraw.renderBitmap(p, strokes, pdf, widthPx) }.getOrNull()
    }

    fun clearPage(i: Int) {
        val p = nb.pages.getOrNull(i) ?: return
        if (!p.loaded) return
        clearSelection()
        val all = synchronized(p.strokes) { ArrayList(p.strokes) }
        if (all.isEmpty()) return
        commit(p, all, emptyList())
        ui.message = "Sayfa temizlendi (iki parmakla dokunup geri alabilirsin)"
    }

    fun zoomToFit() { zoom = fitZoom(); clampOffsets(); layer.invalidate() }

    // ================= çizim =================

    private inner class Layer(ctx: Context) : View(ctx) {
        private val shadow = Paint().apply { color = 0x40000000 }
        private val bmpPaint = Paint(Paint.FILTER_BITMAP_FLAG)
        private val selPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; color = 0xFF3D8BFF.toInt(); strokeWidth = 2 * resources.displayMetrics.density
            pathEffect = DashPathEffect(floatArrayOf(14f, 10f), 0f)
        }
        private val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF3D8BFF.toInt() }
        private val lassoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; color = 0xFF3D8BFF.toInt(); strokeWidth = 2.2f * resources.displayMetrics.density
            pathEffect = DashPathEffect(floatArrayOf(18f, 12f), 0f)
        }
        private val eraserPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = 0xAA888888.toInt(); strokeWidth = 1.5f * resources.displayMetrics.density }
        private val eraserFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x22888888 }
        private val laserPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
            strokeWidth = 5 * resources.displayMetrics.density
        }
        private val laserGlow = Paint(laserPaint).apply { strokeWidth = 14 * resources.displayMetrics.density }
        private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x99FFFFFF.toInt(); textSize = 12 * resources.displayMetrics.density; textAlign = Paint.Align.CENTER }
        private val fadeLayerPaint = Paint().apply { alpha = 70 }
        private val visible = RectF()
        private val m = Matrix()
        private val m2 = Matrix()

        private val rulerFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xD8E9ECF1.toInt() }
        private val rulerEdge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = 0xFF7A8290.toInt(); strokeWidth = 1.2f * resources.displayMetrics.density }
        private val rulerTick = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF4A515E.toInt(); strokeWidth = 1f * resources.displayMetrics.density }
        private val rulerLabelBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xE62C3340.toInt() }
        private val rulerLabel = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 14 * resources.displayMetrics.density; textAlign = Paint.Align.CENTER; isFakeBoldText = true }

        /** Ekranda döndürülebilir cetvel: mm/cm çentikleri ve ortada açı. */
        fun drawRuler(c: Canvas) {
            val d = density
            val half = hypot(width.toFloat(), height.toFloat())
            val hw = rulerW / 2
            c.save()
            c.translate(rulerCx, rulerCy)
            c.rotate(rulerAngle)
            c.drawRect(-half, -hw, half, hw, rulerFill)
            c.drawLine(-half, -hw, half, -hw, rulerEdge); c.drawLine(-half, hw, half, hw, rulerEdge)
            val mm = PageSize.W / 210f * zoom   // A4 genişliği 21 cm
            if (mm >= 2.5f) {
                val count = (half / mm).toInt()
                for (k in -count..count) {
                    val x = k * mm
                    val len = when { k % 10 == 0 -> 16 * d; k % 5 == 0 -> 10 * d; else -> 5 * d }
                    c.drawLine(x, -hw, x, -hw + len, rulerTick)
                    c.drawLine(x, hw, x, hw - len, rulerTick)
                }
            }
            c.restore()
            // açı (her zaman düz okunur)
            val deg = ((rulerAngle.roundToInt() % 180) + 180) % 180
            val text = "$deg°"
            val tw = rulerLabel.measureText(text) / 2 + 10 * d
            c.drawRoundRect(rulerCx - tw, rulerCy - 13 * d, rulerCx + tw, rulerCy + 13 * d, 13 * d, 13 * d, rulerLabelBg)
            c.drawText(text, rulerCx, rulerCy + 5 * d, rulerLabel)
        }

        private val nodes = HashMap<String, RenderNode>()
        private val nodeVer = HashMap<String, Int>()
        private val nodeZoom = HashMap<String, Float>()
        private val hint = Matrix()
        private val liveRect = Rect()

        /** Sayfanın bütün çizgileri tek bir hazır çizim olarak; yalnız çizgiler ya da yakınlık değişince yeniden kaydedilir. */
        private fun pageNode(p: Page, strokes: List<InkStroke>): RenderNode {
            val node = nodes.getOrPut(p.id) { RenderNode("sayfa") }
            val v = pageVer[p.id] ?: 0
            if (nodeVer[p.id] != v || nodeZoom[p.id] != zoom || !node.hasDisplayList()) {
                node.setPosition(0, 0, kotlin.math.ceil(p.width).toInt() + 1, kotlin.math.ceil(p.height).toInt() + 1)
                node.setClipToBounds(false)
                val rc = node.beginRecording()
                hint.setScale(zoom, zoom)
                for (pass in 0..1) for (s in strokes) { if ((s.kind == PenKind.FOSFORLU) == (pass == 0)) drawItem(rc, s, hint) }
                node.endRecording()
                nodeVer[p.id] = v; nodeZoom[p.id] = zoom
            }
            return node
        }

        private fun drawItem(c: Canvas, s: InkStroke, mat: Matrix) {
            // tuval burada zaten sayfa birimine çevrili; matris yalnız fırça çizimi için ipucu
            if (s.text != null) TextDraw.draw(c, s) else renderer.draw(c, s.stroke, mat)
        }

        override fun onDraw(c: Canvas) {
            if (scroller.computeScrollOffset()) {
                offX = scroller.currX.toFloat(); offY = scroller.currY.toFloat()
                updateCurrentPage()
                updateScrollPos()
                postInvalidateOnAnimation()
            }
            val w = width.toFloat(); val h = height.toFloat()
            for (i in pageTop.indices) {
                val p = nb.pages[i]
                val sx = offX + pageLeft[i] * zoom
                val sy = offY + pageTop[i] * zoom
                val sw = p.width * zoom; val sh = p.height * zoom
                if (sy > h + 400 || sy + sh < -400) continue
                ensureLoaded(i)
                if (sy > h || sy + sh < 0 || sx > w || sx + sw < 0) continue

                c.drawRect(sx + 3, sy + 4, sx + sw + 3, sy + sh + 4, shadow)
                c.save()
                c.clipRect(sx, sy, sx + sw, sy + sh)
                c.translate(sx, sy)
                c.scale(zoom, zoom)
                visible.set(-sx / zoom, -sy / zoom, (w - sx) / zoom, (h - sy) / zoom)
                PaperDraw.draw(c, p, visible, zoom)
                if (p.pdfIndex >= 0) {
                    pdf?.get(p.pdfIndex, sw.toInt()) { invalidate() }?.let { c.drawBitmap(it, null, RectF(0f, 0f, p.width, p.height), bmpPaint) }
                }
                m.setScale(zoom, zoom); m.postTranslate(sx, sy)
                val strokes = synchronized(p.strokes) { ArrayList(p.strokes) }
                val dragging = i == selPage && (penMode == PenMode.LASSO_MOVE || penMode == PenMode.LASSO_SCALE)
                val fade = fadeAfter
                var faded: ArrayList<InkStroke>? = null
                val cached = c.isHardwareAccelerated && !dragging && fade == null
                if (cached && penMode == PenMode.ERASE && i == penPage && !eraseDirty.isEmpty) {
                    // silerken: değişmeyen yer hazır çizimden, silginin geçtiği yer canlı
                    val path = eraseDirty.boundaryPath
                    c.save(); c.clipOutPath(path); c.drawRenderNode(pageNode(p, strokes)); c.restore()
                    c.save(); c.clipPath(path)
                    for (pass in 0..1) for (s in strokes) {
                        if ((s.kind == PenKind.FOSFORLU) != (pass == 0)) continue
                        val b = s.bounds
                        liveRect.set(kotlin.math.floor(b.left).toInt(), kotlin.math.floor(b.top).toInt(), kotlin.math.ceil(b.right).toInt(), kotlin.math.ceil(b.bottom).toInt())
                        if (!eraseDirty.quickReject(liveRect)) drawItem(c, s, m)
                    }
                    c.restore()
                } else if (cached) {
                    c.drawRenderNode(pageNode(p, strokes))
                } else for (pass in 0..1) {
                    for (s in strokes) {
                        if ((s.kind == PenKind.FOSFORLU) != (pass == 0)) continue
                        val b = s.bounds
                        if (b.right < visible.left || b.left > visible.right || b.bottom < visible.top || b.top > visible.bottom) continue
                        if (dragging && s in selSet) continue
                        if (fade != null && s.createdAt > fade) { (faded ?: ArrayList<InkStroke>().also { faded = it }) += s; continue }
                        drawItem(c, s, m)
                    }
                }
                faded?.let { list ->
                    c.saveLayer(0f, 0f, p.width, p.height, fadeLayerPaint)
                    for (s in list) drawItem(c, s, m)
                    c.restore()
                }
                if (dragging) {
                    c.save()
                    m2.set(m)
                    if (penMode == PenMode.LASSO_MOVE) { c.translate(dragDx, dragDy); m2.preTranslate(dragDx, dragDy) }
                    else { c.scale(dragScale, dragScale, selBounds.left, selBounds.top); m2.preScale(dragScale, dragScale, selBounds.left, selBounds.top) }
                    for (s in selection) drawItem(c, s, m2)
                    c.restore()
                }
                if (penMode == PenMode.DRAW && i == penPage) (rulerPreview ?: shapePreview)?.let { renderer.draw(c, it.stroke, m) }
                c.restore()
                if (pageTop.size > 1) c.drawText("${i + 1}", sx + sw / 2, sy + sh + 24 * density, labelPaint)
            }

            if (ui.rulerOn) drawRuler(c)
            // seçim çerçevesi
            selectionScreenRect()?.let { r ->
                val rr = RectF(r)
                if (penMode == PenMode.LASSO_MOVE) rr.offset(dragDx * zoom, dragDy * zoom)
                if (penMode == PenMode.LASSO_SCALE) { rr.right = rr.left + (rr.width()) * dragScale; rr.bottom = rr.top + rr.height() * dragScale }
                c.drawRect(rr, selPaint)
                c.drawCircle(rr.right, rr.bottom, 9 * density, handlePaint)
            }
            // kement yolu
            if (lassoPath.size > 1) {
                val path = Path()
                lassoPath.forEachIndexed { i, pt -> if (i == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y) }
                c.drawPath(path, lassoPaint)
            }
            // silgi dairesi
            val eraserVisible = penMode == PenMode.ERASE || (penMode == PenMode.NONE && hoverX >= 0 && (settings.tool == Tool.SILGI || (hoverButton && settings.penButton == PenButtonAction.SILGI)))
            if (eraserVisible) {
                val ex = if (penMode == PenMode.ERASE) penX else hoverX
                val ey = if (penMode == PenMode.ERASE) penY else hoverY
                val r = settings.eraserRadius * zoom
                c.drawCircle(ex, ey, r, eraserFill); c.drawCircle(ex, ey, r, eraserPaint)
            } else if (penMode == PenMode.NONE && hoverX >= 0 && (settings.tool == Tool.KALEM || settings.tool == Tool.FOSFORLU)) {
                handlePaint.color = (settings.currentColor and 0x00FFFFFF) or (0x99 shl 24)
                c.drawCircle(hoverX, hoverY, max(2.5f * density, settings.currentSize * zoom / 2), handlePaint)
                handlePaint.color = 0xFF3D8BFF.toInt()
            }
            // lazer
            if (laser.isNotEmpty()) {
                val now = SystemClock.uptimeMillis()
                val it = laser.iterator()
                while (it.hasNext()) {
                    val t = it.next()
                    val a = if (t.end == 0L) 1f else 1f - (now - t.end - 500) / 500f
                    if (a <= 0f) { it.remove(); continue }
                    val path = Path()
                    t.pts.forEachIndexed { i, pt -> if (i == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y) }
                    val alpha = (a.coerceAtMost(1f) * 255).toInt()
                    laserGlow.color = Color.argb(alpha / 4, 255, 40, 40)
                    laserPaint.color = Color.argb(alpha, 255, 60, 60)
                    c.drawPath(path, laserGlow); c.drawPath(path, laserPaint)
                }
                if (laser.isNotEmpty()) postInvalidateOnAnimation()
            }
        }
    }
}
