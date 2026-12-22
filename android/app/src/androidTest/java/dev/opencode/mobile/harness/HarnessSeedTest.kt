package dev.opencode.mobile.harness

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dagger.hilt.android.EntryPointAccessors
import dev.opencode.mobile.di.StoreScreenshotEntryPoint
import dev.opencode.mobile.domain.connection.ConnectionProfile
import dev.opencode.mobile.domain.connection.ServerProtocol
import dev.opencode.mobile.domain.preferences.AnalyticsConsentPreferences
import dev.opencode.mobile.domain.preferences.AppOnboardingPreferences
import dev.opencode.mobile.domain.preferences.HomeDisplayPreferences
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith

// Throwaway: seeds a Connection Profile for the scenario harness, then exits.
@RunWith(AndroidJUnit4::class)
class HarnessSeedTest {
    @Test
    fun seed() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val args = InstrumentationRegistry.getArguments()
        val url = args.getString("harnessUrl", "http://10.0.2.2:4096")
        val password = args.getString("harnessPassword", "")
        val protocol = if (args.getString("harnessProtocol") == "v1") ServerProtocol.V1 else ServerProtocol.V2
        val entryPoint =
            EntryPointAccessors.fromApplication(
                instrumentation.targetContext.applicationContext,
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
                    name = "Scenario harness",
                ),
                protocol,
            )
            // harnessWorktrees: comma-separated paths (harness --projects N); harnessWorktree: one path.
            val worktrees =
                (args.getString("harnessWorktrees").orEmpty().split(',') + listOfNotNull(args.getString("harnessWorktree")))
                    .map(String::trim)
                    .filter(String::isNotEmpty)
                    .distinct()
            val store = entryPoint.connectionProfileStore()
            worktrees.forEach { worktree ->
                store.addWorktree(store.activeProfile()?.baseUrl ?: url, worktree)
            }
        }
        AppOnboardingPreferences.markCompleted()
        // Past onboarding reads as an existing install, which would get the Recents promo over Home.
        HomeDisplayPreferences.finishRecentsPromo()
        AnalyticsConsentPreferences.updateProductAnalyticsConsented(false)
        // The credential store writes with SharedPreferences.apply(); let it reach disk before the runner kills the process.
        Thread.sleep(2_000)
    }
}
