package dev.opencode.mobile.harness

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.opencode.mobile.domain.connection.ServerProtocol
import org.junit.Test
import org.junit.runner.RunWith

// Throwaway: seeds a Connection Profile for the scenario harness, then exits.
@RunWith(AndroidJUnit4::class)
class HarnessSeedTest {
    @Test
    fun seed() {
        val args = InstrumentationRegistry.getArguments()
        seedConnectionProfile(
            url = args.getString("harnessUrl", "http://10.0.2.2:4096"),
            password = args.getString("harnessPassword", ""),
            name = "Scenario harness",
            // harnessWorktrees: comma-separated paths (harness --projects N); harnessWorktree: one path.
            worktrees =
                (args.getString("harnessWorktrees").orEmpty().split(',') + listOfNotNull(args.getString("harnessWorktree")))
                    .map(String::trim)
                    .filter(String::isNotEmpty)
                    .distinct(),
            protocol = if (args.getString("harnessProtocol") == "v1") ServerProtocol.V1 else ServerProtocol.V2,
        )
        // The credential store writes with SharedPreferences.apply(); let it reach disk before the runner kills the process.
        Thread.sleep(2_000)
    }
}
