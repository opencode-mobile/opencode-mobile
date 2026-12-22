import Foundation
import Testing
@testable import OpenCode_Mobile

@MainActor
@Suite struct ServerHealthViewModelTests {
    private let now: Int64 = 1_700_000_000_000

    private static func scratchDefaults() -> UserDefaults {
        UserDefaults(suiteName: "ServerHealthViewModelTests.scratch.\(UUID().uuidString)")!
    }
    private let minute: Int64 = 60_000

    private func seededStore(profileID: String = "p1") -> InMemoryServerHealthStore {
        InMemoryServerHealthStore(
            pings: [
                .success(profileID: profileID, atMs: now - 2 * minute, latencyMs: 20, pid: 1, version: "1.4.0"),
                .failed(profileID: profileID, atMs: now - minute, failure: .network),
                .success(profileID: profileID, atMs: now - 3 * 60 * minute, latencyMs: 90)
            ],
            events: [
                .state(.live, profileID: profileID, atMs: now - 5 * 60 * minute),
                .state(.reconnecting, profileID: profileID, atMs: now - 30 * minute),
                .state(.live, profileID: profileID, atMs: now - 29 * minute)
            ]
        )
    }

    private func route(_ profileID: String = "p1", serverProtocol: ServerProtocol? = .v2) -> ServerHealthRoute {
        ServerHealthRoute(profileID: profileID, profileName: "Workstation", serverProtocol: serverProtocol)
    }

    @Test func activeProfileShowsLiveStatusAndADayReport() async {
        let monitor = ServerHealthFakeMonitor()
        monitor.liveStatus = ServerHealthLiveStatus(
            profileID: "p1",
            state: .live,
            lastPingMs: 21,
            lastVersion: "1.5.0",
            liveTargets: 2,
            requiredTargets: 2
        )
        let viewModel = ServerHealthViewModel(route: route(), monitor: monitor, store: seededStore(), now: { [now] in now })
        await viewModel.reload()

        let state = viewModel.state
        #expect(state.profileName == "Workstation")
        #expect(state.protocolLabel == "API v2")
        #expect(state.isActiveProfile)
        #expect(state.status == .live)
        #expect(state.currentPingMs == 21)
        #expect(state.serverVersion == "1.5.0")
        #expect(state.liveTargets == 2)
        #expect(state.recentPings == [20, nil])
        #expect(state.recentP95Ms == 20)
        #expect(state.range == .day)
        #expect(state.report?.range == .day)
        #expect(state.report?.drops == 1)
        #expect(state.report?.checks == 3)
    }

    private func troubledViewModel(
        terms: [String]? = ["studio.example.com", "Studio Mac"]
    ) async -> ServerHealthViewModel {
        let monitor = ServerHealthFakeMonitor()
        monitor.liveStatus = ServerHealthLiveStatus(
            profileID: "p1", state: .reconnecting, lastPingMs: nil, lastVersion: "2.2.5", liveTargets: 0, requiredTargets: 1
        )
        let lost = ServerHealthFailureDetail(
            request: "GET /api/event",
            error: "NSURLErrorDomain:-1005: lost connection to studio.example.com:4096 (studio.example.com)"
        )
        let store = InMemoryServerHealthStore(
            pings: [
                .success(profileID: "p1", atMs: now - 20 * minute, latencyMs: 20, pid: 1, version: "2.2.5"),
                .failed(profileID: "p1", atMs: now - 2 * minute, failure: .timeout, detail: ServerHealthFailureDetail(request: "GET /api/info")),
                .failed(profileID: "p1", atMs: now - minute, failure: .timeout, detail: ServerHealthFailureDetail(request: "GET /api/info"))
            ],
            events: [
                .state(.live, profileID: "p1", atMs: now - 30 * minute),
                .restart(version: "2.2.5", previousVersion: "2.2.4", profileID: "p1", atMs: now - 20 * minute),
                .failure(.network, detail: lost, profileID: "p1", atMs: now - 3 * minute),
                .state(.reconnecting, profileID: "p1", atMs: now - 3 * minute)
            ]
        )
        let viewModel = ServerHealthViewModel(
            route: ServerHealthRoute(
                profileID: "p1",
                profileName: "Studio Mac",
                serverProtocol: .v2,
                address: "studio.example.com:4096",
                redactionTerms: terms
            ),
            monitor: monitor,
            store: store,
            now: { [now] in now },
            appVersion: "1.6.1",
            timeZone: TimeZone(identifier: "UTC")!
        )
        await viewModel.reload()
        await viewModel.selectRange(.hour)
        return viewModel
    }

    @Test func filtersNarrowTheActivityFeedAndCountIt() async {
        let viewModel = await troubledViewModel()
        #expect(viewModel.state.visibleActivity.map(\.kind) == [.check, .stream, .restart, .live])
        #expect(ServerHealthActivityFilter.allCases.map(viewModel.state.activityCount) == [4, 2, 2, 1])

        viewModel.selectFilter(.errors)
        #expect(viewModel.state.visibleActivity.map(\.kind) == [.check, .stream])
        viewModel.selectFilter(.connection)
        #expect(viewModel.state.visibleActivity.map(\.kind) == [.stream, .live])
        viewModel.selectFilter(.restarts)
        #expect(viewModel.state.visibleActivity.map(\.kind) == [.restart])
    }

    @Test func summaryNamesTheCauseOfATroubledStatus() async {
        let viewModel = await troubledViewModel()
        let summary = viewModel.state.summary
        #expect(summary.sinceMs == now - 3 * minute)
        #expect(summary.cause?.kind == .stream)
        #expect(summary.cause?.category == .network)
        #expect(summary.failedChecksSince == 2)
        #expect(viewModel.state.address == "studio.example.com:4096")
    }

    @Test func copiedReportMasksTheServerAddress() async throws {
        let viewModel = await troubledViewModel()
        let report = try #require(viewModel.reportText())
        #expect(report.hasPrefix("""
        OpenCode Mobile 1.6.1 · server health report
        Server: [REDACTED-HOST] · API v2 · opencode 2.2.5
        Range: last 1 h, to 2023-11-14 22:13:20 +00:00
        State: reconnecting since 2023-11-14 22:10:20 · 0 of 1 event streams live
        """))
        #expect(!report.contains("studio.example.com"))
        #expect(!report.contains("Studio Mac"))
        // The second mention has no scheme, IP or port: only the profile's own values hide it.
        #expect(report.contains("NSURLErrorDomain:-1005: lost connection to [REDACTED-HOST] ([REDACTED])"))

        let stream = try #require(viewModel.state.visibleActivity.first { $0.kind == .stream })
        let event = viewModel.eventText(stream)
        #expect(event.contains("server health event"))
        #expect(!event.contains("studio.example.com"))
    }

    @Test func copiedTextLeavesErrorTextOutWhenTheProfileValuesAreUnknown() async throws {
        let viewModel = await troubledViewModel(terms: nil)
        let report = try #require(viewModel.reportText())
        #expect(report.contains("GET /api/event  no connection  \(ServerHealthReportText.withheldError)"))
        #expect(!report.contains("studio.example.com"))

        let stream = try #require(viewModel.state.visibleActivity.first { $0.kind == .stream })
        let event = viewModel.eventText(stream)
        #expect(event.contains(ServerHealthReportText.withheldError))
        #expect(!event.contains("studio.example.com"))
    }

    @Test func aRouteFromAProfileAlwaysCarriesItsValues() throws {
        let profile = ConnectionProfile(
            baseURL: "https://studio.tail1234.ts.net", username: "opencode", password: "test-password", name: "Studio"
        )
        let terms = try #require(ServerHealthRoute(profile: profile).redactionTerms)
        #expect(terms.contains("studio.tail1234.ts.net"))
    }

    @Test func reportTextIsNilBeforeTheFirstReport() {
        let viewModel = ServerHealthViewModel(route: route(), monitor: ServerHealthFakeMonitor(), store: InMemoryServerHealthStore())
        #expect(viewModel.reportText() == nil)
    }

    @Test func otherProfileIsNotLive() async {
        let monitor = ServerHealthFakeMonitor()
        monitor.liveStatus = ServerHealthLiveStatus(
            profileID: "other",
            state: .live,
            lastPingMs: 21,
            lastVersion: "9.9.9",
            liveTargets: 1,
            requiredTargets: 1
        )
        let viewModel = ServerHealthViewModel(route: route(serverProtocol: nil), monitor: monitor, store: seededStore(), now: { [now] in now })
        await viewModel.reload()
        #expect(!viewModel.state.isActiveProfile)
        #expect(viewModel.state.status == .stopped)
        #expect(viewModel.state.currentPingMs == nil)
        #expect(viewModel.state.liveTargets == 0)
        #expect(viewModel.state.protocolLabel == nil)
        #expect(viewModel.state.serverVersion == "1.4.0")
    }

    @Test func selectRangeRebuildsTheReport() async {
        let viewModel = ServerHealthViewModel(
            route: route(),
            monitor: ServerHealthFakeMonitor(),
            store: seededStore(),
            now: { [now] in now }
        )
        await viewModel.reload()
        #expect(viewModel.state.report?.checks == 3)
        await viewModel.selectRange(.hour)
        #expect(viewModel.state.range == .hour)
        #expect(viewModel.state.report?.range == .hour)
        #expect(viewModel.state.report?.buckets.count == 60)
        #expect(viewModel.state.report?.checks == 2)
        await viewModel.selectRange(.week)
        #expect(viewModel.state.report?.buckets.count == 84)
    }

    @Test func emptyProfileHasAnEmptyReport() async {
        let viewModel = ServerHealthViewModel(
            route: route("new"),
            monitor: ServerHealthFakeMonitor(),
            store: seededStore(),
            now: { [now] in now }
        )
        await viewModel.reload()
        #expect(viewModel.state.report?.isEmpty == true)
    }

    @Test func observeReloadsWhenTheRevisionChanges() async {
        let monitor = ServerHealthFakeMonitor()
        monitor.revision = 3
        let store = seededStore()
        let viewModel = ServerHealthViewModel(route: route(), monitor: monitor, store: store, now: { [now] in now }, sleep: { _ in })
        await viewModel.observe()
        #expect(viewModel.state.report?.checks == 3)
    }

    @Test func serversQuickViewSummarisesTheActiveProfile() async throws {
        let suite = "ServerHealthViewModelTests.\(UUID().uuidString)"
        let defaults = try #require(UserDefaults(suiteName: suite))
        defer { defaults.removePersistentDomain(forName: suite) }
        let profileStore = UserDefaultsConnectionProfileStore(defaults: defaults, secureCredentialStore: ServerHealthTestCredentials())
        let coordinator = ConnectionSessionCoordinator(
            activeConnectionManager: ActiveConnectionManager(profileStore: profileStore),
            connectionProfileStore: profileStore,
            secureCredentialStore: ServerHealthTestCredentials(),
            sessionModelSelectionStore: UserDefaultsSessionModelSelectionStore(defaults: Self.scratchDefaults()),
            composerDraftStore: UserDefaultsComposerDraftStore(defaults: Self.scratchDefaults())
        )
        try await coordinator.saveProfile(
            ConnectionProfile(baseURL: "http://192.0.2.10:4096/", username: "opencode", password: "test-password", name: "A")
        )
        let active = try #require(coordinator.currentProfile())
        let monitor = ServerHealthFakeMonitor()
        monitor.liveStatus = ServerHealthLiveStatus(
            profileID: active.id,
            state: .reconnecting,
            lastPingMs: nil,
            lastVersion: nil,
            liveTargets: 0,
            requiredTargets: 1
        )
        let viewModel = ServersViewModel(
            coordinator: coordinator,
            healthMonitor: monitor,
            healthStore: seededStore(profileID: active.id),
            now: { [now] in now }
        )
        await viewModel.refresh()

        let quick = try #require(viewModel.healthQuickView)
        #expect(quick.state == .reconnecting)
        #expect(quick.currentPingMs == nil)
        #expect(quick.recentPings == [20, nil])
        #expect(quick.reconnects == 1)
        #expect(abs((quick.uptimePercent ?? 0) - 299.0 / 300.0 * 100) < 0.001)

        viewModel.openHealth(profileID: active.id)
        #expect(viewModel.healthRoute == ServerHealthRoute(profile: active))
    }

    @Test func serversQuickViewIsNilWithoutAnActiveProfile() async {
        let profileStore = UserDefaultsConnectionProfileStore(
            defaults: UserDefaults(suiteName: "ServerHealthViewModelTests.empty.\(UUID().uuidString)")!,
            secureCredentialStore: ServerHealthTestCredentials()
        )
        let coordinator = ConnectionSessionCoordinator(
            activeConnectionManager: ActiveConnectionManager(profileStore: profileStore),
            connectionProfileStore: profileStore,
            secureCredentialStore: ServerHealthTestCredentials(),
            sessionModelSelectionStore: UserDefaultsSessionModelSelectionStore(defaults: Self.scratchDefaults()),
            composerDraftStore: UserDefaultsComposerDraftStore(defaults: Self.scratchDefaults())
        )
        let viewModel = ServersViewModel(
            coordinator: coordinator,
            healthMonitor: ServerHealthFakeMonitor(),
            healthStore: InMemoryServerHealthStore()
        )
        await viewModel.refresh()
        #expect(viewModel.healthQuickView == nil)
    }

    @Test func coordinatorPurgesServerHealthOnRemoveAndClear() async throws {
        let suite = "ServerHealthViewModelTests.purge.\(UUID().uuidString)"
        let defaults = try #require(UserDefaults(suiteName: suite))
        defer { defaults.removePersistentDomain(forName: suite) }
        let profileStore = UserDefaultsConnectionProfileStore(defaults: defaults, secureCredentialStore: ServerHealthTestCredentials())
        final class Purges: @unchecked Sendable {
            var calls: [String?] = []
        }
        let purges = Purges()
        let coordinator = ConnectionSessionCoordinator(
            activeConnectionManager: ActiveConnectionManager(profileStore: profileStore),
            connectionProfileStore: profileStore,
            secureCredentialStore: ServerHealthTestCredentials(),
            sessionModelSelectionStore: UserDefaultsSessionModelSelectionStore(defaults: Self.scratchDefaults()),
            composerDraftStore: UserDefaultsComposerDraftStore(defaults: Self.scratchDefaults()),
            purgeServerHealth: { profileID in
                await MainActor.run { purges.calls.append(profileID) }
            }
        )
        try await coordinator.saveProfile(
            ConnectionProfile(baseURL: "http://192.0.2.10:4096/", username: "opencode", password: "test-password", name: "A")
        )
        let profile = try #require(coordinator.currentProfile())
        await coordinator.removeProfile(id: profile.id)
        await coordinator.clearConnectionData()
        #expect(purges.calls == [profile.id, nil])
    }
}

private final class ServerHealthTestCredentials: SecureCredentialStore, @unchecked Sendable {
    func readPassword(serverBaseURL: String) -> String? { nil }
    func writePassword(serverBaseURL: String, password: String) {}
    func deletePassword(serverBaseURL: String) {}
    func clearAll() {}
}
