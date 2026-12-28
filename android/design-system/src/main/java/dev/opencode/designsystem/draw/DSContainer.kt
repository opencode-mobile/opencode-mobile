package dev.opencode.designsystem.draw

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.layout.LocalDSToEdge
import dev.opencode.designsystem.spec.DSElevation
import dev.opencode.designsystem.spec.DSPressStyle
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.LocalDSStrongTitles

/** Shadow, background, pressed tint and border, in that order. Pass an [elevation] that went through [DSFill.shadow]. */
@Composable
internal fun Modifier.dsContainer(
    fill: DSFill,
    shape: Shape,
    elevation: DSElevation = DSTheme.elevation.none,
    press: DSPress? = null,
): Modifier {
    val onGlass = fill.pressOnGlass()
    val tint =
        when {
            onGlass != null -> DSTheme.colors.text
            fill.content.isSpecified -> fill.content
            else -> DSTheme.colors.overlay
        }
    val overlayOpacity = onGlass ?: DSTheme.state.overlayOpacity(elevation)
    val sinks = DSTheme.state.press == DSPressStyle.sink
    // A border in the fill's own colour shows only as a ring around the pressed tint. Borders take no space, so skip it.
    val bordered = fill.borderWidth > 0.dp && fill.border != fill.background
    return dsShadow(
        elevation = elevation,
        shape = shape,
        sunk = { if (sinks) press?.fraction ?: 0f else 0f },
    ).background(fill.overPage().background, shape)
        .drawWithCache {
            val outline = shape.createOutline(size, layoutDirection, this)
            onDrawBehind {
                val opacity = overlayOpacity * (press?.fraction ?: 0f)
                if (opacity > 0f) drawOutline(outline, tint, alpha = opacity)
            }
        }.then(if (bordered) Modifier.border(fill.borderWidth, fill.border, shape) else Modifier)
}

/** A filled shape; without a background, or as glass, it casts no shadow. Text and icons inside with the `default` tone draw in the fill's content colour. */
@Composable
internal fun DSContainer(
    fill: DSFill,
    shape: Shape,
    modifier: Modifier = Modifier,
    elevation: DSElevation = DSTheme.elevation.none,
    press: DSPress? = null,
    contentAlignment: Alignment = Alignment.TopStart,
    clipContent: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier =
            modifier
                .dsContainer(
                    fill,
                    shape,
                    fill.shadow(elevation),
                    press,
                ).then(if (clipContent) Modifier.clip(shape) else Modifier)
                .dsDisabled(fill.staysWhenDisabled && press?.enabled == false),
        contentAlignment = contentAlignment,
    ) {
        OnFill(fill, press) { CompositionLocalProvider(LocalDSToEdge provides 0.dp, LocalDSOverPage provides false) { content() } }
    }
}

/**
 * A [DSContainer] that can be pressed: touch size, press behaviour, focus ring and disabled look included. A [joined] one
 * touches its neighbours, so its focus ring lies inside its shape.
 */
@Composable
internal fun DSPressable(
    onClick: () -> Unit,
    fill: DSFill,
    shape: Shape,
    modifier: Modifier = Modifier,
    elevation: DSElevation = DSTheme.elevation.none,
    press: DSPress = rememberDSPress(),
    role: Role? = Role.Button,
    contentAlignment: Alignment = Alignment.Center,
    clipContent: Boolean = false,
    joined: Boolean = false,
    ringShape: Shape = shape,
    content: @Composable BoxScope.() -> Unit,
) {
    DSContainer(
        fill = fill,
        shape = shape,
        modifier = modifier.dsPressable(press, onClick, shape, fill.shadow(elevation), role, joined, fades = !fill.staysWhenDisabled),
        elevation = elevation,
        press = press,
        contentAlignment = contentAlignment,
        clipContent = clipContent,
    ) {
        // "In a button a title keeps the colour of what it stands on."
        val strong = LocalDSStrongTitles.current && role != Role.Button
        CompositionLocalProvider(LocalDSThing provides null, LocalDSStrongTitles provides strong) { content() }
        if (joined) Spacer(Modifier.matchParentSize().dsInsetFocusRing(press.focused, ringShape))
    }
}

/** A surface at one elevation [level], for the playground's foundations page. App code uses `DSSurface`. */
@Composable
fun DSElevationSample(
    level: String,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val style = DSTheme.component("surface")
    DSContainer(
        fill = dsFill("surface", stroke = style.stroke("stroke")),
        shape = style.shape("radius"),
        modifier = modifier,
        elevation = DSTheme.elevation[level] ?: DSTheme.elevation.none,
        content = content,
    )
}
