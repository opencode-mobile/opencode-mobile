package dev.opencode.designsystem.draw

import android.app.UiModeManager
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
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
import dev.opencode.designsystem.theme.LocalDSStrongTitles
import kotlin.math.abs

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

    /** In a glass surface, on something with a colour of its own, such as a solid button. All is drawn as on the page there. */
    onOwnFill,
}

internal val LocalDSGlassPlace = staticCompositionLocalOf { DSGlassPlace.outside }

/** How strong a wash on glass is under what stands here already: none, [WASH] or [SELECTED]. It says nothing off glass. */
internal val LocalDSWashUnder = compositionLocalOf { 0f }

@Composable
internal fun washHere(): Float = if (LocalDSGlassPlace.current == DSGlassPlace.onGlass) LocalDSWashUnder.current else 0f

/**
 * How strong a wash has to be so that it and the one [under] it come to [wash] together: nothing when that is as strong. So the washes
 * under a word never add up to more than the strongest of them.
 */
internal fun washOver(
    wash: Float,
    under: Float,
): Float = if (under >= wash) 0f else 1 - (1 - wash) / (1 - under)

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
        DSFillMaterial.wash -> if (own.material == DSFillMaterial.wash) own.wash(DSTheme.colors, washHere()) else own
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

/** What stands on [fill]: its content colour, and whether that is on glass and on how much of a wash. A [press] is one while it shows. */
@Composable
internal fun OnFill(
    fill: DSFill,
    press: DSPress? = null,
    content: @Composable () -> Unit,
) {
    val place = LocalDSGlassPlace.current
    val inside = fill.placeInside(place, DSTheme.colors)
    val shows by remember(press) { derivedStateOf { press != null && press.fraction > 0f } }
    val rest = fill.washInside(place, washHere(), DSTheme.colors)
    val under =
        when {
            inside != DSGlassPlace.onGlass -> rest
            shows -> SELECTED
            press?.hovered == true -> hoverWash(rest)
            else -> rest
        }
    CompositionLocalProvider(
        LocalDSContentColor provides fill.content,
        LocalDSGlassPlace provides inside,
        LocalDSWashUnder provides under,
        LocalDSDestructive provides fill.destructive,
        LocalDSStrongTitles provides (LocalDSStrongTitles.current && fill.keepsStrongTitles(DSTheme.colors)),
        content = content,
    )
}

/** Whether titles on this fill are as strong as on the page: on nothing, and on the grounds a page or a card can have. */
internal fun DSFill.keepsStrongTitles(colors: DSColors): Boolean {
    if (material != DSFillMaterial.solid) return false
    val grounds =
        listOf(colors.bg, colors.bgSubtle, colors.bgDeep, colors.surface, colors.surfaceQuiet, colors.surfaceRaised, colors.surfaceSunken)
    return background.alpha == 0f || grounds.any { background == it || background == colors.ground(it) }
}

/** Where the content of this fill is, for a fill that is itself at [place]. */
internal fun DSFill.placeInside(
    place: DSGlassPlace,
    colors: DSColors,
): DSGlassPlace =
    when {
        material == DSFillMaterial.glass -> DSGlassPlace.onGlass
        place != DSGlassPlace.onGlass || background.alpha == 0f -> place
        material == DSFillMaterial.wash || colors.isWash(background) -> DSGlassPlace.onGlass
        else -> DSGlassPlace.onOwnFill
    }

/** How strong the wash is under the content of this fill, which is itself at [place] on a wash of [under]. */
internal fun DSFill.washInside(
    place: DSGlassPlace,
    under: Float,
    colors: DSColors,
): Float =
    when {
        placeInside(place, colors) != DSGlassPlace.onGlass || material == DSFillMaterial.glass -> 0f
        // A colour holds its alpha in steps, so what two come to is only near the strength that was meant.
        else ->
            (1 - (1 - under) * (1 - background.alpha)).let { all ->
                listOf(0f, WASH, hoverWash(WASH), SELECTED).minBy { abs(it - all) }
            }
    }

/** How strongly a press covers this fill on glass, whatever the style's overlay is, or null where the press is the style's own. */
@Composable
internal fun DSFill.pressOnGlass(): Float? {
    val place = LocalDSGlassPlace.current
    val colors = DSTheme.colors
    if (placeInside(place, colors) != DSGlassPlace.onGlass) return null
    return washOver(SELECTED, washInside(place, washHere(), colors))
}

/** How strongly a resting mouse covers this fill on glass: half of the way from the wash that is here to that of a press. */
@Composable
internal fun DSFill.hoverOnGlass(): Float? {
    val place = LocalDSGlassPlace.current
    val colors = DSTheme.colors
    if (placeInside(place, colors) != DSGlassPlace.onGlass) return null
    val under = washInside(place, washHere(), colors)
    return washOver(hoverWash(under), under)
}

/** All the wash there is under a resting mouse, where there is [under] without it. */
internal fun hoverWash(under: Float): Float = (under + SELECTED) / 2

/** The same as [pressOnWords] for a mouse that rests on them. */
@Composable
internal fun hoverOnWords(own: Float): Float =
    if (LocalDSGlassPlace.current == DSGlassPlace.onGlass) washHere().let { washOver(hoverWash(it), it) } else own

/** How strongly a press covers words that stand here without a fill, [own] off glass. */
@Composable
internal fun pressOnWords(own: Float): Float =
    if (LocalDSGlassPlace.current == DSGlassPlace.onGlass) washOver(SELECTED, washHere()) else own

private fun DSColors.washed(strength: Float): Color = text.copy(alpha = strength)

private fun DSColors.isWash(color: Color): Boolean = color.copy(alpha = 1f) == text && color.alpha < SELECTED + A_STEP

/**
 * This fill for a ground, which other components and words of any role stand on: a see-through colour is laid over the page's own, so
 * that it is the same wherever the ground stands. A control's own fill stays see-through.
 */
@Composable
internal fun DSFill.asGround(): DSFill =
    if (material == DSFillMaterial.solid) copy(background = DSTheme.colors.ground(background)) else this

/** [color] as a ground draws it. */
internal fun DSColors.ground(color: Color): Color = if (color.alpha == 0f) color else color.compositeOver(bg)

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

/** This fill as it is drawn on glass, on a wash of [under]. */
internal fun DSFill.wash(
    colors: DSColors,
    under: Float,
): DSFill =
    copy(
        background = colors.washed(washOver(WASH, under)),
        border = Color.Transparent,
        borderWidth = 0.dp,
        material = DSFillMaterial.wash,
    )

/** This fill for what is selected, which shows more on glass. It lies on what is here, or on [ground] when that is between them. */
@Composable
internal fun DSFill.selected(ground: DSFill? = null): DSFill {
    if (material != DSFillMaterial.wash) return this
    val here = washHere()
    val under = ground?.washInside(LocalDSGlassPlace.current, here, DSTheme.colors) ?: here
    return copy(background = DSTheme.colors.washed(washOver(SELECTED, under)))
}

/**
 * True where glass takes the colour from what is selected. A style that only changes ink or weight for it then needs another cue:
 * [selectedOnGlass] behind the item, and its glyph solid.
 */
@Composable
internal fun losesItsInk(): Boolean = LocalDSGlassPlace.current == DSGlassPlace.onGlass

/** The wash behind what is selected on glass. */
@Composable
internal fun selectedOnGlass(): DSFill = dsFill("sunken").selected()

/** [color], one of the surface colours, or what takes its place on glass. For what is drawn without a [DSFill]. */
@Composable
internal fun onGlass(
    color: Color,
    selected: Boolean = false,
): Color {
    if (LocalDSGlassPlace.current != DSGlassPlace.onGlass) return color
    return DSTheme.colors.washed(washOver(if (selected) SELECTED else WASH, washHere()))
}

/** The ground of a field with the fill [color]: that, laid over the page's own colour inside glass, so that none shows through. */
@Composable
internal fun onOwnGround(color: Color): Color =
    if (LocalDSGlassPlace.current == DSGlassPlace.outside && !LocalDSOverPage.current) color else color.compositeOver(DSTheme.colors.bg)

/** [color] of a part of a ground that is drawn without a [DSFill], such as a stripe. */
@Composable
internal fun groundOrWash(color: Color): Color =
    if (LocalDSGlassPlace.current == DSGlassPlace.onGlass) onGlass(color) else DSTheme.colors.ground(color)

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
internal const val WASH = 0.06f

/** What is selected, and what is pressed. */
internal const val SELECTED = 0.12f

/** More than what a colour's alpha is rounded by. */
private const val A_STEP = 0.004f
private const val MEDIUM_CONTRAST = 0.5f
