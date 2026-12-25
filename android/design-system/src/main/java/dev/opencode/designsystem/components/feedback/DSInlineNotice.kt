package dev.opencode.designsystem.components.feedback

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import dev.opencode.designsystem.components.actions.DSLink
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.lineHeight
import dev.opencode.designsystem.draw.tone
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme

enum class DSInlineNoticeTone { info, success, warning, danger, neutral }

enum class DSInlineNoticeAction { none, link, dismiss }

/**
 * A message inside the page about the content near it. [actionLabel] is the link's text, or what a screen reader says
 * for the dismiss button. The caller removes the notice when [onAction] reports a dismissal.
 */
@Composable
fun DSInlineNotice(
    title: String,
    modifier: Modifier = Modifier,
    body: String? = null,
    tone: DSInlineNoticeTone = DSInlineNoticeTone.info,
    glyph: DSGlyph? = null,
    action: DSInlineNoticeAction = DSInlineNoticeAction.none,
    actionLabel: String = "",
    onAction: () -> Unit = {},
) {
    val style = DSTheme.component("inlineNotice")
    val space = DSTheme.space
    val type = DSTheme.type
    val messageTone = DSTone.of(tone.name)
    val word = style.option("fill")
    val fill = dsFill(word, if (word == "surface") DSTone.neutral else messageTone, style.stroke("stroke"))
    val ink = DSTheme.colors.tone(messageTone).ink
    val accent = style.option("accent")
    val barWidth = DSTheme.stroke.thick * 2
    val barred = accent == "bar"
    val bar =
        if (barred) {
            Modifier.drawBehind {
                val width = barWidth.toPx()
                val edge = fill.borderWidth.toPx()
                val left = if (layoutDirection == LayoutDirection.Rtl) size.width - width - edge else edge
                drawRect(ink, Offset(left, 0f), Size(width, size.height))
            }
        } else {
            Modifier
        }

    DSContainer(
        fill = fill,
        shape = style.shape("radius"),
        modifier =
            modifier.fillMaxWidth().semantics {
                announce(messageTone)
                if (action == DSInlineNoticeAction.dismiss) {
                    dismiss {
                        onAction()
                        true
                    }
                }
            },
        clipContent = barred,
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .then(bar)
                    .padding(horizontal = space.lg, vertical = space.md)
                    .padding(start = if (barred) barWidth + fill.borderWidth else space.none),
            horizontalArrangement = Arrangement.spacedBy(space.md),
        ) {
            if (accent == "icon") {
                // The icon sits on the first line of the title.
                Box(Modifier.heightIn(min = type.bodyStrong.lineHeight()), contentAlignment = Alignment.Center) {
                    DSGlyphMark(glyph ?: messageTone.messageGlyph(), DSTheme.size.iconMd, color = ink)
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(space.xxs)) {
                DSLabel(title, type.bodyStrong)
                body?.let { DSLabel(it, type.caption, color = DSTheme.colors.text) }
                if (action == DSInlineNoticeAction.link) {
                    val line = DSTheme.component("link").text("text").lineHeight()
                    DSLink(actionLabel, onAction, Modifier.padding(top = space.xs).overlapTouch(line))
                }
            }
            if (action == DSInlineNoticeAction.dismiss) DismissButton(actionLabel, onAction)
        }
    }
}
