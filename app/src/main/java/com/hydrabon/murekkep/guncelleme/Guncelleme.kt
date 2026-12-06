package com.hydrabon.murekkep.guncelleme

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import com.hydrabon.murekkep.BuildConfig
import com.hydrabon.murekkep.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

/**
 * Uygulama içi güncelleme (HRN DOC+ 2.1+).
 * Anahtar ve sunucu adresi derleme zamanında imza/guncelleme.properties'ten BuildConfig'e gelir; anahtar yoksa özellik tamamen gizlenir.
 * Akış: surum.json (en fazla 6 saatte bir) → "Güncelleme var" → indir (önbelleğe, iptal edilebilir) → SHA-256 → paket adı/sürüm/imza
 * denetimi → PackageInstaller oturumu ile kurulum (sistem onay penceresi açılır).
 */
object Guncelleme {
    const val ACTION_KURULUM = "com.hydrabon.murekkep.GUNCELLEME_KURULUM"
    private const val ARALIK = 6 * 3600_000L
    private const val SP_SON = "guncellemeSonDenetim"
    private const val SP_BEKLEYEN = "guncellemeBekleyen"

    val etkin: Boolean get() = BuildConfig.GUNCELLEME_ANAHTAR.isNotBlank() && BuildConfig.GUNCELLEME_TABAN.isNotBlank()

    sealed class Denetim {
        data object Yok : Denetim()
        data object Suruyor : Denetim()
        data object Guncel : Denetim()
        data class Var(val bilgi: SurumBilgisi) : Denetim()
        data class Hata(val mesaj: String) : Denetim()
    }

    sealed class Indirme {
        data object Bos : Indirme()
        data class Iniyor(val inen: Long, val toplam: Long) : Indirme()
        data object Dogrulaniyor : Indirme()
        /** "Bilinmeyen uygulamaları yükleme" izni için sistem sayfasına gidildi; dönünce sürer. */
        data object IzinBekleniyor : Indirme()
        data object Kuruluyor : Indirme()
        data class Hata(val mesaj: String) : Indirme()
    }

    var denetim by mutableStateOf<Denetim>(Denetim.Yok); private set
    /** Bulunan ve henüz kurulmamış yeni sürüm (panel rozeti ve Dosyalar kartı bunu gösterir). */
    var bekleyen by mutableStateOf<SurumBilgisi?>(null); private set
    var indirme by mutableStateOf<Indirme>(Indirme.Bos); private set
    var diyalog by mutableStateOf(false)
    /** Dosyalar'daki kart bu oturumda kapatıldı. */
    var kartKapali by mutableStateOf(false)

    private val kapsam = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var denetimIsi: Job? = null
    private var indirmeIsi: Job? = null
    @Volatile private var iptal = false
    private var hazirApk: File? = null
    private var yuklendi = false

    private fun sp(ctx: Context) = ctx.applicationContext.getSharedPreferences("hrndoc", Context.MODE_PRIVATE)
    private fun mevcutKod(ctx: Context): Long = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).longVersionCode }.getOrDefault(BuildConfig.VERSION_CODE.toLong())
    private fun istemci() = GuncellemeIstemcisi(BuildConfig.GUNCELLEME_TABAN, BuildConfig.GUNCELLEME_ANAHTAR, "HRN-DOC/${BuildConfig.VERSION_NAME}")
    private fun klasor(ctx: Context) = File(ctx.cacheDir, "guncelleme")

    /** Açılışta: önceki bulunanı göster, 6 saat geçtiyse arka planda yeniden bak. Ağ yoksa sessiz. */
    fun acilista(ctx: Context) {
        if (!etkin) return
        val app = ctx.applicationContext
        if (!yuklendi) {
            yuklendi = true
            val mevcut = mevcutKod(app)
            bekleyen = sp(app).getString(SP_BEKLEYEN, null)?.let { GuncellemeKurali.cozumle(it) }?.takeIf { GuncellemeKurali.yeniMi(it.versionCode, mevcut) }
            // eski sürümlerin indirmeleri artık gereksiz
            if (bekleyen == null) runCatching { klasor(app).deleteRecursively() }
        }
        if (System.currentTimeMillis() - sp(app).getLong(SP_SON, 0) < ARALIK) return
        denetle(app, sessiz = true)
    }

    /** [sessiz]: hata olursa ekranda gösterme (açılış denetimi). */
    fun denetle(ctx: Context, sessiz: Boolean = false) {
        if (!etkin || denetimIsi?.isActive == true) return
        val app = ctx.applicationContext
        if (!sessiz) denetim = Denetim.Suruyor
        denetimIsi = kapsam.launch {
            val s = istemci().surum()
            val mevcut = mevcutKod(app)
            withContext(Dispatchers.Main) {
                when (s) {
                    is DenetimSonucu.Var -> {
                        sp(app).edit().putLong(SP_SON, System.currentTimeMillis()).apply()
                        if (GuncellemeKurali.yeniMi(s.bilgi.versionCode, mevcut)) {
                            bekleyen = s.bilgi; denetim = Denetim.Var(s.bilgi)
                            sp(app).edit().putString(SP_BEKLEYEN, GuncellemeKurali.yaz(s.bilgi)).apply()
                        } else { bekleyen = null; denetim = Denetim.Guncel; sp(app).edit().remove(SP_BEKLEYEN).apply() }
                    }
                    DenetimSonucu.Yok -> {
                        // yayın yok: güncelsin
                        sp(app).edit().putLong(SP_SON, System.currentTimeMillis()).remove(SP_BEKLEYEN).apply()
                        bekleyen = null; denetim = Denetim.Guncel
                    }
                    is DenetimSonucu.Hata -> if (!sessiz) denetim = Denetim.Hata(s.mesaj)
                }
            }
        }
    }

    fun iptalEt() { iptal = true }

    fun hataTemizle() { if (indirme is Indirme.Hata) indirme = Indirme.Bos }

    /** "Güncelle": indir → doğrula → kur. */
    fun guncelle(ctx: Context) {
        val b = bekleyen ?: return
        if (indirmeIsi?.isActive == true) return
        val app = ctx.applicationContext
        iptal = false
        indirme = Indirme.Iniyor(0, b.boyut)
        indirmeIsi = kapsam.launch {
            val hedef = File(klasor(app), "hrndoc-${b.versionCode}.apk")
            val sonuc = runCatching {
                // önceki sürümlerin yarım indirmeleri
                klasor(app).listFiles()?.forEach { if (!it.name.startsWith("hrndoc-${b.versionCode}.apk")) it.delete() }
                val dogru = istemci().indirDogrula(b, hedef, { inen, toplam -> indirme = Indirme.Iniyor(inen, if (toplam > 0) toplam else b.boyut) }, { iptal })
                indirme = Indirme.Dogrulaniyor
                paketDenetle(app, hedef)
                if (dogru != b) withContext(Dispatchers.Main) { bekleyen = dogru }
                hedef
            }
            withContext(Dispatchers.Main) {
                sonuc.onSuccess { hazirApk = it; kur(app) }
                    .onFailure { e ->
                        indirme = if (e is IndirmeIptal) Indirme.Bos else Indirme.Hata(e.message ?: "Güncelleme indirilemedi.")
                        if (e !is IndirmeIptal && e !is java.io.IOException) GuncellemeIstemcisi.sil(hedef)
                    }
            }
        }
    }

    /** İndirilen APK gerçekten HRN DOC+ mı, sürümü yeni mi, imzası kurulu sürümle aynı mı? */
    @Suppress("DEPRECATION")
    private fun paketDenetle(ctx: Context, f: File) {
        val pm = ctx.packageManager
        val apk = pm.getPackageArchiveInfo(f.absolutePath, PackageManager.GET_SIGNING_CERTIFICATES)
            ?: run { GuncellemeIstemcisi.sil(f); throw IllegalStateException("İndirilen dosya bir uygulama paketi değil.") }
        if (apk.packageName != ctx.packageName) { GuncellemeIstemcisi.sil(f); throw IllegalStateException("İndirilen paket HRN DOC+ değil.") }
        if (!GuncellemeKurali.yeniMi(apk.longVersionCode, mevcutKod(ctx))) { GuncellemeIstemcisi.sil(f); throw IllegalStateException("İndirilen sürüm yüklü olandan yeni değil.") }
        fun imza(pi: android.content.pm.PackageInfo?): Set<String>? = pi?.signingInfo?.let { si ->
            (if (si.hasMultipleSigners()) si.apkContentsSigners else si.signingCertificateHistory)
        }?.map { s -> MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) } }?.toSet()
        val yeniImza = imza(apk)
        val kuruluImza = imza(runCatching { pm.getPackageInfo(ctx.packageName, PackageManager.GET_SIGNING_CERTIFICATES) }.getOrNull())
        if (yeniImza != null && kuruluImza != null && yeniImza.intersect(kuruluImza).isEmpty()) {
            GuncellemeIstemcisi.sil(f); throw IllegalStateException("İndirilen paketin imzası yüklü uygulamayla aynı değil; kurulmadı.")
        }
    }

    /** Kurulum: izin yoksa sistem sayfasına götürür; varsa PackageInstaller oturumu açar. */
    fun kur(ctx: Context) {
        val f = hazirApk?.takeIf { it.isFile } ?: run { indirme = Indirme.Hata("İndirilen dosya bulunamadı, yeniden dene."); return }
        val pm = ctx.packageManager
        if (!pm.canRequestPackageInstalls()) {
            indirme = Indirme.IzinBekleniyor
            val i = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + ctx.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { ctx.startActivity(i) }.onFailure { indirme = Indirme.Hata("İzin sayfası açılamadı. Ayarlar → Uygulamalar → HRN DOC+ → Bilinmeyen uygulamaları yükle iznini ver.") }
            return
        }
        indirme = Indirme.Kuruluyor
        kapsam.launch {
            val r = runCatching { oturumlaKur(ctx.applicationContext, f) }
            if (r.isFailure) withContext(Dispatchers.Main) {
                // yedek yol: sistemin paket yükleyicisi
                val u = runCatching { FileProvider.getUriForFile(ctx, ctx.packageName + ".dosyalar", f) }.getOrNull()
                val ok = u != null && runCatching {
                    ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(u, "application/vnd.android.package-archive")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
                }.isSuccess
                indirme = if (ok) Indirme.Bos else Indirme.Hata("Kurulum başlatılamadı: ${r.exceptionOrNull()?.message ?: ""}")
            }
        }
    }

    private fun oturumlaKur(ctx: Context, f: File) {
        val yukleyici = ctx.packageManager.packageInstaller
        val p = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(ctx.packageName)
            setSize(f.length())
            if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = yukleyici.createSession(p)
        yukleyici.openSession(id).use { s ->
            s.openWrite("hrndoc.apk", 0, f.length()).use { out -> f.inputStream().use { it.copyTo(out, 256 * 1024) }; s.fsync(out) }
            val sonuc = Intent(ctx, MainActivity::class.java).setAction(ACTION_KURULUM).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            val bayrak = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            val pi = PendingIntent.getActivity(ctx, 77, sonuc, bayrak)
            s.commit(pi.intentSender)
        }
    }

    /** PackageInstaller'ın dönüşü (MainActivity bu eylemle açılır). */
    @Suppress("DEPRECATION")
    fun kurulumSonucu(ctx: Context, i: Intent) {
        when (i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val onay = if (Build.VERSION.SDK_INT >= 33) i.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java) else i.getParcelableExtra(Intent.EXTRA_INTENT)
                if (onay != null) runCatching { ctx.startActivity(onay.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure { indirme = Indirme.Hata("Kurulum onayı açılamadı.") }
            }
            PackageInstaller.STATUS_SUCCESS -> indirme = Indirme.Bos // uygulama yeniden başlar
            PackageInstaller.STATUS_FAILURE_ABORTED -> indirme = Indirme.Bos // kullanıcı vazgeçti; "Güncelle" ile yeniden denenebilir
            else -> indirme = Indirme.Hata("Kurulum olmadı: " + (i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "bilinmeyen hata"))
        }
    }

    /** Uygulamaya dönüldü (onResume): izin verildiyse kuruluma devam. */
    fun dondu(ctx: Context) {
        if (indirme != Indirme.IzinBekleniyor) return
        if (ctx.packageManager.canRequestPackageInstalls()) kur(ctx)
        else indirme = Indirme.Hata("\"Bilinmeyen uygulamaları yükle\" izni verilmedi; güncelleme kurulamadı.")
    }
}
