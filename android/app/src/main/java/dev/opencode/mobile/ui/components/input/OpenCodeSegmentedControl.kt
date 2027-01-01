package dev.opencode.mobile.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.inputs.DSSegment
import dev.opencode.designsystem.components.inputs.DSSegmentedControl
import dev.opencode.designsystem.components.inputs.DSSegmentedControlWidth
import dev.opencode.mobile.R
import dev.opencode.mobile.theme.OpenCodeTheme
import dev.opencode.mobile.theme.openCodeColor

/** One choice in an [OpenCodeSegmentedControl]; [testTag] tags its segment for UI tests. */
data class OpenCodeSegmentedControlOption<ID>(
    val id: ID,
    val title: String,
    val testTag: String? = null,
    val count: Int? = null,
    val unseen: Boolean = false,
)

/**
 * A short, exclusive choice drawn as equal-width segments in one track, such as the Appearance
 * mode or a server's notification level. The selected segment is raised and slides to a new
 * choice. Tapping the selected one does nothing. The Design System library draws it.
 */
@Composable
fun <ID> OpenCodeSegmentedControl(
    options: List<OpenCodeSegmentedControlOption<ID>>,
    selection: ID,
    onSelect: (ID) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    if (options.isEmpty()) return
    val unseen = stringResource(R.string.component_filter_tabs_unseen)
    val selected = options.indexOfFirst { it.id == selection }
    // The app's segments show no focus ring, only the ripple's own look of a focus.
    OpenCodeLibraryPress(ring = { shape, takes -> Modifier.clip(shape).openCodeControl(takes) }) {
        DSSegmentedControl(
            segments =
                options.map {
                    DSSegment(it.title, count = it.count, unseen = it.unseen, unseenLabel = unseen, identifier = it.testTag)
                },
            selected = selected,
            onSelect = { if (it != selected) onSelect(options[it].id) },
            modifier = modifier,
            width = DSSegmentedControlWidth.fill,
            enabled = enabled,
            segmentRole = Role.Button,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun OpenCodeSegmentedControlPreview() {
    OpenCodeTheme(darkTheme = true) {
        Box(Modifier.background(openCodeColor("background-base")).padding(16.dp)) {
            OpenCodeSegmentedControl(
                options =
                    listOf(
                        OpenCodeSegmentedControlOption("off", "Off"),
                        OpenCodeSegmentedControlOption("needs", "Needs me"),
                        OpenCodeSegmentedControlOption("all", "Everything"),
                    ),
                selection = "all",
                onSelect = {},
            )
        }
    }
}
