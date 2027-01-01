package dev.opencode.designsystem.spec

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** One token scale. Every step the spec names must be there, so a broken style fails when it loads. */
@Immutable
abstract class DSScale<T : Any> internal constructor(
    private val name: String,
    private val steps: Map<String, T>,
) {
    /** The value of a step by its spec name, or null when the scale has no such step. */
    operator fun get(step: String): T? = steps[step]

    protected fun step(step: String): T = requireNotNull(steps[step]) { "Style file lacks $name.$step" }
}

@Immutable
class DSColors internal constructor(
    private val roles: Map<String, Color>,
) : DSScale<Color>("colour", roles) {
    /** These colours with [own] in place of the roles it names. */
    internal fun with(own: Map<String, Color>): DSColors = if (own.isEmpty()) this else DSColors(roles + own)

    val bg = step("bg")
    val bgSubtle = step("bgSubtle")

    /** The deepest ground, under `bgSubtle`. */
    val bgDeep = step("bgDeep")
    val surface = step("surface")

    /** A block that lies as flat as its page and is known by its line. */
    val surfaceQuiet = step("surfaceQuiet")
    val surfaceRaised = step("surfaceRaised")
    val surfaceSunken = step("surfaceSunken")
    val surfaceInverse = step("surfaceInverse")
    val text = step("text")

    /** Titles, in an app whose titles are stronger than its text. `DSLabel` draws the large roles in it by itself. */
    val textStrong = step("textStrong")
    val textSoft = step("textSoft")
    val textMuted = step("textMuted")
    val textSubtle = step("textSubtle")

    /** Placeholders, and marks beside something stronger. Never for words that say something found nowhere else. */
    val textFaint = step("textFaint")
    val textDisabled = step("textDisabled")
    val textInverse = step("textInverse")
    val border = step("border")

    /** A second, quieter hairline inside a block or round a field. */
    val borderSoft = step("borderSoft")
    val borderStrong = step("borderStrong")

    /** The line of a control that is nothing but its line while it is off or empty; [borderStrong] is for cards and dividers. */
    val borderControl = step("borderControl")
    val primary = step("primary")
    val onPrimary = step("onPrimary")
    val accent = step("accent")
    val onAccent = step("onAccent")
    val accentSoft = step("accentSoft")
    val onAccentSoft = step("onAccentSoft")

    /** The accent as text or icon on `bg` or a surface; `accent` itself is a fill. */
    val accentText = step("accentText")

    /** Words that lead somewhere. */
    val link = step("link")

    /** The solid fill of what is chosen, with [onSelection] on it. */
    val selection = step("selection")
    val onSelection = step("onSelection")
    val success = step("success")
    val onSuccess = step("onSuccess")
    val successSoft = step("successSoft")
    val warning = step("warning")
    val onWarning = step("onWarning")
    val warningSoft = step("warningSoft")
    val danger = step("danger")

    /** Red as text or icon; [danger] is what is painted. */
    val dangerText = step("dangerText")
    val onDanger = step("onDanger")
    val dangerSoft = step("dangerSoft")
    val info = step("info")
    val onInfo = step("onInfo")
    val infoSoft = step("infoSoft")
    val focus = step("focus")
    val scrim = step("scrim")
    val shadow = step("shadow")
    val overlay = step("overlay")
}

/** A typography role. Draw it with `DSLabel` or `DSText`, which apply [uppercase]. */
@Immutable
class DSTypeRole internal constructor(
    val text: TextStyle,
    val family: String,
    val uppercase: Boolean,
    /** One of the large roles, which draw in `textStrong` where they would draw in `text`. */
    internal val isTitle: Boolean = false,
)

@Immutable
class DSTypography internal constructor(
    roles: Map<String, DSTypeRole>,
) : DSScale<DSTypeRole>("typography", roles) {
    val displayLarge = step("displayLarge")
    val display = step("display")
    val figure = step("figure")
    val title = step("title")
    val heading = step("heading")
    val body = step("body")
    val bodyTight = step("bodyTight")
    val bodyStrong = step("bodyStrong")
    val label = step("label")
    val labelSmall = step("labelSmall")
    val caption = step("caption")
    val micro = step("micro")
    val supporting = step("supporting")
    val overline = step("overline")
    val code = step("code")
}

/** Corner radii. Turn one into a Shape with `dsShape(radius)`. */
@Immutable
class DSShapes internal constructor(
    steps: Map<String, Dp>,
) : DSScale<Dp>("shape", steps) {
    val none = step("none")
    val xs = step("xs")
    val sm = step("sm")
    val md = step("md")
    val lg = step("lg")
    val xl = step("xl")
    val full = step("full")
}

@Immutable
class DSSpacing internal constructor(
    steps: Map<String, Dp>,
) : DSScale<Dp>("spacing", steps) {
    val none = step("none")
    val xxs = step("xxs")
    val xs = step("xs")
    val sm = step("sm")
    val md = step("md")
    val lg = step("lg")
    val xl = step("xl")
    val xxl = step("xxl")
    val screen = step("screen")
}

@Immutable
class DSSizes internal constructor(
    steps: Map<String, Dp>,
) : DSScale<Dp>("size", steps) {
    val controlSm = step("controlSm")
    val controlMd = step("controlMd")
    val controlLg = step("controlLg")
    val touch = step("touch")
    val row = step("row")
    val iconSm = step("iconSm")
    val iconMd = step("iconMd")
    val iconLg = step("iconLg")
}

@Immutable
class DSStrokes internal constructor(
    steps: Map<String, Dp>,
) : DSScale<Dp>("stroke", steps) {
    val none = step("none")
    val hairline = step("hairline")
    val thin = step("thin")
    val thick = step("thick")
}

/** The same role in the weight [name] of a style file: `medium`, `semibold`, `bold`, or `auto` for its own. */
internal fun DSTypeRole.weighted(name: String): DSTypeRole {
    val weight =
        when (name) {
            "medium" -> FontWeight.Medium
            "semibold" -> FontWeight.SemiBold
            "bold" -> FontWeight.Bold
            else -> return this
        }
    return DSTypeRole(text.copy(fontWeight = weight), family, uppercase, isTitle)
}

/** A shadow in the theme's `shadow` colour. [blur] 0 is a hard copy of the shape, offset. */
@Immutable
data class DSElevation internal constructor(
    val x: Dp,
    val y: Dp,
    val blur: Dp,
    val opacity: Float,
) {
    val isNone: Boolean get() = opacity == 0f || (x == 0.dp && y == 0.dp && blur == 0.dp)
}

@Immutable
class DSElevations internal constructor(
    levels: Map<String, DSElevation>,
) : DSScale<DSElevation>("elevation", levels) {
    val none = step("none")
    val low = step("low")
    val mid = step("mid")
    val high = step("high")
}

/** Durations are in milliseconds. */
@Immutable
class DSMotion internal constructor(
    val quick: Int,
    val standard: Int,
    val slow: Int,
    val easing: Easing,
    val pressScale: Float,
) {
    /** One turn of a repeating animation, such as a spinner. */
    val cycle: Int get() = slow * CYCLE_STEPS

    fun <T> quickSpec(): TweenSpec<T> = tween(quick, easing = easing)

    fun <T> standardSpec(): TweenSpec<T> = tween(standard, easing = easing)

    fun <T> slowSpec(): TweenSpec<T> = tween(slow, easing = easing)

    internal companion object {
        const val CYCLE_STEPS = 3

        fun easing(points: List<Float>): Easing {
            require(points.size == 4) { "motion.easing needs 4 numbers" }
            return CubicBezierEasing(points[0], points[1], points[2], points[3])
        }
    }
}

enum class DSPressStyle { overlay, scale, sink }

/** How the tint of a press comes: as the [platform] does it, here the system's ripple, or [flat], all of it at once. */
enum class DSPressForm { platform, flat }

/** Where the tint of a press lies: [under] what a control holds, or [over] all of it. */
enum class DSPressPlace { under, over }

/** A mouse pointer over a control that can be used: the platform's [arrow], or a [hand]. */
enum class DSPointer { arrow, hand }

/** The colour of a solid fill's border: the [fill] itself, or `borderStrong`. */
enum class DSSolidBorder { fill, border }

/** The style's `state` block: how press, disabled and focus look. */
@Immutable
class DSStateStyle internal constructor(
    val press: DSPressStyle,
    val pressForm: DSPressForm,
    val pressedOverlay: Float,
    val disabledOpacity: Float,
    val focusWidth: Dp,
    val focusOffset: Dp,
    val solidBorder: DSSolidBorder,
    /** The components that tick when a person changes their value, or null when all of them do. */
    val haptics: Set<String>? = null,
    /** Whether the tint of a press lies under what a control holds, or over it in the colour of the words around the control. */
    val pressPlace: DSPressPlace = DSPressPlace.under,
    /** How strong the tint of a resting mouse is, or null for half of [pressedOverlay]. */
    val hoverOverlay: Float? = null,
    /** How strong the tint of the keyboard's focus is, beside its ring, or null for none. */
    val focusOverlay: Float? = null,
    val pointer: DSPointer = DSPointer.arrow,
)
