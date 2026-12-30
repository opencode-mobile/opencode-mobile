package dev.opencode.designsystem.components.lists

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme

enum class DSFeatureItemLayout { row, stacked }

/** Explains one feature. The icon is decoration; the title and the sentence are read as one. The [body] may be empty. */
@Composable
fun DSFeatureItem(
    glyph: DSGlyph,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    layout: DSFeatureItemLayout = DSFeatureItemLayout.row,
) {
    val merged = modifier.semantics(mergeDescendants = true) {}
    when (layout) {
        DSFeatureItemLayout.row ->
            Row(
                merged,
                horizontalArrangement = Arrangement.spacedBy(DSTheme.space.lg),
                verticalAlignment =
                    if (body.isEmpty() && DSTheme.component("featureItem").option("lone") == "center") {
                        Alignment.CenterVertically
                    } else {
                        Alignment.Top
                    },
            ) {
                FeatureIcon(glyph)
                FeatureText(title, body, Modifier.weight(1f, fill = false))
            }
        DSFeatureItemLayout.stacked ->
            Column(merged, verticalArrangement = Arrangement.spacedBy(DSTheme.space.md)) {
                FeatureIcon(glyph)
                FeatureText(title, body)
            }
    }
}

@Composable
private fun FeatureIcon(glyph: DSGlyph) {
    val style = DSTheme.component("featureItem")
    val container = style.option("iconContainer")
    if (container == "none") {
        DSGlyphMark(glyph, DSTheme.size.iconLg, color = DSTheme.colors.accentText)
    } else {
        DSContainer(style.featureFill(), style.shape("radius")) {
            Box(Modifier.size(DSTheme.size.controlLg), contentAlignment = Alignment.Center) {
                DSGlyphMark(glyph, DSTheme.size.iconMd)
            }
        }
    }
}

/** What the icon stands on, with a faint line round an outlined one when the style says so. */
@Composable
internal fun DSComponentStyle.featureFill(): DSFill =
    dsFill(option("iconContainer")).let {
        if (option("iconContainer") == "outline" && option("outlineColor") == "faint") it.copy(border = DSTheme.colors.border) else it
    }

@Composable
private fun FeatureText(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(DSTheme.space.xxs)) {
        val style = DSTheme.component("featureItem")
        DSLabel(title, style.text("titleText"))
        if (body.isNotEmpty()) DSLabel(body, style.text("bodyText"), color = DSTheme.colors.textMuted)
    }
}
