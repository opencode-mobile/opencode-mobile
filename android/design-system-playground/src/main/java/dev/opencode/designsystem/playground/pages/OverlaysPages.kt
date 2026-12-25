package dev.opencode.designsystem.playground.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSIconButton
import dev.opencode.designsystem.components.navigation.DSForcedItem
import dev.opencode.designsystem.components.overlays.DSBottomSheet
import dev.opencode.designsystem.components.overlays.DSBottomSheetDetent
import dev.opencode.designsystem.components.overlays.DSDialog
import dev.opencode.designsystem.components.overlays.DSDialogKind
import dev.opencode.designsystem.components.overlays.DSInlineOverlays
import dev.opencode.designsystem.components.overlays.DSMenu
import dev.opencode.designsystem.components.overlays.DSMenuItem
import dev.opencode.designsystem.components.overlays.DSMenuItemKind
import dev.opencode.designsystem.components.overlays.DSOverlayAction
import dev.opencode.designsystem.components.overlays.DSTooltip
import dev.opencode.designsystem.components.overlays.DSTooltipEdge
import dev.opencode.designsystem.components.primitives.DSDivider
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.components.primitives.DSTextTone
import dev.opencode.designsystem.draw.DSInteractionState
import dev.opencode.designsystem.playground.Section
import dev.opencode.designsystem.playground.Specimen
import dev.opencode.designsystem.playground.SpecimenRow
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme

val OverlaysPages: PageMap =
    mapOf(
        "bottomSheet" to { BottomSheetSpecimens() },
        "dialog" to { DialogSpecimens() },
        "menu" to { MenuSpecimens() },
        "tooltip" to { TooltipSpecimens() },
    )

/** A button that opens the overlay [content] draws. */
@Composable
private fun Trigger(
    label: String,
    content: @Composable (open: Boolean, close: () -> Unit) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    DSButton(label, { open = true }, emphasis = DSButtonEmphasis.secondary)
    content(open) { open = false }
}

@Composable
private fun SampleSheet(
    detent: DSBottomSheetDetent,
    open: Boolean = true,
    close: () -> Unit = {},
) {
    DSBottomSheet(
        open = open,
        onDismiss = close,
        title = "Sort places",
        detent = detent,
        actions = listOf(DSOverlayAction("Done", onClick = close)),
    ) {
        val choices =
            listOf(
                "Nearest first" to "By walking time",
                "Newest first" to "By the day you saved it",
                "By name" to "A to Z",
            )
        Column(verticalArrangement = Arrangement.spacedBy(DSTheme.space.md)) {
            choices.forEachIndexed { index, (title, detail) ->
                if (index > 0) DSDivider()
                Column(verticalArrangement = Arrangement.spacedBy(DSTheme.space.xxs)) {
                    DSText(title)
                    DSText(detail, role = DSTextRole.caption, tone = DSTextTone.muted)
                }
            }
        }
    }
}

@Composable
private fun BottomSheetSpecimens() {
    Section("Closed", "Each button opens the real sheet.") {
        SpecimenRow {
            DSBottomSheetDetent.entries.forEach { detent ->
                Trigger("Open ${detent.name}") { open, close -> SampleSheet(detent, open, close) }
            }
        }
    }
    Section("Open") {
        DSBottomSheetDetent.entries.forEach { detent ->
            Specimen(detent.name) { ChromeFrame(height = 460.dp) { DSInlineOverlays { SampleSheet(detent) } } }
        }
        Specimen("dragging") {
            ChromeFrame(height = 460.dp) { DSInlineOverlays(sheetDragging = true) { SampleSheet(DSBottomSheetDetent.content) } }
        }
    }
}

@Composable
private fun SampleDialog(
    kind: DSDialogKind,
    open: Boolean = true,
    close: () -> Unit = {},
) {
    fun action(
        label: String,
        emphasis: DSButtonEmphasis = DSButtonEmphasis.primary,
    ) = DSOverlayAction(label, emphasis, close)
    when (kind) {
        DSDialogKind.alert ->
            DSDialog(
                open = open,
                onDismiss = close,
                title = "Ferry cancelled",
                body = "The evening ferry does not run today. The next one leaves at seven tomorrow.",
                actions = listOf(action("OK")),
                kind = kind,
            )
        DSDialogKind.confirm ->
            DSDialog(
                open = open,
                onDismiss = close,
                title = "Leave without saving?",
                body = "The changes to this trip are not saved yet.",
                actions = listOf(action("Stay", DSButtonEmphasis.secondary), action("Leave")),
                kind = kind,
            )
        DSDialogKind.destructive ->
            DSDialog(
                open = open,
                onDismiss = close,
                title = "Delete this trip?",
                body = "Its route, notes and photos go with it. This cannot be undone.",
                actions = listOf(action("Cancel", DSButtonEmphasis.secondary), action("Delete", DSButtonEmphasis.danger)),
                kind = kind,
            )
    }
}

@Composable
private fun DialogSpecimens() {
    Section("Closed", "Each button opens the real dialog.") {
        SpecimenRow {
            DSDialogKind.entries.forEach { kind -> Trigger("Open ${kind.name}") { open, close -> SampleDialog(kind, open, close) } }
        }
    }
    Section("Open") {
        DSDialogKind.entries.forEach { kind ->
            Specimen(kind.name) { ChromeFrame(height = 460.dp) { DSInlineOverlays { SampleDialog(kind) } } }
        }
    }
}

@Composable
private fun menuSections(item: DSMenuItemKind): List<List<DSMenuItem>> {
    var sort by remember { mutableIntStateOf(0) }
    val icon = DSMenuItemKind.icon
    return when (item) {
        DSMenuItemKind.plain ->
            listOf(listOf(DSMenuItem("Rename"), DSMenuItem("Duplicate"), DSMenuItem("Move to folder")), listOf(DSMenuItem("Print")))
        DSMenuItemKind.icon ->
            listOf(
                listOf(
                    DSMenuItem("Rename", icon, DSGlyph.edit),
                    DSMenuItem("Duplicate", icon, DSGlyph.copy),
                    DSMenuItem("Move to folder", icon, DSGlyph.folder),
                ),
                listOf(DSMenuItem("Share", icon, DSGlyph.share)),
            )
        DSMenuItemKind.checked ->
            listOf(
                listOf("Nearest first", "Newest first", "By name").mapIndexed { index, label ->
                    DSMenuItem(label, item, checked = index == sort) { sort = index }
                },
            )
        DSMenuItemKind.danger ->
            listOf(
                listOf(DSMenuItem("Rename", icon, DSGlyph.edit), DSMenuItem("Share", icon, DSGlyph.share, enabled = false)),
                listOf(DSMenuItem("Delete", item, DSGlyph.trash)),
            )
    }
}

@Composable
private fun MenuSpecimens() {
    Section("Closed", "Each button opens the real menu.") {
        SpecimenRow {
            DSMenuItemKind.entries.forEach { item ->
                var open by remember { mutableStateOf(false) }
                DSMenu(open, { open = false }, menuSections(item)) {
                    DSButton("Open ${item.name}", { open = true }, emphasis = DSButtonEmphasis.secondary)
                }
            }
        }
    }
    Section("Open") {
        DSMenuItemKind.entries.forEach { item ->
            Specimen(
                if (item ==
                    DSMenuItemKind.danger
                ) {
                    "danger, one disabled"
                } else {
                    item.name
                },
            ) { OpenMenu(item) }
        }
        Specimen("pressed") { DSForcedItem(1, DSInteractionState.pressed) { OpenMenu(DSMenuItemKind.plain) } }
        Specimen("focused") { DSForcedItem(1, DSInteractionState.focused) { OpenMenu(DSMenuItemKind.plain) } }
    }
}

@Composable
private fun OpenMenu(item: DSMenuItemKind) {
    ChromeFrame(height = 370.dp) {
        DSInlineOverlays {
            DSMenu(
                open = true,
                onDismiss = {},
                sections = menuSections(item),
                modifier = Modifier.align(Alignment.TopEnd).padding(top = DSTheme.size.controlLg + DSTheme.space.lg),
            ) {}
        }
    }
}

@Composable
private fun TooltipSpecimens() {
    Section("Hidden", "Long press the button, or reach it with a pointer or the keyboard.") {
        SpecimenRow {
            DSTooltipEdge.entries.forEach { edge -> Specimen(edge.name) { SampleTooltip(edge) } }
        }
    }
    Section("Shown") {
        DSTooltipEdge.entries.forEach { edge ->
            Specimen(edge.name) {
                ChromeFrame(height = 150.dp, page = {}) {
                    Column(Modifier.align(Alignment.Center)) { DSInlineOverlays { SampleTooltip(edge) } }
                }
            }
        }
    }
}

@Composable
private fun SampleTooltip(edge: DSTooltipEdge) {
    DSTooltip("Mark as favourite", edge = edge) { DSIconButton(DSGlyph.star, "Favourite", {}) }
}
