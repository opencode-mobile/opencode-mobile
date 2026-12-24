import Foundation
import Testing
@testable import OpenCode_Mobile

@Suite struct ServerHealthActivityBuilderTests {
    private let start: Int64 = 1_700_000_000_000
    private let second: Int64 = 1_000
    private var end: Int64 { start + 3_600_000 }

    private func state(_ value: ServerHealthConnectionState, at seconds: Int64) -> ServerHealthEvent {
        .state(value, profileID: "p1", atMs: start + seconds * second)
    }

    private func failure(
        _ category: ServerHealthFailureCategory,
        at seconds: Int64,
        status: Int? = nil
    ) -> ServerHealthEvent {
        .failure(
            category,
            detail: ServerHealthFailureDetail(request: "GET /api/event", httpStatus: status),
            profileID: "p1",
            atMs: start + seconds * second
        )
    }

    private func failedCheck(
        _ category: ServerHealthFailureCategory,
        at seconds: Int64,
        status: Int? = nil
    ) -> ServerHealthPing {
        .failed(
            profileID: "p1",
            atMs: start + seconds * second,
            failure: category,
            detail: ServerHealthFailureDetail(request: "GET /api/info", httpStatus: status)
        )
    }

    private func build(pings: [ServerHealthPing] = [], events: [ServerHealthEvent] = []) -> [ServerHealthActivityEntry] {
        ServerHealthActivityBuilder.build(pings: pings, events: events, rangeStartMs: start, nowMs: end)
    }

    @Test func consecutiveFailedChecksOfOneKindShareALine() {
        let entries = build(pings: [
            failedCheck(.timeout, at: 0),
            failedCheck(.timeout, at: 30),
            failedCheck(.timeout, at: 60),
            .success(profileID: "p1", atMs: start + 90 * second, latencyMs: 20),
            failedCheck(.timeout, at: 120)
        ])
        #expect(entries.map(\.count) == [1, 3])
        #expect(entries.last?.firstAtMs == start)
        #expect(entries.last?.lastAtMs == start + 60 * second)
        #expect(entries.allSatisfy { $0.kind == .check && $0.category == .timeout })
    }

    @Test func aRunBreaksOnAnotherCategoryStatusOrALongGap() {
        let entries = build(pings: [
            failedCheck(.server, at: 0, status: 503),
            failedCheck(.server, at: 30, status: 503),
            failedCheck(.server, at: 60, status: 500),
            failedCheck(.auth, at: 90, status: 401),
            failedCheck(.auth, at: 300, status: 401)
        ])
        #expect(entries.map(\.count) == [1, 1, 1, 2])
        #expect(entries.map(\.result) == [.http(401), .http(401), .http(500), .http(503)])
    }

    @Test func repeatedStreamFailuresShareALineUntilLiveComesBack() {
        let entries = build(events: [
            state(.live, at: 0),
            failure(.network, at: 100),
            state(.reconnecting, at: 100),
            failure(.network, at: 110),
            failure(.network, at: 130),
            state(.live, at: 140),
            failure(.network, at: 200),
            state(.reconnecting, at: 201)
        ]).filter { $0.kind == .stream }
        #expect(entries.map(\.count) == [1, 3])
        #expect(entries.map(\.firstAtMs) == [start + 200 * second, start + 100 * second])
        #expect(entries.allSatisfy { $0.fromState == .live && $0.toState == .reconnecting })
    }

    /// Same stored text as on Android.
    @Test func aRowOfRepeatsCountsEveryAttemptFromTheFirst() {
        let detail = ServerHealthFailureDetail(request: "GET /api/event", httpStatus: 503)
        let row = ServerHealthEvent.failure(
            .server, detail: detail, profileID: "p1", atMs: start + 30 * second, count: 4, firstAtMs: start + 8 * second
        )
        #expect(row.detail == #"{"count":4,"first":\#(start + 8 * second),"request":"GET /api/event","status":503}"#)
        #expect(row.failureDetail == detail)
        let alone = build(events: [row])
        #expect(alone.map(\.count) == [4])
        #expect(alone.map(\.firstAtMs) == [start + 8 * second])
        #expect(alone.map(\.lastAtMs) == [start + 30 * second])
        let joined = build(events: [failure(.server, at: 1, status: 503), row])
        #expect(joined.map(\.count) == [5])
        #expect(joined.map(\.firstAtMs) == [start + second])
        #expect(joined.map(\.lastAtMs) == [start + 30 * second])
    }

    @Test func aStreamFailureOfAnotherKindStartsItsOwnLine() {
        let entries = build(events: [
            state(.live, at: 0),
            failure(.heartbeat, at: 100),
            state(.reconnecting, at: 100),
            failure(.auth, at: 105, status: 401),
            state(.authFailed, at: 105)
        ]).filter { $0.kind == .stream }
        #expect(entries.map(\.category) == [.auth, .heartbeat])
        #expect(entries.map(\.toState) == [.authFailed, .reconnecting])
        #expect(entries.map(\.result) == [.http(401), .heartbeatStall])
    }

    @Test func aFailureTakesTheDropNotALaterStateChange() {
        let entries = build(events: [
            state(.live, at: 0),
            state(.reconnecting, at: 100),
            .state(.offline, profileID: "p1", atMs: start + 100_500),
            .failure(.network, detail: nil, profileID: "p1", atMs: start + 100_600)
        ]).filter { $0.kind == .stream }
        #expect(entries.count == 1)
        #expect(entries.first?.fromState == .live)
        #expect(entries.first?.toState == .reconnecting)
    }

    @Test func aDropWithoutAFailedAttemptStillGetsALine() {
        let entries = build(events: [state(.live, at: 0), state(.offline, at: 50)])
        #expect(entries.map(\.kind) == [.stream, .live])
        #expect(entries.first?.category == nil)
        #expect(entries.first?.isFailure == false)
        #expect(entries.first?.fromState == .live)
        #expect(entries.first?.toState == .offline)
    }

    @Test func liveLinesSayHowLongADropLasted() {
        let entries = build(events: [
            state(.connecting, at: 0),
            state(.live, at: 5),
            state(.reconnecting, at: 100),
            state(.offline, at: 110),
            state(.live, at: 137),
            state(.stopped, at: 200),
            state(.connecting, at: 300),
            state(.live, at: 301)
        ]).filter { $0.kind == .live }
        #expect(entries.map(\.recoveryMs) == [nil, 37 * second, nil])
        #expect(entries.map(\.fromState) == [.connecting, .offline, .connecting])
    }

    @Test func stateBeforeTheRangeSetsWhereItStarts() {
        let entries = build(events: [
            .state(.live, profileID: "p1", atMs: start - 60 * second),
            state(.reconnecting, at: 10),
            state(.live, at: 20)
        ])
        #expect(entries.map(\.kind) == [.live, .stream])
        #expect(entries.first?.recoveryMs == 10 * second)
    }

    @Test func aDropFromBeforeTheRangeStillHasItsFullLength() {
        let entries = build(events: [state(.live, at: -900), state(.reconnecting, at: -600), state(.live, at: 60)])
        // Only the recovery is in the range: the drop itself gets no line here.
        #expect(entries.map(\.kind) == [.live])
        #expect(entries.first?.recoveryMs == 660 * second)
    }

    @Test func anUnknownStartBeforeTheRangeGivesNoLength() {
        let closedBetween = build(events: [
            state(.live, at: -900), state(.reconnecting, at: -600), state(.stopped, at: -500), state(.live, at: 60)
        ])
        #expect(closedBetween.map(\.recoveryMs) == [nil])
        // The record starts during the outage: when live updates dropped is not known.
        let cutRecord = build(events: [state(.offline, at: -600), state(.live, at: 60)])
        #expect(cutRecord.map(\.recoveryMs) == [nil])
    }

    @Test func restartsCarryBothVersions() {
        let entries = build(events: [.restart(version: "2.2.5", previousVersion: "2.2.4", profileID: "p1", atMs: start + 10)])
        #expect(entries == [ServerHealthActivityEntry(
            id: "restart-\(start + 10)",
            kind: .restart,
            firstAtMs: start + 10,
            version: "2.2.5",
            previousVersion: "2.2.4"
        )])
    }

    @Test func linesAreNewestFirstWithUniqueIDsAndOutsideTheRangeDropped() {
        let entries = build(
            pings: [failedCheck(.timeout, at: 40), failedCheck(.network, at: -10), failedCheck(.network, at: 4_000)],
            events: [
                state(.live, at: 0),
                failure(.server, at: 30),
                failure(.auth, at: 30, status: 401),
                state(.reconnecting, at: 30),
                .restart(version: "2", previousVersion: "1", profileID: "p1", atMs: start + 50 * second),
                state(.live, at: 50)
            ]
        )
        #expect(entries.map(\.kind) == [.live, .restart, .check, .stream, .stream, .live])
        #expect(Set(entries.map(\.id)).count == entries.count)
        #expect(entries.map(\.firstAtMs) == entries.map(\.firstAtMs).sorted(by: >))
    }

    @Test func filtersPickTheirLines() {
        let live = ServerHealthActivityEntry(kind: .live, firstAtMs: 1)
        let check = ServerHealthActivityEntry(kind: .check, firstAtMs: 2, category: .timeout)
        let stream = ServerHealthActivityEntry(kind: .stream, firstAtMs: 3, category: .network)
        let drop = ServerHealthActivityEntry(kind: .stream, firstAtMs: 4)
        let restart = ServerHealthActivityEntry(kind: .restart, firstAtMs: 5)
        let all = [live, check, stream, drop, restart]
        #expect(all.filter(ServerHealthActivityFilter.all.matches) == all)
        #expect(all.filter(ServerHealthActivityFilter.errors.matches) == [check, stream])
        #expect(all.filter(ServerHealthActivityFilter.connection.matches) == [live, stream, drop])
        #expect(all.filter(ServerHealthActivityFilter.restarts.matches) == [restart])
    }

    @Test func resultsFollowTheStatusThenTheCategory() {
        func result(_ kind: ServerHealthActivityKind, _ category: ServerHealthFailureCategory, status: Int? = nil) -> ServerHealthActivityResult? {
            ServerHealthActivityEntry(
                kind: kind, firstAtMs: 0, category: category, detail: ServerHealthFailureDetail(httpStatus: status)
            ).result
        }
        #expect(result(.check, .server, status: 503) == .http(503))
        #expect(result(.check, .server, status: 200) == .unhealthy)
        #expect(result(.check, .timeout) == .noResponse)
        #expect(result(.check, .network) == .noConnection)
        #expect(result(.check, .other, status: 200) == .unexpectedResponse)
        #expect(result(.stream, .server) == .streamEnded)
        #expect(result(.stream, .heartbeat) == .heartbeatStall)
        #expect(ServerHealthActivityEntry(kind: .live, firstAtMs: 0).result == nil)
    }

    @Test func summaryIsEmptyWhenTheRecordDisagreesWithTheStatus() {
        let events = [state(.live, at: 0)]
        #expect(ServerHealthSummary.build(status: .offline, pings: [], events: events, activity: []) == .none)
        #expect(
            ServerHealthSummary.build(status: .live, pings: [], events: events, activity: [])
                == ServerHealthSummary(sinceMs: start, cause: nil, failedChecksSince: 0)
        )
    }
}
