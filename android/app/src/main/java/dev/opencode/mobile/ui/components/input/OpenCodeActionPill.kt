package dev.opencode.mobile.ui.components

import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.actions.DSFloatingActionButton
import dev.opencode.designsystem.components.actions.DSFloatingActionButtonLabel
import dev.opencode.designsystem.components.actions.DSFloatingActionButtonSize
import dev.opencode.designsystem.components.actions.LocalDSFloatingActionButtonPadY
import dev.opencode.designsystem.spec.DSFloatingActionButtonLook
import dev.opencode.mobile.R
import dev.opencode.mobile.theme.OpenCodeFloatingGround
import dev.opencode.mobile.theme.OpenCodeTheme
import dev.opencode.mobile.ui.icons.OpenCodeIcons
import dev.opencode.mobile.ui.icons.requiredGlyph

private val ActionPillPaddingVertical = 8.dp
private val ActionPillMinHeight = 36.dp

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
    // It has no focus ring, only the layer of the ripple, which is in the colour of its own words.
    val ink = MaterialTheme.colorScheme.onSurface
    // Material tints what has the page's own colour, and a disabled pill, which is see-through, has another.
    val fill = OpenCodeFloatingPillStyle.fill()
    OpenCodeFloatingGround(if (enabled) null else fill) {
        OpenCodeLibraryPress(ring = { _, _ -> Modifier }, before = { shape, _ -> Modifier.clip(shape) }, ink = ink, lineOver = true, cutsInk = true) {
            CompositionLocalProvider(LocalDSFloatingActionButtonPadY provides ActionPillPaddingVertical) {
                DSFloatingActionButton(
                    glyph = icon.requiredGlyph,
                    labelContent = label,
                    onClick = onClick,
                    modifier =
                        modifier
                            .defaultMinSize(minHeight = ActionPillMinHeight)
                            .semantics { contentDescription = label }
                            .openCodeControl(enabled)
                            .minimumInteractiveComponentSize(),
                    size = DSFloatingActionButtonSize.small,
                    label = DSFloatingActionButtonLabel.extended,
                    enabled = enabled,
                    look = DSFloatingActionButtonLook.quiet,
                    role = null,
                    startsWords = true,
                )
            }
        }
    }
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
