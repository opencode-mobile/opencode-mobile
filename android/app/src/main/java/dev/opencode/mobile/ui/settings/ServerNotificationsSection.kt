package dev.opencode.mobile.ui.settings

import android.Manifest
import android.os.Build
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.opencode.mobile.R
import dev.opencode.mobile.domain.push.PushLevel
import dev.opencode.mobile.platform.ExternalTarget
import dev.opencode.mobile.platform.LocalExternalOpener
import dev.opencode.mobile.platform.rememberGuardedLauncher
import dev.opencode.mobile.theme.OpenCodeTheme
import dev.opencode.mobile.theme.openCodeColor
import dev.opencode.mobile.ui.components.OpenCodeInlineNotice
import dev.opencode.mobile.ui.components.OpenCodeInlineNoticeAction
import dev.opencode.mobile.ui.components.OpenCodeInlineNoticeTone
import dev.opencode.mobile.ui.components.OpenCodeInlineNoticeVariant
import dev.opencode.mobile.ui.components.OpenCodeListItem
import dev.opencode.mobile.ui.components.OpenCodeListItemStyle
import dev.opencode.mobile.ui.components.OpenCodeSectionHeader
import dev.opencode.mobile.ui.components.OpenCodeSectionHeaderInset
import dev.opencode.mobile.ui.icons.OpenCodeIcons

/**
 * A saved Connection Profile's Notifications setting (#1171), shown as a section of the Edit Server
 * screen like on iOS, and bound to its Screen Model.
 */
@Composable
fun ServerNotificationsSection(
    profileId: String,
    modifier: Modifier = Modifier,
    viewModel: ServerNotificationsViewModel = hiltViewModel(key = "serverNotifications:$profileId"),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val externalOpener = LocalExternalOpener.current
    val permissionLauncher =
        rememberGuardedLauncher(ActivityResultContracts.RequestPermission()) { granted ->
            viewModel.onPermissionResult(granted)
        }
    LaunchedEffect(viewModel, profileId) {
        viewModel.bind(profileId)
        viewModel.events.collect { event ->
            when (event) {
                ServerNotificationsEvent.RequestPermission ->
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        viewModel.onPermissionResult(granted = false)
                    }
            }
        }
    }
    // Back from system settings: the permission may have changed.
    LifecycleResumeEffect(viewModel) {
        viewModel.refresh()
        onPauseOrDispose {}
    }
    ServerNotificationsContent(
        state = state,
        onSelect = viewModel::select,
        onRetry = viewModel::retry,
        onOpenSystemSettings = { externalOpener.open(ExternalTarget.AppNotificationSettings) },
        modifier = modifier,
    )
}

@Composable
fun ServerNotificationsContent(
    state: ServerNotificationsUiState,
    onSelect: (PushLevel) -> Unit,
    onRetry: () -> Unit,
    onOpenSystemSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .testTag("serverNotifications"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column {
            OpenCodeSectionHeader(title = stringResource(R.string.push_settings_title), inset = OpenCodeSectionHeaderInset.Flush)
            // A choice applies when tapped, unlike the fields above that wait for Save.
            Text(
                text = stringResource(R.string.push_settings_footnote),
                style = MaterialTheme.typography.bodySmall,
                color = openCodeColor("text-weak"),
            )
        }
        state.levels.forEach { level ->
            LevelRow(
                level = level,
                selected = level == state.level,
                enabled = state.canChoose,
                onClick = { onSelect(level) },
            )
        }
        if (state.status == ServerNotificationsStatus.Saving) {
            ServerNotificationsSaving()
        } else {
            ServerNotificationsNotice(state.status, onRetry, onOpenSystemSettings)
        }
    }
}

@Composable
private fun ServerNotificationsSaving() {
    Row(
        modifier = Modifier.fillMaxWidth().testTag("serverNotificationsSaving"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(14.dp),
            color = openCodeColor("text-weak"),
            strokeWidth = 2.dp,
        )
        Text(
            text = stringResource(R.string.push_settings_saving),
            style = MaterialTheme.typography.bodySmall,
            color = openCodeColor("text-weak"),
        )
    }
}

@Composable
private fun ServerNotificationsNotice(
    status: ServerNotificationsStatus,
    onRetry: () -> Unit,
    onOpenSystemSettings: () -> Unit,
) {
    val retry = OpenCodeInlineNoticeAction(stringResource(R.string.common_retry), onRetry)
    val (message, action, tone) =
        when (status) {
            ServerNotificationsStatus.Loading, ServerNotificationsStatus.Saving, ServerNotificationsStatus.Ready -> return
            ServerNotificationsStatus.Unavailable ->
                Triple(stringResource(R.string.push_settings_status_unavailable), null, OpenCodeInlineNoticeTone.Neutral)
            ServerNotificationsStatus.RequiresV2 ->
                Triple(stringResource(R.string.push_settings_status_requires_v2), null, OpenCodeInlineNoticeTone.Neutral)
            ServerNotificationsStatus.PermissionDenied ->
                Triple(
                    stringResource(R.string.push_settings_status_permission_denied),
                    OpenCodeInlineNoticeAction(stringResource(R.string.dictation_action_open_settings), onOpenSystemSettings),
                    OpenCodeInlineNoticeTone.Error,
                )
            // Core push needs opencode 2.4.5 or newer (anomalyco/opencode#68153). No action, as on iOS:
            // the kept level registers on the next refresh, or when the user picks a level again.
            ServerNotificationsStatus.ServerUpdateNeeded ->
                Triple(stringResource(R.string.push_settings_status_update_server), null, OpenCodeInlineNoticeTone.Neutral)
            ServerNotificationsStatus.Failed ->
                Triple(stringResource(R.string.push_settings_status_retry_later), retry, OpenCodeInlineNoticeTone.Error)
        }
    OpenCodeInlineNotice(
        message = message,
        tone = tone,
        variant = OpenCodeInlineNoticeVariant.Banner,
        action = action,
        modifier = Modifier.fillMaxWidth().testTag("serverNotificationsNotice"),
    )
}

@Composable
private fun LevelRow(
    level: PushLevel,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val (title, subtitle) =
        when (level) {
            PushLevel.Off -> R.string.push_settings_level_off to R.string.push_settings_level_off_subtitle
            PushLevel.NeedsMe -> R.string.push_settings_level_needs_me to R.string.push_settings_level_needs_me_subtitle
            PushLevel.Everything -> R.string.push_settings_level_everything to R.string.push_settings_level_everything_subtitle
        }
    OpenCodeListItem(
        title = stringResource(title),
        subtitle = stringResource(subtitle),
        style = OpenCodeListItemStyle.Card,
        enabled = enabled,
        onClick = onClick,
        // The row carries the radio-button role and selected state; the icon stays silent.
        choiceSelected = selected,
        trailing = {
            Icon(
                imageVector = if (selected) OpenCodeIcons.RadioButtonChecked else OpenCodeIcons.RadioButtonUnchecked,
                contentDescription = null,
                tint = if (enabled) openCodeColor("text-base") else openCodeColor("text-weaker"),
            )
        },
        modifier = Modifier.testTag("notificationsLevel_${level.name}"),
    )
}

@Preview(showBackground = true)
@Composable
private fun ServerNotificationsReadyPreview() {
    OpenCodeTheme {
        ServerNotificationsContent(
            state = ServerNotificationsUiState("Studio", PushLevel.NeedsMe, ServerNotificationsStatus.Ready),
            onSelect = {},
            onRetry = {},
            onOpenSystemSettings = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun ServerNotificationsSavingPreview() {
    OpenCodeTheme {
        ServerNotificationsContent(
            state = ServerNotificationsUiState("Studio", PushLevel.Everything, ServerNotificationsStatus.Saving),
            onSelect = {},
            onRetry = {},
            onOpenSystemSettings = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun ServerNotificationsUnavailablePreview() {
    OpenCodeTheme {
        ServerNotificationsContent(
            state = ServerNotificationsUiState("Studio", PushLevel.Off, ServerNotificationsStatus.Unavailable),
            onSelect = {},
            onRetry = {},
            onOpenSystemSettings = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun ServerNotificationsServerUpdateNeededPreview() {
    OpenCodeTheme {
        ServerNotificationsContent(
            state = ServerNotificationsUiState("Studio", PushLevel.NeedsMe, ServerNotificationsStatus.ServerUpdateNeeded),
            onSelect = {},
            onRetry = {},
            onOpenSystemSettings = {},
        )
    }
}
