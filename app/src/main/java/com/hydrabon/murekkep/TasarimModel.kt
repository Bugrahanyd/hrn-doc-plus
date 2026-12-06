package com.hydrabon.murekkep

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

// ======================================================================
// Tasarım Atölyesi: belge modeli. Her şey değişmez (immutable) tutulur;
// geri al/ileri al için belgenin o anki hâli (katman listesi) saklanır.
// ======================================================================

const val DESIGN_EXT = ".tasarim"

/** Nesne türü. Adı dosyaya yazılır, değiştirme. */
enum class DKind { RECT, ELLIPSE, POLYGON, STAR, PATH, PEN, TEXT, IMAGE }

enum class FillType { NONE, SOLID, LINEAR, RADIAL }

data class Fill(val type: FillType = FillType.SOLID, val c1: Int = 0xFF3D8BFF.toInt(), val c2: Int = 0xFFFF3EA5.toInt(), val angle: Float = 90f) {
    companion object {
        val NONE = Fill(FillType.NONE)
        fun solid(c: Int) = Fill(FillType.SOLID, c)
    }
}

/**
 * Tuvaldeki tek nesne. Kutusu (x, y, w, h) belge pikselinde; rot derece, kutunun ortası etrafında.
 * PATH/PEN: pts doğal (nw×nh) kutuda; çizilirken kutuya ölçeklenir.
 * PATH: pts = x,y çiftleri; breaks = her alt yolun başladığı nokta sırası (boşsa tek yol).
 * PEN: pts = x,y,basınç üçlüleri.
 */
data class DObj(
    val id: String,
    val kind: DKind,
    val x: Float, val y: Float, val w: Float, val h: Float,
    val rot: Float = 0f,
    val fill: Fill = Fill.NONE,
    val stroke: Int = 0,          // 0 = kontur yok
    val strokeW: Float = 0f,
    val corner: Float = 0f,       // RECT köşe yarıçapı
    val sides: Int = 5,           // POLYGON kenar / STAR uç sayısı
    val inner: Float = 0.45f,     // STAR iç yarıçap oranı
    val pts: FloatArray? = null,
    val breaks: IntArray? = null,
    val nw: Float = 1f, val nh: Float = 1f,
    val closed: Boolean = true,
    val evenOdd: Boolean = false,
    val text: String = "",
    val font: String = "inter",
    val fontSize: Float = 96f,
    val bold: Boolean = false,
    val tracking: Float = 0f,     // harf aralığı (em)
    val leading: Float = 1.2f,    // satır aralığı çarpanı
    val align: Int = 0,           // 0 sol, 1 orta, 2 sağ
    val image: String? = null,
    val atop: Boolean = false,    // saydamlığı kilitli katmana sonradan eklendi: yalnız alttakinin üstüne boyar
) {
    val cx get() = x + w / 2f
    val cy get() = y + h / 2f
    val fillable get() = kind != DKind.PEN && !(kind == DKind.PATH && !closed)
    val label: String get() = when (kind) {
        DKind.RECT -> "Dikdörtgen"; DKind.ELLIPSE -> "Elips"; DKind.POLYGON -> "Çokgen"; DKind.STAR -> "Yıldız"
        DKind.PATH -> if (closed) "Yol" else "Çizgi"; DKind.PEN -> "Kalem çizgisi"; DKind.TEXT -> "Yazı"; DKind.IMAGE -> "Resim"
    }

    /** Ana rengi (renk paleti ve marka eşlemesi için). */
    val mainColor: Int get() = when {
        kind == DKind.PEN -> fill.c1
        fill.type != FillType.NONE -> fill.c1
        stroke != 0 -> stroke
        else -> 0
    }

    // FloatArray içerdiği için kimlik eşitliği yeterli (nesneler değişmez)
    override fun equals(other: Any?) = this === other
    override fun hashCode() = System.identityHashCode(this)
}

data class DLayer(
    val id: String,
    val name: String,
    val objects: List<DObj> = emptyList(),
    val visible: Boolean = true,
    val locked: Boolean = false,
    val opacity: Float = 1f,
    val clip: Boolean = false,      // alttaki katmana kırp (kırpma maskesi)
    val alphaLock: Boolean = false, // saydamlığı kilitle
)

/** Geri al için belgenin bir anı. */
data class DSnap(val layers: List<DLayer>, val bg: Int?, val active: String)

/** Belgedeki saf geometri (Android'e bağımlı değil; birim testlerde de çalışır). */
data class Bx(val l: Float, val t: Float, val r: Float, val b: Float) {
    val w get() = r - l
    val h get() = b - t
    val cx get() = (l + r) / 2f
    val cy get() = (t + b) / 2f
    fun union(o: Bx) = Bx(min(l, o.l), min(t, o.t), max(r, o.r), max(b, o.b))
    fun intersects(o: Bx) = l <= o.r && r >= o.l && t <= o.b && b >= o.t
    fun contains(o: Bx, slack: Float = 0.5f) = o.l >= l - slack && o.r <= r + slack && o.t >= t - slack && o.b <= b + slack
    fun offset(dx: Float, dy: Float) = Bx(l + dx, t + dy, r + dx, b + dy)
    companion object { fun of(o: DObj) = Geo.aabb(o) }
}

object Geo {
    /** Döndürülmüş kutunun eksene hizalı sınırı. */
    fun aabb(o: DObj): Bx {
        if (o.rot == 0f) return Bx(o.x, o.y, o.x + o.w, o.y + o.h)
        val a = Math.toRadians(o.rot.toDouble())
        val c = abs(cos(a)).toFloat(); val s = abs(sin(a)).toFloat()
        val hw = (o.w * c + o.h * s) / 2f; val hh = (o.w * s + o.h * c) / 2f
        return Bx(o.cx - hw, o.cy - hh, o.cx + hw, o.cy + hh)
    }

    fun union(list: Collection<DObj>): Bx? = list.map { aabb(it) }.reduceOrNull { a, b -> a.union(b) }

    /** Noktayı nesnenin döndürülmemiş yerel koordinatına (kutu sol üstü = 0,0) çevirir. */
    fun toLocal(o: DObj, px: Float, py: Float): Pair<Float, Float> {
        if (o.rot == 0f) return (px - o.x) to (py - o.y)
        val a = Math.toRadians(-o.rot.toDouble())
        val dx = px - o.cx; val dy = py - o.cy
        val lx = (dx * cos(a) - dy * sin(a)).toFloat(); val ly = (dx * sin(a) + dy * cos(a)).toFloat()
        return (lx + o.w / 2f) to (ly + o.h / 2f)
    }

    fun rotatePoint(x: Float, y: Float, cx: Float, cy: Float, deg: Float): Pair<Float, Float> {
        val a = Math.toRadians(deg.toDouble())
        val dx = x - cx; val dy = y - cy
        return (cx + (dx * cos(a) - dy * sin(a)).toFloat()) to (cy + (dx * sin(a) + dy * cos(a)).toFloat())
    }

    fun moved(o: DObj, dx: Float, dy: Float) = o.copy(x = o.x + dx, y = o.y + dy)

    // ---------- hizala / dağıt ----------
    enum class Align { LEFT, HCENTER, RIGHT, TOP, VCENTER, BOTTOM }

    /** Nesneleri hedef kutuya göre hizalar (tek nesne: tuvale, çok nesne: seçimin kutusuna). */
    fun align(objs: List<DObj>, mode: Align, target: Bx): List<DObj> = objs.map { o ->
        val b = aabb(o)
        when (mode) {
            Align.LEFT -> moved(o, target.l - b.l, 0f)
            Align.HCENTER -> moved(o, target.cx - b.cx, 0f)
            Align.RIGHT -> moved(o, target.r - b.r, 0f)
            Align.TOP -> moved(o, 0f, target.t - b.t)
            Align.VCENTER -> moved(o, 0f, target.cy - b.cy)
            Align.BOTTOM -> moved(o, 0f, target.b - b.b)
        }
    }

    /** Aralarındaki boşluğu eşitler (en az 3 nesne). Sıra korunur; döndürülen liste girişle aynı sırada. */
    fun distribute(objs: List<DObj>, horizontal: Boolean): List<DObj> {
        if (objs.size < 3) return objs
        val boxes = objs.map { aabb(it) }
        val order = objs.indices.sortedBy { if (horizontal) boxes[it].l else boxes[it].t }
        val first = boxes[order.first()]; val last = boxes[order.last()]
        val span = if (horizontal) last.r - first.l else last.b - first.t
        val total = order.sumOf { (if (horizontal) boxes[it].w else boxes[it].h).toDouble() }.toFloat()
        val gap = (span - total) / (objs.size - 1)
        val out = objs.toMutableList()
        var pos = if (horizontal) first.l else first.t
        for (i in order) {
            val b = boxes[i]
            out[i] = if (horizontal) moved(objs[i], pos - b.l, 0f) else moved(objs[i], 0f, pos - b.t)
            pos += (if (horizontal) b.w else b.h) + gap
        }
        return out
    }

    // ---------- akıllı kılavuz (yapışma) ----------
    /** Hareket eden kenarlardan (moving) birini adaylara yapıştırır. Dönen: (düzeltme, kılavuz konumu) ya da null. */
    fun snap(moving: FloatArray, candidates: FloatArray, threshold: Float): Pair<Float, Float>? {
        var best: Pair<Float, Float>? = null
        var bestD = threshold
        for (m in moving) for (c in candidates) {
            val d = abs(c - m)
            if (d <= bestD) { bestD = d; best = (c - m) to c }
        }
        return best
    }

    // ---------- çokgen / yıldız noktaları (0..1 kutusunda) ----------
    fun polygonUnit(n: Int): FloatArray {
        val k = n.coerceIn(3, 24)
        val out = FloatArray(k * 2)
        for (i in 0 until k) {
            val a = -Math.PI / 2 + 2 * Math.PI * i / k
            out[i * 2] = (0.5 + 0.5 * cos(a)).toFloat(); out[i * 2 + 1] = (0.5 + 0.5 * sin(a)).toFloat()
        }
        return out
    }

    fun starUnit(n: Int, inner: Float): FloatArray {
        val k = n.coerceIn(3, 24)
        val out = FloatArray(k * 4)
        for (i in 0 until k * 2) {
            val r = if (i % 2 == 0) 0.5 else 0.5 * inner.coerceIn(0.05f, 0.95f)
            val a = -Math.PI / 2 + Math.PI * i / k
            out[i * 2] = (0.5 + r * cos(a)).toFloat(); out[i * 2 + 1] = (0.5 + r * sin(a)).toFloat()
        }
        return out
    }

    /** StreamLine: titrek kalemi düzelten yumuşatma. s 0 (kapalı) .. 1 (çok yumuşak). */
    fun streamline(prevX: Float, prevY: Float, x: Float, y: Float, s: Float): Pair<Float, Float> {
        val k = 1f - s.coerceIn(0f, 1f) * 0.92f
        return (prevX + (x - prevX) * k) to (prevY + (y - prevY) * k)
    }
}

// ======================================================================
// Hazır boyutlar ve güvenli alanlar
// ======================================================================

/** Kılavuz: dikdörtgen ya da daire (circle=true ise kutunun içine oturan daire). inside=false: yasak bölge (taranır). */
data class Guide(val label: String, val box: Bx, val circle: Boolean = false, val inside: Boolean = true)

data class Preset(
    val id: String, val group: String, val name: String, val w: Int, val h: Int,
    val guides: List<Guide> = emptyList(),
    val transparent: Boolean = false,
    val logo: Boolean = false,       // 16/32/64 px önizlemesi öne çıkar
    val circleCrop: Boolean = false, // profil fotoğrafı gibi yuvarlak kesilir
)

object Presets {
    private fun center(W: Int, H: Int, w: Int, h: Int) = Bx((W - w) / 2f, (H - h) / 2f, (W + w) / 2f, (H + h) / 2f)

    val all: List<Preset> = listOf(
        Preset("logo", "Logo ve simge", "Logo", 1024, 1024, transparent = true, logo = true),
        Preset("simge", "Logo ve simge", "Uygulama simgesi", 1024, 1024, logo = true,
            guides = listOf(Guide("Android uyarlanabilir simge: bu dairenin dışı kesilebilir", center(1024, 1024, 626, 626), circle = true))),
        Preset("favicon", "Logo ve simge", "Favicon (site sekmesi simgesi)", 512, 512, transparent = true, logo = true),
        Preset("profil", "Logo ve simge", "Profil fotoğrafı", 1080, 1080, circleCrop = true,
            guides = listOf(Guide("Profilde görünen daire", Bx(0f, 0f, 1080f, 1080f), circle = true))),

        Preset("yt_banner", "YouTube", "Kanal banner'ı", 2560, 1440, guides = listOf(
            Guide("Masaüstü", center(2560, 1440, 2560, 423)),
            Guide("Tablet", center(2560, 1440, 1855, 423)),
            Guide("Her cihazda görünen güvenli alan", center(2560, 1440, 1546, 423)),
        )),
        Preset("yt_thumb", "YouTube", "Video küçük resmi", 1280, 720, guides = listOf(
            Guide("Video süresi burada görünür", Bx(1280f - 190f, 720f - 80f, 1280f, 720f), inside = false),
        )),

        Preset("ig_post", "Instagram", "Gönderi (4:5)", 1080, 1350, guides = listOf(
            Guide("Profil ızgarasında görünen (3:4)", center(1080, 1350, 1013, 1350)),
        )),
        Preset("ig_kare", "Instagram", "Kare gönderi", 1080, 1080),
        Preset("ig_story", "Instagram", "Hikâye / Reels kapağı", 1080, 1920, guides = listOf(
            Guide("Üstte profil adı ve çubuklar", Bx(0f, 0f, 1080f, 250f), inside = false),
            Guide("Altta yazı, düğmeler", Bx(0f, 1920f - 340f, 1080f, 1920f), inside = false),
            Guide("Profil ızgarasında görünen (3:4)", center(1080, 1920, 1080, 1440)),
        )),
        Preset("ig_highlight", "Instagram", "Öne çıkan kapağı", 1080, 1080, circleCrop = true,
            guides = listOf(Guide("Profilde görünen daire", Bx(0f, 0f, 1080f, 1080f), circle = true))),

        Preset("og", "Oyun ve site", "Paylaşım görseli (bağlantı önizlemesi)", 1200, 630),
        Preset("site_banner", "Oyun ve site", "Site üst banner'ı", 1920, 600),
        Preset("steam_header", "Oyun ve site", "Steam başlık kapsülü", 920, 430),
        Preset("steam_small", "Oyun ve site", "Steam küçük kapsül", 462, 174),
        Preset("steam_main", "Oyun ve site", "Steam ana kapsül", 1232, 706),
        Preset("steam_vertical", "Oyun ve site", "Steam dikey kapsül", 748, 896),
        Preset("steam_library", "Oyun ve site", "Steam kütüphane kapsülü", 600, 900),

        Preset("x_header", "Diğer", "X (Twitter) kapağı", 1500, 500),
        Preset("discord_banner", "Diğer", "Discord sunucu banner'ı", 960, 540),
        Preset("twitch_panel", "Diğer", "Twitch paneli", 320, 160),
        Preset("twitch_offline", "Diğer", "Twitch çevrimdışı ekranı", 1920, 1080),
        Preset("sticker", "Diğer", "Çıkartma (sticker, şeffaf)", 512, 512, transparent = true,
            guides = listOf(Guide("16 px kenar boşluğu (WhatsApp)", Bx(16f, 16f, 496f, 496f)))),
    )

    fun byId(id: String?) = all.firstOrNull { it.id == id }
    fun custom(w: Int, h: Int) = Preset("ozel", "Özel", "Özel boyut", w.coerceIn(16, 8000), h.coerceIn(16, 8000))
}

// ======================================================================
// Yazı tipleri (res/font, hepsi OFL; Türkçe karakterleri doğrulandı)
// ======================================================================

data class FontSpec(val id: String, val name: String, val res: Int, val boldRes: Int? = null, val variable: Boolean = false, val note: String)

object Fonts {
    val all = listOf(
        FontSpec("inter", "Inter", R.font.inter, variable = true, note = "Sade, her yerde okunur"),
        FontSpec("montserrat", "Montserrat", R.font.montserrat, variable = true, note = "Geniş, modern başlık"),
        FontSpec("poppins", "Poppins", R.font.poppins_regular, R.font.poppins_bold, note = "Yuvarlak, dost canlısı"),
        FontSpec("bebas", "Bebas Neue", R.font.bebas_neue, note = "Uzun, büyük harf başlık"),
        FontSpec("oswald", "Oswald", R.font.oswald, variable = true, note = "Sıkışık, güçlü"),
        FontSpec("playfair", "Playfair Display", R.font.playfair_display, variable = true, note = "Tırnaklı, şık"),
        FontSpec("spacegrotesk", "Space Grotesk", R.font.space_grotesk, variable = true, note = "Teknolojik"),
        FontSpec("righteous", "Righteous", R.font.righteous, note = "Oyunsu, retro"),
        FontSpec("pacifico", "Pacifico", R.font.pacifico, note = "El yazısı"),
        FontSpec("cinzel", "Cinzel", R.font.cinzel, variable = true, note = "Antik, fantastik"),
    )
    fun byId(id: String) = all.firstOrNull { it.id == id } ?: all[0]
}

// ======================================================================
// JSON (tasarim.json)
// ======================================================================

object DJson {
    private fun r2(v: Float) = Math.round(v * 100f) / 100.0

    fun fill(f: Fill) = JSONObject().apply { put("t", f.type.name); put("a", f.c1); put("b", f.c2); put("aci", f.angle.toDouble()) }
    fun fill(o: JSONObject?): Fill = if (o == null) Fill.NONE else Fill(
        runCatching { FillType.valueOf(o.optString("t", "NONE")) }.getOrDefault(FillType.NONE),
        o.optInt("a", 0xFF000000.toInt()), o.optInt("b", 0xFFFFFFFF.toInt()), o.optDouble("aci", 90.0).toFloat(),
    )

    fun obj(o: DObj): JSONObject = JSONObject().apply {
        put("id", o.id); put("tur", o.kind.name)
        put("x", r2(o.x)); put("y", r2(o.y)); put("w", r2(o.w)); put("h", r2(o.h))
        if (o.rot != 0f) put("aci", r2(o.rot))
        put("dolgu", fill(o.fill))
        if (o.stroke != 0) { put("kontur", o.stroke); put("konturW", r2(o.strokeW)) }
        if (o.corner != 0f) put("kose", r2(o.corner))
        if (o.kind == DKind.POLYGON || o.kind == DKind.STAR) { put("kenar", o.sides); put("ic", r2(o.inner)) }
        o.pts?.let { p -> put("nok", JSONArray().apply { for (v in p) put(r2(v)) }); put("nw", r2(o.nw)); put("nh", r2(o.nh)) }
        o.breaks?.let { b -> put("kir", JSONArray().apply { for (v in b) put(v) }) }
        if (!o.closed) put("acik", true)
        if (o.evenOdd) put("tekCift", true)
        if (o.kind == DKind.TEXT) {
            put("yazi", o.text); put("font", o.font); put("boy", r2(o.fontSize)); put("kalin", o.bold)
            put("harf", r2(o.tracking)); put("satir", r2(o.leading)); put("hiza", o.align)
        }
        o.image?.let { put("resim", it) }
        if (o.atop) put("ustune", true)
    }

    fun obj(j: JSONObject): DObj? = runCatching {
        val kind = DKind.valueOf(j.getString("tur"))
        val pts = j.optJSONArray("nok")?.let { a -> FloatArray(a.length()) { a.getDouble(it).toFloat() } }
        val br = j.optJSONArray("kir")?.let { a -> IntArray(a.length()) { a.getInt(it) } }
        DObj(
            id = j.optString("id", newId()), kind = kind,
            x = j.getDouble("x").toFloat(), y = j.getDouble("y").toFloat(), w = j.getDouble("w").toFloat(), h = j.getDouble("h").toFloat(),
            rot = j.optDouble("aci", 0.0).toFloat(), fill = fill(j.optJSONObject("dolgu")),
            stroke = j.optInt("kontur", 0), strokeW = j.optDouble("konturW", 0.0).toFloat(),
            corner = j.optDouble("kose", 0.0).toFloat(), sides = j.optInt("kenar", 5), inner = j.optDouble("ic", 0.45).toFloat(),
            pts = pts, breaks = br, nw = j.optDouble("nw", 1.0).toFloat(), nh = j.optDouble("nh", 1.0).toFloat(),
            closed = !j.optBoolean("acik", false), evenOdd = j.optBoolean("tekCift", false),
            text = j.optString("yazi", ""), font = j.optString("font", "inter"), fontSize = j.optDouble("boy", 96.0).toFloat(),
            bold = j.optBoolean("kalin", false), tracking = j.optDouble("harf", 0.0).toFloat(), leading = j.optDouble("satir", 1.2).toFloat(),
            align = j.optInt("hiza", 0), image = if (j.has("resim")) j.getString("resim") else null, atop = j.optBoolean("ustune", false),
        )
    }.getOrNull()

    fun objs(list: List<DObj>) = JSONArray().apply { list.forEach { put(obj(it)) } }
    fun objs(a: JSONArray?): List<DObj> = if (a == null) emptyList() else (0 until a.length()).mapNotNull { obj(a.getJSONObject(it)) }

    fun layer(l: DLayer) = JSONObject().apply {
        put("id", l.id); put("ad", l.name); put("gorunur", l.visible); put("kilit", l.locked)
        put("saydamlik", r2(l.opacity)); put("kirp", l.clip); put("alfaKilit", l.alphaLock)
        put("nesneler", objs(l.objects))
    }

    fun layer(j: JSONObject) = DLayer(
        j.optString("id", newId()), j.optString("ad", "Katman"), objs(j.optJSONArray("nesneler")),
        j.optBoolean("gorunur", true), j.optBoolean("kilit", false), j.optDouble("saydamlik", 1.0).toFloat(),
        j.optBoolean("kirp", false), j.optBoolean("alfaKilit", false),
    )
}

/** Bir tasarım: klasör içinde tasarim.json + kapak.png + resimler/. */
class DesignDoc(val dir: File) {
    var title = Library.displayName(dir)
    var w = 1080f
    var h = 1080f
    var presetId: String = "ig_kare"
    var bg: Int? = 0xFFFFFFFF.toInt()
    var layers: List<DLayer> = listOf(DLayer(newId(), "Katman 1"))
    var palette: List<Int> = emptyList()
    var lesson: String? = null
    var lessonStep = 0
    var created = System.currentTimeMillis()

    val preset: Preset get() = Presets.byId(presetId)?.takeIf { it.w == w.toInt() && it.h == h.toInt() } ?: Presets.custom(w.toInt(), h.toInt())
    val metaFile get() = File(dir, "tasarim.json")
    val coverFile get() = File(dir, "kapak.png")
    val imageDir get() = File(dir, "resimler").also { it.mkdirs() }

    fun toJson(): JSONObject = JSONObject().apply {
        put("surum", 1); put("ad", title); put("w", w.toDouble()); put("h", h.toDouble()); put("hazir", presetId)
        put("arka", bg ?: JSONObject.NULL)
        put("katmanlar", JSONArray().apply { layers.forEach { put(DJson.layer(it)) } })
        put("palet", JSONArray().apply { palette.forEach { put(it) } })
        if (lesson != null) { put("ders", lesson); put("dersAdim", lessonStep) }
        put("olusturma", created); put("degisiklik", System.currentTimeMillis())
    }

    fun load() {
        val o = JSONObject(metaFile.readText())
        title = o.optString("ad", title)
        w = o.optDouble("w", 1080.0).toFloat(); h = o.optDouble("h", 1080.0).toFloat()
        presetId = o.optString("hazir", "ozel")
        bg = if (o.isNull("arka")) null else o.optInt("arka", 0xFFFFFFFF.toInt())
        val ls = o.optJSONArray("katmanlar")
        layers = if (ls == null || ls.length() == 0) listOf(DLayer(newId(), "Katman 1")) else (0 until ls.length()).map { DJson.layer(ls.getJSONObject(it)) }
        palette = o.optJSONArray("palet")?.let { a -> (0 until a.length()).map { a.getInt(it) } } ?: emptyList()
        lesson = if (o.has("ders")) o.getString("ders") else null
        lessonStep = o.optInt("dersAdim", 0)
        created = o.optLong("olusturma", created)
    }

    fun save() = Notebook.atomicWrite(metaFile, toJson().toString().toByteArray())

    companion object {
        fun open(dir: File) = DesignDoc(dir).also { it.load() }

        fun create(parent: File, name: String, p: Preset, lesson: String? = null): File {
            val dir = File(parent, Library.uniqueName(parent, Library.safeName(name) + DESIGN_EXT))
            dir.mkdirs()
            val d = DesignDoc(dir)
            d.title = Library.displayName(dir)
            d.w = p.w.toFloat(); d.h = p.h.toFloat(); d.presetId = p.id
            d.bg = if (p.transparent) null else 0xFFFFFFFF.toInt()
            d.palette = BrandKit.load().colors
            d.lesson = lesson
            if (lesson != null) Lessons.byId(lesson)?.setup?.invoke(d)
            d.save()
            return dir
        }
    }
}

// ======================================================================
// Marka kiti: tasarımların dışında, kök klasörde .marka/ içinde durur.
// ======================================================================

data class BrandLogo(val id: String, val name: String, val objects: List<DObj>)

data class BrandKit(
    val colors: List<Int> = emptyList(),
    val headFont: String = "montserrat",
    val bodyFont: String = "inter",
    val logos: List<BrandLogo> = emptyList(),
) {
    fun isEmpty() = colors.isEmpty() && logos.isEmpty()

    companion object {
        val dir: File get() = File(Library.root, ".marka").also { it.mkdirs() }
        private val file get() = File(dir, "marka.json")
        val imageDir: File get() = File(dir, "resimler").also { it.mkdirs() }

        fun load(): BrandKit = runCatching {
            val o = JSONObject(file.readText())
            BrandKit(
                o.optJSONArray("renkler")?.let { a -> (0 until a.length()).map { a.getInt(it) } } ?: emptyList(),
                o.optString("baslikFont", "montserrat"), o.optString("metinFont", "inter"),
                o.optJSONArray("logolar")?.let { a -> (0 until a.length()).map { i ->
                    val l = a.getJSONObject(i)
                    BrandLogo(l.optString("id", newId()), l.optString("ad", "Logo"), DJson.objs(l.optJSONArray("nesneler")))
                } } ?: emptyList(),
            )
        }.getOrDefault(BrandKit())

        fun save(k: BrandKit) {
            val o = JSONObject()
            o.put("renkler", JSONArray().apply { k.colors.forEach { put(it) } })
            o.put("baslikFont", k.headFont); o.put("metinFont", k.bodyFont)
            o.put("logolar", JSONArray().apply { k.logos.forEach { l -> put(JSONObject().apply { put("id", l.id); put("ad", l.name); put("nesneler", DJson.objs(l.objects)) }) } })
            Notebook.atomicWrite(file, o.toString().toByteArray())
        }

        /**
         * Markayı uygular: en çok kullanılan renkler sırayla marka renklerine, en büyük yazılar başlık
         * yazı tipine, diğerleri metin yazı tipine geçer.
         */
        fun apply(layers: List<DLayer>, kit: BrandKit): List<DLayer> {
            val all = layers.flatMap { it.objects }
            val counts = HashMap<Int, Int>()
            for (o in all) {
                if (o.fill.type != FillType.NONE || o.kind == DKind.PEN) counts[o.fill.c1 or 0xFF000000.toInt()] = (counts[o.fill.c1 or 0xFF000000.toInt()] ?: 0) + 1
                if (o.fill.type == FillType.LINEAR || o.fill.type == FillType.RADIAL) counts[o.fill.c2 or 0xFF000000.toInt()] = (counts[o.fill.c2 or 0xFF000000.toInt()] ?: 0) + 1
                if (o.stroke != 0) counts[o.stroke or 0xFF000000.toInt()] = (counts[o.stroke or 0xFF000000.toInt()] ?: 0) + 1
            }
            val ranked = counts.entries.sortedByDescending { it.value }.map { it.key }
            val map = HashMap<Int, Int>()
            if (kit.colors.isNotEmpty()) ranked.forEachIndexed { i, c -> map[c] = kit.colors[i % kit.colors.size] }
            fun m(c: Int) = if (c == 0) 0 else map[c or 0xFF000000.toInt()]?.let { (c and 0xFF000000.toInt()) or (it and 0xFFFFFF) } ?: c
            val texts = all.filter { it.kind == DKind.TEXT }
            val headCut = texts.maxOfOrNull { it.fontSize }?.let { it * 0.75f } ?: 0f
            return layers.map { l ->
                l.copy(objects = l.objects.map { o ->
                    var n = o.copy(fill = o.fill.copy(c1 = m(o.fill.c1), c2 = m(o.fill.c2)), stroke = m(o.stroke))
                    if (o.kind == DKind.TEXT) n = n.copy(font = if (o.fontSize >= headCut) kit.headFont else kit.bodyFont)
                    n
                })
            }
        }
    }
}
