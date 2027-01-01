package dev.opencode.mobile.ui.components

import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import dev.opencode.designsystem.components.actions.DSFloatingActionButton
import dev.opencode.designsystem.components.actions.DSFloatingActionButtonLabel
import dev.opencode.designsystem.components.actions.DSFloatingActionButtonSize
import dev.opencode.designsystem.spec.DSFloatingActionButtonLook
import dev.opencode.mobile.R
import dev.opencode.mobile.theme.OpenCodeTheme
import dev.opencode.mobile.ui.icons.OpenCodeIcons
import dev.opencode.mobile.ui.icons.requiredGlyph

enum class OpenCodeActionPillVariant {
    ScrollToEnd,
}

/** A small action that floats over scrolling content. The Design System library draws it. */
@Composable
fun OpenCodeActionPill(
    variant: OpenCodeActionPillVariant,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val label =
        when (variant) {
            OpenCodeActionPillVariant.ScrollToEnd -> stringResource(R.string.session_chat_navigation_scroll_to_end)
        }
    val icon =
        when (variant) {
            OpenCodeActionPillVariant.ScrollToEnd -> OpenCodeIcons.ArrowDownward
        }
    DSFloatingActionButton(
        glyph = icon.requiredGlyph,
        labelContent = label,
        onClick = onClick,
        modifier =
            modifier
                .semantics { contentDescription = label }
                .openCodeControl()
                .minimumInteractiveComponentSize(),
        size = DSFloatingActionButtonSize.small,
        label = DSFloatingActionButtonLabel.extended,
        enabled = enabled,
        look = DSFloatingActionButtonLook.quiet,
        startsWords = true,
    )
}

@Preview(showBackground = true)
@Composable
private fun OpenCodeActionPillScrollToEndPreview() {
    OpenCodeTheme(darkTheme = false) {
        OpenCodeActionPill(variant = OpenCodeActionPillVariant.ScrollToEnd, onClick = {})
    }
}

@Preview(showBackground = true)
@Composable
private fun OpenCodeActionPillScrollToEndDarkPreview() {
    OpenCodeTheme(darkTheme = true) {
        OpenCodeActionPill(variant = OpenCodeActionPillVariant.ScrollToEnd, onClick = {})
    }
}

@Preview(showBackground = true)
@Composable
private fun OpenCodeActionPillDisabledPreview() {
    OpenCodeTheme(darkTheme = true) {
        OpenCodeActionPill(
            variant = OpenCodeActionPillVariant.ScrollToEnd,
            enabled = false,
            onClick = {},
        )
    }
}
