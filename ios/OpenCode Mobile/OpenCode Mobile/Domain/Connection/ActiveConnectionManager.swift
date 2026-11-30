import Foundation

final class ActiveConnectionManager: @unchecked Sendable {
    private let lock = NSLock()
    private let probeLock = NSLock()
    private let connectionProbing: (any ConnectionProbing)?
    private let profileStore: (any ConnectionProfileStore)?
    private var _connection: ServerConnection?
    private var _profile: ConnectionProfile?
    /// Health `version` from the last probe of the active connection (#721).
    private var _serverVersion: String?
    /// v2 session archive support from the server's API contract; false until a probe reads it.
    private var _v2Features = V2ServerFeatures()
    /// Server version `_v2Features` was read for, so a re-probe of the same release skips the fetch.
    private var _v2FeaturesVersion: String?
    private var inFlightProbe: InFlightProbe?
    private var probeGeneration = 0
    private var probeFailed = false
    private var addressResolution: Task<Void, Never>?
    private var addressResolutionGeneration = 0
    /// Moves whenever the bound server changes identity. A load compares it at commit, so a
    /// response from the previous server is dropped even when no profile switch has begun.
    private var _connectionEpoch: UInt64 = 0
    /// Fired when a saved-address check ends (or has nothing to check): the resolution
    /// generation, and whether a different host was bound.
    var onAddressResolved: ((Int, Bool) -> Void)?

    init(
        connectionProbing: (any ConnectionProbing)? = nil,
        profileStore: (any ConnectionProfileStore)? = nil
    ) {
        self.connectionProbing = connectionProbing
        self.profileStore = profileStore
    }

    var connection: ServerConnection? {
        if let pinned = RequestConnectionPin.current { return pinned }
        lock.lock()
        defer { lock.unlock() }
        return _connection
    }

    var serverProtocol: ServerProtocol? {
        connection?.serverProtocol
    }

    /// Identifies the bound server for commit checks; see `_connectionEpoch`.
    var connectionEpoch: UInt64 {
        lock.lock()
        defer { lock.unlock() }
        return _connectionEpoch
    }

    /// Server version reported by health when this connection was last probed.
    var serverVersion: String? {
        lock.lock()
        defer { lock.unlock() }
        return _serverVersion
    }

    var capabilities: ServerCapabilities {
        lock.lock()
        defer { lock.unlock() }
        if let pinned = pinnedElsewhereLocked() {
            return .forProtocol(pinned.serverProtocol ?? .v1)
        }
        guard let connection = RequestConnectionPin.current ?? _connection else { return .forProtocol(.v1) }
        return .forProtocol(connection.serverProtocol ?? .v1, v2Features: _v2Features)
    }

    /// The request's pin when it names another server: the features read here are not its own.
    private func pinnedElsewhereLocked() -> ServerConnection? {
        guard let pinned = RequestConnectionPin.current,
              _connection?.hasSameIdentity(as: pinned) != true
        else { return nil }
        return pinned
    }

    /// Captures the bound server for a send that spans several requests. An unknown protocol is
    /// probed on this server only; a connection change meanwhile throws instead of moving on.
    func pinForSend() async throws -> PinnedServerConnection {
        lock.lock()
        let active = _connection
        lock.unlock()
        guard let active else { throw ServerConnectionChangedError() }
        if active.serverProtocol != nil {
            return PinnedServerConnection(connection: active)
        }
        let detected: ServerProtocol
        switch await sharedProbe(force: false) {
        case let .success(value):
            detected = value
        case let .failure(error):
            guard error is CancellationError else { throw error }
            try Task.checkCancellation()
            throw ServerConnectionChangedError()
        }
        let pin = PinnedServerConnection(connection: active.withProtocol(detected))
        guard isCurrent(pin) else { throw ServerConnectionChangedError() }
        return pin
    }

    /// True while the bound server is the pinned one, including after switching away and back.
    func isCurrent(_ pin: PinnedServerConnection) -> Bool {
        lock.lock()
        defer { lock.unlock() }
        return _connection?.hasSameIdentity(as: pin.connection) == true
    }

    /// `paths.tmp` where uploads go, only while streamed upload is on for this connection.
    var streamedUploadDirectory: String? {
        lock.lock()
        defer { lock.unlock() }
        guard pinnedElsewhereLocked() == nil,
              _connection?.serverProtocol == .v2, _v2Features.streamedUpload
        else { return nil }
        return _v2Features.uploadDirectory
    }

    /// A live upload showed the route no longer matches the contract: stop using it on this
    /// connection. Probing again for the same release keeps the cleared flag.
    func disableStreamedUpload() {
        lock.lock()
        if pinnedElsewhereLocked() == nil {
            _v2Features.streamedUploadRoute = false
        }
        lock.unlock()
    }

    func ensureLoaded(from store: ConnectionProfileStore) async {
        lock.lock()
        let needsLoad = _connection == nil
        lock.unlock()
        guard needsLoad else { return }

        if let profile = await store.activeProfile() {
            install(profile)
            scheduleAddressResolution(for: profile, store: store)
            await awaitAddressResolution()
        }
    }

    /// Waits for the running saved-address check, if any.
    func awaitAddressResolution() async {
        lock.lock()
        let running = addressResolution
        lock.unlock()
        await running?.value
    }

    /// The running saved-address check, for a caller that waits on it outside the profile gate.
    var runningAddressResolution: Task<Void, Never>? {
        lock.lock()
        defer { lock.unlock() }
        return addressResolution
    }

    /// Stops the saved-address check, so it cannot rebind or save a profile being removed.
    func cancelAddressResolution() {
        lock.lock()
        addressResolutionGeneration += 1
        let running = addressResolution
        addressResolution = nil
        lock.unlock()
        running?.cancel()
    }

    /// Binds the stored address immediately. When [waitForAddressResolution] is false, a better
    /// saved address is applied later and [onAddressResolved] reports whether the host changed.
    func reloadFromStore(waitForAddressResolution: Bool = true) async {
        guard let store = profileStore else { return }
        if let profile = await store.activeProfile() {
            apply(profile)
            if waitForAddressResolution {
                await awaitAddressResolution()
            }
        } else {
            disconnect()
        }
    }

    func addressResolutionIsCurrent(_ generation: Int) -> Bool {
        lock.lock()
        defer { lock.unlock() }
        return addressResolutionGeneration == generation
    }

    func apply(_ profile: ConnectionProfile, serverProtocol: ServerProtocol? = nil) {
        install(profile, serverProtocol: serverProtocol)
        if let store = profileStore {
            scheduleAddressResolution(for: profile, store: store)
        }
    }

    private func install(_ profile: ConnectionProfile, serverProtocol: ServerProtocol? = nil) {
        var stamped = profile
        stamped.serverProtocol = serverProtocol ?? profile.serverProtocol
        guard let connection = ServerConnection(profile: stamped, serverProtocol: stamped.serverProtocol) else {
            // An unparseable address gets no connection at all. Falling back to a default
            // host would send this profile's password somewhere the user never chose.
            DiagnosticLog.warning(.connection, "profile baseURL does not parse; not connecting")
            lock.lock()
            _profile = stamped
            if _connection != nil { _connectionEpoch &+= 1 }
            _connection = nil
            _serverVersion = nil
            probeFailed = false
            lock.unlock()
            invalidateInFlightProbe()
            return
        }
        lock.lock()
        // The version belongs to one server: switching profiles, or editing this profile to
        // point at another address or user, must not report the previous machine's version.
        let sameServer = _profile?.id == stamped.id
            && (_connection.map { $0.hasSameIdentity(as: connection) } ?? false)
        if !sameServer {
            _serverVersion = nil
            forgetV2FeaturesLocked()
            _connectionEpoch &+= 1
        }
        _profile = stamped
        _connection = connection
        probeFailed = false
        lock.unlock()
        invalidateInFlightProbe()
    }

    /// Probes every saved address, then keeps the winner on the same profile id.
    private func scheduleAddressResolution(for profile: ConnectionProfile, store: ConnectionProfileStore) {
        lock.lock()
        addressResolutionGeneration += 1
        let generation = addressResolutionGeneration
        let previous = addressResolution
        addressResolution = nil
        lock.unlock()
        previous?.cancel()
        let urls = ConnectionProfileIdentity.normalizedAddressList(profile.serverURLs)
        guard !urls.isEmpty, let probing = connectionProbing else {
            onAddressResolved?(generation, false)
            return
        }
        let resolution = Task { [self] in
            await self.resolveSavedAddresses(
                profile,
                urls: urls,
                probing: probing,
                store: store,
                generation: generation
            )
        }
        lock.lock()
        if addressResolutionGeneration == generation {
            addressResolution = resolution
            lock.unlock()
        } else {
            lock.unlock()
            resolution.cancel()
        }
    }

    private func resolveSavedAddresses(
        _ profile: ConnectionProfile,
        urls: [String],
        probing: any ConnectionProbing,
        store: ConnectionProfileStore,
        generation: Int
    ) async {
        // Credentials go to one host only, and only a host that accepted them wins.
        // A 401 (or any other failure) from the chosen host leaves the stored address alone.
        let resolution = await ServerAddressProbe.resolve(
            urls: urls,
            username: profile.username,
            password: profile.password,
            currentBaseURL: profile.baseURL,
            probing: probing
        )
        guard !Task.isCancelled, addressResolutionIsCurrent(generation) else { return }
        guard let winner = resolution.chosen, let detected = resolution.reachableProtocol,
              ConnectionProfileIdentity.normalizeBaseURL(winner)
              != ConnectionProfileIdentity.normalizeBaseURL(profile.baseURL)
        else {
            onAddressResolved?(generation, false)
            return
        }
        var updated = profile
        updated.baseURL = winner
        updated.serverProtocol = detected
        // Update-only, and before binding: a profile removed meanwhile stays removed.
        guard await store.updateDetectedServer(id: profile.id, baseURL: winner, serverProtocol: detected) else {
            guard addressResolutionIsCurrent(generation) else { return }
            onAddressResolved?(generation, false)
            return
        }
        guard !Task.isCancelled, addressResolutionIsCurrent(generation) else { return }
        install(updated, serverProtocol: detected)
        onAddressResolved?(generation, true)
    }

    func applyConnection(_ connection: ServerConnection) {
        lock.lock()
        if _connection.map({ !$0.hasSameIdentity(as: connection) }) ?? true {
            _connectionEpoch &+= 1
        }
        _connection = connection
        probeFailed = false
        lock.unlock()
        invalidateInFlightProbe()
    }

    func updateProtocol(_ serverProtocol: ServerProtocol) {
        lock.lock()
        defer { lock.unlock() }
        guard let current = _connection else { return }
        let changed = current.serverProtocol != serverProtocol
        _connection = current.withProtocol(serverProtocol)
        if changed { persistDetectedLocked() }
    }

    /// Last-known protocol for opening SSE without waiting on detect.
    func protocolHint() -> ServerProtocol {
        serverProtocol ?? .v1
    }

    func resetProbeFailure() {
        lock.lock()
        probeFailed = false
        lock.unlock()
    }

    /// Implicit protocol resolution for repository remotes.
    /// Cache hit returns immediately. Cache miss probes the active connection,
    /// caches the result, and returns it. Missing connection, missing probe, or
    /// a thrown probe returns `.v1` without throwing.
    func currentProtocolOrProbe() async -> ServerProtocol {
        if let pinned = RequestConnectionPin.current { return pinned.serverProtocol ?? .v1 }
        // A probe superseded by a connection change says nothing about the new server: ask
        // again rather than report v1. A cancelled caller stops here.
        for _ in 0 ..< Self.supersededProbeRetries {
            let generation = currentProbeGeneration()
            switch await sharedProbe(force: false) {
            case let .success(detected):
                return detected
            case let .failure(error):
                guard error is CancellationError, !Task.isCancelled,
                      currentProbeGeneration() != generation
                else {
                    return serverProtocol ?? .v1
                }
            }
        }
        return serverProtocol ?? .v1
    }

    private func currentProbeGeneration() -> Int {
        probeLock.lock()
        defer { probeLock.unlock() }
        return probeGeneration
    }

    private static let supersededProbeRetries = 3

    /// Home / Test Connection: join the in-flight detect and throw on failure.
    func probeActive() async throws -> ServerProtocol {
        // A saved protocol only needs confirming; `redetectProtocol` does the full detection.
        try await sharedProbe(force: true, confirmSaved: true).get()
    }

    /// Re-runs detection on the active connection, so a server replaced at the same address by
    /// the other protocol moves the profile to it. A rejected credential is not an answer.
    func redetectProtocol() async -> ProtocolRedetection {
        guard connection != nil, connectionProbing != nil else { return .skipped }
        switch await sharedProbe(force: true) {
        case let .success(detected):
            return .detected(detected)
        case let .failure(error):
            if error is CancellationError { return .skipped }
            if (error as? ServerProbeError)?.probeStatus == .authFailed { return .skipped }
            return .unreachable
        }
    }

    private func sharedProbe(force: Bool, confirmSaved: Bool = false) async -> Result<ServerProtocol, Error> {
        if !force, let cached = serverProtocol {
            return .success(cached)
        }
        lock.lock()
        let failed = probeFailed
        lock.unlock()
        if !force, failed {
            return .success(.v1)
        }
        guard connection != nil, connectionProbing != nil else {
            return .success(.v1)
        }

        let task: Task<Result<ServerProtocol, Error>, Never>
        probeLock.lock()
        if !force, let cached = serverProtocol {
            probeLock.unlock()
            return .success(cached)
        }
        lock.lock()
        let failedNow = probeFailed
        lock.unlock()
        if !force, failedNow {
            probeLock.unlock()
            return .success(.v1)
        }
        // A full detection may join a full one only: a confirmation cannot see a protocol change.
        if let existing = inFlightProbe, let active = connection,
           existing.connection.hasSameIdentity(as: active),
           confirmSaved || existing.expected == nil
        {
            task = existing.task
        } else {
            if force {
                lock.lock()
                probeFailed = false
                lock.unlock()
            }
            guard let probed = connection else {
                probeLock.unlock()
                return .success(.v1)
            }
            let generation = probeGeneration
            let skipCache = force
            let expected = confirmSaved ? probed.serverProtocol : nil
            let probeID = UUID()
            let created = Task { [self] in
                await self.performProtocolProbe(
                    probed,
                    id: probeID,
                    expected: expected,
                    generation: generation,
                    skipCache: skipCache
                )
            }
            inFlightProbe = InFlightProbe(id: probeID, connection: probed, expected: expected, task: created)
            task = created
        }
        probeLock.unlock()
        return await task.value
    }

    private func performProtocolProbe(
        _ current: ServerConnection,
        id: UUID,
        expected: ServerProtocol?,
        generation: Int,
        skipCache: Bool
    ) async -> Result<ServerProtocol, Error> {
        defer {
            probeLock.lock()
            if inFlightProbe?.id == id {
                inFlightProbe = nil
            }
            probeLock.unlock()
        }
        if !skipCache, let cached = serverProtocol {
            return .success(cached)
        }
        guard let probing = connectionProbing else {
            return .success(.v1)
        }
        do {
            let outcome = if let expected {
                try await probing.confirmServer(connection: current, expected: expected)
            } else {
                try await probing.probeServer(connection: current)
            }
            let features = outcome.serverProtocol == .v2
                ? try await probeV2Features(probing: probing, connection: current, version: outcome.serverVersion)
                : nil
            try Task.checkCancellation()
            guard probeIsCurrent(generation) else { throw CancellationError() }
            return .success(
                cacheDetectedProtocol(
                    outcome.serverProtocol,
                    serverVersion: outcome.serverVersion,
                    v2Features: features,
                    for: current
                )
            )
        } catch is CancellationError {
            return .failure(CancellationError())
        } catch {
            if Task.isCancelled { return .failure(CancellationError()) }
            // A late failure from an older connection must not mark the current one as failed.
            guard probeIsCurrent(generation) else { return .failure(CancellationError()) }
            lock.lock()
            if _connection?.hasSameIdentity(as: current) == true {
                probeFailed = true
            }
            lock.unlock()
            return .failure(error)
        }
    }

    private func probeIsCurrent(_ generation: Int) -> Bool {
        probeLock.lock()
        defer { probeLock.unlock() }
        return probeGeneration == generation
    }

    /// Caches `detected` only when the active connection is still the probed one.
    /// A disconnect or profile switch during the await must not stamp the old
    /// server's protocol onto a different connection.
    private func cacheDetectedProtocol(
        _ detected: ServerProtocol,
        serverVersion: String?,
        v2Features: V2ServerFeatures?,
        for probed: ServerConnection
    ) -> ServerProtocol {
        lock.lock()
        defer { lock.unlock() }
        guard let active = _connection, active.hasSameIdentity(as: probed) else {
            return _connection?.serverProtocol ?? .v1
        }
        let changed = active.serverProtocol != detected
        _connection = active.withProtocol(detected)
        _serverVersion = serverVersion
        _v2Features = v2Features ?? V2ServerFeatures()
        _v2FeaturesVersion = v2Features == nil || v2Features?.uploadDirectoryUnread == true ? nil : serverVersion
        if changed { persistDetectedLocked() }
        return detected
    }

    /// Reads v2 features once per server release. A failed read returns nil and is not
    /// remembered, so the next probe tries again; until then archive and Last turn stay hidden.
    /// Neither is a read whose `/api/info` failed, so streamed upload can turn on later.
    private func probeV2Features(
        probing: any ConnectionProbing,
        connection: ServerConnection,
        version: String?
    ) async throws -> V2ServerFeatures? {
        lock.lock()
        let cached = version != nil && _v2FeaturesVersion == version ? _v2Features : nil
        lock.unlock()
        if let cached { return cached }
        do {
            return try await probing.probeV2Features(connection: connection)
        } catch is CancellationError {
            throw CancellationError()
        } catch {
            DiagnosticLog.warning(.connection, "probe /\(V2ServerContract.openAPIPath) failed")
            return nil
        }
    }

    private func forgetV2FeaturesLocked() {
        _v2Features = V2ServerFeatures()
        _v2FeaturesVersion = nil
    }

    /// Saves what a probe learned. Update-only and without the password, so a late probe cannot
    /// bring back a removed profile or rewrite its credential.
    private func persistDetectedLocked() {
        guard let store = profileStore, let profile = _profile, !profile.id.isEmpty,
              let detected = _connection?.serverProtocol
        else { return }
        let id = profile.id
        let baseURL = profile.baseURL
        Task {
            _ = await store.updateDetectedServer(id: id, baseURL: baseURL, serverProtocol: detected)
        }
    }

    private func currentProfileLocked() -> ConnectionProfile? {
        guard var profile = _profile else { return nil }
        if let connection = _connection {
            profile.password = connection.password ?? ""
            profile.serverProtocol = connection.serverProtocol ?? profile.serverProtocol
        }
        return profile
    }

    private func invalidateInFlightProbe() {
        probeLock.lock()
        probeGeneration += 1
        let superseded = inFlightProbe
        inFlightProbe = nil
        probeLock.unlock()
        superseded?.task.cancel()
    }

    func disconnect() {
        lock.lock()
        addressResolutionGeneration += 1
        if _connection != nil { _connectionEpoch &+= 1 }
        _connection = nil
        _profile = nil
        _serverVersion = nil
        forgetV2FeaturesLocked()
        probeFailed = false
        let running = addressResolution
        addressResolution = nil
        lock.unlock()
        running?.cancel()
        invalidateInFlightProbe()
    }

    func currentProfile() -> ConnectionProfile? {
        lock.lock()
        defer { lock.unlock() }
        return currentProfileLocked()
    }
}

/// A running protocol probe and the connection it asks; joiners only share a probe of their own server.
private struct InFlightProbe {
    let id: UUID
    let connection: ServerConnection
    /// Set when this only confirms a saved protocol instead of detecting from scratch.
    let expected: ServerProtocol?
    let task: Task<Result<ServerProtocol, Error>, Never>
}

final class ConnectionSessionCoordinator: @unchecked Sendable {
    private let activeConnectionManager: ActiveConnectionManager
    private let connectionProfileStore: ConnectionProfileStore
    private let secureCredentialStore: SecureCredentialStore
    private let sessionModelSelectionStore: SessionModelSelectionStore
    private let composerDraftStore: ComposerDraftStore
    private let sessionCache: @Sendable () -> (any SessionCache)?
    private let feedbackRefreshTokenStore: (any FeedbackRefreshTokenStore)?
    private let eventStream: @Sendable () -> (any ForegroundEventStream)?
    private let syncCoordinator: @Sendable () -> (any SyncCoordinator)?
    private let projectionCaches: @Sendable () -> (any ProjectionCaching)?
    private let bindReadyProfile: @Sendable (String?) async -> Void
    private let occupancy: @Sendable () -> StreamOccupancy
    private let emitProfileSwitched: @Sendable () -> Void
    private let hasActiveConnection: @Sendable () -> Bool
    /// Deletes Server Health records for a profile; nil deletes every profile's.
    private let purgeServerHealth: @Sendable (String?) async -> Void
    /// Clears what lives outside the stores above for one removed profile (Ready records, its
    /// New session draft), or for every profile when nil.
    private let purgeProfileState: @Sendable (ConnectionProfile?) async -> Void
    private let profileChangeGate = ProfileChangeGate()
    private let lock = NSLock()
    /// Lock-guarded handler storage. `nonisolated(unsafe)` lets a released registration remove
    /// its entry from the registration token's nonisolated context; the lock is the only access.
    nonisolated(unsafe) private var profileSwitchingHandlers: [(id: UUID, handler: (String) -> Void)] = []
    nonisolated(unsafe) private var profileSavedHandlers: [(id: UUID, handler: () -> Void)] = []
    nonisolated(unsafe) private var profileClearedHandlers: [(id: UUID, handler: () -> Void)] = []
    nonisolated(unsafe) private var profileListHandlers: [(id: UUID, handler: () -> Void)] = []
    nonisolated(unsafe) private var addressCheckHandlers: [(id: UUID, handler: (AddressCheck) -> Void)] = []
    private var currentAddressCheck = AddressCheck(generation: 0, state: .kept)
    private var switchGeneration: UInt64 = 0

    var profileGeneration: UInt64 {
        lock.lock()
        defer { lock.unlock() }
        return switchGeneration
    }

    /// Home refreshes in place when another address wins, and waits on it before showing unreachable.
    var addressCheck: AddressCheck {
        lock.lock()
        defer { lock.unlock() }
        return currentAddressCheck
    }

    init(
        activeConnectionManager: ActiveConnectionManager,
        connectionProfileStore: ConnectionProfileStore,
        secureCredentialStore: SecureCredentialStore = KeychainCredentialStore(),
        sessionModelSelectionStore: SessionModelSelectionStore = UserDefaultsSessionModelSelectionStore(),
        composerDraftStore: ComposerDraftStore = UserDefaultsComposerDraftStore(),
        sessionCache: @escaping @Sendable () -> (any SessionCache)? = { nil },
        feedbackRefreshTokenStore: (any FeedbackRefreshTokenStore)? = nil,
        eventStream: @escaping @Sendable () -> (any ForegroundEventStream)? = { nil },
        syncCoordinator: @escaping @Sendable () -> (any SyncCoordinator)? = { nil },
        projectionCaches: @escaping @Sendable () -> (any ProjectionCaching)? = { nil },
        bindReadyProfile: @escaping @Sendable (String?) async -> Void = { _ in },
        occupancy: @escaping @Sendable () -> StreamOccupancy = { .active },
        emitProfileSwitched: @escaping @Sendable () -> Void = {},
        hasActiveConnection: @escaping @Sendable () -> Bool = { false },
        purgeServerHealth: @escaping @Sendable (String?) async -> Void = { _ in },
        purgeProfileState: @escaping @Sendable (ConnectionProfile?) async -> Void = { _ in }
    ) {
        self.purgeServerHealth = purgeServerHealth
        self.purgeProfileState = purgeProfileState
        self.activeConnectionManager = activeConnectionManager
        self.connectionProfileStore = connectionProfileStore
        self.sessionCache = sessionCache
        self.feedbackRefreshTokenStore = feedbackRefreshTokenStore
        self.secureCredentialStore = secureCredentialStore
        self.sessionModelSelectionStore = sessionModelSelectionStore
        self.composerDraftStore = composerDraftStore
        self.eventStream = eventStream
        self.syncCoordinator = syncCoordinator
        self.projectionCaches = projectionCaches
        self.bindReadyProfile = bindReadyProfile
        self.occupancy = occupancy
        self.emitProfileSwitched = emitProfileSwitched
        self.hasActiveConnection = hasActiveConnection
        activeConnectionManager.onAddressResolved = { [weak self] resolution, moved in
            guard let self else { return }
            guard moved else {
                self.finishAddressCheck(.kept)
                return
            }
            Task { await self.restartAfterAddressRetarget(generation: resolution) }
        }
    }

    func onProfileSwitching(_ handler: @escaping (String) -> Void) -> Registration {
        let id = UUID()
        lock.lock()
        profileSwitchingHandlers.append((id, handler))
        lock.unlock()
        return registration(removing: { coordinator in
            let removed = coordinator.profileSwitchingHandlers.filter { $0.id == id }
            coordinator.profileSwitchingHandlers.removeAll { $0.id == id }
            return removed
        })
    }

    func onProfileSaved(_ handler: @escaping () -> Void) -> Registration {
        let id = UUID()
        lock.lock()
        profileSavedHandlers.append((id, handler))
        lock.unlock()
        return registration(removing: { coordinator in
            let removed = coordinator.profileSavedHandlers.filter { $0.id == id }
            coordinator.profileSavedHandlers.removeAll { $0.id == id }
            return removed
        })
    }

    func onProfileCleared(_ handler: @escaping () -> Void) -> Registration {
        let id = UUID()
        lock.lock()
        profileClearedHandlers.append((id, handler))
        lock.unlock()
        return registration(removing: { coordinator in
            let removed = coordinator.profileClearedHandlers.filter { $0.id == id }
            coordinator.profileClearedHandlers.removeAll { $0.id == id }
            return removed
        })
    }

    /// A saved server that is not the active one went away: the list changed, the live state did not.
    func onProfileListChanged(_ handler: @escaping () -> Void) -> Registration {
        let id = UUID()
        lock.lock()
        profileListHandlers.append((id, handler))
        lock.unlock()
        return registration(removing: { coordinator in
            let removed = coordinator.profileListHandlers.filter { $0.id == id }
            coordinator.profileListHandlers.removeAll { $0.id == id }
            return removed
        })
    }

    func onAddressCheck(_ handler: @escaping (AddressCheck) -> Void) -> Registration {
        let id = UUID()
        lock.lock()
        addressCheckHandlers.append((id, handler))
        lock.unlock()
        return registration(removing: { coordinator in
            let removed = coordinator.addressCheckHandlers.filter { $0.id == id }
            coordinator.addressCheckHandlers.removeAll { $0.id == id }
            return removed
        })
    }

    /// A registration stops future deliveries and removes its handler once released. The removal
    /// takes `self` weakly, so holding a registration never keeps the coordinator. Nonisolated so a
    /// released token can run from any thread; the returned entries only delay their release.
    private nonisolated func registration(
        removing remove: @escaping @Sendable (ConnectionSessionCoordinator) -> [Any]
    ) -> Registration {
        Registration { [weak self] in
            guard let self else { return }
            self.lock.lock()
            let removed = remove(self)
            self.lock.unlock()
            // Release the handlers after the unlock: one whose deinit cancels another
            // registration must not re-enter this coordinator's non-recursive lock.
            withExtendedLifetime(removed) {}
        }
    }

    /// One handler registration. Keep it while the handler should run; calling `cancel()`, or
    /// releasing it, stops future deliveries and leaves nothing behind in the coordinator.
    /// A notification already in flight still reaches the handler once.
    nonisolated final class Registration: @unchecked Sendable {
        private let lock = NSLock()
        private var remove: (@Sendable () -> Void)?

        init(remove: @escaping @Sendable () -> Void) {
            self.remove = remove
        }

        func cancel() {
            lock.lock()
            let remove = self.remove
            self.remove = nil
            lock.unlock()
            remove?()
        }

        deinit {
            cancel()
        }
    }

    func listProfiles() async -> [ConnectionProfile] {
        await connectionProfileStore.listProfiles()
    }

    func saveProfile(_ profile: ConnectionProfile, serverProtocol: ServerProtocol? = nil) async throws {
        let resolution: Task<Void, Never>? = try await profileChangeGate.run {
            var stamped = profile
            stamped.serverProtocol = serverProtocol ?? profile.serverProtocol
            let wasNew = stamped.id.isEmpty
            try await self.connectionProfileStore.saveProfile(stamped)
            let active = await self.connectionProfileStore.activeProfile()
            let savedIsActive = wasNew || (!stamped.id.isEmpty && active?.id == stamped.id)
            guard savedIsActive else { return nil }
            await self.applyActiveProfileChange(notify: .saved)
            return self.activeConnectionManager.runningAddressResolution
        }
        // Outside the gate: a switch must not queue behind a dead server's address check.
        // A newer change retires this check by generation, so it cannot apply late.
        await resolution?.value
    }

    /// Saves over a saved profile and makes it the active server, switching to it when
    /// another server was active.
    func saveProfileAndActivate(_ profile: ConnectionProfile, serverProtocol: ServerProtocol? = nil) async throws {
        try await saveProfile(profile, serverProtocol: serverProtocol)
        guard await connectionProfileStore.activeProfile()?.id != profile.id else { return }
        await switchProfile(id: profile.id)
    }

    func switchProfile(id: String) async {
        notifySwitching(id)
        do {
            try await profileChangeGate.run {
                await self.connectionProfileStore.applyProfile(id: id)
                await self.applyActiveProfileChange(notify: .saved)
            }
        } catch {
            // Only a cancelled wait in the queue lands here: this switch never started.
            DiagnosticLog.info(.connection, "profile switch cancelled before it started")
        }
    }

    /// Forgets the profile and everything stored under it: password, transcripts and
    /// activity in the session cache, composer drafts, and model selections. Re-adding the
    /// same server later starts clean instead of resurrecting the old state.
    func removeProfile(id: String) async {
        // Not cancellable: the user confirmed it, and a half-queued removal must not vanish.
        let resolution: Task<Void, Never>?? = try? await profileChangeGate.run(cancellable: false) {
            let removed = await self.connectionProfileStore.listProfiles().first { $0.id == id }
            let wasActive = await self.connectionProfileStore.activeProfile()?.id == id
            if wasActive {
                self.activeConnectionManager.cancelAddressResolution()
            }
            await self.connectionProfileStore.removeProfile(id: id)
            if let removed {
                let identity = ModelSelectionConnectionIdentity(profile: removed)
                await self.sessionCache()?.purgeConnection(profileID: removed.id, serverBaseURL: removed.baseURL)
                await self.purgeServerHealth(removed.id)
                await self.sessionModelSelectionStore.clearConnection(connectionIdentity: identity)
                self.composerDraftStore.clearConnection(connectionIdentity: identity)
                await self.purgeProfileState(removed)
            }
            guard wasActive else {
                // The active server, its stream and any open chat are untouched.
                self.notifyProfileListChanged()
                return nil
            }
            if await self.connectionProfileStore.activeProfile() == nil {
                await self.applyActiveProfileChange(notify: .cleared)
                return nil
            }
            await self.applyActiveProfileChange(notify: .saved)
            return self.activeConnectionManager.runningAddressResolution
        }
        await resolution??.value
    }

    func clearConnectionData() async {
        try? await profileChangeGate.run(cancellable: false) {
            self.activeConnectionManager.cancelAddressResolution()
            self.secureCredentialStore.clearAll()
            await self.connectionProfileStore.clearAll()
            await self.sessionModelSelectionStore.clearAll()
            self.composerDraftStore.clearAll()
            self.feedbackRefreshTokenStore?.delete()
            await self.purgeServerHealth(nil)
            await self.purgeProfileState(nil)
            await self.applyActiveProfileChange(notify: .cleared)
        }
    }

    func currentProfile() -> ConnectionProfile? {
        activeConnectionManager.currentProfile()
    }

    private enum ProfileNotify {
        case saved
        case cleared
    }

    /// Binds the active profile. Its saved-address check keeps running after this returns, and
    /// reports through `onAddressResolved`; waiting on it here would hold the profile gate.
    private func applyActiveProfileChange(notify: ProfileNotify) async {
        lock.lock()
        switchGeneration += 1
        let generation = switchGeneration
        lock.unlock()

        // Cancel in-flight loads before the disconnect, so stopping the stream does not
        // refetch the server we are leaving.
        syncCoordinator()?.beginProfileSwitch(generation: generation)
        if let stream = eventStream() {
            await stream.stop()
        }

        let nextProfile = await connectionProfileStore.activeProfile()
        // Bind first: clearing the projections restarts their observers, which must not fetch
        // from the server being left under the new generation.
        if nextProfile == nil {
            activeConnectionManager.disconnect()
        } else {
            // The rebind checks the saved addresses; Home must see that before it loads.
            publishAddressCheck(AddressCheck(generation: generation, state: .running))
            await rebindActive()
        }
        await MainActor.run {
            if notify == .cleared {
                self.projectionCaches()?.clearAll()
            } else {
                self.projectionCaches()?.clearLiveProjections()
            }
        }
        await bindReadyProfile(nextProfile?.id)

        emitProfileSwitched()

        if occupancy() != .stopped, hasActiveConnection(), let stream = eventStream() {
            stream.start()
        }

        switch notify {
        case .saved:
            notifySaved()
        case .cleared:
            notifyCleared()
        }
    }

    private func rebindActive() async {
        await activeConnectionManager.reloadFromStore(waitForAddressResolution: false)
        if activeConnectionManager.currentProfile() == nil,
           let active = await connectionProfileStore.activeProfile()
        {
            activeConnectionManager.apply(active)
        }
    }

    private func notifySwitching(_ id: String) {
        lock.lock()
        let handlers = profileSwitchingHandlers
        lock.unlock()
        handlers.forEach { $0.handler(id) }
    }

    private func notifySaved() {
        lock.lock()
        let handlers = profileSavedHandlers
        lock.unlock()
        handlers.forEach { $0.handler() }
    }

    private func notifyProfileListChanged() {
        lock.lock()
        let handlers = profileListHandlers
        lock.unlock()
        handlers.forEach { $0.handler() }
    }

    private func publishAddressCheck(_ check: AddressCheck) {
        lock.lock()
        currentAddressCheck = check
        let handlers = addressCheckHandlers
        lock.unlock()
        handlers.forEach { $0.handler(check) }
    }

    /// Ends the running check of the current profile change. A move always reports, even outside
    /// a profile change (launch), so Home reloads against the new host.
    private func finishAddressCheck(_ state: AddressCheck.State) {
        lock.lock()
        let running = currentAddressCheck.state == .running
        let check = AddressCheck(generation: switchGeneration, state: state)
        lock.unlock()
        guard running || state == .moved else { return }
        publishAddressCheck(check)
    }

    private func restartAfterAddressRetarget(generation: Int) async {
        guard activeConnectionManager.addressResolutionIsCurrent(generation) else { return }
        try? await profileChangeGate.run {
            guard self.activeConnectionManager.addressResolutionIsCurrent(generation) else { return }
            if self.hasActiveConnection(), let stream = self.eventStream() {
                await stream.stop()
                if self.occupancy() != .stopped {
                    stream.start()
                }
            }
            self.finishAddressCheck(.moved)
        }
    }

    private func notifyCleared() {
        lock.lock()
        let handlers = profileClearedHandlers
        lock.unlock()
        handlers.forEach { $0.handler() }
    }
}

/// The background check of a profile's saved addresses after it became active. `generation` is
/// the profile change it belongs to, so two changes in a row are told apart.
struct AddressCheck: Equatable, Sendable {
    enum State: Equatable, Sendable {
        /// Still probing; a failed call on the stored address is not final yet.
        case running
        /// Another saved address won and is now bound.
        case moved
        /// The bound address stays.
        case kept
    }

    let generation: UInt64
    let state: State
}
