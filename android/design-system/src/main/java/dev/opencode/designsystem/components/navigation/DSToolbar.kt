package dev.opencode.designsystem.components.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.dsShape

enum class DSToolbarPlacement { bottom, inline }

/** Actions for the current screen or selection. At the `bottom` its fill reaches under the system navigation bar. */
@Composable
fun DSToolbar(
    actions: List<DSBarAction>,
    modifier: Modifier = Modifier,
    placement: DSToolbarPlacement = DSToolbarPlacement.bottom,
    accessibilityLabel: String? = null,
) {
    val space = DSTheme.space
    val inline = placement == DSToolbarPlacement.inline
    ToolbarBar(modifier, inline, accessibilityLabel, if (inline) space.xs else space.sm, space.xs) {
        Row(
            modifier = if (inline) Modifier else Modifier.fillMaxWidth(),
            horizontalArrangement =
                if (inline) Arrangement.spacedBy(space.xs) else Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically,
        ) { actions.forEach { BarActionButton(it) } }
    }
}

/**
 * A toolbar whose [actions] are buttons with labels: a `DSButtonGroup`, or a Floating Action Button that fills it between
 * plain icon buttons. They line up with the page.
 */
@Composable
fun DSToolbar(
    modifier: Modifier = Modifier,
    placement: DSToolbarPlacement = DSToolbarPlacement.bottom,
    accessibilityLabel: String? = null,
    actions: @Composable RowScope.() -> Unit,
) {
    val space = DSTheme.space
    val inline = placement == DSToolbarPlacement.inline
    ToolbarBar(modifier, inline, accessibilityLabel, if (inline) space.xs else space.screen, space.sm) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(space.sm, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
            content = actions,
        )
    }
}

@Composable
private fun ToolbarBar(
    modifier: Modifier,
    inline: Boolean,
    accessibilityLabel: String?,
    padX: Dp,
    padY: Dp,
    actions: @Composable () -> Unit,
) {
    val style = DSTheme.component("toolbar")
    val stroke = style.stroke("stroke")
    val border = DSTheme.colors.border
    val surface = dsFill("surface", stroke = if (inline) stroke else DSTheme.stroke.none)
    DSContainer(
        fill = if (style.option("fill") == "bg") surface.copy(background = DSTheme.colors.bg) else surface,
        shape = if (inline) DSTheme.component("surface").shape("radius") else dsShape(DSTheme.shape.none),
        modifier =
            modifier
                .then(if (inline) Modifier else Modifier.fillMaxWidth().edgeRule(stroke, top = true) { border })
                .semantics { accessibilityLabel?.let { contentDescription = it } },
        elevation = style.elevation("elevation"),
    ) {
        Box(
            modifier =
                Modifier
                    .then(
                        if (inline) {
                            Modifier
                        } else {
                            Modifier.windowInsetsPadding(WindowInsets.navigationBars).padding(top = stroke).fillMaxWidth()
                        },
                    ).defaultMinSize(minHeight = DSTheme.size.controlLg)
                    .padding(horizontal = padX, vertical = padY),
            contentAlignment = Alignment.Center,
        ) { actions() }
    }
}
