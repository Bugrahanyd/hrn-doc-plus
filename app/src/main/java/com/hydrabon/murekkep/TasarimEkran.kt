package com.hydrabon.murekkep

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FormatAlignLeft
import androidx.compose.material.icons.automirrored.filled.FormatAlignRight
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AlignHorizontalCenter
import androidx.compose.material.icons.filled.AlignHorizontalLeft
import androidx.compose.material.icons.filled.AlignHorizontalRight
import androidx.compose.material.icons.filled.AlignVerticalBottom
import androidx.compose.material.icons.filled.AlignVerticalCenter
import androidx.compose.material.icons.filled.AlignVerticalTop
import androidx.compose.material.icons.filled.Architecture
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Colorize
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FilterCenterFocus
import androidx.compose.material.icons.filled.FlipToBack
import androidx.compose.material.icons.filled.FlipToFront
import androidx.compose.material.icons.filled.FormatAlignCenter
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.Gesture
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.HorizontalDistribute
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.MaterialTheme
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SubdirectoryArrowRight
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.VerticalDistribute
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Tasarım Atölyesi'nin küçük kalıcı ayarları: gösterilen ipuçları, biten dersler, StreamLine. */
object DesignPrefs {
    private fun sp() = Library.appContext.getSharedPreferences("tasarim", Context.MODE_PRIVATE)
    fun tipSeen(key: String) = sp().getBoolean("ipucu_$key", false)
    fun markTip(key: String) = sp().edit().putBoolean("ipucu_$key", true).apply()
    fun lessonDone(id: String) = sp().getBoolean("ders_$id", false)
    fun markLesson(id: String) = sp().edit().putBoolean("ders_$id", true).apply()
    var streamline: Float
        get() = sp().getFloat("streamline", 0.45f)
        set(v) = sp().edit().putFloat("streamline", v).apply()
}

private enum class Panel(val label: String) { OZELLIK("Özellikler"), KATMAN("Katmanlar"), RENK("Renk") }
private enum class PickTarget { FILL1, FILL2, STROKE, UI_FILL, UI_STROKE, UI_PEN, BG }

private val Pink = Color(0xFFFF2D8A)

private val fontFamilies = HashMap<String, FontFamily>()

/** Arayüzde yazı tipi örneği: tuvaldekiyle aynı Typeface (değişken yazı tiplerinde ağırlık sabit). */
fun fontFamily(id: String): FontFamily = fontFamilies.getOrPut(id) { FontFamily(DRender.typeface(id, false)) }

@Composable
fun DesignScreen(doc: DesignDoc, settings: Settings, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val ui = remember { DesignUi().also { it.streamline = DesignPrefs.streamline } }
    var view by remember { mutableStateOf<DesignView?>(null) }
    val snackbar = remember { SnackbarHostState() }
    var panel by remember { mutableStateOf<Panel?>(Panel.OZELLIK) }
    var showShapeMenu by remember { mutableStateOf(false) }
    var showGuideMenu by remember { mutableStateOf(false) }
    var showExport by remember { mutableStateOf(false) }
    var showPreview by remember { mutableStateOf(false) }
    var showBrand by remember { mutableStateOf(false) }
    var traceSrc by remember { mutableStateOf<Bitmap?>(null) }
    var showTraceSource by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf<String?>(null) }
    var tip by remember { mutableStateOf<String?>(null) }
    var lessonStep by remember { mutableIntStateOf(doc.lessonStep) }
    var lessonOpen by remember { mutableStateOf(doc.lesson != null) }
    var lessonMin by remember { mutableStateOf(false) }
    // renk damlası sürüklemesi
    var canvasRoot by remember { mutableStateOf(Offset.Zero) }
    var dropRoot by remember { mutableStateOf(Offset.Zero) }
    var dragPos by remember { mutableStateOf<Offset?>(null) }
    val density = LocalDensity.current

    val lesson = Lessons.byId(doc.lesson)
    fun lessonCheck(event: String?) {
        val l = lesson ?: return
        val v = view ?: return
        if (lessonStep >= l.steps.size) return
        if (l.steps[lessonStep].check(LessonCtx(event, doc, v.selection.size))) {
            lessonStep++
            doc.lessonStep = lessonStep
            v.requestSave()
            v.performHapticFeedback(android.view.HapticFeedbackConstants.CONFIRM)
            if (lessonStep >= l.steps.size) DesignPrefs.markLesson(l.id)
            lessonOpen = true
        }
    }

    DisposableEffect(Unit) { onDispose { view?.release(); Session.design = null } }
    BackHandler { onClose() }
    LaunchedEffect(ui.message) { val m = ui.message ?: return@LaunchedEffect; ui.message = null; snackbar.showSnackbar(m) }
    LaunchedEffect(ui.version) { lessonCheck(null) }
    LaunchedEffect(ui.streamline) { DesignPrefs.streamline = ui.streamline }
    LaunchedEffect(ui.tool) {
        val key = ui.tool.name
        if (!DesignPrefs.tipSeen(key)) { tip = ui.tool.tip; DesignPrefs.markTip(key) }
        else if (!DesignPrefs.tipSeen("tuslar")) { tip = "Soldaki ⇧ Shift ve ⌥ Alt, klavye tuşu gibi basılı tutulur: Shift oranı korur, açıyı 15°'ye kilitler, seçime ekler; Alt ortadan büyütür, sürükleyince kopyalar."; DesignPrefs.markTip("tuslar") }
        if (ui.tool == DTool.INSA && (view?.selection?.size ?: 0) < 2) ui.message = "Önce üst üste binen en az iki şekli seç"
    }
    LaunchedEffect(tip) { if (tip != null) { delay(7000); tip = null } }

    fun setColor(c: Int) {
        ui.fillColor = c
        view?.applyColorToSelection(c)
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        val v = view ?: return@rememberLauncherForActivityResult
        if (uri == null) return@rememberLauncherForActivityResult
        busy = "Resim ekleniyor…"
        scope.launch {
            val r = runCatching {
                withContext(Dispatchers.IO) {
                    val bmp = decodeScaled(ctx, uri, 2048) ?: error("Resim okunamadı")
                    val name = newId() + ".png"
                    File(doc.imageDir, name).outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    Triple(name, bmp.width, bmp.height)
                }
            }
            busy = null
            r.onSuccess { (n, w, h) -> v.addImage(n, w, h) }.onFailure { ui.message = "Olmadı: ${it.message}" }
        }
    }
    val traceGallery = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch { traceSrc = withContext(Dispatchers.IO) { decodeScaled(ctx, uri, 900) }; if (traceSrc == null) ui.message = "Resim okunamadı" }
    }
    val cameraFile = remember { File(File(ctx.cacheDir, "kamera").also { it.mkdirs() }, "taslak.jpg") }
    val traceCamera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (!ok) return@rememberLauncherForActivityResult
        scope.launch { traceSrc = withContext(Dispatchers.IO) { decodeScaled(ctx, Uri.fromFile(cameraFile), 900) }; if (traceSrc == null) ui.message = "Fotoğraf okunamadı" }
    }

    Column(Modifier.fillMaxSize().background(Bg)) {
        // ================= ÜST ÇUBUK =================
        Surface(color = Bar) {
            Row(Modifier.fillMaxWidth().height(58.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri") }
                Text(doc.title, color = Color.White, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 130.dp))
                IconButton(onClick = { view?.undo() }, enabled = ui.canUndo) { Icon(Icons.AutoMirrored.Filled.Undo, "Geri al") }
                IconButton(onClick = { view?.redo() }, enabled = ui.canRedo) { Icon(Icons.AutoMirrored.Filled.Redo, "İleri al") }
                SectionDivider()
                Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                    ToolButton(Icons.Filled.NearMe, "Seç", ui.tool == DTool.SEC) { ui.tool = DTool.SEC }
                    ToolButton(Icons.Filled.Draw, "Kalem", ui.tool == DTool.KALEM) { ui.tool = DTool.KALEM }
                    Box {
                        ToolButton(Icons.Filled.Category, "Şekil: ${ui.shapeType.label}", ui.tool == DTool.SEKIL) { if (ui.tool == DTool.SEKIL) showShapeMenu = true else ui.tool = DTool.SEKIL }
                        DropdownMenu(showShapeMenu, { showShapeMenu = false }) {
                            for (s in ShapeType.entries) DropdownMenuItem(text = { Text(s.label) }, onClick = { ui.shapeType = s; ui.tool = DTool.SEKIL; showShapeMenu = false })
                        }
                    }
                    ToolButton(Icons.Filled.TextFields, "Yazı", ui.tool == DTool.YAZI) { ui.tool = DTool.YAZI }
                    ToolButton(Icons.Filled.Colorize, "Damlalık", ui.tool == DTool.DAMLALIK) { ui.tool = DTool.DAMLALIK }
                    ToolButton(Icons.Filled.AutoFixHigh, "Şekil oluşturucu", ui.tool == DTool.INSA) { ui.tool = DTool.INSA }
                    SectionDivider()
                    ToolButton(Icons.Filled.Image, "Resim ekle", false) { imagePicker.launch("image/*") }
                    ToolButton(Icons.Filled.Gesture, "Resmi vektöre çevir", false) { showTraceSource = true; view?.onEvent?.invoke("izleme:ac") }
                    ToolButton(Icons.Filled.Verified, "Marka kiti", false) { showBrand = true }
                    ToolButton(Icons.Filled.GridOn, "Izgara", ui.grid) { ui.grid = !ui.grid }
                    Box {
                        ToolButton(Icons.Filled.Architecture, "Kılavuzlar", ui.overlay != Overlay.YOK) { showGuideMenu = true }
                        DropdownMenu(showGuideMenu, { showGuideMenu = false }) {
                            for (o in Overlay.entries) DropdownMenuItem(text = { Text(o.label) }, leadingIcon = { androidx.compose.material3.RadioButton(ui.overlay == o, null) }, onClick = { ui.overlay = o; showGuideMenu = false })
                            HorizontalDivider()
                            DropdownMenuItem(text = { Text("Güvenli alanları göster") }, leadingIcon = { androidx.compose.material3.Checkbox(ui.showGuides, null) }, onClick = { ui.showGuides = !ui.showGuides })
                            DropdownMenuItem(text = { Text("Ekrana sığdır") }, leadingIcon = { Icon(Icons.Filled.FilterCenterFocus, null) }, onClick = { view?.zoomToFit(); showGuideMenu = false })
                        }
                    }
                    ToolButton(Icons.Filled.Visibility, "Önizleme", false) { showPreview = true; view?.onEvent?.invoke("onizleme") }
                    if (lesson != null) ToolButton(Icons.Filled.School, "Görev kartı", lessonOpen) { lessonOpen = !lessonOpen; lessonMin = false }
                }
                SectionDivider()
                ToolButton(Icons.Filled.Tune, "Özellikler", panel == Panel.OZELLIK) { panel = if (panel == Panel.OZELLIK) null else Panel.OZELLIK }
                ToolButton(Icons.Filled.Layers, "Katmanlar", panel == Panel.KATMAN) { panel = if (panel == Panel.KATMAN) null else Panel.KATMAN }
                ToolButton(Icons.Filled.Palette, "Renk", panel == Panel.RENK) { panel = if (panel == Panel.RENK) null else Panel.RENK }
                IconButton(onClick = { showExport = true }) { Icon(Icons.Filled.IosShare, "Dışa aktar") }
            }
        }

        Row(Modifier.weight(1f).fillMaxWidth()) {
            // ================= TUVAL =================
            // clipToBounds: AndroidView sınır dışına da çizer; büyütüp kaydırınca araç çubuğunu örtmesin
            Box(Modifier.weight(1f).fillMaxHeight().clipToBounds().onGloballyPositioned { canvasRoot = it.positionInRoot() }) {
                AndroidView(
                    factory = { c -> DesignView(c, doc, settings, ui).also { v -> view = v; Session.design = v; v.onEvent = { e -> lessonCheck(e) } } },
                    modifier = Modifier.fillMaxSize(),
                )
                // renk damlası
                Column(Modifier.align(Alignment.TopStart).padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.size(46.dp).onGloballyPositioned { dropRoot = it.positionInRoot() }
                            .clip(CircleShape).background(Color(ui.fillColor)).border(3.dp, Color.White, CircleShape)
                            .pointerInput(Unit) {
                                detectDragGestures(
                                    onDragStart = { dragPos = dropRoot + it },
                                    onDrag = { ch, amount -> ch.consume(); dragPos = (dragPos ?: dropRoot) + amount },
                                    onDragEnd = {
                                        dragPos?.let { p -> val local = p - canvasRoot; view?.colorDropAt(local.x, local.y, ui.fillColor) }
                                        dragPos = null
                                    },
                                    onDragCancel = { dragPos = null },
                                )
                            }
                            .clickable { panel = Panel.RENK },
                    )
                    Text("sürükle", color = Muted, fontSize = 10.sp)
                }
                // görev kartı
                if (lesson != null && lessonOpen) {
                    LessonCard(lesson, lessonStep, lessonMin, Modifier.align(Alignment.TopStart).padding(start = 70.dp, top = 10.dp),
                        onMin = { lessonMin = !lessonMin }, onClose = { lessonOpen = false })
                }
                // ipucu
                tip?.let { t ->
                    Row(
                        Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp, start = 80.dp, end = 16.dp).widthIn(max = 620.dp)
                            .clip(RoundedCornerShape(14.dp)).background(Color(0xF02C3A52)).padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Filled.Lightbulb, null, tint = Color(0xFFFFD54F), modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(t, color = Color.White, fontSize = 13.sp, modifier = Modifier.weight(1f, false))
                        IconButton(onClick = { tip = null }, modifier = Modifier.size(28.dp)) { Icon(Icons.Filled.Close, "Kapat", tint = Muted, modifier = Modifier.size(16.dp)) }
                    }
                }
                Pill("%${ui.zoomPct}", Modifier.align(Alignment.BottomEnd).padding(12.dp)) { view?.zoomToFit() }
                // sürüklenen renk
                dragPos?.let { p ->
                    val local = p - canvasRoot
                    with(density) {
                        Box(Modifier.offset { IntOffset((local.x - 23.dp.toPx()).roundToInt(), (local.y - 23.dp.toPx()).roundToInt()) }
                            .size(46.dp).clip(CircleShape).background(Color(ui.fillColor)).border(3.dp, Color.White, CircleShape))
                    }
                }
                busy?.let { label ->
                    Box(Modifier.fillMaxSize().background(Color(0x88000000)), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) { CircularProgressIndicator(); Spacer(Modifier.height(12.dp)); Text(label, color = Color.White) }
                    }
                }
                SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 70.dp))
            }
            // ================= YAN PANEL =================
            val v = view
            if (panel != null && v != null) {
                Surface(color = Bar, modifier = Modifier.width(310.dp).fillMaxHeight()) {
                    when (panel) {
                        Panel.OZELLIK -> PropsPanel(v, ui, doc, onBrandLogo = { showBrand = true })
                        Panel.KATMAN -> LayersPanel(v, ui, doc)
                        Panel.RENK -> ColorPanel(v, ui, doc, ::setColor)
                        null -> {}
                    }
                }
            }
        }
    }

    // ================= PENCERELER =================
    ui.textReq?.let { req ->
        val v = view
        val existing = req.id?.let { v?.findObj(it) }
        TextDialog(existing, onDismiss = { ui.textReq = null }) { text, font ->
            ui.textReq = null
            v?.applyText(req, text, font, null)
        }
    }
    if (showExport) view?.let { v ->
        DesignExportDialog(doc, onDismiss = { showExport = false }) { fmt, scale, withBg, textPath, dest ->
            showExport = false
            v.flush()
            busy = "Hazırlanıyor…"
            scope.launch {
                val msg = runCatching { exportDesign(ctx, doc, v, fmt, scale, withBg, textPath, dest) }.getOrElse { "Olmadı: ${it.message}" }
                busy = null
                if (msg != null) ui.message = msg
                v.onEvent("disari")
            }
        }
    }
    if (showPreview) view?.let { v -> PreviewDialog(doc, v, onDismiss = { showPreview = false }) }
    if (showBrand) BrandDialog(view, ui, onDismiss = { showBrand = false })
    if (showTraceSource) AlertDialog(
        onDismissRequest = { showTraceSource = false },
        confirmButton = {}, dismissButton = { TextButton(onClick = { showTraceSource = false }) { Text("Vazgeç") } },
        title = { Text("Resmi vektöre çevir") },
        text = {
            Column {
                Text("Kâğıda çizdiğin logo, taslak ya da düz renkli bir resim düzenlenebilir vektör şekle döner.", color = Muted, fontSize = 13.sp)
                Spacer(Modifier.height(10.dp))
                Row {
                    Button(onClick = {
                        showTraceSource = false
                        runCatching { traceCamera.launch(Exporter.uriFor(ctx, cameraFile)) }.onFailure { ui.message = "Kamera açılamadı" }
                    }) { Icon(Icons.Filled.CameraAlt, null); Spacer(Modifier.width(6.dp)); Text("Fotoğraf çek") }
                    Spacer(Modifier.width(10.dp))
                    OutlinedButton(onClick = { showTraceSource = false; traceGallery.launch("image/*") }) { Icon(Icons.Filled.PhotoLibrary, null); Spacer(Modifier.width(6.dp)); Text("Galeriden seç") }
                }
            }
        },
    )
    traceSrc?.let { src ->
        TraceDialog(src, onDismiss = { traceSrc = null }) { result ->
            traceSrc = null
            view?.let { v -> v.insertGroup(Tracer.toObjects(result, doc.w, doc.h), "İzleme", null, "izleme"); v.onEvent("izleme") }
        }
    }
}

fun decodeScaled(ctx: Context, uri: Uri, maxSide: Int): Bitmap? = runCatching {
    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
    var sample = 1
    while (max(opts.outWidth, opts.outHeight) / sample > maxSide * 2) sample *= 2
    val b = ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) } ?: return null
    val s = maxSide.toFloat() / max(b.width, b.height)
    if (s < 1f) Bitmap.createScaledBitmap(b, (b.width * s).toInt().coerceAtLeast(1), (b.height * s).toInt().coerceAtLeast(1), true) else b
}.getOrNull()

// ======================================================================
// Görev kartı
// ======================================================================

@Composable
private fun LessonCard(lesson: Lesson, step: Int, minimized: Boolean, modifier: Modifier, onMin: () -> Unit, onClose: () -> Unit) {
    Column(modifier.widthIn(max = 330.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xF21F2227)).border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(16.dp)).padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.School, null, tint = Accent, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(lesson.title, color = Color.White, fontSize = 14.sp, modifier = Modifier.weight(1f))
            Text("${min(step, lesson.steps.size)}/${lesson.steps.size}", color = Muted, fontSize = 12.sp)
            IconButton(onClick = onMin, modifier = Modifier.size(28.dp)) { Icon(if (minimized) Icons.Filled.ExpandMore else Icons.Filled.ExpandLess, "Küçült", tint = Muted) }
            IconButton(onClick = onClose, modifier = Modifier.size(28.dp)) { Icon(Icons.Filled.Close, "Kapat", tint = Muted) }
        }
        if (!minimized) {
            Spacer(Modifier.height(6.dp))
            lesson.steps.forEachIndexed { i, s ->
                val done = i < step; val cur = i == step
                Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.Top) {
                    Icon(if (done) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked, null,
                        tint = if (done) Color(0xFF4CD964) else if (cur) Accent else Color(0x55FFFFFF), modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(s.task, color = if (cur) Color.White else if (done) Muted else Color(0x88FFFFFF), fontSize = 13.sp)
                        if (cur) Text(s.why, color = Color(0xFFB8D3FF), fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
                    }
                }
            }
            if (step >= lesson.steps.size) Text("Ders bitti. Creativity+ girişindeki Dersler'den bir sonrakini seçebilirsin.", color = Color(0xFF4CD964), fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
        }
    }
}

// ======================================================================
// Özellikler paneli
// ======================================================================

@Composable
private fun Section(title: String) { Text(title, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)) }

@Composable
private fun Swatch(color: Int, label: String? = null, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(end = 8.dp)) {
        Box(
            Modifier.size(34.dp).clip(RoundedCornerShape(8.dp)).background(if (color == 0) Color(0xFF2A2E35) else Color(color))
                .border(1.dp, Color(0x55FFFFFF), RoundedCornerShape(8.dp)).clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) { if (color == 0) Text("yok", color = Muted, fontSize = 10.sp) }
        if (label != null) Text(label, color = Muted, fontSize = 10.sp)
    }
}

@Composable
private fun LabeledSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, fmt: (Float) -> String = { it.roundToInt().toString() }, onChange: (Float) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Color.White, fontSize = 13.sp, modifier = Modifier.width(92.dp))
        Slider(value.coerceIn(range.start, range.endInclusive), onChange, valueRange = range, modifier = Modifier.weight(1f))
        Text(fmt(value), color = Muted, fontSize = 12.sp, modifier = Modifier.width(40.dp))
    }
}

@Composable
private fun SmallBtn(icon: ImageVector, desc: String, onClick: () -> Unit) {
    Box(Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, desc, tint = Color(0xFFD0D4DA), modifier = Modifier.size(22.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PropsPanel(view: DesignView, ui: DesignUi, doc: DesignDoc, onBrandLogo: () -> Unit) {
    val ver = ui.selVersion + ui.version * 7919
    val sel = remember(ver) { view.selectedObjs() }
    var pick by remember { mutableStateOf<PickTarget?>(null) }
    val maxDim = min(doc.w, doc.h)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp)) {
        if (sel.isEmpty()) {
            Text("Araç: ${ui.tool.label}", color = Color.White, fontSize = 16.sp)
            when (ui.tool) {
                DTool.KALEM -> {
                    Section("Kalem")
                    Row { Swatch(ui.penColor, "renk") { pick = PickTarget.UI_PEN } }
                    LabeledSlider("Kalınlık", ui.penSize, 1f..maxDim / 8) { ui.penSize = it }
                    LabeledSlider("StreamLine", ui.streamline * 100, 0f..100f, { "%${it.roundToInt()}" }) { ui.streamline = it / 100f }
                    Text("StreamLine: titrek çizgiyi düzeltir; arttıkça çizgi kalemin biraz gerisinden gelir, daha pürüzsüz olur.", color = Muted, fontSize = 12.sp)
                    SwitchRow("Çizip bekletince şekle çevir", settingsShapeHold()) { setShapeHold(it) }
                }
                DTool.SEKIL -> {
                    Section("Şekil")
                    FlowRow { for (s in ShapeType.entries) FilterChip(ui.shapeType == s, { ui.shapeType = s }, { Text(s.label) }, Modifier.padding(end = 6.dp)) }
                    Section("Yeni şekillerin rengi")
                    Row { Swatch(ui.fillColor, "dolgu") { pick = PickTarget.UI_FILL }; Swatch(ui.strokeColor, "kontur") { pick = PickTarget.UI_STROKE } }
                    LabeledSlider("Kontur", ui.strokeW, 0f..maxDim / 20) { ui.strokeW = it }
                }
                else -> {}
            }
            Section("Belge: ${doc.w.roundToInt()} × ${doc.h.roundToInt()} px")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Swatch(doc.bg ?: 0, "arka plan") { pick = PickTarget.BG }
                FilterChip(doc.bg == null, { view.setBackground(if (doc.bg == null) 0xFFFFFFFF.toInt() else null) }, { Text("Şeffaf") })
            }
            Spacer(Modifier.height(10.dp))
            Row {
                OutlinedButton(onClick = { view.selectAll() }) { Text("Tümünü seç") }
            }
            Text("İpucu: seçmek için Seç aracıyla dokun; boş yerden sürükleyerek birden çok nesne seçersin.", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp))
        } else {
            val o = sel.last()
            Text(if (sel.size == 1) o.label else "${sel.size} nesne seçili", color = Color.White, fontSize = 16.sp)

            Section("Hizala" + if (sel.size == 1) " (tuvale göre)" else "")
            FlowRow {
                SmallBtn(Icons.Filled.AlignHorizontalLeft, "Sola hizala") { view.align(Geo.Align.LEFT) }
                SmallBtn(Icons.Filled.AlignHorizontalCenter, "Yatay ortala") { view.align(Geo.Align.HCENTER) }
                SmallBtn(Icons.Filled.AlignHorizontalRight, "Sağa hizala") { view.align(Geo.Align.RIGHT) }
                SmallBtn(Icons.Filled.AlignVerticalTop, "Üste hizala") { view.align(Geo.Align.TOP) }
                SmallBtn(Icons.Filled.AlignVerticalCenter, "Dikey ortala") { view.align(Geo.Align.VCENTER) }
                SmallBtn(Icons.Filled.AlignVerticalBottom, "Alta hizala") { view.align(Geo.Align.BOTTOM) }
                if (sel.size >= 3) {
                    SmallBtn(Icons.Filled.HorizontalDistribute, "Yatay dağıt") { view.distribute(true) }
                    SmallBtn(Icons.Filled.VerticalDistribute, "Dikey dağıt") { view.distribute(false) }
                }
            }
            Text(when {
                sel.size == 1 -> "Tek nesne tuvalin kenarına ya da ortasına hizalanır."
                sel.size >= 3 -> "Ortala: hepsi aynı çizgiye. Dağıt: aradaki boşluklar eşitlenir."
                else -> "Nesneler birbirine göre hizalanır."
            }, color = Muted, fontSize = 11.sp)

            if (sel.size >= 2) {
                Section("Şekilleri birleştir (vektör işlemleri)")
                FlowRow {
                    for (op in VectorOps.Op.entries) OutlinedButton(onClick = { view.booleanOp(op) }, modifier = Modifier.padding(end = 6.dp, bottom = 4.dp)) { Text(op.label, fontSize = 12.sp) }
                }
                Text("Fark: en alttakinden üsttekiler çıkarılır. Hariç tut: üst üste binen yer boşalır.", color = Muted, fontSize = 11.sp)
            }

            // ---- dolgu ----
            val hasFill = sel.any { it.fillable || it.kind == DKind.TEXT || it.kind == DKind.PEN }
            if (hasFill) {
                Section("Dolgu")
                val types = if (sel.all { it.kind == DKind.PEN }) listOf(FillType.SOLID) else if (sel.any { it.kind == DKind.TEXT }) listOf(FillType.SOLID, FillType.LINEAR, FillType.RADIAL) else FillType.entries
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    for (t in types) FilterChip(o.fill.type == t, {
                        view.updateSelected(event = "dolgu:${t.name}") { x -> if (x.kind == DKind.IMAGE) x else x.copy(fill = x.fill.copy(type = t, c1 = if (x.fill.type == FillType.NONE) ui.fillColor else x.fill.c1)) }
                    }, { Text(when (t) { FillType.NONE -> "Yok"; FillType.SOLID -> "Düz"; FillType.LINEAR -> "Doğrusal geçiş"; FillType.RADIAL -> "Dairesel geçiş" }, fontSize = 12.sp) }, Modifier.padding(end = 4.dp))
                }
                if (o.fill.type != FillType.NONE) Row(Modifier.padding(top = 6.dp)) {
                    Swatch(o.fill.c1, if (o.fill.type == FillType.SOLID) "renk" else "başlangıç") { pick = PickTarget.FILL1 }
                    if (o.fill.type == FillType.LINEAR || o.fill.type == FillType.RADIAL) Swatch(o.fill.c2, "bitiş") { pick = PickTarget.FILL2 }
                }
                if (o.fill.type == FillType.LINEAR) LabeledSlider("Açı", o.fill.angle, 0f..360f, { "${it.roundToInt()}°" }) { a -> view.updateSelected(merge = "aci") { x -> x.copy(fill = x.fill.copy(angle = a)) } }
                if (o.fill.type == FillType.LINEAR || o.fill.type == FillType.RADIAL) Text("Geçiş (gradyan): bir renkten diğerine yumuşak geçiş.", color = Muted, fontSize = 11.sp)
            }
            // ---- kontur ----
            if (sel.any { it.kind != DKind.PEN }) {
                Section("Kontur (dış çizgi)")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Swatch(o.stroke, "renk") { pick = PickTarget.STROKE }
                    if (o.stroke != 0) TextButton(onClick = { view.updateSelected { x -> x.copy(stroke = 0) } }) { Text("Kaldır") }
                }
                LabeledSlider("Kalınlık", o.strokeW, 0f..maxDim / 15) { w -> view.updateSelected(merge = "kontur") { x -> if (x.kind == DKind.PEN) x else x.copy(strokeW = w, stroke = if (x.stroke == 0 && w > 0) 0xFF1B1B1F.toInt() else x.stroke) } }
            }
            if (sel.all { it.kind == DKind.PEN }) {
                Section("Kalem çizgisi")
                LabeledSlider("Kalınlık", o.strokeW, 1f..maxDim / 8) { w -> view.updateSelected(merge = "kalem") { x -> x.copy(strokeW = w) } }
            }
            // ---- şekle özel ----
            if (sel.size == 1) when (o.kind) {
                DKind.RECT -> { Section("Köşe"); LabeledSlider("Yuvarlama", o.corner, 0f..min(o.w, o.h) / 2) { r -> view.updateSelected(merge = "kose") { x -> x.copy(corner = r) } } }
                DKind.POLYGON -> { Section("Çokgen"); LabeledSlider("Kenar", o.sides.toFloat(), 3f..12f) { n -> view.updateSelected(merge = "kenar") { x -> x.copy(sides = n.roundToInt()) } } }
                DKind.STAR -> {
                    Section("Yıldız")
                    LabeledSlider("Uç", o.sides.toFloat(), 3f..12f) { n -> view.updateSelected(merge = "uc") { x -> x.copy(sides = n.roundToInt()) } }
                    LabeledSlider("İç oran", o.inner * 100, 15f..90f, { "%${it.roundToInt()}" }) { n -> view.updateSelected(merge = "ic") { x -> x.copy(inner = n / 100f) } }
                }
                DKind.TEXT -> TextProps(view, o, doc)
                else -> {}
            }
            // ---- düzen ----
            Section("Düzen")
            FlowRow {
                SmallBtn(Icons.Filled.FlipToFront, "Öne getir") { view.arrange(true) }
                SmallBtn(Icons.Filled.FlipToBack, "Arkaya gönder") { view.arrange(false) }
                SmallBtn(Icons.Filled.ContentCopy, "Çoğalt") { view.duplicateSelection() }
                SmallBtn(Icons.Filled.Delete, "Sil") { view.deleteSelection() }
            }
            Spacer(Modifier.height(4.dp))
            OutlinedButton(onClick = {
                val kit = BrandKit.load()
                val objs = sel.map { it.copy() }
                for (im in objs.mapNotNull { it.image }) runCatching {
                    val src = File(doc.imageDir, im); val dst = File(BrandKit.imageDir, im)
                    if (src.exists() && !dst.exists()) src.copyTo(dst)
                }
                BrandKit.save(kit.copy(logos = kit.logos + BrandLogo(newId(), "Logo ${kit.logos.size + 1}", objs)))
                ui.message = "Marka kitine logo olarak kaydedildi"
                onBrandLogo()
            }) { Icon(Icons.Filled.Verified, null); Spacer(Modifier.width(6.dp)); Text("Logo olarak markaya kaydet", fontSize = 12.sp) }
        }
    }
    pick?.let { t ->
        val first = sel.lastOrNull()
        val initial = when (t) {
            PickTarget.FILL1 -> first?.fill?.c1; PickTarget.FILL2 -> first?.fill?.c2; PickTarget.STROKE -> first?.stroke?.takeIf { it != 0 }
            PickTarget.UI_FILL -> ui.fillColor; PickTarget.UI_STROKE -> ui.strokeColor.takeIf { it != 0 }; PickTarget.UI_PEN -> ui.penColor; PickTarget.BG -> doc.bg
        } ?: 0xFF1B1B1F.toInt()
        ColorPickerDialog(initial, onDismiss = { pick = null }) { c ->
            pick = null
            when (t) {
                PickTarget.FILL1 -> view.updateSelected { x -> if (x.kind == DKind.PATH && !x.closed) x.copy(stroke = c) else x.copy(fill = x.fill.copy(c1 = c, type = if (x.fill.type == FillType.NONE) FillType.SOLID else x.fill.type)) }
                PickTarget.FILL2 -> view.updateSelected { x -> x.copy(fill = x.fill.copy(c2 = c)) }
                PickTarget.STROKE -> view.updateSelected { x -> x.copy(stroke = c, strokeW = if (x.strokeW <= 0f) max(2f, maxDim / 200) else x.strokeW) }
                PickTarget.UI_FILL -> ui.fillColor = c
                PickTarget.UI_STROKE -> { ui.strokeColor = c; if (ui.strokeW <= 0f) ui.strokeW = max(2f, maxDim / 200) }
                PickTarget.UI_PEN -> ui.penColor = c
                PickTarget.BG -> view.setBackground(c)
            }
        }
    }
}

// Şekil tanıma ayarı Settings'te; panelden de açılıp kapanabilsin
private var shapeHoldRef: Settings? = null
private fun settingsShapeHold() = shapeHoldRef?.shapeHold ?: true
private fun setShapeHold(v: Boolean) { shapeHoldRef?.shapeHold = v }
fun bindDesignSettings(s: Settings) { shapeHoldRef = s }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TextProps(view: DesignView, o: DObj, doc: DesignDoc) {
    var fontMenu by remember { mutableStateOf(false) }
    Section("Yazı")
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton(onClick = { view.ui.textReq = TextReq(o.id, o.cx, o.cy) }) { Icon(Icons.Filled.Edit, null); Spacer(Modifier.width(4.dp)); Text("Düzenle") }
        Spacer(Modifier.width(6.dp))
        Box {
            OutlinedButton(onClick = { fontMenu = true }) { Text(Fonts.byId(o.font).name, fontFamily = fontFamily(o.font), maxLines = 1) }
            DropdownMenu(fontMenu, { fontMenu = false }) {
                for (f in Fonts.all) DropdownMenuItem(text = {
                    Column { Text(f.name + " ğüşıöç", fontFamily = fontFamily(f.id), fontSize = 18.sp); Text(f.note, color = Muted, fontSize = 11.sp) }
                }, onClick = { fontMenu = false; view.updateSelected(event = "font") { x -> DRender.fitText(x.copy(font = f.id)) } })
            }
        }
    }
    LabeledSlider("Boyut", o.fontSize, 6f..doc.h / 2) { s -> view.updateSelected(merge = "boy") { x -> DRender.fitText(x.copy(fontSize = s)) } }
    LabeledSlider("Harf aralığı", o.tracking * 100, -10f..60f, { "${it.roundToInt()}" }) { t -> view.updateSelected(merge = "harf") { x -> DRender.fitText(x.copy(tracking = t / 100f)) } }
    LabeledSlider("Satır aralığı", o.leading, 0.7f..2.5f, { "%.1f".format(it) }) { l -> view.updateSelected(merge = "satir") { x -> DRender.fitText(x.copy(leading = l)) } }
    FlowRow {
        SmallBtn(Icons.AutoMirrored.Filled.FormatAlignLeft, "Sola") { view.updateSelected { x -> DRender.fitText(x.copy(align = 0)) } }
        SmallBtn(Icons.Filled.FormatAlignCenter, "Ortaya") { view.updateSelected { x -> DRender.fitText(x.copy(align = 1)) } }
        SmallBtn(Icons.AutoMirrored.Filled.FormatAlignRight, "Sağa") { view.updateSelected { x -> DRender.fitText(x.copy(align = 2)) } }
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(if (o.bold) Color(0xFF2C3A52) else Color.Transparent).clickable { view.updateSelected { x -> DRender.fitText(x.copy(bold = !x.bold)) } }, contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.FormatBold, "Kalın", tint = if (o.bold) Accent else Color(0xFFD0D4DA))
        }
    }
    Text("Harf aralığı: harflerin arasındaki boşluk. Satır aralığı: satırların arası (1 = sıkı).", color = Muted, fontSize = 11.sp)
}

// ======================================================================
// Katmanlar paneli
// ======================================================================

@Composable
private fun LayersPanel(view: DesignView, ui: DesignUi, doc: DesignDoc) {
    val ver = ui.version + ui.selVersion * 31
    val layers = remember(ver) { doc.layers.toList() }
    var menuFor by remember { mutableStateOf<String?>(null) }
    var rename by remember { mutableStateOf<DLayer?>(null) }
    var dragIdx by remember { mutableIntStateOf(-1) }
    var dragOff by remember { mutableFloatStateOf(0f) }
    val rowH = 54.dp
    val rowPx = with(LocalDensity.current) { rowH.toPx() }
    val n = layers.size
    Column(Modifier.fillMaxSize().padding(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Katmanlar", color = Color.White, fontSize = 16.sp, modifier = Modifier.weight(1f))
            TextButton(onClick = { view.addLayer() }) { Icon(Icons.Filled.Add, null); Text("Ekle") }
        }
        Text("Basılı tutup sürükle: sırayı değiştir. Üstteki katman öndedir.", color = Muted, fontSize = 11.sp)
        Spacer(Modifier.height(6.dp))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            for (d in 0 until n) {
                val l = layers[n - 1 - d]
                val active = l.id == ui.activeLayer
                Box(Modifier.zIndex(if (d == dragIdx) 1f else 0f).graphicsLayer { translationY = if (d == dragIdx) dragOff else 0f }) {
                    Row(
                        Modifier.fillMaxWidth().height(rowH).padding(vertical = 2.dp).clip(RoundedCornerShape(10.dp))
                            .background(if (d == dragIdx) Color(0xFF3A4A66) else if (active) Color(0xFF2C3A52) else Color(0xFF24282E))
                            .pointerInput(l.id, n) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = { dragIdx = d; dragOff = 0f },
                                    onDrag = { ch, a -> ch.consume(); dragOff += a.y },
                                    onDragEnd = {
                                        val target = (d + (dragOff / rowPx).roundToInt()).coerceIn(0, n - 1)
                                        if (target != d) view.moveLayer(n - 1 - d, n - 1 - target)
                                        dragIdx = -1; dragOff = 0f
                                    },
                                    onDragCancel = { dragIdx = -1; dragOff = 0f },
                                )
                            }
                            .clickable { view.setActiveLayer(l.id) }
                            .padding(start = if (l.clip) 18.dp else 4.dp, end = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(if (l.clip) Icons.Filled.SubdirectoryArrowRight else Icons.Filled.DragIndicator, null, tint = Muted, modifier = Modifier.size(18.dp))
                        IconButton(onClick = { view.setLayer(l.id) { it.copy(visible = !it.visible) } }, modifier = Modifier.size(36.dp)) {
                            Icon(if (l.visible) Icons.Filled.Visibility else Icons.Filled.VisibilityOff, "Gizle/göster", tint = if (l.visible) Color.White else Muted, modifier = Modifier.size(20.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            Text(l.name, color = Color.White, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val tags = buildList {
                                add("${l.objects.size} nesne")
                                if (l.opacity < 0.999f) add("%${(l.opacity * 100).roundToInt()}")
                                if (l.clip) add("kırpılı"); if (l.alphaLock) add("saydamlık kilitli")
                            }
                            Text(tags.joinToString(" · "), color = Muted, fontSize = 10.sp, maxLines = 1)
                        }
                        IconButton(onClick = { view.setLayer(l.id) { it.copy(locked = !it.locked) } }, modifier = Modifier.size(36.dp)) {
                            Icon(if (l.locked) Icons.Filled.Lock else Icons.Filled.LockOpen, "Kilitle", tint = if (l.locked) Color(0xFFFFB74D) else Muted, modifier = Modifier.size(18.dp))
                        }
                        Box {
                            IconButton(onClick = { menuFor = l.id }, modifier = Modifier.size(36.dp)) { Icon(Icons.Filled.MoreVert, "Seçenekler", tint = Muted) }
                            DropdownMenu(menuFor == l.id, { menuFor = null }) {
                                Column(Modifier.width(260.dp).padding(horizontal = 12.dp)) {
                                    Text("Saydamlık %${(l.opacity * 100).roundToInt()}", color = Color.White, fontSize = 13.sp)
                                    Slider(l.opacity, { o -> view.setLayer(l.id, merge = "kopak" + l.id) { it.copy(opacity = o) } })
                                }
                                DropdownMenuItem(text = { Column { Text("Alttaki katmana kırp"); Text("Bu katman yalnız alttakinin dolu yerinde görünür", color = Muted, fontSize = 11.sp) } },
                                    leadingIcon = { androidx.compose.material3.Checkbox(l.clip, null) }, onClick = { view.setLayer(l.id, event = "katman:kirp") { it.copy(clip = !it.clip) } })
                                DropdownMenuItem(text = { Column { Text("Saydamlığı kilitle"); Text("Yeni çizimler yalnız bu katmandaki dolu yerlere boyar", color = Muted, fontSize = 11.sp) } },
                                    leadingIcon = { androidx.compose.material3.Checkbox(l.alphaLock, null) }, onClick = { view.setLayer(l.id, event = "katman:alfa") { it.copy(alphaLock = !it.alphaLock) } })
                                HorizontalDivider()
                                DropdownMenuItem(text = { Text("Yeniden adlandır") }, leadingIcon = { Icon(Icons.Filled.Edit, null) }, onClick = { menuFor = null; rename = l })
                                DropdownMenuItem(text = { Text("Çoğalt") }, leadingIcon = { Icon(Icons.Filled.ContentCopy, null) }, onClick = { menuFor = null; view.duplicateLayer(l.id) })
                                DropdownMenuItem(text = { Text("Sil", color = Color(0xFFFF8A80)) }, leadingIcon = { Icon(Icons.Filled.Delete, null, tint = Color(0xFFFF8A80)) }, onClick = { menuFor = null; view.deleteLayer(l.id) })
                            }
                        }
                    }
                }
            }
        }
    }
    rename?.let { l ->
        var name by remember(l.id) { mutableStateOf(l.name) }
        AlertDialog(onDismissRequest = { rename = null },
            confirmButton = { TextButton(onClick = { view.setLayer(l.id) { it.copy(name = name.ifBlank { l.name }) }; rename = null }) { Text("Tamam") } },
            dismissButton = { TextButton(onClick = { rename = null }) { Text("Vazgeç") } },
            title = { Text("Katmanın adı") }, text = { OutlinedTextField(name, { name = it }, singleLine = true) })
    }
}

// ======================================================================
// Renk paneli: çark, uyum, palet üretici, belge ve marka paleti
// ======================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColorPanel(view: DesignView, ui: DesignUi, doc: DesignDoc, setColor: (Int) -> Unit) {
    val hsv0 = remember(ui.fillColor) { ColorMath.hsv(ui.fillColor) }
    var hue by remember { mutableFloatStateOf(hsv0[0]) }
    var sat by remember { mutableFloatStateOf(hsv0[1]) }
    var value by remember { mutableFloatStateOf(hsv0[2]) }
    LaunchedEffect(ui.fillColor) {
        val now = ColorMath.fromHsv(hue, sat, value)
        if (now != ui.fillColor) { val h = ColorMath.hsv(ui.fillColor); hue = h[0]; sat = h[1]; value = h[2] }
    }
    var harmony by remember { mutableStateOf<Harmony?>(null) }
    val gen = remember { mutableStateListOf<Int>().apply { addAll(ColorMath.generate(List(5) { null })) } }
    val locks = remember { mutableStateListOf(false, false, false, false, false) }
    val docColors = remember(ui.version) { view.docColors() }
    val brand = remember { BrandKit.load() }
    fun fromWheel() = setColor(ColorMath.fromHsv(hue, sat, value))

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).background(Color(ui.fillColor)).border(1.dp, Color(0x55FFFFFF), RoundedCornerShape(10.dp)))
            Spacer(Modifier.width(10.dp))
            Column {
                Text("#%06X".format(ui.fillColor and 0xFFFFFF), color = Color.White)
                Text(if (view.selection.isNotEmpty()) "Seçime uygulanır" else "Yeni şekillerin rengi", color = Muted, fontSize = 11.sp)
            }
        }
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            ColorWheel(hue, sat, value, harmony, 220.dp) { h, s -> hue = h; sat = s; fromWheel() }
        }
        LabeledSlider("Parlaklık", value * 100, 0f..100f, { "%${it.roundToInt()}" }) { value = it / 100f; fromWheel() }

        Section("Renk uyumu")
        FlowRow {
            for (h in Harmony.entries) FilterChip(harmony == h, { harmony = h; view.onEvent("uyum:${h.name}") }, { Text(h.label, fontSize = 12.sp) }, Modifier.padding(end = 4.dp))
        }
        harmony?.let { h ->
            Text(h.why, color = Muted, fontSize = 11.sp)
            Row(Modifier.padding(top = 6.dp)) { for (c in ColorMath.harmony(ui.fillColor, h)) Swatch(c) { setColor(c) } }
        }

        Section("Palet üretici")
        Row(verticalAlignment = Alignment.CenterVertically) {
            for (i in 0 until 5) Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(end = 6.dp)) {
                Box(Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)).background(Color(gen[i])).clickable { setColor(gen[i]) })
                Box(Modifier.size(26.dp).clip(CircleShape).clickable { locks[i] = !locks[i] }, contentAlignment = Alignment.Center) {
                    Icon(if (locks[i]) Icons.Filled.Lock else Icons.Filled.LockOpen, "Kilitle", tint = if (locks[i]) Accent else Muted, modifier = Modifier.size(15.dp))
                }
            }
        }
        Row {
            Button(onClick = { val n = ColorMath.generate(List(5) { if (locks[it]) gen[it] else null }); for (i in 0 until 5) gen[i] = n[i]; view.onEvent("palet") }) {
                Icon(Icons.Filled.Shuffle, null); Spacer(Modifier.width(6.dp)); Text("Karıştır")
            }
            Spacer(Modifier.width(8.dp))
            TextButton(onClick = { doc.palette = (doc.palette + gen).distinct().takeLast(24); view.requestSave(); ui.message = "Belge paletine eklendi" }) { Text("Belgeye ekle") }
        }
        Text("Beğendiğin rengi kilitle, karıştırınca o kalır, diğerleri ona uyumlu değişir.", color = Muted, fontSize = 11.sp)

        if (brand.colors.isNotEmpty()) {
            Section("Marka renkleri")
            FlowRow { for (c in brand.colors) Swatch(c) { setColor(c) } }
        }
        val saved = doc.palette.filter { it !in brand.colors }
        if (saved.isNotEmpty()) {
            Section("Belge paleti")
            FlowRow { for (c in saved) Swatch(c) { setColor(c) } }
        }
        if (docColors.isNotEmpty()) {
            Section("Tasarımda kullanılan")
            FlowRow { for (c in docColors) Swatch(c) { setColor(c) } }
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = { view.ui.tool = DTool.DAMLALIK }) { Icon(Icons.Filled.Colorize, null); Spacer(Modifier.width(6.dp)); Text("Damlalık: tuvalden renk al") }
    }
}

// ======================================================================
// Yazı penceresi
// ======================================================================

@Composable
private fun TextDialog(existing: DObj?, onDismiss: () -> Unit, onOk: (String, String) -> Unit) {
    var text by remember { mutableStateOf(existing?.text ?: "") }
    var font by remember { mutableStateOf(existing?.font ?: BrandKit.load().headFont.takeIf { BrandKit.load().colors.isNotEmpty() || BrandKit.load().logos.isNotEmpty() } ?: "inter") }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = { onOk(text, font) }, enabled = text.isNotBlank()) { Text(if (existing == null) "Ekle" else "Tamam") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } },
        title = { Text(if (existing == null) "Yazı ekle" else "Yazıyı düzenle") },
        text = {
            Column {
                OutlinedTextField(text, { text = it }, modifier = Modifier.fillMaxWidth(), placeholder = { Text("Yaz…") }, minLines = 2)
                Spacer(Modifier.height(8.dp))
                Text("Yazı tipi", color = Muted, fontSize = 12.sp)
                LazyColumn(Modifier.height(220.dp)) {
                    items(Fonts.all) { f ->
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(if (f.id == font) Color(0xFF2C3A52) else Color.Transparent).clickable { font = f.id }.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(text.ifBlank { f.name }.take(28), fontFamily = fontFamily(f.id), fontSize = 20.sp, color = Color.White, maxLines = 1, modifier = Modifier.weight(1f))
                            Text(f.name, color = Muted, fontSize = 11.sp)
                        }
                    }
                }
            }
        },
    )
}

// ======================================================================
// Dışa aktarma
// ======================================================================

enum class DFormat { PNG, JPG, SVG }
enum class DDest { GALERI, PAYLAS, AKTAR }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DesignExportDialog(doc: DesignDoc, onDismiss: () -> Unit, onGo: (DFormat, Int, Boolean, Boolean, DDest) -> Unit) {
    var fmt by remember { mutableStateOf(DFormat.PNG) }
    var scale by remember { mutableIntStateOf(1) }
    var bg by remember { mutableStateOf(doc.bg != null) }
    var textPath by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss, confirmButton = {}, dismissButton = { TextButton(onClick = onDismiss) { Text("Kapat") } },
        title = { Text("Dışa aktar") },
        text = {
            Column {
                Text("Biçim", color = Muted, fontSize = 12.sp)
                Row { for (f in DFormat.entries) FilterChip(fmt == f, { fmt = f }, { Text(f.name) }, Modifier.padding(end = 6.dp)) }
                Text(when (fmt) {
                    DFormat.PNG -> "PNG: kayıpsız; şeffaf arka plan olabilir. Logo ve yazılı görseller için."
                    DFormat.JPG -> "JPG: küçük dosya; şeffaflık yok. Fotoğraflı görseller için."
                    DFormat.SVG -> "SVG: vektör; her boyutta keskin. Site ve baskı için."
                }, color = Muted, fontSize = 11.sp)
                if (fmt != DFormat.SVG) {
                    Spacer(Modifier.height(8.dp))
                    Text("Boyut", color = Muted, fontSize = 12.sp)
                    Row {
                        FilterChip(scale == 1, { scale = 1 }, { Text("1x  ${doc.w.roundToInt()}×${doc.h.roundToInt()}") }, Modifier.padding(end = 6.dp))
                        FilterChip(scale == 2, { scale = 2 }, { Text("2x  ${(doc.w * 2).roundToInt()}×${(doc.h * 2).roundToInt()}") })
                    }
                }
                if (fmt != DFormat.JPG) SwitchRow("Arka planı da al (kapalıysa şeffaf)", bg) { bg = it }
                if (fmt == DFormat.SVG) {
                    Text("Yazılar", color = Muted, fontSize = 12.sp)
                    Row {
                        FilterChip(!textPath, { textPath = false }, { Text("Yazı tipini göm") }, Modifier.padding(end = 6.dp))
                        FilterChip(textPath, { textPath = true }, { Text("Yola çevir") })
                    }
                    Text(if (textPath) "Yazı şekle döner: her yerde aynı görünür ama artık yazı olarak düzenlenemez." else "Yazı tipi dosyanın içine girer: yazı düzenlenebilir kalır.", color = Muted, fontSize = 11.sp)
                }
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                ExportBtn(if (fmt == DFormat.SVG) "İndirilenler'e kaydet" else "Galeriye kaydet") { onGo(fmt, scale, bg, textPath, DDest.GALERI) }
                ExportBtn("Paylaş…") { onGo(fmt, scale, bg, textPath, DDest.PAYLAS) }
                ExportBtn("Aktar'a gönder") { onGo(fmt, scale, bg, textPath, DDest.AKTAR) }
            }
        },
    )
}

@Composable
private fun ExportBtn(text: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick).padding(vertical = 11.dp, horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.IosShare, null, tint = Accent); Spacer(Modifier.width(12.dp)); Text(text, color = Color.White)
    }
}

private suspend fun exportDesign(ctx: Context, doc: DesignDoc, v: DesignView, fmt: DFormat, scale: Int, withBg: Boolean, textPath: Boolean, dest: DDest): String? {
    val ext = fmt.name.lowercase()
    val mime = when (fmt) { DFormat.PNG -> "image/png"; DFormat.JPG -> "image/jpeg"; DFormat.SVG -> "image/svg+xml" }
    val f = File(Exporter.shareDir(ctx), Exporter.fileName(doc.title + if (scale == 2 && fmt != DFormat.SVG) "@2x" else "", ext))
    // çizim ana iş parçacığında (ekranla aynı boyaları kullanır), yazma arka planda
    when (fmt) {
        DFormat.SVG -> {
            val svg = SvgWriter.write(doc, withBg, textPath, v.imageFn)
            withContext(Dispatchers.IO) { f.writeText(svg) }
        }
        else -> {
            val bmp = DRender.renderBitmap(doc, scale.toFloat(), fmt == DFormat.JPG || withBg, if (fmt == DFormat.JPG && doc.bg == null) 0xFFFFFFFF.toInt() else null, v.imageFn)
            withContext(Dispatchers.IO) {
                f.outputStream().use { bmp.compress(if (fmt == DFormat.PNG) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, if (fmt == DFormat.PNG) 100 else 92, it) }
                bmp.recycle()
            }
        }
    }
    return when (dest) {
        DDest.GALERI -> withContext(Dispatchers.IO) {
            if (fmt == DFormat.SVG) "Kaydedildi: " + Exporter.saveToDownloads(ctx, f, mime) else "Galeriye kaydedildi: " + Exporter.saveToGallery(ctx, f, mime)
        }
        DDest.PAYLAS -> { Exporter.shareChooser(ctx, f, mime); null }
        DDest.AKTAR -> if (Exporter.sendToAktar(ctx, f, mime)) "Aktar'a gönderildi" else null
    }
}

// ======================================================================
// Önizleme: 16/32/64 px, tek renk, açık/koyu zemin, yuvarlak kesim
// ======================================================================

@Composable
private fun PreviewDialog(doc: DesignDoc, v: DesignView, onDismiss: () -> Unit) {
    var mono by remember { mutableStateOf(false) }
    var dark by remember { mutableStateOf(false) }
    val base = remember { DRender.renderBitmap(doc, 512f / max(doc.w, doc.h), true, null, v.imageFn) }
    val noBg = remember { DRender.renderBitmap(doc, 512f / max(doc.w, doc.h), false, null, v.imageFn) }
    val src = if (mono) noBg else base
    val img = remember(mono, dark) {
        if (!mono) src.asImageBitmap()
        else {
            val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
            val c = android.graphics.Canvas(out)
            val k = if (dark) 255f else 0f
            val cm = ColorMatrix(floatArrayOf(0f, 0f, 0f, 0f, k, 0f, 0f, 0f, 0f, k, 0f, 0f, 0f, 0f, k, 0f, 0f, 0f, 1f, 0f))
            c.drawBitmap(src, 0f, 0f, android.graphics.Paint().apply { colorFilter = ColorMatrixColorFilter(cm) })
            out.asImageBitmap()
        }
    }
    val dens = LocalDensity.current.density
    val bgCol = if (dark) Color(0xFF121212) else Color(0xFFF4F4F4)
    val logoLike = doc.preset.logo || doc.w == doc.h
    val sizes = if (logoLike) listOf(16, 32, 64, 128) else listOf(120, 240, 480)
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.widthIn(max = 760.dp).padding(20.dp), shape = RoundedCornerShape(20.dp), color = Bar) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Önizleme", color = Color.White, fontSize = 20.sp, modifier = Modifier.weight(1f))
                    IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, "Kapat") }
                }
                Row {
                    FilterChip(!mono, { mono = false }, { Text("Renkli") }, Modifier.padding(end = 6.dp))
                    FilterChip(mono, { mono = true; v.onEvent("tekrenk") }, { Text("Tek renk") }, Modifier.padding(end = 14.dp))
                    FilterChip(!dark, { dark = false }, { Text("Açık zemin") }, Modifier.padding(end = 6.dp))
                    FilterChip(dark, { dark = true; v.onEvent("koyuzemin") }, { Text("Koyu zemin") })
                }
                Spacer(Modifier.height(10.dp))
                Text(if (logoLike) "Gerçek piksel boyutunda (16 px tarayıcı sekmesi, 32 px masaüstü, 64 px uygulama listesi):" else "Telefonda, tablette ve büyük ekranda yaklaşık görünüş:", color = Muted, fontSize = 12.sp)
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(bgCol).padding(16.dp), verticalAlignment = Alignment.Bottom) {
                    for (s in sizes) {
                        val wDp = (s / dens).dp
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(end = 18.dp)) {
                            Image(img, null, Modifier.width(wDp).aspectRatio(doc.w / doc.h), contentScale = ContentScale.Fit, filterQuality = FilterQuality.Medium)
                            Text("$s px", color = if (dark) Color.White else Color.Black, fontSize = 10.sp)
                        }
                    }
                }
                if (logoLike) {
                    Spacer(Modifier.height(10.dp))
                    Text("16 px büyütülmüş: pikseller seçiliyor mu?", color = Muted, fontSize = 12.sp)
                    val tiny = remember(img) { Bitmap.createScaledBitmap(img.asAndroidBitmapSafe(), 16, max(1, (16 * doc.h / doc.w).roundToInt()), true).asImageBitmap() }
                    Box(Modifier.clip(RoundedCornerShape(12.dp)).background(bgCol).padding(12.dp)) {
                        Image(tiny, null, Modifier.size(128.dp), contentScale = ContentScale.Fit, filterQuality = FilterQuality.None)
                    }
                }
                if (doc.preset.circleCrop || logoLike) {
                    Spacer(Modifier.height(10.dp))
                    Text("Yuvarlak kesim (profil fotoğrafı gibi):", color = Muted, fontSize = 12.sp)
                    Row(Modifier.clip(RoundedCornerShape(12.dp)).background(bgCol).padding(12.dp)) {
                        for (s in listOf(40, 80, 160)) Image(img, null, Modifier.padding(end = 14.dp).size(s.dp).clip(CircleShape), contentScale = ContentScale.Crop)
                    }
                }
            }
        }
    }
}

private fun ImageBitmap.asAndroidBitmapSafe(): Bitmap = this.asAndroidBitmap()

// ======================================================================
// Resmi vektöre çevir
// ======================================================================

@Composable
private fun TraceDialog(src: Bitmap, onDismiss: () -> Unit, onAdd: (Tracer.Result) -> Unit) {
    var colorMode by remember { mutableStateOf(false) }
    var threshold by remember { mutableFloatStateOf(140f) }
    var smooth by remember { mutableFloatStateOf(0.4f) }
    var colors by remember { mutableFloatStateOf(3f) }
    var result by remember { mutableStateOf<Tracer.Result?>(null) }
    var preview by remember { mutableStateOf<ImageBitmap?>(null) }
    var working by remember { mutableStateOf(false) }
    val pixels = remember(src) { IntArray(src.width * src.height).also { src.getPixels(it, 0, src.width, 0, 0, src.width, src.height) } }
    LaunchedEffect(colorMode, threshold.roundToInt(), (smooth * 20).roundToInt(), colors.roundToInt()) {
        delay(200)
        working = true
        val opt = Tracer.Options(if (colorMode) colors.roundToInt() else 1, threshold.roundToInt(), smooth)
        val r = withContext(Dispatchers.Default) { runCatching { Tracer.trace(pixels, src.width, src.height, opt) }.getOrNull() }
        result = r
        preview = r?.let { res ->
            withContext(Dispatchers.Default) {
                val b = Bitmap.createBitmap(res.w, res.h, Bitmap.Config.ARGB_8888)
                val c = android.graphics.Canvas(b); c.drawColor(0xFFFFFFFF.toInt())
                val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
                for (l in res.layers) {
                    val path = android.graphics.Path().apply { fillType = android.graphics.Path.FillType.EVEN_ODD }
                    for (cs in l.contours) { for (k in 0 until cs.size / 2) if (k == 0) path.moveTo(cs[0], cs[1]) else path.lineTo(cs[k * 2], cs[k * 2 + 1]); path.close() }
                    p.color = l.color; c.drawPath(path, p)
                }
                b.asImageBitmap()
            }
        }
        working = false
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.widthIn(max = 900.dp).padding(20.dp), shape = RoundedCornerShape(20.dp), color = Bar) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Resmi vektöre çevir", color = Color.White, fontSize = 20.sp, modifier = Modifier.weight(1f))
                    if (working) CircularProgressIndicator(Modifier.size(22.dp))
                    IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, "Kapat") }
                }
                Row(Modifier.fillMaxWidth().height(300.dp)) {
                    Image(src.asImageBitmap(), "Özgün", Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(10.dp)).background(Color.White), contentScale = ContentScale.Fit)
                    Spacer(Modifier.width(10.dp))
                    Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(10.dp)).background(Color.White), contentAlignment = Alignment.Center) {
                        preview?.let { Image(it, "Sonuç", Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row {
                    FilterChip(!colorMode, { colorMode = false }, { Text("Tek renk (eşik)") }, Modifier.padding(end = 6.dp))
                    FilterChip(colorMode, { colorMode = true }, { Text("Renkli") })
                }
                if (!colorMode) {
                    LabeledSlider("Eşik", threshold, 20f..240f) { threshold = it }
                    Text("Eşik: bundan koyu pikseller çizgi sayılır. Kâğıt gri çıkıyorsa düşür, çizgi kopuksa artır.", color = Muted, fontSize = 11.sp)
                } else {
                    LabeledSlider("Renk sayısı", colors, 2f..8f) { colors = it }
                    Text("Resimdeki renkler bu kadar renge indirilir; arka plan rengi atılır.", color = Muted, fontSize = 11.sp)
                }
                LabeledSlider("Yumuşatma", smooth * 100, 0f..100f, { "%${it.roundToInt()}" }) { smooth = it / 100f }
                Text("Yumuşatma: titrek kenarları düzeltir ve küçük lekeleri atar; çok artarsa köşeler yuvarlanır.", color = Muted, fontSize = 11.sp)
                Spacer(Modifier.height(10.dp))
                val r = result
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(r?.let { "${it.layers.size} renk, ${it.layers.sumOf { l -> l.contours.size }} yol" } ?: "", color = Muted, modifier = Modifier.weight(1f))
                    TextButton(onClick = onDismiss) { Text("Vazgeç") }
                    Button(onClick = { r?.let(onAdd) }, enabled = r != null && r.layers.isNotEmpty() && !working) { Text("Ekle") }
                }
            }
        }
    }
}

// ======================================================================
// Marka kiti
// ======================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BrandDialog(view: DesignView?, ui: DesignUi?, onDismiss: () -> Unit) {
    var kit by remember { mutableStateOf(BrandKit.load()) }
    var pickNew by remember { mutableStateOf(false) }
    var headMenu by remember { mutableStateOf(false) }
    var bodyMenu by remember { mutableStateOf(false) }
    fun save(k: BrandKit) { kit = k; BrandKit.save(k) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.widthIn(max = 700.dp).padding(20.dp), shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, tonalElevation = 6.dp) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Verified, null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(10.dp))
                    Text("Marka kiti", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, "Kapat") }
                }
                Text("Renklerin, yazı tiplerin ve logoların tasarımlardan ayrı durur. Yeni tasarımda marka renkleri palette hazır gelir.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)

                Section("Renkler (sıra önemli: 1. baskın, 2. destek, 3. vurgu)")
                FlowRow(verticalArrangement = Arrangement.Center) {
                    kit.colors.forEachIndexed { i, c ->
                        Box {
                            Swatch(c, "${i + 1}") {}
                            Box(Modifier.align(Alignment.TopEnd).size(18.dp).clip(CircleShape).background(Color(0xCC000000)).clickable { save(kit.copy(colors = kit.colors.filterIndexed { j, _ -> j != i })) }, contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.Close, "Çıkar", tint = Color.White, modifier = Modifier.size(12.dp))
                            }
                        }
                    }
                    Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp)).clickable { pickNew = true }, contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.Add, "Renk ekle", tint = MaterialTheme.colorScheme.onSurface)
                    }
                }
                if (ui != null) TextButton(onClick = { if (ui.fillColor !in kit.colors) save(kit.copy(colors = kit.colors + ui.fillColor)) }) { Text("Şu anki rengi ekle") }

                Section("Yazı tipleri")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Başlık:", modifier = Modifier.width(70.dp))
                    Box {
                        OutlinedButton(onClick = { headMenu = true }) { Text(Fonts.byId(kit.headFont).name, fontFamily = fontFamily(kit.headFont)) }
                        DropdownMenu(headMenu, { headMenu = false }) { for (f in Fonts.all) DropdownMenuItem(text = { Text(f.name, fontFamily = fontFamily(f.id)) }, onClick = { headMenu = false; save(kit.copy(headFont = f.id)) }) }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Metin:", modifier = Modifier.width(70.dp))
                    Box {
                        OutlinedButton(onClick = { bodyMenu = true }) { Text(Fonts.byId(kit.bodyFont).name, fontFamily = fontFamily(kit.bodyFont)) }
                        DropdownMenu(bodyMenu, { bodyMenu = false }) { for (f in Fonts.all) DropdownMenuItem(text = { Text(f.name, fontFamily = fontFamily(f.id)) }, onClick = { bodyMenu = false; save(kit.copy(bodyFont = f.id)) }) }
                    }
                }

                Section("Logolar")
                if (kit.logos.isEmpty()) Text("Henüz logo yok. Tasarımda logoyu seç, Özellikler'de 'Logo olarak markaya kaydet'e bas.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                for (l in kit.logos) {
                    val thumb = remember(l.id) { logoThumb(l) }
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(56.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFFF4F4F4)), contentAlignment = Alignment.Center) {
                            thumb?.let { Image(it, null, Modifier.fillMaxSize().padding(4.dp), contentScale = ContentScale.Fit) }
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(l.name, modifier = Modifier.weight(1f))
                        if (view != null) TextButton(onClick = { view.insertGroup(l.objects, null, 0.4f, "logo:ekle"); onDismiss() }) { Text("Tasarıma ekle") }
                        IconButton(onClick = { save(kit.copy(logos = kit.logos.filter { it.id != l.id })) }) { Icon(Icons.Filled.Delete, "Sil", tint = MaterialTheme.colorScheme.error) }
                    }
                }
                if (view != null) {
                    HorizontalDivider(Modifier.padding(vertical = 10.dp))
                    Button(onClick = { view.applyBrand(kit); onDismiss() }, enabled = kit.colors.isNotEmpty()) { Icon(Icons.Filled.AutoFixHigh, null); Spacer(Modifier.width(6.dp)); Text("Markayı bu tasarıma uygula") }
                    Text("En çok kullanılan renkler sırayla marka renklerine, büyük yazılar başlık, küçükler metin yazı tipine geçer. Beğenmezsen geri al.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                }
            }
        }
    }
    if (pickNew) ColorPickerDialog(ui?.fillColor ?: 0xFF3D8BFF.toInt(), onDismiss = { pickNew = false }) { c -> pickNew = false; if (c !in kit.colors) save(kit.copy(colors = kit.colors + c)) }
}

private fun logoThumb(l: BrandLogo): ImageBitmap? = runCatching {
    val b = Geo.union(l.objects) ?: return null
    val s = 112f / max(b.w, b.h).coerceAtLeast(1f)
    val bmp = Bitmap.createBitmap(112, 112, Bitmap.Config.ARGB_8888)
    val c = android.graphics.Canvas(bmp)
    c.translate((112 - b.w * s) / 2, (112 - b.h * s) / 2); c.scale(s, s); c.translate(-b.l, -b.t)
    for (o in l.objects) DRender.drawObj(c, o) { null }
    bmp.asImageBitmap()
}.getOrNull()

// ======================================================================
// Kütüphane: yeni tasarım ve dersler
// ======================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NewDesignDialog(onDismiss: () -> Unit, onCreate: (Preset, String) -> Unit) {
    var cw by remember { mutableStateOf("1920") }
    var ch by remember { mutableStateOf("1080") }
    val stamp = remember { SimpleDateFormat("d MMM HH.mm", Locale.forLanguageTag("tr")).format(Date()) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.widthIn(max = 820.dp).padding(20.dp), shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, tonalElevation = 6.dp) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.AutoAwesome, null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(10.dp))
                    Text("Yeni Creativity+ tasarımı", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, "Kapat") }
                }
                for ((group, list) in Presets.all.groupBy { it.group }) {
                    Section(group)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (p in list) PresetTile(p) { onCreate(p, "${p.name} $stamp") }
                    }
                }
                Section("Özel boyut")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(cw, { cw = it.filter(Char::isDigit).take(4) }, label = { Text("Genişlik px") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), shape = RoundedCornerShape(14.dp), modifier = Modifier.width(140.dp))
                    Text("  ×  ", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedTextField(ch, { ch = it.filter(Char::isDigit).take(4) }, label = { Text("Yükseklik px") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), shape = RoundedCornerShape(14.dp), modifier = Modifier.width(140.dp))
                    Spacer(Modifier.width(10.dp))
                    Button(shape = RoundedCornerShape(14.dp), onClick = {
                        val w = cw.toIntOrNull() ?: 0; val h = ch.toIntOrNull() ?: 0
                        if (w in 16..8000 && h in 16..8000) onCreate(Presets.custom(w, h), "Tasarım $stamp")
                    }) { Text("Oluştur") }
                }
            }
        }
    }
}

@Composable
private fun PresetTile(p: Preset, onClick: () -> Unit) {
    val ar = p.w.toFloat() / p.h
    Column(Modifier.width(132.dp).clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).clickable(onClick = onClick).padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.height(54.dp).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(Modifier.let { if (ar >= 1f) it.fillMaxWidth(0.9f).aspectRatio(ar.coerceAtMost(6f)) else it.fillMaxHeight().aspectRatio(ar) }
                .clip(if (p.circleCrop) CircleShape else RoundedCornerShape(4.dp)).background(if (p.transparent) Color(0xFF8B95A3) else Color(0xFFE8EAED)).border(1.dp, MaterialTheme.colorScheme.outline, if (p.circleCrop) CircleShape else RoundedCornerShape(4.dp)))
        }
        Spacer(Modifier.height(6.dp))
        Text(p.name, fontSize = 12.sp, maxLines = 2)
        Text("${p.w}×${p.h}", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
    }
}

@Composable
fun LessonsDialog(onDismiss: () -> Unit, onStart: (Lesson) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss, confirmButton = {}, dismissButton = { TextButton(onClick = onDismiss) { Text("Kapat") } },
        icon = { Icon(Icons.Filled.School, null) },
        title = { Text("Creativity+ dersleri") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Her ders yeni bir tasarım açar; köşedeki görev kartı adım adım yol gösterir, yaptıkça ✓ koyar.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                Spacer(Modifier.height(10.dp))
                Lessons.all.forEachIndexed { i, l ->
                    val bitti = DesignPrefs.lessonDone(l.id)
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).clickable { onStart(l) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(32.dp).clip(CircleShape).background(if (bitti) HrnPalet.Basari else MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
                            if (bitti) Icon(Icons.Filled.CheckCircle, null, tint = Color.White, modifier = Modifier.size(18.dp)) else Text("${i + 1}", color = MaterialTheme.colorScheme.onPrimaryContainer, fontSize = 13.sp)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(l.title, style = MaterialTheme.typography.bodyLarge)
                            Text(l.summary + " · ${l.steps.size} adım", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                        }
                    }
                }
            }
        },
    )
}
