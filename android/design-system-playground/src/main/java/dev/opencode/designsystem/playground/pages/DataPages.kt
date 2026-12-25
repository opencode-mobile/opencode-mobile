package dev.opencode.designsystem.playground.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSButtonSize
import dev.opencode.designsystem.components.data.DSBadge
import dev.opencode.designsystem.components.data.DSBadgeKind
import dev.opencode.designsystem.components.data.DSBadgeTone
import dev.opencode.designsystem.components.data.DSCard
import dev.opencode.designsystem.components.data.DSCardEmphasis
import dev.opencode.designsystem.components.data.DSCardMedia
import dev.opencode.designsystem.components.data.DSCodeSnippet
import dev.opencode.designsystem.components.data.DSCodeSnippetKind
import dev.opencode.designsystem.components.data.DSMeter
import dev.opencode.designsystem.components.data.DSMeterKind
import dev.opencode.designsystem.components.data.DSMeterTone
import dev.opencode.designsystem.components.data.DSPageIndicator
import dev.opencode.designsystem.components.data.DSSelectableCard
import dev.opencode.designsystem.components.data.DSStatTile
import dev.opencode.designsystem.components.data.DSStatTileTrend
import dev.opencode.designsystem.components.data.DSTag
import dev.opencode.designsystem.components.data.DSTagTone
import dev.opencode.designsystem.draw.DSForcedState
import dev.opencode.designsystem.draw.DSInteractionState
import dev.opencode.designsystem.playground.Section
import dev.opencode.designsystem.playground.Specimen
import dev.opencode.designsystem.playground.SpecimenRow
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme

val DataPages: PageMap =
    mapOf(
        "card" to { CardSpecimens() },
        "selectableCard" to { SelectableCardSpecimens() },
        "tag" to { TagSpecimens() },
        "badge" to { BadgeSpecimens() },
        "statTile" to { StatTileSpecimens() },
        "meter" to { MeterSpecimens() },
        "pageIndicator" to { PageIndicatorSpecimens() },
        "codeSnippet" to { CodeSnippetSpecimens() },
    )

private const val CARD_BODY = "Sleeps four, with a stove and a small boat."

@Composable
private fun CardSpecimens() {
    Section("Media and actions") {
        DSCard(
            title = "Cabin by the lake",
            body = CARD_BODY,
            emphasis = DSCardEmphasis.raised,
            media = DSCardMedia.top,
            actions = { CardButtons() },
        )
    }
    Section("Emphasis") {
        DSCardEmphasis.entries.forEach { emphasis ->
            Specimen(emphasis.name) { DSCard("Cabin by the lake", body = CARD_BODY, emphasis = emphasis) }
        }
    }
    Section("Pressable", "The whole card is one button.") {
        DSInteractionState.entries.forEach { state ->
            Specimen(state.name) {
                DSForcedState(state) {
                    DSCard("Cabin by the lake", body = CARD_BODY, emphasis = DSCardEmphasis.raised, onClick = {})
                }
            }
        }
        Specimen("disabled") {
            DSCard(
                title = "Cabin by the lake",
                body = CARD_BODY,
                emphasis = DSCardEmphasis.raised,
                onClick = {},
                enabled = false,
                actions = { CardButtons() },
            )
        }
    }
}

@Composable
private fun CardButtons() {
    DSButton("Book", {}, size = DSButtonSize.compact)
    DSButton("Save", {}, emphasis = DSButtonEmphasis.secondary, size = DSButtonSize.compact)
}

@Composable
private fun SelectableCardSpecimens() {
    Section("Pick one") {
        var picked by rememberSaveable { mutableIntStateOf(0) }
        val stays =
            listOf(
                Triple(DSGlyph.home, "Cabin", "Quiet, by the water"),
                Triple(DSGlyph.globe, "Hostel", "In the middle of town"),
                Triple(DSGlyph.moon, "Tent", "Under the pines"),
            )
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(DSTheme.space.md)) {
            stays.forEachIndexed { index, (glyph, title, body) ->
                DSSelectableCard(title, selected = index == picked, onClick = { picked = index }, body = body, glyph = glyph)
            }
        }
    }
    Section("State") {
        DSInteractionState.entries.forEach { state ->
            Specimen(state.name) { DSForcedState(state) { CabinChoice(selected = false) } }
        }
        Specimen("selected") { CabinChoice(selected = true) }
        Specimen("disabled") { CabinChoice(selected = false, enabled = false) }
        Specimen("selected, disabled") { CabinChoice(selected = true, enabled = false) }
    }
}

@Composable
private fun CabinChoice(
    selected: Boolean,
    enabled: Boolean = true,
) {
    DSSelectableCard("Cabin", selected, {}, body = "Quiet, by the water", glyph = DSGlyph.home, enabled = enabled)
}

@Composable
private fun TagSpecimens() {
    Section("Tone") {
        SpecimenRow { DSTagTone.entries.forEach { tone -> Specimen(tone.name) { DSTag("Draft", tone = tone) } } }
    }
    Section("Leading icon") {
        SpecimenRow {
            DSTag("Paid", tone = DSTagTone.success, leadingIcon = DSGlyph.check)
            DSTag("Late", tone = DSTagTone.danger, leadingIcon = DSGlyph.clock)
            DSTag("New", tone = DSTagTone.accent, leadingIcon = DSGlyph.star)
        }
    }
    Section("Icon only") {
        SpecimenRow {
            DSTag(DSGlyph.check, "On track", tone = DSTagTone.success)
            DSTag(DSGlyph.clock, "At risk", tone = DSTagTone.warning)
            DSTag(DSGlyph.close, "Off track", tone = DSTagTone.danger)
        }
    }
}

@Composable
private fun BadgeSpecimens() {
    DSBadgeKind.entries.forEach { kind ->
        Section(kind.name) {
            SpecimenRow {
                DSBadgeTone.entries.forEach { tone ->
                    Specimen(tone.name) { DSBadge(kind = kind, tone = tone, count = 3, accessibilityLabel = "3 new") }
                }
            }
        }
    }
    Section("Counts") {
        SpecimenRow {
            listOf(1, 24, 128).forEach { count ->
                Specimen(count.toString()) { DSBadge(kind = DSBadgeKind.count, count = count) }
            }
        }
    }
}

@Composable
private fun StatTileSpecimens() {
    Section("Trend") {
        SpecimenRow {
            Specimen(DSStatTileTrend.none.name) { DSStatTile("42 km", "Distance") }
            Specimen(DSStatTileTrend.up.name) {
                DSStatTile("42 km", "Distance", trend = DSStatTileTrend.up, delta = "12%", deltaAccessibilityLabel = "Up 12%")
            }
            Specimen(DSStatTileTrend.down.name) {
                DSStatTile("7", "Stops", trend = DSStatTileTrend.down, delta = "2", deltaAccessibilityLabel = "Down 2")
            }
        }
    }
}

@Composable
private fun MeterSpecimens() {
    Section("Try it") {
        var value by rememberSaveable { mutableFloatStateOf(0.62f) }
        DSMeter(value, "Storage")
        SpecimenRow {
            DSButton("Less", { value = maxOf(0f, value - 0.2f) }, emphasis = DSButtonEmphasis.secondary, size = DSButtonSize.compact)
            DSButton("More", { value = minOf(1f, value + 0.2f) }, emphasis = DSButtonEmphasis.secondary, size = DSButtonSize.compact)
        }
    }
    DSMeterKind.entries.forEach { kind ->
        Section(kind.name) {
            DSMeterTone.entries.forEachIndexed { index, tone ->
                DSMeter(value = 0.25f * (index + 1), label = tone.name, kind = kind, tone = tone)
            }
        }
    }
}

@Composable
private fun PageIndicatorSpecimens() {
    Section("Position") {
        SpecimenRow {
            listOf(1, 3, 5).forEach { page ->
                Specimen("$page of 5") { DSPageIndicator(count = 5, current = page, accessibilityLabel = "Page $page of 5") }
            }
        }
    }
}

@Composable
private fun CodeSnippetSpecimens() {
    DSCodeSnippetKind.entries.forEach { kind ->
        Section(kind.name) {
            Specimen("enabled") { Snippet("npm run build", kind) }
            Specimen("copied") { Snippet("npm run build", kind, copied = true) }
        }
    }
    Section("Several lines") {
        Snippet(
            "git switch -c new-idea\ngit commit --message \"Try a different order for the opening chapter\"\ngit push",
            DSCodeSnippetKind.block,
        )
    }
}

@Composable
private fun Snippet(
    code: String,
    kind: DSCodeSnippetKind,
    copied: Boolean = false,
) {
    DSCodeSnippet(code, copyLabel = "Copy", copiedLabel = "Copied", kind = kind, copied = copied)
}
