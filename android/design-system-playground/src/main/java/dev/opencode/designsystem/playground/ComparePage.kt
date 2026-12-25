package dev.opencode.designsystem.playground

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSButtonWidth
import dev.opencode.designsystem.components.actions.DSIconButton
import dev.opencode.designsystem.components.actions.DSIconButtonEmphasis
import dev.opencode.designsystem.components.feedback.DSSpinner
import dev.opencode.designsystem.components.layout.dsFullBleed
import dev.opencode.designsystem.components.primitives.DSDivider
import dev.opencode.designsystem.components.primitives.DSIcon
import dev.opencode.designsystem.components.primitives.DSIconTone
import dev.opencode.designsystem.components.primitives.DSSurface
import dev.opencode.designsystem.components.primitives.DSSurfaceLevel
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.components.primitives.DSTextTone
import dev.opencode.designsystem.playground.pages.specimensFor
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.theme.DSTheme

/** The same block in every style, the selected one first: the overview, or the specimens of component [id]. */
@Composable
fun ComparePage(
    id: String?,
    library: DSLibrary,
) {
    val current = DSTheme.style
    val currentTheme = DSTheme.colorTheme.id
    val dark = DSTheme.isDark
    val specimens = id?.let(library.catalog::component)?.let(::specimensFor)
    val styles = listOf(current) + (library.styles - current)
    Row(
        Modifier
            .dsFullBleed()
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .horizontalScroll(rememberScrollState())
            .height(IntrinsicSize.Max),
    ) {
        styles.forEach { style ->
            DSTheme(style, currentTheme.takeIf { style == current }, dark) {
                Column(
                    modifier =
                        Modifier
                            .width(COLUMN)
                            .fillMaxHeight()
                            .background(DSTheme.colors.bg)
                            .padding(DSTheme.space.screen),
                    verticalArrangement = Arrangement.spacedBy(DSTheme.space.lg),
                ) {
                    DSText(style.name, role = DSTextRole.overline, tone = DSTextTone.accent)
                    if (specimens == null) Overview() else specimens()
                }
            }
        }
    }
}

@Composable
private fun Overview() {
    DSText("Morning walk", role = DSTextRole.display)
    DSText("Three stops along the river, about forty minutes at an easy pace.", tone = DSTextTone.muted)
    DSSurface(Modifier.fillMaxWidth(), DSSurfaceLevel.raised) {
        Column(Modifier.padding(DSTheme.space.lg), verticalArrangement = Arrangement.spacedBy(DSTheme.space.md)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(DSTheme.space.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DSIcon(DSGlyph.pin, tone = DSIconTone.accent)
                DSText("Old bridge", Modifier.weight(1f), role = DSTextRole.heading)
                DSText("1.2 km", role = DSTextRole.caption, tone = DSTextTone.muted)
            }
            DSDivider()
            DSText("Best light before nine.")
        }
    }
    DSButton("Start walk", {}, width = DSButtonWidth.fill, leadingIcon = DSGlyph.play)
    DSButton("Save for later", {}, emphasis = DSButtonEmphasis.secondary, width = DSButtonWidth.fill)
    DSButton("Delete", {}, emphasis = DSButtonEmphasis.danger, width = DSButtonWidth.fill)
    DSButton("Not now", {}, emphasis = DSButtonEmphasis.tertiary)
    Row(
        horizontalArrangement = Arrangement.spacedBy(DSTheme.space.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DSIconButton(DSGlyph.heart, "Favourite", {}, emphasis = DSIconButtonEmphasis.primary)
        DSIconButton(DSGlyph.share, "Share", {})
        DSIconButton(DSGlyph.more, "More", {}, emphasis = DSIconButtonEmphasis.tertiary)
        DSSpinner()
    }
    DSSurface(Modifier.fillMaxWidth(), DSSurfaceLevel.inverse) {
        DSText("Route saved", Modifier.padding(DSTheme.space.lg), role = DSTextRole.label)
    }
}

/** Wide enough for a phone-like column, narrow enough that the next style shows. */
private val COLUMN = 300.dp
