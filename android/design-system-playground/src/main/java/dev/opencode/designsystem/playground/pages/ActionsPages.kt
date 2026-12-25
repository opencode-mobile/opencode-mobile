package dev.opencode.designsystem.playground.pages

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import dev.opencode.designsystem.components.actions.DSActionTile
import dev.opencode.designsystem.components.actions.DSActionTileLayout
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSButtonGroup
import dev.opencode.designsystem.components.actions.DSButtonGroupAxis
import dev.opencode.designsystem.components.actions.DSButtonGroupDistribution
import dev.opencode.designsystem.components.actions.DSButtonGroupItem
import dev.opencode.designsystem.components.actions.DSButtonSize
import dev.opencode.designsystem.components.actions.DSButtonWidth
import dev.opencode.designsystem.components.actions.DSFloatingActionButton
import dev.opencode.designsystem.components.actions.DSFloatingActionButtonLabel
import dev.opencode.designsystem.components.actions.DSFloatingActionButtonSize
import dev.opencode.designsystem.components.actions.DSIconButton
import dev.opencode.designsystem.components.actions.DSIconButtonEmphasis
import dev.opencode.designsystem.components.actions.DSIconButtonSize
import dev.opencode.designsystem.components.actions.DSLink
import dev.opencode.designsystem.components.actions.DSLinkPlacement
import dev.opencode.designsystem.components.actions.DSSplitButton
import dev.opencode.designsystem.components.actions.DSSplitButtonEmphasis
import dev.opencode.designsystem.draw.DSForcedState
import dev.opencode.designsystem.draw.DSInteractionState
import dev.opencode.designsystem.playground.Section
import dev.opencode.designsystem.playground.SettingSection
import dev.opencode.designsystem.playground.Specimen
import dev.opencode.designsystem.playground.SpecimenRow
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme

val ActionsPages: PageMap =
    mapOf(
        "button" to { ButtonSpecimens() },
        "iconButton" to { IconButtonSpecimens() },
        "buttonGroup" to { ButtonGroupSpecimens() },
        "splitButton" to { SplitButtonSpecimens() },
        "fab" to { FloatingActionButtonSpecimens() },
        "link" to { LinkSpecimens() },
        "actionTile" to { ActionTileSpecimens() },
    )

@Composable
private fun ButtonSpecimens() {
    DSButtonEmphasis.entries.forEach { emphasis ->
        Section(emphasis.name) {
            SpecimenRow {
                DSInteractionState.entries.forEach { state ->
                    Specimen(state.name) { DSForcedState(state) { DSButton("Continue", {}, emphasis = emphasis) } }
                }
                Specimen("disabled") { DSButton("Continue", {}, emphasis = emphasis, enabled = false) }
                Specimen("loading") { DSButton("Continue", {}, emphasis = emphasis, loading = true) }
            }
        }
    }
    Section("Size and icons") {
        SpecimenRow {
            DSButtonSize.entries.forEach { size ->
                Specimen(size.name) { DSButton("Send", {}, size = size, leadingIcon = DSGlyph.send) }
            }
            Specimen("trailing icon") {
                DSButton("Next", {}, emphasis = DSButtonEmphasis.secondary, trailingIcon = DSGlyph.arrowRight)
            }
        }
    }
    Section("Width") {
        DSButtonWidth.entries.forEach { width -> Specimen(width.name) { DSButton("Create account", {}, width = width) } }
    }
}

@Composable
private fun IconButtonSpecimens() {
    DSIconButtonEmphasis.entries.forEach { emphasis ->
        Section(emphasis.name) {
            SpecimenRow {
                DSInteractionState.entries.forEach { state ->
                    Specimen(state.name) { DSForcedState(state) { DSIconButton(DSGlyph.heart, "Favourite", {}, emphasis = emphasis) } }
                }
                Specimen("disabled") { DSIconButton(DSGlyph.heart, "Favourite", {}, emphasis = emphasis, enabled = false) }
                Specimen("loading") { DSIconButton(DSGlyph.heart, "Favourite", {}, emphasis = emphasis, loading = true) }
            }
        }
    }
    Section("Size") {
        SpecimenRow {
            DSIconButtonSize.entries.forEach { size ->
                Specimen(size.name) { DSIconButton(DSGlyph.settings, "Settings", {}, size = size) }
            }
        }
    }
}

@Composable
private fun ButtonGroupSpecimens() {
    val buttons = listOf(DSButtonGroupItem("Save", {}), DSButtonGroupItem("Discard", {}, DSButtonEmphasis.secondary))
    DSButtonGroupAxis.entries.forEach { axis ->
        Section(axis.name) {
            DSButtonGroupDistribution.entries.forEach { distribution ->
                Specimen(distribution.name) { DSButtonGroup(buttons, axis = axis, distribution = distribution) }
            }
        }
    }
    Section("Three buttons, compact") {
        DSButtonGroup(
            listOf("Day", "Week", "Month").map { DSButtonGroupItem(it, {}, DSButtonEmphasis.secondary) },
            size = DSButtonSize.compact,
        )
    }
}

@Composable
private fun SplitButtonSpecimens() {
    DSSplitButtonEmphasis.entries.forEach { emphasis ->
        Section(emphasis.name) {
            SpecimenRow {
                Specimen("enabled") {
                    var open by remember { mutableStateOf(false) }
                    DSSplitButton("Merge", {}, "More ways to merge", { open = !open }, emphasis = emphasis, menuOpen = open)
                }
                Specimen("pressed") {
                    DSForcedState(DSInteractionState.pressed) {
                        DSSplitButton("Merge", {}, "More ways to merge", {}, emphasis = emphasis)
                    }
                }
                Specimen("disabled") {
                    DSSplitButton("Merge", {}, "More ways to merge", {}, emphasis = emphasis, enabled = false)
                }
            }
        }
    }
}

@Composable
private fun FloatingActionButtonSpecimens() {
    DSFloatingActionButtonLabel.entries.forEach { label ->
        Section(label.name) {
            SpecimenRow {
                DSFloatingActionButtonSize.entries.forEach { size ->
                    Specimen(size.name) { DSFloatingActionButton(DSGlyph.plus, "New note", {}, size = size, label = label) }
                }
                listOf(DSInteractionState.pressed, DSInteractionState.focused).forEach { state ->
                    Specimen(state.name) {
                        DSForcedState(state) { DSFloatingActionButton(DSGlyph.plus, "New note", {}, label = label) }
                    }
                }
                Specimen("disabled") { DSFloatingActionButton(DSGlyph.plus, "New note", {}, label = label, enabled = false) }
            }
        }
    }
    Section("Extended, no glyph") {
        DSFloatingActionButton(
            glyph = null,
            labelContent = "New note",
            onClick = {},
            size = DSFloatingActionButtonSize.small,
            label = DSFloatingActionButtonLabel.extended,
        )
    }
    SettingSection("fab", "color") { DSFloatingActionButton(DSGlyph.plus, "New note", {}) }
}

@Composable
private fun LinkSpecimens() {
    Section(DSLinkPlacement.standalone.name) {
        SpecimenRow {
            DSInteractionState.entries.forEach { state ->
                Specimen(state.name) { DSForcedState(state) { DSLink("Read the guide", {}) } }
            }
            Specimen("disabled") { DSLink("Read the guide", {}, enabled = false) }
            Specimen("visited") { DSLink("Read the guide", {}, visited = true) }
            Specimen("trailing icon") { DSLink("Read the guide", {}, trailingIcon = DSGlyph.externalLink) }
        }
    }
    Section(DSLinkPlacement.inline.name) {
        DSInteractionState.entries.forEach { state ->
            Specimen(state.name) { DSForcedState(state) { SentenceLink() } }
        }
        Specimen("disabled") { SentenceLink(enabled = false) }
        Specimen("visited") { SentenceLink(visited = true) }
        Specimen("trailing icon") { SentenceLink(trailingIcon = DSGlyph.externalLink) }
    }
}

@Composable
private fun SentenceLink(
    enabled: Boolean = true,
    visited: Boolean = false,
    trailingIcon: DSGlyph? = null,
) {
    DSLink(
        label = "Check the timetable",
        onClick = {},
        placement = DSLinkPlacement.inline,
        before = "Trains fill up early in summer. ",
        after = " a day ahead and keep a seat by the window.",
        trailingIcon = trailingIcon,
        enabled = enabled,
        visited = visited,
    )
}

@Composable
private fun ActionTileSpecimens() {
    DSActionTileLayout.entries.forEach { layout ->
        val width = Modifier.width(DSTheme.size.row * if (layout == DSActionTileLayout.inline) 4f else 2.7f)
        Section(layout.name) {
            SpecimenRow {
                Specimen("enabled") {
                    var selected by remember { mutableStateOf(false) }
                    DSActionTile(DSGlyph.camera, "Scan a page", { selected = !selected }, width, layout, "Uses the camera", selected)
                }
                Specimen("pressed") {
                    DSForcedState(DSInteractionState.pressed) {
                        DSActionTile(DSGlyph.camera, "Scan a page", {}, width, layout, "Uses the camera")
                    }
                }
                Specimen("selected") {
                    DSActionTile(DSGlyph.bookmark, "Saved", {}, width, layout, "12 places", selected = true)
                }
                Specimen("disabled") {
                    DSActionTile(DSGlyph.camera, "Scan a page", {}, width, layout, "Uses the camera", enabled = false)
                }
            }
        }
    }
}
