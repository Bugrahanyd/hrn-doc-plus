package com.hydrabon.murekkep.piksel

/*
 * Çizim Okulu ve rehberli karakter içeriği: assets/pixel/{dersler,rehber,ornekler} JSON'larını okur (saf Kotlin).
 * İçerik koda gömülmez; tools/piksel-ornekler/uret.mjs üretir, yeni ders paketi Aktar'dan da gelebilir.
 */

class Soru(val soru: String, val secenekler: List<String>, val dogru: Int, val aciklama: String)

class Kart(val baslik: String, val metin: List<String>, val ornek: String, val soru: Soru?)

class Odev(
    val baslik: String, val metin: List<String>, val ad: String,
    val genislik: Int, val yukseklik: Int, val tur: String,
    val kareSayisi: Int, val sureMs: Int, val etiketler: List<Etiket>,
    val kontrol: KontrolKurali,
)

class Ders(
    val id: String, val sira: Int, val baslik: String, val hedef: String,
    val kartlar: List<Kart>, val prova: Soru?, val odev: Odev?, val kaynak: String,
)

class RehberAdim(val id: String, val baslik: String, val yonerge: String, val tarif: String, val ornek: String, val kontrol: KontrolKurali)

class Rehber(
    val id: String, val sira: Int, val karakter: String, val zorluk: String,
    val genislik: Int, val yukseklik: Int, val renkSiniri: Int, val ozet: String, val ornekAd: String,
    val adimlar: List<RehberAdim>,
)

/** Örnek animasyonun JSON'u (sprite sheet tek satır). */
class OrnekMeta(val kareW: Int, val kareH: Int, val sureMs: List<Int>, val dongu: Boolean, val kareAdlari: List<String>)

object Icerik {
    private fun soru(m: Map<String, Any?>?): Soru? {
        m ?: return null
        val s = m.diziAl("secenekler").mapNotNull { it as? String }
        if (s.isEmpty()) return null
        return Soru(m.dizgiAl("soru"), s, m.sayiAl("dogru").coerceIn(0, s.size - 1), m.dizgiAl("aciklama"))
    }

    private fun metinler(v: Any?): List<String> = when (v) {
        is String -> listOf(v)
        is List<*> -> v.mapNotNull { it as? String }
        else -> emptyList()
    }

    fun ders(metin: String): Ders {
        val m = Json.nesne(metin)
        val kartlar = m.diziAl("kartlar").nesneler().map { k ->
            Kart(k.dizgiAl("baslik"), metinler(k["metin"]), k.dizgiAl("ornek"), soru(k.nesneAl("soru")))
        }
        val odev = m.nesneAl("odev")?.let { o ->
            val w = o.sayiAl("genislik", 32).coerceIn(1, 1024); val h = o.sayiAl("yukseklik", w).coerceIn(1, 1024)
            Odev(
                o.dizgiAl("baslik", "Ödev"), metinler(o["metin"]), o.dizgiAl("ad", "odev"), w, h, o.dizgiAl("tur", "karakter"),
                o.sayiAl("kareSayisi", 1).coerceIn(1, EN_FAZLA_KARE), o.sayiAl("sureMs", 120).coerceIn(10, 10_000),
                o.diziAl("etiketler").nesneler().map { e -> Etiket(e.dizgiAl("ad", "bekle"), e.sayiAl("ilk"), e.sayiAl("son", e.sayiAl("ilk")), e.mantikAl("dongu", true)) },
                KontrolKurali.oku(o.nesneAl("kontrol"), w, h),
            )
        }
        return Ders(m.dizgiAl("id"), m.sayiAl("sira"), m.dizgiAl("baslik"), m.dizgiAl("hedef"), kartlar, soru(m.nesneAl("prova")), odev, m.dizgiAl("kaynak"))
    }

    fun rehber(metin: String): Rehber {
        val m = Json.nesne(metin)
        val w = m.sayiAl("genislik", 32); val h = m.sayiAl("yukseklik", w)
        return Rehber(
            m.dizgiAl("id"), m.sayiAl("sira"), m.dizgiAl("karakter"), m.dizgiAl("zorluk"), w, h, m.sayiAl("renkSiniri", 8),
            m.dizgiAl("ozet"), m.dizgiAl("ornekAd"),
            m.diziAl("adimlar").nesneler().map { a ->
                RehberAdim(a.dizgiAl("id"), a.dizgiAl("baslik"), a.dizgiAl("yonerge"), a.dizgiAl("tarif"), a.dizgiAl("ornek"), KontrolKurali.oku(a.nesneAl("kontrol"), w, h))
            },
        )
    }

    fun ornekMeta(metin: String): OrnekMeta {
        val m = Json.nesne(metin)
        val anim = m.diziAl("animasyonlar").nesneler()
        val sure = anim.flatMap { it.diziAl("sureMs").sayilar() }
        return OrnekMeta(
            m.sayiAl("kareGenislik", 16), m.sayiAl("kareYukseklik", 16), sure,
            anim.firstOrNull()?.mantikAl("dongu", true) ?: true,
            m.diziAl("kareAdlari").mapNotNull { it as? String },
        )
    }

    /** Ödev için doğru ölçüde, etiketli boş tuval. */
    fun odevProjesi(d: Ders, o: Odev, palet: List<Int>): PikselProje {
        val p = PikselProje.yeni(o.baslik, o.genislik, o.yukseklik, palet)
        p.tur = o.tur
        p.kareler[0].sureMs = o.sureMs
        while (p.kareler.size < o.kareSayisi) p.kareEkle(sureMs = o.sureMs)
        for (e in o.etiketler) if (e.ilk in p.kareler.indices) p.etiketler += Etiket(e.ad, e.ilk, e.son.coerceIn(e.ilk, p.kareler.size - 1), e.dongu)
        p.gorev = "ders:${d.id}"
        return p
    }

    /** Palet adımı olan rehberde palet tek koyu renkle başlar (kullanıcı kendisi kurar), yoksa oyun paletiyle. */
    fun rehberProjesi(r: Rehber, oyunPaleti: List<Int>): PikselProje {
        val paletAdimi = r.adimlar.any { it.kontrol.paletRenk != null }
        val p = PikselProje.yeni(r.karakter, r.genislik, r.yukseklik, if (paletAdimi) listOf(0xFF2A2433.toInt()) else oyunPaleti)
        p.gorev = "rehber:${r.id}"
        p.kareler[0].sureMs = 150
        return p
    }
}
