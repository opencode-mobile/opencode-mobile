package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import dev.opencode.designsystem.components.data.DSBadge
import dev.opencode.designsystem.components.data.DSBadgeKind
import dev.opencode.designsystem.components.data.DSBadgePlace
import dev.opencode.designsystem.components.data.DSBadgeTone
import dev.opencode.designsystem.components.data.DSCard
import dev.opencode.designsystem.components.inputs.DSChip
import dev.opencode.designsystem.components.inputs.DSChips
import dev.opencode.designsystem.components.inputs.DSChipsLayout
import dev.opencode.designsystem.components.lists.DSListItem
import dev.opencode.designsystem.components.lists.DSListItemLeading
import dev.opencode.designsystem.components.lists.DSListItemLines
import dev.opencode.designsystem.components.lists.DSListItemTrailing
import dev.opencode.designsystem.components.navigation.DSTopBar
import dev.opencode.designsystem.components.navigation.DSTopBarSize
import dev.opencode.designsystem.components.primitives.DSAvatar
import dev.opencode.designsystem.components.primitives.DSAvatarContent
import dev.opencode.designsystem.components.primitives.DSAvatarSize
import dev.opencode.designsystem.spec.DSCardLook
import dev.opencode.designsystem.spec.DSChipsLook
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSListItemLook
import dev.opencode.designsystem.theme.DSTheme

/** Ways to pay together, made for Wise in dark. */
@Composable
internal fun RefWisePaymentsScreen() {
    val scroll = rememberScrollState()
    SampleScaffold(
        topBar = {
            Box(Modifier.padding(top = DSTheme.space.sm)) { DSTopBar("Chip in", size = DSTopBarSize.large, scrolled = scroll.isScrolled()) }
        },
        bottomBar = { MoneyPlaces(selected = 3) },
        scroll = scroll,
    ) {
        ScreenColumn {
            var often by sample("often") { 0 }
            DSChips(
                items = listOf("Weekly", "Now and then", "Once").map { DSChip(it) },
                modifier = Modifier.higher(DSTheme.space.md),
                selected = setOf(often),
                onSelectedChange = { often = it.first() },
                layout = DSChipsLayout.wrap,
                accessibilityLabel = "How often",
                look = DSChipsLook.own("wise.ways"),
            )
            Offer(DSGlyph.users, "Picnic pot", "Everyone who walked puts in the same for bread and cheese.")
            Offer(DSGlyph.coins, "Saturday coins", "A little something for the children, every week.")
            Offer(DSGlyph.music, "Choir box", "Five euros aside after each rehearsal.")
            Offer(DSGlyph.banknote, "Mooring", "Settle with the harbour when the boat is in.")
            Offer(DSGlyph.sun, "Lantern club", "Stay a member from one autumn to the next.")
            Offer(DSGlyph.gift, "Surprises", "Hidden from the others until the day.")
        }
    }
}

/** A row in a dashed card of its own. */
@Composable
private fun Offer(
    glyph: DSGlyph,
    title: String,
    words: String,
) = DSCard(look = DSCardLook.quiet) {
    DSListItem(
        title = title,
        subtitle = words,
        lines = DSListItemLines.three,
        leading = DSListItemLeading.avatar,
        leadingContent = {
            Changed("avatar", "fill" to "outline") {
                DSAvatar(
                    initials = "",
                    size = DSAvatarSize.large,
                    content = DSAvatarContent.icon,
                    glyph = glyph,
                    badge = { DSBadge(kind = DSBadgeKind.glyph, tone = DSBadgeTone.accent, accessibilityLabel = "Not joined") },
                    badgePlace = DSBadgePlace.bottom,
                )
            }
        },
        trailing = DSListItemTrailing.chevron,
        look = DSListItemLook.own("wise.offer"),
        onClick = tapNotice(title),
    )
}
