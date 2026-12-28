package dev.opencode.designsystem.components.overlays

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import dev.opencode.designsystem.components.navigation.EdgePressable
import dev.opencode.designsystem.components.primitives.DSDivider
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.asGround
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.materialFill
import dev.opencode.designsystem.draw.rememberScrollStop
import dev.opencode.designsystem.draw.verticalScroll
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.dsShape

enum class DSMenuItemKind { plain, icon, checked, danger }

/** One row of a Menu. `icon` and `danger` show their [glyph]; `checked` is one of several choices, [checked] or not. */
class DSMenuItem(
    val label: String,
    val item: DSMenuItemKind = DSMenuItemKind.plain,
    val glyph: DSGlyph? = null,
    val checked: Boolean = false,
    val enabled: Boolean = true,
    val onClick: () -> Unit = {},
)

/**
 * A short list of actions that opens below [anchor], or above it when there is no room. Picking an item runs it and
 * then calls [onDismiss]; so do Back and a tap outside. A divider separates the [sections]. A screen reader says
 * [accessibilityLabel] when the menu opens.
 */
@Composable
fun DSMenu(
    open: Boolean,
    onDismiss: () -> Unit,
    sections: List<List<DSMenuItem>>,
    accessibilityLabel: String,
    modifier: Modifier = Modifier,
    matchAnchorWidth: Boolean = false,
    anchor: @Composable () -> Unit,
) {
    if (LocalInlineOverlay.current != null) {
        if (open) {
            MenuPanel(sections, onDismiss, accessibilityLabel, modifier.padding(horizontal = DSTheme.space.screen))
        } else {
            anchor()
        }
        return
    }
    val spot = remember { AnchorSpot() }
    Box(modifier.marks(spot), propagateMinConstraints = true) { anchor() }
    OverlayWindow(open, onDismiss, OverlaySpeed.Quick) { motion ->
        Box(Modifier.matchParentSize().outsideTap(onDismiss))
        AnchoredPlacement(
            spot = spot,
            gap = DSTheme.space.xs,
            margin = DSTheme.space.screen,
            modifier = Modifier.fillMaxSize().graphicsLayer { alpha = motion.opacity }.safeDrawingPadding(),
        ) {
            val width = spot.bounds?.takeIf { matchAnchorWidth }?.let { with(LocalDensity.current) { it.width.toDp() } }
            MenuPanel(sections, onDismiss, accessibilityLabel, if (width == null) Modifier else Modifier.width(width))
        }
    }
}

/** The rows of a Menu, or of a component that extends it, with the settings of [component]. */
@Composable
internal fun MenuPanel(
    sections: List<List<DSMenuItem>>,
    onDismiss: () -> Unit,
    accessibilityLabel: String,
    modifier: Modifier = Modifier,
    component: String = "menu",
) {
    val style = DSTheme.component(component)
    val stroke = style.stroke("stroke")
    val radius = style.radius("radius")
    // Square corners need no room above the first row.
    val inset = min(DSTheme.space.xs, radius)
    val window = LocalWindowInfo.current.containerDpSize
    val touch = DSTheme.size.touch
    val items = sections.flatten()
    val start = items.firstOrNull { it.checked && it.enabled } ?: items.firstOrNull { it.enabled }
    val focus = remember { FocusRequester() }
    val keyboard = LocalInputModeManager.current.inputMode == InputMode.Keyboard
    val inline = LocalInlineOverlay.current != null
    LaunchedEffect(Unit) { if (keyboard && !inline && start != null) focus.requestFocus() }

    DSContainer(
        fill = style.materialFill("material", dsFill("raised", stroke = stroke).asGround()),
        shape = style.shape("radius"),
        modifier =
            modifier
                .widthIn(min = touch * MIN_WIDTH_TOUCHES)
                .width(IntrinsicSize.Max)
                .semantics { if (accessibilityLabel.isNotEmpty()) paneTitle = accessibilityLabel }
                .outsideTap {},
        elevation = style.elevation("elevation"),
    ) {
        Column(
            Modifier
                .padding(stroke)
                .clip(dsShape((radius - stroke).coerceAtLeast(0.dp)))
                .heightIn(max = window.height * MAX_HEIGHT)
                .verticalScroll(rememberScrollStop())
                .padding(vertical = inset),
        ) {
            var index = 0
            sections.forEachIndexed { section, rows ->
                if (section > 0) DSDivider(Modifier.padding(vertical = inset))
                rows.forEach { item ->
                    MenuRow(
                        style = style,
                        item = item,
                        index = index++,
                        modifier = if (item === start) Modifier.focusRequester(focus) else Modifier,
                        onClick = {
                            item.onClick()
                            onDismiss()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun MenuRow(
    style: DSComponentStyle,
    item: DSMenuItem,
    index: Int,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val colors = DSTheme.colors
    val choice = item.item == DSMenuItemKind.checked
    EdgePressable(
        index = index,
        onClick = onClick,
        background = Color.Transparent,
        contentColor = if (item.item == DSMenuItemKind.danger) colors.dangerText else colors.text,
        shape = dsShape(DSTheme.shape.none),
        modifier = modifier.fillMaxWidth().then(if (choice) Modifier.semantics { selected = item.checked } else Modifier),
        enabled = item.enabled,
        role = if (choice) Role.RadioButton else Role.Button,
        destructive = item.item == DSMenuItemKind.danger,
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = maxOf(style.size("itemHeight"), DSTheme.size.touch))
                    .padding(horizontal = DSTheme.space.lg, vertical = DSTheme.space.xs),
            horizontalArrangement = Arrangement.spacedBy(DSTheme.space.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            item.glyph?.let { DSGlyphMark(it, DSTheme.size.iconMd) }
            DSLabel(item.label, style.text("text"), Modifier.weight(1f))
            if (choice) DSGlyphMark(DSGlyph.check, DSTheme.size.iconMd, Modifier.alpha(if (item.checked) 1f else 0f), colors.accentText)
        }
    }
}

private const val MIN_WIDTH_TOUCHES = 4.5f

/** Part of the window's height a menu takes before it scrolls. */
private const val MAX_HEIGHT = 0.6f
