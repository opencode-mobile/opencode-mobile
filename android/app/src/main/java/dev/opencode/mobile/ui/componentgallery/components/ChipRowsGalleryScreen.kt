package dev.opencode.mobile.ui.componentgallery.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.opencode.mobile.theme.LetterAccent
import dev.opencode.mobile.ui.components.OpenCodeChipRows
import dev.opencode.mobile.ui.components.OpenCodeChoiceBadge
import dev.opencode.mobile.ui.components.OpenCodeMenuChip
import dev.opencode.mobile.ui.components.OpenCodeMenuChipLeading
import dev.opencode.mobile.ui.components.OpenCodeMenuChipVariant
import dev.opencode.mobile.ui.components.bleedHorizontally
import dev.opencode.mobile.ui.icons.OpenCodeIcons

internal val chipRowsGalleryProjects =
    listOf(
        "acme-invoices" to LetterAccent.Cyan,
        "billing-service" to LetterAccent.Violet,
        "docs" to LetterAccent.Amber,
        "mobile-app" to LetterAccent.Blue,
        "infra" to LetterAccent.Green,
        "design-tokens" to LetterAccent.Rose,
        "search-indexer-with-a-long-name" to LetterAccent.Lime,
        "api" to LetterAccent.Red,
        "website" to LetterAccent.Violet,
    )

@Composable
fun ChipRowsGalleryScreen(modifier: Modifier = Modifier) {
    var many by rememberSaveable { mutableStateOf(true) }
    var selectedIndex by rememberSaveable { mutableIntStateOf(0) }
    val projects = if (many) chipRowsGalleryProjects else chipRowsGalleryProjects.take(3)
    val selected = selectedIndex.coerceAtMost(projects.size)

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(text = "Project filter", style = MaterialTheme.typography.titleMedium)
        Text(
            text = "Two rows split evenly, scrolling sideways together; the selected chip scrolls into view.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OpenCodeChoiceBadge(label = if (many) "10 items" else "4 items", selected = many, onClick = { many = !many })
        // The rows bring their own 16 dp edge, so they reach the screen edges.
        OpenCodeChipRows(selectedIndex = selected, modifier = Modifier.fillMaxWidth().bleedHorizontally(16.dp)) {
            OpenCodeMenuChip(
                title = "All",
                onClick = { selectedIndex = 0 },
                leading = OpenCodeMenuChipLeading.Icon(OpenCodeIcons.Widgets),
                selected = selected == 0,
                variant = OpenCodeMenuChipVariant.Choice,
            )
            projects.forEachIndexed { index, (title, accent) ->
                OpenCodeMenuChip(
                    title = title,
                    onClick = { selectedIndex = index + 1 },
                    leading = OpenCodeMenuChipLeading.Letter(title.first().uppercaseChar(), accent),
                    selected = selected == index + 1,
                    variant = OpenCodeMenuChipVariant.Choice,
                )
            }
        }
    }
}
