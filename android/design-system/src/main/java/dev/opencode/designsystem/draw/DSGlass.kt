package dev.opencode.designsystem.draw

import android.app.UiModeManager
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.spec.DSColors
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme

/** What a [DSFill] is made of. Only a `solid` one can cast a shadow: one would show through the others. */
internal enum class DSFillMaterial {
    solid,

    /** Lets a little of the page through. What stands inside is drawn on it as a [wash]. */
    glass,
    wash,
}

/** True inside a glass surface, until something opens over it. */
internal val LocalDSInGlass = staticCompositionLocalOf { false }

/** Whether the person asks for more contrast, in place of what the system says. For tests. */
internal val LocalDSMoreContrast = staticCompositionLocalOf<Boolean?> { null }

/**
 * Whether a surface is drawn as glass: "When it is drawn" in the spec's README. The setting [key] asks for it, the settings it needs
 * have the right values, it is not [inGlass] already and the person has not asked for [moreContrast]. Every version of Android can
 * draw it.
 */
internal fun DSComponentStyle.isGlass(
    key: String,
    inGlass: Boolean,
    moreContrast: Boolean,
): Boolean = asksForGlass(key) && !inGlass && !moreContrast

/** What a surface with the setting [key] is filled with: glass, a wash inside another glass surface, or [own], its fill without glass. */
@Composable
internal fun DSComponentStyle.materialFill(
    key: String,
    own: DSFill,
): DSFill {
    if (!asksForGlass(key)) return own
    val inGlass = LocalDSInGlass.current
    val colors = DSTheme.colors
    return when {
        isGlass(key, inGlass, asksForContrast()) -> own.glass(colors, DSTheme.stroke.hairline)
        inGlass -> own.wash(colors)
        else -> own
    }
}

/** Whether a surface with the setting [key] is glass here, for what stands on it without being a part of it. */
@Composable
internal fun DSComponentStyle.isGlassHere(key: String): Boolean =
    asksForGlass(key) && isGlass(key, LocalDSInGlass.current, asksForContrast())

/** This fill as glass: see-through, with a faint [rim] inside its shape in place of its own line. */
internal fun DSFill.glass(
    colors: DSColors,
    rim: Dp,
): DSFill =
    copy(
        background = background.compositeOver(colors.bg).copy(alpha = GLASS),
        border = colors.text.copy(alpha = RIM),
        borderWidth = rim,
        material = DSFillMaterial.glass,
    )

/** This fill as it is drawn on glass. */
internal fun DSFill.wash(colors: DSColors): DSFill =
    copy(
        background = colors.text.copy(alpha = WASH),
        border = Color.Transparent,
        borderWidth = 0.dp,
        material = DSFillMaterial.wash,
    )

/** This fill for what is selected, which shows more on glass. */
@Composable
internal fun DSFill.selected(): DSFill =
    if (material == DSFillMaterial.wash) copy(background = DSTheme.colors.text.copy(alpha = SELECTED)) else this

/** [color], one of the surface colours, or what takes its place inside glass. For what is drawn without a [DSFill]. */
@Composable
internal fun onGlass(
    color: Color,
    selected: Boolean = false,
): Color = if (LocalDSInGlass.current) DSTheme.colors.text.copy(alpha = if (selected) SELECTED else WASH) else color

@Composable
private fun asksForContrast(): Boolean =
    LocalDSMoreContrast.current ?: (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && isMoreContrast(systemContrast()))

/** Whether the system's [contrast], from -1 to 1, is the medium step or more. */
internal fun isMoreContrast(contrast: Float): Boolean = contrast >= MEDIUM_CONTRAST

@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
@Composable
private fun systemContrast(): Float {
    val context = LocalContext.current
    val modes = remember(context) { context.getSystemService(UiModeManager::class.java) } ?: return 0f
    var contrast by remember(modes) { mutableFloatStateOf(modes.contrast) }
    DisposableEffect(modes) {
        val listener = UiModeManager.ContrastChangeListener { contrast = it }
        modes.addContrastChangeListener(context.mainExecutor, listener)
        onDispose { modes.removeContrastChangeListener(listener) }
    }
    return contrast
}

private const val GLASS = 0.92f
private const val RIM = 0.1f
private const val WASH = 0.06f
private const val SELECTED = 0.12f
private const val MEDIUM_CONTRAST = 0.5f
