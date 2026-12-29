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
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.lists.goesBelow
import dev.opencode.designsystem.draw.DSAskedLayout
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.asGround
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.outset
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
    val fill = dsFill(word, if (word == "surface") DSTone.neutral else messageTone, style.stroke("stroke")).asGround()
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
            if (action == DSBannerAction.button) {
                MessageAndButton(message, Modifier.weight(1f)) { BannerButton(actionLabel, onAction, onSolid = solid) }
            } else {
                DSLabel(message, DSTheme.type.caption, Modifier.weight(1f))
            }
            if (action == DSBannerAction.dismiss) {
                DismissButton(actionLabel, onAction, Modifier.outset(vertical = DSTheme.space.sm, end = DSTheme.space.sm))
            }
        }
    }
}

/**
 * The [message] with a [button] at its end, or below it where that would leave the message less than its longest word, or less
 * than two touch sizes.
 */
@Composable
private fun MessageAndButton(
    message: String,
    modifier: Modifier,
    button: @Composable () -> Unit,
) {
    val between = DSTheme.space.md
    val under = DSTheme.space.sm
    val leastWords = DSTheme.size.touch * 2
    DSAskedLayout(
        contents = listOf({ DSLabel(message, DSTheme.type.caption) }, button),
        modifier = modifier,
        narrowest = { parts -> parts.maxOf { it.first().minIntrinsicWidth(Constraints.Infinity) } },
        widest = { parts -> parts.sumOf { it.first().maxIntrinsicWidth(Constraints.Infinity) } + between.roundToPx() },
    ) { (texts, buttons), constraints, take ->
        val gap = between.roundToPx()
        val width = constraints.maxWidth
        val words = texts.first()
        val natural = buttons.first().maxIntrinsicWidth(Constraints.Infinity)
        val least = maxOf(words.minIntrinsicWidth(Constraints.Infinity), leastWords.roundToPx())
        val below = goesBelow(width, natural, gap, least)
        val action = take(buttons.first(), Constraints(maxWidth = width))
        val text = take(words, Constraints.fixedWidth(if (below) width else width - action.width - gap))
        val height = if (below) text.height + under.roundToPx() + action.height else maxOf(text.height, action.height)
        layout(width, height) {
            text.placeRelative(0, if (below) 0 else (height - text.height) / 2)
            action.placeRelative(
                if (below) 0 else width - action.width,
                if (below) height - action.height else (height - action.height) / 2,
            )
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
        MessageAction(label, onClick)
    }
}
