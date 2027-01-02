package dev.opencode.mobile.harness

import androidx.test.platform.app.InstrumentationRegistry
import dagger.hilt.android.EntryPointAccessors
import dev.opencode.mobile.di.StoreScreenshotEntryPoint
import dev.opencode.mobile.domain.connection.ConnectionProfile
import dev.opencode.mobile.domain.connection.ServerProtocol
import dev.opencode.mobile.domain.preferences.AnalyticsConsentPreferences
import dev.opencode.mobile.domain.preferences.AppOnboardingPreferences
import dev.opencode.mobile.domain.preferences.HomeDisplayPreferences
import dev.opencode.mobile.domain.preferences.SupportPromptPreferences
import kotlinx.coroutines.runBlocking

/**
 * Replaces the app's servers with one that has [worktrees] on Home, past onboarding and one-time sheets.
 * [otherServers] are saved too, but never contacted.
 */
fun seedConnectionProfile(
    url: String,
    password: String,
    name: String,
    worktrees: List<String>,
    protocol: ServerProtocol = ServerProtocol.V2,
    otherServers: List<ConnectionProfile> = emptyList(),
) {
    val entryPoint =
        EntryPointAccessors.fromApplication(
            InstrumentationRegistry.getInstrumentation().targetContext.applicationContext,
            StoreScreenshotEntryPoint::class.java,
        )
    runBlocking {
        val coordinator = entryPoint.connectionSessionCoordinator()
        coordinator.clearConnectionData()
        val store = entryPoint.connectionProfileStore()
        // Saved first, so the server at [url] ends up active.
        otherServers.forEach { store.saveProfile(it) }
        coordinator.saveProfile(
            ConnectionProfile(
                baseUrl = url,
                username = "opencode",
                password = password,
                serverProtocol = protocol,
                // The automatic badge color comes from the id, so a random one changes every capture.
                id = name.lowercase().replace(' ', '-'),
                name = name,
            ),
            protocol,
        )
        worktrees.forEach { worktree ->
            store.addWorktree(store.activeProfile()?.baseUrl ?: url, worktree)
        }
    }
    AppOnboardingPreferences.markCompleted()
    // Past onboarding reads as an existing install, which would get the Recents promo over Home.
    HomeDisplayPreferences.finishRecentsPromo()
    SupportPromptPreferences.finish()
    AnalyticsConsentPreferences.updateProductAnalyticsConsented(false)
}
