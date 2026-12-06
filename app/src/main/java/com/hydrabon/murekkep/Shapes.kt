package com.hydrabon.murekkep

import androidx.ink.brush.Brush
import androidx.ink.brush.InputToolType
import androidx.ink.strokes.MutableStrokeInputBatch
import androidx.ink.strokes.Stroke
import androidx.ink.strokes.StrokeInput
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** Çizip bekleyince tanınan şekil: çizgi, çoklu çizgi, çember/elips, üçgen, dörtgen. */
sealed class Shape {
    /** Şeklin üzerinden geçen sık noktalar (kapalıysa ilk nokta sonda tekrar edilir). */
    abstract fun samplePoints(step: Float): List<Pair<Float, Float>>

    class Poly(val pts: List<Pair<Float, Float>>, val closed: Boolean) : Shape() {
        override fun samplePoints(step: Float): List<Pair<Float, Float>> {
            val list = if (closed) pts + pts.first() else pts
            val out = ArrayList<Pair<Float, Float>>()
            for (i in 0 until list.size - 1) {
                val (x0, y0) = list[i]; val (x1, y1) = list[i + 1]
                val n = max(1, (hypot(x1 - x0, y1 - y0) / step).roundToInt())
                for (k in 0 until n) { val t = k.toFloat() / n; out += (x0 + (x1 - x0) * t) to (y0 + (y1 - y0) * t) }
            }
            out += list.last()
            return out
        }
    }

    class Ellipse(val cx: Float, val cy: Float, val rx: Float, val ry: Float, val angle: Float) : Shape() {
        override fun samplePoints(step: Float): List<Pair<Float, Float>> {
            val circ = (2 * Math.PI * sqrt((rx * rx + ry * ry) / 2.0)).toFloat()
            val n = max(24, (circ / step).roundToInt())
            val ca = cos(angle); val sa = sin(angle)
            return (0..n).map { k ->
                val t = (2 * Math.PI * k / n).toFloat() - Math.PI.toFloat() / 2
                val x = rx * cos(t); val y = ry * sin(t)
                (cx + x * ca - y * sa) to (cy + x * sa + y * ca)
            }
        }
    }
}

object ShapeRecognizer {
    fun recognize(xs: FloatArray, ys: FloatArray, n: Int): Shape? {
        if (n < 4) return null
        var len = 0f
        var minX = Float.MAX_VALUE; var minY = Float.MAX_VALUE; var maxX = -Float.MAX_VALUE; var maxY = -Float.MAX_VALUE
        for (i in 0 until n) {
            minX = min(minX, xs[i]); maxX = max(maxX, xs[i]); minY = min(minY, ys[i]); maxY = max(maxY, ys[i])
            if (i > 0) len += hypot(xs[i] - xs[i - 1], ys[i] - ys[i - 1])
        }
        val size = max(maxX - minX, maxY - minY)
        if (size < 12f || len < 15f) return null
        val endGap = hypot(xs[n - 1] - xs[0], ys[n - 1] - ys[0])

        // Düz çizgi
        if (endGap / len > 0.94f) return snapLine(xs[0], ys[0], xs[n - 1], ys[n - 1])

        val closed = endGap < max(0.22f * len / 3.2f, 0.18f * size)
        val pts = (0 until n).map { xs[it] to ys[it] }
        if (closed) {
            val simple = douglasPeucker(pts, 0.08f * size)
            var corners = simple.toMutableList()
            if (corners.size > 2 && hypot(corners.first().first - corners.last().first, corners.first().second - corners.last().second) < 0.2f * size) corners.removeAt(corners.size - 1)
            corners = mergeClose(corners, 0.12f * size)
            val polyErr = if (corners.size in 3..4) meanDistToPoly(pts, corners, true) / size else 1f
            val ell = fitEllipse(pts)
            val ellErr = ell?.let { ellipseError(pts, it) } ?: 1f
            if (corners.size in 3..4 && polyErr < 0.045f && polyErr < ellErr * 1.3f) {
                if (corners.size == 4 && isAxisRect(corners)) {
                    return Shape.Poly(listOf(minX to minY, maxX to minY, maxX to maxY, minX to maxY), true)
                }
                return Shape.Poly(corners, true)
            }
            if (ell != null && ellErr < 0.12f) {
                return if (abs(ell.rx - ell.ry) / max(ell.rx, ell.ry) < 0.14f) {
                    val r = (ell.rx + ell.ry) / 2; Shape.Ellipse(ell.cx, ell.cy, r, r, 0f)
                } else ell
            }
            return null
        }
        // Açık kırık çizgi (en fazla 4 köşe)
        val simple = douglasPeucker(pts, 0.05f * size)
        if (simple.size in 3..5 && meanDistToPoly(pts, simple, false) / size < 0.025f) return Shape.Poly(simple, false)
        return null
    }

    private fun snapLine(x0: Float, y0: Float, x1: Float, y1: Float): Shape {
        val ang = Math.toDegrees(atan2((y1 - y0).toDouble(), (x1 - x0).toDouble()))
        val snapped = (ang / 45.0).roundToInt() * 45.0
        if (abs(ang - snapped) < 4.0) {
            val l = hypot(x1 - x0, y1 - y0)
            val r = Math.toRadians(snapped)
            return Shape.Poly(listOf(x0 to y0, (x0 + l * cos(r)).toFloat() to (y0 + l * sin(r)).toFloat()), false)
        }
        return Shape.Poly(listOf(x0 to y0, x1 to y1), false)
    }

    private fun isAxisRect(c: List<Pair<Float, Float>>): Boolean {
        for (i in c.indices) {
            val (x0, y0) = c[i]; val (x1, y1) = c[(i + 1) % c.size]
            val a = Math.toDegrees(atan2((y1 - y0).toDouble(), (x1 - x0).toDouble()))
            val m = ((a % 90) + 90) % 90
            if (m > 12 && m < 78) return false
        }
        return true
    }

    private fun mergeClose(c: MutableList<Pair<Float, Float>>, d: Float): MutableList<Pair<Float, Float>> {
        val out = ArrayList<Pair<Float, Float>>()
        for (p in c) if (out.isEmpty() || hypot(p.first - out.last().first, p.second - out.last().second) > d) out += p
        if (out.size > 2 && hypot(out.first().first - out.last().first, out.first().second - out.last().second) < d) out.removeAt(out.size - 1)
        return out
    }

    private fun douglasPeucker(p: List<Pair<Float, Float>>, eps: Float): List<Pair<Float, Float>> {
        if (p.size < 3) return p
        var maxD = 0f; var idx = 0
        val (ax, ay) = p.first(); val (bx, by) = p.last()
        for (i in 1 until p.size - 1) {
            val d = segDist(p[i].first, p[i].second, ax, ay, bx, by)
            if (d > maxD) { maxD = d; idx = i }
        }
        if (maxD <= eps) return listOf(p.first(), p.last())
        val l = douglasPeucker(p.subList(0, idx + 1), eps)
        val r = douglasPeucker(p.subList(idx, p.size), eps)
        return l.dropLast(1) + r
    }

    fun segDist(px: Float, py: Float, ax: Float, ay: Float, bx: Float, by: Float): Float {
        val dx = bx - ax; val dy = by - ay
        val l2 = dx * dx + dy * dy
        if (l2 < 1e-6f) return hypot(px - ax, py - ay)
        val t = (((px - ax) * dx + (py - ay) * dy) / l2).coerceIn(0f, 1f)
        return hypot(px - (ax + t * dx), py - (ay + t * dy))
    }

    private fun meanDistToPoly(pts: List<Pair<Float, Float>>, poly: List<Pair<Float, Float>>, closed: Boolean): Float {
        val segs = if (closed) poly.indices.map { poly[it] to poly[(it + 1) % poly.size] } else (0 until poly.size - 1).map { poly[it] to poly[it + 1] }
        var sum = 0f
        for ((x, y) in pts) sum += segs.minOf { (a, b) -> segDist(x, y, a.first, a.second, b.first, b.second) }
        return sum / pts.size
    }

    private fun fitEllipse(pts: List<Pair<Float, Float>>): Shape.Ellipse? {
        val cx = pts.sumOf { it.first.toDouble() }.toFloat() / pts.size
        val cy = pts.sumOf { it.second.toDouble() }.toFloat() / pts.size
        // Kovaryans ile eksen açısı
        var sxx = 0.0; var syy = 0.0; var sxy = 0.0
        for ((x, y) in pts) { val dx = x - cx; val dy = y - cy; sxx += dx * dx; syy += dy * dy; sxy += dx * dy }
        val angle = 0.5 * atan2(2 * sxy, sxx - syy)
        val ca = cos(-angle); val sa = sin(-angle)
        var mx = 0f; var my = 0f
        val rot = pts.map { (x, y) -> val dx = x - cx; val dy = y - cy; ((dx * ca - dy * sa).toFloat()) to ((dx * sa + dy * ca).toFloat()) }
        // Yarıçaplar: ortalama mutlak uzaklıkla (gürültüye dayanıklı)
        for ((x, y) in rot) { mx += abs(x); my += abs(y) }
        val rx = mx / rot.size * (Math.PI / 2).toFloat()
        val ry = my / rot.size * (Math.PI / 2).toFloat()
        if (rx < 4 || ry < 4) return null
        val a = if (abs(angle) < Math.toRadians(8.0) ) 0f else angle.toFloat()
        return Shape.Ellipse(cx, cy, rx, ry, a)
    }

    private fun ellipseError(pts: List<Pair<Float, Float>>, e: Shape.Ellipse): Float {
        val ca = cos(-e.angle); val sa = sin(-e.angle)
        var sum = 0f
        for ((x, y) in pts) {
            val dx = x - e.cx; val dy = y - e.cy
            val rx = dx * ca - dy * sa; val ry = dx * sa + dy * ca
            val r = sqrt((rx / e.rx) * (rx / e.rx) + (ry / e.ry) * (ry / e.ry))
            sum += abs(r - 1f)
        }
        return sum / pts.size
    }

    /** Şekli verilen fırçayla gerçek bir çizgiye çevirir. */
    fun toStroke(shape: Shape, brush: Brush, pressure: Float): Stroke? {
        val pts = shape.samplePoints(2.5f)
        if (pts.size < 2) return null
        val batch = MutableStrokeInputBatch()
        var t = 0L
        var lastX = Float.NaN; var lastY = Float.NaN
        for ((x, y) in pts) {
            if (x == lastX && y == lastY) continue
            runCatching { batch.add(InputToolType.STYLUS, x, y, t, StrokeInput.NO_STROKE_UNIT_LENGTH, pressure.coerceIn(0.05f, 1f), StrokeInput.NO_TILT, StrokeInput.NO_ORIENTATION) }
            t += 4; lastX = x; lastY = y
        }
        return if (batch.size >= 2) Stroke(brush, batch) else null
    }
}
