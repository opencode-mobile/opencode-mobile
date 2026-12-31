package dev.opencode.designsystem.playground.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSButtonSize
import dev.opencode.designsystem.components.actions.DSIconButton
import dev.opencode.designsystem.components.actions.DSIconButtonEmphasis
import dev.opencode.designsystem.components.actions.DSIconButtonLabel
import dev.opencode.designsystem.components.actions.DSIconButtonSize
import dev.opencode.designsystem.components.data.DSBadge
import dev.opencode.designsystem.components.data.DSBadgeKind
import dev.opencode.designsystem.components.data.DSBadgePlace
import dev.opencode.designsystem.components.data.DSBadgeTone
import dev.opencode.designsystem.components.data.DSMediaTile
import dev.opencode.designsystem.components.data.DSMediaTileBadgePlace
import dev.opencode.designsystem.components.data.DSMediaTileShape
import dev.opencode.designsystem.components.data.DSTag
import dev.opencode.designsystem.components.data.DSTagTone
import dev.opencode.designsystem.components.inputs.DSChip
import dev.opencode.designsystem.components.inputs.DSChips
import dev.opencode.designsystem.components.inputs.DSChipsLayout
import dev.opencode.designsystem.components.inputs.DSChipsSize
import dev.opencode.designsystem.components.primitives.DSAvatar
import dev.opencode.designsystem.components.primitives.DSAvatarSize
import dev.opencode.designsystem.components.primitives.DSSamplePicture
import dev.opencode.designsystem.components.primitives.DSSurface
import dev.opencode.designsystem.components.primitives.DSSurfaceLevel
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.playground.Block
import dev.opencode.designsystem.playground.SettingSection
import dev.opencode.designsystem.playground.Specimen
import dev.opencode.designsystem.playground.SpecimenRow
import dev.opencode.designsystem.playground.WideSpecimen
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme

/** What stands on a corner in the examples below, by its caption. */
private val badges: List<Pair<String, @Composable () -> Unit>> =
    listOf(
        "dot" to { DSBadge(accessibilityLabel = "New") },
        "count" to { DSBadge(kind = DSBadgeKind.count, count = 3, accessibilityLabel = "3 new") },
        "99+" to { DSBadge(kind = DSBadgeKind.count, count = 120, accessibilityLabel = "120 new") },
        "glyph" to
            { DSBadge(kind = DSBadgeKind.glyph, tone = DSBadgeTone.accent, glyph = DSGlyph.plus, accessibilityLabel = "Can be added") },
    )

@Composable
private fun EachBadge(part: @Composable (badge: @Composable () -> Unit, place: DSBadgePlace) -> Unit) =
    SpecimenRow {
        DSBadgePlace.entries.forEach { place ->
            badges.forEach { (name, badge) -> Specimen("$name, ${place.name}") { part(badge, place) } }
        }
    }

@Composable
internal fun AvatarBadges() =
    listOf(DSAvatarSize.medium, DSAvatarSize.xl).forEach { size ->
        Block("badge, size ${size.name}") {
            EachBadge { badge, place -> DSAvatar("RO", size = size, accessibilityLabel = "Robin Oakes", badge = badge, badgePlace = place) }
        }
    }

@Composable
internal fun IconButtonBadges() =
    listOf(DSIconButtonEmphasis.secondary, DSIconButtonEmphasis.tertiary).forEach { emphasis ->
        Block("badge, ${emphasis.name}") {
            EachBadge { badge, place ->
                DSIconButton(DSGlyph.bell, "News", {}, emphasis = emphasis, badge = badge, badgePlace = place)
            }
        }
    }

@Composable
internal fun MediaTileBadges() =
    DSMediaTileShape.entries.forEach { shape ->
        Block("badge, ${shape.name}") {
            val tag: Pair<String, @Composable () -> Unit> = "tag" to { DSTag("New", tone = DSTagTone.success) }
            SpecimenRow {
                DSMediaTileBadgePlace.entries.forEach { place ->
                    (badges + listOfNotNull(tag.takeIf { shape != DSMediaTileShape.circle })).forEach { (name, badge) ->
                        Specimen("$name, ${place.name}") {
                            DSMediaTile(
                                source = DSSamplePicture.all[2],
                                onClick = {},
                                modifier = Modifier.width(104.dp),
                                accessibilityLabel = "The shore at first light",
                                shape = shape,
                                badge = badge,
                                badgePlace = place,
                            )
                        }
                    }
                }
            }
        }
    }

@Composable
internal fun ButtonSizes() =
    Block("sizes together") {
        DSButtonEmphasis.entries.forEach { emphasis ->
            WideSpecimen(emphasis.name) {
                SpecimenRow {
                    listOf(DSButtonSize.regular, DSButtonSize.medium, DSButtonSize.compact, DSButtonSize.mini).forEach {
                        DSButton("Join", {}, emphasis = emphasis, size = it, leadingIcon = DSGlyph.plus)
                    }
                    DSButton("Join", {}, emphasis = emphasis, size = DSButtonSize.mini, loading = true)
                }
            }
        }
    }

@Composable
internal fun ButtonColors() {
    SettingSection("button", "primaryColor") { DSButton("Filter", {}) }
    SettingSection("button", "outlineColor", with = mapOf("secondaryFill" to "outline")) {
        DSButton("Filter", {}, emphasis = DSButtonEmphasis.secondary, leadingIcon = DSGlyph.settings)
    }
    listOf("secondaryColor" to DSButtonEmphasis.secondary, "tertiaryColor" to DSButtonEmphasis.tertiary).forEach { (key, emphasis) ->
        // `soft` has a colour of its own.
        val with = if (key == "secondaryColor") mapOf("secondaryFill" to "outline") else emptyMap()
        SettingSection("button", key, with = with) { DSButton("Filter", {}, emphasis = emphasis, leadingIcon = DSGlyph.settings) }
    }
}

@Composable
internal fun IconButtonSizes() {
    val sizes =
        listOf(DSIconButtonSize.large, DSIconButtonSize.match, DSIconButtonSize.regular, DSIconButtonSize.compact, DSIconButtonSize.mini)
    Block("sizes together") {
        SpecimenRow { sizes.forEach { size -> Specimen(size.name) { DSIconButton(DSGlyph.heart, "Favourite", {}, size = size) } } }
        SpecimenRow {
            sizes.forEach { size ->
                Specimen(
                    "${size.name}, below",
                ) { DSIconButton(DSGlyph.heart, "Favourite", {}, size = size, label = DSIconButtonLabel.below) }
            }
        }
    }
    Block("match, beside a regular Button") {
        Row(horizontalArrangement = Arrangement.spacedBy(DSTheme.space.sm), verticalAlignment = Alignment.CenterVertically) {
            DSButton("Set off", {})
            DSIconButton(DSGlyph.map, "Show the map", {}, size = DSIconButtonSize.match)
        }
    }
}

@Composable
internal fun MiniChips() =
    Block("size: mini") {
        val names =
            listOf("Quiet", "Near water", "Garden", "Workshop", "Late", "With a view", "On the way", "Step free", "Open now", "For two")
        val chips = names.mapIndexed { index, name -> DSChip(name, DSGlyph.sun.takeIf { index % 3 == 0 }) }
        DSChipsLayout.entries.forEach { layout ->
            WideSpecimen(layout.name) {
                DSChips(chips, selected = setOf(1), layout = layout, size = DSChipsSize.mini, accessibilityLabel = "Filters")
            }
        }
    }

@Composable
internal fun TagFills() =
    SettingSection("tag", "fill") {
        SpecimenRow { DSTagTone.entries.forEach { DSTag(it.name, tone = it, leadingIcon = DSGlyph.tag) } }
    }

@Composable
internal fun SurfaceSettings() {
    SettingSection("surface", "pad", values = listOf("sm", "lg", "xl")) { DSSurface { DSText("Content") } }
    SettingSection("surface", "fill") { DSSurface { DSText("Content") } }
    SettingSection("surface", "strokePlace", with = mapOf("stroke" to "thick")) { DSSurface { DSText("Content") } }
    SettingSection("surface", "shadowForm", with = mapOf("elevation" to "mid")) {
        DSSurface(level = DSSurfaceLevel.raised) { DSText("Content") }
    }
    SettingSection("surface", "outset", values = listOf("none", "sm", "lg")) { DSSurface(Modifier.fillMaxWidth()) { DSText("Content") } }
}
