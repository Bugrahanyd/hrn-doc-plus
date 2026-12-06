package com.hydrabon.murekkep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class TasarimTest {
    private fun box(id: String, x: Float, y: Float, w: Float, h: Float, rot: Float = 0f) = DObj(id, DKind.RECT, x, y, w, h, rot = rot)

    @Test fun donukKutuSiniri() {
        val b = Geo.aabb(box("a", 0f, 0f, 100f, 50f, 90f))
        assertEquals(25f, b.l, 0.01f); assertEquals(75f, b.r, 0.01f)
        assertEquals(-25f, b.t, 0.01f); assertEquals(75f, b.b, 0.01f)
    }

    @Test fun yerelKoordinat() {
        val o = box("a", 100f, 100f, 200f, 100f, 90f)
        val (lx, ly) = Geo.toLocal(o, o.cx, o.cy)
        assertEquals(100f, lx, 0.01f); assertEquals(50f, ly, 0.01f)
    }

    @Test fun hizalaDikeyOrta() {
        val objs = listOf(box("a", 0f, 0f, 10f, 10f), box("b", 50f, 100f, 10f, 30f))
        val target = Geo.union(objs)!!
        val out = Geo.align(objs, Geo.Align.VCENTER, target)
        assertEquals(out[0].cy, out[1].cy, 0.001f)
        assertEquals(target.cy, out[0].cy, 0.001f)
    }

    @Test fun esitDagit() {
        val objs = listOf(box("a", 0f, 0f, 10f, 10f), box("b", 13f, 0f, 20f, 10f), box("c", 90f, 0f, 10f, 10f))
        val out = Geo.distribute(objs, true).sortedBy { it.x }
        val gap1 = out[1].x - (out[0].x + out[0].w); val gap2 = out[2].x - (out[1].x + out[1].w)
        assertEquals(gap1, gap2, 0.001f)
        assertEquals(0f, out[0].x, 0.001f); assertEquals(90f, out[2].x, 0.001f)
    }

    @Test fun yapisma() {
        val r = Geo.snap(floatArrayOf(98f, 148f, 198f), floatArrayOf(0f, 150f, 300f), 5f)
        assertNotNull(r); assertEquals(2f, r!!.first, 0.001f); assertEquals(150f, r.second, 0.001f)
        assertNull(Geo.snap(floatArrayOf(40f), floatArrayOf(0f, 150f), 5f))
    }

    @Test fun streamlineKapaliyken() {
        val (x, y) = Geo.streamline(0f, 0f, 10f, 20f, 0f)
        assertEquals(10f, x, 0.001f); assertEquals(20f, y, 0.001f)
        val (x2, _) = Geo.streamline(0f, 0f, 10f, 20f, 1f)
        assertTrue(x2 < 1.5f)
    }

    @Test fun yildizNoktalari() {
        val s = Geo.starUnit(5, 0.5f)
        assertEquals(20, s.size)
        assertEquals(0.5f, s[0], 0.001f); assertEquals(0f, s[1], 0.001f)
    }

    @Test fun hsvGidisDonus() {
        for (c in listOf(0xFF3D8BFF.toInt(), 0xFFFF2D8A.toInt(), 0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 0xFF2EC4B6.toInt())) {
            val h = ColorMath.hsv(c)
            val back = ColorMath.fromHsv(h[0], h[1], h[2])
            for (sh in intArrayOf(16, 8, 0)) assertTrue(abs(((c shr sh) and 0xFF) - ((back shr sh) and 0xFF)) <= 1)
        }
    }

    @Test fun tamamlayiciKarsiTon() {
        val base = ColorMath.fromHsv(30f, 0.8f, 0.9f)
        val list = ColorMath.harmony(base, Harmony.TAMAMLAYICI)
        assertEquals(2, list.size)
        assertEquals(210f, ColorMath.hsv(list[1])[0], 1.5f)
        assertEquals(3, ColorMath.harmony(base, Harmony.UCLU).size)
    }

    @Test fun paletKilitliRenkKalir() {
        val locked = 0xFF123456.toInt()
        val p = ColorMath.generate(listOf(null, locked, null, null, null), Random(7))
        assertEquals(5, p.size); assertEquals(locked, p[1])
    }

    @Test fun kontrast() { assertEquals(21.0, ColorMath.contrast(0xFF000000.toInt(), 0xFFFFFFFF.toInt()), 0.01) }

    @Test fun izlemeKareVeDelik() {
        // 10x10 dolu kare, ortasında 4x4 delik
        val w = 20; val h = 20
        val mask = BooleanArray(w * h) { i -> val x = i % w; val y = i / w; x in 5 until 15 && y in 5 until 15 && !(x in 8 until 12 && y in 8 until 12) }
        val cs = Tracer.contours(mask, w, h)
        assertEquals(2, cs.size)
        val areas = cs.map { Tracer.polyArea(it) }.sortedBy { abs(it) }
        assertEquals(16f, abs(areas[0]), 0.01f)
        assertEquals(100f, abs(areas[1]), 0.01f)
        // delik ters yönde döner
        assertTrue(areas[0] * areas[1] < 0)
    }

    @Test fun izlemeEsik() {
        val w = 30; val h = 30
        val px = IntArray(w * h) { i -> val x = i % w; val y = i / w; if (x in 10 until 20 && y in 10 until 20) 0xFF102030.toInt() else 0xFFFFFFFF.toInt() }
        val r = Tracer.trace(px, w, h, Tracer.Options(1, 128, 0f))
        assertEquals(1, r.layers.size)
        assertEquals(1, r.layers[0].contours.size)
        assertEquals(100f, abs(Tracer.polyArea(r.layers[0].contours[0])), 0.5f)
    }

    @Test fun izlemeRenkli() {
        val w = 40; val h = 20
        val px = IntArray(w * h) { i -> val x = i % w; when { x < 2 || x >= 38 -> 0xFFFFFFFF.toInt(); x < 20 -> 0xFFE53935.toInt(); else -> 0xFF1E88E5.toInt() } }
        val r = Tracer.trace(px, w, h, Tracer.Options(3, 128, 0f))
        assertEquals(2, r.layers.size) // beyaz arka plan atılır
    }

    @Test fun sadelestirmeKoseleriKorur() {
        val sq = floatArrayOf(0f, 0f, 5f, 0f, 10f, 0f, 10f, 5f, 10f, 10f, 5f, 10f, 0f, 10f, 0f, 5f)
        assertEquals(8, Tracer.simplifyClosed(sq, 0.5f).size)
    }

    @Test fun youtubeGuvenliAlan() {
        val p = Presets.byId("yt_banner")!!
        val safe = p.guides.last().box
        assertEquals(1546f, safe.w, 0.01f); assertEquals(423f, safe.h, 0.01f)
        assertEquals(1280f, safe.cx, 0.01f); assertEquals(720f, safe.cy, 0.01f)
        assertEquals(920, Presets.byId("steam_header")!!.w)
        assertEquals(430, Presets.byId("steam_header")!!.h)
    }

    @Test fun dersAdimlari() {
        assertEquals(8, Lessons.all.size)
        assertTrue(Lessons.all.all { it.steps.size in 3..6 && Presets.byId(it.presetId) != null })
    }
}
