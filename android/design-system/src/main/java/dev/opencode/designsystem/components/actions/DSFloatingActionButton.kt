package dev.opencode.designsystem.components.actions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import dev.opencode.designsystem.components.layout.FillsRow
import dev.opencode.designsystem.components.layout.LocalDSAttachedAtEnd
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSPressable
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.dsNaturalWidth
import dev.opencode.designsystem.draw.materialFill
import dev.opencode.designsystem.draw.rememberDSPress
import dev.opencode.designsystem.spec.DSFloatingActionButtonLook
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme

enum class DSFloatingActionButtonSize { regular, small }

enum class DSFloatingActionButtonLabel { icon, extended }

enum class DSFloatingActionButtonWidth { hug, fill }

/**
 * The main action of a screen, floating above its content. [labelContent] shows when [label] is `extended`; otherwise
 * it is what a screen reader says. An `extended` button can leave out its [glyph]. One that
 * fills the [width] is as tall as a Button; beside other things in a row, give it a `weight` too.
 */
@Composable
fun DSFloatingActionButton(
    glyph: DSGlyph?,
    labelContent: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: DSFloatingActionButtonSize = DSFloatingActionButtonSize.regular,
    label: DSFloatingActionButtonLabel = DSFloatingActionButtonLabel.icon,
    width: DSFloatingActionButtonWidth = DSFloatingActionButtonWidth.hug,
    enabled: Boolean = true,
    look: DSFloatingActionButtonLook? = null,
) {
    val style = DSTheme.component("fab", look)
    val space = DSTheme.space
    val small = size == DSFloatingActionButtonSize.small
    val extended = label == DSFloatingActionButtonLabel.extended
    val fills = width == DSFloatingActionButtonWidth.fill
    val side =
        when {
            small -> DSTheme.size.controlMd
            fills -> DSTheme.size.controlLg
            else -> style.fabSide()
        }
    val padding =
        when {
            !extended -> Modifier
            glyph == null || fills -> Modifier.padding(horizontal = space.lg, vertical = space.xs)
            small -> Modifier.padding(start = space.md, end = space.lg, top = space.xs, bottom = space.xs)
            else -> Modifier.padding(start = space.lg, end = space.xl, top = space.xs, bottom = space.xs)
        }
    DSPressable(
        onClick = onClick,
        fill = style.fabFill(),
        shape = style.shape("radius").attached(LocalDSAttachedAtEnd.current),
        modifier =
            modifier
                .then(if (fills) Modifier.then(FillsRow).fillMaxWidth() else Modifier)
                .then(if (extended) Modifier else Modifier.semantics { contentDescription = labelContent }),
        elevation = style.elevation("elevation"),
        press = rememberDSPress(enabled),
    ) {
        Row(
            modifier =
                (if (fills) Modifier.fillMaxWidth() else Modifier.dsNaturalWidth())
                    .defaultMinSize(side, side)
                    .then(padding),
            horizontalArrangement = Arrangement.spacedBy(space.sm, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (glyph != null) DSGlyphMark(glyph, if (small || fills) DSTheme.size.iconMd else DSTheme.size.iconLg)
            if (extended) DSLabel(labelContent, DSTheme.type.label, Modifier.weight(1f, fill = false), align = TextAlign.Center)
        }
    }
}

/** Square corners at the side of the screen that it touches. */
private fun RoundedCornerShape.attached(atEnd: Boolean?): RoundedCornerShape =
    when (atEnd) {
        null -> this
        true -> RoundedCornerShape(topStart = topStart, topEnd = CornerSize(0), bottomEnd = CornerSize(0), bottomStart = bottomStart)
        false -> RoundedCornerShape(topStart = CornerSize(0), topEnd = topEnd, bottomEnd = bottomEnd, bottomStart = CornerSize(0))
    }

/** The side of a `regular` button that does not fill the width. */
@Composable
internal fun DSComponentStyle.fabSide(): Dp = sizeBetween("size") ?: (DSTheme.size.controlLg + DSTheme.space.sm)

@Composable
internal fun DSComponentStyle.fabFill(): DSFill =
    when (val color = option("color")) {
        // Nearly the colour of the page, so it has an edge of its own, whatever `stroke` says.
        "surface" -> materialFill("material", dsFill("raised", stroke = stroke("surfaceStroke")))
        else -> dsFill("solid", DSTone.of(color), stroke("stroke"))
    }
