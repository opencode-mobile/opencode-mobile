package dev.opencode.designsystem.components.data

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.lists.AddressLabel
import dev.opencode.designsystem.components.lists.TitleRow
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSPressable
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.asGround
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.dsNaturalWidth
import dev.opencode.designsystem.draw.lineHeight
import dev.opencode.designsystem.draw.rememberDSHaptics
import dev.opencode.designsystem.draw.rememberDSPress
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.LocalDSContentColor
import dev.opencode.designsystem.theme.dsShape

/**
 * A card that is one of several choices. Put the choices in one parent with `Modifier.selectableGroup()`, so a screen
 * reader says how many there are.
 */
@Composable
fun DSSelectableCard(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    body: String? = null,
    glyph: DSGlyph? = null,
    enabled: Boolean = true,
) {
    val style = DSTheme.component("selectableCard")
    val look = style.option("selected")
    val stroke = style.stroke("stroke")
    val selectedStroke = style.stroke("selectedStroke")
    val filled = selected && look == "fill"
    val base = (if (filled) dsFill("tonal", DSTone.accent, stroke) else dsFill("surface", stroke = stroke)).asGround()
    val ringed = selected && look != "check" && selectedStroke > 0.dp
    val fill = if (ringed) base.copy(border = DSTheme.colors.accentText, borderWidth = selectedStroke) else base
    val heading = DSTheme.type.heading

    val haptics = rememberDSHaptics("selectableCard")

    DSPressable(
        onClick = {
            if (!selected) haptics.ticked()
            onClick()
        },
        fill = fill,
        shape = style.shape("radius"),
        modifier = modifier.fillMaxWidth().semantics { this.selected = selected },
        elevation = style.elevation("elevation"),
        press = rememberDSPress(enabled),
        role = Role.RadioButton,
        contentAlignment = Alignment.TopStart,
    ) {
        TitleRow(
            modifier =
                Modifier
                    .dsNaturalWidth()
                    .defaultMinSize(minHeight = DSTheme.size.touch)
                    .padding(style.space("pad")),
            beforeOnTop = true,
            textOnTop = true,
            before = {
                glyph?.let {
                    // Centred on the title's first line.
                    Box(Modifier.height(heading.lineHeight()), contentAlignment = Alignment.Center) {
                        DSGlyphMark(it, DSTheme.size.iconMd)
                    }
                }
            },
            end = { if (look == "check") CheckMark(selected, selectedStroke) },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(DSTheme.space.xxs)) {
                DSLabel(title, heading)
                body?.let {
                    AddressLabel(it, DSTheme.type.body, if (filled) LocalDSContentColor.current else DSTheme.colors.textMuted)
                }
            }
        }
    }
}

/** A round mark, empty until the card is selected. */
@Composable
private fun CheckMark(
    selected: Boolean,
    stroke: Dp,
) {
    val colors = DSTheme.colors
    val fill =
        if (selected) {
            DSFill(colors.accent, colors.onAccent, colors.accent, stroke)
        } else {
            dsFill("outline", stroke = stroke).copy(border = colors.borderControl, borderWidth = stroke)
        }
    DSContainer(
        fill = fill,
        shape = dsShape(DSTheme.shape.full),
        modifier = Modifier.size(DSTheme.size.iconMd + DSTheme.space.sm),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) DSGlyphMark(DSGlyph.check, DSTheme.size.iconSm)
    }
}
