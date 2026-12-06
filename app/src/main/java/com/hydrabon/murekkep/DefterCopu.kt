package com.hydrabon.murekkep

import java.io.File

/** İki çöp kutusunun ortak kuralı: "<zaman>~<ad>" biçimi ve 30 gün. Android'e bağlı değil (birim testi var). */
object CopKurali {
    const val GUN = 30
    private const val GUN_MS = 24L * 3600 * 1000

    /** "<zaman>~<ad>" adından silinme anı; biçim tutmazsa null. */
    fun damga(ad: String): Long? = if ('~' in ad) ad.substringBefore('~').toLongOrNull() else null
    fun asilAd(ad: String): String = ad.substringAfter('~')
    fun kalanGun(silinme: Long, simdi: Long = System.currentTimeMillis()): Int = (GUN - (simdi - silinme) / GUN_MS).toInt().coerceIn(0, GUN)
    fun suresiDoldu(silinme: Long, simdi: Long = System.currentTimeMillis()): Boolean = silinme < simdi - GUN * GUN_MS
}

/**
 * Pen+ çöpü. Biçim eski Mürekkep sürümleriyle aynıdır (değiştirilmedi):
 *   <kök>/.cop/<zaman>~<ad>       silinen defter, tasarım ya da klasör
 *   <kök>/.cop/<zaman>~<ad>.yer   eski üst klasörün tam yolu (düz metin)
 * Library (Pen+ kütüphanesi), Creativity+ ve Çöp kutusu ekranının "Pen+" sekmesi hep bunu kullanır.
 */
class DefterCopu(val dir: File, private val kok: File, private val benzersiz: (File, String) -> String) {

    private fun yerDosyasi(f: File) = File(dir, f.name + ".yer")

    /** Çöpe taşır; çöpteki yeni hâlini döner. Taşınamazsa null (dosyaya dokunulmaz). */
    fun tasi(f: File): File? {
        if (!f.exists() || f.parentFile == null) return null
        dir.mkdirs()
        var stamp = System.currentTimeMillis()
        while (File(dir, "$stamp~${f.name}").exists() || File(dir, "$stamp~${f.name}.yer").exists()) stamp++
        val hedef = File(dir, "$stamp~${f.name}")
        val yer = yerDosyasi(hedef)
        yer.writeText(f.parentFile!!.absolutePath)
        if (!f.renameTo(hedef)) {
            val ok = runCatching { f.copyRecursively(hedef, overwrite = false) }.getOrDefault(false)
            if (!ok) { hedef.deleteRecursively(); yer.delete(); return null }
            f.deleteRecursively()
        }
        return hedef
    }

    fun liste(): List<File> = (dir.listFiles() ?: emptyArray()).filter { it.isDirectory }.sortedByDescending { silinme(it) }

    fun silinme(f: File): Long = CopKurali.damga(f.name) ?: f.lastModified()

    /** Silinmeden önceki üst klasör (kayıt yoksa null). */
    fun eskiYer(f: File): File? = yerDosyasi(f).takeIf { it.isFile }?.let { runCatching { File(it.readText()) }.getOrNull() }

    /** Eski yerine geri koyar (o klasör artık yoksa köke). Aynı adda öğe varsa "ad (2)" olur. Olmazsa null. */
    fun geriAl(f: File): File? {
        if (!f.exists()) return null
        val parent = eskiYer(f)?.takeIf { it.isDirectory } ?: kok.also { it.mkdirs() }
        val hedef = File(parent, benzersiz(parent, CopKurali.asilAd(f.name)))
        if (!f.renameTo(hedef)) {
            val ok = runCatching { f.copyRecursively(hedef, overwrite = false) }.getOrDefault(false)
            if (!ok) { hedef.deleteRecursively(); return null }
            f.deleteRecursively()
        }
        yerDosyasi(f).delete()
        return hedef
    }

    fun kaliciSil(f: File) {
        f.deleteRecursively()
        yerDosyasi(f).delete()
    }

    /** 30 günü dolanları kalıcı siler; sahipsiz kalmış .yer kayıtlarını da temizler. */
    fun eskileriTemizle(simdi: Long = System.currentTimeMillis()) {
        liste().filter { CopKurali.suresiDoldu(silinme(it), simdi) }.forEach { kaliciSil(it) }
        (dir.listFiles() ?: emptyArray()).filter { it.isFile && it.name.endsWith(".yer") && !File(dir, it.name.removeSuffix(".yer")).exists() }.forEach { it.delete() }
    }
}
