package dev.opencode.designsystem.draw

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import dev.opencode.designsystem.spec.DSGlyph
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
) {
    val spec = DSTheme.style.icons.getValue(glyph.name)
    val filled = solid && spec.solid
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
    Spacer(
        modifier.then(label).size(size).drawBehind {
            val unit = this.size.minDimension / GRID
            val flip = if (spec.mirror && layoutDirection == LayoutDirection.Rtl) -1f else 1f
            scale(scaleX = flip, scaleY = 1f) {
                scale(unit, pivot = Offset.Zero) {
                    if (filled) drawPath(spec.solidPath, ink)
                    drawPath(spec.path, ink, style = stroke)
                }
            }
        },
    )
}

/** A disc of [color] as wide as the [glyph], which is cut out of it so that what is behind shows through. */
@Composable
internal fun DSGlyphDisc(
    glyph: DSGlyph,
    size: Dp,
    color: Color,
) {
    val spec = DSTheme.style.icons.getValue(glyph.name)
    val stroke = Stroke(DSTheme.iconStrokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val ink = inkOnGlass(color, DSMark.glyph)
    Spacer(
        // The cut must reach only the disc, so the two are drawn apart from the rest.
        Modifier.size(size).graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawBehind {
            drawCircle(ink)
            scale(this.size.minDimension / GRID, pivot = Offset.Zero) {
                drawPath(spec.path, Color.Black, style = stroke, blendMode = BlendMode.Clear)
            }
        },
    )
}

private const val GRID = 24f
