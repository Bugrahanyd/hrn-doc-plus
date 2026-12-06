package com.hydrabon.murekkep

import android.content.Context
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * HRN DOC+ ortak teması: renk paleti, yazı ölçüleri, köşe yuvarlaklıkları, geçiş süreleri.
 * Bütün uygulama (Dosyalar, sol panel, Pen+, Creativity+ girişi) bunu kullanır:
 *   HrnTema { ... }  ya da  hrnRenkler(koyu)  /  HrnPalet.*
 * Hep koyu kalan tam ekranlar (tasarım editörü, kalem testi) KoyuTema ile çizilir.
 * Defter sayfası (kâğıt, çizgiler, mürekkep) temadan etkilenmez.
 */

enum class TemaSecimi(val etiket: String) { SISTEM("Sistem"), ACIK("Açık"), KOYU("Koyu") }

/** Tema tercihi (kalıcı). Uygulama başında [HrnTercih.baslat] çağrılmasa da ilk okumada kendini kurar. */
object HrnTercih {
    private const val DOSYA = "hrndoc"
    private val sp get() = Library.appContext.getSharedPreferences(DOSYA, Context.MODE_PRIVATE)

    var tema by mutableStateOf(TemaSecimi.SISTEM)
        private set
    private var yuklendi = false

    fun yukle() {
        if (yuklendi) return
        yuklendi = true
        tema = runCatching { TemaSecimi.valueOf(sp.getString("tema", "SISTEM")!!) }.getOrDefault(TemaSecimi.SISTEM)
    }

    fun temaSec(t: TemaSecimi) { tema = t; sp.edit().putString("tema", t.name).apply() }
}

/** Sabit palet: iki temada da aynı kalan vurgu ve kategori renkleri. */
object HrnPalet {
    // Marka: derin çivit mavisi + mercan vurgu
    val Civit = Color(0xFF3B5BDB)
    val CivitAcik = Color(0xFF8FA8FF)
    val Mercan = Color(0xFFFF7A59)
    val Tehlike = Color(0xFFE5484D)
    val TehlikeKoyu = Color(0xFFFF8A80)
    val Basari = Color(0xFF2FA56A)

    // Kategori renkleri (ikon kutuları)
    val Resim = Color(0xFFFF9F1C)
    val Video = Color(0xFF8E5CF7)
    val Muzik = Color(0xFFF2557A)
    val Belge = Color(0xFF3D8BFD)
    val Apk = Color(0xFF2DBE6C)
    val Arsiv = Color(0xFFE0A100)
    val Indirilen = Color(0xFF14B8A6)
    val Favori = Color(0xFFF5B301)
    val Klasor = Color(0xFF4C7DFF)
    val Diger = Color(0xFF8A94A6)

    // Panel başlığı degrade renkleri
    val BaslikDegrade = listOf(Color(0xFF3B5BDB), Color(0xFF6A4CE0), Color(0xFFFF7A59))
}

fun hrnRenkler(koyu: Boolean): ColorScheme = if (koyu) darkColorScheme(
    primary = HrnPalet.CivitAcik,
    onPrimary = Color(0xFF0C1A4D),
    primaryContainer = Color(0xFF27356B),
    onPrimaryContainer = Color(0xFFDCE4FF),
    secondary = Color(0xFFB7C2DA),
    onSecondary = Color(0xFF1B2333),
    secondaryContainer = Color(0xFF2A3346),
    onSecondaryContainer = Color(0xFFDDE3F2),
    tertiary = HrnPalet.Mercan,
    background = Color(0xFF111318),
    onBackground = Color(0xFFE7E9EF),
    surface = Color(0xFF15181E),
    onSurface = Color(0xFFE7E9EF),
    surfaceVariant = Color(0xFF242934),
    onSurfaceVariant = Color(0xFF9AA3B2),
    surfaceContainerLowest = Color(0xFF0D0F13),
    surfaceContainerLow = Color(0xFF181B22),
    surfaceContainer = Color(0xFF1C2028),
    surfaceContainerHigh = Color(0xFF242934),
    surfaceContainerHighest = Color(0xFF2C323E),
    outline = Color(0xFF3A4150),
    outlineVariant = Color(0xFF2A303B),
    error = HrnPalet.TehlikeKoyu,
    onError = Color(0xFF3B0A0A),
    inverseSurface = Color(0xFFE7E9EF),
    inverseOnSurface = Color(0xFF15181E),
    scrim = Color(0xFF000000),
) else lightColorScheme(
    primary = HrnPalet.Civit,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE4FF),
    onPrimaryContainer = Color(0xFF0B1E5B),
    secondary = Color(0xFF545E73),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE3E8F4),
    onSecondaryContainer = Color(0xFF1A2232),
    tertiary = HrnPalet.Mercan,
    background = Color(0xFFF5F6FA),
    onBackground = Color(0xFF161A22),
    surface = Color(0xFFF5F6FA),
    onSurface = Color(0xFF161A22),
    surfaceVariant = Color(0xFFE8EBF2),
    onSurfaceVariant = Color(0xFF5C6474),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFBFBFD),
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color(0xFFEDF0F6),
    surfaceContainerHighest = Color(0xFFE4E8F0),
    outline = Color(0xFFCDD3DE),
    outlineVariant = Color(0xFFE2E6EE),
    error = HrnPalet.Tehlike,
    onError = Color.White,
    inverseSurface = Color(0xFF242934),
    inverseOnSurface = Color(0xFFF1F3F8),
    scrim = Color(0xFF000000),
)

val HrnYazi = Typography(
    headlineSmall = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp),
    titleLarge = TextStyle(fontSize = 21.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.1.sp),
    titleSmall = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.1.sp),
    bodyLarge = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Normal, letterSpacing = 0.2.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Normal, letterSpacing = 0.2.sp),
    bodySmall = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Normal, letterSpacing = 0.3.sp),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.1.sp),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.4.sp),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.4.sp),
)

val HrnKoseler = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

/** Geçiş animasyonları için ortak süreler. */
object HrnHareket {
    const val KISA = 180
    const val ORTA = 280
    fun <T> yumusak(ms: Int = ORTA) = tween<T>(ms, easing = FastOutSlowInEasing)
}

@Composable
fun hrnKoyuMu(): Boolean {
    HrnTercih.yukle()
    return when (HrnTercih.tema) {
        TemaSecimi.SISTEM -> isSystemInDarkTheme()
        TemaSecimi.ACIK -> false
        TemaSecimi.KOYU -> true
    }
}

@Composable
fun HrnTema(koyu: Boolean = hrnKoyuMu(), content: @Composable () -> Unit) {
    val renk = hrnRenkler(koyu)
    // Surface dışındaki yazılar da temaya uysun (varsayılan siyah yerine zemin üstü rengi)
    MaterialTheme(colorScheme = renk, typography = HrnYazi, shapes = HrnKoseler) {
        CompositionLocalProvider(LocalContentColor provides renk.onBackground, content = content)
    }
}

/**
 * Hep koyu kalan tam ekranlar (Creativity+ tasarım editörü, kalem testi): HRN koyu paleti,
 * eski Mürekkep zemin tonlarıyla (bu ekranlardaki sabit Bar/Bg renkleri onlara göre çizildi).
 */
@Composable
fun KoyuTema(content: @Composable () -> Unit) {
    val renk = hrnRenkler(true).copy(
        surface = Bar, background = Bg, surfaceContainer = Bar,
        surfaceContainerHigh = Color(0xFF272B31), secondaryContainer = Color(0xFF2C3A52),
    )
    MaterialTheme(colorScheme = renk, typography = HrnYazi, shapes = HrnKoseler) {
        CompositionLocalProvider(LocalContentColor provides renk.onBackground, content = content)
    }
}
