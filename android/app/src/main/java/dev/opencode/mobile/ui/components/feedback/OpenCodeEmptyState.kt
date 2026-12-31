package dev.opencode.mobile.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.feedback.DSEmptyState
import dev.opencode.mobile.theme.OpenCodeTheme
import dev.opencode.mobile.ui.icons.OpenCodeIcons
import dev.opencode.mobile.ui.icons.requiredGlyph

data class OpenCodeEmptyStateAction(
    val title: String,
    val onClick: () -> Unit,
)

/** What a screen shows when it has nothing to list, in the middle of a taller place. The Design System library draws it. */
@Composable
fun OpenCodeEmptyState(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    primaryAction: OpenCodeEmptyStateAction? = null,
    secondaryAction: OpenCodeEmptyStateAction? = null,
) {
    require(title.isNotBlank()) { "OpenCodeEmptyState requires a non-blank title" }
    require(message.isNotBlank()) { "OpenCodeEmptyState requires a non-blank message" }

    val glyph = icon?.requiredGlyph
    Box(modifier, contentAlignment = Alignment.Center) {
        DSEmptyState(
            title = title,
            body = message,
            glyph = glyph,
            showsGlyph = glyph != null,
            titleIsHeading = false,
            actionContent = primaryAction?.let { { EmptyStateButton(it) } },
            secondaryActionContent =
                secondaryAction?.let {
                    {
                        // Without a first action it keeps the room that would be between the two.
                        Box(if (primaryAction == null) Modifier.padding(top = 8.dp) else Modifier) { EmptyStateButton(it) }
                    }
                },
        )
    }
}

@Composable
private fun EmptyStateButton(action: OpenCodeEmptyStateAction) =
    OpenCodeButton(variant = OpenCodeButtonVariant.FullWidthText(action.title), onClick = action.onClick)

@Preview(showBackground = true)
@Composable
private fun OpenCodeEmptyStatePreview() {
    OpenCodeTheme {
        OpenCodeEmptyState(
            title = "No projects yet",
            message = "Tap the Add project icon below to choose a folder on your server.",
            icon = OpenCodeIcons.CreateNewFolder,
            modifier = Modifier.height(320.dp),
        )
    }
}
