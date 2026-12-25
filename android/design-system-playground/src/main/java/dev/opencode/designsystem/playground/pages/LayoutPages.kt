package dev.opencode.designsystem.playground.pages

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSButtonSize
import dev.opencode.designsystem.components.actions.DSButtonWidth
import dev.opencode.designsystem.components.actions.DSFloatingActionButton
import dev.opencode.designsystem.components.actions.DSIconButton
import dev.opencode.designsystem.components.actions.DSIconButtonEmphasis
import dev.opencode.designsystem.components.layout.DSBottomFade
import dev.opencode.designsystem.components.layout.DSFlowLayout
import dev.opencode.designsystem.components.layout.DSGrid
import dev.opencode.designsystem.components.layout.DSGridColumns
import dev.opencode.designsystem.components.layout.DSReadableColumn
import dev.opencode.designsystem.components.layout.DSReadableColumnWidth
import dev.opencode.designsystem.components.layout.DSScreenScaffold
import dev.opencode.designsystem.components.primitives.DSSurface
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.playground.Section
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.dsShape

val LayoutPages: PageMap =
    mapOf(
        "screenScaffold" to { ScreenScaffoldSpecimens() },
        "readableColumn" to { ReadableColumnSpecimens() },
        "flowLayout" to { FlowLayoutSpecimens() },
        "grid" to { GridSpecimens() },
        "bottomFade" to { BottomFadeSpecimens() },
    )

@Composable
private fun ScreenScaffoldSpecimens() {
    Section("Every slot", "The phone's outline belongs to the specimen, not to the component.") {
        PhoneFrame {
            DSScreenScaffold(
                topBar = {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = DSTheme.space.screen, vertical = DSTheme.space.md),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        DSText("Packing list", Modifier.weight(1f), role = DSTextRole.title, isHeading = true)
                        DSIconButton(DSGlyph.search, "Search", {}, emphasis = DSIconButtonEmphasis.tertiary)
                    }
                },
                bottomBar = {
                    Box(Modifier.padding(horizontal = DSTheme.space.screen, vertical = DSTheme.space.md)) {
                        DSButton("Share list", {}, width = DSButtonWidth.fill)
                    }
                },
                floating = { DSFloatingActionButton(DSGlyph.plus, "Add item", {}) },
            ) { Notes() }
        }
    }
    Section("Content only") { PhoneFrame { DSScreenScaffold { Notes() } } }
}

@Composable
private fun PhoneFrame(screen: @Composable () -> Unit) {
    val shape = dsShape(DSTheme.shape.xl)
    Box(
        Modifier
            .widthIn(max = DSTheme.size.touch * 8)
            .aspectRatio(9f / 17f)
            .clip(shape)
            .border(DSTheme.stroke.thick, DSTheme.colors.borderStrong, shape),
    ) { screen() }
}

@Composable
private fun ReadableColumnSpecimens() {
    DSReadableColumnWidth.entries.forEach { width ->
        Section(width.name) {
            DSReadableColumn(width = width) {
                DSText(
                    "The path follows the shore for an hour, then climbs through pines to a flat rock where the whole bay " +
                        "opens up. Stop there. The light is best just before six.",
                )
            }
        }
    }
}

@Composable
private fun FlowLayoutSpecimens() {
    Section("Wraps to the width") {
        DSFlowLayout {
            listOf("Beach", "Mountains", "Quiet", "Near a station", "Dogs welcome", "Open all year", "Showers").forEach { label ->
                DSButton(label, {}, emphasis = DSButtonEmphasis.secondary, size = DSButtonSize.compact)
            }
        }
    }
}

@Composable
private fun GridSpecimens() {
    DSGridColumns.entries.forEach { columns ->
        Section(columns.name) {
            DSGrid(columns = columns) { listOf("One", "Two", "Three", "Four", "Five", "Six").forEach { Cell(it) } }
        }
    }
}

@Composable
private fun BottomFadeSpecimens() {
    Section("Over scrolling content") {
        Box(Modifier.height(DSTheme.size.row * 4)) {
            Column(Modifier.verticalScroll(rememberScrollState())) { Notes() }
            DSBottomFade(Modifier.align(Alignment.BottomCenter))
        }
    }
}

@Composable
private fun Notes() {
    val notes =
        listOf(
            "Pack the small tent",
            "Book the early train",
            "Charge the camera",
            "Fill two bottles",
            "Check the tide table",
            "Bring a paper map",
            "Call the campsite",
            "Leave the key next door",
        )
    Column(verticalArrangement = Arrangement.spacedBy(DSTheme.space.sm)) { notes.forEach { Cell(it) } }
}

@Composable
private fun Cell(text: String) {
    DSSurface(Modifier.fillMaxWidth()) { DSText(text, Modifier.padding(DSTheme.space.lg), role = DSTextRole.label) }
}
