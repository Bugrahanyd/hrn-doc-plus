package com.hydrabon.murekkep.guncelleme

import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/*
 * Uygulama içi güncelleme: sürüm bilgisini okuma, APK'yı indirme, SHA-256 doğrulama.
 * Saf Kotlin + java.net (Android'e bağlı değil): app/src/test altında yerel bir HTTP sunucusuyla birim testi var.
 * Gönderilen tek şey anahtarlı GET isteğidir; hiçbir kişisel veri gitmez.
 */

/** Sunucudaki yayın: surum.json */
data class SurumBilgisi(
    val versionCode: Long,
    val versionName: String,
    val notlar: String,
    val boyut: Long,
    val sha256: String,
    val at: String,
)

object GuncellemeKurali {
    fun yeniMi(sunucu: Long, mevcut: Long) = sunucu > mevcut

    fun gecerliSha(s: String) = s.length == 64 && s.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }

    /** surum.json'u çözer; zorunlu alanlar (versionCode, versionName, sha256) yoksa ya da bozuksa null. */
    fun cozumle(json: String): SurumBilgisi? {
        val m = runCatching { DuzJson.nesne(json) }.getOrNull() ?: return null
        val kod = when (val v = m["versionCode"]) { is Number -> v.toLong(); is String -> v.toLongOrNull(); else -> null } ?: return null
        val ad = m["versionName"] as? String ?: return null
        val sha = (m["sha256"] as? String)?.lowercase()?.takeIf { gecerliSha(it) } ?: return null
        val boyut = when (val v = m["boyut"]) { is Number -> v.toLong(); is String -> v.toLongOrNull() ?: -1; else -> -1 }
        return SurumBilgisi(kod, ad, m["notlar"] as? String ?: "", boyut, sha, m["at"] as? String ?: "")
    }

    /** Önbellekte saklamak için (cozumle ile geri okunur). */
    fun yaz(b: SurumBilgisi): String = buildString {
        append("{\"versionCode\":").append(b.versionCode)
        append(",\"versionName\":").append(DuzJson.dizgi(b.versionName))
        append(",\"notlar\":").append(DuzJson.dizgi(b.notlar))
        append(",\"boyut\":").append(b.boyut)
        append(",\"sha256\":").append(DuzJson.dizgi(b.sha256))
        append(",\"at\":").append(DuzJson.dizgi(b.at)).append('}')
    }

    fun sha256(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { s ->
            val buf = ByteArray(256 * 1024)
            while (true) { val n = s.read(buf); if (n < 0) break; md.update(buf, 0, n) }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    fun dogrula(f: File, beklenen: String) = f.isFile && sha256(f).equals(beklenen, ignoreCase = true)
}

/** Yalnız düz JSON nesnesi okur (iç içe nesne/dizi atlanır): dizgi, sayı, true/false/null. */
internal object DuzJson {
    fun dizgi(s: String): String = buildString {
        append('"')
        for (c in s) when (c) {
            '"' -> append("\\\""); '\\' -> append("\\\\"); '\n' -> append("\\n"); '\r' -> append("\\r"); '\t' -> append("\\t")
            else -> if (c.code < 0x20) append("\\u%04x".format(c.code)) else append(c)
        }
        append('"')
    }

    fun nesne(s: String): Map<String, Any?> {
        val o = Okuyucu(s)
        o.bosluk(); o.bekle('{')
        val m = LinkedHashMap<String, Any?>()
        o.bosluk()
        if (o.bak() == '}') { o.i++; return m }
        while (true) {
            o.bosluk(); val k = o.dizgi(); o.bosluk(); o.bekle(':'); o.bosluk()
            m[k] = o.deger()
            o.bosluk()
            when (o.al()) { ',' -> continue; '}' -> return m; else -> throw IllegalArgumentException("JSON bozuk") }
        }
    }

    private class Okuyucu(val s: String) {
        var i = 0
        fun bak(): Char = if (i < s.length) s[i] else throw IllegalArgumentException("JSON bitti")
        fun al(): Char = bak().also { i++ }
        fun bekle(c: Char) { if (al() != c) throw IllegalArgumentException("'$c' bekleniyordu") }
        fun bosluk() { while (i < s.length && s[i].isWhitespace()) i++ }
        fun dizgi(): String {
            bekle('"')
            val b = StringBuilder()
            while (true) {
                val c = al()
                when (c) {
                    '"' -> return b.toString()
                    '\\' -> when (val e = al()) {
                        'n' -> b.append('\n'); 'r' -> b.append('\r'); 't' -> b.append('\t'); 'b' -> b.append('\b'); 'f' -> b.append('\u000C')
                        'u' -> { b.append(s.substring(i, i + 4).toInt(16).toChar()); i += 4 }
                        else -> b.append(e)
                    }
                    else -> b.append(c)
                }
            }
        }
        fun deger(): Any? = when (bak()) {
            '"' -> dizgi()
            '{', '[' -> { atla(); null }
            't' -> { kelime("true"); true }
            'f' -> { kelime("false"); false }
            'n' -> { kelime("null"); null }
            else -> {
                val bas = i
                while (i < s.length && (s[i].isDigit() || s[i] in "+-.eE")) i++
                val t = s.substring(bas, i)
                t.toLongOrNull() ?: t.toDoubleOrNull() ?: throw IllegalArgumentException("Sayı bozuk")
            }
        }
        private fun kelime(w: String) { if (!s.startsWith(w, i)) throw IllegalArgumentException("JSON bozuk"); i += w.length }
        private fun atla() {
            var derinlik = 0
            while (true) {
                when (bak()) {
                    '"' -> { dizgi(); continue }
                    '{', '[' -> derinlik++
                    '}', ']' -> { derinlik--; if (derinlik == 0) { i++; return } }
                }
                i++
            }
        }
    }
}

/** Sürüm denetiminin sonucu. */
sealed class DenetimSonucu {
    data class Var(val bilgi: SurumBilgisi) : DenetimSonucu()
    /** Yayın yok (404): kullanıcıya "güncelsin" gibi görünür. */
    data object Yok : DenetimSonucu()
    data class Hata(val mesaj: String) : DenetimSonucu()
}

class IndirmeIptal : IOException("İndirme iptal edildi")
class DogrulamaHatasi(msg: String) : IOException(msg)

/**
 * @param taban sunucu adresi (sonunda / yok), @param anahtar yayın anahtarı (derleme zamanında gelir).
 */
class GuncellemeIstemcisi(private val taban: String, private val anahtar: String, private val kullaniciAjani: String = "HRN-DOC") {
    private fun adres(yol: String) = URL("${taban.trimEnd('/')}/hrndoc/k/$anahtar/$yol")

    private fun baglan(yol: String, basliklar: Map<String, String> = emptyMap()): HttpURLConnection =
        (adres(yol).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
            readTimeout = 20_000
            instanceFollowRedirects = true
            useCaches = false
            setRequestProperty("User-Agent", kullaniciAjani)
            for ((k, v) in basliklar) setRequestProperty(k, v)
        }

    fun surum(): DenetimSonucu = try {
        val c = baglan("surum.json", mapOf("Accept" to "application/json", "Cache-Control" to "no-cache"))
        try {
            when (val kod = c.responseCode) {
                200 -> {
                    val metin = c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
                    GuncellemeKurali.cozumle(metin)?.let { DenetimSonucu.Var(it) } ?: DenetimSonucu.Hata("Sunucudan gelen sürüm bilgisi okunamadı.")
                }
                404 -> DenetimSonucu.Yok
                401, 403 -> DenetimSonucu.Hata("Güncelleme anahtarı kabul edilmedi.")
                else -> DenetimSonucu.Hata("Sunucu yanıt vermedi ($kod).")
            }
        } finally { c.disconnect() }
    } catch (e: IOException) {
        DenetimSonucu.Hata("Sunucuya ulaşılamadı. İnternet bağlantını kontrol et.")
    }

    /**
     * APK'yı [hedef]'e indirir. Yarım kalmış indirme varsa (aynı ETag ile) kaldığı yerden sürer; sunucu desteklemezse baştan.
     * [ilerleme] (inen, toplam) verir. [iptal] true dönerse [IndirmeIptal] fırlatır (yarım dosya sürdürmek için kalır).
     */
    fun indir(hedef: File, ilerleme: (Long, Long) -> Unit = { _, _ -> }, iptal: () -> Boolean = { false }) {
        hedef.parentFile?.mkdirs()
        val etagDosyasi = File(hedef.path + ".etag")
        val mevcut = if (hedef.isFile) hedef.length() else 0L
        val etag = etagDosyasi.takeIf { it.isFile }?.readText()?.trim()?.takeIf { it.isNotEmpty() }
        val basliklar = HashMap<String, String>()
        if (mevcut > 0 && etag != null) { basliklar["Range"] = "bytes=$mevcut-"; basliklar["If-Range"] = etag }
        val c = baglan("apk", basliklar)
        try {
            val kod = c.responseCode
            if (kod == 401 || kod == 403) throw IOException("Güncelleme anahtarı kabul edilmedi.")
            if (kod == 404) throw IOException("Sunucuda indirilecek sürüm yok.")
            if (kod != 200 && kod != 206) throw IOException("İndirme başlamadı ($kod).")
            val surdur = kod == 206
            val bas = if (surdur) mevcut else 0L
            val uzunluk = c.contentLengthLong
            val toplam = if (uzunluk > 0) bas + uzunluk else -1L
            c.getHeaderField("ETag")?.let { etagDosyasi.writeText(it) } ?: etagDosyasi.delete()
            RandomAccessFile(hedef, "rw").use { raf ->
                if (!surdur) raf.setLength(0)
                raf.seek(bas)
                var inen = bas
                c.inputStream.use { inp ->
                    val buf = ByteArray(128 * 1024)
                    var son = 0L
                    while (true) {
                        if (iptal()) throw IndirmeIptal()
                        val n = inp.read(buf)
                        if (n < 0) break
                        raf.write(buf, 0, n)
                        inen += n
                        val simdi = System.nanoTime()
                        if (simdi - son > 100_000_000L) { son = simdi; ilerleme(inen, toplam) }
                    }
                }
                ilerleme(inen, if (toplam > 0) toplam else inen)
                if (toplam > 0 && inen != toplam) throw IOException("İndirme yarım kaldı.")
            }
        } finally { c.disconnect() }
    }

    /**
     * İndirir ve SHA-256'yı doğrular. Tutmazsa: dosya silinir, surum.json bir kez yeniden çekilir (yayın o an değişiyor olabilir)
     * ve baştan indirilir; yine tutmazsa [DogrulamaHatasi]. Dönen bilgi doğrulamada kullanılan (en güncel) yayındır.
     */
    fun indirDogrula(bilgi: SurumBilgisi, hedef: File, ilerleme: (Long, Long) -> Unit = { _, _ -> }, iptal: () -> Boolean = { false }): SurumBilgisi {
        indir(hedef, ilerleme, iptal)
        if (GuncellemeKurali.dogrula(hedef, bilgi.sha256)) return bilgi
        sil(hedef)
        val yeni = (surum() as? DenetimSonucu.Var)?.bilgi ?: throw DogrulamaHatasi("İndirilen dosya doğrulanamadı (SHA-256 tutmadı).")
        indir(hedef, ilerleme, iptal)
        if (GuncellemeKurali.dogrula(hedef, yeni.sha256)) return yeni
        sil(hedef)
        throw DogrulamaHatasi("İndirilen dosya doğrulanamadı (SHA-256 tutmadı). Bozuk inmiş olabilir; sonra tekrar dene.")
    }

    companion object {
        fun sil(hedef: File) { hedef.delete(); File(hedef.path + ".etag").delete() }
    }
}
