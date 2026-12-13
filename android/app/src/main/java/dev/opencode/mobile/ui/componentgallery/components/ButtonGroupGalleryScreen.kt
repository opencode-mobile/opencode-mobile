package dev.opencode.mobile.ui.componentgallery.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.opencode.mobile.theme.openCodeColor
import dev.opencode.mobile.ui.components.OpenCodeButtonGroup
import dev.opencode.mobile.ui.components.OpenCodeButtonGroupItem
import dev.opencode.mobile.ui.components.OpenCodeButtonGroupItemState
import dev.opencode.mobile.ui.components.OpenCodeChoiceBadge
import dev.opencode.mobile.ui.icons.OpenCodeIcons

@Composable
fun ButtonGroupGalleryScreen(modifier: Modifier = Modifier) {
    var enabled by rememberSaveable { mutableStateOf(true) }
    var editing by rememberSaveable { mutableStateOf(false) }
    var lastAction by rememberSaveable { mutableStateOf("None") }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(
            "Related actions in one capsule, such as a sheet header's Edit and Close. Each segment is its own " +
                "button. Active marks the mode it toggles as on.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OpenCodeChoiceBadge(label = "Enabled", selected = enabled, onClick = { enabled = !enabled })
            OpenCodeChoiceBadge(label = "Editing", selected = editing, onClick = { editing = !editing })
        }
        // As in a sheet header: title, then the group.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Filter by project",
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
                color = openCodeColor("text-strong"),
            )
            OpenCodeButtonGroup(
                items =
                    listOf(
                        OpenCodeButtonGroupItem.Text(
                            title = if (editing) "Done" else "Edit",
                            onClick = {
                                editing = !editing
                                lastAction = if (editing) "Edit" else "Done"
                            },
                            state =
                                when {
                                    !enabled && !editing -> OpenCodeButtonGroupItemState.Disabled
                                    editing -> OpenCodeButtonGroupItemState.Active
                                    else -> OpenCodeButtonGroupItemState.Normal
                                },
                        ),
                        OpenCodeButtonGroupItem.Icon(OpenCodeIcons.Close, "Close", onClick = { lastAction = "Close" }),
                    ),
            )
        }
        Text(
            "Last action: $lastAction",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text("States", style = MaterialTheme.typography.labelLarge)
        listOf(
            Triple("Normal", OpenCodeButtonGroupItemState.Normal, "Edit"),
            Triple("Active", OpenCodeButtonGroupItemState.Active, "Done"),
            Triple("Disabled", OpenCodeButtonGroupItemState.Disabled, "Edit"),
        ).forEach { (name, state, title) ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    name,
                    modifier = Modifier.width(72.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OpenCodeButtonGroup(
                    items =
                        listOf(
                            OpenCodeButtonGroupItem.Text(title = title, onClick = {}, state = state),
                            OpenCodeButtonGroupItem.Icon(OpenCodeIcons.Close, "Close", onClick = {}),
                        ),
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Icons",
                modifier = Modifier.width(72.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OpenCodeButtonGroup(
                items =
                    listOf(
                        OpenCodeButtonGroupItem.Icon(OpenCodeIcons.ChevronLeft, "Previous", onClick = {}),
                        OpenCodeButtonGroupItem.Icon(OpenCodeIcons.ChevronRight, "Next", onClick = {}),
                    ),
            )
        }
    }
}
