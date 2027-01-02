import FactoryKit
import Observation
import SwiftUI

enum AppRootState: Equatable {
    case loading
    case appOnboarding
    case home
}

@MainActor
@Observable
final class AppRootViewModel {
    private(set) var state: AppRootState = .loading
    private(set) var pendingPresentConnectionSetup = false

    private let connectionProfileStore: any ConnectionProfileStore
    private let activeConnectionManager: ActiveConnectionManager
    private let connectionSessionCoordinator: ConnectionSessionCoordinator
    private let worldSignals: SceneWorldSignals
    private let appOnboardingPreferences: AppOnboardingPreferences
    private let sessionChatDisplayPreferences: SessionChatDisplayPreferences
    private let homeDisplayPreferences: HomeDisplayPreferences
    private let supportPromptPreferences: SupportPromptPreferences
    private let newFeatures: NewFeatureStore
    private let whatsNew: WhatsNewStore
    /// Home's model, built the first time Home opens and kept for the app's life, so a profile
    /// switch reuses it instead of leaving a discarded model behind.
    private(set) var homeViewModel: ProjectListHomeViewModel?
    private let makeHomeViewModel: @MainActor () -> ProjectListHomeViewModel
    /// Kept so the registration can be cancelled; it is not a property the view observes.
    @ObservationIgnored private var profileSavedRegistration: ConnectionSessionCoordinator.Registration?

    init(
        connectionProfileStore: any ConnectionProfileStore,
        activeConnectionManager: ActiveConnectionManager,
        connectionSessionCoordinator: ConnectionSessionCoordinator,
        worldSignals: SceneWorldSignals,
        appOnboardingPreferences: AppOnboardingPreferences,
        sessionChatDisplayPreferences: SessionChatDisplayPreferences,
        homeDisplayPreferences: HomeDisplayPreferences,
        supportPromptPreferences: SupportPromptPreferences,
        newFeatures: NewFeatureStore,
        whatsNew: WhatsNewStore,
        makeHomeViewModel: @escaping @MainActor () -> ProjectListHomeViewModel
    ) {
        self.connectionProfileStore = connectionProfileStore
        self.activeConnectionManager = activeConnectionManager
        self.connectionSessionCoordinator = connectionSessionCoordinator
        self.worldSignals = worldSignals
        self.appOnboardingPreferences = appOnboardingPreferences
        self.sessionChatDisplayPreferences = sessionChatDisplayPreferences
        self.homeDisplayPreferences = homeDisplayPreferences
        self.supportPromptPreferences = supportPromptPreferences
        self.newFeatures = newFeatures
        self.whatsNew = whatsNew
        self.makeHomeViewModel = makeHomeViewModel

        profileSavedRegistration = connectionSessionCoordinator.onProfileSaved { [weak self] in
            Task { @MainActor in
                self?.enterHome()
            }
        }
    }

    func load() async {
        await activeConnectionManager.ensureLoaded(from: connectionProfileStore)
        let hasProfile = await connectionProfileStore.activeProfile() != nil
        let existingInstall = appOnboardingPreferences.isCompleted || hasProfile
        sessionChatDisplayPreferences.resolveTimelineForInstall(existingInstall: existingInstall)
        homeDisplayPreferences.resolveRecentsPromo(existingInstall: existingInstall)
        supportPromptPreferences.resolve(existingInstall: existingInstall)
        // Before Home appears, so no screen reads a badge that is not settled yet.
        newFeatures.sync(isFreshInstall: !existingInstall)
        // Existing app data is the upgrade signal the first version with notes needs.
        whatsNew.prepareLaunch(isUpgrade: existingInstall)
        if !existingInstall {
            state = .appOnboarding
        } else {
            enterHome()
        }
    }

    func completeAppOnboarding(presentConnectionSetup: Bool) {
        appOnboardingPreferences.markCompleted()
        pendingPresentConnectionSetup = presentConnectionSetup
        enterHome()
    }

    func consumePresentConnectionSetup() -> Bool {
        let value = pendingPresentConnectionSetup
        pendingPresentConnectionSetup = false
        return value
    }

    func enterHome() {
        if homeViewModel == nil {
            homeViewModel = makeHomeViewModel()
        }
        state = .home
        worldSignals.onForeground()
    }
}

struct AppRootView: View {
    @Environment(\.scenePhase) private var scenePhase
    @State private var rootViewModel = Container.makeAppRootViewModel()
    @State private var appLockPreferences = AppLockPreferences.shared
    // A cold start with App Lock on draws the cover in the very first frame, before any content.
    @State private var privacyCoverVisible = AppLockPreferences.shared.enabled
    @State private var locked = AppLockPreferences.shared.enabled
    @State private var wasInBackground = false
    private let appLockAuthenticator: any AppLockAuthenticating = LocalAuthenticationAppLockAuthenticator()

    var body: some View {
        Group {
            switch rootViewModel.state {
            case .loading:
                OpenCodeStatusStack(
                    title: "common.loading_sessions",
                    subtitle: "common.checking_server",
                    reveal: .afterGrace,
                    accessibilityIdentifier: "appRootLoading"
                )
            case .appOnboarding:
                AppOnboardingView(
                    onSkip: { rootViewModel.completeAppOnboarding(presentConnectionSetup: false) },
                    onConnect: { rootViewModel.completeAppOnboarding(presentConnectionSetup: true) }
                )
                .frame(maxWidth: .infinity, maxHeight: .infinity)
            case .home:
                if let homeViewModel = rootViewModel.homeViewModel {
                    AppRootHomeHost(rootViewModel: rootViewModel, homeViewModel: homeViewModel)
                        .frame(maxWidth: .infinity, maxHeight: .infinity)
                }
            }
        }
        .background(OpenCodeColors.backgroundBase)
        .overlay(alignment: .topTrailing) {
            PerformanceOverlayHost()
                .safeAreaPadding(.top)
                .safeAreaPadding(.trailing)
                .padding(.top, 8)
                .padding(.trailing, 8)
        }
        // Out of reach for VoiceOver while covered, like it is for touch.
        .accessibilityHidden(privacyCoverVisible)
        .overlay {
            if privacyCoverVisible {
                PrivacyCoverView(locked: locked) {
                    Task { await unlock() }
                }
                // Appears at once so the app-switcher snapshot never catches it mid-fade;
                // only the reveal is animated.
                .transition(.asymmetric(insertion: .identity, removal: .opacity))
            }
        }
        .animation(.easeOut(duration: 0.15), value: privacyCoverVisible)
        .onChange(of: locked, initial: true) { _, isLocked in
            AppLockState.shared.isLocked = isLocked
            if isLocked { resignFirstResponderWhileLocked() }
        }
        .task {
            // A cold start with App Lock on begins locked (already covered from the first frame).
            if AppLockPolicy.shouldLock(enabled: appLockPreferences.enabled, wasInBackground: true) {
                locked = true
                privacyCoverVisible = true
                await unlock()
            }
        }
        .onChange(of: scenePhase) { _, phase in
            // Privacy cover (#755): when App Lock is on, hide content before the app-switcher
            // snapshot, and engage the lock when coming back from the background.
            // When App Lock is off the switcher keeps the normal screen.
            switch phase {
            case .inactive:
                if appLockPreferences.enabled || locked {
                    privacyCoverVisible = true
                }
            case .background:
                wasInBackground = true
                if appLockPreferences.enabled || locked {
                    privacyCoverVisible = true
                }
            case .active:
                if AppLockPolicy.shouldLock(enabled: appLockPreferences.enabled, wasInBackground: wasInBackground) {
                    locked = true
                    Task { await unlock() }
                } else if !locked {
                    privacyCoverVisible = false
                }
                // Focus can come back to a field when the scene reactivates after a cancelled
                // Face ID prompt; nothing under the cover may take keyboard input.
                if locked { resignFirstResponderWhileLocked() }
                wasInBackground = false
            @unknown default:
                break
            }
        }
        .task {
            if rootViewModel.state == .loading {
                ProductAnalytics.logScreenView(
                    screenId: ProductAnalytics.Screen.appLoading,
                    presentation: ProductAnalytics.Presentation.route,
                    trigger: ProductAnalytics.Trigger.present
                )
            }
            Container.shared.worldSignals().register()
            // Records Server Health for the app's lifetime by observing the singleton stream.
            Container.shared.serverHealthMonitor().start()
            await rootViewModel.load()
        }
        .onChange(of: scenePhase) { previousPhase, phase in
            guard rootViewModel.state == .home else { return }
            let world = Container.shared.worldSignals()
            switch phase {
            case .active:
                if previousPhase == .background {
                    ProductAnalytics.logScreenView(
                        screenId: ProductAnalytics.Screen.home,
                        presentation: ProductAnalytics.Presentation.route,
                        trigger: ProductAnalytics.Trigger.resume
                    )
                }
                world.onForeground()
            case .background:
                world.onBackground()
            case .inactive:
                world.onInactive()
            @unknown default:
                break
            }
        }
    }
}

extension AppRootView {
    /// Ends editing in whatever field is under the lock cover, so neither the software nor a
    /// hardware keyboard can type into it.
    @MainActor
    fileprivate func resignFirstResponderWhileLocked() {
        UIApplication.shared.sendAction(#selector(UIResponder.resignFirstResponder), to: nil, from: nil, for: nil)
    }

    @MainActor
    fileprivate func unlock() async {
        guard locked else { return }
        guard appLockAuthenticator.canAuthenticate() else {
            // The passcode was removed after App Lock was turned on, so nothing can pass the
            // prompt. Turn App Lock off instead of locking the user out with no way to Settings.
            appLockPreferences.setEnabled(false)
            locked = false
            privacyCoverVisible = AppLockPolicy.coverVisible(isForeground: scenePhase == .active, locked: false, enabled: false)
            return
        }
        if await appLockAuthenticator.authenticate(
            reason: String(localized: "app_lock.prompt_title", defaultValue: "Unlock OpenCode Mobile")
        ) {
            locked = false
            privacyCoverVisible = AppLockPolicy.coverVisible(isForeground: scenePhase == .active, locked: false, enabled: appLockPreferences.enabled)
        }
    }
}

/// Isolates one-shot Connect→setup so SwiftUI body re-renders cannot consume the flag twice.
private struct AppRootHomeHost: View {
    let rootViewModel: AppRootViewModel
    let homeViewModel: ProjectListHomeViewModel
    @State private var presentConnectionSetupOnAppear: Bool

    init(rootViewModel: AppRootViewModel, homeViewModel: ProjectListHomeViewModel) {
        self.rootViewModel = rootViewModel
        self.homeViewModel = homeViewModel
        _presentConnectionSetupOnAppear = State(
            initialValue: rootViewModel.consumePresentConnectionSetup()
        )
    }

    var body: some View {
        ProjectListHomeView(
            viewModel: homeViewModel,
            presentConnectionSetupOnAppear: $presentConnectionSetupOnAppear
        )
    }
}

#Preview {
    AppRootView()
        .openCodeTheme()
}
