package com.hydrabon.murekkep.piksel

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import kotlin.math.floor
import kotlin.math.hypot

/*
 * Pixel+ tuvali. En yakın komşu ölçekleme (bulanıklık yok), dama desenli saydam zemin, ızgara, onion skin,
 * köşede 1x/2x gerçek boyut önizleme. Kalem (stylus) çizer; parmak, "Parmakla da çiz" açıksa çizer, değilse kaydırır;
 * iki parmak her zaman yakınlaştırır/kaydırır. Kalem ekrandayken parmaklar yok sayılır (avuç).
 * Basınç kullanılmaz: her dokunuş tam bir piksel. Kalemi (ya da çizen parmağı) yerinde uzun basmak = damlalık.
 */
@SuppressLint("ViewConstructor")
class PikselView(ctx: Context, private val d: PikselDurum, private val parmakCizer: () -> Boolean) : View(ctx) {
    private val yogunluk = resources.displayMetrics.density
    private var olcek = 0f
    private var ox = 0f
    private var oy = 0f
    private var sonW = -1
    private var sonH = -1
    private var sonSigdir = -1

    private var bm: Bitmap? = null
    private var onionBm: Bitmap? = null
    private var tampon = IntArray(0)

    private val bitmapBoya = Paint().apply { isFilterBitmap = false; isAntiAlias = false }
    private val refBoya = Paint().apply { isFilterBitmap = true }
    private val onionBoya = Paint().apply { isFilterBitmap = false }
    private val damaBoya = Paint()
    private val izgaraBoya = Paint().apply { strokeWidth = 1f }
    private val izgaraKalin = Paint().apply { strokeWidth = 1.5f }
    private val secimBoya = Paint().apply { style = Paint.Style.STROKE; strokeWidth = 2f; color = 0xFFFFFFFF.toInt() }
    private val secimBoya2 = Paint().apply { style = Paint.Style.STROKE; strokeWidth = 2f; color = 0xFF000000.toInt(); pathEffect = DashPathEffect(floatArrayOf(8f, 8f), 0f) }
    private val isaretBoya = Paint().apply { style = Paint.Style.STROKE; color = 0xFFFF3B30.toInt() }
    private val isaretDolgu = Paint().apply { color = 0x55FF3B30 }
    private val aynaBoya = Paint().apply { color = 0x993B5BDB.toInt(); strokeWidth = 2f; pathEffect = DashPathEffect(floatArrayOf(10f, 6f), 0f) }
    private val pivotBoya = Paint().apply { color = 0xFFFF7A59.toInt(); strokeWidth = 3f; isAntiAlias = true }
    private val kutuBoya = Paint().apply { color = 0xCC000000.toInt() }
    private val yaziBoya = Paint().apply { color = 0xFFFFFFFF.toInt(); isAntiAlias = true }

    init {
        val dama = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
        dama.setPixels(intArrayOf(0xFFDADADA.toInt(), 0xFFF4F4F4.toInt(), 0xFFF4F4F4.toInt(), 0xFFDADADA.toInt()), 0, 2, 0, 0, 2, 2)
        damaBoya.shader = BitmapShader(dama, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
        damaBoya.isFilterBitmap = false
        isaretBoya.strokeWidth = 2 * yogunluk
        yaziBoya.textSize = 11 * yogunluk
        setBackgroundColor(0xFF1B1D22.toInt())
    }

    private val p get() = d.proje

    // ------------------------------------------------------------ yerleşim
    private fun sigdir() {
        if (width == 0 || height == 0) return
        val s = minOf(width * 0.88f / p.w, height * 0.86f / p.h)
        olcek = if (s >= 1f) floor(s) else s
        ox = (width - p.w * olcek) / 2f
        oy = (height - p.h * olcek) / 2f
        sonW = p.w; sonH = p.h; sonSigdir = d.sigdir
    }

    /**
     * İlk yerleşimde sığdırır. Sonra boyut değişince (sağ panel açılıp kapanınca) büyütme korunur, çizim
     * ortada kalacak şekilde kaydırılır; yoksa panel her açılıp kapandığında yakınlaştırma sıfırlanırdı.
     */
    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        if (olcek == 0f || ow == 0 || oh == 0) sigdir()
        else { ox += (w - ow) / 2f; oy += (h - oh) / 2f }
    }

    private fun pikselX(x: Float) = floor((x - ox) / olcek).toInt()
    private fun pikselY(y: Float) = floor((y - oy) / olcek).toInt()

    // ------------------------------------------------------------ çizim
    private fun bitmapHazirla(): Bitmap {
        val b = bm
        if (b == null || b.width != p.w || b.height != p.h) {
            bm = Bitmap.createBitmap(p.w, p.h, Bitmap.Config.ARGB_8888)
            onionBm = Bitmap.createBitmap(p.w, p.h, Bitmap.Config.ARGB_8888)
            tampon = IntArray(p.w * p.h)
        }
        return bm!!
    }

    override fun onDraw(c: Canvas) {
        // Compose AndroidView'i View.draw ile çizer, üst sınıf kırpmaz: tuval kendi alanının dışına taşmasın
        c.clipRect(0, 0, width, height)
        if (olcek == 0f || sonW != p.w || sonH != p.h || sonSigdir != d.sigdir) sigdir()
        val b = bitmapHazirla()
        val r = RectF(ox, oy, ox + p.w * olcek, oy + p.h * olcek)

        // dama zemin (hücre ~8dp, tuvalin köşesine hizalı)
        val hucre = 8 * yogunluk
        damaBoya.shader.setLocalMatrix(Matrix().apply { setScale(hucre, hucre); postTranslate(ox, oy) })
        c.drawRect(r, damaBoya)

        // referans tuvalin altında değil üstünde (yarı saydam) görünsün diye en sonda; onion skin önce
        if (d.onion && !d.oynuyor && p.kareler.size > 1) {
            val ob = onionBm!!
            for (k in d.onionKare downTo 1) for (yon in intArrayOf(-1, 1)) {
                val i = p.aktifKare + yon * k
                if (i !in p.kareler.indices) continue
                p.birlesik(i, tampon)
                ob.setPixels(tampon, 0, p.w, 0, 0, p.w, p.h)
                onionBoya.colorFilter = PorterDuffColorFilter(if (yon < 0) 0xFFE5484D.toInt() else 0xFF2FA56A.toInt(), PorterDuff.Mode.SRC_IN)
                onionBoya.alpha = (110 / k).coerceAtLeast(30)
                c.drawBitmap(ob, null, r, onionBoya)
            }
        }

        p.birlesik(p.aktifKare, tampon, izDahil = true)
        b.setPixels(tampon, 0, p.w, 0, 0, p.w, p.h)
        c.drawBitmap(b, null, r, bitmapBoya)

        d.referans?.takeIf { d.referansUstte }?.let { ref ->
            val s = minOf(r.width() / ref.width, r.height() / ref.height)
            val rw = ref.width * s; val rh = ref.height * s
            refBoya.alpha = (d.referansOpaklik * 255).toInt()
            c.drawBitmap(ref, null, RectF(r.centerX() - rw / 2, r.centerY() - rh / 2, r.centerX() + rw / 2, r.centerY() + rh / 2), refBoya)
        }

        // ızgara
        if (d.izgara && olcek >= 6f) {
            val koyu = p.w <= 64 && p.h <= 64
            izgaraBoya.color = 0x30000000
            izgaraKalin.color = 0x60000000
            val adim = if (koyu) 8 else 16
            for (x in 0..p.w) { val xx = ox + x * olcek; c.drawLine(xx, r.top, xx, r.bottom, if (x % adim == 0) izgaraKalin else izgaraBoya) }
            for (y in 0..p.h) { val yy = oy + y * olcek; c.drawLine(r.left, yy, r.right, yy, if (y % adim == 0) izgaraKalin else izgaraBoya) }
        }

        if (d.ayna) { val ax = ox + p.w * olcek / 2f; c.drawLine(ax, r.top - 12, ax, r.bottom + 12, aynaBoya) }

        d.secim?.let { s ->
            val sr = RectF(ox + s.sol * olcek, oy + s.ust * olcek, ox + (s.sag + 1) * olcek, oy + (s.alt + 1) * olcek)
            c.drawRect(sr, secimBoya); c.drawRect(sr, secimBoya2)
        }

        for (m in d.isaretler) {
            if (m[0] != p.aktifKare) continue
            val mr = RectF(ox + m[1] * olcek, oy + m[2] * olcek, ox + (m[1] + 1) * olcek, oy + (m[2] + 1) * olcek)
            c.drawRect(mr, isaretDolgu)
            val g = (olcek * 0.6f).coerceAtLeast(4 * yogunluk)
            c.drawRect(RectF(mr.centerX() - g, mr.centerY() - g, mr.centerX() + g, mr.centerY() + g), isaretBoya)
        }

        if (d.arac == PArac.PIVOT) {
            val pv = p.pivotBul(p.aktifKare)
            val cx = ox + (pv[0] + 0.5f) * olcek; val cy = oy + (pv[1] + 0.5f) * olcek
            val u = (olcek * 1.5f).coerceAtLeast(10 * yogunluk)
            c.drawLine(cx - u, cy, cx + u, cy, pivotBoya); c.drawLine(cx, cy - u, cx, cy + u, pivotBoya)
        }

        // 1x ve 2x gerçek boyut önizleme (sağ üst köşe)
        val kat = if (p.w <= 96 && p.h <= 96) 2 else 1
        val pw = p.w * (1 + kat).toFloat() + 24; val ph = p.h * kat.toFloat() + 30
        if (pw < width * 0.45f) {
            val bx = width - pw - 12; val by = 12f
            c.drawRoundRect(RectF(bx, by, bx + pw, by + ph), 10f, 10f, kutuBoya)
            val r1 = RectF(bx + 8, by + 8, bx + 8 + p.w, by + 8 + p.h)
            c.drawRect(r1, damaBoya.also { it.shader.setLocalMatrix(Matrix().apply { setScale(3f, 3f) }) })
            c.drawBitmap(b, null, r1, bitmapBoya)
            if (kat == 2) {
                val r2 = RectF(r1.right + 8, by + 8, r1.right + 8 + p.w * 2, by + 8 + p.h * 2)
                c.drawRect(r2, damaBoya)
                c.drawBitmap(b, null, r2, bitmapBoya)
            }
            c.drawText(if (kat == 2) "1x  2x" else "1x", bx + 8, by + ph - 6, yaziBoya)
        }
    }

    // ------------------------------------------------------------ dokunma
    private var kalem = -1          // çizen işaretçi
    private var kalemStylus = false
    private val parmaklar = LinkedHashMap<Int, FloatArray>()
    private var jestUzaklik = 0f
    private var jestOlcek = 0f
    private var jestMerkez = FloatArray(2)
    private var jestDunya = FloatArray(2)
    private var tekParmakKaydir = false
    private var sonKalemBirakma = 0L

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val i = e.actionIndex
                val id = e.getPointerId(i)
                val tur = e.getToolType(i)
                val stylus = tur == MotionEvent.TOOL_TYPE_STYLUS || tur == MotionEvent.TOOL_TYPE_ERASER || tur == MotionEvent.TOOL_TYPE_MOUSE
                if (stylus) {
                    if (kalem != -1 && kalemStylus) return true
                    if (kalem != -1) iptal()
                    parmaklar.clear(); tekParmakKaydir = false
                    kalem = id; kalemStylus = true
                    basla(e.getX(i), e.getY(i), tur == MotionEvent.TOOL_TYPE_ERASER)
                } else {
                    if (kalem != -1 && kalemStylus) return true
                    if (SystemClock.uptimeMillis() - sonKalemBirakma < 250) return true
                    if (kalem != -1) {
                        // çizen parmağa ikinci parmak katıldı: çizim iptal, jeste geç
                        val ilk = e.findPointerIndex(kalem)
                        iptal()
                        if (ilk >= 0) parmaklar[kalem] = floatArrayOf(e.getX(ilk), e.getY(ilk))
                        kalem = -1
                    }
                    parmaklar[id] = floatArrayOf(e.getX(i), e.getY(i))
                    if (parmaklar.size == 1 && e.actionMasked == MotionEvent.ACTION_DOWN && parmakCizer()) {
                        parmaklar.clear()
                        kalem = id; kalemStylus = false
                        basla(e.getX(i), e.getY(i), false)
                    } else jestBasla(e)
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (kalem != -1) {
                    val i = e.findPointerIndex(kalem)
                    if (i >= 0) {
                        for (h in 0 until e.historySize) surdur(e.getHistoricalX(i, h), e.getHistoricalY(i, h))
                        surdur(e.getX(i), e.getY(i))
                    }
                } else if (parmaklar.isNotEmpty()) jestSurdur(e)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val id = e.getPointerId(e.actionIndex)
                if (id == kalem) {
                    if ((e.flags and MotionEvent.FLAG_CANCELED) != 0) iptal() else bitir()
                    if (kalemStylus) sonKalemBirakma = SystemClock.uptimeMillis()
                    kalem = -1
                } else if (parmaklar.remove(id) != null) {
                    if (parmaklar.isNotEmpty()) jestBasla(e, haric = id)
                }
            }
            MotionEvent.ACTION_CANCEL -> { iptal(); kalem = -1; parmaklar.clear() }
        }
        return true
    }

    private fun jestBasla(e: MotionEvent, haric: Int = -1) {
        for (k in 0 until e.pointerCount) { val id = e.getPointerId(k); if (id != haric && parmaklar.containsKey(id)) parmaklar[id] = floatArrayOf(e.getX(k), e.getY(k)) }
        val l = parmaklar.values.toList()
        tekParmakKaydir = l.size == 1
        jestMerkez = floatArrayOf(l.map { it[0] }.average().toFloat(), l.map { it[1] }.average().toFloat())
        jestUzaklik = if (l.size >= 2) hypot(l[0][0] - l[1][0], l[0][1] - l[1][1]) else 0f
        jestOlcek = olcek
        jestDunya = floatArrayOf((jestMerkez[0] - ox) / olcek, (jestMerkez[1] - oy) / olcek)
    }

    private fun jestSurdur(e: MotionEvent) {
        for (k in 0 until e.pointerCount) parmaklar[e.getPointerId(k)]?.let { it[0] = e.getX(k); it[1] = e.getY(k) }
        val l = parmaklar.values.toList()
        val mx = l.map { it[0] }.average().toFloat(); val my = l.map { it[1] }.average().toFloat()
        if (l.size >= 2 && jestUzaklik > 0) {
            val u = hypot(l[0][0] - l[1][0], l[0][1] - l[1][1])
            val enAz = minOf(1f, minOf(width.toFloat() / p.w, height.toFloat() / p.h) * 0.25f)
            olcek = (jestOlcek * u / jestUzaklik).coerceIn(enAz, 120f * yogunluk)
        }
        ox = mx - jestDunya[0] * olcek
        oy = my - jestDunya[1] * olcek
        invalidate()
    }

    // ------------------------------------------------------------ araç işlemleri
    private enum class Kip { YOK, KALEM, SEKIL, SECIM_YENI, SECIM_TASI, DAMLALIK, PIVOT }
    private var kip = Kip.YOK
    private var baslaX = 0
    private var baslaY = 0
    private var sonX = 0
    private var sonY = 0
    private var onceki: IntArray? = null
    private var taban: IntArray? = null
    private var hedef: IntArray? = null
    private var silgiUcu = false
    private val uzunBas = Runnable { uzunBasildi() }

    private fun tuval(c: IntArray) = Tuval(c, p.w, p.h).also { it.ayna = d.ayna; it.kalinlik = d.kalinlik }

    private fun yazilabilirMi(): Boolean {
        val l = p.katmanlar[p.aktifKatman]
        val neden = when { l.iz -> "İz katmanına çizilmez; üstteki katmanı seç."; l.kilitli -> "\"${l.ad}\" kilitli."; !l.gorunur -> "\"${l.ad}\" gizli."; else -> null }
        if (neden != null) { d.mesaj = neden; return false }
        return true
    }

    /** Değişiklik başlat: geri al kaydı + hücre kopyası. */
    private fun hucreAc(): IntArray {
        d.gecmis.kaydet(p)
        onceki = p.hucre()
        return p.hucreYazilabilir().also { hedef = it }
    }

    private fun basla(x: Float, y: Float, silgi: Boolean) {
        if (d.oynuyor) d.oynuyor = false
        val px = pikselX(x); val py = pikselY(y)
        baslaX = px; baslaY = py; sonX = px; sonY = py
        silgiUcu = silgi
        val arac = if (silgi) PArac.SILGI else d.arac
        kip = Kip.YOK
        when (arac) {
            PArac.KALEM, PArac.SILGI -> {
                if (!yazilabilirMi()) return
                val c = hucreAc()
                tuval(c).koy(px, py, if (arac == PArac.SILGI) SAYDAM else d.renk)
                kip = Kip.KALEM
                if (arac == PArac.KALEM) postDelayed(uzunBas, 450)
            }
            PArac.KOVA -> {
                if (!yazilabilirMi()) return
                val c = hucreAc()
                tuval(c).doldur(px, py, d.renk, d.kovaBitisik)
                bitir(); return
            }
            PArac.DAMLALIK -> { kip = Kip.DAMLALIK; damla(px, py) }
            PArac.CIZGI, PArac.DIKDORTGEN, PArac.ELIPS -> {
                if (!yazilabilirMi()) return
                taban = hucreAc().copyOf()
                kip = Kip.SEKIL
                sekilCiz(px, py)
            }
            PArac.SECIM -> {
                val s = d.secim
                if (s != null && s.icerir(px, py)) {
                    if (!yazilabilirMi()) return
                    taban = hucreAc().copyOf()
                    kip = Kip.SECIM_TASI
                } else { d.secim = Secim(px, py, px, py); kip = Kip.SECIM_YENI }
            }
            PArac.PIVOT -> { kip = Kip.PIVOT; d.gecmis.kaydet(p); pivotKoy(px, py) }
        }
        invalidate()
    }

    private fun surdur(x: Float, y: Float) {
        val px = pikselX(x); val py = pikselY(y)
        if (px == sonX && py == sonY) return
        if (kip == Kip.KALEM) removeCallbacks(uzunBas)
        when (kip) {
            Kip.KALEM -> tuval(hedef!!).cizgi(sonX, sonY, px, py, if (silgiUcu || d.arac == PArac.SILGI) SAYDAM else d.renk)
            Kip.SEKIL -> sekilCiz(px, py)
            Kip.SECIM_YENI -> d.secim = Secim(baslaX, baslaY, px, py).kirp(p.w, p.h) ?: d.secim
            Kip.SECIM_TASI -> SecimIslem.tasi(taban!!, hedef!!, p.w, p.h, d.secim!!, px - baslaX, py - baslaY)
            Kip.DAMLALIK -> damla(px, py)
            Kip.PIVOT -> pivotKoy(px, py)
            Kip.YOK -> {}
        }
        sonX = px; sonY = py
        d.yenile()
        invalidate()
    }

    private fun sekilCiz(px: Int, py: Int) {
        val c = hedef!!
        System.arraycopy(taban!!, 0, c, 0, c.size)
        val t = tuval(c)
        when (d.arac) {
            PArac.CIZGI -> t.cizgi(baslaX, baslaY, px, py, d.renk)
            PArac.DIKDORTGEN -> t.dikdortgen(baslaX, baslaY, px, py, d.renk, d.dolu)
            else -> t.elips(baslaX, baslaY, px, py, d.renk, d.dolu)
        }
    }

    private fun damla(px: Int, py: Int) {
        if (px !in 0 until p.w || py !in 0 until p.h) return
        val c = p.birlesik(p.aktifKare)[py * p.w + px]
        d.renk = c
        if (c != SAYDAM && c !in p.palet) d.mesaj = "Renk paletinde yok; \"+\" ile ekleyebilirsin."
    }

    private fun pivotKoy(px: Int, py: Int) {
        val v = intArrayOf(px.coerceIn(0, p.w - 1), py.coerceIn(0, p.h - 1))
        val e = p.etiketBul(p.aktifKare)
        when {
            d.pivotKareBasi -> p.kareler[p.aktifKare].pivot = v
            e != null -> e.pivot = v
            else -> p.pivot = v
        }
    }

    private fun uzunBasildi() {
        if (kip != Kip.KALEM) return
        // yerinde uzun basış: çizilen noktayı geri çek, rengi al
        p.kareler[p.aktifKare].hucreler[p.aktifKatman] = onceki!!
        d.gecmis.sonuSil()
        kip = Kip.DAMLALIK
        damla(sonX, sonY)
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        d.yenile(); invalidate()
    }

    private fun bitir() {
        removeCallbacks(uzunBas)
        when (kip) {
            Kip.KALEM, Kip.SEKIL, Kip.SECIM_TASI -> {
                if (kip == Kip.SECIM_TASI) d.secim = d.secim?.kaydir(sonX - baslaX, sonY - baslaY)
                if (onceki != null && hedef != null && onceki!!.contentEquals(hedef!!)) d.gecmis.sonuSil() else { d.isaretler = emptyList(); d.degisiklik() }
            }
            Kip.YOK -> if (hedef != null && onceki != null) { // kova
                if (onceki!!.contentEquals(hedef!!)) d.gecmis.sonuSil() else { d.isaretler = emptyList(); d.degisiklik() }
            }
            Kip.SECIM_YENI -> { val s = d.secim; if (s != null && s.gen == 1 && s.yuk == 1) d.secim = null }
            Kip.PIVOT -> d.degisiklik()
            Kip.DAMLALIK -> {}
        }
        kip = Kip.YOK; onceki = null; taban = null; hedef = null
        d.yenile(); invalidate()
    }

    private fun iptal() {
        removeCallbacks(uzunBas)
        if (kip == Kip.PIVOT) d.gecmis.geriAl(p) // pivot, değişiklikten önceki anlık görüntüden geri gelir
        else if (kip == Kip.KALEM || kip == Kip.SEKIL || kip == Kip.SECIM_TASI) {
            onceki?.let { p.kareler[p.aktifKare].hucreler[p.aktifKatman] = it }
            d.gecmis.sonuSil()
        }
        kip = Kip.YOK; onceki = null; taban = null; hedef = null
        d.yenile(); invalidate()
    }

    @Suppress("unused") private val bos = Rect()
}
