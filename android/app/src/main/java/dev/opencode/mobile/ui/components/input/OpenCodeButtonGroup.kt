package dev.opencode.mobile.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.opencode.mobile.theme.OpenCodeTheme
import dev.opencode.mobile.theme.openCodeColor
import dev.opencode.mobile.ui.icons.OpenCodeIcons

internal val OpenCodeButtonGroupHeight = 40.dp
private val OpenCodeButtonGroupIconSegmentWidth = 40.dp
private val OpenCodeButtonGroupTextHorizontalPadding = 14.dp
private val OpenCodeButtonGroupDividerInset = 10.dp
private val OpenCodeButtonGroupIconSize = 18.dp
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
 * screen readers. 40 dp tall, matching a medium [OpenCodeButton].
 */
@Composable
fun OpenCodeButtonGroup(
    items: List<OpenCodeButtonGroupItem>,
    modifier: Modifier = Modifier,
) {
    val divider = MaterialTheme.colorScheme.outlineVariant
    Surface(
        modifier = modifier.height(OpenCodeButtonGroupHeight),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(OpenCodeButtonBorderWidth, divider),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            items.forEachIndexed { index, item ->
                if (index > 0) {
                    Box(
                        Modifier
                            .width(OpenCodeButtonBorderWidth)
                            .fillMaxHeight()
                            .padding(vertical = OpenCodeButtonGroupDividerInset)
                            .background(divider),
                    )
                }
                OpenCodeButtonGroupSegment(item)
            }
        }
    }
}

@Composable
private fun OpenCodeButtonGroupSegment(item: OpenCodeButtonGroupItem) {
    val enabled = item.state != OpenCodeButtonGroupItemState.Disabled
    val targetContent =
        when (item.state) {
            OpenCodeButtonGroupItemState.Normal -> MaterialTheme.colorScheme.onSurface
            OpenCodeButtonGroupItemState.Active -> openCodeColor("text-interactive-base")
            OpenCodeButtonGroupItemState.Disabled -> openCodeColor("text-weak")
        }
    val content by animateColorAsState(targetContent, label = "OpenCodeButtonGroup segment content")
    val active = item.state == OpenCodeButtonGroupItemState.Active
    val label =
        when (item) {
            is OpenCodeButtonGroupItem.Icon -> item.contentDescription
            is OpenCodeButtonGroupItem.Text -> null
        }
    Box(
        modifier =
            Modifier
                .fillMaxHeight()
                .let { if (item is OpenCodeButtonGroupItem.Icon) it.width(OpenCodeButtonGroupIconSegmentWidth) else it }
                .openCodeFocusRing(OpenCodeButtonGroupSegmentFocusShape, enabled)
                .clickable(enabled = enabled, role = Role.Button, onClick = item.onClick)
                .semantics {
                    selected = active
                    label?.let { contentDescription = it }
                }.let { modifier -> item.testTag?.let { modifier.testTag(it) } ?: modifier },
        contentAlignment = Alignment.Center,
    ) {
        when (item) {
            is OpenCodeButtonGroupItem.Text ->
                Text(
                    text = item.title,
                    modifier = Modifier.padding(horizontal = OpenCodeButtonGroupTextHorizontalPadding),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (active) FontWeight.SemiBold else null,
                    color = content,
                    maxLines = 1,
                    overflow = TextOverflow.Clip,
                )
            is OpenCodeButtonGroupItem.Icon ->
                Icon(
                    imageVector = item.imageVector,
                    contentDescription = null,
                    modifier = Modifier.size(OpenCodeButtonGroupIconSize),
                    tint = content,
                )
        }
    }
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
