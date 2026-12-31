package dev.opencode.mobile.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.data.DSSelectableCard
import dev.opencode.designsystem.spec.DSSelectableCardLook
import dev.opencode.mobile.theme.OpenCodeTheme
import dev.opencode.mobile.theme.openCodeColor

private val OptionCardPreviewWidth = 92.dp
private val OptionCardPreviewHeight = 56.dp
private val OptionCardPreviewCornerRadius = 10.dp
private val OptionCardPreviewTopPadding = 4.dp
private val OptionLook = DSSelectableCardLook.own("opencode.option")

/** Visual preview at the trailing end of an [OpenCodeOptionCard]. Decorative. */
sealed class OpenCodeOptionCardPreview {
    data object None : OpenCodeOptionCardPreview()

    /** 92x56 skeleton illustration of the option. */
    data class Illustration(
        val topic: OpenCodeSkeletonIllustrationTopic,
    ) : OpenCodeOptionCardPreview()
}

/** Spoken label of an [OpenCodeOptionCard]: title, then subtitle, then tag. */
internal fun openCodeOptionCardAccessibilityLabel(
    title: String,
    subtitle: String?,
    tag: String?,
): String = listOf(title, subtitle, tag).filterNot { it.isNullOrBlank() }.joinToString(", ")

/**
 * One choice in a single-choice list whose options each carry a short description and a visual
 * preview: a bordered card with a radio, the title (and an optional small [tag]), the
 * [subtitle], and a trailing [preview]. Stack cards 8dp apart; inside a bottom sheet, inset the
 * stack with the sheet's content inset. The Design System library draws it.
 */
@Composable
fun OpenCodeOptionCard(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    tag: String? = null,
    tagTone: OpenCodeTagTone = OpenCodeTagTone.Neutral,
    preview: OpenCodeOptionCardPreview = OpenCodeOptionCardPreview.None,
    selected: Boolean = false,
    enabled: Boolean = true,
) {
    require(title.isNotBlank()) { "Option Card requires a non-blank title" }
    // Cut out as well as filled. The cut gets smaller with a pressed card, so it goes inside of it and not on the modifier.
    OpenCodeLibraryPress(before = { shape, takes -> Modifier.clip(shape).openCodeControl(takes) }, lineOver = true) {
        DSSelectableCard(
            title = title,
            selected = selected,
            onClick = onClick,
            modifier = modifier,
            body = subtitle?.takeIf { it.isNotBlank() },
            enabled = enabled,
            tagContent = tag?.takeIf { it.isNotBlank() }?.let { { OpenCodeTag(title = it, size = OpenCodeTagSize.Small, tone = tagTone) } },
            titleMaxLines = 2,
            // Three lines, so a description beside the 92dp preview does not truncate after two.
            bodyMaxLines = 3,
            accessibilityLabel = openCodeOptionCardAccessibilityLabel(title, subtitle, tag),
            role = Role.Button,
            look = OptionLook,
            preview = if (preview == OpenCodeOptionCardPreview.None) null else ({ OptionCardPreviewContent(preview) }),
        )
    }
}

@Composable
private fun OptionCardPreviewContent(preview: OpenCodeOptionCardPreview) {
    when (preview) {
        OpenCodeOptionCardPreview.None -> Unit
        is OpenCodeOptionCardPreview.Illustration -> {
            val shape = RoundedCornerShape(OptionCardPreviewCornerRadius)
            OpenCodeSkeletonIllustration(
                topic = preview.topic,
                modifier =
                    Modifier
                        .size(OptionCardPreviewWidth, OptionCardPreviewHeight)
                        .clip(shape)
                        .background(openCodeColor("surface-raised-base"))
                        .border(1.dp, openCodeColor("border-weak-base"), shape)
                        .padding(top = OptionCardPreviewTopPadding),
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun OpenCodeOptionCardStatesPreview() {
    OpenCodeTheme(darkTheme = true) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OpenCodeOptionCard(
                title = "Activity Card",
                subtitle = "Running steps on one live card that folds into a summary",
                tag = "Recommended",
                tagTone = OpenCodeTagTone.Accent,
                preview = OpenCodeOptionCardPreview.Illustration(OpenCodeSkeletonIllustrationTopic.TimelineActivityCard),
                selected = true,
                onClick = {},
            )
            OpenCodeOptionCard(
                title = "Standard",
                subtitle = "Tool cards and groups between the agent's messages",
                tag = "Current",
                preview = OpenCodeOptionCardPreview.Illustration(OpenCodeSkeletonIllustrationTopic.TimelineStandard),
                onClick = {},
            )
            OpenCodeOptionCard(title = "Disabled", subtitle = "Not available right now", enabled = false, onClick = {})
        }
    }
}
