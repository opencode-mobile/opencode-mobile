import FactoryKit
import SwiftUI

@MainActor
@Observable
final class ServersViewModel {
    var profiles: [ConnectionProfile] = []
    var activeId: String?
    /// Server a tap is switching to; further taps wait until it lands.
    private(set) var switchingID: String?
    /// Server Health summary for the active profile's row; nil without an active profile.
    private(set) var healthQuickView: ServerHealthQuickView?
    /// Set to open Server Health.
    var healthRoute: ServerHealthRoute?

    private let coordinator: ConnectionSessionCoordinator
    @ObservationIgnored private let healthMonitor: any ServerHealthMonitoring
    @ObservationIgnored private let healthStore: any ServerHealthStore
    @ObservationIgnored private let now: () -> Int64

    init(
        coordinator: ConnectionSessionCoordinator = Container.shared.connectionSessionCoordinator(),
        healthMonitor: any ServerHealthMonitoring = Container.shared.serverHealthMonitor(),
        healthStore: any ServerHealthStore = Container.shared.serverHealthStore(),
        now: @escaping () -> Int64 = { Int64(Date().timeIntervalSince1970 * 1000) }
    ) {
        self.coordinator = coordinator
        self.healthMonitor = healthMonitor
        self.healthStore = healthStore
        self.now = now
    }

    func refresh() async {
        profiles = await coordinator.listProfiles()
        activeId = coordinator.currentProfile()?.id
        await refreshHealth()
    }

    func openHealth(profileID: String) {
        guard let profile = profiles.first(where: { $0.id == profileID }) else { return }
        healthRoute = ServerHealthRoute(profile: profile)
    }

    /// Keeps the quick view current until the task is cancelled.
    func observeHealth() async {
        for await _ in healthMonitor.updates() {
            await refreshHealth()
        }
    }

    /// Recomputes the quick view for the active profile only, over the last 24 hours.
    func refreshHealth() async {
        guard let profileID = activeId, !profileID.isEmpty else {
            healthQuickView = nil
            return
        }
        let reconnects = await Self.dayReconnects(store: healthStore, profileID: profileID, nowMs: now())
        guard activeId == profileID else { return }
        let live = healthMonitor.liveStatus
        let isLive = live.profileID == profileID
        healthQuickView = ServerHealthQuickView(
            state: isLive ? live.state : .stopped,
            currentPingMs: isLive ? live.lastPingMs : nil,
            reconnects: reconnects
        )
    }

    /// Drops in the last day, read and counted off the MainActor; nil when nothing was measured.
    /// They come from connection events alone, so the day's pings stay unread.
    @concurrent
    private nonisolated static func dayReconnects(
        store: any ServerHealthStore,
        profileID: String,
        nowMs: Int64
    ) async -> Int? {
        let events = await store.events(profileID: profileID, sinceMs: nowMs - ServerHealthRange.day.durationMs)
        let report = ServerHealthReportBuilder.build(pings: [], events: events, nowMs: nowMs, range: .day)
        return report.observedMs > 0 ? report.drops : nil
    }

    /// Makes `profileID` the active server, the same switch as a pick in the Home server sheet.
    /// Ignores the active server and taps while an earlier switch is still running.
    func switchTo(profileID: String) async {
        guard switchingID == nil, profileID != activeId,
              profiles.contains(where: { $0.id == profileID }) else { return }
        switchingID = profileID
        defer { switchingID = nil }
        await coordinator.switchProfile(id: profileID)
        await refresh()
        if activeId != profileID {
            DiagnosticLog.warning(.connection, "servers switch did not apply id=\(profileID)")
        }
    }
}

/// The Edit button's empty margin around its icon; stepping out by it lines the icon up with the row's edge.
private let serversEditIconMargin: CGFloat = 10

/// Every saved server in one list, the active one checked with its health under it. A tap makes a
/// server active; the pencil opens Edit.
struct ServersView: View {
    @Environment(\.dismiss) private var dismiss
    @State private var viewModel = ServersViewModel()
    var onAddServer: () -> Void
    var onEditProfile: (ConnectionProfile) -> Void
    var refreshToken: Int = 0

    /// Set when shown as the trailing root of the tablet Settings split view.
    var detailControl: OpenCodeSplitPaneDetailControl? = nil

    var body: some View {
        VStack(spacing: 0) {
            OpenCodeTopBar(
                title: "servers.title",
                leading: OpenCodeSplitPane.detailLeading(detailControl, back: { dismiss() }),
                showDivider: true
            )
            ScrollView {
                VStack(spacing: 0) {
                    ForEach(viewModel.profiles, id: \.id) { profile in
                        serverRow(profile)
                    }
                    if !viewModel.profiles.isEmpty {
                        Rectangle()
                            .fill(OpenCodeColors.borderWeakerBase)
                            .frame(height: 1)
                            .padding(.horizontal, 16)
                            .padding(.vertical, 8)
                    }
                    OpenCodeListItem(
                        title: "servers.add",
                        startDecorator: .iconCircle(.add),
                        action: onAddServer
                    )
                }
                .padding(.top, 8)
                .padding(.bottom, 24)
            }
            .openCodeFocusGroup(.vertical)
            .openCodeReadableColumn()
            .frame(maxWidth: .infinity, maxHeight: .infinity)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(OpenCodeColors.backgroundBase)
        .toolbar(.hidden, for: .navigationBar)
        .task { await viewModel.refresh() }
        .task { await viewModel.observeHealth() }
        .navigationDestination(item: $viewModel.healthRoute) { route in
            ServerHealthView(route: route)
        }
        .onAppear { Task { await viewModel.refresh() } }
        .onChange(of: refreshToken) { _, _ in
            Task { await viewModel.refresh() }
        }
    }

    private func serverRow(_ profile: ConnectionProfile) -> some View {
        let isActive = profile.id == viewModel.activeId
        return OpenCodeListItem(
            title: .verbatim(profile.displayName),
            subtitle: .verbatim(ConnectionProfileIdentity.hostLabel(profile.baseURL)),
            selected: isActive,
            subtitleTruncation: .middle,
            startDecorator: .badge(serverBadge(profile)),
            action: isActive ? nil : {
                Task { await viewModel.switchTo(profileID: profile.id) }
            },
            trailing: {
                HStack(spacing: 4) {
                    if isActive { ActiveServerCheck() }
                    OpenCodeButton(
                        variant: .iconCircle(
                            .edit,
                            accessibilityLabel: OpenCodeText(LocalizedStringResource(
                                "servers.edit_profile",
                                defaultValue: "Edit \(profile.displayName)"
                            ))
                        ),
                        contrast: .text,
                        action: { onEditProfile(profile) }
                    )
                }
                .padding(.trailing, -serversEditIconMargin)
            },
            footer: healthFooter(isActive: isActive, profile: profile)
        )
    }

    /// Server Health summary under the active profile; inactive profiles have none.
    private func healthFooter(isActive: Bool, profile: ConnectionProfile) -> AnyView? {
        guard isActive, let quickView = viewModel.healthQuickView else { return nil }
        return AnyView(ServerHealthQuickFooter(quickView: quickView) {
            viewModel.openHealth(profileID: profile.id)
        })
    }
}
