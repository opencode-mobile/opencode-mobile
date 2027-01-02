#if DEBUG
import FactoryKit
import SwiftUI

enum StoreScreenshotLaunchEnvironment {
    static var serverURL: String? {
        value(forKey: "OPENCODE_STORE_SERVER_URL")
    }

    static var serverPassword: String {
        value(forKey: "OPENCODE_STORE_SERVER_PASSWORD") ?? "store-screenshots"
    }

    /// A second saved server that is never contacted, for screens that list servers.
    static var otherServerURL: String? {
        value(forKey: "OPENCODE_STORE_OTHER_SERVER_URL")
    }

    static var isEnabled: Bool { serverURL != nil }

    /// `XCUIApplication.launchEnvironment` is dropped when the scheme uses
    /// launch-scheme args/env, so also accept `-KEY value` launch arguments.
    static func value(forKey key: String) -> String? {
        let env = ProcessInfo.processInfo.environment[key]?
            .trimmingCharacters(in: .whitespacesAndNewlines)
        if let env, !env.isEmpty { return env }
        let args = ProcessInfo.processInfo.arguments
        if let index = args.firstIndex(of: "-\(key)"),
           args.indices.contains(index + 1)
        {
            let value = args[index + 1].trimmingCharacters(in: .whitespacesAndNewlines)
            return value.isEmpty ? nil : value
        }
        return nil
    }
}

/// Wipes leftover app state, seeds a fixture Connection Profile, then shows Home.
struct StoreScreenshotSeedingHost: View {
    @State private var isReady = false
    @State private var seedFailure: String?

    var body: some View {
        Group {
            if let seedFailure {
                // Surfaced so StoreScreenshotUITests can fail with the cause instead of timing out.
                Text("Store screenshot seed failed: \(seedFailure)")
                    .font(OpenCodeTypography.caption)
                    .foregroundStyle(OpenCodeColors.textBase)
                    .multilineTextAlignment(.center)
                    .padding(24)
                    .accessibilityIdentifier("storeScreenshotSeedFailed")
            } else if isReady {
                AppRootView()
            } else {
                OpenCodeStatusStack(
                    title: "Loading sessions",
                    subtitle: "Checking server…",
                    accessibilityIdentifier: "appRootLoading"
                )
            }
        }
        .task {
            seedFailure = await StoreScreenshotSeeder.seed()
            isReady = true
        }
    }
}

@MainActor
enum StoreScreenshotSeeder {
    /// Returns a description of the failure, or nil when the fixture profile was seeded.
    static func seed() async -> String? {
        guard let serverURL = StoreScreenshotLaunchEnvironment.serverURL else { return nil }
        await wipePriorState()
        ThemeManager.shared.clearAll()
        AppOnboardingPreferences.shared.markCompleted()
        // Past onboarding reads as an existing install, which would get the Recents promo over Home.
        HomeDisplayPreferences.shared.finishRecentsPromo()
        SupportPromptPreferences.shared.finish()
        // Past onboarding reads as an existing install, which would get the Timeline Style picker.
        SessionChatDisplayPreferences.shared.setTimelineStyle(.activityCard)
        AnalyticsConsentPreferences.shared.setProductAnalyticsConsented(true)
        // A fresh install starts on Activity Card; the seeded profile would otherwise read as an existing install.
        SessionChatDisplayPreferences.shared.setTimelineStyle(.activityCard)

        let profile = ConnectionProfile(
            baseURL: serverURL,
            username: ConnectionProfile.defaultUsername,
            password: StoreScreenshotLaunchEnvironment.serverPassword,
            serverProtocol: nil,
            // The automatic badge color comes from the id, so a random one changes every capture.
            id: "studio-mac",
            name: "Studio Mac"
        )
        do {
            let store = Container.shared.connectionProfileStore()
            if let otherURL = StoreScreenshotLaunchEnvironment.otherServerURL {
                // Saved first, so the fixture server ends up active.
                try await store.saveProfile(ConnectionProfile(
                    baseURL: otherURL,
                    username: ConnectionProfile.defaultUsername,
                    password: StoreScreenshotLaunchEnvironment.serverPassword,
                    serverProtocol: .v2,
                    id: "home-server",
                    name: "Home server"
                ))
            }
            try await Container.shared.connectionSessionCoordinator().saveProfile(profile)
            var saved = await store.activeProfile() ?? profile
            saved.password = profile.password
            if !saved.id.isEmpty {
                try Container.shared.secureCredentialStore().writePassword(
                    serverBaseURL: saved.id,
                    password: saved.password
                )
            }
            // Keychain reload can drop the password in the UI-test host; keep it in memory.
            Container.shared.activeConnectionManager().apply(saved)
            _ = try? await Container.shared.activeConnectionManager().probeActive()
            let projects = (try? await Container.shared.projectRepository().listProjects()) ?? []
            let worktrees = projects.map(\.worktree)
            let seeded = worktrees.isEmpty
                ? [
                    "/Users/example/Projects/opencode-mobile",
                    "/Users/example/Projects/artifact-publisher",
                    "/Users/example/Projects/web-app",
                    "/Users/example/Projects/api-server",
                ]
                : worktrees
            await store.setAddedWorktrees(serverBaseURL: saved.normalizedBaseURL, worktrees: seeded)
            return nil
        } catch {
            DiagnosticLog.error(.connection, "store screenshot seed failed", error: error)
            return String(describing: error)
        }
    }

    /// Same surfaces as `Container.clearAllData()`, awaited so Home cannot race the wipe.
    private static func wipePriorState() async {
        await Container.shared.connectionSessionCoordinator().clearConnectionData()
        Container.shared.projectionCaches().clearAll()
        await Container.shared.sessionCache().clearAll()
        ThemeManager.shared.clearAll()
        HomeDisplayPreferences.shared.clear()
        AppearancePreferences.shared.clear()
        AnalyticsConsentPreferences.shared.clear()
        AppOnboardingPreferences.shared.clear()
        PerformanceOverlayPreferences.shared.clear()
        DeveloperToolsPreferences.shared.clear()
        SessionChatDisplayPreferences.shared.clear()
        SplitPanePreferences.shared.clear()
        FeatureFlags.shared.clearOverrides()
        MessageContentPreparer.shared.clearDocumentCache()
        BlockDecorationCache.shared.clear()
        await Container.codeHighlighter.trim(.critical)
        DiagnosticLogBuffer.shared.clear()
    }
}
#endif
