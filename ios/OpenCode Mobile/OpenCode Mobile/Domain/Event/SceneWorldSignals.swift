import Foundation

/// Scene-level world adapter: lifecycle, path, and profile edges.
/// Starts and stops `ForegroundEventStream`. Does not call feature REST.
nonisolated final class SceneWorldSignals: WorldSignals, @unchecked Sendable {
    /// `STOP_GRACE_MS`: the stream stays up this long after the app leaves the screen, held by a
    /// background task assertion. Same on Android.
    nonisolated static let stopGraceMs = 20_000

    private let stream: any ForegroundEventStream
    private let deviceNetworkPath: any DeviceNetworkPath
    private let hasActiveConnection: @Sendable () -> Bool
    private let activeConnectionManager: ActiveConnectionManager?
    private let stopGrace: Duration
    private let backgroundExecution: any BackgroundExecution
    private let timing: ResumeTiming
    private let lock = NSLock()
    private var continuations: [UUID: AsyncStream<WorldSignal>.Continuation] = [:]
    private var buffer: [WorldSignal] = []
    private let bufferLimit = 32
    private var stopTask: Task<Void, Never>?
    /// The background whose grace may still stop the stream; a foreground or a later background
    /// replaces it, so a grace that already slept cannot stop a stream the app is using again.
    private var graceToken: UUID?
    private var registered = false
    private var _occupancy: StreamOccupancy = .active
    private var occupancyContinuations: [UUID: AsyncStream<StreamOccupancy>.Continuation] = [:]

    init(
        stream: any ForegroundEventStream,
        deviceNetworkPath: any DeviceNetworkPath,
        hasActiveConnection: @escaping @Sendable () -> Bool,
        activeConnectionManager: ActiveConnectionManager? = nil,
        stopGrace: Duration = .milliseconds(stopGraceMs),
        backgroundExecution: any BackgroundExecution = NoBackgroundExecution(),
        timing: ResumeTiming = .shared
    ) {
        self.timing = timing
        self.stream = stream
        self.deviceNetworkPath = deviceNetworkPath
        self.hasActiveConnection = hasActiveConnection
        self.activeConnectionManager = activeConnectionManager
        self.stopGrace = stopGrace
        self.backgroundExecution = backgroundExecution
    }

    func register() {
        lock.lock()
        if registered {
            lock.unlock()
            return
        }
        registered = true
        lock.unlock()
        startCollectors()
    }

    func startCollectors() {
        let path = deviceNetworkPath
        Task { [weak self] in
            var isFirst = true
            for await status in path.updates() {
                guard let self else { return }
                if isFirst {
                    isFirst = false
                    continue
                }
                switch status {
                case .ready:
                    self.wakeReconnect()
                    self.emit(.pathReady)
                case .unavailable:
                    self.emit(.pathLost)
                }
            }
        }
    }

    func onForeground() {
        lock.lock()
        let previous = _occupancy
        stopTask?.cancel()
        stopTask = nil
        graceToken = nil
        _occupancy = .active
        let occupancySubscribers = Array(occupancyContinuations.values)
        lock.unlock()
        for continuation in occupancySubscribers {
            continuation.yield(.active)
        }
        wakeReconnect()
        // Launch delivers Foreground twice (entering Home, then the scene going active): a
        // Foreground while already active opens no second window.
        let first = !hasForegrounded()
        if first || previous != .active {
            timing.begin(Self.timingWindow(resumingFrom: previous, firstForeground: first))
        }
        emit(.foreground)
        startIfConnected(reason: "foreground")
    }

    /// Control Center, the notification shade or a system alert: the app is still on screen,
    /// so the stream and occupancy stay as they are. Only `background` starts the stop grace.
    func onInactive() {}

    private var foregrounded = false

    private func hasForegrounded() -> Bool {
        lock.withLock {
            defer { foregrounded = true }
            return foregrounded
        }
    }

    static func timingWindow(resumingFrom occupancy: StreamOccupancy, firstForeground: Bool) -> ResumeTiming.Window {
        if firstForeground { return .coldStart }
        switch occupancy {
        case .active, .grace: return .resumeGrace
        case .stopped: return .resumeStopped
        }
    }

    private func startIfConnected(reason: String) {
        if occupancy == .stopped { return }
        if hasActiveConnection() {
            stream.start()
        } else {
            DiagnosticLog.info(.sse, "\(reason) SSE start skipped; no active connection")
        }
    }

    /// Starts the stop grace: the stream stays up (REST allowed) for ``stopGraceMs`` under a
    /// background task assertion. When the system takes the time back first, the stream stops
    /// cleanly at once.
    func onBackground() {
        lock.lock()
        stopTask?.cancel()
        _occupancy = .grace
        let token = UUID()
        graceToken = token
        let occupancySubscribers = Array(occupancyContinuations.values)
        let grace = stopGrace
        let execution = backgroundExecution
        stopTask = Task { [weak self] in
            let assertion = BackgroundAssertion(execution: execution)
            assertion.set(await execution.begin(name: "opencode-sse-grace") { [weak self] in
                Task {
                    await self?.stopForExpiredGrace()
                    await assertion.end()
                }
            })
            try? await Task.sleep(for: grace)
            if !Task.isCancelled, let self, self.endGrace(token: token) {
                self.emit(.backgroundStop)
                await self.stream.stop()
                self.restartIfForegroundedDuringStop()
            }
            await assertion.end()
        }
        lock.unlock()
        for continuation in occupancySubscribers {
            continuation.yield(.grace)
        }
        emit(.background)
    }

    /// The background time ran out before the grace did.
    private func stopForExpiredGrace() async {
        guard occupancy == .grace else { return }
        DiagnosticLog.info(.sse, "background time expired; stopping stream")
        await onBackgroundStop()
    }

    func onBackgroundStop() async {
        lock.lock()
        stopTask?.cancel()
        stopTask = nil
        graceToken = nil
        lock.unlock()
        setOccupancy(.stopped)
        emit(.backgroundStop)
        await stream.stop()
    }

    /// The grace of the background that took `token` ran out: Stopped, unless a foreground (or
    /// a newer background) came first. Checked and set under one lock, so a foreground cannot
    /// land between the check and the write and be overwritten.
    private func endGrace(token: UUID) -> Bool {
        lock.lock()
        guard graceToken == token, _occupancy == .grace else {
            lock.unlock()
            return false
        }
        graceToken = nil
        _occupancy = .stopped
        let subscribers = Array(occupancyContinuations.values)
        lock.unlock()
        for continuation in subscribers {
            continuation.yield(.stopped)
        }
        return true
    }

    /// A foreground that arrived while the grace stop was stopping the stream started a stream
    /// the stop then took down: start it again.
    private func restartIfForegroundedDuringStop() {
        guard occupancy == .active else { return }
        startIfConnected(reason: "foreground during grace stop")
    }

    func onPathReady() {
        wakeReconnect()
        emit(.pathReady)
    }

    func onPathLost() {
        emit(.pathLost)
    }

    func onProfileSwitched() {
        emitProfileSwitched()
    }

    func onProfileCleared() {
        emitProfileSwitched()
    }

    func emitProfileSwitched() {
        emit(.profileSwitched)
    }

    var occupancy: StreamOccupancy {
        lock.lock()
        defer { lock.unlock() }
        return _occupancy
    }

    func occupancyUpdates() -> AsyncStream<StreamOccupancy> {
        let id = UUID()
        return AsyncStream { continuation in
            lock.lock()
            occupancyContinuations[id] = continuation
            let current = _occupancy
            lock.unlock()
            continuation.yield(current)
            continuation.onTermination = { [weak self] _ in
                guard let self else { return }
                self.lock.lock()
                self.occupancyContinuations.removeValue(forKey: id)
                self.lock.unlock()
            }
        }
    }

    private func wakeReconnect() {
        activeConnectionManager?.resetProbeFailure()
        stream.onReconnectWake()
    }

    private func setOccupancy(_ occupancy: StreamOccupancy) {
        lock.lock()
        _occupancy = occupancy
        let subscribers = Array(occupancyContinuations.values)
        lock.unlock()
        for continuation in subscribers {
            continuation.yield(occupancy)
        }
    }

    func signals() -> AsyncStream<WorldSignal> {
        let id = UUID()
        return AsyncStream { continuation in
            lock.lock()
            continuations[id] = continuation
            let pending = buffer
            buffer.removeAll()
            lock.unlock()
            for signal in pending {
                continuation.yield(signal)
            }
            continuation.onTermination = { [weak self] _ in
                guard let self else { return }
                self.lock.lock()
                self.continuations.removeValue(forKey: id)
                self.lock.unlock()
            }
        }
    }

    private func emit(_ signal: WorldSignal) {
        DiagnosticLog.info(.sse, "world signal=\(signal.rawValue)")
        lock.lock()
        let subscribers = Array(continuations.values)
        if subscribers.isEmpty {
            buffer.append(signal)
            if buffer.count > bufferLimit {
                buffer.removeFirst()
            }
        }
        lock.unlock()
        for continuation in subscribers {
            continuation.yield(signal)
        }
    }
}
