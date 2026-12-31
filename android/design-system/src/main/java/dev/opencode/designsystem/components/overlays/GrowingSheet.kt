package dev.opencode.designsystem.components.overlays

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.view.RoundedCorner
import androidx.compose.animation.core.snap
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imeAnimationSource
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.onConsumedWindowInsetsChanged
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.tappableElement
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSFillMaterial
import dev.opencode.designsystem.draw.LocalDSScrollRoom
import dev.opencode.designsystem.draw.asGround
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.materialFill
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.drop

/** Where a sheet stands in the window. */
private class SheetPlace(
    val window: Dp,
    /** What the system has at the top. */
    val top: Dp,
    /** From the sides of the window to the panel's. */
    val inset: Dp,
    /** From the window's bottom to the panel's. */
    val bottom: Dp,
    /** Of the system's bar, the part that lies on the panel below all it holds. */
    val inside: Dp,
    /** What a sheet has half of. */
    val room: Dp,
    /** How much of a keyboard lies under the panel without it going up, for one that keeps it and one that expands. */
    val overKeep: Dp,
    val overExpand: Dp,
)

/** What a sheet is made of besides its steps, as the style says or as usual. */
internal class SheetSizes(
    val cardWidth: Dp,
    val wideInset: Dp,
    val compactMost: Dp,
    val halfPlus: Dp,
    val topGap: Dp,
    val bodyTop: Dp,
    val bodyBottom: Dp,
    val bodyFoot: Dp,
    val footTop: Dp,
    val under: Dp,
    val footLeast: Dp,
)

@Composable
private fun DSComponentStyle.sheetSizes(hasHead: Boolean): SheetSizes {
    val space = DSTheme.space
    val touch = DSTheme.size.touch
    val bodyBottom = sizeBetween("bodyBottom") ?: space.lg
    return SheetSizes(
        cardWidth = sizeBetween("cardWidth") ?: touch * CARD_TOUCHES,
        wideInset = sizeBetween("wideInset") ?: space.xl,
        compactMost = sizeBetween("compactMost") ?: touch * COMPACT_TOUCHES,
        halfPlus = sizeBetween("halfPlus") ?: 0.dp,
        topGap = sizeBetween("topGap") ?: space.xl,
        bodyTop = sizeBetween("bodyTop") ?: if (hasHead) space.xs else space.sm,
        bodyBottom = bodyBottom,
        bodyFoot = sizeBetween("bodyFoot") ?: bodyBottom,
        footTop = sizeBetween("footTop") ?: space.sm,
        under = sizeBetween("under") ?: space.xl,
        footLeast = sizeBetween("footLeast") ?: space.lg,
    )
}

/** Whether the style has anything that only the panel with stops draws. */
internal fun DSComponentStyle.asksForStops(): Boolean =
    option("letGo") == "near" ||
        option("travel") == "slideFade" ||
        option("foot") == "window" ||
        option("footRadius") == "display" ||
        option("wide") == "card" ||
        listOf("topGap", "bodyTop", "bodyBottom", "bodyFoot", "footTop", "under", "cardWidth").any { sizeBetween(it) != null }

/**
 * A sheet with stops, [clear] of the edges of the window or on them. A bar that it stands [above] is that many pixels high. [inWindow], in
 * that of the page, the view round it has its name.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BoxScope.GrowingSheet(
    sheet: Sheet,
    open: Boolean,
    onDismiss: () -> Unit,
    clear: Boolean,
    above: () -> Int?,
    motion: OverlayMotion,
    inWindow: Boolean,
) {
    val style = DSTheme.component("bottomSheet", sheet.look)
    val hasHead = style.hasHead(sheet.title, sheet.hasButtons || sheet.titleContent != null)
    val sizes = style.sheetSizes(hasHead)
    val inline = LocalInlineOverlay.current
    val pull = rememberSheetPull(style, open, onDismiss)
    val dismiss by rememberUpdatedState(onDismiss)
    val stroke = style.stroke("stroke")
    val fill = style.materialFill("material", dsFill(style.option("fill"), stroke = stroke).asGround())
    val fades = style.option("travel") == "slideFade"
    val held = if (inline?.dragging == true) DSTheme.size.controlLg else 0.dp
    // What something round the overlays has taken of the system's insets, such as a phone in a wide window.
    var gone by remember { mutableStateOf(WindowInsets(0)) }
    val system = if (inline == null) WindowInsets.systemBars.union(WindowInsets.displayCutout) else WindowInsets(0)
    BoxWithConstraints(Modifier.matchParentSize().onConsumedWindowInsetsChanged { gone = it }.consumeWindowInsets(system)) {
        val isWide = clear && style.option("wide") == "card" && maxWidth >= WIDE
        val place = style.sheetPlace(sizes, maxHeight, clear, isWide, above(), gone)
        val corner = style.radius("radius")
        val widest = if (style.option("wide") == "card" && !isWide) Dp.Unspecified else sizes.cardWidth
        // An edge that touches the screen's has no rim.
        val rimOnTop = !clear && fill.material == DSFillMaterial.glass && maxWidth <= sizes.cardWidth
        val line = if (rimOnTop || clear) 0.dp else fill.borderWidth
        val low =
            when {
                !clear -> 0.dp
                isWide || style.option("footRadius") != "display" -> corner
                else -> displayCorner(place.inset, sizes.footLeast)
            }
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .then(liftedBy(sheet.keyboard, place))
                .graphicsLayer {
                    if (fades) alpha = motion.opacity
                    translationY = (1f - motion.fraction).coerceAtLeast(0f) * size.height
                }.padding(start = place.inset, end = place.inset, bottom = place.bottom)
                .widthIn(max = widest)
                .fillMaxWidth()
                .then(sheet.modifier)
                // The border goes round the top and the sides; its bottom line lies below the screen.
                .offset { IntOffset(0, (pull.offset + held.toPx() + line.toPx()).roundToInt()) }
                .then(
                    if (inWindow) {
                        Modifier
                    } else {
                        Modifier.semantics {
                            paneTitle = sheet.name
                            dismiss {
                                dismiss()
                                true
                            }
                        }
                    },
                )
                // Taps on the panel must not reach the scrim.
                .outsideTap {}
                .then(if (rimOnTop) Modifier.topRim(fill.border, fill.borderWidth, corner) else Modifier),
        ) {
            DSContainer(
                fill = if (rimOnTop) fill.copy(borderWidth = 0.dp) else fill,
                shape = RoundedCornerShape(topStart = corner, topEnd = corner, bottomEnd = low, bottomStart = low),
                modifier = Modifier.fillMaxWidth(),
                elevation = style.elevation("elevation"),
                clipContent = true,
            ) { SheetColumn(sheet, sizes, place, pull, open, hasHead, line, inWindow) }
        }
    }
}

/** [gone] of the system's insets is not there. */
@Composable
private fun DSComponentStyle.sheetPlace(
    sizes: SheetSizes,
    window: Dp,
    clear: Boolean,
    isWide: Boolean,
    above: Int?,
    gone: WindowInsets,
): SheetPlace {
    val density = LocalDensity.current
    val inline = LocalInlineOverlay.current != null

    @Composable
    fun WindowInsets.left(): PaddingValues = (if (inline) WindowInsets(0) else exclude(gone)).asPaddingValues()
    val bar = WindowInsets.navigationBars.left().calculateBottomPadding()
    val top = WindowInsets.systemBars.union(WindowInsets.displayCutout).left().calculateTopPadding()
    // A bar for gestures only shows over the sheet. Of the two only one with buttons can be tapped.
    val barHasButtons = WindowInsets.tappableElement.left().calculateBottomPadding() > 0.dp
    val inset = if (!clear) 0.dp else if (isWide) sizes.wideInset else space("inset")
    val lift = if (clear && above == null) footLift() else 0.dp
    val toWindow = clear && above == null && option("foot") == "window"
    val hasBarInside = !clear || toWindow && !barHasButtons
    val bottom =
        when {
            above != null -> with(density) { above.toDp() } + inset
            hasBarInside -> inset
            else -> bar + lift + inset
        }
    val inside = if (hasBarInside && option("footRoom") == "safe") barInside(bar, inset, sizes.under, onEdge = !clear) else 0.dp
    return SheetPlace(
        window = window,
        top = top,
        inset = inset,
        bottom = bottom,
        inside = inside,
        room = window - if (toWindow) inset else top + bottom,
        overKeep = bar + lift,
        overExpand = if (toWindow && hasBarInside) 0.dp else bar + lift,
    )
}

/** How much of the system's [bar] a sheet leaves free below what it holds, besides [under]. One [on the edge][onEdge] has both. */
internal fun barInside(
    bar: Dp,
    inset: Dp,
    under: Dp,
    onEdge: Boolean,
): Dp = if (onEdge) bar else (bar - inset - under).coerceAtLeast(0.dp)

@Composable
private fun rememberSheetPull(
    style: DSComponentStyle,
    open: Boolean,
    onDismiss: () -> Unit,
): SheetPull {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val settle by rememberUpdatedState(style.move("settle", DSTheme.motion.standardSpec<Float>()))
    val resize by rememberUpdatedState(style.move("resize", snap<Float>()))
    val pull = remember(scope) { SheetPull(scope, { settle }) { resize } }
    LaunchedEffect(open) {
        // Also one that turns round on its way out starts at its lower stop.
        if (open) pull.reset()
    }
    val isNear = style.option("letGo") == "near"
    SideEffect {
        pull.enabled = open
        pull.onDismiss = onDismiss
        pull.flick = if (isNear) with(density) { FLICK.dp.toPx() } else Float.POSITIVE_INFINITY
        pull.closeUnder = if (isNear) CLOSE_UNDER else CLOSE_UNDER_QUARTER
    }
    return pull
}

/** Head, top, content and foot, as high as [pull] says once the content is measured. */
@Composable
private fun SheetColumn(
    sheet: Sheet,
    sizes: SheetSizes,
    place: SheetPlace,
    pull: SheetPull,
    open: Boolean,
    hasHead: Boolean,
    line: Dp,
    inWindow: Boolean,
) {
    val density = LocalDensity.current
    val style = DSTheme.component("bottomSheet", sheet.look)
    val padX = style.space("padX")
    val headGuess = if (hasHead) style.headGuess() else 0.dp
    val under = sizes.under + place.inside + line
    val countsPanel = style.option("compactOf") == "card"
    val measures = SheetMeasures(sizes.topGap, under, sizes.halfPlus, sizes.compactMost, countsPanel, headGuess)
    val fullPanel = measures.fullPanel(place.window, place.top, place.bottom, place.room)
    var parts by remember { mutableStateOf(SheetParts()) }
    var scrolled by remember(sheet.detent, sheet.grows) { mutableStateOf(false) }
    val counted = if (sheet.hasFoot) parts else parts.copy(foot = 0.dp)
    val fit = measures.fit(sheet.detent, scrolled, counted, fullPanel)
    LaunchedEffect(fit) { if (fit == SheetFit.scrolls) scrolled = true }
    val stops = measures.stops(sheet.detent, sheet.grows, fit, counted, place.room, fullPanel)
    // As high as it may be while it is measured.
    val isWhole = sheet.detent == DSBottomSheetDetent.content || sheet.detent == DSBottomSheetDetent.full
    val most = if (isWhole) fullPanel - under else measures.half(place.room)
    var opening by remember { mutableIntStateOf(0) }
    LaunchedEffect(open) { if (open) opening++ }
    SideEffect {
        if (stops != null) with(density) { pull.setStops(stops.low.toPx(), stops.high.toPx(), opening) }
        sheet.state?.fits = fit != SheetFit.scrolls
    }
    HearStops(pull, sheet.onStopChange)
    val overKeyboard = sizes.topGap + place.inset + sizes.under
    val height = heightOf(sheet.keyboard, place, pull, resting = stops?.low ?: most, taken = overKeyboard)
    val main = remember { FocusRequester() }
    val last = remember { FocusRequester() }
    // As in the plain panel: a button in the head is the first stop only of a sheet that has nothing else.
    if (!inWindow && sheet.hasButtons) FocusOnOpen(main, onNone = { if (sheet.hasFoot) last.requestFocus() })
    var isHeld by remember { mutableStateOf(false) }
    val drag = rememberDraggableState { pull.pull(it) }

    fun dp(pixels: Int): Dp = with(density) { pixels.toDp() }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(bottom = under)
            .then(if (fit == SheetFit.measuring) Modifier.heightIn(max = most) else Modifier.exactly(height)),
    ) {
        if (hasHead) {
            SheetHead(
                style = style,
                sheet = sheet,
                held = isHeld || LocalInlineOverlay.current?.dragging == true,
                modifier =
                    Modifier
                        .draggable(
                            state = drag,
                            orientation = Orientation.Vertical,
                            enabled = open && LocalInlineOverlay.current == null,
                            onDragStarted = { isHeld = true },
                            onDragStopped = {
                                isHeld = false
                                pull.letGo(it)
                            },
                        ).onSizeChanged { parts = parts.copy(head = dp(it.height)) },
                ways = stopActions(pull, sheet.growLabel, sheet.shrinkLabel),
            )
        }
        Column(Modifier.fillMaxWidth().onSizeChanged { parts = parts.copy(top = dp(it.height)) }.padding(horizontal = padX)) {
            sheet.top?.let { top -> Rows(padX) { top() } }
        }
        val head = if (parts.head > 0.dp) parts.head else headGuess
        val body =
            bodyHeight(
                fit = fit,
                hasFoot = sheet.hasFoot,
                fills = fit == SheetFit.scrolls || pull.canGrow || sheet.keyboard == DSBottomSheetKeyboard.expand && stops != null,
                most = (most - head - parts.top - sizes.bodyBottom).coerceAtLeast(LEAST_BODY),
                under = sizes.bodyBottom,
            )
        val inner = Modifier.padding(start = padX, end = padX, top = sizes.bodyTop, bottom = if (sheet.hasFoot) sizes.bodyFoot else 0.dp)
        SheetBody(sheet, padX, pull, isMeasured = fit != SheetFit.measuring, body.focusRequester(main).focusGroup(), inner) {
            parts = parts.copy(content = dp(it))
        }
        if (sheet.hasFoot) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .onSizeChanged { parts = parts.copy(foot = dp(it.height)) }
                    .padding(start = padX, end = padX, top = sizes.footTop)
                    .focusRequester(last)
                    .focusGroup(),
                Arrangement.spacedBy(DSTheme.space.sm),
            ) { SheetFoot(sheet, padX) }
        }
    }
}

/** The height of a head before it is measured. */
@Composable
private fun DSComponentStyle.headGuess(): Dp =
    (sizeBetween("headTop") ?: 0.dp) + (sizeBetween("headBottom") ?: 0.dp) + DSTheme.size.controlMd

/** Tells the caller where a sheet comes to rest, but not where it opens. */
@Composable
private fun HearStops(
    pull: SheetPull,
    onStopChange: (DSBottomSheetStop) -> Unit,
) {
    val hears by rememberUpdatedState(onStopChange)
    LaunchedEffect(pull) {
        snapshotFlow { pull.isHigh }.drop(1).collect { hears(if (it) DSBottomSheetStop.full else DSBottomSheetStop.low) }
    }
}

/** The room of the content: what the other parts leave, or up to [most] while it is measured. */
private fun ColumnScope.bodyHeight(
    fit: SheetFit,
    hasFoot: Boolean,
    fills: Boolean,
    most: Dp,
    under: Dp,
): Modifier =
    when {
        hasFoot -> Modifier.weight(1f, fill = fills)
        fit == SheetFit.measuring -> Modifier.heightIn(max = most)
        fit == SheetFit.fits -> Modifier.weight(1f, fill = false)
        else -> Modifier.weight(1f).padding(bottom = under)
    }

/** The content, which always lies in what scrolls, so that it is measured as high as it wants to be. */
@Composable
private fun SheetBody(
    sheet: Sheet,
    sides: Dp,
    pull: SheetPull,
    isMeasured: Boolean,
    modifier: Modifier,
    inner: Modifier,
    onHeight: (Int) -> Unit,
) {
    val state = sheet.state
    val scroll = state?.scroll ?: rememberScrollState()
    val view = state?.room ?: remember { mutableIntStateOf(0) }
    val viewed = remember(view) { { view.intValue } }
    if (state != null) DisposableEffect(state) { onDispose { state.startAfresh() } }
    Column(
        Modifier
            .fillMaxWidth()
            .then(modifier)
            .onSizeChanged { view.intValue = it.height }
            // Outside the scroll, to be asked before it when pulled up and after it when pulled down.
            .nestedScroll(pull.nestedScroll)
            .verticalScroll(scroll, enabled = isMeasured),
    ) {
        Column(Modifier.fillMaxWidth().onSizeChanged { onHeight(it.height) }.then(inner)) {
            CompositionLocalProvider(LocalDSScrollRoom provides viewed) { Rows(sides) { sheet.content(this) } }
        }
    }
}

/** To the other stop, for who cannot pull. A sheet with one height has none. */
@Composable
private fun stopActions(
    pull: SheetPull,
    grow: String,
    shrink: String,
): List<CustomAccessibilityAction> {
    val canGrow by remember(pull) { derivedStateOf { pull.canGrow } }
    val isHigh = pull.isHigh
    val label = if (isHigh) shrink else grow
    if (!canGrow || label.isEmpty()) return emptyList()
    return remember(label, isHigh, pull) {
        listOf(
            CustomAccessibilityAction(label) {
                pull.rest(high = !isHigh)
                true
            },
        )
    }
}

/** The height of the column, read in the layout only: a pull or a frame of the keyboard does not compose the content again. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun heightOf(
    keyboard: DSBottomSheetKeyboard,
    place: SheetPlace,
    pull: SheetPull,
    resting: Dp,
    /** The room over the sheet, that between it and the keyboard, and that under everything. */
    taken: Dp,
): Density.() -> Dp {
    val now = WindowInsets.ime
    val from = WindowInsets.imeAnimationSource
    val to = WindowInsets.imeAnimationTarget
    return {
        val over = now.getBottom(this)
        heightOverKeyboard(
            resting = if (pull.hasStops) pull.height.toDp() else resting,
            room = place.window - place.top - taken,
            now = over.toDp(),
            settled = maxOf(over, from.getBottom(this), to.getBottom(this)).toDp(),
            keyboard = keyboard,
        )
    }
}

private fun Modifier.exactly(height: Density.() -> Dp): Modifier =
    layout { measurable, constraints ->
        val high = constraints.constrainHeight(height().roundToPx().coerceAtLeast(0))
        val column = measurable.measure(constraints.copy(minHeight = high, maxHeight = high))
        layout(column.width, column.height) { column.place(0, 0) }
    }

/** Raises the sheet over the keyboard. One that expands ends an inset over it. */
@Composable
private fun liftedBy(
    keyboard: DSBottomSheetKeyboard,
    place: SheetPlace,
): Modifier {
    val ime = WindowInsets.ime
    if (keyboard == DSBottomSheetKeyboard.dismiss || LocalInlineOverlay.current != null) return Modifier
    val over = if (keyboard == DSBottomSheetKeyboard.expand) place.overExpand else place.overKeep
    return Modifier.layout { measurable, constraints ->
        val lift = liftOverKeyboard(ime.getBottom(this).toDp(), over).roundToPx()
        val sheet = measurable.measure(constraints.offset(vertical = -lift))
        layout(sheet.width, constraints.constrainHeight(sheet.height + lift)) { sheet.place(0, 0) }
    }
}

/** The corner that goes round with that of the screen, [inset] from it. */
@Composable
private fun displayCorner(
    inset: Dp,
    least: Dp,
): Dp {
    val context = LocalContext.current
    val density = LocalDensity.current
    val own = remember(context) { displayCornerPixels(context) }
    return cornerInside(own?.let { with(density) { it.toDp() } }, inset, least)
}

/** Screens that do not say how round they are count as those of today's phones. */
internal fun cornerInside(
    display: Dp?,
    inset: Dp,
    least: Dp,
): Dp = ((display ?: USUAL_DISPLAY_CORNER) - inset).coerceAtLeast(least)

private fun displayCornerPixels(context: Context): Int? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
    val activity = context.activity() ?: return null
    val insets = activity.windowManager.currentWindowMetrics.windowInsets
    return listOf(RoundedCorner.POSITION_BOTTOM_LEFT, RoundedCorner.POSITION_BOTTOM_RIGHT)
        .mapNotNull { insets.getRoundedCorner(it)?.radius }
        .maxOrNull()
        ?.takeIf { it > 0 }
}

private tailrec fun Context.activity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.activity()
        else -> null
    }

private val USUAL_DISPLAY_CORNER = 55.dp
private val LEAST_BODY = 48.dp

/** From here on a window is wide. */
private val WIDE = 600.dp
private const val CARD_TOUCHES = 12
private const val COMPACT_TOUCHES = 9
