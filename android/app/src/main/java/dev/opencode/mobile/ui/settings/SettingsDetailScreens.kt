package dev.opencode.mobile.ui.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.opencode.mobile.PrivacyPolicy
import dev.opencode.mobile.ProductAnalytics
import dev.opencode.mobile.ProductPresentedScreenViewEffect
import dev.opencode.mobile.R
import dev.opencode.mobile.SourceCode
import dev.opencode.mobile.SupportLinks
import dev.opencode.mobile.domain.preferences.SupportPromptPreferences
import dev.opencode.mobile.domain.text.UiText
import dev.opencode.mobile.platform.AppClipboard
import dev.opencode.mobile.platform.ExternalTarget
import dev.opencode.mobile.platform.LocalExternalOpener
import dev.opencode.mobile.theme.OpenCodeTheme
import dev.opencode.mobile.theme.openCodeColor
import dev.opencode.mobile.ui.components.OpenCodeDialog
import dev.opencode.mobile.ui.components.OpenCodeDialogOption
import dev.opencode.mobile.ui.components.OpenCodeListItem
import dev.opencode.mobile.ui.components.OpenCodeListItemAccessory
import dev.opencode.mobile.ui.components.OpenCodeListItemStyle
import dev.opencode.mobile.ui.components.OpenCodeReadableColumn
import dev.opencode.mobile.ui.components.OpenCodeSplitPaneDetailControl
import dev.opencode.mobile.ui.components.OpenCodeTopBar
import dev.opencode.mobile.ui.components.StartDecorator
import dev.opencode.mobile.ui.components.openCodeDetailLeading
import dev.opencode.mobile.ui.icons.OpenCodeIcons
import dev.opencode.mobile.ui.text.resolve

/** A Settings detail: its top bar over a scrolling column of card rows. */
@Composable
private fun SettingsDetailScaffold(
    title: String,
    onNavigateBack: () -> Unit,
    detailControl: OpenCodeSplitPaneDetailControl?,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier = modifier.fillMaxSize()) {
        OpenCodeTopBar(
            title = title,
            leading = openCodeDetailLeading(detailControl, onNavigateBack),
            showDivider = true,
        )
        OpenCodeReadableColumn(modifier = Modifier.weight(1f)) {
            Column(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(top = 16.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                content = content,
            )
        }
    }
}

/** Settings › Privacy & security (#1250): App Lock, Analytics & crash reports, Privacy Policy. */
@Composable
fun PrivacySecurityScreen(
    onNavigateBack: () -> Unit,
    appLockEnabled: Boolean,
    appLockAvailable: Boolean,
    onAppLockEnabledChange: (Boolean) -> Unit,
    productAnalyticsConsented: Boolean,
    onProductAnalyticsConsentedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    detailControl: OpenCodeSplitPaneDetailControl? = null,
) {
    val externalOpener = LocalExternalOpener.current
    SettingsDetailScaffold(
        title = stringResource(R.string.settings_privacy_security_title),
        onNavigateBack = onNavigateBack,
        detailControl = detailControl,
        modifier = modifier,
    ) {
        val appLockTitle = stringResource(R.string.settings_app_lock_title)
        OpenCodeListItem(
            title = appLockTitle,
            subtitle =
                stringResource(
                    if (appLockAvailable) {
                        R.string.settings_app_lock_subtitle_available
                    } else {
                        R.string.settings_app_lock_subtitle_unavailable
                    },
                ),
            style = OpenCodeListItemStyle.Card,
            startDecorator = StartDecorator.Icon(OpenCodeIcons.Lock, appLockTitle),
            accessory =
                OpenCodeListItemAccessory.Toggle(
                    checked = appLockEnabled,
                    onCheckedChange = { enabled ->
                        if (enabled && !appLockAvailable) return@Toggle
                        onAppLockEnabledChange(enabled)
                        logToggle(
                            ProductAnalytics.Screen.SETTINGS_PRIVACY_SECURITY,
                            ProductAnalytics.Action.SETTINGS_TOGGLE_APP_LOCK,
                            enabled,
                        )
                    },
                ),
            modifier = Modifier.padding(horizontal = 16.dp),
        )

        OpenCodeListItem(
            title = stringResource(R.string.settings_analytics_title),
            subtitle = stringResource(R.string.settings_analytics_subtitle),
            style = OpenCodeListItemStyle.Card,
            startDecorator =
                StartDecorator.Icon(OpenCodeIcons.Description, stringResource(R.string.settings_analytics_label)),
            accessory =
                OpenCodeListItemAccessory.Toggle(
                    checked = productAnalyticsConsented,
                    onCheckedChange = { enabled ->
                        // Log after the consent change so a revoke is dropped by the
                        // consent gate instead of being recorded on the way out.
                        onProductAnalyticsConsentedChange(enabled)
                        logToggle(
                            ProductAnalytics.Screen.SETTINGS_PRIVACY_SECURITY,
                            ProductAnalytics.Action.SETTINGS_TOGGLE_PRODUCT_ANALYTICS,
                            enabled,
                        )
                    },
                ),
            modifier = Modifier.padding(horizontal = 16.dp),
        )

        val privacyPolicyTitle = stringResource(R.string.settings_privacy_policy_title)
        OpenCodeListItem(
            title = privacyPolicyTitle,
            subtitle = stringResource(R.string.settings_privacy_policy_subtitle),
            style = OpenCodeListItemStyle.Card,
            startDecorator = StartDecorator.Icon(OpenCodeIcons.Description, privacyPolicyTitle),
            accessory = OpenCodeListItemAccessory.Disclosure,
            onClick = {
                log(ProductAnalytics.Screen.SETTINGS_PRIVACY_SECURITY, ProductAnalytics.Action.SETTINGS_OPEN_PRIVACY_POLICY)
                externalOpener.open(ExternalTarget.Web(PrivacyPolicy.URL))
            },
            modifier = Modifier.padding(horizontal = 16.dp),
        )
    }
}

/** Settings › Storage (#1250): the Session Cache size, Clear Session Cache, Clear All Data. */
@Composable
fun StorageScreen(
    onNavigateBack: () -> Unit,
    sessionCacheSizeLabel: UiText,
    onRefreshSessionCacheSize: () -> Unit,
    onClearSessionCache: () -> Unit,
    onClearData: () -> Unit,
    modifier: Modifier = Modifier,
    detailControl: OpenCodeSplitPaneDetailControl? = null,
) {
    var showClearSessionCacheConfirmation by remember { mutableStateOf(false) }
    var showClearConfirmation by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { onRefreshSessionCacheSize() }
    ProductPresentedScreenViewEffect(
        screenId = ProductAnalytics.Screen.SETTINGS_CLEAR_CACHE_CONFIRM,
        presentation = ProductAnalytics.Presentation.DIALOG,
        visible = showClearSessionCacheConfirmation,
    )
    ProductPresentedScreenViewEffect(
        screenId = ProductAnalytics.Screen.SETTINGS_CLEAR_ALL_DATA_CONFIRM,
        presentation = ProductAnalytics.Presentation.DIALOG,
        visible = showClearConfirmation,
    )

    SettingsDetailScaffold(
        title = stringResource(R.string.settings_storage_title),
        onNavigateBack = onNavigateBack,
        detailControl = detailControl,
        modifier = modifier,
    ) {
        OpenCodeListItem(
            title = stringResource(R.string.settings_session_cache_size),
            subtitle = sessionCacheSizeLabel.resolve(),
            style = OpenCodeListItemStyle.Card,
            startDecorator =
                StartDecorator.Icon(OpenCodeIcons.Archive, stringResource(R.string.settings_session_cache_size_label)),
            modifier = Modifier.padding(horizontal = 16.dp),
        )

        val clearSessionCacheTitle = stringResource(R.string.settings_clear_session_cache_title)
        OpenCodeListItem(
            title = clearSessionCacheTitle,
            subtitle = stringResource(R.string.settings_clear_session_cache_subtitle),
            style = OpenCodeListItemStyle.Card,
            startDecorator = StartDecorator.Icon(OpenCodeIcons.Close, clearSessionCacheTitle),
            onClick = {
                log(ProductAnalytics.Screen.SETTINGS_STORAGE, ProductAnalytics.Action.SETTINGS_CLEAR_SESSION_CACHE)
                showClearSessionCacheConfirmation = true
            },
            modifier = Modifier.padding(horizontal = 16.dp),
        )

        val clearAllDataTitle = stringResource(R.string.settings_clear_all_data_title)
        OpenCodeListItem(
            title = clearAllDataTitle,
            subtitle = stringResource(R.string.settings_clear_all_data_subtitle),
            style = OpenCodeListItemStyle.Card,
            startDecorator = StartDecorator.Icon(OpenCodeIcons.Close, clearAllDataTitle),
            onClick = {
                log(ProductAnalytics.Screen.SETTINGS_STORAGE, ProductAnalytics.Action.SETTINGS_CLEAR_ALL_DATA)
                showClearConfirmation = true
            },
            modifier = Modifier.padding(horizontal = 16.dp),
        )
    }

    OpenCodeDialog(
        visible = showClearSessionCacheConfirmation,
        title = stringResource(R.string.settings_clear_session_cache_dialog_title),
        subtitle = stringResource(R.string.settings_clear_session_cache_dialog_message),
        primaryOption =
            OpenCodeDialogOption(
                title = stringResource(R.string.settings_clear),
                onClick = {
                    log(ProductAnalytics.Screen.SETTINGS_CLEAR_CACHE_CONFIRM, ProductAnalytics.Action.CLEAR_CACHE_CONFIRM)
                    showClearSessionCacheConfirmation = false
                    onClearSessionCache()
                },
            ),
        secondaryOption =
            OpenCodeDialogOption(
                title = stringResource(R.string.common_cancel),
                onClick = {
                    log(ProductAnalytics.Screen.SETTINGS_CLEAR_CACHE_CONFIRM, ProductAnalytics.Action.CLEAR_CACHE_CANCEL)
                    showClearSessionCacheConfirmation = false
                },
            ),
        onDismissRequest = { showClearSessionCacheConfirmation = false },
    )

    OpenCodeDialog(
        visible = showClearConfirmation,
        title = stringResource(R.string.settings_clear_all_data_dialog_title),
        subtitle = stringResource(R.string.settings_clear_all_data_dialog_message),
        primaryOption =
            OpenCodeDialogOption(
                title = stringResource(R.string.settings_clear),
                onClick = {
                    // Clearing all data also clears consent, so this must be logged first.
                    log(ProductAnalytics.Screen.SETTINGS_CLEAR_ALL_DATA_CONFIRM, ProductAnalytics.Action.CLEAR_ALL_DATA_CONFIRM)
                    showClearConfirmation = false
                    onClearData()
                },
            ),
        secondaryOption =
            OpenCodeDialogOption(
                title = stringResource(R.string.common_cancel),
                onClick = {
                    log(ProductAnalytics.Screen.SETTINGS_CLEAR_ALL_DATA_CONFIRM, ProductAnalytics.Action.CLEAR_ALL_DATA_CANCEL)
                    showClearConfirmation = false
                },
            ),
        onDismissRequest = { showClearConfirmation = false },
    )
}

/** Test tags of Settings › About. */
object AboutTags {
    const val VERSION = "settingsVersion"
    const val SOURCE_CODE = "settingsSourceCode"
    const val SUPPORT_US = "settingsSupportUs"
    const val DEVELOPER_TOOLS = "settingsDeveloperTools"
}

/**
 * Settings › About (#1250): the version ("1.2.3 (45)", tap to copy), the source link,
 * Support us (#1430) and Developer Tools.
 */
@Composable
fun AboutScreen(
    onNavigateBack: () -> Unit,
    versionLabel: String,
    onSupportUsClick: () -> Unit,
    onDeveloperToolsClick: () -> Unit,
    modifier: Modifier = Modifier,
    detailControl: OpenCodeSplitPaneDetailControl? = null,
    developerToolsSelected: Boolean = false,
) {
    val context = LocalContext.current
    val externalOpener = LocalExternalOpener.current
    SettingsDetailScaffold(
        title = stringResource(R.string.settings_about_title),
        onNavigateBack = onNavigateBack,
        detailControl = detailControl,
        modifier = modifier,
    ) {
        val versionTitle = stringResource(R.string.settings_version)
        OpenCodeListItem(
            title = versionTitle,
            subtitle = versionLabel,
            style = OpenCodeListItemStyle.Card,
            startDecorator = StartDecorator.Icon(OpenCodeIcons.Description, versionTitle),
            onClick = { AppClipboard.copyText(context, label = versionTitle, text = versionLabel) },
            modifier = Modifier.padding(horizontal = 16.dp).testTag(AboutTags.VERSION),
        )

        val sourceCodeTitle = stringResource(R.string.settings_source_code_title)
        OpenCodeListItem(
            title = sourceCodeTitle,
            subtitle = stringResource(R.string.settings_source_code_subtitle),
            style = OpenCodeListItemStyle.Card,
            startDecorator = StartDecorator.Icon(OpenCodeIcons.Code, sourceCodeTitle),
            accessory = OpenCodeListItemAccessory.Disclosure,
            onClick = { externalOpener.open(ExternalTarget.Web(SourceCode.URL)) },
            modifier = Modifier.padding(horizontal = 16.dp).testTag(AboutTags.SOURCE_CODE),
        )

        val supportUsTitle = stringResource(R.string.settings_support_us_title)
        OpenCodeListItem(
            title = supportUsTitle,
            subtitle = stringResource(R.string.settings_support_us_subtitle),
            style = OpenCodeListItemStyle.Card,
            startDecorator = StartDecorator.Icon(OpenCodeIcons.Heart, supportUsTitle),
            accessory = OpenCodeListItemAccessory.Disclosure,
            onClick = {
                log(ProductAnalytics.Screen.SETTINGS_ABOUT, ProductAnalytics.Action.SETTINGS_OPEN_SUPPORT_US)
                onSupportUsClick()
            },
            modifier = Modifier.padding(horizontal = 16.dp).testTag(AboutTags.SUPPORT_US),
        )

        DeveloperToolsRow(
            selected = developerToolsSelected,
            onClick = onDeveloperToolsClick,
            modifier = Modifier.padding(horizontal = 16.dp).testTag(AboutTags.DEVELOPER_TOOLS),
        )
    }
}

/** Test tags of Settings › About › Support us. */
object SupportUsTags {
    const val RATE_APP = "settingsRateApp"
    const val STAR_ON_GITHUB = "settingsStarOnGitHub"
    const val FOLLOW_ON_X = "settingsFollowOnX"
}

/**
 * Settings › About › Support us (#1430): the store page, the GitHub repository and the developer's
 * X profile. Opening it ends the one-time popup, which only leads here.
 */
@Composable
fun SupportUsScreen(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    detailControl: OpenCodeSplitPaneDetailControl? = null,
) {
    val context = LocalContext.current
    val externalOpener = LocalExternalOpener.current
    LaunchedEffect(Unit) { SupportPromptPreferences.finish() }
    SettingsDetailScaffold(
        title = stringResource(R.string.settings_support_us_title),
        onNavigateBack = onNavigateBack,
        detailControl = detailControl,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 40.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            AppMark(size = 72.dp)
            Text(
                text = stringResource(R.string.support_us_body),
                style = MaterialTheme.typography.bodyLarge,
                color = openCodeColor("text-base"),
                textAlign = TextAlign.Center,
            )
        }

        val rateAppTitle = stringResource(R.string.settings_rate_app_title)
        OpenCodeListItem(
            title = rateAppTitle,
            subtitle = stringResource(R.string.settings_rate_app_subtitle),
            style = OpenCodeListItemStyle.Card,
            startDecorator = StartDecorator.Icon(OpenCodeIcons.RateReview, rateAppTitle),
            accessory = OpenCodeListItemAccessory.Disclosure,
            onClick = {
                log(ProductAnalytics.Screen.SETTINGS_SUPPORT_US, ProductAnalytics.Action.SETTINGS_RATE_APP)
                externalOpener.open(ExternalTarget.StoreListing(context.packageName))
            },
            modifier = Modifier.padding(horizontal = 16.dp).testTag(SupportUsTags.RATE_APP),
        )

        val starOnGitHubTitle = stringResource(R.string.settings_star_on_github_title)
        OpenCodeListItem(
            title = starOnGitHubTitle,
            subtitle = SourceCode.REPOSITORY,
            style = OpenCodeListItemStyle.Card,
            startDecorator = StartDecorator.Icon(OpenCodeIcons.Star, starOnGitHubTitle),
            accessory = OpenCodeListItemAccessory.Disclosure,
            onClick = {
                log(ProductAnalytics.Screen.SETTINGS_SUPPORT_US, ProductAnalytics.Action.SETTINGS_STAR_ON_GITHUB)
                externalOpener.open(ExternalTarget.Web(SupportLinks.GITHUB))
            },
            modifier = Modifier.padding(horizontal = 16.dp).testTag(SupportUsTags.STAR_ON_GITHUB),
        )

        val followOnXTitle = stringResource(R.string.settings_follow_on_x_title)
        OpenCodeListItem(
            title = followOnXTitle,
            subtitle = SupportLinks.X_HANDLE,
            style = OpenCodeListItemStyle.Card,
            startDecorator = StartDecorator.Icon(OpenCodeIcons.AtSign, followOnXTitle),
            accessory = OpenCodeListItemAccessory.Disclosure,
            onClick = {
                log(ProductAnalytics.Screen.SETTINGS_SUPPORT_US, ProductAnalytics.Action.SETTINGS_FOLLOW_ON_X)
                externalOpener.open(ExternalTarget.Web(SupportLinks.X_PROFILE))
            },
            modifier = Modifier.padding(horizontal = 16.dp).testTag(SupportUsTags.FOLLOW_ON_X),
        )
    }
}

/** The app icon as a rounded tile. Decorative. */
@Composable
internal fun AppMark(
    size: Dp,
    modifier: Modifier = Modifier,
) {
    Image(
        painter = painterResource(R.drawable.app_mark),
        contentDescription = null,
        modifier = modifier.size(size).clip(RoundedCornerShape(size * APP_MARK_CORNER_FRACTION)),
    )
}

/** Close to the corner both launchers give the icon. */
private const val APP_MARK_CORNER_FRACTION = 0.23f

private fun log(
    screenId: String,
    actionId: String,
) {
    ProductAnalytics.logUserAction(screenId = screenId, actionId = actionId)
}

private fun logToggle(
    screenId: String,
    actionId: String,
    enabled: Boolean,
) {
    ProductAnalytics.logUserAction(
        screenId = screenId,
        actionId = actionId,
        parameters = mapOf(ProductAnalytics.Param.OUTCOME to if (enabled) "enabled" else "disabled"),
    )
}

@Preview(showBackground = true)
@Composable
private fun AboutScreenPreview() {
    OpenCodeTheme(darkTheme = false) {
        AboutScreen(onNavigateBack = {}, versionLabel = aboutVersionLabel("1.0", "1"), onSupportUsClick = {}, onDeveloperToolsClick = {})
    }
}

@Preview(showBackground = true)
@Composable
private fun SupportUsScreenPreview() {
    OpenCodeTheme(darkTheme = false) {
        SupportUsScreen(onNavigateBack = {})
    }
}
