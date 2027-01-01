package dev.opencode.designsystem.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalAccessorScope
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalWithComputedDefaultOf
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
import java.util.concurrent.ConcurrentHashMap

@Immutable
private class DSThemeValues(
    val style: DSStyle,
    val colorTheme: DSColorTheme,
    val dark: Boolean,
    own: Map<String, Color>,
) {
    val colors = colorTheme.colors(dark).with(own)

    // One for each component and look, for as long as the theme is there: a list makes its rows while it scrolls, and each asks several times.
    private val components = ConcurrentHashMap<Pair<String, DSLook?>, DSComponentStyle>()

    fun component(
        id: String,
        look: DSLook?,
    ): DSComponentStyle =
        components.getOrPut(id to look) { DSComponentStyle(id, style, colors, style.refusesGlass(id, colorTheme.id, dark), look) }
}

// Static: a change of style, theme or mode redraws everything below, which is what it should do.
private val LocalDSTheme =
    staticCompositionLocalOf<DSThemeValues?> { null }

/** The theme here, or outside every [DSTheme] the one that the app named for that. */
private val CompositionLocalAccessorScope.themeHere: DSThemeValues
    get() = LocalDSTheme.currentValue ?: DSFallback.values() ?: error(NO_THEME)

private const val NO_THEME = "No DSTheme. Wrap the content in DSTheme(style) { }"

/** What [DSTheme.setFallback] named, made once for each theme and mode it can be. */
private object DSFallback {
    @Volatile
    var choice: (() -> DSThemeChoice)? = null
    private val made = ConcurrentHashMap<DSThemeChoice, DSThemeValues>()

    fun values(): DSThemeValues? =
        choice?.invoke()?.let { made.getOrPut(it) { DSThemeValues(it.style, it.style.theme(it.themeId), it.dark, it.colors) } }
}

/** A style with its colour theme and mode, and the [colors] of the app's own as in [DSTheme]. */
@Immutable
data class DSThemeChoice(
    val style: DSStyle,
    val themeId: String?,
    val dark: Boolean,
    val colors: Map<String, Color> = emptyMap(),
)

/** The content colour of the nearest filled container, which `default` tones draw in. */
internal val LocalDSContentColor = compositionLocalWithComputedDefaultOf<Color> { themeHere.colors.text }

/** Whether titles draw in `textStrong` here. Not on a fill, on glass or in a button, where they have the colour of what they stand on. */
internal val LocalDSStrongTitles = staticCompositionLocalOf { true }

/**
 * Draws [content] in one style, colour theme and mode. Nest it to show another style inside. [textSize] is how large all text in it is;
 * null is as around it, which is [DSTextSize.System] in the outermost. [colors] are roles, by their names in the style file, that the app
 * works out itself; they come before the style's. Hand over the same map while nothing in it changes.
 */
@Composable
fun DSTheme(
    style: DSStyle,
    themeId: String? = null,
    dark: Boolean = isSystemInDarkTheme(),
    textSize: DSTextSize? = null,
    colors: Map<String, Color> = emptyMap(),
    content: @Composable () -> Unit,
) {
    val values = remember(style, themeId, dark, colors) { DSThemeValues(style, style.theme(themeId), dark, colors) }
    CompositionLocalProvider(
        LocalDSTheme provides values,
        LocalDSContentColor provides values.colors.text,
        LocalDSStrongTitles provides true,
    ) { ProvideTextSize(textSize, content) }
}

/** Reads the current style. Values are the tokens of `styles/<id>.json`, by the same names. */
object DSTheme {
    /**
     * The theme of a component outside every host. Without it such a component throws. [theme] is asked while drawing, so it may read
     * the state that holds the app's choice, and it is the place to report that a host is missing.
     */
    fun setFallback(theme: (() -> DSThemeChoice)?) {
        DSFallback.choice = theme
    }

    private val values: DSThemeValues
        @Composable @ReadOnlyComposable
        get() = LocalDSTheme.current ?: DSFallback.values() ?: error(NO_THEME)

    val style: DSStyle
        @Composable @ReadOnlyComposable
        get() = values.style

    val colorTheme: DSColorTheme
        @Composable @ReadOnlyComposable
        get() = values.colorTheme

    val isDark: Boolean
        @Composable @ReadOnlyComposable
        get() = values.dark

    val colors: DSColors
        @Composable @ReadOnlyComposable
        get() = values.colors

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
    ): DSComponentStyle = values.component(id, look)
}
