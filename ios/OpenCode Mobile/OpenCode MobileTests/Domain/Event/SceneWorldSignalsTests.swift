import Foundation
import Testing
@testable import OpenCode_Mobile

@Suite
struct SceneWorldSignalsTests {
    @Test func briefBackgroundDoesNotStopStreamWhenForegroundCancelsGrace() async {
        let stream = FakeForegroundEventStream()
        let signals = sceneWorldSignals(stream: stream, stopGrace: .seconds(30))
        let collected = SignalCollector()
        let job = Task {
            for await signal in signals.signals() {
                collected.append(signal)
            }
        }

        signals.onForeground()
        let foregrounded = await waitUntil {
            stream.connectionState == .connected && collected.snapshot() == [.foreground]
        }
        #expect(foregrounded)

        signals.onBackground()
        let backed = await waitUntil { collected.snapshot() == [.foreground, .background] }
        #expect(backed)
        #expect(stream.connectionState == .connected)

        signals.onForeground()
        let resumed = await waitUntil {
            stream.connectionState == .connected
                && collected.snapshot() == [.foreground, .background, .foreground]
        }
        #expect(resumed)
        job.cancel()
    }

    @Test func sustainedBackgroundStopsStreamAfterGrace() async {
        let stream = FakeForegroundEventStream()
        let signals = sceneWorldSignals(stream: stream, stopGrace: .milliseconds(150))
        let collected = SignalCollector()
        let job = Task {
            for await signal in signals.signals() {
                collected.append(signal)
            }
        }

        signals.onForeground()
        signals.onBackground()
        let backed = await waitUntil { collected.snapshot() == [.foreground, .background] }
        #expect(backed)
        #expect(stream.connectionState == .connected)

        let stopped = await waitUntil {
            stream.connectionState == .idle
                && collected.snapshot() == [.foreground, .background, .backgroundStop]
        }
        #expect(stopped)
        job.cancel()
    }

    @Test func profileHandlerEmitsOnlyWithoutStopOrStart() async {
        let stream = RecordingForegroundEventStream()
        let signals = SceneWorldSignals(
            stream: stream,
            deviceNetworkPath: ReadyDeviceNetworkPath(),
            hasActiveConnection: { true },
            stopGrace: .milliseconds(50)
        )
        signals.onForeground()
        let started = await waitUntil { stream.connectionState == .connected }
        #expect(started)

        signals.onProfileSwitched()
        let switched = await waitUntil { stream.ops == ["wake", "start"] }
        #expect(switched)
        #expect(stream.connectionState == .connected)

        let before = stream.ops
        signals.onProfileCleared()
        let settled = await waitUntil { stream.ops == before && stream.connectionState == .connected }
        #expect(settled)
    }

    @Test func occupancyTracksForegroundGraceAndStop() async {
        let stream = FakeForegroundEventStream()
        let signals = sceneWorldSignals(stream: stream, stopGrace: .milliseconds(150))
        #expect(signals.occupancy == .active)

        signals.onBackground()
        #expect(signals.occupancy == .grace)

        // Stopped is set before the stream stop runs: wait for the stop itself too, or the
        // foreground below can land in between.
        let stopped = await waitUntil { signals.occupancy == .stopped && stream.connectionState == .idle }
        #expect(stopped)

        signals.onForeground()
        #expect(signals.occupancy == .active)
        #expect(stream.connectionState == .connected)
    }

    /// A foreground that lands while the grace stop is stopping the stream must not leave the
    /// app on screen with its stream down (the stop finishing after the foreground's start).
    @Test func foregroundDuringTheGraceStopKeepsTheStreamRunning() async {
        let stream = GatedStopEventStream()
        let signals = SceneWorldSignals(
            stream: stream,
            deviceNetworkPath: ReadyDeviceNetworkPath(),
            hasActiveConnection: { true },
            stopGrace: .zero
        )
        signals.onForeground()
        #expect(await waitUntil { stream.connectionState == .connected })
        signals.onBackground()
        #expect(await waitUntil { stream.isStopping })
        #expect(signals.occupancy == .stopped)

        signals.onForeground()
        #expect(signals.occupancy == .active)
        stream.releaseStop()

        #expect(await waitUntil { stream.stopCount == 1 && stream.connectionState == .connected })
        #expect(signals.occupancy == .active)
    }

    /// #1263: Control Center, the notification shade or a system alert make the scene inactive
    /// while the app stays on screen. That must not start the stop countdown.
    @Test func inactiveDoesNotStartTheStopGrace() async {
        let stream = FakeForegroundEventStream()
        let signals = sceneWorldSignals(stream: stream, stopGrace: .milliseconds(50))
        signals.onForeground()
        signals.onInactive()
        try? await Task.sleep(for: .milliseconds(200))
        #expect(signals.occupancy == .active)
        #expect(stream.connectionState == .connected)
    }

    @Test func stopGraceIsTwentySeconds() {
        #expect(SceneWorldSignals.stopGraceMs == 20_000)
    }

    @Test func backgroundHoldsAnAssertionUntilTheGraceEnds() async {
        let stream = FakeForegroundEventStream()
        let execution = RecordingBackgroundExecution()
        let signals = SceneWorldSignals(
            stream: stream,
            deviceNetworkPath: ReadyDeviceNetworkPath(),
            hasActiveConnection: { true },
            stopGrace: .milliseconds(100),
            backgroundExecution: execution
        )
        signals.onForeground()
        signals.onBackground()
        let began = await waitUntil { execution.began == 1 }
        #expect(began)
        let stopped = await waitUntil { signals.occupancy == .stopped && stream.connectionState == .idle }
        #expect(stopped)
        let ended = await waitUntil { execution.ended == [1] }
        #expect(ended)
    }

    @Test func expiredBackgroundTimeStopsTheStreamAtOnce() async {
        let stream = FakeForegroundEventStream()
        let execution = RecordingBackgroundExecution()
        let signals = SceneWorldSignals(
            stream: stream,
            deviceNetworkPath: ReadyDeviceNetworkPath(),
            hasActiveConnection: { true },
            stopGrace: .seconds(60),
            backgroundExecution: execution
        )
        signals.onForeground()
        signals.onBackground()
        let began = await waitUntil { execution.began == 1 }
        #expect(began)
        execution.expire()
        let stopped = await waitUntil { signals.occupancy == .stopped && stream.connectionState == .idle }
        #expect(stopped)
        let ended = await waitUntil { execution.ended == [1] }
        #expect(ended)
    }

    @Test func foregroundWithinGraceEndsTheAssertionAndKeepsTheStream() async {
        let stream = FakeForegroundEventStream()
        let execution = RecordingBackgroundExecution()
        let signals = SceneWorldSignals(
            stream: stream,
            deviceNetworkPath: ReadyDeviceNetworkPath(),
            hasActiveConnection: { true },
            stopGrace: .seconds(60),
            backgroundExecution: execution
        )
        signals.onForeground()
        signals.onBackground()
        let began = await waitUntil { execution.began == 1 }
        #expect(began)
        signals.onForeground()
        let ended = await waitUntil { execution.ended == [1] }
        #expect(ended)
        #expect(signals.occupancy == .active)
        #expect(stream.connectionState == .connected)
    }

    /// Launch delivers Foreground twice (entering Home, then the scene going active): one
    /// cold-start window, not a second empty one.
    @Test func aRepeatedForegroundOpensNoSecondTimingWindow() {
        let lines = Locked<[String]>([])
        let timing = ResumeTiming { line in lines.mutate { $0.append(line) } }
        let signals = SceneWorldSignals(
            stream: FakeForegroundEventStream(),
            deviceNetworkPath: ReadyDeviceNetworkPath(),
            hasActiveConnection: { true },
            timing: timing
        )
        signals.onForeground()
        signals.onForeground()
        #expect(timing.openWindowKind == .coldStart)
        #expect(lines.value.isEmpty)
        signals.onBackground()
        signals.onForeground()
        #expect(timing.openWindowKind == .resumeGrace)
        #expect(lines.value.count == 1)
    }

    @Test func timingWindowFollowsWhereTheAppResumedFrom() {
        #expect(SceneWorldSignals.timingWindow(resumingFrom: .active, firstForeground: true) == .coldStart)
        #expect(SceneWorldSignals.timingWindow(resumingFrom: .grace, firstForeground: false) == .resumeGrace)
        #expect(SceneWorldSignals.timingWindow(resumingFrom: .stopped, firstForeground: false) == .resumeStopped)
    }

    @Test func foregroundAndPathReadyWakeTheStream() async {
        let stream = RecordingForegroundEventStream()
        let signals = SceneWorldSignals(
            stream: stream,
            deviceNetworkPath: ReadyDeviceNetworkPath(),
            hasActiveConnection: { true },
            stopGrace: .milliseconds(50)
        )
        signals.onForeground()
        signals.onPathReady()
        let woke = await waitUntil { stream.ops.filter { $0 == "wake" }.count == 2 }
        #expect(woke)
    }

    private func sceneWorldSignals(
        stream: FakeForegroundEventStream,
        stopGrace: Duration
    ) -> SceneWorldSignals {
        SceneWorldSignals(
            stream: stream,
            deviceNetworkPath: ReadyDeviceNetworkPath(),
            hasActiveConnection: { true },
            stopGrace: stopGrace
        )
    }

    /// Waits for state the signals' tasks reach; the timeout is only a backstop for a broken test.
    private func waitUntil(
        timeoutMs: Int = TestWait.backstopMs,
        predicate: () -> Bool
    ) async -> Bool {
        let deadline = Date().addingTimeInterval(TimeInterval(timeoutMs) / 1_000)
        while Date() < deadline {
            if predicate() { return true }
            try? await Task.sleep(for: .milliseconds(10))
        }
        return predicate()
    }
}

/// A stream whose `stop()` waits until the test releases it, to hold the grace stop mid-way.
private final class GatedStopEventStream: LiveConnection, @unchecked Sendable {
    private let fake = FakeForegroundEventStream(connected: false)
    private let lock = NSLock()
    private var pendingStop: CheckedContinuation<Void, Never>?
    private var _isStopping = false
    private var _stopCount = 0

    var isStopping: Bool { lock.withLock { _isStopping } }
    var stopCount: Int { lock.withLock { _stopCount } }
    var connectionState: EventStreamConnectionState { fake.connectionState }
    var snapshot: LiveConnectionSnapshot { fake.snapshot }

    func connectionStateUpdates() -> AsyncStream<EventStreamConnectionState> { fake.connectionStateUpdates() }
    func snapshotUpdates() -> AsyncStream<LiveConnectionSnapshot> { fake.snapshotUpdates() }
    func events() -> AsyncStream<OpencodeEvent> { fake.events() }
    func start() { fake.start() }
    func onReconnectWake() { fake.onReconnectWake() }

    func stop() async {
        await withCheckedContinuation { continuation in
            lock.withLock {
                _isStopping = true
                pendingStop = continuation
            }
        }
        await fake.stop()
        lock.withLock {
            _isStopping = false
            _stopCount += 1
        }
    }

    func releaseStop() {
        let continuation = lock.withLock { () -> CheckedContinuation<Void, Never>? in
            defer { pendingStop = nil }
            return pendingStop
        }
        continuation?.resume()
    }
}

private final class SignalCollector: @unchecked Sendable {
    private let lock = NSLock()
    private var values: [WorldSignal] = []

    func append(_ signal: WorldSignal) {
        lock.lock()
        values.append(signal)
        lock.unlock()
    }

    func snapshot() -> [WorldSignal] {
        lock.lock()
        defer { lock.unlock() }
        return values
    }
}

@Suite
struct SilentWorldSignalsTests {
    @Test func signalsDoNotFinishImmediately() async {
        var finished = false
        let job = Task {
            for await _ in SilentWorldSignals.shared.signals() {}
            finished = true
        }
        try? await Task.sleep(for: .milliseconds(50))
        #expect(!finished)
        job.cancel()
    }

    @Test func occupancyUpdatesStayOpenAfterInitialActive() async {
        var finished = false
        var sawActive = false
        let job = Task {
            for await occupancy in SilentWorldSignals.shared.occupancyUpdates() {
                if occupancy == .active { sawActive = true }
            }
            finished = true
        }
        try? await Task.sleep(for: .milliseconds(50))
        #expect(sawActive)
        #expect(!finished)
        job.cancel()
    }
}

/// Hands out assertion ids 1, 2, … and records which were ended; `expire()` runs the system's
/// expiration handler of the latest one.
final class RecordingBackgroundExecution: BackgroundExecution, @unchecked Sendable {
    private let lock = NSLock()
    private var _began = 0
    private var _ended: [Int] = []
    private var onExpire: (@Sendable () -> Void)?

    var began: Int { lock.withLock { _began } }
    var ended: [Int] { lock.withLock { _ended } }

    func begin(name _: String, onExpire: @escaping @Sendable () -> Void) async -> Int? {
        lock.withLock {
            _began += 1
            self.onExpire = onExpire
            return _began
        }
    }

    func end(_ id: Int) async {
        lock.withLock { _ended.append(id) }
    }

    func expire() {
        let handler = lock.withLock { onExpire }
        handler?()
    }
}
