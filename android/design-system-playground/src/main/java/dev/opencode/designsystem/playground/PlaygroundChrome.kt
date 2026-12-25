package dev.opencode.designsystem.playground

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSButtonSize
import dev.opencode.designsystem.components.inputs.DSChip
import dev.opencode.designsystem.components.inputs.DSChips
import dev.opencode.designsystem.components.inputs.DSSelect
import dev.opencode.designsystem.components.inputs.DSSelectShape
import dev.opencode.designsystem.components.lists.DSListItem
import dev.opencode.designsystem.components.lists.DSListItemLines
import dev.opencode.designsystem.components.lists.DSListItemTrailing
import dev.opencode.designsystem.components.navigation.DSTabBar
import dev.opencode.designsystem.components.navigation.DSTabBarItem
import dev.opencode.designsystem.components.navigation.DSTopBar
import dev.opencode.designsystem.components.navigation.DSTopBarLeading
import dev.opencode.designsystem.components.primitives.DSDivider
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.components.primitives.DSTextTone
import dev.opencode.designsystem.spec.DSColorTheme
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.spec.DSStyle
import dev.opencode.designsystem.theme.DSTheme

// The playground's own bars and rows. They are library components, so they restyle with the style.

/** The style, theme and mode the playground draws in, and what its controls do with them. */
class PlaygroundLook(
    val library: DSLibrary,
    val style: DSStyle,
    val themeId: String?,
    val dark: Boolean,
    val onStyle: (String) -> Unit,
    val onTheme: (String) -> Unit,
    val onDark: (Boolean) -> Unit,
) {
    /** The theme [style] draws in. An id from another style falls back to the first. */
    val theme: DSColorTheme = style.theme(themeId)

    /** Changes when anything about the look does. */
    val key: String = "${style.id} ${theme.id} $dark"
}

/**
 * The playground's own bar: the page's [title], the theme, the mode and, on a sample screen, Reset; below them the styles.
 * Each is named and one tap away. [ruled] draws a line under it.
 */
@Composable
fun PlaygroundTopBar(
    title: String?,
    look: PlaygroundLook,
    ruled: Boolean,
    onBack: (() -> Unit)?,
    onReset: (() -> Unit)? = null,
) {
    Column(Modifier.background(DSTheme.colors.bg)) {
        DSTopBar(
            title = title,
            leading = if (onBack == null) DSTopBarLeading.none else DSTopBarLeading.back,
            onLeading = { onBack?.invoke() },
            leadingLabel = "Back",
            actionsContent = {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(DSTheme.space.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ThemeSelect(look)
                    ControlButton(
                        if (look.dark) "Dark" else "Light",
                        if (look.dark) DSGlyph.moon else DSGlyph.sun,
                    ) { look.onDark(!look.dark) }
                    onReset?.let { ControlButton("Reset", DSGlyph.refresh, it) }
                }
            },
        )
        DSChips(
            items = look.library.styles.map { DSChip(it.name) },
            modifier = Modifier.padding(bottom = DSTheme.space.sm),
            selected = setOf(look.library.styles.indexOfFirst { it.id == look.style.id }),
            onSelectedChange = { picked -> look.onStyle(look.library.styles[picked.first()].id) },
            accessibilityLabel = "Style",
            scrollInset = DSTheme.space.screen,
        )
        // Always there, so the page does not move when the line shows.
        DSDivider(Modifier.alpha(if (ruled) 1f else 0f))
    }
}

@Composable
private fun ThemeSelect(look: PlaygroundLook) {
    val themes = look.style.themes
    if (themes.size < 2) return
    DSSelect(
        options = themes.map { it.name },
        value = look.theme.name,
        onValueChange = { name -> look.onTheme(themes.first { it.name == name }.id) },
        shape = DSSelectShape.chip,
        accessibilityLabel = "Theme",
    )
}

@Composable
private fun ControlButton(
    label: String,
    glyph: DSGlyph,
    onClick: () -> Unit,
) = DSButton(label, onClick, emphasis = DSButtonEmphasis.secondary, size = DSButtonSize.compact, leadingIcon = glyph)

@Composable
fun AreaBar(
    current: PlaygroundArea,
    onArea: (PlaygroundArea) -> Unit,
) {
    val glyphs =
        mapOf(
            PlaygroundArea.Foundations to DSGlyph.palette,
            PlaygroundArea.Components to DSGlyph.grid,
            PlaygroundArea.Screens to DSGlyph.image,
            PlaygroundArea.Compare to DSGlyph.sliders,
        )
    DSTabBar(
        items = PlaygroundArea.entries.map { DSTabBarItem(glyphs.getValue(it), it.title) },
        selected = current.ordinal,
        onSelect = { onArea(PlaygroundArea.entries[it]) },
    )
}

/** A page's column. The scaffold around it scrolls and brings the page margins. */
@Composable
fun PageColumn(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(DSTheme.space.lg), content = content)
}

/** A titled block of a page. */
@Composable
fun Section(
    title: String,
    hint: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxWidth().keptInView(), verticalArrangement = Arrangement.spacedBy(DSTheme.space.md)) {
        Column {
            DSText(title, role = DSTextRole.heading, isHeading = true)
            hint?.let { DSText(it, role = DSTextRole.caption, tone = DSTextTone.muted) }
        }
        content()
        Spacer(Modifier.height(DSTheme.space.sm))
    }
}

/** A row that opens a page, for a List Group. */
@Composable
fun LinkRow(
    title: String,
    summary: String,
    trailing: String? = null,
    lines: DSListItemLines = DSListItemLines.two,
    onClick: () -> Unit,
) {
    DSListItem(
        title = title,
        subtitle = summary,
        lines = lines,
        trailing = if (trailing == null) DSListItemTrailing.chevron else DSListItemTrailing.value,
        trailingValue = trailing,
        onClick = onClick,
    )
}
