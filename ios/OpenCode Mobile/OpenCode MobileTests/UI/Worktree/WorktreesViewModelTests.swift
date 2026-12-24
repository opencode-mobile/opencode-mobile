import Foundation
import Testing
@testable import OpenCode_Mobile

/// #833: the Worktrees screen model, remove flow, and what it asks Home to do.
@MainActor
struct WorktreesViewModelTests {
    @Test func groupsWorktreesUnderTheirProjectWithSessionsRunningAndChanges() async {
        let feed = makeFeed(sessions: [session("s1", "/wt/search", running: true), session("s2", "/wt/search")])
        let model = makeModel(feed, changes: ["/wt/search": 3, "/wt/typo": 0])
        await settle()

        #expect(model.worktreeCount == 2)
        #expect(model.projectCount == 2)
        let acme = model.groups[0]
        #expect(acme.mainCheckout == "/repo")
        #expect(acme.worktrees.map(\.name) == ["search", "typo"])
        #expect(acme.worktrees[0].isRunning)
        #expect(acme.worktrees[0].changeCount == 3)
        #expect(acme.worktrees[1].changeCount == 0)
        #expect(model.groups[1].worktrees.isEmpty)
    }

    @Test func aRunningSessionBlocksRemoveAndCanBeOpened() async {
        let feed = makeFeed(sessions: [session("s1", "/wt/search", running: true, title: "Search")])
        let model = makeModel(feed)

        model.requestRemove(directory: "/wt/search")
        guard case let .blocked(name, running)? = model.dialog else {
            Issue.record("expected the blocked dialog")
            return
        }
        #expect(name == "search")
        model.showRunningSession()

        #expect(model.dialog == nil)
        #expect(model.sessionToOpen == running)
        #expect(running.id == "s1")
        #expect(running.worktree == "/wt/search")
    }

    @Test func uncommittedChangesForceTheRemoveAndTheRowLeaves() async {
        let feed = makeFeed(sessions: [session("s2", "/wt/search")])
        let repository = RemoveRepository()
        let model = makeModel(feed, repository: repository, changes: ["/wt/search": 2])
        await settle()

        model.requestRemove(directory: "/wt/search")
        #expect(model.dialog == .confirm(directory: "/wt/search", name: "search", changeCount: 2, changesUnknown: false, hasSessions: true))
        #expect(model.dialog?.losesChanges == true)
        // Home lists a window of sessions, so the note names no count.
        #expect(WorktreesCopy.removeNotes(model.dialog).map(\.text.resolved) == [
            "2 uncommitted changes will be lost.",
            "Sessions that use this worktree stay on Home but can\u{2019}t run here again.",
        ])
        await model.confirmRemove()

        #expect(repository.requests == [RemoveWorktreeRequest(projectID: "acme", projectDirectory: "/repo", directory: "/wt/search", force: true)])
        #expect(model.groups[0].worktrees.map(\.name) == ["typo"])
        guard case let .removed(name, _)? = model.snackbar else {
            Issue.record("expected the removed snackbar")
            return
        }
        #expect(name == "search")
        #expect(feed.removed == ["/wt/search": "acme"])
    }

    @Test func aCleanWorktreeIsRemovedWithoutForce() async {
        let repository = RemoveRepository()
        let model = makeModel(makeFeed(), repository: repository, changes: ["/wt/typo": 0])
        await settle()

        model.requestRemove(directory: "/wt/typo")
        #expect(model.dialog?.losesChanges == false)
        await model.confirmRemove()

        #expect(repository.requests.map(\.force) == [false])
    }

    @Test func forceRequiredAsksAgainWithUnknownChanges() async {
        let repository = RemoveRepository(errors: [.forceRequired(message: "dirty")])
        let model = makeModel(makeFeed(), repository: repository)

        model.requestRemove(directory: "/wt/typo")
        await model.confirmRemove()
        guard case let .confirm(_, _, _, changesUnknown, _, _)? = model.dialog else {
            Issue.record("expected the confirmation again")
            return
        }
        #expect(changesUnknown)
        await model.confirmRemove()

        #expect(repository.requests.map(\.force) == [false, true])
    }

    @Test func anUnreadableChangeCountWarnsInsteadOfActingClean() async {
        // No count for /wt/typo, as on a server that cannot tell.
        let repository = RemoveRepository()
        let model = makeModel(makeFeed(), repository: repository)
        await settle()

        model.requestRemove(directory: "/wt/typo")
        guard case let .confirm(_, _, _, _, _, changesUnchecked)? = model.dialog else {
            Issue.record("expected the confirmation")
            return
        }
        #expect(changesUnchecked)
        #expect(model.dialog?.warnsAboutChanges == true)
        #expect(model.dialog?.losesChanges == false)
        #expect(WorktreesCopy.removeNotes(model.dialog).count == 1)
        await model.confirmRemove()

        // v2 does not force on a guess; a dirty checkout comes back as forceRequired.
        #expect(repository.requests.map(\.force) == [false])
    }

    @Test func aFailureKeepsTheRowAndOffersRetry() async {
        let repository = RemoveRepository(errors: [.failed(message: "Invalid worktree directory")])
        let feed = makeFeed()
        let model = makeModel(feed, repository: repository, changes: ["/wt/typo": 0])
        await settle()

        model.requestRemove(directory: "/wt/typo")
        await model.confirmRemove()

        guard case let .failed(_, directory, message, _)? = model.snackbar else {
            Issue.record("expected the failure snackbar")
            return
        }
        #expect(message == "Invalid worktree directory")
        let row = model.groups[0].worktrees.first { $0.name == "typo" }
        #expect(row?.isRemoving == false)
        #expect(feed.removed.isEmpty)

        model.retry(directory: directory)
        guard case .confirm? = model.dialog else {
            Issue.record("expected Retry to confirm again")
            return
        }
    }

    @Test func showOnHomeAndNewSessionGoBackToHome() {
        let feed = makeFeed()
        var requests: [HomeWorktreeRequest] = []
        feed.onRequest = { requests.append($0) }
        let model = makeModel(feed)

        model.openActions(directory: "/wt/search")
        #expect(model.actions?.projectName == "Acme")
        model.showOnHome(directory: "/wt/search")
        #expect(model.actions == nil)
        model.newSessionHere(directory: "/wt/typo")

        #expect(requests == [.showSessions(projectKey: "acme", directory: "/wt/search"), .newSession(directory: "/wt/typo")])
        #expect(model.closeToken == 2)
    }

    @Test func menuSubtitleCountsWorktreesAcrossProjects() {
        #expect(WorktreesCopy.menuSubtitle(makeFeed().snapshot) == "2 across 1 project")
        #expect(WorktreesCopy.menuSubtitle(HomeWorktreesSnapshot()) == "None")
    }

    @Test func aFolderTheServerDidNotListAsAWorktreeIsNotARow() {
        // The added path /tmp/repo is the main checkout through a symlink: Home groups it as a
        // non-main entry, but the server never listed it as a worktree.
        let feed = HomeWorktreesFeed()
        feed.publish(HomeWorktreesSnapshot(
            projects: [
                HomeProject(
                    key: "acme",
                    projectID: "acme",
                    displayName: "Acme",
                    memberPaths: ["/tmp/repo"],
                    isRepository: true,
                    worktrees: [
                        HomeWorktree(directory: "/private/tmp/repo", branch: "main", isMain: true),
                        HomeWorktree(directory: "/tmp/repo", branch: "main", isMain: false),
                        HomeWorktree(directory: "/wt/a", branch: nil, isMain: false),
                    ]
                ),
            ],
            removableDirectories: ["/wt/a"]
        ))
        let model = makeModel(feed)

        #expect(model.groups.first?.worktrees.map(\.directory) == ["/wt/a"])
        model.requestRemove(directory: "/tmp/repo")
        #expect(model.dialog == nil)
        #expect(feed.snapshot.worktreeCount == 1)
    }

    @Test func oneFolderUnderTwoSpellingsIsOneRow() {
        // v1 lists /tmp/…; Home also knows the folder (and the main checkout) as /private/tmp/….
        let feed = HomeWorktreesFeed()
        feed.publish(HomeWorktreesSnapshot(
            projects: [
                HomeProject(
                    key: "acme",
                    projectID: "acme",
                    displayName: "Acme",
                    memberPaths: ["/tmp/repo"],
                    isRepository: true,
                    worktrees: [
                        HomeWorktree(directory: "/private/tmp/repo", branch: "main", isMain: true),
                        HomeWorktree(directory: "/private/tmp/wt/v1-cleanup", branch: "opencode/v1-cleanup", isMain: false),
                        HomeWorktree(directory: "/tmp/repo", branch: "main", isMain: false),
                        HomeWorktree(directory: "/tmp/wt/v1-cleanup", branch: "opencode/v1-cleanup", isMain: false),
                    ]
                ),
            ],
            sessions: [session("s1", "/private/tmp/wt/v1-cleanup")],
            removableDirectories: ["/tmp/wt/v1-cleanup", "/tmp/repo"]
        ))
        let model = makeModel(feed)

        let rows = model.groups.first?.worktrees ?? []
        #expect(rows.map(\.directory) == ["/tmp/wt/v1-cleanup"])
        #expect(rows.first?.name == "v1-cleanup")
        #expect(feed.snapshot.worktreeCount == 1)
        // The session under the /private/tmp alias still counts as in this worktree.
        model.requestRemove(directory: "/tmp/wt/v1-cleanup")
        guard case let .confirm(_, _, _, _, hasSessions, _)? = model.dialog else {
            Issue.record("expected the confirmation")
            return
        }
        #expect(hasSessions)
        #expect(HomeRowLocation.isRemoved("/private/tmp/wt/v1-cleanup", in: ["/tmp/wt/v1-cleanup"]))
    }

    @Test func anUnreachableServerGetsAPlainMessage() async {
        let repository = RemoveRepository(errors: [.unreachable(message: "The network connection was lost.")])
        let model = makeModel(makeFeed(), repository: repository, changes: ["/wt/typo": 0])
        await settle()

        model.requestRemove(directory: "/wt/typo")
        await model.confirmRemove()

        guard case let .failed(_, _, message, _)? = model.snackbar else {
            Issue.record("expected the failure snackbar")
            return
        }
        #expect(message == nil)
        #expect(WorktreesCopy.menuSubtitle(HomeWorktreesSnapshot(worktreesLoaded: false)) == nil)
    }

    @Test func theMainCheckoutCannotBeRemoved() {
        let model = makeModel(makeFeed())

        model.requestRemove(directory: "/repo")
        model.openActions(directory: "/repo")

        #expect(model.dialog == nil)
        #expect(model.actions == nil)
    }

    @Test func removedWorktreeSessionsStayOnHomeStruckThrough() {
        let project = HomeProject(
            key: "acme",
            projectID: "acme",
            displayName: "Acme",
            memberPaths: ["/repo"],
            isRepository: true,
            worktrees: [HomeWorktree(directory: "/repo", branch: "main", isMain: true)]
        )

        let removed = HomeRowLocation.make(
            project: project,
            sessionDirectory: "/wt/gone",
            includesProjectName: false,
            removedDirectories: ["/wt/gone"]
        )
        let other = HomeRowLocation.make(project: project, sessionDirectory: "/wt/other", includesProjectName: false)

        #expect(removed?.parts == [.removed("gone")])
        #expect(other?.parts == [.text("other")])
        let segments = removed?.listItemSegments(tone: .tertiary) ?? []
        #expect(segments.map(\.text) == ["gone", " · worktree removed"])
        #expect(segments.first?.tone == .removed)
    }

    @Test func removedWorktreeExtrasStayEvenWithoutASessionDirectory() {
        let fold = HomeWorktreeSessionFold()
        let extra = SessionListItem(id: "gone", title: "Gone", worktree: "/wt/gone", updatedAtEpochMs: 2)
        let main = SessionListItem(id: "main", title: "Main", worktree: "/repo", updatedAtEpochMs: 1)
        _ = fold.apply(addedPath: "/repo", current: [main], nextExtras: [extra])

        fold.retainedDirectories = ["/wt/gone"]
        // v1 no longer lists the removed worktree.
        let merged = fold.apply(addedPath: "/repo", current: [main], nextExtras: [])

        #expect(merged.map(\.id) == ["gone", "main"])
    }

    // MARK: Project groups, New worktree and About (#1348)

    @Test func aProjectWithoutWorktreesIsAGroupOfItsProjectAndTheNewWorktreeRow() {
        let model = makeModel(makeFeed())

        let web = model.groups[1]
        #expect(web.displayName == "Web")
        #expect(web.worktrees.isEmpty)
        #expect(web.newWorktree.enabled)
        // An enabled row is the bare "New worktree…"; only a disabled one explains itself.
        #expect(web.newWorktree.subtitle == nil)
        #expect(model.groups.map(\.newWorktree.enabled) == [true, true])
    }

    @Test func aWorktreeRowSaysHowMuchChanged() {
        #expect(WorktreesCopy.changes(3) == "3 changed")
        #expect(WorktreesCopy.changes(0) == "No changes")
    }

    @Test func newWorktreeCreatesInPlaceAndAsksHomeToListTheProjectAgain() async {
        let feed = makeFeed()
        var requests: [HomeWorktreeRequest] = []
        feed.onRequest = { requests.append($0) }
        let repository = RemoveRepository()
        let model = makeModel(feed, repository: repository)

        model.openCreate(projectKey: "acme")
        let form = try? #require(model.createForm.state)
        #expect(form?.origin == .worktrees(projectKey: "acme"))
        #expect(form?.sourceDirectory == "/repo")
        #expect(form?.sourceBranch == "main")
        #expect(form?.submitTitle.resolved == "Create")
        model.createForm.updateName("tax-fix")
        await model.submitCreate()

        #expect(repository.createRequests == [
            CreateWorktreeRequest(projectID: "acme", sourceDirectory: "/repo", name: "tax-fix", baseRef: nil),
        ])
        #expect(!model.createForm.isPresented)
        // It stays on the screen: Home lists the project again, which adds the row here.
        #expect(requests == [.created(directory: "/repo")])
        #expect(model.closeToken == 0)
    }

    @Test func aV2ServerPicksTheBaseInTheForm() async {
        let repository = RemoveRepository(branches: ["main", "dev"])
        let model = makeModel(makeFeed(), repository: repository, serverProtocol: .v2)

        model.openCreate(projectKey: "acme")
        #expect(model.createForm.state?.baseSelectable == true)
        model.createForm.showBasePicker()
        #expect(model.createForm.state?.basePickerVisible == true)
        model.createForm.selectBase("dev")
        model.createForm.updateName("tax-fix")
        await model.submitCreate()

        #expect(repository.createRequests.map(\.baseRef) == ["dev"])
    }

    @Test func aFailedCreateKeepsTheFormAndListsNothing() async {
        let feed = makeFeed()
        var requests: [HomeWorktreeRequest] = []
        feed.onRequest = { requests.append($0) }
        let repository = RemoveRepository(createError: WorktreeCreateError(message: "fatal: already exists"))
        let model = makeModel(feed, repository: repository)

        model.openCreate(projectKey: "web")
        model.createForm.updateName("tax-fix")
        await model.submitCreate()

        #expect(model.createForm.state?.errorMessage?.resolved == "Couldn't create the worktree: fatal: already exists")
        #expect(model.createForm.state?.name == "tax-fix")
        #expect(requests.isEmpty)
        model.dismissCreate()
        #expect(!model.createForm.isPresented)
    }

    @Test func anotherServerClosesTheOpenCreateForm() {
        let feed = makeFeed()
        let model = makeModel(feed)
        model.openCreate(projectKey: "acme")
        #expect(model.createForm.isPresented)

        feed.publish(HomeWorktreesSnapshot())
        model.sync()

        #expect(!model.createForm.isPresented)
    }

    @Test func closingTheFormMidCreateStillAsksHomeToListTheProjectAgain() async {
        let feed = makeFeed()
        var requests: [HomeWorktreeRequest] = []
        feed.onRequest = { requests.append($0) }
        let repository = RemoveRepository()
        let model = makeModel(feed, repository: repository)

        model.openCreate(projectKey: "acme")
        model.createForm.updateName("tax-fix")
        repository.beforeCreateReturns = { await MainActor.run { model.dismissCreate() } }
        await model.submitCreate()

        #expect(!model.createForm.isPresented)
        #expect(requests == [.created(directory: "/repo")])
    }

    @Test func closingTheFormBeforeAFailedCreateListsNothing() async {
        let feed = makeFeed()
        var requests: [HomeWorktreeRequest] = []
        feed.onRequest = { requests.append($0) }
        let repository = RemoveRepository(createError: WorktreeCreateError(message: "fatal: already exists"))
        let model = makeModel(feed, repository: repository)

        model.openCreate(projectKey: "acme")
        model.createForm.updateName("tax-fix")
        repository.beforeCreateReturns = { await MainActor.run { model.dismissCreate() } }
        await model.submitCreate()

        #expect(!model.createForm.isPresented)
        #expect(requests.isEmpty)
    }

    /// #1357: a create belongs to its server; the next server's Home is not asked about its folder.
    @Test(arguments: [false, true])
    func aCreateThatFinishesAfterAServerSwitchAsksTheNextHomeForNothing(closesForm: Bool) async {
        let feed = makeFeed()
        var requests: [HomeWorktreeRequest] = []
        feed.onRequest = { requests.append($0) }
        let repository = RemoveRepository()
        let server = CurrentServer()
        let model = WorktreesViewModel(
            feed: feed,
            repository: repository,
            changeCount: { _ in nil },
            profileID: { server.id }
        )
        model.sync()
        model.openCreate(projectKey: "acme")
        repository.beforeCreateReturns = {
            await MainActor.run {
                server.id = "linux"
                if closesForm { model.dismissCreate() }
            }
        }
        await model.submitCreate()

        #expect(!model.createForm.isPresented)
        #expect(requests.isEmpty)
    }

    /// #1357: the log says why a create failed, without the server's words.
    @Test(arguments: [false, true])
    func aFailedCreateLogsItsCauseWithoutServerText(closesForm: Bool) async {
        let projectID = "prj-1357-\(closesForm)"
        let feed = HomeWorktreesFeed()
        feed.publish(HomeWorktreesSnapshot(projects: [
            HomeProject(
                key: projectID,
                projectID: projectID,
                displayName: "Acme",
                memberPaths: ["/repo"],
                isRepository: true,
                worktrees: [HomeWorktree(directory: "/repo", branch: "main", isMain: true)]
            ),
        ]))
        let repository = RemoveRepository(
            createError: WorktreeCreateError(message: "fatal: '/wt/tax-fix' already exists", cause: "HTTP 409")
        )
        let model = makeModel(feed, repository: repository)

        model.openCreate(projectKey: projectID)
        model.createForm.updateName("tax-fix")
        if closesForm {
            repository.beforeCreateReturns = { await MainActor.run { model.dismissCreate() } }
        }
        await model.submitCreate()

        let entry = DiagnosticLogBuffer.shared.snapshot().entries.last {
            $0.message.hasPrefix("worktree create failed project=\(projectID)")
        }
        #expect(entry?.level == .warning)
        #expect(entry?.message == "worktree create failed project=\(projectID) cause=HTTP 409")
    }

    /// #1357: the same for a remove; the snackbar still shows the server's words.
    @Test(arguments: [
        RemoveFailureCase(
            error: WorktreeRemoteError.http(
                statusCode: 409,
                body: #"{"name":"WorktreeError","data":{"message":"fatal: '/wt/typo' is used by branch 'feature/typo'"}}"#
            ),
            shown: "fatal: '/wt/typo' is used by branch 'feature/typo'",
            cause: "HTTP 409"
        ),
        RemoveFailureCase(
            error: URLError(.cannotConnectToHost, userInfo: [NSLocalizedDescriptionKey: "No answer from example.com"]),
            shown: nil,
            cause: "NSURLErrorDomain:-1004"
        ),
    ])
    func aFailedRemoveLogsItsCauseWithoutServerText(failure: RemoveFailureCase) async {
        let projectID = "prj-1357-remove-\(failure.cause)"
        let feed = HomeWorktreesFeed()
        feed.publish(HomeWorktreesSnapshot(
            projects: [
                HomeProject(
                    key: projectID,
                    projectID: projectID,
                    displayName: "Acme",
                    memberPaths: ["/repo"],
                    isRepository: true,
                    worktrees: [
                        HomeWorktree(directory: "/repo", branch: "main", isMain: true),
                        HomeWorktree(directory: "/wt/typo", branch: "feature/typo", isMain: false),
                    ]
                ),
            ],
            removableDirectories: ["/wt/typo"]
        ))
        let repository = DefaultWorktreeRepository(
            remote: FailingRemoveRemote(error: failure.error),
            protocolProvider: { .v2 }
        )
        let model = makeModel(feed, repository: repository, changes: ["/wt/typo": 0])
        await settle()

        // The buffer is on disk, so it can hold lines of an earlier run.
        let earlier = Set(DiagnosticLogBuffer.shared.snapshot().entries.map(\.id))
        model.requestRemove(directory: "/wt/typo")
        await model.confirmRemove()

        guard case let .failed(_, _, message, _)? = model.snackbar else {
            Issue.record("expected the failure snackbar")
            return
        }
        #expect(message == failure.shown)
        let entries = DiagnosticLogBuffer.shared.snapshot().entries.filter { !earlier.contains($0.id) }.map(\.message)
        #expect(entries.contains("worktree remove failed project=\(projectID) cause=\(failure.cause)"))
        #expect(!entries.contains { $0.contains("worktree remove failed") && $0.contains("feature/typo") })
        #expect(!entries.contains { $0.contains("worktree remove failed") && $0.contains("example.com") })
    }

    /// #1357: the row kept the count of the worktree removed at the same path.
    @Test func aWorktreeRecreatedAtARemovedPathLoadsItsOwnChangeCount() async {
        let feed = makeFeed()
        let listed = feed.snapshot
        let counts = ChangeCounts(["/wt/search": 3, "/wt/typo": 0])
        let model = WorktreesViewModel(feed: feed, repository: RemoveRepository(), changeCount: { await counts.count($0) })
        func publish(_ snapshot: HomeWorktreesSnapshot) async {
            feed.publish(snapshot)
            model.sync()
            await settle()
        }
        await publish(listed)
        model.requestRemove(directory: "/wt/search")
        await model.confirmRemove()

        // Home publishes for another reason before it lists the project again.
        var other = listed
        other.sessions = [session("s1", "/repo")]
        await publish(other)
        var without = listed
        without.removableDirectories = ["/wt/typo"]
        await publish(without)
        counts.set("/wt/search", 0)
        await publish(listed)

        #expect(model.groups[0].worktrees.map(\.name) == ["search", "typo"])
        #expect(model.groups[0].worktrees.map(\.changeCount) == [0, 0])
        // The worktree that stayed listed is not asked again.
        #expect(counts.asked.sorted() == ["/wt/search", "/wt/search", "/wt/typo"])
    }

    @Test func aLateChangeCountOfARemovedWorktreeIsDropped() async {
        let feed = makeFeed()
        let listed = feed.snapshot
        let counts = ChangeCounts(["/wt/search": 3, "/wt/typo": 0], holdsFirstAnswerFor: "/wt/search")
        let model = WorktreesViewModel(feed: feed, repository: RemoveRepository(), changeCount: { await counts.count($0) })
        model.sync()
        await settle()

        var without = listed
        without.removableDirectories = ["/wt/typo"]
        feed.publish(without)
        model.sync()
        counts.set("/wt/search", 0)
        feed.publish(listed)
        model.sync()
        await settle()
        #expect(model.groups[0].worktrees.first?.changeCount == 0)
        counts.release()
        await settle()

        #expect(model.groups[0].worktrees.first?.changeCount == 0)
    }

    @Test func aServerThatCannotCreateDisablesEveryNewWorktreeRow() {
        let repository = RemoveRepository()
        repository.canCreateWorktrees = false
        let model = makeModel(makeFeed(), repository: repository)

        let row = model.groups[0].newWorktree
        #expect(!row.enabled)
        #expect(row.subtitle.map { String(localized: $0) } == "This server can't create worktrees")
        model.openCreate(projectKey: "acme")
        #expect(!model.createForm.isPresented)
    }

    @Test func aboutOpensAndCloses() {
        let model = makeModel(makeFeed())

        #expect(!model.aboutVisible)
        model.openAbout()
        #expect(model.aboutVisible)
        model.dismissAbout()
        #expect(!model.aboutVisible)
    }

    @Test func theActionsSheetCarriesTheWorktreePath() {
        let model = makeModel(makeFeed())

        model.openActions(directory: "/wt/search")

        #expect(model.actions?.directory == "/wt/search")
        #expect(model.actions?.name == "search")
    }

    // MARK: Helpers

    private func makeModel(
        _ feed: HomeWorktreesFeed,
        repository: any WorktreeRepository = RemoveRepository(),
        changes: [String: Int] = [:],
        serverProtocol: ServerProtocol = .v1
    ) -> WorktreesViewModel {
        let model = WorktreesViewModel(
            feed: feed,
            repository: repository,
            changeCount: { changes[$0] },
            serverProtocol: { serverProtocol }
        )
        model.sync()
        return model
    }

    private func makeFeed(sessions: [HomeWorktreeSession] = []) -> HomeWorktreesFeed {
        let feed = HomeWorktreesFeed()
        feed.publish(HomeWorktreesSnapshot(
            projects: [
                HomeProject(
                    key: "acme",
                    projectID: "acme",
                    displayName: "Acme",
                    memberPaths: ["/repo"],
                    isRepository: true,
                    worktrees: [
                        HomeWorktree(directory: "/repo", branch: "main", isMain: true),
                        HomeWorktree(directory: "/wt/search", branch: "feature/search", isMain: false),
                        HomeWorktree(directory: "/wt/typo", branch: nil, isMain: false),
                    ]
                ),
                HomeProject(
                    key: "web",
                    projectID: "web",
                    displayName: "Web",
                    memberPaths: ["/web"],
                    isRepository: true,
                    worktrees: [HomeWorktree(directory: "/web", branch: nil, isMain: true)]
                ),
                HomeProject(
                    key: "path:/notes",
                    projectID: nil,
                    displayName: "notes",
                    memberPaths: ["/notes"],
                    isRepository: false,
                    worktrees: []
                ),
            ],
            sessions: sessions,
            removableDirectories: ["/wt/search", "/wt/typo"]
        ))
        return feed
    }

    private func session(_ id: String, _ directory: String, running: Bool = false, title: String? = nil) -> HomeWorktreeSession {
        HomeWorktreeSession(id: id, title: title ?? id, directory: directory, isRunning: running)
    }

    /// Lets the change-count tasks finish.
    private func settle() async {
        for _ in 0 ..< 20 { await Task.yield() }
    }
}

/// The Connection Profile the app is on, which a test can switch.
@MainActor
private final class CurrentServer {
    var id = "mac"
}

/// Change counts by directory; can hold the first answer for one, as it was when asked.
@MainActor
private final class ChangeCounts {
    private var counts: [String: Int]
    private var heldDirectory: String?
    private var held: CheckedContinuation<Void, Never>?
    private(set) var asked: [String] = []

    init(_ counts: [String: Int], holdsFirstAnswerFor heldDirectory: String? = nil) {
        self.counts = counts
        self.heldDirectory = heldDirectory
    }

    func set(_ directory: String, _ count: Int) {
        counts[directory] = count
    }

    func count(_ directory: String) async -> Int? {
        asked.append(directory)
        let count = counts[directory]
        if directory == heldDirectory {
            heldDirectory = nil
            await withCheckedContinuation { held = $0 }
        }
        return count
    }

    func release() {
        held?.resume()
        held = nil
    }
}

struct RemoveFailureCase: Sendable {
    let error: any Error
    /// What the snackbar shows.
    let shown: String?
    let cause: String
}

private struct FailingRemoveRemote: WorktreeRemote {
    let error: any Error

    func listV2(projectID: String) async throws -> [String] { throw error }
    func refreshV2(projectID: String) async throws { throw error }
    func listV1(directory: String) async -> V1WorktreeHTTP { .notFound }
    func createV2(projectID: String, from: String, name: String?, branch: String?) async throws -> String { throw error }
    func createV1(directory: String, name: String?) async throws -> CreatedWorktree { throw error }
    func branchesV2(directory: String) async throws -> [String] { throw error }
    func removeV2(projectID: String, directory: String, force: Bool) async throws { throw error }
    func removeV1(projectDirectory: String, directory: String) async throws { throw error }
}

private final class RemoveRepository: WorktreeRepository, @unchecked Sendable {
    private var errors: [WorktreeRemoveError]
    private let createError: WorktreeCreateError?
    private let branches: [String]
    private(set) var requests: [RemoveWorktreeRequest] = []
    private(set) var createRequests: [CreateWorktreeRequest] = []
    var canCreateWorktrees = true
    /// Runs while a create is in flight, before the server's answer comes back.
    var beforeCreateReturns: (@Sendable () async -> Void)?

    init(errors: [WorktreeRemoveError] = [], createError: WorktreeCreateError? = nil, branches: [String] = []) {
        self.errors = errors
        self.createError = createError
        self.branches = branches
    }

    func create(_ request: CreateWorktreeRequest) async throws -> CreatedWorktree {
        createRequests.append(request)
        await beforeCreateReturns?()
        if let createError { throw createError }
        return CreatedWorktree(directory: "/wt/\(request.name ?? "new")", name: request.name ?? "new", branch: nil)
    }

    func baseBranches(directory: String) async throws -> [String] { branches }

    func remove(_ request: RemoveWorktreeRequest) async throws {
        requests.append(request)
        if !errors.isEmpty { throw errors.removeFirst() }
    }

    func load(addedPath: String, projectID: String?) async -> WorktreeLoad { .unloaded }
    func loadRefreshed(addedPath: String, projectID: String?) async -> WorktreeLoad { .unloaded }
    func refresh(projectID: String) async -> Bool { false }
    func refetch(projectID: String) async -> WorktreeLoad { .unloaded }
    func onDisconnected() {}
    func onConnection(key: String) {}
}
