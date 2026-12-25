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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSPressable
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.rememberDSPress
import dev.opencode.designsystem.draw.tone
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSTypeRole
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.dsShape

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
                    NoticeLink(actionLabel, onAction, Modifier.padding(top = space.xs))
                }
            }
            if (action == DSInlineNoticeAction.dismiss) DismissButton(actionLabel, onAction)
        }
    }
}

/** A standalone link, drawn from Link's own settings. */
@Composable
private fun NoticeLink(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val style = DSTheme.component("link")
    val type = style.text("text")
    val press = rememberDSPress()
    val color = if (style.option("color") == "accent") DSTheme.colors.accentText else DSTheme.colors.text
    val underline =
        when (style.option("underline")) {
            "always" -> true
            "pressed" -> press.pressed
            else -> false
        }
    DSPressable(
        onClick = onClick,
        fill = dsFill("ghost").copy(content = color),
        shape = dsShape(DSTheme.shape.xs),
        modifier = modifier.overlapTouch(type.lineHeight()),
        press = press,
    ) {
        DSLabel(label, type, underline = underline)
    }
}

/** One line of this role at the user's text size. */
@Composable
private fun DSTypeRole.lineHeight(): Dp = with(LocalDensity.current) { text.lineHeight.toDp() }
