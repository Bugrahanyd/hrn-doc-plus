package com.hydrabon.murekkep.temizlik

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.AppOpsManager
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationManagerCompat
import com.hydrabon.murekkep.dosyalar.DosyaTuru
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

/** Kurulu bir uygulamanın denetim sonucu. */
class UygulamaSonucu(val veri: UygulamaVerisi, val sonuc: Degerlendirme, val sistem: Boolean, val bizim: Boolean, val surum: String)

/** Cihazdaki bir .apk dosyasının denetim sonucu. */
class ApkSonucu(val dosya: File, val veri: UygulamaVerisi?, val sonuc: Degerlendirme, val surum: String, val kuruluDurum: String, val boyut: Long, val tarih: Long)

/**
 * Çevrimdışı uygulama denetimi: kurulu uygulamaların yükleme kaynağı ve riskli izinleri, cihazdaki APK dosyaları.
 * Hiçbir bilgi bir yere gönderilmez; yalnız PackageManager ve sistem ayarları okunur.
 */
object UygulamaDenetimi {
    var calisiyor by mutableStateOf(false); private set
    var uygulamalar by mutableStateOf<List<UygulamaSonucu>?>(null); private set
    var apkler by mutableStateOf<List<ApkSonucu>?>(null); private set
    var hata by mutableStateOf<String?>(null); private set

    /**
     * Liste eskidi mi: kullanıcı bir uygulamanın bilgi sayfasına (kaldırmış olabilir) ya da bir APK'nın klasörüne
     * (silmiş olabilir) gitti. Denetim sekmesine dönünce liste kendiliğinden yenilenir; eskiden "Yeniden denetle"ye
     * basılmazsa kaldırılan uygulama listede kalıyordu.
     */
    @Volatile var bayat = false

    private val kapsam = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var is_: Job? = null

    fun denetle(ctx: Context) {
        if (is_?.isActive == true) return
        calisiyor = true; hata = null; bayat = false
        val app = ctx.applicationContext
        is_ = kapsam.launch {
            // Kurulu uygulamalar hazır olunca hemen gösterilir; APK dosyalarının okunması (büyük dosyalar) arkadan gelir.
            val u = runCatching { kuruluTara(app) }.getOrElse { e -> withContext(Dispatchers.Main) { hata = "Uygulamalar okunamadı: ${e.message}" }; null }
            if (u != null) withContext(Dispatchers.Main) { uygulamalar = u }
            val a = runCatching { apkTara(app) }.getOrNull()
            withContext(Dispatchers.Main) {
                if (a != null) apkler = a
                calisiyor = false
            }
        }
    }

    /** Liste hiç yoksa ya da eskidiyse denetler. */
    fun gerekirseDenetle(ctx: Context) { if (uygulamalar == null || bayat) denetle(ctx) }

    private val siralama = compareByDescending<Degerlendirme> { it.seviye.ordinal }.thenByDescending { it.puan }

    // ---------------- kurulu uygulamalar ----------------

    @Suppress("DEPRECATION")
    private fun paketler(pm: PackageManager, bayrak: Int): List<PackageInfo> =
        if (Build.VERSION.SDK_INT >= 33) pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(bayrak.toLong()))
        else pm.getInstalledPackages(bayrak)

    private fun etiketBul(pm: PackageManager, paket: String): String = runCatching {
        @Suppress("DEPRECATION")
        pm.getApplicationLabel(pm.getApplicationInfo(paket, 0)).toString()
    }.getOrDefault(paket)

    private fun kuruluTara(ctx: Context): List<UygulamaSonucu> {
        val pm = ctx.packageManager
        val erisilebilirlik = HashSet<String>()
        runCatching {
            val am = ctx.getSystemService(AccessibilityManager::class.java)
            am?.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)?.forEach { erisilebilirlik += it.resolveInfo.serviceInfo.packageName }
        }
        runCatching {
            Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
                ?.split(':')?.mapNotNull { it.substringBefore('/').takeIf { p -> p.isNotBlank() } }?.let { erisilebilirlik += it }
        }
        val yoneticiler = runCatching { ctx.getSystemService(DevicePolicyManager::class.java)?.activeAdmins?.map { it.packageName }?.toSet() }.getOrNull() ?: emptySet()
        val dinleyiciler = runCatching { NotificationManagerCompat.getEnabledListenerPackages(ctx) }.getOrNull() ?: emptySet()
        val ops = ctx.getSystemService(AppOpsManager::class.java)
        // aynı yükleyici (ör. bir dosya yöneticisi) onlarca uygulamada geçer: adını bir kez bul
        val etiketler = HashMap<String, String>()
        fun etiket(p: String) = etiketler.getOrPut(p) { etiketBul(pm, p) }

        return paketler(pm, PackageManager.GET_PERMISSIONS).mapNotNull { pi ->
            val ai = pi.applicationInfo ?: return@mapNotNull null
            val paket = pi.packageName
            val sistem = ai.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
            val kaynak = runCatching {
                val k = pm.getInstallSourceInfo(paket)
                DenetimKurali.kaynakSinifla(k.installingPackageName, k.initiatingPackageName, sistem, paket, ::etiket)
            }.getOrElse { DenetimKurali.kaynakSinifla(null, null, sistem) }
            val istenen = HashSet<String>()
            val verilen = HashSet<String>()
            val izinler = pi.requestedPermissions ?: emptyArray()
            val bayraklar = pi.requestedPermissionsFlags
            izinler.forEachIndexed { i, izin ->
                if (izin !in DenetimKurali.ILGILI) return@forEachIndexed
                istenen += izin
                val f = bayraklar?.getOrNull(i) ?: 0
                if (f and PackageInfo.REQUESTED_PERMISSION_GRANTED != 0) verilen += izin
            }
            // Özel izinler (üstte çizim, paket yükleme, tüm dosyalar) uygulama işlemleriyle (AppOps) verilir.
            // MODE_DEFAULT "izin durumuna bak" demektir: o zaman yukarıdaki izin bayrağı geçerli kalır.
            fun op(ad: String, izin: String) {
                if (izin !in istenen || ops == null) return
                when (runCatching { ops.unsafeCheckOpNoThrow(ad, ai.uid, paket) }.getOrNull()) {
                    AppOpsManager.MODE_ALLOWED -> verilen += izin
                    AppOpsManager.MODE_IGNORED, AppOpsManager.MODE_ERRORED -> verilen -= izin
                    else -> {}
                }
            }
            op(AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW, DenetimKurali.UST_CIZIM)
            op("android:request_install_packages", DenetimKurali.PAKET_YUKLEME)
            op("android:manage_external_storage", DenetimKurali.TUM_DOSYALAR)

            val ad = runCatching { ai.loadLabel(pm).toString() }.getOrDefault(paket)
            val veri = UygulamaVerisi(
                paket, ad, kaynak, istenen, verilen,
                erisilebilirlikEtkin = paket in erisilebilirlik,
                yoneticiEtkin = paket in yoneticiler,
                bildirimDinleyiciEtkin = paket in dinleyiciler,
            )
            UygulamaSonucu(veri, DenetimKurali.degerlendir(veri), sistem, paket == ctx.packageName, pi.versionName ?: "")
        }.sortedWith(compareBy(siralama) { it: UygulamaSonucu -> it.sonuc }.thenBy { it.veri.ad.lowercase() })
    }

    // ---------------- APK dosyaları ----------------

    private fun apkDosyalari(ctx: Context): List<File> {
        if (!Environment.isExternalStorageManager()) return emptyList()
        val l = LinkedHashSet<String>()
        // MediaStore dizini (hızlı) + İndirilenler'in kendisi (dizine girmemiş olabilir)
        runCatching {
            val uri = android.provider.MediaStore.Files.getContentUri("external")
            ctx.contentResolver.query(uri, arrayOf(android.provider.MediaStore.MediaColumns.DATA), "LOWER(${android.provider.MediaStore.MediaColumns.DISPLAY_NAME}) LIKE ?", arrayOf("%.apk"), null)?.use { c ->
                while (c.moveToNext()) c.getString(0)?.let { l += it }
            }
        }
        val indirilen = File(Environment.getExternalStorageDirectory(), Environment.DIRECTORY_DOWNLOADS)
        indirilen.walkTopDown().maxDepth(3).onEnter { !it.name.startsWith(".") || it == indirilen }
            .filter { it.isFile && it.extension.equals("apk", true) }.forEach { l += it.absolutePath }
        val veri = File(Environment.getExternalStorageDirectory(), "Android/data").absolutePath
        return l.map { File(it) }.filter { it.isFile && !it.absolutePath.startsWith(veri) && it.extension.lowercase() in DosyaTuru.apkler }
    }

    private fun imzalar(pi: PackageInfo?, gecmisDahil: Boolean): Set<String>? {
        pi ?: return null
        val si = pi.signingInfo
        @Suppress("DEPRECATION")
        val dizi = when {
            si == null -> pi.signatures
            si.hasMultipleSigners() -> si.apkContentsSigners
            gecmisDahil -> si.signingCertificateHistory
            else -> si.apkContentsSigners
        } ?: return null
        if (dizi.isEmpty()) return null
        return dizi.map { s -> MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) } }.toSet()
    }

    @Suppress("DEPRECATION")
    private fun apkTara(ctx: Context): List<ApkSonucu> {
        val pm = ctx.packageManager
        val apkKaynak = Kaynak(KaynakTuru.APK_DOSYASI, "APK dosyası")
        return apkDosyalari(ctx).map { f ->
            val bayrak = PackageManager.GET_PERMISSIONS or PackageManager.GET_SIGNING_CERTIFICATES
            val pi = runCatching { pm.getPackageArchiveInfo(f.absolutePath, bayrak) }.getOrNull()
                ?: runCatching { pm.getPackageArchiveInfo(f.absolutePath, PackageManager.GET_PERMISSIONS or PackageManager.GET_SIGNATURES) }.getOrNull()
            if (pi == null) {
                return@map ApkSonucu(f, null, Degerlendirme(RiskSeviyesi.DIKKAT, 2, listOf("Paket bilgisi okunamadı: bozuk, yarım inmiş ya da bölünmüş paket olabilir")), "", "", f.length(), f.lastModified())
            }
            pi.applicationInfo?.let { it.sourceDir = f.absolutePath; it.publicSourceDir = f.absolutePath }
            val ad = runCatching { pi.applicationInfo?.loadLabel(pm)?.toString() }.getOrNull() ?: pi.packageName
            val kurulu = runCatching { pm.getPackageInfo(pi.packageName, PackageManager.GET_SIGNING_CERTIFICATES) }.getOrNull()
            val apkImza = imzalar(pi, gecmisDahil = false)
            val kuruluImza = imzalar(kurulu, gecmisDahil = true)
            val imzaFarkli = if (apkImza != null && kuruluImza != null) apkImza.intersect(kuruluImza).isEmpty() else null
            val istenen = (pi.requestedPermissions ?: emptyArray()).filter { it in DenetimKurali.ILGILI }.toSet()
            val veri = UygulamaVerisi(pi.packageName, ad, apkKaynak, istenen, apk = true, imzaFarkli = imzaFarkli)
            var d = DenetimKurali.degerlendir(veri)
            if (kurulu != null && apkImza == null) d = d.copy(nedenler = d.nedenler + "İmza okunamadı, kurulu sürümle karşılaştırılamadı")
            val surumKodu = pi.longVersionCode
            ApkSonucu(
                f, veri, d, "${pi.versionName ?: "?"} ($surumKodu)",
                DenetimKurali.surumKarsilastir(surumKodu, kurulu?.longVersionCode),
                f.length(), f.lastModified(),
            )
        }.sortedWith(compareBy(siralama) { it: ApkSonucu -> it.sonuc }.thenByDescending { it.tarih })
    }

    // ---------------- sistem sayfaları ----------------

    fun uygulamaBilgisi(ctx: Context, paket: String) {
        bayat = true
        runCatching { ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$paket")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    private fun playProtectNiyetleri(): List<Intent> = listOf(
        Intent("com.google.android.gms.settings.VERIFY_APPS_SETTINGS"),
        Intent().setClassName("com.google.android.gms", "com.google.android.gms.security.settings.VerifyAppsSettingsActivity"),
    )

    @Suppress("DEPRECATION")
    fun playProtectVar(ctx: Context): Boolean = playProtectNiyetleri().any { runCatching { ctx.packageManager.resolveActivity(it, 0) != null }.getOrDefault(false) }

    fun playProtectAc(ctx: Context): Boolean {
        for (i in playProtectNiyetleri()) if (runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) return true
        return false
    }
}
