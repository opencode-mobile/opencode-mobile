package dev.opencode.designsystem.components.overlays

import androidx.compose.animation.core.animate
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.lists.LocalDSFlushRows
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.DSFillMaterial
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.asGround
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.materialFill
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.dsShape

enum class DSBottomSheetDetent { content, half, full }

/**
 * A panel that slides up over the screen while [open]. Back, a tap beside it and pulling its head down call
 * [onDismiss]. The [content] scrolls when it is taller than the [detent] allows. A [leadingAction] stands apart from the
 * [actions], at the start of one row with them.
 */
@Composable
fun DSBottomSheet(
    open: Boolean,
    onDismiss: () -> Unit,
    title: String,
    detent: DSBottomSheetDetent = DSBottomSheetDetent.content,
    actions: List<DSOverlayAction> = emptyList(),
    leadingAction: DSOverlayAction? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    OverlayWindow(open, onDismiss, OverlaySpeed.Slow) { motion ->
        Scrim(motion, onDismiss)
        SheetPanel(open, onDismiss, title, detent, actions, leadingAction, motion, content)
    }
}

@Composable
private fun BoxScope.SheetPanel(
    open: Boolean,
    onDismiss: () -> Unit,
    title: String,
    detent: DSBottomSheetDetent,
    actions: List<DSOverlayAction>,
    leadingAction: DSOverlayAction?,
    motion: OverlayMotion,
    content: @Composable ColumnScope.() -> Unit,
) {
    val style = DSTheme.component("bottomSheet")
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
    val insets = if (inline == null) WindowInsets.navigationBars.union(WindowInsets.ime) else WindowInsets(0)
    val half = detent == DSBottomSheetDetent.half
    val dismiss by rememberUpdatedState(onDismiss)

    BoxWithConstraints(
        modifier =
            Modifier
                .fillMaxSize()
                .then(if (inline == null) Modifier.windowInsetsPadding(WindowInsets.statusBars) else Modifier)
                .padding(top = if (half) space.none else space.xl),
        contentAlignment = Alignment.BottomCenter,
    ) {
        val widest = DSTheme.size.touch * MAX_WIDTH_TOUCHES
        // An edge that touches the screen's has no rim.
        val rimOnTop = fill.material == DSFillMaterial.glass && maxWidth <= widest
        val line = if (rimOnTop) 0.dp else fill.borderWidth
        val radius = style.radius("radius")
        DSContainer(
            fill = if (rimOnTop) fill.copy(borderWidth = 0.dp) else fill,
            shape = style.shape("radius").copy(bottomStart = flat, bottomEnd = flat),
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
                        translationY = rest.toPx() + pulled + gone * (height - pulled).coerceAtLeast(0f)
                    }.semantics {
                        paneTitle = title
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
            val foot = Modifier.padding(horizontal = space.screen).padding(top = space.sm, bottom = space.xl)
            OverlayColumn(
                modifier = Modifier.windowInsetsPadding(insets).padding(bottom = line),
                fills = detent != DSBottomSheetDetent.content,
                head = {
                    SheetHead(
                        title = title,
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
                },
                foot = {
                    if (leadingAction != null) {
                        SplitActions(leadingAction, actions, foot)
                    } else if (actions.isNotEmpty()) {
                        Column(foot, Arrangement.spacedBy(space.sm)) { actions.forEach { OverlayActionButton(it) } }
                    }
                },
            ) {
                Column(Modifier.fillMaxWidth().padding(horizontal = space.screen).padding(top = space.xs, bottom = space.lg)) {
                    CompositionLocalProvider(LocalDSFlushRows provides true) { content() }
                }
            }
        }
    }
}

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

@Composable
private fun SheetHead(
    title: String,
    held: Boolean,
    modifier: Modifier,
) {
    val style = DSTheme.component("bottomSheet")
    val space = DSTheme.space
    val colors = DSTheme.colors
    val grabber = style.option("grabber") == "bar"
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = space.screen)
                .padding(top = if (grabber) space.sm else space.lg, bottom = space.md),
        verticalArrangement = Arrangement.spacedBy(space.md),
    ) {
        if (grabber) {
            DSContainer(
                fill = DSFill(if (held) colors.textMuted else colors.borderStrong, colors.text),
                shape = dsShape(DSTheme.shape.full),
                modifier = Modifier.align(Alignment.CenterHorizontally).size(DSTheme.size.controlSm, space.xs),
            ) {}
        }
        DSLabel(title, style.text("titleText"), Modifier.semantics { heading() })
    }
}

private const val MAX_WIDTH_TOUCHES = 12
private const val HALF = 0.5f

/** Pulled down by more than this part of its height, a sheet closes. */
private const val CLOSE_PART = 0.25f
