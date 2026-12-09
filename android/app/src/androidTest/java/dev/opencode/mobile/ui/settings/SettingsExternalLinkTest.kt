package dev.opencode.mobile.ui.settings

import android.content.ClipboardManager
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import dev.opencode.mobile.R
import dev.opencode.mobile.SourceCode
import dev.opencode.mobile.domain.message.FollowUpDelivery
import dev.opencode.mobile.domain.preferences.SessionChatTimelineStyle
import dev.opencode.mobile.domain.text.UiText
import dev.opencode.mobile.platform.ExternalLaunchResult
import dev.opencode.mobile.platform.ExternalLauncher
import dev.opencode.mobile.platform.ExternalTarget
import dev.opencode.mobile.platform.ProvideExternalOpener
import dev.opencode.mobile.theme.OpenCodeTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Settings → Source Code on a device where no app opens a web link: it crashed the app (#1229). */
class SettingsExternalLinkTest {
    @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private val opened = mutableListOf<ExternalTarget>()

    /** A device with no browser: every link comes back with no app to open it. */
    private val noBrowser =
        object : ExternalLauncher {
            override fun open(target: ExternalTarget): ExternalLaunchResult {
                opened += target
                return ExternalLaunchResult.NoHandler(copyable = (target as? ExternalTarget.Web)?.url)
            }
        }

    @Test
    fun sourceCode_withNoBrowser_saysSoAndOffersToCopyTheLink() {
        composeTestRule.setContent {
            ProvideExternalOpener(launcher = noBrowser) {
                OpenCodeTheme { Settings() }
            }
        }

        composeTestRule.onNodeWithTag("settingsSourceCode").performScrollTo().performClick()

        assertEquals(listOf<ExternalTarget>(ExternalTarget.Web(SourceCode.URL)), opened)
        val activity = composeTestRule.activity
        composeTestRule.onNodeWithText(activity.getString(R.string.external_open_no_handler_link)).assertIsDisplayed()

        composeTestRule.onNodeWithText(activity.getString(R.string.external_open_copy_link)).performClick()
        composeTestRule.waitForIdle()
        val clip = activity.getSystemService(ClipboardManager::class.java).primaryClip
        assertEquals(SourceCode.URL, clip?.getItemAt(0)?.text?.toString())
    }

    @Composable
    private fun Settings() {
        SettingsScreen(
            onDeveloperToolsClick = {},
            onDiagnosticLogsClick = {},
            onNavigateBack = {},
            onServersClick = {},
            onAppearanceClick = {},
            onClearData = {},
            onClearSessionCache = {},
            sessionCacheSizeLabel = UiText.resource(R.string.settings_session_cache_empty),
            onRefreshSessionCacheSize = {},
            version = "1.0",
            build = "1",
            hideUserDirectoryPrefix = false,
            onHideUserDirectoryPrefixChange = {},
            recentWindowHours = 24,
            onRecentWindowHoursChange = {},
            collapseConsecutiveToolCalls = true,
            onCollapseConsecutiveToolCallsChange = {},
            timelineStyle = SessionChatTimelineStyle.entries.first(),
            onTimelineStyleChange = {},
            followUpDelivery = FollowUpDelivery.Steer,
            onFollowUpDeliveryChange = {},
            supportsFollowUpDelivery = true,
            productAnalyticsConsented = false,
            onProductAnalyticsConsentedChange = {},
        )
    }
}
