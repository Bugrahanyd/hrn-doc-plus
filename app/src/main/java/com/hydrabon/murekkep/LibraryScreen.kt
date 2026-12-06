package com.hydrabon.murekkep

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.automirrored.filled.NoteAdd
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/*
 * Pen+ kütüphanesi (eski Mürekkep kütüphanesi). Görünüş HRN DOC+ ailesinden (HrnTema, Dosyalar ekranı dili);
 * defter/tasarım açma, PDF içe aktarma, klasör, taşıma, çöp ve Aktar mantığı eskisiyle aynı.
 */

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LibraryScreen(settings: Settings, onOpen: (File) -> Unit, onPenTest: () -> Unit, onViewFile: (Uri, String?) -> Unit = { _, _ -> }) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val renk = MaterialTheme.colorScheme
    var refresh by remember { mutableIntStateOf(0) }
    val tick = AppState.resumeTick
    var dir by remember { mutableStateOf(AppState.libraryDir?.takeIf { it.exists() } ?: Library.root) }
    var query by remember { mutableStateOf("") }
    var showNew by remember { mutableStateOf(false) }
    var showNewFolder by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var showNewDesign by remember { mutableStateOf(false) }
    var showLessons by remember { mutableStateOf(false) }
    var showBrand by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<File?>(null) }
    var moveTarget by remember { mutableStateOf<File?>(null) }
    var deleteTarget by remember { mutableStateOf<File?>(null) }
    var busy by remember { mutableStateOf<String?>(null) }
    val snack = remember { SnackbarHostState() }
    fun toast(m: String) { scope.launch { snack.showSnackbar(m, withDismissAction = true) } }
    val searching = query.isNotBlank()

    LaunchedEffect(dir) { AppState.libraryDir = dir }
    LaunchedEffect(tick) {
        // izin yeni verildiyse eski notları görünür klasöre taşı
        withContext(Dispatchers.IO) { Library.migrateIfNeeded(); Library.purgeOldTrash() }
        if (!dir.exists() || !dir.absolutePath.startsWith(Library.root.absolutePath)) dir = Library.root
        refresh++
    }
    androidx.activity.compose.BackHandler(enabled = searching) { query = ""; focus.clearFocus() }
    androidx.activity.compose.BackHandler(enabled = !searching && dir.absolutePath != Library.root.absolutePath) { dir.parentFile?.let { dir = it } }

    val items by produceState<List<File>?>(null, dir, refresh, query) {
        value = withContext(Dispatchers.IO) { if (query.isNotBlank()) Library.searchAll(query) else Library.list(dir) }
    }

    val pdfPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = "PDF içe aktarılıyor…"
        scope.launch {
            val res = runCatching {
                withContext(Dispatchers.IO) {
                    val name = displayNameOf(ctx, uri)?.removeSuffix(".pdf")?.removeSuffix(".PDF") ?: "PDF"
                    ctx.contentResolver.openInputStream(uri)!!.use { Library.importPdf(dir, name, it) }
                }
            }
            busy = null
            res.onSuccess { onOpen(it) }.onFailure { toast("PDF açılamadı: ${it.message}") }
        }
    }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) onViewFile(uri, displayNameOf(ctx, uri))
    }

    Scaffold(
        containerColor = renk.background,
        snackbarHost = { SnackbarHost(snack) },
        floatingActionButton = {
            AnimatedVisibility(!searching, enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut()) {
                ExtendedFloatingActionButton(
                    onClick = { showNew = true }, shape = RoundedCornerShape(18.dp),
                    containerColor = renk.primary, contentColor = renk.onPrimary,
                    icon = { Icon(Icons.AutoMirrored.Filled.NoteAdd, null) }, text = { Text("Yeni defter") },
                )
            }
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            // ---- üst çubuk: ☰, arama, menü (Dosyalar ekranıyla aynı dil) ----
            Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 10.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                KabukMenuDugmesi()
                Spacer(Modifier.width(4.dp))
                AramaKutusu(query, "Pen+'ta ara (defter, tasarım)", Modifier.weight(1f)) { query = it }
                Spacer(Modifier.width(4.dp))
                Box {
                    IconButton(onClick = { showMenu = true }) { Icon(Icons.Filled.MoreVert, "Seçenekler") }
                    DropdownMenu(showMenu, { showMenu = false }, shape = RoundedCornerShape(16.dp)) {
                        DropdownMenuItem(text = { Text("Marka kiti (renkler, yazı tipleri, logolar)") }, leadingIcon = { Icon(Icons.Filled.Verified, null) }, onClick = { showMenu = false; showBrand = true })
                        DropdownMenuItem(text = { Text("Çöp kutusu") }, leadingIcon = { Icon(Icons.Filled.DeleteOutline, null) }, onClick = { showMenu = false; Kabuk.copaGit(pen = true) })
                        DropdownMenuItem(text = { Text("Kalem testi (düğmeler, basınç, eğim)") }, leadingIcon = { Icon(Icons.Filled.Edit, null) }, onClick = { showMenu = false; onPenTest() })
                        HorizontalDivider(Modifier.padding(vertical = 4.dp))
                        Text(
                            "Notların yeri: " + Library.root.absolutePath.replace("/storage/emulated/0/", ""),
                            style = MaterialTheme.typography.bodySmall, color = renk.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).widthIn(max = 320.dp),
                        )
                    }
                }
            }

            // ---- başlık + konum ----
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Pen+", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(12.dp))
                if (searching) Text("Tüm klasörlerde arama", style = MaterialTheme.typography.labelLarge, color = renk.onSurfaceVariant)
                else Breadcrumb(dir) { dir = it }
            }

            // ---- hızlı işler ----
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                HizliIs(Icons.Filled.FileOpen, "Dosya aç") { filePicker.launch(arrayOf("*/*")) }
                HizliIs(Icons.Filled.PictureAsPdf, "PDF aç") { pdfPicker.launch(arrayOf("application/pdf")) }
                HizliIs(Icons.Filled.CreateNewFolder, "Klasör") { showNewFolder = true }
                HizliIs(Icons.Filled.AutoAwesome, "Creativity+ tasarımı", vurgu = true) { showNewDesign = true }
                HizliIs(Icons.Filled.School, "Creativity+ dersleri") { showLessons = true }
            }

            if (!Library.hasPublicAccess()) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).clip(RoundedCornerShape(22.dp)).background(renk.secondaryContainer).padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.LockOpen, null, tint = renk.onSecondaryContainer)
                    Spacer(Modifier.width(14.dp))
                    Text(
                        "Pen+ notların Belgeler/Mürekkep klasöründe dursun: dosya yöneticisinden görürsün, uygulama silinse bile kaybolmaz. Bunun için 'Tüm dosyalara erişim' izni gerekiyor.",
                        color = renk.onSecondaryContainer, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(12.dp))
                    Button(onClick = {
                        val i = Intent(AndroidSettings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + ctx.packageName))
                        runCatching { ctx.startActivity(i) }.onFailure { ctx.startActivity(Intent(AndroidSettings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) }
                    }, shape = RoundedCornerShape(14.dp)) { Text("İzin ver") }
                }
            }

            val list = items
            when {
                list == null -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.TopCenter) { CircularProgressIndicator() }
                list.isEmpty() -> BosBilgi(
                    if (searching) Icons.Filled.SearchOff else Icons.Filled.FolderOpen,
                    if (searching) "\"$query\" bulunamadı" else "Burası boş",
                    if (searching) null else "'Yeni defter' ile başla, bir PDF aç ya da Creativity+ dersinden birini seç.",
                )
                else -> LazyVerticalGrid(
                    columns = GridCells.Adaptive(170.dp),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(list, key = { it.absolutePath + refresh }) { f ->
                        var menu by remember { mutableStateOf(false) }
                        Box(Modifier.animateItem()) {
                            BelgeKarti(
                                f,
                                onClick = { if (Library.isDoc(f)) onOpen(f) else { dir = f; query = ""; focus.clearFocus() } },
                                onMenu = { menu = true },
                            )
                            DropdownMenu(menu, { menu = false }, shape = RoundedCornerShape(16.dp)) {
                                DropdownMenuItem(text = { Text("Yeniden adlandır") }, leadingIcon = { Icon(Icons.Filled.DriveFileRenameOutline, null) }, onClick = { menu = false; renameTarget = f })
                                DropdownMenuItem(text = { Text("Taşı") }, leadingIcon = { Icon(Icons.AutoMirrored.Filled.DriveFileMove, null) }, onClick = { menu = false; moveTarget = f })
                                if (Library.isNotebook(f)) DropdownMenuItem(text = { Text("Aktar'a gönder (PDF)") }, leadingIcon = { Icon(Icons.Filled.CloudUpload, null) }, onClick = {
                                    menu = false
                                    busy = "PDF hazırlanıyor…"
                                    scope.launch {
                                        val res = runCatching {
                                            withContext(Dispatchers.IO) {
                                                val nb = Notebook.open(f)
                                                val out = File(Exporter.shareDir(ctx), Exporter.fileName(nb.title, "pdf"))
                                                Exporter.writePdf(nb, out); out
                                            }
                                        }
                                        busy = null
                                        res.onSuccess { if (!Exporter.sendToAktar(ctx, it, "application/pdf")) toast("Aktar bulunamadı, listeden seç") }
                                            .onFailure { toast("Olmadı: ${it.message}") }
                                    }
                                })
                                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                                DropdownMenuItem(text = { Text("Çöpe at", color = renk.error) }, leadingIcon = { Icon(Icons.Filled.DeleteOutline, null, tint = renk.error) }, onClick = { menu = false; deleteTarget = f })
                            }
                        }
                    }
                }
            }
        }
    }

    busy?.let { MesgulKarti(it) }

    if (showNew) NewNotebookDialog(onDismiss = { showNew = false }) { name, t, c, land ->
        showNew = false
        val d = Library.createNotebook(dir, name, t, c, land)
        onOpen(d)
    }
    if (showNewDesign) NewDesignDialog(onDismiss = { showNewDesign = false }) { p, name ->
        showNewDesign = false
        runCatching { DesignDoc.create(dir, name, p) }.onSuccess { onOpen(it) }.onFailure { toast("Oluşturulamadı: ${it.message}") }
    }
    if (showLessons) LessonsDialog(onDismiss = { showLessons = false }) { l ->
        showLessons = false
        val p = Presets.byId(l.presetId) ?: Presets.all[0]
        runCatching { DesignDoc.create(dir, "Ders - ${l.title}", p, l.id) }.onSuccess { onOpen(it) }.onFailure { toast("Oluşturulamadı: ${it.message}") }
    }
    if (showBrand) BrandDialog(null, null, onDismiss = { showBrand = false })
    if (showNewFolder) NameDialog("Yeni klasör", "", onDismiss = { showNewFolder = false }) { name ->
        showNewFolder = false; Library.createFolder(dir, name); refresh++
    }
    renameTarget?.let { f ->
        NameDialog("Yeniden adlandır", Library.displayName(f), onDismiss = { renameTarget = null }) { name ->
            renameTarget = null; Library.rename(f, name); refresh++
        }
    }
    deleteTarget?.let { f ->
        CopeAtDiyalogu(f, onDismiss = { deleteTarget = null }) {
            deleteTarget = null
            if (!Library.trash(f)) toast("Çöpe atılamadı.")
            refresh++
        }
    }
    moveTarget?.let { f ->
        val folders = remember(f) { Library.allFolders().filter { it != f.parentFile && !it.absolutePath.startsWith(f.absolutePath) } }
        AlertDialog(
            onDismissRequest = { moveTarget = null },
            icon = { Icon(Icons.AutoMirrored.Filled.DriveFileMove, null) },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { moveTarget = null }) { Text("Vazgeç") } },
            title = { Text("Nereye taşınsın?") },
            text = {
                LazyColumn(Modifier.height(320.dp)) {
                    items(folders) { d ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { Library.move(f, d); moveTarget = null; refresh++ }.padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(36.dp).clip(RoundedCornerShape(11.dp)).background(HrnPalet.Klasor.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.Folder, null, tint = HrnPalet.Klasor, modifier = Modifier.size(20.dp))
                            }
                            Spacer(Modifier.width(12.dp))
                            Text(if (d == Library.root) "Ana klasör" else d.absolutePath.removePrefix(Library.root.absolutePath + "/"), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            },
        )
    }
}

// =====================================================================
// Pen+ ve Creativity+ ortak parçaları
// =====================================================================

/** Dosyalar ekranındaki hap biçimli arama kutusu. */
@Composable
fun AramaKutusu(deger: String, ipucu: String, modifier: Modifier = Modifier, onDegis: (String) -> Unit) {
    val renk = MaterialTheme.colorScheme
    val focus = LocalFocusManager.current
    Row(
        modifier.height(50.dp).clip(RoundedCornerShape(25.dp)).background(renk.surfaceContainerHigh).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.Search, null, tint = renk.onSurfaceVariant)
        Spacer(Modifier.width(12.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (deger.isEmpty()) Text(ipucu, color = renk.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicTextField(
                value = deger, onValueChange = onDegis, singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = renk.onSurface),
                cursorBrush = SolidColor(renk.primary),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        AnimatedVisibility(deger.isNotEmpty()) {
            IconButton(onClick = { onDegis(""); focus.clearFocus() }, modifier = Modifier.size(36.dp)) { Icon(Icons.Filled.Close, "Temizle", tint = renk.onSurfaceVariant) }
        }
    }
}

@Composable
private fun HizliIs(ikon: ImageVector, yazi: String, vurgu: Boolean = false, onClick: () -> Unit) {
    val renk = MaterialTheme.colorScheme
    Row(
        Modifier.clip(RoundedCornerShape(16.dp))
            .background(if (vurgu) renk.primaryContainer else renk.surfaceContainerHigh)
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(ikon, null, tint = if (vurgu) renk.onPrimaryContainer else renk.primary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(yazi, style = MaterialTheme.typography.labelLarge, color = if (vurgu) renk.onPrimaryContainer else renk.onSurface)
    }
}

/** Defter, tasarım ya da klasör kartı (kapak + ad + tarih + ⋮). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BelgeKarti(f: File, onClick: () -> Unit, onMenu: () -> Unit) {
    val renk = MaterialTheme.colorScheme
    // tür ve tarih bir kez, arka planda (eskiden her çizimde ana iş parçacığında dosya sistemine soruluyordu)
    val tur = remember(f) { if (f.name.endsWith(DESIGN_EXT)) 1 else if (f.name.endsWith(NOTEBOOK_EXT)) 2 else 0 }
    val tarih by produceState<Long?>(null, f) { value = withContext(Dispatchers.IO) { if (tur != 0) Library.lastModified(f) else 0L } }
    Column(
        Modifier.clip(RoundedCornerShape(20.dp)).background(renk.surfaceContainer)
            .combinedClickable(onClick = onClick, onLongClick = onMenu).padding(8.dp)
    ) {
        if (tur == 1) DesignCover(f) else if (tur == 2) NotebookCover(f) else FolderCover()
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(start = 4.dp)) {
                Text(Library.displayName(f), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    if (tur != 0) (if (tur == 1) "Creativity+ · " else "") + (tarih?.let { dateText(it) } ?: "") else "Klasör",
                    style = MaterialTheme.typography.bodySmall, color = renk.onSurfaceVariant, maxLines = 1,
                )
            }
            Box(Modifier.size(32.dp).clip(RoundedCornerShape(10.dp)).clickable(onClick = onMenu), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.MoreVert, "Seçenekler", tint = renk.onSurfaceVariant, modifier = Modifier.size(20.dp))
            }
        }
    }
}

/** Boş liste görünümü (Dosyalar'daki BosDurum gibi). */
@Composable
fun BosBilgi(ikon: ImageVector, baslik: String, alt: String?) {
    val renk = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 64.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(88.dp).clip(CircleShape).background(renk.surfaceContainerHigh), contentAlignment = Alignment.Center) {
            Icon(ikon, null, tint = renk.onSurfaceVariant, modifier = Modifier.size(40.dp))
        }
        Spacer(Modifier.height(14.dp))
        Text(baslik, color = renk.onSurface, style = MaterialTheme.typography.titleMedium)
        if (alt != null) Text(alt, color = renk.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp).widthIn(max = 460.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

/** Uzun işlerde ekranı kaplayan bekleme kartı. */
@Composable
fun MesgulKarti(yazi: String) {
    Box(Modifier.fillMaxSize().background(Color(0x99000000)).clickable(enabled = true, onClick = {}), contentAlignment = Alignment.Center) {
        Row(
            Modifier.widthIn(max = 420.dp).clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
            Spacer(Modifier.width(16.dp))
            Text(yazi, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

/** Pen+ çöpüne atma onayı (defter, tasarım, klasör). */
@Composable
fun CopeAtDiyalogu(f: File, onDismiss: () -> Unit, onOnay: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.DeleteOutline, null) },
        confirmButton = { Button(onClick = onOnay, shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError)) { Text("Çöpe at") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } },
        title = { Text("\"${Library.displayName(f)}\" çöpe atılsın mı?") },
        text = { Text("Çöp kutusunda (Pen+ sekmesi) 30 gün durur, oradan geri alabilirsin.") },
    )
}

@Composable
private fun Breadcrumb(dir: File, onGo: (File) -> Unit) {
    val root = Library.root
    val chain = remember(dir) {
        val list = ArrayList<File>()
        var d: File? = dir
        while (d != null && d.absolutePath.startsWith(root.absolutePath)) { list.add(0, d); if (d == root) break; d = d.parentFile }
        list
    }
    val renk = MaterialTheme.colorScheme
    val durum = rememberLazyListState()
    LaunchedEffect(chain.size) { if (chain.isNotEmpty()) durum.animateScrollToItem(chain.lastIndex) }
    LazyRow(state = durum, verticalAlignment = Alignment.CenterVertically) {
        itemsIndexed(chain, key = { _, d -> d.absolutePath }) { i, d ->
            val son = i == chain.lastIndex
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (i > 0) Icon(Icons.Filled.ChevronRight, null, tint = renk.onSurfaceVariant, modifier = Modifier.size(18.dp))
                Text(
                    if (d == root) "Tümü" else d.name,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (son) renk.onSecondaryContainer else renk.primary,
                    fontWeight = if (son) FontWeight.SemiBold else FontWeight.Medium,
                    modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(if (son) renk.secondaryContainer else Color.Transparent)
                        .clickable { onGo(d) }.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }
    }
}

/**
 * Defter/tasarım kapakları (kapak.png): ortak bellek önbelleği, kart genişliğine örneklenerek çözülür.
 * Eskiden her kart her çizimde tam boy PNG çözüyor, dosya tarihine ana iş parçacığında bakıyordu.
 */
object Kapaklar {
    private class Kayit(val damga: Long, val resim: ImageBitmap?)
    private val bellek = object : android.util.LruCache<String, Kayit>(24 * 1024) {
        override fun sizeOf(key: String, value: Kayit) = ((value.resim?.let { it.width * it.height * 4 } ?: 0) / 1024).coerceAtLeast(1)
    }

    /** Son bilinen (tarihi denetlenmemiş) kapak: kart ilk çizimde boş kalmasın. */
    fun hazir(f: File): ImageBitmap? = bellek.get(f.absolutePath)?.resim

    /** Arka planda çağrılmalı. Kapak değiştiyse yeniden çözer. */
    fun al(f: File, enPx: Int = 480): ImageBitmap? {
        val cover = File(f, "kapak.png")
        val damga = if (cover.exists()) cover.lastModified() else 0L
        bellek.get(f.absolutePath)?.let { if (it.damga == damga) return it.resim }
        val resim = if (damga == 0L) null else runCatching {
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(cover.absolutePath, o)
            var ornek = 1
            while (o.outWidth / (ornek * 2) >= enPx) ornek *= 2
            BitmapFactory.decodeFile(cover.absolutePath, BitmapFactory.Options().apply { inSampleSize = ornek })?.asImageBitmap()
        }.getOrNull()
        bellek.put(f.absolutePath, Kayit(damga, resim))
        return resim
    }
}

@Composable
private fun NotebookCover(f: File) {
    val img by produceState(Kapaklar.hazir(f), f) { value = withContext(Dispatchers.IO) { Kapaklar.al(f) } }
    // kapak kâğıdın kendisi: rengi defter sayfasıyla aynı kalır
    Box(
        Modifier.fillMaxWidth().aspectRatio(0.72f).clip(RoundedCornerShape(14.dp)).background(Color(0xFFF7F4EC))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp)),
        contentAlignment = Alignment.Center,
    ) {
        img?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            ?: Text(Library.displayName(f).take(1).uppercase(), color = Color(0xFF9AA3AF), fontSize = 40.sp)
    }
}

/** Tasarım kapağı (Pen+ ve Creativity+ listeleri). */
@Composable
fun DesignCover(f: File, aspect: Float = 0.72f) {
    val img by produceState(Kapaklar.hazir(f), f) { value = withContext(Dispatchers.IO) { Kapaklar.al(f) } }
    val renk = MaterialTheme.colorScheme
    Box(Modifier.fillMaxWidth().aspectRatio(aspect).clip(RoundedCornerShape(14.dp)).background(renk.surfaceContainerHighest), contentAlignment = Alignment.Center) {
        img?.let { Image(it, null, Modifier.fillMaxSize().padding(8.dp), contentScale = ContentScale.Fit) }
            ?: Icon(Icons.Filled.AutoAwesome, null, tint = renk.primary, modifier = Modifier.size(44.dp))
        Row(
            Modifier.align(Alignment.TopStart).padding(6.dp).clip(RoundedCornerShape(8.dp)).background(Brush.linearGradient(HrnPalet.BaslikDegrade)).padding(horizontal = 7.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.AutoAwesome, null, tint = Color.White, modifier = Modifier.size(11.dp))
            Spacer(Modifier.width(3.dp))
            Text("Creativity+", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun FolderCover() {
    Box(Modifier.fillMaxWidth().aspectRatio(0.72f).clip(RoundedCornerShape(14.dp)).background(HrnPalet.Klasor.copy(alpha = 0.10f)), contentAlignment = Alignment.Center) {
        Box(Modifier.size(84.dp).clip(RoundedCornerShape(24.dp)).background(HrnPalet.Klasor.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Folder, null, tint = HrnPalet.Klasor, modifier = Modifier.size(48.dp))
        }
    }
}

fun dateText(ms: Long): String = SimpleDateFormat("d MMM yyyy HH:mm", Locale.forLanguageTag("tr")).format(Date(ms))

fun displayNameOf(ctx: android.content.Context, uri: Uri): String? = runCatching {
    ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) c.getString(0) else null
    }
}.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/')

@Composable
fun NameDialog(title: String, initial: String, onDismiss: () -> Unit, onOk: (String) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { Button(onClick = { if (name.isNotBlank()) onOk(name) }, enabled = name.isNotBlank(), shape = RoundedCornerShape(14.dp)) { Text("Tamam") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } },
        title = { Text(title) },
        text = { OutlinedTextField(name, { name = it }, singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) },
    )
}

@Composable
private fun NewNotebookDialog(onDismiss: () -> Unit, onCreate: (String, PaperTemplate, PaperColor, Boolean) -> Unit) {
    val defName = remember { "Not " + SimpleDateFormat("d MMM HH.mm", Locale.forLanguageTag("tr")).format(Date()) }
    var name by remember { mutableStateOf(defName) }
    var t by remember { mutableStateOf(PaperTemplate.CIZGILI) }
    var c by remember { mutableStateOf(PaperColor.BEYAZ) }
    var land by remember { mutableStateOf(false) }
    val renk = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.AutoMirrored.Filled.NoteAdd, null) },
        confirmButton = { Button(onClick = { onCreate(name, t, c, land) }, shape = RoundedCornerShape(14.dp)) { Text("Oluştur") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } },
        title = { Text("Yeni defter") },
        text = {
            Column {
                OutlinedTextField(name, { name = it }, singleLine = true, label = { Text("Ad") }, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(14.dp))
                Text("Sayfa", color = renk.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                TemplatePicker(t) { t = it }
                Spacer(Modifier.height(10.dp))
                Text("Kâğıt rengi", color = renk.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.height(4.dp))
                PaperPicker(c) { c = it }
                Spacer(Modifier.height(10.dp))
                Row {
                    FilterChip(!land, { land = false }, { Text("Dikey A4") }, shape = RoundedCornerShape(12.dp))
                    Spacer(Modifier.width(8.dp))
                    FilterChip(land, { land = true }, { Text("Yatay A4") }, shape = RoundedCornerShape(12.dp))
                }
            }
        },
    )
}
