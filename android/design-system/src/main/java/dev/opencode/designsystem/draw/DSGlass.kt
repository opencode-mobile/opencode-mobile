package dev.opencode.designsystem.draw

import android.app.UiModeManager
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import dev.opencode.designsystem.theme.LocalDSContentColor

/** What a [DSFill] is made of. Only a `solid` one can cast a shadow: one would show through the others. */
internal enum class DSFillMaterial {
    solid,

    /** Lets a little of the page through. What stands inside is drawn on it as a [wash]. */
    glass,
    wash,
}

/** Where something is drawn, as far as glass goes. */
internal enum class DSGlassPlace {
    /** Not in a glass surface. What is presented over the page by itself starts here again. */
    outside,

    /** On the glass itself or on a wash. Words and glyphs are drawn as [roleOnGlass] says. */
    onGlass,

    /** In a glass surface, on something with a colour of its own, such as a solid button. */
    onOwnFill,
}

internal val LocalDSGlassPlace = staticCompositionLocalOf { DSGlassPlace.outside }

/** Whether the person asks for more contrast, in place of what the system says. For tests. */
internal val LocalDSMoreContrast = staticCompositionLocalOf<Boolean?> { null }

/**
 * What a surface with the setting [key] is made of: "When it is drawn" in the spec's README, step by step. [inPage] is a Toolbar with
 * the placement `inline`. Every version of Android can draw glass.
 */
internal fun DSComponentStyle.material(
    key: String,
    place: DSGlassPlace,
    moreContrast: Boolean,
    inPage: Boolean = false,
): DSFillMaterial =
    when {
        place != DSGlassPlace.outside -> DSFillMaterial.wash
        !asksForGlass(key, inPage) -> DSFillMaterial.solid
        refusesGlass || moreContrast -> DSFillMaterial.solid
        else -> DSFillMaterial.glass
    }

/** What a surface with the setting [key] is filled with: [own], its fill without glass, or what takes its place. */
@Composable
internal fun DSComponentStyle.materialFill(
    key: String,
    own: DSFill,
    inPage: Boolean = false,
): DSFill =
    when (materialHere(key, inPage)) {
        DSFillMaterial.solid -> own
        DSFillMaterial.glass -> own.glass(DSTheme.colors, DSTheme.stroke.hairline)
        // One with a colour of its own keeps it.
        DSFillMaterial.wash -> if (own.material == DSFillMaterial.wash) own.wash(DSTheme.colors) else own
    }

/** Whether a surface with the setting [key] is glass here, for what stands on it without being a part of it. */
@Composable
internal fun DSComponentStyle.isGlassHere(key: String): Boolean = materialHere(key) == DSFillMaterial.glass

@Composable
private fun DSComponentStyle.materialHere(
    key: String,
    inPage: Boolean = false,
): DSFillMaterial {
    val place = LocalDSGlassPlace.current
    // Only what may be glass has to know what the system says.
    val contrast = place == DSGlassPlace.outside && asksForGlass(key, inPage) && asksForContrast()
    return material(key, place, contrast, inPage)
}

/** The two kinds of mark that stand on a surface. */
internal enum class DSMark { word, glyph }

/**
 * The colour role that a mark with the [role] is drawn in on glass: `text`, so that it can be read over anything. The glyph of a
 * [destructive] item keeps its red, since the word beside it says the same.
 */
internal fun roleOnGlass(
    role: String,
    mark: DSMark,
    destructive: Boolean = false,
): String = if (mark == DSMark.glyph && destructive) role else "text"

/** True beside a word that says something is taken away, as in a destructive item of a Menu. */
internal val LocalDSDestructive = staticCompositionLocalOf { false }

/** [color], or what a [mark] that has it is drawn in on glass. */
@Composable
internal fun inkOnGlass(
    color: Color,
    mark: DSMark,
): Color {
    if (LocalDSGlassPlace.current != DSGlassPlace.onGlass) return color
    val colors = DSTheme.colors
    return colors[roleOnGlass("dangerText", mark, LocalDSDestructive.current)] ?: colors.text
}

/** What stands in a field, which keeps its own solid ground and so is not on glass. */
@Composable
internal fun InField(content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalDSGlassPlace provides DSGlassPlace.outside, content = content)

/** What stands on [fill]: its content colour, and whether that is on glass. */
@Composable
internal fun OnFill(
    fill: DSFill,
    content: @Composable () -> Unit,
) {
    val place = LocalDSGlassPlace.current
    CompositionLocalProvider(
        LocalDSContentColor provides fill.content,
        LocalDSGlassPlace provides fill.placeInside(place, DSTheme.colors),
        LocalDSDestructive provides fill.destructive,
        content = content,
    )
}

/** Where the content of this fill is, for a fill that is itself at [place]. */
internal fun DSFill.placeInside(
    place: DSGlassPlace,
    colors: DSColors,
): DSGlassPlace =
    when {
        material == DSFillMaterial.glass -> DSGlassPlace.onGlass
        place == DSGlassPlace.outside || background.alpha == 0f -> place
        material == DSFillMaterial.wash || background in listOf(WASH, SELECTED).map(colors::washed) -> DSGlassPlace.onGlass
        else -> DSGlassPlace.onOwnFill
    }

private fun DSColors.washed(strength: Float): Color = text.copy(alpha = strength)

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
        background = colors.washed(WASH),
        border = Color.Transparent,
        borderWidth = 0.dp,
        material = DSFillMaterial.wash,
    )

/** This fill for what is selected, which shows more on glass. */
@Composable
internal fun DSFill.selected(): DSFill = if (material == DSFillMaterial.wash) copy(background = DSTheme.colors.washed(SELECTED)) else this

/** [color], one of the surface colours, or what takes its place inside glass. For what is drawn without a [DSFill]. */
@Composable
internal fun onGlass(
    color: Color,
    selected: Boolean = false,
): Color = if (LocalDSGlassPlace.current == DSGlassPlace.outside) color else DSTheme.colors.washed(if (selected) SELECTED else WASH)

/** The ground of a field with the fill [color]: that, laid over the page's own colour inside glass, so that none shows through. */
@Composable
internal fun onOwnGround(color: Color): Color =
    if (LocalDSGlassPlace.current == DSGlassPlace.outside) color else color.compositeOver(DSTheme.colors.bg)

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
