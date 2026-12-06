package com.hydrabon.murekkep.piksel

/*
 * Geri al / yinele: her adımda projenin anlık görüntüsü (hücre dizileri paylaşılır, kopyalanmaz).
 * Çizim hücreyi önce kopyalar (PikselProje.hucreYazilabilir), bu yüzden bir adım yalnız değişen hücre kadar yer tutar.
 * En az 100 adım tutulur; varsayılan sınır 200.
 */
class Durum(
    val katmanlar: List<Katman>,
    val kareler: List<Kare>,
    val etiketler: List<Etiket>,
    val pivot: IntArray?,
    val palet: List<Int>,
    val aktifKare: Int,
    val aktifKatman: Int,
)

fun PikselProje.anlik(): Durum = Durum(
    katmanlar.map { it.kopya() }, kareler.map { it.yuzeysel() }, etiketler.map { it.kopya() },
    pivot?.copyOf(), palet.toList(), aktifKare, aktifKatman,
)

fun PikselProje.yukle(d: Durum) {
    katmanlar.clear(); katmanlar += d.katmanlar.map { it.kopya() }
    kareler.clear(); kareler += d.kareler.map { it.yuzeysel() }
    etiketler.clear(); etiketler += d.etiketler.map { it.kopya() }
    pivot = d.pivot?.copyOf()
    palet.clear(); palet += d.palet
    aktifKare = d.aktifKare.coerceIn(0, kareler.size - 1)
    aktifKatman = d.aktifKatman.coerceIn(0, katmanlar.size - 1)
}

class GecmisYigini(private val sinir: Int = 200) {
    private val geri = ArrayDeque<Durum>()
    private val ileri = ArrayDeque<Durum>()

    val geriAlinabilir get() = geri.isNotEmpty()
    val yinelenebilir get() = ileri.isNotEmpty()
    val geriSayisi get() = geri.size

    /** Değişiklikten ÖNCE çağrılır. */
    fun kaydet(p: PikselProje) {
        geri.addLast(p.anlik())
        while (geri.size > sinir) geri.removeFirst()
        ileri.clear()
    }

    fun geriAl(p: PikselProje): Boolean {
        val d = geri.removeLastOrNull() ?: return false
        ileri.addLast(p.anlik())
        p.yukle(d)
        return true
    }

    fun yinele(p: PikselProje): Boolean {
        val d = ileri.removeLastOrNull() ?: return false
        geri.addLast(p.anlik())
        p.yukle(d)
        return true
    }

    /** Son kaydı geri çek (ör. hiçbir piksel değişmeyen dokunuş). */
    fun sonuSil() { geri.removeLastOrNull() }

    fun temizle() { geri.clear(); ileri.clear() }
}
