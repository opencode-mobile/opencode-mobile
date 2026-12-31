package dev.opencode.designsystem.components.overlays

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.view.RoundedCorner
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imeAnimationSource
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonGroup
import dev.opencode.designsystem.components.actions.DSButtonGroupItem
import dev.opencode.designsystem.components.actions.DSButtonSize
import dev.opencode.designsystem.components.actions.DSButtonWords
import dev.opencode.designsystem.components.actions.DSIconButton
import dev.opencode.designsystem.components.actions.DSIconButtonShape
import dev.opencode.designsystem.components.navigation.DSBarAction
import dev.opencode.designsystem.components.navigation.DSBarButton
import dev.opencode.designsystem.components.navigation.DSBarItem
import dev.opencode.designsystem.components.navigation.DSBarPart
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.LocalDSScrollRoom
import dev.opencode.designsystem.draw.asGround
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.materialFill
import dev.opencode.designsystem.spec.DSButtonGroupLook
import dev.opencode.designsystem.theme.DSTheme
import kotlin.math.roundToInt

/** Where a sheet with stops stands in the window. */
private class SheetPlace(
    val window: Dp,
    /** What the system has at the top. */
    val top: Dp,
    /** From the window's bottom to the sheet's. */
    val bottom: Dp,
    val bar: Dp,
    val barHasButtons: Boolean,
)

/** A sheet with the stops of its [hook]. It fades as it slides, and its inset is kept on all sides. */
@Composable
internal fun BoxScope.GrowingSheet(
    sheet: Sheet,
    hook: DSSheetHook,
    open: Boolean,
    onDismiss: () -> Unit,
    motion: OverlayMotion,
) {
    val style = DSTheme.component("bottomSheet", sheet.look)
    val density = LocalDensity.current
    val inset = style.space("inset")
    val pull = rememberSheetPull(hook)
    var opening by remember { mutableIntStateOf(0) }
    LaunchedEffect(open) {
        if (!open) return@LaunchedEffect
        // Also one that turns round on its way out starts at its lower stop.
        pull.reset()
        opening++
    }
    SideEffect {
        pull.enabled = open
        pull.onDismiss = onDismiss
        pull.flick = with(density) { FLICK.dp.toPx() }
    }
    val taken = WindowInsets.systemBars.union(WindowInsets.displayCutout)
    val bar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // A bar for gestures only shows over the sheet. Of the two only one with buttons can be tapped.
    val barHasButtons = WindowInsets.tappableElement.getBottom(density) > 0
    val bottom = if (barHasButtons) bar + inset else inset
    val stroke = style.stroke("stroke")
    val displayCorner = displayCorner(inset)
    BoxWithConstraints(Modifier.matchParentSize().consumeWindowInsets(taken)) {
        val place = SheetPlace(maxHeight, taken.asPaddingValues().calculateTopPadding(), bottom, bar, barHasButtons)
        val isCard = hook.wideFrom != null && maxWidth >= hook.wideFrom
        val corner = style.radius("radius")
        val low = if (isCard || !hook.footRadiusOfDisplay) corner else displayCorner
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .then(liftedBy(sheet.keyboard, place))
                .graphicsLayer {
                    alpha = motion.opacity
                    translationY = (1f - motion.fraction).coerceAtLeast(0f) * size.height
                }.widthIn(max = if (isCard) hook.cardWidth else Dp.Unspecified)
                .fillMaxWidth()
                .padding(start = inset, end = inset, bottom = bottom)
                .then(hook.modifier)
                .offset { IntOffset(0, pull.offset.roundToInt()) }
                // Taps on the panel must not reach the scrim.
                .outsideTap {},
        ) {
            DSContainer(
                fill = style.materialFill("material", dsFill(hook.fill.name, stroke = stroke).asGround()),
                shape = RoundedCornerShape(topStart = corner, topEnd = corner, bottomEnd = low, bottomStart = low),
                modifier = Modifier.fillMaxWidth(),
                elevation = style.elevation("elevation"),
                clipContent = true,
            ) { SheetColumn(sheet, hook, place, inset, pull, open, opening) }
        }
    }
}

@Composable
private fun rememberSheetPull(hook: DSSheetHook): SheetPull {
    val scope = rememberCoroutineScope()
    val settle by rememberUpdatedState(hook.settle)
    return remember(scope) { SheetPull(scope) { settle } }
}

/** Head, [top][DSSheetHook.top], content and foot, as high as [pull] says once the content is measured. */
@Composable
private fun SheetColumn(
    sheet: Sheet,
    hook: DSSheetHook,
    place: SheetPlace,
    inset: Dp,
    pull: SheetPull,
    open: Boolean,
    opening: Int,
) {
    val density = LocalDensity.current
    val padX = DSTheme.component("bottomSheet", sheet.look).space("padX")
    val headGuess = hook.headTop + hook.headBottom + DSTheme.size.controlMd
    val measures = SheetMeasures(inset, hook.under, hook.halfPlus, hook.compactMost, headGuess)
    val fullPanel = measures.fullPanel(place.window, place.top, place.bottom)
    var parts by remember { mutableStateOf(SheetParts()) }
    var scrolled by remember(sheet.detent, hook.grows) { mutableStateOf(false) }
    val counted = if (sheet.hasFoot) parts else parts.copy(foot = 0.dp)
    val fit = measures.fit(sheet.detent, hook.grows, scrolled, counted, fullPanel)
    LaunchedEffect(fit) { if (fit == SheetFit.scrolls) scrolled = true }
    val stops = measures.stops(sheet.detent, hook.grows, fit, counted, place.window, fullPanel)
    // As high as it may be while it is measured.
    val isWhole = sheet.detent != DSBottomSheetDetent.half && (hook.grows == DSSheetGrows.none || sheet.detent == DSBottomSheetDetent.full)
    val most = if (isWhole) fullPanel - hook.under else measures.half(place.window)
    SideEffect {
        if (stops != null) with(density) { pull.setStops(stops.low.toPx(), stops.high.toPx(), opening) }
        sheet.state?.fits = fit != SheetFit.scrolls
    }
    val height = heightOf(sheet.keyboard, place, pull, resting = stops?.low ?: most, taken = inset * 2 + hook.under)
    val drag = rememberDraggableState { pull.pull(it) }

    fun dp(pixels: Int): Dp = with(density) { pixels.toDp() }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(bottom = hook.under)
            .then(if (fit == SheetFit.measuring) Modifier.heightIn(max = most) else Modifier.exactly(height)),
    ) {
        GrowingSheetHead(
            sheet,
            hook,
            padX,
            pull,
            Modifier
                .draggable(drag, Orientation.Vertical, enabled = open, onDragStopped = { pull.letGo(it) })
                .onSizeChanged { parts = parts.copy(head = dp(it.height)) },
        )
        Column(Modifier.fillMaxWidth().onSizeChanged { parts = parts.copy(top = dp(it.height)) }) { hook.top?.invoke(this) }
        val head = if (parts.head > 0.dp) parts.head else headGuess
        val body =
            bodyHeight(
                fit = fit,
                hasFoot = sheet.hasFoot,
                fills = fit == SheetFit.scrolls || sheet.keyboard == DSSheetKeyboard.expand && stops != null,
                most = (most - head - parts.top - hook.under).coerceAtLeast(LEAST_BODY),
                under = hook.bodyBottom,
                overBar = if (place.barHasButtons) Modifier else Modifier.navigationBarsPadding(),
            )
        SheetBody(sheet, hook.bodySides ?: padX, pull, isMeasured = fit != SheetFit.measuring, body) {
            parts = parts.copy(content = dp(it))
        }
        if (sheet.hasFoot) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .onSizeChanged { parts = parts.copy(foot = dp(it.height)) }
                    .padding(start = padX, end = padX, top = hook.footTop)
                    .then(if (place.barHasButtons) Modifier else Modifier.navigationBarsPadding()),
                Arrangement.spacedBy(DSTheme.space.sm),
            ) { SheetFoot(sheet, padX) }
        }
    }
}

/** The room of the content: what the other parts leave, or up to [most] while it is measured. */
private fun ColumnScope.bodyHeight(
    fit: SheetFit,
    hasFoot: Boolean,
    fills: Boolean,
    most: Dp,
    under: Dp,
    overBar: Modifier,
): Modifier =
    when {
        hasFoot -> Modifier.weight(1f, fill = fills)
        fit == SheetFit.measuring -> Modifier.heightIn(max = most).then(overBar)
        fit == SheetFit.fits -> Modifier.weight(1f, fill = false)
        else -> Modifier.weight(1f).padding(bottom = under).then(overBar)
    }

/** The content, which always lies in what scrolls, so that it is measured as high as it wants to be. */
@Composable
private fun SheetBody(
    sheet: Sheet,
    sides: Dp,
    pull: SheetPull,
    isMeasured: Boolean,
    modifier: Modifier,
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
        Column(Modifier.fillMaxWidth().onSizeChanged { onHeight(it.height) }.padding(horizontal = sides)) {
            CompositionLocalProvider(LocalDSScrollRoom provides viewed) { Rows(sides) { sheet.content(this) } }
        }
    }
}

/** One row: a button, the title on one line, and the buttons at the end. */
@Composable
private fun GrowingSheetHead(
    sheet: Sheet,
    hook: DSSheetHook,
    padX: Dp,
    pull: SheetPull,
    modifier: Modifier,
) {
    val ways = stopActions(pull, hook.labels)
    val words =
        Modifier.semantics {
            heading()
            if (ways.isNotEmpty()) customActions = ways
        }
    Row(
        modifier.fillMaxWidth().padding(start = padX, end = padX, top = hook.headTop, bottom = hook.headBottom),
        horizontalArrangement = Arrangement.spacedBy(hook.headGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (hook.headStart != null) hook.headStart.invoke() else sheet.headStart?.let { HeadButton(it) }
        if (hook.titleContent != null) {
            Box(Modifier.weight(1f).then(words)) { hook.titleContent.invoke() }
        } else {
            val type = DSTheme.component("bottomSheet", sheet.look).text("titleText")
            DSLabel(sheet.title, type, Modifier.weight(1f).then(words), maxLines = 1)
        }
        HeadEnd(sheet.headEnd, hook.headGroupJoined)
    }
}

/** The buttons at the end of a head, in one shape when they are [joined] and more than one. */
@Composable
private fun HeadEnd(
    items: List<DSBarItem>,
    joined: Boolean,
) {
    val group = if (joined && items.size > 1) items.map { it.inGroup() } else emptyList()
    if (group.isNotEmpty() && null !in group) {
        DSButtonGroup(group.filterNotNull(), look = DSButtonGroupLook.joined)
    } else {
        items.forEach { HeadButton(it) }
    }
}

/** As a button of a group, or null for a part that is something else. */
private fun DSBarItem.inGroup(): DSButtonGroupItem? =
    when (this) {
        is DSBarAction -> DSButtonGroupItem(label, onClick, leadingIcon = glyph, enabled = enabled, words = DSButtonWords.hidden)
        is DSBarButton -> DSButtonGroupItem(label, onClick, leadingIcon = leadingIcon, trailingIcon = trailingIcon, enabled = enabled)
        is DSBarPart -> null
    }

@Composable
private fun HeadButton(item: DSBarItem) =
    when (item) {
        is DSBarAction ->
            item.anchor {
                DSIconButton(
                    item.glyph,
                    item.label,
                    item.onClick,
                    emphasis = item.ownEmphasis,
                    enabled = item.enabled,
                    look = item.look,
                    shape = DSIconButtonShape.circle,
                )
            }
        is DSBarButton ->
            DSButton(
                item.label,
                item.onClick,
                emphasis = item.emphasis,
                size = DSButtonSize.medium,
                leadingIcon = item.leadingIcon,
                trailingIcon = item.trailingIcon,
                enabled = item.enabled,
            )
        is DSBarPart -> item.content()
    }

/** To the other stop, for who cannot pull. A sheet with one height has none. */
@Composable
private fun stopActions(
    pull: SheetPull,
    labels: DSSheetLabels?,
): List<CustomAccessibilityAction> {
    val canGrow by remember(pull) { derivedStateOf { pull.canGrow } }
    val isHigh = pull.isHigh
    if (!canGrow || labels == null) return emptyList()
    val label = if (isHigh) labels.collapse else labels.expand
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
    keyboard: DSSheetKeyboard,
    place: SheetPlace,
    pull: SheetPull,
    resting: Dp,
    /** The insets over the sheet and over the keyboard, and the room under everything. */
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
    keyboard: DSSheetKeyboard,
    place: SheetPlace,
): Modifier {
    val ime = WindowInsets.ime
    return when (keyboard) {
        DSSheetKeyboard.dismiss -> Modifier
        DSSheetKeyboard.keep -> Modifier.imePadding()
        DSSheetKeyboard.expand ->
            Modifier.layout { measurable, constraints ->
                val lift = liftOverKeyboard(ime.getBottom(this).toDp(), place.bar, place.barHasButtons).roundToPx()
                val sheet = measurable.measure(constraints.offset(vertical = -lift))
                layout(sheet.width, constraints.constrainHeight(sheet.height + lift)) { sheet.place(0, 0) }
            }
    }
}

/** The corner that goes round with that of the screen, [inset] from it. */
@Composable
private fun displayCorner(inset: Dp): Dp {
    val context = LocalContext.current
    val density = LocalDensity.current
    val own = remember(context) { displayCornerPixels(context) }
    return cornerInside(own?.let { with(density) { it.toDp() } }, inset)
}

/** Screens that do not say how round they are count as those of today's phones. */
internal fun cornerInside(
    display: Dp?,
    inset: Dp,
): Dp = ((display ?: USUAL_DISPLAY_CORNER) - inset).coerceAtLeast(LEAST_CORNER)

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
private val LEAST_CORNER = 16.dp
private val LEAST_BODY = 48.dp
