package com.hydrabon.murekkep

import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.Charset
import java.util.zip.ZipFile
import javax.xml.parsers.DocumentBuilderFactory

/** Açılan dosyanın türü. */
enum class Kind { PDF, DOCX, DOC, PPTX, PPT, XLSX, XLS, ODT, ODP, ODS, CSV, TEXT, MARKDOWN, RTF, HTML, EPUB, IMAGE, SVG, AUDIO, VIDEO, ZIP, UNKNOWN }

object Kinds {
    private val text = setOf("txt", "log", "ini", "cfg", "conf", "json", "xml", "yaml", "yml", "toml", "kt", "kts", "java", "js", "mjs", "ts", "tsx", "jsx", "py", "c", "h", "cpp", "hpp", "cs", "go", "rs", "rb", "php", "sh", "bat", "ps1", "sql", "css", "scss", "gradle", "properties", "srt", "vtt", "tex", "lua", "swift", "dart", "r", "m", "pl", "env", "gitignore")

    fun detect(name: String, mime: String?, head: ByteArray): Kind {
        val ext = name.substringAfterLast('.', "").lowercase()
        when (ext) {
            "pdf" -> return Kind.PDF
            "docx", "docm", "dotx" -> return Kind.DOCX
            "doc", "dot" -> return Kind.DOC
            "pptx", "pptm", "ppsx", "potx" -> return Kind.PPTX
            "ppt", "pps" -> return Kind.PPT
            "xlsx", "xlsm", "xltx" -> return Kind.XLSX
            "xls" -> return Kind.XLS
            "odt", "ott" -> return Kind.ODT
            "odp", "otp" -> return Kind.ODP
            "ods", "ots" -> return Kind.ODS
            "csv", "tsv" -> return Kind.CSV
            "md", "markdown" -> return Kind.MARKDOWN
            "rtf" -> return Kind.RTF
            "html", "htm", "xhtml" -> return Kind.HTML
            "epub" -> return Kind.EPUB
            "svg" -> return Kind.SVG
            "png", "jpg", "jpeg", "webp", "gif", "bmp", "heic", "heif", "avif", "ico", "wbmp" -> return Kind.IMAGE
            "mp3", "m4a", "aac", "wav", "ogg", "oga", "flac", "opus", "amr", "mid", "midi", "wma", "3ga" -> return Kind.AUDIO
            "mp4", "m4v", "mkv", "webm", "mov", "3gp", "avi", "ts", "wmv", "flv" -> if (ext != "ts" || head.firstOrNull() == 0x47.toByte()) return Kind.VIDEO
            "zip", "jar", "apk" -> return Kind.ZIP
        }
        if (ext in text) return Kind.TEXT
        val m = mime?.lowercase() ?: ""
        when {
            m == "application/pdf" -> return Kind.PDF
            m.contains("wordprocessingml") -> return Kind.DOCX
            m == "application/msword" -> return Kind.DOC
            m.contains("presentationml") -> return Kind.PPTX
            m == "application/vnd.ms-powerpoint" -> return Kind.PPT
            m.contains("spreadsheetml") -> return Kind.XLSX
            m == "application/vnd.ms-excel" -> return Kind.XLS
            m.contains("opendocument.text") -> return Kind.ODT
            m.contains("opendocument.presentation") -> return Kind.ODP
            m.contains("opendocument.spreadsheet") -> return Kind.ODS
            m == "text/csv" || m == "text/tab-separated-values" -> return Kind.CSV
            m == "text/markdown" -> return Kind.MARKDOWN
            m.contains("rtf") -> return Kind.RTF
            m == "text/html" || m == "application/xhtml+xml" -> return Kind.HTML
            m == "application/epub+zip" -> return Kind.EPUB
            m == "image/svg+xml" -> return Kind.SVG
            m.startsWith("image/") -> return Kind.IMAGE
            m.startsWith("audio/") -> return Kind.AUDIO
            m.startsWith("video/") -> return Kind.VIDEO
            m.startsWith("text/") -> return Kind.TEXT
            m == "application/zip" -> return Kind.ZIP
        }
        // içeriğe bak
        fun starts(vararg b: Int) = head.size >= b.size && b.indices.all { head[it] == b[it].toByte() }
        if (starts(0x25, 0x50, 0x44, 0x46)) return Kind.PDF
        if (starts(0x89, 0x50, 0x4E, 0x47) || starts(0xFF, 0xD8, 0xFF) || starts(0x47, 0x49, 0x46) || starts(0x42, 0x4D)) return Kind.IMAGE
        if (head.size > 12 && String(head, 4, 4, Charsets.ISO_8859_1) == "ftyp") return Kind.VIDEO
        if (starts(0x49, 0x44, 0x33) || starts(0x4F, 0x67, 0x67, 0x53) || starts(0x66, 0x4C, 0x61, 0x43)) return Kind.AUDIO
        if (starts(0x1A, 0x45, 0xDF, 0xA3)) return Kind.VIDEO
        if (starts(0x52, 0x49, 0x46, 0x46) && head.size > 12) return if (String(head, 8, 4, Charsets.ISO_8859_1) == "WAVE") Kind.AUDIO else Kind.IMAGE
        if (starts(0x7B, 0x5C, 0x72, 0x74, 0x66)) return Kind.RTF
        if (starts(0x50, 0x4B, 0x03, 0x04)) return Kind.ZIP
        if (head.isNotEmpty() && head.take(512).count { it == 0.toByte() } == 0) return Kind.TEXT
        return Kind.UNKNOWN
    }

    fun label(k: Kind) = when (k) {
        Kind.PDF -> "PDF"; Kind.DOCX, Kind.DOC -> "Word belgesi"; Kind.PPTX, Kind.PPT -> "Sunum"; Kind.XLSX, Kind.XLS -> "Tablo"
        Kind.ODT -> "Metin belgesi"; Kind.ODP -> "Sunum"; Kind.ODS -> "Tablo"; Kind.CSV -> "Tablo"; Kind.TEXT -> "Metin"
        Kind.MARKDOWN -> "Markdown"; Kind.RTF -> "Zengin metin"; Kind.HTML -> "Web sayfası"; Kind.EPUB -> "E-kitap"
        Kind.IMAGE, Kind.SVG -> "Görsel"; Kind.AUDIO -> "Ses"; Kind.VIDEO -> "Video"; Kind.ZIP -> "Arşiv"; Kind.UNKNOWN -> "Bilinmeyen"
    }
}

/** Belge sayfalarında görseller bu adresten, arşivin içinden verilir. */
const val DOC_BASE = "https://belge.murekkep/"
const val DOC_ZIP = DOC_BASE + "z/"

fun esc(s: String): String {
    val b = StringBuilder(s.length + 16)
    for (c in s) when (c) { '<' -> b.append("&lt;"); '>' -> b.append("&gt;"); '&' -> b.append("&amp;"); '"' -> b.append("&quot;"); else -> b.append(c) }
    return b.toString()
}

private const val MAX_ENTRY = 80L * 1024 * 1024

fun ZipFile.bytes(path: String): ByteArray? {
    val e = getEntry(path) ?: getEntry(path.removePrefix("/")) ?: return null
    if (e.size > MAX_ENTRY) return null
    return getInputStream(e).use { it.readBytes() }
}

fun ZipFile.xml(path: String): Element? = bytes(path)?.let { parseXml(it) }

fun parseXml(b: ByteArray): Element? = runCatching {
    val f = DocumentBuilderFactory.newInstance()
    f.isNamespaceAware = true
    f.isExpandEntityReferences = false
    runCatching { f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
    f.newDocumentBuilder().parse(b.inputStream()).documentElement
}.getOrNull()

// ---- küçük DOM yardımcıları (ad alanı önekine bakmadan yerel adla) ----
fun Node.local(): String = localName ?: nodeName.substringAfter(':')
fun Element.kids(): List<Element> { val out = ArrayList<Element>(); var n = firstChild; while (n != null) { if (n is Element) out += n; n = n.nextSibling }; return out }
fun Element.kids(name: String): List<Element> = kids().filter { it.local() == name }
fun Element.kid(name: String): Element? { var n = firstChild; while (n != null) { if (n is Element && n.local() == name) return n; n = n.nextSibling }; return null }
fun Element.path(vararg names: String): Element? { var e: Element? = this; for (n in names) e = e?.kid(n); return e }
/** İlişki kimliği (r:id); aynı adlı düz "id" niteliğiyle karışmasın. */
fun Element.rid(): String? { val a = attributes; for (i in 0 until a.length) { val x = a.item(i); if (x.local() == "id" && x.namespaceURI?.contains("relationships") == true) return x.nodeValue }; return null }
fun Element.attr(name: String): String? { val a = attributes; for (i in 0 until a.length) { val x = a.item(i); if (x.local() == name) return x.nodeValue }; return null }
fun Element.find(name: String): Element? { for (k in kids()) { if (k.local() == name) return k; k.find(name)?.let { return it } }; return null }
fun Element.findAll(name: String, out: MutableList<Element> = ArrayList()): List<Element> { for (k in kids()) { if (k.local() == name) out += k; k.findAll(name, out) }; return out }

/** a/b/../c.png gibi göreli yolları çözer. */
fun resolvePath(baseDir: String, target: String): String {
    if (target.startsWith("/")) return target.removePrefix("/")
    val parts = ArrayList(baseDir.split('/').filter { it.isNotEmpty() })
    for (p in target.split('/')) when (p) { "", "." -> {}; ".." -> if (parts.isNotEmpty()) parts.removeAt(parts.size - 1); else -> parts += p }
    return parts.joinToString("/")
}

/** _rels dosyasından Id -> hedef yol. */
fun ZipFile.rels(partPath: String): Map<String, String> {
    val dir = partPath.substringBeforeLast('/', "")
    val relPath = (if (dir.isEmpty()) "" else "$dir/") + "_rels/" + partPath.substringAfterLast('/') + ".rels"
    val root = xml(relPath) ?: return emptyMap()
    return root.kids("Relationship").associate { r ->
        val t = r.attr("Target") ?: ""
        (r.attr("Id") ?: "") to if (r.attr("TargetMode") == "External") t else resolvePath(dir, t)
    }
}

private val PAGE_CSS = """
<meta name="viewport" content="width=device-width, initial-scale=1">
<style>
html{background:#e9ebef} body{margin:0;padding:18px 10px;font-family:'Calibri','Carlito','Roboto',sans-serif;color:#111;line-height:1.35}
.sayfa{background:#fff;max-width:820px;margin:0 auto 18px;padding:56px 64px;box-shadow:0 1px 6px rgba(0,0,0,.18);box-sizing:border-box;overflow-wrap:break-word}
@media (max-width:700px){.sayfa{padding:24px 18px}}
p{margin:0 0 .45em} h1,h2,h3,h4,h5,h6{margin:.7em 0 .35em;line-height:1.2}
table{border-collapse:collapse;margin:.5em 0;max-width:100%} td,th{border:1px solid #b9bec7;padding:3px 6px;vertical-align:top}
img{max-width:100%;height:auto} pre{white-space:pre-wrap;font-family:'Roboto Mono',monospace;font-size:13px}
.kutu{border:1px solid #c9ced6;padding:6px 10px;margin:.4em 0;border-radius:4px}
.tablo-alani{overflow:auto;background:#fff;max-width:none} .tablo-alani td{white-space:nowrap;font-size:13px}
.tablo-alani th{background:#f0f2f5;font-weight:600;font-size:12px;color:#555;position:sticky;top:0}
.sekmeler{display:flex;gap:6px;flex-wrap:wrap;margin:0 auto 10px;max-width:1200px} .sekmeler a{padding:5px 12px;border-radius:14px;background:#fff;color:#234;text-decoration:none;font-size:14px}
code{background:#f1f3f5;padding:1px 4px;border-radius:3px} blockquote{border-left:3px solid #ccd;margin:.5em 0;padding:.2em .9em;color:#444}
.not{color:#777;font-size:13px;text-align:center;margin:8px}
</style>"""

fun page(body: String, extraHead: String = ""): String = "<!doctype html><html><head><meta charset='utf-8'>$PAGE_CSS$extraHead</head><body>$body</body></html>"

// =====================================================================
// DOCX
// =====================================================================
object Docx {
    private class Num(val bullet: Boolean, val fmt: String)

    fun toHtml(z: ZipFile): String {
        val doc = z.xml("word/document.xml") ?: error("Belgenin içi okunamadı")
        val rels = z.rels("word/document.xml")
        val styles = HashMap<String, Pair<String, Int>>() // id -> (ad, başlık düzeyi 0=değil)
        val styleNum = HashMap<String, Pair<String, Int>>() // stilden gelen liste: id -> (numId, düzey)
        val basedOn = HashMap<String, String>()
        z.xml("word/styles.xml")?.kids("style")?.forEach { s ->
            val id = s.attr("styleId") ?: return@forEach
            s.kid("basedOn")?.attr("val")?.let { basedOn[id] = it }
            s.path("pPr", "numPr")?.let { np -> np.kid("numId")?.attr("val")?.let { n -> styleNum[id] = n to (np.kid("ilvl")?.attr("val")?.toIntOrNull() ?: 0) } }
            val name = s.kid("name")?.attr("val") ?: id
            val lvl = s.path("pPr", "outlineLvl")?.attr("val")?.toIntOrNull()
            val h = when {
                name.equals("Title", true) || name.equals("Konu Başlığı", true) -> 1
                Regex("(?i)(heading|başlık)\\s*(\\d)").find(name)?.let { true } == true -> Regex("(\\d)").find(name)!!.value.toInt().coerceIn(1, 6)
                lvl != null -> (lvl + 1).coerceIn(1, 6)
                else -> 0
            }
            styles[id] = name to h
        }
        val defSize = z.xml("word/styles.xml")?.path("docDefaults", "rPrDefault", "rPr", "sz")?.attr("val")?.toIntOrNull()?.div(2) ?: 11
        // numaralandırma
        val abstract = HashMap<String, Map<Int, Num>>()
        val nums = HashMap<String, String>()
        z.xml("word/numbering.xml")?.let { n ->
            n.kids("abstractNum").forEach { a ->
                abstract[a.attr("abstractNumId") ?: ""] = a.kids("lvl").associate { l ->
                    val fmt = l.kid("numFmt")?.attr("val") ?: "decimal"
                    (l.attr("ilvl")?.toIntOrNull() ?: 0) to Num(fmt == "bullet" || fmt == "none", fmt)
                }
            }
            n.kids("num").forEach { nm -> nums[nm.attr("numId") ?: ""] = nm.kid("abstractNumId")?.attr("val") ?: "" }
        }
        val counters = HashMap<String, IntArray>()
        val out = StringBuilder()
        val body = doc.kid("body") ?: doc

        fun runHtml(r: Element, sb: StringBuilder, link: String?) {
            val rp = r.kid("rPr")
            val css = StringBuilder()
            var open = ""; var close = ""
            if (rp != null) {
                fun on(n: String) = rp.kid(n)?.let { it.attr("val") != "0" && it.attr("val") != "false" } == true
                if (on("b")) { open += "<b>"; close = "</b>$close" }
                if (on("i")) { open += "<i>"; close = "</i>$close" }
                rp.kid("u")?.attr("val")?.let { if (it != "none") { open += "<u>"; close = "</u>$close" } }
                if (on("strike") || on("dstrike")) { open += "<s>"; close = "</s>$close" }
                rp.kid("vertAlign")?.attr("val")?.let { if (it == "superscript") { open += "<sup>"; close = "</sup>$close" } else if (it == "subscript") { open += "<sub>"; close = "</sub>$close" } }
                rp.kid("color")?.attr("val")?.let { if (it.length == 6 && it != "auto") css.append("color:#$it;") }
                rp.kid("sz")?.attr("val")?.toIntOrNull()?.let { css.append("font-size:${it / 2.0}pt;") }
                rp.kid("highlight")?.attr("val")?.let { if (it != "none") css.append("background:${it.lowercase()};") }
                rp.kid("shd")?.attr("fill")?.let { if (it.length == 6) css.append("background:#$it;") }
                rp.kid("rFonts")?.attr("ascii")?.let { css.append("font-family:'${esc(it)}',sans-serif;") }
                if (on("caps")) css.append("text-transform:uppercase;")
            }
            val inner = StringBuilder()
            for (k in r.kids()) when (k.local()) {
                "t" -> inner.append(esc(k.textContent))
                "tab" -> inner.append("&emsp;")
                "br", "cr" -> inner.append("<br>")
                "noBreakHyphen" -> inner.append("‑")
                "sym" -> k.attr("char")?.toIntOrNull(16)?.let { inner.append("&#$it;") }
                "drawing", "pict", "object", "AlternateContent" -> inner.append(drawingHtml(k, rels))
            }
            if (inner.isEmpty()) return
            if (link != null) sb.append("<a href=\"${esc(link)}\">")
            if (css.isNotEmpty()) sb.append("<span style=\"$css\">")
            sb.append(open).append(inner).append(close)
            if (css.isNotEmpty()) sb.append("</span>")
            if (link != null) sb.append("</a>")
        }

        fun paraInline(p: Element, sb: StringBuilder) {
            for (k in p.kids()) when (k.local()) {
                "r" -> runHtml(k, sb, null)
                "hyperlink" -> { val href = k.rid()?.let { rels[it] } ?: k.attr("anchor")?.let { "#$it" }; k.kids("r").forEach { runHtml(it, sb, href) } }
                "ins", "smartTag", "customXml", "sdtContent", "fldSimple" -> paraInline(k, sb)
                "sdt" -> k.kid("sdtContent")?.let { paraInline(it, sb) }
                "oMath", "oMathPara" -> sb.append("<i>").append(esc(k.textContent)).append("</i>")
            }
        }

        fun blocks(parent: Element, sb: StringBuilder) {
            for (el in parent.kids()) when (el.local()) {
                "p" -> {
                    val pp = el.kid("pPr")
                    val styleId = pp?.kid("pStyle")?.attr("val")
                    val h = styleId?.let { styles[it]?.second } ?: 0
                    val css = StringBuilder()
                    when (pp?.kid("jc")?.attr("val")) { "center" -> css.append("text-align:center;"); "right", "end" -> css.append("text-align:right;"); "both", "distribute" -> css.append("text-align:justify;") }
                    pp?.kid("ind")?.let { ind -> (ind.attr("left") ?: ind.attr("start"))?.toIntOrNull()?.let { if (it > 0) css.append("margin-left:${it / 20}pt;") }; ind.attr("firstLine")?.toIntOrNull()?.let { css.append("text-indent:${it / 20}pt;") } }
                    pp?.kid("shd")?.attr("fill")?.let { if (it.length == 6) css.append("background:#$it;") }
                    val inner = StringBuilder()
                    var styleList: Pair<String, Int>? = null
                    run { var sid = styleId; var k = 0; while (sid != null && k++ < 6) { styleNum[sid]?.let { styleList = it; return@run }; sid = basedOn[sid] } }
                    val np = pp?.kid("numPr")
                    if (np != null || styleList != null) {
                        val numId = np?.kid("numId")?.attr("val") ?: styleList?.first ?: ""
                        val lvl = np?.kid("ilvl")?.attr("val")?.toIntOrNull() ?: styleList?.second ?: 0
                        val def = abstract[nums[numId]]?.get(lvl)
                        if (numId != "0") {
                            css.append("margin-left:${1.4 * (lvl + 1)}em;text-indent:-1.1em;")
                            if (def == null || def.bullet) inner.append(if (lvl % 2 == 0) "•&ensp;" else "◦&ensp;")
                            else {
                                val c = counters.getOrPut(numId) { IntArray(9) }
                                c[lvl]++; for (j in lvl + 1 until 9) c[j] = 0
                                val n = c[lvl]
                                val label = when (def.fmt) { "lowerLetter" -> ('a' + (n - 1) % 26).toString(); "upperLetter" -> ('A' + (n - 1) % 26).toString(); "lowerRoman" -> roman(n).lowercase(); "upperRoman" -> roman(n); else -> n.toString() }
                                inner.append("$label.&ensp;")
                            }
                        }
                    }
                    val before = inner.length
                    paraInline(el, inner)
                    val tag = if (h > 0) "h$h" else "p"
                    if (inner.length == before && h == 0) sb.append("<p style=\"$css\">&nbsp;</p>")
                    else sb.append("<$tag style=\"$css\">").append(inner).append("</$tag>")
                }
                "tbl" -> {
                    sb.append("<table>")
                    for (tr in el.kids("tr")) {
                        sb.append("<tr>")
                        for (tc in tr.kids("tc")) {
                            val pr = tc.kid("tcPr")
                            if (pr?.kid("vMerge") != null && pr.kid("vMerge")?.attr("val") != "restart") { sb.append("<td style=\"border-top:none\"></td>"); continue }
                            val span = pr?.kid("gridSpan")?.attr("val")?.toIntOrNull() ?: 1
                            val bg = pr?.kid("shd")?.attr("fill")?.takeIf { it.length == 6 }?.let { " style=\"background:#$it\"" } ?: ""
                            sb.append("<td${if (span > 1) " colspan=\"$span\"" else ""}$bg>")
                            blocks(tc, sb)
                            sb.append("</td>")
                        }
                        sb.append("</tr>")
                    }
                    sb.append("</table>")
                }
                "sdt" -> el.kid("sdtContent")?.let { blocks(it, sb) }
                "customXml", "ins" -> blocks(el, sb)
            }
        }
        blocks(body, out)
        return page("<div class=\"sayfa\" style=\"font-size:${defSize}pt\">$out</div>")
    }

    /** Görsel ve metin kutuları. */
    private fun drawingHtml(d: Element, rels: Map<String, String>): String {
        val sb = StringBuilder()
        if (d.local() == "AlternateContent") {
            val choice = d.kid("Choice") ?: d.kid("Fallback") ?: return ""
            for (k in choice.kids()) sb.append(drawingHtml(k, rels))
            return sb.toString()
        }
        d.findAll("txbxContent").forEach { tb ->
            val texts = tb.findAll("p").joinToString("<br>") { p -> esc(p.findAll("t").joinToString("") { it.textContent }) }
            if (texts.isNotBlank()) sb.append("<div class=\"kutu\">$texts</div>")
        }
        if (sb.isNotEmpty()) return sb.toString()
        val blip = d.find("blip")
        val id = blip?.attr("embed") ?: blip?.attr("link") ?: d.find("imagedata")?.rid()
        val target = id?.let { rels[it] } ?: return ""
        val ext = d.find("extent")
        val w = ext?.attr("cx")?.toLongOrNull()?.div(9525)
        val style = if (w != null && w > 0) " style=\"width:${w}px\"" else ""
        return "<img src=\"$DOC_ZIP${esc(target)}\"$style>"
    }

    fun roman(n: Int): String {
        var x = n; val sb = StringBuilder()
        val v = intArrayOf(1000, 900, 500, 400, 100, 90, 50, 40, 10, 9, 5, 4, 1); val s = arrayOf("M", "CM", "D", "CD", "C", "XC", "L", "XL", "X", "IX", "V", "IV", "I")
        for (i in v.indices) while (x >= v[i]) { sb.append(s[i]); x -= v[i] }
        return sb.toString()
    }
}

// =====================================================================
// XLSX / ODS / CSV -> tablo
// =====================================================================
object Sheets {
    class Sheet(val name: String, val rows: List<List<String>>)

    private const val MAX_ROWS = 3000
    private const val MAX_COLS = 120

    fun colName(i: Int): String { var n = i + 1; val sb = StringBuilder(); while (n > 0) { val r = (n - 1) % 26; sb.append('A' + r); n = (n - 1) / 26 }; return sb.reverse().toString() }

    fun html(sheets: List<Sheet>, note: String = ""): String {
        val sb = StringBuilder()
        if (sheets.size > 1) {
            sb.append("<div class=\"sekmeler\">")
            sheets.forEachIndexed { i, s -> sb.append("<a href=\"#s$i\">${esc(s.name)}</a>") }
            sb.append("</div>")
        }
        sheets.forEachIndexed { i, s ->
            sb.append("<h3 id=\"s$i\" style=\"max-width:1200px;margin:10px auto\">${esc(s.name)}</h3><div class=\"sayfa tablo-alani\" style=\"padding:0;max-width:100%\"><table><tr><th></th>")
            val cols = (s.rows.maxOfOrNull { it.size } ?: 0).coerceAtMost(MAX_COLS)
            for (c in 0 until cols) sb.append("<th>${colName(c)}</th>")
            sb.append("</tr>")
            s.rows.take(MAX_ROWS).forEachIndexed { r, row ->
                sb.append("<tr><th>${r + 1}</th>")
                for (c in 0 until cols) sb.append("<td>").append(esc(row.getOrElse(c) { "" })).append("</td>")
                sb.append("</tr>")
            }
            sb.append("</table></div>")
            if (s.rows.size > MAX_ROWS) sb.append("<p class=\"not\">İlk $MAX_ROWS satır gösteriliyor (toplam ${s.rows.size}).</p>")
        }
        if (sheets.isEmpty()) sb.append("<p class=\"not\">Tabloda veri yok.</p>")
        if (note.isNotEmpty()) sb.append("<p class=\"not\">${esc(note)}</p>")
        return page(sb.toString())
    }

    private fun cellRef(r: String): Int { var c = 0; for (ch in r) { if (ch.isLetter()) c = c * 26 + (ch.uppercaseChar() - 'A' + 1) else break }; return c - 1 }

    fun xlsx(z: ZipFile): List<Sheet> {
        val wb = z.xml("xl/workbook.xml") ?: error("Tablo okunamadı")
        val rels = z.rels("xl/workbook.xml")
        val shared = z.xml("xl/sharedStrings.xml")?.kids("si")?.map { si -> si.findAll("t").filter { it.parentNode.let { p -> p is Element && p.local() != "rPh" } }.joinToString("") { it.textContent } } ?: emptyList()
        // tarih biçimli hücreler
        val dateStyles = HashSet<Int>()
        z.xml("xl/styles.xml")?.let { st ->
            val custom = st.kid("numFmts")?.kids("numFmt")?.associate { (it.attr("numFmtId")?.toIntOrNull() ?: -1) to (it.attr("formatCode") ?: "") } ?: emptyMap()
            st.kid("cellXfs")?.kids("xf")?.forEachIndexed { i, xf ->
                val id = xf.attr("numFmtId")?.toIntOrNull() ?: 0
                val code = custom[id] ?: ""
                if (id in 14..22 || (code.isNotEmpty() && Regex("(?i)[dmy]").containsMatchIn(code.replace(Regex("\"[^\"]*\""), "")) && !code.contains("0.0"))) dateStyles += i
            }
        }
        return wb.kid("sheets")?.kids("sheet")?.mapNotNull { sh ->
            val path = rels[sh.rid() ?: sh.attr("id") ?: ""] ?: return@mapNotNull null
            val x = z.xml(path) ?: return@mapNotNull null
            val rows = ArrayList<List<String>>()
            x.kid("sheetData")?.kids("row")?.forEach { row ->
                val rIdx = (row.attr("r")?.toIntOrNull() ?: (rows.size + 1)) - 1
                if (rIdx >= MAX_ROWS + 1) return@forEach
                while (rows.size < rIdx) rows.add(emptyList<String>())
                val cells = ArrayList<String>()
                row.kids("c").forEach { c ->
                    val ci = c.attr("r")?.let { cellRef(it) } ?: cells.size
                    if (ci >= MAX_COLS || ci < 0) return@forEach
                    while (cells.size < ci) cells += ""
                    val v = c.kid("v")?.textContent ?: ""
                    val s = c.attr("s")?.toIntOrNull()
                    cells += when (c.attr("t")) {
                        "s" -> shared.getOrElse(v.toIntOrNull() ?: -1) { "" }
                        "inlineStr" -> c.findAll("t").joinToString("") { it.textContent }
                        "b" -> if (v == "1") "DOĞRU" else "YANLIŞ"
                        "str", "e" -> v
                        else -> if (s != null && s in dateStyles) excelDate(v) else fmtNum(v)
                    }
                }
                rows += cells
            }
            Sheet(sh.attr("name") ?: "Sayfa", rows)
        } ?: emptyList()
    }

    fun fmtNum(v: String): String {
        val d = v.toDoubleOrNull() ?: return v
        if (d == Math.floor(d) && kotlin.math.abs(d) < 1e15) return d.toLong().toString()
        return "%.10g".format(java.util.Locale.ROOT, d).trimEnd('0').trimEnd('.').let { if (it.contains('e')) v else it }
    }

    fun excelDate(v: String): String {
        val d = v.toDoubleOrNull() ?: return v
        val ms = ((d - 25569) * 86400000).toLong()
        val f = if (d % 1.0 == 0.0) "dd.MM.yyyy" else "dd.MM.yyyy HH:mm"
        return java.text.SimpleDateFormat(f, java.util.Locale.ROOT).apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }.format(java.util.Date(ms))
    }

    fun ods(z: ZipFile): List<Sheet> {
        val c = z.xml("content.xml") ?: error("Tablo okunamadı")
        return c.findAll("table").filter { it.namespaceURI?.contains("table") == true }.map { t ->
            val rows = ArrayList<List<String>>()
            for (row in t.findAll("table-row")) {
                if (rows.size > MAX_ROWS) break
                val cells = ArrayList<String>()
                for (cell in row.kids().filter { it.local() == "table-cell" || it.local() == "covered-table-cell" }) {
                    val rep = (cell.attr("number-columns-repeated")?.toIntOrNull() ?: 1).coerceAtMost(MAX_COLS)
                    val txt = cell.kids("p").joinToString("\n") { it.textContent }
                    repeat(rep) { if (cells.size < MAX_COLS) cells += txt }
                }
                while (cells.isNotEmpty() && cells.last().isEmpty()) cells.removeAt(cells.size - 1)
                val rrep = (row.attr("number-rows-repeated")?.toIntOrNull() ?: 1).coerceAtMost(if (cells.isEmpty()) 1 else 200)
                repeat(rrep) { rows += cells }
            }
            while (rows.isNotEmpty() && rows.last().isEmpty()) rows.removeAt(rows.size - 1)
            Sheet(t.attr("name") ?: "Sayfa", rows)
        }
    }

    fun csv(text: String): List<Sheet> {
        val firstLine = text.lineSequence().firstOrNull() ?: ""
        val delim = listOf('\t', ';', ',', '|').maxByOrNull { d -> firstLine.count { it == d } } ?: ','
        val rows = ArrayList<List<String>>()
        var row = ArrayList<String>(); val cell = StringBuilder(); var q = false; var i = 0
        while (i < text.length && rows.size <= MAX_ROWS) {
            val ch = text[i]
            if (q) { if (ch == '"') { if (i + 1 < text.length && text[i + 1] == '"') { cell.append('"'); i++ } else q = false } else cell.append(ch) }
            else when (ch) {
                '"' -> q = true
                delim -> { row += cell.toString(); cell.clear() }
                '\n' -> { row += cell.toString(); cell.clear(); rows += row; row = ArrayList() }
                '\r' -> {}
                else -> cell.append(ch)
            }
            i++
        }
        if (cell.isNotEmpty() || row.isNotEmpty()) { row += cell.toString(); rows += row }
        return listOf(Sheet("Tablo", rows))
    }
}

// =====================================================================
// ODT
// =====================================================================
object Odt {
    fun toHtml(z: ZipFile): String {
        val c = z.xml("content.xml") ?: error("Belgenin içi okunamadı")
        val styleCss = HashMap<String, String>()
        fun readStyles(root: Element?) {
            root?.findAll("style")?.forEach { s ->
                val name = s.attr("name") ?: return@forEach
                val tp = s.kid("text-properties"); val pp = s.kid("paragraph-properties")
                val css = StringBuilder()
                tp?.attr("font-weight")?.let { if (it == "bold" || (it.toIntOrNull() ?: 400) >= 600) css.append("font-weight:bold;") }
                tp?.attr("font-style")?.let { if (it == "italic") css.append("font-style:italic;") }
                tp?.attr("text-underline-style")?.let { if (it != "none") css.append("text-decoration:underline;") }
                tp?.attr("text-line-through-style")?.let { if (it != "none") css.append("text-decoration:line-through;") }
                tp?.attr("color")?.let { css.append("color:$it;") }
                tp?.attr("font-size")?.let { if (!it.endsWith("%")) css.append("font-size:$it;") }
                tp?.attr("background-color")?.let { if (it != "transparent") css.append("background:$it;") }
                pp?.attr("text-align")?.let { css.append("text-align:${if (it == "end") "right" else if (it == "start") "left" else it};") }
                pp?.attr("margin-left")?.let { css.append("margin-left:$it;") }
                styleCss[name] = css.toString()
            }
        }
        readStyles(z.xml("styles.xml")); readStyles(c.kid("automatic-styles"))
        val sb = StringBuilder()
        fun inline(e: Element, out: StringBuilder) {
            var n = e.firstChild
            while (n != null) {
                if (n.nodeType == Node.TEXT_NODE) out.append(esc(n.nodeValue))
                else if (n is Element) when (n.local()) {
                    "span" -> { val css = n.attr("style-name")?.let { styleCss[it] } ?: ""; out.append("<span style=\"$css\">"); inline(n, out); out.append("</span>") }
                    "a" -> { out.append("<a href=\"${esc(n.attr("href") ?: "")}\">"); inline(n, out); out.append("</a>") }
                    "s" -> repeat((n.attr("c")?.toIntOrNull() ?: 1).coerceAtMost(50)) { out.append("&nbsp;") }
                    "tab" -> out.append("&emsp;")
                    "line-break" -> out.append("<br>")
                    "frame" -> frame(n, out)
                    "note" -> {}
                    else -> inline(n, out)
                }
                n = n.nextSibling
            }
        }
        fun blocks(e: Element, out: StringBuilder, depth: Int = 0) {
            for (k in e.kids()) when (k.local()) {
                "h" -> { val l = (k.attr("outline-level")?.toIntOrNull() ?: 1).coerceIn(1, 6); out.append("<h$l style=\"${k.attr("style-name")?.let { styleCss[it] } ?: ""}\">"); inline(k, out); out.append("</h$l>") }
                "p" -> { out.append("<p style=\"${k.attr("style-name")?.let { styleCss[it] } ?: ""}\">"); val before = out.length; inline(k, out); if (out.length == before) out.append("&nbsp;"); out.append("</p>") }
                "list" -> { out.append("<ul>"); k.kids("list-item").forEach { li -> out.append("<li>"); blocks(li, out, depth + 1); out.append("</li>") }; out.append("</ul>") }
                "table" -> {
                    out.append("<table>")
                    k.findAll("table-row").forEach { r -> out.append("<tr>"); r.kids().filter { it.local() == "table-cell" }.forEach { cell -> val span = cell.attr("number-columns-spanned")?.toIntOrNull() ?: 1; out.append("<td${if (span > 1) " colspan=\"$span\"" else ""}>"); blocks(cell, out, depth + 1); out.append("</td>") }; out.append("</tr>") }
                    out.append("</table>")
                }
                "section", "text", "index-body", "table-of-content" -> blocks(k, out, depth)
                "frame" -> frame(k, out)
            }
        }
        blocks(c.find("text") ?: c, sb)
        return page("<div class=\"sayfa\" style=\"font-size:12pt\">$sb</div>")
    }

    private fun frame(f: Element, out: StringBuilder) {
        f.kid("image")?.attr("href")?.let { if (!it.startsWith("http")) out.append("<img src=\"$DOC_ZIP${esc(it.removePrefix("./"))}\" style=\"width:${f.attr("width") ?: "auto"}\">") }
        f.kid("text-box")?.let { tb -> out.append("<div class=\"kutu\">${esc(tb.textContent)}</div>") }
    }
}

// =====================================================================
// EPUB
// =====================================================================
object Epub {
    class Book(val title: String, val chapters: List<Pair<String, String>>) // (başlık, zip yolu)

    fun read(z: ZipFile): Book {
        val container = z.xml("META-INF/container.xml") ?: error("E-kitap okunamadı")
        val opfPath = container.find("rootfile")?.attr("full-path") ?: error("E-kitap okunamadı")
        val opf = z.xml(opfPath) ?: error("E-kitap okunamadı")
        val dir = opfPath.substringBeforeLast('/', "")
        val manifest = opf.kid("manifest")?.kids("item")?.associate { (it.attr("id") ?: "") to resolvePath(dir, it.attr("href") ?: "") } ?: emptyMap()
        val title = opf.find("title")?.textContent ?: "E-kitap"
        // içindekilerden başlıklar (varsa)
        val names = HashMap<String, String>()
        opf.kid("manifest")?.kids("item")?.firstOrNull { it.attr("properties")?.contains("nav") == true }?.let { nav ->
            val navPath = resolvePath(dir, nav.attr("href") ?: "")
            z.xml(navPath)?.findAll("a")?.forEach { a -> names[resolvePath(navPath.substringBeforeLast('/', ""), (a.attr("href") ?: "").substringBefore('#'))] = a.textContent.trim() }
        }
        if (names.isEmpty()) manifest.values.firstOrNull { it.endsWith(".ncx") }?.let { ncx ->
            z.xml(ncx)?.findAll("navPoint")?.forEach { np -> val src = np.find("content")?.attr("src") ?: return@forEach; names[resolvePath(ncx.substringBeforeLast('/', ""), src.substringBefore('#'))] = np.find("text")?.textContent?.trim() ?: "" }
        }
        val spine = opf.kid("spine")?.kids("itemref")?.mapNotNull { manifest[it.attr("idref") ?: ""] } ?: emptyList()
        return Book(title, spine.mapIndexed { i, p -> (names[p]?.takeIf { it.isNotBlank() } ?: "Bölüm ${i + 1}") to p })
    }
}

// =====================================================================
// Markdown, RTF, düz metin
// =====================================================================
object TextDocs {
    fun plain(text: String): String = page("<div class=\"sayfa\"><pre>${esc(text)}</pre></div>")

    private fun mdInline(s: String): String {
        var t = esc(s)
        t = t.replace(Regex("`([^`]+)`"), "<code>$1</code>")
        t = t.replace(Regex("!\\[([^\\]]*)]\\(([^)\\s]+)[^)]*\\)"), "<img alt=\"$1\" src=\"$2\">")
        t = t.replace(Regex("\\[([^\\]]+)]\\(([^)\\s]+)[^)]*\\)"), "<a href=\"$2\">$1</a>")
        t = t.replace(Regex("\\*\\*(.+?)\\*\\*"), "<b>$1</b>").replace(Regex("__(.+?)__"), "<b>$1</b>")
        t = t.replace(Regex("(?<![*\\w])\\*(?!\\s)(.+?)(?<!\\s)\\*(?!\\*)"), "<i>$1</i>").replace(Regex("(?<!\\w)_(?!\\s)(.+?)(?<!\\s)_(?!\\w)"), "<i>$1</i>")
        t = t.replace(Regex("~~(.+?)~~"), "<s>$1</s>")
        return t
    }

    fun markdown(md: String): String {
        val lines = md.replace("\r", "").split('\n')
        val sb = StringBuilder()
        var i = 0
        var para = StringBuilder()
        fun flush() { if (para.isNotBlank()) sb.append("<p>").append(mdInline(para.toString().trim())).append("</p>"); para = StringBuilder() }
        while (i < lines.size) {
            val l = lines[i]
            val t = l.trim()
            when {
                t.startsWith("```") || t.startsWith("~~~") -> {
                    flush(); val code = StringBuilder(); i++
                    while (i < lines.size && !lines[i].trim().startsWith("```") && !lines[i].trim().startsWith("~~~")) { code.append(lines[i]).append('\n'); i++ }
                    sb.append("<pre style=\"background:#f6f8fa;padding:10px;border-radius:6px\">").append(esc(code.toString())).append("</pre>")
                }
                Regex("^#{1,6}\\s").containsMatchIn(t) -> { flush(); val n = t.takeWhile { it == '#' }.length; sb.append("<h$n>").append(mdInline(t.drop(n).trim().trimEnd('#').trim())).append("</h$n>") }
                Regex("^(-{3,}|\\*{3,}|_{3,})$").matches(t) -> { flush(); sb.append("<hr>") }
                t.startsWith(">") -> { flush(); sb.append("<blockquote>").append(mdInline(t.removePrefix(">").trim())).append("</blockquote>") }
                Regex("^([-*+]|\\d+[.)])\\s").containsMatchIn(t) -> {
                    flush()
                    val ordered = t[0].isDigit()
                    sb.append(if (ordered) "<ol>" else "<ul>")
                    while (i < lines.size && Regex("^\\s*([-*+]|\\d+[.)])\\s").containsMatchIn(lines[i])) {
                        val item = lines[i].trim().replaceFirst(Regex("^([-*+]|\\d+[.)])\\s+"), "")
                        val box = when { item.startsWith("[ ] ") -> "☐ " + item.drop(4); item.startsWith("[x] ", true) -> "☑ " + item.drop(4); else -> item }
                        val indent = lines[i].takeWhile { it == ' ' }.length / 2
                        sb.append("<li style=\"margin-left:${indent}em\">").append(mdInline(box)).append("</li>"); i++
                    }
                    sb.append(if (ordered) "</ol>" else "</ul>"); continue
                }
                t.startsWith("|") && i + 1 < lines.size && Regex("^\\|?\\s*:?-{2,}").containsMatchIn(lines[i + 1].trim()) -> {
                    flush()
                    fun cells(s: String) = s.trim().trim('|').split('|').map { it.trim() }
                    sb.append("<table><tr>"); cells(t).forEach { sb.append("<th>").append(mdInline(it)).append("</th>") }; sb.append("</tr>")
                    i += 2
                    while (i < lines.size && lines[i].trim().startsWith("|")) { sb.append("<tr>"); cells(lines[i]).forEach { sb.append("<td>").append(mdInline(it)).append("</td>") }; sb.append("</tr>"); i++ }
                    sb.append("</table>"); continue
                }
                t.isEmpty() -> flush()
                else -> para.append(t).append(if (l.endsWith("  ")) "<br>" else " ")
            }
            i++
        }
        flush()
        return page("<div class=\"sayfa\">$sb</div>")
    }

    /** RTF'den metni çıkarır (kalın/italik korunur, Türkçe karakterler çözülür). */
    fun rtf(src: String): String {
        val sb = StringBuilder()
        var codepage = Charset.forName("windows-1254")
        val skipDest = setOf("fonttbl", "colortbl", "stylesheet", "info", "pict", "header", "footer", "headerl", "headerr", "footerl", "footerr", "object", "themedata", "colorschememapping", "latentstyles", "datastore", "xmlnstbl", "listtable", "listoverridetable", "rsidtbl", "generator", "fldinst", "bkmkstart", "bkmkend", "shppict", "nonshppict")
        class St(var skip: Boolean, var uc: Int, var bold: Boolean, var italic: Boolean)
        val stack = ArrayDeque<St>()
        var st = St(false, 1, false, false)
        var i = 0
        var pendingSkip = 0
        var openB = false; var openI = false
        fun syncFmt() {
            if (st.skip) return
            if (openB != st.bold) { sb.append(if (st.bold) "<b>" else "</b>"); openB = st.bold }
            if (openI != st.italic) { sb.append(if (st.italic) "<i>" else "</i>"); openI = st.italic }
        }
        fun emit(s: String) { if (!st.skip) { if (pendingSkip > 0) { pendingSkip--; return }; syncFmt(); sb.append(s) } }
        val bytes = ArrayList<Byte>()
        fun flushBytes() { if (bytes.isNotEmpty()) { val s = String(bytes.toByteArray(), codepage); bytes.clear(); emit(esc(s)) } }
        while (i < src.length) {
            val c = src[i]
            when (c) {
                '{' -> { flushBytes(); stack.addLast(St(st.skip, st.uc, st.bold, st.italic)); i++ }
                '}' -> { flushBytes(); st = stack.removeLastOrNull() ?: st; i++ }
                '\\' -> {
                    i++
                    if (i >= src.length) break
                    val n = src[i]
                    if (n == '\'') { val h = src.substring(i + 1, minOf(i + 3, src.length)); h.toIntOrNull(16)?.let { if (!st.skip) { if (pendingSkip > 0) pendingSkip-- else bytes += it.toByte() } }; i += 3; continue }
                    flushBytes()
                    if (!n.isLetter()) {
                        when (n) { '*' -> st.skip = true; '~' -> emit("&nbsp;"); '-' -> {}; '_' -> emit("‑"); '\n', '\r' -> emit("<br>"); else -> emit(esc(n.toString())) }
                        i++; continue
                    }
                    val start = i
                    while (i < src.length && src[i].isLetter()) i++
                    val word = src.substring(start, i)
                    val numStart = i
                    if (i < src.length && (src[i] == '-' || src[i].isDigit())) { i++; while (i < src.length && src[i].isDigit()) i++ }
                    val num = src.substring(numStart, i).toIntOrNull()
                    if (i < src.length && src[i] == ' ') i++
                    when (word) {
                        "par", "line" -> emit("<br>")
                        "tab" -> emit("&emsp;")
                        "cell" -> emit(" │ ")
                        "row" -> emit("<br>")
                        "u" -> if (num != null) { emit("&#${if (num < 0) num + 65536 else num};"); pendingSkip = st.uc }
                        "uc" -> st.uc = num ?: 1
                        "b" -> st.bold = num != 0
                        "i" -> st.italic = num != 0
                        "plain" -> { st.bold = false; st.italic = false }
                        "ansicpg" -> num?.let { runCatching { codepage = Charset.forName("windows-$it") } }
                        "emdash" -> emit("—"); "endash" -> emit("–"); "bullet" -> emit("•"); "lquote" -> emit("‘"); "rquote" -> emit("’"); "ldblquote" -> emit("“"); "rdblquote" -> emit("”")
                        else -> if (word in skipDest) st.skip = true
                    }
                }
                '\r', '\n' -> i++
                else -> { if (!st.skip) { if (pendingSkip > 0) pendingSkip-- else if (c.code < 128) bytes += c.code.toByte() else { flushBytes(); emit(esc(c.toString())) } }; i++ }
            }
        }
        flushBytes()
        if (openB) sb.append("</b>"); if (openI) sb.append("</i>")
        return page("<div class=\"sayfa\" style=\"font-size:12pt\">$sb</div>")
    }
}

// =====================================================================
// Eski Office dosyaları (Word 97-2003 .doc, PowerPoint .ppt, Excel .xls): bileşik dosya okuyucu
// =====================================================================
class Cfb(file: File) {
    private val data: ByteBuffer
    private val secSize: Int
    private val miniSize: Int
    private val fat: IntArray
    private val miniFat: IntArray
    private val miniCutoff: Int
    private val entries = ArrayList<Triple<String, Int, Long>>() // ad, başlangıç, boy
    private var rootStart = 0
    private var rootSize = 0L

    init {
        val raf = RandomAccessFile(file, "r")
        val len = raf.length()
        require(len in 512..(300L * 1024 * 1024)) { "Dosya çok büyük ya da bozuk" }
        val arr = ByteArray(len.toInt()); raf.readFully(arr); raf.close()
        data = ByteBuffer.wrap(arr).order(ByteOrder.LITTLE_ENDIAN)
        require(data.getLong(0) == 0xE11AB1A1E011CFD0uL.toLong()) { "Eski Office dosyası değil" }
        secSize = 1 shl data.getShort(0x1E).toInt()
        miniSize = 1 shl data.getShort(0x20).toInt()
        miniCutoff = data.getInt(0x38)
        val nFat = data.getInt(0x2C)
        val difat = ArrayList<Int>()
        for (k in 0 until 109) { val s = data.getInt(0x4C + k * 4); if (s >= 0) difat += s }
        var dif = data.getInt(0x44); var guard = 0
        while (dif >= 0 && difat.size < nFat && guard++ < 10000) {
            val off = (dif + 1) * secSize
            for (k in 0 until secSize / 4 - 1) { val s = data.getInt(off + k * 4); if (s >= 0) difat += s }
            dif = data.getInt(off + secSize - 4)
        }
        val per = secSize / 4
        fat = IntArray(difat.size * per)
        difat.forEachIndexed { j, s -> val off = (s + 1) * secSize; for (k in 0 until per) if (off + k * 4 + 4 <= arr.size) fat[j * per + k] = data.getInt(off + k * 4) }
        val dir = chain(data.getInt(0x30))
        for (pos in 0 until dir.size / 128) {
            val o = pos * 128
            val nameLen = ((dir[o + 0x40].toInt() and 0xFF) or ((dir[o + 0x41].toInt() and 0xFF) shl 8)).coerceIn(0, 64)
            val name = String(dir, o, maxOf(0, nameLen - 2), Charsets.UTF_16LE)
            val type = dir[o + 0x42].toInt()
            val bb = ByteBuffer.wrap(dir, o, 128).order(ByteOrder.LITTLE_ENDIAN)
            val start = bb.getInt(o + 0x74)
            val size = bb.getInt(o + 0x78).toLong() and 0xFFFFFFFFL
            if (type == 5) { rootStart = start; rootSize = size }
            if (type == 2) entries += Triple(name, start, size)
        }
        val mf = chain(data.getInt(0x3C))
        miniFat = IntArray(mf.size / 4) { ByteBuffer.wrap(mf).order(ByteOrder.LITTLE_ENDIAN).getInt(it * 4) }
    }

    private fun chain(start: Int, limit: Long = Long.MAX_VALUE): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        var s = start; var guard = 0
        val arr = data.array()
        while (s >= 0 && s < fat.size && out.size() < limit && guard++ < 2_000_000) {
            val off = (s + 1) * secSize
            if (off + secSize > arr.size) { out.write(arr, off, maxOf(0, arr.size - off)); break }
            out.write(arr, off, secSize)
            s = fat[s]
        }
        return out.toByteArray()
    }

    private val miniStream by lazy { chain(rootStart, rootSize) }

    fun stream(name: String): ByteArray? {
        val e = entries.firstOrNull { it.first.equals(name, true) } ?: return null
        val size = e.third
        if (size < miniCutoff) {
            val out = java.io.ByteArrayOutputStream(); var s = e.second; var guard = 0
            while (s >= 0 && s < miniFat.size && out.size() < size && guard++ < 1_000_000) {
                val off = s * miniSize
                if (off + miniSize > miniStream.size) break
                out.write(miniStream, off, miniSize); s = miniFat[s]
            }
            return out.toByteArray().copyOf(size.toInt().coerceAtMost(out.size()))
        }
        val b = chain(e.second, size)
        return b.copyOf(size.toInt().coerceAtMost(b.size))
    }

    fun names() = entries.map { it.first }
}

object OldOffice {
    private fun le16(b: ByteArray, o: Int) = (b[o].toInt() and 0xFF) or ((b[o + 1].toInt() and 0xFF) shl 8)
    private fun le32(b: ByteArray, o: Int) = le16(b, o) or (le16(b, o + 2) shl 16)

    /** Word 97-2003: metin parçaları tablosundan ana metni okur. */
    fun docText(cfb: Cfb): String {
        val wd = cfb.stream("WordDocument") ?: error("Word belgesi okunamadı")
        val flags = le16(wd, 0x0A)
        if (flags and 0x0100 != 0) error("Bu Word belgesi şifreli")
        val table = cfb.stream(if (flags and 0x0200 != 0) "1Table" else "0Table") ?: error("Word belgesi okunamadı")
        val ccpText = le32(wd, 0x4C)
        val fcClx = le32(wd, 0x1A2); val lcbClx = le32(wd, 0x1A6)
        val sb = StringBuilder()
        var p = fcClx
        while (p < fcClx + lcbClx && p < table.size) {
            when (table[p].toInt()) {
                1 -> p += 3 + le16(table, p + 1)
                2 -> {
                    val lcb = le32(table, p + 1); val base = p + 5
                    val n = (lcb - 4) / 12
                    for (k in 0 until n) {
                        if (sb.length >= ccpText) break
                        val cpStart = le32(table, base + k * 4); val cpEnd = le32(table, base + (k + 1) * 4)
                        val pcd = base + (n + 1) * 4 + k * 8
                        val fcRaw = le32(table, pcd + 2)
                        val compressed = fcRaw and 0x40000000 != 0
                        val fc = fcRaw and 0x3FFFFFFF
                        val count = (cpEnd - cpStart).coerceAtMost(ccpText - sb.length)
                        if (compressed) { val off = fc / 2; for (c in 0 until count) if (off + c < wd.size) sb.append(cp1252(wd[off + c].toInt() and 0xFF)) }
                        else for (c in 0 until count) if (fc + c * 2 + 1 < wd.size) sb.append(le16(wd, fc + c * 2).toChar())
                    }
                    break
                }
                else -> break
            }
        }
        if (sb.isEmpty() && ccpText > 0) {
            // parça tablosu yoksa: eski düz düzen (fcMin)
            val fcMin = le32(wd, 0x18)
            for (c in 0 until ccpText) if (fcMin + c < wd.size) sb.append(cp1252(wd[fcMin + c].toInt() and 0xFF))
        }
        // alan kodlarını at, sonucu tut
        val out = StringBuilder(); var depth = 0; val inCode = ArrayDeque<Boolean>()
        for (ch in sb) when (ch.code) {
            0x13 -> { inCode.addLast(true); depth++ }
            0x14 -> { if (inCode.isNotEmpty()) { inCode.removeLast(); inCode.addLast(false) } }
            0x15 -> { inCode.removeLastOrNull(); depth-- }
            else -> if (inCode.none { it }) when (ch.code) {
                0x0D -> out.append('\n'); 0x07 -> out.append('\t'); 0x0B -> out.append('\n'); 0x0C -> out.append("\n\n")
                0x1E -> out.append('-'); 0x1F, 0x01, 0x08, 0x05, 0x02 -> {}
                else -> if (ch.code >= 0x20 || ch == '\t') out.append(ch)
            }
        }
        return out.toString()
    }

    private val cp1252Hi = "€\u0081‚ƒ„…†‡ˆ‰Š‹Œ\u008DŽ\u008F\u0090‘’“”•–—˜™š›œ\u009DžŸ"
    private fun cp1252(b: Int): Char = if (b in 0x80..0x9F) cp1252Hi[b - 0x80] else b.toChar()

    fun docHtml(cfb: Cfb): String {
        val text = docText(cfb)
        val paras = text.split('\n')
        val sb = StringBuilder()
        var inTable = false
        for (p in paras) {
            if (p.contains('\t') && p.count { it == '\t' } >= 1 && p.endsWith('\t')) {
                if (!inTable) { sb.append("<table>"); inTable = true }
                sb.append("<tr>"); p.trimEnd('\t').split('\t').forEach { sb.append("<td>").append(esc(it)).append("</td>") }; sb.append("</tr>")
            } else {
                if (inTable) { sb.append("</table>"); inTable = false }
                sb.append("<p>").append(if (p.isBlank()) "&nbsp;" else esc(p)).append("</p>")
            }
        }
        if (inTable) sb.append("</table>")
        return page("<div class=\"sayfa\" style=\"font-size:12pt\">$sb</div><p class=\"not\">Eski Word biçimi: yazı gösteriliyor; resimler ve yazı biçimleri bu biçimde gösterilemiyor.</p>")
    }

    /** PowerPoint 97-2003: her slaydın yazıları. */
    fun pptSlides(cfb: Cfb): List<List<String>> {
        val d = cfb.stream("PowerPoint Document") ?: error("Sunum okunamadı")
        val slides = ArrayList<MutableList<String>>()
        var current: MutableList<String>? = null
        fun walk(start: Int, end: Int, depth: Int) {
            var p = start
            while (p + 8 <= end && p + 8 <= d.size) {
                val verInst = le16(d, p); val type = le16(d, p + 2); val len = le32(d, p + 4)
                val body = p + 8
                if (len < 0 || body + len > d.size) return
                val container = verInst and 0x0F == 0x0F
                when (type) {
                    0x03F3 -> { current = ArrayList<String>().also { slides += it } } // SlidePersistAtom: yeni slayt
                    0x0FA0 -> current?.add(String(d, body, len, Charsets.UTF_16LE))
                    0x0FA8 -> current?.add(String(ByteArray(len) { d[body + it] }.map { cp1252(it.toInt() and 0xFF) }.toCharArray()))
                }
                if (container && depth < 12) walk(body, body + len, depth + 1)
                p = body + len
            }
        }
        walk(0, d.size, 0)
        return slides.filter { it.isNotEmpty() }.map { s -> s.map { it.replace('\r', '\n').replace('\u000B', '\n') } }
    }

    fun pptHtml(cfb: Cfb): String {
        val slides = pptSlides(cfb)
        val sb = StringBuilder()
        slides.forEachIndexed { i, s ->
            sb.append("<div class=\"sayfa\" style=\"aspect-ratio:16/9;padding:28px 40px\"><div class=\"not\" style=\"text-align:left\">Slayt ${i + 1}</div>")
            s.forEachIndexed { j, t -> if (j == 0) sb.append("<h2>").append(esc(t)).append("</h2>") else t.split('\n').forEach { line -> if (line.isNotBlank()) sb.append("<p>• ").append(esc(line)).append("</p>") } }
            sb.append("</div>")
        }
        if (slides.isEmpty()) sb.append("<p class=\"not\">Bu sunumda yazı bulunamadı.</p>")
        return page(sb.toString() + "<p class=\"not\">Eski PowerPoint biçimi: slaytların yazıları gösteriliyor; tasarım ve resimler bu biçimde gösterilemiyor.</p>")
    }

    /** Excel 97-2003: ortak yazılar ve sayılar. */
    fun xlsSheets(cfb: Cfb): List<Sheets.Sheet> {
        val d = cfb.stream("Workbook") ?: cfb.stream("Book") ?: error("Tablo okunamadı")
        val sst = ArrayList<String>()
        val names = ArrayList<String>()
        val sheets = ArrayList<HashMap<Int, HashMap<Int, String>>>()
        var cur: HashMap<Int, HashMap<Int, String>>? = null
        var p = 0
        // SST, CONTINUE kayıtlarıyla bölünebilir: hepsini bir araya getir
        fun readSst(start: Int, firstLen: Int) {
            val chunks = ArrayList<Pair<Int, Int>>(); chunks += start to firstLen
            var q = start + firstLen
            while (q + 4 <= d.size && le16(d, q) == 0x003C) { val l = le16(d, q + 2); chunks += (q + 4) to l; q += 4 + l }
            var ci = 0; var off = chunks[0].first + 12; var end = chunks[0].first + chunks[0].second
            val total = le32(d, chunks[0].first + 8)
            fun ensure() { if (off >= end && ci + 1 < chunks.size) { ci++; off = chunks[ci].first; end = off + chunks[ci].second } }
            for (k in 0 until total) {
                ensure(); if (off + 3 > d.size) break
                var cch = le16(d, off); off += 2
                var flags = d[off].toInt(); off++
                val rich = flags and 0x08 != 0; val ext = flags and 0x04 != 0
                var runs = 0; var extLen = 0
                if (rich) { runs = le16(d, off); off += 2 }
                if (ext) { extLen = le32(d, off); off += 4 }
                val sb = StringBuilder()
                while (cch > 0) {
                    ensure()
                    val wide = flags and 0x01 != 0
                    val avail = if (wide) (end - off) / 2 else end - off
                    val n = minOf(cch, maxOf(avail, 0))
                    for (c in 0 until n) sb.append(if (wide) le16(d, off + c * 2).toChar() else cp1252(d[off + c].toInt() and 0xFF))
                    off += if (wide) n * 2 else n
                    cch -= n
                    if (cch > 0) { if (ci + 1 >= chunks.size) break; ci++; off = chunks[ci].first; end = off + chunks[ci].second; flags = d[off].toInt(); off++ }
                }
                off += runs * 4 + extLen
                sst += sb.toString()
            }
        }
        while (p + 4 <= d.size) {
            val type = le16(d, p); val len = le16(d, p + 2); val b = p + 4
            if (b + len > d.size) break
            when (type) {
                0x0085 -> { val cch = d[b + 6].toInt() and 0xFF; val wide = d[b + 7].toInt() and 1 != 0; names += if (wide) String(d, b + 8, cch * 2, Charsets.UTF_16LE) else String(ByteArray(cch) { d[b + 8 + it] }, Charsets.ISO_8859_1) }
                0x00FC -> readSst(p, 4 + len)
                0x0809 -> { val dt = le16(d, b + 2); if (dt == 0x0010) { cur = HashMap(); sheets += cur!! } else cur = null }
                0x00FD -> cur?.getOrPut(le16(d, b)) { HashMap() }?.put(le16(d, b + 2), sst.getOrElse(le32(d, b + 6)) { "" })
                0x0203 -> cur?.getOrPut(le16(d, b)) { HashMap() }?.put(le16(d, b + 2), Sheets.fmtNum(java.lang.Double.longBitsToDouble(ByteBuffer.wrap(d, b + 6, 8).order(ByteOrder.LITTLE_ENDIAN).long).toString()))
                0x027E -> { val rk = le32(d, b + 6); cur?.getOrPut(le16(d, b)) { HashMap() }?.put(le16(d, b + 2), Sheets.fmtNum(rkValue(rk).toString())) }
                0x00BD -> { val row = le16(d, b); val first = le16(d, b + 2); val n = (len - 6) / 6; for (k in 0 until n) cur?.getOrPut(row) { HashMap() }?.put(first + k, Sheets.fmtNum(rkValue(le32(d, b + 4 + k * 6 + 2)).toString())) }
                0x0204 -> { val cch = le16(d, b + 6); cur?.getOrPut(le16(d, b)) { HashMap() }?.put(le16(d, b + 2), String(d, b + 8, minOf(cch, len - 8).coerceAtLeast(0), Charsets.ISO_8859_1)) }
                0x0006 -> { val v = ByteBuffer.wrap(d, b + 6, 8).order(ByteOrder.LITTLE_ENDIAN).long; if ((v ushr 48).toInt() != 0xFFFF) cur?.getOrPut(le16(d, b)) { HashMap() }?.put(le16(d, b + 2), Sheets.fmtNum(java.lang.Double.longBitsToDouble(v).toString())) }
            }
            p = b + len
        }
        return sheets.mapIndexed { i, m ->
            val maxR = m.keys.maxOrNull() ?: -1
            val rows = (0..maxR).map { r -> val row = m[r] ?: emptyMap<Int, String>(); val maxC = row.keys.maxOrNull() ?: -1; (0..maxC).map { row[it] ?: "" } }
            Sheets.Sheet(names.getOrElse(i) { "Sayfa ${i + 1}" }, rows)
        }
    }

    private fun rkValue(rk: Int): Double {
        val v = if (rk and 2 != 0) (rk shr 2).toDouble() else java.lang.Double.longBitsToDouble((rk.toLong() and 0xFFFFFFFCL) shl 32)
        return if (rk and 1 != 0) v / 100 else v
    }
}
