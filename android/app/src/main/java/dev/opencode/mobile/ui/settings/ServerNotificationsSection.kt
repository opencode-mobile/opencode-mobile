package dev.opencode.mobile.ui.settings

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.opencode.mobile.R
import dev.opencode.mobile.domain.push.PushDeepLinks
import dev.opencode.mobile.domain.push.PushLevel
import dev.opencode.mobile.theme.OpenCodeTheme
import dev.opencode.mobile.theme.openCodeColor
import dev.opencode.mobile.ui.components.OpenCodeInlineNotice
import dev.opencode.mobile.ui.components.OpenCodeInlineNoticeAction
import dev.opencode.mobile.ui.components.OpenCodeInlineNoticeTone
import dev.opencode.mobile.ui.components.OpenCodeInlineNoticeVariant
import dev.opencode.mobile.ui.components.OpenCodeListItem
import dev.opencode.mobile.ui.components.OpenCodeListItemStyle
import dev.opencode.mobile.ui.components.OpenCodeSectionHeader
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
    val context = LocalContext.current
    val permissionLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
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
                // Opens the install session, switching to this profile first when needed.
                is ServerNotificationsEvent.OpenSession -> PushDeepLinks.open(event.link)
            }
        }
    }
    // Back from system settings: the permission may have changed.
    LifecycleResumeEffect(viewModel) {
        viewModel.refresh()
        onPauseOrDispose {}
    }
    if (!state.isVisible) return
    ServerNotificationsContent(
        state = state,
        onSelect = viewModel::select,
        onRetry = viewModel::retry,
        onSetUpPlugin = viewModel::setUpPlugin,
        onOpenSystemSettings = {
            val intent =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                } else {
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                }
            runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        },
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
    onSetUpPlugin: () -> Unit = {},
) {
    Column(
        modifier = modifier.fillMaxWidth().testTag("serverNotifications"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OpenCodeSectionHeader(title = stringResource(R.string.push_settings_title))
        state.levels.forEach { level ->
            LevelRow(
                level = level,
                selected = level == state.level,
                enabled = state.canChoose,
                onClick = { onSelect(level) },
            )
        }
        ServerNotificationsNotice(state.status, state.relayOrigin, onRetry, onOpenSystemSettings, onSetUpPlugin)
    }
}

@Composable
private fun ServerNotificationsNotice(
    status: ServerNotificationsStatus,
    relayOrigin: String?,
    onRetry: () -> Unit,
    onOpenSystemSettings: () -> Unit,
    onSetUpPlugin: () -> Unit,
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
            ServerNotificationsStatus.PluginNeeded ->
                Triple(
                    pluginNeededText(relayOrigin),
                    OpenCodeInlineNoticeAction(stringResource(R.string.push_settings_action_setup_plugin), onSetUpPlugin),
                    OpenCodeInlineNoticeTone.Neutral,
                )
            ServerNotificationsStatus.PluginInstalling ->
                Triple(stringResource(R.string.push_settings_status_plugin_installing), null, OpenCodeInlineNoticeTone.Neutral)
            ServerNotificationsStatus.UsingPlugin ->
                Triple(stringResource(R.string.push_settings_status_using_plugin), null, OpenCodeInlineNoticeTone.Neutral)
            ServerNotificationsStatus.Failed ->
                Triple(stringResource(R.string.push_settings_status_retry_later), retry, OpenCodeInlineNoticeTone.Error)
        }
    OpenCodeInlineNotice(
        message = message,
        tone = tone,
        variant = OpenCodeInlineNoticeVariant.Banner,
        action = action,
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .testTag("serverNotificationsNotice"),
    )
}

/**
 * The plugin note, and the alternative: the server owner allows this app's relay
 * (anomalyco/opencode#67567, after opencode 2.4.3).
 */
@Composable
private fun pluginNeededText(relayOrigin: String?): String {
    val needed = stringResource(R.string.push_settings_status_plugin_needed)
    if (relayOrigin == null) return needed
    return needed + "\n" + stringResource(R.string.push_settings_status_plugin_needed_relay, relayOrigin)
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
        modifier = Modifier.padding(horizontal = 16.dp).testTag("notificationsLevel_${level.name}"),
    )
}

@Preview(showBackground = true)
@Composable
private fun ServerNotificationsUsingPluginPreview() {
    OpenCodeTheme {
        ServerNotificationsContent(
            state = ServerNotificationsUiState("Studio", PushLevel.NeedsMe, ServerNotificationsStatus.UsingPlugin),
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
private fun ServerNotificationsPluginNeededPreview() {
    OpenCodeTheme {
        ServerNotificationsContent(
            state =
                ServerNotificationsUiState(
                    "Studio",
                    PushLevel.NeedsMe,
                    ServerNotificationsStatus.PluginNeeded,
                    relayOrigin = "https://relay.example.com",
                ),
            onSelect = {},
            onRetry = {},
            onOpenSystemSettings = {},
        )
    }
}
