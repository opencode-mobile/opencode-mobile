import Foundation
import Observation

/// Opens Server Health for one Connection Profile.
struct ServerHealthRoute: Identifiable, Hashable {
    let profileID: String
    let profileName: String
    let serverProtocol: ServerProtocol?
    /// Host and port, as the Servers list shows them.
    let address: String?
    /// Hosts and names a copied report must not carry; see `FeedbackLogRedactor`. Nil when the
    /// profile was not read: copied text then leaves error text out.
    let redactionTerms: [String]?

    var id: String { profileID }

    init(
        profileID: String,
        profileName: String,
        serverProtocol: ServerProtocol?,
        address: String? = nil,
        redactionTerms: [String]? = nil
    ) {
        self.profileID = profileID
        self.profileName = profileName
        self.serverProtocol = serverProtocol
        self.address = address
        self.redactionTerms = redactionTerms
    }

    init(profile: ConnectionProfile) {
        self.init(
            profileID: profile.id,
            profileName: profile.displayName,
            serverProtocol: profile.serverProtocol,
            address: ConnectionProfileIdentity.hostLabel(profile.baseURL),
            redactionTerms: FeedbackLogRedactor(profile: profile).terms
        )
    }
}

struct ServerHealthUiState: Equatable {
    var profileName: String
    /// "API v1" or "API v2"; nil before the protocol is known.
    var protocolLabel: String?
    var status: ServerHealthConnectionState
    var currentPingMs: Int?
    var recentPings: [Int?]
    var recentP95Ms: Int?
    var range: ServerHealthRange
    var report: ServerHealthReport?
    var serverVersion: String?
    var liveTargets: Int
    var requiredTargets: Int
    /// Live status (state, current ping, event streams) applies only to the active profile.
    var isActiveProfile: Bool
    /// Host and port for the event sheet; nil when the route did not carry it.
    var address: String?
    var filter: ServerHealthActivityFilter = .all
    var summary: ServerHealthSummary = .none

    /// The feed lines the selected filter chip shows, newest first.
    var visibleActivity: [ServerHealthActivityEntry] {
        (report?.activity ?? []).filter(filter.matches)
    }

    func activityCount(_ filter: ServerHealthActivityFilter) -> Int {
        (report?.activity ?? []).count(where: filter.matches)
    }
}

/// Server Health for one profile. Works for any saved profile; only the active one is live.
@MainActor
@Observable
final class ServerHealthViewModel {
    static let defaultReloadThrottle: Duration = .seconds(2)

    private(set) var state: ServerHealthUiState

    @ObservationIgnored private let route: ServerHealthRoute
    @ObservationIgnored private let monitor: any ServerHealthMonitoring
    @ObservationIgnored private let store: any ServerHealthStore
    @ObservationIgnored private let now: () -> Int64
    @ObservationIgnored private let reloadThrottle: Duration
    @ObservationIgnored private let sleep: @Sendable (Duration) async -> Void
    @ObservationIgnored private let appVersion: String
    @ObservationIgnored private let timeZone: TimeZone
    @ObservationIgnored private var pings: [ServerHealthPing] = []
    @ObservationIgnored private var events: [ServerHealthEvent] = []
    @ObservationIgnored private var storedVersion: String?
    @ObservationIgnored private var loadedRevision: Int?
    @ObservationIgnored private var lastReload: ContinuousClock.Instant?
    /// Bumped by every rebuild; only the newest one applies its report.
    @ObservationIgnored private var rebuildGeneration = 0

    init(
        route: ServerHealthRoute,
        monitor: any ServerHealthMonitoring,
        store: any ServerHealthStore,
        now: @escaping () -> Int64 = { Int64(Date().timeIntervalSince1970 * 1000) },
        reloadThrottle: Duration = ServerHealthViewModel.defaultReloadThrottle,
        sleep: @escaping @Sendable (Duration) async -> Void = { try? await Task.sleep(for: $0) },
        appVersion: String = AppVersion.current().version,
        timeZone: TimeZone = .current
    ) {
        self.route = route
        self.monitor = monitor
        self.store = store
        self.now = now
        self.reloadThrottle = reloadThrottle
        self.sleep = sleep
        self.appVersion = appVersion
        self.timeZone = timeZone
        state = ServerHealthUiState(
            profileName: route.profileName,
            protocolLabel: ServerHealthText.protocolLabel(route.serverProtocol),
            status: .stopped,
            currentPingMs: nil,
            recentPings: [],
            recentP95Ms: nil,
            range: .day,
            report: nil,
            serverVersion: nil,
            liveTargets: 0,
            requiredTargets: 0,
            isActiveProfile: false,
            address: route.address
        )
    }

    /// Follows the monitor until the task is cancelled: live fields at once, data reloads at
    /// most every `reloadThrottle`.
    func observe() async {
        for await _ in monitor.updates() {
            applyLiveStatus()
            guard monitor.revision != loadedRevision else { continue }
            if let lastReload {
                let elapsed = lastReload.duration(to: ContinuousClock.now)
                if elapsed < reloadThrottle {
                    await sleep(reloadThrottle - elapsed)
                    if Task.isCancelled { return }
                }
            }
            await reload()
        }
    }

    func selectRange(_ range: ServerHealthRange) async {
        guard range != state.range else { return }
        state.range = range
        await rebuild()
    }

    func selectFilter(_ filter: ServerHealthActivityFilter) {
        state.filter = filter
    }

    /// The selected range as text for the clipboard; nil before the first report.
    func reportText() -> String? {
        guard let report = state.report else { return nil }
        return ServerHealthReportText.range(
            report: report,
            live: ServerHealthReportText.Live(
                status: state.status,
                sinceMs: state.summary.sinceMs,
                liveTargets: state.isActiveProfile ? state.liveTargets : nil,
                requiredTargets: state.isActiveProfile ? state.requiredTargets : nil
            ),
            context: reportContext
        )
    }

    /// One activity line as text for the clipboard.
    func eventText(_ entry: ServerHealthActivityEntry) -> String {
        ServerHealthReportText.event(entry, context: reportContext)
    }

    private var reportContext: ServerHealthReportText.Context {
        let redactor = route.redactionTerms.map { FeedbackLogRedactor(terms: $0) }
        return ServerHealthReportText.Context(
            appVersion: appVersion,
            address: route.address,
            protocolLabel: route.serverProtocol.map { $0 == .v2 ? "API v2" : "API v1" },
            serverVersion: state.serverVersion,
            timeZone: timeZone,
            redact: redactor.map { redactor in { redactor.redact($0) } }
        )
    }

    /// Loads the last 7 days once and builds the report for the selected range from it. Up to a
    /// week of pings: the fetch and the report run off the MainActor so opening the page stays smooth.
    func reload() async {
        lastReload = ContinuousClock.now
        loadedRevision = monitor.revision
        let since = now() - ServerHealthRetention.windowMs
        let record = await Self.loadRecord(store: store, profileID: route.profileID, sinceMs: since)
        if Task.isCancelled { return }
        pings = record.pings
        events = record.events
        storedVersion = record.storedVersion
        applyLiveStatus()
        await rebuild()
    }

    private func applyLiveStatus() {
        let live = monitor.liveStatus
        let isActive = live.profileID == route.profileID
        state.isActiveProfile = isActive
        let status: ServerHealthConnectionState = isActive ? live.state : .stopped
        if status != state.status {
            // The summary describes the old status; the reload that follows the change builds a new one.
            state.summary = .none
        }
        state.status = status
        state.currentPingMs = isActive ? live.lastPingMs : nil
        state.liveTargets = isActive ? live.liveTargets : 0
        state.requiredTargets = isActive ? live.requiredTargets : 0
        state.serverVersion = (isActive ? live.lastVersion : nil) ?? storedVersion
    }

    private func rebuild() async {
        rebuildGeneration += 1
        let generation = rebuildGeneration
        let range = state.range
        let status = state.status
        let built = await Self.buildReport(pings: pings, events: events, nowMs: now(), range: range, status: status)
        // A rebuild started while this one ran (new range or newer pings) wins; it applies its own.
        guard generation == rebuildGeneration, range == state.range, !Task.isCancelled else { return }
        state.recentPings = built.recentPings
        state.recentP95Ms = built.recentP95Ms
        state.report = built.report
        // The status can move while the report builds; a summary for the old one would mislead.
        state.summary = status == state.status ? built.summary : .none
    }

    private struct Record: Sendable {
        let pings: [ServerHealthPing]
        let events: [ServerHealthEvent]
        let storedVersion: String?
    }

    private struct BuiltReport: Sendable {
        let recentPings: [Int?]
        let recentP95Ms: Int?
        let report: ServerHealthReport
        let summary: ServerHealthSummary
    }

    /// The store's methods run on the caller's executor, so this is what keeps the fetch off Main.
    @concurrent
    private nonisolated static func loadRecord(
        store: any ServerHealthStore,
        profileID: String,
        sinceMs: Int64
    ) async -> Record {
        let pings = await store.pings(profileID: profileID, sinceMs: sinceMs)
        let events = await store.events(profileID: profileID, sinceMs: sinceMs)
        let version = await store.lastPid(profileID: profileID)?.version
        return Record(pings: pings, events: events, storedVersion: version)
    }

    @concurrent
    private nonisolated static func buildReport(
        pings: [ServerHealthPing],
        events: [ServerHealthEvent],
        nowMs: Int64,
        range: ServerHealthRange,
        status: ServerHealthConnectionState
    ) async -> BuiltReport {
        let recent = ServerHealthReportBuilder.recentPings(pings, nowMs: nowMs)
        let report = ServerHealthReportBuilder.build(pings: pings, events: events, nowMs: nowMs, range: range)
        return BuiltReport(
            recentPings: recent,
            recentP95Ms: ServerHealthReportBuilder.percentile(recent.compactMap { $0 }.sorted(), 95),
            report: report,
            summary: ServerHealthSummary.build(status: status, pings: pings, events: events, activity: report.activity)
        )
    }
}
