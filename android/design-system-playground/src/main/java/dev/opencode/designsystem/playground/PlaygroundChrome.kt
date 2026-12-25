package dev.opencode.designsystem.playground

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSButtonSize
import dev.opencode.designsystem.components.actions.DSIconButton
import dev.opencode.designsystem.components.actions.DSIconButtonEmphasis
import dev.opencode.designsystem.components.primitives.DSDivider
import dev.opencode.designsystem.components.primitives.DSIcon
import dev.opencode.designsystem.components.primitives.DSIconTone
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.components.primitives.DSTextTone
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.theme.DSTheme

// The playground's own bars and rows. They use library components and tokens, so they restyle with the style.

@Composable
fun PlaygroundTopBar(
    title: String,
    onBack: (() -> Unit)?,
    onLook: () -> Unit,
) {
    val screen = DSTheme.space.screen
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = screen).defaultMinSize(minHeight = DSTheme.size.row),
        horizontalArrangement = Arrangement.spacedBy(DSTheme.space.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        onBack?.let { DSIconButton(DSGlyph.arrowLeft, "Back", it, emphasis = DSIconButtonEmphasis.tertiary) }
        DSText(title, Modifier.weight(1f), role = DSTextRole.title, maxLines = 1, isHeading = true)
        DSIconButton(DSGlyph.palette, "Theme and mode", onLook)
    }
}

@Composable
fun StylePicker(
    library: DSLibrary,
    onStyle: (String) -> Unit,
) {
    val current = DSTheme.style.id
    ChoiceRow {
        library.styles.forEach { style -> Choice(style.name, style.id == current) { onStyle(style.id) } }
    }
}

/** The style's colour themes, then light, dark or system. */
@Composable
fun LookPicker(
    mode: PlaygroundMode,
    onTheme: (String) -> Unit,
    onMode: (PlaygroundMode) -> Unit,
) {
    val current = DSTheme.colorTheme.id
    ChoiceRow {
        DSTheme.style.themes.forEach { theme -> Choice(theme.name, theme.id == current) { onTheme(theme.id) } }
    }
    ChoiceRow {
        PlaygroundMode.entries.forEach { option -> Choice(option.title, option == mode) { onMode(option) } }
    }
}

@Composable
private fun ChoiceRow(choices: @Composable () -> Unit) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = DSTheme.space.screen, vertical = DSTheme.space.xs),
        horizontalArrangement = Arrangement.spacedBy(DSTheme.space.sm),
    ) { choices() }
}

/** Stands in for the library's chips until they exist. */
@Composable
private fun Choice(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val place = remember { BringIntoViewRequester() }
    LaunchedEffect(selected) { if (selected) place.bringIntoView() }
    DSButton(
        label = title,
        onClick = onClick,
        modifier = Modifier.bringIntoViewRequester(place).semantics { this.selected = selected },
        emphasis = if (selected) DSButtonEmphasis.primary else DSButtonEmphasis.secondary,
        size = DSButtonSize.compact,
    )
}

/** Stands in for the library's tab bar until it exists. */
@Composable
fun AreaBar(
    current: PlaygroundArea,
    onArea: (PlaygroundArea) -> Unit,
) {
    val icons =
        mapOf(
            PlaygroundArea.Foundations to DSGlyph.palette,
            PlaygroundArea.Components to DSGlyph.grid,
            PlaygroundArea.Screens to DSGlyph.image,
        )
    DSDivider()
    Row(Modifier.fillMaxWidth().background(DSTheme.colors.surface)) {
        PlaygroundArea.entries.forEach { area ->
            val selected = area == current
            Column(
                modifier =
                    Modifier
                        .weight(1f)
                        .clickable { onArea(area) }
                        .semantics(mergeDescendants = true) { this.selected = selected }
                        .defaultMinSize(minHeight = DSTheme.size.row)
                        .padding(DSTheme.space.sm),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(DSTheme.space.xs, Alignment.CenterVertically),
            ) {
                DSIcon(icons.getValue(area), tone = if (selected) DSIconTone.accent else DSIconTone.muted)
                DSText(
                    area.title,
                    role = DSTextRole.labelSmall,
                    tone = if (selected) DSTextTone.accent else DSTextTone.muted,
                    maxLines = 1,
                )
            }
        }
    }
}

/** A page's scrolling column with the page margins. */
@Composable
fun PageColumn(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = DSTheme.space.screen, vertical = DSTheme.space.lg),
        verticalArrangement = Arrangement.spacedBy(DSTheme.space.lg),
        content = content,
    )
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

/** A row that opens a page. Stands in for the library's list item until it exists. */
@Composable
fun LinkRow(
    title: String,
    summary: String,
    trailing: String? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .defaultMinSize(minHeight = DSTheme.size.row)
                .padding(vertical = DSTheme.space.sm),
        horizontalArrangement = Arrangement.spacedBy(DSTheme.space.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            DSText(title, role = DSTextRole.bodyStrong)
            DSText(summary, role = DSTextRole.caption, tone = DSTextTone.muted)
        }
        trailing?.let { DSText(it, role = DSTextRole.caption, tone = DSTextTone.subtle) }
        Box(Modifier.width(DSTheme.size.iconMd)) { DSIcon(DSGlyph.chevronRight, tone = DSIconTone.muted) }
    }
}
