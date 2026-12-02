package com.mjolnir.tijori.ui.entries.detail

import kotlin.math.abs
import androidx.compose.ui.unit.dp
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector2D
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import com.mjolnir.tijori.ui.detail.PdfPageRenderer
import com.mjolnir.tijori.ui.motion.TijoriMotion
import com.mjolnir.tijori.ui.theme.TijoriTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min

private const val MinScale = 1f
private const val MaxScale = 6f
private const val DoubleTapScale = 2.5f
private const val ZoomedThreshold = 1.01f
private const val PageIndicatorLingerMillis = 1200L
private val SwipeDistance = 72.dp

/**
 * Horizontal swipe between files: a single-finger drag that is mostly horizontal and longer than
 * [SwipeDistance] calls [onSwipe] with +1 (swipe left: next file) or -1 (swipe right: previous file), as long
 * as [enabled] says so (not while zoomed in). It only observes the gesture (initial pass, nothing consumed),
 * so pinch, pan and scroll in the viewer keep working.
 */
internal fun Modifier.fileSwipe(enabled: () -> Boolean, onSwipe: (Int) -> Unit): Modifier =
    pointerInput(onSwipe) {
        val threshold = SwipeDistance.toPx()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var dx = 0f
            var dy = 0f
            var multiTouch = false
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.changes.size > 1) multiTouch = true
                event.changes.firstOrNull { it.id == down.id }?.let { change ->
                    if (change.pressed) {
                        val delta = change.positionChange()
                        dx += delta.x
                        dy += delta.y
                    }
                }
            } while (event.changes.any { it.pressed })
            if (!multiTouch && enabled() && abs(dx) > threshold && abs(dx) > 2f * abs(dy)) {
                onSwipe(if (dx < 0f) 1 else -1)
            }
        }
    }

/**
 * Pinch to zoom (1x..6x), drag to pan within the image bounds, double-tap to toggle 1x and 2.5x.
 * Scale and offset are read only inside `graphicsLayer { }`, so gestures never recompose.
 */
@Composable
internal fun ZoomableImage(
    bitmap: ImageBitmap,
    description: String,
    modifier: Modifier = Modifier,
    onSwipe: ((Int) -> Unit)? = null,
) {
    val scale = remember { Animatable(MinScale) }
    val offset = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    val scope = rememberCoroutineScope()

    Image(
        bitmap = bitmap,
        contentDescription = description,
        contentScale = ContentScale.Fit,
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .then(
                if (onSwipe != null) Modifier.fileSwipe(enabled = { scale.value < ZoomedThreshold }, onSwipe = onSwipe) else Modifier,
            )
            .pointerInput(bitmap) {
                detectTapGestures(
                    onDoubleTap = { tap ->
                        scope.launch {
                            val zoomIn = scale.value < ZoomedThreshold
                            val target = if (zoomIn) DoubleTapScale else MinScale
                            val targetOffset = if (zoomIn) {
                                val center = Offset(size.width / 2f, size.height / 2f)
                                clampOffset((center - tap) * (target - 1f), target, size, bitmap)
                            } else {
                                Offset.Zero
                            }
                            launch { scale.animateTo(target, TijoriMotion.spatial()) }
                            launch { offset.animateTo(targetOffset, TijoriMotion.spatial()) }
                        }
                    },
                )
            }
            .pointerInput(bitmap) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val newScale = (scale.value * zoom).coerceIn(MinScale, MaxScale)
                    val newOffset = if (newScale <= MinScale) {
                        Offset.Zero
                    } else {
                        clampOffset(offset.value + pan, newScale, size, bitmap)
                    }
                    scope.snapTo(scale, offset, newScale, newOffset)
                }
            }
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
                translationX = offset.value.x
                translationY = offset.value.y
            },
    )
}

/** Applies a gesture frame immediately (undispatched) so the layer tracks the fingers. */
private fun CoroutineScope.snapTo(
    scale: Animatable<Float, *>,
    offset: Animatable<Offset, AnimationVector2D>,
    newScale: Float,
    newOffset: Offset,
) {
    launch(start = CoroutineStart.UNDISPATCHED) {
        scale.snapTo(newScale)
        offset.snapTo(newOffset)
    }
}

/** Limits a pan so the scaled, fitted image never leaves a gap inside the container. */
private fun clampOffset(offset: Offset, scale: Float, container: IntSize, bitmap: ImageBitmap): Offset {
    val fit = min(container.width / bitmap.width.toFloat(), container.height / bitmap.height.toFloat())
    val maxX = max(0f, (bitmap.width * fit * scale - container.width) / 2f)
    val maxY = max(0f, (bitmap.height * fit * scale - container.height) / 2f)
    return Offset(offset.x.coerceIn(-maxX, maxX), offset.y.coerceIn(-maxY, maxY))
}

/** Scrolling list of pages; each page is rendered lazily only when it scrolls into view. */
@Composable
internal fun PdfViewer(
    renderer: PdfPageRenderer,
    aspectRatios: List<Float>,
    modifier: Modifier = Modifier,
    onSwipe: ((Int) -> Unit)? = null,
) {
    val spacing = TijoriTheme.spacing
    val listState = rememberLazyListState()
    val pageProvider = remember(listState) {
        val page = derivedStateOf { listState.firstVisibleItemIndex + 1 }
        val provider: () -> Int = { page.value }
        provider
    }
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .background(Color(0xFF15161A))
            .then(if (onSwipe != null) Modifier.fileSwipe(enabled = { true }, onSwipe = onSwipe) else Modifier),
    ) {
        val widthPx = with(LocalDensity.current) { maxWidth.roundToPx() }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            contentPadding = PaddingValues(bottom = bottomInset + spacing.lg),
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            items(count = renderer.pageCount, key = { it }) { index ->
                PdfPage(
                    renderer = renderer,
                    index = index,
                    widthPx = widthPx,
                    aspectRatio = aspectRatios.getOrElse(index) { 1f },
                )
            }
        }
        ScrollingPageIndicator(
            listState = listState,
            pageProvider = pageProvider,
            pageCount = renderer.pageCount,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(bottom = spacing.lg),
        )
    }
}

@Composable
private fun PdfPage(
    renderer: PdfPageRenderer,
    index: Int,
    widthPx: Int,
    aspectRatio: Float,
    modifier: Modifier = Modifier,
) {
    val bitmap by produceState<ImageBitmap?>(null, renderer, index, widthPx) {
        value = withContext(Dispatchers.Default) { renderer.render(index, widthPx)?.asImageBitmap() }
    }
    val alpha = remember { Animatable(0f) }
    LaunchedEffect(bitmap) {
        if (bitmap != null) alpha.animateTo(1f, TijoriMotion.effects())
    }
    // Pages mirror paper, so the background stays white in every theme.
    Box(modifier.fillMaxWidth().aspectRatio(aspectRatio).background(Color.White)) {
        bitmap?.let {
            Image(
                bitmap = it,
                contentDescription = "Page ${index + 1}",
                modifier = Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha.value },
            )
        }
    }
}

/** Shows [PageIndicator] while the list scrolls and shortly after. */
@Composable
private fun ScrollingPageIndicator(
    listState: LazyListState,
    pageProvider: () -> Int,
    pageCount: Int,
    modifier: Modifier = Modifier,
) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }.collectLatest { scrolling ->
            if (scrolling) {
                visible = true
            } else {
                delay(PageIndicatorLingerMillis)
                visible = false
            }
        }
    }
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = fadeIn(TijoriMotion.effects()),
        exit = fadeOut(TijoriMotion.effects()),
    ) {
        PageIndicator(pageProvider, pageCount)
    }
}

/** Page pill ("3 / 12"). The page is read here, through [pageProvider], so only the pill recomposes. */
@Composable
private fun PageIndicator(pageProvider: () -> Int, pageCount: Int, modifier: Modifier = Modifier) {
    val spacing = TijoriTheme.spacing
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
    ) {
        Text(
            "${pageProvider()} / $pageCount",
            modifier = Modifier.padding(horizontal = spacing.md, vertical = spacing.xs),
            style = MaterialTheme.typography.labelLarge,
        )
    }
}
