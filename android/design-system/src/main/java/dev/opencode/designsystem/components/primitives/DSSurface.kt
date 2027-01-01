package dev.opencode.designsystem.components.primitives

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.actions.systemShadow
import dev.opencode.designsystem.components.lists.lineOnEdge
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.DSFillMaterial
import dev.opencode.designsystem.draw.DSPressable
import dev.opencode.designsystem.draw.LocalDSCarouselItem
import dev.opencode.designsystem.draw.LocalDSSurfaceHook
import dev.opencode.designsystem.draw.asGround
import dev.opencode.designsystem.draw.blockPlace
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.inside
import dev.opencode.designsystem.draw.keepsStrongTitles
import dev.opencode.designsystem.draw.materialFill
import dev.opencode.designsystem.spec.DSElevation
import dev.opencode.designsystem.spec.DSSurfaceLook
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.LocalDSStrongTitles
import dev.opencode.designsystem.theme.dsShape

enum class DSSurfaceLevel { base, raised, sunken, inverse }

/** The corners of one surface; `style` keeps the style's own. */
enum class DSSurfaceCorner { style, none, xs, sm, md, lg, xl }

/**
 * The container shape other components sit on. With [onClick] it is pressable. It brings its own padding. A `raised` one with a look can
 * be a dock at the foot of a page: how far it stands from the edges of the screen is the caller's.
 */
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
    val hook = LocalDSSurfaceHook.current
    val own =
        when (level) {
            DSSurfaceLevel.base -> dsFill(style.option("fill"), stroke = stroke)
            DSSurfaceLevel.raised -> dsFill("raised", stroke = stroke)
            DSSurfaceLevel.sunken -> dsFill("sunken", stroke = stroke)
            DSSurfaceLevel.inverse -> dsFill("inverse", stroke = stroke)
        }.asGround()
    val raised = level == DSSurfaceLevel.raised
    val filled = if (raised) style.raisedFill(own) else own
    val strokePlace = style.option("strokePlace")
    val onEdge = strokePlace == "edge"
    val fill = if (onEdge) filled.copy(borderWidth = 0.dp) else filled
    val elevation = if (raised) style.raisedElevation() else DSTheme.elevation.none
    val bySystem = style.option("shadowForm") == "system"
    val radius = style.sizeBetween("radius") ?: style.radius("radius")
    val shape = dsShape(if (corner == DSSurfaceCorner.style) radius else requireNotNull(DSTheme.shape[corner.name]))
    val pad = style.space("pad")
    val outer = modifier.blockPlace(style.space("outset"))
    val place = if (bySystem) outer.systemShadow(fill.shadow(elevation), shape) else outer
    val ownShadow = if (bySystem) DSTheme.elevation.none else elevation
    val item = LocalDSCarouselItem.current.inside
    // A ground that a look lets shine through is still the same ground.
    val strong = LocalDSStrongTitles.current && onClick == null && own.copy(material = filled.material).keepsStrongTitles(DSTheme.colors)
    val inside: @Composable BoxScope.() -> Unit = {
        CompositionLocalProvider(
            LocalDSCarouselItem provides item,
            LocalDSSurfaceHook provides null,
            LocalDSStrongTitles provides strong,
        ) {
            Box((hook?.inside ?: Modifier).padding(pad), content = content)
        }
        if (onEdge) Spacer(Modifier.matchParentSize().lineOnEdge(filled, shape))
    }
    if (onClick == null) {
        DSContainer(fill, shape, place, ownShadow, clipContent = strokePlace == "over", content = inside)
    } else {
        DSPressable(
            onClick,
            fill,
            shape,
            place,
            ownShadow,
            contentAlignment = Alignment.TopStart,
            clipContent = strokePlace == "over",
            content = inside,
        )
    }
}

/** The fill of a `raised` Surface: glass where the style asks for it, and as strong and with the line that a look gives it. */
@Composable
internal fun DSComponentStyle.raisedFill(own: DSFill): DSFill {
    val fill = materialFill("material", own)
    if (fill.material == DSFillMaterial.wash) return fill
    val ground = if (fill.material == DSFillMaterial.glass) sizeBetween("glassGround") else sizeBetween("ground")
    val colors = DSTheme.colors
    val edge = sizeBetween("edge")?.let { colors.surfaceRaised.toward(colors.text, it.value) }
    return fill.copy(
        background = if (ground == null) fill.background else fill.background.copy(alpha = ground.value),
        border = edge ?: fill.border,
        borderWidth = if (edge == null) fill.borderWidth else stroke("stroke"),
    )
}

/** The shadow of a `raised` Surface, with what a look changes of it. */
@Composable
internal fun DSComponentStyle.raisedElevation(): DSElevation {
    val own = elevation("elevation")
    return own.copy(
        y = sizeBetween("shadowY") ?: own.y,
        blur = sizeBetween("shadow") ?: own.blur,
        opacity = sizeBetween("shadowStrength")?.value ?: own.opacity,
    )
}

/** This colour with a [share] of the [other], each channel by itself. */
internal fun Color.toward(
    other: Color,
    share: Float,
): Color =
    Color(
        red = red + (other.red - red) * share,
        green = green + (other.green - green) * share,
        blue = blue + (other.blue - blue) * share,
        alpha = alpha + (other.alpha - alpha) * share,
    )
