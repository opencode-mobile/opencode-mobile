package dev.opencode.designsystem.playground.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import dev.opencode.designsystem.components.primitives.DSDivider
import dev.opencode.designsystem.components.primitives.DSDividerAxis
import dev.opencode.designsystem.components.primitives.DSDividerInset
import dev.opencode.designsystem.components.primitives.DSIcon
import dev.opencode.designsystem.components.primitives.DSIconSize
import dev.opencode.designsystem.components.primitives.DSIconTone
import dev.opencode.designsystem.components.primitives.DSSurface
import dev.opencode.designsystem.components.primitives.DSSurfaceLevel
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.components.primitives.DSTextTone
import dev.opencode.designsystem.draw.DSForcedState
import dev.opencode.designsystem.draw.DSInteractionState
import dev.opencode.designsystem.playground.Section
import dev.opencode.designsystem.playground.Specimen
import dev.opencode.designsystem.playground.SpecimenRow
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme

val PrimitivesPages: PageMap =
    mapOf(
        "text" to { TextSpecimens() },
        "icon" to { IconSpecimens() },
        "surface" to { SurfaceSpecimens() },
        "divider" to { DividerSpecimens() },
    )

@Composable
private fun TextSpecimens() {
    Section("Role") {
        DSTextRole.entries.forEach { role -> Specimen(role.name) { DSText("A quiet harbour at dawn", role = role) } }
    }
    Section("Tone") {
        DSTextTone.entries.forEach { tone ->
            if (tone == DSTextTone.inverse) {
                DSSurface(Modifier.fillMaxWidth(), DSSurfaceLevel.inverse) {
                    DSText(tone.name, Modifier.padding(DSTheme.space.md), tone = tone)
                }
            } else {
                DSText(tone.name, tone = tone)
            }
        }
    }
    Section("Disabled") { DSText("A quiet harbour at dawn", enabled = false) }
}

@Composable
private fun IconSpecimens() {
    Section("Size") {
        SpecimenRow { DSIconSize.entries.forEach { size -> Specimen(size.name) { DSIcon(DSGlyph.bell, size = size) } } }
    }
    Section("Tone") {
        SpecimenRow {
            (DSIconTone.entries - DSIconTone.inverse).forEach { tone ->
                Specimen(tone.name) { DSIcon(DSGlyph.star, size = DSIconSize.large, tone = tone) }
            }
            Specimen(DSIconTone.inverse.name) {
                DSSurface(level = DSSurfaceLevel.inverse) {
                    DSIcon(DSGlyph.star, Modifier.padding(DSTheme.space.sm), DSIconSize.large, DSIconTone.inverse)
                }
            }
        }
    }
    Section("Disabled") { DSIcon(DSGlyph.star, size = DSIconSize.large, enabled = false) }
}

@Composable
private fun SurfaceSpecimens() {
    Section("Level") {
        DSSurfaceLevel.entries.forEach { level ->
            DSSurface(Modifier.fillMaxWidth(), level) { DSText(level.name, Modifier.padding(DSTheme.space.lg)) }
        }
    }
    Section("Pressed", "The right one is held in its pressed state; both can be pressed.") {
        Row(horizontalArrangement = Arrangement.spacedBy(DSTheme.space.lg)) {
            PressableSurface("enabled", Modifier.weight(1f))
            DSForcedState(DSInteractionState.pressed) { PressableSurface("pressed", Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun PressableSurface(
    name: String,
    modifier: Modifier,
) {
    DSSurface(modifier, DSSurfaceLevel.raised, onClick = {}) { DSText(name, Modifier.padding(DSTheme.space.lg)) }
}

@Composable
private fun DividerSpecimens() {
    Section("Inset") {
        DSDividerInset.entries.forEach { inset ->
            Column(verticalArrangement = Arrangement.spacedBy(DSTheme.space.sm)) {
                DSText(inset.name, role = DSTextRole.caption, tone = DSTextTone.muted)
                DSDivider(inset = inset)
            }
        }
    }
    Section("Vertical") {
        Row(
            modifier = Modifier.height(DSTheme.size.row),
            horizontalArrangement = Arrangement.spacedBy(DSTheme.space.lg),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DSText("Left")
            DSDivider(axis = DSDividerAxis.vertical)
            DSText("Right")
        }
    }
}
