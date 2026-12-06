package com.hydrabon.murekkep.piksel

/*
 * Rehberli karakter adımlarının ve ödevlerin "Kontrol et" denetimi (saf Kotlin, birim testli).
 * Kurallar ders/rehber JSON'undaki "kontrol" nesnesinden gelir (tools/piksel-ornekler/icerik.mjs):
 *   enFazlaRenk, enAzRenk, tekRenk, boy [enAz, enÇok], yetim "hata|uyari|yok", ciftHat, bosAlan "hata|uyari|yok",
 *   kareSayisi [enAz, enÇok], sureMs [enAz, enÇok], farkliKareler, paletRenk [enAz, enÇok], halkaEnAzRenk.
 * Tuval ölçüsü her zaman denetlenir. İz katmanları (Fotoğraftan piksel) denetime girmez.
 */

enum class Seviye { TAMAM, UYARI, HATA }

/** [pikseller]: işaretlenecek yerler, her biri (kare, x, y). */
class Madde(val seviye: Seviye, val metin: String, val pikseller: List<IntArray> = emptyList())

class KontrolSonucu(val maddeler: List<Madde>) {
    val gecti get() = maddeler.none { it.seviye == Seviye.HATA }
    val isaretler: List<IntArray> get() = maddeler.filter { it.seviye != Seviye.TAMAM }.flatMap { it.pikseller }
}

class KontrolKurali(
    val genislik: Int? = null,
    val yukseklik: Int? = null,
    val enFazlaRenk: Int? = null,
    val enAzRenk: Int? = null,
    val tekRenk: Boolean = false,
    val boy: IntRange? = null,
    val yetim: Seviye = Seviye.UYARI,
    val ciftHat: Boolean = false,
    val bosAlan: Seviye = Seviye.TAMAM,
    val kareSayisi: IntRange? = null,
    val sureMs: IntRange? = null,
    val farkliKareler: Boolean = false,
    val paletRenk: IntRange? = null,
    val halkaEnAzRenk: Int? = null,
) {
    companion object {
        /** JSON "kontrol" nesnesinden. TAMAM seviyesi = denetim kapalı. */
        fun oku(m: Map<String, Any?>?, genislik: Int? = null, yukseklik: Int? = null): KontrolKurali {
            m ?: return KontrolKurali(genislik, yukseklik)
            fun aralik(k: String): IntRange? = when (val v = m[k]) {
                is Number -> v.toInt()..v.toInt()
                is List<*> -> v.sayilar().takeIf { it.size == 2 }?.let { it[0]..it[1] }
                else -> null
            }
            fun seviye(k: String, v: Seviye) = when (m[k]) { "hata" -> Seviye.HATA; "uyari" -> Seviye.UYARI; "yok" -> Seviye.TAMAM; else -> v }
            return KontrolKurali(
                genislik, yukseklik,
                m.sayiYoksaNull("enFazlaRenk"), m.sayiYoksaNull("enAzRenk"), m.mantikAl("tekRenk"), aralik("boy"),
                seviye("yetim", Seviye.UYARI), m.mantikAl("ciftHat"), seviye("bosAlan", Seviye.TAMAM),
                aralik("kareSayisi"), aralik("sureMs"), m.mantikAl("farkliKareler"), aralik("paletRenk"), m.sayiYoksaNull("halkaEnAzRenk"),
            )
        }
    }
}

object Kontrol {
    private val K4 = arrayOf(intArrayOf(-1, 0), intArrayOf(1, 0), intArrayOf(0, -1), intArrayOf(0, 1))
    private val K8 = K4 + arrayOf(intArrayOf(-1, -1), intArrayOf(1, -1), intArrayOf(-1, 1), intArrayOf(1, 1))
    private const val EN_FAZLA_ISARET = 40

    fun calistir(p: PikselProje, k: KontrolKurali): KontrolSonucu {
        val l = ArrayList<Madde>()
        val w = p.w; val h = p.h
        if ((k.genislik != null && k.genislik != w) || (k.yukseklik != null && k.yukseklik != h)) {
            l += Madde(Seviye.HATA, "Tuval ${w}x$h; bu adım ${k.genislik ?: w}x${k.yukseklik ?: h} istiyor. Doğru ölçüde yeni tuval aç.")
            return KontrolSonucu(l)
        }
        val kareler = p.kareler.indices.map { p.birlesik(it) }
        val opakVar = kareler.any { c -> c.any { it ushr 24 != 0 } }

        // palet (çizim gerekmeyen adım)
        k.paletRenk?.let { r ->
            val n = p.palet.count { it != SAYDAM }
            l += when {
                n < r.first -> Madde(Seviye.HATA, "Palette $n renk var; en az ${r.first} renk ekle.")
                n > r.last -> Madde(Seviye.HATA, "Palette $n renk var; en çok ${r.last} olmalı. Fazlasını sil.")
                else -> Madde(Seviye.TAMAM, "Palet: $n renk.")
            }
        }
        val cizimGerekli = k.enFazlaRenk != null || k.enAzRenk != null || k.tekRenk || k.boy != null || k.ciftHat ||
            k.kareSayisi != null || k.farkliKareler || k.halkaEnAzRenk != null || k.paletRenk == null
        if (cizimGerekli && !opakVar) {
            l += Madde(Seviye.HATA, "Tuval boş. Önce çiz.")
            return KontrolSonucu(l)
        }

        // kare sayısı ve süreler
        k.kareSayisi?.let { r ->
            val n = p.kareler.size
            l += when {
                n < r.first -> Madde(Seviye.HATA, "$n kare var; ${aralikYazi(r)} kare olmalı. Alttaki şeritten kare ekle (kopyala).")
                n > r.last -> Madde(Seviye.HATA, "$n kare var; ${aralikYazi(r)} kare olmalı. Fazla kareyi sil.")
                else -> Madde(Seviye.TAMAM, "Kare sayısı: $n.")
            }
        }
        k.sureMs?.let { r ->
            val disarida = p.kareler.withIndex().filter { it.value.sureMs !in r }
            l += if (disarida.isEmpty()) Madde(Seviye.TAMAM, "Kare süreleri ${r.first}-${r.last} ms arasında.")
            else Madde(Seviye.HATA, "Kare ${disarida.joinToString { (it.index + 1).toString() }}: süre ${disarida.first().value.sureMs} ms; ${r.first}-${r.last} ms arası olmalı.")
        }
        if (k.farkliKareler && kareler.size > 1) {
            val ayni = (1 until kareler.size).filter { kareler[it].contentEquals(kareler[it - 1]) }
            l += if (ayni.isEmpty()) Madde(Seviye.TAMAM, "Kareler birbirinden farklı.")
            else Madde(Seviye.HATA, "Kare ${ayni.joinToString { "$it ve ${it + 1}" }} birbirinin aynısı. Birinde bir şeyi oynat (ör. 1 px aşağı).")
        }

        // renkler
        val renkler = HashSet<Int>()
        for (c in kareler) for (v in c) if (v ushr 24 != 0) renkler += v
        k.enFazlaRenk?.let { s ->
            l += if (renkler.size > s) Madde(Seviye.HATA, "${renkler.size} renk kullandın; sınır $s. Birbirine yakın renkleri birleştir.")
            else Madde(Seviye.TAMAM, "Renk sayısı: ${renkler.size} (sınır $s).")
        }
        k.enAzRenk?.let { s ->
            if (renkler.size < s) l += Madde(Seviye.HATA, "${renkler.size} renk kullandın; bu adımda en az $s renk gerekiyor.")
        }
        if (k.tekRenk) {
            l += if (renkler.size > 1) {
                val ana = enCok(kareler[0])
                Madde(Seviye.HATA, "Siluet tek renk olmalı; ${renkler.size} renk var. Hepsini tek renge boya.", farkliPikseller(kareler, ana, w))
            } else Madde(Seviye.TAMAM, "Siluet tek renk.")
        }

        // boy (ilk kare ya da her kare)
        k.boy?.let { r ->
            val yanlis = ArrayList<String>()
            for ((i, c) in kareler.withIndex()) {
                val b = kutu(c, w, h) ?: continue
                val boy = b[3] - b[1] + 1
                if (boy !in r) yanlis += "kare ${i + 1}: $boy px"
            }
            l += if (yanlis.isEmpty()) Madde(Seviye.TAMAM, "Boy ${r.first}-${r.last} px arasında.")
            else Madde(Seviye.HATA, "Boy ${r.first}-${r.last} px olmalı (${yanlis.take(3).joinToString()}).")
        }

        // yetim piksel
        if (k.yetim != Seviye.TAMAM) {
            val y = ArrayList<IntArray>()
            for ((i, c) in kareler.withIndex()) for (p0 in yetimler(c, w, h)) y += intArrayOf(i, p0 % w, p0 / w)
            l += if (y.isEmpty()) Madde(Seviye.TAMAM, "Yetim piksel yok.")
            else Madde(k.yetim, "${y.size} yetim piksel (komşusunda aynı renk olmayan tek piksel). Göz parıltısı gibi bilerek koyduysan sorun değil; değilse sil ya da kümeye bağla.", y.take(EN_FAZLA_ISARET))
        }

        // dış hat
        if (k.ciftHat && kareler.any { !hatVarMi(it, w, h) }) {
            l += Madde(Seviye.HATA, "Dış hat yok gibi: çizimin çevresini koyu bir renkle 1 px çiz.")
        } else if (k.ciftHat) {
            val blok = ArrayList<IntArray>(); val lk = ArrayList<IntArray>()
            for ((i, c) in kareler.withIndex()) {
                val (b, ll) = ciftHat(c, w, h)
                b.forEach { blok += intArrayOf(i, it % w, it / w) }
                ll.forEach { lk += intArrayOf(i, it % w, it / w) }
            }
            if (blok.isNotEmpty()) l += Madde(Seviye.HATA, "Dış hat bazı yerlerde 2 px kalın (2x2 aynı renk blok). Hattı 1 px'e incelt.", blok.take(EN_FAZLA_ISARET))
            if (lk.isNotEmpty()) l += Madde(Seviye.UYARI, "Dış hatta ${lk.size} L köşe var (köşede fazladan piksel). Eğrilerde köşe pikselini silmek çizgiyi inceltir.", lk.take(EN_FAZLA_ISARET))
            if (blok.isEmpty() && lk.isEmpty()) l += Madde(Seviye.TAMAM, "Dış hat 1 px ve temiz.")
        }
        k.halkaEnAzRenk?.let { s ->
            val n = halkaRenkleri(kareler[0], w, h).size
            l += if (n < s) Madde(Seviye.HATA, "Dış hatta $n renk var; seçici dış hat (ışık alan yerde hattı açmak) için en az $s renk kullan.")
            else Madde(Seviye.TAMAM, "Seçici dış hat: hatta $n renk.")
        }

        // kapalı boş alan
        if (k.bosAlan != Seviye.TAMAM) {
            val b = ArrayList<IntArray>()
            for ((i, c) in kareler.withIndex()) for (p0 in kapaliBosluklar(c, w, h)) b += intArrayOf(i, p0 % w, p0 / w)
            l += if (b.isEmpty()) Madde(Seviye.TAMAM, "Kapalı boş alan yok.")
            else Madde(k.bosAlan, "İçeride boş kalmış ${b.size} piksel var (çizimin içinde saydam delik). Kovayla doldur.", b.take(EN_FAZLA_ISARET))
        }
        return KontrolSonucu(l)
    }

    private fun aralikYazi(r: IntRange) = if (r.first == r.last) "${r.first}" else "${r.first}-${r.last}"

    private fun enCok(c: IntArray): Int {
        val say = HashMap<Int, Int>()
        for (v in c) if (v ushr 24 != 0) say[v] = (say[v] ?: 0) + 1
        return say.maxByOrNull { it.value }?.key ?: 0
    }

    private fun farkliPikseller(kareler: List<IntArray>, ana: Int, w: Int): List<IntArray> {
        val l = ArrayList<IntArray>()
        for ((i, c) in kareler.withIndex()) for (p in c.indices) if (c[p] ushr 24 != 0 && c[p] != ana && l.size < EN_FAZLA_ISARET) l += intArrayOf(i, p % w, p / w)
        return l
    }

    /** Opak piksellerin sınırı [x0, y0, x1, y1] ya da null. */
    fun kutu(c: IntArray, w: Int, h: Int): IntArray? {
        var x0 = w; var y0 = h; var x1 = -1; var y1 = -1
        for (y in 0 until h) for (x in 0 until w) if (c[y * w + x] ushr 24 != 0) { if (x < x0) x0 = x; if (x > x1) x1 = x; if (y < y0) y0 = y; if (y > y1) y1 = y }
        return if (x1 < 0) null else intArrayOf(x0, y0, x1, y1)
    }

    private fun al(c: IntArray, w: Int, h: Int, x: Int, y: Int) = if (x in 0 until w && y in 0 until h) c[y * w + x] else 0

    /** 8 komşusunda aynı renk olmayan opak piksellerin indeksleri. */
    fun yetimler(c: IntArray, w: Int, h: Int): List<Int> {
        val l = ArrayList<Int>()
        for (y in 0 until h) for (x in 0 until w) {
            val v = c[y * w + x]
            if (v ushr 24 == 0) continue
            if (K8.none { al(c, w, h, x + it[0], y + it[1]) == v }) l += y * w + x
        }
        return l
    }

    private fun halkada(c: IntArray, w: Int, h: Int, x: Int, y: Int): Boolean =
        al(c, w, h, x, y) ushr 24 != 0 && K4.any { al(c, w, h, x + it[0], y + it[1]) ushr 24 == 0 }

    fun halkaRenkleri(c: IntArray, w: Int, h: Int): Set<Int> {
        val s = HashSet<Int>()
        for (y in 0 until h) for (x in 0 until w) if (halkada(c, w, h, x, y)) s += c[y * w + x]
        return s
    }

    /**
     * Dış hat denetimi. Hat rengi = dış halkada (saydama değen piksellerde) en çok kullanılan renk.
     * Döner: (2x2 hat bloklarının sol üst indeksleri, L köşe pikselleri).
     */
    fun ciftHat(c: IntArray, w: Int, h: Int): Pair<List<Int>, List<Int>> {
        val say = HashMap<Int, Int>()
        for (y in 0 until h) for (x in 0 until w) if (halkada(c, w, h, x, y)) { val v = c[y * w + x]; say[v] = (say[v] ?: 0) + 1 }
        val hat = say.maxByOrNull { it.value }?.key ?: return emptyList<Int>() to emptyList()
        fun hatMi(x: Int, y: Int) = al(c, w, h, x, y) == hat
        val blok = ArrayList<Int>(); val lk = ArrayList<Int>()
        for (y in 0 until h) for (x in 0 until w) {
            if (hatMi(x, y) && hatMi(x + 1, y) && hatMi(x, y + 1) && hatMi(x + 1, y + 1) &&
                (halkada(c, w, h, x, y) || halkada(c, w, h, x + 1, y) || halkada(c, w, h, x, y + 1) || halkada(c, w, h, x + 1, y + 1))) blok += y * w + x
            if (!hatMi(x, y) || !halkada(c, w, h, x, y)) continue
            fun es(dx: Int, dy: Int) = hatMi(x + dx, y + dy) && halkada(c, w, h, x + dx, y + dy)
            val yat = (if (es(-1, 0)) 1 else 0) + (if (es(1, 0)) 1 else 0)
            val dik = (if (es(0, -1)) 1 else 0) + (if (es(0, 1)) 1 else 0)
            // L köşe: hem yatay hem dikey komşusu hat; bu piksel olmadan da çizgi (çapraz) bağlı kalır
            if (yat == 1 && dik == 1) lk += y * w + x
        }
        return blok to lk
    }

    /** Dış halkanın baskın rengi çoğunlukla halkada mı (hat) yoksa içi de dolduruyor mu (hat yok)? */
    fun hatVarMi(c: IntArray, w: Int, h: Int): Boolean {
        val say = HashMap<Int, Int>()
        for (y in 0 until h) for (x in 0 until w) if (halkada(c, w, h, x, y)) { val v = c[y * w + x]; say[v] = (say[v] ?: 0) + 1 }
        val (hat, halka) = say.maxByOrNull { it.value }?.toPair() ?: return false
        val toplam = c.count { it == hat }
        return toplam - halka <= halka
    }

    /** Dışarıya (tuval kenarına) 4 yönde bağlı olmayan saydam piksellerin indeksleri. */
    fun kapaliBosluklar(c: IntArray, w: Int, h: Int): List<Int> {
        val dis = BooleanArray(w * h)
        val yigin = IntArray(w * h + 8); var n = 0
        fun ekle(p: Int) { if (!dis[p] && c[p] ushr 24 == 0) { dis[p] = true; yigin[n++] = p } }
        for (x in 0 until w) { ekle(x); ekle((h - 1) * w + x) }
        for (y in 0 until h) { ekle(y * w); ekle(y * w + w - 1) }
        while (n > 0) {
            val p = yigin[--n]; val x = p % w; val y = p / w
            if (x > 0) ekle(p - 1); if (x < w - 1) ekle(p + 1); if (y > 0) ekle(p - w); if (y < h - 1) ekle(p + w)
        }
        val l = ArrayList<Int>()
        for (p in c.indices) if (c[p] ushr 24 == 0 && !dis[p]) l += p
        return l
    }
}
