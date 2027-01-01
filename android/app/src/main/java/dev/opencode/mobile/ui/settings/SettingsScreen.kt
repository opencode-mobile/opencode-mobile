package dev.opencode.mobile.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.opencode.mobile.ProductAnalytics
import dev.opencode.mobile.R
import dev.opencode.mobile.domain.feedback.FeedbackGitHubLinks
import dev.opencode.mobile.domain.preferences.HomeDisplayPreferences
import dev.opencode.mobile.domain.preferences.HomeSessionRowStyle
import dev.opencode.mobile.domain.preferences.HomeStyle
import dev.opencode.mobile.domain.preferences.SessionChatDisplayPreferences
import dev.opencode.mobile.domain.preferences.SessionChatTimelineStyle
import dev.opencode.mobile.domain.text.UiText
import dev.opencode.mobile.platform.ExternalTarget
import dev.opencode.mobile.platform.LocalExternalOpener
import dev.opencode.mobile.theme.OpenCodeTheme
import dev.opencode.mobile.theme.ThemeManager
import dev.opencode.mobile.ui.components.OpenCodeListItem
import dev.opencode.mobile.ui.components.OpenCodeListItemAccessory
import dev.opencode.mobile.ui.components.OpenCodeListItemStyle
import dev.opencode.mobile.ui.components.OpenCodeReadableColumn
import dev.opencode.mobile.ui.components.OpenCodeSectionHeader
import dev.opencode.mobile.ui.components.OpenCodeTopBar
import dev.opencode.mobile.ui.components.OpenCodeTopBarLeading
import dev.opencode.mobile.ui.components.StartDecorator
import dev.opencode.mobile.ui.components.badgeDecorator
import dev.opencode.mobile.ui.icons.OpenCodeIcons
import dev.opencode.mobile.ui.text.resolve
import dev.opencode.mobile.ui.viewoptions.HomeViewOptionsSheet
import dev.opencode.mobile.ui.viewoptions.SessionChatViewOptionsSheet
import dev.opencode.mobile.ui.viewoptions.joinedSummary
import dev.opencode.mobile.ui.viewoptions.settingsTitleRes

/** Rows of the Settings root (#1250). */
enum class SettingsRootRow {
    /** Developer Tools, pinned above everything while its Show at top of Settings toggle is on. */
    DeveloperToolsPinned,
    Servers,

    /** Every server's notifications (#1273), directly under Servers. */
    Notifications,

    /** The active server's agents and their default models (#1278). */
    Agents,
    Appearance,
    Language,
    Home,
    SessionChat,

    /** On-device speech models (#1347); only where dictation exists. */
    SpeechModels,
    PrivacySecurity,
    Storage,
    SendFeedback,
    GitHubIssue,
    DiagnosticLogs,
    WhatsNew,
    About,
}

/** A group of Settings root rows under an optional header. */
data class SettingsRootSection(
    val titleRes: Int?,
    val rows: List<SettingsRootRow>,
)

/** The Settings root's sections and rows, top to bottom (#1250). */
object SettingsRootLayout {
    fun sections(
        pinDeveloperTools: Boolean,
        speechModels: Boolean = false,
    ): List<SettingsRootSection> =
        listOfNotNull(
            SettingsRootSection(titleRes = null, rows = listOf(SettingsRootRow.DeveloperToolsPinned))
                .takeIf { pinDeveloperTools },
            SettingsRootSection(R.string.settings_section_server, listOf(SettingsRootRow.Servers, SettingsRootRow.Notifications, SettingsRootRow.Agents)),
            SettingsRootSection(
                R.string.settings_section_app,
                listOfNotNull(
                    SettingsRootRow.Appearance,
                    SettingsRootRow.Language,
                    SettingsRootRow.Home,
                    SettingsRootRow.SessionChat,
                    SettingsRootRow.SpeechModels.takeIf { speechModels },
                    SettingsRootRow.PrivacySecurity,
                ),
            ),
            SettingsRootSection(R.string.settings_section_data, listOf(SettingsRootRow.Storage)),
            SettingsRootSection(
                R.string.settings_section_help,
                listOf(
                    SettingsRootRow.SendFeedback,
                    SettingsRootRow.GitHubIssue,
                    SettingsRootRow.DiagnosticLogs,
                    SettingsRootRow.WhatsNew,
                    SettingsRootRow.About,
                ),
            ),
        )

    fun rows(
        pinDeveloperTools: Boolean,
        speechModels: Boolean = false,
    ): List<SettingsRootRow> = sections(pinDeveloperTools, speechModels).flatMap { it.rows }
}

/** Test tags of the Settings root. */
object SettingsRootTags {
    const val DEVELOPER_TOOLS_PINNED = "settingsDeveloperToolsPinned"
    const val HOME = "settingsHomeOptions"
    const val SESSION_CHAT = "settingsSessionChatOptions"
    const val SPEECH_MODELS = "settingsSpeechModels"
    const val PRIVACY_SECURITY = "settingsPrivacySecurity"
    const val STORAGE = "settingsStorage"
    const val ABOUT = "settingsAbout"
    const val LANGUAGE = "settingsOpenLanguage"
    const val GITHUB_ISSUE = "settingsOpenGitHubIssue"
}

/** The version as Settings shows and copies it: "1.2.3 (45)". */
internal fun aboutVersionLabel(
    version: String,
    build: String,
): String = "$version ($build)"

@Composable
fun SettingsScreen(
    onDeveloperToolsClick: () -> Unit,
    onDiagnosticLogsClick: () -> Unit,
    onNavigateBack: () -> Unit,
    onServersClick: () -> Unit,
    onAppearanceClick: () -> Unit,
    onPrivacySecurityClick: () -> Unit,
    onStorageClick: () -> Unit,
    onAboutClick: () -> Unit,
    sessionCacheSizeLabel: UiText,
    onRefreshSessionCacheSize: () -> Unit,
    /** "1.2.3 (45)", from [aboutVersionLabel]. */
    versionLabel: String,
    /** Whether the active server takes Steer / Queue; false hides Send while working (#1250). */
    supportsFollowUpDelivery: Boolean,
    modifier: Modifier = Modifier,
    onWhatsNewClick: () -> Unit = {},
    /** Shows the New tag on What's new from when the sheet appeared until the history is opened. */
    whatsNewBadgePending: Boolean = false,
    /** The Language row's subtitle (#1162): the device language or the chosen one. */
    languageSummary: String = "",
    onLanguageClick: () -> Unit = {},
    onSendFeedbackClick: () -> Unit = {},
    pinDeveloperTools: Boolean = false,
    homeStyle: HomeStyle = HomeDisplayPreferences.homeStyle,
    sessionRowStyle: HomeSessionRowStyle = HomeDisplayPreferences.sessionRowStyle,
    timelineStyle: SessionChatTimelineStyle = SessionChatDisplayPreferences.timelineStyle,
    serversSummary: ServersSummary = ServersSummary(),
    selectedDetail: SettingsDetail? = null,
    /** The Notifications row's subtitle (#1273), such as "On for 1 of 4 servers". */
    notificationsSummary: String? = null,
    onNotificationsClick: () -> Unit = {},
    onAgentsClick: () -> Unit = {},
    /** The Speech models row's subtitle, the chosen model; null hides the row (no dictation on this phone). */
    speechModelsSummary: String? = null,
    onSpeechModelsClick: () -> Unit = {},
) {
    var showHomeOptions by rememberSaveable { mutableStateOf(false) }
    var showSessionChatOptions by rememberSaveable { mutableStateOf(false) }
    val externalOpener = LocalExternalOpener.current
    val currentTheme = ThemeManager.currentTheme
    val currentSyntax = ThemeManager.currentSyntaxPreset

    LaunchedEffect(Unit) {
        onRefreshSessionCacheSize()
    }

    Column(modifier = modifier.fillMaxSize()) {
        OpenCodeTopBar(
            title = stringResource(R.string.settings_title),
            leading =
                OpenCodeTopBarLeading.Back(
                    onClick = {
                        logSettingsAction(ProductAnalytics.Action.SETTINGS_BACK)
                        onNavigateBack()
                    },
                ),
            showDivider = true,
        )

        OpenCodeReadableColumn(modifier = Modifier.weight(1f)) {
            Column(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(top = 16.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SettingsRootLayout.sections(pinDeveloperTools, speechModels = speechModelsSummary != null).forEach { section ->
                    section.titleRes?.let { OpenCodeSectionHeader(title = stringResource(it)) }
                    section.rows.forEach { row ->
                        val rowModifier = Modifier.padding(horizontal = 16.dp)
                        when (row) {
                            SettingsRootRow.DeveloperToolsPinned ->
                                DeveloperToolsRow(
                                    selected = selectedDetail == SettingsDetail.DeveloperTools,
                                    onClick = onDeveloperToolsClick,
                                    modifier = rowModifier.testTag(SettingsRootTags.DEVELOPER_TOOLS_PINNED),
                                )
                            SettingsRootRow.Servers ->
                                OpenCodeListItem(
                                    title = stringResource(R.string.servers_title),
                                    selected = selectedDetail == SettingsDetail.Servers,
                                    subtitle = serversSummary.subtitle.resolve(),
                                    style = OpenCodeListItemStyle.Card,
                                    startDecorator = badgeDecorator(serversSummary.badge),
                                    accessory = OpenCodeListItemAccessory.Disclosure,
                                    onClick = {
                                        logSettingsAction(ProductAnalytics.Action.SETTINGS_OPEN_CONNECTION)
                                        onServersClick()
                                    },
                                    modifier = rowModifier,
                                )
                            SettingsRootRow.Notifications -> {
                                val title = stringResource(R.string.push_settings_title)
                                OpenCodeListItem(
                                    title = title,
                                    selected = selectedDetail == SettingsDetail.Notifications,
                                    subtitle = notificationsSummary,
                                    style = OpenCodeListItemStyle.Card,
                                    startDecorator = StartDecorator.Icon(OpenCodeIcons.Bell, title),
                                    accessory = OpenCodeListItemAccessory.Disclosure,
                                    onClick = onNotificationsClick,
                                    modifier = rowModifier.testTag(NotificationsSettingsTags.SETTINGS_ROW),
                                )
                            }
                            SettingsRootRow.Agents -> {
                                val title = stringResource(R.string.settings_agents_title)
                                OpenCodeListItem(
                                    title = title,
                                    selected = selectedDetail == SettingsDetail.Agents,
                                    subtitle = stringResource(R.string.settings_agents_row_subtitle),
                                    style = OpenCodeListItemStyle.Card,
                                    startDecorator = StartDecorator.Icon(OpenCodeIcons.Agent, title),
                                    accessory = OpenCodeListItemAccessory.Disclosure,
                                    onClick = onAgentsClick,
                                    modifier = rowModifier.testTag(AgentSettingsTags.SETTINGS_ROW),
                                )
                            }
                            SettingsRootRow.Appearance -> {
                                val title = stringResource(R.string.appearance_title)
                                OpenCodeListItem(
                                    title = title,
                                    selected = selectedDetail == SettingsDetail.Appearance,
                                    // Preset names are theme data, shown as is.
                                    subtitle =
                                        stringResource(
                                            R.string.settings_appearance_subtitle,
                                            currentTheme.name,
                                            currentSyntax.displayName(),
                                        ),
                                    style = OpenCodeListItemStyle.Card,
                                    startDecorator = StartDecorator.Icon(OpenCodeIcons.Widgets, title),
                                    accessory = OpenCodeListItemAccessory.Disclosure,
                                    onClick = {
                                        logSettingsAction(ProductAnalytics.Action.SETTINGS_OPEN_APPEARANCE)
                                        onAppearanceClick()
                                    },
                                    modifier = rowModifier,
                                )
                            }
                            SettingsRootRow.Language -> {
                                val title = stringResource(R.string.language_title)
                                OpenCodeListItem(
                                    title = title,
                                    selected = selectedDetail == SettingsDetail.Language,
                                    subtitle = languageSummary.ifEmpty { null },
                                    style = OpenCodeListItemStyle.Card,
                                    startDecorator = StartDecorator.Icon(OpenCodeIcons.Language, title),
                                    accessory = OpenCodeListItemAccessory.Disclosure,
                                    onClick = {
                                        logSettingsAction(ProductAnalytics.Action.SETTINGS_OPEN_LANGUAGE)
                                        onLanguageClick()
                                    },
                                    modifier = rowModifier.testTag(SettingsRootTags.LANGUAGE),
                                )
                            }
                            SettingsRootRow.Home -> {
                                val title = stringResource(R.string.settings_home_title)
                                OpenCodeListItem(
                                    title = title,
                                    subtitle =
                                        joinedSummary(
                                            stringResource(homeStyle.settingsTitleRes()),
                                            stringResource(sessionRowStyle.settingsTitleRes()),
                                        ),
                                    style = OpenCodeListItemStyle.Card,
                                    startDecorator = StartDecorator.Icon(OpenCodeIcons.List, title),
                                    accessory = OpenCodeListItemAccessory.Disclosure,
                                    onClick = {
                                        logSettingsAction(ProductAnalytics.Action.SETTINGS_OPEN_HOME_OPTIONS)
                                        showHomeOptions = true
                                    },
                                    modifier = rowModifier.testTag(SettingsRootTags.HOME),
                                )
                            }
                            SettingsRootRow.SessionChat -> {
                                val title = stringResource(R.string.settings_session_chat_title)
                                OpenCodeListItem(
                                    title = title,
                                    subtitle = stringResource(timelineStyle.settingsTitleRes()),
                                    style = OpenCodeListItemStyle.Card,
                                    startDecorator = StartDecorator.Icon(OpenCodeIcons.MessageSquare, title),
                                    accessory = OpenCodeListItemAccessory.Disclosure,
                                    onClick = {
                                        logSettingsAction(ProductAnalytics.Action.SETTINGS_OPEN_SESSION_CHAT_OPTIONS)
                                        showSessionChatOptions = true
                                    },
                                    modifier = rowModifier.testTag(SettingsRootTags.SESSION_CHAT),
                                )
                            }
                            SettingsRootRow.SpeechModels -> {
                                val title = stringResource(R.string.speech_models_title)
                                OpenCodeListItem(
                                    title = title,
                                    selected = selectedDetail == SettingsDetail.SpeechModels,
                                    subtitle = speechModelsSummary?.ifEmpty { null },
                                    style = OpenCodeListItemStyle.Card,
                                    startDecorator = StartDecorator.Icon(OpenCodeIcons.Mic, title),
                                    accessory = OpenCodeListItemAccessory.Disclosure,
                                    onClick = {
                                        logSettingsAction(ProductAnalytics.Action.SETTINGS_OPEN_SPEECH_MODELS)
                                        onSpeechModelsClick()
                                    },
                                    modifier = rowModifier.testTag(SettingsRootTags.SPEECH_MODELS),
                                )
                            }
                            SettingsRootRow.PrivacySecurity -> {
                                val title = stringResource(R.string.settings_privacy_security_title)
                                OpenCodeListItem(
                                    title = title,
                                    selected = selectedDetail == SettingsDetail.PrivacySecurity,
                                    subtitle = stringResource(R.string.settings_privacy_security_subtitle),
                                    style = OpenCodeListItemStyle.Card,
                                    startDecorator = StartDecorator.Icon(OpenCodeIcons.Lock, title),
                                    accessory = OpenCodeListItemAccessory.Disclosure,
                                    onClick = {
                                        logSettingsAction(ProductAnalytics.Action.SETTINGS_OPEN_PRIVACY_SECURITY)
                                        onPrivacySecurityClick()
                                    },
                                    modifier = rowModifier.testTag(SettingsRootTags.PRIVACY_SECURITY),
                                )
                            }
                            SettingsRootRow.Storage -> {
                                val title = stringResource(R.string.settings_storage_title)
                                OpenCodeListItem(
                                    title = title,
                                    selected = selectedDetail == SettingsDetail.Storage,
                                    subtitle = sessionCacheSizeLabel.resolve(),
                                    style = OpenCodeListItemStyle.Card,
                                    startDecorator = StartDecorator.Icon(OpenCodeIcons.Archive, title),
                                    accessory = OpenCodeListItemAccessory.Disclosure,
                                    onClick = {
                                        logSettingsAction(ProductAnalytics.Action.SETTINGS_OPEN_STORAGE)
                                        onStorageClick()
                                    },
                                    modifier = rowModifier.testTag(SettingsRootTags.STORAGE),
                                )
                            }
                            SettingsRootRow.SendFeedback -> {
                                val title = stringResource(R.string.settings_send_feedback_title)
                                OpenCodeListItem(
                                    title = title,
                                    subtitle = stringResource(R.string.settings_send_feedback_subtitle),
                                    style = OpenCodeListItemStyle.Card,
                                    startDecorator = StartDecorator.Icon(OpenCodeIcons.Edit, title),
                                    onClick = onSendFeedbackClick,
                                    modifier = rowModifier,
                                )
                            }
                            SettingsRootRow.GitHubIssue -> {
                                val title = stringResource(R.string.settings_github_issue_title)
                                OpenCodeListItem(
                                    title = title,
                                    subtitle = stringResource(R.string.settings_github_issue_subtitle),
                                    style = OpenCodeListItemStyle.Card,
                                    startDecorator = StartDecorator.Icon(OpenCodeIcons.GitFork, title),
                                    onClick = { externalOpener.open(ExternalTarget.Web(FeedbackGitHubLinks.CHOOSER_URL)) },
                                    modifier = rowModifier.testTag(SettingsRootTags.GITHUB_ISSUE),
                                )
                            }
                            SettingsRootRow.DiagnosticLogs -> {
                                val title = stringResource(R.string.diagnostics_title)
                                OpenCodeListItem(
                                    title = title,
                                    selected = selectedDetail == SettingsDetail.DiagnosticLogs,
                                    subtitle = stringResource(R.string.settings_diagnostic_logs_subtitle),
                                    style = OpenCodeListItemStyle.Card,
                                    startDecorator = StartDecorator.Icon(OpenCodeIcons.Description, title),
                                    accessory = OpenCodeListItemAccessory.Disclosure,
                                    onClick = onDiagnosticLogsClick,
                                    modifier = rowModifier,
                                )
                            }
                            SettingsRootRow.WhatsNew -> {
                                val title = stringResource(R.string.whats_new_title)
                                OpenCodeListItem(
                                    title = title,
                                    subtitle = stringResource(R.string.whats_new_settings_subtitle),
                                    isNew = whatsNewBadgePending,
                                    selected = selectedDetail == SettingsDetail.WhatsNew,
                                    style = OpenCodeListItemStyle.Card,
                                    startDecorator = StartDecorator.Icon(OpenCodeIcons.Sparkles, title),
                                    accessory = OpenCodeListItemAccessory.Disclosure,
                                    onClick = onWhatsNewClick,
                                    modifier = rowModifier,
                                )
                            }
                            SettingsRootRow.About -> {
                                val title = stringResource(R.string.settings_about_title)
                                OpenCodeListItem(
                                    title = title,
                                    selected = selectedDetail == SettingsDetail.About || selectedDetail == SettingsDetail.SupportUs,
                                    subtitle = versionLabel,
                                    style = OpenCodeListItemStyle.Card,
                                    startDecorator = StartDecorator.Icon(OpenCodeIcons.Description, title),
                                    accessory = OpenCodeListItemAccessory.Disclosure,
                                    onClick = {
                                        logSettingsAction(ProductAnalytics.Action.SETTINGS_OPEN_ABOUT)
                                        onAboutClick()
                                    },
                                    modifier = rowModifier.testTag(SettingsRootTags.ABOUT),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    HomeViewOptionsSheet(
        visible = showHomeOptions,
        onDismiss = { showHomeOptions = false },
    )
    SessionChatViewOptionsSheet(
        visible = showSessionChatOptions,
        supportsFollowUpDelivery = supportsFollowUpDelivery,
        onDismiss = { showSessionChatOptions = false },
    )
}

/** The Developer Tools row: in About, and pinned atop the Settings root when asked. */
@Composable
internal fun DeveloperToolsRow(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OpenCodeListItem(
        title = DeveloperToolsCopy.TITLE,
        selected = selected,
        subtitle = DeveloperToolsCopy.SETTINGS_SUBTITLE,
        style = OpenCodeListItemStyle.Card,
        startDecorator = StartDecorator.Icon(OpenCodeIcons.Terminal, DeveloperToolsCopy.TITLE),
        accessory = OpenCodeListItemAccessory.Disclosure,
        onClick = onClick,
        modifier = modifier,
    )
}

private fun logSettingsAction(actionId: String) {
    ProductAnalytics.logUserAction(
        screenId = ProductAnalytics.Screen.SETTINGS,
        actionId = actionId,
    )
}

@Preview(showBackground = true)
@Composable
private fun SettingsScreenLightPreview() {
    OpenCodeTheme(darkTheme = false) {
        SettingsScreenPreviewContent()
    }
}

@Preview(showBackground = true)
@Composable
private fun SettingsScreenDarkPreview() {
    OpenCodeTheme(darkTheme = true) {
        SettingsScreenPreviewContent(pinDeveloperTools = true)
    }
}

@Composable
private fun SettingsScreenPreviewContent(pinDeveloperTools: Boolean = false) {
    SettingsScreen(
        onDeveloperToolsClick = {},
        onDiagnosticLogsClick = {},
        onNavigateBack = {},
        onServersClick = {},
        onAppearanceClick = {},
        onPrivacySecurityClick = {},
        onStorageClick = {},
        onAboutClick = {},
        sessionCacheSizeLabel = UiText.resource(R.string.settings_session_cache_empty),
        onRefreshSessionCacheSize = {},
        versionLabel = aboutVersionLabel("1.0", "1"),
        supportsFollowUpDelivery = true,
        pinDeveloperTools = pinDeveloperTools,
    )
}
