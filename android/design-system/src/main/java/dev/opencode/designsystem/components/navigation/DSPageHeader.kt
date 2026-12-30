package dev.opencode.designsystem.components.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import dev.opencode.designsystem.components.primitives.DSIcon
import dev.opencode.designsystem.components.primitives.DSIconSize
import dev.opencode.designsystem.components.primitives.DSIconTone
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.lineHeight
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme

enum class DSPageHeaderSize { regular, large }

enum class DSPageHeaderIcon { above, beside }

/**
 * The name of what a page is about, at the top of its content. The [title] is a heading for a screen reader and is never cut;
 * with the [icon] `beside` it, a long one wraps next to the icon. [content] is for what belongs to the name, such as a Status
 * Label or Tags; its parts stand below each other. The page gives the margins.
 */
@Composable
fun DSPageHeader(
    title: String,
    modifier: Modifier = Modifier,
    eyebrow: String? = null,
    glyph: DSGlyph? = null,
    glyphTone: DSIconTone = DSIconTone.accent,
    subtitle: String? = null,
    size: DSPageHeaderSize = DSPageHeaderSize.regular,
    icon: DSPageHeaderIcon = DSPageHeaderIcon.above,
    content: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val style = DSTheme.component("pageHeader")
    val gap = Arrangement.spacedBy(style.space("gap"))
    val type = style.text(if (size == DSPageHeaderSize.large) "largeTitleText" else "titleText")
    val name: @Composable () -> Unit = { DSLabel(title, type, Modifier.semantics { heading() }, color = DSTheme.colors.text) }
    val mark: @Composable () -> Unit = { if (glyph != null) DSIcon(glyph, size = style.headerIconSize(), tone = glyphTone) }
    Column(modifier.fillMaxWidth(), verticalArrangement = gap) {
        eyebrow?.let { DSLabel(it, style.text("eyebrowText"), color = style.eyebrowColor()) }
        if (glyph != null && icon == DSPageHeaderIcon.beside) {
            Row(horizontalArrangement = gap) {
                // In the middle of the title's first line.
                Box(Modifier.height(type.lineHeight()), Alignment.Center) { mark() }
                name()
            }
        } else {
            mark()
            name()
        }
        subtitle?.let { DSLabel(it, style.text("subtitleText"), color = DSTheme.colors.textMuted) }
        content?.invoke(this)
    }
}

@Composable
internal fun DSComponentStyle.eyebrowColor(): Color =
    when (option("eyebrowColor")) {
        "accent" -> DSTheme.colors.accentText
        "textMuted" -> DSTheme.colors.textMuted
        else -> DSTheme.colors.textSubtle
    }

internal fun DSComponentStyle.headerIconSize(): DSIconSize = if (option("iconSize") == "iconMd") DSIconSize.medium else DSIconSize.large
