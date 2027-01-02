package dev.opencode.designsystem.components.data

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.dsNaturalWidth
import dev.opencode.designsystem.draw.lineHeight
import dev.opencode.designsystem.draw.overPicture
import dev.opencode.designsystem.draw.toneFill
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSTagLook
import dev.opencode.designsystem.spec.DSTypeRole
import dev.opencode.designsystem.spec.weighted
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme

enum class DSTagTone { neutral, accent, success, warning, danger, info }

enum class DSTagSize { medium, small }

/**
 * A short label that names a category or state. With the fill `ghost` it is the words alone, which then stand on the text edge. `small`
 * stands beside a title. [maxLines] cuts the words.
 */
@Composable
fun DSTag(
    label: String,
    modifier: Modifier = Modifier,
    tone: DSTagTone = DSTagTone.neutral,
    leadingIcon: DSGlyph? = null,
    look: DSTagLook? = null,
    size: DSTagSize = DSTagSize.medium,
    maxLines: Int = Int.MAX_VALUE,
) {
    val style = DSTheme.component("tag", look)
    val fill = style.tagFill(tone, size)
    val type = style.tagText(size)
    val bare = style.isBare()
    val padX = if (bare) DSTheme.space.none else style.tagPadX(size)
    val padY = if (bare) DSTheme.space.none else style.tagPadY(size)
    // One that clips also ends at its own corners, which very large words reach.
    val clips = style.option("labelCut") == "clip"
    DSContainer(fill, style.shape("radius"), modifier, clipContent = clips && !bare) {
        CornerText(type, (padY + fill.borderWidth) * 2) {
            Row(
                modifier =
                    Modifier
                        .dsNaturalWidth()
                        .padding(fill.borderWidth)
                        .padding(horizontal = padX, vertical = padY),
                horizontalArrangement = Arrangement.spacedBy(DSTheme.space.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // One line high, so a tag is the same height with and without it.
                leadingIcon?.let { DSGlyphMark(it, type.lineHeight()) }
                DSLabel(label, type, Modifier.weight(1f, fill = false), maxLines = maxLines, clips = clips)
            }
        }
    }
}

/** A tag that is only an [icon], as tall and as wide as a tag with text is tall. [accessibilityLabel] says what it means. */
@Composable
fun DSTag(
    icon: DSGlyph,
    accessibilityLabel: String,
    modifier: Modifier = Modifier,
    tone: DSTagTone = DSTagTone.neutral,
    look: DSTagLook? = null,
    size: DSTagSize = DSTagSize.medium,
) {
    val style = DSTheme.component("tag", look)
    val type = style.tagText(size)
    val pad = if (style.isBare()) DSTheme.space.none else style.tagPadY(size)
    DSContainer(
        fill = style.tagFill(tone, size),
        shape = style.shape("radius"),
        modifier =
            modifier.semantics {
                contentDescription = accessibilityLabel
                role = Role.Image
            },
    ) {
        CornerText(type, pad * 2) {
            val line = type.lineHeight()
            Box(Modifier.size(line + pad * 2), contentAlignment = Alignment.Center) { DSGlyphMark(icon, line) }
        }
    }
}

/** Whether the words stand on nothing, so that padding would only move them off the text edge. */
private fun DSComponentStyle.isBare(): Boolean = option("fill") == "ghost"

internal fun DSComponentStyle.tagText(size: DSTagSize): DSTypeRole =
    when (size) {
        DSTagSize.medium -> text("text").weighted(option("weight"))
        DSTagSize.small -> text("textSmall").weighted(option("weightSmall"))
    }

@Composable
internal fun DSComponentStyle.tagPadX(size: DSTagSize): Dp =
    when (size) {
        DSTagSize.medium -> sizeBetween("padX") ?: DSTheme.space.sm
        DSTagSize.small -> sizeBetween("padXSmall") ?: DSTheme.space.xs
    }

@Composable
internal fun DSComponentStyle.tagPadY(size: DSTagSize): Dp =
    when (size) {
        DSTagSize.medium -> sizeBetween("padY") ?: DSTheme.space.xxs
        DSTagSize.small -> sizeBetween("padYSmall") ?: DSTheme.space.none
    }

@Composable
internal fun DSComponentStyle.tagFill(
    tone: DSTagTone,
    size: DSTagSize = DSTagSize.medium,
): DSFill {
    val word = option("fill")
    val fill = toneFill(word, DSTone.of(tone.name), stroke("stroke"))
    val ink = if (size == DSTagSize.medium) "neutralColor" else "neutralColorSmall"
    val quiet = tone == DSTagTone.neutral && word != "solid" && option(ink) != "text"
    return (if (quiet) fill.copy(content = color(ink)) else fill).overPicture()
}
