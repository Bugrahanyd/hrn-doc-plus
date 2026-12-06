package com.hydrabon.murekkep.temizlik

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.hydrabon.murekkep.Library
import com.hydrabon.murekkep.MainActivity
import com.hydrabon.murekkep.R
import com.hydrabon.murekkep.dosyalar.Cop
import com.hydrabon.murekkep.dosyalar.Isler
import com.hydrabon.murekkep.dosyalar.boyutYazi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

enum class TaramaSikligi(val etiket: String, val gun: Long) { GUNLUK("Günlük", 1), HAFTALIK("Haftalık", 7) }

/** Temizleyici tercihleri ("hrndoc" dosyasında yeni anahtarlar; eski anahtarlara dokunulmaz). */
object TemizlikTercih {
    private fun sp(ctx: Context) = ctx.applicationContext.getSharedPreferences("hrndoc", Context.MODE_PRIVATE)

    var otomatik by mutableStateOf(true); private set
    var siklik by mutableStateOf(TaramaSikligi.HAFTALIK); private set
    private var yuklendi = false

    fun yukle(ctx: Context) {
        if (yuklendi) return
        yuklendi = true
        val s = sp(ctx)
        otomatik = s.getBoolean("temizlikOtomatik", true)
        siklik = runCatching { TaramaSikligi.valueOf(s.getString("temizlikSiklik", "HAFTALIK")!!) }.getOrDefault(TaramaSikligi.HAFTALIK)
    }

    fun otomatikSec(ctx: Context, v: Boolean) { otomatik = v; sp(ctx).edit().putBoolean("temizlikOtomatik", v).apply(); TaramaPlani.uygula(ctx, guncelle = true) }
    fun siklikSec(ctx: Context, v: TaramaSikligi) { siklik = v; sp(ctx).edit().putString("temizlikSiklik", v.name).apply(); TaramaPlani.uygula(ctx, guncelle = true) }

    /** Bildirim izni bir kez soruldu mu (Temizleyici ilk açıldığında). */
    fun bildirimSoruldu(ctx: Context) = sp(ctx).getBoolean("temizlikBildirimSoruldu", false)
    fun bildirimSoruldu(ctx: Context, v: Boolean) { sp(ctx).edit().putBoolean("temizlikBildirimSoruldu", v).apply() }
}

/** WorkManager ile dönemsel tarama. Tarama yalnız sayar ve bildirim atar; hiçbir şey silmez. */
object TaramaPlani {
    private const val AD = "temizleyici-tarama"

    /** [guncelle]: ayar değişti, sıklığı yenile. Açılışta false: varsa olduğu gibi kalsın (sayaç sıfırlanmasın). */
    fun uygula(ctx: Context, guncelle: Boolean) {
        runCatching {
            TemizlikTercih.yukle(ctx)
            val wm = WorkManager.getInstance(ctx.applicationContext)
            if (!TemizlikTercih.otomatik) { wm.cancelUniqueWork(AD); return }
            val gun = TemizlikTercih.siklik.gun
            val istek = PeriodicWorkRequestBuilder<TaramaIsi>(gun, TimeUnit.DAYS)
                .setInitialDelay(gun, TimeUnit.DAYS)
                .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
                .build()
            wm.enqueueUniquePeriodicWork(AD, if (guncelle) ExistingPeriodicWorkPolicy.UPDATE else ExistingPeriodicWorkPolicy.KEEP, istek)
        }
    }
}

class TaramaIsi(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        TemizlikTercih.yukle(ctx)
        // izin yoksa ya da kapatıldıysa sessizce atla
        if (!TemizlikTercih.otomatik || !Environment.isExternalStorageManager()) return Result.success()
        val adaylar = runCatching { withContext(Dispatchers.IO) { TemizlikTarayici(Temizleyici.kurallar(ctx), iptalMi = { isStopped }).tara() } }.getOrNull()
            ?: return Result.success()
        if (adaylar.isNotEmpty()) Temizleyici.bildir(ctx, adaylar.size, adaylar.sumOf { it.boyut })
        return Result.success()
    }
}

/** Temizleyici ekranının durumu: ekran kapanıp açılsa da (ya da başka bölüme geçilse de) sonuç kaybolmaz. */
object Temizleyici {
    const val ACTION_AC = "com.hydrabon.murekkep.TEMIZLEYICI"
    private const val KANAL = "temizleyici"

    sealed class Durum {
        data object Bos : Durum()
        data class Taraniyor(val klasor: Int) : Durum()
        data object Hazir : Durum()
        data class Temizleniyor(val yapilan: Int, val toplam: Int) : Durum()
    }

    var durum by mutableStateOf<Durum>(Durum.Bos); private set
    var adaylar by mutableStateOf<List<Aday>>(emptyList()); private set
    /**
     * İşareti kaldırılan adaylar (yol). Küme: eskiden liste tutuluyordu ve her satır, her sayım bunun içinde
     * baştan sona arıyordu; binlerce küçük resim olunca seçim değiştirmek ekranı saniyelerce donduruyordu.
     */
    var secimDisi by mutableStateOf<Set<String>>(emptySet()); private set
    /** Tamamen kapatılan kategoriler. */
    var kapali by mutableStateOf<Set<TemizlikTuru>>(emptySet()); private set
    /** Son temizliğin sonucu: (dosya sayısı, bayt). */
    var sonuc by mutableStateOf<Pair<Int, Long>?>(null)
    var sonTarama by mutableStateOf(0L); private set

    private val kapsam = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var is_: Job? = null
    @Volatile private var iptal = false

    fun kurallar(ctx: Context): TemizlikKurallari {
        val korunan = buildList {
            add(Library.publicRoot)
            add(Cop.dir)
            runCatching { Library.privateRoot }.getOrNull()?.let { add(it) }
        }
        val onbellek = listOfNotNull(ctx.cacheDir, ctx.externalCacheDir)
        return TemizlikKurallari(Environment.getExternalStorageDirectory(), korunan, onbellek)
    }

    fun secili(a: Aday) = a.tur !in kapali && a.yol !in secimDisi
    fun seciliAdaylar() = adaylar.filter { secili(it) }

    /** Tek öğenin işaretini değiştirir. Kapalı kategoride: kategori açılır, yalnız bu öğe işaretli olur. */
    fun adayDegistir(a: Aday) {
        if (a.tur in kapali) {
            kapali = kapali - a.tur
            secimDisi = secimDisi + adaylar.asSequence().filter { it.tur == a.tur && it.yol != a.yol }.map { it.yol } - a.yol
        } else secimDisi = if (a.yol in secimDisi) secimDisi - a.yol else secimDisi + a.yol
    }

    /** Kategori kutusu: hepsi seçiliyse hepsini kaldırır, değilse hepsini seçer. */
    fun kategoriDegistir(t: TemizlikTuru, hepsiSecili: Boolean) {
        if (hepsiSecili) kapali = kapali + t
        else {
            kapali = kapali - t
            val yollar = adaylar.asSequence().filter { it.tur == t }.map { it.yol }.toHashSet()
            secimDisi = secimDisi.filterNotTo(HashSet()) { it in yollar }
        }
    }

    fun tara(ctx: Context) {
        if (is_?.isActive == true) return
        iptal = false
        sonuc = null
        durum = Durum.Taraniyor(0)
        val app = ctx.applicationContext
        is_ = kapsam.launch {
            val l = runCatching {
                TemizlikTarayici(kurallar(app), iptalMi = { iptal }) { n -> durum = Durum.Taraniyor(n) }.tara()
            }.getOrNull()
            withContext(Dispatchers.Main) {
                if (l != null) {
                    adaylar = l.sortedWith(compareBy<Aday> { it.tur.ordinal }.thenByDescending { it.boyut })
                    secimDisi = emptySet()
                    sonTarama = System.currentTimeMillis()
                    durum = Durum.Hazir
                } else durum = if (adaylar.isEmpty() && sonTarama == 0L) Durum.Bos else Durum.Hazir
            }
        }
    }

    fun durdur() { iptal = true }

    fun temizle(ctx: Context) {
        if (is_?.isActive == true) return
        val secilen = seciliAdaylar()
        if (secilen.isEmpty()) return
        val app = ctx.applicationContext
        durum = Durum.Temizleniyor(0, secilen.size)
        is_ = kapsam.launch {
            val k = kurallar(app)
            var sayi = 0; var bayt = 0L
            val silinen = HashSet<String>()
            val medya = ArrayList<String>()
            secilen.forEachIndexed { i, a ->
                val b = runCatching { k.sil(a) }.getOrNull()
                if (b != null) {
                    sayi++; bayt += b; silinen += a.yol
                    // galerinin bildiği dosyalar: çöp ve boş dosyalar (küçük resimler ve önbellek MediaStore'da yok)
                    if (!a.klasor && (a.tur == TemizlikTuru.COP || a.tur == TemizlikTuru.BOS_DOSYA)) medya += a.yol
                }
                if (i % 20 == 0 || i == secilen.size - 1) durum = Durum.Temizleniyor(i + 1, secilen.size)
            }
            // galeri ve MediaStore silinenleri unutsun
            if (medya.isNotEmpty()) runCatching { MediaScannerConnection.scanFile(app, medya.toTypedArray(), null, null) }
            withContext(Dispatchers.Main) {
                adaylar = adaylar.filter { it.yol !in silinen }
                secimDisi = secimDisi - silinen
                sonuc = sayi to bayt
                durum = Durum.Hazir
                Isler.yenile()
            }
        }
    }

    // ---- bildirim ----

    fun bildirimIzniVar(ctx: Context) = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    @android.annotation.SuppressLint("MissingPermission") // izin bildirimIzniVar ile denetleniyor
    fun bildir(ctx: Context, sayi: Int, bayt: Long) {
        if (!bildirimIzniVar(ctx)) return
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(NotificationChannel(KANAL, "Temizleyici", NotificationManager.IMPORTANCE_LOW).apply {
            description = "Arka plan taramasında temizlenebilecek dosya bulununca"
        })
        val ac = Intent(ctx, MainActivity::class.java).setAction(ACTION_AC).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val pi = PendingIntent.getActivity(ctx, 41, ac, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(ctx, KANAL)
            .setSmallIcon(R.drawable.ic_temizlik)
            .setContentTitle("Temizleyici")
            .setContentText("$sayi dosya, ${boyutYazi(bayt)} temizlenebilir")
            .setSubText("Dokun, listeyi gör; onaylamadan hiçbir şey silinmez")
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(ctx).notify(41, n) }
    }
}

/** Ekrandaki kısa yol: depo kökünden göreli. */
private val depoKoku: String by lazy { Environment.getExternalStorageDirectory().absolutePath }

fun goreliYol(yol: String): String {
    val kok = depoKoku
    return when {
        yol.startsWith(kok) -> yol.removePrefix(kok).ifEmpty { "/" }
        else -> {
            // önbellek: uygulama içi
            val f = File(yol)
            "HRN DOC+ önbelleği/" + f.name
        }
    }
}
