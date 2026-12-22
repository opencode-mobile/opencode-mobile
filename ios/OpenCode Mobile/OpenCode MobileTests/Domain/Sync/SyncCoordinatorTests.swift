import Foundation
import Testing
@testable import OpenCode_Mobile

/// Coordinator rules of #1263. The connection never emits on its own: tests drive lease and
/// world changes through the coordinator's handlers, so every transition lands in a chosen
/// order. Timers (head start, retry) run on ``FakeSyncClock``.
@Suite(.serialized)
struct SyncCoordinatorTests {
    // MARK: Basics

    @Test func registeredProjectionStartsStaleUntilLoaderSucceeds() async {
        let env = CoordinatorHarness()
        let key = ProjectionKey.sessionList(directory: "/repo")
        let loads = Locked(0)
        let registration = env.coordinator.register(key: key) {
            loads.mutate { $0 += 1 }
        }
        defer { env.coordinator.unregister(registration) }
        let states = StateCollector()
        let task = Task { await states.collect(env.coordinator.observe(key)) }
        _ = await coordinatorWaitUntil { states.latest == .stale }
        env.coordinator.visible(key, true)
        await env.coordinator.ensureFresh(key)
        _ = await coordinatorWaitUntil { states.latest == .fresh }
        task.cancel()
        #expect(states.values.contains(.stale))
        #expect(states.values.contains(.syncing))
        #expect(states.latest == .fresh)
        #expect(loads.value == 1)
    }

    @Test func secondEnsureFreshWhileSyncingJoinsTheLoad() async {
        let env = CoordinatorHarness()
        let key = ProjectionKey.sessionStatuses(directory: "/repo")
        let loads = Locked(0)
        let gate = LoaderGate()
        let registration = env.coordinator.register(key: key) {
            loads.mutate { $0 += 1 }
            await gate.wait()
        }
        defer { env.coordinator.unregister(registration) }
        let first = Task.detached { await env.coordinator.ensureFresh(key) }
        _ = await coordinatorWaitUntil { loads.value == 1 }
        let second = Task.detached { await env.coordinator.ensureFresh(key) }
        gate.release()
        _ = await first.value
        _ = await second.value
        #expect(loads.value == 1)
    }

    @Test func invalidateDuringLoadReloadsOnceAfterIt() async {
        let env = CoordinatorHarness()
        let key = ProjectionKey.questions(directory: "/repo")
        let loads = Locked(0)
        let gate = LoaderGate()
        let registration = env.coordinator.register(key: key) {
            loads.mutate { $0 += 1 }
            if loads.value == 1 { await gate.wait() }
        }
        defer { env.coordinator.unregister(registration) }
        env.coordinator.visible(key, true)
        _ = await coordinatorWaitUntil { loads.value == 1 }
        env.coordinator.invalidate(key)
        gate.release()
        let reloaded = await coordinatorWaitUntil { loads.value == 2 && env.state(of: key) == .fresh }
        #expect(reloaded)
        #expect(loads.value == 2)
    }

    // MARK: Ungated REST

    @Test func firstLoadRunsWhileNoLeaseIsLive() async {
        let env = CoordinatorHarness(snapshot: .v1(directories: ["/repo"], live: []))
        let key = ProjectionKey.sessionList(directory: "/repo")
        let loads = Locked(0)
        let registration = env.coordinator.register(key: key) { loads.mutate { $0 += 1 } }
        defer { env.coordinator.unregister(registration) }
        env.coordinator.visible(key, true)
        let loaded = await coordinatorWaitUntil { loads.value == 1 && env.state(of: key) == .fresh }
        #expect(loaded)
    }

    @Test func loadBeforeLeaseLiveIsReReadExactlyOnceAndQuietly() async {
        let env = CoordinatorHarness(snapshot: .v2(live: false))
        let key = ProjectionKey.sessionList(directory: "/repo")
        let loads = Locked(0)
        let registration = env.coordinator.register(key: key) { loads.mutate { $0 += 1 } }
        defer { env.coordinator.unregister(registration) }
        env.coordinator.visible(key, true)
        _ = await coordinatorWaitUntil { loads.value == 1 && env.state(of: key) == .fresh }
        let states = StateCollector()
        let task = Task { await states.collect(env.coordinator.observe(key)) }
        _ = await coordinatorWaitUntil { states.latest == .fresh }

        env.coordinator.onSnapshot(.v2(live: true))
        let confirmed = await coordinatorWaitUntil { loads.value == 2 }
        #expect(confirmed)
        // The same lease-live transition never asks again.
        env.coordinator.onSnapshot(.v2(live: true))
        env.coordinator.invalidate(.sessionStatuses(directory: "/unrelated"))
        let extra = await coordinatorWaitUntil(timeoutMs: 200) { loads.value > 2 }
        #expect(!extra)
        task.cancel()
        // Quiet: the key never left Fresh for the confirm read.
        #expect(states.values.allSatisfy { $0 == .fresh })

        // A new transition (drop, then live again) confirms once more.
        env.coordinator.onSnapshot(.v2(live: false))
        env.coordinator.onSnapshot(.v2(live: true))
        let reconfirmed = await coordinatorWaitUntil { loads.value == 3 }
        #expect(reconfirmed)
    }

    @Test func loadAfterLeaseLiveIsNotReRead() async {
        let env = CoordinatorHarness(snapshot: .v2(live: true))
        let key = ProjectionKey.sessionList(directory: "/repo")
        let loads = Locked(0)
        let registration = env.coordinator.register(key: key) { loads.mutate { $0 += 1 } }
        defer { env.coordinator.unregister(registration) }
        env.coordinator.visible(key, true)
        _ = await coordinatorWaitUntil { loads.value == 1 && env.state(of: key) == .fresh }
        env.coordinator.onSnapshot(.v2(live: true))
        let extra = await coordinatorWaitUntil(timeoutMs: 200) { loads.value > 1 }
        #expect(!extra)
    }

    @Test func v1SlowProjectLeaseDefersOnlyItsOwnKeys() async {
        let env = CoordinatorHarness(snapshot: .v1(directories: ["/a", "/b"], live: ["/a"]))
        let a = ProjectionKey.sessionList(directory: "/a")
        let b = ProjectionKey.sessionList(directory: "/b")
        let loadsA = Locked(0)
        let loadsB = Locked(0)
        let regA = env.coordinator.register(key: a) { loadsA.mutate { $0 += 1 } }
        let regB = env.coordinator.register(key: b) { loadsB.mutate { $0 += 1 } }
        defer {
            env.coordinator.unregister(regA)
            env.coordinator.unregister(regB)
        }
        env.coordinator.visible(a, true)
        env.coordinator.visible(b, true)
        let both = await coordinatorWaitUntil { env.state(of: a) == .fresh && env.state(of: b) == .fresh }
        #expect(both)

        // /b's stream comes up late: only /b is confirmed again.
        env.coordinator.onSnapshot(.v1(directories: ["/a", "/b"], live: ["/a", "/b"]))
        let confirmedB = await coordinatorWaitUntil { loadsB.value == 2 }
        #expect(confirmedB)
        #expect(loadsA.value == 1)

        // /a's stream drops: nothing goes stale, nothing is read.
        env.coordinator.onSnapshot(.v1(directories: ["/a", "/b"], live: ["/b"]))
        let extra = await coordinatorWaitUntil(timeoutMs: 200) { loadsA.value > 1 || loadsB.value > 2 }
        #expect(!extra)
        #expect(env.state(of: a) == .fresh)
        #expect(env.state(of: b) == .fresh)
    }

    @Test func paintedKeyWaitsTheHeadStartForItsLease() async {
        let clock = FakeSyncClock()
        let env = CoordinatorHarness(snapshot: .v2(live: false), clock: clock, headStartMs: 250)
        let key = ProjectionKey.sessionList(directory: "/repo")
        let loads = Locked(0)
        let registration = env.coordinator.register(key: key) { loads.mutate { $0 += 1 } }
        defer { env.coordinator.unregister(registration) }
        env.coordinator.markPainted(key)
        env.coordinator.visible(key, true)
        let waiting = await coordinatorWaitUntil { clock.waitersCount == 1 }
        #expect(waiting)
        #expect(loads.value == 0)
        #expect(clock.pendingDelays == [250])
        clock.releaseNextSleep()
        let loaded = await coordinatorWaitUntil { loads.value == 1 }
        #expect(loaded)
    }

    @Test func leaseGoingLiveEndsTheHeadStartWithOneRead() async {
        let clock = FakeSyncClock()
        let env = CoordinatorHarness(snapshot: .v2(live: false), clock: clock, headStartMs: 250)
        let key = ProjectionKey.sessionList(directory: "/repo")
        let loads = Locked(0)
        let registration = env.coordinator.register(key: key) { loads.mutate { $0 += 1 } }
        defer { env.coordinator.unregister(registration) }
        env.coordinator.markPainted(key)
        env.coordinator.visible(key, true)
        _ = await coordinatorWaitUntil { clock.waitersCount == 1 }
        env.coordinator.onSnapshot(.v2(live: true))
        let loaded = await coordinatorWaitUntil { loads.value == 1 && env.state(of: key) == .fresh }
        #expect(loaded)
        // Loaded after the lease went live: confirmed, so no second read.
        let extra = await coordinatorWaitUntil(timeoutMs: 200) { loads.value > 1 }
        #expect(!extra)
    }

    @Test func unpaintedKeyLoadsWithoutHeadStart() async {
        let clock = FakeSyncClock()
        let env = CoordinatorHarness(snapshot: .v2(live: false), clock: clock, headStartMs: 250)
        let key = ProjectionKey.sessionList(directory: "/repo")
        let loads = Locked(0)
        let registration = env.coordinator.register(key: key) { loads.mutate { $0 += 1 } }
        defer { env.coordinator.unregister(registration) }
        env.coordinator.visible(key, true)
        let loaded = await coordinatorWaitUntil { loads.value == 1 }
        #expect(loaded)
        #expect(clock.releasedDelays.isEmpty)
    }

    @Test func manualRefreshRunsWithoutALiveLeaseAndReturnsItsFailure() async {
        let env = CoordinatorHarness(snapshot: LiveConnectionSnapshot(
            connectionState: .disconnected,
            requiredTargets: ["api/event"],
            liveTargets: []
        ))
        let key = ProjectionKey.sessionList(directory: "/repo")
        let attempts = Locked(0)
        let registration = env.coordinator.register(key: key) {
            attempts.mutate { $0 += 1 }
            throw URLError(.cannotConnectToHost)
        }
        defer { env.coordinator.unregister(registration) }
        let result = await env.coordinator.refresh(key)
        #expect(attempts.value == 1)
        guard case let .failure(error) = result else {
            Issue.record("expected the load's failure")
            return
        }
        #expect((error as? URLError)?.code == .cannotConnectToHost)
    }

    @Test func manualRefreshSucceedsAndReadsAgainAfterALoadInFlight() async {
        let env = CoordinatorHarness()
        let key = ProjectionKey.sessionList(directory: "/repo")
        let loads = Locked(0)
        let gate = LoaderGate()
        let registration = env.coordinator.register(key: key) {
            loads.mutate { $0 += 1 }
            if loads.value == 1 { await gate.wait() }
        }
        defer { env.coordinator.unregister(registration) }
        env.coordinator.visible(key, true)
        _ = await coordinatorWaitUntil { loads.value == 1 }
        let refresh = Task.detached { await env.coordinator.refresh(key) }
        gate.release()
        let result = await refresh.value
        #expect(loads.value == 2)
        if case .failure = result { Issue.record("manual refresh should succeed") }
    }

    // MARK: Occupancy and world

    @Test func graceAllowsLoadsAndStoppedBlocksThem() async {
        let env = CoordinatorHarness()
        let key = ProjectionKey.sessionList(directory: "/repo")
        let loads = Locked(0)
        let registration = env.coordinator.register(key: key) { loads.mutate { $0 += 1 } }
        defer { env.coordinator.unregister(registration) }
        env.coordinator.onOccupancy(.grace)
        env.coordinator.visible(key, true)
        let graceLoaded = await coordinatorWaitUntil { loads.value == 1 }
        #expect(graceLoaded)

        env.coordinator.onOccupancy(.stopped)
        #expect(env.state(of: key) == .stale)
        await env.coordinator.ensureFresh(key)
        let stoppedLoaded = await coordinatorWaitUntil(timeoutMs: 200) { loads.value > 1 }
        #expect(!stoppedLoaded)

        env.coordinator.onOccupancy(.active)
        let resumed = await coordinatorWaitUntil { loads.value == 2 }
        #expect(resumed)
    }

    @Test func foregroundFromGraceReadsNothingWhileFramesKeepFlowing() async {
        let env = CoordinatorHarness(snapshot: .v2(live: true))
        let key = ProjectionKey.sessionList(directory: "/repo")
        let loads = Locked(0)
        let registration = env.coordinator.register(key: key) { loads.mutate { $0 += 1 } }
        defer { env.coordinator.unregister(registration) }
        env.coordinator.visible(key, true)
        _ = await coordinatorWaitUntil { loads.value == 1 && env.state(of: key) == .fresh }
        env.connection.frameAgeMs = 5_000
        env.coordinator.onOccupancy(.grace)
        env.coordinator.onOccupancy(.active)
        env.coordinator.onWorldSignal(.foreground)
        let extra = await coordinatorWaitUntil(timeoutMs: 200) { loads.value > 1 }
        #expect(!extra)

        // A lease silent past SILENCE_RESYNC_MS gets one quiet confirm read.
        env.connection.frameAgeMs = SyncPolicy.silenceResyncMs + 1
        env.coordinator.onWorldSignal(.foreground)
        let confirmed = await coordinatorWaitUntil { loads.value == 2 }
        #expect(confirmed)
        #expect(env.state(of: key) == .fresh)
    }

    @Test func parseFailureConfirmsTheLeaseKeysAtMostOncePerWindow() async {
        let clock = FakeSyncClock(now: 100_000)
        let env = CoordinatorHarness(snapshot: .v1(directories: ["/a", "/b"], live: ["/a", "/b"]), clock: clock)
        let a = ProjectionKey.sessionList(directory: "/a")
        let b = ProjectionKey.sessionList(directory: "/b")
        let loadsA = Locked(0)
        let loadsB = Locked(0)
        let regA = env.coordinator.register(key: a) { loadsA.mutate { $0 += 1 } }
        let regB = env.coordinator.register(key: b) { loadsB.mutate { $0 += 1 } }
        defer {
            env.coordinator.unregister(regA)
            env.coordinator.unregister(regB)
        }
        env.coordinator.visible(a, true)
        env.coordinator.visible(b, true)
        _ = await coordinatorWaitUntil { env.state(of: a) == .fresh && env.state(of: b) == .fresh }
        let failure = OpencodeEvent(type: "sse.parse.failed", sessionID: nil, sourceTarget: "event:/a")
        env.coordinator.onEvent(failure)
        let confirmed = await coordinatorWaitUntil { loadsA.value == 2 }
        #expect(confirmed)
        env.coordinator.onEvent(failure)
        let extra = await coordinatorWaitUntil(timeoutMs: 200) { loadsA.value > 2 || loadsB.value > 1 }
        #expect(!extra)
    }

    /// #1263 review (Android parity): the resync goes to the lease the frame arrived on, not to
    /// the lease covering the event's directory.
    @Test func parseFailureConfirmsTheLeaseTheFrameArrivedOn() async {
        let clock = FakeSyncClock(now: 100_000)
        let env = CoordinatorHarness(snapshot: .v1(directories: ["/a", "/b"], live: ["/a", "/b"]), clock: clock)
        let a = ProjectionKey.sessionList(directory: "/a")
        let b = ProjectionKey.sessionList(directory: "/b")
        let loadsA = Locked(0)
        let loadsB = Locked(0)
        let regA = env.coordinator.register(key: a) { loadsA.mutate { $0 += 1 } }
        let regB = env.coordinator.register(key: b) { loadsB.mutate { $0 += 1 } }
        defer {
            env.coordinator.unregister(regA)
            env.coordinator.unregister(regB)
        }
        env.coordinator.visible(a, true)
        env.coordinator.visible(b, true)
        _ = await coordinatorWaitUntil { env.state(of: a) == .fresh && env.state(of: b) == .fresh }
        env.coordinator.onEvent(OpencodeEvent(type: "sse.parse.failed", sessionID: nil, directory: "/a", sourceTarget: "event:/b"))
        #expect(await coordinatorWaitUntil { loadsB.value == 2 })
        #expect(!(await coordinatorWaitUntil(timeoutMs: 200) { loadsA.value > 1 }))
    }

    /// Android parity: a parse failure with no source lease confirms every visible key.
    @Test func aParseFailureWithoutASourceLeaseConfirmsEveryVisibleKey() async {
        let clock = FakeSyncClock(now: 100_000)
        let env = CoordinatorHarness(snapshot: .v1(directories: ["/a", "/b"], live: ["/a", "/b"]), clock: clock)
        let a = ProjectionKey.sessionList(directory: "/a")
        let b = ProjectionKey.sessionList(directory: "/b")
        let loadsA = Locked(0)
        let loadsB = Locked(0)
        let regA = env.coordinator.register(key: a) { loadsA.mutate { $0 += 1 } }
        let regB = env.coordinator.register(key: b) { loadsB.mutate { $0 += 1 } }
        defer {
            env.coordinator.unregister(regA)
            env.coordinator.unregister(regB)
        }
        env.coordinator.visible(a, true)
        env.coordinator.visible(b, true)
        _ = await coordinatorWaitUntil { env.state(of: a) == .fresh && env.state(of: b) == .fresh }
        env.coordinator.onEvent(OpencodeEvent(type: "sse.parse.failed", sessionID: nil, directory: "/a"))
        #expect(await coordinatorWaitUntil { loadsA.value == 2 && loadsB.value == 2 })
    }

    /// A parse failure while a read is in flight: that read may answer from before the failure,
    /// so one more quiet read follows it (Android `confirmAfterRun`). The smoke of this round
    /// lost the confirm: the in-flight read's success overwrote the reread requirement.
    @Test func aParseFailureDuringAReadConfirmsAfterIt() async {
        let clock = FakeSyncClock(now: 100_000)
        let env = CoordinatorHarness(snapshot: .v1(directories: ["/a"], live: ["/a"]), clock: clock)
        let a = ProjectionKey.sessionList(directory: "/a")
        let loads = Locked(0)
        let gate = LoaderGate()
        let registration = env.coordinator.register(key: a) {
            loads.mutate { $0 += 1 }
            if loads.value == 2 { await gate.wait() }
        }
        defer { env.coordinator.unregister(registration) }
        env.coordinator.visible(a, true)
        _ = await coordinatorWaitUntil { env.state(of: a) == .fresh && loads.value == 1 }
        // A quiet confirm (the lease came back) is in flight when the failure arrives.
        env.coordinator.onSnapshot(.v1(directories: ["/a"], live: []))
        env.coordinator.onSnapshot(.v1(directories: ["/a"], live: ["/a"]))
        #expect(await coordinatorWaitUntil { loads.value == 2 })
        env.coordinator.onEvent(OpencodeEvent(type: "sse.parse.failed", sessionID: nil, sourceTarget: "event:/a"))
        gate.release()
        #expect(await coordinatorWaitUntil { loads.value == 3 })
        #expect(!(await coordinatorWaitUntil(timeoutMs: 200) { loads.value > 3 }))
    }

    /// A path loss while a read is in flight: that read may answer from before the loss. Its
    /// success used to stamp the key confirmed again, so no confirm read followed PathReady
    /// (Android confirms every visible key then).
    @Test func aPathLossDuringAReadConfirmsAfterPathReady() async {
        let clock = FakeSyncClock(now: 100_000)
        let env = CoordinatorHarness(snapshot: .v1(directories: ["/a"], live: ["/a"]), clock: clock)
        let a = ProjectionKey.sessionList(directory: "/a")
        let loads = Locked(0)
        let gate = LoaderGate()
        let registration = env.coordinator.register(key: a) {
            loads.mutate { $0 += 1 }
            if loads.value == 1 { await gate.wait() }
        }
        defer { env.coordinator.unregister(registration) }
        env.coordinator.visible(a, true)
        #expect(await coordinatorWaitUntil { loads.value == 1 })
        env.coordinator.onWorldSignal(.pathLost)
        gate.release()
        #expect(await coordinatorWaitUntil { env.state(of: a) == .fresh })
        // No read while the path is gone.
        #expect(loads.value == 1)
        env.coordinator.onWorldSignal(.pathReady)
        #expect(await coordinatorWaitUntil { loads.value == 2 })
    }

    /// #1263 review (Android parity): a profile switch forgets the parse-failure throttle.
    @Test func aProfileSwitchForgetsTheParseFailureThrottle() async {
        let clock = FakeSyncClock(now: 100_000)
        let env = CoordinatorHarness(snapshot: .v1(directories: ["/a"], live: ["/a"]), clock: clock)
        let a = ProjectionKey.sessionList(directory: "/a")
        let loads = Locked(0)
        let registration = env.coordinator.register(key: a) { loads.mutate { $0 += 1 } }
        defer { env.coordinator.unregister(registration) }
        env.coordinator.visible(a, true)
        _ = await coordinatorWaitUntil { env.state(of: a) == .fresh }
        let failure = OpencodeEvent(type: "sse.parse.failed", sessionID: nil, sourceTarget: "event:/a")
        env.coordinator.onEvent(failure)
        #expect(await coordinatorWaitUntil { loads.value == 2 && env.state(of: a) == .fresh })
        env.coordinator.beginProfileSwitch(generation: 1)
        env.coordinator.invalidate(a)
        _ = await coordinatorWaitUntil { env.state(of: a) == .fresh && loads.value >= 3 }
        let before = loads.value
        // Same fake instant: inside the window, but the throttle belonged to the old server.
        env.coordinator.onEvent(failure)
        #expect(await coordinatorWaitUntil { loads.value == before + 1 })
    }

    /// #1263 review (Android parity): the new server's first lease is a connect, not a reconnect.
    @Test func aProfileSwitchForgetsWhichLeasesWereEverLive() async {
        let lines = Locked<[String]>([])
        let timing = ResumeTiming { line in lines.mutate { $0.append(line) } }
        let connection = ScriptedLiveConnection(snapshot: .v1(directories: ["/a"], live: ["/a"]))
        let coordinator = DefaultSyncCoordinator(
            connection: connection, worldSignals: ScriptedWorldSignals(), eventStream: connection, timing: timing, headStartMs: 0
        )
        coordinator.onSnapshot(.v1(directories: ["/a"], live: ["/a"]))
        coordinator.beginProfileSwitch(generation: 1)
        coordinator.onSnapshot(.v1(directories: ["/a"], live: []))
        coordinator.onSnapshot(.v1(directories: ["/a"], live: ["/a"]))
        #expect(timing.openWindowKind != .reconnect)
        #expect(!lines.value.contains { $0.hasPrefix("sync[reconnect]") })
        // Without a switch the same drop and return is a reconnect.
        coordinator.onSnapshot(.v1(directories: ["/a"], live: []))
        coordinator.onSnapshot(.v1(directories: ["/a"], live: ["/a"]))
        #expect(timing.openWindowKind == .reconnect)
    }

    // MARK: Retry

    @Test func failureRetriesOnTheJitteredBackoffUntilSuccess() async {
        let clock = FakeSyncClock()
        let env = CoordinatorHarness(clock: clock, random: FixedSyncRandom(0.5))
        let key = ProjectionKey.permissions(directory: "/repo")
        let attempts = Locked(0)
        let registration = env.coordinator.register(key: key) {
            attempts.mutate { $0 += 1 }
            if attempts.value < 3 { throw URLError(.cannotConnectToHost) }
        }
        defer { env.coordinator.unregister(registration) }
        env.coordinator.visible(key, true)
        _ = await coordinatorWaitUntil { attempts.value == 1 && clock.waitersCount == 1 }
        clock.releaseNextSleep()
        _ = await coordinatorWaitUntil { attempts.value == 2 && clock.waitersCount == 1 }
        clock.releaseNextSleep()
        let fresh = await coordinatorWaitUntil { attempts.value == 3 && env.state(of: key) == .fresh }
        #expect(fresh)
        #expect(clock.releasedDelays == [500, 1_000])
    }

    @Test func retriesPauseOnPathLossAndWakeOnPathReady() async {
        let clock = FakeSyncClock()
        let env = CoordinatorHarness(clock: clock)
        let key = ProjectionKey.sessionList(directory: "/repo")
        let attempts = Locked(0)
        let registration = env.coordinator.register(key: key) {
            attempts.mutate { $0 += 1 }
            if attempts.value < 2 { throw URLError(.notConnectedToInternet) }
        }
        defer { env.coordinator.unregister(registration) }
        env.coordinator.onWorldSignal(.pathLost)
        // Path lost: no REST at all, not even the first load.
        env.coordinator.visible(key, true)
        await env.coordinator.ensureFresh(key)
        #expect(attempts.value == 0)
        env.coordinator.onWorldSignal(.pathReady)
        _ = await coordinatorWaitUntil { attempts.value == 1 && clock.waitersCount == 1 }
        // A retry timer was set; losing the path cancels it.
        env.coordinator.onWorldSignal(.pathLost)
        let paused = await coordinatorWaitUntil { clock.waitersCount == 0 || clock.cancelledCount > 0 }
        #expect(paused)
        env.coordinator.onWorldSignal(.pathReady)
        let woke = await coordinatorWaitUntil { attempts.value == 2 && env.state(of: key) == .fresh }
        #expect(woke)
    }

    @Test func leaseGoingLiveWakesAPendingRetry() async {
        let clock = FakeSyncClock()
        let env = CoordinatorHarness(snapshot: .v2(live: false), clock: clock)
        let key = ProjectionKey.sessionList(directory: "/repo")
        let attempts = Locked(0)
        let registration = env.coordinator.register(key: key) {
            attempts.mutate { $0 += 1 }
            if attempts.value < 2 { throw URLError(.timedOut) }
        }
        defer { env.coordinator.unregister(registration) }
        env.coordinator.visible(key, true)
        _ = await coordinatorWaitUntil { attempts.value == 1 && clock.waitersCount == 1 }
        env.coordinator.onSnapshot(.v2(live: true))
        let woke = await coordinatorWaitUntil { attempts.value == 2 && env.state(of: key) == .fresh }
        #expect(woke)
    }

    @Test func retriesPauseWhileNoProtocolAnswers() async {
        let clock = FakeSyncClock()
        let env = CoordinatorHarness(clock: clock)
        let key = ProjectionKey.sessionList(directory: "/repo")
        let attempts = Locked(0)
        let registration = env.coordinator.register(key: key) {
            attempts.mutate { $0 += 1 }
            throw URLError(.cannotConnectToHost)
        }
        defer { env.coordinator.unregister(registration) }
        env.coordinator.onConnectionState(.disconnected)
        env.coordinator.visible(key, true)
        _ = await coordinatorWaitUntil { attempts.value == 1 }
        let timer = await coordinatorWaitUntil(timeoutMs: 200) { clock.waitersCount > 0 }
        #expect(!timer)
    }

    @Test func terminalFailureDoesNotRetry() async {
        let clock = FakeSyncClock()
        let env = CoordinatorHarness(clock: clock)
        let key = ProjectionKey.transcript(directory: "/repo", sessionID: "ses-gone")
        let attempts = Locked(0)
        let registration = env.coordinator.register(key: key) {
            attempts.mutate { $0 += 1 }
            throw SessionError.http(statusCode: 404, message: nil)
        }
        defer { env.coordinator.unregister(registration) }
        env.coordinator.visible(key, true)
        _ = await coordinatorWaitUntil { attempts.value == 1 }
        let timer = await coordinatorWaitUntil(timeoutMs: 200) { clock.waitersCount > 0 || attempts.value > 1 }
        #expect(!timer)
    }

    // MARK: Cancellation

    @Test func cancellationIsNotAFailedAttempt() async {
        let clock = FakeSyncClock()
        let env = CoordinatorHarness(clock: clock)
        let key = ProjectionKey.sessionList(directory: "/repo")
        let attempts = Locked(0)
        let registration = env.coordinator.register(key: key) {
            attempts.mutate { $0 += 1 }
            if attempts.value == 1 { throw CancellationError() }
        }
        defer { env.coordinator.unregister(registration) }
        env.coordinator.visible(key, true)
        _ = await coordinatorWaitUntil { attempts.value == 1 }
        let timer = await coordinatorWaitUntil(timeoutMs: 200) { clock.waitersCount > 0 || attempts.value > 1 }
        #expect(!timer)
        #expect(env.state(of: key) == .stale)
        // Asked again, it loads at once: no backoff was counted.
        await env.coordinator.ensureFresh(key)
        #expect(attempts.value == 2)
        #expect(clock.releasedDelays.isEmpty)
    }

    @Test func unregisterCancelsTheLoadInFlight() async {
        let env = CoordinatorHarness()
        let key = ProjectionKey.sessionList(directory: "/repo")
        let started = Locked(false)
        let cancelled = Locked(false)
        let registration = env.coordinator.register(key: key) {
            started.mutate { $0 = true }
            do {
                try await Task.sleep(for: .seconds(30))
            } catch {
                cancelled.mutate { $0 = true }
                throw error
            }
        }
        env.coordinator.visible(key, true)
        _ = await coordinatorWaitUntil { started.value }
        env.coordinator.unregister(registration)
        let didCancel = await coordinatorWaitUntil { cancelled.value }
        #expect(didCancel)
    }

    // MARK: Scheduling

    @Test func focusedTranscriptStartsWhileNonInteractiveSlotsAreFullAndListsDoNotWaitForIt() async {
        let env = CoordinatorHarness()
        let gate = LoaderGate()
        let running = Locked(Set<String>())
        let maxRunning = Locked(0)
        func register(_ key: ProjectionKey, label: String) -> SyncRegistration {
            env.coordinator.register(key: key) {
                running.mutate { $0.insert(label) }
                maxRunning.mutate { $0 = max($0, running.value.count) }
                await gate.wait()
                running.mutate { $0.remove(label) }
            }
        }
        let lists = (0 ..< 5).map { ProjectionKey.sessionList(directory: "/p\($0)") }
        let transcript = ProjectionKey.transcript(directory: "/p0", sessionID: "ses-1")
        var registrations = lists.enumerated().map { register($0.element, label: "list\($0.offset)") }
        registrations.append(register(transcript, label: "transcript"))
        defer { registrations.forEach { env.coordinator.unregister($0) } }
        env.coordinator.markFocused(transcript)
        lists.forEach { env.coordinator.visible($0, true) }
        let listsRunning = await coordinatorWaitUntil { running.value.count == 3 }
        #expect(listsRunning)
        env.coordinator.visible(transcript, true)
        let transcriptRunning = await coordinatorWaitUntil { running.value.contains("transcript") }
        #expect(transcriptRunning)
        #expect(running.value.count == 4)
        gate.release()
        let done = await coordinatorWaitUntil { lists.allSatisfy { env.state(of: $0) == .fresh } }
        #expect(done)
        #expect(maxRunning.value <= SyncPolicy.maxConcurrentLoads)
    }

    @Test func backgroundWorkIsPreemptedByInteractiveWorkWhenSlotsAreFull() async {
        let env = CoordinatorHarness()
        let gate = LoaderGate()
        let started = Locked(Set<String>())
        func register(_ key: ProjectionKey, label: String) -> SyncRegistration {
            env.coordinator.register(key: key) {
                started.mutate { $0.insert(label) }
                await gate.wait()
            }
        }
        let focused = ProjectionKey.transcript(directory: "/p0", sessionID: "ses-1")
        let lists = (0 ..< 2).map { ProjectionKey.sessionList(directory: "/p\($0)") }
        var registrations = [register(focused, label: "focused")]
        registrations += lists.enumerated().map { register($0.element, label: "list\($0.offset)") }
        let manual = ProjectionKey.sessionList(directory: "/p9")
        let manualLoaded = Locked(false)
        registrations.append(env.coordinator.register(key: manual) { manualLoaded.mutate { $0 = true } })
        defer { registrations.forEach { env.coordinator.unregister($0) } }
        env.coordinator.markFocused(focused)
        env.coordinator.visible(focused, true)
        lists.forEach { env.coordinator.visible($0, true) }
        _ = await coordinatorWaitUntil { started.value.count == 3 }
        let backgroundStarted = Locked(false)
        let prefetch = Task.detached {
            await env.coordinator.runBackground {
                backgroundStarted.mutate { $0 = true }
                try await Task.sleep(for: .seconds(30))
            }
        }
        let running = await coordinatorWaitUntil { backgroundStarted.value }
        #expect(running)
        // All four slots are busy (P0, two P1, P3): a manual refresh (P0) preempts the P3 work.
        let refresh = Task.detached { await env.coordinator.refresh(manual) }
        let outcome = await prefetch.value
        #expect(outcome == .preempted)
        _ = await refresh.value
        #expect(manualLoaded.value)
        gate.release()
    }

    @Test func groupedKeysStartTogetherInOneSlot() async {
        let env = CoordinatorHarness()
        let gate = LoaderGate()
        let running = Locked(Set<String>())
        let spec = LoadSpec(group: "statuses")
        let statuses = (0 ..< 4).map { ProjectionKey.sessionStatuses(directory: "/p\($0)") }
        let registrations = statuses.enumerated().map { index, key in
            env.coordinator.register(key: key, spec: spec) {
                running.mutate { $0.insert("s\(index)") }
                await gate.wait()
            }
        }
        let list = ProjectionKey.sessionList(directory: "/p0")
        let listLoaded = Locked(false)
        let listRegistration = env.coordinator.register(key: list) { listLoaded.mutate { $0 = true } }
        defer {
            registrations.forEach { env.coordinator.unregister($0) }
            env.coordinator.unregister(listRegistration)
        }
        env.coordinator.markPainted(list)
        // All four queue before anything starts, then start in one pass.
        env.coordinator.onOccupancy(.stopped)
        env.coordinator.onOccupancy(.grace)
        env.coordinator.onOccupancy(.stopped)
        statuses.forEach { env.coordinator.visible($0, true) }
        env.coordinator.visible(list, true)
        env.coordinator.onOccupancy(.active)
        let together = await coordinatorWaitUntil { running.value.count == 4 }
        #expect(together)
        // Four keys took one slot: a list still has room next to them.
        let listRan = await coordinatorWaitUntil { listLoaded.value }
        #expect(listRan)
        gate.release()
    }

    // MARK: E2E regressions (#1263)

    /// Resume after a stop: the restarting stream has no targets yet. A painted key waits the
    /// head start, its lease comes up, and it is read once (that read is the confirm).
    @Test func resumeAfterStopWaitsTheHeadStartAndReadsOnce() async {
        let clock = FakeSyncClock()
        let env = CoordinatorHarness(snapshot: .v2(live: true), clock: clock, headStartMs: 250)
        let key = ProjectionKey.sessionList(directory: "/repo")
        let loads = Locked(0)
        let registration = env.coordinator.register(key: key) { loads.mutate { $0 += 1 } }
        defer { env.coordinator.unregister(registration) }
        env.coordinator.visible(key, true)
        _ = await coordinatorWaitUntil { env.state(of: key) == .fresh }
        #expect(loads.value == 1)

        env.coordinator.onOccupancy(.stopped)
        env.coordinator.onSnapshot(LiveConnectionSnapshot(connectionState: .idle))
        env.coordinator.onOccupancy(.active)
        let waiting = await coordinatorWaitUntil { clock.pendingDelays == [250] }
        #expect(waiting)
        #expect(loads.value == 1)
        env.coordinator.onSnapshot(.v2(live: false))
        env.coordinator.onSnapshot(.v2(live: true))
        let loaded = await coordinatorWaitUntil { loads.value == 2 && env.state(of: key) == .fresh }
        #expect(loaded)
        let extra = await coordinatorWaitUntil(timeoutMs: 200) { loads.value > 2 }
        #expect(!extra)
    }

    /// A cold-start window opened before any key registers stays open until the keys that
    /// register in it are fresh.
    @Test func aTimingWindowWaitsForKeysRegisteredWithinIt() async {
        let lines = Locked<[String]>([])
        let timing = ResumeTiming { line in lines.mutate { $0.append(line) } }
        let connection = ScriptedLiveConnection(snapshot: .v2(live: true))
        let coordinator = DefaultSyncCoordinator(
            connection: connection, worldSignals: ScriptedWorldSignals(), eventStream: connection, timing: timing, headStartMs: 0
        )
        timing.begin(.coldStart)
        coordinator.invalidate(nil)
        #expect(lines.value.isEmpty)
        let gate = LoaderGate()
        let key = ProjectionKey.sessionList(directory: "/repo")
        let registration = coordinator.register(key: key) { await gate.wait() }
        defer { coordinator.unregister(registration) }
        coordinator.visible(key, true)
        let running = await coordinatorWaitUntil { coordinator.state(of: key) == .syncing }
        #expect(running)
        #expect(lines.value.isEmpty)
        gate.release()
        let logged = await coordinatorWaitUntil { lines.value.count == 1 }
        #expect(logged)
        #expect(lines.value.first?.hasPrefix("sync[cold-start]:") == true)
        #expect(lines.value.first?.contains("first list") == true)
    }

    @Test func aSessionOpenWindowLogsOnceTheTranscriptIsFresh() async {
        let lines = Locked<[String]>([])
        let timing = ResumeTiming { line in lines.mutate { $0.append(line) } }
        let connection = ScriptedLiveConnection(snapshot: .v2(live: true))
        let coordinator = DefaultSyncCoordinator(
            connection: connection, worldSignals: ScriptedWorldSignals(), eventStream: connection, timing: timing, headStartMs: 0
        )
        let list = ProjectionKey.sessionList(directory: "/repo")
        let listRegistration = coordinator.register(key: list) {}
        defer { coordinator.unregister(listRegistration) }
        coordinator.visible(list, true)
        _ = await coordinatorWaitUntil { coordinator.state(of: list) == .fresh }

        let transcript = ProjectionKey.transcript(directory: "/repo", sessionID: "ses-1")
        coordinator.openTimingWindow(.sessionOpen, waitingFor: transcript)
        coordinator.invalidate(.sessionStatuses(directory: "/none"))
        #expect(lines.value.isEmpty)
        let registration = coordinator.register(key: transcript) {}
        defer { coordinator.unregister(registration) }
        coordinator.visible(transcript, true)
        let logged = await coordinatorWaitUntil { lines.value.count == 1 }
        #expect(logged)
        #expect(lines.value.first?.hasPrefix("sync[session-open]:") == true)
    }

    /// #1263: the lease check uses the leases this coordinator processed, so the confirm reads
    /// a lease going live queues are part of the window; the first connect marks "connected".
    @Test func aWindowWaitsForTheConfirmReadsOfALeaseThatWentLive() async {
        let lines = Locked<[String]>([])
        let timing = ResumeTiming { line in lines.mutate { $0.append(line) } }
        let connection = ScriptedLiveConnection(snapshot: .v2(live: false))
        let coordinator = DefaultSyncCoordinator(
            connection: connection, worldSignals: ScriptedWorldSignals(), eventStream: connection, timing: timing, headStartMs: 0
        )
        let key = ProjectionKey.sessionList(directory: "/repo")
        let loads = Locked(0)
        let confirmGate = LoaderGate()
        let registration = coordinator.register(key: key) {
            loads.mutate { $0 += 1 }
            if loads.value == 2 { await confirmGate.wait() }
        }
        defer { coordinator.unregister(registration) }
        timing.begin(.coldStart)
        coordinator.visible(key, true)
        _ = await coordinatorWaitUntil { coordinator.state(of: key) == .fresh }
        #expect(lines.value.isEmpty)
        coordinator.onSnapshot(.v2(live: true))
        _ = await coordinatorWaitUntil { loads.value == 2 }
        #expect(lines.value.isEmpty)
        confirmGate.release()
        let logged = await coordinatorWaitUntil { lines.value.count == 1 }
        #expect(logged)
        #expect(lines.value.first?.hasPrefix("sync[cold-start]:") == true)
        #expect(lines.value.first?.contains("confirm reads 1") == true)
        #expect(lines.value.first?.contains("connected +") == true)
    }

    /// #1263 E2E: a session-open window settles on its own transcript, even next to a visible
    /// key that never becomes Fresh (v2 todos answer 404) and an uncovered other lease.
    @Test func aSessionOpenWindowSettlesOnItsOwnTranscript() async {
        let lines = Locked<[String]>([])
        let timing = ResumeTiming { line in lines.mutate { $0.append(line) } }
        let connection = ScriptedLiveConnection(snapshot: .v1(directories: ["/repo", "/slow"], live: ["/repo"]))
        let coordinator = DefaultSyncCoordinator(
            connection: connection, worldSignals: ScriptedWorldSignals(), eventStream: connection, timing: timing, headStartMs: 0
        )
        let todos = ProjectionKey.todos(directory: "/repo")
        let todosRegistration = coordinator.register(key: todos) { throw SessionError.http(statusCode: 404, message: nil) }
        defer { coordinator.unregister(todosRegistration) }
        let transcript = ProjectionKey.transcript(directory: "/repo", sessionID: "ses-empty")
        coordinator.openTimingWindow(.sessionOpen, waitingFor: transcript)
        coordinator.visible(todos, true)
        let registration = coordinator.register(key: transcript) {}
        defer { coordinator.unregister(registration) }
        coordinator.visible(transcript, true)
        let logged = await coordinatorWaitUntil { lines.value.count == 1 }
        #expect(logged)
        #expect(lines.value.first?.hasPrefix("sync[session-open]:") == true)
    }

    /// #1263 E2E: a session-open window whose tail is Fresh closes when the first frame is
    /// painted, or after the bounded wait when no frame comes.
    @Test func aSessionOpenWindowWaitsBoundedlyForTheFirstPaintedFrame() async {
        let lines = Locked<[String]>([])
        let timing = ResumeTiming { line in lines.mutate { $0.append(line) } }
        let clock = FakeSyncClock()
        let connection = ScriptedLiveConnection(snapshot: .v2(live: true))
        let coordinator = DefaultSyncCoordinator(
            connection: connection, worldSignals: ScriptedWorldSignals(), eventStream: connection,
            clock: clock, timing: timing, headStartMs: 0
        )
        let painted = ProjectionKey.transcript(directory: "/repo", sessionID: "ses-painted")
        coordinator.openTimingWindow(.sessionOpen, waitingFor: painted)
        let first = coordinator.register(key: painted) {}
        defer { coordinator.unregister(first) }
        coordinator.visible(painted, true)
        _ = await coordinatorWaitUntil { coordinator.state(of: painted) == .fresh }
        #expect(lines.value.isEmpty)
        timing.markTranscriptFrame(source: .rest)
        #expect(lines.value.count == 1)
        #expect(lines.value[0].contains("transcript frame rest"))

        // No frame ever comes: the window closes after the bounded wait.
        let unpainted = ProjectionKey.transcript(directory: "/repo", sessionID: "ses-unpainted")
        coordinator.openTimingWindow(.sessionOpen, waitingFor: unpainted)
        let second = coordinator.register(key: unpainted) {}
        defer { coordinator.unregister(second) }
        coordinator.visible(unpainted, true)
        // The first window's wait is still parked (it closed on its frame, so it is a no-op);
        // the second window's is behind it.
        let waiting = await coordinatorWaitUntil {
            clock.pendingDelays == [Int(ResumeTiming.framePaintWaitMs), Int(ResumeTiming.framePaintWaitMs)]
        }
        #expect(waiting)
        #expect(lines.value.count == 1)
        // Release both (their order in the clock is not fixed): the second window closes once;
        // the first window's leftover wait logs nothing.
        clock.releaseNextSleep()
        clock.releaseNextSleep()
        #expect(await coordinatorWaitUntil { lines.value.count == 2 })
        #expect(!(await coordinatorWaitUntil(timeoutMs: 200) { lines.value.count > 2 }))
        #expect(lines.value[1].hasPrefix("sync[session-open]:"))
        #expect(!lines.value[1].contains("transcript frame"))
    }

    /// #1263 (Android parity): v2 statuses of three projects registering 20 ms apart share one
    /// start, so one `/api/session/active` answers them.
    @Test func groupedKeysRegisteringTogetherShareOneStart() async {
        let clock = FakeSyncClock(now: 0)
        let env = CoordinatorHarness(clock: clock)
        // The shared read's collect window ends once all three asked (deterministic stand-in
        // for SHARED_READ_COLLECT_MS).
        let collectGate = LoaderGate()
        let read = CoalescedRead<Int>(collectMs: 0) { _ in await collectGate.wait() }
        let requests = Locked(0)
        let started = Locked(0)
        let gate = LoaderGate()
        let spec = LoadSpec(group: "statuses")
        var registrations: [SyncRegistration] = []
        defer { registrations.forEach { env.coordinator.unregister($0) } }
        for (index, at) in [Int64(0), 20, 40].enumerated() {
            clock.now = at
            let key = ProjectionKey.sessionStatuses(directory: "/p\(index)")
            registrations.append(env.coordinator.register(key: key, spec: spec) {
                started.mutate { $0 += 1 }
                await gate.wait()
                _ = try await read.read {
                    requests.mutate { $0 += 1 }
                    return 1
                }
            })
            env.coordinator.visible(key, true)
        }
        #expect(started.value == 0)
        _ = await coordinatorWaitUntil { clock.waitersCount >= 1 }
        clock.now = 50
        while clock.waitersCount > 0 { clock.releaseNextSleep() }
        let together = await coordinatorWaitUntil { started.value == 3 }
        #expect(together)
        gate.release()
        _ = await coordinatorWaitUntil { read.callCount == 3 }
        collectGate.release()
        let fresh = await coordinatorWaitUntil {
            (0 ..< 3).allSatisfy { env.state(of: .sessionStatuses(directory: "/p\($0)")) == .fresh }
        }
        #expect(fresh)
        #expect(requests.value == 1)
    }

    /// #1263 smoke: a session open while another window cannot settle (a reconnect waiting on
    /// a lease in auth backoff) starts its own window, logs the open one, and closes on its own
    /// tail-Fresh and first paint whatever the leases do.
    @Test func aSessionOpenNeverMergesIntoAnOpenWindow() async {
        let lines = Locked<[String]>([])
        let timing = ResumeTiming { line in lines.mutate { $0.append(line) } }
        let connection = ScriptedLiveConnection(snapshot: .v1(directories: ["/repo"], live: []))
        let coordinator = DefaultSyncCoordinator(
            connection: connection, worldSignals: ScriptedWorldSignals(), eventStream: connection, timing: timing, headStartMs: 0
        )
        timing.begin(.reconnect)
        let transcript = ProjectionKey.transcript(directory: "/repo", sessionID: "ses-1")
        coordinator.openTimingWindow(.sessionOpen, waitingFor: transcript)
        #expect(lines.value.count == 1)
        #expect(lines.value.first?.hasPrefix("sync[reconnect]:") == true)
        #expect(timing.openWindowKind == .sessionOpen)
        let registration = coordinator.register(key: transcript) {}
        defer { coordinator.unregister(registration) }
        coordinator.visible(transcript, true)
        _ = await coordinatorWaitUntil { coordinator.state(of: transcript) == .fresh }
        timing.markTranscriptFrame(source: .rest)
        #expect(await coordinatorWaitUntil { lines.value.count == 2 })
        #expect(lines.value[1].hasPrefix("sync[session-open]:"))
        // A second open while the first is still open: a new window too.
        let other = ProjectionKey.transcript(directory: "/repo", sessionID: "ses-2")
        timing.begin(.reconnect)
        coordinator.openTimingWindow(.sessionOpen, waitingFor: other)
        coordinator.openTimingWindow(.sessionOpen, waitingFor: transcript)
        #expect(lines.value.count == 4)
        #expect(lines.value[3].hasPrefix("sync[session-open]:"))
    }

    /// #1263 smoke: cold start, before the starting stream published any target: a painted key
    /// still waits the head start, so the read that starts once its lease is live is the one read.
    @Test func coldStartPaintedKeysWaitTheHeadStartBeforeAnyTargetIsPublished() async {
        let clock = FakeSyncClock()
        let env = CoordinatorHarness(snapshot: LiveConnectionSnapshot(connectionState: .idle), clock: clock, headStartMs: 250)
        let key = ProjectionKey.sessionList(directory: "/repo")
        let loads = Locked(0)
        let registration = env.coordinator.register(key: key) { loads.mutate { $0 += 1 } }
        defer { env.coordinator.unregister(registration) }
        env.coordinator.markPainted(key)
        env.coordinator.visible(key, true)
        let waiting = await coordinatorWaitUntil { clock.pendingDelays == [250] }
        #expect(waiting)
        #expect(loads.value == 0)
        env.coordinator.onSnapshot(.v1(directories: ["/repo"], live: []))
        env.coordinator.onSnapshot(.v1(directories: ["/repo"], live: ["/repo"]))
        let loaded = await coordinatorWaitUntil { loads.value == 1 && env.state(of: key) == .fresh }
        #expect(loaded)
        #expect(!(await coordinatorWaitUntil(timeoutMs: 200) { loads.value > 1 }))
    }

    @Test func beginProfileSwitchDiscardsInFlightLoaderFromOldGeneration() async {
        let env = CoordinatorHarness()
        let key = ProjectionKey.sessionList(directory: "/repo")
        let started = Locked(false)
        let gate = LoaderGate()
        let registration = env.coordinator.register(key: key) { @Sendable in
            started.mutate { $0 = true }
            await gate.wait()
        }
        defer { env.coordinator.unregister(registration) }
        let load = Task.detached { await env.coordinator.ensureFresh(key) }
        _ = await coordinatorWaitUntil { started.value }
        env.coordinator.beginProfileSwitch(generation: 7)
        gate.release()
        _ = await load.value
        #expect(env.state(of: key) == .stale)
        #expect(env.coordinator.profileGeneration == 7)
    }
}

// MARK: - Harness

private final class CoordinatorHarness: @unchecked Sendable {
    let connection: ScriptedLiveConnection
    let world: ScriptedWorldSignals
    let coordinator: DefaultSyncCoordinator

    init(
        snapshot: LiveConnectionSnapshot = .v2(live: true),
        clock: any SyncClock = SystemSyncClock(),
        random: any SyncRandom = FixedSyncRandom(0.5),
        headStartMs: Int = 0
    ) {
        connection = ScriptedLiveConnection(snapshot: snapshot)
        world = ScriptedWorldSignals()
        coordinator = DefaultSyncCoordinator(
            connection: connection,
            worldSignals: world,
            eventStream: connection,
            clock: clock,
            random: random,
            timing: ResumeTiming(log: { _ in }),
            headStartMs: headStartMs
        )
    }

    func state(of key: ProjectionKey) -> ProjectionState? {
        coordinator.state(of: key)
    }
}

extension LiveConnectionSnapshot {
    static func v2(live: Bool) -> LiveConnectionSnapshot {
        LiveConnectionSnapshot(
            connectionState: live ? .connected : .connecting,
            requiredTargets: ["api/event"],
            liveTargets: live ? ["api/event"] : []
        )
    }

    static func v1(directories: [String], live: [String], globalLive: Bool = true) -> LiveConnectionSnapshot {
        let required = ["global/event"] + directories.map { "event:\($0)" }
        let liveTargets = (globalLive ? ["global/event"] : []) + live.map { "event:\($0)" }
        return LiveConnectionSnapshot(
            connectionState: liveTargets.count == required.count ? .connected : .connecting,
            requiredTargets: required,
            liveTargets: liveTargets
        )
    }
}

/// A connection whose snapshot the test sets; it never emits on its own.
final class ScriptedLiveConnection: LiveConnection, @unchecked Sendable {
    private let lock = NSLock()
    private var _snapshot: LiveConnectionSnapshot
    private var _frameAgeMs: Int64?

    init(snapshot: LiveConnectionSnapshot) {
        _snapshot = snapshot
    }

    var frameAgeMs: Int64? {
        get { lock.withLock { _frameAgeMs } }
        set { lock.withLock { _frameAgeMs = newValue } }
    }

    var snapshot: LiveConnectionSnapshot { lock.withLock { _snapshot } }
    var connectionState: EventStreamConnectionState { snapshot.connectionState }
    func snapshotUpdates() -> AsyncStream<LiveConnectionSnapshot> { AsyncStream { _ in } }
    func connectionStateUpdates() -> AsyncStream<EventStreamConnectionState> { AsyncStream { _ in } }
    func events() -> AsyncStream<OpencodeEvent> { AsyncStream { _ in } }
    func start() {}
    func stop() async {}
    func lastFrameAgeMs(targetKey _: String) -> Int64? { frameAgeMs }
}

/// World signals that never emit: tests call the coordinator's handlers in the order they choose.
final class ScriptedWorldSignals: WorldSignals, @unchecked Sendable {
    var occupancy: StreamOccupancy { .active }
    func occupancyUpdates() -> AsyncStream<StreamOccupancy> { AsyncStream { _ in } }
    func signals() -> AsyncStream<WorldSignal> { AsyncStream { _ in } }
}

struct FixedSyncRandom: SyncRandom {
    let value: Double
    init(_ value: Double) { self.value = value }
    func unit() -> Double { value }
}

private final class StateCollector: @unchecked Sendable {
    private let lock = NSLock()
    private var _values: [ProjectionState] = []

    var values: [ProjectionState] { lock.withLock { _values } }
    var latest: ProjectionState? { values.last }

    func collect(_ stream: AsyncStream<ProjectionState>) async {
        for await value in stream {
            lock.withLock { _values.append(value) }
        }
    }
}

/// Sleeps park until the test releases them; a cancelled sleeper leaves at once.
final class FakeSyncClock: SyncClock, @unchecked Sendable {
    private let lock = NSLock()
    private var _now: Int64
    private var waiters: [(id: UUID, delay: Int, continuation: CheckedContinuation<Void, Never>)] = []
    private var _releasedDelays: [Int] = []
    private var _cancelledCount = 0

    init(now: Int64 = 1_000) {
        _now = now
    }

    var now: Int64 {
        get { lock.withLock { _now } }
        set { lock.withLock { _now = newValue } }
    }

    var waitersCount: Int { lock.withLock { waiters.count } }
    var pendingDelays: [Int] { lock.withLock { waiters.map(\.delay) } }
    var releasedDelays: [Int] { lock.withLock { _releasedDelays } }
    var cancelledCount: Int { lock.withLock { _cancelledCount } }

    func nowMs() -> Int64 { now }

    func sleep(milliseconds: Int) async {
        let id = UUID()
        await withTaskCancellationHandler {
            await withCheckedContinuation { (continuation: CheckedContinuation<Void, Never>) in
                lock.lock()
                if Task.isCancelled {
                    lock.unlock()
                    continuation.resume()
                    return
                }
                waiters.append((id, milliseconds, continuation))
                lock.unlock()
            }
        } onCancel: {
            lock.lock()
            let index = waiters.firstIndex { $0.id == id }
            let waiter = index.map { waiters.remove(at: $0) }
            if waiter != nil { _cancelledCount += 1 }
            lock.unlock()
            waiter?.continuation.resume()
        }
    }

    func releaseNextSleep() {
        lock.lock()
        guard !waiters.isEmpty else {
            lock.unlock()
            return
        }
        let next = waiters.removeFirst()
        _releasedDelays.append(next.delay)
        lock.unlock()
        next.continuation.resume()
    }
}

func coordinatorWaitUntil(
    timeoutMs: Int = TestWait.backstopMs,
    _ predicate: @escaping @Sendable () -> Bool
) async -> Bool {
    await Task.detached {
        let deadline = Date().addingTimeInterval(TimeInterval(timeoutMs) / 1_000)
        while Date() < deadline {
            if predicate() { return true }
            try? await Task.sleep(for: .milliseconds(10))
        }
        return predicate()
    }.value
}

final class LoaderGate: @unchecked Sendable {
    private let lock = NSLock()
    private var continuations: [CheckedContinuation<Void, Never>] = []
    private var released = false

    func wait() async {
        await withCheckedContinuation { (continuation: CheckedContinuation<Void, Never>) in
            lock.lock()
            if released {
                lock.unlock()
                continuation.resume()
            } else {
                continuations.append(continuation)
                lock.unlock()
            }
        }
    }

    func release() {
        lock.lock()
        released = true
        let pending = continuations
        continuations.removeAll()
        lock.unlock()
        pending.forEach { $0.resume() }
    }
}
