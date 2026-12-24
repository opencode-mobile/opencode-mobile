import Foundation
import os
import SwiftData
import Testing
@testable import OpenCode_Mobile

@Suite struct SwiftDataServerHealthStoreTests {
    private func makeStores() throws -> [any ServerHealthStore] {
        [try SwiftDataServerHealthStore(container: SwiftDataServerHealthStore.makeInMemoryContainer()), InMemoryServerHealthStore()]
    }

    /// The monitor calls the store from the main actor, every few seconds during an outage.
    @MainActor
    @Test func writesFromTheMainActorAreSavedOffTheMainThread() async throws {
        let container = try SwiftDataServerHealthStore.makeInMemoryContainer()
        let store = SwiftDataServerHealthStore(container: container)
        let savedOnMain = OSAllocatedUnfairLock<[Bool]>(initialState: [])
        let observer = NotificationCenter.default.addObserver(forName: ModelContext.didSave, object: nil, queue: nil) { note in
            guard (note.object as? ModelContext)?.container === container else { return }
            let isMain = Thread.isMainThread
            savedOnMain.withLock { $0.append(isMain) }
        }
        defer { NotificationCenter.default.removeObserver(observer) }
        await store.appendEvent(.state(.live, profileID: "p1", atMs: 1))
        await store.appendPing(.success(profileID: "p1", atMs: 2, latencyMs: 3))
        #expect(savedOnMain.withLock { $0 } == [false, false])
        #expect(await store.pings(profileID: "p1", sinceMs: 0).count == 1)
    }

    @Test func pingsComeBackOldestFirstFromSince() async throws {
        for store in try makeStores() {
            await store.appendPing(.success(profileID: "p1", atMs: 30, latencyMs: 3))
            await store.appendPing(.failed(profileID: "p1", atMs: 10, failure: .timeout))
            await store.appendPing(.success(profileID: "p1", atMs: 20, latencyMs: 2, pid: 5, version: "1.0"))
            await store.appendPing(.success(profileID: "p2", atMs: 25, latencyMs: 9))
            #expect(await store.pings(profileID: "p1", sinceMs: 15) == [
                .success(profileID: "p1", atMs: 20, latencyMs: 2, pid: 5, version: "1.0"),
                .success(profileID: "p1", atMs: 30, latencyMs: 3)
            ])
            #expect(await store.pings(profileID: "p1", sinceMs: 0).first == .failed(profileID: "p1", atMs: 10, failure: .timeout))
        }
    }

    @Test func eventsStartWithTheLatestStateBeforeSince() async throws {
        for store in try makeStores() {
            await store.appendEvent(.state(.connecting, profileID: "p1", atMs: 5))
            await store.appendEvent(.state(.live, profileID: "p1", atMs: 8))
            await store.appendEvent(.failure(.network, profileID: "p1", atMs: 9))
            await store.appendEvent(.state(.offline, profileID: "p1", atMs: 20))
            await store.appendEvent(.restart(version: "2", previousVersion: "1", profileID: "p1", atMs: 25))
            await store.appendEvent(.state(.live, profileID: "p2", atMs: 12))
            #expect(await store.events(profileID: "p1", sinceMs: 10) == [
                .state(.live, profileID: "p1", atMs: 8),
                .state(.offline, profileID: "p1", atMs: 20),
                .restart(version: "2", previousVersion: "1", profileID: "p1", atMs: 25)
            ])
            #expect(await store.latestState(profileID: "p1") == .offline)
            #expect(await store.latestState(profileID: "p3") == nil)
        }
    }

    @Test func lastPidIsTheNewestCheckWithAPidOrVersion() async throws {
        for store in try makeStores() {
            #expect(await store.lastPid(profileID: "p1") == nil)
            await store.appendPing(.success(profileID: "p1", atMs: 1, latencyMs: 1, pid: 10, version: "1.0"))
            await store.appendPing(.success(profileID: "p1", atMs: 2, latencyMs: 1, pid: nil, version: "1.1"))
            await store.appendPing(.failed(profileID: "p1", atMs: 3, failure: .network))
            #expect(await store.lastPid(profileID: "p1") == ServerHealthProcessIdentity(pid: nil, version: "1.1"))
        }
    }

    @Test func pruneAndPurge() async throws {
        for store in try makeStores() {
            await store.appendPing(.success(profileID: "p1", atMs: 1, latencyMs: 1))
            await store.appendPing(.success(profileID: "p1", atMs: 100, latencyMs: 1))
            await store.appendEvent(.state(.live, profileID: "p1", atMs: 1))
            await store.appendEvent(.state(.live, profileID: "p2", atMs: 100))
            await store.prune(olderThanMs: 50)
            #expect(await store.pings(profileID: "p1", sinceMs: 0).map(\.atMs) == [100])
            #expect(await store.events(profileID: "p1", sinceMs: 0).isEmpty)
            await store.purge(profileID: "p2")
            #expect(await store.events(profileID: "p2", sinceMs: 0).isEmpty)
            #expect(await store.pings(profileID: "p1", sinceMs: 0).count == 1)
            await store.purgeAll()
            #expect(await store.pings(profileID: "p1", sinceMs: 0).isEmpty)
        }
    }

    @Test func replaceEventUpdatesThatRowOnly() async throws {
        let detail = ServerHealthFailureDetail(request: "GET /api/event")
        let open = ServerHealthEvent.failure(.network, detail: detail, profileID: "p1", atMs: 5)
        let merged = ServerHealthEvent.failure(.network, detail: detail, profileID: "p1", atMs: 9, count: 2, firstAtMs: 5)
        let bare = ServerHealthEvent.failure(.timeout, profileID: "p1", atMs: 6)
        let bareMerged = ServerHealthEvent.failure(.timeout, profileID: "p1", atMs: 10, count: 2, firstAtMs: 6)
        for store in try makeStores() {
            await store.appendEvent(.state(.reconnecting, profileID: "p1", atMs: 5))
            await store.appendEvent(open)
            await store.appendEvent(bare)
            await store.replaceEvent(open, with: merged)
            await store.replaceEvent(bare, with: bareMerged)
            #expect(await store.events(profileID: "p1", sinceMs: 0) == [.state(.reconnecting, profileID: "p1", atMs: 5), merged, bareMerged])
            await store.purge(profileID: "p1")
            await store.replaceEvent(merged, with: open)
            #expect(await store.events(profileID: "p1", sinceMs: 0).isEmpty)
        }
    }

    @Test func failureDetailsComeBack() async throws {
        let detail = ServerHealthFailureDetail(request: "GET /api/info", httpStatus: 503)
        for store in try makeStores() {
            await store.appendPing(.failed(profileID: "p1", atMs: 1, failure: .server, detail: detail))
            await store.appendPing(.failed(profileID: "p1", atMs: 2, failure: .timeout))
            await store.appendEvent(.failure(.auth, detail: detail, profileID: "p1", atMs: 3))
            #expect(await store.pings(profileID: "p1", sinceMs: 0).map(\.detail) == [detail, nil])
            #expect(await store.events(profileID: "p1", sinceMs: 0).map(\.failureDetail) == [detail])
        }
    }

    /// A store written before `ServerHealthPingRecord.detail` existed opens with the current
    /// schema and keeps every row.
    @Test func aStoreFromBeforeFailureDetailsKeepsItsHistory() async throws {
        let directory = FileManager.default.temporaryDirectory
            .appendingPathComponent("server-health-migration-\(UUID().uuidString)", isDirectory: true)
        try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        defer { try? FileManager.default.removeItem(at: directory) }
        let url = directory.appendingPathComponent("server_health.store", isDirectory: false)

        do {
            let schema = Schema([LegacyServerHealthSchema.ServerHealthPingRecord.self, LegacyServerHealthSchema.ServerHealthEventRecord.self])
            let container = try ModelContainer(
                for: schema,
                configurations: [ModelConfiguration("server_health", schema: schema, url: url)]
            )
            let context = ModelContext(container)
            context.insert(LegacyServerHealthSchema.ServerHealthPingRecord(
                profileID: "p1", atMs: 10, latencyMs: 23, failure: nil, pid: 7, version: "2.2.4"
            ))
            context.insert(LegacyServerHealthSchema.ServerHealthPingRecord(
                profileID: "p1", atMs: 20, latencyMs: nil, failure: "timeout", pid: nil, version: nil
            ))
            context.insert(LegacyServerHealthSchema.ServerHealthEventRecord(
                profileID: "p1", atMs: 5, kind: "state", value: "live", detail: nil
            ))
            context.insert(LegacyServerHealthSchema.ServerHealthEventRecord(
                profileID: "p1", atMs: 15, kind: "failure", value: "network", detail: nil
            ))
            try context.save()
        }

        let store = SwiftDataServerHealthStore(container: try SwiftDataServerHealthStore.makeContainer(at: url))
        #expect(await store.pings(profileID: "p1", sinceMs: 0) == [
            .success(profileID: "p1", atMs: 10, latencyMs: 23, pid: 7, version: "2.2.4"),
            .failed(profileID: "p1", atMs: 20, failure: .timeout)
        ])
        #expect(await store.events(profileID: "p1", sinceMs: 0) == [
            .state(.live, profileID: "p1", atMs: 5),
            .failure(.network, profileID: "p1", atMs: 15)
        ])
        // New rows carry the new column next to the old ones.
        let detail = ServerHealthFailureDetail(request: "GET /api/info", httpStatus: 503)
        await store.appendPing(.failed(profileID: "p1", atMs: 30, failure: .server, detail: detail))
        #expect(await store.pings(profileID: "p1", sinceMs: 0).map(\.detail) == [nil, nil, detail])
    }
}

/// The Server Health models as first released, without `ServerHealthPingRecord.detail`. The
/// nested classes keep the released entity names.
enum LegacyServerHealthSchema {
    @Model
    final class ServerHealthPingRecord {
        var profileID: String
        var atMs: Int64
        var latencyMs: Int?
        var failure: String?
        var pid: Int?
        var version: String?

        init(profileID: String, atMs: Int64, latencyMs: Int?, failure: String?, pid: Int?, version: String?) {
            self.profileID = profileID
            self.atMs = atMs
            self.latencyMs = latencyMs
            self.failure = failure
            self.pid = pid
            self.version = version
        }
    }

    @Model
    final class ServerHealthEventRecord {
        var profileID: String
        var atMs: Int64
        var kind: String
        var value: String
        var detail: String?

        init(profileID: String, atMs: Int64, kind: String, value: String, detail: String?) {
            self.profileID = profileID
            self.atMs = atMs
            self.kind = kind
            self.value = value
            self.detail = detail
        }
    }
}
