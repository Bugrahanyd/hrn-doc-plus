package com.hydrabon.murekkep

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * Sağ kenarda hızlı kaydırma tutamacı: sürükleyince belge o konuma kayar, solunda "Sayfa N / M" ve
 * o sayfanın küçük önizlemesi çıkar; bırakınca sayfaya oturur.
 * Yalnız tutamacın kendisi dokunuş alır; tuvalin geri kalanı (kalem, çizim) etkilenmez.
 * hideWhenIdle: kaydırma yokken tamamen kaybolur ve dokunuş almaz (defterde kalemle çakışmasın diye);
 * kapalıysa soluklaşır ama tutulabilir kalır (görüntüleyici).
 *
 * position: sürekli sayfa konumu (2.5 = 3. sayfanın ortası).
 */
@Composable
fun FastScroller(
    pageCount: Int,
    position: Float,
    hideWhenIdle: Boolean,
    aspect: (Int) -> Float,
    loadThumb: suspend (Int) -> Bitmap?,
    onScrollTo: (Float) -> Unit,
    onRelease: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (pageCount < 2) return
    val cache = remember(pageCount) { LruCache<Int, ImageBitmap>(48) }
    var cacheTick by remember { mutableIntStateOf(0) }
    var dragging by remember { mutableStateOf(false) }
    var dragPage by remember { mutableFloatStateOf(0f) }
    var visible by remember { mutableStateOf(!hideWhenIdle) }
    val pos by rememberUpdatedState(position)
    val scrollTo by rememberUpdatedState(onScrollTo)
    val release by rememberUpdatedState(onRelease)

    LaunchedEffect(position, dragging) {
        if (dragging) { visible = true; return@LaunchedEffect }
        visible = true
        delay(2500)
        visible = false
    }
    val alpha by animateFloatAsState(if (visible || dragging) 1f else if (hideWhenIdle) 0f else 0.35f, tween(if (visible) 120 else 500), label = "tutamac")

    BoxWithConstraints(modifier.fillMaxSize()) {
        val d = LocalDensity.current
        val thumbH = with(d) { 76.dp.toPx() }
        val trackH = constraints.maxHeight.toFloat()
        val usable = (trackH - thumbH).coerceAtLeast(1f)
        val shown = if (dragging) dragPage else position
        val frac = (shown / (pageCount - 1)).coerceIn(0f, 1f)
        val thumbY = frac * usable

        if (alpha > 0.01f) {
            // ince çubuk
            Box(Modifier.align(Alignment.TopEnd).padding(end = 14.dp).width(4.dp).fillMaxHeight().alpha(alpha * 0.5f).clip(RoundedCornerShape(2.dp)).background(Color(0xFF8A93A0)))
            // tutamaç
            Box(
                Modifier.align(Alignment.TopEnd).offset { IntOffset(0, thumbY.roundToInt()) }.padding(end = 2.dp)
                    .size(30.dp, 76.dp).alpha(alpha).clip(RoundedCornerShape(15.dp)).background(if (dragging) Accent else Color(0xE6394150))
                    .pointerInput(pageCount, usable) {
                        var y = 0f
                        detectVerticalDragGestures(
                            onDragStart = { y = (pos / (pageCount - 1)).coerceIn(0f, 1f) * usable; dragPage = pos; dragging = true },
                            onVerticalDrag = { ch, dy ->
                                ch.consume()
                                y = (y + dy).coerceIn(0f, usable)
                                dragPage = y / usable * (pageCount - 1)
                                scrollTo(dragPage)
                            },
                            onDragEnd = { dragging = false; release(dragPage.roundToInt().coerceIn(0, pageCount - 1)) },
                            onDragCancel = { dragging = false },
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                Column {
                    repeat(3) { Box(Modifier.padding(vertical = 2.dp).size(12.dp, 2.dp).background(Color(0xCCFFFFFF))) }
                }
            }
        }

        if (dragging) {
            val page = dragPage.roundToInt().coerceIn(0, pageCount - 1)
            LaunchedEffect(page) {
                if (cache.get(page) == null) {
                    delay(30) // hızlı geçerken her sayfayı çizmeye uğraşma
                    val b = runCatching { loadThumb(page) }.getOrNull()
                    if (b != null) { cache.put(page, b.asImageBitmap()); cacheTick++ }
                }
            }
            val bubbleW = 132.dp
            val ar = aspect(page).coerceIn(0.3f, 3f)
            val bubbleHpx = with(d) { (bubbleW / ar + 40.dp).toPx() }
            val by = (thumbY + thumbH / 2 - bubbleHpx / 2).coerceIn(0f, (trackH - bubbleHpx).coerceAtLeast(0f))
            Column(
                Modifier.align(Alignment.TopEnd).offset { IntOffset(0, by.roundToInt()) }.padding(end = 44.dp)
                    .width(bubbleW).clip(RoundedCornerShape(12.dp)).background(Color(0xF21F2227)).padding(8.dp),
            ) {
                Text("Sayfa ${page + 1} / $pageCount", color = Color.White, fontSize = 13.sp)
                Spacer(Modifier.height(6.dp))
                val img = cacheTick.let { cache.get(page) }
                Box(Modifier.size(bubbleW - 16.dp, (bubbleW - 16.dp) / ar).clip(RoundedCornerShape(4.dp)).background(Color(0xFF4A505A))) {
                    img?.let { Image(it, null, Modifier.fillMaxSize().aspectRatio(ar), contentScale = ContentScale.Fit) }
                }
            }
        }
    }
}
