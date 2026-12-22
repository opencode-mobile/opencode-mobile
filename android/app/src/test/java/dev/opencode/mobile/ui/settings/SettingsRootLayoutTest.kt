package dev.opencode.mobile.ui.settings

import dev.opencode.mobile.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SettingsRootLayoutTest {
    @Test
    fun rows_followTheAppDataHelpOrder() {
        assertEquals(
            listOf(
                SettingsRootRow.Servers,
                SettingsRootRow.Notifications,
                SettingsRootRow.Agents,
                SettingsRootRow.Appearance,
                SettingsRootRow.Language,
                SettingsRootRow.Home,
                SettingsRootRow.SessionChat,
                SettingsRootRow.PrivacySecurity,
                SettingsRootRow.Storage,
                SettingsRootRow.SendFeedback,
                SettingsRootRow.GitHubIssue,
                SettingsRootRow.DiagnosticLogs,
                SettingsRootRow.WhatsNew,
                SettingsRootRow.About,
            ),
            SettingsRootLayout.rows(pinDeveloperTools = false),
        )
    }

    @Test
    fun sections_haveServerAppDataHelpHeaders() {
        assertEquals(
            listOf(
                R.string.settings_section_server,
                R.string.settings_section_app,
                R.string.settings_section_data,
                R.string.settings_section_help,
            ),
            SettingsRootLayout.sections(pinDeveloperTools = false).map { it.titleRes },
        )
    }

    @Test
    fun pinnedDeveloperTools_isTheFirstRow_withoutAHeader() {
        val sections = SettingsRootLayout.sections(pinDeveloperTools = true)

        assertEquals(listOf(SettingsRootRow.DeveloperToolsPinned), sections.first().rows)
        assertNull(sections.first().titleRes)
        assertEquals(
            listOf(SettingsRootRow.DeveloperToolsPinned) + SettingsRootLayout.rows(pinDeveloperTools = false),
            SettingsRootLayout.rows(pinDeveloperTools = true),
        )
    }

    @Test
    fun speechModels_followsSessionChat_onlyWhereDictationRuns() {
        val rows = SettingsRootLayout.rows(pinDeveloperTools = false, speechModels = true)

        assertEquals(SettingsRootRow.SpeechModels, rows[rows.indexOf(SettingsRootRow.SessionChat) + 1])
        assertEquals(
            rows - SettingsRootRow.SpeechModels,
            SettingsRootLayout.rows(pinDeveloperTools = false),
        )
    }

    @Test
    fun versionLabel_joinsVersionAndBuild() {
        assertEquals("1.2.3 (45)", aboutVersionLabel("1.2.3", "45"))
    }
}
