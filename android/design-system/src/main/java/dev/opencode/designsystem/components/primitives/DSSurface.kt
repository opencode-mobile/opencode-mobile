package dev.opencode.designsystem.components.primitives

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSPressable
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.theme.DSTheme

enum class DSSurfaceLevel { base, raised, sunken, inverse }

/** The container shape other components sit on. It has no padding of its own; with [onClick] it is pressable. */
@Composable
fun DSSurface(
    modifier: Modifier = Modifier,
    level: DSSurfaceLevel = DSSurfaceLevel.base,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val style = DSTheme.component("surface")
    val stroke = style.stroke("stroke")
    val fill =
        when (level) {
            DSSurfaceLevel.base -> dsFill("surface", stroke = stroke)
            DSSurfaceLevel.raised -> dsFill("raised", stroke = stroke)
            DSSurfaceLevel.sunken -> dsFill("sunken", stroke = stroke)
            DSSurfaceLevel.inverse -> dsFill("inverse", stroke = stroke)
        }
    val elevation = if (level == DSSurfaceLevel.raised) style.elevation("elevation") else DSTheme.elevation.none
    val shape = style.shape("radius")
    if (onClick == null) {
        DSContainer(fill, shape, modifier, elevation, content = content)
    } else {
        DSPressable(onClick, fill, shape, modifier, elevation, contentAlignment = Alignment.TopStart, content = content)
    }
}
