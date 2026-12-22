package dev.opencode.mobile.ui.componentgallery.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.opencode.mobile.ui.components.OpenCodeAnchoredOverflowHost
import dev.opencode.mobile.ui.components.OpenCodeAnchoredOverflowPlacement
import dev.opencode.mobile.ui.components.OpenCodeButton
import dev.opencode.mobile.ui.components.OpenCodeButtonContrast
import dev.opencode.mobile.ui.components.OpenCodeButtonVariant
import dev.opencode.mobile.ui.components.OpenCodeChoiceBadge
import dev.opencode.mobile.ui.components.OpenCodeOverflowMenuEntry
import dev.opencode.mobile.ui.components.OpenCodeOverflowMenuEntryTrailing
import dev.opencode.mobile.ui.components.OpenCodeTopBar
import dev.opencode.mobile.ui.components.OpenCodeTopBarAction
import dev.opencode.mobile.ui.components.OpenCodeTopBarLeading
import dev.opencode.mobile.ui.components.OpenCodeTopBarOverflowHost
import dev.opencode.mobile.ui.icons.OpenCodeIcons

@Composable
fun OverflowMenuGalleryScreen(modifier: Modifier = Modifier) {
    var menuExpanded by rememberSaveable { mutableStateOf(false) }
    var anchoredExpanded by rememberSaveable { mutableStateOf(false) }
    var endAnchoredExpanded by rememberSaveable { mutableStateOf(false) }
    var entriesEnabled by rememberSaveable { mutableStateOf(true) }
    var selectionRowsEnabled by rememberSaveable { mutableStateOf(false) }
    var showDestructive by rememberSaveable { mutableStateOf(false) }
    var showDivider by rememberSaveable { mutableStateOf(false) }
    var showHeadings by rememberSaveable { mutableStateOf(false) }
    var itemCount by rememberSaveable { mutableStateOf(2) }

    val entries =
        overflowMenuGalleryEntries(
            enabled = entriesEnabled,
            selectionRows = selectionRowsEnabled,
            destructive = showDestructive,
            divider = showDivider,
            itemCount = itemCount,
            headings = showHeadings,
            onClick = { menuExpanded = false },
        )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = "Overflow menu",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )

            ControlGroup(title = "State") {
                OpenCodeChoiceBadge(
                    label = "Entries enabled",
                    selected = entriesEnabled,
                    onClick = { entriesEnabled = !entriesEnabled },
                )
                OpenCodeChoiceBadge(
                    label = "Selection rows",
                    selected = selectionRowsEnabled,
                    onClick = { selectionRowsEnabled = !selectionRowsEnabled },
                )
                OpenCodeChoiceBadge(
                    label = "Destructive",
                    selected = showDestructive,
                    onClick = { showDestructive = !showDestructive },
                )
                OpenCodeChoiceBadge(
                    label = "Divider",
                    selected = showDivider,
                    onClick = { showDivider = !showDivider },
                )
                OpenCodeChoiceBadge(
                    label = "Headings & trailing",
                    selected = showHeadings,
                    onClick = { showHeadings = !showHeadings },
                )
            }

            ControlGroup(title = "Entry count") {
                listOf(2, 3, 4).forEach { count ->
                    OpenCodeChoiceBadge(
                        label = count.toString(),
                        selected = itemCount == count,
                        onClick = { itemCount = count },
                    )
                }
            }

            Text(
                text =
                    "Use the overflow icon in the live top bar preview, or the + button for the anchored " +
                        "menu. Switch controls to review enabled, disabled, and aligned selection states.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        OpenCodeTopBarOverflowHost(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false },
            entries = entries,
        ) {
            OpenCodeTopBar(
                title = "Session",
                leading = OpenCodeTopBarLeading.Back(onClick = {}),
                actions =
                    listOf(
                        OpenCodeTopBarAction.Icon(
                            imageVector = OpenCodeIcons.MoreVert,
                            contentDescription = "More options",
                            onClick = { menuExpanded = true },
                        ),
                    ),
                showDivider = true,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            OpenCodeAnchoredOverflowHost(
                expanded = anchoredExpanded,
                onDismissRequest = { anchoredExpanded = false },
                entries = entries.map { it.copy(onClick = { anchoredExpanded = false }) },
            ) {
                OpenCodeButton(
                    variant = OpenCodeButtonVariant.IconCircle(OpenCodeIcons.Add, "Add attachment"),
                    contrast = OpenCodeButtonContrast.Low,
                    onClick = { anchoredExpanded = true },
                )
            }
            // A More button at the end of a row: the menu hangs below it from the end edge.
            OpenCodeAnchoredOverflowHost(
                expanded = endAnchoredExpanded,
                onDismissRequest = { endAnchoredExpanded = false },
                entries = entries.map { it.copy(onClick = { endAnchoredExpanded = false }) },
                placement = OpenCodeAnchoredOverflowPlacement.BelowEnd,
            ) {
                OpenCodeButton(
                    variant = OpenCodeButtonVariant.IconCircle(OpenCodeIcons.MoreVert, "More options"),
                    contrast = OpenCodeButtonContrast.Text,
                    onClick = { endAnchoredExpanded = true },
                )
            }
        }
    }
}

@Composable
private fun ControlGroup(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(text = title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            content()
        }
    }
}

/**
 * The menu's sample entries; shared with the debug Component Capture registry. [itemCount] counts the
 * plain entries; [reason] adds the disabled entry with its reason, [textOnly] drops the icons, and
 * [headings] groups the entries under headings with trailing details.
 */
internal fun overflowMenuGalleryEntries(
    enabled: Boolean,
    selectionRows: Boolean,
    destructive: Boolean,
    divider: Boolean,
    itemCount: Int,
    onClick: () -> Unit,
    reason: Boolean = true,
    textOnly: Boolean = false,
    headings: Boolean = false,
): List<OpenCodeOverflowMenuEntry> =
    buildList {
        if (headings) {
            add(
                OpenCodeOverflowMenuEntry(
                    title = "Start a new session",
                    icon = OpenCodeIcons.Add,
                    enabled = enabled,
                    heading = "Session",
                    trailing = OpenCodeOverflowMenuEntryTrailing.Shortcut("/new"),
                    onClick = onClick,
                ),
            )
        }
        add(
            OpenCodeOverflowMenuEntry(
                title = "Session context",
                icon = if (selectionRows) OpenCodeIcons.Check else OpenCodeIcons.Architecture,
                enabled = enabled,
                accessibilityLabel = if (selectionRows) "Session context, selected" else null,
                heading = if (headings) "Inspect" else null,
                trailing = if (headings) OpenCodeOverflowMenuEntryTrailing.Count(3, "3 uncommitted files") else null,
                onClick = onClick,
            ),
        )
        if (reason) {
            add(
                OpenCodeOverflowMenuEntry(
                    title = "Move to worktree\u2026",
                    icon = OpenCodeIcons.CallSplit,
                    enabled = false,
                    subtitle = "Needs an opencode v2 server",
                    onClick = onClick,
                ),
            )
        }
        add(
            OpenCodeOverflowMenuEntry(
                title = "Copy session ID",
                icon = if (selectionRows) null else OpenCodeIcons.ContentCopy,
                enabled = enabled,
                dividerAbove = divider,
                onClick = onClick,
            ),
        )
        if (itemCount >= 3) {
            add(
                OpenCodeOverflowMenuEntry(
                    title = "Settings",
                    icon = OpenCodeIcons.Settings,
                    enabled = enabled,
                    onClick = onClick,
                ),
            )
        }
        if (itemCount >= 4) {
            add(
                OpenCodeOverflowMenuEntry(
                    title = "Search",
                    icon = OpenCodeIcons.Search,
                    enabled = enabled,
                    onClick = onClick,
                ),
            )
        }
        if (destructive) {
            add(
                OpenCodeOverflowMenuEntry(
                    title = "Delete",
                    icon = OpenCodeIcons.Close,
                    enabled = enabled,
                    destructive = true,
                    onClick = onClick,
                ),
            )
        }
    }.map { if (textOnly) it.copy(icon = null) else it }
