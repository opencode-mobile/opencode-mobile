package dev.opencode.designsystem.components.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.actions.ButtonBadge
import dev.opencode.designsystem.components.actions.DSIconButtonEmphasis
import dev.opencode.designsystem.components.actions.iconButtonFill
import dev.opencode.designsystem.components.data.DSBadge
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSPressable
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.asGround
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.forDanger
import dev.opencode.designsystem.draw.materialFill
import dev.opencode.designsystem.draw.rememberDSPress
import dev.opencode.designsystem.theme.DSTheme

/** A pill of actions floating above the content. The caller places it. */
@Composable
fun DSFloatingDock(
    actions: List<DSBarAction>,
    modifier: Modifier = Modifier,
    accessibilityLabel: String? = null,
) {
    val style = DSTheme.component("floatingDock")
    val inverse = style.option("fill") == "inverse"
    val gap = DSTheme.space.sm
    DSContainer(
        fill = style.materialFill("material", dsFill(style.option("fill"), stroke = style.stroke("stroke")).asGround()),
        shape = style.shape("radius"),
        modifier = modifier.semantics { accessibilityLabel?.let { contentDescription = it } },
        elevation = style.elevation("elevation"),
    ) {
        Row(
            modifier = Modifier.padding(gap),
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalAlignment = Alignment.CenterVertically,
        ) { actions.forEach { DockButton(it, inverse) } }
    }
}

/** An Icon Button that lies flat on the dock and draws in the dock's colours. */
@Composable
private fun DockButton(
    action: DSBarAction,
    inverse: Boolean,
) {
    val style = DSTheme.component("iconButton")
    val stroke = style.stroke("stroke")
    val colors = DSTheme.colors
    val fill =
        when (action.emphasis) {
            DSIconButtonEmphasis.primary -> {
                val solid = dsFill("solid", DSTone.of(style.option("primaryColor")), stroke)
                // The inverse fill is the primary colour in most styles, so the button swaps with it.
                if (inverse) solid.copy(background = colors.surface, content = colors.text) else solid
            }
            DSIconButtonEmphasis.secondary -> style.iconButtonFill(action.emphasis)
            DSIconButtonEmphasis.tertiary -> dsFill("ghost").copy(content = if (inverse) colors.textInverse else colors.text)
            DSIconButtonEmphasis.danger -> dsFill("ghost").forDanger()
        }
    val button = @Composable {
        DSPressable(
            onClick = action.onClick,
            fill = if (action.badgeContent == null) fill else fill.copy(borderWidth = 0.dp),
            shape = style.shape("radius"),
            modifier = Modifier.semantics { contentDescription = action.label },
            press = rememberDSPress(enabled = action.enabled),
        ) {
            Box(Modifier.size(style.size("sizeCompact")), contentAlignment = Alignment.Center) {
                DSGlyphMark(action.glyph, DSTheme.size.iconSm)
                action.badgeContent?.let {
                    ButtonBadge(fill, style.radius("radius"), style.size("sizeCompact"), DSTheme.size.iconSm, action.badgePlace, badge = it)
                }
            }
        }
    }
    action.anchor {
        Box(contentAlignment = Alignment.Center) {
            button()
            if (action.badge && action.badgeContent == null) DSBadge(Modifier.onGlyphCorner(DSTheme.size.iconSm))
        }
    }
}
