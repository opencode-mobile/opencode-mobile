package dev.opencode.designsystem.components.lists

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.LocalDSKeepsNumbers
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.toneFill
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSTypeRole
import dev.opencode.designsystem.spec.weighted
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme

enum class DSFeatureItemLayout { row, stacked }

/** `success` colours the icon, and its box where that is a `surface`. The words stay as they are. */
enum class DSFeatureItemTone { neutral, success }

/** From which side the words read: that of the `layout`, or the one their own first letter asks for. */
enum class DSFeatureItemTextDirection { layout, content }

/**
 * Explains one feature. The icon is decoration; the title and the sentence are read as one. The [body] may be empty.
 *
 * With [textDirection] `content` the title and the body are set from the same side, for a text that is not in the language of the app.
 * Its lines break as in any text, also between a number and its unit.
 */
@Composable
fun DSFeatureItem(
    glyph: DSGlyph,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    layout: DSFeatureItemLayout = DSFeatureItemLayout.row,
    tone: DSFeatureItemTone = DSFeatureItemTone.neutral,
    textDirection: DSFeatureItemTextDirection = DSFeatureItemTextDirection.layout,
) {
    val style = DSTheme.component("featureItem")
    val merged = modifier.semantics(mergeDescendants = true) {}
    val direction = if (textDirection == DSFeatureItemTextDirection.content) firstStrongDirection(title, body) else null
    when (layout) {
        DSFeatureItemLayout.row ->
            Row(
                merged,
                horizontalArrangement = Arrangement.spacedBy(style.sizeBetween("gap") ?: DSTheme.space.lg),
                verticalAlignment =
                    if (body.isEmpty() && style.option("lone") == "center") {
                        Alignment.CenterVertically
                    } else {
                        Alignment.Top
                    },
            ) {
                FeatureIcon(glyph, tone)
                FeatureText(title, body, direction, Modifier.weight(1f, fill = direction != null))
            }
        DSFeatureItemLayout.stacked ->
            Column(merged, verticalArrangement = Arrangement.spacedBy(DSTheme.space.md)) {
                FeatureIcon(glyph, tone)
                FeatureText(title, body, direction)
            }
    }
}

@Composable
private fun FeatureIcon(
    glyph: DSGlyph,
    tone: DSFeatureItemTone,
) {
    val style = DSTheme.component("featureItem")
    val container = style.option("iconContainer")
    if (container == "none") {
        val color = if (tone == DSFeatureItemTone.success) DSTheme.colors.success else DSTheme.colors.accentText
        DSGlyphMark(glyph, DSTheme.size.iconLg, color = color)
    } else {
        DSContainer(style.featureFill(tone), style.shape("radius")) {
            Box(Modifier.size(style.sizeBetween("box") ?: DSTheme.size.controlLg), contentAlignment = Alignment.Center) {
                DSGlyphMark(glyph, DSTheme.size.iconMd)
            }
        }
    }
}

/** What the icon stands on, with a faint line round an outlined one when the style says so. */
@Composable
internal fun DSComponentStyle.featureFill(tone: DSFeatureItemTone = DSFeatureItemTone.neutral): DSFill {
    val container = option("iconContainer")
    val plain = dsFill(container)
    val fill = if (container == "outline" && option("outlineColor") == "faint") plain.copy(border = DSTheme.colors.border) else plain
    return when {
        tone == DSFeatureItemTone.neutral -> fill
        container == "surface" -> toneFill("tint", DSTone.success, 0.dp)
        else -> fill.copy(content = DSTheme.colors.success)
    }
}

@Composable
private fun FeatureText(
    title: String,
    body: String,
    direction: TextDirection?,
    modifier: Modifier = Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(DSTheme.space.xxs)) {
        val style = DSTheme.component("featureItem")
        // Words with a direction of their own stand at their own start, which is an edge only where they have the whole width.
        val wide = if (direction == null) Modifier else Modifier.fillMaxWidth()
        val align = if (direction == null) TextAlign.Unspecified else TextAlign.Start
        val way = direction ?: TextDirection.Unspecified
        CompositionLocalProvider(LocalDSKeepsNumbers provides (direction == null && LocalDSKeepsNumbers.current)) {
            DSLabel(title, style.featureTitle(), wide, align = align, direction = way)
            if (body.isNotEmpty()) {
                DSLabel(body, style.text("bodyText"), wide, color = style.color("bodyColor"), align = align, direction = way)
            }
        }
    }
}

@Composable
internal fun DSComponentStyle.featureTitle(): DSTypeRole = text("titleText").weighted(option("titleWeight"))

/** The way the first letter of [texts] reads, for all of them, or `Content` when none has a letter. */
internal fun firstStrongDirection(vararg texts: String): TextDirection {
    for (text in texts) {
        for (letter in text) {
            when (Character.getDirectionality(letter)) {
                Character.DIRECTIONALITY_LEFT_TO_RIGHT -> return TextDirection.Ltr
                Character.DIRECTIONALITY_RIGHT_TO_LEFT,
                Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC,
                -> return TextDirection.Rtl
            }
        }
    }
    return TextDirection.Content
}
