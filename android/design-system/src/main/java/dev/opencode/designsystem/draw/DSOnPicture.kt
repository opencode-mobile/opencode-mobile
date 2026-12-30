package dev.opencode.designsystem.draw

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.unit.Dp
import dev.opencode.designsystem.spec.DSButtonLook
import dev.opencode.designsystem.spec.DSColors
import dev.opencode.designsystem.spec.DSIconButtonLook
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.dsShape

// What stands on a picture: "Words on a picture" and the Picture Overlay's reading in the spec's README.

/** True for what stands on a picture, where nothing may show it through. */
internal val LocalDSOnPicture = staticCompositionLocalOf { false }

/** Told by an Image which corners it has, for what stands on it. */
internal val LocalDSPictureShape = staticCompositionLocalOf<((Shape) -> Unit)?> { null }

/** The content of a picture in the [dark] colours or the page's own, never as on glass. */
@Composable
internal fun OnPicture(
    dark: Boolean,
    content: @Composable () -> Unit,
) = DSTheme(DSTheme.style, DSTheme.colorTheme.id, dark) {
    CompositionLocalProvider(
        LocalDSOnPicture provides true,
        LocalDSGlassPlace provides DSGlassPlace.outside,
        LocalDSOnSolid provides null,
        content = content,
    )
}

/** This fill of a button, which on a picture is opaque: laid over the page's colour, and `surface` where it has none. */
@Composable
internal fun DSFill.onPicture(stroke: Dp): DSFill = if (LocalDSOnPicture.current) onPicture(DSTheme.colors, stroke) else this

internal fun DSFill.onPicture(
    colors: DSColors,
    stroke: Dp,
): DSFill =
    if (background.alpha == 0f) {
        copy(background = colors.ground(colors.surface), border = colors.border, borderWidth = stroke, underline = false)
    } else {
        copy(background = background.compositeOver(colors.bg))
    }

/** This fill of a Tag or an Avatar, which on a picture has the page's colour under it. */
@Composable
internal fun DSFill.overPicture(): DSFill =
    if (LocalDSOnPicture.current) copy(background = background.compositeOver(DSTheme.colors.bg)) else this

/** The look of a button that was given none. */
@Composable
internal fun DSButtonLook?.here(): DSButtonLook? = this ?: DSButtonLook.onPicture.takeIf { LocalDSOnPicture.current }

@Composable
internal fun DSIconButtonLook?.here(): DSIconButtonLook? = this ?: DSIconButtonLook.onPicture.takeIf { LocalDSOnPicture.current }

/** What words on a picture stand on, at its full strength. */
internal val DSColors.shade: Color get() = bg.shade()

/** This ground as the shade under words on a picture. */
internal fun Color.shade(): Color = copy(alpha = SHADE)

/** The shade from an edge of the picture, the lower one or the one [atTop], which runs out over its last [fade] or [throughout]. */
internal fun Modifier.pictureShade(
    color: Color,
    fade: Dp,
    atTop: Boolean,
    throughout: Boolean = false,
): Modifier =
    drawBehind {
        val whole = if (throughout) 0f else (1f - fade.toPx() / size.height.coerceAtLeast(1f)).coerceIn(0f, 1f)
        val stops = arrayOf(0f to color, whole to color, 1f to color.copy(alpha = 0f))
        when {
            whole == 1f -> drawRect(color)
            atTop -> drawRect(Brush.verticalGradient(*stops))
            else -> drawRect(Brush.verticalGradient(*stops, startY = size.height, endY = 0f))
        }
    }

/** A Page Indicator that stands on a picture without words round it. */
@Composable
internal fun PicturePill(content: @Composable () -> Unit) {
    val colors = DSTheme.colors
    DSContainer(DSFill(colors.shade, colors.text), dsShape(DSTheme.shape.full)) {
        Box(Modifier.padding(horizontal = DSTheme.space.sm, vertical = DSTheme.space.xs)) { content() }
    }
}

private const val SHADE = 0.8f
