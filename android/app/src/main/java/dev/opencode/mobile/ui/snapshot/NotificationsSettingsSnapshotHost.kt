package dev.opencode.mobile.ui.snapshot

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.opencode.mobile.R
import dev.opencode.mobile.ui.settings.NotificationsEditServerRow
import dev.opencode.mobile.ui.settings.NotificationsSettingsContent
import dev.opencode.mobile.ui.settings.NotificationsSettingsPreviewData

/** What [NotificationsSettingsSnapshotHost] shows (#1273). */
enum class NotificationsSettingsSnapshot {
    /** Studio Mac 2.4.7 (Needs me, active), Home server 2.4.6 (Off), Build box 2.3.1, Laptop on v1. */
    Mixed,

    /** [Mixed] while the system blocks the app's notifications. */
    PermissionDenied,

    /** Edit server's Notifications row. */
    EditServerRow,
}

/**
 * Offline Notifications screen for on-demand snapshot evidence (#1273). No ViewModel, no network;
 * the fixture servers use documentation hosts.
 */
@Composable
fun NotificationsSettingsSnapshotHost(
    snapshot: NotificationsSettingsSnapshot,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        when (snapshot) {
            NotificationsSettingsSnapshot.Mixed, NotificationsSettingsSnapshot.PermissionDenied ->
                NotificationsSettingsContent(
                    state =
                        NotificationsSettingsPreviewData.mixed(
                            permissionDenied =
                                snapshot == NotificationsSettingsSnapshot.PermissionDenied,
                        ),
                    onNavigateBack = {},
                    onSelect = { _, _ -> },
                    onRetry = {},
                    onCheckAgain = {},
                    onCopyCommand = {},
                    onOpenSystemSettings = {},
                )
            NotificationsSettingsSnapshot.EditServerRow ->
                Column(modifier = Modifier.padding(vertical = 24.dp)) {
                    NotificationsEditServerRow(
                        summary = stringResource(R.string.push_settings_level_needs_me),
                        onClick = {},
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )
                }
        }
    }
}
