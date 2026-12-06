package com.hydrabon.murekkep.piksel

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/*
 * Aktar (bulut Stüdyo'daki kişisel dosya kutusu) istemcisi, saf Kotlin + java.net.
 * Kimlik: Aktar sayfasının kendisi gibi Stüdyo oturum çerezi (nw_studio_s, 30 gün).
 * Kullanıcı şifreyi bir kez uygulamada yazar, /login'e gider, dönen çerez cihazda (uygulamanın kendi ayarlarında) saklanır;
 * şifre saklanmaz, APK'ya hiçbir gizli değer konmaz. Yazma istekleri sayfanın yaptığı gibi "x-aktar: 1" başlığı taşır.
 * Uç noktalar (game-hub scripts/social/studio/lib/aktar.mjs): POST /aktar/api/yukle?name&type&from&folder,
 * GET /aktar/api/liste, GET /aktar/dosya/<id>?indir. Sunucu tarafına dokunulmaz.
 */

class AktarOge(val id: String, val ad: String, val tur: String, val boyut: Long, val klasor: String, val zaman: String)

class OturumYok(msg: String = "Aktar oturumu yok ya da süresi bitti. Şifreyle yeniden giriş yap.") : IOException(msg)

class AktarIstemcisi(taban: String, private val gonderen: String = "HRN DOC+") {
    private val taban = taban.trimEnd('/')

    companion object {
        const val CEREZ = "nw_studio_s"
        const val KLASOR_OYUN = "Oyun çizimler"
        const val KLASOR_ODEV = "Çizim Okulu Ödev"
        const val KLASOR_DERS = "Çizim Okulu"
        private fun kodla(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

        /** Set-Cookie başlıklarından oturum çerezinin değeri. */
        fun cerezBul(basliklar: List<String>): String? = basliklar.asSequence()
            .map { it.substringBefore(';').trim() }
            .firstOrNull { it.startsWith("$CEREZ=") }
            ?.substringAfter('=')?.takeIf { it.isNotBlank() }
    }

    private fun ac(yol: String, yontem: String = "GET", cerez: String? = null): HttpURLConnection {
        val c = URL(taban + yol).openConnection() as HttpURLConnection
        c.requestMethod = yontem
        c.instanceFollowRedirects = false
        c.connectTimeout = 15_000
        c.readTimeout = 60_000
        c.setRequestProperty("User-Agent", "HRN-DOC-Pixel")
        if (cerez != null) c.setRequestProperty("Cookie", "$CEREZ=$cerez")
        return c
    }

    private fun hata(c: HttpURLConnection): Nothing {
        val kod = c.responseCode
        if (kod in 300..399 || kod == 401) throw OturumYok()
        val govde = runCatching { (c.errorStream ?: c.inputStream)?.bufferedReader()?.readText() }.getOrNull().orEmpty()
        val msj = runCatching { Json.nesne(govde)["error"] as? String }.getOrNull()
        throw IOException(msj ?: "Aktar yanıtı $kod")
    }

    /** Şifreyle giriş; oturum çerezini döndürür. */
    fun giris(sifre: String): String {
        val c = ac("/login", "POST")
        try {
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            c.outputStream.use { it.write("password=${URLEncoder.encode(sifre, "UTF-8")}".toByteArray()) }
            val kod = c.responseCode
            when {
                kod == 401 -> throw IOException("Şifre yanlış.")
                kod == 429 -> throw IOException("Çok fazla deneme. 10 dakika sonra tekrar dene.")
                kod !in 200..399 -> throw IOException("Giriş olmadı (yanıt $kod).")
            }
            return cerezBul(c.headerFields.entries.filter { it.key.equals("Set-Cookie", true) }.flatMap { it.value })
                ?: throw IOException("Giriş yanıtında oturum yok.")
        } finally { c.disconnect() }
    }

    fun yukle(cerez: String, ad: String, tur: String, klasor: String, veri: ByteArray): AktarOge {
        val c = ac("/aktar/api/yukle?name=${kodla(ad)}&type=${kodla(tur)}&from=${kodla(gonderen)}&folder=${kodla(klasor)}", "POST", cerez)
        try {
            c.doOutput = true
            c.setFixedLengthStreamingMode(veri.size)
            c.setRequestProperty("Content-Type", "application/octet-stream")
            c.setRequestProperty("x-aktar", "1")
            c.outputStream.use { it.write(veri) }
            if (c.responseCode != 200) hata(c)
            val m = Json.nesne(c.inputStream.bufferedReader().readText()).nesneAl("item") ?: throw IOException("Aktar yanıtı bozuk")
            return oge(m)
        } finally { c.disconnect() }
    }

    fun liste(cerez: String): List<AktarOge> {
        val c = ac("/aktar/api/liste", cerez = cerez)
        try {
            if (c.responseCode != 200) hata(c)
            val m = Json.nesne(c.inputStream.bufferedReader().readText())
            return m.diziAl("items").nesneler().map { oge(it) }
        } finally { c.disconnect() }
    }

    fun indir(cerez: String, id: String): ByteArray {
        require(id.matches(Regex("[a-f0-9]{16}"))) { "Geçersiz dosya" }
        val c = ac("/aktar/dosya/$id?indir", cerez = cerez)
        try {
            if (c.responseCode != 200) hata(c)
            return c.inputStream.use { it.readBytes() }
        } finally { c.disconnect() }
    }

    private fun oge(m: Map<String, Any?>) = AktarOge(
        m.dizgiAl("id"), m.dizgiAl("name"), m.dizgiAl("type"), (m["size"] as? Number)?.toLong() ?: 0, m.dizgiAl("folder"), m.dizgiAl("at"),
    )
}
