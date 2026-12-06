package com.hydrabon.murekkep.temizlik

/*
 * Uygulama denetimi puanlaması. Saf Kotlin (Android'e bağlı değil, birim testi var).
 * Bu bir virüs taraması değildir: yalnız yükleme kaynağına ve riskli izinlere bakar.
 */

enum class RiskSeviyesi(val etiket: String) { DUSUK("Düşük"), DIKKAT("Dikkat"), YUKSEK("Yüksek") }

enum class KaynakTuru { PLAY, MAGAZA, SISTEM, PAKET_YUKLEYICI, BASKA_UYGULAMA, BILINMIYOR, APK_DOSYASI }

data class Kaynak(val tur: KaynakTuru, val ad: String)

/**
 * Bir uygulamanın (ya da kurulmamış APK dosyasının) denetlenecek bilgileri.
 * [verilen]: verilmiş izinler. APK dosyasında izin verilmiş olamaz; orada [apk] true olur ve istenenler verilmiş gibi puanlanır.
 */
data class UygulamaVerisi(
    val paket: String,
    val ad: String,
    val kaynak: Kaynak,
    val istenen: Set<String> = emptySet(),
    val verilen: Set<String> = emptySet(),
    val erisilebilirlikEtkin: Boolean = false,
    val yoneticiEtkin: Boolean = false,
    val bildirimDinleyiciEtkin: Boolean = false,
    val apk: Boolean = false,
    /** APK dosyası için: kurulu sürümle imza farklı mı (null = karşılaştırılamadı ya da kurulu değil). */
    val imzaFarkli: Boolean? = null,
)

data class Degerlendirme(val seviye: RiskSeviyesi, val puan: Int, val nedenler: List<String>)

object DenetimKurali {
    private const val P = "android.permission."
    val SMS = setOf(P + "READ_SMS", P + "SEND_SMS", P + "RECEIVE_SMS", P + "RECEIVE_MMS", P + "RECEIVE_WAP_PUSH")
    val ARAMA_KAYDI = setOf(P + "READ_CALL_LOG", P + "WRITE_CALL_LOG", P + "PROCESS_OUTGOING_CALLS")
    const val UST_CIZIM = P + "SYSTEM_ALERT_WINDOW"
    const val PAKET_YUKLEME = P + "REQUEST_INSTALL_PACKAGES"
    const val TUM_DOSYALAR = P + "MANAGE_EXTERNAL_STORAGE"
    const val ARKA_KONUM = P + "ACCESS_BACKGROUND_LOCATION"
    const val MIKROFON = P + "RECORD_AUDIO"
    const val KAMERA = P + "CAMERA"
    const val ERISILEBILIRLIK_BAGI = P + "BIND_ACCESSIBILITY_SERVICE"
    const val YONETICI_BAGI = P + "BIND_DEVICE_ADMIN"
    const val BILDIRIM_BAGI = P + "BIND_NOTIFICATION_LISTENER_SERVICE"

    /** Denetimde bakılan izinler (toplayıcı yalnız bunların durumunu sorar). */
    val ILGILI: Set<String> = SMS + ARAMA_KAYDI + setOf(UST_CIZIM, PAKET_YUKLEME, TUM_DOSYALAR, ARKA_KONUM, MIKROFON, KAMERA)

    /** Play Store; eski Play sürümleri yükleyen olarak "com.google.android.feedback" yazar. */
    val PLAY = setOf("com.android.vending", "com.google.android.feedback")
    val MAGAZALAR = mapOf(
        "com.sec.android.app.samsungapps" to "Galaxy Store",
        "com.xiaomi.market" to "Xiaomi GetApps",
        "com.xiaomi.mipicks" to "Xiaomi GetApps",
        "com.xiaomi.discover" to "Xiaomi mağaza",
        "com.huawei.appmarket" to "Huawei AppGallery",
        "com.amazon.venezia" to "Amazon Appstore",
        "com.heytap.market" to "OPPO mağaza",
        "com.oppo.market" to "OPPO mağaza",
        "com.bbk.appstore" to "vivo mağaza",
        "org.fdroid.fdroid" to "F-Droid",
        "com.aurora.store" to "Aurora Store",
    )
    val PAKET_YUKLEYICILER = setOf(
        "com.google.android.packageinstaller", "com.android.packageinstaller",
        "com.samsung.android.packageinstaller", "com.miui.packageinstaller",
    )

    /**
     * Yükleme kaynağını sınıflar. [yukleyen]: installingPackageName, [baslatan]: initiatingPackageName,
     * [etiket]: paket adından uygulama adı (bulunamazsa paket adı döner), [paket]: denetlenen uygulamanın kendisi.
     */
    fun kaynakSinifla(yukleyen: String?, baslatan: String?, sistem: Boolean, paket: String? = null, etiket: (String) -> String = { it }): Kaynak = when {
        yukleyen in PLAY -> Kaynak(KaynakTuru.PLAY, "Google Play Store")
        // kendi güncellemesini kendisi kuran uygulama: "Başka uygulama: <kendisi>" yazmak kafa karıştırıyordu
        yukleyen != null && yukleyen == paket -> Kaynak(KaynakTuru.BASKA_UYGULAMA, "Mağaza dışı: kendi güncellemesini kendisi kuruyor")
        yukleyen != null && yukleyen in MAGAZALAR -> Kaynak(KaynakTuru.MAGAZA, MAGAZALAR.getValue(yukleyen))
        yukleyen == null && sistem -> Kaynak(KaynakTuru.SISTEM, "Sistem (önceden yüklü)")
        yukleyen == null -> Kaynak(KaynakTuru.BILINMIYOR, "Bilinmiyor (bilgisayardan ya da önceden yüklenmiş)")
        yukleyen in PAKET_YUKLEYICILER -> {
            val b = baslatan?.takeIf { it !in PAKET_YUKLEYICILER && it != yukleyen }
            Kaynak(KaynakTuru.PAKET_YUKLEYICI, "Bilinmeyen kaynak (APK dosyasından)" + (b?.let { ": ${etiket(it)} ile" } ?: ""))
        }
        else -> Kaynak(KaynakTuru.BASKA_UYGULAMA, "Başka uygulama: ${etiket(yukleyen)}")
    }

    fun degerlendir(u: UygulamaVerisi): Degerlendirme {
        val nedenler = ArrayList<String>()
        var puan = 0
        val verilen = if (u.apk) u.istenen else u.verilen
        fun ekle(p: Int, yazi: String) { puan += p; nedenler += yazi }
        fun izin(kume: Set<String>, tam: Int, yari: Int, varYazi: String, istiyorYazi: String) {
            when {
                verilen.any { it in kume } -> ekle(tam, if (u.apk) istiyorYazi else varYazi)
                u.istenen.any { it in kume } && yari > 0 -> ekle(yari, "$istiyorYazi (verilmemiş)")
            }
        }

        when (u.kaynak.tur) {
            KaynakTuru.PAKET_YUKLEYICI, KaynakTuru.BASKA_UYGULAMA -> ekle(2, "Mağaza dışından yüklenmiş: ${u.kaynak.ad}")
            KaynakTuru.BILINMIYOR -> ekle(1, "Yükleme kaynağı bilinmiyor")
            else -> {}
        }
        if (u.imzaFarkli == true) ekle(5, "Kurulu sürümle imzası farklı: değiştirilmiş ya da sahte olabilir")
        if (u.erisilebilirlikEtkin) ekle(3, "Erişilebilirlik servisi açık: ekrandakileri okuyabilir, senin yerine dokunabilir")
        if (u.yoneticiEtkin) ekle(3, "Cihaz yöneticisi: kaldırılmasını zorlaştırabilir, ekranı kilitleyebilir")
        if (u.bildirimDinleyiciEtkin) ekle(2, "Bildirim erişimi açık: gelen mesajları ve doğrulama kodlarını okuyabilir")
        izin(SMS, 3, 1, "SMS okuyabilir ya da gönderebilir", "SMS okuma/gönderme izni istiyor")
        izin(ARAMA_KAYDI, 2, 1, "Arama kaydına erişebilir", "Arama kaydı izni istiyor")
        izin(setOf(ARKA_KONUM), 2, 1, "Konumuna her zaman (arka planda da) erişebilir", "Arka planda konum izni istiyor")
        izin(setOf(UST_CIZIM), 1, 0, "Diğer uygulamaların üstünde çizebilir", "Diğer uygulamaların üstünde çizme izni istiyor")
        izin(setOf(PAKET_YUKLEME), 1, 0, "Başka uygulama yükleyebilir", "Uygulama yükleme izni istiyor")
        izin(setOf(TUM_DOSYALAR), 1, 0, "Tüm dosyalara erişebilir", "Tüm dosyalara erişim izni istiyor")
        if (MIKROFON in verilen && KAMERA in verilen) ekle(1, if (u.apk) "Mikrofon ve kamera izni birlikte istiyor" else "Mikrofon ve kameraya birlikte erişebilir")

        val seviye = when {
            puan >= 5 -> RiskSeviyesi.YUKSEK
            puan >= 2 -> RiskSeviyesi.DIKKAT
            else -> RiskSeviyesi.DUSUK
        }
        if (nedenler.isEmpty()) nedenler += when (u.kaynak.tur) {
            KaynakTuru.PLAY -> "Google Play'den yüklenmiş, riskli izni yok"
            KaynakTuru.MAGAZA -> "${u.kaynak.ad} üzerinden yüklenmiş, riskli izni yok"
            KaynakTuru.SISTEM -> "Sistem uygulaması, riskli izni yok"
            else -> "Riskli izin bulunmadı"
        }
        return Degerlendirme(seviye, puan, nedenler)
    }

    /** İki sürüm kodunu karşılaştırıp kısa yazı verir (APK dosyası ↔ kurulu). */
    fun surumKarsilastir(apk: Long, kurulu: Long?): String = when {
        kurulu == null -> "Kurulu değil"
        apk == kurulu -> "Kurulu sürümle aynı"
        apk > kurulu -> "Kurulu sürümden yeni"
        else -> "Kurulu sürümden eski"
    }
}
