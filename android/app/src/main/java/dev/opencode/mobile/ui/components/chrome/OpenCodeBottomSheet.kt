package dev.opencode.mobile.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.view.RoundedCorner
import android.view.View
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imeAnimationSource
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.tappableElement
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCompositionContext
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.dialog
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.core.view.ViewCompat
import dev.opencode.mobile.R
import dev.opencode.mobile.platform.ProvideExternalUriHandler
import dev.opencode.mobile.platform.ProvideGuardedClipboard
import dev.opencode.mobile.theme.OpenCodeTheme
import dev.opencode.mobile.theme.openCodeColor
import dev.opencode.mobile.ui.icons.OpenCodeIcons
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val BottomSheetInset = 8.dp
private val BottomSheetDisplayCornerRadiusFallback = 55.dp
private val BottomSheetMinCornerRadius = 16.dp
private val BottomSheetCornerRadiusTop = 24.dp

@Suppress("ktlint:standard:property-naming")
private const val BottomSheetEnterDurationMillis = 320

@Suppress("ktlint:standard:property-naming")
private const val BottomSheetExitDurationMillis = 280

/** Enter curve, shared with iOS: decelerate onto the resting position. */
private val BottomSheetEnterEasing = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)

/** Exit curve, shared with iOS: accelerate off the bottom edge. */
private val BottomSheetExitEasing = CubicBezierEasing(0.4f, 0f, 1f, 1f)

@Suppress("ktlint:standard:property-naming")
private const val BottomSheetScrimAlpha = 0.32f

private val BottomSheetHeaderHorizontalPadding = OpenCodeLayout.SheetContentHorizontalInset
private val BottomSheetHeaderTopPadding = 12.dp
private val BottomSheetHeaderBottomPadding = 8.dp
private val BottomSheetContentBottomPadding = 20.dp
private val BottomSheetFooterTopPadding = 8.dp
private val BottomSheetFooterHorizontalPadding = OpenCodeLayout.SheetContentHorizontalInset
private val BottomSheetEntryMinHeight = 48.dp
private val BottomSheetEntryHorizontalPadding = OpenCodeLayout.SheetContentHorizontalInset
private val BottomSheetEntryVerticalPadding = 12.dp
private val BottomSheetEntryDecoratorSize = 24.dp
private val BottomSheetEntryIconSize = 20.dp
private val BottomSheetEntryActionSize = 36.dp
private val BottomSheetEntryHighlightInset = 8.dp
private val BottomSheetEntryIllustrationWidth = 72.dp
private val BottomSheetEntryIllustrationHeight = 44.dp
private val BottomSheetEntryIllustrationCornerRadius = 8.dp
private val BottomSheetEntryIllustrationTopPadding = 4.dp

@Suppress("ktlint:standard:property-naming")
private const val BottomSheetEntryMaxLines = 2

@Suppress("ktlint:standard:property-naming")
private const val BottomSheetScrollableHeightFraction = 0.50f

/** Tallest FitContent sheet that still wraps its content, shared with iOS. */
internal val BottomSheetCompactMaxHeight = 420.dp
private val BottomSheetEstimatedHeaderHeight =
    BottomSheetHeaderTopPadding + BottomSheetHeaderBottomPadding + 40.dp

internal enum class BottomSheetLayoutMode {
    Measuring,
    Compact,
    Scrollable,
}

/** Resting height of an [OpenCodeBottomSheet]. */
enum class OpenCodeBottomSheetHeight {
    /**
     * Compact while the header, pinned slots, and body fit; otherwise it rests at the scrollable
     * half height and expands to full height like [Half]. A compact sheet follows its content up
     * and down, animating rather than jumping, and only drags down. Once a sheet reaches half
     * height it stays on the half and full stops until it switches height.
     */
    FitContent,

    /**
     * Rests at the scrollable half height from the first frame, whatever has loaded, and drags
     * (by its header, or by its body: up before the body scrolls, down once it is at the top) to
     * full height (the window less the top inset and the top gap), back to half, or closed.
     */
    Half,

    /**
     * Like [FitContent], but wraps all content up to the tallest sheet the window allows (the
     * window less the top inset and the top gap, the same top limit an expanded sheet uses).
     * Only content taller than that scrolls, and the sheet then rests at that maximum, not at
     * half height. Either way it has one stop and only drags down. For short choice lists that
     * must show every option at once.
     */
    FitAllContent,
}

/** How an [OpenCodeBottomSheet] treats the software keyboard. */
enum class OpenCodeBottomSheetKeyboard {
    /** Clears focus and hides the keyboard when the sheet appears or switches to this policy. */
    Dismiss,

    /** Leaves the keyboard up; the sheet keeps its resting height and rides above it. */
    Keep,

    /**
     * Leaves the keyboard up; while it is visible the sheet fills the space between the top
     * system inset and the keyboard, never shrinking below its resting height. Header and pinned
     * slots stay fixed; the body scrolls in the rest.
     */
    Expand,
}

/** Leading or trailing decoration of an [OpenCodeBottomSheetEntry]. Decorative: the entry title is its label. */
sealed class BottomSheetEntryDecorator {
    data object None : BottomSheetEntryDecorator()

    data class Icon(
        val imageVector: ImageVector,
    ) : BottomSheetEntryDecorator()

    /** 72x44 skeleton illustration thumbnail, for pickers whose options are easier seen than read. */
    data class Illustration(
        val topic: OpenCodeSkeletonIllustrationTopic,
    ) : BottomSheetEntryDecorator()
}

/**
 * A control at the end of an [OpenCodeBottomSheetEntry], with its own tap apart from the row's.
 * Variant-first: each kind has its own glyph and states.
 */
sealed class OpenCodeBottomSheetEntryAction {
    abstract val contentDescription: String
    abstract val onClick: () -> Unit

    /** A star that marks a favorite: a weak outline when [starred] is false, filled in the interactive color when true. */
    data class Favorite(
        val starred: Boolean,
        override val contentDescription: String,
        override val onClick: () -> Unit,
    ) : OpenCodeBottomSheetEntryAction()

    /**
     * A short text button in the row, such as Remove or Add in an edit mode. [title] is shown;
     * [contentDescription] names what it acts on ("Remove GPT-5.5 from favorites").
     */
    data class Text(
        val title: String,
        val tone: OpenCodeBottomSheetEntryActionTone,
        override val contentDescription: String,
        override val onClick: () -> Unit,
    ) : OpenCodeBottomSheetEntryAction()
}

/** Tone of an [OpenCodeBottomSheetEntryAction.Text]. */
enum class OpenCodeBottomSheetEntryActionTone {
    /** Adds or confirms: interactive text on a quiet fill. */
    Interactive,

    /** Takes something away (not a delete): error text on a quiet fill. */
    Destructive,
}

/** How an [OpenCodeBottomSheetEntry] shows that it is the current choice. */
enum class OpenCodeBottomSheetEntrySelection {
    /** A check in the end slot; the default for pickers. */
    Check,

    /**
     * A soft interactive tint behind the whole rounded row and no check, for rows whose end slot
     * holds their own controls (a model with a favorite star) or that sit among richer rows.
     */
    Highlight,
}

data class OpenCodeBottomSheetHeaderAction(
    val imageVector: ImageVector,
    val contentDescription: String,
    val onClick: () -> Unit,
)

/**
 * Text action at the trailing end of an [OpenCodeBottomSheet] header (for example Edit / Done).
 * It joins Close in one [OpenCodeButtonGroup]; [active] marks the mode it toggles as on (Done
 * while editing). Disabled, it stays visible.
 */
data class OpenCodeBottomSheetHeaderTextAction(
    val title: String,
    val onClick: () -> Unit,
    val enabled: Boolean = true,
    val active: Boolean = false,
    val testTag: String? = null,
) {
    /** Its segment state in the header's Edit | Close group. Disabled wins over active. */
    val buttonGroupState: OpenCodeButtonGroupItemState
        get() =
            when {
                !enabled -> OpenCodeButtonGroupItemState.Disabled
                active -> OpenCodeButtonGroupItemState.Active
                else -> OpenCodeButtonGroupItemState.Normal
            }
}

/**
 * Modal bottom sheet with a header, an optional [pinnedTop] slot under it, a scrolling body
 * ([content]), and an optional [pinnedBottom] footer.
 *
 * The sheet is controlled: it shows while [visible] is true. A dismiss gesture (scrim, Close,
 * back, Escape, a drag let go low or flicked down) calls [onDismissRequest] at once, and the
 * sheet plays its exit motion when the caller sets [visible] to false. A caller can open another
 * sheet or navigate straight from [onDismissRequest]. Keep the sheet in composition and drive
 * [visible]; removing it skips the exit motion. While it exits, the sheet keeps showing the last
 * content it had while visible.
 *
 * [height] sets the resting height and [keyboard] the software keyboard policy; the two are
 * independent. A scrollable sheet has two stops, half and full height, as iOS's medium and large
 * detents: it opens at half and drags between them by its header or its body (up, the sheet
 * grows before the body scrolls; down at the body's top, it shrinks). On release it settles on
 * the nearer stop or the one a flick points at, or closes when let go below 60 % of half height
 * or flicked down from half ([openCodeBottomSheetSettleTarget]). TalkBack gets Expand and
 * Collapse actions on the title.
 *
 * [pinnedBottom] is never scrolled and stays above the keyboard and the navigation bar. The
 * sheet gives it its top spacing, horizontal inset, and bottom clearance, so callers do not pad
 * it. Pass null (the default) for no footer. Free-form body and [pinnedTop] content takes the
 * standard inset from [openCodeBottomSheetContentInset]; entries and list rows carry their own.
 *
 * [scrollTargetKey] scrolls the body so the row marked with the same key through
 * [openCodeBottomSheetScrollTarget] sits centered once the sheet is scrollable.
 *
 * While [followsBottom], a new pane (a new [scrollTargetKey]) with no marked row opens at its
 * bottom, and the body keeps its bottom in view as it grows while the reader is parked there.
 * Scrolling away stops following; scrolling back to the bottom resumes it. Turning it off
 * leaves the body where it is.
 */
@Composable
fun OpenCodeBottomSheet(
    visible: Boolean,
    title: String,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    headerLeadingAction: OpenCodeBottomSheetHeaderAction? = null,
    headerTrailingAction: OpenCodeBottomSheetHeaderTextAction? = null,
    height: OpenCodeBottomSheetHeight = OpenCodeBottomSheetHeight.FitContent,
    keyboard: OpenCodeBottomSheetKeyboard = OpenCodeBottomSheetKeyboard.Dismiss,
    scrollTargetKey: Any? = null,
    followsBottom: Boolean = false,
    pinnedTop: @Composable ColumnScope.() -> Unit = {},
    pinnedBottom: (@Composable ColumnScope.() -> Unit)? = null,
    /** Replaces the header's [title] text (a live status, say); [title] stays the pane title. */
    titleContent: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    var shouldRender by remember { mutableStateOf(visible) }
    var sheetVisible by remember { mutableStateOf(false) }
    // Counts presentations, so the body takes its first stops afresh each time.
    var presentation by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val detentScope = rememberCoroutineScope()
    val detents = remember { BottomSheetDetents(detentScope) }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val currentOnDismissRequest by rememberUpdatedState(onDismissRequest)

    // The last slots seen while visible, so the exit motion does not show a body that already
    // reacted to the caller clearing its state (a null target, an empty list).
    val shown = remember { BottomSheetShownSlots() }
    if (visible || !shown.isSet) {
        shown.update(
            title,
            headerLeadingAction,
            headerTrailingAction,
            height,
            keyboard,
            scrollTargetKey,
            followsBottom,
            pinnedTop,
            pinnedBottom,
            content,
            titleContent,
        )
    }

    // A sheet opened from a keyboard-focused control hands focus back to it when it closes.
    val inputFocusRegistry = LocalOpenCodeInputFocusRegistry.current
    val returnFocus = remember { arrayOfNulls<FocusRequester>(1) }
    LaunchedEffect(visible, keyboard) {
        if (visible && keyboard == OpenCodeBottomSheetKeyboard.Dismiss) {
            val opener = inputFocusRegistry?.focusedControl
            val park = inputFocusRegistry?.parkFocus
            if (opener != null && park != null) {
                returnFocus[0] = opener
                // A plain clear would let Android move keyboard focus to the first control.
                park()
            } else {
                focusManager.clearFocus(force = true)
            }
            keyboardController?.hide()
        }
    }

    LaunchedEffect(visible) {
        if (visible) {
            detents.reset()
            presentation += 1
            shouldRender = true
            sheetVisible = true
        } else if (shouldRender) {
            sheetVisible = false
            delay(BottomSheetExitDurationMillis.toLong())
            detents.reset()
            shouldRender = false
        }
    }

    // Card and scrim start hidden here, before the overlay exists, so opening animates. The
    // overlay is first composed with sheetVisible already true, and an AnimatedVisibility or
    // animated value first composed at its target skips the animation. The card state is fresh
    // for each render because the overlay can leave before its exit finishes; reopening mid-exit
    // keeps the same state and turns around.
    val cardVisibility = remember(shouldRender) { MutableTransitionState(false) }
    cardVisibility.targetState = sheetVisible
    val scrimAlpha by animateFloatAsState(
        targetValue = if (sheetVisible) BottomSheetScrimAlpha else 0f,
        animationSpec =
            if (sheetVisible) {
                tween(BottomSheetEnterDurationMillis, easing = BottomSheetEnterEasing)
            } else {
                tween(BottomSheetExitDurationMillis, easing = BottomSheetExitEasing)
            },
        label = "BottomSheetScrimAlpha",
    )

    // The sheet is an overlay in the activity window, so window-level key handling must be told it is up.
    OpenCodeModalSurfaceEffect(shown = visible || shouldRender)

    if (!shouldRender) return

    // Only a visible sheet asks to close; one that is already exiting ignores further gestures.
    val requestDismiss: () -> Unit = {
        if (sheetVisible) currentOnDismissRequest()
    }

    SideEffect {
        detents.enabled = sheetVisible
        detents.onDismiss = requestDismiss
        detents.flickVelocity = with(density) { BottomSheetFlickVelocityDp.dp.toPx() }
    }
    val dragState = rememberDraggableState { delta -> detents.drag(delta) }

    val displayCornerRadius = rememberBottomSheetCornerRadius()
    val threeButtonNav = usesThreeButtonNavigation()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val sheetBottomInset =
        if (threeButtonNav) {
            navBottom + BottomSheetInset
        } else {
            BottomSheetInset
        }
    val imeInsets = WindowInsets.ime
    val shownKeyboard = shown.keyboard

    // Hardware Escape closes the sheet like back. The sheet takes key focus so Escape reaches
    // it, except when it keeps the keyboard: then a field (in the sheet or behind it) holds focus.
    val keyFocus = remember { FocusRequester() }
    LaunchedEffect(sheetVisible, shownKeyboard) {
        if (sheetVisible && shownKeyboard == OpenCodeBottomSheetKeyboard.Dismiss) {
            runCatching { keyFocus.requestFocus() }
        }
    }

    BackHandler(enabled = sheetVisible, onBack = requestDismiss)
    val sheetFocus = remember { BottomSheetKeyFocus() }
    BottomSheetWindowOverlay(
        paneTitle = shown.title,
        trapFocus = shownKeyboard == OpenCodeBottomSheetKeyboard.Dismiss,
        onRemoved = {
            val opener = returnFocus[0]
            returnFocus[0] = null
            // Not while another sheet has taken over (one sheet opening the next).
            if (opener != null && inputFocusRegistry?.hasModalSurface != true) {
                runCatching { opener.requestFocus() }
            }
        },
    ) {
        val overlayFocusManager = LocalFocusManager.current
        val overlayView = LocalView.current
        BoxWithConstraints(
            modifier =
                Modifier
                    .fillMaxSize()
                    .consumeWindowInsets(WindowInsets.systemBars.union(WindowInsets.displayCutout))
                    .semantics { dialog() }
                    .onPreviewKeyEvent { event ->
                        if (event.key == Key.Tab) {
                            return@onPreviewKeyEvent sheetFocus.moveWithinSheet(event, overlayFocusManager, overlayView)
                        }
                        if (event.key != Key.Escape) return@onPreviewKeyEvent false
                        if (event.type == KeyEventType.KeyUp) requestDismiss()
                        true
                    },
        ) {
            // The scrim sits behind the sheet as a sibling, so taps on the sheet never reach it.
            // It is hidden from accessibility: Close, back, and escape dismiss for assistive input.
            Box(
                modifier =
                    Modifier
                        .matchParentSize()
                        .background(MaterialTheme.colorScheme.scrim.copy(alpha = scrimAlpha))
                        .clearAndSetSemantics {}
                        .pointerInput(Unit) { detectTapGestures { requestDismiss() } },
            )
            val usesFloatingCard = maxWidth >= OpenCodeLayout.CompactMaxWidth
            val sheetCornerRadius =
                if (usesFloatingCard) {
                    BottomSheetCornerRadiusTop
                } else {
                    displayCornerRadius
                }
            AnimatedVisibility(
                visibleState = cardVisibility,
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .then(
                            when (shownKeyboard) {
                                // Lift by the raw keyboard height so the sheet rests one inset above it.
                                OpenCodeBottomSheetKeyboard.Expand ->
                                    Modifier.bottomSheetKeyboardLift {
                                        openCodeBottomSheetKeyboardLift(
                                            imeHeight = imeInsets.getBottom(this).toDp(),
                                            navigationBarHeight = navBottom,
                                            threeButtonNavigation = threeButtonNav,
                                        )
                                    }
                                OpenCodeBottomSheetKeyboard.Keep -> Modifier.imePadding()
                                OpenCodeBottomSheetKeyboard.Dismiss -> Modifier
                            },
                        ),
                enter =
                    slideInVertically(
                        animationSpec = tween(BottomSheetEnterDurationMillis, easing = BottomSheetEnterEasing),
                        initialOffsetY = { it },
                    ) + fadeIn(animationSpec = tween(BottomSheetEnterDurationMillis, easing = BottomSheetEnterEasing)),
                exit =
                    slideOutVertically(
                        animationSpec = tween(BottomSheetExitDurationMillis, easing = BottomSheetExitEasing),
                        targetOffsetY = { it },
                    ) + fadeOut(animationSpec = tween(BottomSheetExitDurationMillis, easing = BottomSheetExitEasing)),
            ) {
                Surface(
                    modifier =
                        Modifier
                            .widthIn(max = if (usesFloatingCard) OpenCodeLayout.SheetMaxWidth else Dp.Unspecified)
                            .fillMaxWidth()
                            .padding(start = BottomSheetInset, end = BottomSheetInset, bottom = sheetBottomInset)
                            .then(modifier)
                            // Below its lowest stop the sheet slides down rather than shrinking.
                            .offset { IntOffset(x = 0, y = detents.offset.roundToInt()) }
                            .onFocusChanged {
                                sheetFocus.surfaceFocused = it.isFocused
                                sheetFocus.contentHasFocus = it.hasFocus
                            }.focusRequester(keyFocus)
                            .focusTarget(),
                    shape =
                        RoundedCornerShape(
                            topStart = BottomSheetCornerRadiusTop,
                            topEnd = BottomSheetCornerRadiusTop,
                            bottomEnd = sheetCornerRadius,
                            bottomStart = sheetCornerRadius,
                        ),
                    color = openCodeColor("surface-base"),
                    contentColor = openCodeColor("text-strong"),
                    // In dark themes the sheet and the dimmed screen are nearly the same colour.
                    border = BorderStroke(1.dp, openCodeColor("border-weak-base")),
                ) {
                    BottomSheetContent(
                        title = shown.title,
                        titleContent = shown.titleContent,
                        headerLeadingAction = shown.headerLeadingAction,
                        headerTrailingAction = shown.headerTrailingAction,
                        height = shown.height,
                        keyboard = shownKeyboard,
                        scrollTargetKey = shown.scrollTargetKey,
                        followsBottom = shown.followsBottom,
                        threeButtonNavigation = threeButtonNav,
                        windowHeight = maxHeight,
                        sheetBottomInset = sheetBottomInset,
                        onDismissRequest = requestDismiss,
                        detents = detents,
                        presentation = presentation,
                        // A release past the close threshold asks to close; the exit starts
                        // from where the drag left the sheet.
                        headerDragModifier =
                            Modifier.draggable(
                                orientation = Orientation.Vertical,
                                state = dragState,
                                enabled = sheetVisible,
                                onDragStopped = { velocity -> detents.settle(velocity) },
                            ),
                        pinnedTop = shown.pinnedTop,
                        pinnedBottom = shown.pinnedBottom,
                        content = shown.content,
                    )
                }
            }
        }
    }
}

/** Slots of an [OpenCodeBottomSheet] as last seen while it was visible. */
private class BottomSheetShownSlots {
    var isSet = false
        private set
    var title: String = ""
        private set
    var headerLeadingAction: OpenCodeBottomSheetHeaderAction? = null
        private set
    var headerTrailingAction: OpenCodeBottomSheetHeaderTextAction? = null
        private set
    var height: OpenCodeBottomSheetHeight = OpenCodeBottomSheetHeight.FitContent
        private set
    var keyboard: OpenCodeBottomSheetKeyboard = OpenCodeBottomSheetKeyboard.Dismiss
        private set
    var scrollTargetKey: Any? = null
        private set
    var followsBottom: Boolean = false
        private set
    var pinnedTop: @Composable ColumnScope.() -> Unit = {}
        private set
    var pinnedBottom: (@Composable ColumnScope.() -> Unit)? = null
        private set
    var content: @Composable ColumnScope.() -> Unit = {}
        private set
    var titleContent: (@Composable () -> Unit)? = null
        private set

    fun update(
        title: String,
        headerLeadingAction: OpenCodeBottomSheetHeaderAction?,
        headerTrailingAction: OpenCodeBottomSheetHeaderTextAction?,
        height: OpenCodeBottomSheetHeight,
        keyboard: OpenCodeBottomSheetKeyboard,
        scrollTargetKey: Any?,
        followsBottom: Boolean,
        pinnedTop: @Composable ColumnScope.() -> Unit,
        pinnedBottom: (@Composable ColumnScope.() -> Unit)?,
        content: @Composable ColumnScope.() -> Unit,
        titleContent: (@Composable () -> Unit)? = null,
    ) {
        isSet = true
        this.titleContent = titleContent
        this.title = title
        this.headerLeadingAction = headerLeadingAction
        this.headerTrailingAction = headerTrailingAction
        this.height = height
        this.keyboard = keyboard
        this.scrollTargetKey = scrollTargetKey
        this.followsBottom = followsBottom
        this.pinnedTop = pinnedTop
        this.pinnedBottom = pinnedBottom
        this.content = content
    }
}

/**
 * Standard horizontal inset for free-form sheet content (text, fields, filters) in the body or
 * [OpenCodeBottomSheet]'s pinned top, matching the header, entries, and footer. Entries and list
 * rows lay out their own inset and do not take it.
 */
fun Modifier.openCodeBottomSheetContentInset(): Modifier = padding(horizontal = OpenCodeLayout.SheetContentHorizontalInset)

/**
 * Marks this row as the one [OpenCodeBottomSheet]'s `scrollTargetKey` scrolls to. The sheet
 * centers it once when the body becomes scrollable, and again when the key changes.
 */
fun Modifier.openCodeBottomSheetScrollTarget(key: Any): Modifier =
    composed {
        val registry = LocalBottomSheetScrollTargets.current
        if (registry == null) {
            this
        } else {
            onGloballyPositioned { coordinates -> registry.onTargetPositioned(key, coordinates) }
        }
    }

private val LocalBottomSheetScrollTargets = compositionLocalOf<BottomSheetScrollTargets?> { null }

/**
 * Height of a scrollable [OpenCodeBottomSheet]'s body viewport, for body content that scrolls
 * itself (a very long text) and so fills exactly that height instead of growing the body. Null
 * outside a sheet and while the sheet wraps its content. Stable only for
 * [OpenCodeBottomSheetHeight.Half], whose height does not follow the content.
 */
val LocalOpenCodeBottomSheetBodyHeight = compositionLocalOf<Dp?> { null }

/**
 * Scrolls a sheet body so the row for [targetKey] is centered, once per key, and keeps a
 * following body at its bottom ([BottomSheetFollow]).
 */
private class BottomSheetScrollTargets(
    private val scrollState: ScrollState,
    private val scope: CoroutineScope,
) {
    val follow = BottomSheetFollow()
    private var paneSeen = false
    var targetKey: Any? = null
        private set
    var followsBottom: Boolean = false
    var scrollable: Boolean = false
    var bodyCoordinates: LayoutCoordinates? = null
    var viewportHeightPx: Int = 0
    private var scrolledKey: Any? = null

    /** Each new key is a new pane, which starts following again at its bottom. */
    fun updateTargetKey(key: Any?) {
        if (paneSeen && key == targetKey) return
        paneSeen = true
        targetKey = key
        follow.paneChanged(follows = followsBottom, hasTarget = false)
    }

    fun onTargetPositioned(
        key: Any,
        coordinates: LayoutCoordinates,
    ) {
        val body = bodyCoordinates ?: return
        if (key != targetKey || key == scrolledKey || !scrollable) return
        if (!body.isAttached || !coordinates.isAttached || viewportHeightPx <= 0) return
        val top = body.localPositionOf(coordinates, Offset.Zero).y
        val target = openCodeBottomSheetCenteredScroll(top, coordinates.size.height.toFloat(), viewportHeightPx.toFloat())
        scrolledKey = key
        follow.targetScrolled()
        scope.launch { scrollState.scrollTo(target.roundToInt().coerceIn(0, scrollState.maxValue)) }
    }
}

/** Scroll offset that centers a row starting at [rowTop] with [rowHeight] in [viewportHeight]. */
internal fun openCodeBottomSheetCenteredScroll(
    rowTop: Float,
    rowHeight: Float,
    viewportHeight: Float,
): Float = (rowTop + rowHeight / 2f - viewportHeight / 2f).coerceAtLeast(0f)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BottomSheetContent(
    title: String,
    titleContent: (@Composable () -> Unit)?,
    headerLeadingAction: OpenCodeBottomSheetHeaderAction?,
    headerTrailingAction: OpenCodeBottomSheetHeaderTextAction?,
    height: OpenCodeBottomSheetHeight,
    keyboard: OpenCodeBottomSheetKeyboard,
    scrollTargetKey: Any?,
    followsBottom: Boolean,
    threeButtonNavigation: Boolean,
    windowHeight: Dp,
    sheetBottomInset: Dp,
    onDismissRequest: () -> Unit,
    detents: BottomSheetDetents,
    presentation: Int,
    headerDragModifier: Modifier,
    pinnedTop: @Composable ColumnScope.() -> Unit,
    pinnedBottom: (@Composable ColumnScope.() -> Unit)?,
    content: @Composable ColumnScope.() -> Unit,
) {
    val density = LocalDensity.current
    val fitsAllContent = height == OpenCodeBottomSheetHeight.FitAllContent
    val windowTopInset =
        WindowInsets.systemBars
            .union(WindowInsets.displayCutout)
            .asPaddingValues()
            .calculateTopPadding()
    val fitAllMaxHeight = openCodeBottomSheetFitAllMaxHeight(windowHeight, windowTopInset, sheetBottomInset)
    // Column height (inside its bottom padding) once scrollable, and the compact limit it must pass.
    val maxSheetHeight =
        if (fitsAllContent) fitAllMaxHeight - BottomSheetContentBottomPadding else openCodeBottomSheetHalfHeight(windowHeight)
    val compactMaxHeight = if (fitsAllContent) fitAllMaxHeight else BottomSheetCompactMaxHeight
    var contentHeight by remember { mutableStateOf(0.dp) }
    var bodyViewportHeight by remember { mutableStateOf(0.dp) }
    var headerHeight by remember { mutableStateOf(0.dp) }
    var pinnedTopHeight by remember { mutableStateOf(0.dp) }
    var measuredPinnedBottomHeight by remember { mutableStateOf(0.dp) }
    val pinnedBottomHeight = if (pinnedBottom == null) 0.dp else measuredPinnedBottomHeight
    var committedToScrollable by remember { mutableStateOf(height == OpenCodeBottomSheetHeight.Half) }
    var previousHeight by remember { mutableStateOf(height) }
    val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()
    val scrollTargets = remember(scrollState) { BottomSheetScrollTargets(scrollState, scope) }

    if (height != previousHeight) {
        previousHeight = height
        // Half locks immediately so the first frame does not expand unconstrained under
        // Compact; FitContent measures again from the live body height.
        committedToScrollable = height == OpenCodeBottomSheetHeight.Half
    }

    val layoutMode =
        remember(height, committedToScrollable, contentHeight, headerHeight, pinnedTopHeight, pinnedBottomHeight, compactMaxHeight) {
            openCodeBottomSheetLayoutMode(
                height = height,
                committedToScrollable = committedToScrollable,
                headerHeight = headerHeight,
                pinnedTopHeight = pinnedTopHeight,
                contentHeight = contentHeight,
                pinnedBottomHeight = pinnedBottomHeight,
                compactMaxHeight = compactMaxHeight,
            )
        }

    LaunchedEffect(layoutMode) {
        if (layoutMode == BottomSheetLayoutMode.Scrollable) {
            committedToScrollable = true
        }
    }

    scrollTargets.followsBottom = followsBottom
    scrollTargets.updateTargetKey(scrollTargetKey)
    scrollTargets.scrollable = layoutMode == BottomSheetLayoutMode.Scrollable
    val parkedThresholdPx = with(density) { BottomSheetParkedThreshold.toPx() }
    val currentFollowsBottom by rememberUpdatedState(followsBottom)

    // A grown body follows its bottom while parked there; any move re-decides whether it is.
    LaunchedEffect(scrollTargets) {
        var lastValue = -1
        var lastMax = -1
        snapshotFlow { scrollState.value to scrollState.maxValue }.collect { (value, max) ->
            val grew = max != lastMax
            val moved = value != lastValue
            lastValue = value
            lastMax = max
            val action = if (grew) scrollTargets.follow.contentChanged(currentFollowsBottom) else BottomSheetFollowAction.None
            when {
                action == BottomSheetFollowAction.Bottom && value < max -> scrollState.scrollTo(max)
                action == BottomSheetFollowAction.None && moved ->
                    scrollTargets.follow.offsetChanged((max - value).toFloat(), parkedThresholdPx)
                // A target scroll is on its way; its move re-decides parking.
                else -> Unit
            }
        }
    }

    val resolvedHeaderHeight = openCodeBottomSheetResolvedHeaderHeight(headerHeight)
    val scrollBodyMaxHeight =
        (maxSheetHeight - resolvedHeaderHeight - pinnedTopHeight - BottomSheetContentBottomPadding)
            .coerceAtLeast(BottomSheetEntryMinHeight)

    val navigationBarsPaddingModifier = if (threeButtonNavigation) Modifier else Modifier.navigationBarsPadding()

    // A measuring sheet has no stops yet, so it does not expand until it settles. A compact
    // sheet's one stop is its content; a scrollable one rests at half and expands to full.
    val stops =
        openCodeBottomSheetStops(
            height = height,
            layoutMode = layoutMode,
            fittedHeight = openCodeBottomSheetMeasuredHeight(headerHeight, pinnedTopHeight, contentHeight, pinnedBottomHeight),
            halfHeight = openCodeBottomSheetHalfHeight(windowHeight),
            fullHeight = fitAllMaxHeight - BottomSheetContentBottomPadding,
        )
    val lowStopPx = stops?.let { with(density) { it.low.toPx() } }
    val highStopPx = stops?.let { with(density) { it.high.toPx() } }
    SideEffect {
        if (lowStopPx != null && highStopPx != null) detents.setStops(lowStopPx, highStopPx, presentation)
    }
    val expandsWithKeyboard = keyboard == OpenCodeBottomSheetKeyboard.Expand && stops != null
    val imeInsets = WindowInsets.ime
    val imeSourceInsets = WindowInsets.imeAnimationSource
    val imeTargetInsets = WindowInsets.imeAnimationTarget
    val topInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout)

    // Insets are read only from layout, so keyboard frames relayout the sheet without
    // recomposing its content, and nothing measured here feeds back into the insets.
    val keyboardSheetHeight: Density.() -> Dp = {
        val imeBottom = imeInsets.getBottom(this)
        val settledImeBottom =
            maxOf(imeBottom, imeSourceInsets.getBottom(this), imeTargetInsets.getBottom(this))
        // The detent height is read here, in layout, so a drag relayouts without recomposing.
        val restingHeight = if (detents.hasStops) detents.layoutHeight.toDp() else stops?.low ?: maxSheetHeight
        openCodeBottomSheetKeyboardHeight(
            restingHeight = restingHeight,
            availableHeight =
                windowHeight - topInsets.getTop(this).toDp() - BottomSheetKeyboardChromeHeight,
            imeHeight = imeBottom.toDp(),
            settledImeHeight = settledImeBottom.toDp(),
            keyboard = keyboard,
        )
    }

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(bottom = BottomSheetContentBottomPadding)
                .then(
                    when (layoutMode) {
                        BottomSheetLayoutMode.Measuring -> Modifier.heightIn(max = maxSheetHeight)
                        // The detent height, so the sheet only changes height by animating or
                        // under a drag, never by jumping to what its body measured.
                        BottomSheetLayoutMode.Compact,
                        BottomSheetLayoutMode.Scrollable,
                        -> Modifier.bottomSheetFixedHeight(keyboardSheetHeight)
                    },
                ),
    ) {
        BottomSheetHeader(
            title = title,
            titleContent = titleContent,
            leadingAction = headerLeadingAction,
            trailingAction = headerTrailingAction,
            onDismissRequest = onDismissRequest,
            detentActions = rememberBottomSheetDetentActions(detents),
            modifier =
                headerDragModifier.onSizeChanged {
                    headerHeight = with(density) { it.height.toDp() }
                },
        )

        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .onSizeChanged {
                        pinnedTopHeight = with(density) { it.height.toDp() }
                    },
        ) {
            pinnedTop()
        }

        val bodyHeightModifier =
            if (pinnedBottom != null) {
                // The footer sits under the body: a fixed-height sheet gives the body the
                // rest of its height, and a sizing sheet lets it shrink to keep the footer.
                Modifier.weight(
                    1f,
                    fill = layoutMode == BottomSheetLayoutMode.Scrollable || expandsWithKeyboard,
                )
            } else {
                when (layoutMode) {
                    BottomSheetLayoutMode.Compact -> Modifier.weight(1f, fill = false)
                    BottomSheetLayoutMode.Measuring ->
                        Modifier.heightIn(max = scrollBodyMaxHeight).then(navigationBarsPaddingModifier)
                    // The body takes the rest of the detent height, less the same clearance
                    // under it as before.
                    BottomSheetLayoutMode.Scrollable ->
                        Modifier
                            .weight(1f)
                            .padding(bottom = BottomSheetContentBottomPadding)
                            .then(navigationBarsPaddingModifier)
                }
            }

        // The body is composed once in every mode. It always sits in a scroll container, which
        // measures it at its natural height, so that height picks the layout mode directly.
        CompositionLocalProvider(
            LocalBottomSheetScrollTargets provides scrollTargets,
            LocalOpenCodeBottomSheetBodyHeight provides
                bodyViewportHeight.takeIf { layoutMode == BottomSheetLayoutMode.Scrollable && it > 0.dp },
        ) {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .then(bodyHeightModifier)
                        .onSizeChanged {
                            scrollTargets.viewportHeightPx = it.height
                            bodyViewportHeight = with(density) { it.height.toDp() }
                        }
                        // Drags on the body move the sheet first (grow) or last (shrink).
                        .nestedScroll(detents.nestedScroll)
                        .verticalScroll(scrollState, enabled = layoutMode != BottomSheetLayoutMode.Measuring),
            ) {
                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .onGloballyPositioned { scrollTargets.bodyCoordinates = it }
                            .onSizeChanged { size ->
                                val measured = with(density) { size.height.toDp() }
                                if (contentHeight != measured) {
                                    contentHeight = measured
                                }
                            },
                ) {
                    content()
                }
            }
        }

        if (pinnedBottom != null) {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .onSizeChanged {
                            measuredPinnedBottomHeight = with(density) { it.height.toDp() }
                        }.padding(
                            start = BottomSheetFooterHorizontalPadding,
                            end = BottomSheetFooterHorizontalPadding,
                            top = BottomSheetFooterTopPadding,
                        ).then(navigationBarsPaddingModifier),
            ) {
                pinnedBottom()
            }
        }
    }
}

@Composable
private fun BottomSheetHeader(
    title: String,
    titleContent: (@Composable () -> Unit)?,
    leadingAction: OpenCodeBottomSheetHeaderAction?,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    trailingAction: OpenCodeBottomSheetHeaderTextAction? = null,
    /** Expand or Collapse for TalkBack, on the title. */
    detentActions: List<CustomAccessibilityAction> = emptyList(),
) {
    val titleSemantics =
        Modifier.semantics {
            heading()
            if (detentActions.isNotEmpty()) customActions = detentActions
        }
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(
                    start = BottomSheetHeaderHorizontalPadding,
                    end = BottomSheetHeaderHorizontalPadding,
                    top = BottomSheetHeaderTopPadding,
                    bottom = BottomSheetHeaderBottomPadding,
                ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        leadingAction?.let { action ->
            OpenCodeButton(
                variant = OpenCodeButtonVariant.IconCircle(action.imageVector, action.contentDescription),
                contrast = OpenCodeButtonContrast.Low,
                onClick = action.onClick,
            )
        }
        if (titleContent != null) {
            Box(modifier = Modifier.weight(1f).then(titleSemantics)) { titleContent() }
        } else {
            Text(
                text = title,
                modifier = Modifier.weight(1f).then(titleSemantics),
                style = MaterialTheme.typography.titleMedium,
                color = openCodeColor("text-strong"),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        val closeLabel = stringResource(R.string.bottom_sheet_close)
        if (trailingAction != null) {
            OpenCodeButtonGroup(
                items =
                    listOf(
                        OpenCodeButtonGroupItem.Text(
                            title = trailingAction.title,
                            onClick = trailingAction.onClick,
                            state = trailingAction.buttonGroupState,
                            testTag = trailingAction.testTag,
                        ),
                        OpenCodeButtonGroupItem.Icon(
                            imageVector = OpenCodeIcons.Close,
                            contentDescription = closeLabel,
                            onClick = onDismissRequest,
                        ),
                    ),
            )
        } else {
            OpenCodeButton(
                variant = OpenCodeButtonVariant.IconCircle(OpenCodeIcons.Close, closeLabel),
                contrast = OpenCodeButtonContrast.Low,
                onClick = onDismissRequest,
            )
        }
    }
}

/** Expand (at the lower stop) or Collapse (at the higher one) for a sheet with two stops. */
@Composable
private fun rememberBottomSheetDetentActions(detents: BottomSheetDetents): List<CustomAccessibilityAction> {
    val expandable by remember(detents) { derivedStateOf { detents.expandable } }
    if (!expandable) return emptyList()
    val label =
        stringResource(if (detents.restsHigh) R.string.bottom_sheet_collapse else R.string.bottom_sheet_expand)
    val restsHigh = detents.restsHigh
    return remember(label, restsHigh, detents) {
        listOf(
            CustomAccessibilityAction(label) {
                if (restsHigh) detents.collapse() else detents.expand()
                true
            },
        )
    }
}

/** Scrollable half height: half the window, less the gap above the sheet. */
internal fun openCodeBottomSheetHalfHeight(windowHeight: Dp): Dp = windowHeight * BottomSheetScrollableHeightFraction - BottomSheetInset

/**
 * Tallest [OpenCodeBottomSheetHeight.FitAllContent] sheet, its column plus bottom padding: the
 * window less the top system inset, the top gap, and the sheet's bottom inset. Never shorter
 * than a half-height sheet, so a cramped window still scrolls at half height.
 */
internal fun openCodeBottomSheetFitAllMaxHeight(
    windowHeight: Dp,
    topInset: Dp,
    bottomInset: Dp,
): Dp =
    (windowHeight - topInset - BottomSheetInset - bottomInset)
        .coerceAtLeast(openCodeBottomSheetHalfHeight(windowHeight) + BottomSheetContentBottomPadding)

/** The measured header height, or an estimate before the header has laid out. */
internal fun openCodeBottomSheetResolvedHeaderHeight(headerHeight: Dp): Dp =
    if (headerHeight > 0.dp) headerHeight else BottomSheetEstimatedHeaderHeight

/** Natural sheet column height: header, pinned top, body, and footer (with its spacing). */
internal fun openCodeBottomSheetMeasuredHeight(
    headerHeight: Dp,
    pinnedTopHeight: Dp,
    contentHeight: Dp,
    pinnedBottomHeight: Dp,
): Dp = openCodeBottomSheetResolvedHeaderHeight(headerHeight) + pinnedTopHeight + contentHeight + pinnedBottomHeight

/**
 * Layout for a sheet of [height]. [OpenCodeBottomSheetHeight.Half] and a fitting sheet that
 * already turned scrollable are scrollable; otherwise a fitting sheet stays compact while the
 * measured column and bottom padding fit [compactMaxHeight]: [BottomSheetCompactMaxHeight] for
 * FitContent, [openCodeBottomSheetFitAllMaxHeight] for FitAllContent.
 */
internal fun openCodeBottomSheetLayoutMode(
    height: OpenCodeBottomSheetHeight,
    committedToScrollable: Boolean,
    headerHeight: Dp,
    pinnedTopHeight: Dp,
    contentHeight: Dp,
    pinnedBottomHeight: Dp,
    compactMaxHeight: Dp = BottomSheetCompactMaxHeight,
): BottomSheetLayoutMode {
    if (height == OpenCodeBottomSheetHeight.Half || committedToScrollable) return BottomSheetLayoutMode.Scrollable
    if (contentHeight == 0.dp) return BottomSheetLayoutMode.Measuring
    val total =
        openCodeBottomSheetMeasuredHeight(headerHeight, pinnedTopHeight, contentHeight, pinnedBottomHeight) +
            BottomSheetContentBottomPadding
    return if (total > compactMaxHeight) BottomSheetLayoutMode.Scrollable else BottomSheetLayoutMode.Compact
}

/**
 * Sheet column height for [keyboard] at [restingHeight] (the detent height). [availableHeight] is
 * the column space above the window bottom once the top inset, the top gap, the gap above the
 * keyboard, and the sheet's bottom padding are removed. With the keyboard up, a Keep sheet stays
 * at its resting height unless that no longer fits above the keyboard (an expanded sheet), and
 * an Expand sheet follows the keyboard's progress from [restingHeight] to the space left above
 * the settled keyboard: it grows from half height and shrinks from full height.
 */
internal fun openCodeBottomSheetKeyboardHeight(
    restingHeight: Dp,
    availableHeight: Dp,
    imeHeight: Dp,
    settledImeHeight: Dp,
    keyboard: OpenCodeBottomSheetKeyboard,
): Dp {
    if (keyboard == OpenCodeBottomSheetKeyboard.Dismiss) return restingHeight
    if (imeHeight <= 0.dp || settledImeHeight <= 0.dp) return restingHeight
    if (keyboard == OpenCodeBottomSheetKeyboard.Keep) {
        return minOf(restingHeight, (availableHeight - imeHeight).coerceAtLeast(BottomSheetEntryMinHeight))
    }
    val progress = (imeHeight / settledImeHeight).coerceIn(0f, 1f)
    val expandedHeight = (availableHeight - settledImeHeight).coerceAtLeast(BottomSheetEntryMinHeight)
    return restingHeight + (expandedHeight - restingHeight) * progress
}

/**
 * Bottom lift for an expanding sheet so it rests [BottomSheetInset] above the keyboard. The sheet
 * already pads by the navigation bar under three-button navigation; the keyboard inset includes it.
 */
internal fun openCodeBottomSheetKeyboardLift(
    imeHeight: Dp,
    navigationBarHeight: Dp,
    threeButtonNavigation: Boolean,
): Dp = (imeHeight - if (threeButtonNavigation) navigationBarHeight else 0.dp).coerceAtLeast(0.dp)

// Top gap, gap above the keyboard, and the sheet's own bottom padding.
private val BottomSheetKeyboardChromeHeight =
    BottomSheetInset + BottomSheetInset + BottomSheetContentBottomPadding

private fun Modifier.bottomSheetKeyboardLift(lift: Density.() -> Dp): Modifier =
    layout { measurable, constraints ->
        val liftPx = lift().roundToPx().coerceAtLeast(0)
        val placeable = measurable.measure(constraints.offset(vertical = -liftPx))
        layout(placeable.width, constraints.constrainHeight(placeable.height + liftPx)) {
            placeable.place(0, 0)
        }
    }

private fun Modifier.bottomSheetFixedHeight(height: Density.() -> Dp): Modifier =
    layout { measurable, constraints ->
        val heightPx = constraints.constrainHeight(height().roundToPx().coerceAtLeast(0))
        val placeable = measurable.measure(constraints.copy(minHeight = heightPx, maxHeight = heightPx))
        layout(placeable.width, placeable.height) { placeable.place(0, 0) }
    }

/**
 * Three-button navigation reserves a tappable bar at the bottom; gesture navigation leaves only
 * a gesture area there, so its tappable inset is zero.
 */
@Composable
private fun usesThreeButtonNavigation(): Boolean {
    val density = LocalDensity.current
    return WindowInsets.tappableElement.getBottom(density) > 0
}

@Composable
private fun rememberBottomSheetCornerRadius(): Dp {
    val view = LocalView.current
    val density = LocalDensity.current
    val displayRadius =
        remember(view) { deviceBottomCornerRadiusPx(view.context) }?.let { px ->
            with(density) { px.toDp() }
        } ?: BottomSheetDisplayCornerRadiusFallback
    return (displayRadius - BottomSheetInset).coerceAtLeast(BottomSheetMinCornerRadius)
}

private fun deviceBottomCornerRadiusPx(context: Context): Int? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
    val activity = context.findActivity()
    val insets =
        activity?.windowManager?.currentWindowMetrics?.windowInsets
            ?: activity?.window?.decorView?.rootWindowInsets
            ?: return null
    val leading = insets.getRoundedCorner(RoundedCorner.POSITION_BOTTOM_LEFT)?.radius
    val trailing = insets.getRoundedCorner(RoundedCorner.POSITION_BOTTOM_RIGHT)?.radius
    return listOfNotNull(leading, trailing).maxOrNull()?.takeIf { it > 0 }
}

private tailrec fun Context.findActivity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }

/**
 * Keyboard focus of a sheet's own surface. The surface takes focus when the sheet opens so Esc
 * reaches it, but it is not a Tab stop: Tab and Shift+Tab step past it to the next control, and
 * wrap around inside the sheet.
 */
private class BottomSheetKeyFocus {
    var surfaceFocused = false
    var contentHasFocus = false

    /**
     * Tab / Shift+Tab inside the sheet. Past the last (or first) control Compose hands focus to
     * the overlay view; [composeView] then takes it back in the same direction, which lands on
     * the first (or last) control. The surface itself is skipped.
     */
    fun moveWithinSheet(
        event: androidx.compose.ui.input.key.KeyEvent,
        focusManager: FocusManager,
        composeView: View,
    ): Boolean {
        if (event.isCtrlPressed || event.isAltPressed || event.isMetaPressed) return false
        if (event.type == KeyEventType.KeyDown) {
            val forward = !event.isShiftPressed
            val direction = if (forward) FocusDirection.Next else FocusDirection.Previous
            focusManager.moveFocus(direction)
            if (!contentHasFocus) composeView.requestFocus(if (forward) View.FOCUS_FORWARD else View.FOCUS_BACKWARD)
            if (surfaceFocused) focusManager.moveFocus(direction)
        }
        return true
    }
}

/** Window-level surface so a sheet or full-screen cover is not clipped to a split pane. */
@Composable
internal fun BottomSheetWindowOverlay(
    paneTitle: String,
    /**
     * Keeps Tab and Shift+Tab inside the overlay: while it is the newest overlay in the window,
     * the content behind cannot take focus, so Compose wraps around within the overlay instead
     * of leaving it (see [WindowOverlayStack]).
     */
    trapFocus: Boolean = false,
    /** Runs once the overlay has left the window (posted, so focus can move again). */
    onRemoved: () -> Unit = {},
    content: @Composable () -> Unit,
) {
    val view = LocalView.current
    val activity = remember(view) { view.context.findActivity() }
    val parentComposition = rememberCompositionContext()
    val currentContent = rememberUpdatedState(content)
    val currentOnRemoved = rememberUpdatedState(onRemoved)
    val currentTrapFocus = rememberUpdatedState(trapFocus)
    val overlayHolder = remember { arrayOfNulls<View>(1) }

    if (activity == null) {
        Box(modifier = Modifier.fillMaxSize()) { content() }
        return
    }

    DisposableEffect(activity, parentComposition) {
        val overlay =
            ComposeView(activity).apply {
                setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
                setParentCompositionContext(parentComposition)
                // A child ComposeView re-provides the platform clipboard and link handler; guard
                // them again (#1223, #1229).
                setContent { ProvideGuardedClipboard { ProvideExternalUriHandler { currentContent.value() } } }
                elevation = 8f
                // Focusable, so a keyboard focus search leaving the sheet content ends here (the
                // sheet then pulls focus back in; see BottomSheetKeyFocus). No grey default
                // highlight when it briefly holds focus.
                isFocusable = true
                isFocusableInTouchMode = true
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) defaultFocusHighlightEnabled = false
                fitsSystemWindows = false
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
                // setAccessibilityPaneTitle is API 28. ViewCompat keeps the
                // announcement on 28+ and skips the missing method on 24–27.
                ViewCompat.setAccessibilityPaneTitle(this, paneTitle)
            }
        ViewCompat.setOnApplyWindowInsetsListener(overlay) { view, insets ->
            view.setPadding(0, 0, 0, 0)
            insets
        }
        val root = activity.window.decorView as ViewGroup
        root.addView(
            overlay,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )
        // The window's overlay stack hides everything else from accessibility and, while this
        // overlay traps focus, keeps focus search out of it. Shared by every overlay in the
        // window, so a sheet opening while another is still exiting cannot strand the app blocked.
        val stack = decorOverlayStack(root)
        stack.push(overlay, trapFocus = currentTrapFocus.value)
        overlay.requestFocus()
        overlayHolder[0] = overlay
        onDispose {
            overlayHolder[0] = null
            stack.remove(overlay)
            releaseDecorOverlayStackIfEmpty(root)
            // Removing the focused overlay makes Android hand focus to the first
            // focusable view; Compose forwards it to the first text field (the
            // Session Chat composer) and opens the keyboard. Block that handoff.
            val descendantFocusability = root.descendantFocusability
            root.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
            try {
                root.removeView(overlay)
            } finally {
                root.descendantFocusability = descendantFocusability
            }
            root.post { currentOnRemoved.value() }
        }
    }

    // A sheet that switches keyboard policy while shown only changes its own entry; the first
    // composition already pushed the overlay with the current policy.
    SideEffect {
        val overlay = overlayHolder[0] ?: return@SideEffect
        decorOverlayStack(activity.window.decorView as ViewGroup).setTrapFocus(overlay, trapFocus)
    }
}

/**
 * Tappable row in a bottom sheet. [selected] marks the current choice in a picker: it shows a
 * check in the end slot (replacing [endDecorator]) and exposes the selected state to
 * accessibility. Titles wrap to two lines at large font scales. [tag] adds a small
 * [OpenCodeTag] right after the title (for example "Recommended" or "Current"). [isNew] adds an
 * accent "New" tag after the title and [tag], for a feature added in the current app version.
 */
@Composable
fun OpenCodeBottomSheetEntry(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    destructive: Boolean = false,
    selected: Boolean = false,
    startDecorator: BottomSheetEntryDecorator = BottomSheetEntryDecorator.None,
    endDecorator: BottomSheetEntryDecorator = BottomSheetEntryDecorator.None,
    /** Optional second line that explains the entry, for pickers whose options need a description. */
    subtitle: String? = null,
    tag: String? = null,
    isNew: Boolean = false,
    /** More small tags after [tag], such as "Free" and "Latest" on a model. */
    tags: List<String> = emptyList(),
    /** A control before the end decorator with its own tap, such as a favorite star. */
    trailingAction: OpenCodeBottomSheetEntryAction? = null,
    /** How [selected] shows. Accessibility reports the selected state either way. */
    selection: OpenCodeBottomSheetEntrySelection = OpenCodeBottomSheetEntrySelection.Check,
) {
    val allTags = listOfNotNull(tag?.takeIf { it.isNotBlank() }) + tags.filter { it.isNotBlank() }
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (enabled && isPressed) 0.97f else 1f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMedium),
        label = "bottomSheetEntryPressScale",
    )
    val contentColor =
        when {
            !enabled -> openCodeColor("text-weaker")
            destructive -> openCodeColor("error")
            else -> openCodeColor("text-strong")
        }
    val iconColor =
        when {
            !enabled -> openCodeColor("text-weaker")
            destructive -> openCodeColor("error")
            else -> openCodeColor("icon-strong-base")
        }
    val entryShape = RoundedCornerShape(10.dp)
    val highlightStyle = selection == OpenCodeBottomSheetEntrySelection.Highlight
    val highlighted = selected && highlightStyle
    val resolvedEndDecorator =
        if (selected && selection == OpenCodeBottomSheetEntrySelection.Check) BottomSheetEntryDecorator.Icon(OpenCodeIcons.Check) else endDecorator

    Row(
        modifier =
            modifier
                .fillMaxWidth()
                // Highlight rows sit inset so the tint reads as a rounded row inside the sheet;
                // their content padding shrinks by as much, keeping text aligned with other rows.
                .then(if (highlightStyle) Modifier.padding(horizontal = BottomSheetEntryHighlightInset) else Modifier)
                .scale(pressScale)
                .clip(entryShape)
                .background(
                    when {
                        enabled && isPressed -> openCodeColor("surface-raised-base").copy(alpha = 0.88f)
                        highlighted -> openCodeColor("surface-interactive-weak")
                        else -> Color.Transparent
                    },
                ).defaultMinSize(minHeight = BottomSheetEntryMinHeight)
                .openCodeFocusRing(entryShape, enabled)
                .clickable(
                    interactionSource = interactionSource,
                    indication = ripple(bounded = true),
                    enabled = enabled,
                    role = Role.Button,
                    onClick = onClick,
                ).semantics { this.selected = selected }
                .padding(
                    horizontal =
                        if (highlightStyle) {
                            BottomSheetEntryHorizontalPadding - BottomSheetEntryHighlightInset
                        } else {
                            BottomSheetEntryHorizontalPadding
                        },
                    vertical = BottomSheetEntryVerticalPadding,
                ).then(if (enabled) Modifier else Modifier.alpha(0.7f)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BottomSheetEntryDecoration(decorator = startDecorator, tint = iconColor)
        if (subtitle.isNullOrEmpty()) {
            BottomSheetEntryTitle(
                title = title,
                tags = allTags,
                isNew = isNew,
                color = contentColor,
                modifier = Modifier.weight(1f),
            )
        } else {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                BottomSheetEntryTitle(title = title, tags = allTags, isNew = isNew, color = contentColor)
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (enabled) openCodeColor("text-base") else openCodeColor("text-weaker"),
                    maxLines = BottomSheetEntryMaxLines,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailingAction != null) BottomSheetEntryActionButton(action = trailingAction, enabled = enabled)
        BottomSheetEntryDecoration(decorator = resolvedEndDecorator, tint = iconColor)
    }
}

@Composable
private fun BottomSheetEntryActionButton(
    action: OpenCodeBottomSheetEntryAction,
    enabled: Boolean,
) {
    when (action) {
        is OpenCodeBottomSheetEntryAction.Favorite -> {
            val shape = RoundedCornerShape(50)
            Box(
                modifier =
                    Modifier
                        .size(BottomSheetEntryActionSize)
                        .clip(shape)
                        .openCodeFocusRing(shape, enabled)
                        .clickable(
                            enabled = enabled,
                            role = Role.Checkbox,
                            onClick = action.onClick,
                        ).semantics {
                            contentDescription = action.contentDescription
                            this.selected = action.starred
                        },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (action.starred) FilledStar else OpenCodeIcons.Star,
                    contentDescription = null,
                    modifier = Modifier.size(BottomSheetEntryIconSize),
                    tint = if (action.starred) openCodeColor("text-interactive-base") else openCodeColor("icon-weak-base"),
                )
            }
        }
        is OpenCodeBottomSheetEntryAction.Text -> {
            val shape = RoundedCornerShape(50)
            val color =
                when (action.tone) {
                    OpenCodeBottomSheetEntryActionTone.Interactive -> openCodeColor("text-interactive-base")
                    OpenCodeBottomSheetEntryActionTone.Destructive -> openCodeColor("error")
                }
            Box(
                modifier =
                    Modifier
                        .minimumInteractiveComponentSize()
                        .clip(shape)
                        .background(openCodeColor("surface-raised-base"))
                        .openCodeFocusRing(shape, enabled)
                        .clickable(enabled = enabled, role = Role.Button, onClick = action.onClick)
                        // Read as one button named for what it acts on, not the bare title.
                        .clearAndSetSemantics { contentDescription = action.contentDescription }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = action.title,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (enabled) color else openCodeColor("text-weaker"),
                    maxLines = 1,
                )
            }
        }
    }
}

/** The Lucide star filled, for a starred favorite; the outline is [OpenCodeIcons.Star]. */
private val FilledStar: ImageVector by lazy {
    ImageVector
        .Builder(
            name = "StarFilled",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            addPath(
                pathData =
                    PathParser()
                        .parsePathString(
                            "M11.525 2.295a.53.53 0 0 1 .95 0l2.31 4.679a2.123 2.123 0 0 0 1.595 1.16l5.166.756a.53.53 0 0 1 " +
                                ".294.904l-3.736 3.638a2.123 2.123 0 0 0-.611 1.878l.882 5.14a.53.53 0 0 1-.771.56l-4.618-2.428" +
                                "a2.122 2.122 0 0 0-1.973 0L6.396 21.01a.53.53 0 0 1-.77-.56l.881-5.139a2.122 2.122 0 0 0-.611-1.879" +
                                "L2.16 9.795a.53.53 0 0 1 .294-.906l5.165-.755a2.122 2.122 0 0 0 1.597-1.16z",
                        ).toNodes(),
                fill = SolidColor(Color.Black),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.5f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }.build()
}

/** Entry title, with optional small tags and a "New" tag right after it on the same line. */
@Composable
private fun BottomSheetEntryTitle(
    title: String,
    tags: List<String>,
    isNew: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
) {
    if (tags.isEmpty() && !isNew) {
        Text(
            text = title,
            modifier = modifier,
            style = MaterialTheme.typography.bodyLarge,
            color = color,
            maxLines = BottomSheetEntryMaxLines,
            overflow = TextOverflow.Ellipsis,
        )
        return
    }
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = title,
            modifier = Modifier.weight(1f, fill = false),
            style = MaterialTheme.typography.bodyLarge,
            color = color,
            maxLines = BottomSheetEntryMaxLines,
            overflow = TextOverflow.Ellipsis,
        )
        tags.forEach { OpenCodeTag(title = it, size = OpenCodeTagSize.Small) }
        if (isNew) {
            OpenCodeTag(
                title = stringResource(R.string.common_new),
                size = OpenCodeTagSize.Small,
                tone = OpenCodeTagTone.Accent,
            )
        }
    }
}

@Composable
private fun BottomSheetEntryDecoration(
    decorator: BottomSheetEntryDecorator,
    tint: Color,
) {
    when (decorator) {
        BottomSheetEntryDecorator.None -> Unit
        is BottomSheetEntryDecorator.Icon ->
            Box(modifier = Modifier.size(BottomSheetEntryDecoratorSize), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = decorator.imageVector,
                    contentDescription = null,
                    modifier = Modifier.size(BottomSheetEntryIconSize),
                    tint = tint,
                )
            }
        is BottomSheetEntryDecorator.Illustration -> {
            val shape = RoundedCornerShape(BottomSheetEntryIllustrationCornerRadius)
            OpenCodeSkeletonIllustration(
                topic = decorator.topic,
                modifier =
                    Modifier
                        .size(BottomSheetEntryIllustrationWidth, BottomSheetEntryIllustrationHeight)
                        .clip(shape)
                        .background(openCodeColor("surface-raised-base"))
                        .border(1.dp, openCodeColor("border-weak-base"), shape)
                        .padding(top = BottomSheetEntryIllustrationTopPadding),
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun OpenCodeBottomSheetScrollablePreview() {
    OpenCodeTheme(darkTheme = false) {
        OpenCodeBottomSheet(visible = true, title = "Model", onDismissRequest = {}) {
            repeat(24) { index ->
                OpenCodeBottomSheetEntry(
                    title = "Model ${index + 1} · Provider",
                    selected = index == 2,
                    onClick = {},
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun OpenCodeBottomSheetPinnedBottomPreview() {
    OpenCodeTheme(darkTheme = false) {
        OpenCodeBottomSheet(
            visible = true,
            title = "Add project",
            onDismissRequest = {},
            height = OpenCodeBottomSheetHeight.Half,
            pinnedBottom = {
                OpenCodeButton(variant = OpenCodeButtonVariant.FullWidthText("Add project"), onClick = {})
            },
        ) {
            repeat(12) { index ->
                OpenCodeBottomSheetEntry(title = "Folder ${index + 1}", onClick = {})
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun OpenCodeBottomSheetIllustrationEntryPreview() {
    OpenCodeTheme(darkTheme = true) {
        OpenCodeBottomSheet(visible = true, title = "New: choose your timeline", onDismissRequest = {}) {
            OpenCodeBottomSheetEntry(
                title = "Activity Card",
                subtitle = "Running steps on one live card that folds into a summary",
                tag = "Recommended",
                selected = true,
                startDecorator = BottomSheetEntryDecorator.Illustration(OpenCodeSkeletonIllustrationTopic.TimelineActivityCard),
                onClick = {},
            )
            OpenCodeBottomSheetEntry(
                title = "Standard",
                subtitle = "Tool cards and groups between the agent's messages",
                tag = "Current",
                startDecorator = BottomSheetEntryDecorator.Illustration(OpenCodeSkeletonIllustrationTopic.TimelineStandard),
                onClick = {},
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun OpenCodeBottomSheetLightPreview() {
    OpenCodeTheme(darkTheme = false) {
        OpenCodeBottomSheet(visible = true, title = "Session actions", onDismissRequest = {}) {
            OpenCodeBottomSheetEntry(
                title = "New session",
                startDecorator = BottomSheetEntryDecorator.Icon(OpenCodeIcons.Add),
                onClick = {},
            )
            OpenCodeBottomSheetEntry(
                title = "Open project",
                startDecorator = BottomSheetEntryDecorator.Icon(OpenCodeIcons.Folder),
                endDecorator = BottomSheetEntryDecorator.Icon(OpenCodeIcons.ChevronRight),
                onClick = {},
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun OpenCodeBottomSheetDarkPreview() {
    OpenCodeTheme(darkTheme = true) {
        OpenCodeBottomSheet(visible = true, title = "Session actions", onDismissRequest = {}) {
            OpenCodeBottomSheetEntry(title = "Rename session", onClick = {})
            OpenCodeBottomSheetEntry(
                title = "Fork session",
                endDecorator = BottomSheetEntryDecorator.Icon(OpenCodeIcons.ChevronRight),
                onClick = {},
            )
            OpenCodeBottomSheetEntry(
                title = "Delete session",
                destructive = true,
                startDecorator = BottomSheetEntryDecorator.Icon(OpenCodeIcons.Close),
                onClick = {},
            )
        }
    }
}
