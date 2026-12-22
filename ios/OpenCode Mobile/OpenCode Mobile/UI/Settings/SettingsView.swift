import FactoryKit
import SwiftUI
import UIKit

/// Settings sub-screen shown in the trailing pane of the tablet split view.
enum SettingsDetail: Hashable {
    case servers
    case notifications
    case agents
    case appearance
    case language
    case speechModels
    case diagnosticLogs
    case developerTools
    case whatsNew
    case privacySecurity
    case storage
    case about
}

struct SettingsView: View {
    var onAddServer: () -> Void = {}
    var onEditProfile: (ConnectionProfile) -> Void = { _ in }
    var serversRefreshToken: Int = 0
    var version: String = AppVersion.current().version
    var build: String = AppVersion.current().build
    /// Sub-screen to open with Settings, such as Servers from Home's "Manage in Settings".
    var initialDetail: SettingsDetail? = nil
    @Environment(\.dismiss) private var dismiss
    @Environment(\.externalOpener) private var externalOpener
    var splitGate = OpenCodeSplitLayoutGate()
    /// Trailing-pane sub-screen in the regular-width split view. Unused on compact.
    @State private var selectedDetail: SettingsDetail = .servers
    @State private var showDiagnosticLogs = false
    @State private var showDeveloperTools = false
    @State private var sessionCacheSizeLabel = String(localized: "settings.session_cache.empty", defaultValue: "Empty")
    @State private var showAppearance = false
    @State private var showLanguage = false
    @State private var showSpeechModels = false
    @State private var speechModels = SpeechModelsStore.shared
    @State private var showPrivacySecurity = false
    @State private var showStorage = false
    @State private var showAbout = false
    @State private var showHomeViewOptions = false
    @State private var showSessionChatViewOptions = false
    @State private var languagePreferences = AppLanguagePreferences.shared
    @State private var showWhatsNew = false
    @State private var whatsNewStore = WhatsNewStore.shared
    @State private var themeManager = ThemeManager.shared
    @State private var homeDisplayPreferences = HomeDisplayPreferences.shared
    @State private var sessionChatDisplayPreferences = SessionChatDisplayPreferences.shared
    @State private var developerToolsPreferences = DeveloperToolsPreferences.shared
    /// Set once the opening route (`initialDetail`) has been applied.
    @State private var appliedInitialDetail = false
    @State private var showServers = false
    @State private var showNotifications = false
    /// Shared by the Notifications row and screen: loaded once when Settings appears (#1273).
    @State private var notifications = NotificationsSettingsViewModel.live()
    @State private var showAgents = false
    @State private var agents = AgentsSettingsViewModel.live()
    @State private var serversSubtitleState: OpenCodeText = "settings.servers_summary.none"
    /// The active server the Servers row badges; nil draws the "Servers" letter.
    @State private var serversActiveProfile: ConnectionProfile?
    /// False while another screen is pushed over Settings.
    @State private var isOnScreen = false
    /// Report-a-problem sheet (#721); set to open it.
    @State private var feedbackModel: FeedbackViewModel?

    var body: some View {
        Group {
            if isSplitLayout {
                OpenCodeSplitPane(
                    screen: .settings,
                    onCollapsedChange: { _ in
                        logSettingsAction(ProductAnalytics.Action.splitPaneToggleSidebar)
                    }
                ) {
                    settingsPane
                } trailing: { control in
                    settingsDetailPane(control)
                }
            } else {
                settingsPane
            }
        }
        .navigationBarBackButtonHidden(true)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(OpenCodeColors.backgroundBase)
        .feedbackSheet(model: $feedbackModel)
        .onAppear {
            isOnScreen = true
            applyInitialDetail()
        }
        .onDisappear { isOnScreen = false }
        .navigationDestination(isPresented: $showDeveloperTools) {
            DeveloperToolsView()
        }
        .navigationDestination(isPresented: $showDiagnosticLogs) {
            DiagnosticLogsView()
        }
        .navigationDestination(isPresented: $showAppearance) {
            AppearanceSettingsView()
        }
        .navigationDestination(isPresented: $showLanguage) {
            LanguageSettingsView()
        }
        .navigationDestination(isPresented: $showSpeechModels) {
            SpeechModelsView()
        }
        .navigationDestination(isPresented: $showWhatsNew) {
            WhatsNewHistoryView()
        }
        .typeErased()
        .navigationDestination(isPresented: $showPrivacySecurity) {
            PrivacySecuritySettingsView()
        }
        .navigationDestination(isPresented: $showStorage) {
            StorageSettingsView(onSizeLabelChange: { sessionCacheSizeLabel = $0 })
        }
        .navigationDestination(isPresented: $showAbout) {
            AboutSettingsView(version: version, build: build)
        }
        .typeErased()
        .homeViewOptionsSheet(isPresented: $showHomeViewOptions)
        .sessionChatViewOptionsSheet(
            isPresented: $showSessionChatViewOptions,
            supportsFollowUpDelivery: supportsFollowUpDelivery
        )
        .typeErased()
        .task {
            ProductAnalytics.logScreenView(
                screenId: ProductAnalytics.Screen.settings,
                presentation: ProductAnalytics.Presentation.route
            )
            sessionCacheSizeLabel = await Container.refreshSessionCacheSizeLabel()
        }
        .typeErased()
        .navigationDestination(isPresented: $showServers) {
            ServersView(
                onAddServer: onAddServer,
                onEditProfile: onEditProfile,
                refreshToken: serversRefreshToken
            )
        }
        .navigationDestination(isPresented: $showNotifications) {
            NotificationsSettingsView(model: notifications)
        }
        .navigationDestination(isPresented: $showAgents) {
            AgentsSettingsView(model: agents)
        }
        .task { await refreshServersSubtitle() }
        .task { await notifications.loadIfNeeded() }
        .onChange(of: serversRefreshToken) { _, _ in
            Task { await notifications.load() }
            agents = AgentsSettingsViewModel.live()
        }
        .onChange(of: showServers) { _, visible in
            if !visible {
                Task { await refreshServersSubtitle() }
            }
        }
        .onChange(of: selectedDetail) { previous, _ in
            if previous == .servers {
                Task { await refreshServersSubtitle() }
            }
        }
        .onChange(of: isSplitLayout) { _, split in
            // Keep the open sub-screen when the window narrows to compact. The
            // selection stays so widening again shows the same detail.
            if !split {
                push(selectedDetail)
            }
        }
    }

    private var sections: [SettingsRootSection] {
        SettingsRootLayout.sections(
            pinDeveloperTools: developerToolsPreferences.pinInSettings,
            speechModels: speechModels.isAvailable
        )
    }

    @ViewBuilder
    private func row(_ row: SettingsRootRow) -> some View {
        switch row {
        case .pinnedDeveloperTools:
            SettingsDeveloperToolsRow(selected: isDetailSelected(.developerTools), action: { open(.developerTools) })
        case .servers:
            OpenCodeListItem(
                title: "servers.title",
                subtitle: serversSubtitleState,
                selected: isDetailSelected(.servers),
                style: .card,
                startDecorator: .badge(serversActiveProfile.map(serverBadge) ?? BadgeIdentity(glyph: "S", accent: .blue)),
                accessory: .disclosure,
                action: {
                    logSettingsAction(ProductAnalytics.Action.settingsOpenConnection)
                    open(.servers)
                }
            )
            .padding(.horizontal, 16)
        case .notifications:
            OpenCodeListItem(
                title: "push.settings.title",
                subtitle: notifications.isLoaded ? notifications.rowSummary : nil,
                selected: isDetailSelected(.notifications),
                style: .card,
                startDecorator: .icon(.bell, accessibilityLabel: "push.settings.title"),
                accessory: .disclosure,
                action: { open(.notifications) }
            )
            .padding(.horizontal, 16)
            .accessibilityIdentifier("settingsNotifications")
        case .agents:
            OpenCodeListItem(
                title: "settings.agents.title",
                subtitle: "settings.agents.row_subtitle",
                selected: isDetailSelected(.agents),
                style: .card,
                startDecorator: .icon(.agent, accessibilityLabel: "settings.agents.title"),
                accessory: .disclosure,
                action: { open(.agents) }
            )
            .padding(.horizontal, 16)
            .accessibilityIdentifier("settingsAgents")
        case .appearance:
            OpenCodeListItem(
                title: "appearance.title",
                subtitle: appearanceSubtitle,
                selected: isDetailSelected(.appearance),
                style: .card,
                startDecorator: .icon(.widgets, accessibilityLabel: "appearance.title"),
                accessory: .disclosure,
                action: {
                    logSettingsAction(ProductAnalytics.Action.settingsOpenAppearance)
                    open(.appearance)
                }
            )
            .padding(.horizontal, 16)
            .accessibilityIdentifier("settingsAppearance")
        case .language:
            OpenCodeListItem(
                title: "language.title",
                subtitle: languagePreferences.summary,
                selected: isDetailSelected(.language),
                style: .card,
                startDecorator: .icon(.language, accessibilityLabel: "language.title"),
                accessory: .disclosure,
                action: {
                    logSettingsAction(ProductAnalytics.Action.settingsOpenLanguage)
                    open(.language)
                }
            )
            .padding(.horizontal, 16)
            .accessibilityIdentifier("settingsLanguage")
        case .home:
            OpenCodeListItem(
                title: "settings.home.title",
                subtitle: ViewOptionsText.homeSummary(
                    style: homeDisplayPreferences.homeStyle,
                    rows: homeDisplayPreferences.sessionRowStyle
                ),
                style: .card,
                startDecorator: .icon(.list, accessibilityLabel: "settings.home.title"),
                accessory: .disclosure,
                action: {
                    logSettingsAction(ProductAnalytics.Action.settingsOpenHomeOptions)
                    showHomeViewOptions = true
                }
            )
            .padding(.horizontal, 16)
            .accessibilityIdentifier("settingsHomeOptions")
        case .sessionChat:
            OpenCodeListItem(
                title: "settings.session_chat.title",
                subtitle: sessionChatDisplayPreferences.timelineStyle.settingsTitle,
                style: .card,
                startDecorator: .icon(.messageSquare, accessibilityLabel: "settings.session_chat.title"),
                accessory: .disclosure,
                action: {
                    logSettingsAction(ProductAnalytics.Action.settingsOpenSessionChatOptions)
                    showSessionChatViewOptions = true
                }
            )
            .padding(.horizontal, 16)
            .accessibilityIdentifier("settingsSessionChatOptions")
        case .speechModels:
            OpenCodeListItem(
                title: "speech_models.title",
                subtitle: .localized(SpeechModelsText.rowSummary(speechModels)),
                selected: isDetailSelected(.speechModels),
                style: .card,
                startDecorator: .icon(.mic, accessibilityLabel: "speech_models.title"),
                accessory: .disclosure,
                action: {
                    logSettingsAction(ProductAnalytics.Action.settingsOpenSpeechModels)
                    open(.speechModels)
                }
            )
            .padding(.horizontal, 16)
            .accessibilityIdentifier("settingsSpeechModels")
        case .privacySecurity:
            OpenCodeListItem(
                title: "settings.privacy_security.title",
                subtitle: "settings.privacy_security.subtitle",
                selected: isDetailSelected(.privacySecurity),
                style: .card,
                startDecorator: .icon(.lock, accessibilityLabel: "settings.privacy_security.title"),
                accessory: .disclosure,
                action: {
                    logSettingsAction(ProductAnalytics.Action.settingsOpenPrivacySecurity)
                    open(.privacySecurity)
                }
            )
            .padding(.horizontal, 16)
            .accessibilityIdentifier("settingsPrivacySecurity")
        case .storage:
            OpenCodeListItem(
                title: "settings.storage.title",
                // Already localized by SessionCacheSizeFormatter.
                subtitle: .localized(sessionCacheSizeLabel),
                selected: isDetailSelected(.storage),
                style: .card,
                startDecorator: .icon(.archive, accessibilityLabel: "settings.storage.title"),
                accessory: .disclosure,
                action: {
                    logSettingsAction(ProductAnalytics.Action.settingsOpenStorage)
                    open(.storage)
                }
            )
            .padding(.horizontal, 16)
            .accessibilityIdentifier("settingsStorage")
        case .sendFeedback:
            OpenCodeListItem(
                title: "settings.send_feedback.title",
                subtitle: "settings.send_feedback.subtitle",
                style: .card,
                startDecorator: .icon(.edit, accessibilityLabel: "settings.send_feedback.title"),
                action: {
                    // No capture here: the screen behind is Settings.
                    // "+ Screenshot" picks from Photos instead.
                    feedbackModel = Container.makeFeedbackViewModel(screen: .settings, screenshot: nil)
                }
            )
            .padding(.horizontal, 16)
            .accessibilityIdentifier("settingsSendFeedback")
        case .gitHubIssue:
            OpenCodeListItem(
                title: "settings.github_issue.title",
                subtitle: "settings.github_issue.subtitle",
                style: .card,
                startDecorator: .icon(.gitFork, accessibilityLabel: "settings.github_issue.title"),
                action: { externalOpener.request(.web(FeedbackGitHubLinks.chooser)) }
            )
            .padding(.horizontal, 16)
            .accessibilityIdentifier("settingsOpenGitHubIssue")
        case .diagnosticLogs:
            OpenCodeListItem(
                title: "diagnostics.title",
                subtitle: "settings.diagnostic_logs.subtitle",
                selected: isDetailSelected(.diagnosticLogs),
                style: .card,
                startDecorator: .icon(.description, accessibilityLabel: "diagnostics.title"),
                accessory: .disclosure,
                action: { open(.diagnosticLogs) }
            )
            .padding(.horizontal, 16)
            .accessibilityIdentifier("settingsDiagnosticLogs")
        case .whatsNew:
            OpenCodeListItem(
                title: "whats_new.title",
                subtitle: "whats_new.settings_subtitle",
                isNew: whatsNewStore.badgePending,
                selected: isDetailSelected(.whatsNew),
                style: .card,
                startDecorator: .icon(.sparkles, accessibilityLabel: "whats_new.title"),
                accessory: .disclosure,
                action: { open(.whatsNew) }
            )
            .padding(.horizontal, 16)
            .accessibilityIdentifier("settings.whatsNew")
        case .about:
            OpenCodeListItem(
                title: "settings.about.title",
                subtitle: .verbatim(AboutSettingsView.versionLabel(version: version, build: build)),
                selected: isDetailSelected(.about),
                style: .card,
                startDecorator: .icon(.description, accessibilityLabel: "settings.about.title"),
                accessory: .disclosure,
                action: {
                    logSettingsAction(ProductAnalytics.Action.settingsOpenAbout)
                    open(.about)
                }
            )
            .padding(.horizontal, 16)
            .accessibilityIdentifier("settingsAbout")
        }
    }

    private var settingsPane: some View {
        VStack(spacing: 0) {
            OpenCodeTopBar(
                title: "settings.title",
                leading: .back(action: {
                    ProductAnalytics.logUserAction(
                        screenId: ProductAnalytics.Screen.settings,
                        actionId: ProductAnalytics.Action.settingsBack
                    )
                    dismiss()
                }),
                showDivider: true
            )

            ScrollView {
                VStack(spacing: 8) {
                    ForEach(sections, id: \.self) { section in
                        if let header = section.header {
                            OpenCodeSectionHeader(title: header)
                        }
                        ForEach(section.rows, id: \.self) { item in
                            row(item)
                        }
                    }
                }
                .padding(.top, developerToolsPreferences.pinInSettings ? 8 : 0)
            }
            .openCodeFocusGroup(.vertical)
            .openCodeReadableColumn()
            .accessibilityIdentifier("settingsContent")
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(OpenCodeColors.backgroundBase)
    }

    private var isSplitLayout: Bool {
        splitGate.usesSplitLayout
    }

    private func isDetailSelected(_ detail: SettingsDetail) -> Bool {
        isSplitLayout && selectedDetail == detail
    }

    /// The split swaps the trailing pane; stacked pushes as before.
    private func open(_ detail: SettingsDetail) {
        if isSplitLayout {
            selectedDetail = detail
            return
        }
        push(detail)
    }

    /// Applies `initialDetail` once, when Settings first shows.
    private func applyInitialDetail() {
        guard !appliedInitialDetail else { return }
        appliedInitialDetail = true
        let route = SettingsOpening.route(initialDetail: initialDetail, isSplit: isSplitLayout)
        selectedDetail = route.selected
        if let push = route.push {
            self.push(push)
        }
    }

    private func push(_ detail: SettingsDetail) {
        switch detail {
        case .servers: showServers = true
        case .notifications: showNotifications = true
        case .agents: showAgents = true
        case .appearance: showAppearance = true
        case .language: showLanguage = true
        case .speechModels: showSpeechModels = true
        case .diagnosticLogs: showDiagnosticLogs = true
        case .developerTools: showDeveloperTools = true
        case .whatsNew: showWhatsNew = true
        case .privacySecurity: showPrivacySecurity = true
        case .storage: showStorage = true
        case .about: showAbout = true
        }
    }

    /// Trailing pane root. Its own stack keeps deeper pushes (theme and syntax
    /// pickers, gallery details) inside the detail pane.
    private func settingsDetailPane(_ control: OpenCodeSplitPaneDetailControl) -> some View {
        NavigationStack {
            settingsDetail(control)
                .toolbar(.hidden, for: .navigationBar)
        }
        .id(selectedDetail)
        .openCodeKeyboardShortcut(.toggleSidebar, action: isOnScreen ? control.toggle : nil)
    }

    @ViewBuilder
    private func settingsDetail(_ control: OpenCodeSplitPaneDetailControl) -> some View {
        switch selectedDetail {
        case .servers:
            ServersView(
                onAddServer: onAddServer,
                onEditProfile: onEditProfile,
                refreshToken: serversRefreshToken,
                detailControl: control
            )
        case .notifications:
            NotificationsSettingsView(model: notifications, detailControl: control)
        case .agents:
            AgentsSettingsView(model: agents, detailControl: control)
        case .appearance:
            AppearanceSettingsView(detailControl: control)
        case .language:
            LanguageSettingsView(detailControl: control)
        case .speechModels:
            SpeechModelsView(detailControl: control)
        case .diagnosticLogs:
            DiagnosticLogsView(detailControl: control)
        case .developerTools:
            DeveloperToolsView(detailControl: control)
        case .whatsNew:
            WhatsNewHistoryView(detailControl: control)
        case .privacySecurity:
            PrivacySecuritySettingsView(detailControl: control)
        case .storage:
            StorageSettingsView(detailControl: control, onSizeLabelChange: { sessionCacheSizeLabel = $0 })
        case .about:
            AboutSettingsView(version: version, build: build, detailControl: control)
        }
    }

    private func refreshServersSubtitle() async {
        let profiles = await Container.shared.connectionSessionCoordinator().listProfiles()
        let active = Container.shared.connectionSessionCoordinator().currentProfile()
        serversActiveProfile = active
        serversSubtitleState = Self.serversSubtitle(count: profiles.count, activeName: active?.displayName)
    }

    private var supportsFollowUpDelivery: Bool {
        Container.shared.activeConnectionManager().capabilities.supportsFollowUpDelivery
    }

    /// Theme and syntax preset names are theme data, except the keyed Match theme.
    private var appearanceSubtitle: OpenCodeText {
        let theme = themeManager.currentTheme.name
        let syntax = themeManager.currentSyntaxPreset.displayName
        return OpenCodeText(LocalizedStringResource("settings.appearance.subtitle", defaultValue: "\(theme) · \(syntax)"))
    }

    /// The active profile name is user content and stays an argument.
    static func serversSubtitle(count: Int, activeName: String?) -> OpenCodeText {
        guard count > 0 else { return "settings.servers_summary.none" }
        if let activeName {
            return OpenCodeText(LocalizedStringResource(
                "settings.servers_summary.saved_active",
                defaultValue: "\(count) saved · \(activeName) active"
            ))
        }
        return OpenCodeText(LocalizedStringResource(
            "settings.servers_summary.saved",
            defaultValue: "\(count) saved"
        ))
    }

    private func logSettingsAction(_ actionId: String) {
        ProductAnalytics.logUserAction(
            screenId: ProductAnalytics.Screen.settings,
            actionId: actionId
        )
    }

}

#Preview {
    NavigationStack {
        SettingsView(version: "1.0", build: "1")
    }
    .openCodeTheme()
}

#Preview("Dark") {
    NavigationStack {
        SettingsView(version: "1.0", build: "1")
    }
    .openCodeTheme()
    .preferredColorScheme(.dark)
}

private extension View {
    /// Ends a long modifier chain. Debug builds overflow the stack while the
    /// Swift runtime resolves one deeply nested generic view type.
    func typeErased() -> AnyView { AnyView(self) }
}
