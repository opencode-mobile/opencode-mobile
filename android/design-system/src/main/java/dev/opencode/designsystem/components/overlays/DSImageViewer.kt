package dev.opencode.designsystem.components.overlays

import android.view.accessibility.AccessibilityManager
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isUnspecified
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.focused
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.zIndex
import dev.opencode.designsystem.components.actions.DSIconButton
import dev.opencode.designsystem.components.data.DSPageIndicator
import dev.opencode.designsystem.components.data.tabular
import dev.opencode.designsystem.components.navigation.DSBarAction
import dev.opencode.designsystem.components.navigation.DSTopBar
import dev.opencode.designsystem.components.navigation.DSTopBarLeading
import dev.opencode.designsystem.components.primitives.DSImage
import dev.opencode.designsystem.components.primitives.DSImageRatio
import dev.opencode.designsystem.components.primitives.DSImageState
import dev.opencode.designsystem.components.primitives.LocalDSBareImage
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.claimFocus
import dev.opencode.designsystem.draw.dsInsetFocusRing
import dev.opencode.designsystem.draw.lineHeight
import dev.opencode.designsystem.draw.rememberScrollStop
import dev.opencode.designsystem.draw.verticalScroll
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.WithSettings
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/** One picture of a [DSImageViewer]. A screen reader reads the [label], and the [caption] is drawn under the picture. */
class DSViewerPicture(
    val source: Painter?,
    val label: String,
    val caption: String = label,
    val state: DSImageState = if (source == null) DSImageState.loading else DSImageState.loaded,
)

/** What a [DSImageViewer] says. [position] gets the picture's number and how many there are, such as "2 of 6". */
class DSImageViewerLabels(
    val close: String,
    val zoomIn: String,
    val zoomOut: String,
    val previous: String,
    val next: String,
    val position: (number: Int, count: Int) -> String,
)

/**
 * [pictures] over the whole screen, one at a time, with zoom. [current] counts from 1, and a turn reports the new one to
 * [onCurrentChange]. The close button, Back and pulling a picture down call [onDismiss]. [actions] are more icon buttons for the
 * bar. A screen reader says [title] when it opens.
 */
@Composable
fun DSImageViewer(
    open: Boolean,
    onDismiss: () -> Unit,
    pictures: List<DSViewerPicture>,
    current: Int,
    onCurrentChange: (Int) -> Unit,
    title: String,
    labels: DSImageViewerLabels,
    actions: List<DSBarAction> = emptyList(),
) {
    // Around the window too, so its status bar has icons that read on the viewer.
    val dark = DSTheme.isDark || DSTheme.component("imageViewer").option("mode") == "dark"
    DSTheme(DSTheme.style, DSTheme.colorTheme.id, dark) {
        OverlayWindow(open && pictures.isNotEmpty(), onDismiss) { motion ->
            ViewerPanel(pictures, current, onCurrentChange, title, labels, actions, motion, onDismiss)
        }
    }
}

@Composable
private fun ViewerPanel(
    pictures: List<DSViewerPicture>,
    current: Int,
    onCurrentChange: (Int) -> Unit,
    title: String,
    labels: DSImageViewerLabels,
    actions: List<DSBarAction>,
    motion: OverlayMotion,
    onDismiss: () -> Unit,
) {
    val colors = DSTheme.colors
    val scope = rememberCoroutineScope()
    val dismiss by rememberUpdatedState(onDismiss)
    val starts = LocalInlineOverlay.current?.viewerZoomed == true
    val pages = rememberPagerState((current - 1).coerceIn(pictures.indices)) { pictures.size }
    val zoom = remember { ViewerZoom(if (starts) TWICE else 1f) }
    var bare by remember { mutableStateOf(false) }
    // The key that brought the bars back, until it is let go.
    var shows by remember { mutableStateOf<Key?>(null) }
    var hovered by remember { mutableStateOf(false) }
    var pulled by remember { mutableFloatStateOf(0f) }
    val picture = pictures[pages.currentPage.coerceIn(pictures.indices)]
    SideEffect { zoom.source = picture.source?.intrinsicSize ?: Size.Unspecified }
    val speed = DSTheme.motion.standardSpec<Float>()
    val focus = remember { FocusRequester() }
    FocusOnOpen(focus)
    // Stands in for the bars while they are hidden.
    val stand = remember { FocusRequester() }
    var stands by remember { mutableStateOf(false) }
    val topBar = remember { FocusRequester() }
    var inBars by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(false) }
    val keyboard = LocalInputModeManager.current.inputMode == InputMode.Keyboard

    fun hideBars() {
        val had = inBars
        saved = had && topBar.saveFocusedChild()
        bare = true
        if (had) {
            claimFocus()
            stand.requestFocus()
        }
    }
    LaunchedEffect(bare, keyboard) {
        // Back to the button that had it. Without a keyboard the buttons take no focus.
        if (bare || !stands || !keyboard) return@LaunchedEffect
        claimFocus()
        if (!saved || !topBar.restoreFocusedChild()) focus.requestFocus()
    }
    FollowPages(pages, current, zoom, onCurrentChange)

    fun turn(to: Int) {
        if (to in pictures.indices) scope.launch { pages.animateScrollToPage(to, animationSpec = speed) }
    }

    // The slide is for a finger and a pointer.
    fun turnAtOnce(to: Int) {
        if (to in pictures.indices) scope.launch { pages.scrollToPage(to) }
    }

    fun zoomTo(
        to: Float,
        at: Offset = Offset.Zero,
    ) {
        val from = zoom.view
        val goal = from.zoomed(to, at, zoom.room, zoom.picture)
        scope.launch { animate(0f, 1f, animationSpec = speed) { part, _ -> zoom.view = from.towards(goal, part) } }
    }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val quiet = rememberTouchExploration()
    val taps =
        ViewerTouches(
            pull = { pulled = it },
            letGo = {
                if (it > zoom.room.height * CLOSE_PART) {
                    dismiss()
                } else {
                    scope.launch { animate(it, 0f, animationSpec = speed) { value, _ -> pulled = value } }
                }
            },
            // Someone who cannot see the bars go would not find them again.
            tap = {
                if (bare) {
                    bare = false
                } else if (!quiet) {
                    hideBars()
                }
            },
            twice = { zoomTo(if (zoom.view.isZoomed) 1f else TWICE, it) },
        )
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = motion.opacity }
            .background(colors.bg)
            .semantics {
                paneTitle = title
                dismiss {
                    dismiss()
                    true
                }
            }.onPreviewKeyEvent { event ->
                // A button in a hidden bar takes no press. The key brings the bars back.
                val unseen = bare && event.key in pressing
                bare = false
                if (unseen) shows = event.key
                if (event.key == shows) {
                    if (event.type == KeyEventType.KeyUp) shows = null
                    return@onPreviewKeyEvent true
                }
                viewerKey(event, rtl, zoom.view.isZoomed)?.let { does ->
                    if (event.type == KeyEventType.KeyDown) {
                        when (does) {
                            is ViewerKey.Move -> zoom.view = zoom.view.moved(zoom.room, zoom.picture, does.x, does.y)
                            is ViewerKey.Turn -> turnAtOnce(pages.targetPage + does.by)
                            ViewerKey.First -> turnAtOnce(0)
                            ViewerKey.Last -> turnAtOnce(pictures.lastIndex)
                            ViewerKey.In -> zoomTo(if (zoom.view.isZoomed) zoom.view.zoom * KEY_STEP else TWICE)
                            ViewerKey.Out -> zoomTo(1f)
                        }
                    }
                    true
                } ?: false
            }.pointerInput(Unit) { watchHover { hovered = it } }
            .onSizeChanged { zoom.room = it.toSize() }
            .focusRequester(focus)
            .focusGroup(),
    ) {
        val place =
            Modifier
                .focusRequester(stand)
                .onFocusChanged { stands = it.isFocused }
                // Until it has handed the focus back.
                .focusProperties { canFocus = bare || stands }
                .dsInsetFocusRing(stands && bare && keyboard, RectangleShape)
                .focusTarget()
        ViewerPages(pages, pictures, zoom, taps, { pulled }, place) {
            contentDescription = picture.label
            if (bare) focused = stands
            if (pictures.size > 1) {
                val last = pictures.size.toFloat()
                stateDescription = labels.position(pages.currentPage + 1, pictures.size)
                progressBarRangeInfo = ProgressBarRangeInfo(pages.currentPage + 1f, 1f..last, (pictures.size - 2).coerceAtLeast(0))
                setProgress { asked ->
                    val to = asked.roundToInt().coerceIn(1, pictures.size) - 1
                    val moves = to != pages.currentPage
                    if (moves) turn(to)
                    moves
                }
            }
        }
        val turns = hovered && !bare && !zoom.view.isZoomed && LocalInlineOverlay.current == null
        var onTurn by remember { mutableStateOf(false) }
        val left = !turns && onTurn
        LaunchedEffect(left) {
            if (left) {
                claimFocus()
                focus.requestFocus()
            }
        }
        if (turns) TurnButtons(pages.currentPage, pictures.size, labels, Modifier.onFocusChanged { onTurn = it.isFocused }, ::turn)
        Bars(shown = { !bare }, onFocus = { inBars = it }) { bar ->
            Box(
                bar
                    .align(Alignment.TopCenter)
                    .focusRequester(topBar)
                    .focusGroup()
                    .background(colors.bg.copy(alpha = BAR_OPACITY)),
            ) {
                val zoomed = zoom.view.isZoomed
                WithSettings("topBar", mapOf("fill" to "transparent")) {
                    DSTopBar(
                        title = null,
                        leading = DSTopBarLeading.close,
                        leadingLabel = labels.close,
                        onLeading = onDismiss,
                        actions =
                            listOf(
                                DSBarAction(
                                    glyph = if (zoomed) DSGlyph.zoomOut else DSGlyph.zoomIn,
                                    label = if (zoomed) labels.zoomOut else labels.zoomIn,
                                ) { zoomTo(if (zoomed) 1f else TWICE) },
                            ) + actions,
                    )
                }
            }
            ViewerFoot(
                caption = picture.caption,
                spoken = picture.caption != picture.label,
                number = pages.currentPage + 1,
                count = pictures.size,
                modifier = bar.align(Alignment.BottomCenter).background(colors.bg.copy(alpha = BAR_OPACITY)),
            )
        }
    }
}

/** Keeps the pages and the caller's [current] the same, and starts every page unzoomed. */
@Composable
private fun FollowPages(
    pages: PagerState,
    current: Int,
    zoom: ViewerZoom,
    onCurrentChange: (Int) -> Unit,
) {
    val change by rememberUpdatedState(onCurrentChange)
    val shown by rememberUpdatedState(current)
    LaunchedEffect(pages) {
        var last = pages.currentPage
        snapshotFlow { pages.currentPage }.collect {
            if (it == last) return@collect
            last = it
            zoom.view = ViewerView()
            if (it + 1 != shown) change(it + 1)
        }
    }
    LaunchedEffect(current) {
        if (pages.targetPage != current - 1 &&
            current - 1 in 0 until pages.pageCount
        ) {
            pages.scrollToPage(current - 1)
        }
    }
}

/** The pictures side by side. For a screen reader they are one element, which [describe]s the one that shows. */
@Composable
private fun ViewerPages(
    pages: PagerState,
    pictures: List<DSViewerPicture>,
    zoom: ViewerZoom,
    touches: ViewerTouches,
    pulled: () -> Float,
    modifier: Modifier,
    describe: SemanticsPropertyReceiver.() -> Unit,
) {
    val now by rememberUpdatedState(touches)
    Box(modifier.fillMaxSize().clearAndSetSemantics(describe)) {
        HorizontalPager(pages, Modifier.fillMaxSize(), userScrollEnabled = !zoom.view.isZoomed) { index ->
            Box(
                Modifier
                    .fillMaxSize()
                    .clipToBounds()
                    .pointerInput(Unit) { viewerTouches(zoom) { now } }
                    .graphicsLayer {
                        if (index != pages.currentPage) return@graphicsLayer
                        val view = zoom.view
                        scaleX = view.zoom
                        scaleY = view.zoom
                        translationX = view.x
                        translationY = view.y + pulled()
                    },
                Alignment.Center,
            ) { WholePicture(pictures[index]) }
        }
    }
}

@Composable
private fun WholePicture(picture: DSViewerPicture) {
    if (picture.source != null && picture.state == DSImageState.loaded) {
        Image(picture.source, contentDescription = null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
    } else {
        CompositionLocalProvider(LocalDSBareImage provides true) {
            DSImage(picture.source, accessibilityLabel = null, ratio = DSImageRatio.free, state = picture.state)
        }
    }
}

/** The bars over the picture. While they are not [shown] a touch goes through them, and nothing in them can have the focus. */
@Composable
private fun BoxScope.Bars(
    shown: () -> Boolean,
    onFocus: (Boolean) -> Unit,
    content: @Composable BoxScope.(Modifier) -> Unit,
) {
    val isShown = shown()
    val opacity by animateFloatAsState(if (isShown) 1f else 0f, DSTheme.motion.quickSpec(), label = "bars")
    content(
        Modifier
            // Hidden ones lie under the pictures, which then get the touches.
            .zIndex(if (isShown) 1f else -1f)
            .fillMaxWidth()
            .graphicsLayer { alpha = opacity.coerceIn(0f, 1f) }
            .onFocusChanged { onFocus(it.hasFocus) }
            .focusProperties { onEnter = { if (!shown()) cancelFocusChange() } }
            .focusGroup()
            .then(if (isShown) Modifier else Modifier.clearAndSetSemantics {})
            // Taps on a bar are not taps on the picture.
            .outsideTap {},
    )
}

@Composable
private fun ViewerFoot(
    caption: String,
    spoken: Boolean,
    number: Int,
    count: Int,
    modifier: Modifier,
) {
    val space = DSTheme.space
    val type = DSTheme.type.caption
    val inline = LocalInlineOverlay.current != null
    Column(
        modifier
            .then(if (inline) Modifier else Modifier.windowInsetsPadding(WindowInsets.navigationBars))
            .padding(horizontal = space.screen, vertical = space.md),
        Arrangement.spacedBy(space.sm),
        Alignment.CenterHorizontally,
    ) {
        if (caption.isNotEmpty()) {
            DSLabel(
                text = caption,
                type = type,
                modifier =
                    Modifier
                        .heightIn(max = type.lineHeight() * CAPTION_LINES)
                        .verticalScroll(rememberScrollStop())
                        .then(if (spoken) Modifier else Modifier.clearAndSetSemantics {}),
                align = TextAlign.Center,
            )
        }
        if (count < 2) return@Column
        // The picture itself says its position.
        Box(Modifier.clearAndSetSemantics {}) {
            if (DSTheme.component("imageViewer").option("position") == "indicator") {
                DSPageIndicator(count, number)
            } else {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    DSLabel("$number / $count", DSTheme.type.labelSmall.tabular())
                }
            }
        }
    }
}

/** For a pointer that hovers. A finger swipes, and a keyboard has its arrow keys. */
@Composable
private fun BoxScope.TurnButtons(
    page: Int,
    count: Int,
    labels: DSImageViewerLabels,
    modifier: Modifier,
    turn: (Int) -> Unit,
) {
    val side = modifier.padding(horizontal = DSTheme.space.md)
    if (page > 0) DSIconButton(DSGlyph.chevronLeft, labels.previous, { turn(page - 1) }, side.align(Alignment.CenterStart))
    if (page < count - 1) DSIconButton(DSGlyph.chevronRight, labels.next, { turn(page + 1) }, side.align(Alignment.CenterEnd))
}

/** How far a picture is zoomed, and how far its middle is from the middle of the screen, in pixels. */
internal data class ViewerView(
    val zoom: Float = 1f,
    val x: Float = 0f,
    val y: Float = 0f,
) {
    val isZoomed: Boolean get() = zoom > 1f

    /** Zoomed to [to] about the point [at], seen from the middle of a screen as large as [room]. That point stays where it is. */
    fun zoomed(
        to: Float,
        at: Offset,
        room: Size,
        picture: Size = room,
    ): ViewerView {
        val next = to.coerceIn(1f, MOST)
        val by = next / zoom
        return ViewerView(next, at.x - (at.x - x) * by, at.y - (at.y - y) * by).inside(room, picture)
    }

    /** Moved by these parts of the screen. */
    fun moved(
        room: Size,
        picture: Size,
        x: Float,
        y: Float,
    ): ViewerView = copy(x = this.x + room.width * x, y = this.y + room.height * y).inside(room, picture)

    /** The [picture], in its unzoomed size, stops with its edge at the edge of the [room], and in the middle where it is smaller. */
    fun inside(
        room: Size,
        picture: Size,
    ): ViewerView {
        val across = ((picture.width * zoom - room.width) / 2).coerceAtLeast(0f)
        val down = ((picture.height * zoom - room.height) / 2).coerceAtLeast(0f)
        // Plus zero, or a whole picture could stand at minus zero and count as moved.
        return copy(x = x.coerceIn(-across, across) + 0f, y = y.coerceIn(-down, down) + 0f)
    }

    fun towards(
        goal: ViewerView,
        part: Float,
    ): ViewerView {
        val share = part.coerceIn(0f, 1f)
        if (share == 1f) return goal
        return ViewerView(zoom + (goal.zoom - zoom) * share, x + (goal.x - x) * share, y + (goal.y - y) * share)
    }
}

private class ViewerZoom(
    first: Float,
) {
    var view by mutableStateOf(ViewerView(first))
    var room by mutableStateOf(Size.Zero)

    /** The current picture's own size, or unspecified while it has none. */
    var source by mutableStateOf(Size.Unspecified)

    /** The size of the whole picture on the screen, before any zoom. */
    val picture: Size get() = fitted(source, room)
}

/** How large a picture of [source] size is when it is shown whole in [room]. One without a size fills it. */
internal fun fitted(
    source: Size,
    room: Size,
): Size {
    if (source.isUnspecified || source.isEmpty() || !source.width.isFinite() || !source.height.isFinite()) return room
    return source * minOf(room.width / source.width, room.height / source.height)
}

/** What touches on a picture do. Points are seen from the middle of the screen. */
private class ViewerTouches(
    val pull: (Float) -> Unit,
    val letGo: (Float) -> Unit,
    val tap: () -> Unit,
    val twice: (Offset) -> Unit,
)

/**
 * Two fingers zoom, one drags a zoomed picture or pulls a whole one down, a tap and a double tap. A sideways drag of a whole
 * picture is left to the pages.
 */
private suspend fun PointerInputScope.viewerTouches(
    zoom: ViewerZoom,
    touches: () -> ViewerTouches,
) {
    fun Offset.fromMiddle() = this - Offset(size.width / 2f, size.height / 2f)
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        when (val end = followFingers(zoom, down.position, touches)) {
            null -> Unit
            else -> {
                val second =
                    try {
                        withTimeout(DOUBLE_TAP) { awaitFirstDown(requireUnconsumed = false) }
                    } catch (_: PointerEventTimeoutCancellationException) {
                        null
                    }
                if (second == null) {
                    touches().tap()
                } else if (followFingers(zoom, second.position, touches) != null) {
                    touches().twice(end.fromMiddle())
                }
            }
        }
    }
}

/** Follows the fingers until the last one leaves. Returns where it was a tap, or null when it was anything else. */
private suspend fun AwaitPointerEventScope.followFingers(
    zoom: ViewerZoom,
    start: Offset,
    touches: () -> ViewerTouches,
): Offset? {
    val middle = Offset(size.width / 2f, size.height / 2f)
    var moved = false
    var pages = false
    var pull = 0f
    var pulling = false
    while (true) {
        val event = awaitPointerEvent()
        val pressed = event.changes.filter { it.pressed }
        if (pressed.isEmpty()) break
        val from = pressed.first().position - start
        if (pressed.size > 1) {
            moved = true
            if (!pages) {
                val pan = event.calculatePan()
                val at = event.calculateCentroid() - middle
                val view = zoom.view.copy(x = zoom.view.x + pan.x, y = zoom.view.y + pan.y)
                zoom.view = view.zoomed(view.zoom * event.calculateZoom(), at, zoom.room, zoom.picture)
                event.changes.forEach { it.consume() }
            }
            continue
        }
        if (!moved && from.getDistance() > viewConfiguration.touchSlop) {
            moved = true
            if (!zoom.view.isZoomed) {
                pulling = from.y > abs(from.x)
                pages = !pulling
            }
        }
        if (!moved || pages) continue
        if (zoom.view.isZoomed) {
            val pan = event.calculatePan()
            zoom.view = zoom.view.copy(x = zoom.view.x + pan.x, y = zoom.view.y + pan.y).inside(zoom.room, zoom.picture)
        } else if (pulling) {
            pull = from.y.coerceAtLeast(0f)
            touches().pull(pull)
        }
        event.changes.forEach { it.consume() }
    }
    if (pull > 0f) touches().letGo(pull)
    return start.takeIf { !moved }
}

/** Whether a mouse is over the viewer. */
private suspend fun PointerInputScope.watchHover(change: (Boolean) -> Unit) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val mouse = event.changes.firstOrNull()?.type == PointerType.Mouse
            when (event.type) {
                PointerEventType.Enter, PointerEventType.Move -> change(mouse)
                PointerEventType.Exit -> change(false)
                PointerEventType.Press -> if (!mouse) change(false)
            }
        }
    }
}

/** What a key does in the viewer. */
internal sealed interface ViewerKey {
    data class Turn(
        val by: Int,
    ) : ViewerKey

    /** Moves a zoomed picture by these parts of the screen. */
    data class Move(
        val x: Float,
        val y: Float,
    ) : ViewerKey

    data object First : ViewerKey

    data object Last : ViewerKey

    data object In : ViewerKey

    data object Out : ViewerKey
}

private fun viewerKey(
    event: KeyEvent,
    rtl: Boolean,
    zoomed: Boolean,
): ViewerKey? =
    when (event.key) {
        Key.DirectionRight -> if (zoomed) ViewerKey.Move(-KEY_MOVE, 0f) else ViewerKey.Turn(if (rtl) -1 else 1)
        Key.DirectionLeft -> if (zoomed) ViewerKey.Move(KEY_MOVE, 0f) else ViewerKey.Turn(if (rtl) 1 else -1)
        Key.DirectionUp -> if (zoomed) ViewerKey.Move(0f, KEY_MOVE) else null
        Key.DirectionDown -> if (zoomed) ViewerKey.Move(0f, -KEY_MOVE) else null
        Key.MoveHome -> ViewerKey.First
        Key.MoveEnd -> ViewerKey.Last
        else ->
            when (event.utf16CodePoint.toChar()) {
                '+', '=' -> ViewerKey.In
                '-', '0' -> ViewerKey.Out
                else -> null
            }
    }

@Composable
private fun rememberTouchExploration(): Boolean {
    val context = LocalContext.current
    return remember(context) { context.getSystemService(AccessibilityManager::class.java)?.isTouchExplorationEnabled == true }
}

private const val MOST = 4f
private const val TWICE = 2.5f

/** How much more `+` zooms a picture that is zoomed already. */
private const val KEY_STEP = 1.5f

/** An arrow key moves a zoomed picture by this part of the screen. */
private const val KEY_MOVE = 0.25f

/** Pulled down by more than this part of the screen, the viewer closes. */
private const val CLOSE_PART = 0.25f
private const val BAR_OPACITY = 0.72f
private const val CAPTION_LINES = 5

/** Milliseconds in which a second tap makes a double tap. */
private const val DOUBLE_TAP = 300L

private val pressing = setOf(Key.Enter, Key.NumPadEnter, Key.Spacebar, Key.DirectionCenter)
