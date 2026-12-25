package dev.opencode.designsystem.components.inputs

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.dsContainer
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.rememberDSPress
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.dsShape

/** Where a select's trigger is on the screen. */
@Stable
internal class SelectAnchor {
    var bounds by mutableStateOf(IntRect.Zero)
}

internal fun Modifier.selectAnchor(anchor: SelectAnchor): Modifier =
    onGloballyPositioned { anchor.bounds = IntRect(it.positionOnScreen().round(), it.size) }

/** The narrowest menu a chip opens. */
@Composable
internal fun selectMenuMinWidth(): Dp = DSTheme.size.touch * MENU_TOUCHES

/**
 * A window over the whole screen with the menu below the anchor, or above when there is no room. The window is larger
 * than the menu so that the menu's shadow is not cut off. [wide] gives the menu the anchor's width.
 */
@Composable
internal fun SelectPopup(
    anchor: SelectAnchor,
    wide: Boolean,
    onDismiss: () -> Unit,
    menu: @Composable (Modifier) -> Unit,
) {
    val gap = DSTheme.space.xs
    val minWidth = selectMenuMinWidth()
    var origin by remember { mutableStateOf<Offset?>(null) }
    Popup(
        popupPositionProvider = WindowOrigin,
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true, clippingEnabled = false),
    ) {
        Layout(
            content = { menu(Modifier) },
            modifier =
                Modifier
                    .fillMaxSize()
                    .onGloballyPositioned { origin = it.positionOnScreen() }
                    .pointerInput(onDismiss) { detectTapGestures { onDismiss() } },
        ) { measurables, constraints ->
            val width = constraints.maxWidth
            val height = constraints.maxHeight
            val least = if (wide) anchor.bounds.width else maxOf(anchor.bounds.width, minWidth.roundToPx())
            val placed =
                measurables.first().measure(
                    Constraints(
                        minWidth = least.coerceAtMost(width),
                        maxWidth = if (wide) least.coerceAtMost(width) else width,
                        maxHeight = height / 2,
                    ),
                )
            layout(width, height) {
                val window = origin?.round() ?: return@layout
                val at = anchor.bounds.translate(-window)
                val start = if (layoutDirection == LayoutDirection.Ltr) at.left else at.right - placed.width
                val below = at.bottom + gap.roundToPx()
                val above = at.top - gap.roundToPx() - placed.height
                placed.place(
                    x = start.coerceIn(0, width - placed.width),
                    y = if (below + placed.height <= height || above < 0) below else above,
                )
            }
        }
    }
}

private object WindowOrigin : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset = IntOffset.Zero
}

/** A minimal menu with the settings of `menu`, for Select only. App code uses `DSMenu`. */
@Composable
internal fun SelectMenu(
    options: List<String>,
    value: String?,
    modifier: Modifier = Modifier,
    /** False when it is drawn in a page, which already scrolls and keeps its own focus. */
    floating: Boolean = true,
    onPick: (String) -> Unit,
) {
    val style = DSTheme.component("menu")
    val stroke = style.stroke("stroke")
    val inset = DSTheme.space.xs
    val itemShape = dsShape((style.radius("radius") - inset).coerceAtLeast(0.dp))
    val first = remember { FocusRequester() }
    if (floating && options.isNotEmpty()) LaunchedEffect(Unit) { first.requestFocus() }
    val start = options.indexOf(value).coerceAtLeast(0)
    Column(
        modifier
            .dsContainer(dsFill("raised", stroke = stroke), style.shape("radius"), style.elevation("elevation"))
            .padding(stroke + inset)
            .then(if (floating) Modifier.verticalScroll(rememberScrollState()) else Modifier)
            .width(IntrinsicSize.Max)
            .selectableGroup(),
    ) {
        options.forEachIndexed { index, option ->
            val press = rememberDSPress()
            val chosen = option == value
            val content = DSTheme.colors.text
            Row(
                modifier =
                    Modifier
                        .then(if (index == start) Modifier.focusRequester(first) else Modifier)
                        .semantics { selected = chosen }
                        .innerPressable(press, { onPick(option) }, itemShape, role = null)
                        .dsContainer(dsFill("ghost"), itemShape, press = press)
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = style.size("itemHeight"))
                        .padding(horizontal = DSTheme.space.md, vertical = DSTheme.space.xxs),
                horizontalArrangement = Arrangement.spacedBy(DSTheme.space.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DSLabel(option, style.text("text"), Modifier.weight(1f), content)
                val icon = DSTheme.size.iconSm
                if (chosen) DSGlyphMark(DSGlyph.check, icon, color = content) else Spacer(Modifier.size(icon))
            }
        }
    }
}

/** A chip's menu is at least this many touch sizes wide. */
private const val MENU_TOUCHES = 4
