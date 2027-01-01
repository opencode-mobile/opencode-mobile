package dev.opencode.designsystem.components.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.actions.ButtonBadge
import dev.opencode.designsystem.components.actions.DSIconButtonEmphasis
import dev.opencode.designsystem.components.actions.iconButtonFill
import dev.opencode.designsystem.components.data.DSBadge
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSPressable
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.asGround
import dev.opencode.designsystem.draw.cased
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.forDanger
import dev.opencode.designsystem.draw.materialFill
import dev.opencode.designsystem.draw.rememberDSPress
import dev.opencode.designsystem.draw.saysItsWidth
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.dsShape

/**
 * A pill of actions floating above the content. The caller places it. Where the style puts the labels below, all actions are drawn alike and
 * share the width. A label breaks between words and takes two lines at most. Where one of them does not fit so, none is drawn, and a screen
 * reader still says them all.
 */
@Composable
fun DSFloatingDock(
    actions: List<DSBarAction>,
    modifier: Modifier = Modifier,
    accessibilityLabel: String? = null,
) {
    val style = DSTheme.component("floatingDock")
    val space = DSTheme.space
    val fill = style.materialFill("material", dsFill(style.option("fill"), stroke = style.stroke("stroke")).asGround())
    val labelled = style.option("labels") == "below"
    val wide = style.option("width") == "fill"
    val shape = dsShape(style.sizeBetween("radius") ?: style.radius("radius"))
    DSContainer(
        fill = fill,
        shape = shape,
        modifier =
            (if (wide) modifier.padding(horizontal = LocalDSDockInset.current).fillMaxWidth() else modifier)
                .semantics { accessibilityLabel?.let { contentDescription = it } },
        elevation = style.elevation("elevation"),
    ) {
        if (labelled) {
            // The room is known before anything is drawn, so the labels never come and go in one place.
            BoxWithConstraints(Modifier.saysItsWidth(DSTheme.size.touch * actions.size), propagateMinConstraints = true) {
                val room = with(LocalDensity.current) { dockLabelRoom(maxWidth, actions.size, space.sm, space.xs).toPx() }
                val named = labelsFit(measuredLabels(actions, room), room)
                LabelledActions(actions, named, wide, fill.content, shape)
            }
        } else {
            Row(
                modifier = Modifier.padding(space.sm).then(if (wide) Modifier.fillMaxWidth() else Modifier),
                horizontalArrangement = Arrangement.spacedBy(space.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val share = if (wide) Modifier.weight(1f) else Modifier
                actions.forEach { action -> Box(share, propagateMinConstraints = true) { DockButton(action, style.option("fill"), wide) } }
            }
        }
    }
}

/** The actions with their labels below, or with none where not all of them are [named], in places as wide as the widest. */
@Composable
private fun LabelledActions(
    actions: List<DSBarAction>,
    named: Boolean,
    wide: Boolean,
    ink: Color,
    shape: Shape,
) = Row(
    modifier =
        Modifier
            .padding(horizontal = DSTheme.space.sm, vertical = DSTheme.space.xs)
            .then(if (wide) Modifier.fillMaxWidth() else Modifier.width(IntrinsicSize.Max)),
    horizontalArrangement = Arrangement.spacedBy(DSTheme.space.sm),
    verticalAlignment = Alignment.CenterVertically,
) {
    actions.forEach { action ->
        Box(Modifier.weight(1f), propagateMinConstraints = true) { LabelledDockButton(action, named, ink, shape) }
    }
}

/** A label in the room of one action: how wide its [longestWord] is, in pixels, and in how many [lines] it stands. */
internal class DSDockLabel(
    val longestWord: Float,
    val lines: Int,
)

/** Whether all [labels] break between words only and take two lines at most in this [room]. One that does not takes the others with it. */
internal fun labelsFit(
    labels: List<DSDockLabel>,
    room: Float,
): Boolean = labels.all { it.longestWord <= room && it.lines <= LABEL_LINES }

/** How wide a label can be in a dock that has [width] for [count] actions, [gap] apart and from its ends, with [padding] in each. */
internal fun dockLabelRoom(
    width: Dp,
    count: Int,
    gap: Dp,
    padding: Dp,
): Dp = ((width - gap * (count + 1)) / count.coerceAtLeast(1) - padding * 2).coerceAtLeast(0.dp)

@Composable
private fun measuredLabels(
    actions: List<DSBarAction>,
    room: Float,
): List<DSDockLabel> {
    val measurer = rememberTextMeasurer(cacheSize = actions.size + 1)
    val type = DSTheme.type.labelSmall
    val constraints = if (room.isInfinite()) Constraints() else Constraints(maxWidth = room.toInt())
    return actions.map {
        val measured = measurer.measure(type.cased(it.label), type.text, constraints = constraints)
        DSDockLabel(measured.multiParagraph.intrinsics.minIntrinsicWidth, measured.lineCount)
    }
}

private const val LABEL_LINES = 2

/** How much further in than its place a dock that fills it stands, as in the middle of a Screen Scaffold. */
internal val LocalDSDockInset = staticCompositionLocalOf { 0.dp }

/** An Icon Button that lies flat on the dock and draws in the dock's colours. */
@Composable
private fun DockButton(
    action: DSBarAction,
    dock: String,
    wide: Boolean,
) {
    val style = DSTheme.component("iconButton")
    val fill = style.dockButtonFill(action.emphasis, dock)
    val side = style.size("sizeCompact")
    action.anchor {
        Box(contentAlignment = Alignment.Center, propagateMinConstraints = wide) {
            DSPressable(
                onClick = action.onClick,
                fill = if (action.badgeContent == null) fill else fill.copy(borderWidth = 0.dp),
                shape = style.shape("radius"),
                modifier = Modifier.semantics { contentDescription = action.label },
                press = rememberDSPress(enabled = action.enabled),
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(side), contentAlignment = Alignment.Center) {
                    DSGlyphMark(action.glyph, DSTheme.size.iconSm)
                    action.badgeContent?.let {
                        ButtonBadge(fill, style.radius("radius"), side, DSTheme.size.iconSm, action.badgePlace, badge = it)
                    }
                    if (action.badge && action.badgeContent == null) DSBadge(Modifier.onGlyphCorner(DSTheme.size.iconSm))
                }
            }
        }
    }
}

/** An action with its label under its glyph, both in the dock's own [ink] whatever its emphasis. */
@Composable
private fun LabelledDockButton(
    action: DSBarAction,
    named: Boolean,
    ink: Color,
    shape: Shape,
) = action.anchor {
    val glyph = DSTheme.size.iconMd
    val fill = dsFill("ghost").copy(content = ink)
    DSPressable(
        onClick = action.onClick,
        fill = fill,
        shape = shape,
        modifier = Modifier.semantics { contentDescription = action.label },
        press = rememberDSPress(enabled = action.enabled),
    ) {
        Column(
            Modifier
                .defaultMinSize(
                    if (named) Dp.Unspecified else DSTheme.size.touch,
                    DSTheme.size.touch,
                ).padding(horizontal = DSTheme.space.xs),
            Arrangement.spacedBy(DSTheme.space.xxs, Alignment.CenterVertically),
            Alignment.CenterHorizontally,
        ) {
            Box(contentAlignment = Alignment.Center) {
                DSGlyphMark(action.glyph, glyph)
                action.badgeContent?.let { ButtonBadge(fill, DSTheme.shape.full, glyph, glyph, action.badgePlace, badge = it) }
                if (action.badge && action.badgeContent == null) DSBadge(Modifier.onGlyphCorner(glyph))
            }
            if (named) {
                DSLabel(
                    action.label,
                    DSTheme.type.labelSmall,
                    Modifier.clearAndSetSemantics {
                    },
                    maxLines = LABEL_LINES,
                    align = TextAlign.Center,
                )
            }
        }
    }
}

/** The fill of an Icon Button of this [emphasis] on a [dock] with this fill. */
@Composable
internal fun DSComponentStyle.dockButtonFill(
    emphasis: DSIconButtonEmphasis,
    dock: String,
): DSFill {
    val colors = DSTheme.colors
    return when (emphasis) {
        DSIconButtonEmphasis.primary -> {
            val solid = dsFill("solid", DSTone.of(option("primaryColor")), stroke("stroke"))
            // On a dock in the primary colour, which `inverse` is too in most styles, the button swaps with it.
            when (dock) {
                "inverse" -> solid.copy(background = colors.surface, content = colors.text)
                "primary" -> solid.copy(background = colors.onPrimary, content = colors.primary)
                else -> solid
            }
        }
        DSIconButtonEmphasis.secondary, DSIconButtonEmphasis.accent -> iconButtonFill(emphasis)
        DSIconButtonEmphasis.tertiary -> {
            val ink =
                when (dock) {
                    "inverse" -> colors.textInverse
                    "primary" -> colors.onPrimary
                    else -> colors.text
                }
            dsFill("ghost").copy(content = ink)
        }
        DSIconButtonEmphasis.danger -> dsFill("ghost").forDanger()
    }
}
