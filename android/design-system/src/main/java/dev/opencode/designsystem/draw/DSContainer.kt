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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.boundingRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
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
    /** False where the line is drawn by what takes the press. */
    lined: Boolean = true,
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
    // A border in the fill's own colour shows only as a ring around the pressed tint. Borders take no space, so skip it. An app that
    // draws its own press over all of the control has none of that ring, and its line makes the edge as firm as in the app.
    val hook = LocalDSPressHook.current
    val coversAll = hook?.indication != null || (press != null || hook?.covers == true) && pressLiesOver(onGlass != null)
    val shows = lined && (fill.border != fill.background || coversAll)
    val lineOver = press != null && hook?.lineOver == true
    val bordered = fill.borderWidth > 0.dp && shows && !lineOver
    return dsShadow(
        elevation = elevation,
        shape = shape,
        sunk = { if (sinks) press?.moved ?: 0f else 0f },
    ).background(fill.overPage().background, shape)
        .then(
            if (press == null) {
                Modifier
            } else {
                val hovered = fill.hoverOnGlass() ?: DSTheme.state.hoverOpacity()
                Modifier.dsPressTint(press, shape, tint, overlayOpacity, hovered, onGlass != null)
            },
        ).then(if (bordered) fill.line(shape) else Modifier)
}

private fun DSFill.line(shape: Shape): Modifier =
    if (dashed) Modifier.dashedBorder(borderWidth, border, shape) else Modifier.border(borderWidth, border, shape)

/** A dashed line just inside the edge of [shape]. */
private fun Modifier.dashedBorder(
    width: Dp,
    color: Color,
    shape: Shape,
): Modifier =
    drawWithCache {
        val line = width.toPx()
        val stroke = Stroke(line, pathEffect = dashes(line))
        val path = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache).inside(line / 2)) }
        onDrawWithContent {
            drawContent()
            drawPath(path, color, style = stroke)
        }
    }

/** This outline [by] pixels further in, with corners round the same points. */
private fun Outline.inside(by: Float): Outline =
    when (this) {
        is Outline.Rectangle -> Outline.Rectangle(rect.deflate(by))
        is Outline.Rounded -> {
            fun CornerRadius.less() = CornerRadius((x - by).coerceAtLeast(0f), (y - by).coerceAtLeast(0f))
            val from = roundRect
            Outline.Rounded(
                RoundRect(
                    rect = from.boundingRect.deflate(by),
                    topLeft = from.topLeftCornerRadius.less(),
                    topRight = from.topRightCornerRadius.less(),
                    bottomRight = from.bottomRightCornerRadius.less(),
                    bottomLeft = from.bottomLeftCornerRadius.less(),
                ),
            )
        }
        is Outline.Generic -> this
    }

/** The dashes of a border [line] pixels wide. */
internal fun dashes(line: Float): PathEffect = PathEffect.dashPathEffect(floatArrayOf(line * DASH, line * GAP))

// The dashes of a border, in line widths, as a Divider's.
private const val DASH = 4f
private const val GAP = 3f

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
    fades: Boolean = true,
    tints: Boolean = true,
    lined: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier =
            modifier
                .dsContainer(
                    fill,
                    shape,
                    fill.shadow(elevation),
                    press.takeIf { tints },
                    lined,
                ).then(if (clipContent) Modifier.clip(shape) else Modifier)
                .dsDisabled(fades && fill.staysWhenDisabled && press?.enabled == false),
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
    /** False where a disabled one has colours of its own and keeps its strength. */
    fades: Boolean = true,
    longPress: DSLongPress? = null,
    /** False where a press shows in another way than by the tint and the movement of `state.press`. */
    tints: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    val over = if (tints) DSOverTint(shape).offGlass(fill) else null
    // The line lies over the tint. One in the fill's own colour stays under it, and so does that of a control that takes no press now.
    val lineOver = over != null && press.enabled && pressLiesOver() && fill.lineLiesOver()
    DSContainer(
        fill = fill,
        shape = shape,
        modifier =
            modifier.dsPressable(
                press,
                onClick,
                shape,
                fill.shadow(elevation),
                role,
                joined,
                fades =
                    fades && !fill.staysWhenDisabled,
                moves = tints,
                longPress = longPress,
                ringShape = ringShape,
                line =
                    if ((lineOver || LocalDSPressHook.current?.lineOver == true) && fill.borderWidth > 0.dp) fill.line(shape) else Modifier,
                over = over,
            ),
        elevation = elevation,
        press = press,
        contentAlignment = contentAlignment,
        clipContent = clipContent,
        fades = fades,
        tints = tints,
        lined = !lineOver,
    ) {
        // "In a button a title keeps the colour of what it stands on."
        val strong = LocalDSStrongTitles.current && role != Role.Button
        CompositionLocalProvider(LocalDSThing provides null, LocalDSStrongTitles provides strong) { content() }
        if (joined && !ringLiesOverTouch(tints)) Spacer(Modifier.matchParentSize().dsInsetFocusRing(press.focused, ringShape))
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
