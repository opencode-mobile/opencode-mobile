package dev.opencode.designsystem.components.inputs

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.dsContainer
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.dsFocusRing
import dev.opencode.designsystem.draw.dsPressMotion
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.dsShape

/** Renderer `slab.switch`: two square cells side by side, the active one filled and named, on a hard shadow. */
@Composable
internal fun SlabSwitch(
    config: DSSwitchConfig,
    modifier: Modifier,
) {
    val colors = DSTheme.colors
    val line = DSTheme.stroke.thick
    val shape = dsShape(DSTheme.shape.none)
    val shadow = DSTheme.elevation.low
    Row(
        modifier
            .dsPressMotion(config.press, shadow)
            .dsFocusRing(config.press.focused, shape)
            .dsContainer(DSFill(colors.surface, colors.text, colors.borderStrong, line), shape, shadow, config.press)
            .defaultMinSize(minHeight = DSTheme.size.controlSm)
            .padding(line)
            .width(IntrinsicSize.Max)
            .height(IntrinsicSize.Min)
            // The words are decoration: the component already tells a screen reader its state.
            .clearAndSetSemantics {},
    ) {
        SlabCell("Off", !config.on, colors.surfaceInverse, colors.textInverse)
        Spacer(Modifier.width(line).fillMaxHeight().background(colors.borderStrong))
        SlabCell("On", config.on, config.onFill.background, config.onFill.content)
    }
}

/** The word stays in place, unseen, while the cell is not [active], so both cells keep their width. */
@Composable
private fun RowScope.SlabCell(
    word: String,
    active: Boolean,
    fill: Color,
    content: Color,
) {
    Box(
        modifier =
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(if (active) fill else Color.Transparent)
                .padding(horizontal = DSTheme.space.sm),
        contentAlignment = Alignment.Center,
    ) { DSLabel(word, DSTheme.type.labelSmall, color = if (active) content else Color.Transparent, maxLines = 1) }
}

/** Renderer `pebble.switch`: a soft pill. The thumb stretches while held and carries a check when on. */
@Composable
internal fun PebbleSwitch(
    config: DSSwitchConfig,
    modifier: Modifier,
) {
    val colors = DSTheme.colors
    val shape = dsShape(DSTheme.shape.full)
    val progress = switchProgress(config.on)
    val track by animateColorAsState(
        targetValue = if (config.on) config.onFill.background else colors.surfaceSunken,
        animationSpec = DSTheme.motion.standardSpec(),
        label = "track",
    )
    Box(
        modifier
            .dsFocusRing(config.press.focused, shape)
            .background(track, shape)
            .size(PEBBLE_WIDTH, PEBBLE_HEIGHT),
    ) {
        Box(
            modifier =
                Modifier
                    .layout { measurable, _ ->
                        val inset = PEBBLE_INSET.toPx()
                        val width = lerp(PEBBLE_THUMB.toPx(), PEBBLE_THUMB_HELD.toPx(), config.press.fraction)
                        val thumb = measurable.measure(Constraints.fixed(width.toInt(), PEBBLE_THUMB.roundToPx()))
                        val track = PEBBLE_WIDTH.roundToPx()
                        layout(track, PEBBLE_HEIGHT.roundToPx()) {
                            // Off rests on the start inset and on on the end inset, so the stretch goes inwards.
                            thumb.placeRelative(lerp(inset, track - inset - width, progress.value).toInt(), inset.toInt())
                        }
                    }.dsContainer(dsFill("surface"), shape, DSTheme.elevation.low),
            contentAlignment = Alignment.Center,
        ) {
            DSGlyphMark(
                glyph = DSGlyph.check,
                size = DSTheme.size.iconSm,
                modifier = Modifier.graphicsLayer { alpha = progress.value.coerceIn(0f, 1f) },
                color = config.onFill.background,
            )
        }
    }
}

/** Renderer `ledger.switch`: a bead on a rule, hollow at the start when off and solid at the end when on. */
@Composable
internal fun LedgerSwitch(
    config: DSSwitchConfig,
    modifier: Modifier,
) {
    val colors = DSTheme.colors
    val strokes = DSTheme.stroke
    val progress = switchProgress(config.on)
    val halo = colors.text.copy(alpha = DSTheme.state.pressedOverlay)
    Spacer(
        modifier
            .dsFocusRing(config.press.focused, dsShape(DSTheme.shape.none))
            .size(LEDGER_WIDTH, LEDGER_BEAD)
            .drawBehind {
                val on = progress.value.coerceIn(0f, 1f)
                val ink = lerp(colors.borderStrong, config.onFill.background, on)
                val middle = size.height / 2
                val travelled = lerp(middle, size.width - middle, progress.value)
                val center = Offset(if (layoutDirection == LayoutDirection.Rtl) size.width - travelled else travelled, middle)
                val thin = strokes.thin.toPx()
                drawLine(ink, Offset(0f, middle), Offset(size.width, middle), lerp(thin, strokes.thick.toPx(), on))
                val held = config.press.fraction
                if (held > 0f) drawCircle(halo, middle * (1 + held), center)
                drawCircle(lerp(colors.bg, config.onFill.background, on), middle, center)
                drawCircle(ink, middle - thin / 2, center, style = Stroke(thin))
            },
    )
}

// The renderers' own geometry.
private val PEBBLE_WIDTH = 56.dp
private val PEBBLE_HEIGHT = 34.dp
private val PEBBLE_INSET = 4.dp
private val PEBBLE_THUMB = 26.dp
private val PEBBLE_THUMB_HELD = 32.dp
private val LEDGER_WIDTH = 44.dp
private val LEDGER_BEAD = 16.dp
