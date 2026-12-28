package dev.opencode.designsystem.components.overlays

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.LocalDSScrollRoom
import dev.opencode.designsystem.draw.asGround
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.dsInsetFocusRing
import dev.opencode.designsystem.draw.materialFill
import dev.opencode.designsystem.draw.notesRoom
import dev.opencode.designsystem.draw.rememberScrollStop
import dev.opencode.designsystem.draw.verticalScroll
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.dsShape

enum class DSPopoverEdge { below, above }

enum class DSPopoverAlign { start, center, end }

/**
 * A small panel next to the [anchor] that opened it, with something short to read or change. It goes to the other side when
 * there is no room on its [edge], and [align] says which parts of the two line up. Back and a touch outside call [onDismiss]. A
 * screen reader says [accessibilityLabel] when it opens. A hint of a few words is a `DSTooltip`, a list of actions a `DSMenu`.
 */
@Composable
fun DSPopover(
    open: Boolean,
    onDismiss: () -> Unit,
    accessibilityLabel: String,
    modifier: Modifier = Modifier,
    edge: DSPopoverEdge = DSPopoverEdge.below,
    align: DSPopoverAlign = DSPopoverAlign.start,
    anchor: @Composable () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val space = DSTheme.space
    val arrow = DSTheme.component("popover").flag("arrow")
    val gap = if (arrow) space.md else space.xs
    val above = edge == DSPopoverEdge.above
    if (LocalInlineOverlay.current != null) {
        InlinePopover(open, accessibilityLabel, modifier, above, align, gap, anchor, content)
        return
    }
    val spot = remember { AnchorSpot() }
    Box(modifier.marks(spot), propagateMinConstraints = true) { anchor() }
    OverlayWindow(open, onDismiss, OverlaySpeed.Quick) { motion ->
        Box(Modifier.matchParentSize().outsideTouch(onDismiss))
        var side by remember { mutableStateOf(above) }
        var at by remember { mutableIntStateOf(0) }
        AnchoredPlacement(
            spot = spot,
            gap = gap,
            margin = space.screen,
            modifier = Modifier.fillMaxSize().graphicsLayer { alpha = motion.opacity }.safeDrawingPadding(),
            above = above,
            align = AnchorAlign.entries[align.ordinal],
            onSide = { isAbove, middle ->
                side = isAbove
                at = middle
            },
        ) { PopoverPanel(accessibilityLabel, onDismiss, at, side, Modifier, content) }
    }
}

@Composable
private fun InlinePopover(
    open: Boolean,
    accessibilityLabel: String,
    modifier: Modifier,
    above: Boolean,
    align: DSPopoverAlign,
    gap: Dp,
    anchor: @Composable () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (!open) {
        Box(modifier) { anchor() }
        return
    }
    var anchorWidth by remember { mutableIntStateOf(0) }
    var width by remember { mutableIntStateOf(0) }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val at =
        when {
            align == DSPopoverAlign.center -> width / 2
            (align == DSPopoverAlign.start) == rtl -> width - anchorWidth / 2
            else -> anchorWidth / 2
        }
    Column(modifier, horizontalAlignment = listOf(Alignment.Start, Alignment.CenterHorizontally, Alignment.End)[align.ordinal]) {
        val panel = @Composable { place: Modifier ->
            PopoverPanel(accessibilityLabel, {}, at, above, place.onSizeChanged { width = it.width }, content)
        }
        if (above) panel(Modifier.padding(bottom = gap))
        Box(Modifier.onSizeChanged { anchorWidth = it.width }) { anchor() }
        if (!above) panel(Modifier.padding(top = gap))
    }
}

/** [at] is how many pixels from the panel's left edge the middle of its anchor is, and [above] that it stands over it. */
@Composable
private fun PopoverPanel(
    accessibilityLabel: String,
    onDismiss: () -> Unit,
    at: Int,
    above: Boolean,
    modifier: Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val style = DSTheme.component("popover")
    val stroke = style.stroke("stroke")
    val radius = style.radius("radius")
    val whole = dsShape(radius)
    val controls = remember { FocusRequester() }
    val panel = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    val keyboard = LocalInputModeManager.current.inputMode == InputMode.Keyboard
    // With a control in it, the panel is no stop of its own.
    var alone by remember { mutableStateOf(false) }
    val stop = rememberScrollStop()
    val room = remember { mutableIntStateOf(0) }
    val viewed = remember { { room.intValue } }
    FocusOnOpen(controls, stop) {
        alone = true
        withFrameNanos {}
        panel.requestFocus()
    }
    DSContainer(
        fill = style.materialFill("material", dsFill("raised", stroke = stroke).asGround()),
        shape = if (style.flag("arrow")) ArrowShape(radius, DSTheme.space.md, at, above) else whole,
        modifier =
            modifier
                .widthIn(max = DSTheme.size.touch * MAX_WIDTH_TOUCHES)
                .focusRequester(panel)
                .onFocusChanged { focused = it.isFocused }
                .focusable(alone)
                .semantics {
                    paneTitle = accessibilityLabel
                    dismiss {
                        onDismiss()
                        true
                    }
                }.outsideTap {}
                .dsInsetFocusRing(focused && keyboard, whole),
        elevation = style.elevation("elevation"),
    ) {
        Column(
            Modifier
                .padding(stroke)
                .clip(dsShape((radius - stroke).coerceAtLeast(0.dp)))
                .notesRoom { room.intValue = it }
                .verticalScroll(stop)
                .padding((style.space("pad") - stroke).coerceAtLeast(0.dp))
                .focusRequester(controls)
                .focusGroup(),
        ) { CompositionLocalProvider(LocalDSScrollRoom provides viewed) { content() } }
    }
}

/** A rounded panel with an arrow on the edge towards its anchor, [at] pixels from its left. The arrow keeps clear of the corners. */
private data class ArrowShape(
    val radius: Dp,
    val side: Dp,
    val at: Int,
    val above: Boolean,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        // Half of a square on its corner.
        val reach = with(density) { side.toPx() } * HALF_DIAGONAL
        val corner = with(density) { radius.toPx() }.coerceAtMost(size.minDimension / 2)
        val least = corner + reach
        val middle = at.toFloat().coerceIn(least.coerceAtMost(size.width / 2), (size.width - least).coerceAtLeast(size.width / 2))
        val edge = if (above) size.height else 0f
        val tip = if (above) edge + reach else edge - reach
        val arrow =
            Path().apply {
                moveTo(middle - reach, edge)
                lineTo(middle, tip)
                lineTo(middle + reach, edge)
                // A little into the panel, so no seam shows.
                lineTo(middle, if (above) edge - 1 else edge + 1)
                close()
            }
        val panel = Path().apply { addRoundRect(RoundRect(size.toRect(), CornerRadius(corner))) }
        return Outline.Generic(Path().apply { op(panel, arrow, PathOperation.Union) })
    }
}

private const val MAX_WIDTH_TOUCHES = 7
private const val HALF_DIAGONAL = 0.7071f
