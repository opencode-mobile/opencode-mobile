package dev.opencode.designsystem.components.primitives

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.dsShape

enum class DSImageFit { cover, contain }

enum class DSImageRatio { square, wide, tall, free }

enum class DSImageState { loading, loaded, failed }

/** True in a Card's media area, where the card already draws the outline and the corners. */
internal val LocalDSBareImage = staticCompositionLocalOf { false }

/**
 * A picture with a [placeholder] while it loads or fails. It takes its parent's width; `free` keeps the picture's own
 * ratio. The caller loads the picture and says how that went in [state]. Without an [accessibilityLabel] it is decoration.
 */
@Composable
fun DSImage(
    source: Painter?,
    accessibilityLabel: String?,
    modifier: Modifier = Modifier,
    fit: DSImageFit = DSImageFit.cover,
    ratio: DSImageRatio = DSImageRatio.square,
    state: DSImageState = if (source == null) DSImageState.loading else DSImageState.loaded,
    placeholder: DSGlyph = DSGlyph.image,
) {
    val style = DSTheme.component("image")
    val bare = LocalDSBareImage.current
    val picture = source?.takeIf { state == DSImageState.loaded }
    val ownRatio = picture?.intrinsicSize?.takeIf { it.isSpecified && it.width > 0f && it.height > 0f }?.let { it.width / it.height }
    val shaped =
        when (ratio) {
            DSImageRatio.square -> Modifier.aspectRatio(1f)
            DSImageRatio.wide -> Modifier.aspectRatio(WIDE)
            DSImageRatio.tall -> Modifier.aspectRatio(TALL)
            DSImageRatio.free ->
                if (ownRatio != null) {
                    Modifier.aspectRatio(ownRatio)
                } else {
                    Modifier.defaultMinSize(minHeight = DSTheme.size.row * FREE_ROWS)
                }
        }
    DSContainer(
        fill = dsFill("sunken", stroke = if (bare) DSTheme.stroke.none else style.stroke("stroke")),
        shape = if (bare) dsShape(DSTheme.shape.none) else style.shape("radius"),
        modifier =
            modifier
                .clearAndSetSemantics {
                    accessibilityLabel?.let {
                        contentDescription = it
                        role = Role.Image
                        if (state == DSImageState.loading) progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
                    }
                }.fillMaxWidth()
                .then(shaped),
        contentAlignment = Alignment.Center,
        clipContent = true,
    ) {
        when {
            picture != null ->
                Image(
                    painter = picture,
                    contentDescription = null,
                    modifier = Modifier.matchParentSize(),
                    contentScale = if (fit == DSImageFit.cover) ContentScale.Crop else ContentScale.Fit,
                )
            state == DSImageState.failed -> DSGlyphMark(DSGlyph.warning, DSTheme.size.iconLg, color = DSTheme.colors.danger)
            else -> {
                val pulse = rememberPulse()
                DSGlyphMark(
                    glyph = placeholder,
                    size = DSTheme.size.iconLg,
                    modifier = Modifier.graphicsLayer { alpha = pulse.value },
                    color = DSTheme.colors.textMuted,
                )
            }
        }
    }
}

private const val WIDE = 16f / 9f
private const val TALL = 3f / 4f

/** Height of a `free` image with no picture to take a ratio from, in rows. */
private const val FREE_ROWS = 2
