package dev.opencode.mobile.harness

import androidx.test.platform.app.InstrumentationRegistry
import dagger.hilt.android.EntryPointAccessors
import dev.opencode.mobile.di.StoreScreenshotEntryPoint
import dev.opencode.mobile.domain.connection.ConnectionProfile
import dev.opencode.mobile.domain.connection.ServerProtocol
import dev.opencode.mobile.domain.preferences.AnalyticsConsentPreferences
import dev.opencode.mobile.domain.preferences.AppOnboardingPreferences
import dev.opencode.mobile.domain.preferences.HomeDisplayPreferences
import kotlinx.coroutines.runBlocking

/** Replaces the app's servers with one that has [worktrees] on Home, past onboarding and one-time sheets. */
fun seedConnectionProfile(
    url: String,
    password: String,
    name: String,
    worktrees: List<String>,
    protocol: ServerProtocol = ServerProtocol.V2,
) {
    val entryPoint =
        EntryPointAccessors.fromApplication(
            InstrumentationRegistry.getInstrumentation().targetContext.applicationContext,
            StoreScreenshotEntryPoint::class.java,
        )
    runBlocking {
        val coordinator = entryPoint.connectionSessionCoordinator()
        coordinator.clearConnectionData()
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
        val store = entryPoint.connectionProfileStore()
        worktrees.forEach { worktree ->
            store.addWorktree(store.activeProfile()?.baseUrl ?: url, worktree)
        }
    }
    AppOnboardingPreferences.markCompleted()
    // Past onboarding reads as an existing install, which would get the Recents promo over Home.
    HomeDisplayPreferences.finishRecentsPromo()
    AnalyticsConsentPreferences.updateProductAnalyticsConsented(false)
}
