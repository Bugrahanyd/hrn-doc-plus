package com.hydrabon.murekkep

import com.hydrabon.murekkep.piksel.AktarIstemcisi
import com.hydrabon.murekkep.piksel.OturumYok
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.URLDecoder

/**
 * Aktar istemcisi, Stüdyo kapısını ve Aktar API'sini taklit eden küçük yerel sunucuya karşı
 * (game-hub lib/server-gate.mjs + lib/aktar.mjs davranışı: /login → 303 + çerez, oturumsuz 401, yazmada x-aktar: 1).
 */
class AktarTest {
    private lateinit var sunucu: ServerSocket
    private val yuklenen = HashMap<String, Triple<String, String, ByteArray>>() // id → (ad, klasör, veri)
    private lateinit var taban: String

    @Before fun basla() {
        sunucu = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        taban = "http://127.0.0.1:${sunucu.localPort}"
        Thread {
            while (!sunucu.isClosed) {
                val s = runCatching { sunucu.accept() }.getOrNull() ?: break
                s.use { sok ->
                    val inp = sok.getInputStream().buffered()
                    fun satir(): String { val b = StringBuilder(); while (true) { val c = inp.read(); if (c < 0 || c == '\n'.code) break; if (c != '\r'.code) b.append(c.toChar()) }; return b.toString() }
                    val (yontem, yol) = satir().split(" ").let { it[0] to it[1] }
                    val bas = HashMap<String, String>()
                    while (true) { val l = satir(); if (l.isEmpty()) break; bas[l.substringBefore(':').lowercase()] = l.substringAfter(':').trim() }
                    val govde = ByteArray(bas["content-length"]?.toInt() ?: 0).also { var o = 0; while (o < it.size) { val n = inp.read(it, o, it.size - o); if (n < 0) break; o += n } }
                    val out = sok.getOutputStream()
                    fun yanit(kod: Int, metin: String = "", ek: String = "", ham: ByteArray? = null) {
                        val g = ham ?: metin.toByteArray()
                        out.write("HTTP/1.0 $kod X\r\nContent-Length: ${g.size}\r\n$ek\r\n".toByteArray()); out.write(g); out.flush()
                    }
                    val q = yol.substringAfter('?', "").split('&').filter { it.contains('=') }.associate { it.substringBefore('=') to URLDecoder.decode(it.substringAfter('='), "UTF-8") }
                    val oturum = bas["cookie"] == "nw_studio_s=abc123"
                    when {
                        yol.startsWith("/login") && yontem == "POST" ->
                            if (String(govde) == "password=do%C4%9Fru+%C5%9Fifre") yanit(303, ek = "Location: /\r\nSet-Cookie: nw_studio_s=abc123; Path=/; HttpOnly; SameSite=Lax; Max-Age=2592000\r\n")
                            else yanit(401, "<html>Şifre yanlış</html>")
                        !oturum -> yanit(401, """{"error":"Giriş gerekli."}""")
                        yol.startsWith("/aktar/api/yukle") -> {
                            if (bas["x-aktar"] != "1") yanit(403, """{"error":"Sayfayı yenile."}""")
                            else {
                                val id = "%016x".format(yuklenen.size + 1L)
                                yuklenen[id] = Triple(q["name"]!!, q["folder"] ?: "", govde)
                                yanit(200, """{"item":{"id":"$id","name":"${q["name"]}","type":"${q["type"]}","size":${govde.size},"from":"${q["from"]}","folder":"${q["folder"]}","at":"2026-11-19T00:00:00Z"}}""")
                            }
                        }
                        yol == "/aktar/api/liste" -> yanit(200, """{"items":[""" + yuklenen.entries.joinToString(",") { (id, v) -> """{"id":"$id","name":"${v.first}","type":"x","size":${v.third.size},"from":"t","folder":"${v.second}","at":"a"}""" } + """],"keepDays":60}""")
                        yol.startsWith("/aktar/dosya/") -> yuklenen[yol.removePrefix("/aktar/dosya/").substringBefore('?')]?.let { yanit(200, ham = it.third) } ?: yanit(404, "{}")
                        else -> yanit(404, "{}")
                    }
                }
            }
        }.apply { isDaemon = true; start() }
    }

    @After fun bitir() { sunucu.close() }

    @Test fun girisYukleListeIndir() {
        val ist = AktarIstemcisi(taban)
        try { ist.giris("yanlış"); fail("yanlış şifre kabul edildi") } catch (e: IOException) { assertEquals("Şifre yanlış.", e.message) }
        val c = ist.giris("doğru şifre")
        assertEquals("abc123", c)
        val veri = byteArrayOf(1, 2, 3, 4, 5)
        val o = ist.yukle(c, "kahraman.png", "image/png", AktarIstemcisi.KLASOR_OYUN, veri)
        assertEquals("kahraman.png", o.ad); assertEquals("Oyun çizimler", o.klasor); assertEquals(5L, o.boyut)
        assertEquals("Oyun çizimler", yuklenen[o.id]!!.second)
        val l = ist.liste(c)
        assertEquals(1, l.size)
        assertArrayEquals(veri, ist.indir(c, l[0].id))
    }

    @Test fun oturumYoksaOturumYok() {
        val ist = AktarIstemcisi(taban)
        try { ist.yukle("eski", "a.png", "image/png", "x", byteArrayOf(1)); fail() } catch (e: OturumYok) { assertTrue(e.message!!.contains("giriş")) }
        try { ist.liste("eski"); fail() } catch (_: OturumYok) {}
    }

    @Test fun cerezAyiklama() {
        assertEquals("q", AktarIstemcisi.cerezBul(listOf("baska=1; Path=/", "nw_studio_s=q; HttpOnly")))
        assertEquals(null, AktarIstemcisi.cerezBul(listOf("nw_studio_s=; Path=/")))
    }
}
