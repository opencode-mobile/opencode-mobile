package dev.opencode.designsystem.components.overlays

import androidx.compose.animation.core.animate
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.layout.LocalDSPageMargin
import dev.opencode.designsystem.components.layout.LocalDSToEdge
import dev.opencode.designsystem.components.lists.LocalDSFlushRows
import dev.opencode.designsystem.components.navigation.DSBarAction
import dev.opencode.designsystem.components.navigation.DSBarItem
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSFillMaterial
import dev.opencode.designsystem.draw.asGround
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.materialFill
import dev.opencode.designsystem.spec.DSBottomSheetLook
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme

enum class DSBottomSheetDetent { content, half, full }

enum class DSBottomSheetEdge { attached, floating, aboveBar }

/**
 * A panel that slides up over the screen while [open]. Back, a tap beside it and pulling its head down call
 * [onDismiss]. The [content] scrolls when it is taller than the [detent] allows. A [leadingAction] stands apart from the
 * [actions], at the start of one row with them.
 *
 * [headStart] is one button before the title and [headEnd] up to three icon buttons, or one with a label, after it. [foot] stays in view
 * under what scrolls, over the actions. With [edge] `floating` the panel keeps clear of the edges of the screen. With `aboveBar` it stands
 * above the Tab Bar of the `DSScreenScaffold` whose content the sheet is written in, and the bar stays in use: a tap on an item closes
 * the sheet and goes there. Without a Tab Bar it is `floating`.
 *
 * A sheet has a [title] or, with an empty one, an [accessibilityLabel] that names it for a screen reader. Without a title, a grabber and
 * buttons it has no head and is not pulled shut; the other ways out close it.
 */
@Composable
fun DSBottomSheet(
    open: Boolean,
    onDismiss: () -> Unit,
    title: String = "",
    detent: DSBottomSheetDetent = DSBottomSheetDetent.content,
    actions: List<DSOverlayAction> = emptyList(),
    leadingAction: DSOverlayAction? = null,
    edge: DSBottomSheetEdge = DSBottomSheetEdge.attached,
    headStart: DSBarAction? = null,
    headEnd: List<DSBarItem> = emptyList(),
    foot: (@Composable ColumnScope.() -> Unit)? = null,
    look: DSBottomSheetLook? = null,
    accessibilityLabel: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val sheet =
        Sheet(
            open,
            onDismiss,
            title,
            sheetName(title, accessibilityLabel),
            detent,
            actions,
            leadingAction,
            headStart,
            headEnd,
            foot,
            look,
            content,
        )
    val host = LocalDSSheetHost.current.takeIf { edge == DSBottomSheetEdge.aboveBar }
    if (host != null) {
        // The bar says that it is there once it is composed.
        var asked by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { asked = true }
        if (!asked) return
        if (host.hasPlaces) {
            HostedOverlay(host, open, onDismiss) { motion ->
                val end = with(LocalDensity.current) { host.scrimEnd.toDp() }
                Box(Modifier.matchParentSize().padding(bottom = if (host.isUnderKeyboard) 0.dp else end)) { Scrim(motion, onDismiss) }
                SheetPanel(sheet, clear = true, above = { if (host.isUnderKeyboard) null else host.bar }, motion)
            }
            return
        }
    }
    OverlayWindow(open, onDismiss, OverlaySpeed.Slow) { motion ->
        Scrim(motion, onDismiss)
        SheetPanel(sheet, clear = edge != DSBottomSheetEdge.attached, above = { null }, motion)
    }
}

/** What names a sheet for a screen reader: its title, or what the caller says where it has none. */
internal fun sheetName(
    title: String,
    accessibilityLabel: String?,
): String = title.ifEmpty { accessibilityLabel.orEmpty() }

/** What a sheet shows. */
@Immutable
private class Sheet(
    val open: Boolean,
    val onDismiss: () -> Unit,
    val title: String,
    /** What a screen reader calls the panel. */
    val name: String,
    val detent: DSBottomSheetDetent,
    val actions: List<DSOverlayAction>,
    val leadingAction: DSOverlayAction?,
    val headStart: DSBarAction?,
    val headEnd: List<DSBarItem>,
    val foot: (@Composable ColumnScope.() -> Unit)?,
    val look: DSBottomSheetLook?,
    val content: @Composable ColumnScope.() -> Unit,
) {
    val hasFoot: Boolean get() = foot != null || leadingAction != null || actions.isNotEmpty()
}

/** The panel, [clear] of the edges of the screen or on them. A bar that it stands [above] is that many pixels high. */
@Composable
private fun BoxScope.SheetPanel(
    sheet: Sheet,
    clear: Boolean,
    above: () -> Int?,
    motion: OverlayMotion,
) {
    val open = sheet.open
    val onDismiss = sheet.onDismiss
    val title = sheet.title
    val detent = sheet.detent
    val style = DSTheme.component("bottomSheet", sheet.look)
    val padX = style.space("padX")
    val inline = LocalInlineOverlay.current
    val space = DSTheme.space
    val stroke = style.stroke("stroke")
    val fill = style.materialFill("material", dsFill("raised", stroke = stroke).asGround())
    val flat = CornerSize(0.dp)
    var height by remember { mutableIntStateOf(0) }
    var pulled by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    val slow = DSTheme.motion.slowSpec<Float>()
    // A sheet let go early, or whose owner keeps it open, goes back up.
    LaunchedEffect(dragging, open) {
        if (!dragging && open) animate(pulled, 0f, animationSpec = slow) { value, _ -> pulled = value.coerceAtLeast(0f) }
    }
    val held = dragging || inline?.dragging == true
    val rest = if (inline?.dragging == true) DSTheme.size.controlLg else 0.dp
    val system = if (inline == null) WindowInsets.navigationBars.union(WindowInsets.ime) else WindowInsets(0)
    // As high as a bar that floats at the foot of a page, which the keyboard covers.
    val lift = if (clear && above() == null) style.footLift() else 0.dp
    val lifted = WindowInsets(bottom = lift)
    val raisedBy = if (inline == null) WindowInsets.navigationBars.add(lifted).union(WindowInsets.ime) else lifted
    val hasHead = style.hasHead(title, hasButtons = sheet.headStart != null || sheet.headEnd.isNotEmpty())
    // A panel clear of the edges is above the system's bar and the keyboard as a whole.
    val insets = if (clear) WindowInsets(0) else system
    val inset = if (clear) style.space("inset") else 0.dp
    val density = LocalDensity.current
    val bar = above()
    // How far below the panel the screen ends, so that it comes from there.
    val below = if (clear) (bar ?: raisedBy.getBottom(density)) + with(density) { inset.roundToPx() } else 0
    val raised =
        when {
            !clear -> Modifier
            bar != null -> Modifier.padding(bottom = with(density) { bar.toDp() })
            // As it is: in a frame on a page the insets are taken already, and this is none of them.
            inline != null -> Modifier.padding(bottom = lift)
            else -> Modifier.windowInsetsPadding(raisedBy)
        }
    val half = detent == DSBottomSheetDetent.half
    val dismiss by rememberUpdatedState(onDismiss)
    val main = remember { FocusRequester() }
    val last = remember { FocusRequester() }
    // A button in the head is the first stop only of a sheet that has nothing else.
    if (sheet.headStart != null || sheet.headEnd.isNotEmpty()) {
        FocusOnOpen(main, onNone = { if (sheet.hasFoot) last.requestFocus() })
    }

    BoxWithConstraints(
        modifier =
            Modifier
                .fillMaxSize()
                .then(if (inline == null) Modifier.windowInsetsPadding(WindowInsets.statusBars) else Modifier)
                .then(raised)
                .padding(top = if (half) space.none else space.xl)
                .padding(start = inset, end = inset, bottom = inset),
        contentAlignment = Alignment.BottomCenter,
    ) {
        val widest = DSTheme.size.touch * MAX_WIDTH_TOUCHES
        // An edge that touches the screen's has no rim.
        val rimOnTop = !clear && fill.material == DSFillMaterial.glass && maxWidth <= widest
        val line = if (rimOnTop || clear) 0.dp else fill.borderWidth
        val radius = style.radius("radius")
        DSContainer(
            fill = if (rimOnTop) fill.copy(borderWidth = 0.dp) else fill,
            shape = if (clear) style.shape("radius") else style.shape("radius").copy(bottomStart = flat, bottomEnd = flat),
            modifier =
                Modifier
                    // The border goes round the top and the sides; its bottom line lies below the screen.
                    .offset(y = line)
                    .widthIn(max = widest)
                    .fillMaxWidth()
                    .then(
                        when (detent) {
                            DSBottomSheetDetent.content -> Modifier
                            DSBottomSheetDetent.half -> Modifier.fillMaxHeight(HALF)
                            DSBottomSheetDetent.full -> Modifier.fillMaxHeight()
                        },
                    ).onSizeChanged { height = it.height }
                    .graphicsLayer {
                        val gone = (1f - motion.fraction).coerceAtLeast(0f)
                        translationY = rest.toPx() + pulled + gone * (height + below - pulled).coerceAtLeast(0f)
                    }.semantics {
                        paneTitle = sheet.name
                        dismiss {
                            dismiss()
                            true
                        }
                    }
                    // Taps on the panel must not reach the scrim.
                    .outsideTap {}
                    .then(if (rimOnTop) Modifier.topRim(fill.border, fill.borderWidth, radius) else Modifier),
            elevation = style.elevation("elevation"),
        ) {
            val foot = Modifier.fillMaxWidth().padding(horizontal = padX).padding(top = space.sm, bottom = space.xl)
            OverlayColumn(
                modifier = Modifier.windowInsetsPadding(insets).padding(bottom = line),
                fills = detent != DSBottomSheetDetent.content,
                head = {
                    if (hasHead) {
                        SheetHead(
                            style = style,
                            title = title,
                            headStart = sheet.headStart,
                            headEnd = sheet.headEnd,
                            held = held,
                            modifier =
                                Modifier.draggable(
                                    state = rememberDraggableState { pulled = (pulled + it).coerceAtLeast(0f) },
                                    orientation = Orientation.Vertical,
                                    enabled = inline == null,
                                    onDragStarted = { dragging = true },
                                    onDragStopped = {
                                        dragging = false
                                        if (pulled > height * CLOSE_PART) dismiss()
                                    },
                                ),
                        )
                    }
                },
                foot = {
                    if (sheet.hasFoot) {
                        Column(foot.focusRequester(last).focusGroup(), Arrangement.spacedBy(space.sm)) {
                            sheet.foot?.let { Rows(padX) { it() } }
                            if (sheet.leadingAction != null) {
                                SplitActions(sheet.leadingAction, sheet.actions)
                            } else {
                                sheet.actions.forEach { OverlayActionButton(it) }
                            }
                        }
                    }
                },
            ) {
                Column(
                    Modifier
                        .focusRequester(main)
                        .focusGroup()
                        .fillMaxWidth()
                        .padding(horizontal = padX)
                        .padding(top = if (hasHead) space.xs else space.sm, bottom = space.lg),
                ) { Rows(padX) { sheet.content(this) } }
            }
        }
    }
}

/** How much higher than its `inset` a panel ends that keeps the place of a bar free which floats at the foot of a page. */
@Composable
internal fun DSComponentStyle.footLift(): Dp = if (option("foot") == "clear") DSTheme.size.controlLg + space("inset") else 0.dp

/** Whether there is anything at the top of a sheet: a grabber, a [title] or a button. */
internal fun DSComponentStyle.hasHead(
    title: String,
    hasButtons: Boolean,
): Boolean = option("grabber") == "bar" || title.isNotEmpty() || hasButtons

/** What stands in a sheet [padX] from its sides, and what reaches out to them goes that far. */
@Composable
private fun Rows(
    padX: Dp,
    content: @Composable () -> Unit,
) = CompositionLocalProvider(
    LocalDSFlushRows provides true,
    LocalDSPageMargin provides padX,
    LocalDSToEdge provides padX,
    content = content,
)

/** A line [width] wide inside the top edge and round its corners, which ends where the sides begin. */
private fun Modifier.topRim(
    color: Color,
    width: Dp,
    radius: Dp,
): Modifier =
    drawWithContent {
        drawContent()
        val line = width.toPx()
        val round = radius.toPx().coerceIn(line, maxOf(line, size.width / 2))
        clipRect(bottom = round) {
            drawRoundRect(
                color = color,
                topLeft = Offset(line / 2, line / 2),
                size = Size(size.width - line, size.height + round),
                cornerRadius = CornerRadius((radius.toPx() - line / 2).coerceAtLeast(0f)),
                style = Stroke(line),
            )
        }
    }

private const val MAX_WIDTH_TOUCHES = 12
private const val HALF = 0.5f

/** Pulled down by more than this part of its height, a sheet closes. */
private const val CLOSE_PART = 0.25f
