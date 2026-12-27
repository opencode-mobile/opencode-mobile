package dev.opencode.designsystem.components.navigation

import androidx.compose.animation.core.animate
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.lists.LocalDSFlushRows
import dev.opencode.designsystem.components.overlays.FocusOnOpen
import dev.opencode.designsystem.components.overlays.LocalInlineOverlay
import dev.opencode.designsystem.components.overlays.OverlayMotion
import dev.opencode.designsystem.components.overlays.OverlaySpeed
import dev.opencode.designsystem.components.overlays.OverlayWindow
import dev.opencode.designsystem.components.overlays.Scrim
import dev.opencode.designsystem.components.overlays.outsideTap
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.outset
import dev.opencode.designsystem.theme.DSTheme
import kotlin.math.abs

/** Places that belong together, under a [title] when they need one. */
class DSNavigationDrawerSection(
    val items: List<DSNavigationRailItem>,
    val title: String? = null,
)

/**
 * All the places of an app, in a panel that slides in from the start edge over the screen. For what does not fit on a Tab Bar or
 * a compact Navigation Rail, whose settings its items have; the sidebar that stays open is an expanded `DSNavigationRail`.
 * [selected] counts through the items of all [sections]. [header] and [footer] stay in place while those scroll. A choice, also of
 * the current place, calls [onDismiss] and then [onSelect]. Back, a tap beside the panel and a drag back to its edge only dismiss.
 */
@Composable
fun DSNavigationDrawer(
    open: Boolean,
    onDismiss: () -> Unit,
    sections: List<DSNavigationDrawerSection>,
    selected: Int,
    onSelect: (Int) -> Unit,
    accessibilityLabel: String,
    header: (@Composable () -> Unit)? = null,
    footer: (@Composable () -> Unit)? = null,
) {
    OverlayWindow(open, onDismiss, OverlaySpeed.Slow, scrim = OverlaySpeed.Standard) { motion ->
        Scrim(motion, onDismiss)
        DrawerPanel(open, motion, onDismiss, accessibilityLabel) {
            val space = DSTheme.space
            // A List Item starts its words where the glyphs of the items below it do.
            header?.let {
                Box(Modifier.fillMaxWidth().padding(horizontal = space.lg + space.xs, vertical = space.sm)) {
                    CompositionLocalProvider(LocalDSFlushRows provides true, content = it)
                }
            }
            val focus = remember { FocusRequester() }
            val gap = DSTheme.component("navigationRail").space("gap")
            Column(
                modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .selectableGroup()
                        .padding(vertical = space.sm),
                verticalArrangement = Arrangement.spacedBy(space.lg),
            ) {
                var from = 0
                // With nothing chosen the first place takes the focus.
                val start = if (selected in 0 until sections.sumOf { it.items.size }) selected else 0
                sections.forEach { section ->
                    Column(Modifier.semantics { isTraversalGroup = true }, Arrangement.spacedBy(gap)) {
                        section.title?.let { SectionTitle(it) }
                        section.items.forEachIndexed { index, item ->
                            val number = from + index
                            Box(if (number == start) Modifier.focusRequester(focus) else Modifier) {
                                RailItems(
                                    items = listOf(item),
                                    selected = selected,
                                    onSelect = {
                                        onDismiss()
                                        onSelect(it)
                                    },
                                    expanded = true,
                                    from = number,
                                    answers = true,
                                )
                            }
                        }
                    }
                    from += section.items.size
                }
            }
            footer?.let { Box(Modifier.fillMaxWidth().padding(horizontal = space.lg, vertical = space.sm)) { it() } }
            FocusOnOpen(focus)
        }
    }
}

@Composable
private fun SectionTitle(title: String) =
    DSLabel(
        text = title,
        type = DSTheme.type.labelSmall,
        modifier = Modifier.padding(horizontal = DSTheme.space.md * 2, vertical = DSTheme.space.xs).semantics { heading() },
        color = DSTheme.colors.textMuted,
    )

/** The panel at the start edge, which leaves some of the page to see and follows a finger back to where it came from. */
@Composable
private fun BoxScope.DrawerPanel(
    open: Boolean,
    motion: OverlayMotion,
    onDismiss: () -> Unit,
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    val style = DSTheme.component("navigationDrawer")
    val stroke = style.stroke("stroke")
    val flat = CornerSize(0.dp)
    val held = LocalInlineOverlay.current?.dragging == true
    val rest = if (held) DSTheme.size.touch else 0.dp
    val away = if (LocalLayoutDirection.current == LayoutDirection.Rtl) 1 else -1
    val dismiss by rememberUpdatedState(onDismiss)
    var pulled by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    val back = DSTheme.motion.standardSpec<Float>()
    LaunchedEffect(dragging, open) {
        if (!dragging && open) animate(pulled, 0f, animationSpec = back) { value, _ -> pulled = value.coerceAtLeast(0f) }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = minOf(WIDTH, maxWidth - DSTheme.size.touch)
        DSContainer(
            fill = dsFill("raised", stroke = stroke),
            shape = style.shape("radius").copy(topStart = flat, bottomStart = flat),
            modifier =
                Modifier
                    .width(width)
                    .fillMaxHeight()
                    .graphicsLayer {
                        val gone = (1f - motion.fraction).coerceAtLeast(0f)
                        translationX = away * (rest.toPx() + pulled + gone * (size.width - pulled).coerceAtLeast(0f))
                    }
                    // Its border shows at the side of the page only. The other lines lie outside the screen.
                    .outset(start = stroke, vertical = stroke)
                    .semantics {
                        paneTitle = title
                        dismiss {
                            dismiss()
                            true
                        }
                    }
                    // Taps on the panel must not reach the scrim.
                    .outsideTap {}
                    .pointerInput(away) {
                        awaitPull(
                            away = away,
                            onPull = {
                                dragging = true
                                pulled = it
                            },
                            onEnd = { far ->
                                if (far) dismiss()
                                dragging = false
                            },
                        )
                    }.focusGroup(),
            elevation = style.elevation("elevation"),
        ) {
            Column(
                Modifier
                    .padding(start = stroke, top = stroke, bottom = stroke)
                    .windowInsetsPadding(sideInsets())
                    .padding(vertical = DSTheme.space.sm),
                content = content,
            )
        }
    }
}

/**
 * Follows one finger that moves more towards the panel's own edge than up or down; [away] is 1 where that edge is at the right,
 * else -1. [onEnd] says whether it went past a quarter of the panel.
 */
private suspend fun PointerInputScope.awaitPull(
    away: Int,
    onPull: (Float) -> Unit,
    onEnd: (far: Boolean) -> Unit,
) = awaitEachGesture {
    val down = awaitFirstDown(requireUnconsumed = false)
    val near = NEAR.toPx()
    // The panel moves with the finger, so only the steps say how far that went.
    var moved = Offset.Zero
    var pulls = false
    while (true) {
        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
        if (change == null || !change.pressed) {
            if (pulls) change?.consume()
            if (pulls) onEnd(change != null && moved.x * away > size.width / 4f)
            return@awaitEachGesture
        }
        if (!pulls && change.isConsumed) return@awaitEachGesture
        moved += change.position - change.previousPosition
        val far = moved.x * away
        if (!pulls) {
            if (abs(moved.y) > near && abs(moved.y) >= far) return@awaitEachGesture
            if (far < near || far <= abs(moved.y)) continue
            pulls = true
        }
        change.consume()
        onPull(far.coerceAtLeast(0f))
    }
}

private val WIDTH = 320.dp

/** A finger moves this far before it is a drag. */
private val NEAR = 10.dp
