package dev.opencode.designsystem.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import dev.opencode.designsystem.spec.DSColorTheme
import dev.opencode.designsystem.spec.DSColors
import dev.opencode.designsystem.spec.DSElevations
import dev.opencode.designsystem.spec.DSLook
import dev.opencode.designsystem.spec.DSMotion
import dev.opencode.designsystem.spec.DSShapes
import dev.opencode.designsystem.spec.DSSizes
import dev.opencode.designsystem.spec.DSSpacing
import dev.opencode.designsystem.spec.DSStateStyle
import dev.opencode.designsystem.spec.DSStrokes
import dev.opencode.designsystem.spec.DSStyle
import dev.opencode.designsystem.spec.DSTypography

@Immutable
private class DSThemeValues(
    val style: DSStyle,
    val colorTheme: DSColorTheme,
    val dark: Boolean,
) {
    val colors = colorTheme.colors(dark)
}

// Static: a change of style, theme or mode redraws everything below, which is what it should do.
private val LocalDSTheme =
    staticCompositionLocalOf<DSThemeValues> { error("No DSTheme. Wrap the content in DSTheme(style) { }") }

/** The content colour of the nearest filled container, which `default` tones draw in. */
internal val LocalDSContentColor = staticCompositionLocalOf<Color> { error("No DSTheme") }

/** Whether titles draw in `textStrong` here. Not on a fill, on glass or in a button, where they have the colour of what they stand on. */
internal val LocalDSStrongTitles = staticCompositionLocalOf { true }

/** Draws [content] in one style, colour theme and mode. Nest it to show another style inside. */
@Composable
fun DSTheme(
    style: DSStyle,
    themeId: String? = null,
    dark: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val values = remember(style, themeId, dark) { DSThemeValues(style, style.theme(themeId), dark) }
    CompositionLocalProvider(
        LocalDSTheme provides values,
        LocalDSContentColor provides values.colors.text,
        LocalDSStrongTitles provides true,
        content = content,
    )
}

/** Reads the current style. Values are the tokens of `styles/<id>.json`, by the same names. */
object DSTheme {
    val style: DSStyle
        @Composable @ReadOnlyComposable
        get() = LocalDSTheme.current.style

    val colorTheme: DSColorTheme
        @Composable @ReadOnlyComposable
        get() = LocalDSTheme.current.colorTheme

    val isDark: Boolean
        @Composable @ReadOnlyComposable
        get() = LocalDSTheme.current.dark

    val colors: DSColors
        @Composable @ReadOnlyComposable
        get() = LocalDSTheme.current.colors

    val type: DSTypography
        @Composable @ReadOnlyComposable
        get() = style.type

    val shape: DSShapes
        @Composable @ReadOnlyComposable
        get() = style.shape

    val space: DSSpacing
        @Composable @ReadOnlyComposable
        get() = style.space

    val size: DSSizes
        @Composable @ReadOnlyComposable
        get() = style.size

    val stroke: DSStrokes
        @Composable @ReadOnlyComposable
        get() = style.stroke

    val elevation: DSElevations
        @Composable @ReadOnlyComposable
        get() = style.elevation

    val motion: DSMotion
        @Composable @ReadOnlyComposable
        get() = style.motion

    val state: DSStateStyle
        @Composable @ReadOnlyComposable
        get() = style.state

    val iconStrokeWidth: Float
        @Composable @ReadOnlyComposable
        get() = style.iconStrokeWidth

    /** The settings of the catalogue component [id], resolved for the current style and the [look] an instance asks for. */
    @Composable
    fun component(
        id: String,
        look: DSLook? = null,
    ): DSComponentStyle {
        val values = LocalDSTheme.current
        return remember(values, id, look) {
            DSComponentStyle(id, values.style, values.colors, values.style.refusesGlass(id, values.colorTheme.id, values.dark), look)
        }
    }
}
