package com.hydrabon.murekkep.piksel

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.hydrabon.murekkep.BuildConfig
import com.hydrabon.murekkep.Library
import java.io.File

/*
 * Pixel+ dosyaları ve ilerleme (Android tarafı).
 * Projeler: Belgeler/Mürekkep/Pixel+/ (Library.root altında; izin yoksa uygulama klasörü), <ad>.hrnpix.
 *   Rehber/ ve Çizim Okulu/ alt klasörleri rehber ve ödev tuvalleri için. Oyun paleti: Pixel+/oyun-paleti.hex.
 *   "Oyuna gönder" çıktısı ayrıca Pixel+/Çıktı/<ad>.png + <ad>.json olarak cihazda kalır.
 * İlerleme (ders kartı, bitti/gönderildi, rehber adımı) ve Aktar oturum çerezi: uygulamanın kendi ayarları ("pikselplus").
 * İçerik: assets/pixel/{dersler,rehber,ornekler}; Aktar'dan inen yeni paket filesDir/pixel/ altına, aynı adla gelen önce okunur.
 */
/**
 * .hrnpix yazımı ve okuması (saf Kotlin; birim testinde de çalışır).
 * Bütün yazımlar tek iş parçacığında, sırayla: eş zamanlı iki kayıt dosyayı bozamaz, eski kayıt yenisinin üstüne yazılamaz.
 * Okuma, sırada bekleyen yazımların bitmesini bekler: editörden çıkınca kuyruğa giren son kayıt bitmeden dosya yeniden
 * açılırsa (ya da tam o sırada dosya .yedek'e taşınmışken) eski kayıt okunuyor, son katman değişiklikleri kayboluyordu.
 */
class SiraliKayit {
    private val yazici = java.util.concurrent.Executors.newSingleThreadExecutor { r -> Thread(r, IP_ADI).apply { isDaemon = true } }

    fun yedek(f: File) = File(f.parentFile, "." + f.name + ".yedek")

    private fun yaz(metin: String, f: File) {
        f.parentFile?.mkdirs()
        val tmp = File(f.parentFile, "." + f.name + ".yaziliyor")
        // diske gerçekten yazılsın (ani kapanmada 0 baytlık dosya kalmasın)
        java.io.FileOutputStream(tmp).use { o -> o.write(metin.toByteArray()); o.fd.sync() }
        if (f.exists()) { val y = yedek(f); y.delete(); f.renameTo(y) }
        if (!tmp.renameTo(f)) { tmp.copyTo(f, overwrite = true); tmp.delete() }
    }

    fun sirala(metin: String, f: File, sonra: ((Throwable?) -> Unit)? = null) {
        yazici.execute { val r = runCatching { yaz(metin, f) }; sonra?.invoke(r.exceptionOrNull()) }
    }

    fun kaydet(metin: String, f: File) { yazici.submit { yaz(metin, f) }.get() }

    /** Sırada bekleyen yazımlar bitene kadar bekler (kayıt iş parçacığının kendisinden çağrılırsa beklemez). */
    fun bekle() { if (Thread.currentThread().name != IP_ADI) yazici.submit {}.get() }

    fun ac(f: File): PikselProje {
        bekle()
        return try { PikselProje.ac(f.readText()) } catch (e: Exception) {
            yedek(f).takeIf { it.isFile }?.let { runCatching { PikselProje.ac(it.readText()) }.getOrNull() } ?: throw e
        }
    }

    private companion object { const val IP_ADI = "pixel-kayit" }
}

object PikselDepo {
    private val ctx: Context get() = Library.appContext
    private val sp get() = ctx.getSharedPreferences("pikselplus", Context.MODE_PRIVATE)

    val kok: File get() = File(Library.root, "Pixel+").also { it.mkdirs() }
    val rehberKlasoru: File get() = File(kok, "Rehber").also { it.mkdirs() }
    val okulKlasoru: File get() = File(kok, "Çizim Okulu").also { it.mkdirs() }
    val ciktiKlasoru: File get() = File(kok, "Çıktı").also { it.mkdirs() }
    private val oyunPaletiDosyasi get() = File(kok, "oyun-paleti.hex")
    private val inenKok get() = File(ctx.filesDir, "pixel")

    fun pikselMi(f: File) = f.isFile && f.name.endsWith(PIKSEL_UZANTI, ignoreCase = true)
    fun gorunenAd(f: File) = f.name.removeSuffix(PIKSEL_UZANTI)

    // ------------------------------------------------------------ projeler
    fun projeler(): List<File> = kok.walkTopDown().onEnter { !it.name.startsWith(".") && it.name != "Çıktı" }
        .filter { pikselMi(it) && !it.name.startsWith(".") }.sortedByDescending { it.lastModified() }.toList()

    private val kayit = SiraliKayit()

    /** Sıradaki kayıtlar bitince okur; bozuk ya da boş dosyada (yarıda kalmış yazım) bir önceki kaydın yedeğine düşer. */
    fun ac(f: File): PikselProje = kayit.ac(f)

    /** Metni sıraya koyar (çağıran iş parçacığında üretilmiş olmalı); [sonra] kayıt iş parçacığında çağrılır. */
    fun kaydetSirayla(metin: String, f: File, sonra: ((Throwable?) -> Unit)? = null) = kayit.sirala(metin, f, sonra)

    /** Eş zamanlı kayıt: metin burada üretilir, yazım sıradaki öncekiler bitince yapılır ve beklenir. */
    fun kaydet(p: PikselProje, f: File) = kayit.kaydet(p.kaydetMetin(), f)

    /** Klasörde bu adla yeni (çakışmayan) dosya. */
    fun yeniDosya(ad: String, klasor: File = kok): File {
        val temel = Library.safeName(ad)
        var f = File(klasor, temel + PIKSEL_UZANTI)
        var i = 2
        while (f.exists()) f = File(klasor, "$temel ($i)$PIKSEL_UZANTI").also { i++ }
        return f
    }

    fun yeniProje(p: PikselProje, klasor: File = kok): File = yeniDosya(p.ad, klasor).also { kaydet(p, it) }

    // ------------------------------------------------------------ oyun paleti
    fun oyunPaleti(): List<Int> = runCatching { HexPalet.oku(oyunPaletiDosyasi.readText()).drop(1) }.getOrNull()?.takeIf { it.isNotEmpty() }
        ?: HexPalet.VARSAYILAN.also { runCatching { oyunPaletiKaydet(it) } }

    fun oyunPaletiKaydet(renkler: List<Int>) { oyunPaletiDosyasi.writeText(HexPalet.yaz(renkler)) }

    // ------------------------------------------------------------ ilerleme
    fun dersKart(id: String) = sp.getInt("ders:$id:kart", 0)
    fun dersKartSec(id: String, i: Int) = sp.edit().putInt("ders:$id:kart", i).apply()
    fun dersBitti(id: String) = sp.getBoolean("ders:$id:bitti", false)
    fun dersBittiSec(id: String, b: Boolean) = sp.edit().putBoolean("ders:$id:bitti", b).apply()
    fun odevGonderildi(id: String) = sp.getBoolean("ders:$id:gonderildi", false)
    fun odevGonderildiSec(id: String) = sp.edit().putBoolean("ders:$id:gonderildi", true).apply()
    fun dersSifirla(id: String) = sp.edit().remove("ders:$id:kart").remove("ders:$id:bitti").apply()

    fun rehberAdim(id: String) = sp.getInt("rehber:$id:adim", 0)
    fun rehberAdimSec(id: String, i: Int) = sp.edit().putInt("rehber:$id:adim", i).apply()
    fun rehberGecen(id: String): Set<Int> = sp.getString("rehber:$id:gecen", "")!!.split(',').mapNotNull { it.toIntOrNull() }.toSet()
    fun rehberGecti(id: String, adim: Int) = sp.edit().putString("rehber:$id:gecen", (rehberGecen(id) + adim).sorted().joinToString(",")).apply()
    fun rehberGonderildi(id: String) = sp.getBoolean("rehber:$id:gonderildi", false)
    fun rehberGonderildiSec(id: String) = sp.edit().putBoolean("rehber:$id:gonderildi", true).apply()
    fun rehberDosyasi(id: String): File? = sp.getString("rehber:$id:dosya", null)?.let(::File)?.takeIf { it.isFile }
    fun rehberDosyasiSec(id: String, f: File) = sp.edit().putString("rehber:$id:dosya", f.absolutePath).apply()
    fun rehberSifirla(id: String) = sp.edit().remove("rehber:$id:adim").remove("rehber:$id:gecen").remove("rehber:$id:gonderildi").remove("rehber:$id:dosya").apply()
    fun odevDosyasi(id: String): File? = sp.getString("ders:$id:dosya", null)?.let(::File)?.takeIf { it.isFile }
    fun odevDosyasiSec(id: String, f: File) = sp.edit().putString("ders:$id:dosya", f.absolutePath).apply()

    /** "Oyuna gönder" sürümü: aynı adla her gönderimde bir artar. */
    fun sonrakiSurum(ad: String): Int { val s = sp.getInt("surum:$ad", 0) + 1; sp.edit().putInt("surum:$ad", s).apply(); return s }

    // ------------------------------------------------------------ içerik
    private fun okuMetin(yol: String): String? {
        File(inenKok, yol).takeIf { it.isFile }?.let { return it.readText() }
        return runCatching { ctx.assets.open("pixel/$yol").bufferedReader().use { it.readText() } }.getOrNull()
    }

    private fun adlar(klasor: String): Set<String> {
        val s = sortedSetOf<String>()
        runCatching { ctx.assets.list("pixel/$klasor") }.getOrNull()?.let { s += it }
        File(inenKok, klasor).list()?.let { s += it }
        return s
    }

    @Volatile private var derslerOnbellek: List<Ders>? = null
    @Volatile private var rehberOnbellek: List<Rehber>? = null

    fun dersler(): List<Ders> = derslerOnbellek ?: adlar("dersler").filter { it.endsWith(".json") }
        .mapNotNull { n -> okuMetin("dersler/$n")?.let { runCatching { Icerik.ders(it) }.getOrNull() } }
        .sortedBy { it.sira }.also { derslerOnbellek = it }

    fun rehberler(): List<Rehber> = rehberOnbellek ?: adlar("rehber").filter { it.endsWith(".json") }
        .mapNotNull { n -> okuMetin("rehber/$n")?.let { runCatching { Icerik.rehber(it) }.getOrNull() } }
        .sortedBy { it.sira }.also { rehberOnbellek = it }

    fun ders(id: String) = dersler().firstOrNull { it.id == id }
    fun rehber(id: String) = rehberler().firstOrNull { it.id == id }

    class Ornek(val bitmap: Bitmap, val meta: OrnekMeta) {
        val kareSayisi get() = (bitmap.width / meta.kareW).coerceAtLeast(1)
    }

    private val ornekOnbellek = HashMap<String, Ornek>()

    fun ornek(ad: String): Ornek? = synchronized(ornekOnbellek) {
        ornekOnbellek[ad] ?: run {
            val meta = okuMetin("ornekler/$ad.json")?.let { runCatching { Icerik.ornekMeta(it) }.getOrNull() } ?: return null
            val opt = BitmapFactory.Options().apply { inScaled = false; inPremultiplied = true }
            val bm = File(inenKok, "ornekler/$ad.png").takeIf { it.isFile }?.let { BitmapFactory.decodeFile(it.absolutePath, opt) }
                ?: runCatching { ctx.assets.open("pixel/ornekler/$ad.png").use { BitmapFactory.decodeStream(it, null, opt) } }.getOrNull()
                ?: return null
            Ornek(bm, meta).also { ornekOnbellek[ad] = it }
        }
    }

    /** "Parmakla da çiz" (yalnız Pixel+; Pen+ ayarına dokunmaz). Kapalıyken parmak kaydırır, kalem çizer. */
    private val parmakDurum by lazy { androidx.compose.runtime.mutableStateOf(sp.getBoolean("parmakCizer", false)) }
    var parmakCizer: Boolean
        get() = parmakDurum.value
        set(v) { parmakDurum.value = v; sp.edit().putBoolean("parmakCizer", v).apply() }

    /** Editördeki sağ panel (Katman/Animasyon/Ders...) açık mı; kapatınca tuval genişler. Son durum hatırlanır. */
    private val panelDurum by lazy { androidx.compose.runtime.mutableStateOf(sp.getBoolean("panelAcik", true)) }
    var panelAcik: Boolean
        get() = panelDurum.value
        set(v) { if (panelDurum.value != v) { panelDurum.value = v; sp.edit().putBoolean("panelAcik", v).apply() } }

    // ------------------------------------------------------------ Aktar
    var aktarCerezi: String?
        get() = sp.getString("aktarCerez", null)
        set(v) { sp.edit().apply { if (v == null) remove("aktarCerez") else putString("aktarCerez", v) }.apply() }

    fun istemci() = AktarIstemcisi(BuildConfig.GUNCELLEME_TABAN)

    /** Aktar'daki "Çizim Okulu" klasöründen yeni ders paketini indirir; kaç dosya indiğini döndürür. */
    fun dersPaketiIndir(cerez: String): Int {
        val ist = istemci()
        val ogeler = ist.liste(cerez).filter { it.klasor == AktarIstemcisi.KLASOR_DERS && (it.ad.endsWith(".json") || it.ad.endsWith(".png")) }
        var n = 0
        for (o in ogeler) {
            val ad = o.ad.substringAfterLast('/').substringAfterLast('\\')
            if (!ad.matches(Regex("[a-z0-9-]+\\.(json|png)"))) continue
            val veri = ist.indir(cerez, o.id)
            val alt = when {
                ad.endsWith(".png") -> "ornekler"
                else -> {
                    val m = runCatching { Json.nesne(veri.toString(Charsets.UTF_8)) }.getOrNull() ?: continue
                    when { m.containsKey("kartlar") -> "dersler"; m.containsKey("adimlar") -> "rehber"; else -> "ornekler" }
                }
            }
            File(inenKok, alt).mkdirs()
            File(inenKok, "$alt/$ad").writeBytes(veri)
            n++
        }
        derslerOnbellek = null; rehberOnbellek = null
        synchronized(ornekOnbellek) { ornekOnbellek.clear() }
        return n
    }

    /** Sprite sheet + JSON üretir, Çıktı klasörüne yazar; [klasor] verilirse Aktar'a da yükler. Döner: yerel dosyalar. */
    fun ciktiUret(p: PikselProje, ad: String): Pair<File, File> {
        val dosyaAdi = Cikti.dosyaAdi(ad)
        val s = Cikti.spriteSayfasi(p, dosyaAdi, sonrakiSurum(dosyaAdi))
        val png = File(ciktiKlasoru, "$dosyaAdi.png").also { it.writeBytes(s.png) }
        val json = File(ciktiKlasoru, "$dosyaAdi.json").also { it.writeText(s.json) }
        return png to json
    }

    fun aktaraYukle(cerez: String, dosyalar: List<File>, klasor: String) {
        val ist = istemci()
        for (f in dosyalar) {
            val tur = when (f.extension.lowercase()) { "png" -> "image/png"; "json" -> "application/json"; else -> "application/octet-stream" }
            ist.yukle(cerez, f.name, tur, klasor, f.readBytes())
        }
    }
}
