package com.hydrabon.murekkep

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.animation.animateColorAsState
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.BorderColor
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.FileCopy
import androidx.compose.material.icons.filled.Flare
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.HighlightAlt
import androidx.compose.material.icons.filled.Interests
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.RadioButton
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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** "Yazıya çevir" penceresinin durumu: satırlar, en iyi metin ve diğer adaylar. */
class ConvertState(val lines: List<List<InkStroke>>, val best: String, val alternatives: List<String>)

object Session {
    var editor: EditorView? = null
    var design: DesignView? = null
    var previousTool: Tool = Tool.KALEM
}

@Composable
fun EditorScreen(nb: Notebook, settings: Settings, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val ui = remember { EditorUiState() }
    val audio = remember { AudioController(ctx, nb) }
    var view by remember { mutableStateOf<EditorView?>(null) }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val title = nb.title

    var colorPickIdx by remember { mutableStateOf(-1) }
    var sizePickIdx by remember { mutableStateOf(-1) }
    var showPages by remember { mutableStateOf(false) }
    var showAudio by remember { mutableStateOf(false) }
    var showExport by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showToolMenu by remember { mutableStateOf<Tool?>(null) }
    var showSelColor by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf<String?>(null) }
    var convert by remember { mutableStateOf<ConvertState?>(null) }

    fun startConvert() {
        val v = view ?: return
        val lines = v.selectionLines()
        if (lines.isEmpty()) { ui.message = "Seçimde çevrilecek el yazısı yok"; return }
        busy = if (Handwriting.languageTag == null) "Yazı tanıma hazırlanıyor… (ilk seferde 1 dakika kadar sürebilir)" else "Yazı tanınıyor…"
        scope.launch {
            val res = runCatching { Handwriting.recognize(lines) { scope.launch { busy = "Yazı modeli indiriliyor… (ilk sefer, ~20 MB)" } } }
            busy = null
            res.onSuccess { cands ->
                if (cands.all { it.isEmpty() }) { ui.message = "Yazı okunamadı, biraz daha düzgün yazıp tekrar dene"; return@onSuccess }
                val best = cands.joinToString("\n") { it.firstOrNull() ?: "" }.trim()
                val alts = if (cands.size == 1) cands[0].drop(1).take(3) else emptyList()
                convert = ConvertState(lines, best, alts)
            }.onFailure { ui.message = it.message ?: "Yazı tanınamadı" }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            audio.release()
            view?.release()
            Session.editor = null
        }
    }
    BackHandler { onClose() }

    ui.onSeek = { t -> if (!audio.seekToStroke(t)) ui.message = "Bu yazı bir kayıt sırasında yazılmamış" }

    LaunchedEffect(ui.message) {
        val m = ui.message ?: return@LaunchedEffect
        ui.message = null
        snackbar.showSnackbar(m)
    }
    LaunchedEffect(audio.isPlaying, audio.playing) {
        while (audio.playing != null) {
            audio.tick()
            view?.fadeAfter = if (audio.isPlaying || audio.positionMs > 0) audio.playbackEpoch() else null
            delay(120)
        }
        view?.fadeAfter = null
    }
    var recElapsed by remember { mutableStateOf(0L) }
    LaunchedEffect(audio.recording) {
        while (audio.recording) { recElapsed = System.currentTimeMillis() - audio.recordStart; delay(500) }
    }

    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) { if (!audio.startRecording()) ui.message = "Kayıt başlatılamadı" } else ui.message = "Mikrofon izni verilmedi"
    }
    fun startRecording() {
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            if (!audio.startRecording()) ui.message = "Kayıt başlatılamadı"
        } else micPermission.launch(Manifest.permission.RECORD_AUDIO)
    }

    fun runExport(label: String, work: suspend () -> String?) {
        busy = label
        scope.launch {
            val msg = runCatching { work() }.getOrElse { "Olmadı: ${it.message}" }
            busy = null
            if (msg != null) ui.message = msg
        }
    }

    val renk = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().background(renk.background)) {
        // ================= ARAÇ ÇUBUĞU (yalnız görünüş HrnTema'dan; araçlar ve davranış aynı) =================
        Surface(color = renk.background, contentColor = renk.onSurface) {
            Row(Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri") }
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 150.dp))
                IconButton(onClick = { view?.undo() }, enabled = ui.canUndo) { Icon(Icons.AutoMirrored.Filled.Undo, "Geri al") }
                IconButton(onClick = { view?.redo() }, enabled = ui.canRedo) { Icon(Icons.AutoMirrored.Filled.Redo, "İleri al") }
                SectionDivider()
                Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                    ToolButton(Icons.Filled.Draw, "Kalem", settings.tool == Tool.KALEM) {
                        if (settings.tool == Tool.KALEM) showToolMenu = Tool.KALEM else settings.tool = Tool.KALEM
                    }
                    ToolButton(Icons.Filled.BorderColor, "Fosforlu", settings.tool == Tool.FOSFORLU) { settings.tool = Tool.FOSFORLU }
                    ToolButton(EraserIcon, "Silgi", settings.tool == Tool.SILGI) {
                        if (settings.tool == Tool.SILGI) showToolMenu = Tool.SILGI else settings.tool = Tool.SILGI
                    }
                    ToolButton(Icons.Filled.HighlightAlt, "Kement", settings.tool == Tool.KEMENT) { settings.tool = Tool.KEMENT }
                    ToolButton(Icons.Filled.Flare, "Lazer", settings.tool == Tool.LAZER) { settings.tool = Tool.LAZER }
                    Box {
                        ToolMenus(showToolMenu, settings, onDismiss = { showToolMenu = null }, onClearPage = {
                            showToolMenu = null; view?.clearPage(ui.currentPage)
                        })
                    }
                    SectionDivider()
                    when (settings.tool) {
                        Tool.KALEM, Tool.FOSFORLU -> {
                            val colors = if (settings.tool == Tool.FOSFORLU) settings.hlColors else settings.penColors
                            val sel = if (settings.tool == Tool.FOSFORLU) settings.hlColorIdx else settings.penColorIdx
                            colors.forEachIndexed { i, c ->
                                ColorDot(c, i == sel, 24) {
                                    if (i == sel) colorPickIdx = i
                                    else if (settings.tool == Tool.FOSFORLU) settings.hlColorIdx = i else settings.penColorIdx = i
                                }
                            }
                            SectionDivider()
                            val sizes = if (settings.tool == Tool.FOSFORLU) settings.hlSizes else settings.penSizes
                            val sSel = if (settings.tool == Tool.FOSFORLU) settings.hlSizeIdx else settings.penSizeIdx
                            sizes.forEachIndexed { i, s ->
                                SizeDot(s, sizes.max(), i == sSel, settings.currentColor) {
                                    if (i == sSel) sizePickIdx = i
                                    else if (settings.tool == Tool.FOSFORLU) settings.hlSizeIdx = i else settings.penSizeIdx = i
                                }
                            }
                        }
                        Tool.SILGI -> {
                            FilterChip(settings.eraserMode == EraserMode.CIZGI, { settings.chooseEraserMode(EraserMode.CIZGI) }, { Text("Çizgi") }, shape = RoundedCornerShape(12.dp))
                            Spacer(Modifier.width(6.dp))
                            FilterChip(settings.eraserMode == EraserMode.KISMI, { settings.chooseEraserMode(EraserMode.KISMI) }, { Text("Kısmi") }, shape = RoundedCornerShape(12.dp))
                            SectionDivider()
                            settings.eraserSizes.forEachIndexed { i, s ->
                                SizeDot(s, settings.eraserSizes.max(), i == settings.eraserSizeIdx, 0xFFBBBBBB.toInt()) {
                                    if (i == settings.eraserSizeIdx) sizePickIdx = i else settings.eraserSizeIdx = i
                                }
                            }
                        }
                        Tool.KEMENT -> {
                            Text("Seçmek için çevresini çiz", color = renk.onSurfaceVariant, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 6.dp))
                            if (ui.hasClipboard) TextButton(onClick = { view?.paste() }) { Icon(Icons.Filled.ContentPaste, null); Spacer(Modifier.width(4.dp)); Text("Yapıştır") }
                        }
                        Tool.LAZER -> Text("Sunum işaretçisi, iz kaybolur", color = renk.onSurfaceVariant, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 6.dp))
                    }
                }
                SectionDivider()
                ToolButton(Icons.Filled.Interests, if (settings.shapeHold) "Şekil tanıma açık" else "Şekil tanıma kapalı", settings.shapeHold) {
                    settings.shapeHold = !settings.shapeHold
                    ui.message = if (settings.shapeHold) "Şekil tanıma açık: çiz ve kalemi bekletince düzelir" else "Şekil tanıma kapalı"
                }
                ToolButton(Icons.Filled.Straighten, "Cetvel", ui.rulerOn) { view?.toggleRuler() }
                IconButton(onClick = { showPages = true }) { Icon(Icons.Filled.GridView, "Sayfalar") }
                if (audio.recording) {
                    Row(Modifier.clip(RoundedCornerShape(50)).background(renk.error).clickable { audio.stopRecording(); ui.message = "Kayıt kaydedildi" }.padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Stop, "Kaydı durdur", tint = renk.onError)
                        Spacer(Modifier.width(4.dp))
                        Text(fmtTime(recElapsed), color = renk.onError, style = MaterialTheme.typography.labelLarge)
                    }
                } else IconButton(onClick = { showAudio = true }) { Icon(Icons.Filled.Mic, "Ses") }
                IconButton(onClick = { showExport = true }) { Icon(Icons.Filled.CloudUpload, "Aktar / dışa aktar") }
                Box {
                    IconButton(onClick = { showSettings = true }) { Icon(Icons.Filled.MoreVert, "Ayarlar") }
                }
            }
        }
        HorizontalDivider(color = renk.outlineVariant)

        // ================= TUVAL =================
        // clipToBounds: AndroidView sınır dışına da çizer; büyütüp kaydırınca üstteki araç çubuğunu örtmesin
        Box(Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
            AndroidView(
                factory = { c -> EditorView(c, nb, settings, ui).also { view = it; Session.editor = it } },
                modifier = Modifier.fillMaxSize(),
            )

            view?.let { v ->
                FastScroller(
                    pageCount = ui.pageCount, position = ui.scrollPos, hideWhenIdle = false,
                    aspect = { v.pageAspect(it) },
                    loadThumb = { i -> withContext(Dispatchers.IO) { v.thumbnail(i, 200) } },
                    onScrollTo = { v.scrollToPos(it) },
                    onRelease = { v.scrollToPage(it) },
                    modifier = Modifier.padding(top = 70.dp, bottom = 76.dp),
                )
            }

            if (ui.hasSelection) {
                Row(
                    Modifier.align(Alignment.TopCenter).padding(top = 10.dp).shadow(6.dp, RoundedCornerShape(20.dp)).clip(RoundedCornerShape(20.dp)).background(renk.surfaceContainerHigh).padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SelButton(Icons.Filled.TextFields, "Yazıya çevir") { startConvert() }
                    SelButton(Icons.Filled.Palette, "Renk") { showSelColor = true }
                    SelButton(Icons.Filled.ContentCopy, "Kopyala") { view?.copySelection() }
                    SelButton(Icons.Filled.FileCopy, "Çoğalt") { view?.duplicateSelection() }
                    SelButton(Icons.Filled.Delete, "Sil") { view?.deleteSelection() }
                    SelButton(Icons.Filled.Close, "Bırak") { view?.clearSelection() }
                }
            }

            Row(Modifier.align(Alignment.BottomEnd).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Pill("${ui.currentPage + 1} / ${ui.pageCount}") { showPages = true }
                Spacer(Modifier.width(8.dp))
                Box(Modifier.size(42.dp).shadow(3.dp, RoundedCornerShape(14.dp)).clip(RoundedCornerShape(14.dp)).background(renk.primary).clickable { view?.addPageAfter(ui.currentPage) }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Add, "Sayfa ekle", tint = renk.onPrimary)
                }
            }

            audio.playing?.let { rec ->
                PlayerBar(audio, rec, ui, Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp))
            }

            if (ui.seekMode && audio.playing == null) {
                Pill("Yazıya dokun: kayıt o ana gider", Modifier.align(Alignment.TopCenter).padding(top = 10.dp), Color(0xEE2C3A52)) { ui.seekMode = false }
            }

            busy?.let { label ->
                Box(Modifier.fillMaxSize().background(Color(0x88000000)), contentAlignment = Alignment.Center) {
                    Column(Modifier.widthIn(max = 420.dp).clip(RoundedCornerShape(24.dp)).background(renk.surfaceContainerHigh).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(14.dp))
                        Text(label, color = renk.onSurface, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 70.dp))
        }
    }

    // ================= PENCERELER =================
    if (colorPickIdx >= 0) {
        val list = if (settings.tool == Tool.FOSFORLU) settings.hlColors else settings.penColors
        ColorPickerDialog(list[colorPickIdx], onDismiss = { colorPickIdx = -1 }) { c ->
            settings.setColorAt(colorPickIdx, c); colorPickIdx = -1
        }
    }
    if (sizePickIdx >= 0) {
        val (list, range, name) = when (settings.tool) {
            Tool.FOSFORLU -> Triple(settings.hlSizes, 6f..70f, "Fosforlu kalınlığı")
            Tool.SILGI -> Triple(settings.eraserSizes, 4f..140f, "Silgi boyu")
            else -> Triple(settings.penSizes, 0.6f..24f, "Kalem kalınlığı")
        }
        SizeDialog(name, list[sizePickIdx], range, if (settings.tool == Tool.SILGI) 0xFF888888.toInt() else settings.currentColor, onDismiss = { sizePickIdx = -1 }) { v ->
            settings.setSizeAt(sizePickIdx, v); sizePickIdx = -1
        }
    }
    if (showSelColor) {
        ColorPickerDialog(settings.penColors[settings.penColorIdx], onDismiss = { showSelColor = false }) { c ->
            view?.recolorSelection(c); showSelColor = false
        }
    }
    convert?.let { st ->
        ConvertDialog(st, onDismiss = { convert = null }) { text ->
            convert = null
            view?.replaceWithText(st.lines, text)
        }
    }
    if (showPages) view?.let { v -> PagesDialog(v, nb, ui, onDismiss = { showPages = false }) }
    if (showAudio) AudioDialog(audio, nb, ui, onDismiss = { showAudio = false }, onRecord = { showAudio = false; startRecording() })
    if (showSettings) SettingsDialog(settings, onDismiss = { showSettings = false }, onFit = { view?.zoomToFit(); showSettings = false })
    if (showExport) ExportDialog(onDismiss = { showExport = false }) { kind ->
        showExport = false
        val v = view ?: return@ExportDialog
        v.flush()
        val page = ui.currentPage
        when (kind) {
            ExportKind.AKTAR_PDF -> runExport("PDF hazırlanıyor…") {
                val f = File(Exporter.shareDir(ctx), Exporter.fileName(nb.title, "pdf"))
                withContext(Dispatchers.IO) { Exporter.writePdf(nb, f) }
                if (Exporter.sendToAktar(ctx, f, "application/pdf")) "Aktar'a gönderildi" else "Aktar bulunamadı. Listeden Aktar'ı seç (Chrome'da Aktar sayfasını 'Uygulamayı yükle' ile kurarsan doğrudan gider)"
            }
            ExportKind.AKTAR_PNG -> runExport("Sayfa hazırlanıyor…") {
                val f = File(Exporter.shareDir(ctx), Exporter.fileName("${nb.title} - sayfa ${page + 1}", "png"))
                withContext(Dispatchers.IO) { Exporter.pagePng(nb, page, f) }
                if (Exporter.sendToAktar(ctx, f, "image/png")) "Aktar'a gönderildi" else null
            }
            ExportKind.SAVE_PDF -> runExport("PDF kaydediliyor…") {
                val f = File(Exporter.shareDir(ctx), Exporter.fileName(nb.title, "pdf"))
                withContext(Dispatchers.IO) { Exporter.writePdf(nb, f); "Kaydedildi: " + Exporter.saveToDownloads(ctx, f, "application/pdf") }
            }
            ExportKind.SAVE_PNG -> runExport("Sayfa kaydediliyor…") {
                val f = File(Exporter.shareDir(ctx), Exporter.fileName("${nb.title} - sayfa ${page + 1}", "png"))
                withContext(Dispatchers.IO) { Exporter.pagePng(nb, page, f); "Kaydedildi: " + Exporter.saveToDownloads(ctx, f, "image/png") }
            }
            ExportKind.SHARE_PDF -> runExport("PDF hazırlanıyor…") {
                val f = File(Exporter.shareDir(ctx), Exporter.fileName(nb.title, "pdf"))
                withContext(Dispatchers.IO) { Exporter.writePdf(nb, f) }
                Exporter.shareChooser(ctx, f, "application/pdf"); null
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConvertDialog(st: ConvertState, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var text by remember(st) { mutableStateOf(st.best) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Yazıya çevir") },
        text = {
            Column {
                Text("Yanlış okuduysa düzelt:", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(value = text, onValueChange = { text = it }, modifier = Modifier.fillMaxWidth(), singleLine = st.lines.size == 1, shape = RoundedCornerShape(14.dp))
                if (st.alternatives.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text("Ya da şunlardan biri:", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        st.alternatives.forEach { a -> SuggestionChip(onClick = { text = a }, label = { Text(a) }) }
                    }
                }
            }
        },
        confirmButton = { Button(onClick = { onConfirm(text) }, enabled = text.isNotBlank(), shape = RoundedCornerShape(14.dp)) { Text("Çevir") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } },
    )
}

fun fmtTime(ms: Long): String {
    val s = ms / 1000
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, (s / 60) % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}

@Composable
fun ToolButton(icon: ImageVector, desc: String, selected: Boolean, onClick: () -> Unit) {
    val renk = MaterialTheme.colorScheme
    val zemin by animateColorAsState(if (selected) renk.primaryContainer else Color.Transparent, HrnHareket.yumusak(HrnHareket.KISA), label = "arac")
    Box(
        Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(zemin).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, desc, tint = if (selected) renk.onPrimaryContainer else renk.onSurfaceVariant) }
}

@Composable
private fun SelButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(Modifier.clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, label, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(20.dp))
        Text(label, color = MaterialTheme.colorScheme.onSurface, fontSize = 11.sp)
    }
}

@Composable
private fun ToolMenus(tool: Tool?, settings: Settings, onDismiss: () -> Unit, onClearPage: () -> Unit) {
    DropdownMenu(expanded = tool == Tool.KALEM, onDismissRequest = onDismiss, shape = RoundedCornerShape(16.dp)) {
        for (k in listOf(PenKind.DOLMA, PenKind.TUKENMEZ)) {
            DropdownMenuItem(
                text = { Text(k.label + if (k == PenKind.DOLMA) " (basınca göre kalınlaşır)" else " (hep aynı kalınlık)") },
                leadingIcon = { RadioButton(settings.penKind == k, null) },
                onClick = { settings.choosePenKind(k); onDismiss() },
            )
        }
    }
    DropdownMenu(expanded = tool == Tool.SILGI, onDismissRequest = onDismiss, shape = RoundedCornerShape(16.dp)) {
        DropdownMenuItem(text = { Text("Çizgi silgisi (dokunduğu çizgiyi siler)") }, leadingIcon = { RadioButton(settings.eraserMode == EraserMode.CIZGI, null) }, onClick = { settings.chooseEraserMode(EraserMode.CIZGI); onDismiss() })
        DropdownMenuItem(text = { Text("Kısmi silgi (sadece geçtiği yeri siler)") }, leadingIcon = { RadioButton(settings.eraserMode == EraserMode.KISMI, null) }, onClick = { settings.chooseEraserMode(EraserMode.KISMI); onDismiss() })
        DropdownMenuItem(text = { Text("Sadece fosforluyu sil") }, leadingIcon = { Checkbox(settings.eraseOnlyHighlighter, null) }, onClick = { settings.eraseOnlyHighlighter = !settings.eraseOnlyHighlighter })
        HorizontalDivider()
        DropdownMenuItem(text = { Text("Bu sayfayı temizle", color = MaterialTheme.colorScheme.error) }, leadingIcon = { Icon(Icons.Filled.Delete, null, tint = MaterialTheme.colorScheme.error) }, onClick = onClearPage)
    }
}

@Composable
private fun PlayerBar(audio: AudioController, rec: Recording, ui: EditorUiState, modifier: Modifier) {
    val renk = MaterialTheme.colorScheme
    Row(
        modifier.widthIn(max = 640.dp).fillMaxWidth(0.9f).shadow(6.dp, RoundedCornerShape(24.dp)).clip(RoundedCornerShape(24.dp)).background(renk.surfaceContainerHigh).padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = { audio.toggle() }) { Icon(if (audio.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow, "Oynat", tint = renk.primary) }
        Text(fmtTime(audio.positionMs.toLong()), color = renk.onSurface, fontSize = 12.sp)
        Slider(
            value = audio.positionMs.toFloat().coerceIn(0f, audio.durationMs.toFloat().coerceAtLeast(1f)),
            onValueChange = { audio.seek(it.toInt()) },
            valueRange = 0f..audio.durationMs.toFloat().coerceAtLeast(1f),
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
        )
        Text(fmtTime(audio.durationMs.toLong()), color = renk.onSurface, fontSize = 12.sp)
        IconButton(onClick = { ui.seekMode = !ui.seekMode }) {
            Icon(Icons.Filled.TouchApp, "Yazıya dokunarak git", tint = if (ui.seekMode) renk.primary else renk.onSurfaceVariant)
        }
        IconButton(onClick = { audio.stopPlayback(); ui.seekMode = false }) { Icon(Icons.Filled.Close, "Kapat", tint = renk.onSurfaceVariant) }
    }
}

@Composable
private fun AudioDialog(audio: AudioController, nb: Notebook, ui: EditorUiState, onDismiss: () -> Unit, onRecord: () -> Unit) {
    val fmt = remember { SimpleDateFormat("d MMM HH:mm", Locale.forLanguageTag("tr")) }
    var version by remember { mutableStateOf(0) }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { Button(onClick = onRecord, shape = RoundedCornerShape(14.dp)) { Icon(Icons.Filled.Mic, null); Spacer(Modifier.width(6.dp)); Text("Kaydı başlat") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Kapat") } },
        title = { Text("Ses kayıtları") },
        text = {
            Column {
                Text("Kayıt sürerken yazdıkların kayda bağlanır. Oynatırken o ana kadar yazılanlar koyu, sonrası soluk görünür; el simgesini açıp bir yazıya dokunursan kayıt o ana gider.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                Spacer(Modifier.height(10.dp))
                if (nb.recordings.isEmpty()) Text("Henüz kayıt yok.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                key(version) {
                    LazyColumn(Modifier.height(260.dp)) {
                        items(nb.recordings.reversed()) { r ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { audio.play(r); onDismiss() }) { Icon(Icons.Filled.PlayArrow, "Oynat", tint = MaterialTheme.colorScheme.primary) }
                                Column(Modifier.weight(1f)) {
                                    Text(fmt.format(Date(r.start)), style = MaterialTheme.typography.bodyLarge)
                                    Text(fmtTime(r.durationMs), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                                }
                                IconButton(onClick = { audio.delete(r); version++ }) { Icon(Icons.Filled.Delete, "Sil", tint = MaterialTheme.colorScheme.error) }
                            }
                        }
                    }
                }
            }
        },
    )
}

@Composable
private fun key(v: Int, content: @Composable () -> Unit) = androidx.compose.runtime.key(v) { content() }

enum class ExportKind { AKTAR_PDF, AKTAR_PNG, SAVE_PDF, SAVE_PNG, SHARE_PDF }

@Composable
private fun ExportDialog(onDismiss: () -> Unit, onPick: (ExportKind) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Kapat") } },
        title = { Text("Gönder / Kaydet") },
        text = {
            Column {
                ExportRow("Aktar'a gönder: tüm defter (PDF)", true) { onPick(ExportKind.AKTAR_PDF) }
                ExportRow("Aktar'a gönder: bu sayfa (PNG resim)", true) { onPick(ExportKind.AKTAR_PNG) }
                HorizontalDivider(Modifier.padding(vertical = 6.dp))
                ExportRow("PDF olarak İndirilenler'e kaydet", false) { onPick(ExportKind.SAVE_PDF) }
                ExportRow("Bu sayfayı PNG olarak kaydet", false) { onPick(ExportKind.SAVE_PNG) }
                ExportRow("Başka uygulamayla paylaş (PDF)", false) { onPick(ExportKind.SHARE_PDF) }
            }
        },
    )
}

@Composable
private fun ExportRow(text: String, primary: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).clickable(onClick = onClick).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(if (primary) Icons.Filled.CloudUpload else Icons.Filled.FileCopy, null, tint = if (primary) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(14.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun SettingsDialog(settings: Settings, onDismiss: () -> Unit, onFit: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Tamam") } },
        title = { Text("Ayarlar") },
        text = {
            Column {
                SwitchRow("Parmakla da çiz (kapalıyken parmak sadece kaydırır)", settings.fingerDraws) { settings.fingerDraws = it }
                SwitchRow("Çizip kalemi bekletince şekle çevir", settings.shapeHold) { settings.shapeHold = it }
                SwitchRow("İki parmak dokun = geri al, üç parmak = ileri al", settings.twoFingerUndo) { settings.twoFingerUndo = it }
                Spacer(Modifier.height(8.dp))
                Text("Kalem düğmesi", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                for (a in PenButtonAction.entries) {
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { settings.choosePenButton(a) }, verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(settings.penButton == a, { settings.choosePenButton(a) }); Text(a.label)
                    }
                }
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = onFit) { Text("Sayfayı ekrana sığdır") }
            }
        },
    )
}

@Composable
fun SwitchRow(text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onChange(!checked) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, modifier = Modifier.weight(1f), fontSize = 14.sp)
        Switch(checked, onChange)
    }
}

@Composable
private fun PagesDialog(view: EditorView, nb: Notebook, ui: EditorUiState, onDismiss: () -> Unit) {
    val thumbs = remember { mutableStateMapOf<String, Bitmap>() }
    var styleFor by remember { mutableStateOf(-1) }
    var confirmDelete by remember { mutableStateOf(-1) }
    val version = ui.pagesVersion
    LaunchedEffect(version) {
        for (i in nb.pages.indices) {
            val p = nb.pages.getOrNull(i) ?: continue
            val bmp = withContext(Dispatchers.IO) { view.thumbnail(i, 260) } ?: continue
            thumbs[p.id] = bmp
        }
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize().padding(24.dp), shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, tonalElevation = 6.dp) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Sayfalar (${nb.pages.size})", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f).padding(start = 8.dp))
                    TextButton(onClick = { styleFor = ui.currentPage }) { Icon(Icons.Filled.Palette, null); Spacer(Modifier.width(6.dp)); Text("Kâğıt stili") }
                    FilledTonalButton(onClick = { view.addPageAfter(nb.pages.size - 1) }, shape = RoundedCornerShape(14.dp)) { Icon(Icons.Filled.Add, null); Spacer(Modifier.width(4.dp)); Text("Sona sayfa") }
                    IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, "Kapat") }
                }
                Spacer(Modifier.height(8.dp))
                LazyVerticalGrid(columns = GridCells.Adaptive(170.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    itemsIndexed(nb.pages.toList(), key = { _, p -> p.id + version }) { i, p ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                Modifier.fillMaxWidth().aspectRatio(p.width / p.height).clip(RoundedCornerShape(12.dp)).background(Color(p.paper.argb))
                                    .border(if (i == ui.currentPage) 3.dp else 1.dp, if (i == ui.currentPage) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                                    .clickable { view.scrollToPage(i); onDismiss() },
                            ) {
                                thumbs[p.id]?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize()) }
                            }
                            Text("${i + 1}", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                            Row {
                                SmallIcon(Icons.Filled.ArrowUpward, "Yukarı") { view.movePage(i, i - 1) }
                                SmallIcon(Icons.Filled.ArrowDownward, "Aşağı") { view.movePage(i, i + 1) }
                                SmallIcon(Icons.Filled.Add, "Sonrasına ekle") { view.addPageAfter(i) }
                                SmallIcon(Icons.Filled.FileCopy, "Çoğalt") { view.duplicatePage(i) }
                                SmallIcon(Icons.Filled.Delete, "Sil") { confirmDelete = i }
                            }
                        }
                    }
                }
            }
        }
    }
    if (confirmDelete >= 0) {
        AlertDialog(
            onDismissRequest = { confirmDelete = -1 },
            icon = { Icon(Icons.Filled.Delete, null) },
            confirmButton = { Button(onClick = { view.deletePage(confirmDelete); confirmDelete = -1 }, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error), shape = RoundedCornerShape(14.dp)) { Text("Sil") } },
            dismissButton = { TextButton(onClick = { confirmDelete = -1 }) { Text("Vazgeç") } },
            title = { Text("Sayfa ${confirmDelete + 1} silinsin mi?") },
            text = { Text("Bu geri alınamaz.") },
        )
    }
    if (styleFor >= 0) {
        val p = nb.pages[styleFor.coerceIn(0, nb.pages.size - 1)]
        var t by remember { mutableStateOf(if (p.template == PaperTemplate.PDF) PaperTemplate.BOS else p.template) }
        var c by remember { mutableStateOf(p.paper) }
        var all by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { styleFor = -1 },
            confirmButton = { Button(onClick = { view.setPageStyle(styleFor, t, c, all); styleFor = -1 }, shape = RoundedCornerShape(14.dp)) { Text("Uygula") } },
            dismissButton = { TextButton(onClick = { styleFor = -1 }) { Text("Vazgeç") } },
            title = { Text("Kâğıt stili") },
            text = {
                Column {
                    TemplatePicker(t) { t = it }
                    Spacer(Modifier.height(8.dp))
                    PaperPicker(c) { c = it }
                    Row(Modifier.clickable { all = !all }, verticalAlignment = Alignment.CenterVertically) { Checkbox(all, { all = it }); Text("Tüm sayfalara uygula") }
                }
            },
        )
    }
}

@Composable
private fun SmallIcon(icon: ImageVector, desc: String, onClick: () -> Unit) {
    Box(Modifier.size(30.dp).clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, desc, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
    }
}

@Composable
fun TemplatePicker(selected: PaperTemplate, onPick: (PaperTemplate) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState())) {
        for (t in PaperTemplate.entries.filter { it != PaperTemplate.PDF }) {
            FilterChip(selected == t, { onPick(t) }, { Text(t.label) }, modifier = Modifier.padding(end = 6.dp), shape = RoundedCornerShape(12.dp))
        }
    }
}

@Composable
fun PaperPicker(selected: PaperColor, onPick: (PaperColor) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        for (c in PaperColor.entries) {
            Column(Modifier.padding(end = 10.dp).clickable { onPick(c) }, horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(Color(c.argb)).border(if (selected == c) 3.dp else 1.dp, if (selected == c) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp)))
                Text(c.label, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
            }
        }
    }
}
