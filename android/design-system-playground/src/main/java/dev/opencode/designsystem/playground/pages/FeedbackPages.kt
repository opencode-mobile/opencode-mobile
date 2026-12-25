package dev.opencode.designsystem.playground.pages

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.opencode.designsystem.components.feedback.DSSpinner
import dev.opencode.designsystem.components.feedback.DSSpinnerSize
import dev.opencode.designsystem.components.feedback.DSSpinnerTone
import dev.opencode.designsystem.components.primitives.DSSurface
import dev.opencode.designsystem.components.primitives.DSSurfaceLevel
import dev.opencode.designsystem.playground.Section
import dev.opencode.designsystem.playground.Specimen
import dev.opencode.designsystem.playground.SpecimenRow
import dev.opencode.designsystem.theme.DSTheme

val FeedbackPages: PageMap =
    mapOf(
        "spinner" to { SpinnerSpecimens() },
    )

@Composable
private fun SpinnerSpecimens() {
    Section("Size") {
        SpecimenRow { DSSpinnerSize.entries.forEach { size -> Specimen(size.name) { DSSpinner(size = size) } } }
    }
    Section("Tone") {
        SpecimenRow {
            (DSSpinnerTone.entries - DSSpinnerTone.inverse).forEach { tone ->
                Specimen(tone.name) { DSSpinner(size = DSSpinnerSize.large, tone = tone) }
            }
            Specimen(DSSpinnerTone.inverse.name) {
                DSSurface(level = DSSurfaceLevel.inverse) {
                    DSSpinner(Modifier.padding(DSTheme.space.sm), DSSpinnerSize.large, DSSpinnerTone.inverse)
                }
            }
        }
    }
}
