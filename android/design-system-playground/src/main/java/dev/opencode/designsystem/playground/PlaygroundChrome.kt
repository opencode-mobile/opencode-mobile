package dev.opencode.designsystem.playground

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import dev.opencode.designsystem.components.inputs.DSChip
import dev.opencode.designsystem.components.inputs.DSChips
import dev.opencode.designsystem.components.lists.DSListItem
import dev.opencode.designsystem.components.lists.DSListItemLines
import dev.opencode.designsystem.components.lists.DSListItemTrailing
import dev.opencode.designsystem.components.navigation.DSBarAction
import dev.opencode.designsystem.components.navigation.DSTabBar
import dev.opencode.designsystem.components.navigation.DSTabBarItem
import dev.opencode.designsystem.components.navigation.DSTopBar
import dev.opencode.designsystem.components.navigation.DSTopBarLeading
import dev.opencode.designsystem.components.overlays.DSMenu
import dev.opencode.designsystem.components.overlays.DSMenuItem
import dev.opencode.designsystem.components.overlays.DSMenuItemKind
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.components.primitives.DSTextTone
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.theme.DSTheme

// The playground's own bars and rows. They are library components, so they restyle with the style.

/** The page's title, a menu for the colour theme and light or dark, and the styles to pick from. */
@Composable
fun PlaygroundTopBar(
    title: String,
    library: DSLibrary,
    mode: PlaygroundMode,
    scrolled: Boolean,
    onBack: (() -> Unit)?,
    onStyle: (String) -> Unit,
    onTheme: (String) -> Unit,
    onMode: (PlaygroundMode) -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val style = DSTheme.style
    val theme = DSTheme.colorTheme.id
    val themes =
        style.themes.map { DSMenuItem(it.name, DSMenuItemKind.checked, checked = it.id == theme) { onTheme(it.id) } }
    val modes =
        PlaygroundMode.entries.map { DSMenuItem(it.title, DSMenuItemKind.checked, checked = it == mode) { onMode(it) } }
    Column {
        DSTopBar(
            title = title,
            leading = if (onBack == null) DSTopBarLeading.none else DSTopBarLeading.back,
            onLeading = { onBack?.invoke() },
            leadingLabel = "Back",
            actions =
                listOf(
                    DSBarAction(
                        glyph = DSGlyph.palette,
                        label = "Theme and mode",
                        anchor = { button -> DSMenu(menuOpen, { menuOpen = false }, listOf(themes, modes), "Theme and mode") { button() } },
                    ) { menuOpen = true },
                ),
            scrolled = scrolled,
        )
        DSChips(
            items = library.styles.map { DSChip(it.name) },
            selected = setOf(library.styles.indexOfFirst { it.id == style.id }),
            onSelectedChange = { picked -> onStyle(library.styles[picked.first()].id) },
            accessibilityLabel = "Style",
            scrollInset = DSTheme.space.screen,
        )
    }
}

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
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(DSTheme.space.md)) {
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
