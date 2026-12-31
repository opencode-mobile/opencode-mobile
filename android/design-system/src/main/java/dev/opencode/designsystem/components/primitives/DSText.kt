package dev.opencode.designsystem.components.primitives

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.dsDisabled
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.LocalDSContentColor
import dev.opencode.designsystem.theme.LocalDSStrongTitles

enum class DSTextRole {
    display,
    title,
    heading,
    body,
    bodyStrong,
    label,
    labelSmall,
    caption,
    overline,
    code,
    displayLarge,
    figure,
    bodyTight,
    micro,
    supporting,
}

enum class DSTextTone { default, muted, subtle, accent, danger, inverse, soft, faint, strong, link }

enum class DSTextAlign { start, center, end }

/**
 * A run of text in one typography role. The `default` tone follows the container it sits in. `faint` is for a unit or a mark beside a
 * value, never for words that say something found nowhere else, and `link` for words that lead somewhere.
 */
@Composable
fun DSText(
    text: String,
    modifier: Modifier = Modifier,
    role: DSTextRole = DSTextRole.body,
    tone: DSTextTone = DSTextTone.default,
    enabled: Boolean = true,
    align: DSTextAlign = DSTextAlign.start,
    maxLines: Int = Int.MAX_VALUE,
    isHeading: Boolean = false,
) {
    val type = DSTheme.type
    DSLabel(
        text = text,
        type =
            when (role) {
                DSTextRole.display -> type.display
                DSTextRole.title -> type.title
                DSTextRole.heading -> type.heading
                DSTextRole.body -> type.body
                DSTextRole.bodyStrong -> type.bodyStrong
                DSTextRole.label -> type.label
                DSTextRole.labelSmall -> type.labelSmall
                DSTextRole.displayLarge -> type.displayLarge
                DSTextRole.figure -> type.figure
                DSTextRole.bodyTight -> type.bodyTight
                DSTextRole.micro -> type.micro
                DSTextRole.supporting -> type.supporting
                DSTextRole.caption -> type.caption
                DSTextRole.overline -> type.overline
                DSTextRole.code -> type.code
            },
        modifier = modifier.then(if (isHeading) Modifier.semantics { heading() } else Modifier).dsDisabled(!enabled),
        color = tone.ink(),
        maxLines = maxLines,
        align =
            when (align) {
                DSTextAlign.start -> TextAlign.Start
                DSTextAlign.center -> TextAlign.Center
                DSTextAlign.end -> TextAlign.End
            },
    )
}

/** The colour of words in this tone. The default is that of the container around. */
@Composable
internal fun DSTextTone.ink(): Color {
    val colors = DSTheme.colors
    return when (this) {
        DSTextTone.default -> LocalDSContentColor.current
        DSTextTone.muted -> colors.textMuted
        DSTextTone.subtle -> colors.textSubtle
        DSTextTone.accent -> colors.accentText
        DSTextTone.danger -> colors.dangerText
        DSTextTone.inverse -> colors.textInverse
        DSTextTone.soft -> colors.textSoft
        DSTextTone.faint -> colors.textFaint
        DSTextTone.strong -> if (LocalDSStrongTitles.current) colors.textStrong else LocalDSContentColor.current
        DSTextTone.link -> colors.link
    }
}
