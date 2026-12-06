package com.hydrabon.murekkep

import com.hydrabon.murekkep.guncelleme.DenetimSonucu
import com.hydrabon.murekkep.guncelleme.DogrulamaHatasi
import com.hydrabon.murekkep.guncelleme.GuncellemeIstemcisi
import com.hydrabon.murekkep.guncelleme.GuncellemeKurali
import com.hydrabon.murekkep.guncelleme.SurumBilgisi
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread
import java.security.MessageDigest

/** Uygulama içi güncelleme: sürüm karşılaştırma, json, sha256, indirme (yerel HTTP sunucusuyla). */
class GuncellemeTest {
    @get:Rule val tmp = TemporaryFolder()

    private val apk = ByteArray(300_000) { (it * 31 % 251).toByte() }
    private fun sha(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }

    private lateinit var sunucu: ServerSocket
    private var surumKodu = 200
    private var surumJson = ""
    private var surumIstekSayisi = 0
    /** Her APK isteğinde sırayla verilecek içerik (son eleman tekrarlanır). */
    private var apkIcerikleri = listOf(apk)
    private var apkIstekSayisi = 0
    private var sonRange: String? = null
    private val etag = "\"v8-abc\""

    private fun json(kod: Long, s: String) = """{"versionCode":$kod,"versionName":"2.1","notlar":"Yeni: \"Temizleyici\"\nve dahası","boyut":${apk.size},"sha256":"$s","at":"2026-11-18T10:00:00Z"}"""

    /** Yanıt: kod, başlıklar, gövde. */
    private class Yanit(val kod: Int, val basliklar: Map<String, String> = emptyMap(), val govde: ByteArray = ByteArray(0))

    private fun isle(yol: String, basliklar: Map<String, String>): Yanit {
        if (!yol.startsWith("/hrndoc/k/dogru/")) return Yanit(401)
        return when {
            yol.endsWith("/surum.json") -> {
                surumIstekSayisi++
                if (surumKodu != 200) Yanit(surumKodu) else Yanit(200, mapOf("Content-Type" to "application/json"), surumJson.toByteArray())
            }
            yol.endsWith("/apk") -> {
                val icerik = apkIcerikleri[minOf(apkIstekSayisi, apkIcerikleri.size - 1)]
                apkIstekSayisi++
                val range = basliklar["range"]; sonRange = range
                val ust = mapOf("ETag" to etag, "Accept-Ranges" to "bytes")
                if (range != null && basliklar["if-range"] == etag) {
                    val bas = range.removePrefix("bytes=").substringBefore('-').toInt()
                    Yanit(206, ust + ("Content-Range" to "bytes $bas-${icerik.size - 1}/${icerik.size}"), icerik.copyOfRange(bas, icerik.size))
                } else Yanit(200, ust, icerik)
            }
            else -> Yanit(404)
        }
    }

    @Before fun kur() {
        surumJson = json(8, sha(apk))
        // JDK'nın HttpServer'ı Android birim testi sınıf yolunda yok: tek iş parçacıklı küçük bir HTTP/1.0 sunucusu
        sunucu = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        thread(isDaemon = true) {
            while (!sunucu.isClosed) {
                val s = runCatching { sunucu.accept() }.getOrNull() ?: break
                s.use {
                    val inp = s.getInputStream().bufferedReader(Charsets.ISO_8859_1)
                    val ilk = inp.readLine() ?: return@use
                    val yol = ilk.split(' ').getOrElse(1) { "/" }
                    val b = HashMap<String, String>()
                    while (true) { val l = inp.readLine() ?: break; if (l.isEmpty()) break; b[l.substringBefore(':').trim().lowercase()] = l.substringAfter(':').trim() }
                    val y = isle(yol, b)
                    val out = s.getOutputStream()
                    val ust = StringBuilder("HTTP/1.1 ${y.kod} X\r\nConnection: close\r\nContent-Length: ${y.govde.size}\r\n")
                    for ((k, v) in y.basliklar) ust.append("$k: $v\r\n")
                    ust.append("\r\n")
                    out.write(ust.toString().toByteArray(Charsets.ISO_8859_1))
                    out.write(y.govde)
                    out.flush()
                }
            }
        }
    }

    @After fun kapat() { sunucu.close() }

    private fun istemci(anahtar: String = "dogru") = GuncellemeIstemcisi("http://127.0.0.1:${sunucu.localPort}/", anahtar)

    // ---------------- saf kurallar ----------------

    @Test fun surumKarsilastirma() {
        assertTrue(GuncellemeKurali.yeniMi(8, 7))
        assertFalse(GuncellemeKurali.yeniMi(7, 7))
        assertFalse(GuncellemeKurali.yeniMi(6, 7))
    }

    @Test fun jsonCozumleme() {
        val b = GuncellemeKurali.cozumle(json(8, sha(apk)))!!
        assertEquals(8L, b.versionCode)
        assertEquals("2.1", b.versionName)
        assertEquals("Yeni: \"Temizleyici\"\nve dahası", b.notlar)
        assertEquals(apk.size.toLong(), b.boyut)
        assertEquals(sha(apk), b.sha256)
        // bilinmeyen ve iç içe alanlar atlanır, büyük harfli sha küçültülür
        val c = GuncellemeKurali.cozumle("""{ "x": {"a":[1,2,{"b":"}"}]}, "versionCode": "9", "versionName": "2.2", "sha256": "${sha(apk).uppercase()}", "y": null, "z": true }""")!!
        assertEquals(9L, c.versionCode)
        assertEquals(sha(apk), c.sha256)
        assertEquals(-1L, c.boyut)
        // zorunlu alan eksik ya da bozuk
        assertNull(GuncellemeKurali.cozumle("""{"versionName":"2.1","sha256":"${sha(apk)}"}"""))
        assertNull(GuncellemeKurali.cozumle("""{"versionCode":8,"versionName":"2.1","sha256":"kisa"}"""))
        assertNull(GuncellemeKurali.cozumle("<html>"))
        // yaz → cozumle aynı kalır
        assertEquals(b, GuncellemeKurali.cozumle(GuncellemeKurali.yaz(b)))
    }

    @Test fun sha256Dogrulama() {
        val f = tmp.newFile("a.apk").apply { writeBytes(apk) }
        assertEquals(sha(apk), GuncellemeKurali.sha256(f))
        assertTrue(GuncellemeKurali.dogrula(f, sha(apk).uppercase()))
        assertFalse(GuncellemeKurali.dogrula(f, sha(byteArrayOf(1))))
    }

    // ---------------- sunucuyla ----------------

    @Test fun surumDenetimi() {
        val v = istemci().surum()
        assertTrue(v is DenetimSonucu.Var)
        assertEquals(8L, (v as DenetimSonucu.Var).bilgi.versionCode)
        surumKodu = 404
        assertEquals(DenetimSonucu.Yok, istemci().surum())          // yayın yok: sessizce "güncel"
        assertTrue(istemci("yanlis").surum() is DenetimSonucu.Hata)  // 401
        assertTrue(GuncellemeIstemcisi("http://127.0.0.1:1", "dogru").surum() is DenetimSonucu.Hata) // ulaşılamıyor
    }

    @Test fun indirVeDogrula() {
        val hedef = File(tmp.root, "g/hrndoc.apk")
        var son = 0L
        val b = istemci().indirDogrula(GuncellemeKurali.cozumle(surumJson)!!, hedef, { inen, _ -> son = inen })
        assertEquals(8L, b.versionCode)
        assertEquals(apk.size.toLong(), son)
        assertEquals(sha(apk), GuncellemeKurali.sha256(hedef))
        assertEquals(0, surumIstekSayisi) // doğrulama tuttu: yeniden çekilmedi
    }

    @Test fun shaTutmazsaSurumBirKezYenidenCekilir() {
        // yayın yer değiştiriyor: elimizdeki surum.json eski apk'nın sha'sını gösteriyor, sunucudaki apk yeni
        val eski = SurumBilgisi(7, "2.0", "", apk.size.toLong(), sha(byteArrayOf(9, 9)), "")
        val hedef = File(tmp.root, "hrndoc.apk")
        val b = istemci().indirDogrula(eski, hedef)
        assertEquals(1, surumIstekSayisi)
        assertEquals(8L, b.versionCode)
        assertTrue(GuncellemeKurali.dogrula(hedef, sha(apk)))
    }

    @Test fun shaIkiKezTutmazsaHataVeDosyaSilinir() {
        apkIcerikleri = listOf(byteArrayOf(1, 2, 3))   // sunucu hep bozuk dosya veriyor
        val hedef = File(tmp.root, "hrndoc.apk")
        try {
            istemci().indirDogrula(GuncellemeKurali.cozumle(surumJson)!!, hedef)
            fail("hata bekleniyordu")
        } catch (_: DogrulamaHatasi) {}
        assertEquals(1, surumIstekSayisi)
        assertEquals(2, apkIstekSayisi)
        assertFalse(hedef.exists())
    }

    @Test fun yarimKalanIndirmeSurdurulur() {
        val hedef = File(tmp.root, "hrndoc.apk")
        // önce yarısı inmiş gibi: aynı ETag'le
        hedef.writeBytes(apk.copyOfRange(0, 1000))
        File(hedef.path + ".etag").writeText(etag)
        istemci().indir(hedef)
        assertEquals("bytes=1000-", sonRange)
        assertEquals(sha(apk), GuncellemeKurali.sha256(hedef))
        // ETag yoksa baştan iner
        hedef.writeBytes(byteArrayOf(5, 5, 5)); File(hedef.path + ".etag").delete()
        istemci().indir(hedef)
        assertNull(sonRange)
        assertEquals(sha(apk), GuncellemeKurali.sha256(hedef))
        assertNotNull(File(hedef.path + ".etag").readText())
    }
}
