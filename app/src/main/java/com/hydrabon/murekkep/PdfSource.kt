package com.hydrabon.murekkep

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.util.LruCache
import java.io.File
import java.util.concurrent.Executors

/** PDF sayfalarını arka planda bitmap'e çizer, son kullanılanları bellekte tutar. */
class PdfSource(file: File) {
    private val fd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    private val renderer = PdfRenderer(fd)
    private val lock = Any()
    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private val pending = HashSet<String>()
    @Volatile private var closed = false

    private val cache = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 5).toInt()) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    val pageCount: Int get() = synchronized(lock) { renderer.pageCount }

    private fun bucket(widthPx: Int): Int {
        var b = 512
        while (b < widthPx && b < 3072) b = (b * 1.5f).toInt()
        return b.coerceAtMost(3072)
    }

    /** Hazırsa istenen çözünürlüğe en yakın bitmap'i verir; değilse çizimi başlatır, varsa düşük çözünürlüğü döner. */
    fun get(index: Int, widthPx: Int, onReady: () -> Unit): Bitmap? {
        val b = bucket(widthPx)
        val key = "$index:$b"
        cache.get(key)?.let { return it }
        request(index, b, onReady)
        // geçici: daha düşük çözünürlüklü olanlardan biri
        var lower = 512
        var best: Bitmap? = null
        while (lower < b) { cache.get("$index:$lower")?.let { best = it }; lower = (lower * 1.5f).toInt() }
        if (best == null) request(index, 512, onReady)
        return best
    }

    private fun request(index: Int, w: Int, onReady: () -> Unit) {
        val key = "$index:$w"
        synchronized(pending) { if (!pending.add(key)) return }
        worker.execute {
            try {
                if (!closed) {
                    val bmp = renderPage(index, w)
                    if (bmp != null) {
                        cache.put(key, bmp)
                        main.post(onReady)
                    }
                }
            } finally {
                synchronized(pending) { pending.remove(key) }
            }
        }
    }

    /** Doğrudan (senkron) çizim; dışa aktarma ve küçük resimler için. */
    fun renderPage(index: Int, widthPx: Int): Bitmap? = synchronized(lock) {
        if (closed || index < 0 || index >= renderer.pageCount) return null
        renderer.openPage(index).use { page ->
            val h = (widthPx.toFloat() * page.height / page.width).toInt().coerceAtLeast(1)
            val bmp = Bitmap.createBitmap(widthPx, h, Bitmap.Config.ARGB_8888)
            bmp.eraseColor(Color.WHITE)
            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            bmp
        }
    }

    fun close() {
        closed = true
        worker.shutdownNow()
        synchronized(lock) { runCatching { renderer.close() }; runCatching { fd.close() } }
        cache.evictAll()
    }

    companion object {
        fun pageSizes(file: File): List<Pair<Float, Float>> = runCatching {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                PdfRenderer(fd).use { r ->
                    (0 until r.pageCount).map { i -> r.openPage(i).use { it.width.toFloat() to it.height.toFloat() } }
                }
            }
        }.getOrDefault(emptyList())
    }
}
