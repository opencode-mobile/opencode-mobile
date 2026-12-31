package dev.opencode.mobile.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import dev.opencode.designsystem.components.feedback.DSInlineNotice
import dev.opencode.designsystem.components.feedback.DSInlineNoticeEmphasis
import dev.opencode.designsystem.components.feedback.DSInlineNoticeTone
import dev.opencode.mobile.theme.OpenCodeTheme

enum class OpenCodeInlineNoticeTone {
    Neutral,
    Error,
}

enum class OpenCodeInlineNoticeVariant {
    /** One line of type, no fill. */
    Plain,

    /** Padded tonal fill for a banner. */
    Banner,
}

data class OpenCodeInlineNoticeAction(
    val title: String,
    val onClick: () -> Unit,
)

/** Tonal inline message. An optional trailing action sits on the same row. The Design System library draws it. */
@Composable
fun OpenCodeInlineNotice(
    message: String,
    modifier: Modifier = Modifier,
    tone: OpenCodeInlineNoticeTone = OpenCodeInlineNoticeTone.Neutral,
    variant: OpenCodeInlineNoticeVariant = OpenCodeInlineNoticeVariant.Plain,
    action: OpenCodeInlineNoticeAction? = null,
) {
    require(message.isNotBlank()) { "Inline Notice requires a non-blank message" }
    action?.let { require(it.title.isNotBlank()) { "Inline Notice action requires a non-blank title" } }

    DSInlineNotice(
        title = null,
        modifier = modifier,
        body = message,
        tone =
            when (tone) {
                OpenCodeInlineNoticeTone.Neutral -> DSInlineNoticeTone.neutral
                OpenCodeInlineNoticeTone.Error -> DSInlineNoticeTone.danger
            },
        emphasis =
            when (variant) {
                OpenCodeInlineNoticeVariant.Plain -> DSInlineNoticeEmphasis.plain
                OpenCodeInlineNoticeVariant.Banner -> DSInlineNoticeEmphasis.soft
            },
        actionContent =
            action?.let {
                {
                    OpenCodeButton(
                        variant = OpenCodeButtonVariant.CompactText(it.title),
                        onClick = it.onClick,
                        contrast = OpenCodeButtonContrast.Low,
                    )
                }
            },
    )
}

@Preview(showBackground = true)
@Composable
private fun OpenCodeInlineNoticePreview() {
    OpenCodeTheme {
        OpenCodeInlineNotice(
            message = "Refresh failed: offline",
            action = OpenCodeInlineNoticeAction(title = "Retry", onClick = {}),
        )
    }
}
