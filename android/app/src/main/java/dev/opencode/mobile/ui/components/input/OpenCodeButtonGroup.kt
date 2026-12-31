package dev.opencode.mobile.ui.components

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.actions.DSButtonGroup
import dev.opencode.designsystem.components.actions.DSButtonGroupItem
import dev.opencode.designsystem.components.actions.DSButtonWords
import dev.opencode.designsystem.spec.DSButtonGroupLook
import dev.opencode.mobile.theme.OpenCodeTheme
import dev.opencode.mobile.ui.icons.OpenCodeIcons
import dev.opencode.mobile.ui.icons.libraryGlyph

internal val OpenCodeButtonGroupHeight = 40.dp
private val OpenCodeButtonGroupSegmentFocusShape = RoundedCornerShape(OpenCodeButtonGroupHeight / 2)

/** One segment of an [OpenCodeButtonGroup]. */
sealed interface OpenCodeButtonGroupItem {
    val onClick: () -> Unit
    val state: OpenCodeButtonGroupItemState
    val testTag: String?

    /** A short word, such as Edit or Done. */
    data class Text(
        val title: String,
        override val onClick: () -> Unit,
        override val state: OpenCodeButtonGroupItemState = OpenCodeButtonGroupItemState.Normal,
        override val testTag: String? = null,
    ) : OpenCodeButtonGroupItem

    /** A catalog icon, such as Close. */
    data class Icon(
        val imageVector: ImageVector,
        val contentDescription: String,
        override val onClick: () -> Unit,
        override val state: OpenCodeButtonGroupItemState = OpenCodeButtonGroupItemState.Normal,
        override val testTag: String? = null,
    ) : OpenCodeButtonGroupItem
}

enum class OpenCodeButtonGroupItemState {
    Normal,

    /** The mode this item toggles is on (Done while editing): accent label. */
    Active,

    /** Stays visible at reduced emphasis and ignores taps. */
    Disabled,
}

/**
 * Two or more related low-contrast actions joined in one capsule, separated by hairlines, such
 * as a sheet header's Edit | Close. Each segment is its own button for taps, keyboard focus and
 * screen readers. 40 dp tall, matching a medium [OpenCodeButton]. The Design System library draws it.
 */
@Composable
fun OpenCodeButtonGroup(
    items: List<OpenCodeButtonGroupItem>,
    modifier: Modifier = Modifier,
) {
    // The ripple of a segment is in the colour of what stands on the capsule.
    CompositionLocalProvider(LocalContentColor provides contentColorFor(MaterialTheme.colorScheme.surfaceVariant)) {
        OpenCodeLibraryPress(ring = { _, enabled -> Modifier.openCodeFocusRing(OpenCodeButtonGroupSegmentFocusShape, enabled) }) {
            DSButtonGroup(
                buttons = items.map { it.libraryItem() },
                modifier = modifier.height(OpenCodeButtonGroupHeight),
                look = DSButtonGroupLook.joined,
            )
        }
    }
}

private fun OpenCodeButtonGroupItem.libraryItem(): DSButtonGroupItem {
    val icon = this as? OpenCodeButtonGroupItem.Icon
    return DSButtonGroupItem(
        label =
            when (this) {
                is OpenCodeButtonGroupItem.Icon -> contentDescription
                is OpenCodeButtonGroupItem.Text -> title
            },
        onClick = onClick,
        leadingIcon = icon?.imageVector?.libraryGlyph,
        enabled = state != OpenCodeButtonGroupItemState.Disabled,
        words = if (icon == null) DSButtonWords.shown else DSButtonWords.hidden,
        active = state == OpenCodeButtonGroupItemState.Active,
        modifier = testTag?.let { Modifier.testTag(it) } ?: Modifier,
    )
}

@Preview(showBackground = true)
@Composable
private fun OpenCodeButtonGroupPreview() {
    OpenCodeTheme(darkTheme = false) {
        OpenCodeButtonGroup(
            items =
                listOf(
                    OpenCodeButtonGroupItem.Text(title = "Edit", onClick = {}),
                    OpenCodeButtonGroupItem.Icon(OpenCodeIcons.Close, "Close", onClick = {}),
                ),
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun OpenCodeButtonGroupActiveDarkPreview() {
    OpenCodeTheme(darkTheme = true) {
        OpenCodeButtonGroup(
            items =
                listOf(
                    OpenCodeButtonGroupItem.Text(title = "Done", onClick = {}, state = OpenCodeButtonGroupItemState.Active),
                    OpenCodeButtonGroupItem.Icon(OpenCodeIcons.Close, "Close", onClick = {}),
                ),
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun OpenCodeButtonGroupDisabledPreview() {
    OpenCodeTheme(darkTheme = false) {
        OpenCodeButtonGroup(
            items =
                listOf(
                    OpenCodeButtonGroupItem.Text(title = "Edit", onClick = {}, state = OpenCodeButtonGroupItemState.Disabled),
                    OpenCodeButtonGroupItem.Icon(OpenCodeIcons.Close, "Close", onClick = {}),
                ),
        )
    }
}
