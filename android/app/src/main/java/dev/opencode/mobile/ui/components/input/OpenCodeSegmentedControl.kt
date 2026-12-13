package dev.opencode.mobile.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.opencode.mobile.theme.LocalOpenCodeDarkTheme
import dev.opencode.mobile.theme.OpenCodeSmallShape
import dev.opencode.mobile.theme.OpenCodeTheme
import dev.opencode.mobile.theme.openCodeColor

/** One option of an [OpenCodeSegmentedControl]. */
data class OpenCodeSegment<T>(
    val value: T,
    val title: String,
    val testTag: String? = null,
)

/**
 * A full-width switch between two or three exclusive options, such as Password / Pairing code or
 * Letter / Emoji. The selected segment is a raised pill; each segment is a tab for accessibility.
 */
@Composable
fun <T> OpenCodeSegmentedControl(
    segments: List<OpenCodeSegment<T>>,
    selected: T,
    onSelected: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val isDark = LocalOpenCodeDarkTheme.current
    val track = openCodeColor("surface-raised-base")
    val selectedFill = if (isDark) openCodeColor("text-strong") else openCodeColor("surface-base")
    val selectedText = if (isDark) openCodeColor("background-base") else openCodeColor("text-strong")
    val unselectedText = openCodeColor("text-base")
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .height(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(track)
                .padding(2.dp)
                .selectableGroup(),
    ) {
        segments.forEach { segment ->
            val isSelected = segment.value == selected
            Box(
                modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(OpenCodeSmallShape)
                        .background(if (isSelected) selectedFill else Color.Transparent)
                        .clickable(
                            enabled = enabled,
                            role = Role.Tab,
                            onClick = { onSelected(segment.value) },
                        ).semantics { this.selected = isSelected }
                        .then(segment.testTag?.let { Modifier.testTag(it) } ?: Modifier),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = segment.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isSelected) selectedText else unselectedText,
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun OpenCodeSegmentedControlPreview() {
    OpenCodeTheme(darkTheme = false) {
        OpenCodeSegmentedControl(
            segments = listOf(OpenCodeSegment(0, "Letter"), OpenCodeSegment(1, "Emoji")),
            selected = 0,
            onSelected = {},
            modifier = Modifier.padding(16.dp),
        )
    }
}
