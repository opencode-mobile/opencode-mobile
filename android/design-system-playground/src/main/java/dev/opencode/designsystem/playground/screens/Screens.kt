package dev.opencode.designsystem.playground.screens

import androidx.compose.runtime.Composable
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.components.primitives.DSTextTone
import dev.opencode.designsystem.playground.LinkRow
import dev.opencode.designsystem.playground.PageColumn
import dev.opencode.designsystem.playground.PlaygroundPage

/** A sample screen composed only of library components. Opens as `screen:<id>`. */
class SampleScreen(
    val id: String,
    val title: String,
    val summary: String,
    val content: @Composable () -> Unit,
)

/** Add a sample screen here; keep each one's code in its own file in this folder. */
val SampleScreens: List<SampleScreen> =
    listOf(
        SampleScreen("placeholder", "Placeholder", "Planned: whole screens built from the components") {
            PageColumn { DSText("Sample screens come once more components are built.", tone = DSTextTone.muted) }
        },
    )

@Composable
fun ScreensList(open: (PlaygroundPage) -> Unit) {
    PageColumn {
        SampleScreens.forEach { screen -> LinkRow(screen.title, screen.summary) { open(PlaygroundPage.Screen(screen.id)) } }
    }
}

@Composable
fun ScreenPage(id: String) {
    val screen = SampleScreens.firstOrNull { it.id == id }
    if (screen == null) PageColumn { DSText("No sample screen \"$id\".") } else screen.content()
}
