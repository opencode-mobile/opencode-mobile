package dev.opencode.mobile.theme

import android.content.Context
import android.content.res.Configuration
import androidx.compose.material3.LocalAbsoluteTonalElevation
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.surfaceColorAtElevation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.draw.LocalDSCutsAtHeight
import dev.opencode.designsystem.draw.LocalDSGlyphHook
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.spec.DSStyle
import dev.opencode.designsystem.theme.DSTextSize
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.DSThemeChoice
import dev.opencode.mobile.BuildConfig
import dev.opencode.mobile.domain.diagnostic.DiagnosticLog
import dev.opencode.mobile.domain.diagnostic.DiagnosticLogArea
import dev.opencode.mobile.domain.preferences.AppearancePreferences
import dev.opencode.mobile.ui.components.OpenCodeFloatingPillStyle
import dev.opencode.mobile.ui.icons.OpenCodeGlyphHook
import dev.opencode.mobile.ui.icons.registerOpenCodeGlyphs
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

/** The style of the design system library that draws this app. */
internal const val LIBRARY_STYLE_ID = "opencode"

private fun libraryStyle(context: Context): DSStyle = DSLibrary.loadStyle(context, LIBRARY_STYLE_ID)

/** The library's colour theme for the app's theme [id]: they go by the same names, and Porcelain from code is Porcelain. */
internal fun libraryThemeId(id: String): String = if (id == ThemeManager.FALLBACK_THEME_ID) ThemeManager.DEFAULT_PRESET_ID else id

/**
 * Every role of the style that this app mixes itself, by the token it is. The theme files spell out all other colours. The app rounds a
 * mix down and the style file rounds it, so these come from the app.
 */
internal val libraryMixedRoles =
    mapOf("glyphFaint" to "icon-weak-base", "surfacePressed" to "surface-raised-base-hover")

private fun libraryColors(dark: Boolean): Map<String, Color> = libraryMixedRoles.mapValues { openCodeColor(it.value, dark) }

/** What the app's pills that float over a page are filled with. Material tints a surface in the colour of its own. */
@Composable
private fun floatingSurface(): Color {
    val fill = OpenCodeFloatingPillStyle.fill()
    val scheme = MaterialTheme.colorScheme
    return if (fill == scheme.surface) scheme.surfaceColorAtElevation(FloatingTone) else fill
}

private val FloatingTone = 2.dp

/**
 * The library's theme for what the app shows. Only [OpenCodeTheme] calls it, and [OpenCodeRaisedSurface] inside it. Text is as large as the density here says, which carries
 * the phone's setting and the app's own size of an [OpenCodeTextRegion]. [raised] has what stands in for the theme's own.
 */
@Composable
internal fun OpenCodeLibraryTheme(
    darkTheme: Boolean,
    raised: Map<String, Color> = emptyMap(),
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val style = remember(context) { libraryStyle(context) }
    val mixed = libraryColors(darkTheme)
    val floating = floatingSurface()
    // Material's words on red are the app's, and no theme file has them.
    val onDanger = MaterialTheme.colorScheme.onError
    val colors =
        remember(mixed, floating, onDanger, raised) {
            mixed + ("surfaceFloating" to floating) + ("onDanger" to onDanger) + raised
        }
    DSTheme(style, libraryThemeId(ThemeManager.currentTheme.id), darkTheme, DSTextSize.System, colors) {
        CompositionLocalProvider(
            LocalDSGlyphHook provides OpenCodeGlyphHook,
            LocalDSCutsAtHeight provides true,
            content = content,
        )
    }
}

/** What floats in here lies on [fill] where that is not null, and not on the ground the theme has for it. */
@Composable
internal fun OpenCodeFloatingGround(
    fill: Color?,
    content: @Composable () -> Unit,
) {
    val colors = remember(fill) { if (fill == null) emptyMap() else mapOf("surfaceFloating" to fill) }
    OpenCodeLibraryTheme(LocalOpenCodeDarkTheme.current, colors, content)
}

/**
 * On a raised surface Material tints what has the page's own colour, and the library has to be told so. In some themes a card has that
 * colour as well.
 */
@Composable
internal fun OpenCodeRaisedSurface(content: @Composable () -> Unit) {
    val raised = LocalAbsoluteTonalElevation.current
    if (raised == 0.dp) {
        content()
    } else {
        val page = MaterialTheme.colorScheme.surface
        val tinted = MaterialTheme.colorScheme.surfaceColorAtElevation(raised)
        val card = openCodeColor("surface-raised-base")
        val colors =
            remember(page, tinted, card) {
                (listOf("surfaceQuiet") + if (card == page) listOf("surface", "surfaceRaised") else emptyList()).associateWith { tinted }
            }
        OpenCodeLibraryTheme(LocalOpenCodeDarkTheme.current, colors, content)
    }
}

/** What the app does once for the library, when it starts. */
internal object OpenCodeLibrary {
    private val reportedMissingHost = AtomicBoolean(false)

    fun prepare(context: Context) {
        registerOpenCodeGlyphs()
        // Read beside the rest of the start, since the first frame asks for it.
        thread(name = "design-system") { libraryStyle(context) }
        DSTheme.setFallback { withoutHost(context) }
    }

    /**
     * A component of the library outside every [OpenCodeTheme] is a mistake: a debug build stops there. A release draws it in the
     * selected theme and mode, and says once in the log that it had to.
     */
    private fun withoutHost(context: Context): DSThemeChoice {
        check(!BuildConfig.DEBUG) { "A component of the design system is outside OpenCodeTheme" }
        if (reportedMissingHost.compareAndSet(false, true)) {
            DiagnosticLog.error(DiagnosticLogArea.Ui, "library theme missing reason=no-host")
        }
        val systemDark = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        val dark = AppearancePreferences.mode.isDark(systemDark)
        return DSThemeChoice(
            style = libraryStyle(context),
            themeId = libraryThemeId(ThemeManager.currentTheme.id),
            dark = dark,
            colors = libraryColors(dark),
        )
    }
}
