package dev.opencode.mobile.ui.components

import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import dev.opencode.designsystem.components.lists.DSListGroup
import dev.opencode.mobile.theme.OpenCodeRaisedSurface
import dev.opencode.mobile.theme.OpenCodeTheme
import dev.opencode.mobile.theme.openCodeColor

/** Rows as one block, with a line round it and one between two of them. The Design System library draws it. */
@Composable
fun OpenCodeListGroup(
    itemCount: Int,
    modifier: Modifier = Modifier,
    rowContent: @Composable (Int) -> Unit,
) {
    if (itemCount <= 0) return
    val textColor = openCodeColor("text-strong")
    // A screen reader goes through one group before the next.
    OpenCodeRaisedSurface {
        DSListGroup(modifier.semantics { isTraversalGroup = true }, countsRows = false) {
            repeat(itemCount) { index ->
                row { CompositionLocalProvider(LocalContentColor provides textColor) { rowContent(index) } }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun OpenCodeListGroupPreview() {
    OpenCodeTheme(darkTheme = false) {
        val files = listOf("Sources/App.kt", "README.md", "Tests/AppTest.kt")
        OpenCodeListGroup(itemCount = files.size) { index ->
            OpenCodeListItem(
                title = files[index],
                accessory = OpenCodeListItemAccessory.Disclosure,
            )
        }
    }
}
