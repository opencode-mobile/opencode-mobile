package dev.opencode.designsystem.draw

import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.paint
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import dev.opencode.designsystem.BuildConfig
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSIconSpec
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.LocalDSContentColor

/** A glyph inside a component, at a token size and by default in the container's content colour. */
@Composable
internal fun DSGlyphMark(
    glyph: DSGlyph,
    size: Dp,
    modifier: Modifier = Modifier,
    color: Color = LocalDSContentColor.current,
    accessibilityLabel: String? = null,
    /** Fills the glyph in, when the icon set says it can be. */
    solid: Boolean = false,
    /** The width of the line as a share of the size, where it is not the style's. */
    lineWidth: Float? = null,
    /** Where a picture of the app's goes, when that is more than [size] and it stands in the middle. */
    room: Modifier? = null,
) {
    val spec = glyph.drawing()
    val filled = spec?.isSolid(solid) == true
    val ink = inkOnGlass(color, DSMark.glyph)
    val stroke = Stroke(lineWidth?.times(GRID) ?: DSTheme.iconStrokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val label =
        if (accessibilityLabel == null) {
            Modifier
        } else {
            Modifier.semantics {
                contentDescription = accessibilityLabel
                role = Role.Image
            }
        }
    // A line of another width is none that a picture has.
    val picture = if (filled || lineWidth != null) null else LocalDSGlyphHook.current?.picture(glyph, size)
    if (picture != null) {
        Spacer(modifier.then(label).then(room ?: Modifier.size(size)).paint(picture, contentScale = ContentScale.Fit, colorFilter = ColorFilter.tint(ink)))
        return
    }
    Spacer(
        modifier.then(label).size(size).drawBehind {
            if (spec == null) return@drawBehind
            val unit = this.size.minDimension / GRID
            val flip = if (spec.mirror && layoutDirection == LayoutDirection.Rtl) -1f else 1f
            scale(scaleX = flip, scaleY = 1f) {
                scale(unit, pivot = Offset.Zero) {
                    if (filled) drawPath(spec.solidPath, ink)
                    if (!spec.shape) drawPath(spec.path, ink, style = stroke)
                }
            }
        },
    )
}

/** Whether this glyph is drawn filled in, which one that is a shape always is and others only when [asked] and drawn for it. */
@Composable
internal fun DSGlyph.isSolid(asked: Boolean): Boolean = drawing()?.isSolid(asked) == true

private fun DSIconSpec.isSolid(asked: Boolean): Boolean = shape || asked && solid

/** The dot of its own colour before the label of a Button or a chip. The words beside it say the same, so nothing reads it out. */
@Composable
internal fun DSDot(color: Color) = Spacer(Modifier.size(DSFixedSize.dot).background(color, CircleShape))

/**
 * A disc of [color] with the [glyph] cut out of it, so that what is behind shows through, or drawn on it in [crossColor]. The glyph is
 * as wide as the disc unless [cross] says otherwise.
 */
@Composable
internal fun DSGlyphDisc(
    glyph: DSGlyph,
    size: Dp,
    color: Color,
    cross: Dp = size,
    crossColor: Color? = null,
) {
    val spec = glyph.drawing()
    val stroke = Stroke(DSTheme.iconStrokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val ink = inkOnGlass(color, DSMark.glyph)
    val share = cross / size
    Spacer(
        // The cut must reach only the disc, so the two are drawn apart from the rest.
        Modifier.size(size).graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawBehind {
            drawCircle(ink)
            if (spec == null) return@drawBehind
            val side = this.size.minDimension * share
            val inset = (this.size.minDimension - side) / 2
            val blend = if (crossColor == null) BlendMode.Clear else BlendMode.SrcOver
            translate(inset, inset) {
                scale(side / GRID, pivot = Offset.Zero) {
                    drawPath(spec.path, crossColor ?: Color.Black, style = stroke, blendMode = blend)
                }
            }
        },
    )
}

/** What is drawn for this glyph. Null for a name nobody registered. */
@Composable
private fun DSGlyph.drawing(): DSIconSpec? {
    val spec = DSTheme.style.icons.let { it[name] ?: DSGlyph.registered(name, it) }
    if (spec == null) {
        if (BuildConfig.DEBUG) error("Design system: no glyph is called \"$name\". An app's own needs DSGlyph.register first")
        Log.e("DesignSystem", "no glyph is called \"$name\"")
    }
    return spec
}

private const val GRID = 24f
