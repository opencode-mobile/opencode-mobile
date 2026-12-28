package dev.opencode.designsystem.components.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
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
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.forDanger
import dev.opencode.designsystem.draw.materialFill
import dev.opencode.designsystem.draw.rememberDSPress
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme

/**
 * A pill of actions floating above the content. The caller places it. Where the style puts the labels below, all actions are drawn alike and
 * share the width.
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
    DSContainer(
        fill = fill,
        shape = style.shape("radius"),
        modifier =
            (if (wide) modifier.padding(horizontal = LocalDSDockInset.current).fillMaxWidth() else modifier)
                .semantics { accessibilityLabel?.let { contentDescription = it } },
        elevation = style.elevation("elevation"),
    ) {
        Row(
            modifier =
                Modifier
                    .padding(horizontal = space.sm, vertical = if (labelled) space.xs else space.sm)
                    .then(
                        when {
                            wide -> Modifier.fillMaxWidth()
                            // Every place as wide as the widest.
                            labelled -> Modifier.width(IntrinsicSize.Max)
                            else -> Modifier
                        },
                    ),
            horizontalArrangement = Arrangement.spacedBy(space.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val share = if (wide || labelled) Modifier.weight(1f) else Modifier
            actions.forEach { action ->
                Box(share, propagateMinConstraints = true) {
                    if (labelled) {
                        LabelledDockButton(
                            action,
                            fill.content,
                            style.shape("radius"),
                        )
                    } else {
                        DockButton(action, style.option("fill"), wide)
                    }
                }
            }
        }
    }
}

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
            Modifier.defaultMinSize(minHeight = DSTheme.size.touch).padding(horizontal = DSTheme.space.xs),
            Arrangement.spacedBy(DSTheme.space.xxs, Alignment.CenterVertically),
            Alignment.CenterHorizontally,
        ) {
            Box(contentAlignment = Alignment.Center) {
                DSGlyphMark(action.glyph, glyph)
                action.badgeContent?.let { ButtonBadge(fill, DSTheme.shape.full, glyph, glyph, action.badgePlace, badge = it) }
                if (action.badge && action.badgeContent == null) DSBadge(Modifier.onGlyphCorner(glyph))
            }
            DSLabel(action.label, DSTheme.type.labelSmall, Modifier.clearAndSetSemantics {}, align = TextAlign.Center)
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
        DSIconButtonEmphasis.secondary -> iconButtonFill(emphasis)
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
