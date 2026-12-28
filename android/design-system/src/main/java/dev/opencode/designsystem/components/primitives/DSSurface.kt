package dev.opencode.designsystem.components.primitives

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSPressable
import dev.opencode.designsystem.draw.LocalDSCarouselItem
import dev.opencode.designsystem.draw.asGround
import dev.opencode.designsystem.draw.blockPlace
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.inside
import dev.opencode.designsystem.spec.DSSurfaceLook
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.dsShape

enum class DSSurfaceLevel { base, raised, sunken, inverse }

/** The corners of one surface; `style` keeps the style's own. */
enum class DSSurfaceCorner { style, none, xs, sm, md, lg, xl }

/** The container shape other components sit on. With [onClick] it is pressable. It brings its own padding. */
@Composable
fun DSSurface(
    modifier: Modifier = Modifier,
    level: DSSurfaceLevel = DSSurfaceLevel.base,
    corner: DSSurfaceCorner = DSSurfaceCorner.style,
    onClick: (() -> Unit)? = null,
    look: DSSurfaceLook? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val style = DSTheme.component("surface", look)
    val stroke = style.stroke("stroke")
    val fill =
        when (level) {
            DSSurfaceLevel.base -> dsFill(style.option("fill"), stroke = stroke)
            DSSurfaceLevel.raised -> dsFill("raised", stroke = stroke)
            DSSurfaceLevel.sunken -> dsFill("sunken", stroke = stroke)
            DSSurfaceLevel.inverse -> dsFill("inverse", stroke = stroke)
        }.asGround()
    val elevation = if (level == DSSurfaceLevel.raised) style.elevation("elevation") else DSTheme.elevation.none
    val shape = if (corner == DSSurfaceCorner.style) style.shape("radius") else dsShape(requireNotNull(DSTheme.shape[corner.name]))
    val pad = style.space("pad")
    val place = modifier.blockPlace(style.space("outset"))
    val item = LocalDSCarouselItem.current.inside
    val inside: @Composable BoxScope.() -> Unit = {
        CompositionLocalProvider(LocalDSCarouselItem provides item) { Box(Modifier.padding(pad), content = content) }
    }
    if (onClick == null) {
        DSContainer(fill, shape, place, elevation, content = inside)
    } else {
        DSPressable(onClick, fill, shape, place, elevation, contentAlignment = Alignment.TopStart, content = inside)
    }
}
