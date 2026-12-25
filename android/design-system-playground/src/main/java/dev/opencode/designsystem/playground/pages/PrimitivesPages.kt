package dev.opencode.designsystem.playground.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSIconButton
import dev.opencode.designsystem.components.actions.DSLink
import dev.opencode.designsystem.components.primitives.DSAvatar
import dev.opencode.designsystem.components.primitives.DSAvatarContent
import dev.opencode.designsystem.components.primitives.DSAvatarSize
import dev.opencode.designsystem.components.primitives.DSDivider
import dev.opencode.designsystem.components.primitives.DSDividerAxis
import dev.opencode.designsystem.components.primitives.DSDividerInset
import dev.opencode.designsystem.components.primitives.DSFocusRing
import dev.opencode.designsystem.components.primitives.DSIcon
import dev.opencode.designsystem.components.primitives.DSIconSize
import dev.opencode.designsystem.components.primitives.DSIconTone
import dev.opencode.designsystem.components.primitives.DSImage
import dev.opencode.designsystem.components.primitives.DSImageFit
import dev.opencode.designsystem.components.primitives.DSImageRatio
import dev.opencode.designsystem.components.primitives.DSImageState
import dev.opencode.designsystem.components.primitives.DSSkeleton
import dev.opencode.designsystem.components.primitives.DSSkeletonShape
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
        "image" to { ImageSpecimens() },
        "avatar" to { AvatarSpecimens() },
        "skeleton" to { SkeletonSpecimens() },
        "focusRing" to { FocusRingSpecimens() },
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

@Composable
private fun ImageSpecimens() {
    val width = Modifier.width(DSTheme.size.row * 2.5f)
    Section("State") {
        SpecimenRow {
            DSImageState.entries.forEach { state ->
                Specimen(state.name) { DSImage(SamplePicture, "Hills under a low sun", width, state = state) }
            }
        }
    }
    DSImageFit.entries.forEach { fit ->
        Section("Ratio, ${fit.name}") {
            SpecimenRow {
                DSImageRatio.entries.forEach { ratio ->
                    Specimen(ratio.name) { DSImage(SamplePicture, "Hills under a low sun", width, fit, ratio) }
                }
            }
        }
    }
}

@Composable
private fun AvatarSpecimens() {
    DSAvatarContent.entries.forEach { content ->
        Section(content.name) {
            SpecimenRow {
                DSAvatarSize.entries.forEach { size ->
                    Specimen(size.name) {
                        DSAvatar("MO", size = size, content = content, source = SamplePicture, accessibilityLabel = "Sample person")
                    }
                }
            }
        }
    }
}

@Composable
private fun SkeletonSpecimens() {
    Section("Shape") {
        SpecimenRow {
            DSSkeletonShape.entries.forEach { shape ->
                val width = if (shape == DSSkeletonShape.circle) Modifier else Modifier.width(DSTheme.size.row * 2.5f)
                Specimen(shape.name) { DSSkeleton(width, shape) }
            }
        }
    }
    Section("Loading a row") {
        Row(horizontalArrangement = Arrangement.spacedBy(DSTheme.space.md), verticalAlignment = Alignment.CenterVertically) {
            DSSkeleton(shape = DSSkeletonShape.circle)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(DSTheme.space.sm)) {
                DSSkeleton()
                DSSkeleton(Modifier.fillMaxWidth(0.6f))
            }
        }
    }
}

@Composable
private fun FocusRingSpecimens() {
    Section("Follows the shape of") {
        SpecimenRow {
            Specimen("button") { DSFocusRing { DSButton("Continue", {}) } }
            Specimen("iconButton") { DSFocusRing { DSIconButton(DSGlyph.plus, "Add", {}) } }
            Specimen("link") { DSFocusRing { DSLink("Read the guide", {}) } }
            Specimen("surface") {
                DSFocusRing { DSSurface(onClick = {}) { DSText("Pressable surface", Modifier.padding(DSTheme.space.lg)) } }
            }
        }
    }
    Section("Live", "Press Tab on a keyboard.") {
        SpecimenRow {
            DSButton("First", {})
            DSButton("Second", {}, emphasis = DSButtonEmphasis.secondary)
            DSIconButton(DSGlyph.plus, "Add", {})
        }
    }
}
