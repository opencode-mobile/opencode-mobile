package dev.opencode.designsystem.playground.pages

import androidx.compose.runtime.Composable
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSButtonSize
import dev.opencode.designsystem.components.actions.DSButtonWidth
import dev.opencode.designsystem.components.actions.DSIconButton
import dev.opencode.designsystem.components.actions.DSIconButtonEmphasis
import dev.opencode.designsystem.components.actions.DSIconButtonSize
import dev.opencode.designsystem.draw.DSForcedState
import dev.opencode.designsystem.draw.DSInteractionState
import dev.opencode.designsystem.playground.Section
import dev.opencode.designsystem.playground.Specimen
import dev.opencode.designsystem.playground.SpecimenRow
import dev.opencode.designsystem.spec.DSGlyph

val ActionsPages: PageMap =
    mapOf(
        "button" to { ButtonSpecimens() },
        "iconButton" to { IconButtonSpecimens() },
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
