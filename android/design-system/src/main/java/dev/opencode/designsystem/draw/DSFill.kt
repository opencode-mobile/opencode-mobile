package dev.opencode.designsystem.draw

import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import dev.opencode.designsystem.BuildConfig
import dev.opencode.designsystem.spec.DSColors
import dev.opencode.designsystem.spec.DSElevation
import dev.opencode.designsystem.spec.DSSolidBorder
import dev.opencode.designsystem.spec.DSStrokes
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme

/** What a filled part is about; picks the colour family a fill word uses. */
internal enum class DSTone {
    neutral,
    primary,
    accent,

    /** What is chosen, where it is `solid`. Its other fills and its ink are the accent's. */
    selection,
    success,
    warning,
    danger,
    info,
    ;

    companion object {
        /** The tone an option such as the button's `primaryColor` names. */
        fun of(name: String): DSTone = entries.firstOrNull { it.name == name } ?: neutral
    }
}

/** A tone's colours: [solid] with [onSolid] on it, [soft] with [onSoft] on it, [ink] for words and glyphs, and [line] for what is painted. */
@Immutable
internal class DSToneColors(
    val solid: Color,
    val onSolid: Color,
    val soft: Color,
    val onSoft: Color,
    val ink: Color,
    val line: Color = ink,
)

internal fun DSColors.tone(tone: DSTone): DSToneColors =
    when (tone) {
        DSTone.neutral -> DSToneColors(primary, onPrimary, surfaceSunken, text, text)
        DSTone.primary -> DSToneColors(primary, onPrimary, surfaceSunken, text, primary)
        DSTone.accent -> DSToneColors(accent, onAccent, accentSoft, onAccentSoft, accentText)
        DSTone.selection -> DSToneColors(selection, onSelection, accentSoft, onAccentSoft, accentText)
        DSTone.success -> DSToneColors(success, onSuccess, successSoft, success, success)
        DSTone.warning -> DSToneColors(warning, onWarning, warningSoft, warning, warning)
        DSTone.danger -> DSToneColors(danger, onDanger, dangerSoft, dangerText, dangerText, danger)
        DSTone.info -> DSToneColors(info, onInfo, infoSoft, info, info)
    }

/** The content colour of a solid message. A link and a focus ring inside draw in it, since their own colour can match the fill. */
internal val LocalDSOnSolid = staticCompositionLocalOf<Color?> { null }

/** How to draw a fill: resolved by [dsFill], drawn by `DSContainer`. */
@Immutable
internal data class DSFill(
    val background: Color,
    val content: Color,
    val border: Color = Color.Transparent,
    val borderWidth: Dp = 0.dp,
    val underline: Boolean = false,
    val material: DSFillMaterial = DSFillMaterial.solid,
    /** It holds a word that says something is taken away, so the glyph beside it stays red: see [roleOnGlass]. */
    val destructive: Boolean = false,
    /** Its border is a dashed line. */
    val dashed: Boolean = false,
) {
    /** Faded glass would show the page behind it sharply, so there only what stands on it fades. */
    val staysWhenDisabled: Boolean get() = material == DSFillMaterial.glass

    /** Only a filled control casts a shadow: [elevation], or none when there is no background or it is not solid. */
    @Composable
    fun shadow(elevation: DSElevation): DSElevation =
        if (background.alpha == 0f || material != DSFillMaterial.solid) DSTheme.elevation.none else elevation
}

/**
 * The spec's fill words (`solid`, `tonal`, `soft`, `muted`, `link`, `outline`, `surface`, `quiet`, `subtle`, `bg`, `raised`, `ghost`, `underline`, `sunken`, `neutral`,
 * `inverse`) for [tone].
 * [stroke] is the component's `stroke` setting. On glass the surface colours are a wash.
 */
@Composable
internal fun dsFill(
    word: String,
    tone: DSTone = DSTone.neutral,
    stroke: Dp = 0.dp,
): DSFill {
    val colors = DSTheme.colors
    val fill = colors.fill(word, tone, stroke, DSTheme.stroke, DSTheme.state.solidBorder)
    return if (LocalDSGlassPlace.current == DSGlassPlace.onGlass && isSurface(word, tone)) fill.wash(colors, washHere()) else fill
}

/** The fill [word] of a component that takes `tint`: the tone's own colour, see-through, or a raised ground in the neutral tone. */
@Composable
internal fun DSComponentStyle.toneFill(
    word: String,
    tone: DSTone,
    stroke: Dp,
): DSFill =
    when {
        word != "tint" -> dsFill(word, tone, stroke)
        tone == DSTone.neutral -> dsFill("raised", tone, stroke)
        else -> DSTheme.colors.tint(tone, tint(tone.name), stroke)
    }

internal fun DSColors.tint(
    tone: DSTone,
    strength: Float,
    stroke: Dp,
): DSFill = tone(tone).let { DSFill(it.solid.copy(alpha = strength), it.onSoft, border, stroke) }

/** This fill for a danger glyph that stands alone. It is not [DSFill.destructive]: no word beside it says the same, so on glass it is `text`. */
@Composable
internal fun DSFill.forDanger(): DSFill = copy(content = DSTheme.colors.dangerText)

/** Whether [word] is one of the surface colours, not a colour of its own. */
private fun isSurface(
    word: String,
    tone: DSTone,
): Boolean =
    when (word) {
        "surface", "quiet", "raised", "sunken", "neutral", "subtle", "bg" -> true
        "tonal" -> tone == DSTone.neutral || tone == DSTone.primary
        else -> false
    }

internal fun DSColors.fill(
    word: String,
    tone: DSTone,
    stroke: Dp,
    strokes: DSStrokes,
    solidBorder: DSSolidBorder,
): DSFill {
    val colors = tone(tone)
    return when (word) {
        "solid" -> {
            val edge = if (solidBorder == DSSolidBorder.fill) colors.solid else borderStrong
            DSFill(colors.solid, colors.onSolid, edge, stroke)
        }
        "tonal" -> DSFill(colors.soft, colors.onSoft, border, stroke)
        "soft" -> DSFill(accentSoft, onAccentSoft, border, stroke)
        "muted" -> DSFill(borderStrong, text, border, stroke)
        "link" -> DSFill(link, bg, border, stroke)
        "neutral" -> DSFill(surfaceSunken, colors.ink, border, stroke)
        "outline" ->
            DSFill(
                background = Color.Transparent,
                content = colors.ink,
                border = if (tone == DSTone.neutral) borderStrong else colors.line,
                borderWidth = max(stroke, strokes.thin),
            )
        "surface" -> DSFill(surface, text, border, stroke)
        "quiet" -> DSFill(surfaceQuiet, text, border, stroke)
        "subtle" -> DSFill(bgSubtle, text, border, stroke)
        "raised" -> DSFill(surfaceRaised, text, border, stroke)
        "ghost" -> DSFill(Color.Transparent, colors.ink)
        "underline" -> DSFill(Color.Transparent, text, underline = true)
        "sunken" -> DSFill(surfaceSunken, text, border, stroke)
        "bg" -> DSFill(bg, text, border, stroke)
        "inverse" -> DSFill(surfaceInverse, textInverse, border, stroke)
        "primary" -> fill("solid", DSTone.primary, stroke, strokes, solidBorder)
        else -> {
            if (BuildConfig.DEBUG) error("Design system: unknown fill \"$word\"")
            Log.e("DesignSystem", "unknown fill \"$word\"")
            DSFill(surface, text, border, stroke)
        }
    }
}
