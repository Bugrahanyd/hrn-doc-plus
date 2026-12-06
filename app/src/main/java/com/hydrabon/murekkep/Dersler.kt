package com.hydrabon.murekkep

import kotlin.math.abs

/** Görev kartındaki adımı denetlerken elde olanlar: son olay (yoksa null = belge değişti) ve belge. */
class LessonCtx(val event: String?, val doc: DesignDoc, val selectionSize: Int) {
    val objs: List<DObj> get() = doc.layers.filter { it.visible }.flatMap { it.objects }
    val texts get() = objs.filter { it.kind == DKind.TEXT }
    fun ev(prefix: String) = event?.startsWith(prefix) == true
    fun area(o: DObj) = o.w * o.h
    val docArea get() = doc.w * doc.h
}

/** Bir adım: kısa görev + kavramı açıklayan tek cümle + bittiğini anlayan denetim. */
class LessonStep(val task: String, val why: String, val check: (LessonCtx) -> Boolean)

class Lesson(val id: String, val title: String, val summary: String, val presetId: String, val steps: List<LessonStep>, val setup: ((DesignDoc) -> Unit)? = null)

object Lessons {
    private fun rect(x: Float, y: Float, w: Float, h: Float, c: Long, kind: DKind = DKind.RECT, corner: Float = 0f) =
        DObj(newId(), kind, x, y, w, h, fill = Fill.solid(c.toInt()), corner = corner)

    val all: List<Lesson> = listOf(
        Lesson("tani", "Araçları tanı", "Şekil, renk damlası, taşıma, geri alma", "ig_kare", listOf(
            LessonStep("Şekil aracında Elips'i seç, sürükleyip bir daire çiz", "Vektör şekil: büyütünce bozulmayan, matematikle çizilen şekil.") { it.ev("sekil:ELLIPSE") },
            LessonStep("Sol üstteki renk damlasını tutup dairenin içine bırak", "Renk damlası: rengi sürükleyip bırakınca şeklin içi dolar.") { it.event == "damla:nesne" },
            LessonStep("Şimdi bir dikdörtgen çiz", "Dikdörtgen ve daire, logoların çoğunun temel taşıdır.") { it.ev("sekil:RECT") },
            LessonStep("Seç aracıyla dikdörtgeni sürükleyip taşı", "Pembe çizgi çıkarsa nesne bir şeye hizalandı demektir.") { it.event == "tasindi" },
            LessonStep("İki parmakla ekrana dokun: geri al", "İki parmak dokunuşu geri alır, üç parmak ileri alır.") { it.event == "geri" },
        )),
        Lesson("hiza", "Hizalama ve boşluk", "Dağınık nesneleri düzenle", "ig_kare", listOf(
            LessonStep("Seç aracıyla boş yerden sürükleyip dört şekli birden seç", "Çoklu seçim: çizdiğin kutunun değdiği her şey seçilir.") { it.selectionSize >= 3 },
            LessonStep("Özellikler panelinde 'Dikey ortala'ya bas", "Hizalama: nesneler aynı çizgiye oturunca göz düzen görür.") { it.ev("hizala:VCENTER") && (it.event?.substringAfterLast(':')?.toIntOrNull() ?: 0) >= 2 },
            LessonStep("'Yatay dağıt'a bas", "Eşit boşluk ritim verir: aradaki boşluklar aynıysa tasarım sakinleşir.") { it.event == "dagit:Y" },
            LessonStep("Hepsini sürükleyip tuvalin ortasına getir, pembe çizgide bırak", "Akıllı kılavuz: tuvalin ortasına gelince pembe çizgi çıkar.") { c ->
                val b = Geo.union(c.objs) ?: return@LessonStep false
                abs(b.cx - c.doc.w / 2) < c.doc.w * 0.01f && abs(b.cy - c.doc.h / 2) < c.doc.h * 0.01f
            },
        )) { d ->
            d.layers = listOf(DLayer(newId(), "Katman 1", listOf(
                rect(120f, 160f, 180f, 180f, 0xFF3D8BFF),
                rect(380f, 420f, 200f, 140f, 0xFFFF7A59, corner = 30f),
                rect(640f, 230f, 170f, 170f, 0xFF2EC4B6, DKind.ELLIPSE),
                rect(820f, 640f, 150f, 210f, 0xFFFFC145, corner = 75f),
            )))
        },
        Lesson("renk", "Renk: 60-30-10", "Baskın, destek ve vurgu rengi; renk çarkı", "ig_post", listOf(
            LessonStep("Renk panelini aç, bir ana renk seç, uyumu 'Tamamlayıcı' yap", "Renk çarkı: renklerin daire üstündeki dizilişi; karşılıklılar birbirini öne çıkarır.") { it.event == "uyum:TAMAMLAYICI" },
            LessonStep("Baskın rengi renk damlasıyla boş yere bırak (arka plan, %60)", "60-30-10: renklerin %60'ı baskın, %30'u destek, %10'u vurgu olur.") { it.event == "damla:arka" },
            LessonStep("Tuvalin üçte biri kadar büyük bir şekil çiz, destek rengini ver (%30)", "Destek rengi baskını dengeler, ama onunla yarışmaz.") { c ->
                c.objs.any { it.fillable && it.fill.type != FillType.NONE && c.area(it) >= c.docArea * 0.2f && it.fill.c1 != c.doc.bg }
            },
            LessonStep("Küçük bir vurgu şekli ekle, üçüncü bir renkle (%10)", "Vurgu rengi gözü bir noktaya çeker: düğme, yıldız, tek kelime.") { c ->
                val big = c.objs.filter { it.fillable && it.fill.type != FillType.NONE && c.area(it) >= c.docArea * 0.2f }.map { it.fill.c1 }.toSet()
                c.objs.any { it.fill.type != FillType.NONE && c.area(it) <= c.docArea * 0.15f && it.fill.c1 != c.doc.bg && it.fill.c1 !in big }
            },
        )),
        Lesson("yazi", "Yazı: başlık ve alt yazı", "Hiyerarşi, en fazla iki yazı tipi", "og", listOf(
            LessonStep("Yazı aracıyla büyük bir başlık yaz", "Hiyerarşi: en önemli şey en büyük olur, göz önce onu okur.") { c -> c.texts.any { it.fontSize >= c.doc.h * 0.1f } },
            LessonStep("Altına başlığın yarısı kadar bir alt yazı yaz", "Boy farkı belirgin olmalı; birbirine yakın boylar kararsız görünür.") { c ->
                val t = c.texts; t.size >= 2 && t.minOf { it.fontSize } <= t.maxOf { it.fontSize } * 0.6f
            },
            LessonStep("Başlığı seç, Özellikler'den farklı bir yazı tipi ver", "En fazla iki yazı tipi: biri başlık, biri metin; fazlası dağınık gösterir.") { c -> c.texts.map { it.font }.toSet().size == 2 },
            LessonStep("İki yazıyı birlikte seçip sola ya da ortaya hizala", "Ortak hizaya oturan yazılar tek bir blok gibi okunur.") { c ->
                (c.ev("hizala:LEFT") || c.ev("hizala:HCENTER")) && (c.event?.substringAfterLast(':')?.toIntOrNull() ?: 0) >= 2
            },
        )),
        Lesson("logo", "Basit logo", "Şekil + yazı, 16 px ve tek renk testi", "logo", listOf(
            LessonStep("Bir şekil çiz: daire, kare ya da yıldız", "İyi logo basittir: birkaç temel şekil yeter.") { it.ev("sekil:") },
            LessonStep("Şeklin içine ya da yanına marka adını yaz", "Yazılı logo (logotype): marka adının kendisi logonun parçasıdır.") { c -> c.texts.isNotEmpty() },
            LessonStep("Üstteki göz düğmesiyle önizlemeyi aç, 16 px boyuna bak", "16 px: tarayıcı sekmesindeki boyut; ince ayrıntı orada kaybolur.") { it.event == "onizleme" },
            LessonStep("Önizlemede 'Tek renk'e bas", "Tek renk testi: logo renksizken de tanınmalı (damga, nakış, tek renk baskı).") { it.event == "tekrenk" },
        )),
        Lesson("banner", "YouTube banner'ı", "Güvenli alana sığdırma", "yt_banner", listOf(
            LessonStep("Renk damlasını boş yere bırakıp arka planı boya", "Banner'ın tamamı yalnız televizyonda görünür; kenarlar süs içindir.") { it.event == "damla:arka" },
            LessonStep("Yazı aracıyla kanal adını yaz", "Kanal adı ve kısa bir cümle yeter; kalabalık banner okunmaz.") { c -> c.texts.isNotEmpty() },
            LessonStep("Yazıyı en içteki kesikli 'güvenli alan' kutusuna taşı", "Güvenli alan: telefonda da görünen orta şerit (1546×423 px); önemli her şey buraya.") { c ->
                val safe = c.doc.preset.guides.lastOrNull()?.box ?: return@LessonStep false
                c.texts.isNotEmpty() && c.texts.all { safe.contains(Geo.aabb(it), 2f) }
            },
            LessonStep("Dışa aktar: PNG olarak kaydet ya da paylaş", "PNG: kayıpsız resim biçimi; yazılar keskin kalır.") { it.event == "disari" },
        )),
        Lesson("insa", "Şekil oluşturucuyla logo", "Şekilleri kalemle birleştir ve kes", "logo", listOf(
            LessonStep("Seç aracıyla bir daireye dokun, ekrandaki ⇧ Shift'i basılı tutup diğerine de dokun", "Shift: basılı tutarken dokunduğun nesne seçime eklenir.") { it.selectionSize >= 2 },
            LessonStep("Şekil oluşturucuyu aç, kalemle iki dairenin üstünden geç", "Şekil oluşturucu: kalemin geçtiği parçalar tek şekil olur.") { it.event == "insa:birlestir" },
            LessonStep("Yeni şekli ve dikdörtgeni seç; ⌥ Alt basılıyken kesişen parçanın üstünden geç", "Alt basılıyken geçilen parça silinir; böylece oyuk açarsın.") { it.event == "insa:sil" },
            LessonStep("Özellikler'deki Birleşim / Fark düğmelerinden birini dene", "Fark: alttaki şekilden üsttekiler çıkarılır; birleşim hepsini tek şekil yapar.") { it.ev("bool:") },
        )) { d ->
            d.layers = listOf(DLayer(newId(), "Katman 1", listOf(
                rect(232f, 252f, 340f, 340f, 0xFF3D8BFF, DKind.ELLIPSE),
                rect(452f, 252f, 340f, 340f, 0xFF2EC4B6, DKind.ELLIPSE),
                rect(312f, 520f, 400f, 180f, 0xFFFF7A59, corner = 24f),
            )))
        },
        Lesson("izleme", "Taslağı vektöre çevir", "Kâğıttaki çizimden düzenlenebilir logo", "logo", listOf(
            LessonStep("Kâğıda basit bir logo çiz; üstteki 'Vektöre çevir' ile fotoğrafını çek ya da galeriden seç", "İzleme: resimdeki şekillerin kenarını bulup vektör yol yapar.") { it.event == "izleme:ac" },
            LessonStep("Eşik ve yumuşatmayı ayarla, 'Ekle'ye bas", "Eşik: hangi pikselin çizgi, hangisinin kâğıt sayılacağını belirler.") { it.event == "izleme" },
            LessonStep("Çıkan şekle renk damlası sürükle", "Artık resim değil vektör: rengini, boyunu bozmadan değiştirebilirsin.") { it.event == "damla:nesne" },
            LessonStep("Önizlemede 16 px boyuna bak", "Küçükte okunmuyorsa yumuşatmayı artır ya da ayrıntıyı azalt.") { it.event == "onizleme" },
        )),
    )

    fun byId(id: String?) = all.firstOrNull { it.id == id }
}
