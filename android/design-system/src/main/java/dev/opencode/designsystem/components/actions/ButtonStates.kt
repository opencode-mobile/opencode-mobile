package dev.opencode.designsystem.components.actions

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp as between
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.DSPress
import dev.opencode.designsystem.draw.rememberDSPress
import dev.opencode.designsystem.spec.DSColors
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme

// How a Button, an Icon Button and a Split Button look while they are disabled or pressed. The settings are Button's: the others follow it.

/** What a button is filled with, as far as its disabled look goes by it. */
internal enum class ButtonKind {
    /** With a ground of its own. */
    filled,

    /** `emphasis: accent`. */
    accent,

    /** `secondaryFill: wash`. */
    wash,

    /** Neither fill nor line. */
    bare,
}

/** Whether a disabled button keeps its strength and has colours of its own. */
@Composable
internal fun keepsStrengthDisabled(): Boolean = DSTheme.component("button").option("disabledLook") == "plain"

/** How a button looks now, with what its state changes. */
internal class ButtonFace(
    val fill: DSFill,
    /** False where the disabled look has its full strength. */
    val fades: Boolean,
    /** False where a press makes it fainter in place of the tint. */
    val tints: Boolean,
    /** Goes right before what takes the press. */
    val modifier: Modifier,
)

/**
 * The face of a button that is [resting] when nothing happens. One [inSurface] is a `secondary` one filled with `surface`. The settings
 * are Button's, and only what `moves` says of the way to and from disabled can be the component's own.
 */
@Composable
internal fun DSComponentStyle.rememberButtonFace(
    resting: DSFill,
    kind: ButtonKind,
    stroke: Dp,
    press: DSPress,
    inSurface: Boolean,
    isSecondary: Boolean,
): ButtonFace {
    val plain = keepsStrengthDisabled()
    val asked = if (plain && !press.enabled) resting.disabledPlainly(kind, stroke) else resting
    val shrinks = plain && kind == ButtonKind.accent && !LocalJoinedHalf.current
    val fades = fadesPressed()
    val faint = fades && !isSecondary && kind != ButtonKind.bare && asked.background.alpha > 0f
    val fill =
        when {
            shrinks -> asked.enabling(enableMove())
            fades && inSurface -> asked.groundPressed(press.pressed)
            else -> asked
        }
    val states =
        when {
            shrinks && faint -> Modifier.shrinksDisabled(press.enabled, enableMove()).faintPressed(press)
            shrinks -> Modifier.shrinksDisabled(press.enabled, enableMove())
            faint -> Modifier.faintPressed(press)
            else -> Modifier
        }
    return ButtonFace(fill, fades = !plain, tints = !faint, modifier = states)
}

/** The press of a button, which moves as the style says in `moves`. */
@Composable
internal fun DSComponentStyle.rememberButtonPress(
    enabled: Boolean,
    loading: Boolean = false,
): DSPress = rememberDSPress(enabled = enabled, loading = loading, move = move("press", DSTheme.motion.quickSpec()))

/** This fill of a disabled button with `disabledLook: plain`. */
@Composable
internal fun DSFill.disabledPlainly(
    kind: ButtonKind,
    stroke: Dp,
): DSFill {
    val button = DSTheme.component("button")
    return disabledPlainly(
        kind,
        stroke,
        DSTheme.colors,
        lineOver = button.option("disabledLine") == "over",
        inOklab = button.option("disabledMix") == "oklab",
    )
}

internal fun DSFill.disabledPlainly(
    kind: ButtonKind,
    stroke: Dp,
    colors: DSColors,
    lineOver: Boolean,
    inOklab: Boolean,
): DSFill =
    when (kind) {
        ButtonKind.filled ->
            DSFill(background = colors.surface, content = colors.textMuted, border = colors.borderSoft, borderWidth = stroke)
        ButtonKind.accent -> {
            // Compose itself mixes in Oklab. Laying a colour over another mixes them as the web and iOS do.
            val ground =
                if (inOklab) {
                    lerp(colors.surface, colors.accent, ACCENT_LEFT)
                } else {
                    colors.accent.copy(alpha = ACCENT_LEFT).compositeOver(colors.surface)
                }
            val line = if (lineOver) colors.accent.copy(alpha = ACCENT_LEFT) else ground
            DSFill(background = ground, content = colors.textSubtle, border = line, borderWidth = stroke)
        }
        ButtonKind.wash -> copy(background = background.copy(alpha = background.alpha / 2), content = colors.textMuted)
        ButtonKind.bare -> copy(content = colors.textSubtle)
    }

/** How a button goes to and from its disabled look: by the component's own `moves`, else as Button does, and at once without either. */
@Composable
internal fun <T> DSComponentStyle.enableMove(): FiniteAnimationSpec<T> = move("enable", DSTheme.component("button").move("enable", snap()))

/** This fill on its way from and to the disabled one, which moves by [spec]. */
@Composable
private fun DSFill.enabling(spec: FiniteAnimationSpec<Color>): DSFill {
    val ground by animateColorAsState(background, spec, label = "enable ground")
    val line by animateColorAsState(border, spec, label = "enable line")
    val ink by animateColorAsState(content, spec, label = "enable content")
    return copy(background = ground, border = line, content = ink)
}

/** Inside a half of a Split Button. Two halves that shrink would each go their own way, so neither does. */
internal val LocalJoinedHalf = staticCompositionLocalOf { false }

/** An `accent` button shrinks a little while it is disabled, with the same movement. */
@Composable
private fun Modifier.shrinksDisabled(
    enabled: Boolean,
    spec: FiniteAnimationSpec<Float>,
): Modifier {
    val smallest = DSTheme.component("button").sizeBetween("accentOff")?.value ?: return this
    val scale by animateFloatAsState(if (enabled) 1f else smallest, spec, label = "enable size")
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/** Whether a press makes a filled button fainter in place of a tint: `press: fade`. */
@Composable
internal fun fadesPressed(): Boolean = DSTheme.component("button").option("press") == "fade"

/** A filled button that grows fainter and smaller while it is pressed. One that fades has no shadow to cut off. */
@Composable
internal fun Modifier.faintPressed(press: DSPress): Modifier {
    val button = DSTheme.component("button")
    val faint = button.sizeBetween("pressFade")?.value ?: PRESS_FADE
    val small = button.sizeBetween("pressScale")?.value ?: PRESS_SCALE
    return graphicsLayer {
        alpha = between(1f, faint, press.moved)
        scaleX = between(1f, small, press.moved)
        scaleY = scaleX
    }
}

/** This fill of a `secondary` button in `surface` while it is [pressed], with `press: fade`. */
@Composable
internal fun DSFill.groundPressed(pressed: Boolean): DSFill {
    val colors = DSTheme.colors
    return if (pressed) copy(background = colors["surfacePressed"] ?: colors.surfaceSunken, border = colors.border) else this
}

/** The line of `secondaryFill: surface`, which `lineColor` names. */
@Composable
internal fun DSFill.linedAs(word: String): DSFill {
    val soft = word == "surface" && DSTheme.component("button").option("lineColor") == "borderSoft"
    return if (soft) copy(border = DSTheme.colors.borderSoft) else this
}

/** The padding at the sides of a button that is not `mini`. */
internal fun DSComponentStyle.buttonSides(pill: Boolean = false): Dp =
    (if (pill) sizeBetween("pillPadX") else sizeBetween("padX")) ?: space("padX")

/** The least width of a `pill`. */
internal fun DSComponentStyle.pillWidth(): Dp = sizeBetween("pillWidth") ?: 0.dp

/** What is left of the accent in a disabled `accent` button. */
private const val ACCENT_LEFT = 0.1f

/** What `press: fade` does where the style does not say. */
private const val PRESS_FADE = 0.92f
private const val PRESS_SCALE = 0.98f
