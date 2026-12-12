package dev.opencode.mobile.ui.settings

import android.Manifest
import android.os.Build
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.opencode.mobile.R
import dev.opencode.mobile.domain.push.PushLevel
import dev.opencode.mobile.platform.AppClipboard
import dev.opencode.mobile.platform.ExternalTarget
import dev.opencode.mobile.platform.LocalExternalOpener
import dev.opencode.mobile.platform.rememberGuardedLauncher
import dev.opencode.mobile.theme.OpenCodeSmallShape
import dev.opencode.mobile.theme.OpenCodeTheme
import dev.opencode.mobile.theme.letterAccentForWorktree
import dev.opencode.mobile.theme.letterCharacterForProject
import dev.opencode.mobile.theme.openCodeColor
import dev.opencode.mobile.ui.components.OpenCodeButton
import dev.opencode.mobile.ui.components.OpenCodeButtonContrast
import dev.opencode.mobile.ui.components.OpenCodeButtonVariant
import dev.opencode.mobile.ui.components.OpenCodeCodeSnippet
import dev.opencode.mobile.ui.components.OpenCodeCodeSnippetSurface
import dev.opencode.mobile.ui.components.OpenCodeFilterTab
import dev.opencode.mobile.ui.components.OpenCodeFilterTabs
import dev.opencode.mobile.ui.components.OpenCodeFilterTabsStyle
import dev.opencode.mobile.ui.components.OpenCodeInlineNotice
import dev.opencode.mobile.ui.components.OpenCodeInlineNoticeAction
import dev.opencode.mobile.ui.components.OpenCodeInlineNoticeTone
import dev.opencode.mobile.ui.components.OpenCodeInlineNoticeVariant
import dev.opencode.mobile.ui.components.OpenCodeListItem
import dev.opencode.mobile.ui.components.OpenCodeListItemAccessory
import dev.opencode.mobile.ui.components.OpenCodeListItemStatus
import dev.opencode.mobile.ui.components.OpenCodeListItemStatusTone
import dev.opencode.mobile.ui.components.OpenCodeListItemStyle
import dev.opencode.mobile.ui.components.OpenCodeReadableColumn
import dev.opencode.mobile.ui.components.OpenCodeSectionHeader
import dev.opencode.mobile.ui.components.OpenCodeSnackbarHost
import dev.opencode.mobile.ui.components.OpenCodeSnackbarMessage
import dev.opencode.mobile.ui.components.OpenCodeSplitPaneDetailControl
import dev.opencode.mobile.ui.components.OpenCodeTopBar
import dev.opencode.mobile.ui.components.StartDecorator
import dev.opencode.mobile.ui.components.openCodeDetailLeading
import dev.opencode.mobile.ui.icons.OpenCodeIcons
import dev.opencode.mobile.ui.text.resolve
import kotlinx.coroutines.delay

/** The command that updates opencode on a server too old for notifications. */
internal const val OPENCODE_UPGRADE_COMMAND = "opencode upgrade"

/** How long a server card opened from Edit server stays highlighted. */
private const val FOCUS_HIGHLIGHT_MS = 1_600L

/** Test tags of the Notifications screen. */
object NotificationsSettingsTags {
    const val SCREEN = "notificationsSettings"
    const val PERMISSION_BANNER = "notificationsPermissionBanner"
    const val UNAVAILABLE = "notificationsUnavailable"
    const val SETTINGS_ROW = "settingsNotifications"
    const val EDIT_SERVER_ROW = "editServerNotifications"

    fun card(profileId: String) = "notificationsServer_$profileId"

    fun levels(profileId: String) = "notificationsLevels_$profileId"

    fun checkAgain(profileId: String) = "notificationsCheckAgain_$profileId"
}

/**
 * The Notifications screen (#1273), bound to the shared [NotificationsSettingsViewModel].
 * [focusProfileId] scrolls that server's card into view and highlights it briefly, when the screen
 * is opened from Edit server.
 */
@Composable
fun NotificationsSettingsRoute(
    viewModel: NotificationsSettingsViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    focusProfileId: String? = null,
    detailControl: OpenCodeSplitPaneDetailControl? = null,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val externalOpener = LocalExternalOpener.current
    val context = LocalContext.current
    var snackbar by remember { mutableStateOf<OpenCodeSnackbarMessage?>(null) }
    val resources = LocalResources.current
    val permissionLauncher =
        rememberGuardedLauncher(ActivityResultContracts.RequestPermission()) { granted ->
            viewModel.onPermissionResult(granted)
        }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                NotificationsSettingsEvent.RequestPermission ->
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        viewModel.onPermissionResult(granted = false)
                    }
                is NotificationsSettingsEvent.StillOutdated -> {
                    val text =
                        event.version?.let { resources.getString(R.string.push_settings_still_outdated, event.serverName, it) }
                            ?: resources.getString(R.string.push_settings_still_outdated_unknown, event.serverName)
                    snackbar = OpenCodeSnackbarMessage(text)
                }
            }
        }
    }
    // Also on return from system settings: the permission may have changed.
    LifecycleResumeEffect(viewModel) {
        viewModel.refresh()
        onPauseOrDispose {}
    }
    Box(modifier = modifier.fillMaxSize()) {
        NotificationsSettingsContent(
            state = state,
            onNavigateBack = onNavigateBack,
            detailControl = detailControl,
            focusProfileId = focusProfileId,
            onSelect = viewModel::select,
            onRetry = viewModel::retry,
            onCheckAgain = viewModel::checkAgain,
            onCopyCommand = {
                // Android 13 and later confirm a copy themselves.
                if (AppClipboard.copyText(context, OPENCODE_UPGRADE_COMMAND) && Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                    snackbar = OpenCodeSnackbarMessage(resources.getString(R.string.push_settings_copied))
                }
            },
            onOpenSystemSettings = { externalOpener.open(ExternalTarget.AppNotificationSettings) },
        )
        OpenCodeSnackbarHost(
            message = snackbar,
            onDismissed = { snackbar = null },
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

/** The Notifications screen without its Screen Model, for previews and snapshots. */
@Composable
fun NotificationsSettingsContent(
    state: NotificationsSettingsUiState,
    onNavigateBack: () -> Unit,
    onSelect: (profileId: String, level: PushLevel) -> Unit,
    onRetry: (profileId: String) -> Unit,
    onCheckAgain: (profileId: String) -> Unit,
    onCopyCommand: () -> Unit,
    onOpenSystemSettings: () -> Unit,
    modifier: Modifier = Modifier,
    detailControl: OpenCodeSplitPaneDetailControl? = null,
    focusProfileId: String? = null,
) {
    // The card opened from Edit server is highlighted once, not again after a rotation.
    var highlightDone by rememberSaveable(focusProfileId) { mutableStateOf(focusProfileId == null) }
    val highlighted = focusProfileId?.takeUnless { highlightDone }
    LaunchedEffect(highlighted, state.loaded) {
        if (highlighted == null || !state.loaded) return@LaunchedEffect
        delay(FOCUS_HIGHLIGHT_MS)
        highlightDone = true
    }
    Column(modifier = modifier.fillMaxSize().testTag(NotificationsSettingsTags.SCREEN)) {
        OpenCodeTopBar(
            title = stringResource(R.string.push_settings_title),
            subtitle = state.screenSubtitle?.resolve(),
            leading = openCodeDetailLeading(detailControl, onNavigateBack),
            showDivider = true,
        )
        OpenCodeReadableColumn(modifier = Modifier.weight(1f)) {
            Column(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(top = 16.dp, bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.push_settings_intro),
                    style = MaterialTheme.typography.bodySmall,
                    color = openCodeColor("text-weak"),
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
                if (!state.available) {
                    OpenCodeInlineNotice(
                        message = stringResource(R.string.push_settings_status_unavailable),
                        variant = OpenCodeInlineNoticeVariant.Banner,
                        modifier = Modifier.padding(horizontal = 16.dp).testTag(NotificationsSettingsTags.UNAVAILABLE),
                    )
                } else if (state.showsPermissionBanner) {
                    OpenCodeInlineNotice(
                        message = stringResource(R.string.push_settings_status_permission_denied),
                        tone = OpenCodeInlineNoticeTone.Error,
                        variant = OpenCodeInlineNoticeVariant.Banner,
                        action = OpenCodeInlineNoticeAction(stringResource(R.string.dictation_action_open_settings), onOpenSystemSettings),
                        modifier = Modifier.padding(horizontal = 16.dp).testTag(NotificationsSettingsTags.PERMISSION_BANNER),
                    )
                }
                val ready = state.readyRows
                if (ready.isNotEmpty()) {
                    OpenCodeSectionHeader(title = stringResource(R.string.push_settings_section_ready))
                    ready.forEach { row ->
                        NotificationsServerCard(
                            row = row,
                            state = state,
                            focused = row.profileId == focusProfileId,
                            highlighted = row.profileId == highlighted,
                            onSelect = { level -> onSelect(row.profileId, level) },
                            onRetry = { onRetry(row.profileId) },
                            onCheckAgain = { onCheckAgain(row.profileId) },
                            onCopyCommand = onCopyCommand,
                        )
                    }
                }
                val needsSetup = state.needsSetupRows
                if (needsSetup.isNotEmpty()) {
                    OpenCodeSectionHeader(title = stringResource(R.string.push_settings_section_needs_setup))
                    needsSetup.forEach { row ->
                        NotificationsServerCard(
                            row = row,
                            state = state,
                            focused = row.profileId == focusProfileId,
                            highlighted = row.profileId == highlighted,
                            onSelect = { level -> onSelect(row.profileId, level) },
                            onRetry = { onRetry(row.profileId) },
                            onCheckAgain = { onCheckAgain(row.profileId) },
                            onCopyCommand = onCopyCommand,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NotificationsServerCard(
    row: NotificationsServerRow,
    state: NotificationsSettingsUiState,
    focused: Boolean,
    highlighted: Boolean,
    onSelect: (PushLevel) -> Unit,
    onRetry: () -> Unit,
    onCheckAgain: () -> Unit,
    onCopyCommand: () -> Unit,
) {
    val bringIntoView = remember { BringIntoViewRequester() }
    LaunchedEffect(focused, state.loaded) {
        if (focused && state.loaded) bringIntoView.bringIntoView()
    }
    val pill = row.pill(state.permissionDenied)
    OpenCodeListItem(
        title = row.name,
        subtitle = serverVersionLine(row),
        status = pill.status(),
        selected = highlighted,
        style = OpenCodeListItemStyle.Card,
        startDecorator =
            StartDecorator.Letter(
                letterCharacterForProject(row.name),
                letterAccentForWorktree(row.profileId.ifBlank { row.name }),
            ),
        trailing = if (pill == NotificationsServerPill.Saving) ({ SavingIndicator() }) else null,
        footer = {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                when (row.section) {
                    NotificationsServerSection.Ready -> ReadyControls(row, enabled = state.available, onSelect, onRetry)
                    NotificationsServerSection.NeedsUpdate -> UpdateInstructions(row, onCheckAgain, onCopyCommand)
                    NotificationsServerSection.RequiresV2 ->
                        Text(
                            text = stringResource(R.string.push_settings_requires_v2_detail),
                            style = MaterialTheme.typography.bodySmall,
                            color = openCodeColor("text-weak"),
                        )
                }
            }
        },
        modifier =
            Modifier
                .padding(horizontal = 16.dp)
                .bringIntoViewRequester(bringIntoView)
                .testTag(NotificationsSettingsTags.card(row.profileId)),
    )
}

/** "opencode 2.4.7 · Active", or the host while the version isn't known. */
@Composable
private fun serverVersionLine(row: NotificationsServerRow): String {
    val base = row.version?.let { stringResource(R.string.push_settings_version, it) } ?: row.hostLabel
    return if (row.isActive) {
        stringResource(R.string.push_settings_summary_joined, base, stringResource(R.string.servers_status_active))
    } else {
        base
    }
}

@Composable
private fun NotificationsServerPill.status(): OpenCodeListItemStatus? =
    when (this) {
        NotificationsServerPill.On ->
            OpenCodeListItemStatus(
                stringResource(R.string.push_settings_pill_on),
                OpenCodeListItemStatusTone.Success,
            )
        NotificationsServerPill.Off ->
            OpenCodeListItemStatus(
                stringResource(R.string.push_settings_level_off),
                OpenCodeListItemStatusTone.Stale,
            )
        NotificationsServerPill.Blocked ->
            OpenCodeListItemStatus(stringResource(R.string.push_settings_pill_blocked), OpenCodeListItemStatusTone.Error)
        NotificationsServerPill.UpdateNeeded ->
            OpenCodeListItemStatus(stringResource(R.string.push_settings_pill_update_needed), OpenCodeListItemStatusTone.Warning)
        NotificationsServerPill.NotSupported ->
            OpenCodeListItemStatus(stringResource(R.string.push_settings_pill_not_supported), OpenCodeListItemStatusTone.Stale)
        // Drawn as a spinner in the trailing slot instead.
        NotificationsServerPill.Saving -> null
    }

@Composable
private fun SavingIndicator() {
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircularProgressIndicator(modifier = Modifier.size(14.dp), color = openCodeColor("text-weak"), strokeWidth = 2.dp)
        Text(
            text = stringResource(R.string.push_settings_saving),
            style = MaterialTheme.typography.labelSmall,
            color = openCodeColor("text-weak"),
        )
    }
}

/** Off | Needs me | Everything, the chosen level's description, and a failure to retry. */
@Composable
private fun ReadyControls(
    row: NotificationsServerRow,
    enabled: Boolean,
    onSelect: (PushLevel) -> Unit,
    onRetry: () -> Unit,
) {
    val notifications = row.notifications
    val canChoose = enabled && notifications.canChoose
    val tabs =
        notifications.levels.map { level ->
            OpenCodeFilterTab(id = level.name, title = stringResource(level.titleRes()))
        }
    OpenCodeFilterTabs(
        tabs = tabs,
        selectedTabId = notifications.level.name,
        onTabSelected = { id -> if (canChoose) PushLevel.entries.firstOrNull { it.name == id }?.let(onSelect) },
        style = OpenCodeFilterTabsStyle.Segmented,
        modifier =
            Modifier
                .testTag(NotificationsSettingsTags.levels(row.profileId))
                .then(if (canChoose) Modifier else Modifier.alpha(0.5f).semantics { disabled() }),
    )
    Text(
        text = stringResource(notifications.level.subtitleRes()),
        style = MaterialTheme.typography.bodySmall,
        color = openCodeColor("text-weak"),
    )
    if (notifications.status == ServerNotificationsStatus.Failed) {
        OpenCodeInlineNotice(
            message = stringResource(R.string.push_settings_status_retry_later),
            tone = OpenCodeInlineNoticeTone.Error,
            variant = OpenCodeInlineNoticeVariant.Banner,
            action = OpenCodeInlineNoticeAction(stringResource(R.string.common_retry), onRetry),
        )
    }
}

/** Why a too-old server sends nothing, the command that fixes it, and Check again. */
@Composable
private fun UpdateInstructions(
    row: NotificationsServerRow,
    onCheckAgain: () -> Unit,
    onCopyCommand: () -> Unit,
) {
    val warning = openCodeColor("warning")
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(warning.copy(alpha = 0.1f), OpenCodeSmallShape)
                .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text =
                row.version?.let { stringResource(R.string.push_settings_update_instructions, row.name, it) }
                    ?: stringResource(R.string.push_settings_update_instructions_unknown, row.name),
            style = MaterialTheme.typography.bodySmall,
            color = openCodeColor("text-base"),
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OpenCodeCodeSnippet(
                code = OPENCODE_UPGRADE_COMMAND,
                surface = OpenCodeCodeSnippetSurface.Base,
                modifier = Modifier.weight(1f),
            )
            OpenCodeButton(
                variant = OpenCodeButtonVariant.IconCircle(OpenCodeIcons.ContentCopy, stringResource(R.string.push_settings_copy_command)),
                contrast = OpenCodeButtonContrast.Low,
                onClick = onCopyCommand,
            )
        }
        if (row.checking) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(vertical = 10.dp),
            ) {
                CircularProgressIndicator(modifier = Modifier.size(14.dp), color = openCodeColor("text-weak"), strokeWidth = 2.dp)
                Text(
                    text = stringResource(R.string.push_settings_checking),
                    style = MaterialTheme.typography.labelLarge,
                    color = openCodeColor("text-weak"),
                )
            }
        } else {
            OpenCodeButton(
                variant = OpenCodeButtonVariant.CompactText(stringResource(R.string.push_settings_check_again)),
                contrast = OpenCodeButtonContrast.Low,
                onClick = onCheckAgain,
                modifier = Modifier.testTag(NotificationsSettingsTags.checkAgain(row.profileId)),
            )
        }
    }
}

/** The Notifications row of Edit server (#1273): this server's state; opens the Notifications screen on it. */
@Composable
fun NotificationsEditServerRow(
    summary: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val title = stringResource(R.string.push_settings_title)
    OpenCodeListItem(
        title = title,
        subtitle = summary,
        style = OpenCodeListItemStyle.Card,
        startDecorator = StartDecorator.Icon(OpenCodeIcons.Bell, title),
        accessory = OpenCodeListItemAccessory.Disclosure,
        onClick = onClick,
        modifier = modifier.testTag(NotificationsSettingsTags.EDIT_SERVER_ROW),
    )
}

/** Fixture state for previews and snapshot evidence; hosts are documentation placeholders. */
internal object NotificationsSettingsPreviewData {
    private fun row(
        id: String,
        name: String,
        host: String,
        version: String?,
        level: PushLevel,
        status: ServerNotificationsStatus,
        active: Boolean = false,
    ) = NotificationsServerRow(
        profileId = id,
        name = name,
        hostLabel = host,
        isActive = active,
        notifications = ServerNotificationsUiState(name, level, status, version),
    )

    fun mixed(permissionDenied: Boolean = false): NotificationsSettingsUiState =
        NotificationsSettingsUiState(
            loaded = true,
            permissionDenied = permissionDenied,
            rows =
                listOf(
                    row(
                        "studio",
                        "Studio Mac",
                        "studio.tail1234.ts.net:4096",
                        "2.4.7",
                        PushLevel.NeedsMe,
                        ServerNotificationsStatus.Ready,
                        active = true,
                    ),
                    row("home", "Home server", "10.0.0.1:4096", "2.4.6", PushLevel.Off, ServerNotificationsStatus.Ready),
                    row(
                        "build",
                        "Build box",
                        "build.example.com",
                        "2.3.1",
                        PushLevel.NeedsMe,
                        ServerNotificationsStatus.ServerUpdateNeeded,
                    ),
                    row("laptop", "Laptop", "192.168.1.2:4096", null, PushLevel.Off, ServerNotificationsStatus.RequiresV2),
                ),
        )
}

@Composable
private fun NotificationsSettingsPreviewContent(state: NotificationsSettingsUiState) {
    NotificationsSettingsContent(
        state = state,
        onNavigateBack = {},
        onSelect = { _, _ -> },
        onRetry = {},
        onCheckAgain = {},
        onCopyCommand = {},
        onOpenSystemSettings = {},
    )
}

@Preview(showBackground = true, heightDp = 1400)
@Composable
private fun NotificationsSettingsMixedPreview() {
    OpenCodeTheme(darkTheme = false) {
        NotificationsSettingsPreviewContent(NotificationsSettingsPreviewData.mixed())
    }
}

@Preview(showBackground = true, heightDp = 1400)
@Composable
private fun NotificationsSettingsPermissionDeniedPreview() {
    OpenCodeTheme(darkTheme = true) {
        NotificationsSettingsPreviewContent(NotificationsSettingsPreviewData.mixed(permissionDenied = true))
    }
}

@Preview(showBackground = true)
@Composable
private fun NotificationsEditServerRowPreview() {
    OpenCodeTheme {
        Column(modifier = Modifier.padding(vertical = 16.dp)) {
            NotificationsEditServerRow(
                summary = stringResource(R.string.push_settings_level_needs_me),
                onClick = {},
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
    }
}
