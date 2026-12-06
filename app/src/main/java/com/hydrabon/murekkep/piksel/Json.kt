package com.hydrabon.murekkep.piksel

/*
 * Pixel+ için küçük JSON okuyucu/yazıcı. Saf Kotlin (org.json Android'e bağlı; birim testlerinde çalışmaz).
 * Okuma: Map<String, Any?>, List<Any?>, String, Long, Double, Boolean, null.
 */
object Json {
    fun oku(s: String): Any? {
        val o = Okuyucu(s)
        o.bosluk()
        val v = o.deger()
        o.bosluk()
        if (o.i != s.length) throw IllegalArgumentException("JSON sonunda fazlalık var")
        return v
    }

    @Suppress("UNCHECKED_CAST")
    fun nesne(s: String): Map<String, Any?> = oku(s) as? Map<String, Any?> ?: throw IllegalArgumentException("JSON nesnesi bekleniyordu")

    fun dizgi(s: String): String = buildString {
        append('"')
        for (c in s) when (c) {
            '"' -> append("\\\""); '\\' -> append("\\\\"); '\n' -> append("\\n"); '\r' -> append("\\r"); '\t' -> append("\\t")
            else -> if (c.code < 0x20) append("\\u%04x".format(c.code)) else append(c)
        }
        append('"')
    }

    /** Değeri JSON metnine çevirir. [girinti] > 0 ise okunur biçimde (dizi içindeki sayılar tek satırda kalır). */
    fun yaz(v: Any?, girinti: Int = 0): String = StringBuilder().also { yazDeger(it, v, girinti, 0) }.toString()

    private fun yazDeger(b: StringBuilder, v: Any?, g: Int, d: Int) {
        when (v) {
            null -> b.append("null")
            is String -> b.append(dizgi(v))
            is Boolean -> b.append(v)
            is Int, is Long, is Short, is Byte -> b.append(v.toString())
            is Float -> yazDeger(b, v.toDouble(), g, d)
            is Double -> if (v == Math.floor(v) && !v.isInfinite() && kotlin.math.abs(v) < 1e15) b.append(v.toLong()) else b.append(v)
            is IntArray -> yazDeger(b, v.toList(), g, d)
            is Map<*, *> -> {
                if (v.isEmpty()) { b.append("{}"); return }
                b.append('{')
                var ilk = true
                for ((k, x) in v) {
                    if (!ilk) b.append(',')
                    ilk = false
                    satir(b, g, d + 1)
                    b.append(dizgi(k.toString())).append(if (g > 0) ": " else ":")
                    yazDeger(b, x, g, d + 1)
                }
                satir(b, g, d)
                b.append('}')
            }
            is Iterable<*> -> {
                val l = v.toList()
                if (l.isEmpty()) { b.append("[]"); return }
                val duz = l.all { it == null || it is Number || it is Boolean || it is String && it.length < 12 }
                b.append('[')
                l.forEachIndexed { i, x ->
                    if (i > 0) b.append(if (duz && g > 0) ", " else ",")
                    if (!duz) satir(b, g, d + 1)
                    yazDeger(b, x, g, d + 1)
                }
                if (!duz) satir(b, g, d)
                b.append(']')
            }
            else -> b.append(dizgi(v.toString()))
        }
    }

    private fun satir(b: StringBuilder, g: Int, d: Int) {
        if (g <= 0) return
        b.append('\n')
        repeat(g * d) { b.append(' ') }
    }

    private class Okuyucu(val s: String) {
        var i = 0
        fun bak(): Char = if (i < s.length) s[i] else throw IllegalArgumentException("JSON beklenmedik yerde bitti")
        fun al(): Char = bak().also { i++ }
        fun bekle(c: Char) { if (al() != c) throw IllegalArgumentException("'$c' bekleniyordu (${i - 1})") }
        fun bosluk() { while (i < s.length && s[i].isWhitespace()) i++ }
        fun deger(): Any? = when (bak()) {
            '{' -> nesne()
            '[' -> dizi()
            '"' -> dizgi()
            't' -> { kelime("true"); true }
            'f' -> { kelime("false"); false }
            'n' -> { kelime("null"); null }
            else -> sayi()
        }
        fun nesne(): Map<String, Any?> {
            bekle('{')
            val m = LinkedHashMap<String, Any?>()
            bosluk()
            if (bak() == '}') { i++; return m }
            while (true) {
                bosluk(); val k = dizgi(); bosluk(); bekle(':'); bosluk()
                m[k] = deger()
                bosluk()
                when (al()) { ',' -> continue; '}' -> return m; else -> throw IllegalArgumentException("JSON nesnesi bozuk") }
            }
        }
        fun dizi(): List<Any?> {
            bekle('[')
            val l = ArrayList<Any?>()
            bosluk()
            if (bak() == ']') { i++; return l }
            while (true) {
                bosluk(); l += deger(); bosluk()
                when (al()) { ',' -> continue; ']' -> return l; else -> throw IllegalArgumentException("JSON dizisi bozuk") }
            }
        }
        fun dizgi(): String {
            bekle('"')
            val b = StringBuilder()
            while (true) {
                when (val c = al()) {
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
        fun sayi(): Any {
            val bas = i
            while (i < s.length && (s[i].isDigit() || s[i] in "+-.eE")) i++
            val t = s.substring(bas, i)
            if (t.isEmpty()) throw IllegalArgumentException("JSON değeri bozuk ($bas)")
            return t.toLongOrNull() ?: t.toDoubleOrNull() ?: throw IllegalArgumentException("Sayı bozuk: $t")
        }
        private fun kelime(w: String) { if (!s.startsWith(w, i)) throw IllegalArgumentException("JSON bozuk"); i += w.length }
    }
}

// Okuma yardımcıları
@Suppress("UNCHECKED_CAST")
internal fun Map<String, Any?>.nesneAl(k: String): Map<String, Any?>? = this[k] as? Map<String, Any?>
internal fun Map<String, Any?>.diziAl(k: String): List<Any?> = this[k] as? List<Any?> ?: emptyList()
internal fun Map<String, Any?>.dizgiAl(k: String, varsayilan: String = ""): String = this[k] as? String ?: varsayilan
internal fun Map<String, Any?>.sayiAl(k: String, varsayilan: Int = 0): Int = (this[k] as? Number)?.toInt() ?: varsayilan
internal fun Map<String, Any?>.sayiYoksaNull(k: String): Int? = (this[k] as? Number)?.toInt()
internal fun Map<String, Any?>.mantikAl(k: String, varsayilan: Boolean = false): Boolean = this[k] as? Boolean ?: varsayilan
@Suppress("UNCHECKED_CAST")
internal fun List<Any?>.nesneler(): List<Map<String, Any?>> = mapNotNull { it as? Map<String, Any?> }
internal fun List<Any?>.sayilar(): List<Int> = mapNotNull { (it as? Number)?.toInt() }
