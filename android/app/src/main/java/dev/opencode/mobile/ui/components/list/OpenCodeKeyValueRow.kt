package dev.opencode.mobile.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.opencode.designsystem.components.lists.DSKeyValueRow
import dev.opencode.designsystem.components.lists.DSKeyValueRowLayout

enum class OpenCodeKeyValueStyle {
    /** Label and value on one line. */
    Inline,

    /** Label above the value. */
    Stacked,
}

/** Label and value pair used for detail lines and stat cells. The Design System library draws it. */
@Composable
fun OpenCodeKeyValueRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    style: OpenCodeKeyValueStyle = OpenCodeKeyValueStyle.Inline,
) {
    when (style) {
        OpenCodeKeyValueStyle.Inline -> DSKeyValueRow(label, value, modifier, ownPadding = true)
        OpenCodeKeyValueStyle.Stacked ->
            DSKeyValueRow(
                key = label,
                value = value,
                modifier = modifier,
                layout = DSKeyValueRowLayout.stacked,
                keyMaxLines = 1,
                valueMaxLines = 2,
                ownPadding = true,
            )
    }
}
