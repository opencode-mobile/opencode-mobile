package dev.opencode.designsystem.components.feedback

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSButtonSize
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.tone
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.LocalDSContentColor
import dev.opencode.designsystem.theme.dsShape

enum class DSBannerTone { info, success, warning, danger, neutral }

enum class DSBannerAction { none, button, dismiss }

/**
 * A message across the top of the screen about the whole app or page. [actionLabel] is the button's text, or what a
 * screen reader says for the dismiss button. The caller removes the banner when [onAction] reports a dismissal.
 */
@Composable
fun DSBanner(
    message: String,
    modifier: Modifier = Modifier,
    tone: DSBannerTone = DSBannerTone.info,
    glyph: DSGlyph? = null,
    action: DSBannerAction = DSBannerAction.none,
    actionLabel: String = "",
    onAction: () -> Unit = {},
) {
    val style = DSTheme.component("banner")
    val space = DSTheme.space
    val messageTone = DSTone.of(tone.name)
    val word = style.option("fill")
    val solid = word == "solid"
    val fill = dsFill(word, if (word == "surface") DSTone.neutral else messageTone, style.stroke("stroke"))
    val rule = fill.borderWidth

    DSContainer(
        // The border is only a rule along the bottom edge.
        fill = fill.copy(borderWidth = 0.dp),
        shape = dsShape(DSTheme.shape.none),
        modifier =
            modifier.fillMaxWidth().semantics {
                announce(messageTone)
                if (action == DSBannerAction.dismiss) {
                    dismiss {
                        onAction()
                        true
                    }
                }
            },
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .drawBehind {
                        val height = rule.toPx()
                        if (height > 0f) drawRect(fill.border, Offset(0f, size.height - height), Size(size.width, height))
                    }.padding(bottom = rule)
                    .defaultMinSize(minHeight = DSTheme.size.touch)
                    .padding(horizontal = space.screen, vertical = space.sm),
            horizontalArrangement = Arrangement.spacedBy(space.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DSGlyphMark(
                glyph = glyph ?: messageTone.messageGlyph(),
                size = DSTheme.size.iconMd,
                color = if (solid) fill.content else DSTheme.colors.tone(messageTone).ink,
            )
            DSLabel(message, DSTheme.type.caption, Modifier.weight(1f))
            when (action) {
                DSBannerAction.none -> Unit
                DSBannerAction.button -> BannerButton(actionLabel, onAction, onSolid = solid)
                DSBannerAction.dismiss -> DismissButton(actionLabel, onAction)
            }
        }
    }
}

/** A compact secondary button. A see-through one on a solid banner takes the banner's content colour. */
@Composable
private fun BannerButton(
    label: String,
    onClick: () -> Unit,
    onSolid: Boolean,
) {
    val style = DSTheme.component("button")
    if (onSolid && style.option("secondaryFill") == "outline") {
        val content = LocalDSContentColor.current
        val outline = dsFill("outline", stroke = style.stroke("stroke")).copy(content = content, border = content)
        MessageButton(label, onClick, outline, style.space("padX"))
    } else {
        DSButton(label, onClick, emphasis = DSButtonEmphasis.secondary, size = DSButtonSize.compact)
    }
}
