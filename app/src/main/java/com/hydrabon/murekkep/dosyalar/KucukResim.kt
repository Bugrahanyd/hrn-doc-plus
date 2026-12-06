package com.hydrabon.murekkep.dosyalar

import android.content.Context
import android.graphics.Bitmap
import android.media.ThumbnailUtils
import android.util.LruCache
import android.util.Size
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File

/** Resim/video/ses kapağı/APK simgesi küçük resimleri: bellekte önbellekli, en çok 4 iş aynı anda. */
object KucukResimler {
    private val onbellek = object : LruCache<String, ImageBitmap>((Runtime.getRuntime().maxMemory() / 1024 / 10).toInt()) {
        override fun sizeOf(key: String, value: ImageBitmap) = (value.width * value.height * 4 / 1024).coerceAtLeast(1)
    }
    private val olmayan = LruCache<String, Boolean>(2000)
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val havuz = Dispatchers.IO.limitedParallelism(4)

    fun destekler(t: DosyaTuru) = t == DosyaTuru.RESIM || t == DosyaTuru.VIDEO || t == DosyaTuru.APK || t == DosyaTuru.MUZIK || t == DosyaTuru.PIKSEL

    fun hazir(o: Oge, px: Int): ImageBitmap? = onbellek.get(anahtar(o, px))

    private fun anahtar(o: Oge, px: Int) = "${o.yol}|${o.tarih}|$px"

    suspend fun al(ctx: Context, o: Oge, px: Int): ImageBitmap? {
        val k = anahtar(o, px)
        onbellek.get(k)?.let { return it }
        if (olmayan.get(k) == true) return null
        return withContext(havuz) {
            ensureActive() // kaydırılıp ekrandan çıkan öğe sırada beklerken iptal edildiyse çözme
            val f = File(o.yol)
            val bmp: Bitmap? = runCatching {
                val s = Size(px, px)
                when (o.tur) {
                    DosyaTuru.RESIM -> ThumbnailUtils.createImageThumbnail(f, s, null)
                    DosyaTuru.VIDEO -> ThumbnailUtils.createVideoThumbnail(f, s, null)
                    DosyaTuru.MUZIK -> ThumbnailUtils.createAudioThumbnail(f, s, null)
                    DosyaTuru.APK -> {
                        val pm = ctx.packageManager
                        pm.getPackageArchiveInfo(o.yol, 0)?.applicationInfo?.let { ai ->
                            ai.sourceDir = o.yol; ai.publicSourceDir = o.yol
                            ai.loadIcon(pm).toBitmap(px, px)
                        }
                    }
                    DosyaTuru.PIKSEL -> {
                        // Pixel+ projesi: ilk kare, en yakın komşuyla büyütülmüş (bulanık değil)
                        val p = com.hydrabon.murekkep.piksel.PikselDepo.ac(f) // sıradaki kayıt bitince okur
                        val k = maxOf(1, px / maxOf(p.w, p.h))
                        Bitmap.createScaledBitmap(Bitmap.createBitmap(p.birlesik(0, izDahil = true), p.w, p.h, Bitmap.Config.ARGB_8888), p.w * k, p.h * k, false)
                    }
                    else -> null
                }
            }.getOrNull()
            val img = bmp?.asImageBitmap()
            if (img != null) onbellek.put(k, img) else olmayan.put(k, true)
            img
        }
    }
}

/**
 * Bir öğenin simgesi: destekleyen türlerde küçük resim, diğerlerinde tür renginde yumuşak kutu + ikon.
 * Boyut [modifier] ile verilir. [buyuk]: ızgara kutuları (384 px), değilse liste satırı (160 px).
 * (Eskiden her öğe BoxWithConstraints ile kendi boyutunu ölçüyordu: her satırda bir alt kompozisyon daha.)
 */
@Composable
fun OgeSimgesi(o: Oge, modifier: Modifier = Modifier.size(44.dp), sekil: Shape = RoundedCornerShape(12.dp), buyuk: Boolean = false) {
    val ctx = LocalContext.current
    val tur = o.tur
    val kova = if (buyuk) 384 else 160 // az sayıda boyut: önbellek tutsun
    val resim by produceState(KucukResimler.hazir(o, kova), o.yol, o.tarih, kova) {
        if (value == null && KucukResimler.destekler(tur)) value = KucukResimler.al(ctx, o, kova)
    }
    Box(modifier.clip(sekil)) {
        Crossfade(resim, label = "simge") { r ->
            if (r != null) {
                Box(Modifier.fillMaxSize()) {
                    Image(r, null, Modifier.fillMaxSize(), contentScale = if (tur == DosyaTuru.APK) ContentScale.Fit else ContentScale.Crop)
                    if (tur == DosyaTuru.VIDEO) {
                        Box(Modifier.align(Alignment.Center).fillMaxSize(0.36f).clip(CircleShape).background(Color(0x88000000)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.PlayArrow, null, tint = Color.White, modifier = Modifier.padding(2.dp).fillMaxSize())
                        }
                    }
                }
            } else {
                Box(Modifier.fillMaxSize().background(tur.renk.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                    Icon(tur.ikon, null, tint = tur.renk, modifier = Modifier.fillMaxSize(0.52f))
                }
            }
        }
    }
}
