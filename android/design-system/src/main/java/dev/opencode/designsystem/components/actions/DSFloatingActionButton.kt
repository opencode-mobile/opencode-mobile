package dev.opencode.designsystem.components.actions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import dev.opencode.designsystem.components.layout.FillsRow
import dev.opencode.designsystem.components.layout.LocalDSAttachedAtEnd
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.DSFillMaterial
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSPressable
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.dsNaturalWidth
import dev.opencode.designsystem.draw.materialFill
import dev.opencode.designsystem.draw.rememberDSPress
import dev.opencode.designsystem.spec.DSElevation
import dev.opencode.designsystem.spec.DSFloatingActionButtonLook
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme

enum class DSFloatingActionButtonSize { regular, small }

enum class DSFloatingActionButtonLabel { icon, extended }

enum class DSFloatingActionButtonWidth { hug, fill }

/**
 * The main action of a screen, floating above its content. [labelContent] shows when [label] is `extended`; otherwise
 * it is what a screen reader says. An `extended` button can leave out its [glyph]. One that
 * fills the [width] is as tall as a Button; beside other things in a row, give it a `weight` too.
 */
@Composable
fun DSFloatingActionButton(
    glyph: DSGlyph?,
    labelContent: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: DSFloatingActionButtonSize = DSFloatingActionButtonSize.regular,
    label: DSFloatingActionButtonLabel = DSFloatingActionButtonLabel.icon,
    width: DSFloatingActionButtonWidth = DSFloatingActionButtonWidth.hug,
    enabled: Boolean = true,
    look: DSFloatingActionButtonLook? = null,
    /** What a screen reader calls it, or null for nothing. */
    role: Role? = Role.Button,
    /** Whether the glyph and the words of an `extended` one start at its beginning, and not in its middle. */
    startsWords: Boolean = false,
) {
    val style = DSTheme.component("fab", look)
    val space = DSTheme.space
    val small = size == DSFloatingActionButtonSize.small
    val extended = label == DSFloatingActionButtonLabel.extended
    val fills = width == DSFloatingActionButtonWidth.fill
    val side =
        when {
            small -> style.sizeBetween("sizeSmall") ?: DSTheme.size.controlMd
            fills -> DSTheme.size.controlLg
            else -> style.fabSide()
        }
    val padding = if (extended) style.fabPadding(small, evenSides = glyph == null || fills) else Modifier
    val glyphSize = if (small || fills) DSTheme.size.iconMd else DSTheme.size.iconLg
    val press = rememberDSPress(enabled, move = style.move("press", DSTheme.motion.quickSpec()))
    val fades = style.option("press") == "fade"
    // A disabled one that keeps its strength.
    val plain = !enabled && style.option("disabledLook") == "plain"
    val shape = style.shape("radius").attached(LocalDSAttachedAtEnd.current)
    val fill = style.fabFill(enabled)
    val elevation = if (plain) DSTheme.elevation.none else style.fabElevation()
    val raised = style.option("shadowForm") == "system"
    DSPressable(
        onClick = onClick,
        fill = if (plain) fill.disabledPlainly(DSTheme.colors.textMuted, keepsGround = style.hasOwnDisabledGround(fill)) else fill,
        shape = shape,
        modifier =
            modifier
                .then(if (fills) Modifier.then(FillsRow).fillMaxWidth() else Modifier)
                .then(if (extended) Modifier else Modifier.semantics { contentDescription = labelContent })
                .then(if (plain) Modifier.alpha(style.sizeBetween("disabled")?.value ?: 1f) else Modifier)
                .then(if (raised) Modifier.systemShadow(fill.shadow(elevation), shape) else Modifier),
        elevation = if (raised) DSTheme.elevation.none else elevation,
        press = press,
        role = role,
        contentAlignment = if (startsWords) Alignment.CenterStart else Alignment.Center,
        fades = !plain,
        tints = !fades,
    ) {
        Row(
            modifier =
                (if (fills) Modifier.fillMaxWidth() else Modifier.dsNaturalWidth())
                    .defaultMinSize(side, side)
                    .then(padding)
                    .then(if (fades) Modifier.faintPressed(press) else Modifier),
            horizontalArrangement =
                Arrangement.spacedBy(style.sizeBetween("gap").takeIf { extended } ?: space.sm, if (startsWords) Alignment.Start else Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (glyph != null) DSGlyphMark(glyph, style.sizeBetween("glyph").takeIf { extended } ?: glyphSize)
            if (extended) DSLabel(labelContent, DSTheme.type.label, Modifier.weight(1f, fill = false), align = if (startsWords) TextAlign.Start else TextAlign.Center)
        }
    }
}

/**
 * The room above and below the words of an `extended` button, for an app that moves to the library and has more of it: an aid for the
 * move, as `DSPressHook` is, and no choice of a style.
 */
val LocalDSFloatingActionButtonPadY = staticCompositionLocalOf<Dp?> { null }

/** The room round what an `extended` button holds. [evenSides] is for one without a glyph at its start. */
@Composable
private fun DSComponentStyle.fabPadding(
    small: Boolean,
    evenSides: Boolean,
): Modifier {
    val space = DSTheme.space
    val above = LocalDSFloatingActionButtonPadY.current ?: space.xs
    val own = sizeBetween("padX")
    val start =
        when {
            own != null -> own
            small && !evenSides -> space.md
            else -> space.lg
        }
    val end =
        when {
            own != null -> own
            small || evenSides -> space.lg
            else -> space.xl
        }
    return Modifier.padding(start = start, end = end, top = above, bottom = above)
}

/** The shadow of the button, with what a look changes of it. */
@Composable
internal fun DSComponentStyle.fabElevation(): DSElevation {
    val own = elevation("elevation")
    return own.copy(
        y = sizeBetween("shadowY") ?: own.y,
        blur = sizeBetween("shadow") ?: own.blur,
        opacity = sizeBetween("shadowStrength")?.value ?: own.opacity,
    )
}

/** `shadowForm: system`: Android's own shadow of something raised, as high as half of the blur. */
internal fun Modifier.systemShadow(
    elevation: DSElevation,
    shape: Shape,
): Modifier = if (elevation.isNone) this else shadow(elevation.blur / 2, shape, clip = false)

/** This fill of a disabled button with `disabledLook: plain`: its content in [ink] on a weaker ground, and its line as it is. */
internal fun DSFill.disabledPlainly(
    ink: Color,
    /** For a ground that is a disabled button's own already. */
    keepsGround: Boolean = false,
): DSFill = copy(background = if (keepsGround) background else background.copy(alpha = background.alpha * DISABLED_GROUND), content = ink)

/** Whether the style says how strong the ground of a disabled button is on glass, which [fill] then has. */
internal fun DSComponentStyle.hasOwnDisabledGround(fill: DSFill): Boolean =
    fill.material == DSFillMaterial.glass && sizeBetween("glassGroundDisabled") != null

/** How strong the colour of the button is on glass, or null for the material's own. */
internal fun DSComponentStyle.glassGround(enabled: Boolean): Float? =
    ((if (enabled) null else sizeBetween("glassGroundDisabled")) ?: sizeBetween("glassGround"))?.value

/** Square corners at the side of the screen that it touches. */
private fun RoundedCornerShape.attached(atEnd: Boolean?): RoundedCornerShape =
    when (atEnd) {
        null -> this
        true -> RoundedCornerShape(topStart = topStart, topEnd = CornerSize(0), bottomEnd = CornerSize(0), bottomStart = bottomStart)
        false -> RoundedCornerShape(topStart = CornerSize(0), topEnd = topEnd, bottomEnd = bottomEnd, bottomStart = CornerSize(0))
    }

/** The side of a `regular` button that does not fill the width. */
@Composable
internal fun DSComponentStyle.fabSide(): Dp = sizeBetween("size") ?: (DSTheme.size.controlLg + DSTheme.space.sm)

@Composable
internal fun DSComponentStyle.fabFill(enabled: Boolean = true): DSFill =
    when (val color = option("color")) {
        // Nearly the colour of the page, so it has an edge of its own, whatever `stroke` says.
        "surface" -> surfaceFabFill(enabled)
        else -> dsFill("solid", DSTone.of(color), stroke("stroke"))
    }

@Composable
private fun DSComponentStyle.surfaceFabFill(enabled: Boolean): DSFill {
    val colors = DSTheme.colors
    val raised = dsFill("raised", stroke = stroke("surfaceStroke"))
    // On glass it is a wash, whatever its colour would be.
    val solid = raised.material == DSFillMaterial.solid
    val own =
        raised.copy(
            background =
                if (solid && option("surfaceFill") == "floating") colors["surfaceFloating"] ?: raised.background else raised.background,
            border =
                when (option("surfaceLine")) {
                    "text" -> colors.text.copy(alpha = LINE_OF_TEXT)
                    "borderSoft" -> colors.borderSoft
                    else -> raised.border
                },
        )
    val fill = materialFill("material", own)
    val ground = glassGround(enabled).takeIf { fill.material == DSFillMaterial.glass } ?: return fill
    return fill.copy(background = fill.background.copy(alpha = ground))
}

/** How strong `surfaceLine: text` is, and the ground of a disabled button with `disabledLook: plain`. */
private const val LINE_OF_TEXT = 0.1f
private const val DISABLED_GROUND = 0.7f
