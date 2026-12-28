package dev.opencode.designsystem.playground.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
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
import dev.opencode.designsystem.components.data.DSBadge
import dev.opencode.designsystem.components.data.DSBadgeKind
import dev.opencode.designsystem.components.data.DSBadgeTone
import dev.opencode.designsystem.components.primitives.DSAvatar
import dev.opencode.designsystem.components.primitives.DSAvatarContent
import dev.opencode.designsystem.components.primitives.DSAvatarGroup
import dev.opencode.designsystem.components.primitives.DSAvatarGroupItem
import dev.opencode.designsystem.components.primitives.DSAvatarSize
import dev.opencode.designsystem.components.primitives.DSDivider
import dev.opencode.designsystem.components.primitives.DSDividerAxis
import dev.opencode.designsystem.components.primitives.DSDividerInset
import dev.opencode.designsystem.components.primitives.DSFocusRing
import dev.opencode.designsystem.components.primitives.DSIcon
import dev.opencode.designsystem.components.primitives.DSIconFill
import dev.opencode.designsystem.components.primitives.DSIconSize
import dev.opencode.designsystem.components.primitives.DSIconTone
import dev.opencode.designsystem.components.primitives.DSImage
import dev.opencode.designsystem.components.primitives.DSImageFit
import dev.opencode.designsystem.components.primitives.DSImageRatio
import dev.opencode.designsystem.components.primitives.DSImageState
import dev.opencode.designsystem.components.primitives.DSSamplePicture
import dev.opencode.designsystem.components.primitives.DSSkeleton
import dev.opencode.designsystem.components.primitives.DSSkeletonShape
import dev.opencode.designsystem.components.primitives.DSSurface
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.playground.Block
import dev.opencode.designsystem.playground.ComponentSample
import dev.opencode.designsystem.playground.Specimen
import dev.opencode.designsystem.playground.SpecimenRow
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme

val PrimitivesPages: PageMap =
    mapOf(
        "text" to
            ComponentSample { DSText("The quick brown fox", role = it.variant("role"), tone = it.variant("tone"), enabled = it.enabled) },
        "icon" to
            ComponentSample(extra = {
                SolidIcons()
                OwnIcons()
            }) {
                DSIcon(DSGlyph.check, size = it.variant("size"), tone = it.variant("tone"), fill = it.variant("fill"), enabled = it.enabled)
            },
        "surface" to
            ComponentSample {
                // Only a pressable one can be pressed.
                DSSurface(level = it.variant("level"), corner = it.variant("corner"), onClick = if (it.state == "pressed") ({}) else null) {
                    DSText("Content", Modifier.padding(DSTheme.space.lg))
                }
            },
        "divider" to ComponentSample(wide = { it["axis"] != "vertical" }) { SampleDivider(it.variant("axis"), it.variant("inset")) },
        "image" to
            ComponentSample(state = "loaded", extra = { ContainedImages() }) {
                SampleImage(it.variant("ratio"), it.variant("fit"), DSImageState.valueOf(it.state))
            },
        "avatar" to
            ComponentSample(extra = { AvatarSizes() }) { SampleAvatar(it.variant("size"), it.variant("content")) },
        "avatarGroup" to ComponentSample(extra = { AvatarGroups() }) { DSAvatarGroup(trio, size = it.variant("size")) },
        "skeleton" to ComponentSample { SampleSkeleton(it.variant("shape")) },
        "focusRing" to ComponentSample(holdsStates = true, extra = { FocusRings() }) { DSFocusRing { DSButton("Continue", {}) } },
    )

@Composable
private fun SolidIcons() =
    Block("fill: solid") {
        SpecimenRow {
            listOf(DSGlyph.home, DSGlyph.bell, DSGlyph.pin, DSGlyph.lock, DSGlyph.play).forEach { glyph ->
                Specimen(glyph.name) { DSIcon(glyph, size = DSIconSize.large, fill = DSIconFill.solid) }
            }
        }
    }

/** Two that this app brings: one of lines, which can be solid, and one made of filled areas. */
private val ownGlyphs: List<DSGlyph> by lazy {
    val kite = listOf("M12 2.5 19 10l-7 8-7-8Z", "M12 18c0 2-3 1.5-3 3.5")
    DSGlyph.register("app.kite", kite, mirror = true, solid = true, filled = listOf(0))
    DSGlyph.register("app.tiles", listOf("M3 3h8v8H3Z", "M13 3h8v8h-8Z", "M3 13h8v8H3Z", "M13 13h8v8h-8ZM16 16v2h2v-2Z"), shape = true)
    listOf(DSGlyph.own("app.kite"), DSGlyph.own("app.tiles"))
}

@Composable
private fun OwnIcons() =
    Block("a glyph of the app's own, beside a library one") {
        (listOf(DSGlyph.pin) + ownGlyphs).forEach { glyph ->
            Specimen(glyph.name) {
                Row(horizontalArrangement = Arrangement.spacedBy(DSTheme.space.lg), verticalAlignment = Alignment.CenterVertically) {
                    DSIconSize.entries.forEach { DSIcon(glyph, size = it) }
                    DSIcon(glyph, tone = DSIconTone.muted)
                    DSIcon(glyph, tone = DSIconTone.accent)
                    DSIcon(glyph, size = DSIconSize.large, fill = DSIconFill.solid)
                }
            }
        }
    }

@Composable
private fun SampleDivider(
    axis: DSDividerAxis,
    inset: DSDividerInset,
) {
    if (axis == DSDividerAxis.horizontal) {
        DSDivider(inset = inset)
        return
    }
    Row(
        modifier = Modifier.height(DSTheme.size.row),
        horizontalArrangement = Arrangement.spacedBy(DSTheme.space.lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DSText("Left")
        DSDivider(axis = axis, inset = inset)
        DSText("Right")
    }
}

@Composable
private fun SampleImage(
    ratio: DSImageRatio,
    fit: DSImageFit,
    state: DSImageState = DSImageState.loaded,
) = DSImage(DSSamplePicture.all[0], "Hills under a low sun", Modifier.width(DSTheme.size.row * 2.5f), fit, ratio, state)

@Composable
private fun ContainedImages() =
    Block("ratio, contain") {
        SpecimenRow { DSImageRatio.entries.forEach { ratio -> Specimen(ratio.name) { SampleImage(ratio, DSImageFit.contain) } } }
    }

@Composable
private fun SampleAvatar(
    size: DSAvatarSize,
    content: DSAvatarContent,
) = DSAvatar("MO", size = size, content = content, source = DSSamplePicture.all[0], accessibilityLabel = "Sample person")

@Composable
private fun AvatarSizes() {
    listOf(DSAvatarContent.icon, DSAvatarContent.image).forEach { content ->
        Block("size, ${content.name}") {
            SpecimenRow { DSAvatarSize.entries.forEach { size -> Specimen(size.name) { SampleAvatar(size, content) } } }
        }
    }
    Block("badge") {
        SpecimenRow {
            Specimen("dot") { DSAvatar("MO", accessibilityLabel = "Sample person", badge = { DSBadge() }) }
            Specimen("count") {
                DSAvatar(
                    initials = "MO",
                    size = DSAvatarSize.large,
                    accessibilityLabel = "Sample person",
                    badge = { DSBadge(kind = DSBadgeKind.count, count = 3) },
                )
            }
            Specimen("picture") {
                DSAvatar(
                    initials = "MO",
                    size = DSAvatarSize.large,
                    content = DSAvatarContent.image,
                    source = DSSamplePicture.all[0],
                    accessibilityLabel = "Sample person",
                    badge = { DSBadge(tone = DSBadgeTone.accent) },
                )
            }
        }
    }
}

private val trio = listOf(DSAvatarGroupItem("Mona", "MO"), DSAvatarGroupItem("Teo", "TK"), DSAvatarGroupItem("Liv", "LB"))

@Composable
private fun AvatarGroups() {
    Block("pictures") {
        val pictures =
            listOf(
                0,
                4,
                5,
            ).map { DSAvatarGroupItem("Sample person", "", DSAvatarContent.image, source = DSSamplePicture.all[it]) }
        DSAvatarGroup(pictures, accessibilityLabel = "Three sample people")
    }
    Block("how many") {
        SpecimenRow {
            listOf(1, 4, 5, 12).forEach { count ->
                val initials = listOf("MO", "TK", "LB", "AR")
                Specimen("$count") { DSAvatarGroup(List(count) { DSAvatarGroupItem("Person ${it + 1}", initials[it % initials.size]) }) }
            }
        }
    }
}

@Composable
private fun SampleSkeleton(shape: DSSkeletonShape) =
    DSSkeleton(if (shape == DSSkeletonShape.circle) Modifier else Modifier.width(DSTheme.size.row * 2.5f), shape)

@Composable
private fun FocusRings() {
    Block("follows the shape of") {
        SpecimenRow {
            Specimen("button") { DSFocusRing { DSButton("Continue", {}) } }
            Specimen("iconButton") { DSFocusRing { DSIconButton(DSGlyph.plus, "Add", {}) } }
            Specimen("link") { DSFocusRing { DSLink("Read the guide", {}) } }
            Specimen("surface") {
                DSFocusRing { DSSurface(onClick = {}) { DSText("Content", Modifier.padding(DSTheme.space.lg)) } }
            }
        }
    }
    Block("live: press Tab") {
        SpecimenRow {
            DSButton("First", {})
            DSButton("Second", {}, emphasis = DSButtonEmphasis.secondary)
            DSIconButton(DSGlyph.plus, "Add", {})
        }
    }
}
