package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.data.DSCard
import dev.opencode.designsystem.components.data.DSCardEmphasis
import dev.opencode.designsystem.components.data.DSTag
import dev.opencode.designsystem.components.inputs.DSChip
import dev.opencode.designsystem.components.inputs.DSChips
import dev.opencode.designsystem.components.inputs.DSChipsLayout
import dev.opencode.designsystem.components.layout.DSSplitRow
import dev.opencode.designsystem.components.layout.DSSplitRowGlyphEdge
import dev.opencode.designsystem.components.lists.DSListGroup
import dev.opencode.designsystem.components.lists.DSListItem
import dev.opencode.designsystem.components.lists.DSListItemLeading
import dev.opencode.designsystem.components.lists.DSListItemTrailing
import dev.opencode.designsystem.components.lists.DSSectionHeader
import dev.opencode.designsystem.components.primitives.DSDivider
import dev.opencode.designsystem.components.primitives.DSDividerAxis
import dev.opencode.designsystem.components.primitives.DSIcon
import dev.opencode.designsystem.components.primitives.DSIconSize
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.spec.DSButtonLook
import dev.opencode.designsystem.spec.DSCardLook
import dev.opencode.designsystem.spec.DSDividerLook
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSListItemLook
import dev.opencode.designsystem.spec.DSScreenScaffoldLook
import dev.opencode.designsystem.spec.DSTagLook
import dev.opencode.designsystem.theme.DSTheme

/** A person's own page in a shop, made for Zalando in light. */
@Composable
internal fun RefZalandoAccountScreen() =
    SampleScaffold(bottomBar = { ShopTabs(selected = 4) }, look = DSScreenScaffoldLook.roomy) {
        Box(Modifier.higher(DSTheme.space.sm)) {
            Apart(DSTheme.space.xl) {
                Level()
                ScreenColumn {
                    DSText("What hangs here", role = DSTextRole.display)
                    Choice()
                }
                Column {
                    Changed("sectionHeader", "band" to "sunken") { DSSectionHeader("Your clothes") }
                    Clothes()
                }
            }
        }
    }

@Composable
private fun Level() =
    DSCard(emphasis = DSCardEmphasis.tonal, look = DSCardLook.own("zalando.level")) {
        DSSplitRow(
            start = {
                Column(verticalArrangement = Arrangement.spacedBy(DSTheme.space.lg)) {
                    Flowing(gap = DSTheme.space.sm) {
                        DSText("You are a", role = DSTextRole.bodyStrong)
                        DSTag("Regular", leadingIcon = DSGlyph.star, look = DSTagLook.plain)
                    }
                    DSText("Three coats mended", role = DSTextRole.heading)
                    Column {
                        DSText("Two more and the next one is on us.", role = DSTextRole.caption)
                        DSText("Bring them before the first frost.", role = DSTextRole.caption)
                    }
                }
            },
            end = { BareButton(DSGlyph.chevronRight, "What a regular gets") },
            glyphEdge = DSSplitRowGlyphEdge.end,
        )
    }

/** Which wardrobe, and beside it a button with the same shape. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Choice() {
    val gap = Arrangement.spacedBy(DSTheme.space.sm)
    FlowRow(horizontalArrangement = gap, verticalArrangement = gap, itemVerticalAlignment = Alignment.CenterVertically) {
        var chosen by sample("wardrobe") { 1 }
        DSChips(
            items = listOf("Town", "Cabin", "Boat").map { DSChip(it) },
            selected = setOf(chosen),
            onSelectedChange = { chosen = it.first() },
            layout = DSChipsLayout.wrap,
            accessibilityLabel = "Which one",
        )
        // The line goes with the button when there is no room beside the chips.
        Line {
            Box(Modifier.height(DSTheme.size.controlLg)) {
                DSDivider(axis = DSDividerAxis.vertical, look = DSDividerLook.own("zalando.between"))
            }
            DSButton("Pack", tapNotice("Pack"), emphasis = DSButtonEmphasis.secondary, look = DSButtonLook.own("zalando.plain"))
        }
    }
}

@Composable
private fun Clothes() =
    DSListGroup {
        row { Way(DSGlyph.palette, "Colours that suit you") }
        row { Way(DSGlyph.ruler, "Measurements") }
        row { Way(DSGlyph.refresh, "At the tailor", tag = "Two there") }
        row { Way(DSGlyph.calendar, "Airing days") }
        row { Way(DSGlyph.users, "Who may borrow") }
        row { Way(DSGlyph.map, "Shops near by") }
        row { Way(DSGlyph.edit, "Washing notes") }
    }

@Composable
private fun Way(
    glyph: DSGlyph,
    title: String,
    tag: String? = null,
) = DSListItem(
    title = title,
    leading = DSListItemLeading.icon,
    leadingIcon = glyph,
    trailing = if (tag == null) DSListItemTrailing.chevron else DSListItemTrailing.control,
    trailingContent =
        tag?.let {
            {
                Line {
                    DSTag(it, Modifier.weight(1f, fill = false), look = DSTagLook.quiet)
                    DSIcon(DSGlyph.chevronRight, size = DSIconSize.large)
                }
            }
        },
    look = DSListItemLook.own("zalando.way"),
    onClick = tapNotice(title),
)
