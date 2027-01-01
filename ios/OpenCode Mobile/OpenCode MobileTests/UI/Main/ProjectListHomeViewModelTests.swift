import Foundation
import Testing
@testable import OpenCode_Mobile

@MainActor
struct ProjectListHomeViewModelTests {
    @Test func pullToRefresh_keepsRefreshingUntilLiveStoreCatchUpFinishes() async {
        let sessions = [
            Session(id: "1", title: "Alpha", slug: nil, projectID: nil, directory: "/repo", parentID: nil, updatedAtEpochMs: 1),
        ]
        let sessionRepository = FakeSessionRepository(sessions: sessions)
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            sessionRepository: sessionRepository,
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/repo"])
        )
        await viewModel.refresh()
        let loaded = await waitUntil {
            if case let .loaded(sections, _, _, _) = viewModel.uiState.content {
                return sections.first?.allSessions.isEmpty == false
            }
            return false
        }
        #expect(loaded)

        sessionRepository.holdNextListSessions()
        let refreshTask = Task { await viewModel.pullToRefresh() }
        let blocked = await waitUntil {
            viewModel.uiState.isRefreshing && sessionRepository.isListBlocked
        }
        #expect(blocked)
        sessionRepository.resumeListSessions()
        await refreshTask.value
        #expect(!viewModel.uiState.isRefreshing)
    }

    @Test func catchUpChrome_doesNotDriveHomePullToRefresh() async {
        let sessions = [
            Session(id: "1", title: "Alpha", slug: nil, projectID: nil, directory: "/repo", parentID: nil, updatedAtEpochMs: 1),
        ]
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            sessionRepository: FakeSessionRepository(sessions: sessions),
            messageRepository: FakeMessageRepository(catchUpChrome: true),
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/repo"])
        )
        await viewModel.refresh()
        let loaded = await waitUntil {
            if case let .loaded(sections, _, _, _) = viewModel.uiState.content {
                return sections.first?.allSessions.isEmpty == false
            }
            return false
        }
        #expect(loaded)
        #expect(!viewModel.uiState.isRefreshing)
    }

    @Test func pullToRefresh_recoversFromAStalledCatchUp_andStillWorksAfterwards() async {
        let sessions = [
            Session(id: "1", title: "Alpha", slug: nil, projectID: nil, directory: "/repo", parentID: nil, updatedAtEpochMs: 1),
        ]
        let sessionRepository = FakeSessionRepository(sessions: sessions)
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            sessionRepository: sessionRepository,
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/repo"]),
            invalidationAckTimeoutMs: 400
        )
        await viewModel.refresh()
        let loaded = await waitUntil {
            if case let .loaded(sections, _, _, _) = viewModel.uiState.content {
                return sections.first?.allSessions.isEmpty == false
            }
            return false
        }
        #expect(loaded)

        sessionRepository.holdNextListSessions()
        let refreshTask = Task { await viewModel.pullToRefresh() }
        let blocked = await waitUntil {
            viewModel.uiState.isRefreshing && sessionRepository.isListBlocked
        }
        #expect(blocked)

        let released = await waitUntil { !viewModel.uiState.isRefreshing }
        #expect(
            released,
            "the spinner must drop once the ack ceiling passes; a never-acked invalidate leaves isRefreshing latched true forever"
        )
        refreshTask.cancel()

        sessionRepository.resumeListSessions()
        let settled = await waitUntil { !sessionRepository.isListBlocked }
        #expect(settled)
        let callsBefore = sessionRepository.listCallCount
        await viewModel.pullToRefresh()
        let refetched = await waitUntil {
            sessionRepository.listCallCount > callsBefore
        }
        #expect(
            refetched,
            "a later pull-to-refresh must still reach the server; the isRefreshing guard makes a lost ack a permanent no-op"
        )
        #expect(!viewModel.uiState.isRefreshing)
    }

    @Test func refresh_probeFailed() async {
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(shouldFailProbe: true)
        )
        await viewModel.refresh()
        guard case .probeFailed = viewModel.uiState.content else {
            Issue.record("Expected probeFailed")
            return
        }
    }

    @Test func emptyHome_waitsOnTheAddressCheckBeforeShowingUnreachable() async throws {
        let profile = ConnectionProfile(
            baseURL: "http://127.0.0.1:4096/",
            serverURLs: ["http://127.0.0.1:4096/", "http://192.168.1.2:4096/"],
            username: "opencode",
            password: ""
        )
        let probe = HeldProbe()
        var coordinator: ConnectionSessionCoordinator?
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(shouldFailProbe: true),
            connectionProfileStore: FakeConnectionProfileStore(activeProfile: profile),
            connectionProbing: probe,
            initialProfile: profile,
            onCoordinator: { coordinator = $0 }
        )
        await viewModel.refresh()
        guard case .probeFailed = viewModel.uiState.content else {
            Issue.record("Expected probeFailed before the save")
            return
        }

        probe.hold()
        // A switch reloads Home before the saved addresses are checked; its probe fails meanwhile.
        let switching = Task { await coordinator?.switchProfile(id: profile.id) }
        #expect(await eventually { if case .empty = viewModel.uiState.content { true } else { false } })
        try await Task.sleep(for: .milliseconds(100))
        guard case .empty = viewModel.uiState.content else {
            Issue.record("Expected empty while the address check runs, got \(viewModel.uiState.content)")
            return
        }

        probe.release()
        await switching.value
        #expect(await eventually { if case .probeFailed = viewModel.uiState.content { true } else { false } })
    }

    @Test func olderLoadThatFinishesLateDoesNotPaintOverTheNewerOne() async {
        let store = FakeConnectionProfileStore(initial: ["/old"])
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            connectionProfileStore: store
        )
        let gate = store.holdNextWorktreeRead()
        let older = Task { await viewModel.refresh() }
        await gate.reached.wait()

        await store.setAddedWorktrees(serverBaseURL: "http://127.0.0.1:4096/", worktrees: ["/new"])
        await viewModel.refresh()
        gate.release.fire()
        await older.value

        guard case let .loaded(sections, _, _, _) = viewModel.uiState.content else {
            Issue.record("Expected loaded content")
            return
        }
        #expect(sections.map(\.worktree) == ["/new"])
    }

    @Test func refresh_staysEmpty_whenNoAddedProjects() async {
        let store = FakeConnectionProfileStore()
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(bootWorktree: "/boot"),
            connectionProfileStore: store
        )
        await viewModel.refresh()
        #expect(await store.addedWorktrees(serverBaseURL: "http://127.0.0.1:4096/").isEmpty)
        guard case .empty = viewModel.uiState.content else {
            Issue.record("Expected empty without auto-seeded projects")
            return
        }
    }

    @Test func refresh_loadsTheNewestWindowOfRootSessions() async {
        let sessions = (1 ... 60).map {
            Session(id: "\($0)", title: "S\($0)", slug: nil, projectID: nil, directory: "/repo", parentID: nil, updatedAtEpochMs: Int64($0))
        }
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            sessionRepository: FakeSessionRepository(sessions: sessions),
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/repo"])
        )
        await viewModel.refresh()
        // Disk-first paints empty cache immediately; wait for live SWR to fill sections.
        let populated = await waitUntil {
            if case let .loaded(sections, _, _, _) = viewModel.uiState.content {
                return sections.first?.allSessions.count == HomeSessionPaging.pageSize
            }
            return false
        }
        #expect(populated)
        guard case let .loaded(sections, _, _, _) = viewModel.uiState.content else {
            Issue.record("Expected loaded")
            return
        }
        #expect(sections.first?.allSessions.first?.id == "60")
        #expect(sections.first?.allSessions.last?.id == "11")
        #expect(sections.first?.hasMoreSessions == true)
        #expect(sections.first?.oldestWindowUpdatedAtEpochMs == 11)
    }

    @Test func refresh_excludesArchivedSessionsFromActiveLists() async {
        let sessions = [
            Session(id: "active", title: "Active", slug: nil, projectID: nil, directory: "/repo", parentID: nil, updatedAtEpochMs: 2),
            Session(
                id: "archived",
                title: "Archived",
                slug: nil,
                projectID: nil,
                directory: "/repo",
                parentID: nil,
                updatedAtEpochMs: 3,
                archivedAtEpochMs: 1
            ),
        ]
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            sessionRepository: FakeSessionRepository(sessions: sessions),
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/repo"])
        )
        await viewModel.refresh()
        let populated = await waitUntil {
            if case let .loaded(sections, _, _, _) = viewModel.uiState.content {
                return sections.first?.allSessions.map(\.id) == ["active"]
            }
            return false
        }
        #expect(populated)
        guard case let .loaded(sections, _, _, _) = viewModel.uiState.content else {
            Issue.record("Expected loaded")
            return
        }
        #expect(sections.first?.allSessions.map(\.id) == ["active"])
        #expect(sections.first?.allSessions.count == 1)
    }

    @Test func refresh_preservesAddedWorktreeOrder() async {
        let viewModel = makeViewModel(
            projectRepository: SlowFirstProjectRepository(),
            sessionRepository: SlowFirstSessionRepository(),
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/slow", "/fast"])
        )
        await viewModel.refresh()
        guard case let .loaded(sections, _, _, _) = viewModel.uiState.content else {
            Issue.record("Expected loaded")
            return
        }
        #expect(sections.map(\.worktree) == ["/slow", "/fast"])
    }

    @Test func addProject_addsNewWorktree() async {
        let store = FakeConnectionProfileStore(initial: ["/one"])
        let projectRepository = FakeProjectRepository(projects: [
            Project(id: "two", worktree: "/two", displayName: "two"),
        ])
        let viewModel = makeViewModel(
            projectRepository: projectRepository,
            connectionProfileStore: store
        )
        await viewModel.refresh()
        await viewModel.addProject(worktree: "/two")
        guard case let .loaded(sections, _, _, _) = viewModel.uiState.content else {
            Issue.record("Expected loaded")
            return
        }
        #expect(sections.map(\.worktree).contains("/two"))
        #expect(await store.addedWorktrees(serverBaseURL: "http://127.0.0.1:4096/").contains("/two"))
        #expect(viewModel.uiState.pendingScopeRequest?.filterID == "/two")
        #expect((viewModel.uiState.pendingScopeRequest?.overridesAll ?? false))
        viewModel.consumePendingSelectedFilter()
        #expect(!(viewModel.uiState.pendingScopeRequest?.overridesAll ?? false))
    }

    @Test func addProject_alreadyAdded_selectsWorktree() async {
        let store = FakeConnectionProfileStore(initial: ["/one", "/two"])
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            connectionProfileStore: store
        )
        await viewModel.refresh()
        await viewModel.addProject(worktree: "/two")
        #expect(viewModel.uiState.pendingScopeRequest?.filterID == "/two")
        // Already on home: the scope only moves when a single project is shown, not from All.
        #expect(!(viewModel.uiState.pendingScopeRequest?.overridesAll ?? false))
        #expect(viewModel.uiState.projectLoadStates["/two"] == nil)
        #expect(viewModel.uiState.snackbar?.text == "\"two\" is already on home")
        #expect(await store.addedWorktrees(serverBaseURL: "http://127.0.0.1:4096/") == ["/one", "/two"])
    }

    @Test func reorderProjects_reordersSectionsAndPersistsOrder() async {
        let store = FakeConnectionProfileStore(initial: ["/one", "/two", "/three"])
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            connectionProfileStore: store
        )
        await viewModel.refresh()

        viewModel.reorderProjects(worktrees: ["/three", "/one", "/two"])

        guard case let .loaded(sections, _, _, _) = viewModel.uiState.content else {
            Issue.record("Expected loaded")
            return
        }
        #expect(sections.map(\.worktree) == ["/three", "/one", "/two"])
        await viewModel.projectOrderPersistence?.value
        #expect(await store.addedWorktrees(serverBaseURL: "http://127.0.0.1:4096/") == ["/three", "/one", "/two"])
    }

    @Test func reorderProjects_ignoresOrdersThatChangeTheProjectSet() async {
        let store = FakeConnectionProfileStore(initial: ["/one", "/two"])
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            connectionProfileStore: store
        )
        await viewModel.refresh()

        viewModel.reorderProjects(worktrees: ["/two"])
        viewModel.reorderProjects(worktrees: ["/two", "/one", "/extra"])
        viewModel.reorderProjects(worktrees: ["/one", "/two"])

        guard case let .loaded(sections, _, _, _) = viewModel.uiState.content else {
            Issue.record("Expected loaded")
            return
        }
        #expect(sections.map(\.worktree) == ["/one", "/two"])
        #expect(viewModel.projectOrderPersistence == nil)
        #expect(await store.addedWorktrees(serverBaseURL: "http://127.0.0.1:4096/") == ["/one", "/two"])
    }

    @Test func requestRemoveProject_setsPendingRemoval() async {
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/one", "/two"])
        )
        await viewModel.refresh()
        viewModel.requestRemoveProject(worktree: "/one")
        #expect(viewModel.uiState.pendingProjectRemoval?.worktree == "/one")
        #expect(viewModel.uiState.pendingProjectRemoval?.displayName == "one")
    }

    @Test func dismissProjectRemoval_clearsPending() async {
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/one"])
        )
        await viewModel.refresh()
        viewModel.requestRemoveProject(worktree: "/one")
        viewModel.dismissProjectRemoval()
        #expect(viewModel.uiState.pendingProjectRemoval == nil)
    }

    @Test func confirmRemoveProject_dropsWorktreeAndShowsSnackbar() async {
        let store = FakeConnectionProfileStore(initial: ["/one", "/two"])
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            connectionProfileStore: store
        )
        await viewModel.refresh()
        viewModel.requestRemoveProject(worktree: "/one")
        await viewModel.confirmRemoveProject()

        #expect(await store.addedWorktrees(serverBaseURL: "http://127.0.0.1:4096/") == ["/two"])
        #expect(viewModel.uiState.pendingProjectRemoval == nil)
        guard case let .loaded(sections, _, _, _) = viewModel.uiState.content else {
            Issue.record("Expected loaded")
            return
        }
        #expect(sections.map(\.worktree) == ["/two"])
        #expect(viewModel.uiState.snackbar?.text == "Removed \"one\" from home")

        viewModel.consumeProjectRemovalSnackbar()
        #expect(viewModel.uiState.snackbar == nil)
    }

    @Test func worktreesOfOneRepositoryShowAsOneProject() async {
        let store = FakeConnectionProfileStore(initial: ["/repo", "/other", "/repo-wt"])
        let repo = Project(id: "prj_repo", worktree: "/repo", displayName: "repo", isRepository: true)
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(
                projectsByDirectory: ["/repo": repo, "/repo-wt": repo]
            ),
            connectionProfileStore: store
        )
        await viewModel.refresh()

        let merged = await waitUntil { viewModel.uiState.projects.count == 2 }
        #expect(merged)
        #expect(viewModel.uiState.projects.map(\.key) == ["prj_repo", "prj:/other"])
        #expect(viewModel.uiState.projects.first?.memberPaths == ["/repo", "/repo-wt"])
        #expect(viewModel.uiState.projects.first?.worktrees.map(\.directory) == ["/repo", "/repo-wt"])
    }

    @Test func cachedPaintKeepsTheProjectKeyTheServerResolves() async {
        // The project key is the single-project scope id; a key that changes when the server
        // resolves the path swaps the whole list on the next launch.
        let cache = DefaultSessionCache(
            store: InMemorySessionCacheStore(),
            connectionIdProvider: { "profile-1" },
            debounceMilliseconds: 0,
            activityDebounceMilliseconds: 0
        )
        let repo = Project(id: "prj_repo", worktree: "/repo", displayName: "repo", isRepository: true)
        let live = makeViewModel(
            projectRepository: FakeProjectRepository(projectsByDirectory: ["/repo": repo]),
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/repo"]),
            worktreeRepository: ScriptedWorktreeRepository(loads: [.loaded(directories: ["/repo"], listsSessions: false)]),
            sessionCache: cache
        )
        await live.refresh()
        #expect(await waitUntil { live.uiState.projects.map(\.key) == ["prj_repo"] })
        var remembered: HomeProjectResolution?
        let deadline = ContinuousClock.now + TestWait.backstop
        while remembered == nil, ContinuousClock.now < deadline {
            remembered = await cache.seedProjectResolution(worktree: "/repo", connectionID: nil)
            if remembered == nil { try? await Task.sleep(for: .milliseconds(10)) }
        }
        #expect(remembered?.id == "prj_repo")
        await cache.rememberSessions(worktree: "/repo", sessions: [
            Session(id: "s1", title: "Cached", slug: nil, projectID: nil, directory: "/repo", parentID: nil, updatedAtEpochMs: 1),
        ])

        // Next launch: the server has not resolved the path yet.
        let cold = makeViewModel(
            projectRepository: FakeProjectRepository(failingDirectories: ["/repo"]),
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/repo"]),
            sessionCache: cache
        )
        await cold.refresh()
        guard case let .loaded(sections, _, _, _) = cold.uiState.content else {
            Issue.record("Expected the cached paint")
            return
        }
        #expect(cold.uiState.projects.map(\.key) == ["prj_repo"])
        let rows = sections.crossProjectSessionListSessions(projects: cold.uiState.projects)
        #expect(rows.map(\.id) == ["s1"])
        #expect(rows.map(\.worktree) == ["prj_repo"])
    }

    @Test func cachedPaintKeepsTheWorktreeLabelsTheLiveLoadShows() async {
        // Without the remembered worktrees a cold Home paints every row unlabeled, then relabels
        // every row when the inventory lands: the whole list looks reloaded.
        let cache = DefaultSessionCache(
            store: InMemorySessionCacheStore(),
            connectionIdProvider: { "profile-1" },
            debounceMilliseconds: 0,
            activityDebounceMilliseconds: 0
        )
        let repo = Project(id: "prj_repo", worktree: "/repo", displayName: "repo", isRepository: true)
        let sessions = [
            Session(id: "s-tax", title: "Tax", slug: nil, projectID: nil, directory: "/wt/tax", parentID: nil, updatedAtEpochMs: 2),
            Session(id: "s-main", title: "Main", slug: nil, projectID: nil, directory: "/repo", parentID: nil, updatedAtEpochMs: 1),
        ]
        let liveSessions = FakeSessionRepository(sessions: sessions)
        liveSessions.vcsInfo = { directory in
            VcsInfo(currentBranch: directory == "/repo" ? "main" : "feature/tax-rounding", defaultBranch: "main")
        }
        let live = makeViewModel(
            projectRepository: FakeProjectRepository(projectsByDirectory: ["/repo": repo]),
            sessionRepository: liveSessions,
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/repo"]),
            worktreeRepository: ScriptedWorktreeRepository(loads: [.loaded(directories: ["/repo", "/wt/tax"], listsSessions: false)]),
            branchRetryDelays: [.zero],
            sessionCache: cache
        )
        await live.refresh()
        #expect(await waitUntil { homeSession(live, id: "s-tax") != nil && live.uiState.projects.first?.worktrees.count == 2 })
        showHomeRowsOnScreen(live)
        let expectedLayout = HomeWorktreeLayout(
            directories: ["/repo", "/wt/tax"],
            branches: ["/repo": "main", "/wt/tax": "feature/tax-rounding"]
        )
        var remembered: HomeWorktreeLayout?
        let deadline = ContinuousClock.now + TestWait.backstop
        while remembered != expectedLayout, ContinuousClock.now < deadline {
            remembered = await cache.seedWorktreeLayout(worktree: "/repo", connectionID: nil)
            if remembered != expectedLayout { try? await Task.sleep(for: .milliseconds(10)) }
        }
        #expect(remembered == expectedLayout)
        await cache.rememberSessions(worktree: "/repo", sessions: sessions)

        // Next launch: neither the worktree list nor the branches answer yet.
        let coldSessions = FakeSessionRepository(sessions: sessions)
        coldSessions.vcsInfo = { _ in throw SessionError.transport("offline") }
        let cold = makeViewModel(
            projectRepository: FakeProjectRepository(failingDirectories: ["/repo"]),
            sessionRepository: coldSessions,
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/repo"]),
            worktreeRepository: ScriptedWorktreeRepository(loads: [.failed]),
            branchRetryDelays: [],
            sessionCache: cache
        )
        await cold.refresh()
        guard case let .loaded(sections, _, _, _) = cold.uiState.content else {
            Issue.record("Expected the cached paint")
            return
        }
        #expect(cold.uiState.projects.first?.worktrees.map(\.directory) == ["/repo", "/wt/tax"])
        #expect(cold.uiState.projects.first?.worktrees.map(\.branch) == ["main", "feature/tax-rounding"])
        #expect(sections.first?.worktreeInventory == .loaded(["/repo", "/wt/tax"]))
        let rows = sections.crossProjectSessionListSessions(projects: cold.uiState.projects)
        #expect(rows.first { $0.id == "s-tax" }?.location?.parts == [.branch("feature/tax-rounding"), .text("tax")])
    }

    @Test func aSwitchThatDoesNotStickDropsTheOtherServersProjects() async {
        // Both servers have the same path saved, resolved to different projects.
        let store = InMemorySessionCacheStore()
        func cache(_ profileID: String) -> DefaultSessionCache {
            DefaultSessionCache(
                store: store,
                connectionIdProvider: { profileID },
                debounceMilliseconds: 0,
                activityDebounceMilliseconds: 0
            )
        }
        func remembered(_ profileID: String) async -> String? {
            let deadline = ContinuousClock.now + TestWait.backstop
            while ContinuousClock.now < deadline {
                if let found = await cache(profileID).seedProjectResolution(worktree: "/repo", connectionID: nil) {
                    return found.id
                }
                try? await Task.sleep(for: .milliseconds(10))
            }
            return nil
        }
        let activeCache = cache("profile-active")
        activeCache.rememberProjectResolution(
            worktree: "/repo",
            resolution: HomeProjectResolution(id: "prj_active", canonical: "/repo", isRepository: true)
        )
        let otherCache = cache("profile-other")
        otherCache.rememberProjectResolution(
            worktree: "/repo",
            resolution: HomeProjectResolution(id: "prj_other", canonical: "/repo", isRepository: true)
        )
        #expect(await remembered("profile-active") == "prj_active")
        #expect(await remembered("profile-other") == "prj_other")

        var active = ConnectionProfile(baseURL: "http://127.0.0.1:4096/", username: "opencode", password: "")
        active.id = "profile-active"
        var other = ConnectionProfile(baseURL: "http://192.168.1.2:4096/", username: "opencode", password: "")
        other.id = "profile-other"
        // The store never applies the pick, so the switch does not stick.
        let profileStore = FakeConnectionProfileStore(
            initial: ["/repo"],
            activeProfile: active,
            profiles: [active, other]
        )
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(failingDirectories: ["/repo"]),
            connectionProfileStore: profileStore,
            sessionCache: activeCache,
            initialProfile: active
        )
        await viewModel.refresh()
        #expect(viewModel.uiState.projects.map(\.key) == ["prj_active"])
        await viewModel.refreshServersChrome()

        // The switch is still in flight while the other server's cached projects paint.
        profileStore.holdApply()
        viewModel.switchProfile(id: other.id)
        #expect(await eventually { viewModel.uiState.projects.map(\.key) == ["prj_other"] })
        profileStore.releaseApply()
        #expect(await eventually { viewModel.uiState.servers.active?.id == active.id })
        #expect(await eventually { viewModel.uiState.projects.map(\.key) == ["prj_active"] })
    }

    @Test func aSwitchPaintsTheTargetsTitleAndRecentsRemovalsWithItsCachedRows() async {
        // Both servers have the same path saved; the other one has cached sessions, one of them
        // removed from Recents.
        let store = InMemorySessionCacheStore()
        func cache(_ profileID: String) -> DefaultSessionCache {
            DefaultSessionCache(
                store: store,
                connectionIdProvider: { profileID },
                debounceMilliseconds: 0,
                activityDebounceMilliseconds: 0
            )
        }
        let now: Int64 = 10_000_000
        func session(_ id: String) -> Session {
            Session(id: id, title: id, slug: nil, projectID: nil, directory: "/repo", parentID: nil, updatedAtEpochMs: now - 60000)
        }
        // o1 finished a run nobody opened (v2 read state).
        var unreadFinish = session("o1")
        unreadFinish.idleAtEpochMs = now - 90000
        await cache("profile-other").rememberSessions(worktree: "/repo", sessions: [unreadFinish, session("o2")])
        var seeded = false
        let deadline = ContinuousClock.now + TestWait.backstop
        while !seeded, ContinuousClock.now < deadline {
            seeded = await cache("profile-other").seedSessions(worktree: "/repo", connectionID: "profile-other")?.count == 2
            if !seeded { try? await Task.sleep(for: .milliseconds(10)) }
        }
        #expect(seeded)
        let persistence = InMemoryRecentsRemovalPersistence()
        persistence.save([RecentsRemoval(sessionId: "o2", updatedAtMs: now - 60000, removedAtMs: now - 30000)], profileKey: "profile-other")

        var active = ConnectionProfile(baseURL: "http://127.0.0.1:4096/", username: "opencode", password: "")
        active.id = "profile-active"
        var other = ConnectionProfile(baseURL: "http://192.168.1.2:4096/", username: "opencode", password: "")
        other.id = "profile-other"
        other.serverProtocol = .v2
        let profileStore = FakeConnectionProfileStore(
            initial: ["/repo"],
            activeProfile: active,
            profiles: [active, other]
        )
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            connectionProfileStore: profileStore,
            sessionCache: cache("profile-active"),
            initialProfile: active,
            recentsRemovalStore: RecentsRemovalStore(persistence: persistence),
            nowEpochMs: { now }
        )
        await viewModel.refresh()
        await viewModel.refreshServersChrome()

        // The cached paint lands while the server still binds (about 100 ms on a device).
        profileStore.holdApply()
        viewModel.switchProfile(id: other.id)
        // The title stays until the target's rows paint, then both change in one step.
        #expect(viewModel.uiState.servers.active?.id == active.id)
        #expect(viewModel.uiState.servers.sheetVisible == false)
        #expect(await eventually { homeSession(viewModel, id: "o1") != nil })
        #expect(viewModel.uiState.servers.active?.id == other.id)
        #expect(viewModel.uiState.recentsRemovals["o2"] != nil)
        // Done from the cached read state, so Recent keeps o1 from this first frame.
        #expect(homeSession(viewModel, id: "o1")?.unreadOutcome == .succeeded)
        profileStore.releaseApply()
    }

    @Test func aSwitchPaintsSessionsRunningAgainAsRunningNotTheirLastDone() async {
        let store = InMemorySessionCacheStore()
        func cache(_ profileID: String) -> DefaultSessionCache {
            DefaultSessionCache(
                store: store,
                connectionIdProvider: { profileID },
                debounceMilliseconds: 0,
                activityDebounceMilliseconds: 0
            )
        }
        // All three finished a run nobody opened. "own" runs again; "parent" waits on a busy sub-agent.
        let sessions = ["own", "parent", "done"].map { id in
            var session = Session(id: id, title: id, slug: nil, projectID: nil, directory: "/repo", parentID: nil, updatedAtEpochMs: 1)
            session.idleAtEpochMs = 100
            return session
        }
        let now = Int64(Date().timeIntervalSince1970 * 1000)
        let otherCache = cache("profile-other")
        await otherCache.rememberSessions(worktree: "/repo", sessions: sessions)
        await otherCache.rememberActivity(directory: "/repo", entries: ["own", "child"].map {
            SessionActivityCacheEntry(sessionId: $0, activity: .running, observedAtMs: now)
        })
        otherCache.rememberBusyRoots(worktree: "/repo", roots: ["child": "parent"])
        var remembered: [String: String]?
        let deadline = ContinuousClock.now + TestWait.backstop
        while remembered == nil, ContinuousClock.now < deadline {
            remembered = await otherCache.seedBusyRoots(worktree: "/repo", connectionID: nil)
            if remembered == nil { try? await Task.sleep(for: .milliseconds(10)) }
        }
        #expect(remembered == ["child": "parent"])

        var active = ConnectionProfile(baseURL: "http://127.0.0.1:4096/", username: "opencode", password: "")
        active.id = "profile-active"
        var other = ConnectionProfile(baseURL: "http://192.168.1.2:4096/", username: "opencode", password: "")
        other.id = "profile-other"
        other.serverProtocol = .v2
        let profileStore = FakeConnectionProfileStore(
            initial: ["/repo"],
            activeProfile: active,
            profiles: [active, other]
        )
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            connectionProfileStore: profileStore,
            sessionCache: cache("profile-active"),
            initialProfile: active
        )
        await viewModel.refresh()
        await viewModel.refreshServersChrome()

        // The cached paint, before the server binds.
        profileStore.holdApply()
        viewModel.switchProfile(id: other.id)
        #expect(await eventually { homeSession(viewModel, id: "own") != nil })
        #expect(homeSession(viewModel, id: "own")?.sessionListStatus() == .running)
        #expect(homeSession(viewModel, id: "parent")?.sessionListStatus() == .running)
        #expect(homeSession(viewModel, id: "done")?.sessionListStatus() == .done)
        profileStore.releaseApply()
    }

    @Test func aSwitchAppliesTheServerOnlyAfterASlowCachedPaint() async {
        var active = ConnectionProfile(baseURL: "http://127.0.0.1:4096/", username: "opencode", password: "")
        active.id = "profile-active"
        var other = ConnectionProfile(baseURL: "http://192.168.1.2:4096/", username: "opencode", password: "")
        other.id = "profile-other"
        let profileStore = FakeConnectionProfileStore(
            initial: ["/repo"],
            activeProfile: active,
            profiles: [active, other]
        )
        let cache = SlowSwitchPaintCache(sessions: [
            Session(id: "o1", title: "o1", slug: nil, projectID: nil, directory: "/repo", parentID: nil, updatedAtEpochMs: 1),
        ])
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            connectionProfileStore: profileStore,
            sessionCache: cache,
            initialProfile: active
        )
        await viewModel.refresh()
        await viewModel.refreshServersChrome()

        // Held so the switch, once it applies, does not fall back before the checks.
        profileStore.holdApply()
        viewModel.switchProfile(id: other.id)
        try? await Task.sleep(for: .milliseconds(200))
        // The cache read is still running: nothing moved, and the switch has not applied the server.
        #expect(viewModel.uiState.servers.active?.id == active.id)
        #expect(homeSession(viewModel, id: "o1") == nil)
        #expect(!profileStore.applyStarted)

        cache.open()
        #expect(await eventually { homeSession(viewModel, id: "o1") != nil })
        #expect(viewModel.uiState.servers.active?.id == other.id)
        #expect(await eventually { profileStore.applyStarted })
        profileStore.releaseApply()
    }

    @Test func branchesOfWorktreesFoundAfterTheRefreshShowWithoutAPullToRefresh() async {
        // v2: the first inventory knows only the main checkout; the next one (after
        // POST /api/worktree/refresh) adds two worktrees while branch loads are still in flight.
        let worktrees = ScriptedWorktreeRepository(loads: [
            .loaded(directories: ["/repo"], listsSessions: false),
            .loaded(directories: ["/repo", "/wt/tax", "/wt/export"], listsSessions: false),
        ])
        let vcs = GatedVcs(
            branches: ["/repo": "main", "/wt/tax": "feature/tax-rounding", "/wt/export": "feature/export"],
            // The first ask for the main checkout is cancelled when the REST pool is replaced.
            failFirstCallFor: ["/repo"]
        )
        let sessionRepository = FakeSessionRepository(sessions: [
            Session(id: "s-tax", title: "Tax", slug: nil, projectID: nil, directory: "/wt/tax", parentID: nil, updatedAtEpochMs: 2),
            Session(id: "s-main", title: "Main", slug: nil, projectID: nil, directory: "/repo", parentID: nil, updatedAtEpochMs: 1),
        ])
        sessionRepository.vcsInfo = { directory in try await vcs.info(directory) }
        let repo = Project(id: "prj_repo", worktree: "/repo", displayName: "repo", isRepository: true)
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(projectsByDirectory: ["/repo": repo]),
            sessionRepository: sessionRepository,
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/repo"]),
            worktreeRepository: worktrees,
            branchRetryDelays: [.zero]
        )

        await viewModel.refresh()
        #expect(await waitUntil { vcs.waitingDirectories == ["/repo"] })
        // Home reloads (the inventory grows) while the first branch load is still waiting.
        await viewModel.refresh()
        #expect(await waitUntil { viewModel.uiState.projects.first?.worktrees.count == 3 })
        #expect(await waitUntil { homeSession(viewModel, id: "s-tax") != nil })
        // The list shows the two rows; nothing shows /wt/export, so it is never asked (#1124).
        showHomeRowsOnScreen(viewModel)
        #expect(await waitUntil { Set(vcs.waitingDirectories) == ["/repo", "/wt/tax"] })
        vcs.open()

        // Rows are built off the main actor, so they can land after the branches.
        let shown = await waitUntil {
            viewModel.uiState.projects.first?.worktrees.map(\.branch) == ["main", nil, "feature/tax-rounding"]
                && homeSession(viewModel, id: "s-tax") != nil
                && homeSession(viewModel, id: "s-main") != nil
        }
        #expect(shown)
        guard case let .loaded(sections, _, _, _) = viewModel.uiState.content else {
            Issue.record("Expected loaded")
            return
        }
        let rows = sections.crossProjectSessionListSessions(projects: viewModel.uiState.projects)
        #expect(rows.first { $0.id == "s-tax" }?.location?.parts == [.branch("feature/tax-rounding"), .text("tax")])
        #expect(rows.first { $0.id == "s-main" }?.location?.parts == [.branch("main")])
    }

    /// #1357: Home publishes an empty worktrees snapshot while it is not loaded, which closes the
    /// Worktrees screen's open New worktree form. A refresh stays loaded throughout.
    @Test func refreshing_neverLeavesTheLoadedProjects() async {
        let repo = Project(id: "prj_repo", worktree: "/repo", displayName: "repo", isRepository: true)
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(projectsByDirectory: ["/repo": repo]),
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/repo"]),
            worktreeRepository: ScriptedWorktreeRepository(loads: [
                .loaded(directories: ["/repo", "/wt/tax"], listsSessions: false),
            ])
        )
        await viewModel.refresh()
        #expect(await waitUntil { viewModel.uiState.projects.first?.worktrees.count == 2 })

        // Re-reads on every published change, as the view does.
        var emptyReads = 0
        let watch = Task {
            await waitUntilObserved {
                if viewModel.uiState.projects.isEmpty { emptyReads += 1 }
                return viewModel.uiState.snackbar != nil
            }
        }
        await viewModel.refresh()
        await viewModel.pullToRefresh()
        // Adding a project already on Home loads again; its snackbar ends the watch.
        await viewModel.addProject(worktree: "/repo")
        _ = await watch.value

        #expect(emptyReads == 0)
        #expect(viewModel.uiState.projects.first?.worktrees.count == 2)
    }

    @Test func loadedWorktreeInventoriesAreSharedForSessionChat() async {
        let cache = WorktreeInventoryCache()
        let repo = Project(id: "prj_repo", worktree: "/repo", displayName: "repo", isRepository: true)
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(projectsByDirectory: ["/repo": repo]),
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/repo"]),
            worktreeRepository: ScriptedWorktreeRepository(loads: [
                .loaded(directories: ["/repo", "/wt/tax"], listsSessions: false),
            ]),
            worktreeInventoryCache: cache
        )

        await viewModel.refresh()

        let shared = await waitUntil {
            cache.snapshot(server: "http://127.0.0.1:4096/")?.inventory(for: "/repo") == .loaded(["/repo", "/wt/tax"])
        }
        #expect(shared)
        #expect(cache.snapshot(server: "http://127.0.0.1:4096")?.addedPaths == ["/repo"])
    }

    @Test func coldV2BranchAnswerIsAskedAgainUntilTheServerKnowsTheRepository() async {
        // A v2 server that just started answers {"branch":{}} (no provider) the first time.
        let calls = VcsCallCounter()
        let sessionRepository = FakeSessionRepository(sessions: [
            Session(id: "s-tax", title: "Tax", slug: nil, projectID: nil, directory: "/wt/tax", parentID: nil, updatedAtEpochMs: 2),
        ])
        sessionRepository.vcsInfo = { directory in
            let call = calls.next(directory)
            if directory == "/notes" || call == 1 {
                return VcsInfo(currentBranch: nil, defaultBranch: nil, isSettled: false)
            }
            return VcsInfo(currentBranch: directory == "/repo" ? "main" : "feature/tax-rounding", defaultBranch: "main")
        }
        let repo = Project(id: "prj_repo", worktree: "/repo", displayName: "repo", isRepository: true)
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(projectsByDirectory: ["/repo": repo]),
            sessionRepository: sessionRepository,
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/repo", "/notes"]),
            worktreeRepository: ScriptedWorktreeRepository(loads: [
                .loaded(directories: ["/repo", "/wt/tax"], listsSessions: false),
            ]),
            branchRetryDelays: [.zero, .zero]
        )

        await viewModel.refresh()
        #expect(await waitUntil { homeSession(viewModel, id: "s-tax") != nil && viewModel.uiState.projects.first?.worktrees.count == 2 })
        showHomeRowsOnScreen(viewModel)

        // Rows are built off the main actor, so they can land after the branches.
        let shown = await waitUntil {
            viewModel.uiState.projects.first?.worktrees.map(\.branch) == ["main", "feature/tax-rounding"]
                && homeSession(viewModel, id: "s-tax") != nil
        }
        #expect(shown)
        guard case let .loaded(sections, _, _, _) = viewModel.uiState.content else {
            Issue.record("Expected loaded")
            return
        }
        let rows = sections.crossProjectSessionListSessions(projects: viewModel.uiState.projects)
        #expect(rows.first { $0.id == "s-tax" }?.location?.parts == [.branch("feature/tax-rounding"), .text("tax")])
        // A folder the server never detects stops after the bounded retries.
        #expect(await waitUntil { calls.count("/notes") == 3 })
        try? await Task.sleep(for: .milliseconds(50))
        #expect(calls.count("/notes") == 3)
    }

    @Test func removingAMergedProjectRemovesEveryMemberPath() async {
        let store = FakeConnectionProfileStore(initial: ["/repo", "/other", "/repo-wt"])
        let repo = Project(id: "prj_repo", worktree: "/repo", displayName: "repo", isRepository: true)
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(projectsByDirectory: ["/repo": repo, "/repo-wt": repo]),
            connectionProfileStore: store
        )
        await viewModel.refresh()
        #expect(await waitUntil { viewModel.uiState.projects.count == 2 })

        viewModel.requestRemoveProject(worktree: "prj_repo")
        #expect(viewModel.uiState.pendingProjectRemoval?.worktrees == ["/repo", "/repo-wt"])
        await viewModel.confirmRemoveProject()

        #expect(await store.addedWorktrees(serverBaseURL: "http://127.0.0.1:4096/") == ["/other"])
        #expect(viewModel.uiState.snackbar?.text == "Removed \"repo\" from home")
    }

    @Test func addingAWorktreeOfAnAddedRepositoryJoinsIt() async {
        let store = FakeConnectionProfileStore(initial: ["/repo"])
        let repo = Project(id: "prj_repo", worktree: "/repo", displayName: "repo", isRepository: true)
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(projectsByDirectory: ["/repo": repo, "/repo-wt": repo]),
            connectionProfileStore: store
        )
        await viewModel.refresh()
        #expect(await waitUntil { viewModel.uiState.projects.first?.key == "prj_repo" })

        await viewModel.addProject(worktree: "/repo-wt")

        #expect(await store.addedWorktrees(serverBaseURL: "http://127.0.0.1:4096/") == ["/repo", "/repo-wt"])
        #expect(viewModel.uiState.snackbar?.text == "Same repo as repo. Showing it as a worktree there.")
        #expect(viewModel.uiState.projects.map(\.key) == ["prj_repo"])
        #expect(viewModel.uiState.projects.first?.memberPaths == ["/repo", "/repo-wt"])
    }

    @Test func addingAnotherGlobalFolderStaysSeparate() async {
        let store = FakeConnectionProfileStore(initial: ["/notes"])
        let global = Project(id: "global", worktree: "/", displayName: "/")
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(projectsByDirectory: ["/notes": global, "/scratch": global]),
            connectionProfileStore: store
        )
        await viewModel.refresh()

        await viewModel.addProject(worktree: "/scratch")

        #expect(viewModel.uiState.snackbar == nil)
        #expect(await waitUntil { viewModel.uiState.projects.map(\.key) == ["path:/notes", "path:/scratch"] })
    }

    @Test func confirmRemoveProject_lastProject_showsEmpty() async {
        let store = FakeConnectionProfileStore(initial: ["/one"])
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            connectionProfileStore: store
        )
        await viewModel.refresh()
        viewModel.requestRemoveProject(worktree: "/one")
        await viewModel.confirmRemoveProject()

        #expect(await store.addedWorktrees(serverBaseURL: "http://127.0.0.1:4096/").isEmpty)
        guard case .empty = viewModel.uiState.content else {
            Issue.record("Expected empty")
            return
        }
        #expect(viewModel.uiState.snackbar?.text == "Removed \"one\" from home")
    }

    @Test func showAddProjectSheet_opensAtHomeWithSuggestions() async {
        let filesystem = FakeFilesystemRepository(
            paths: ServerPaths(home: "/Users/me", directory: "/Users/me", worktree: "/"),
            listings: [
                "/Users/me": [
                    folder("/Users/me/code"),
                    DirectoryNode(name: ".cache", absolutePath: "/Users/me/.cache", isDirectory: true),
                    DirectoryNode(name: "readme", absolutePath: "/Users/me/readme", isDirectory: false),
                ],
                "/Volumes": [folder("/Volumes/Backup"), folder("/Volumes/.timemachine")],
            ]
        )
        let projectRepository = FakeProjectRepository(projects: [
            Project(id: "global", worktree: "/", displayName: "/"),
            Project(id: "old", worktree: "/Users/me/web", displayName: "web", activityAtEpochMs: 1, isRepository: true),
            Project(id: "app", worktree: "/Users/me/app", displayName: "app", activityAtEpochMs: 2, isRepository: true),
            Project(id: "one", worktree: "/one", displayName: "one", activityAtEpochMs: 3, isRepository: true),
        ])
        let viewModel = makeViewModel(
            projectRepository: projectRepository,
            filesystemRepository: filesystem,
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/one"])
        )
        await viewModel.refresh()
        await viewModel.showAddProjectSheet()
        guard case let .loaded(_, show, payload, _) = viewModel.uiState.content else {
            Issue.record("Expected loaded")
            return
        }
        let sheet = viewModel.uiState.addProject.sheet
        #expect(show)
        #expect(payload == sheet)
        #expect(sheet.fieldText == "/Users/me/")
        #expect(sheet.directory == "/Users/me")
        #expect(sheet.filter == "")
        #expect(sheet.entries.map(\.name) == ["code"])
        #expect(sheet.truncationHint == nil)
        #expect(sheet.upTarget == "/Users")
        #expect(sheet.addTarget == "/Users/me")
        #expect(sheet.addTitle == AddProjectSheetState.homeFolderTitle)
        #expect(sheet.addEnabled)
        #expect(!sheet.isBrowsing)
        #expect(sheet.showSuggestions)
        #expect(sheet.suggestions.map(\.path) == ["/Users/me/app", "/Users/me/web"])
        #expect(sheet.suggestions.first?.activityLabel != nil)
        #expect(sheet.folderSectionTitle?.resolved == "In me")
        #expect(sheet.roots.map(\.label.resolved) == ["Home", "/", "Backup"])
        #expect(sheet.roots.map(\.path) == ["/Users/me", "/", "/Volumes/Backup"])
        #expect(sheet.roots.map(\.selected) == [true, false, false])
    }

    @Test func browseAddProjectFolders_opensTheBrowserAndBackReturnsToSuggestions() async {
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(projects: []),
            filesystemRepository: FakeFilesystemRepository(
                paths: ServerPaths(home: "/home", directory: "/home", worktree: "/"),
                listings: ["/home": [folder("/home/code")]]
            )
        )
        await viewModel.refresh()
        await viewModel.showAddProjectSheet()

        viewModel.browseAddProjectFolders()
        #expect(viewModel.uiState.addProject.isPresented)
        #expect(viewModel.uiState.addProject.sheet.isBrowsing)
        #expect(viewModel.uiState.addProject.sheet.fieldText == "/home/")

        viewModel.closeAddProjectBrowser()
        #expect(viewModel.uiState.addProject.isPresented)
        #expect(!viewModel.uiState.addProject.sheet.isBrowsing)
        #expect(viewModel.uiState.addProject.sheet.fieldText == "/home/")
    }

    @Test func closeAddProjectBrowser_afterEnteringAFolder_restoresHomeSuggestions() async {
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(projects: [
                Project(id: "web", worktree: "/Users/me/web", displayName: "web", activityAtEpochMs: 5, isRepository: true),
            ]),
            filesystemRepository: FakeFilesystemRepository(
                paths: ServerPaths(home: "/Users/me", directory: "/Users/me", worktree: "/"),
                listings: [
                    "/Users/me": [folder("/Users/me/code")],
                    "/Users/me/code": [folder("/Users/me/code/app")],
                ]
            ),
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/one"])
        )
        await viewModel.refresh()
        await viewModel.showAddProjectSheet()
        #expect(viewModel.uiState.addProject.sheet.showSuggestions)

        viewModel.browseAddProjectFolders()
        await viewModel.openAddProjectFolder(path: "/Users/me/code")
        #expect(viewModel.uiState.addProject.sheet.directory == "/Users/me/code")
        #expect(!viewModel.uiState.addProject.sheet.showSuggestions)

        viewModel.closeAddProjectBrowser()
        #expect(viewModel.uiState.addProject.isPresented)
        #expect(!viewModel.uiState.addProject.sheet.isBrowsing)
        #expect(viewModel.uiState.addProject.sheet.fieldText == "/Users/me/")
        #expect(viewModel.uiState.addProject.sheet.directory == "/Users/me")
        #expect(viewModel.uiState.addProject.sheet.showSuggestions)
        #expect(viewModel.uiState.addProject.sheet.suggestions.map(\.path) == ["/Users/me/web"])
    }

    @Test func addProjectField_filtersLocallyWithoutRefetching() async {
        let filesystem = FakeFilesystemRepository(
            paths: ServerPaths(home: "/home", directory: "/home", worktree: "/"),
            listings: [
                "/home": [folder("/home/code"), folder("/home/Codex"), folder("/home/docs")],
            ]
        )
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(projects: [
                Project(id: "app", worktree: "/home/app", displayName: "app", activityAtEpochMs: 1, isRepository: true),
            ]),
            filesystemRepository: filesystem,
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/one"])
        )
        await viewModel.refresh()
        await viewModel.showAddProjectSheet()

        viewModel.updateAddProjectField("/home/co")
        var sheet = viewModel.uiState.addProject.sheet
        #expect(sheet.directory == "/home")
        #expect(sheet.filter == "co")
        #expect(sheet.entries.map(\.name) == ["code", "Codex"])
        #expect(sheet.showSuggestions == false)
        #expect(sheet.folderSectionTitle == nil)
        #expect(sheet.upTarget == "/home")
        #expect(sheet.addTarget == nil)
        #expect(sheet.addTitle == AddProjectSheetState.pickFolderTitle)
        #expect(sheet.addEnabled == false)
        #expect(sheet.roots.allSatisfy { !$0.selected })

        viewModel.updateAddProjectField("/home/zz")
        #expect(viewModel.uiState.addProject.sheet.entries.isEmpty)
        #expect(viewModel.uiState.addProject.sheet.emptyMessage?.resolved == "Nothing in home starts with \u{201C}zz\u{201D}")

        viewModel.updateAddProjectField("/home/Code")
        #expect(viewModel.uiState.addProject.sheet.addTarget == nil)

        viewModel.updateAddProjectField("/home/code")
        sheet = viewModel.uiState.addProject.sheet
        #expect(sheet.addTarget == "/home/code")
        #expect(sheet.addTitle == AddProjectSheetState.addThisFolderTitle)
        #expect(sheet.addEnabled)
        #expect(filesystem.requestedPaths.filter { $0 == "/home" }.count == 1)
    }

    @Test func addProjectField_filtersTheFullListingBeforeTheCap() async {
        let folders = (0 ..< 250).map { folder(String(format: "/home/f%03d", $0)) }
        let filesystem = FakeFilesystemRepository(
            paths: ServerPaths(home: "/home", directory: "/home", worktree: "/"),
            listings: [
                "/home": folders.reversed() + [folder("/home/.config"), folder("/home/.cache")],
            ]
        )
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            filesystemRepository: filesystem,
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/one"])
        )
        await viewModel.refresh()
        await viewModel.showAddProjectSheet()

        var sheet = viewModel.uiState.addProject.sheet
        #expect(sheet.entries.count == DirectoryListingPolicy.maxVisibleDirectories)
        #expect(sheet.entries.first?.name == "f000")
        #expect(sheet.entries.last?.name == "f199")
        #expect(sheet.truncationHint?.resolved == "Showing the first 200 folders. Type more of the name to narrow the list.")
        #expect(sheet.truncationHint == AddProjectSheetState.truncatedListingHint)
        #expect(sheet.emptyMessage == nil)

        viewModel.updateAddProjectField("/home/f24")
        sheet = viewModel.uiState.addProject.sheet
        #expect(sheet.entries.map(\.name) == (240 ... 249).map { "f\($0)" })
        #expect(sheet.truncationHint == nil)
        #expect(sheet.emptyMessage == nil)
        #expect(sheet.addTarget == nil)
        #expect(sheet.addEnabled == false)

        viewModel.updateAddProjectField("/home/f249")
        sheet = viewModel.uiState.addProject.sheet
        #expect(sheet.entries.map(\.name) == ["f249"])
        #expect(sheet.addTarget == "/home/f249")
        #expect(sheet.addTitle == AddProjectSheetState.addThisFolderTitle)
        #expect(sheet.addEnabled)

        viewModel.updateAddProjectField("/home/.")
        sheet = viewModel.uiState.addProject.sheet
        #expect(sheet.directory == "/home")
        #expect(sheet.filter == ".")
        #expect(sheet.entries.map(\.name) == [".cache", ".config"])
        #expect(sheet.addTarget == nil)

        viewModel.updateAddProjectField("/home/.config")
        sheet = viewModel.uiState.addProject.sheet
        #expect(sheet.entries.map(\.name) == [".config"])
        #expect(sheet.addTarget == "/home/.config")
        #expect(sheet.addTitle == AddProjectSheetState.addThisFolderTitle)
        #expect(sheet.addEnabled)

        viewModel.updateAddProjectField("/home/f3")
        sheet = viewModel.uiState.addProject.sheet
        #expect(sheet.entries.isEmpty)
        #expect(sheet.truncationHint == nil)
        #expect(sheet.emptyMessage?.resolved == "Nothing in home starts with \u{201C}f3\u{201D}")
        #expect(filesystem.requestedPaths.filter { $0 == "/home" }.count == 1)
    }

    @Test func addProjectField_listsANewFolderAfterThePause() async {
        let filesystem = FakeFilesystemRepository(
            paths: ServerPaths(home: "/home", directory: "/home", worktree: "/"),
            listings: [
                "/home": [folder("/home/code")],
                "/home/code": [folder("/home/code/app")],
            ]
        )
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            filesystemRepository: filesystem,
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/one"])
        )
        await viewModel.refresh()
        await viewModel.showAddProjectSheet()

        viewModel.updateAddProjectField("/home/code/")
        #expect(viewModel.uiState.addProject.sheet.isLoading)
        let listed = await waitUntil { viewModel.uiState.addProject.sheet.entries.map(\.name) == ["app"] }
        #expect(listed)
        #expect(viewModel.uiState.addProject.sheet.isLoading == false)

        viewModel.updateAddProjectField("/home/")
        #expect(viewModel.uiState.addProject.sheet.entries.map(\.name) == ["code"])
        #expect(viewModel.uiState.addProject.sheet.isLoading == false)
        #expect(filesystem.requestedPaths.filter { $0 == "/home" }.count == 1)
    }

    @Test func openAddProjectFolder_listsTheTappedFolder() async {
        let filesystem = FakeFilesystemRepository(
            paths: ServerPaths(home: "/home", directory: "/home", worktree: "/"),
            listings: [
                "/home": [folder("/home/code")],
                "/home/code": [],
            ]
        )
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            filesystemRepository: filesystem,
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/one"])
        )
        await viewModel.refresh()
        await viewModel.showAddProjectSheet()
        await viewModel.openAddProjectFolder(path: "/home/code")
        let sheet = viewModel.uiState.addProject.sheet
        #expect(sheet.fieldText == "/home/code/")
        #expect(sheet.directory == "/home/code")
        #expect(sheet.entries.isEmpty)
        #expect(sheet.emptyMessage == AddProjectSheetState.noSubfoldersMessage)
        #expect(sheet.addTarget == "/home/code")
        #expect(sheet.addTitle == AddProjectSheetState.addThisFolderTitle)
        #expect(sheet.upTarget == "/home")
    }

    @Test func addProjectUp_goesFromHomeToRootAndStops() async {
        let filesystem = FakeFilesystemRepository(
            paths: ServerPaths(home: "/home", directory: "/home", worktree: "/"),
            listings: ["/home": [folder("/home/code")], "/": [folder("/home")]]
        )
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            filesystemRepository: filesystem,
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/one"])
        )
        await viewModel.refresh()
        await viewModel.showAddProjectSheet()

        viewModel.updateAddProjectField("/home/co")
        await viewModel.addProjectUp()
        #expect(viewModel.uiState.addProject.sheet.fieldText == "/home/")

        await viewModel.addProjectUp()
        var sheet = viewModel.uiState.addProject.sheet
        #expect(sheet.fieldText == "/")
        #expect(sheet.directory == "/")
        #expect(sheet.entries.map(\.name) == ["home"])
        #expect(sheet.upTarget == nil)
        #expect(sheet.roots.first { $0.path == "/" }?.selected == true)

        await viewModel.addProjectUp()
        sheet = viewModel.uiState.addProject.sheet
        #expect(sheet.fieldText == "/")
        #expect(sheet.directory == "/")
    }

    @Test func windowsHome_buildsDriveChipsAndGoesUpToTheDriveRoot() async {
        let filesystem = FakeFilesystemRepository(
            paths: ServerPaths(home: #"C:\Users\me"#, directory: #"C:\Users\me"#, worktree: "/"),
            listings: [
                #"C:\Users\me"#: [],
                #"C:\Users"#: [folder(#"C:\Users\me"#)],
                #"C:\"#: [folder(#"C:\Users"#)],
            ]
        )
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(projects: [
                Project(id: "work", worktree: #"D:\work\app"#, displayName: "app", activityAtEpochMs: 1, isRepository: true),
                Project(id: "here", worktree: #"C:\Users\me\here"#, displayName: "here"),
            ]),
            filesystemRepository: filesystem,
            connectionProfileStore: FakeConnectionProfileStore(initial: [#"E:\added"#])
        )
        await viewModel.refresh()
        await viewModel.showAddProjectSheet()
        var sheet = viewModel.uiState.addProject.sheet
        #expect(sheet.fieldText == #"C:\Users\me\"#)
        #expect(sheet.roots.map(\.label.resolved) == ["Home", "C:", "D:", "E:"])
        #expect(sheet.roots.map(\.path) == [#"C:\Users\me"#, #"C:\"#, #"D:\"#, #"E:\"#])
        #expect(filesystem.requestedPaths.contains("/Volumes") == false)

        await viewModel.addProjectUp()
        await viewModel.addProjectUp()
        sheet = viewModel.uiState.addProject.sheet
        #expect(sheet.fieldText == #"C:\"#)
        #expect(sheet.directory == #"C:\"#)
        #expect(sheet.entries.map(\.name) == ["Users"])
        #expect(sheet.upTarget == nil)
        #expect(sheet.roots.first { $0.label.resolved == "C:" }?.selected == true)
    }

    @Test func windowsField_typedDriveListsItAndAddsAChip() async {
        let filesystem = FakeFilesystemRepository(
            paths: ServerPaths(home: #"C:\Users\me"#, directory: #"C:\Users\me"#, worktree: "/"),
            listings: [
                #"C:\Users\me"#: [],
                #"D:\"#: [folder(#"D:\code"#)],
            ]
        )
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            filesystemRepository: filesystem,
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/one"])
        )
        await viewModel.refresh()
        await viewModel.showAddProjectSheet()
        #expect(viewModel.uiState.addProject.sheet.roots.map(\.label.resolved) == ["Home", "C:"])

        viewModel.updateAddProjectField("d:")
        let listed = await waitUntil { viewModel.uiState.addProject.sheet.entries.map(\.name) == ["code"] }
        #expect(listed)
        var sheet = viewModel.uiState.addProject.sheet
        #expect(sheet.directory == #"D:\"#)
        #expect(sheet.upTarget == nil)
        #expect(sheet.roots.map(\.label.resolved) == ["Home", "C:", "D:"])
        #expect(sheet.roots.last?.selected == true)

        viewModel.updateAddProjectField(#"D:\CODE"#)
        sheet = viewModel.uiState.addProject.sheet
        #expect(sheet.addTarget == #"D:\code"#)
        #expect(sheet.addTitle == AddProjectSheetState.addThisFolderTitle)

        await viewModel.selectAddProjectRoot(path: #"C:\Users\me"#)
        #expect(viewModel.uiState.addProject.sheet.fieldText == #"C:\Users\me\"#)
        #expect(viewModel.uiState.addProject.sheet.roots.first?.selected == true)
    }

    @Test func windowsField_unlistableDriveDoesNotBecomeAChip() async {
        let filesystem = FakeFilesystemRepository(
            paths: ServerPaths(home: #"c:\Users\me"#, directory: #"c:\Users\me"#, worktree: "/"),
            listings: [#"C:\Users\me"#: []],
            failingPaths: [#"X:\"#]
        )
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(projects: [
                Project(id: "app", worktree: #"C:\Users\me\app"#, displayName: "app", activityAtEpochMs: 1, isRepository: true),
            ]),
            filesystemRepository: filesystem,
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/one"])
        )
        await viewModel.refresh()
        await viewModel.showAddProjectSheet()
        var sheet = viewModel.uiState.addProject.sheet
        #expect(sheet.homePath == #"C:\Users\me"#)
        #expect(sheet.fieldText == #"C:\Users\me\"#)
        #expect(sheet.roots.first?.selected == true)
        #expect(sheet.showSuggestions)

        viewModel.updateAddProjectField("X:")
        let failed = await waitUntil { viewModel.uiState.addProject.sheet.listError != nil }
        #expect(failed)
        sheet = viewModel.uiState.addProject.sheet
        #expect(sheet.listError == AddProjectSheetState.listErrorMessage)
        #expect(sheet.roots.map(\.label.resolved) == ["Home", "C:"])
    }

    @Test func addTarget_alreadyOnHomeIsDisabled() async {
        let filesystem = FakeFilesystemRepository(
            paths: ServerPaths(home: "/home", directory: "/home", worktree: "/"),
            listings: ["/home": [folder("/home/app"), folder("/home/web")]]
        )
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(projects: [
                Project(id: "app", worktree: "/home/app", displayName: "app", activityAtEpochMs: 1, isRepository: true),
            ]),
            filesystemRepository: filesystem,
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/home/app"])
        )
        await viewModel.refresh()
        await viewModel.showAddProjectSheet()
        var sheet = viewModel.uiState.addProject.sheet
        #expect(sheet.entries.map(\.isAdded) == [true, false])
        #expect(sheet.suggestions.isEmpty)
        #expect(sheet.showSuggestions == false)

        viewModel.updateAddProjectField("/home/app")
        sheet = viewModel.uiState.addProject.sheet
        #expect(sheet.addTarget == "/home/app")
        #expect(sheet.addTitle == AddProjectSheetState.alreadyAddedTitle)
        #expect(sheet.addEnabled == false)
        await viewModel.confirmAddProject()
        #expect(viewModel.uiState.addProject.isPresented)
    }

    @Test func addProjectRows_loadCountsAndGitTagsWhenTheyAppear() async {
        let filesystem = FakeFilesystemRepository(
            paths: ServerPaths(home: "/home", directory: "/home", worktree: "/"),
            listings: [
                "/home": [folder("/home/code"), folder("/home/empty"), folder("/home/web")],
                "/home/code": [folder("/home/code/a"), folder("/home/code/b"), folder("/home/code/.git")],
                "/home/web": [folder("/home/web/src")],
            ],
            gitPaths: ["/home/code"]
        )
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(projects: [
                Project(id: "web", worktree: "/home/web", displayName: "web", activityAtEpochMs: 1, isRepository: true),
            ]),
            filesystemRepository: filesystem,
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/home/code"])
        )
        await viewModel.refresh()
        await viewModel.showAddProjectSheet()
        viewModel.browseAddProjectFolders()

        var rows = viewModel.uiState.addProject.sheet.entries
        #expect(rows.map { $0.subtitle?.resolved } == ["On Home", nil, nil])
        // A server project tracked by git shows its tag before its listing loads.
        #expect(rows.map(\.isGitRepository) == [false, false, true])

        for row in rows { viewModel.addProjectFolderRowAppeared(path: row.path) }
        #expect(await waitUntil { viewModel.uiState.addProject.sheet.entries.allSatisfy { $0.folderCount != nil } })
        rows = viewModel.uiState.addProject.sheet.entries
        #expect(rows.map(\.folderCount) == [2, 0, 1])
        #expect(rows.map { $0.subtitle?.resolved } == ["On Home \u{00B7} 2 folders", "Empty", "1 folder"])
        #expect(rows.map(\.isGitRepository) == [true, false, true])

        // Seen again, or entered, the folder comes from the cache.
        viewModel.addProjectFolderRowAppeared(path: "/home/code")
        await viewModel.openAddProjectFolder(path: "/home/code")
        #expect(viewModel.uiState.addProject.sheet.entries.map(\.name) == ["a", "b"])
        #expect(viewModel.uiState.addProject.sheet.barTarget == AddProjectBarTarget(name: "code", path: "/home/code", isGitRepository: true))
        #expect(filesystem.requestedPaths.filter { $0 == "/home/code" }.count == 1)
    }

    @Test func addProjectRows_loadAtMostFourAtOnceAndSkipRowsThatLeft() async {
        let names = (1 ... 6).map { "/home/f\($0)" }
        let filesystem = FakeFilesystemRepository(
            paths: ServerPaths(home: "/home", directory: "/home", worktree: "/"),
            listings: ["/home": names.map(folder)]
        )
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            filesystemRepository: filesystem,
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/one"])
        )
        await viewModel.refresh()
        await viewModel.showAddProjectSheet()
        viewModel.browseAddProjectFolders()
        filesystem.heldPaths = Set(names)

        for path in names { viewModel.addProjectFolderRowAppeared(path: path) }
        #expect(await waitUntil { filesystem.heldCount == 4 })
        #expect(filesystem.requestedPaths.filter(names.contains) == Array(names.prefix(4)))

        viewModel.addProjectFolderRowDisappeared(path: "/home/f5")
        filesystem.release("/home/f1")
        #expect(await waitUntil { filesystem.requestedPaths.contains("/home/f6") })
        for path in names { filesystem.release(path) }
        #expect(await waitUntil { viewModel.uiState.addProject.sheet.entries.filter { $0.folderCount != nil }.count == 5 })
        #expect(!filesystem.requestedPaths.contains("/home/f5"))
        #expect(filesystem.maxInFlight == AddProjectSheetState.folderSummaryConcurrency)
    }

    @Test func addProjectRows_failedListingIsNotRetriedOrShownAsAnError() async {
        let filesystem = FakeFilesystemRepository(
            paths: ServerPaths(home: "/home", directory: "/home", worktree: "/"),
            listings: ["/home": [folder("/home/locked")]],
            failingPaths: ["/home/locked"]
        )
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            filesystemRepository: filesystem,
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/one"])
        )
        await viewModel.refresh()
        await viewModel.showAddProjectSheet()
        viewModel.browseAddProjectFolders()

        viewModel.addProjectFolderRowAppeared(path: "/home/locked")
        #expect(await waitUntil { filesystem.requestedPaths.contains("/home/locked") })
        try? await Task.sleep(for: .milliseconds(20))
        viewModel.addProjectFolderRowAppeared(path: "/home/locked")
        #expect(viewModel.uiState.addProject.sheet.entries.first?.subtitle == nil)
        #expect(viewModel.uiState.addProject.sheet.listError == nil)
        #expect(filesystem.requestedPaths.filter { $0 == "/home/locked" }.count == 1)

        // Entering the folder still asks the server, and its failure shows with Retry.
        await viewModel.openAddProjectFolder(path: "/home/locked")
        #expect(filesystem.requestedPaths.filter { $0 == "/home/locked" }.count == 2)
        #expect(viewModel.uiState.addProject.sheet.listError == AddProjectSheetState.listErrorMessage)
        #expect(!viewModel.uiState.addProject.sheet.pathNotFound)
    }

    @Test func submitAddProjectField_opensTheTypedOrOnlyMatchingFolderAndNeverAdds() async {
        let store = FakeConnectionProfileStore(initial: ["/one"])
        let filesystem = FakeFilesystemRepository(
            paths: ServerPaths(home: "/home", directory: "/home", worktree: "/"),
            listings: [
                "/home": [folder("/home/code"), folder("/home/Codex"), folder("/home/docs")],
                "/home/code": [folder("/home/code/app")],
                "/home/docs": [],
            ]
        )
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            filesystemRepository: filesystem,
            connectionProfileStore: store
        )
        await viewModel.refresh()
        await viewModel.showAddProjectSheet()
        viewModel.browseAddProjectFolders()

        // No filter: Return has nothing to open.
        #expect(viewModel.uiState.addProject.sheet.goTarget == nil)
        await viewModel.submitAddProjectField()
        #expect(viewModel.uiState.addProject.sheet.fieldText == "/home/")

        // Several matches: Return stays put.
        viewModel.updateAddProjectField("/home/co")
        #expect(viewModel.uiState.addProject.sheet.goTarget == nil)
        await viewModel.submitAddProjectField()
        #expect(viewModel.uiState.addProject.sheet.fieldText == "/home/co")

        // The only match opens.
        viewModel.updateAddProjectField("/home/d")
        #expect(viewModel.uiState.addProject.sheet.goTarget == "/home/docs")
        await viewModel.submitAddProjectField()
        #expect(viewModel.uiState.addProject.sheet.fieldText == "/home/docs/")
        #expect(viewModel.uiState.addProject.sheet.directory == "/home/docs")

        // An exact name opens even when other names start with it.
        viewModel.updateAddProjectField("/home/code")
        #expect(viewModel.uiState.addProject.sheet.goTarget == "/home/code")
        await viewModel.submitAddProjectField()
        #expect(viewModel.uiState.addProject.sheet.directory == "/home/code")
        #expect(viewModel.uiState.addProject.sheet.entries.map(\.name) == ["app"])

        #expect(viewModel.uiState.addProject.isPresented)
        #expect(await store.addedWorktrees(serverBaseURL: "http://127.0.0.1:4096/") == ["/one"])
    }

    @Test func addProjectBar_namesTheTargetAndGivesTheDisabledReason() async {
        let filesystem = FakeFilesystemRepository(
            paths: ServerPaths(home: "/home", directory: "/home", worktree: "/"),
            listings: [
                "/home": [folder("/home/code"), folder("/home/Codex")],
                "/home/code": [],
            ]
        )
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            filesystemRepository: filesystem,
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/one"])
        )
        await viewModel.refresh()
        await viewModel.showAddProjectSheet()
        viewModel.browseAddProjectFolders()

        var sheet = viewModel.uiState.addProject.sheet
        #expect(sheet.barTarget == AddProjectBarTarget(name: "home", path: "/home", isGitRepository: false))
        #expect(sheet.addTitle == AddProjectSheetState.homeFolderTitle)
        #expect(sheet.addEnabled)

        viewModel.updateAddProjectField("/home/co")
        sheet = viewModel.uiState.addProject.sheet
        #expect(sheet.barTarget?.path == "/home")
        #expect(sheet.addTitle.resolved == "Pick a folder")
        #expect(!sheet.addEnabled)

        viewModel.updateAddProjectField("/home/zz")
        sheet = viewModel.uiState.addProject.sheet
        #expect(sheet.addTitle.resolved == "No folder named \u{201C}zz\u{201D}")
        #expect(sheet.emptyMessage?.resolved == "Nothing in home starts with \u{201C}zz\u{201D}")
        #expect(!sheet.addEnabled)

        viewModel.updateAddProjectField("/home/code")
        sheet = viewModel.uiState.addProject.sheet
        #expect(sheet.barTarget == AddProjectBarTarget(name: "code", path: "/home/code", isGitRepository: false))
        #expect(sheet.addTitle.resolved == "Add this folder")
        #expect(sheet.addEnabled)

        // While a folder lists, the button keeps its title but waits.
        filesystem.heldPaths = ["/home/Codex"]
        viewModel.updateAddProjectField("/home/Codex/")
        #expect(viewModel.uiState.addProject.sheet.isLoading)
        #expect(viewModel.uiState.addProject.sheet.addTitle.resolved == "Add this folder")
        #expect(!viewModel.uiState.addProject.sheet.addEnabled)
        filesystem.release("/home/Codex")
    }

    @Test func pathNotFound_showsOneLineAndDisablesAdd() async {
        let filesystem = FakeFilesystemRepository(
            paths: ServerPaths(home: "/home", directory: "/home", worktree: "/"),
            listings: ["/home": [folder("/home/code")]],
            missingPaths: ["/srv/apps"]
        )
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            filesystemRepository: filesystem,
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/one"])
        )
        await viewModel.refresh()
        await viewModel.showAddProjectSheet()
        viewModel.browseAddProjectFolders()

        viewModel.updateAddProjectField("/srv/apps/")
        #expect(await waitUntil { viewModel.uiState.addProject.sheet.pathNotFound })
        var sheet = viewModel.uiState.addProject.sheet
        #expect(sheet.emptyMessage?.resolved == "Path not found")
        #expect(sheet.listError == nil)
        #expect(sheet.isLoading == false)
        #expect(sheet.entries.isEmpty)
        #expect(sheet.addTitle == AddProjectSheetState.pathNotFoundTitle)
        #expect(!sheet.addEnabled)
        #expect(sheet.goTarget == nil)
        #expect(sheet.barTarget?.path == "/srv/apps")

        // Typing on inside the missing folder asks the server nothing new.
        viewModel.updateAddProjectField("/srv/apps/x")
        try? await Task.sleep(for: .milliseconds(20))
        sheet = viewModel.uiState.addProject.sheet
        #expect(sheet.pathNotFound)
        #expect(sheet.addTitle == AddProjectSheetState.pathNotFoundTitle)
        #expect(filesystem.requestedPaths.filter { $0 == "/srv/apps" }.count == 1)
    }

    @Test func confirmAddProject_validatesAndFocuses() async {
        let store = FakeConnectionProfileStore(initial: ["/one"])
        let projectRepository = FakeProjectRepository()
        let filesystem = FakeFilesystemRepository(
            paths: ServerPaths(home: "/home", directory: "/home", worktree: "/"),
            listings: ["/home": []]
        )
        let viewModel = makeViewModel(
            projectRepository: projectRepository,
            filesystemRepository: filesystem,
            connectionProfileStore: store
        )
        await viewModel.refresh()
        await viewModel.showAddProjectSheet()
        await viewModel.confirmAddProject()
        guard case let .loaded(_, show, _, createError) = viewModel.uiState.content else {
            Issue.record("Expected loaded")
            return
        }
        #expect(show == false)
        #expect(viewModel.uiState.addProject.isPresented == false)
        #expect(createError == nil)
        #expect(await store.addedWorktrees(serverBaseURL: "http://127.0.0.1:4096/").contains("/home"))
        #expect(projectRepository.validatedDirectories.contains("/home"))
        #expect(viewModel.uiState.pendingScopeRequest?.filterID == "/home")
    }

    @Test func confirmAddProject_persistsSelectedPathEvenWhenCurrentResolvesGlobal() async {
        let store = FakeConnectionProfileStore(initial: ["/one"])
        let projectRepository = FakeProjectRepository(
            projectsByDirectory: [
                "/home": Project(id: "global", worktree: "/", displayName: "/"),
            ]
        )
        let filesystem = FakeFilesystemRepository(
            paths: ServerPaths(home: "/home", directory: "/home", worktree: "/"),
            listings: ["/home": []]
        )
        let viewModel = makeViewModel(
            projectRepository: projectRepository,
            filesystemRepository: filesystem,
            connectionProfileStore: store
        )
        await viewModel.refresh()
        await viewModel.showAddProjectSheet()
        await viewModel.confirmAddProject()
        guard case let .loaded(_, show, _, _) = viewModel.uiState.content else {
            Issue.record("Expected loaded")
            return
        }
        #expect(show == false)
        #expect(await store.addedWorktrees(serverBaseURL: "http://127.0.0.1:4096/") == ["/one", "/home"])
    }

    @Test func confirmAddProject_nestedPathPersistsSelectedDirectory() async {
        let store = FakeConnectionProfileStore(initial: ["/one"])
        let projectRepository = FakeProjectRepository(
            projectsByDirectory: [
                "/repo/android": Project(id: "repo", worktree: "/repo", displayName: "repo"),
            ]
        )
        let filesystem = FakeFilesystemRepository(
            paths: ServerPaths(home: "/repo", directory: "/repo", worktree: "/"),
            listings: ["/repo": [folder("/repo/android")]]
        )
        let viewModel = makeViewModel(
            projectRepository: projectRepository,
            filesystemRepository: filesystem,
            connectionProfileStore: store
        )
        await viewModel.refresh()
        await viewModel.showAddProjectSheet()
        viewModel.updateAddProjectField("/repo/android")
        await viewModel.confirmAddProject()
        guard case let .loaded(_, show, _, _) = viewModel.uiState.content else {
            Issue.record("Expected loaded")
            return
        }
        #expect(show == false)
        #expect(await store.addedWorktrees(serverBaseURL: "http://127.0.0.1:4096/") == ["/one", "/repo/android"])
        #expect(projectRepository.validatedDirectories.contains("/repo/android"))
    }

    @Test func confirmAddProject_validationErrorShowsOnTheField() async {
        let store = FakeConnectionProfileStore(initial: ["/one"])
        let filesystem = FakeFilesystemRepository(
            paths: ServerPaths(home: "/home", directory: "/home", worktree: "/"),
            listings: ["/home": []]
        )
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(failingDirectories: ["/home"]),
            filesystemRepository: filesystem,
            connectionProfileStore: store
        )
        await viewModel.refresh()
        await viewModel.showAddProjectSheet()
        await viewModel.confirmAddProject()
        #expect(viewModel.uiState.addProject.isPresented)
        #expect(viewModel.uiState.addProject.sheet.fieldError == .verbatim("Not a project"))
        #expect(viewModel.uiState.addProject.sheet.isValidating == false)
        #expect(viewModel.uiState.addProject.sheet.addEnabled)
        #expect(await store.addedWorktrees(serverBaseURL: "http://127.0.0.1:4096/") == ["/one"])
        viewModel.updateAddProjectField("/home/x")
        #expect(viewModel.uiState.addProject.sheet.fieldError == nil)
    }

    @Test func selectAddProjectSuggestion_addsTheServerProject() async {
        let store = FakeConnectionProfileStore(initial: ["/one"])
        let filesystem = FakeFilesystemRepository(
            paths: ServerPaths(home: "/home", directory: "/home", worktree: "/"),
            listings: ["/home": []]
        )
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(projects: [
                Project(id: "app", worktree: "/srv/app", displayName: "app", activityAtEpochMs: 1, isRepository: true),
            ]),
            filesystemRepository: filesystem,
            connectionProfileStore: store
        )
        await viewModel.refresh()
        await viewModel.showAddProjectSheet()
        #expect(viewModel.uiState.addProject.sheet.suggestions.map(\.name) == ["app"])
        await viewModel.selectAddProjectSuggestion(path: "/srv/app")
        #expect(viewModel.uiState.addProject.isPresented == false)
        #expect(await store.addedWorktrees(serverBaseURL: "http://127.0.0.1:4096/") == ["/one", "/srv/app"])
        #expect(viewModel.uiState.pendingScopeRequest?.filterID == "/srv/app")
    }

    @Test func listingError_showsRetryAndRecovers() async {
        let filesystem = FakeFilesystemRepository(
            paths: ServerPaths(home: "/home", directory: "/home", worktree: "/"),
            listings: ["/home": [folder("/home/code")]],
            failingPaths: ["/home"]
        )
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            filesystemRepository: filesystem,
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/one"])
        )
        await viewModel.refresh()
        await viewModel.showAddProjectSheet()
        var sheet = viewModel.uiState.addProject.sheet
        #expect(sheet.listError == AddProjectSheetState.listErrorMessage)
        #expect(sheet.isLoading == false)
        #expect(sheet.addEnabled == false)

        viewModel.updateAddProjectField("/home/c")
        #expect(filesystem.requestedPaths.filter { $0 == "/home" }.count == 1)

        filesystem.failingPaths = []
        await viewModel.retryAddProjectListing()
        sheet = viewModel.uiState.addProject.sheet
        #expect(sheet.listError == nil)
        #expect(sheet.entries.map(\.name) == ["code"])
    }

    @Test func dismissAddProjectSheet_resetsTheSheet() async {
        let filesystem = FakeFilesystemRepository(
            paths: ServerPaths(home: "/home", directory: "/home", worktree: "/"),
            listings: ["/home": [folder("/home/code")]]
        )
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            filesystemRepository: filesystem,
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/one"])
        )
        await viewModel.refresh()
        await viewModel.showAddProjectSheet()
        viewModel.updateAddProjectField("/home/co")
        viewModel.dismissAddProjectSheet()
        #expect(viewModel.uiState.addProject.isPresented == false)
        #expect(viewModel.uiState.addProject.sheet == .empty)
        guard case let .loaded(_, show, payload, _) = viewModel.uiState.content else {
            Issue.record("Expected loaded")
            return
        }
        #expect(show == false)
        #expect(payload == nil)

        await viewModel.showAddProjectSheet()
        #expect(viewModel.uiState.addProject.sheet.fieldText == "/home/")
    }

    // MARK: New session draft (#1004)

    @Test func newSession_opensADraftAndCreatesNothing() async {
        let sessionRepository = FakeSessionRepository()
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            sessionRepository: sessionRepository,
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/repo"])
        )
        await viewModel.refresh()
        #expect(viewModel.uiState.revealNewestToken == 0)

        viewModel.openNewSessionDraft(NewSessionDraft(projectKey: "path:/repo", projectDirectory: "/repo"))

        #expect(sessionRepository.createdDirectories.isEmpty)
        #expect(viewModel.uiState.revealNewestToken == 1)
        #expect(viewModel.uiState.pendingSessionOpen?.id == OptimisticSessionCreate.placeholderSessionID)
        #expect(viewModel.uiState.pendingSessionOpen?.worktree == "/repo")
        #expect(viewModel.uiState.pendingSessionOpen?.optimisticNavigationInstanceID != nil)
        guard case let .loaded(_, _, _, createError) = viewModel.uiState.content else {
            Issue.record("Expected loaded")
            return
        }
        #expect(createError == nil)
    }

    @Test func newSession_assignsUniqueNavigationInstanceIDs() async {
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            sessionRepository: FakeSessionRepository(),
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/repo"])
        )
        await viewModel.refresh()
        let start = NewSessionDraft(projectKey: "path:/repo", projectDirectory: "/repo")
        viewModel.openNewSessionDraft(start)
        let first = viewModel.uiState.pendingSessionOpen?.optimisticNavigationInstanceID
        viewModel.consumePendingSessionOpen()
        viewModel.openNewSessionDraft(start)
        let second = viewModel.uiState.pendingSessionOpen?.optimisticNavigationInstanceID
        #expect(first != nil)
        #expect(second != nil)
        #expect(first != second)
    }

    @Test func newSession_keptDraftWinsOverHomesProject() async {
        let store = NewSessionDraftStore()
        store.save(
            NewSessionDraft(projectKey: "path:/other", projectDirectory: "/other", composer: ComposerDraft(text: "half typed")),
            forProfile: homeDraftProfileKey
        )
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/repo"]),
            newSessionDraftStore: store
        )
        await viewModel.refresh()

        viewModel.openNewSessionDraft(NewSessionDraft(projectKey: "path:/repo", projectDirectory: "/repo"))

        #expect(viewModel.uiState.pendingSessionOpen?.worktree == "/other")
        #expect(store.draft(forProfile: homeDraftProfileKey)?.composer.text == "half typed")
    }

    @Test func worktreesNewSessionHereMovesTheDraftThereAndKeepsItsText() async {
        let store = NewSessionDraftStore()
        store.save(
            NewSessionDraft(projectKey: "path:/repo", projectDirectory: "/repo", composer: ComposerDraft(text: "keep")),
            forProfile: homeDraftProfileKey
        )
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/repo"]),
            newSessionDraftStore: store
        )
        await viewModel.refresh()

        await viewModel.handleWorktreeRequest(.newSession(directory: "/wt/feature"))

        #expect(viewModel.uiState.pendingSessionOpen?.id == OptimisticSessionCreate.placeholderSessionID)
        #expect(viewModel.uiState.pendingSessionOpen?.worktree == "/wt/feature")
        #expect(store.draft(forProfile: homeDraftProfileKey)?.composer.text == "keep")
    }

    @Test func homeReveal_afterStaleAbsenceIncrementsRevealToken() async {
        HomeDisplayPreferences.shared.setLastHomeHiddenAtEpochMs(nil)
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            sessionRepository: FakeSessionRepository(),
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/repo"])
        )
        await viewModel.refresh()
        viewModel.markHomeHidden(nowEpochMs: 0)
        viewModel.onHomeRevealed(nowEpochMs: SessionListScrollPin.staleAfterMs)
        #expect(viewModel.uiState.revealNewestToken == 1)
    }

    @Test func homeReveal_beforeStaleAbsenceKeepsScroll() async {
        HomeDisplayPreferences.shared.setLastHomeHiddenAtEpochMs(nil)
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            sessionRepository: FakeSessionRepository(),
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/repo"])
        )
        await viewModel.refresh()
        viewModel.markHomeHidden(nowEpochMs: 0)
        viewModel.onHomeRevealed(nowEpochMs: SessionListScrollPin.staleAfterMs - 1)
        #expect(viewModel.uiState.revealNewestToken == 0)
    }

    @Test func onSessionLongPress_opensSheetWithoutFetchingMessages() async {
        let messageRepository = FakeMessageRepository(messages: [userMessage(id: "m1", text: "Hello")])
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            messageRepository: messageRepository,
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/repo"])
        )
        await viewModel.refresh()
        viewModel.onSessionLongPress(sessionId: "s1", title: "Alpha", worktree: "/repo")

        #expect(viewModel.uiState.sessionActions.sheetVisible)
        #expect(viewModel.uiState.sessionActions.target?.sessionId == "s1")
        #expect(viewModel.uiState.sessionActions.target?.title == "Alpha")
        let fetched = await waitUntil(timeoutMs: 200) { messageRepository.listCallCount > 0 }
        #expect(fetched == false)
    }

    @Test func openSessionFork_allowsForkWhenSessionHasVisibleUserMessage() async {
        let messageRepository = FakeMessageRepository(messages: [userMessage(id: "m1", text: "Hello")])
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            messageRepository: messageRepository,
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/repo"])
        )
        await viewModel.refresh()
        viewModel.onSessionLongPress(sessionId: "s1", title: "Alpha", worktree: "/repo")
        viewModel.openSessionFork()

        #expect(viewModel.uiState.sessionActions.forkDialog.isVisible)
        #expect(await waitUntil { messageRepository.listCallCount == 1 })
        let blocked = await waitUntil(timeoutMs: 200) { viewModel.uiState.sessionActions.forkDialog.blockedMessage != nil }
        #expect(blocked == false)
    }

    @Test func openSessionFork_blocksDialogWithoutUserMessages() async {
        let sessionRepository = FakeSessionRepository()
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            sessionRepository: sessionRepository,
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/repo"])
        )
        await viewModel.refresh()
        viewModel.onSessionLongPress(sessionId: "s1", title: "Alpha", worktree: "/repo")
        viewModel.openSessionFork()

        #expect(await waitUntil { viewModel.uiState.sessionActions.forkDialog.blockedMessage?.resolved == "Nothing to fork yet" })
        #expect(viewModel.uiState.sessionActions.forkDialog.isVisible)
        await viewModel.confirmSessionFork()
        #expect(sessionRepository.forkedIDs.isEmpty)
    }

    @Test func confirmSessionFork_beforeCheckFinishesWaitsAndBlocksEmptySession() async {
        let sessionRepository = FakeSessionRepository()
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            sessionRepository: sessionRepository,
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/repo"])
        )
        await viewModel.refresh()
        viewModel.onSessionLongPress(sessionId: "s1", title: "Alpha", worktree: "/repo")
        viewModel.openSessionFork()
        await viewModel.confirmSessionFork()

        #expect(sessionRepository.forkedIDs.isEmpty)
        #expect(viewModel.uiState.sessionActions.forkDialog.isSubmitting == false)
        #expect(viewModel.uiState.sessionActions.forkDialog.blockedMessage?.resolved == "Nothing to fork yet")
    }

    @Test func openSessionFork_checkFailureLeavesForkToServer() async {
        let sessionRepository = FakeSessionRepository()
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            sessionRepository: sessionRepository,
            messageRepository: FakeMessageRepository(listError: TestError.message("offline")),
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/repo"])
        )
        await viewModel.refresh()
        viewModel.onSessionLongPress(sessionId: "s1", title: "Alpha", worktree: "/repo")
        viewModel.openSessionFork()
        await viewModel.confirmSessionFork()

        #expect(viewModel.uiState.sessionActions.forkDialog.blockedMessage == nil)
        #expect(sessionRepository.forkedIDs == ["s1"])
    }

    @Test func dismissSessionActions_clearsTarget() async {
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/repo"])
        )
        await viewModel.refresh()
        viewModel.onSessionLongPress(sessionId: "s1", title: "Alpha", worktree: "/repo")
        viewModel.dismissSessionActions()

        #expect(viewModel.uiState.sessionActions.sheetVisible == false)
        #expect(viewModel.uiState.sessionActions.target == nil)
    }

    @Test func confirmSessionRename_updatesSessionAndClosesDialog() async {
        let sessionRepository = FakeSessionRepository()
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            sessionRepository: sessionRepository,
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/repo"])
        )
        await viewModel.refresh()
        viewModel.onSessionLongPress(sessionId: "s1", title: "Alpha", worktree: "/repo")
        viewModel.openSessionRename()
        #expect(viewModel.uiState.sessionActions.renameDialog.draftTitle == "Alpha")
        #expect(viewModel.uiState.sessionActions.sheetVisible == false)

        viewModel.updateSessionRenameDraft("Beta")
        await viewModel.confirmSessionRename()

        #expect(sessionRepository.updatedTitles.map(\.title) == ["Beta"])
        #expect(viewModel.uiState.sessionActions.renameDialog.isVisible == false)
        #expect(viewModel.uiState.sessionActions.target == nil)
    }

    @Test func confirmSessionRename_emptyTitleShowsDialogError() async {
        let sessionRepository = FakeSessionRepository()
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            sessionRepository: sessionRepository,
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/repo"])
        )
        await viewModel.refresh()
        viewModel.onSessionLongPress(sessionId: "s1", title: "Alpha", worktree: "/repo")
        viewModel.openSessionRename()
        viewModel.updateSessionRenameDraft("   ")
        await viewModel.confirmSessionRename()

        #expect(sessionRepository.updatedTitles.isEmpty)
        #expect(viewModel.uiState.sessionActions.renameDialog.isVisible)
        #expect(viewModel.uiState.sessionActions.renameDialog.errorMessage?.resolved == "Enter a session title")
    }

    @Test func confirmSessionRename_unchangedTitleClosesWithoutRequest() async {
        let sessionRepository = FakeSessionRepository()
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            sessionRepository: sessionRepository,
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/repo"])
        )
        await viewModel.refresh()
        viewModel.onSessionLongPress(sessionId: "s1", title: "Alpha", worktree: "/repo")
        viewModel.openSessionRename()
        await viewModel.confirmSessionRename()

        #expect(sessionRepository.updatedTitles.isEmpty)
        #expect(viewModel.uiState.sessionActions.renameDialog.isVisible == false)
        #expect(viewModel.uiState.sessionActions.target == nil)
    }

    @Test func confirmSessionRename_failureKeepsDialogError() async {
        let sessionRepository = FakeSessionRepository(updateError: TestError.message("nope"))
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            sessionRepository: sessionRepository,
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/repo"])
        )
        await viewModel.refresh()
        viewModel.onSessionLongPress(sessionId: "s1", title: "Alpha", worktree: "/repo")
        viewModel.openSessionRename()
        viewModel.updateSessionRenameDraft("Beta")
        await viewModel.confirmSessionRename()

        #expect(viewModel.uiState.sessionActions.renameDialog.isVisible)
        #expect(viewModel.uiState.sessionActions.renameDialog.isSubmitting == false)
        #expect(viewModel.uiState.sessionActions.renameDialog.errorMessage?.resolved == "nope")
    }

    @Test func openSessionFork_suggestsForkTitle() async {
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/repo"])
        )
        await viewModel.refresh()
        viewModel.onSessionLongPress(sessionId: "s1", title: "Alpha", worktree: "/repo")
        viewModel.openSessionFork()

        #expect(viewModel.uiState.sessionActions.forkDialog.draftTitle == "Fork of Alpha")
        #expect(ProjectListHomeViewModel.suggestedForkTitle(for: "  ") == "Forked session")
    }

    @Test func confirmSessionFork_openChoiceQueuesPendingSessionOpen() async {
        let sessionRepository = FakeSessionRepository()
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            sessionRepository: sessionRepository,
            messageRepository: FakeMessageRepository(messages: [userMessage(id: "m1", text: "Hello")]),
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/repo"])
        )
        await viewModel.refresh()
        viewModel.onSessionLongPress(sessionId: "s1", title: "Alpha", worktree: "/repo")
        viewModel.openSessionFork()
        await viewModel.confirmSessionFork()

        #expect(sessionRepository.forkedIDs == ["s1"])
        #expect(sessionRepository.updatedTitles.map(\.id) == ["forked"])
        #expect(viewModel.uiState.sessionActions.forkResult.isVisible)
        #expect(viewModel.uiState.sessionActions.forkResult.forkedTitle == "Fork of Alpha")

        viewModel.chooseSessionForkOpen()
        #expect(viewModel.uiState.pendingSessionOpen?.id == "forked")
        #expect(viewModel.uiState.pendingSessionOpen?.worktree == "/repo")
        #expect(viewModel.uiState.sessionActions.forkResult.isVisible == false)
    }

    @Test func confirmSessionFork_stayChoiceKeepsHome() async {
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            messageRepository: FakeMessageRepository(messages: [userMessage(id: "m1", text: "Hello")]),
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/repo"])
        )
        await viewModel.refresh()
        viewModel.onSessionLongPress(sessionId: "s1", title: "Alpha", worktree: "/repo")
        viewModel.openSessionFork()
        await viewModel.confirmSessionFork()
        viewModel.chooseSessionForkStay()

        #expect(viewModel.uiState.pendingSessionOpen == nil)
        #expect(viewModel.uiState.sessionActions.forkResult.isVisible == false)
        #expect(viewModel.uiState.sessionActions.target == nil)
    }

    @Test func confirmSessionFork_failureKeepsDialogError() async {
        let sessionRepository = FakeSessionRepository(forkError: TestError.message("no fork"))
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            sessionRepository: sessionRepository,
            messageRepository: FakeMessageRepository(messages: [userMessage(id: "m1", text: "Hello")]),
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/repo"])
        )
        await viewModel.refresh()
        viewModel.onSessionLongPress(sessionId: "s1", title: "Alpha", worktree: "/repo")
        viewModel.openSessionFork()
        await viewModel.confirmSessionFork()

        #expect(viewModel.uiState.sessionActions.forkDialog.isVisible)
        #expect(viewModel.uiState.sessionActions.forkDialog.errorMessage?.resolved == "no fork")
        #expect(viewModel.uiState.sessionActions.forkResult.isVisible == false)
    }

    @Test func archiveSessionAction_archivesAndClearsTarget() async {
        let sessionRepository = FakeSessionRepository()
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            sessionRepository: sessionRepository,
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/repo"])
        )
        await viewModel.refresh()
        viewModel.onSessionLongPress(sessionId: "s1", title: "Alpha", worktree: "/repo")
        await viewModel.archiveSessionAction()

        #expect(sessionRepository.archivedIDs == ["s1"])
        #expect(viewModel.uiState.sessionActions.target == nil)
        #expect(viewModel.uiState.snackbar == nil)
    }

    @Test func archiveSessionAction_failureShowsSnackbar() async {
        let sessionRepository = FakeSessionRepository(archiveError: TestError.message("boom"))
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            sessionRepository: sessionRepository,
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/repo"])
        )
        await viewModel.refresh()
        viewModel.onSessionLongPress(sessionId: "s1", title: "Alpha", worktree: "/repo")
        await viewModel.archiveSessionAction()

        #expect(viewModel.uiState.snackbar?.text == "Couldn't archive session.")
        #expect(viewModel.uiState.sessionActions.actionInFlight == false)
        #expect(viewModel.uiState.sessionActions.target == nil)
    }

    @Test func confirmDeleteSessionAction_deletesAfterConfirmation() async {
        let sessionRepository = FakeSessionRepository()
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            sessionRepository: sessionRepository,
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/repo"])
        )
        await viewModel.refresh()
        viewModel.onSessionLongPress(sessionId: "s1", title: "Alpha", worktree: "/repo")
        viewModel.requestDeleteSessionAction()
        #expect(viewModel.uiState.sessionActions.deleteConfirmVisible)
        #expect(sessionRepository.deletedIDs.isEmpty)

        await viewModel.confirmDeleteSessionAction()

        #expect(sessionRepository.deletedIDs == ["s1"])
        #expect(viewModel.uiState.sessionActions.deleteConfirmVisible == false)
        #expect(viewModel.uiState.sessionActions.target == nil)
        #expect(viewModel.uiState.snackbar == nil)
    }

    @Test func confirmDeleteSessionAction_failureShowsSnackbar() async {
        let sessionRepository = FakeSessionRepository(deleteError: TestError.message("boom"))
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            sessionRepository: sessionRepository,
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/repo"])
        )
        await viewModel.refresh()
        viewModel.onSessionLongPress(sessionId: "s1", title: "Alpha", worktree: "/repo")
        viewModel.requestDeleteSessionAction()
        await viewModel.confirmDeleteSessionAction()

        #expect(viewModel.uiState.snackbar?.text == "Couldn't delete session.")
        #expect(viewModel.uiState.sessionActions.target == nil)
    }

    @Test func returningToHome_readyIdsBeforeStatuses_doesNotFlashReady() async {
        let sessions = [
            Session(id: "ses-1", title: "Alpha", slug: nil, projectID: nil, directory: "/repo", parentID: nil, updatedAtEpochMs: 1),
        ]
        let sessionLive = ControllableSessionLiveStore()
        let statusLive = ControllableStatusLiveStore()
        let readyLive = ControllableReadyStore()
        sessionLive.emit(directory: "/repo", sessions: sessions)
        readyLive.emit(directory: "/repo", ids: ["ses-1"])
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            sessionRepository: FakeSessionRepository(sessions: sessions),
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/repo"]),
            sessionLiveStoreOverride: sessionLive,
            sessionStatusLiveStoreOverride: statusLive,
            sessionReadyStoreOverride: readyLive
        )

        await viewModel.refresh()
        var flashedReady = false
        let deadline = Date().addingTimeInterval(0.4)
        while Date() < deadline {
            if homeSession(viewModel, id: "ses-1")?.isReady == true,
               homeSession(viewModel, id: "ses-1")?.busyStatus == nil
            {
                flashedReady = true
                break
            }
            try? await Task.sleep(for: .milliseconds(10))
        }
        #expect(!flashedReady)

        statusLive.emit(
            directory: "/repo",
            statuses: ["ses-1": SessionStatus(sessionID: "ses-1", raw: ["type": "busy"])]
        )
        let working = await waitUntil {
            homeSession(viewModel, id: "ses-1")?.busyStatus == .running
        }
        #expect(working)
    }

    @Test func refreshWhileLive_doesNotClobberWorkingStatus() async {
        let sessions = [
            Session(id: "ses-1", title: "Alpha", slug: nil, projectID: nil, directory: "/repo", parentID: nil, updatedAtEpochMs: 1),
        ]
        let sessionLive = ControllableSessionLiveStore()
        let statusLive = ControllableStatusLiveStore()
        let readyLive = ControllableReadyStore()
        sessionLive.emit(directory: "/repo", sessions: sessions)
        readyLive.emit(directory: "/repo", ids: ["ses-1"])
        statusLive.emit(
            directory: "/repo",
            statuses: ["ses-1": SessionStatus(sessionID: "ses-1", raw: ["type": "busy"])]
        )
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            sessionRepository: FakeSessionRepository(sessions: sessions),
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/repo"]),
            sessionLiveStoreOverride: sessionLive,
            sessionStatusLiveStoreOverride: statusLive,
            sessionReadyStoreOverride: readyLive
        )
        await viewModel.refresh()
        let working = await waitUntil {
            homeSession(viewModel, id: "ses-1")?.busyStatus == .running
        }
        #expect(working)

        await viewModel.refresh()
        #expect(homeSession(viewModel, id: "ses-1")?.busyStatus == .running)
        #expect(homeSession(viewModel, id: "ses-1")?.isReady == true)
    }

    @Test func liveStatus_runningChildMarksIdleRoot() async {
        let sessions = [
            Session(id: "root", title: "Issue", slug: nil, projectID: nil, directory: "/repo", parentID: nil, updatedAtEpochMs: 2),
            Session(id: "child", title: "Subagent", slug: nil, projectID: nil, directory: "/repo", parentID: "root", updatedAtEpochMs: 1),
        ]
        let repository = FakeSessionRepository(sessions: sessions)
        let sessionLive = ControllableSessionLiveStore()
        sessionLive.ancestry = fetchingAncestry(repository)
        let statusLive = ControllableStatusLiveStore()
        let readyLive = ControllableReadyStore()
        // Home's window holds roots only; the child is found by asking for it.
        sessionLive.emit(directory: "/repo", sessions: [sessions[0]])
        readyLive.emit(directory: "/repo", ids: [])
        statusLive.emit(
            directory: "/repo",
            statuses: ["child": SessionStatus(sessionID: "child", raw: ["type": "busy"])]
        )
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            sessionRepository: repository,
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/repo"]),
            sessionLiveStoreOverride: sessionLive,
            sessionStatusLiveStoreOverride: statusLive,
            sessionReadyStoreOverride: readyLive
        )
        await viewModel.refresh()

        let working = await waitUntil {
            homeSession(viewModel, id: "root")?.busyStatus == .running
        }
        #expect(working)
        #expect(homeSession(viewModel, id: "child") == nil)
        #expect(repository.fetchedIDs == ["child"])
    }

    @Test func liveStatus_busyGrandchildWithUnknownParentsMarksItsRoot() async {
        let sessions = [
            Session(id: "other", title: "Other", slug: nil, projectID: nil, directory: "/repo", parentID: nil, updatedAtEpochMs: 3),
            Session(id: "root", title: "Issue", slug: nil, projectID: nil, directory: "/repo", parentID: nil, updatedAtEpochMs: 2),
            Session(id: "child", title: "Plan", slug: nil, projectID: nil, directory: "/repo", parentID: "root", updatedAtEpochMs: 1),
            Session(id: "grandchild", title: "Explore", slug: nil, projectID: nil, directory: "/repo", parentID: "child", updatedAtEpochMs: 1),
        ]
        let repository = FakeSessionRepository(sessions: sessions)
        let sessionLive = ControllableSessionLiveStore()
        sessionLive.ancestry = fetchingAncestry(repository)
        let statusLive = ControllableStatusLiveStore()
        let readyLive = ControllableReadyStore()
        sessionLive.emit(directory: "/repo", sessions: Array(sessions.prefix(2)))
        readyLive.emit(directory: "/repo", ids: [])
        statusLive.emit(
            directory: "/repo",
            statuses: ["grandchild": SessionStatus(sessionID: "grandchild", raw: ["type": "busy"])]
        )
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            sessionRepository: repository,
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/repo"]),
            sessionLiveStoreOverride: sessionLive,
            sessionStatusLiveStoreOverride: statusLive,
            sessionReadyStoreOverride: readyLive
        )
        await viewModel.refresh()

        // Two lookups (grandchild, then child) and a rebuild each run in background tasks; wait
        // for the walk to reach the root rather than for whatever the first rebuild showed.
        let working = await waitUntil {
            repository.fetchedIDs == ["grandchild", "child"]
                && homeSession(viewModel, id: "root")?.busyStatus == .running
        }
        #expect(working)
        #expect(repository.fetchedIDs == ["grandchild", "child"])
        #expect(homeSession(viewModel, id: "other")?.busyStatus == nil)
    }

    @Test func liveStatus_busyRootOutsideTheWindowIsListedUntilItsFamilyIdles() async {
        let recent = Session(id: "recent", title: "Recent", slug: nil, projectID: nil, directory: "/repo", parentID: nil, updatedAtEpochMs: 9)
        let old = Session(id: "old", title: "Old", slug: nil, projectID: nil, directory: "/repo", parentID: nil, updatedAtEpochMs: 1)
        let oldChild = Session(id: "old-child", title: "Sub", slug: nil, projectID: nil, directory: "/repo", parentID: "old", updatedAtEpochMs: 1)
        let elsewhere = Session(id: "elsewhere", title: "Else", slug: nil, projectID: nil, directory: "/other", parentID: nil, updatedAtEpochMs: 5)
        let repository = FakeSessionRepository(sessions: [recent, old, oldChild, elsewhere])
        let sessionLive = ControllableSessionLiveStore()
        sessionLive.ancestry = fetchingAncestry(repository)
        let statusLive = ControllableStatusLiveStore()
        let readyLive = ControllableReadyStore()
        sessionLive.emit(directory: "/repo", sessions: [recent], hasMore: true)
        readyLive.emit(directory: "/repo", ids: [])
        statusLive.emit(
            directory: "/repo",
            statuses: [
                "old-child": SessionStatus(sessionID: "old-child", raw: ["type": "busy"]),
                "elsewhere": SessionStatus(sessionID: "elsewhere", raw: ["type": "busy"]),
            ]
        )
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            sessionRepository: repository,
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/repo"]),
            sessionLiveStoreOverride: sessionLive,
            sessionStatusLiveStoreOverride: statusLive,
            sessionReadyStoreOverride: readyLive
        )
        await viewModel.refresh()

        let merged = await waitUntil {
            homeSession(viewModel, id: "old")?.busyStatus == .running
        }
        #expect(merged)
        // Busy in another directory: not this section's row.
        #expect(homeSession(viewModel, id: "elsewhere") == nil)
        guard case let .loaded(sections, _, _, _) = viewModel.uiState.content else {
            Issue.record("Expected loaded")
            return
        }
        #expect(sections.first?.allSessions.map(\.id) == ["recent", "old"])
        // The window edge stays the window's own, not the merged row's.
        #expect(sections.first?.oldestWindowUpdatedAtEpochMs == 9)

        statusLive.emit(directory: "/repo", statuses: [:])
        let dropped = await waitUntil {
            homeSession(viewModel, id: "old") == nil
        }
        #expect(dropped)
        #expect(homeSession(viewModel, id: "recent") != nil)
    }

    @Test func loadMoreSessions_growsEveryDirectoryInTheScopeThatHasMore() async {
        let sessionLive = ControllableSessionLiveStore()
        let statusLive = ControllableStatusLiveStore()
        let readyLive = ControllableReadyStore()
        for directory in ["/repo", "/other", "/done"] {
            let session = Session(
                id: "s\(directory)", title: directory, slug: nil, projectID: nil,
                directory: directory, parentID: nil, updatedAtEpochMs: 1
            )
            sessionLive.emit(directory: directory, sessions: [session], hasMore: directory != "/done")
            readyLive.emit(directory: directory, ids: [])
            statusLive.emit(directory: directory, statuses: [:])
        }
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/repo", "/other", "/done"]),
            sessionLiveStoreOverride: sessionLive,
            sessionStatusLiveStoreOverride: statusLive,
            sessionReadyStoreOverride: readyLive
        )
        await viewModel.refresh()
        let loaded = await waitUntil { homeSession(viewModel, id: "s/done") != nil && homeSession(viewModel, id: "s/repo") != nil }
        #expect(loaded)

        viewModel.loadMoreSessions(scopeId: HomeProjectGrouping.pathKeyPrefix + "/repo")
        #expect(await waitUntil { !viewModel.uiState.isLoadingMoreSessions })
        #expect(sessionLive.loadMoreDirectories == ["/repo"])

        viewModel.loadMoreSessions(scopeId: SessionListFilterTab.allId)
        #expect(await waitUntil { !viewModel.uiState.isLoadingMoreSessions })
        #expect(sessionLive.loadMoreDirectories.sorted() == ["/other", "/repo", "/repo"])

        // Nothing in scope has more: no request.
        viewModel.loadMoreSessions(scopeId: HomeProjectGrouping.pathKeyPrefix + "/done")
        #expect(!viewModel.uiState.isLoadingMoreSessions)
        #expect(sessionLive.loadMoreDirectories.count == 3)
    }

    @Test func canLoadMoreSessions_followsTheWindowAndSkipsFailedRefreshes() async {
        let sessionLive = ControllableSessionLiveStore()
        let statusLive = ControllableStatusLiveStore()
        let readyLive = ControllableReadyStore()
        let session = Session(
            id: "s", title: "Alpha", slug: nil, projectID: nil,
            directory: "/repo", parentID: nil, updatedAtEpochMs: 1
        )
        // A cache seed never says more follow.
        sessionLive.emit(directory: "/repo", sessions: [session], isFromCache: true)
        readyLive.emit(directory: "/repo", ids: [])
        statusLive.emit(directory: "/repo", statuses: [:])
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/repo"]),
            sessionLiveStoreOverride: sessionLive,
            sessionStatusLiveStoreOverride: statusLive,
            sessionReadyStoreOverride: readyLive
        )
        await viewModel.refresh()
        #expect(await waitUntil { homeSession(viewModel, id: "s") != nil })
        #expect(!viewModel.canLoadMoreSessions(scopeId: SessionListFilterTab.allId))

        // The live window with the same rows says more follow: the list can page again.
        sessionLive.emit(directory: "/repo", sessions: [session], hasMore: true)
        #expect(await waitUntil { viewModel.canLoadMoreSessions(scopeId: SessionListFilterTab.allId) })

        // A failed refresh keeps the rows but stops paging, so the list never retries in a loop.
        sessionLive.emit(directory: "/repo", sessions: [session], loadFailed: true, hasMore: true)
        #expect(await waitUntil { !viewModel.canLoadMoreSessions(scopeId: SessionListFilterTab.allId) })
        viewModel.loadMoreSessions(scopeId: SessionListFilterTab.allId)
        #expect(!viewModel.uiState.isLoadingMoreSessions)
        #expect(sessionLive.loadMoreDirectories.isEmpty)
    }

    @Test func liveStatus_mapsRetryingAndHidesUntilSeeded() async {
        let sessions = [
            Session(id: "ses-1", title: "Alpha", slug: nil, projectID: nil, directory: "/repo", parentID: nil, updatedAtEpochMs: 1),
        ]
        let sessionLive = ControllableSessionLiveStore()
        let statusLive = ControllableStatusLiveStore()
        let readyLive = ControllableReadyStore()
        sessionLive.emit(directory: "/repo", sessions: sessions)
        readyLive.emit(directory: "/repo", ids: ["ses-1"])
        statusLive.emit(
            directory: "/repo",
            snapshot: SessionActivitySnapshot(entries: [:], seeded: false)
        )
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            sessionRepository: FakeSessionRepository(sessions: sessions),
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/repo"]),
            sessionLiveStoreOverride: sessionLive,
            sessionStatusLiveStoreOverride: statusLive,
            sessionReadyStoreOverride: readyLive
        )
        await viewModel.refresh()
        let unseeded = await waitUntil {
            homeSession(viewModel, id: "ses-1") != nil
        }
        #expect(unseeded)
        #expect(homeSession(viewModel, id: "ses-1")?.busyStatus == nil)
        #expect(homeSession(viewModel, id: "ses-1")?.isReady == false)

        statusLive.emit(
            directory: "/repo",
            statuses: ["ses-1": SessionStatus(sessionID: "ses-1", raw: ["type": "retry", "attempt": "2"])]
        )
        let retrying = await waitUntil {
            homeSession(viewModel, id: "ses-1")?.busyStatus == .retrying(attempt: 2)
        }
        #expect(retrying)
        #expect(homeSession(viewModel, id: "ses-1")?.isReady == true)
    }

    @Test func liveStatus_cachedRunningMapsStaleUntilServer() async {
        let sessions = [
            Session(id: "ses-1", title: "Alpha", slug: nil, projectID: nil, directory: "/repo", parentID: nil, updatedAtEpochMs: 1),
        ]
        let sessionLive = ControllableSessionLiveStore()
        let statusLive = ControllableStatusLiveStore()
        let readyLive = ControllableReadyStore()
        sessionLive.emit(directory: "/repo", sessions: sessions)
        readyLive.emit(directory: "/repo", ids: [])
        statusLive.emit(
            directory: "/repo",
            snapshot: SessionActivitySnapshot(
                entries: [
                    "ses-1": SessionActivityEntry(activity: .running, source: .cached, observedAtMs: 1),
                ],
                seeded: false,
                fromCache: true
            )
        )
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            sessionRepository: FakeSessionRepository(sessions: sessions),
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/repo"]),
            sessionLiveStoreOverride: sessionLive,
            sessionStatusLiveStoreOverride: statusLive,
            sessionReadyStoreOverride: readyLive
        )
        await viewModel.refresh()
        let cached = await waitUntil {
            homeSession(viewModel, id: "ses-1")?.busyStatus == .running
                && homeSession(viewModel, id: "ses-1")?.statusIsStale == true
        }
        #expect(cached)
        #expect(homeSession(viewModel, id: "ses-1")?.isReady == false)

        statusLive.emit(
            directory: "/repo",
            statuses: ["ses-1": SessionStatus(sessionID: "ses-1", raw: ["type": "busy"])]
        )
        let live = await waitUntil {
            homeSession(viewModel, id: "ses-1")?.busyStatus == .running
                && homeSession(viewModel, id: "ses-1")?.statusIsStale == false
        }
        #expect(live)
    }

    // MARK: - Server unread (v2 session.viewed)

    @Test func v2_serverUnreadMapsOutcomeAndIgnoresReadyIds() async {
        var done = Session(id: "ses-done", title: "Done", slug: nil, projectID: nil, directory: "/repo", parentID: nil, updatedAtEpochMs: 4)
        done.idleAtEpochMs = 100
        // Missing outcome (older v2 server) reads as succeeded → Done.
        done.idleOutcome = nil
        var failed = Session(id: "ses-failed", title: "Failed", slug: nil, projectID: nil, directory: "/repo", parentID: nil, updatedAtEpochMs: 3)
        failed.idleAtEpochMs = 100
        failed.viewedAtEpochMs = 50
        failed.idleOutcome = .failed
        var stopped = Session(id: "ses-stopped", title: "Stopped", slug: nil, projectID: nil, directory: "/repo", parentID: nil, updatedAtEpochMs: 2)
        stopped.idleAtEpochMs = 100
        stopped.idleOutcome = .interrupted
        var read = Session(id: "ses-read", title: "Read", slug: nil, projectID: nil, directory: "/repo", parentID: nil, updatedAtEpochMs: 1)
        read.idleAtEpochMs = 100
        read.viewedAtEpochMs = 100
        read.idleOutcome = .succeeded
        let sessions = [done, failed, stopped, read]
        let sessionLive = ControllableSessionLiveStore()
        let statusLive = ControllableStatusLiveStore()
        let readyLive = ControllableReadyStore()
        sessionLive.emit(directory: "/repo", sessions: sessions)
        // Local Ready ids are v1 only; v2 must ignore them.
        readyLive.emit(directory: "/repo", ids: ["ses-read"])
        statusLive.emit(directory: "/repo", statuses: [:])
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            sessionRepository: FakeSessionRepository(sessions: sessions),
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/repo"]),
            serverProtocol: .v2,
            sessionLiveStoreOverride: sessionLive,
            sessionStatusLiveStoreOverride: statusLive,
            sessionReadyStoreOverride: readyLive
        )

        await viewModel.refresh()
        let mapped = await waitUntil {
            homeSession(viewModel, id: "ses-done")?.sessionListStatus() == .done
        }
        #expect(mapped)
        #expect(homeSession(viewModel, id: "ses-done")?.unreadOutcome == .succeeded)
        #expect(homeSession(viewModel, id: "ses-read")?.unreadOutcome == nil)
        #expect(homeSession(viewModel, id: "ses-failed")?.sessionListStatus() == .failed)
        #expect(homeSession(viewModel, id: "ses-stopped")?.sessionListStatus() == .stopped)
        #expect(homeSession(viewModel, id: "ses-read")?.sessionListStatus() == .idle)
        #expect(homeSession(viewModel, id: "ses-read")?.isReady == false)
    }

    @Test func v2_runningWinsOverServerUnread() async {
        var session = Session(id: "ses-1", title: "Alpha", slug: nil, projectID: nil, directory: "/repo", parentID: nil, updatedAtEpochMs: 1)
        session.idleAtEpochMs = 100
        let sessionLive = ControllableSessionLiveStore()
        let statusLive = ControllableStatusLiveStore()
        sessionLive.emit(directory: "/repo", sessions: [session])
        statusLive.emit(
            directory: "/repo",
            statuses: ["ses-1": SessionStatus(sessionID: "ses-1", raw: ["type": "busy"])]
        )
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            sessionRepository: FakeSessionRepository(sessions: [session]),
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/repo"]),
            serverProtocol: .v2,
            sessionLiveStoreOverride: sessionLive,
            sessionStatusLiveStoreOverride: statusLive,
            sessionReadyStoreOverride: ControllableReadyStore()
        )

        await viewModel.refresh()
        let running = await waitUntil {
            homeSession(viewModel, id: "ses-1")?.sessionListStatus() == .running
        }
        #expect(running)
    }

    /// The server's read state shows Done before status arrives, so Recent keeps the session from
    /// the first paint; seeded status keeps it Done.
    @Test func v2_serverUnreadShowsBeforeStatusSeeded() async {
        var session = Session(id: "ses-1", title: "Alpha", slug: nil, projectID: nil, directory: "/repo", parentID: nil, updatedAtEpochMs: 1)
        session.idleAtEpochMs = 100
        let sessionLive = ControllableSessionLiveStore()
        let statusLive = ControllableStatusLiveStore()
        sessionLive.emit(directory: "/repo", sessions: [session])
        statusLive.emit(directory: "/repo", snapshot: SessionActivitySnapshot(entries: [:], seeded: false))
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            sessionRepository: FakeSessionRepository(sessions: [session]),
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/repo"]),
            serverProtocol: .v2,
            sessionLiveStoreOverride: sessionLive,
            sessionStatusLiveStoreOverride: statusLive,
            sessionReadyStoreOverride: ControllableReadyStore()
        )

        await viewModel.refresh()
        let listed = await waitUntil { homeSession(viewModel, id: "ses-1") != nil }
        #expect(listed)
        #expect(homeSession(viewModel, id: "ses-1")?.sessionListStatus() == .done)

        statusLive.emit(directory: "/repo", statuses: [:])
        let done = await waitUntil {
            homeSession(viewModel, id: "ses-1")?.sessionListStatus() == .done
        }
        #expect(done)
    }

    @Test func v1_keepsLocalReadyAndIgnoresServerFields() async {
        var session = Session(id: "ses-1", title: "Alpha", slug: nil, projectID: nil, directory: "/repo", parentID: nil, updatedAtEpochMs: 1)
        // A v1 session never carries these, but even if it did v1 must not read them.
        session.idleAtEpochMs = 100
        session.idleOutcome = .failed
        let sessionLive = ControllableSessionLiveStore()
        let statusLive = ControllableStatusLiveStore()
        let readyLive = ControllableReadyStore()
        sessionLive.emit(directory: "/repo", sessions: [session])
        readyLive.emit(directory: "/repo", ids: ["ses-1"])
        statusLive.emit(directory: "/repo", statuses: [:])
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            sessionRepository: FakeSessionRepository(sessions: [session]),
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/repo"]),
            sessionLiveStoreOverride: sessionLive,
            sessionStatusLiveStoreOverride: statusLive,
            sessionReadyStoreOverride: readyLive
        )

        await viewModel.refresh()
        let ready = await waitUntil {
            homeSession(viewModel, id: "ses-1")?.sessionListStatus() == .ready
        }
        #expect(ready)
        #expect(homeSession(viewModel, id: "ses-1")?.unreadOutcome == nil)
    }

    // MARK: - First load of a newly added project (#741)

    @Test func addProject_newProject_exposesLoadingAfterGraceThenLoadsRows() async {
        let stores = ProjectLoadStores()
        let clock = ManualTestClock()
        let viewModel = stores.viewModel(
            initial: ["/one", "/three"],
            timing: ProjectLoadTiming(grace: .milliseconds(400), minimumVisible: .zero, slowThreshold: .seconds(60), timeout: .seconds(60)),
            clock: clock
        )
        await viewModel.refresh()

        await viewModel.addProject(worktree: "/two")
        // Home is on All (three projects); the new project takes the scope anyway.
        #expect(viewModel.uiState.pendingScopeRequest?.filterID == "/two")
        #expect((viewModel.uiState.pendingScopeRequest?.overridesAll ?? false))
        // Grace, slow and timeout timers are all waiting.
        #expect(await waitUntil { clock.pendingSleeps == 3 })
        // Inside the grace delay nothing reads as loading yet.
        clock.advance(by: .milliseconds(399))
        #expect(viewModel.uiState.projectLoadStates["/two"] == nil)
        clock.advance(by: .milliseconds(1))
        #expect(await waitUntil { viewModel.uiState.projectLoadStates["/two"] == .loading(isSlow: false) })

        // A cached publish is not the server answer.
        stores.sessions.emit(directory: "/two", sessions: [], isFromCache: true)
        try? await Task.sleep(for: .milliseconds(50))
        #expect(viewModel.uiState.projectLoadStates["/two"] == .loading(isSlow: false))

        stores.sessions.emit(directory: "/two", sessions: [projectLoadSession("two-1", directory: "/two")])
        #expect(await waitUntil {
            viewModel.uiState.projectLoadStates["/two"] == nil && homeSession(viewModel, id: "two-1") != nil
        })
    }

    @Test func addProject_loadInsideGrace_neverExposesLoading() async {
        let stores = ProjectLoadStores()
        // The test clock stands still, so the load lands inside the grace however busy the run
        // is; the test watches until the load lands instead of a fixed window.
        let clock = ManualTestClock()
        let viewModel = stores.viewModel(
            initial: ["/one"],
            timing: ProjectLoadTiming(grace: .milliseconds(300), minimumVisible: .milliseconds(500), slowThreshold: .seconds(60), timeout: .seconds(60)),
            clock: clock
        )
        await viewModel.refresh()

        await viewModel.addProject(worktree: "/two")
        stores.sessions.emit(directory: "/two", sessions: [projectLoadSession("two-1", directory: "/two")])

        var exposed = false
        let deadline = ContinuousClock.now + TestWait.backstop
        while homeSession(viewModel, id: "two-1") == nil, ContinuousClock.now < deadline {
            if viewModel.uiState.projectLoadStates["/two"] != nil { exposed = true }
            try? await Task.sleep(for: .milliseconds(5))
        }
        if viewModel.uiState.projectLoadStates["/two"] != nil { exposed = true }
        #expect(!exposed)
        #expect(homeSession(viewModel, id: "two-1") != nil)
        // The landed load cancelled its timers; the grace passing later shows nothing.
        #expect(await waitUntil { clock.pendingSleeps == 0 })
        clock.advance(by: .seconds(1))
        await Task.yield()
        #expect(viewModel.uiState.projectLoadStates["/two"] == nil)
    }

    @Test func addProject_zeroSessions_clearsLoadingToEmptyProject() async {
        let stores = ProjectLoadStores()
        let viewModel = stores.viewModel(initial: ["/one"], timing: .immediate)
        await viewModel.refresh()

        await viewModel.addProject(worktree: "/two")
        #expect(await waitUntil { viewModel.uiState.projectLoadStates["/two"] == .loading(isSlow: false) })

        stores.sessions.emit(directory: "/two", sessions: [])
        #expect(await waitUntil { viewModel.uiState.projectLoadStates["/two"] == nil })
        guard case let .loaded(sections, _, _, _) = viewModel.uiState.content else {
            Issue.record("Expected loaded")
            return
        }
        #expect(sections.first { $0.worktree == "/two" }?.allSessions.isEmpty == true)
    }

    @Test func addProject_exposedLoadingStaysForMinimumVisibleTime() async {
        let stores = ProjectLoadStores()
        let clock = ManualTestClock()
        let viewModel = stores.viewModel(
            initial: ["/one"],
            timing: ProjectLoadTiming(grace: .zero, minimumVisible: .milliseconds(500), slowThreshold: .seconds(60), timeout: .seconds(60)),
            clock: clock
        )
        await viewModel.refresh()

        await viewModel.addProject(worktree: "/two")
        #expect(await waitUntil { viewModel.uiState.projectLoadStates["/two"] == .loading(isSlow: false) })
        // The slow and timeout timers are waiting; loading has shown for 100 ms.
        #expect(await waitUntil { clock.pendingSleeps == 2 })
        clock.advance(by: .milliseconds(100))

        stores.sessions.emit(directory: "/two", sessions: [projectLoadSession("two-1", directory: "/two")])
        // Rows land at once; the loading marker holds for the rest of its minimum time.
        #expect(await waitUntil { homeSession(viewModel, id: "two-1") != nil })
        #expect(await waitUntil { clock.pendingSleeps == 1 && clock.requestedSleeps.last == .milliseconds(400) })
        #expect(viewModel.uiState.projectLoadStates["/two"] == .loading(isSlow: false))
        clock.advance(by: .milliseconds(399))
        #expect(viewModel.uiState.projectLoadStates["/two"] == .loading(isSlow: false))
        clock.advance(by: .milliseconds(1))
        #expect(await waitUntil { viewModel.uiState.projectLoadStates["/two"] == nil })
    }

    @Test func addProject_storeFailure_failsThenRetryLoads() async {
        let stores = ProjectLoadStores()
        let viewModel = stores.viewModel(initial: ["/one"], timing: .immediate)
        await viewModel.refresh()

        await viewModel.addProject(worktree: "/two")
        stores.sessions.emit(directory: "/two", sessions: [], isFromCache: true, loadFailed: true)
        #expect(await waitUntil {
            viewModel.uiState.projectLoadStates["/two"] == .failed(message: ProjectLoadState.failedMessage)
        })
        #expect(ProjectLoadState.failedMessage == "Couldn\u{2019}t load sessions")

        await viewModel.retryProjectLoad(worktree: "/two")
        #expect(viewModel.uiState.projectLoadStates["/two"] == .loading(isSlow: false))
        #expect(stores.sessions.invalidatedDirectories.contains("/two"))

        stores.sessions.emit(directory: "/two", sessions: [projectLoadSession("two-1", directory: "/two")])
        #expect(await waitUntil {
            viewModel.uiState.projectLoadStates["/two"] == nil && homeSession(viewModel, id: "two-1") != nil
        })
    }

    @Test func addProject_failedThenAutomaticSuccess_loads() async {
        let stores = ProjectLoadStores()
        let viewModel = stores.viewModel(initial: ["/one"], timing: .immediate)
        await viewModel.refresh()

        await viewModel.addProject(worktree: "/two")
        stores.sessions.emit(directory: "/two", sessions: [], isFromCache: true, loadFailed: true)
        #expect(await waitUntil {
            viewModel.uiState.projectLoadStates["/two"] == .failed(message: ProjectLoadState.failedMessage)
        })

        // The coordinator's own retry succeeds later.
        stores.sessions.emit(directory: "/two", sessions: [])
        #expect(await waitUntil { viewModel.uiState.projectLoadStates["/two"] == nil })
    }

    @Test func addProject_slowLoad_marksSlowAfterThreshold() async {
        let stores = ProjectLoadStores()
        let clock = ManualTestClock()
        let viewModel = stores.viewModel(
            initial: ["/one"],
            timing: ProjectLoadTiming(grace: .zero, minimumVisible: .zero, slowThreshold: .seconds(4), timeout: .seconds(60)),
            clock: clock
        )
        await viewModel.refresh()

        await viewModel.addProject(worktree: "/two")
        #expect(await waitUntil { viewModel.uiState.projectLoadStates["/two"] == .loading(isSlow: false) })
        #expect(await waitUntil { clock.pendingSleeps == 2 })
        clock.advance(by: .milliseconds(3_999))
        #expect(viewModel.uiState.projectLoadStates["/two"] == .loading(isSlow: false))
        clock.advance(by: .milliseconds(1))
        #expect(await waitUntil { viewModel.uiState.projectLoadStates["/two"] == .loading(isSlow: true) })
    }

    @Test func addProject_noOutcome_failsAfterSafetyTimeout() async {
        let stores = ProjectLoadStores()
        let clock = ManualTestClock()
        let viewModel = stores.viewModel(
            initial: ["/one"],
            timing: ProjectLoadTiming(grace: .zero, minimumVisible: .zero, slowThreshold: .seconds(60), timeout: .seconds(30)),
            clock: clock
        )
        await viewModel.refresh()

        await viewModel.addProject(worktree: "/two")
        #expect(await waitUntil { viewModel.uiState.projectLoadStates["/two"] == .loading(isSlow: false) })
        #expect(await waitUntil { clock.pendingSleeps == 2 })
        clock.advance(by: .milliseconds(29_999))
        #expect(viewModel.uiState.projectLoadStates["/two"] == .loading(isSlow: false))
        clock.advance(by: .milliseconds(1))
        #expect(await waitUntil {
            viewModel.uiState.projectLoadStates["/two"] == .failed(message: ProjectLoadState.failedMessage)
        })
    }

    @Test func removeProject_clearsItsLoadState() async {
        let stores = ProjectLoadStores()
        let viewModel = stores.viewModel(initial: ["/one"], timing: .immediate)
        await viewModel.refresh()

        await viewModel.addProject(worktree: "/two")
        stores.sessions.emit(directory: "/two", sessions: [], isFromCache: true, loadFailed: true)
        #expect(await waitUntil { viewModel.uiState.projectLoadStates["/two"] != nil })

        viewModel.requestRemoveProject(worktree: "/two")
        await viewModel.confirmRemoveProject()
        #expect(viewModel.uiState.projectLoadStates.isEmpty)
    }

    @Test func viewModel_deallocatesAfterItsOwnerDropsIt() async throws {
        let reference = WeakViewModelReference()
        makeAndDropViewModel(into: reference)
        // A discarded Home model must not keep itself alive through the live-update stream; a
        // leaked model keeps refreshing on every profile save.
        #expect(await waitUntil { reference.viewModel == nil })
    }

    @Test func homeChromeProjects_carryLoadIntoScopeTabs() {
        let section = ProjectSectionItem(
            id: "/two",
            worktree: "/two",
            displayName: "two",
            pathSubtitle: "/two",
            badge: .fixed("T", .cyan),
            allSessions: [],
            loadError: nil
        )
        let projects = HomeProjectGrouping.group(addedPaths: [section.worktree], resolutions: [:])
        let load = SessionListHomeChrome.projectLoad(projects[0], loadStates: ["/two": .loading(isSlow: true)])
        #expect(load == .loading(isSlow: true))
        let tabs = SessionListHomeChrome.filterTabs(
            projects: projects,
            loads: [projects[0].key: load].compactMapValues { $0 }
        )
        #expect(tabs.first?.load == .loading(isSlow: true))
        #expect(tabs.first?.load?.subtitle == "Still loading\u{2026}")
    }
}

/// The switched-to server's cached sessions, held back until `open()`: a slow cache read.
private final class SlowSwitchPaintCache: SessionCache, @unchecked Sendable {
    private let lock = NSLock()
    private var isOpen = false
    private let sessions: [Session]

    init(sessions: [Session]) {
        self.sessions = sessions
    }

    func open() {
        lock.withLock { isOpen = true }
    }

    func seedSessions(worktree: String) async -> [Session]? { nil }
    func seedSessions(worktree: String, connectionID: String) async -> [Session]? {
        while !lock.withLock({ isOpen }) {
            try? await Task.sleep(for: .milliseconds(5))
        }
        return sessions
    }
    func rememberSessions(worktree: String, sessions: [Session]) async {}
    func openMessages(sessionID: String, worktree: String) -> any SessionMessageCacheHandle {
        NoOpSessionCache.shared.openMessages(sessionID: sessionID, worktree: worktree)
    }
    func purgeWorktree(serverBaseURL: String, worktree: String) async {}
    func clearAll() async {}
    func estimatedSizeBytes() async -> Int64 { 0 }
    func maintainThumbnails() async {}
}

@MainActor
private func homeSession(_ viewModel: ProjectListHomeViewModel, id: String) -> SessionListItem? {
    guard case let .loaded(sections, _, _, _) = viewModel.uiState.content else { return nil }
    return sections.flatMap(\.allSessions).first { $0.id == id }
}

/// What Home's list reports once its rows are on screen (#1124).
@MainActor
private func showHomeRowsOnScreen(_ viewModel: ProjectListHomeViewModel) {
    guard case let .loaded(sections, _, _, _) = viewModel.uiState.content else { return }
    let rows = sections.crossProjectSessionListSessions(projects: viewModel.uiState.projects)
    viewModel.showBranches(.homeRows, rows.map(\.directory))
}

@MainActor
private final class WeakViewModelReference {
    weak var viewModel: ProjectListHomeViewModel?
}

/// Builds a Home model and drops it. A strong capture in its observation task would keep it alive.
@MainActor
private func makeAndDropViewModel(into reference: WeakViewModelReference) {
    reference.viewModel = makeViewModel(projectRepository: FakeProjectRepository())
}

@MainActor
private func makeViewModel(
    projectRepository: any ProjectRepository,
    filesystemRepository: any FilesystemRepository = FakeFilesystemRepository(),
    sessionRepository: any SessionRepository = FakeSessionRepository(),
    messageRepository: any MessageRepository = FakeMessageRepository(),
    connectionProfileStore: FakeConnectionProfileStore = FakeConnectionProfileStore(),
    eventStream: FakeForegroundEventStream? = nil,
    serverProtocol: ServerProtocol? = nil,
    invalidationAckTimeoutMs: Int = LiveStoreRefreshPolicy.invalidationAckTimeoutMs,
    sessionLiveStoreOverride: (any SessionLiveStore)? = nil,
    sessionStatusLiveStoreOverride: (any SessionStatusLiveStore)? = nil,
    sessionReadyStoreOverride: (any SessionReadyStore)? = nil,
    projectLoadTiming: ProjectLoadTiming = .standard,
    projectLoadClock: ProjectLoadClock = .continuous,
    worktreeRepository: any WorktreeRepository = UnavailableWorktreeRepository(),
    branchRetryDelays: [Duration] = [.seconds(1), .seconds(3)],
    worktreeInventoryCache: WorktreeInventoryCache = WorktreeInventoryCache(),
    connectionProbing: (any ConnectionProbing)? = nil,
    sessionCache: any SessionCache = NoOpSessionCache.shared,
    initialProfile: ConnectionProfile = ConnectionProfile(baseURL: "http://127.0.0.1:4096/", username: "opencode", password: ""),
    newSessionDraftStore: NewSessionDraftStore? = nil,
    permissionLiveStore: (any PermissionLiveStore)? = nil,
    questionLiveStore: (any QuestionLiveStore)? = nil,
    recentsRemovalStore: RecentsRemovalStore? = nil,
    homeDisplayPreferences: HomeDisplayPreferences? = nil,
    supportPromptPreferences: SupportPromptPreferences? = nil,
    nowEpochMs: @escaping () -> Int64 = { Int64(Date().timeIntervalSince1970 * 1000) },
    onCoordinator: (ConnectionSessionCoordinator) -> Void = { _ in },
    onManager: (ActiveConnectionManager) -> Void = { _ in }
) -> ProjectListHomeViewModel {
    let eventStream = eventStream ?? FakeForegroundEventStream()
    // Mutations (createSession) require Connected; default fakes start Idle.
    eventStream.setConnectionState(.connected)
    // Saved-address checks need a probe and a store; tests without a probe keep neither.
    let manager = ActiveConnectionManager(
        connectionProbing: connectionProbing,
        profileStore: connectionProbing == nil ? nil : connectionProfileStore
    )
    manager.apply(initialProfile, serverProtocol: serverProtocol)
    onManager(manager)
    let coordinator = ConnectionSessionCoordinator(
        activeConnectionManager: manager,
        connectionProfileStore: connectionProfileStore
    )
    onCoordinator(coordinator)
    let sessionStatusLiveStore = sessionStatusLiveStoreOverride ?? DefaultSessionStatusLiveStore(
        sessionRepository: sessionRepository,
        eventStream: eventStream,
        invalidationAckTimeoutMs: invalidationAckTimeoutMs
    )
    let sessionLiveStore = sessionLiveStoreOverride ?? DefaultSessionLiveStore(
        sessionRepository: sessionRepository,
        eventStream: eventStream,
        sessionCache: NoOpSessionCache.shared,
        invalidationAckTimeoutMs: invalidationAckTimeoutMs
    )
    let sessionReadyStore = sessionReadyStoreOverride ?? DefaultSessionReadyStore(
        sessionStatusLiveStore: sessionStatusLiveStore,
        eventStream: eventStream
    )
    return ProjectListHomeViewModel(
        projectRepository: projectRepository,
        filesystemRepository: filesystemRepository,
        sessionRepository: sessionRepository,
        messageRepository: messageRepository,
        connectionProfileStore: connectionProfileStore,
        activeConnectionManager: manager,
        sessionLiveStore: sessionLiveStore,
        sessionStatusLiveStore: sessionStatusLiveStore,
        sessionReadyStore: sessionReadyStore,
        connectionSessionCoordinator: coordinator,
        permissionLiveStore: permissionLiveStore,
        questionLiveStore: questionLiveStore,
        recentsRemovalStore: recentsRemovalStore ?? RecentsRemovalStore(persistence: InMemoryRecentsRemovalPersistence()),
        homeDisplayPreferences: homeDisplayPreferences,
        supportPromptPreferences: supportPromptPreferences,
        nowEpochMs: nowEpochMs,
        sessionCache: sessionCache,
        addProjectListingDebounce: .zero,
        projectLoadTiming: projectLoadTiming,
        projectLoadClock: projectLoadClock,
        worktreeRepository: worktreeRepository,
        branchRetryDelays: branchRetryDelays,
        worktreeInventoryCache: worktreeInventoryCache,
        newSessionDraftStore: newSessionDraftStore
    )
}

/// Draft store key of `makeViewModel`'s default profile.
@MainActor
private var homeDraftProfileKey: String {
    NewSessionDraftStore.key(for: ConnectionProfile(baseURL: "http://127.0.0.1:4096/", username: "opencode", password: ""))
}

private struct HomeModelRepository: ModelRepository {
    let catalog: ModelSelectionCatalog

    func listModelOptions(directory: String?) async throws -> ModelSelectionCatalog { catalog }
}

@MainActor
private final class HomeSelectionStore: SessionModelSelectionStore, @unchecked Sendable {
    private var sessions: [String: SessionModelSelection] = [:]
    private var preferences: [String: SessionModelSelection] = [:]

    func load(serverBaseURL: String, worktree: String, sessionID: String) async -> SessionModelSelection? { nil }
    func save(serverBaseURL: String, worktree: String, sessionID: String, selection: SessionModelSelection) async {}
    func clearAll() async {}

    func loadSession(
        connectionIdentity: ModelSelectionConnectionIdentity,
        worktree: String,
        sessionID: String
    ) async -> SessionModelSelection? {
        sessions[key(connectionIdentity, worktree, sessionID)]
    }

    func saveSession(
        connectionIdentity: ModelSelectionConnectionIdentity,
        worktree: String,
        sessionID: String,
        selection: SessionModelSelection
    ) async {
        sessions[key(connectionIdentity, worktree, sessionID)] = selection
    }

    func deleteSession(
        connectionIdentity: ModelSelectionConnectionIdentity,
        worktree: String,
        sessionID: String
    ) async {
        sessions.removeValue(forKey: key(connectionIdentity, worktree, sessionID))
    }

    func deleteSessionEntries(
        connectionIdentity: ModelSelectionConnectionIdentity,
        sessionID: String
    ) async {
        let prefix = [connectionIdentity.serverBaseURL, connectionIdentity.username].joined(separator: "|")
        sessions.keys
            .filter { $0.hasPrefix(prefix) && $0.hasSuffix("|\(sessionID)") }
            .forEach { sessions.removeValue(forKey: $0) }
    }

    func loadNewSessionPreference(
        connectionIdentity: ModelSelectionConnectionIdentity,
        worktree: String
    ) async -> SessionModelSelection? {
        preferences[key(connectionIdentity, worktree)]
    }

    func saveNewSessionPreference(
        connectionIdentity: ModelSelectionConnectionIdentity,
        worktree: String,
        selection: SessionModelSelection
    ) async {
        preferences[key(connectionIdentity, worktree)] = selection
    }

    private func key(_ identity: ModelSelectionConnectionIdentity, _ values: String...) -> String {
        ([identity.serverBaseURL, identity.username] + values).joined(separator: "|")
    }
}

private final class FakeProjectRepository: ProjectRepository, @unchecked Sendable {
    let shouldFailProbe: Bool
    let bootWorktree: String
    let projects: [Project]
    let projectsByDirectory: [String: Project]
    let failingDirectories: Set<String>
    private(set) var validatedDirectories: [String?] = []

    init(
        shouldFailProbe: Bool = false,
        bootWorktree: String = "/boot",
        projects: [Project] = [],
        projectsByDirectory: [String: Project] = [:],
        failingDirectories: Set<String> = []
    ) {
        self.shouldFailProbe = shouldFailProbe
        self.bootWorktree = bootWorktree
        self.projects = projects
        self.projectsByDirectory = projectsByDirectory
        self.failingDirectories = failingDirectories
    }

    func probeServer() async throws {
        if shouldFailProbe { throw ServerProbeError.transport("down") }
    }

    func listProjects() async throws -> [Project] { projects }

    func getCurrentProject(directory: String?) async throws -> Project {
        validatedDirectories.append(directory)
        if let directory, failingDirectories.contains(directory) {
            throw TestError.message("Not a project")
        }
        if let directory, let project = projectsByDirectory[directory] {
            return project
        }
        // Every folder is its own project unless a test maps it.
        return Project(id: "prj:" + (directory ?? bootWorktree), worktree: directory ?? bootWorktree, displayName: "demo")
    }
}

private final class FakeFilesystemRepository: FilesystemRepository, @unchecked Sendable {
    let paths: ServerPaths
    var listings: [String: [DirectoryNode]]
    var failingPaths: Set<String>
    var missingPaths: Set<String>
    var gitPaths: Set<String>
    /// Listings of these paths wait until `release(_:)`.
    var heldPaths: Set<String> = []
    private(set) var requestedPaths: [String] = []
    private(set) var inFlight = 0
    private(set) var maxInFlight = 0
    private var held: [String: CheckedContinuation<Void, Never>] = [:]

    init(
        paths: ServerPaths = ServerPaths(home: "/home", directory: "/home", worktree: "/"),
        listings: [String: [DirectoryNode]] = [:],
        failingPaths: Set<String> = [],
        missingPaths: Set<String> = [],
        gitPaths: Set<String> = []
    ) {
        self.paths = paths
        self.listings = listings
        self.failingPaths = failingPaths
        self.missingPaths = missingPaths
        self.gitPaths = gitPaths
    }

    func getPaths() async throws -> ServerPaths { paths }

    func listDirectory(path: String) async throws -> DirectoryListing {
        requestedPaths.append(path)
        inFlight += 1
        maxInFlight = max(maxInFlight, inFlight)
        defer { inFlight -= 1 }
        if heldPaths.contains(path) {
            await withCheckedContinuation { held[path] = $0 }
        }
        if missingPaths.contains(path) { throw FilesystemError.directoryNotFound }
        if failingPaths.contains(path) { throw TestError.message("Listing failed") }
        return DirectoryListing(
            folders: DirectoryListingPolicy.directories(listings[path] ?? []),
            isGitRepository: gitPaths.contains(path)
        )
    }

    var heldCount: Int { held.count }

    func release(_ path: String) {
        heldPaths.remove(path)
        held.removeValue(forKey: path)?.resume()
    }
}

private func folder(_ path: String) -> DirectoryNode {
    DirectoryNode(name: ServerPathPolicy.name(path), absolutePath: path, isDirectory: true)
}

private final class FakeConnectionProfileStore: ConnectionProfileStore, @unchecked Sendable {
    private var added: [String]
    private let active: ConnectionProfile
    private let profiles: [ConnectionProfile]?

    init(
        initial: [String] = [],
        activeProfile: ConnectionProfile = ConnectionProfile(baseURL: "http://127.0.0.1:4096/", username: "opencode", password: ""),
        profiles: [ConnectionProfile]? = nil
    ) {
        self.added = initial
        self.active = activeProfile
        self.profiles = profiles
    }

    func activeProfile() async -> ConnectionProfile? {
        active
    }

    func listProfiles() async -> [ConnectionProfile] {
        profiles ?? [active]
    }

    private let applyLock = NSLock()
    private var applyHeld = false

    func holdApply() { setApplyHeld(true) }

    func releaseApply() { setApplyHeld(false) }

    private func setApplyHeld(_ value: Bool) {
        applyLock.lock()
        applyHeld = value
        applyLock.unlock()
    }

    private var isApplyHeld: Bool {
        applyLock.lock()
        defer { applyLock.unlock() }
        return applyHeld
    }

    /// Whether a switch asked to apply a profile yet.
    var applyStarted: Bool {
        applyLock.lock()
        defer { applyLock.unlock() }
        return applyWasCalled
    }

    private var applyWasCalled = false

    /// Leaves the active profile alone, once released while held.
    func applyProfile(id _: String) async {
        applyLock.lock()
        applyWasCalled = true
        applyLock.unlock()
        while isApplyHeld {
            try? await Task.sleep(for: .milliseconds(5))
        }
    }

    func saveProfile(_ profile: ConnectionProfile) async {}

    /// The next read takes its answer now, then waits for `release` before returning it.
    final class WorktreeReadGate: Sendable {
        let reached = GateSignal()
        let release = GateSignal()
    }

    private var nextReadGate: WorktreeReadGate?

    func holdNextWorktreeRead() -> WorktreeReadGate {
        let gate = WorktreeReadGate()
        nextReadGate = gate
        return gate
    }

    func addedWorktrees(serverBaseURL: String) async -> [String] {
        let answer = added
        if let gate = nextReadGate {
            nextReadGate = nil
            gate.reached.fire()
            await gate.release.wait()
        }
        return answer
    }

    func addWorktree(serverBaseURL: String, worktree: String) async {
        if !added.contains(worktree) { added.append(worktree) }
    }

    func removeWorktree(serverBaseURL: String, worktree: String) async {
        added.removeAll { $0 == worktree }
    }

    func setAddedWorktrees(serverBaseURL: String, worktrees: [String]) async {
        var seen = Set<String>()
        added = worktrees.filter { seen.insert($0).inserted }
    }

    func clearAll() async {
        added.removeAll()
    }
}

/// Answers v2 for every address, but only once released while held.
private final class HeldProbe: ConnectionProbing, @unchecked Sendable {
    private let lock = NSLock()
    private var held = false

    func hold() { setHeld(true) }

    func release() { setHeld(false) }

    private func setHeld(_ value: Bool) {
        lock.lock()
        held = value
        lock.unlock()
    }

    private var isHeld: Bool {
        lock.lock()
        defer { lock.unlock() }
        return held
    }

    func probe(connection _: ServerConnection) async throws -> ServerProtocol {
        while isHeld {
            try await Task.sleep(for: .milliseconds(5))
        }
        return .v2
    }
}

@MainActor
private func eventually(_ condition: () -> Bool) async -> Bool {
    let deadline = ContinuousClock.now + TestWait.backstop
    while ContinuousClock.now < deadline {
        if condition() { return true }
        try? await Task.sleep(for: .milliseconds(10))
    }
    return condition()
}

private struct SlowFirstProjectRepository: ProjectRepository {
    func probeServer() async throws {}

    func listProjects() async throws -> [Project] { [] }

    func getCurrentProject(directory: String?) async throws -> Project {
        if directory == "/slow" {
            try await Task.sleep(nanoseconds: 50_000_000)
        }
        return Project(
            id: directory ?? "p",
            worktree: directory ?? "/unknown",
            displayName: ProjectDomainAdapter.displayName(from: directory ?? "/unknown")
        )
    }
}

private struct SlowFirstSessionRepository: SessionRepository {
    func listSessions(directory: String?) async throws -> [Session] {
        if directory == "/slow" {
            try await Task.sleep(nanoseconds: 50_000_000)
        }
        return [
            Session(
                id: "1",
                title: "Session",
                slug: nil,
                projectID: nil,
                directory: directory,
                parentID: nil,
                updatedAtEpochMs: 1
            ),
        ]
    }

    func createSession(parentID: String?, title: String?, directory: String?) async throws -> Session { fatalError() }
    func getAllSessionStatuses(directory: String?) async throws -> [SessionStatus] { [] }
    func getSession(id: String, directory: String?) async throws -> Session { fatalError() }
    func updateSession(id: String, title: String?, directory: String?) async throws -> Session { fatalError() }
    func archiveSession(id: String, directory: String?) async throws -> Session { fatalError() }
    func deleteSession(id: String, directory: String?) async throws -> Bool { fatalError() }
    func listChildSessions(id: String) async throws -> [Session] { fatalError() }
    func listSessionTodos(id: String, directory: String?) async throws -> [SessionTodo] { fatalError() }
    func initializeSessionAgents(id: String, messageID: String, providerID: String, modelID: String) async throws -> Bool { fatalError() }
    func forkSession(id: String, atMessageID: String?) async throws -> Session { fatalError() }
    func abortSession(id: String, directory: String?) async throws -> Bool { fatalError() }
    func shareSession(id: String) async throws -> Session { fatalError() }
    func unshareSession(id: String) async throws -> Session { fatalError() }
    func getSessionDiff(id: String, messageID: String?, directory: String?) async throws -> [FileDiff] { fatalError() }
    func summarizeSession(id: String, providerID: String, modelID: String) async throws -> Bool { fatalError() }
    func revertSession(id: String, messageID: String, partID: String?) async throws -> Bool { fatalError() }
    func unrevertSession(id: String) async throws -> Bool { fatalError() }
    func respondToPermission(
        sessionID: String,
        permissionID: String,
        decision: PermissionDecision,
        directory: String?,
        message: String?
    ) async throws -> Bool { fatalError() }
}

private final class FakeSessionRepository: SessionRepository, @unchecked Sendable {
    let sessions: [Session]
    let createError: Error?
    let updateError: Error?
    let archiveError: Error?
    let deleteError: Error?
    let forkError: Error?
    private(set) var createdDirectories: [String?] = []
    private var holdNextList = false
    private var blockedListContinuation: CheckedContinuation<Void, Never>?
    private let listLock = NSLock()
    private var listSessionsCallCount = 0
    private var listSessionsFailing = false
    private var fetchedSessionIDs: [String] = []

    var listCallCount: Int {
        listLock.lock()
        defer { listLock.unlock() }
        return listSessionsCallCount
    }

    var isListBlocked: Bool {
        listLock.lock()
        defer { listLock.unlock() }
        return blockedListContinuation != nil
    }

    func holdNextListSessions() {
        holdNextList = true
    }

    /// While set, `listSessions` throws (a server that cannot list this project).
    func setListSessionsFailing(_ failing: Bool) {
        listLock.lock()
        listSessionsFailing = failing
        listLock.unlock()
    }

    func resumeListSessions() {
        listLock.lock()
        let continuation = blockedListContinuation
        blockedListContinuation = nil
        listLock.unlock()
        continuation?.resume()
    }
    private(set) var updatedTitles: [(id: String, title: String?)] = []
    private(set) var archivedIDs: [String] = []
    private(set) var deletedIDs: [String] = []
    private(set) var forkedIDs: [String] = []
    /// Answers `getVcsInfo`; nil keeps the protocol default (404).
    var vcsInfo: (@Sendable (String) async throws -> VcsInfo)?

    func getVcsInfo(directory: String?) async throws -> VcsInfo {
        guard let vcsInfo else { throw SessionError.http(statusCode: 404, message: nil) }
        return try await vcsInfo(directory ?? "")
    }

    init(
        sessions: [Session] = [Session(id: "1", title: "Alpha", slug: nil, projectID: nil, directory: nil, parentID: nil, updatedAtEpochMs: 1)],
        createError: Error? = nil,
        updateError: Error? = nil,
        archiveError: Error? = nil,
        deleteError: Error? = nil,
        forkError: Error? = nil
    ) {
        self.sessions = sessions
        self.createError = createError
        self.updateError = updateError
        self.archiveError = archiveError
        self.deleteError = deleteError
        self.forkError = forkError
    }

    func listSessions(directory: String?) async throws -> [Session] {
        listLock.lock()
        listSessionsCallCount += 1
        listLock.unlock()
        if holdNextList {
            holdNextList = false
            await withCheckedContinuation { continuation in
                listLock.lock()
                blockedListContinuation = continuation
                listLock.unlock()
            }
        }
        listLock.lock()
        let failing = listSessionsFailing
        listLock.unlock()
        if failing { throw TestError.message("List failed") }
        return sessions
    }

    func createSession(parentID: String?, title: String?, directory: String?) async throws -> Session {
        createdDirectories.append(directory)
        if let createError { throw createError }
        return Session(id: "created", title: "New Session", slug: nil, projectID: nil, directory: directory, parentID: parentID, updatedAtEpochMs: 10)
    }
    func getAllSessionStatuses(directory: String?) async throws -> [SessionStatus] { [] }

    /// Ancestry lookups for busy sessions Home cannot place; unknown ids fail.
    func getSession(id: String, directory: String?) async throws -> Session {
        listLock.lock()
        fetchedSessionIDs.append(id)
        listLock.unlock()
        guard let session = sessions.first(where: { $0.id == id }) else {
            throw SessionError.http(statusCode: 404, message: nil)
        }
        return session
    }

    var fetchedIDs: [String] {
        listLock.lock()
        defer { listLock.unlock() }
        return fetchedSessionIDs
    }

    func updateSession(id: String, title: String?, directory: String?) async throws -> Session {
        updatedTitles.append((id, title))
        if let updateError { throw updateError }
        return Session(
            id: id,
            title: title ?? "",
            slug: nil,
            projectID: nil,
            directory: directory,
            parentID: nil,
            updatedAtEpochMs: 20
        )
    }

    func archiveSession(id: String, directory: String?) async throws -> Session {
        archivedIDs.append(id)
        if let archiveError { throw archiveError }
        return Session(
            id: id,
            title: "Archived",
            slug: nil,
            projectID: nil,
            directory: directory,
            parentID: nil,
            updatedAtEpochMs: 30,
            archivedAtEpochMs: 30
        )
    }

    func deleteSession(id: String, directory: String?) async throws -> Bool {
        deletedIDs.append(id)
        if let deleteError { throw deleteError }
        return true
    }

    func listChildSessions(id: String) async throws -> [Session] { fatalError() }
    func listSessionTodos(id: String, directory: String?) async throws -> [SessionTodo] { fatalError() }
    func initializeSessionAgents(id: String, messageID: String, providerID: String, modelID: String) async throws -> Bool { fatalError() }

    func forkSession(id: String, atMessageID: String?) async throws -> Session {
        forkedIDs.append(id)
        if let forkError { throw forkError }
        return Session(
            id: "forked",
            title: "Forked",
            slug: nil,
            projectID: nil,
            directory: nil,
            parentID: nil,
            updatedAtEpochMs: 40
        )
    }

    func abortSession(id: String, directory: String?) async throws -> Bool { fatalError() }
    func shareSession(id: String) async throws -> Session { fatalError() }
    func unshareSession(id: String) async throws -> Session { fatalError() }
    func getSessionDiff(id: String, messageID: String?, directory: String?) async throws -> [FileDiff] { fatalError() }
    func summarizeSession(id: String, providerID: String, modelID: String) async throws -> Bool { fatalError() }
    func revertSession(id: String, messageID: String, partID: String?) async throws -> Bool { fatalError() }
    func unrevertSession(id: String) async throws -> Bool { fatalError() }
    func respondToPermission(
        sessionID: String,
        permissionID: String,
        decision: PermissionDecision,
        directory: String?,
        message: String?
    ) async throws -> Bool { fatalError() }
}

private final class FakeMessageRepository: MessageRepository, @unchecked Sendable {
    let messages: [Message]
    let listError: Error?
    let catchUpChrome: Bool
    private(set) var listCallCount = 0

    init(messages: [Message] = [], listError: Error? = nil, catchUpChrome: Bool = false) {
        self.messages = messages
        self.listError = listError
        self.catchUpChrome = catchUpChrome
    }

    func observeCatchUpChrome() -> AsyncStream<Bool> {
        AsyncStream { continuation in
            continuation.yield(catchUpChrome)
            if !catchUpChrome {
                continuation.finish()
            }
        }
    }

    func observeMessages(sessionID: String, directory: String?) -> AsyncStream<MessageListUpdate> {
        AsyncStream { $0.finish() }
    }

    func observeDisplayMessages(sessionID: String, directory: String?) -> AsyncStream<DisplayMessageListUpdate> {
        AsyncStream { $0.finish() }
    }

    func refreshMessages(sessionID: String, directory: String?) async throws -> [Message] { messages }
    func refreshDisplayMessages(sessionID: String, directory: String?) async throws -> [DisplayMessage] { [] }
    func prepareOptimisticUserMessage(id: String, text: String) async -> DisplayMessage { fatalError() }
    func clearMessageCache() {}

    func listMessages(sessionID: String, directory: String?) async throws -> [Message] {
        listCallCount += 1
        if let listError { throw listError }
        return messages
    }

    func sendPromptAsync(sessionID: String, options: PromptSendOptions, directory: String?) async throws {}

    func runShellCommand(sessionID: String, options: ShellCommandOptions, directory: String?) async throws {}
}

private func userMessage(id: String, text: String) -> Message {
    Message(id: id, role: .user, text: text, model: nil, mode: nil, sentAtEpochMs: 1)
}

private enum TestError: LocalizedError {
    case message(String)

    var errorDescription: String? {
        switch self {
        case let .message(message):
            message
        }
    }
}

@MainActor
private func waitUntil(
    timeoutMs: Int = TestWait.backstopMs,
    predicate: @MainActor () -> Bool
) async -> Bool {
    let deadline = Date().addingTimeInterval(TimeInterval(timeoutMs) / 1_000)
    while Date() < deadline {
        if predicate() { return true }
        try? await Task.sleep(for: .milliseconds(10))
    }
    return predicate()
}

/// Ancestry that looks sessions up in `repository`, as the live store's does.
private func fetchingAncestry(_ repository: FakeSessionRepository) -> SessionAncestry {
    SessionAncestry { id, directory in try await repository.getSession(id: id, directory: directory) }
}

@MainActor
private final class ControllableSessionLiveStore: SessionLiveStore {
    private var latest: [String: SessionListSnapshot] = [:]
    private var continuations: [String: [UUID: AsyncStream<SessionListSnapshot>.Continuation]] = [:]
    private(set) var invalidatedDirectories: [String?] = []
    private(set) var loadMoreDirectories: [String] = []
    var ancestry = SessionAncestry.unseeded

    func emit(
        directory: String,
        sessions: [Session],
        isFromCache: Bool = false,
        loadFailed: Bool = false,
        hasMore: Bool = false
    ) {
        let snapshot = SessionListSnapshot(sessions: sessions, isFromCache: isFromCache, loadFailed: loadFailed, hasMore: hasMore)
        latest[directory] = snapshot
        continuations[directory]?.values.forEach { $0.yield(snapshot) }
    }

    func invalidate(directory: String?) async {
        invalidatedDirectories.append(directory)
    }

    func loadMore(directory: String) async {
        loadMoreDirectories.append(directory)
    }

    func observeSessions(directory: String) -> AsyncStream<SessionListSnapshot> {
        AsyncStream { continuation in
            let id = UUID()
            continuations[directory, default: [:]][id] = continuation
            if let latest = latest[directory] {
                continuation.yield(latest)
            }
            continuation.onTermination = { _ in
                Task { @MainActor in
                    self.continuations[directory]?.removeValue(forKey: id)
                }
            }
        }
    }

    func clearCache() {}
}

@MainActor
private final class ControllableStatusLiveStore: SessionStatusLiveStore {
    private var latest: [String: SessionActivitySnapshot] = [:]
    private var continuations: [String: [UUID: AsyncStream<SessionActivitySnapshot>.Continuation]] = [:]

    func emit(directory: String, statuses: [String: SessionStatus], seeded: Bool = true) {
        var entries: [String: SessionActivityEntry] = [:]
        for (id, status) in statuses {
            let activity = SessionActivity(raw: status.raw)
            guard activity != .idle else { continue }
            entries[id] = SessionActivityEntry(activity: activity, source: .server, observedAtMs: 0)
        }
        emit(directory: directory, snapshot: SessionActivitySnapshot(entries: entries, seeded: seeded))
    }

    func emit(directory: String, snapshot: SessionActivitySnapshot) {
        latest[directory] = snapshot
        continuations[directory]?.values.forEach { $0.yield(snapshot) }
    }

    func observeActivity(directory: String) -> AsyncStream<SessionActivitySnapshot> {
        AsyncStream { continuation in
            let id = UUID()
            continuations[directory, default: [:]][id] = continuation
            if let latest = latest[directory] {
                continuation.yield(latest)
            }
            continuation.onTermination = { _ in
                Task { @MainActor in
                    self.continuations[directory]?.removeValue(forKey: id)
                }
            }
        }
    }

    func clearCache() {}
}

@MainActor
private final class ControllableReadyStore: SessionReadyStore {
    private var latest: [String: Set<String>] = [:]
    private var continuations: [String: [UUID: AsyncStream<Set<String>>.Continuation]] = [:]

    func emit(directory: String, ids: Set<String>) {
        latest[directory] = ids
        continuations[directory]?.values.forEach { $0.yield(ids) }
    }

    func observeReadyIds(directory: String) -> AsyncStream<Set<String>> {
        AsyncStream { continuation in
            let id = UUID()
            continuations[directory, default: [:]][id] = continuation
            continuation.yield(latest[directory] ?? [])
            continuation.onTermination = { _ in
                Task { @MainActor in
                    self.continuations[directory]?.removeValue(forKey: id)
                }
            }
        }
    }

    func notifyPromptSent(sessionID: String, directory: String) {}
    func setFocusedSession(sessionID: String?, directory: String?) {}
    func releaseFocusedSession(sessionID: String) {}
    func bindProfile(profileID: String?) {}
    func clearCache() {}

    func markRead(sessionIDs: [String]) -> SessionReadyMarks {
        var records: [SessionReadyMarks.Record] = []
        for (directory, ids) in latest {
            let cleared = ids.intersection(sessionIDs)
            guard !cleared.isEmpty else { continue }
            records += cleared.map { SessionReadyMarks.Record(sessionID: $0, directory: directory, readyAtEpochMs: 1) }
            emit(directory: directory, ids: ids.subtracting(cleared))
        }
        return SessionReadyMarks(profileID: "p", records: records)
    }

    func restoreRead(_ marks: SessionReadyMarks) -> Int {
        for record in marks.records {
            emit(directory: record.directory, ids: (latest[record.directory] ?? []).union([record.sessionID]))
        }
        return marks.records.count
    }
}

private extension ProjectLoadTiming {
    /// Loading shows at once and clears at once; slow and timeout stay out of the way.
    static let immediate = ProjectLoadTiming(grace: .zero, minimumVisible: .zero, slowThreshold: .seconds(60), timeout: .seconds(60))
}

private func projectLoadSession(_ id: String, directory: String) -> Session {
    Session(id: id, title: id, slug: nil, projectID: nil, directory: directory, parentID: nil, updatedAtEpochMs: 1)
}

/// Controllable live stores for first-load tests, with `/one` already listed.
@MainActor
private final class ProjectLoadStores {
    let sessions = ControllableSessionLiveStore()
    let statuses = ControllableStatusLiveStore()
    let ready = ControllableReadyStore()

    init() {
        sessions.emit(directory: "/one", sessions: [projectLoadSession("one-1", directory: "/one")])
        statuses.emit(directory: "/one", statuses: [:])
    }

    func viewModel(initial: [String], timing: ProjectLoadTiming, clock: ManualTestClock? = nil) -> ProjectListHomeViewModel {
        makeViewModel(
            projectRepository: FakeProjectRepository(),
            connectionProfileStore: FakeConnectionProfileStore(initial: initial),
            sessionLiveStoreOverride: sessions,
            sessionStatusLiveStoreOverride: statuses,
            sessionReadyStoreOverride: ready,
            projectLoadTiming: timing,
            projectLoadClock: clock.map { clock in
                ProjectLoadClock(now: { clock.instant }, sleep: { try await clock.sleep($0) })
            } ?? .continuous
        )
    }
}

@MainActor
struct SessionLiveStoreLoadOutcomeTests {
    @Test func failedServerLoadPublishesFailureAndLaterSuccessClearsIt() async {
        let repository = FakeSessionRepository(sessions: [projectLoadSession("1", directory: "/repo")])
        repository.setListSessionsFailing(true)
        let eventStream = FakeForegroundEventStream()
        eventStream.setConnectionState(.connected)
        let store = DefaultSessionLiveStore(
            sessionRepository: repository,
            eventStream: eventStream,
            sessionCache: NoOpSessionCache.shared
        )
        let collector = SessionListSnapshotCollector(stream: store.observeSessions(directory: "/repo"))
        defer { collector.cancel() }

        #expect(await waitUntil { collector.snapshots.contains { $0.loadFailed } })
        let failed = collector.snapshots.first { $0.loadFailed }
        #expect(failed?.isFromCache == true)
        #expect(failed?.sessions.isEmpty == true)

        // The coordinator's backoff retry now succeeds.
        repository.setListSessionsFailing(false)
        #expect(await waitUntil {
            collector.snapshots.last.map { !$0.loadFailed && !$0.isFromCache } == true
        })
        #expect(collector.snapshots.last?.sessions.map(\.id) == ["1"])
    }
}

@MainActor
private final class SessionListSnapshotCollector {
    private(set) var snapshots: [SessionListSnapshot] = []
    private var task: Task<Void, Never>?

    init(stream: AsyncStream<SessionListSnapshot>) {
        task = Task { @MainActor [weak self] in
            for await snapshot in stream {
                self?.snapshots.append(snapshot)
            }
        }
    }

    func cancel() {
        task?.cancel()
    }
}

/// Worktree inventories handed out in order; the last one repeats.
private final class ScriptedWorktreeRepository: WorktreeRepository, @unchecked Sendable {
    private let lock = NSLock()
    private var loads: [WorktreeLoad]
    private let created: Result<CreatedWorktree, WorktreeCreateError>
    private var requests: [CreateWorktreeRequest] = []
    private var loadCalls: [String] = []
    private var refetchCalls: [String] = []

    init(
        loads: [WorktreeLoad],
        created: Result<CreatedWorktree, WorktreeCreateError> = .failure(WorktreeCreateError(message: "unused"))
    ) {
        self.loads = loads
        self.created = created
    }

    var createRequests: [CreateWorktreeRequest] { lock.withLock { requests } }
    var loadedPaths: [String] { lock.withLock { loadCalls } }
    var refetchedProjectIDs: [String] { lock.withLock { refetchCalls } }

    private func next() -> WorktreeLoad {
        lock.withLock {
            loads.count > 1 ? loads.removeFirst() : (loads.first ?? .unloaded)
        }
    }

    func load(addedPath: String, projectID: String?) async -> WorktreeLoad { next() }
    func loadRefreshed(addedPath: String, projectID: String?) async -> WorktreeLoad {
        lock.withLock { loadCalls.append(addedPath) }
        return next()
    }
    func refresh(projectID: String) async -> Bool { false }
    func refetch(projectID: String) async -> WorktreeLoad {
        lock.withLock { refetchCalls.append(projectID) }
        return next()
    }
    func onDisconnected() {}
    func onConnection(key: String) {}
    func create(_ request: CreateWorktreeRequest) async throws -> CreatedWorktree {
        lock.withLock { requests.append(request) }
        return try created.get()
    }
    func baseBranches(directory: String) async throws -> [String] { [] }
    var canCreateWorktrees: Bool { true }
}

/// `getVcsInfo` that holds every call until `open()`, then answers newest first. Directories in
/// `failFirstCallFor` fail their first call (a request cancelled mid-flight).
private final class GatedVcs: @unchecked Sendable {
    private let lock = NSLock()
    private let branches: [String: String]
    private var failFirst: Set<String>
    private var isOpen = false
    private var waiting: [(directory: String, continuation: CheckedContinuation<Void, Never>)] = []

    init(branches: [String: String], failFirstCallFor: Set<String> = []) {
        self.branches = branches
        self.failFirst = failFirstCallFor
    }

    var waitingDirectories: [String] {
        lock.withLock { waiting.map(\.directory) }
    }

    func open() {
        let released = lock.withLock {
            isOpen = true
            defer { waiting.removeAll() }
            return waiting.map(\.continuation)
        }
        // Newest first: a stale request answers last.
        released.reversed().forEach { $0.resume() }
    }

    func info(_ directory: String) async throws -> VcsInfo {
        let fails = lock.withLock { failFirst.remove(directory) != nil }
        let mustWait = lock.withLock { !isOpen }
        if mustWait {
            await withCheckedContinuation { continuation in
                let resumeNow = lock.withLock {
                    if isOpen { return true }
                    waiting.append((directory, continuation))
                    return false
                }
                if resumeNow { continuation.resume() }
            }
        }
        if fails { throw SessionError.transport("cancelled") }
        return VcsInfo(currentBranch: branches[directory], defaultBranch: "main")
    }
}

private final class VcsCallCounter: @unchecked Sendable {
    private let lock = NSLock()
    private var counts: [String: Int] = [:]

    func next(_ directory: String) -> Int {
        lock.withLock {
            counts[directory, default: 0] += 1
            return counts[directory] ?? 0
        }
    }

    func count(_ directory: String) -> Int {
        lock.withLock { counts[directory] ?? 0 }
    }
}

/// Home is owned by the root model, so a profile save must not build another one (#1088).
@MainActor
@Suite struct AppRootHomeOwnershipTests {
    @Test func homeModelIsBuiltOnceAcrossProfileSaves() async throws {
        let defaults = UserDefaults(suiteName: "AppRootHomeOwnershipTests.\(UUID().uuidString)")!
        let profileStore = UserDefaultsConnectionProfileStore(
            defaults: defaults,
            secureCredentialStore: RootTestCredentialStore()
        )
        let manager = ActiveConnectionManager(profileStore: profileStore)
        let coordinator = ConnectionSessionCoordinator(
            activeConnectionManager: manager,
            connectionProfileStore: profileStore,
            secureCredentialStore: RootTestCredentialStore(),
            sessionModelSelectionStore: UserDefaultsSessionModelSelectionStore(defaults: defaults),
            composerDraftStore: UserDefaultsComposerDraftStore(defaults: defaults)
        )
        var made = 0
        let foregroundChecks = RootTestCounter()
        let root = AppRootViewModel(
            connectionProfileStore: profileStore,
            activeConnectionManager: manager,
            connectionSessionCoordinator: coordinator,
            worldSignals: SceneWorldSignals(
                stream: FakeForegroundEventStream(),
                deviceNetworkPath: FakeDeviceNetworkPath(),
                hasActiveConnection: {
                    foregroundChecks.increment()
                    return false
                }
            ),
            appOnboardingPreferences: AppOnboardingPreferences(defaults: defaults),
            sessionChatDisplayPreferences: SessionChatDisplayPreferences(defaults: defaults),
            homeDisplayPreferences: HomeDisplayPreferences(defaults: defaults),
            supportPromptPreferences: SupportPromptPreferences(defaults: defaults),
            newFeatures: NewFeatureStore(defaults: defaults),
            whatsNew: WhatsNewStore(defaults: defaults),
            makeHomeViewModel: {
                made += 1
                return makeViewModel(projectRepository: FakeProjectRepository())
            }
        )
        #expect(made == 0)

        root.enterHome()
        let first = root.homeViewModel
        #expect(made == 1)

        // Every profile save re-enters Home; it must reuse the model, not build a second one.
        root.enterHome()
        let checksBeforeSave = foregroundChecks.value
        try await coordinator.saveProfile(
            ConnectionProfile(baseURL: "http://127.0.0.1:4096/", username: "opencode", password: "test-password", name: "A")
        )
        // The save handler runs in a MainActor task; its enterHome() calls onForeground(), which
        // reaches hasActiveConnection() through startIfConnected. Wait for that before counting.
        #expect(await waitUntil { foregroundChecks.value > checksBeforeSave })
        #expect(made == 1)
        #expect(root.homeViewModel === first)
    }
}

private final class RootTestCounter: @unchecked Sendable {
    private let lock = NSLock()
    private var count = 0

    func increment() {
        lock.lock()
        count += 1
        lock.unlock()
    }

    var value: Int {
        lock.lock()
        defer { lock.unlock() }
        return count
    }
}

private struct RootTestCredentialStore: SecureCredentialStore {
    func readPassword(serverBaseURL: String) -> String? { nil }
    func writePassword(serverBaseURL: String, password: String) {}
    func deletePassword(serverBaseURL: String) {}
    func clearAll() {}
}

// MARK: - Recents and Needs input (#1217)

@MainActor
struct ProjectListHomeRecentsTests {
    private let sessions = [
        Session(id: "ses-1", title: "Alpha", slug: nil, projectID: nil, directory: "/repo", parentID: nil,
                updatedAtEpochMs: Int64(Date().timeIntervalSince1970 * 1000) - 60_000),
        Session(id: "ses-2", title: "Beta", slug: nil, projectID: nil, directory: "/repo", parentID: nil,
                updatedAtEpochMs: Int64(Date().timeIntervalSince1970 * 1000) - 120_000),
    ]

    private func loadedModel(
        permissions: ControllablePermissionLiveStore? = nil,
        questions: ControllableQuestionLiveStore? = nil,
        preferences: HomeDisplayPreferences? = nil,
        recentsRemovalStore: RecentsRemovalStore? = nil,
        initialProfile: ConnectionProfile = ConnectionProfile(baseURL: "http://127.0.0.1:4096/", username: "opencode", password: ""),
        clock: RecentsTestClock? = nil,
        statusLive suppliedStatusLive: ControllableStatusLiveStore? = nil,
        readyIDs: Set<String> = [],
        onManager: (ActiveConnectionManager) -> Void = { _ in }
    ) async -> ProjectListHomeViewModel {
        let sessionLive = ControllableSessionLiveStore()
        let statusLive = suppliedStatusLive ?? ControllableStatusLiveStore()
        let readyLive = ControllableReadyStore()
        sessionLive.emit(directory: "/repo", sessions: sessions)
        readyLive.emit(directory: "/repo", ids: readyIDs)
        if suppliedStatusLive == nil {
            statusLive.emit(directory: "/repo", snapshot: SessionActivitySnapshot(entries: [:], seeded: true))
        }
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            sessionRepository: FakeSessionRepository(sessions: sessions),
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/repo"], activeProfile: initialProfile),
            sessionLiveStoreOverride: sessionLive,
            sessionStatusLiveStoreOverride: statusLive,
            sessionReadyStoreOverride: readyLive,
            initialProfile: initialProfile,
            permissionLiveStore: permissions ?? ControllablePermissionLiveStore(),
            questionLiveStore: questions ?? ControllableQuestionLiveStore(),
            recentsRemovalStore: recentsRemovalStore,
            homeDisplayPreferences: preferences,
            nowEpochMs: clock.map { clock in { clock.nowEpochMs } } ?? { Int64(Date().timeIntervalSince1970 * 1000) },
            onManager: onManager
        )
        await viewModel.refresh()
        _ = await waitUntil { homeSession(viewModel, id: "ses-1") != nil }
        return viewModel
    }

    @Test func permissionAndQuestionEventsMarkAndClearNeedsInput() async {
        let permissions = ControllablePermissionLiveStore()
        let questions = ControllableQuestionLiveStore()
        let viewModel = await loadedModel(permissions: permissions, questions: questions)
        // Recently updated sessions: Home observes the directory's pending requests.
        let waited1 = await waitUntil { permissions.observedDirectories.contains("/repo") }
        #expect(waited1)
        let waited2 = await waitUntil { questions.observedDirectories.contains("/repo") }
        #expect(waited2)

        // `permission.asked` (v1 and v2) refetches the list with the request in it.
        permissions.emit(directory: "/repo", sessionIDs: ["ses-1"])
        let waited3 = await waitUntil { homeSession(viewModel, id: "ses-1")?.needsInput == true }
        #expect(waited3)
        #expect(homeSession(viewModel, id: "ses-2")?.needsInput == false)

        // A v2 `form.created` arrives as a question.
        questions.emit(directory: "/repo", sessionIDs: ["ses-2"])
        let waited4 = await waitUntil { homeSession(viewModel, id: "ses-2")?.needsInput == true }
        #expect(waited4)

        // `permission.replied` and `form.replied` / `question.rejected` empty the lists.
        permissions.emit(directory: "/repo", sessionIDs: [])
        questions.emit(directory: "/repo", sessionIDs: [])
        let waited5 = await waitUntil {
            homeSession(viewModel, id: "ses-1")?.needsInput == false && homeSession(viewModel, id: "ses-2")?.needsInput == false
        }
        #expect(waited5)
    }

    @Test func watchedDirectoriesFollowTheInjectedClockAndWindow() async {
        let name = "ProjectListHomeRecentsTests-\(UUID().uuidString)"
        let defaults = UserDefaults(suiteName: name)!
        defer { defaults.removePersistentDomain(forName: name) }
        let preferences = HomeDisplayPreferences(defaults: defaults)
        preferences.setRecentWindowHours(24)
        let realNow = Int64(Date().timeIntervalSince1970 * 1000)
        let hour: Int64 = 3_600_000
        // Home's clock is two days ahead: /repo's sessions are outside the 24 h window, /fresh's
        // session is inside it.
        let fresh = Session(id: "ses-fresh", title: "Fresh", slug: nil, projectID: nil, directory: "/fresh",
                            parentID: nil, updatedAtEpochMs: realNow + 47 * hour)
        let sessionLive = ControllableSessionLiveStore()
        let statusLive = ControllableStatusLiveStore()
        let readyLive = ControllableReadyStore()
        for (directory, listed) in [("/repo", sessions), ("/fresh", [fresh])] {
            sessionLive.emit(directory: directory, sessions: listed)
            readyLive.emit(directory: directory, ids: [])
            statusLive.emit(directory: directory, snapshot: SessionActivitySnapshot(entries: [:], seeded: true))
        }
        let permissions = ControllablePermissionLiveStore()
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            sessionRepository: FakeSessionRepository(sessions: sessions + [fresh]),
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/repo", "/fresh"]),
            sessionLiveStoreOverride: sessionLive,
            sessionStatusLiveStoreOverride: statusLive,
            sessionReadyStoreOverride: readyLive,
            permissionLiveStore: permissions,
            questionLiveStore: ControllableQuestionLiveStore(),
            homeDisplayPreferences: preferences,
            nowEpochMs: { realNow + 48 * hour }
        )
        await viewModel.refresh()
        let loaded = await waitUntil {
            homeSession(viewModel, id: "ses-1") != nil && homeSession(viewModel, id: "ses-fresh") != nil
        }
        #expect(loaded)
        let observed = await waitUntil { permissions.observedDirectories.contains("/fresh") }
        #expect(observed)
        #expect(!permissions.observedDirectories.contains("/repo"))
    }

    @Test func pullToRefreshRefetchesPendingRequests() async {
        let permissions = ControllablePermissionLiveStore()
        let questions = ControllableQuestionLiveStore()
        let viewModel = await loadedModel(permissions: permissions, questions: questions)
        await viewModel.pullToRefresh()
        #expect(permissions.invalidations >= 1)
        #expect(questions.invalidations >= 1)
    }

    @Test func recentsPromoShowsOnceOverLoadedHomeAndTryRecentsCanBeUndone() async throws {
        let preferences = HomeDisplayPreferences(defaults: UserDefaults(suiteName: "promo-\(UUID().uuidString)")!)
        preferences.resolveRecentsPromo(existingInstall: true)
        let viewModel = await loadedModel(preferences: preferences)

        viewModel.homeIsIdleForRecentsPromo(whatsNewOfferedThisLaunch: true)
        #expect(!viewModel.uiState.recentsPromoVisible)

        viewModel.homeIsIdleForRecentsPromo(whatsNewOfferedThisLaunch: false)
        #expect(viewModel.uiState.recentsPromoVisible)
        #expect(preferences.recentsPromo == .done)

        viewModel.tryRecentsFromPromo()
        #expect(!viewModel.uiState.recentsPromoVisible)
        #expect(preferences.homeStyle == .recents)
        let snackbar = try #require(viewModel.uiState.snackbar)
        #expect(snackbar.text == "Home is now Recents")
        viewModel.onSnackbarAction(snackbar)
        #expect(preferences.homeStyle == .timeLadder)

        viewModel.homeIsIdleForRecentsPromo(whatsNewOfferedThisLaunch: false)
        #expect(!viewModel.uiState.recentsPromoVisible)
    }

    @Test func supportPromptWaitsForTheListAndADayAfterWhatsNewThenShowsOnce() async {
        let name = "ProjectListHomeSupportPromptTests-\(UUID().uuidString)"
        let defaults = UserDefaults(suiteName: name)!
        defer { defaults.removePersistentDomain(forName: name) }
        let day = SupportPromptPolicy.delayMs
        var now: Int64 = 1_785_967_200_000
        let preferences = SupportPromptPreferences(defaults: defaults, installedVersion: "1.7.0")
        preferences.resolve(existingInstall: true, nowMs: now - 2 * day)
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            sessionRepository: FakeSessionRepository(sessions: sessions),
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/repo"]),
            supportPromptPreferences: preferences,
            nowEpochMs: { now }
        )

        // Due, but Home has no list yet: it stays due for when the list arrives.
        viewModel.homeIsIdleForSupportPrompt(whatsNewOfferedThisLaunch: false)
        #expect(!viewModel.uiState.supportPromptVisible)
        #expect(!preferences.record.done)

        await viewModel.refresh()
        let loaded = await waitUntil {
            if case .loaded = viewModel.uiState.content { true } else { false }
        }
        #expect(loaded)
        viewModel.homeIsIdleForSupportPrompt(whatsNewOfferedThisLaunch: true)
        #expect(!viewModel.uiState.supportPromptVisible)

        now += day
        viewModel.homeIsIdleForSupportPrompt(whatsNewOfferedThisLaunch: true)
        #expect(viewModel.uiState.supportPromptVisible)
        #expect(preferences.record.done)

        viewModel.closeSupportPrompt(opensSupportUs: false)
        viewModel.homeIsIdleForSupportPrompt(whatsNewOfferedThisLaunch: false)
        #expect(!viewModel.uiState.supportPromptVisible)
    }

    @Test func supportPromptWaitsADayAfterTheRecentsPromoWasClosed() async {
        let name = "ProjectListHomeSupportPromptTests-\(UUID().uuidString)"
        let defaults = UserDefaults(suiteName: name)!
        defer { defaults.removePersistentDomain(forName: name) }
        let day = SupportPromptPolicy.delayMs
        var now: Int64 = 1_785_967_200_000
        let home = HomeDisplayPreferences(defaults: defaults)
        home.resolveRecentsPromo(existingInstall: true)
        let preferences = SupportPromptPreferences(defaults: defaults, installedVersion: "1.7.0")
        preferences.resolve(existingInstall: true, nowMs: now - 2 * day)
        let viewModel = makeViewModel(
            projectRepository: FakeProjectRepository(),
            sessionRepository: FakeSessionRepository(sessions: sessions),
            connectionProfileStore: FakeConnectionProfileStore(initial: ["/repo"]),
            homeDisplayPreferences: home,
            supportPromptPreferences: preferences,
            nowEpochMs: { now }
        )
        await viewModel.refresh()
        let loaded = await waitUntil {
            if case .loaded = viewModel.uiState.content { true } else { false }
        }
        #expect(loaded)

        viewModel.homeIsIdleForRecentsPromo(whatsNewOfferedThisLaunch: false)
        #expect(viewModel.uiState.recentsPromoVisible)
        viewModel.dismissRecentsPromo()
        viewModel.homeIsIdleForSupportPrompt(whatsNewOfferedThisLaunch: false)
        #expect(!viewModel.uiState.supportPromptVisible)

        now += day
        viewModel.homeIsIdleForSupportPrompt(whatsNewOfferedThisLaunch: false)
        #expect(viewModel.uiState.supportPromptVisible)
    }

    @Test func removeUndoAndOpenRestoreTheSession() async throws {
        let viewModel = await loadedModel()
        viewModel.removeFromRecents(sessionId: "ses-1", title: "Alpha")
        #expect(viewModel.uiState.recentsRemovals["ses-1"] != nil)
        let snackbar = try #require(viewModel.uiState.snackbar)
        #expect(snackbar.text == "Hidden from Recents")
        #expect(snackbar.actionLabel == "Undo")

        viewModel.onSnackbarAction(snackbar)
        #expect(viewModel.uiState.recentsRemovals["ses-1"] == nil)

        viewModel.removeFromRecents(sessionId: "ses-1", title: "Alpha")
        viewModel.noteSessionOpened(sessionId: "ses-1")
        #expect(viewModel.uiState.recentsRemovals["ses-1"] == nil)
    }

    @Test func v1MarkAsReadClearsLocalReadyAndUndoBringsItBack() async throws {
        let viewModel = await loadedModel(readyIDs: ["ses-1"])
        #expect(await waitUntil { homeSession(viewModel, id: "ses-1")?.isReady == true })

        viewModel.markAsRead(sessionId: "ses-1")
        #expect(await waitUntil { homeSession(viewModel, id: "ses-1")?.isReady == false })
        #expect(await waitUntil { viewModel.uiState.snackbar?.text == "Marked as read" })
        let snackbar = try #require(viewModel.uiState.snackbar)
        #expect(snackbar.actionLabel == "Undo")
        // Marking read never hides the session.
        #expect(viewModel.uiState.recentsRemovals["ses-1"] == nil)

        viewModel.onSnackbarAction(snackbar)
        #expect(await waitUntil { homeSession(viewModel, id: "ses-1")?.isReady == true })
    }

    @Test func markAsReadSkipsAReadSession() async {
        let viewModel = await loadedModel()
        // The skip is decided before any work starts.
        viewModel.markAsRead(sessionId: "ses-1")
        #expect(viewModel.uiState.snackbar == nil)
    }

    @Test func hideKeepsTheSessionUnread() async {
        let viewModel = await loadedModel(readyIDs: ["ses-1"])
        #expect(await waitUntil { homeSession(viewModel, id: "ses-1")?.isReady == true })
        viewModel.removeFromRecents(sessionId: "ses-1", title: "Alpha")
        #expect(viewModel.uiState.recentsRemovals["ses-1"] != nil)
        #expect(homeSession(viewModel, id: "ses-1")?.isReady == true)
    }

    @Test func sessionSheetOffersMarkAsReadForAnUnreadSessionInTheRecentsStyle() async {
        let name = "ProjectListHomeRecentsTests-\(UUID().uuidString)"
        let defaults = UserDefaults(suiteName: name)!
        defer { defaults.removePersistentDomain(forName: name) }
        let preferences = HomeDisplayPreferences(defaults: defaults)
        let viewModel = await loadedModel(preferences: preferences, readyIDs: ["ses-1"])
        #expect(await waitUntil { homeSession(viewModel, id: "ses-1")?.isReady == true })

        viewModel.onSessionLongPress(sessionId: "ses-1", title: "Alpha", worktree: "/repo")
        #expect(!viewModel.uiState.sessionActions.canMarkRead)
        viewModel.dismissSessionActions()

        preferences.setHomeStyle(.recents)
        viewModel.onSessionLongPress(sessionId: "ses-1", title: "Alpha", worktree: "/repo")
        #expect(viewModel.uiState.sessionActions.canMarkRead)
        viewModel.chooseSessionMarkRead()
        #expect(!viewModel.uiState.sessionActions.sheetVisible)
        #expect(await waitUntil { homeSession(viewModel, id: "ses-1")?.isReady == false })

        viewModel.onSessionLongPress(sessionId: "ses-1", title: "Alpha", worktree: "/repo")
        #expect(!viewModel.uiState.sessionActions.canMarkRead)
    }

    @Test func sessionSheetOffersRemoveOrShowOnlyInTheRecentsStyle() async {
        let name = "ProjectListHomeRecentsTests-\(UUID().uuidString)"
        let defaults = UserDefaults(suiteName: name)!
        defer { defaults.removePersistentDomain(forName: name) }
        let preferences = HomeDisplayPreferences(defaults: defaults)
        let viewModel = await loadedModel(preferences: preferences)

        viewModel.onSessionLongPress(sessionId: "ses-1", title: "Alpha", worktree: "/repo")
        #expect(viewModel.uiState.sessionActions.recentsAction == nil)
        viewModel.dismissSessionActions()

        preferences.setHomeStyle(.recents)
        viewModel.onSessionLongPress(sessionId: "ses-1", title: "Alpha", worktree: "/repo")
        #expect(viewModel.uiState.sessionActions.recentsAction == .remove)
        viewModel.chooseSessionRecentsAction()
        #expect(!viewModel.uiState.sessionActions.sheetVisible)
        #expect(viewModel.uiState.recentsRemovals["ses-1"] != nil)

        viewModel.onSessionLongPress(sessionId: "ses-1", title: "Alpha", worktree: "/repo")
        #expect(viewModel.uiState.sessionActions.recentsAction == .show)
        viewModel.chooseSessionRecentsAction()
        #expect(viewModel.uiState.recentsRemovals["ses-1"] == nil)
        viewModel.dismissSessionActions()

        // A search result Home does not list has nothing to remove.
        viewModel.onSessionLongPress(sessionId: "ses-unlisted", title: "Gamma", worktree: "/repo")
        #expect(viewModel.uiState.sessionActions.recentsAction == nil)
    }

    @Test func aRunningSessionCannotBeRemovedAndTheSheetShowsWhy() async {
        let name = "ProjectListHomeRecentsTests-\(UUID().uuidString)"
        let defaults = UserDefaults(suiteName: name)!
        defer { defaults.removePersistentDomain(forName: name) }
        let preferences = HomeDisplayPreferences(defaults: defaults)
        preferences.setHomeStyle(.recents)
        let statusLive = ControllableStatusLiveStore()
        statusLive.emit(
            directory: "/repo",
            statuses: ["ses-1": SessionStatus(sessionID: "ses-1", raw: ["type": "busy"])]
        )
        let viewModel = await loadedModel(preferences: preferences, statusLive: statusLive)
        let running = await waitUntil { homeSession(viewModel, id: "ses-1")?.busyStatus == .running }
        #expect(running)

        // A swipe that got through anyway is a no-op: no removal, no snackbar.
        viewModel.removeFromRecents(sessionId: "ses-1", title: "Alpha")
        #expect(viewModel.uiState.recentsRemovals.isEmpty)
        #expect(viewModel.uiState.snackbar == nil)

        viewModel.onSessionLongPress(sessionId: "ses-1", title: "Alpha", worktree: "/repo")
        #expect(viewModel.uiState.sessionActions.recentsAction == .remove)
        #expect(viewModel.uiState.sessionActions.recentsRemovalBlocked == .running)
        viewModel.chooseSessionRecentsAction()
        #expect(viewModel.uiState.sessionActions.sheetVisible)
        #expect(viewModel.uiState.recentsRemovals.isEmpty)
        viewModel.dismissSessionActions()

        // Idle again: removable.
        statusLive.emit(directory: "/repo", snapshot: SessionActivitySnapshot(entries: [:], seeded: true))
        let idle = await waitUntil { homeSession(viewModel, id: "ses-1")?.busyStatus == nil }
        #expect(idle)
        viewModel.onSessionLongPress(sessionId: "ses-1", title: "Alpha", worktree: "/repo")
        #expect(viewModel.uiState.sessionActions.recentsRemovalBlocked == nil)
        viewModel.chooseSessionRecentsAction()
        #expect(viewModel.uiState.recentsRemovals["ses-1"] != nil)
    }

    @Test func aSessionThatNeedsInputCannotBeRemoved() async {
        let name = "ProjectListHomeRecentsTests-\(UUID().uuidString)"
        let defaults = UserDefaults(suiteName: name)!
        defer { defaults.removePersistentDomain(forName: name) }
        let preferences = HomeDisplayPreferences(defaults: defaults)
        preferences.setHomeStyle(.recents)
        let permissions = ControllablePermissionLiveStore()
        let viewModel = await loadedModel(permissions: permissions, preferences: preferences)
        let observed = await waitUntil { permissions.observedDirectories.contains("/repo") }
        #expect(observed)
        permissions.emit(directory: "/repo", sessionIDs: ["ses-1"])
        let waiting = await waitUntil { homeSession(viewModel, id: "ses-1")?.needsInput == true }
        #expect(waiting)

        viewModel.removeFromRecents(sessionId: "ses-1", title: "Alpha")
        #expect(viewModel.uiState.recentsRemovals.isEmpty)
        #expect(viewModel.uiState.snackbar == nil)

        viewModel.onSessionLongPress(sessionId: "ses-1", title: "Alpha", worktree: "/repo")
        #expect(viewModel.uiState.sessionActions.recentsAction == .remove)
        #expect(viewModel.uiState.sessionActions.recentsRemovalBlocked == .needsInput)
    }

    @Test func removingASessionHomeDoesNotListDoesNothing() async {
        let viewModel = await loadedModel()
        viewModel.removeFromRecents(sessionId: "ses-unlisted", title: "Gamma")
        #expect(viewModel.uiState.recentsRemovals.isEmpty)
        #expect(viewModel.uiState.snackbar == nil)
    }

    @Test func undoPutsBackTheRemovalItReplaced() async throws {
        let clock = RecentsTestClock()
        let viewModel = await loadedModel(clock: clock)
        viewModel.removeFromRecents(sessionId: "ses-1", title: "Alpha")
        let first = try #require(viewModel.uiState.recentsRemovals["ses-1"])

        clock.nowEpochMs += 1_000
        viewModel.removeFromRecents(sessionId: "ses-1", title: "Alpha")
        #expect(viewModel.uiState.recentsRemovals["ses-1"]?.removedAtMs == clock.nowEpochMs)
        let snackbar = try #require(viewModel.uiState.snackbar)
        viewModel.onSnackbarAction(snackbar)
        #expect(viewModel.uiState.recentsRemovals["ses-1"] == first)
    }

    @Test func undoIsIgnoredOnceAnotherServerIsActive() async throws {
        let persistence = InMemoryRecentsRemovalPersistence()
        let profileA = ConnectionProfile(baseURL: "http://127.0.0.1:4096/", username: "opencode", password: "", id: "profile-a")
        var manager: ActiveConnectionManager?
        let viewModel = await loadedModel(
            recentsRemovalStore: RecentsRemovalStore(persistence: persistence),
            initialProfile: profileA,
            onManager: { manager = $0 }
        )
        viewModel.removeFromRecents(sessionId: "ses-1", title: "Alpha")
        let snackbar = try #require(viewModel.uiState.snackbar)
        #expect(persistence.load(profileKey: "profile-a").map(\.sessionId) == ["ses-1"])

        var profileB = profileA
        profileB.id = "profile-b"
        try #require(manager).apply(profileB, serverProtocol: nil)
        viewModel.onSnackbarAction(snackbar)

        #expect(persistence.load(profileKey: "profile-a").map(\.sessionId) == ["ses-1"])
        #expect(persistence.load(profileKey: "profile-b").isEmpty)
    }

    @Test func removalsWithoutAProfileIdStayInMemory() async {
        let persistence = InMemoryRecentsRemovalPersistence()
        let viewModel = await loadedModel(recentsRemovalStore: RecentsRemovalStore(persistence: persistence))
        viewModel.removeFromRecents(sessionId: "ses-1", title: "Alpha")
        #expect(viewModel.uiState.recentsRemovals["ses-1"] != nil)
        #expect(persistence.load(profileKey: "http://127.0.0.1:4096/").isEmpty)
    }

    @Test func theReorderTickMovesTheClockAndTheRemovalOutlastsTheWindow() async {
        let clock = RecentsTestClock()
        let viewModel = await loadedModel(clock: clock)
        viewModel.removeFromRecents(sessionId: "ses-1", title: "Alpha")
        #expect(viewModel.uiState.recentsClockEpochMs == clock.nowEpochMs)
        let published = viewModel.uiState.recentsClockEpochMs

        // Two days on: an unrelated publish keeps the clock, so the removal stays.
        clock.nowEpochMs += 48 * 3_600_000
        viewModel.consumeProjectRemovalSnackbar()
        #expect(viewModel.uiState.recentsClockEpochMs == published)
        #expect(viewModel.uiState.recentsRemovals["ses-1"] != nil)

        // The tick moves the clock. The removal is not pruned for age (#1275): only a return
        // rule, opening, or Show in Recents brings it back.
        viewModel.onRecentsReorderTick()
        #expect(viewModel.uiState.recentsClockEpochMs == clock.nowEpochMs)
        #expect(viewModel.uiState.recentsRemovals["ses-1"] != nil)
    }
}

/// A clock the test moves by hand.
@MainActor
private final class RecentsTestClock {
    var nowEpochMs = Int64(Date().timeIntervalSince1970 * 1000)
}

@MainActor
private final class ControllablePermissionLiveStore: PermissionLiveStore {
    private var continuations: [String: [UUID: AsyncStream<[PermissionRequest]>.Continuation]] = [:]
    private(set) var observedDirectories: Set<String> = []
    private(set) var invalidations = 0

    func emit(directory: String, sessionIDs: [String]) {
        let requests = sessionIDs.enumerated().map { index, sessionID in
            PermissionRequest(
                id: "per-\(index)", sessionID: sessionID, permission: "bash", patterns: [],
                metadata: [:], always: [], toolMessageID: nil, toolCallID: nil
            )
        }
        continuations[directory]?.values.forEach { $0.yield(requests) }
    }

    func observePermissions(directory: String) -> AsyncStream<[PermissionRequest]> {
        observedDirectories.insert(directory)
        return AsyncStream { continuation in
            let id = UUID()
            continuations[directory, default: [:]][id] = continuation
            continuation.yield([])
        }
    }

    func clearCache() {}

    func invalidate(directory: String?) {
        invalidations += 1
    }
}

@MainActor
private final class ControllableQuestionLiveStore: QuestionLiveStore {
    private var continuations: [String: [UUID: AsyncStream<[QuestionRequest]>.Continuation]] = [:]
    private(set) var observedDirectories: Set<String> = []
    private(set) var invalidations = 0

    func emit(directory: String, sessionIDs: [String]) {
        let requests = sessionIDs.enumerated().map { index, sessionID in
            QuestionRequest(id: "frm-\(index)", sessionID: sessionID, questions: [], toolMessageID: nil, toolCallID: nil)
        }
        continuations[directory]?.values.forEach { $0.yield(requests) }
    }

    func observeQuestions(directory: String) -> AsyncStream<[QuestionRequest]> {
        observedDirectories.insert(directory)
        return AsyncStream { continuation in
            let id = UUID()
            continuations[directory, default: [:]][id] = continuation
            continuation.yield([])
        }
    }

    func clearCache() {}

    func invalidate(directory: String?) {
        invalidations += 1
    }
}
