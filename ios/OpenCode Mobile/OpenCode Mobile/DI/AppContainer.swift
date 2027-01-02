import FactoryKit
import Foundation

extension ManagedContainer {
    /// Factory 3 registrations take a nonisolated `() -> T`. Factory 2.5 took
    /// `@isolated(any)` and invoked it on the resolving thread. This app's default
    /// isolation is MainActor, so keep that same call and do not hop.
    func onMainActor<T>(
        key: StaticString = #function,
        _ body: @MainActor @escaping () -> T
    ) -> Factory<T> {
        let make: () -> T = unsafeBitCast(body, to: (() -> T).self)
        return self(key: key, make)
    }

    func onMainActor<P, T>(
        key: StaticString = #function,
        _ body: @MainActor @escaping (P) -> T
    ) -> ParameterFactory<P, T> {
        let make: (P) -> T = unsafeBitCast(body, to: ((P) -> T).self)
        return self(key: key, make)
    }
}

extension Container {
    var activeConnectionManager: Factory<ActiveConnectionManager> {
        onMainActor {
            ActiveConnectionManager(
                connectionProbing: self.connectionProbing(),
                profileStore: self.connectionProfileStore()
            )
        }.singleton
    }

    var connectionProfileStore: Factory<any ConnectionProfileStore> {
        onMainActor { UserDefaultsConnectionProfileStore() }.singleton
    }

    var badgeIconStore: Factory<any BadgeIconStore> {
        onMainActor { UserDefaultsBadgeIconStore() }.singleton
    }

    var sessionModelSelectionStore: Factory<any SessionModelSelectionStore> {
        onMainActor { UserDefaultsSessionModelSelectionStore() }.singleton
    }

    /// Model favorites, visibility overrides and speeds, per Connection Profile (#1278).
    var modelPreferencesStore: Factory<ModelPreferencesStore> {
        onMainActor { ModelPreferencesStore() }.singleton
    }

    var composerDraftStore: Factory<any ComposerDraftStore> {
        onMainActor { UserDefaultsComposerDraftStore() }.singleton
    }

    var connectionSessionCoordinator: Factory<ConnectionSessionCoordinator> {
        onMainActor {
            ConnectionSessionCoordinator(
                activeConnectionManager: self.activeConnectionManager(),
                connectionProfileStore: self.connectionProfileStore(),
                secureCredentialStore: self.secureCredentialStore(),
                sessionModelSelectionStore: self.sessionModelSelectionStore(),
                composerDraftStore: self.composerDraftStore(),
                sessionCache: { Container.shared.sessionCache() },
                feedbackRefreshTokenStore: KeychainFeedbackRefreshTokenStore(),
                eventStream: { Container.shared.foregroundEventStream() },
                syncCoordinator: { Container.shared.syncCoordinator() },
                projectionCaches: { Container.shared.projectionCaches() },
                bindReadyProfile: { profileID in
                    await MainActor.run {
                        Container.shared.sessionReadyStore().bindProfile(profileID: profileID)
                    }
                },
                occupancy: { Container.shared.worldSignals().occupancy },
                emitProfileSwitched: { Container.shared.worldSignals().emitProfileSwitched() },
                hasActiveConnection: {
                    let manager = Container.shared.activeConnectionManager()
                    return manager.connection != nil || manager.currentProfile() != nil
                },
                purgeServerHealth: { profileID in
                    await Container.purgeServerHealth(profileID: profileID)
                },
                purgeProfileState: { profile in
                    await Container.purgeProfileState(profile)
                }
            )
        }.singleton
    }

    var secureCredentialStore: Factory<any SecureCredentialStore> {
        onMainActor { KeychainCredentialStore() }.singleton
    }

    var connectionProbeService: Factory<ConnectionProbeService> {
        onMainActor { ConnectionProbeService() }.singleton
    }

    var connectionProbing: Factory<any ConnectionProbing> {
        onMainActor { self.connectionProbeService() }.singleton
    }

    private var connectionProvider: Factory<@Sendable () -> ServerConnection?> {
        onMainActor {
            let manager = self.activeConnectionManager()
            return { manager.connection }
        }.singleton
    }

    var sessionsAPIClient: Factory<SessionsAPIClient> {
        onMainActor { SessionsAPIClient(connectionProvider: self.connectionProvider()) }.singleton
    }

    var sessionDomainAdapter: Factory<SessionDomainAdapter> {
        onMainActor { SessionDomainAdapter() }.singleton
    }

    var projectsAPIClient: Factory<ProjectsAPIClient> {
        onMainActor { ProjectsAPIClient(connectionProvider: self.connectionProvider()) }.singleton
    }

    var filesystemAPIClient: Factory<FilesystemAPIClient> {
        onMainActor { FilesystemAPIClient(connectionProvider: self.connectionProvider()) }.singleton
    }

    var projectDomainAdapter: Factory<ProjectDomainAdapter> {
        onMainActor { ProjectDomainAdapter() }.singleton
    }

    var worktreesAPIClient: Factory<WorktreesAPIClient> {
        onMainActor { WorktreesAPIClient(connectionProvider: self.connectionProvider()) }.singleton
    }

    var worktreeRepository: Factory<any WorktreeRepository> {
        onMainActor {
            DefaultWorktreeRepository(
                api: self.worktreesAPIClient(),
                activeConnectionManager: self.activeConnectionManager()
            )
        }.singleton
    }

    /// Home's projects and sessions for the Worktrees screen, and its requests back to Home.
    var homeWorktreesFeed: Factory<HomeWorktreesFeed> {
        onMainActor { HomeWorktreesFeed() }.singleton
    }

    /// Home's worktree inventories, read by Session Chat for its first frame.
    var worktreeInventoryCache: Factory<WorktreeInventoryCache> {
        onMainActor { WorktreeInventoryCache() }.singleton
    }

    var projectRepository: Factory<any ProjectRepository> {
        onMainActor {
            DefaultProjectRepository(
                api: self.projectsAPIClient(),
                adapter: self.projectDomainAdapter(),
                activeConnectionManager: self.activeConnectionManager(),
                locations: self.v2ListScopes(),
                connectionIdentity: { [api = self.sessionsAPIClient()] in api.connectionIdentity }
            )
        }.singleton
    }

    var filesystemRepository: Factory<any FilesystemRepository> {
        onMainActor {
            DefaultFilesystemRepository(
                api: self.filesystemAPIClient(),
                adapter: FilesystemDomainAdapter(),
                activeConnectionManager: self.activeConnectionManager()
            )
        }.singleton
    }

    var projectFilesRepository: Factory<any ProjectFilesRepository> {
        onMainActor {
            DefaultProjectFilesRepository(
                api: self.filesystemAPIClient(),
                adapter: FilesystemDomainAdapter(),
                activeConnectionManager: self.activeConnectionManager()
            )
        }.singleton
    }

    var sessionRepository: Factory<any SessionRepository> {
        onMainActor {
            DefaultSessionRepository(
                api: self.sessionsAPIClient(),
                adapter: self.sessionDomainAdapter(),
                sessionModelSelectionStore: self.sessionModelSelectionStore(),
                composerDraftStore: self.composerDraftStore(),
                activeConnectionManager: self.activeConnectionManager(),
                listScopes: self.v2ListScopes()
            )
        }.singleton
    }

    /// v2 list scopes: persisted in the Session Cache for cold starts and revalidated as
    /// background (P3) sync work (#1263).
    var v2ListScopes: Factory<V2LocationCache> {
        onMainActor {
            let cache = self.sessionCache()
            let coordinator = self.syncCoordinator()
            let api = self.sessionsAPIClient()
            let missingFolders = self.missingFolderStore()
            return V2LocationCache(
                seed: { await cache.seedListScope(worktree: $0) },
                persist: { cache.rememberListScope(worktree: $0, scope: $1) },
                revalidateInBackground: { work in
                    Task { _ = await coordinator.runBackground { await work() } }
                },
                reportMissing: { connection, directory, isMissing in
                    Task { @MainActor in
                        // An answer from the connection before a switch says nothing about this one.
                        guard api.connectionIdentity == connection else { return }
                        missingFolders.record(directory, isMissing: isMissing)
                    }
                }
            )
        }.singleton
    }

    /// Project folders the connected server reported missing.
    var missingFolderStore: Factory<MissingFolderStore> {
        onMainActor { MissingFolderStore() }.singleton
    }

    var messagesAPIClient: Factory<MessagesAPIClient> {
        onMainActor {
            MessagesAPIClient(
                connectionProvider: self.connectionProvider(),
                bodyUploader: DurableJSONUploader.shared
            )
        }.singleton
    }

    var attachmentUploadRepository: Factory<any AttachmentUploadRepository> {
        onMainActor {
            DefaultAttachmentUploadRepository(
                api: AttachmentUploadAPIClient(connectionProvider: self.connectionProvider()),
                activeConnectionManager: self.activeConnectionManager()
            )
        }.singleton
    }

    var attachmentImageLoader: Factory<any AttachmentImageLoading> {
        onMainActor { AttachmentImageLoader(filesystem: self.filesystemAPIClient()) }.singleton
    }

    var messageDomainAdapter: Factory<MessageDomainAdapter> {
        onMainActor { MessageDomainAdapter() }.singleton
    }

    var messageRemote: Factory<any MessageRemote> {
        onMainActor {
            ProtocolSelectedMessageRemote(
                api: self.messagesAPIClient(),
                adapter: self.messageDomainAdapter(),
                activeConnectionManager: self.activeConnectionManager()
            )
        }.singleton
    }

    var messageStore: Factory<InMemoryMessageStore> {
        onMainActor { InMemoryMessageStore() }.singleton
    }

    var sessionCacheStore: Factory<any SessionCacheStore> {
        onMainActor {
            do {
                let container = try SwiftDataSessionCacheStore.makePersistentContainer()
                return SwiftDataSessionCacheStore(container: container)
            } catch {
                DiagnosticLog.warning(.session, "SessionCache: persistent SwiftData store failed; using in-memory fallback", error: error)
                do {
                    let container = try SwiftDataSessionCacheStore.makeInMemoryContainer()
                    return SwiftDataSessionCacheStore(container: container)
                } catch {
                    DiagnosticLog.error(.session, "SessionCache: in-memory SwiftData store failed; using InMemorySessionCacheStore", error: error)
                    return InMemorySessionCacheStore()
                }
            }
        }.singleton
    }

    var sessionCache: Factory<any SessionCache> {
        onMainActor {
            let manager = self.activeConnectionManager()
            let cache = DefaultSessionCache(
                store: self.sessionCacheStore(),
                connectionIdProvider: {
                    if let id = manager.currentProfile()?.id, !id.isEmpty {
                        return id
                    }
                    guard let connection = manager.connection else { return nil }
                    return CacheUrlNormalizer.connectionId(
                        baseURL: connection.baseURL.absoluteString,
                        username: connection.username
                    )
                },
                thumbnails: ToolThumbnailStore.defaultRoot().map { ToolThumbnailStore(root: $0) }
            )
            // Once per launch, after first paint: orphan sweep and size cap of tool thumbnails.
            Task.detached(priority: .utility) {
                try? await Task.sleep(for: .seconds(5))
                await cache.maintainThumbnails()
            }
            return cache
        }.singleton
    }

    var sessionMessageEngine: Factory<SessionMessageEngine> {
        onMainActor { SessionMessageEngine(store: self.messageStore()) }.singleton
    }

    var syncCoordinator: Factory<DefaultSyncCoordinator> {
        onMainActor {
            // Request counts by route class for the sync timing line (paths only, no hosts).
            NetworkActivity.shared.observeRequests { ResumeTiming.shared.countRequest(path: $0) }
            return DefaultSyncCoordinator(
                connection: self.foregroundEventStream(),
                worldSignals: self.worldSignals(),
                eventStream: self.foregroundEventStream()
            )
        }.singleton
    }

    var messageSync: Factory<MessageSync> {
        onMainActor {
            let router = self.messageRemote()
            let adapter = self.messageDomainAdapter()
            let manager = self.activeConnectionManager()
            return MessageSync(
                listMessages: { sessionID, directory in
                    do {
                        return try await router.listMessages(sessionID: sessionID, directory: directory)
                    } catch {
                        throw adapter.mapError(error)
                    }
                },
                listMessagePage: { sessionID, directory, query in
                    do {
                        return try await router.listMessagePage(
                            sessionID: sessionID,
                            directory: directory,
                            query: query
                        )
                    } catch {
                        throw adapter.mapError(error)
                    }
                },
                store: self.sessionMessageEngine(),
                eventStream: self.foregroundEventStream(),
                worldSignals: self.worldSignals(),
                connectionProfileIDProvider: {
                    if let id = manager.currentProfile()?.id, !id.isEmpty {
                        return id
                    }
                    guard let connection = manager.connection else { return "local" }
                    return PreparedHistoryCacheKey.profileID(
                        baseURL: connection.baseURL.absoluteString,
                        username: connection.username
                    )
                },
                sessionCache: self.sessionCache(),
                syncCoordinator: self.syncCoordinator(),
                twoStepFirstPaint: true,
                knownSessionUpdatedAt: { [loops = self.sessionListLoops()] id in
                    loops.session(id: id)?.updatedAtEpochMs
                }
            )
        }.singleton
    }

    var messageContentPreparer: Factory<MessageContentPreparer> {
        onMainActor { MessageContentPreparer.shared }.singleton
    }

    var displayMessagePipeline: Factory<DisplayMessagePipeline> {
        onMainActor {
            let manager = self.activeConnectionManager()
            return DisplayMessagePipeline(
                messageSync: self.messageSync(),
                contentPreparer: self.messageContentPreparer(),
                connectionProfileIDProvider: {
                    if let id = manager.currentProfile()?.id, !id.isEmpty {
                        return id
                    }
                    guard let connection = manager.connection else { return "local" }
                    return PreparedHistoryCacheKey.profileID(
                        baseURL: connection.baseURL.absoluteString,
                        username: connection.username
                    )
                },
                codeHighlighter: Container.codeHighlighter
            )
        }.singleton
    }

    var messageRepository: Factory<any MessageRepository> {
        onMainActor {
            DefaultMessageRepository(
                api: self.messagesAPIClient(),
                adapter: self.messageDomainAdapter(),
                messageSync: self.messageSync(),
                displayMessagePipeline: self.displayMessagePipeline(),
                contentPreparer: self.messageContentPreparer(),
                messageRemote: self.messageRemote()
            )
        }.singleton
    }

    var modelsAPIClient: Factory<ModelsAPIClient> {
        onMainActor { ModelsAPIClient(connectionProvider: self.connectionProvider()) }.singleton
    }

    var modelDomainAdapter: Factory<ModelDomainAdapter> {
        onMainActor { ModelDomainAdapter() }.singleton
    }

    var modelRepository: Factory<any ModelRepository> {
        onMainActor {
            DefaultModelRepository(
                api: self.modelsAPIClient(),
                adapter: self.modelDomainAdapter(),
                activeConnectionManager: self.activeConnectionManager()
            )
        }.singleton
    }

    var modelCatalogStore: Factory<ModelCatalogStore> {
        onMainActor {
            ModelCatalogStore(
                modelRepository: self.modelRepository(),
                agentRepository: self.agentRepository(),
                activeConnectionManager: self.activeConnectionManager(),
                missingFolders: self.missingFolderStore()
            )
        }.singleton
    }

    var commandsAPIClient: Factory<CommandsAPIClient> {
        onMainActor {
            CommandsAPIClient(
                connectionProvider: self.connectionProvider(),
                bodyUploader: DurableJSONUploader.shared
            )
        }.singleton
    }

    var commandDomainAdapter: Factory<CommandDomainAdapter> {
        onMainActor { CommandDomainAdapter() }.singleton
    }

    var commandRepository: Factory<any CommandRepository> {
        onMainActor {
            DefaultCommandRepository(
                api: self.commandsAPIClient(),
                adapter: self.commandDomainAdapter(),
                messages: self.messagesAPIClient(),
                activeConnectionManager: self.activeConnectionManager()
            )
        }.singleton
    }

    var ptyAPIClient: Factory<PtyAPIClient> {
        onMainActor { PtyAPIClient(connectionProvider: self.connectionProvider()) }.singleton
    }

    var terminalDomainAdapter: Factory<TerminalDomainAdapter> {
        onMainActor { TerminalDomainAdapter() }.singleton
    }

    var terminalRepository: Factory<any TerminalRepository> {
        onMainActor {
            DefaultTerminalRepository(
                api: self.ptyAPIClient(),
                adapter: self.terminalDomainAdapter(),
                activeConnectionManager: self.activeConnectionManager()
            )
        }.singleton
    }

    var shellAPIClient: Factory<ShellAPIClient> {
        onMainActor { ShellAPIClient(connectionProvider: self.connectionProvider()) }.singleton
    }

    var agentShellRepository: Factory<any AgentShellRepository> {
        onMainActor {
            DefaultAgentShellRepository(
                api: self.shellAPIClient(),
                eventStream: self.foregroundEventStream(),
                activeConnectionManager: self.activeConnectionManager()
            )
        }.singleton
    }

    var sessionJobRepository: Factory<any SessionJobRepository> {
        onMainActor {
            DefaultSessionJobRepository(
                api: JobAPIClient(connectionProvider: self.connectionProvider()),
                eventStream: self.foregroundEventStream(),
                activeConnectionManager: self.activeConnectionManager()
            )
        }.singleton
    }

    var goalAPIClient: Factory<GoalAPIClient> {
        onMainActor { GoalAPIClient(connectionProvider: self.connectionProvider()) }.singleton
    }

    var sessionGoalRepository: Factory<any SessionGoalRepository> {
        onMainActor {
            DefaultSessionGoalRepository(
                api: self.goalAPIClient(),
                commandRepository: self.commandRepository(),
                activeConnectionManager: self.activeConnectionManager()
            )
        }.singleton
    }

    var agentsAPIClient: Factory<AgentsAPIClient> {
        onMainActor { AgentsAPIClient(connectionProvider: self.connectionProvider()) }.singleton
    }

    var agentDomainAdapter: Factory<AgentDomainAdapter> {
        onMainActor { AgentDomainAdapter() }.singleton
    }

    var agentRepository: Factory<any AgentRepository> {
        onMainActor {
            DefaultAgentRepository(
                api: self.agentsAPIClient(),
                adapter: self.agentDomainAdapter(),
                activeConnectionManager: self.activeConnectionManager()
            )
        }.singleton
    }

    var mcpAPIClient: Factory<McpAPIClient> {
        onMainActor { McpAPIClient(connectionProvider: self.connectionProvider()) }.singleton
    }

    var mcpDomainAdapter: Factory<McpDomainAdapter> {
        onMainActor { McpDomainAdapter() }.singleton
    }

    var mcpRepository: Factory<any McpRepository> {
        onMainActor {
            DefaultMcpRepository(
                api: self.mcpAPIClient(),
                adapter: self.mcpDomainAdapter(),
                activeConnectionManager: self.activeConnectionManager()
            )
        }.singleton
    }

    var eventsAPIClient: Factory<EventsAPIClient> {
        onMainActor {
            EventsAPIClient(
                connectionProvider: self.connectionProvider(),
                // Only when nothing else got through lately: a slow SSE connect next to working
                // REST must not cancel unrelated reads.
                onConnectBudgetExceeded: { OpenCodeURLSessions.replaceRestIfQuiet() }
            )
        }.singleton
    }

    var eventDomainAdapter: Factory<EventDomainAdapter> {
        onMainActor { EventDomainAdapter() }.singleton
    }

    var deviceNetworkPath: Factory<any DeviceNetworkPath> {
        onMainActor { SystemDeviceNetworkPath() }.singleton
    }

    var foregroundEventStream: Factory<DefaultForegroundEventStream> {
        onMainActor {
            let store = self.connectionProfileStore()
            let manager = self.activeConnectionManager()
            return DefaultForegroundEventStream(
                api: self.eventsAPIClient(),
                adapter: self.eventDomainAdapter(),
                deviceNetworkPath: self.deviceNetworkPath(),
                instanceDirectories: {
                    guard let url = manager.connection?.baseURL.absoluteString else { return [] }
                    return await store.addedWorktrees(serverBaseURL: url)
                },
                configurationRevisions: { store.configurationRevisions() },
                profileID: {
                    if let id = manager.currentProfile()?.id, !id.isEmpty {
                        return id
                    }
                    guard let connection = manager.connection else { return "" }
                    return "\(ConnectionProfileIdentity.normalizeBaseURL(connection.baseURL.absoluteString))|\(ConnectionProfileIdentity.normalizeUsername(connection.username))"
                },
                connectionIdentity: {
                    guard let connection = manager.connection else { return "" }
                    return "\(ConnectionProfileIdentity.normalizeBaseURL(connection.baseURL.absoluteString))|\(ConnectionProfileIdentity.normalizeUsername(connection.username))"
                },
                credentialFingerprint: {
                    guard let connection = manager.connection else { return "" }
                    return ConnectionProfileIdentity.credentialFingerprint(
                        username: connection.username,
                        password: connection.password ?? ""
                    )
                },
                protocolHint: { manager.protocolHint() },
                cachedProtocol: { manager.serverProtocol },
                protocolProbe: { await manager.currentProtocolOrProbe() },
                protocolRedetect: { await manager.redetectProtocol() },
                healthObserver: self.serverHealthStreamFailures()
            )
        }.singleton
    }

    /// Stream failures for Server Health; the event stream reports into it, the monitor reads it.
    var serverHealthStreamFailures: Factory<ServerHealthStreamFailureRelay> {
        onMainActor { ServerHealthStreamFailureRelay() }.singleton
    }

    var serverHealthStore: Factory<any ServerHealthStore> {
        onMainActor {
            do {
                let container = try SwiftDataServerHealthStore.makePersistentContainer()
                return SwiftDataServerHealthStore(container: container)
            } catch {
                DiagnosticLog.warning(.connection, "ServerHealth: persistent SwiftData store failed; using in-memory fallback", error: error)
                do {
                    let container = try SwiftDataServerHealthStore.makeInMemoryContainer()
                    return SwiftDataServerHealthStore(container: container)
                } catch {
                    DiagnosticLog.error(.connection, "ServerHealth: in-memory SwiftData store failed; using InMemoryServerHealthStore", error: error)
                    return InMemoryServerHealthStore()
                }
            }
        }.singleton
    }

    var serverHealthMonitor: Factory<ServerHealthMonitor> {
        onMainActor {
            let manager = self.activeConnectionManager()
            let failures = self.serverHealthStreamFailures()
            return ServerHealthMonitor(
                liveConnection: self.foregroundEventStream(),
                worldSignals: self.worldSignals(),
                streamFailures: { failures.failures() },
                store: self.serverHealthStore(),
                pinger: URLSessionServerHealthPinger(),
                pingTarget: {
                    guard let connection = manager.connection else { return nil }
                    let profileID: String
                    if let id = manager.currentProfile()?.id, !id.isEmpty {
                        profileID = id
                    } else {
                        profileID = "\(ConnectionProfileIdentity.normalizeBaseURL(connection.baseURL.absoluteString))|\(ConnectionProfileIdentity.normalizeUsername(connection.username))"
                    }
                    return ServerHealthPingTarget(
                        profileID: profileID,
                        connection: connection,
                        serverProtocol: manager.serverProtocol ?? manager.protocolHint()
                    )
                },
                backgroundExecution: UIKitBackgroundExecution()
            )
        }.singleton
    }

    var worldSignals: Factory<SceneWorldSignals> {
        onMainActor {
            let manager = self.activeConnectionManager()
            return SceneWorldSignals(
                stream: self.foregroundEventStream(),
                deviceNetworkPath: self.deviceNetworkPath(),
                hasActiveConnection: {
                    manager.connection != nil || manager.currentProfile() != nil
                },
                activeConnectionManager: manager,
                backgroundExecution: UIKitBackgroundExecution()
            )
        }.singleton
    }

    var liveUpdates: Factory<any LiveUpdates> {
        onMainActor {
            let manager = self.activeConnectionManager()
            return DefaultLiveUpdates(
                worldSignals: self.worldSignals(),
                stream: self.foregroundEventStream(),
                path: self.deviceNetworkPath(),
                hasActiveConnection: {
                    manager.connection != nil || manager.currentProfile() != nil
                }
            )
        }.singleton
    }

    var sessionStatusLiveStore: Factory<DefaultSessionStatusLiveStore> {
        onMainActor {
            DefaultSessionStatusLiveStore(
                sessionRepository: self.sessionRepository(),
                eventStream: self.foregroundEventStream(),
                eventAdapter: self.eventDomainAdapter(),
                worldSignals: self.worldSignals(),
                syncCoordinator: self.syncCoordinator(),
                sessionCache: self.sessionCache(),
                connectionEpoch: { [manager = self.activeConnectionManager()] in manager.connectionEpoch },
                capabilities: { [manager = self.activeConnectionManager()] in manager.capabilities },
                onActivity: { [prefetcher = self.transcriptPrefetcher()] directory, busy in
                    prefetcher.activity(directory: directory, busy: busy)
                }
            )
        }.singleton
    }

    var permissionLiveStore: Factory<DefaultPermissionLiveStore> {
        onMainActor {
            DefaultPermissionLiveStore(
                sessionRepository: self.sessionRepository(),
                eventStream: self.foregroundEventStream(),
                worldSignals: self.worldSignals(),
                syncCoordinator: self.syncCoordinator()
            )
        }.singleton
    }

    var questionLiveStore: Factory<DefaultQuestionLiveStore> {
        onMainActor {
            DefaultQuestionLiveStore(
                sessionRepository: self.sessionRepository(),
                eventStream: self.foregroundEventStream(),
                worldSignals: self.worldSignals(),
                syncCoordinator: self.syncCoordinator()
            )
        }.singleton
    }

    var sessionTodoLiveStore: Factory<DefaultSessionTodoLiveStore> {
        onMainActor {
            DefaultSessionTodoLiveStore(
                sessionRepository: self.sessionRepository(),
                eventStream: self.foregroundEventStream(),
                worldSignals: self.worldSignals(),
                syncCoordinator: self.syncCoordinator()
            )
        }.singleton
    }

    var sessionReadyStore: Factory<DefaultSessionReadyStore> {
        onMainActor {
            DefaultSessionReadyStore(
                sessionStatusLiveStore: self.sessionStatusLiveStore(),
                eventStream: self.foregroundEventStream(),
                persistence: UserDefaultsSessionReadyPersistence()
            )
        }.singleton
    }

    var sessionLiveStore: Factory<DefaultSessionLiveStore> {
        onMainActor {
            let manager = self.activeConnectionManager()
            return DefaultSessionLiveStore(
                sessionRepository: self.sessionRepository(),
                eventStream: self.foregroundEventStream(),
                sessionCache: self.sessionCache(),
                worldSignals: self.worldSignals(),
                syncCoordinator: self.syncCoordinator(),
                capabilities: { manager.capabilities },
                connectionEpoch: { manager.connectionEpoch },
                onListFresh: { [prefetcher = self.transcriptPrefetcher()] directory, sessions, observed in
                    prefetcher.listRows(directory: directory, sessions: sessions, observed: observed)
                },
                loops: self.sessionListLoops()
            )
        }.singleton
    }

    /// The sessions Home lists, shared with MessageSync (transcript freshness, #1263).
    var sessionListLoops: Factory<SessionListLoopRegistry> {
        onMainActor { SessionListLoopRegistry() }.singleton
    }

    /// Warms up to three transcripts per foreground once Home lists are fresh (#1263).
    var transcriptPrefetcher: Factory<TranscriptPrefetcher> {
        onMainActor {
            let stream = self.foregroundEventStream()
            let path = self.deviceNetworkPath()
            let messageSync = self.messageSync()
            return TranscriptPrefetcher(
                coordinator: self.syncCoordinator(),
                worldSignals: self.worldSignals(),
                isHot: { TranscriptPrefetchPolicy.isHot(directory: $0, snapshot: stream.snapshot) },
                isConstrained: { path.isConstrained },
                prefetch: { session, directory in
                    try await messageSync.prefetchTail(session: session, directory: directory)
                }
            )
        }.singleton
    }

    var sessionViewReporter: Factory<DefaultSessionViewReporter> {
        onMainActor {
            let manager = self.activeConnectionManager()
            return DefaultSessionViewReporter(
                sessionRepository: self.sessionRepository(),
                sessionLiveStore: self.sessionLiveStore(),
                eventStream: self.foregroundEventStream(),
                capabilities: { manager.capabilities }
            )
        }.singleton
    }

    /// Push notifications (#1171). Unavailable in Debug, Lab and builds without a relay.
    var pushNotificationService: Factory<PushNotificationService> {
        onMainActor {
            let manager = self.activeConnectionManager()
            let service = PushNotificationService(
                messaging: PushMessagingFactory.make(),
                profileStore: self.connectionProfileStore(),
                probing: self.connectionProbing(),
                activeProfileID: { manager.currentProfile()?.id },
                focusedSessionID: { Container.shared.sessionViewReporter().focusedSession }
            )
            // Leaving a session posts what push held back while it was on screen (#1176).
            self.sessionViewReporter().onFocusLeft = { [weak service] _ in
                Task { await service?.releaseHeld() }
            }
            return service
        }.singleton
    }

    var projectionCaches: Factory<ProjectionCaches> {
        onMainActor {
            ProjectionCaches(
                sessionLiveStore: self.sessionLiveStore(),
                sessionStatusLiveStore: self.sessionStatusLiveStore(),
                permissionLiveStore: self.permissionLiveStore(),
                questionLiveStore: self.questionLiveStore(),
                sessionTodoLiveStore: self.sessionTodoLiveStore(),
                sessionReadyStore: self.sessionReadyStore(),
                messageRepository: self.messageRepository(),
                modelCatalogStore: self.modelCatalogStore(),
                sessionViewReporter: self.sessionViewReporter(),
                sideQuestionStore: self.sideQuestionStore()
            )
        }.singleton
    }

    var sideQuestionStore: Factory<SideQuestionStore> {
        onMainActor { SideQuestionStore(sessionRepository: self.sessionRepository()) }.singleton
    }

    var sessionContextRepository: Factory<any SessionContextRepository> {
        onMainActor {
            DefaultSessionContextRepository(
                sessionRepository: self.sessionRepository(),
                messageRepository: self.messageRepository(),
                modelRepository: self.modelRepository()
            )
        }.singleton
    }

    var appRootViewModel: Factory<AppRootViewModel> {
        onMainActor {
            AppRootViewModel(
                connectionProfileStore: self.connectionProfileStore(),
                activeConnectionManager: self.activeConnectionManager(),
                connectionSessionCoordinator: self.connectionSessionCoordinator(),
                worldSignals: self.worldSignals(),
                appOnboardingPreferences: AppOnboardingPreferences.shared,
                sessionChatDisplayPreferences: SessionChatDisplayPreferences.shared,
                homeDisplayPreferences: HomeDisplayPreferences.shared,
                supportPromptPreferences: SupportPromptPreferences.shared,
                newFeatures: NewFeatureStore.shared,
                whatsNew: WhatsNewStore.shared,
                makeHomeViewModel: { Container.shared.projectListHomeViewModel() }
            )
        }
    }

    var projectListHomeViewModel: Factory<ProjectListHomeViewModel> {
        onMainActor {
            ProjectListHomeViewModel(
                projectRepository: self.projectRepository(),
                filesystemRepository: self.filesystemRepository(),
                sessionRepository: self.sessionRepository(),
                messageRepository: self.messageRepository(),
                connectionProfileStore: self.connectionProfileStore(),
                activeConnectionManager: self.activeConnectionManager(),
                sessionLiveStore: self.sessionLiveStore(),
                sessionStatusLiveStore: self.sessionStatusLiveStore(),
                sessionReadyStore: self.sessionReadyStore(),
                connectionSessionCoordinator: self.connectionSessionCoordinator(),
                permissionLiveStore: self.permissionLiveStore(),
                questionLiveStore: self.questionLiveStore(),
                sessionCache: self.sessionCache(),
                liveUpdates: self.liveUpdates(),
                worktreeRepository: self.worktreeRepository(),
                foregroundEventStream: self.foregroundEventStream(),
                worktreeInventoryCache: self.worktreeInventoryCache(),
                homeWorktreesFeed: self.homeWorktreesFeed(),
                newSessionDraftStore: self.newSessionDraftStore()
            )
        }
    }

    /// New session drafts (#1004), one per Connection Profile, in memory for the app's life.
    var newSessionDraftStore: Factory<NewSessionDraftStore> {
        onMainActor { NewSessionDraftStore() }.singleton
    }

    var lastTurnReviewChangesStore: Factory<LastTurnReviewChangesStore> {
        onMainActor { LastTurnReviewChangesStore() }.singleton
    }

    var sessionChatViewModel: ParameterFactory<(sessionID: String, sessionTitle: String, worktree: String), SessionChatViewModel> {
        onMainActor {
            SessionChatViewModel(
                sessionID: $0.sessionID,
                sessionTitle: $0.sessionTitle,
                worktree: $0.worktree,
                messageRepository: self.messageRepository(),
                modelCatalogStore: self.modelCatalogStore(),
                commandRepository: self.commandRepository(),
                agentRepository: self.agentRepository(),
                sessionRepository: self.sessionRepository(),
                permissionLiveStore: self.permissionLiveStore(),
                questionLiveStore: self.questionLiveStore(),
                sessionTodoLiveStore: self.sessionTodoLiveStore(),
                sessionReadyStore: self.sessionReadyStore(),
                sessionViewReporter: self.sessionViewReporter(),
                sessionStatusLiveStore: self.sessionStatusLiveStore(),
                foregroundEventStream: self.foregroundEventStream(),
                sessionModelSelectionStore: self.sessionModelSelectionStore(),
                composerDraftStore: self.composerDraftStore(),
                activeConnectionManager: self.activeConnectionManager(),
                connectionProfileStore: self.connectionProfileStore(),
                newSessionModelSelectionResolver: NewSessionModelSelectionResolver(
                    store: self.sessionModelSelectionStore(),
                    modelCatalogStore: self.modelCatalogStore()
                ),
                liveUpdates: self.liveUpdates(),
                lastTurnReviewChangesStore: self.lastTurnReviewChangesStore(),
                sideQuestionStore: self.sideQuestionStore(),
                syncCoordinator: self.syncCoordinator(),
                mcpRepository: self.mcpRepository(),
                projectFilesRepository: self.projectFilesRepository(),
                attachmentUploadRepository: self.attachmentUploadRepository(),
                attachmentImageLoader: self.attachmentImageLoader(),
                worktreeRepository: self.worktreeRepository(),
                projectRepository: self.projectRepository(),
                worktreeInventoryCache: self.worktreeInventoryCache(),
                agentShellRepository: self.agentShellRepository(),
                newSessionDraftStore: self.newSessionDraftStore(),
                goalRepository: self.sessionGoalRepository(),
                modelPreferencesStore: self.modelPreferencesStore(),
                sessionJobRepository: self.sessionJobRepository()
            )
        }
    }

    var sessionContextViewModel: ParameterFactory<(sessionID: String, worktree: String), SessionContextViewModel> {
        onMainActor {
            SessionContextViewModel(
                sessionID: $0.sessionID,
                worktree: $0.worktree,
                repository: self.sessionContextRepository()
            )
        }
    }

    var feedbackSubmitter: Factory<any FeedbackSubmitter> {
        onMainActor { OpenCodeReleaseObservability.makeFeedbackSubmitter() }.singleton
    }

    var feedbackViewModel: ParameterFactory<(screen: FeedbackScreen, screenshot: Data?), FeedbackViewModel> {
        onMainActor {
            FeedbackViewModel(
                screen: $0.screen,
                capturedScreenshot: $0.screenshot,
                submitter: self.feedbackSubmitter(),
                metadataProvider: DefaultFeedbackMetadataProvider(
                    activeConnectionManager: self.activeConnectionManager()
                ),
                cooldownStore: UserDefaultsFeedbackCooldownStore(),
                logRedactor: { [manager = self.activeConnectionManager()] in
                    FeedbackLogRedactor(profile: manager.currentProfile())
                }
            )
        }
    }

    var terminalViewModel: ParameterFactory<(worktree: String, ptyId: String?), TerminalViewModel> {
        onMainActor {
            TerminalViewModel(
                worktree: $0.worktree,
                ptyId: $0.ptyId,
                repository: self.terminalRepository(),
                activeConnectionManager: self.activeConnectionManager(),
                socketClient: URLSessionTerminalSocketClient()
            )
        }
    }

    var archivedSessionsViewModel: Factory<ArchivedSessionsViewModel> {
        onMainActor {
            ArchivedSessionsViewModel(
                sessionRepository: self.sessionRepository(),
                eventStream: self.foregroundEventStream()
            )
        }
    }

    var terminalsCatalogViewModel: Factory<TerminalsCatalogViewModel> {
        onMainActor {
            TerminalsCatalogViewModel(
                repository: self.terminalRepository(),
                activeConnectionManager: self.activeConnectionManager(),
                connectionProfileStore: self.connectionProfileStore()
            )
        }
    }
}

extension Container {
    @MainActor
    static func makeAppRootViewModel() -> AppRootViewModel {
        shared.appRootViewModel()
    }

    @MainActor
    static func makeConnectionSetupViewModel(
        initialProfile: ConnectionProfile?,
        mode: ConnectionSetupMode = .first
    ) -> ConnectionSetupViewModel {
        ConnectionSetupViewModel(
            connectionProbeService: shared.connectionProbing(),
            connectionSessionCoordinator: shared.connectionSessionCoordinator(),
            pairingCodeRedeemer: PairingCodeRedeemer(),
            initialProfile: initialProfile,
            mode: mode
        )
    }

    @MainActor
    static func makeSessionChatViewModel(sessionID: String, sessionTitle: String, worktree: String) -> SessionChatViewModel {
        shared.sessionChatViewModel((sessionID: sessionID, sessionTitle: sessionTitle, worktree: worktree))
    }

    @MainActor
    static func makeSessionContextViewModel(sessionID: String, worktree: String) -> SessionContextViewModel {
        shared.sessionContextViewModel((sessionID: sessionID, worktree: worktree))
    }

    @MainActor
    static func makeFeedbackViewModel(screen: FeedbackScreen, screenshot: Data?) -> FeedbackViewModel {
        shared.feedbackViewModel((screen: screen, screenshot: screenshot))
    }

    @MainActor
    static func makeTerminalViewModel(worktree: String, ptyId: String? = nil) -> TerminalViewModel {
        shared.terminalViewModel((worktree: worktree, ptyId: ptyId))
    }

    /// Highlighter for Session Chat code fences: highlight-core (#872) in every build. The File
    /// Viewer keeps its own highlight-core session per open file (`HighlightCoreFileSession`).
    nonisolated static let codeHighlighter: any TextMateHighlighting = HighlightCoreHighlightingEngine.shared

    @MainActor
    static func makeFilesViewModel(worktree: String) -> FilesViewModel {
        FilesViewModel(worktree: worktree, repository: shared.projectFilesRepository())
    }

    @MainActor
    static func makeTerminalsCatalogViewModel() -> TerminalsCatalogViewModel {
        shared.terminalsCatalogViewModel()
    }

    static func makeArchivedSessionsViewModel() -> ArchivedSessionsViewModel {
        shared.archivedSessionsViewModel()
    }

    /// Uncommitted changes come from the session repository's VCS status (v1 `/vcs/status`,
    /// v2 `/api/vcs/status`); nil when the server could not tell.
    @MainActor
    static func makeWorktreesViewModel(feed: HomeWorktreesFeed) -> WorktreesViewModel {
        let sessions = shared.sessionRepository()
        let manager = shared.activeConnectionManager()
        return WorktreesViewModel(
            feed: feed,
            repository: shared.worktreeRepository(),
            changeCount: { directory in try? await sessions.getVcsStatus(directory: directory).count },
            serverProtocol: { manager.serverProtocol ?? manager.protocolHint() },
            profileID: { manager.currentProfile()?.id }
        )
    }

    /// One removed profile's Ready records, Recents removals and New session draft; nil is Clear All, which also
    /// drops Last Turn summaries and decoded attachment previews.
    @MainActor
    static func purgeProfileState(_ profile: ConnectionProfile?) {
        guard let profile else {
            shared.modelPreferencesStore().clearAll()
            shared.newSessionDraftStore().clearAll()
            shared.lastTurnReviewChangesStore().clearAll()
            AttachmentPreviewCache.shared.removeAll()
            return
        }
        shared.sessionReadyStore().forgetProfile(profileID: profile.id)
        shared.modelPreferencesStore().clear(identity: ModelSelectionConnectionIdentity(profile: profile))
        RecentsRemovalStore.forget(profile: profile)
        Task { await shared.pushNotificationService().forget(profile: profile) }
        if let key = WorktreeInventoryCache.serverKey(profile: profile, fallbackBaseURL: profile.baseURL) {
            shared.worktreeInventoryCache().remove(server: key)
        }
        shared.newSessionDraftStore().clear(
            profile: NewSessionDraftStore.key(for: profile),
            discardingAttachments: true
        )
    }

    @MainActor
    static func clearAllData() {
        Task { @MainActor in
            // Before the credentials go: each server is told to stop pushing to this phone.
            await shared.pushNotificationService().forgetAll()
            await shared.connectionSessionCoordinator().clearConnectionData()
            await shared.sessionCache().clearAll()
            await purgeServerHealth(profileID: nil)
            shared.newSessionDraftStore().clearAll()
            ThemeManager.shared.clearAll()
            HomeDisplayPreferences.shared.clear()
            SupportPromptPreferences.shared.clear()
            AppearancePreferences.shared.clear()
            AnalyticsConsentPreferences.shared.clear()
            // Apply the reset default to Crashlytics and Analytics collection now, not at next launch.
            OpenCodeReleaseObservability.setProductAnalyticsConsented(
                AnalyticsConsentPreferences.shared.productAnalyticsConsented
            )
            AppLockPreferences.shared.clear()
            AppOnboardingPreferences.shared.clear()
            PerformanceOverlayPreferences.shared.clear()
            DeveloperToolsPreferences.shared.clear()
            // Downloaded speech models and the "I speak" choice (#1347).
            await SpeechModelsStore.shared.clearAll()
            await codeHighlighter.trim(.critical)
            SessionChatDisplayPreferences.shared.clear()
            // A wipe is a fresh install: settle the timeline and the Recents promo now, so the
            // update-only picker never shows and the promo waits for Home to load again.
            SessionChatDisplayPreferences.shared.resolveTimelineForInstall(existingInstall: false)
            HomeDisplayPreferences.shared.resolveRecentsPromo(existingInstall: false)
            SupportPromptPreferences.shared.resolve(existingInstall: false)
            SplitPanePreferences.shared.clear()
            FeatureFlags.shared.clearOverrides()
            MessageContentPreparer.shared.clearDocumentCache()
            BlockDecorationCache.shared.clear()
            DiagnosticLogBuffer.shared.clear()
        }
    }

    /// Deletes Server Health records for one profile, or for all when `profileID` is nil, and
    /// drops what the monitor cached for them.
    @MainActor
    static func purgeServerHealth(profileID: String?) async {
        let store = shared.serverHealthStore()
        if let profileID {
            await store.purge(profileID: profileID)
        } else {
            await store.purgeAll()
        }
        shared.serverHealthMonitor().forget(profileID: profileID)
    }

    @MainActor
    static func makeServerHealthViewModel(route: ServerHealthRoute) -> ServerHealthViewModel {
        ServerHealthViewModel(
            route: route,
            monitor: shared.serverHealthMonitor(),
            store: shared.serverHealthStore()
        )
    }

    @MainActor
    static func refreshSessionCacheSizeLabel() async -> String {
        let bytes = await shared.sessionCache().estimatedSizeBytes()
        return SessionCacheSizeFormatter.format(bytes: bytes)
    }

    @MainActor
    static func clearSessionCache() async {
        shared.projectionCaches().clearAll()
        await shared.sessionCache().clearAll()
    }
}

nonisolated extension MessageContentPreparer {
    /// The app's preparer, coloring code fences with the Session Chat highlighter.
    static let shared = MessageContentPreparer(textMateEngine: Container.codeHighlighter)
}
