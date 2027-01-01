package dev.opencode.designsystem.playground.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSIconButton
import dev.opencode.designsystem.components.actions.DSLink
import dev.opencode.designsystem.components.data.DSBadgePlace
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
import dev.opencode.designsystem.playground.SettingSection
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
            ComponentSample(settings = { SurfaceSettings() }) {
                // Only a pressable one can be pressed.
                DSSurface(
                    level = it.variant("level"),
                    corner = it.variant("corner"),
                    onClick =
                        if (it.state ==
                            "pressed"
                        ) {
                            ({})
                        } else {
                            null
                        },
                ) {
                    DSText("Content")
                }
            },
        "divider" to
            ComponentSample(
                wide = { it["axis"] != "vertical" },
                settings = { SettingSection("divider", "thickness") { DSDivider() } },
            ) { SampleDivider(it.variant("axis"), it.variant("inset")) },
        "image" to
            ComponentSample(state = "loaded", extra = { ContainedImages() }) {
                SampleImage(it.variant("ratio"), it.variant("fit"), DSImageState.valueOf(it.state))
            },
        "avatar" to
            ComponentSample(extra = {
                AvatarSizes()
                AvatarBadges()
            }, settings = {
                SettingSection("avatar", "sizeTiny", values = listOf("iconMd", "iconLg")) {
                    SpecimenRow { DSAvatarContent.entries.forEach { SampleAvatar(DSAvatarSize.tiny, it) } }
                }
                SettingSection("avatar", "outlineColor", with = mapOf("fill" to "outline", "stroke" to "thin")) {
                    SampleAvatar(DSAvatarSize.large, DSAvatarContent.initials)
                }
            }) { SampleAvatar(it.variant("size"), it.variant("content"), it.badge, it.variant("badgePlace")) },
        "avatarGroup" to
            ComponentSample(extra = { AvatarGroups() }, settings = {
                SettingSection("avatarGroup", "overlap", values = listOf("none", "xs", "sm")) {
                    SpecimenRow { listOf(DSAvatarSize.small, DSAvatarSize.tiny).forEach { DSAvatarGroup(crowd(5), size = it) } }
                }
            }) { DSAvatarGroup(trio, size = it.variant("size")) },
        "skeleton" to ComponentSample { SampleSkeleton(it.variant("shape")) },
        "focusRing" to
            ComponentSample(
                holdsStates = true,
                extra = { FocusRings() },
                settings = { SettingSection("focusRing", "place") { DSFocusRing { DSButton("Continue", {}) } } },
            ) { DSFocusRing { DSButton("Continue", {}) } },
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
    val scooter =
        listOf(
            "M3 17.5a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0-5 0",
            "M16 17.5a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0-5 0",
            "M8 17.5h5a5.5 5.5 0 0 1 4.8-5.4",
            "M13.5 4.5H16l2.2 10.5",
        )
    DSGlyph.register("app.scooter", scooter, mirror = true, solid = true, filled = listOf(0, 1))
    DSGlyph.register("app.compass", listOf("M12 2a10 10 0 1 0 0 20a10 10 0 1 0 0-20z", "M16.5 7.5l-3 6l-6 3l3-6z"), shape = true)
    listOf(DSGlyph.own("app.scooter"), DSGlyph.own("app.compass"))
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
    badge: (@Composable () -> Unit)? = null,
    badgePlace: DSBadgePlace = DSBadgePlace.top,
) = DSAvatar(
    initials = "MO",
    size = size,
    content = content,
    source = DSSamplePicture.all[0],
    accessibilityLabel = "Sample person",
    badge = badge,
    badgePlace = badgePlace,
)

@Composable
private fun AvatarSizes() {
    listOf(DSAvatarContent.icon, DSAvatarContent.image).forEach { content ->
        Block("size, ${content.name}") {
            SpecimenRow { DSAvatarSize.entries.forEach { size -> Specimen(size.name) { SampleAvatar(size, content) } } }
        }
    }
}

private val trio = listOf(DSAvatarGroupItem("Mona", "MO"), DSAvatarGroupItem("Teo", "TK"), DSAvatarGroupItem("Liv", "LB"))

private fun crowd(count: Int): List<DSAvatarGroupItem> {
    val initials = listOf("MO", "TK", "LB", "AR")
    return List(count) { DSAvatarGroupItem("Person ${it + 1}", initials[it % initials.size]) }
}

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
                Specimen("$count") { DSAvatarGroup(crowd(count)) }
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
                DSFocusRing { DSSurface(onClick = {}) { DSText("Content") } }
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
