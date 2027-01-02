package dev.opencode.designsystem.components.actions

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import dev.opencode.designsystem.components.feedback.SizedSpinner
import dev.opencode.designsystem.components.layout.FillsRow
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSDot
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSOverTint
import dev.opencode.designsystem.draw.OnFill
import dev.opencode.designsystem.draw.directionOfLayout
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.dsInsetFocusRing
import dev.opencode.designsystem.draw.dsNaturalWidth
import dev.opencode.designsystem.draw.dsPressTint
import dev.opencode.designsystem.draw.dsPressable
import dev.opencode.designsystem.draw.filledOverPage
import dev.opencode.designsystem.draw.hoverOpacity
import dev.opencode.designsystem.draw.offGlass
import dev.opencode.designsystem.draw.overlayOpacity
import dev.opencode.designsystem.draw.rememberDSPress
import dev.opencode.designsystem.draw.ringLiesOverTouch
import dev.opencode.designsystem.spec.DSColors
import dev.opencode.designsystem.spec.weighted
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.dsShape

/** `join: one` of a Button Group: one pill as tall as a `medium` Button, that holds its buttons without a shape of their own. */
@Composable
internal fun ButtonPill(
    style: DSComponentStyle,
    buttons: List<DSButtonGroupItem>,
    fills: Boolean,
    accessibilityLabel: String?,
    modifier: Modifier,
) {
    val height = DSTheme.component("button").size("heightMedium")
    val line = DSTheme.stroke.thin
    val group =
        modifier.then(if (fills) FillsRow.fillMaxWidth() else Modifier).semantics {
            isTraversalGroup = true
            accessibilityLabel?.let { contentDescription = it }
        }
    DSContainer(
        fill = dsFill("surface", stroke = line).copy(border = DSTheme.colors.borderSoft).filledOverPage(),
        shape = dsShape(DSTheme.shape.full),
        modifier = group,
        clipContent = true,
    ) {
        Row(
            modifier = Modifier.dsNaturalWidth().defaultMinSize(minHeight = height).height(IntrinsicSize.Min),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            buttons.forEachIndexed { index, button ->
                key(index) {
                    if (index > 0) {
                        val inset = style.sizeBetween("lineInset") ?: DSTheme.space.sm
                        Spacer(
                            Modifier
                                .width(line)
                                .fillMaxHeight()
                                .padding(vertical = inset)
                                .background(DSTheme.colors.borderSoft),
                        )
                    }
                    PillButton(style, button, height, if (fills) Modifier.weight(1f) else Modifier)
                }
            }
        }
    }
}

/** One button of the pill. A press tints it from edge to edge and moves nothing. */
@Composable
private fun PillButton(
    style: DSComponentStyle,
    item: DSButtonGroupItem,
    height: Dp,
    place: Modifier,
) {
    val button = DSTheme.component("button")
    val press = rememberDSPress(item.enabled, loading = item.loading, move = style.move("press", DSTheme.motion.quickSpec()))
    val ink by animateColorAsState(DSTheme.colors.pillInk(item), style.move("state", snap()), label = "part of a pill")
    val alone = item.words == DSButtonWords.hidden && item.leadingIcon != null && item.leadingDot == null
    val state = DSTheme.state
    val fill = DSFill(Color.Transparent, ink)
    // The pill cuts the ring to its own ends.
    val ring = dsShape(height / 2)
    // `pressPlace: under` keeps it there whatever the platform has.
    val staysUnder = style.option("pressPlace") == "under"
    val over = if (staysUnder) null else DSOverTint(RectangleShape).offGlass(fill)
    Box(
        modifier =
            place
                .fillMaxHeight()
                .then(if (alone) Modifier.width(height) else Modifier)
                .then(item.modifier)
                .dsPressable(press, item.onClick, ring, joined = true, fades = false, moves = false, over = over)
                .dsPressTint(
                    press = press,
                    shape = RectangleShape,
                    color = ink,
                    pressed = state.overlayOpacity(DSTheme.elevation.none),
                    hovered = state.hoverOpacity(),
                    staysUnder = staysUnder,
                )
                .semantics {
                    selected = item.active
                    if (alone) contentDescription = item.label
                },
        contentAlignment = Alignment.Center,
    ) {
        OnFill(fill, press) {
            val glyph = if (alone) button.sizeOfGlyphAlone() else DSTheme.size.iconMd
            if (item.loading) {
                SizedSpinner(glyph)
            } else {
                Row(
                    modifier = if (alone) Modifier else Modifier.padding(horizontal = button.buttonSides()),
                    horizontalArrangement = Arrangement.spacedBy(DSTheme.space.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (item.leadingDot != null) DSDot(item.leadingDot) else item.leadingIcon?.let { DSGlyphMark(it, glyph) }
                    if (!alone) {
                        val type = button.text("text")
                        DSLabel(
                            text = item.label,
                            type = if (item.active) type.weighted("semibold") else type,
                            modifier = Modifier.weight(1f, fill = false),
                            maxLines = 1,
                            direction = directionOfLayout(),
                            clips = button.option("labelCut") == "clip",
                        )
                    }
                    item.trailingIcon?.let { DSGlyphMark(it, glyph) }
                }
            }
        }
        if (!ringLiesOverTouch(moves = false)) {
            // The pill's line lies over its content, so the ring begins where that line ends.
            Spacer(Modifier.matchParentSize().padding(DSTheme.stroke.thin).dsInsetFocusRing(press.focused, ring))
        }
    }
}

/** The glyph of a button without words is as large as that of a square button beside the pill. */
@Composable
private fun DSComponentStyle.sizeOfGlyphAlone(): Dp = DSTheme.component("iconButton").sizeBetween("glyph") ?: DSTheme.size.iconMd

/** The words and the glyphs of a part. */
internal fun DSColors.pillInk(item: DSButtonGroupItem): Color =
    when {
        !item.enabled -> textSubtle
        item.active -> onAccentSoft
        else -> text
    }
