package dev.opencode.mobile.ui.componentgallery.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.opencode.mobile.R
import dev.opencode.mobile.domain.preferences.AppearanceMode
import dev.opencode.mobile.theme.openCodeColor
import dev.opencode.mobile.ui.components.OpenCodeSegmentedControl
import dev.opencode.mobile.ui.components.OpenCodeSegmentedControlOption

@Composable
fun SegmentedControlGalleryScreen(modifier: Modifier = Modifier) {
    var mode by rememberSaveable { mutableStateOf(AppearanceMode.System) }
    var showingDone by rememberSaveable { mutableStateOf(false) }
    var unseen by rememberSaveable { mutableStateOf(true) }
    val options =
        listOf(
            OpenCodeSegmentedControlOption(AppearanceMode.System, stringResource(R.string.appearance_mode_system)),
            OpenCodeSegmentedControlOption(AppearanceMode.Light, stringResource(R.string.appearance_mode_light)),
            OpenCodeSegmentedControlOption(AppearanceMode.Dark, stringResource(R.string.appearance_mode_dark)),
        )
    Column(
        modifier = modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OpenCodeSegmentedControl(options = options, selection = mode, onSelect = { mode = it })
        Text(
            text =
                stringResource(
                    when (mode) {
                        AppearanceMode.System -> R.string.appearance_mode_note_system
                        AppearanceMode.Light -> R.string.appearance_mode_note_light
                        AppearanceMode.Dark -> R.string.appearance_mode_note_dark
                    },
                ),
            style = MaterialTheme.typography.bodySmall,
            color = openCodeColor("text-weak"),
        )
        OpenCodeSegmentedControl(
            options =
                listOf(
                    OpenCodeSegmentedControlOption(false, "Running", count = 2),
                    OpenCodeSegmentedControlOption(true, "Done", count = 12, unseen = unseen),
                ),
            selection = showingDone,
            onSelect = {
                showingDone = it
                unseen = false
            },
        )
        Text(
            text = "Disabled",
            style = MaterialTheme.typography.bodySmall,
            color = openCodeColor("text-weak"),
        )
        OpenCodeSegmentedControl(options = options, selection = mode, onSelect = {}, enabled = false)
    }
}
