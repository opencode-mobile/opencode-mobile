package dev.opencode.designsystem.playground.foundations

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.min
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSButtonSize
import dev.opencode.designsystem.components.primitives.DSIcon
import dev.opencode.designsystem.components.primitives.DSIconSize
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.components.primitives.DSTextTone
import dev.opencode.designsystem.draw.DSElevationSample
import dev.opencode.designsystem.draw.DSForcedState
import dev.opencode.designsystem.draw.DSInteractionState
import dev.opencode.designsystem.playground.PageColumn
import dev.opencode.designsystem.playground.Section
import dev.opencode.designsystem.playground.Specimen
import dev.opencode.designsystem.playground.SpecimenRow
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.dsShape

/** The current style's tokens. Step names come from the catalogue, so a new step shows up by itself. */
@Composable
fun FoundationsPage() {
    PageColumn {
        DSText(DSTheme.style.blurb, tone = DSTextTone.muted)
        val mode = if (DSTheme.isDark) "dark" else "light"
        Section("Colours", "${DSTheme.colorTheme.name}, $mode. Text roles show their contrast against the page, bg.") { Swatches() }
        Section("Typography") { TypeRoles() }
        Section("Shape") { Shapes() }
        Section("Spacing") { Bars("space") { DSTheme.space[it] } }
        Section("Size") { Bars("size") { DSTheme.size[it] } }
        Section("Stroke") { Strokes() }
        Section("Elevation") { Elevations() }
        Section("Motion and press") { Motion() }
        Section("Icons", "${DSGlyph.entries.size} glyphs, line weight ${DSTheme.iconStrokeWidth}") { Icons() }
    }
}

@Composable
private fun steps(type: String): List<String> =
    DSTheme.style.catalog.settingTypes[type]
        .orEmpty()

/** Items in equal columns, as many as fit at [min] wide. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> Cells(
    items: List<T>,
    min: Dp,
    cell: @Composable (T) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val gap = DSTheme.space.md
        val columns = ((maxWidth + gap) / (min + gap)).toInt().coerceAtLeast(1)
        // A hair less than the exact share, or rounding pushes the last column to the next line.
        val width = (maxWidth - gap * (columns - 1)) / columns * 0.995f
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalArrangement = Arrangement.spacedBy(gap),
            maxItemsInEachRow = columns,
        ) {
            items.forEach { item -> Box(Modifier.width(width)) { cell(item) } }
        }
    }
}

@Composable
private fun Swatches() {
    val page = DSTheme.colors.bg
    Cells(steps("color"), DSTheme.size.row * 2) { role ->
        val color = DSTheme.colors[role] ?: return@Cells
        val shape = dsShape(min(DSTheme.shape.sm, DSTheme.size.controlSm / 2))
        Column(verticalArrangement = Arrangement.spacedBy(DSTheme.space.xs)) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(DSTheme.size.controlLg)
                    .background(color, shape)
                    .border(DSTheme.stroke.hairline, DSTheme.colors.border, shape),
            )
            Column {
                DSText(role, role = DSTextRole.caption, maxLines = 1)
                DSText(hexOf(color), role = DSTextRole.caption, tone = DSTextTone.muted, maxLines = 1)
                if (role in TEXT_ROLES) {
                    DSText(contrastText(color, page), role = DSTextRole.caption, tone = DSTextTone.muted, maxLines = 1)
                }
            }
        }
    }
}

/** The roles that draw text on the page, so their contrast against it matters. */
private val TEXT_ROLES = setOf("text", "textMuted", "textSubtle", "accentText")

@Composable
private fun TypeRoles() {
    DSTextRole.entries.forEach { role ->
        val type = DSTheme.type[role.name]
        val weight = type?.text?.fontWeight?.weight
        val size =
            type
                ?.text
                ?.fontSize
                ?.value
                ?.toInt()
        Specimen("${role.name} · ${type?.family} $size, $weight") { DSText("Harbour lights", role = role) }
    }
}

@Composable
private fun Shapes() {
    SpecimenRow {
        steps("radius").forEach { step ->
            val shape = dsShape(DSTheme.shape[step] ?: return@forEach)
            Specimen(step) {
                Box(
                    Modifier
                        .size(DSTheme.size.row)
                        .background(DSTheme.colors.accentSoft, shape)
                        .border(DSTheme.stroke.thin, DSTheme.colors.accentText, shape),
                )
            }
        }
    }
}

@Composable
private fun Bars(
    type: String,
    length: @Composable (String) -> Dp?,
) {
    Column(verticalArrangement = Arrangement.spacedBy(DSTheme.space.sm)) {
        steps(type).forEach { step ->
            val value = length(step) ?: return@forEach
            Row(verticalAlignment = Alignment.CenterVertically) {
                DSText(step, Modifier.weight(1f), role = DSTextRole.code)
                DSText(value.value.toString().removeSuffix(".0"), Modifier.weight(1f), DSTextRole.code, DSTextTone.muted)
                Box(Modifier.weight(2f)) { Box(Modifier.size(value, DSTheme.space.md).background(DSTheme.colors.accent)) }
            }
        }
    }
}

@Composable
private fun Strokes() {
    steps("stroke").forEach { step ->
        val value = DSTheme.stroke[step] ?: return@forEach
        Row(verticalAlignment = Alignment.CenterVertically) {
            DSText(step, Modifier.weight(1f), role = DSTextRole.code)
            DSText(value.value.toString().removeSuffix(".0"), Modifier.weight(1f), DSTextRole.code, DSTextTone.muted)
            Box(Modifier.weight(2f).height(value).background(DSTheme.colors.text))
        }
    }
}

@Composable
private fun Elevations() {
    Cells(steps("elevation"), DSTheme.size.row * 2) { level ->
        DSElevationSample(level, Modifier.fillMaxWidth().padding(bottom = DSTheme.space.md)) {
            DSText(level, Modifier.padding(DSTheme.space.lg), role = DSTextRole.label)
        }
    }
}

@Composable
private fun Motion() {
    val motion = DSTheme.motion
    var moved by remember { mutableStateOf(false) }
    val target = if (moved) 1f else 0f
    val quick by animateFloatAsState(target, motion.quickSpec(), label = "quick")
    val standard by animateFloatAsState(target, motion.standardSpec(), label = "standard")
    val slow by animateFloatAsState(target, motion.slowSpec(), label = "slow")
    Track("quick · ${motion.quick} ms", quick)
    Track("standard · ${motion.standard} ms", standard)
    Track("slow · ${motion.slow} ms", slow)
    DSButton("Play", { moved = !moved }, emphasis = DSButtonEmphasis.secondary, size = DSButtonSize.compact)
    DSText("Press: ${DSTheme.state.press.name}", role = DSTextRole.caption, tone = DSTextTone.muted)
    SpecimenRow {
        DSInteractionState.entries.forEach { state ->
            Specimen(state.name) { DSForcedState(state) { DSButton("Press me", {}) } }
        }
    }
}

@Composable
private fun Track(
    name: String,
    progress: Float,
) {
    DSText(name, role = DSTextRole.caption, tone = DSTextTone.muted)
    BoxWithConstraints(Modifier.fillMaxWidth().background(DSTheme.colors.surfaceSunken)) {
        val block = DSTheme.size.iconLg
        Box(Modifier.offset(x = (maxWidth - block) * progress).size(block).background(DSTheme.colors.accent))
    }
}

@Composable
private fun Icons() {
    Cells(DSGlyph.entries, DSTheme.size.row + DSTheme.space.md) { glyph ->
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(DSTheme.space.xs),
        ) {
            DSIcon(glyph, size = DSIconSize.large)
            DSText(glyph.name, role = DSTextRole.caption, tone = DSTextTone.subtle, maxLines = 1)
        }
    }
}
