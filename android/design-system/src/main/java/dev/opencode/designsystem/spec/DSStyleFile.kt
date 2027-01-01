package dev.opencode.designsystem.spec

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/** The JSON shape of `styles/<id>.json`, turned into a [DSStyle] by [toStyle]. */
@Serializable
internal class DSStyleFile(
    val id: String,
    val name: String,
    val blurb: String = "",
    val themes: List<Theme>,
    val typography: Map<String, TypeRole>,
    val shape: Map<String, Float>,
    val spacing: Map<String, Float>,
    val size: Map<String, Float>,
    val stroke: Map<String, Float>,
    val icon: Icon,
    val elevation: Map<String, Shadow>,
    val motion: Motion,
    val state: State,
    val components: Map<String, Map<String, String>> = emptyMap(),
    val looks: Map<String, Map<String, Map<String, String>>> = emptyMap(),
    /** By component: a size, or under the name of a look the sizes that count with it. */
    val between: Map<String, Map<String, JsonElement>> = emptyMap(),
    /** How something moves, by component and what moves. */
    val moves: Map<String, Map<String, DSMove>> = emptyMap(),
    /** How strong `fill: tint` is, by component and tone. */
    val tint: Map<String, Map<String, Float>> = emptyMap(),
    /** What the style says for one platform alone, by `android`, `ios` or `web`. */
    val platforms: Map<String, Platform> = emptyMap(),
) {
    /** [lines] is `trimmed`, or `font`, which no style asks of Android. The others come before the same thing of the style's own. */
    @Serializable
    class Platform(
        val lines: String? = null,
        val typography: Map<String, TypeRole> = emptyMap(),
        val components: Map<String, Map<String, String>> = emptyMap(),
        val looks: Map<String, Map<String, Map<String, String>>> = emptyMap(),
        val between: Map<String, Map<String, JsonElement>> = emptyMap(),
        val moves: Map<String, Map<String, DSMove>> = emptyMap(),
        val state: Press? = null,
        val haptics: List<String>? = null,
    )

    /** How a press looks on one platform. */
    @Serializable
    class Press(
        val press: String? = null,
        val pressedOverlay: Float? = null,
        val pressScale: Float? = null,
        /** `over` or `under`. This and those below are said only for a platform. */
        val pressPlace: String? = null,
        val hoverOverlay: Float? = null,
        val focusOverlay: Float? = null,
        /** `arrow` or `hand`, for Android only. */
        val pointer: String? = null,
    )

    @Serializable
    class Theme(
        val id: String,
        val name: String,
        val light: Map<String, String>,
        val dark: Map<String, String>,
    )

    @Serializable
    class TypeRole(
        val family: String,
        val size: Float,
        val weight: Int,
        val lineHeight: Float,
        val tracking: Float = 0f,
        val case: String = "none",
        /** Only in `platforms`: `whole` keeps every line [lineHeight] tall where the platform's are trimmed. */
        val lines: String? = null,
    )

    @Serializable
    class Icon(
        val strokeWidth: Float,
    )

    @Serializable
    class Shadow(
        val x: Float,
        val y: Float,
        val blur: Float,
        val opacity: Float,
    )

    @Serializable
    class Motion(
        val quick: Int,
        val standard: Int,
        val slow: Int,
        val easing: List<Float>,
        val pressScale: Float,
    )

    @Serializable
    class State(
        val press: String,
        val pressedOverlay: Float,
        val disabledOpacity: Float,
        val focusWidth: Float,
        val focusOffset: Float,
        val solidBorder: String = "fill",
        val pressForm: String = "platform",
        /** The components that tick. Without it all of them do. */
        val haptics: List<String>? = null,
    )

    fun toStyle(
        catalog: DSCatalog,
        icons: Map<String, DSIconSpec>,
        glass: DSGlassFile,
    ): DSStyle {
        val here = platforms[PLATFORM]
        require(here?.lines == null || here.lines == TRIMMED) { "$id: Android does not draw `lines: ${here?.lines}`" }
        return DSStyle(
            id = id,
            name = name,
            blurb = blurb,
            themes = themes.map { DSColorTheme(it.id, it.name, colors(it.light, catalog), colors(it.dark, catalog)) },
            type =
                DSTypography(
                    complete(typography, catalog.textFallback).mapValues { (name, role) ->
                        role.toRole(name in TITLE_ROLES, trimmed = here?.lines == TRIMMED)
                    } + here?.typography.orEmpty().mapValues { (name, role) -> role.toOwnRole(name, here?.lines) },
                ),
            shape = DSShapes(shape.mapValues { it.value.dp }),
            space = DSSpacing(spacing.mapValues { it.value.dp }),
            size = DSSizes(size.mapValues { it.value.dp }),
            stroke = DSStrokes(stroke.mapValues { it.value.dp }),
            iconStrokeWidth = icon.strokeWidth,
            elevation = DSElevations(elevation.mapValues { (_, s) -> DSElevation(s.x.dp, s.y.dp, s.blur.dp, s.opacity) }),
            motion =
                DSMotion(
                    motion.quick,
                    motion.standard,
                    motion.slow,
                    DSMotion.easing(motion.easing),
                    here?.state?.pressScale ?: motion.pressScale,
                ),
            state =
                DSStateStyle(
                    press = DSPressStyle.entries.firstOrNull { it.name == (here?.state?.press ?: state.press) } ?: DSPressStyle.overlay,
                    pressForm = DSPressForm.entries.firstOrNull { it.name == state.pressForm } ?: DSPressForm.platform,
                    pressedOverlay = here?.state?.pressedOverlay ?: state.pressedOverlay,
                    disabledOpacity = state.disabledOpacity,
                    focusWidth = state.focusWidth.dp,
                    focusOffset = state.focusOffset.dp,
                    solidBorder = DSSolidBorder.entries.firstOrNull { it.name == state.solidBorder } ?: DSSolidBorder.fill,
                    haptics = (here?.haptics ?: state.haptics)?.toSet(),
                    pressPlace = DSPressPlace.entries.firstOrNull { it.name == here?.state?.pressPlace } ?: DSPressPlace.under,
                    hoverOverlay = here?.state?.hoverOverlay,
                    focusOverlay = here?.state?.focusOverlay,
                    pointer = DSPointer.entries.firstOrNull { it.name == here?.state?.pointer } ?: DSPointer.arrow,
                ),
            catalog = catalog,
            icons = icons,
            components = components.under(here?.components) { usual, own -> usual + own },
            looks = looks.under(here?.looks) { usual, own -> usual.under(own) { look, changed -> look + changed } },
            between = between.under(here?.between) { usual, own -> usual.under(own, ::sizes) },
            moves = moves.under(here?.moves) { usual, own -> usual + own },
            tint = tint,
            glass = glass,
        )
    }

    private fun colors(
        roles: Map<String, String>,
        catalog: DSCatalog,
    ): DSColors = DSColors(complete(roles, catalog.colorFallback).mapValues { parseColor(it.value) })

    /** [roles], and for each one left out the one that stands in for it. */
    private fun <T : Any> complete(
        roles: Map<String, T>,
        fallback: Map<String, String>,
    ): Map<String, T> = roles + fallback.filter { (role, other) -> role !in roles && other in roles }.mapValues { roles.getValue(it.value) }

    /** A role that the platform gives in place of the style's. The room between its letters is in `sp`, as in the app's own text. */
    private fun TypeRole.toOwnRole(
        name: String,
        usual: String?,
    ): DSTypeRole {
        require(lines == null || lines == WHOLE) { "$id: Android does not draw `lines: $lines` of $name" }
        return toRole(name in TITLE_ROLES, trimmed = lines == null && usual == TRIMMED, spacedInSp = true)
    }

    private fun TypeRole.toRole(
        isTitle: Boolean,
        trimmed: Boolean,
        spacedInSp: Boolean = trimmed,
    ) = DSTypeRole(
        text =
            TextStyle(
                fontFamily =
                    when (family) {
                        "serif" -> FontFamily.Serif
                        "mono" -> FontFamily.Monospace
                        // Android has no system rounded face, so `rounded` is `sans`.
                        else -> FontFamily.Default
                    },
                fontSize = size.sp,
                fontWeight = FontWeight(weight),
                lineHeight = lineHeight.sp,
                // Text that is Compose's own keeps the room between its letters in `sp`. Large text grows less than small text, and a room in
                // `em` would grow as the letters do.
                letterSpacing = if (spacedInSp) (tracking * size).sp else tracking.em,
                lineHeightStyle = if (trimmed) LineHeightStyle.Default else EVEN_LINES,
            ),
        family = family,
        uppercase = case == "upper",
        isTitle = isTitle,
    )
}

/** This with what the platform says [over] it, [joined] where both say something. */
private fun <T : Any> Map<String, T>.under(
    over: Map<String, T>?,
    joined: (usual: T, own: T) -> T,
): Map<String, T> = this + over.orEmpty().mapValues { (id, own) -> this[id]?.let { joined(it, own) } ?: own }

/** The sizes of a look are joined one by one, and a size by itself takes the place of the other. */
private fun sizes(
    usual: JsonElement,
    own: JsonElement,
): JsonElement = if (usual is JsonObject && own is JsonObject) JsonObject(usual + own) else own

/** The name of this platform in a style's `platforms`. */
private const val PLATFORM = "android"
private const val TRIMMED = "trimmed"
private const val WHOLE = "whole"

/** Every line as tall as its role says, the first and the last too. `trimmed` is what Compose does when it is told nothing. */
private val EVEN_LINES = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)

/** The roles that a theme with a `textStrong` draws in it. */
private val TITLE_ROLES = setOf("displayLarge", "display", "figure", "title", "heading")

/** `glass.json`: where glass is refused, by style, theme, mode and component, and on which platforms. */
@Serializable
internal class DSGlassFile(
    private val refused: Map<String, Map<String, Map<String, Map<String, List<String>>>>> = emptyMap(),
) {
    fun refuses(
        style: String,
        theme: String,
        dark: Boolean,
        component: String,
    ): Boolean {
        val mode = if (dark) "dark" else "light"
        return "android" in
            refused[style]
                ?.get(theme)
                ?.get(mode)
                ?.get(component)
                .orEmpty()
    }
}

/** `#RRGGBB` or `#RRGGBBAA`. */
internal fun parseColor(hex: String): Color {
    val digits = hex.removePrefix("#")
    val value = digits.toLongOrNull(16)
    require(value != null && (digits.length == 6 || digits.length == 8)) { "Not a colour: $hex" }
    val argb = if (digits.length == 6) 0xFF000000 or value else (value and 0xFF shl 24) or (value shr 8)
    return Color(argb)
}
