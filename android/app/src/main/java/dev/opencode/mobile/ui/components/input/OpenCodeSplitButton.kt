package dev.opencode.mobile.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import dev.opencode.designsystem.components.actions.DSSplitButton
import dev.opencode.designsystem.components.actions.DSSplitButtonEmphasis
import dev.opencode.designsystem.components.actions.DSSplitButtonSize
import dev.opencode.mobile.theme.OpenCodeTheme

/**
 * A compact text button with a menu half: the [title] segment runs [onClick] in one tap, the
 * narrow ▾ segment runs [onMenu]. Long-press (or a secondary click) on the title segment runs
 * [onMenu] too. Both halves match [OpenCodeButtonVariant.CompactText] in height, fill and type,
 * joined by a 2 dp gap. Screen readers get two buttons: [title] (with [menuContentDescription]
 * as its long-press action) and [menuContentDescription].
 *
 * A focus requester in [modifier] focuses the title segment. The Design System library draws it, with
 * [contrast] High, Low or Accent. While [loading] a spinner stands in place of the title, which keeps
 * its room, and neither half takes a tap.
 */
@Composable
fun OpenCodeSplitButton(
    title: String,
    menuContentDescription: String,
    onClick: () -> Unit,
    onMenu: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contrast: OpenCodeButtonContrast = OpenCodeButtonContrast.High,
    loading: Boolean = false,
) {
    OpenCodeLibraryPress {
        DSSplitButton(
            label = title,
            onClick = onClick,
            menuLabel = menuContentDescription,
            onMenuClick = onMenu,
            modifier = modifier,
            emphasis =
                when (contrast) {
                    OpenCodeButtonContrast.High -> DSSplitButtonEmphasis.primary
                    OpenCodeButtonContrast.Accent -> DSSplitButtonEmphasis.accent
                    // The library has no red and no bare one, and neither has the app.
                    OpenCodeButtonContrast.Low,
                    OpenCodeButtonContrast.Quiet,
                    OpenCodeButtonContrast.Destructive,
                    OpenCodeButtonContrast.Text,
                    -> DSSplitButtonEmphasis.secondary
                },
            enabled = enabled,
            size = DSSplitButtonSize.medium,
            longPress = true,
            loading = loading,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun OpenCodeSplitButtonLowPreview() {
    OpenCodeTheme(darkTheme = false) {
        OpenCodeSplitButton(
            title = "Deny",
            menuContentDescription = "More deny options",
            contrast = OpenCodeButtonContrast.Low,
            onClick = {},
            onMenu = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun OpenCodeSplitButtonHighDarkPreview() {
    OpenCodeTheme(darkTheme = true) {
        OpenCodeSplitButton(
            title = "Deny",
            menuContentDescription = "More deny options",
            onClick = {},
            onMenu = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun OpenCodeSplitButtonDisabledPreview() {
    OpenCodeTheme(darkTheme = false) {
        OpenCodeSplitButton(
            title = "Deny",
            menuContentDescription = "More deny options",
            enabled = false,
            contrast = OpenCodeButtonContrast.Low,
            onClick = {},
            onMenu = {},
        )
    }
}
