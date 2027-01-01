package dev.opencode.mobile.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.lists.DSFeatureItem
import dev.opencode.designsystem.components.lists.DSFeatureItemTextDirection
import dev.opencode.designsystem.components.lists.DSFeatureItemTone
import dev.opencode.mobile.theme.OpenCodeTheme
import dev.opencode.mobile.ui.icons.OpenCodeIcons
import dev.opencode.mobile.ui.icons.requiredGlyph

/** Color treatment of an [OpenCodeFeatureItem]'s icon tile. */
enum class OpenCodeFeatureItemTone {
    /** Raised neutral tile, for something new or improved. */
    Neutral,

    /** Success-tinted tile, for a fix. */
    Success,
}

/**
 * One feature or change in a list such as release notes: a rounded-square icon tile, a semibold title, and an optional
 * secondary [body] that wraps. Static, not tappable; TalkBack reads title and body as one element and skips the decorative
 * icon. Release notes are English in every language, so both read in the text's own direction. The Design System library
 * draws it.
 */
@Composable
fun OpenCodeFeatureItem(
    title: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    body: String? = null,
    tone: OpenCodeFeatureItemTone = OpenCodeFeatureItemTone.Neutral,
) {
    DSFeatureItem(
        glyph = icon.requiredGlyph,
        title = title,
        body = body?.takeIf { it.isNotBlank() }.orEmpty(),
        // One element for a screen reader, with the padding.
        modifier =
            modifier
                .fillMaxWidth()
                .semantics(mergeDescendants = true) {}
                .padding(horizontal = 16.dp, vertical = 12.dp),
        tone =
            when (tone) {
                OpenCodeFeatureItemTone.Neutral -> DSFeatureItemTone.neutral
                OpenCodeFeatureItemTone.Success -> DSFeatureItemTone.success
            },
        textDirection = DSFeatureItemTextDirection.content,
    )
}

@Preview(showBackground = true)
@Composable
private fun OpenCodeFeatureItemPreview() {
    OpenCodeTheme(darkTheme = false) {
        Column {
            OpenCodeFeatureItem(
                title = "Start a session as a draft",
                body = "Write first, then pick the project and worktree.",
                icon = OpenCodeIcons.Edit,
            )
            OpenCodeFeatureItem(
                title = "Back gesture fix",
                body = "Going back no longer opens message actions.",
                icon = OpenCodeIcons.Check,
                tone = OpenCodeFeatureItemTone.Success,
            )
        }
    }
}
