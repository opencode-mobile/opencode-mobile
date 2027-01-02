package dev.opencode.mobile.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.opencode.mobile.R
import dev.opencode.mobile.theme.OpenCodeSmallShape
import dev.opencode.mobile.ui.icons.OpenCodeIcons
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.abs

private const val MAX_ZOOM = 5f
private const val DOUBLE_TAP_ZOOM = 2.5f
private const val DISMISS_DRAG_FRACTION = 0.18f

/** Where a viewer page's full picture is, when its owner loads it (see [OpenCodeImageGalleryViewer]). */
enum class OpenCodeImageViewerPageStatus {
    /** Only the thumbnail or preview is showing; nothing is loading yet. */
    Thumbnail,

    /** The full picture is loading; the thumbnail stays up with a small progress indicator. */
    Loading,

    /** The full picture is ready and drawn. */
    Full,

    /** The full picture could not load; the thumbnail stays up with a Retry action. */
    Failed,
}

/**
 * Full-screen viewer over a group of images: pages horizontally, pinch and double-tap zoom, swipe
 * down or the close control to dismiss. [index] is the page the owner shows; the viewer reports
 * every settled page through [onIndexChange]. [onShare], when set, adds a Share action for the
 * current page; [onRemove], when set and there is no Share, adds a Remove action for it (pictures
 * not sent yet). Chrome is white on the black scrim in both themes, because it sits on pictures.
 *
 * Without [pageStatus] each page loads its full picture itself. With it, the owner loads full
 * pictures (a screen model): a page draws its thumbnail until its status is
 * [OpenCodeImageViewerPageStatus.Full], shows progress while loading, offers [onRetry] after a
 * failure, and Share is enabled only on a full picture.
 */
@Composable
fun OpenCodeImageGalleryViewer(
    images: List<OpenCodeGalleryImage>,
    index: Int,
    onIndexChange: (Int) -> Unit,
    onDismiss: () -> Unit,
    onShare: ((index: Int) -> Unit)? = null,
    pageStatus: ((imageId: String) -> OpenCodeImageViewerPageStatus)? = null,
    onRetry: ((index: Int) -> Unit)? = null,
    onRemove: ((index: Int) -> Unit)? = null,
) {
    if (images.isEmpty()) return
    val count = images.size
    val pagerState = rememberPagerState(initialPage = index.coerceIn(0, count - 1)) { count }
    val currentOnIndexChange by rememberUpdatedState(onIndexChange)
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.distinctUntilChanged().collect { currentOnIndexChange(it) }
    }
    LaunchedEffect(index, count) {
        val target = index.coerceIn(0, count - 1)
        if (target != pagerState.settledPage) pagerState.scrollToPage(target)
    }
    val scope = rememberCoroutineScope()
    val dismissOffset = remember { Animatable(0f) }
    var pageZoomed by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        BoxWithConstraints(
            modifier =
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        // The backdrop fades as the picture is dragged away.
                        val progress = (abs(dismissOffset.value) / size.height.coerceAtLeast(1f)).coerceIn(0f, 1f)
                        alpha = 1f - progress
                    }.background(MaterialTheme.colorScheme.scrim),
        ) {
            val dismissDistance = constraints.maxHeight * DISMISS_DRAG_FRACTION
            HorizontalPager(
                state = pagerState,
                userScrollEnabled = !pageZoomed,
                beyondViewportPageCount = 1,
                key = { page -> openCodeGalleryPageKey(images, page) },
                modifier =
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer { translationY = dismissOffset.value }
                        .pointerInput(pageZoomed) {
                            if (pageZoomed) return@pointerInput
                            detectVerticalDragGestures(
                                onDragEnd = {
                                    if (dismissOffset.value > dismissDistance) {
                                        onDismiss()
                                    } else {
                                        scope.launch { dismissOffset.animateTo(0f) }
                                    }
                                },
                                onDragCancel = { scope.launch { dismissOffset.animateTo(0f) } },
                            ) { change, dragAmount ->
                                change.consume()
                                scope.launch { dismissOffset.snapTo((dismissOffset.value + dragAmount).coerceAtLeast(0f)) }
                            }
                        },
            ) { page ->
                // The pager can still ask for a page of the previous, longer list for one frame
                // after the images shrink; such a page draws nothing.
                val image = images.getOrNull(page) ?: return@HorizontalPager
                ZoomableImagePage(
                    image = image,
                    label = openCodeGalleryImageLabel(page, count, image.name),
                    status = pageStatus?.invoke(image.id),
                    onZoomChange = { zoomed -> if (page == pagerState.currentPage) pageZoomed = zoomed },
                )
            }
            val chromePage = pagerState.currentPage.coerceIn(0, count - 1)
            val chromeStatus = pageStatus?.invoke(images[chromePage].id)
            ViewerChrome(
                title = stringResource(R.string.component_image_viewer_position, chromePage + 1, count),
                name = images[chromePage].name,
                onDismiss = onDismiss,
                onShare = onShare?.let { share -> { share(chromePage) } },
                onRemove = onRemove?.let { remove -> { remove(chromePage) } },
                shareEnabled = chromeStatus == null || chromeStatus == OpenCodeImageViewerPageStatus.Full,
            )
            when (chromeStatus) {
                OpenCodeImageViewerPageStatus.Loading -> FullImageProgress(Modifier.align(Alignment.BottomCenter))
                OpenCodeImageViewerPageStatus.Failed ->
                    FullImageFailure(
                        onRetry = onRetry?.let { retry -> { retry(chromePage) } },
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                else -> Unit
            }
        }
    }
}

@Composable
private fun ViewerChrome(
    title: String,
    name: String?,
    onDismiss: () -> Unit,
    onShare: (() -> Unit)?,
    onRemove: (() -> Unit)?,
    shareEnabled: Boolean,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                // Keeps the white controls readable over a light picture.
                .background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.75f),
                        0.75f to Color.Black.copy(alpha = 0.6f),
                        1f to Color.Transparent,
                    ),
                )
                .safeDrawingPadding()
                .padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
            Icon(OpenCodeIcons.Close, contentDescription = stringResource(R.string.component_close), tint = Color.White)
        }
        Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(text = title, style = MaterialTheme.typography.titleSmall, color = Color.White)
            if (!name.isNullOrBlank()) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.75f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (onShare != null) {
            TextButton(onClick = onShare, enabled = shareEnabled) {
                Text(
                    text = stringResource(R.string.component_image_viewer_share),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (shareEnabled) Color.White else Color.White.copy(alpha = 0.4f),
                )
            }
        } else if (onRemove != null) {
            IconButton(onClick = onRemove, modifier = Modifier.size(48.dp)) {
                Icon(
                    OpenCodeIcons.Delete,
                    contentDescription = stringResource(R.string.component_attachment_remove, name.orEmpty()),
                    tint = Color.White,
                )
            }
        } else {
            // Keeps the title centred when there is no trailing action.
            Box(Modifier.size(48.dp))
        }
    }
}

/** One page: the whole picture letterboxed, zoomable by pinch or double tap and pannable once zoomed. */
@Composable
private fun ZoomableImagePage(
    image: OpenCodeGalleryImage,
    label: String,
    status: OpenCodeImageViewerPageStatus?,
    onZoomChange: (Boolean) -> Unit,
) {
    val state by rememberGalleryBitmap(
        id = image.id,
        maxDimension = VIEWER_DECODE_MAX_DIMENSION,
        loadKey = image.loadKey to status,
        loadFull = status == null || status == OpenCodeImageViewerPageStatus.Full,
    )
    var scale by remember(image.id) { mutableFloatStateOf(1f) }
    var offset by remember(image.id) { mutableStateOf(Offset.Zero) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val currentOnZoomChange by rememberUpdatedState(onZoomChange)

    fun clamp(candidate: Offset): Offset {
        val maxX = size.width * (scale - 1f) / 2f
        val maxY = size.height * (scale - 1f) / 2f
        return Offset(candidate.x.coerceIn(-maxX, maxX), candidate.y.coerceIn(-maxY, maxY))
    }

    fun setScale(value: Float) {
        scale = value.coerceIn(1f, MAX_ZOOM)
        offset = if (scale == 1f) Offset.Zero else clamp(offset)
        currentOnZoomChange(scale > 1f)
    }

    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .semantics { contentDescription = label }
                .onSizeChanged { size = it }
                .pointerInput(image.id) {
                    detectTapGestures(onDoubleTap = { setScale(if (scale > 1f) 1f else DOUBLE_TAP_ZOOM) })
                }.pointerInput(image.id) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        do {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.count { it.pressed }
                            // One finger at 1× belongs to the pager and the dismiss drag.
                            if (pressed > 1 || scale > 1f) {
                                setScale(scale * event.calculateZoom())
                                offset = clamp(offset + event.calculatePan())
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            }
                        } while (event.changes.any { it.pressed })
                    }
                },
        contentAlignment = Alignment.Center,
    ) {
        when (val current = state) {
            is GalleryBitmap.Ready ->
                Image(
                    bitmap = current.bitmap.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                                translationX = offset.x
                                translationY = offset.y
                            },
                )
            GalleryBitmap.Loading -> Unit
            GalleryBitmap.Failed ->
                Text(
                    text =
                        image.name?.let { stringResource(R.string.component_image_viewer_could_not_load_named, it) }
                            ?: stringResource(R.string.component_image_viewer_could_not_load_this),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.75f),
                )
        }
    }
}

/** Small progress pill while the owner loads the full picture over the thumbnail. */
@Composable
private fun FullImageProgress(modifier: Modifier) {
    val label = stringResource(R.string.component_image_viewer_loading_full)
    Box(
        modifier =
            modifier
                .safeDrawingPadding()
                .padding(bottom = 24.dp)
                .size(36.dp)
                .background(ViewerPillScrim, CircleShape)
                .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
    }
}

/** The thumbnail stays up; this says the full picture failed and offers [onRetry]. */
@Composable
private fun FullImageFailure(
    onRetry: (() -> Unit)?,
    modifier: Modifier,
) {
    Row(
        modifier =
            modifier
                .safeDrawingPadding()
                .padding(bottom = 16.dp)
                .background(ViewerPillScrim, OpenCodeSmallShape)
                .padding(start = 14.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = stringResource(R.string.component_image_viewer_could_not_load_full),
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White,
        )
        if (onRetry != null) {
            TextButton(onClick = onRetry) {
                Text(
                    text = stringResource(R.string.component_image_viewer_retry),
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White,
                )
            }
        }
    }
}

/**
 * The pager key for [page]: the image id, or the page index when [page] is past the end of
 * [images]. Compose builds the pager's key map from the previous page count, so after the open
 * gallery shrinks it can ask for a page that no longer exists. An index key (an [Int]) never
 * collides with an image id (a [String]).
 *
 * Pager keys must be unique, so a repeated id (the gallery builder drops them, but the viewer
 * must not crash if one gets through) keys as the id plus how many times it came before.
 */
internal fun openCodeGalleryPageKey(
    images: List<OpenCodeGalleryImage>,
    page: Int,
): Any {
    val id = images.getOrNull(page)?.id ?: return page
    var occurrence = 0
    for (earlier in 0 until page) {
        if (images[earlier].id == id) occurrence += 1
    }
    return if (occurrence == 0) id else RepeatedImagePageKey(id, occurrence)
}

/** Key for the [occurrence]th repeat of image [id]; never equal to a plain id or index key. */
private data class RepeatedImagePageKey(
    val id: String,
    val occurrence: Int,
)

// Sits on pictures, not on theme surfaces, so it stays dark in both themes.
private val ViewerPillScrim = Color.Black.copy(alpha = 0.6f)
