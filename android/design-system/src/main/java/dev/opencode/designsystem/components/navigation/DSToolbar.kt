package dev.opencode.designsystem.components.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.unit.dp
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
    val style = DSTheme.component("toolbar")
    val inline = placement == DSToolbarPlacement.inline
    val stroke = style.stroke("stroke")
    val border = DSTheme.colors.border
    val space = DSTheme.space
    val slack = compactButtonSlack()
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
        Row(
            modifier =
                Modifier
                    .then(
                        if (inline) {
                            Modifier.padding(horizontal = (space.xs - slack / 2).coerceAtLeast(0.dp))
                        } else {
                            Modifier
                                .windowInsetsPadding(WindowInsets.navigationBars)
                                .padding(top = stroke)
                                .fillMaxWidth()
                                .padding(horizontal = space.sm)
                        },
                    ).defaultMinSize(minHeight = DSTheme.size.controlLg)
                    .padding(vertical = (space.xs - slack / 2).coerceAtLeast(0.dp)),
            horizontalArrangement =
                if (inline) Arrangement.spacedBy((space.xs - slack).coerceAtLeast(0.dp)) else Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically,
        ) { actions.forEach { BarActionButton(it) } }
    }
}
