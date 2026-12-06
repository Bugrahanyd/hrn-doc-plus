package com.hydrabon.murekkep

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color as AColor
import android.graphics.Paint
import android.graphics.Path
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.foundation.layout.Row
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

sealed class Screen {
    data object Library : Screen()
    data class Editor(val dir: File) : Screen()
    data class Design(val dir: File) : Screen()
    data object PenTest : Screen()
    data class Viewer(val uri: Uri, val name: String?, val back: Screen) : Screen()
    /** Dosyalar'dan açılan resim: tam ekran, aynı klasördeki resimler arasında kaydırılır. */
    data class Resim(val file: File, val back: Screen) : Screen()
    /** Pixel+ editörü (piksel/PikselEditor.kt): .hrnpix dosyası. */
    data class Piksel(val file: File) : Screen()
}

object AppState {
    var screen by mutableStateOf<Screen>(Screen.Library)
    var libraryDir: File? = null
    var resumeTick by mutableIntStateOf(0)
    var pendingPdf by mutableStateOf<Uri?>(null)
    var penTestLog by mutableStateOf("")
    var error by mutableStateOf<String?>(null)
    /** Görüntüleyici siyah zeminli tam ekran içerik gösteriyor (video, resim): durum çubuğu da siyah olsun. */
    var blackViewer by mutableStateOf(false)
}

class MainActivity : ComponentActivity() {
    private lateinit var settings: Settings

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Library.appContext = applicationContext
        // WebView.enableSlowWholeDocumentDraw() artık ilk WebView açılırken çağrılıyor (Goruntuleyici.kt, webHazirla):
        // burada çağrılınca her açılışta Chromium yükleniyordu.
        settings = Settings(this)
        handleIntent(intent)
        // Temizleyici'nin haftalık arka plan taraması (yalnız sayar, bildirim atar); açılışı bekletmesin
        window.decorView.post { Thread { com.hydrabon.murekkep.temizlik.TaramaPlani.uygula(applicationContext, guncelle = false) }.start() }
        // Güncelleme denetimi (anahtar yoksa hiçbir şey yapmaz; en fazla 6 saatte bir, arka planda, hata olursa sessiz)
        com.hydrabon.murekkep.guncelleme.Guncelleme.acilista(this)
        setContent {
            HrnTema {
                Box(Modifier.fillMaxSize().background(kabukZemini()).windowInsetsPadding(WindowInsets.safeDrawing)) {
                    AnaKabuk(settings) { App(settings) } // HRN DOC+: sol panel + Dosyalar (AnaKabuk.kt)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(i: Intent?) {
        i ?: return
        if (i.action == com.hydrabon.murekkep.guncelleme.Guncelleme.ACTION_KURULUM) {
            com.hydrabon.murekkep.guncelleme.Guncelleme.kurulumSonucu(this, i)
            return
        }
        if (i.action == com.hydrabon.murekkep.temizlik.Temizleyici.ACTION_AC) {
            // Temizleyici bildirimi: kabukta Temizleyici bölümü açılır (defter/tasarım açıksa kapanınca orada olur)
            Kabuk.bolum = KabukBolum.TEMIZLEYICI
            if (AppState.screen is Screen.Viewer || AppState.screen is Screen.Resim) AppState.screen = Screen.Library
            return
        }
        val uri: Uri? = when (i.action) {
            Intent.ACTION_VIEW -> i.data
            Intent.ACTION_SEND -> if (Build.VERSION.SDK_INT >= 33) i.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java) else @Suppress("DEPRECATION") i.getParcelableExtra(Intent.EXTRA_STREAM)
            else -> null
        }
        if (uri == null) return
        val type = i.type ?: runCatching { contentResolver.getType(uri) }.getOrNull()
        val name = displayNameOf(this, uri)
        // PDF eskisi gibi doğrudan deftere; diğer her şey görüntüleyicide
        if (type == "application/pdf" || name?.endsWith(".pdf", true) == true) AppState.pendingPdf = uri
        else AppState.screen = Screen.Viewer(uri, name, Screen.Library)
    }

    override fun onPause() {
        super.onPause()
        runCatching { Session.editor?.flush() }
        runCatching { Session.design?.flush() }
    }

    override fun onResume() {
        super.onResume()
        AppState.resumeTick++
        com.hydrabon.murekkep.guncelleme.Guncelleme.dondu(this)
    }

    /** Kalem düğmesi tuş olarak gelirse: silgi ile önceki araç arasında geçiş. */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val code = event.keyCode
        PresenterView.active?.let { if (event.action == KeyEvent.ACTION_DOWN && it.handleKey(code)) return true }
        if (code in 308..311) { // KEYCODE_STYLUS_BUTTON_PRIMARY/SECONDARY/TERTIARY/TAIL
            if (AppState.screen is Screen.PenTest) {
                AppState.penTestLog = "Tuş: ${KeyEvent.keyCodeToString(code)} ${if (event.action == KeyEvent.ACTION_DOWN) "basıldı" else "bırakıldı"}"
                return true
            }
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0 && AppState.screen is Screen.Editor) {
                if (settings.tool != Tool.SILGI) { Session.previousTool = settings.tool; settings.tool = Tool.SILGI }
                else settings.tool = Session.previousTool
            }
            return true
        }
        if (AppState.screen is Screen.PenTest && event.action == KeyEvent.ACTION_DOWN) {
            AppState.penTestLog = "Tuş: ${KeyEvent.keyCodeToString(code)}"
        }
        if (AppState.screen is Screen.Design && event.action == KeyEvent.ACTION_DOWN && event.isCtrlPressed) {
            val d = Session.design
            when (code) {
                KeyEvent.KEYCODE_Z -> { if (event.isShiftPressed) d?.redo() else d?.undo(); return true }
                KeyEvent.KEYCODE_Y -> { d?.redo(); return true }
                KeyEvent.KEYCODE_D -> { d?.duplicateSelection(); return true }
                KeyEvent.KEYCODE_A -> { d?.selectAll(); return true }
            }
        }
        if (AppState.screen is Screen.Design && event.action == KeyEvent.ACTION_DOWN && (code == KeyEvent.KEYCODE_DEL || code == KeyEvent.KEYCODE_FORWARD_DEL)) {
            Session.design?.deleteSelection(); return true
        }
        if (AppState.screen is Screen.Editor && event.action == KeyEvent.ACTION_DOWN && event.isCtrlPressed) {
            when (code) {
                KeyEvent.KEYCODE_Z -> { if (event.isShiftPressed) Session.editor?.redo() else Session.editor?.undo(); return true }
                KeyEvent.KEYCODE_Y -> { Session.editor?.redo(); return true }
            }
        }
        return super.dispatchKeyEvent(event)
    }
}

@Composable
private fun App(settings: Settings) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(AppState.pendingPdf) {
        val uri = AppState.pendingPdf ?: return@LaunchedEffect
        AppState.pendingPdf = null
        val dir = runCatching {
            withContext(Dispatchers.IO) {
                val name = displayNameOf(ctx, uri)?.removeSuffix(".pdf")?.removeSuffix(".PDF") ?: "PDF"
                ctx.contentResolver.openInputStream(uri)!!.use { Library.importPdf(Library.root, name, it) }
            }
        }.getOrNull()
        if (dir != null) AppState.screen = Screen.Editor(dir) else AppState.error = "PDF içe aktarılamadı: dosya okunamadı."
    }
    AppState.error?.let { msg ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { AppState.error = null },
            confirmButton = { androidx.compose.material3.TextButton(onClick = { AppState.error = null }) { Text("Tamam") } },
            text = { Text(msg) },
        )
    }
    when (val s = AppState.screen) {
        is Screen.Library -> LibraryScreen(settings, onOpen = { AppState.screen = if (Library.isDesign(it)) Screen.Design(it) else Screen.Editor(it) }, onPenTest = { AppState.screen = Screen.PenTest }, onViewFile = { u, n -> AppState.screen = Screen.Viewer(u, n, Screen.Library) })
        is Screen.Editor -> androidx.compose.runtime.key(s.dir.absolutePath) {
            val nb = androidx.compose.runtime.remember { runCatching { Notebook.open(s.dir) }.getOrNull() }
            if (nb != null) EditorScreen(nb, settings, onClose = { AppState.screen = Screen.Library })
            else LaunchedEffect(Unit) {
                AppState.error = "\"${Library.displayName(s.dir)}\" açılamadı: defter dosyası eksik ya da bozuk. Klasörü dosya yöneticisinden kontrol edebilir ya da çöpe atabilirsin."
                AppState.screen = Screen.Library
            }
        }
        is Screen.Design -> androidx.compose.runtime.key(s.dir.absolutePath) {
            val doc = androidx.compose.runtime.remember { runCatching { DesignDoc.open(s.dir) }.getOrNull() }
            // Creativity+ tasarım editörü hep koyu (tuval araçları koyu zemine göre çizildi); kapanınca son bölüme dönülür
            if (doc != null) { bindDesignSettings(settings); KoyuTema { DesignScreen(doc, settings, onClose = { AppState.screen = Screen.Library }) } }
            else LaunchedEffect(Unit) {
                AppState.error = "\"${Library.displayName(s.dir)}\" açılamadı: tasarım dosyası eksik ya da bozuk."
                AppState.screen = Screen.Library
            }
        }
        is Screen.PenTest -> KoyuTema { PenTestScreen(onClose = { AppState.screen = Screen.Library }) }
        is Screen.Viewer -> androidx.compose.runtime.key(s.uri) { ViewerScreen(s.uri, s.name, onBack = { AppState.screen = s.back }) }
        is Screen.Resim -> androidx.compose.runtime.key(s.file.absolutePath) { com.hydrabon.murekkep.dosyalar.ResimEkrani(s.file, onBack = { AppState.screen = s.back }) }
        is Screen.Piksel -> androidx.compose.runtime.key(s.file.absolutePath) { com.hydrabon.murekkep.piksel.PikselEditorEkrani(s.file, onKapat = { AppState.screen = Screen.Library }) }
    }
}

@Composable
private fun PenTestScreen(onClose: () -> Unit) {
    BackHandler { onClose() }
    Column(Modifier.fillMaxSize()) {
        Surface(color = Bar) {
            Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri") }
                Text("Kalem testi: ekrana yaz, düğmelere bas, kalemi ekranın biraz üstünde gezdir", color = Color.White, fontSize = 15.sp)
            }
        }
        Text(AppState.penTestLog, color = Accent, modifier = Modifier.padding(12.dp))
        AndroidView(factory = { PenTestView(it) }, modifier = Modifier.fillMaxSize())
    }
}

/** Kalemin uygulamaya ne gönderdiğini gösterir: araç türü, basınç, eğim, düğmeler, hover, örnekleme hızı. */
@SuppressLint("ViewConstructor")
private class PenTestView(ctx: Context) : View(ctx) {
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AColor.WHITE; textSize = 15 * resources.displayMetrics.density }
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AColor.rgb(110, 168, 255); style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val path = Path()
    private var lines = listOf("Bekleniyor…")
    private var count = 0
    private var windowStart = 0L
    private var rate = 0
    private var hover = false
    private var hx = 0f
    private var hy = 0f

    init { setBackgroundColor(AColor.rgb(28, 30, 34)) }

    private fun describe(e: MotionEvent, kind: String): List<String> {
        val tool = when (e.getToolType(0)) {
            MotionEvent.TOOL_TYPE_STYLUS -> "KALEM"; MotionEvent.TOOL_TYPE_ERASER -> "SİLGİ UCU"
            MotionEvent.TOOL_TYPE_FINGER -> "PARMAK"; MotionEvent.TOOL_TYPE_MOUSE -> "FARE"; else -> "bilinmiyor"
        }
        val b = e.buttonState
        val buttons = buildList {
            if (b and MotionEvent.BUTTON_STYLUS_PRIMARY != 0) add("KALEM-1")
            if (b and MotionEvent.BUTTON_STYLUS_SECONDARY != 0) add("KALEM-2")
            if (b and MotionEvent.BUTTON_PRIMARY != 0) add("BİRİNCİL")
            if (b and MotionEvent.BUTTON_SECONDARY != 0) add("İKİNCİL")
            if (b and MotionEvent.BUTTON_TERTIARY != 0) add("ÜÇÜNCÜL")
        }.ifEmpty { listOf("yok") }.joinToString()
        return listOf(
            "Olay: $kind   Araç: $tool   Parmak/uç sayısı: ${e.pointerCount}",
            "Basınç: %.3f   Eğim: %.1f°   Yön: %.1f°   Uzaklık: %.2f".format(
                e.getPressure(0), Math.toDegrees(e.getAxisValue(MotionEvent.AXIS_TILT).toDouble()),
                Math.toDegrees(e.getOrientation(0).toDouble()), e.getAxisValue(MotionEvent.AXIS_DISTANCE),
            ),
            "Düğmeler: $buttons (ham: $b)",
            "Örnekleme: ~$rate Hz   Bu olaydaki ara nokta: ${e.historySize}",
        )
    }

    private fun countRate(e: MotionEvent) {
        val now = e.eventTime
        count += 1 + e.historySize
        if (now - windowStart >= 1000) { rate = count; count = 0; windowStart = now }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        countRate(e)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { path.reset(); path.moveTo(e.x, e.y) }
            MotionEvent.ACTION_MOVE -> { for (h in 0 until e.historySize) path.lineTo(e.getHistoricalX(h), e.getHistoricalY(h)); path.lineTo(e.x, e.y) }
        }
        ink.strokeWidth = 2f + 10f * e.pressure
        lines = describe(e, MotionEvent.actionToString(e.actionMasked).removePrefix("ACTION_"))
        invalidate()
        return true
    }

    override fun onHoverEvent(e: MotionEvent): Boolean {
        countRate(e)
        hover = e.actionMasked != MotionEvent.ACTION_HOVER_EXIT
        hx = e.x; hy = e.y
        lines = describe(e, "HOVER " + MotionEvent.actionToString(e.actionMasked).removePrefix("ACTION_HOVER_"))
        invalidate()
        return true
    }

    override fun onDraw(c: Canvas) {
        c.drawPath(path, ink)
        if (hover) c.drawCircle(hx, hy, 12f, ink)
        var y = 40f
        for (l in lines) { c.drawText(l, 24f, y, text); y += text.textSize * 1.6f }
    }
}
