package dev.opencode.designsystem.components.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import dev.opencode.designsystem.components.inputs.ForcedStateFor
import dev.opencode.designsystem.components.overlays.DSMenu
import dev.opencode.designsystem.components.overlays.DSMenuItem
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSPressable
import dev.opencode.designsystem.draw.cased
import dev.opencode.designsystem.draw.claimFocus
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.saysItsWidth
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.dsShape

/**
 * The way to where the person is: the names of the places from the top down, in [items], the last of them the current one. The
 * others call [onSelect] with their index. When the line is too short, those between the first and the last go into a menu behind
 * a button, which a screen reader calls [moreLabel]; with [collapsed] they always do.
 */
@Composable
fun DSBreadcrumbs(
    items: List<String>,
    onSelect: (Int) -> Unit,
    accessibilityLabel: String,
    moreLabel: String,
    modifier: Modifier = Modifier,
    collapsed: Boolean = false,
) {
    val style = DSTheme.component("breadcrumbs")
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .semantics {
                isTraversalGroup = true
                contentDescription = accessibilityLabel
            }.saysItsWidth(DSTheme.size.touch * 3),
    ) {
        val room = constraints.maxWidth
        val firstMost = maxWidth * FIRST_PART
        val fit = pathFit(items, style, room, collapsed)
        val short = fit != PathFit.Whole && items.size > 2
        val places = remember(items) { items.map { FocusRequester() } }
        val more = remember { FocusRequester() }
        var focused by remember { mutableStateOf<Int?>(null) }
        // Read before the places that go are taken out, which drops their focus.
        val leaves = remember(short) { focused }
        LaunchedEffect(short) {
            if (leaves == null || leaves == 0) return@LaunchedEffect
            claimFocus()
            if (short) more.requestFocus() else places[1].requestFocus()
        }
        Row(Modifier.heightIn(min = DSTheme.size.controlSm), verticalAlignment = Alignment.CenterVertically) {
            val step: @Composable (Int, Modifier) -> Unit = { index, width ->
                ForcedStateFor(index == 0) {
                    Step(
                        color = style.stepColor(),
                        onClick = { onSelect(index) },
                        modifier =
                            width
                                .focusRequester(places[index])
                                .onFocusChanged {
                                    if (it.isFocused) {
                                        focused = index
                                    } else if (focused == index) {
                                        focused = null
                                    }
                                },
                    ) { DSLabel(items[index], style.text("text"), maxLines = 1) }
                }
                Between(style)
            }
            items.dropLast(1).indices.forEach { index ->
                if (index == 0) {
                    val most = if (fit == PathFit.Cut) Modifier.widthIn(max = firstMost) else Modifier
                    step(0, most)
                    if (short) {
                        MoreSteps(style, items, moreLabel, more, onSelect) { focused = if (it) MORE else null }
                        Between(style)
                    }
                } else if (!short) {
                    step(index, Modifier)
                }
            }
            items.lastOrNull()?.let {
                DSLabel(
                    text = it,
                    type = style.text("text"),
                    modifier = Modifier.weight(1f, fill = false).semantics { selected = true },
                    color = DSTheme.colors.text,
                    maxLines = 1,
                )
            }
        }
    }
}

/** How a path takes its line: all its places, the first and the last whole, or those two cut. */
internal enum class PathFit { Whole, Short, Cut }

/**
 * The first form that fits in [room]: [places] are the widths of the names, [between] of a separator with its gaps, and [more] of
 * the button in place of the middle ones. With [collapsed] the middle ones go at any width.
 */
internal fun pathFit(
    places: List<Int>,
    between: Int,
    more: Int,
    room: Int,
    collapsed: Boolean,
): PathFit {
    val whole = places.sum() + between * (places.size - 1)
    if (whole <= room && !(collapsed && places.size > 2)) return PathFit.Whole
    if (places.size <= 2) return PathFit.Cut
    return if (places.first() + places.last() + more + between * 2 <= room) PathFit.Short else PathFit.Cut
}

@Composable
private fun pathFit(
    items: List<String>,
    style: DSComponentStyle,
    room: Int,
    collapsed: Boolean,
): PathFit {
    val type = style.text("text")
    val measurer = rememberTextMeasurer()
    val names = items.map { type.cased(it) }
    val icon = DSTheme.size.iconSm
    val gap = style.space("gap")
    val separator = style.separator()
    val density = LocalDensity.current
    return remember(names, type, icon, gap, separator, density, room, collapsed) {
        fun width(words: String) = measurer.measure(words, type.text, softWrap = false, maxLines = 1, density = density).size.width
        with(density) {
            val mark = separator?.let(::width) ?: icon.roundToPx()
            pathFit(names.map(::width), mark + 2 * gap.roundToPx(), icon.roundToPx(), room, collapsed)
        }
    }
}

/** The character between two places, or null for a chevron. */
private fun DSComponentStyle.separator(): String? =
    when (option("separator")) {
        "slash" -> "/"
        "dot" -> "·"
        else -> null
    }

@Composable
private fun DSComponentStyle.stepColor(): Color = if (option("color") == "accent") DSTheme.colors.accentText else DSTheme.colors.textMuted

@Composable
private fun Between(style: DSComponentStyle) =
    Box(Modifier.padding(horizontal = style.space("gap")).clearAndSetSemantics {}, Alignment.Center) {
        val color = DSTheme.colors.textSubtle
        val mark = style.separator()
        if (mark ==
            null
        ) {
            DSGlyphMark(DSGlyph.chevronRight, DSTheme.size.iconSm, color = color)
        } else {
            DSLabel(mark, style.text("text"), color = color)
        }
    }

@Composable
private fun Step(
    color: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) = DSPressable(onClick, dsFill("ghost").copy(content = color), dsShape(DSTheme.shape.xs), modifier) { content() }

/** The places between the first and the last, behind one button. */
@Composable
private fun MoreSteps(
    style: DSComponentStyle,
    items: List<String>,
    label: String,
    focus: FocusRequester,
    onSelect: (Int) -> Unit,
    onFocus: (Boolean) -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    val between =
        items.indices
            .toList()
            .drop(1)
            .dropLast(1)
    DSMenu(
        open = open,
        onDismiss = { open = false },
        sections = listOf(between.map { DSMenuItem(items[it]) { onSelect(it) } }),
        accessibilityLabel = label,
    ) {
        ForcedStateFor(false) {
            Step(
                color = style.stepColor(),
                onClick = { open = true },
                modifier =
                    Modifier
                        .focusRequester(focus)
                        .onFocusChanged { onFocus(it.isFocused) }
                        .semantics { contentDescription = label },
            ) { DSGlyphMark(DSGlyph.more, DSTheme.size.iconSm) }
        }
    }
}

/** Where the focus is when it is on the button for the places between. */
private const val MORE = -1

/** The first place gives way down to this part of the line. */
private const val FIRST_PART = 0.45f
