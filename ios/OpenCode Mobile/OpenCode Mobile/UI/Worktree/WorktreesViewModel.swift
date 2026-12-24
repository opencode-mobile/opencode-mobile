import Foundation
import Observation

/// One worktree row: never the main checkout.
struct WorktreeRowItem: Identifiable, Equatable {
    var id: String { directory }
    let projectKey: String
    let directory: String
    /// Branch, else folder name.
    let name: String
    let isRunning: Bool
    /// Uncommitted changes the server reported; nil until known or when it could not tell.
    let changeCount: Int?
    let isRemoving: Bool
}

/// A project group: the project (its main checkout), its worktrees, then "New worktree…".
struct WorktreesGroupItem: Identifiable, Equatable {
    var id: String { projectKey }
    let projectKey: String
    let displayName: String
    /// Added path that colours the project badge.
    let primaryPath: String
    let mainCheckout: String
    let worktrees: [WorktreeRowItem]
    /// The group's "New worktree…" row; a disabled one says why.
    let newWorktree: NewWorktreeAvailability
}

/// Bottom sheet of a worktree's actions.
struct WorktreeActionsItem: Equatable {
    let projectKey: String
    let directory: String
    let name: String
    let projectName: String
    /// Home shows worktrees, so its scope picker can select this one.
    let canShowOnHome: Bool
}

enum WorktreeRemoveDialog: Equatable {
    /// Remove, or Remove anyway when uncommitted work may be lost: `changeCount` changes,
    /// `changesUnknown` (the server refused without force and gave no count), or `changesUnchecked`
    /// (the change count could not be read, so the screen cannot say). `hasSessions` when Home
    /// lists sessions in the worktree (it loads a window of them, so it gives no count).
    case confirm(
        directory: String,
        name: String,
        changeCount: Int?,
        changesUnknown: Bool,
        hasSessions: Bool,
        changesUnchecked: Bool = false
    )
    /// A session runs in the worktree: stop it first.
    case blocked(name: String, session: SessionListItem)

    /// Known to lose changes, so a v2 remove forces.
    var losesChanges: Bool {
        guard case let .confirm(_, _, changeCount, changesUnknown, _, _) = self else { return false }
        return changesUnknown || (changeCount ?? 0) > 0
    }

    /// Remove anyway rather than Remove.
    var warnsAboutChanges: Bool {
        guard case let .confirm(_, _, _, _, _, changesUnchecked) = self else { return false }
        return losesChanges || changesUnchecked
    }
}

enum WorktreesSnackbar: Equatable {
    case removed(name: String, id: UInt64 = .random(in: 1 ... .max))
    /// `message` is the server's own words.
    /// `message` is the server's own words; nil when the server could not be reached.
    case failed(name: String, directory: String, message: String?, id: UInt64 = .random(in: 1 ... .max))
}

/// Worktrees screen: every worktree of Home's projects, its sessions and uncommitted changes, and
/// creating and removing one. Projects and sessions come from Home through `HomeWorktreesFeed`;
/// Show sessions, New session, a finished create and a finished remove go back to Home the same way.
@MainActor
@Observable
final class WorktreesViewModel {
    private(set) var groups: [WorktreesGroupItem] = []
    private(set) var actions: WorktreeActionsItem?
    private(set) var dialog: WorktreeRemoveDialog?
    private(set) var snackbar: WorktreesSnackbar?
    /// The About worktrees sheet.
    private(set) var aboutVisible = false
    /// The New worktree form in its bottom sheet. It creates in place and stays on this screen;
    /// Home lists the project again once the server has the checkout, which adds the row here.
    let createForm: WorktreeCreateModel
    /// One-shot: back to Home, which already has the request.
    private(set) var closeToken = 0
    /// One-shot: the running session that blocks a remove.
    private(set) var sessionToOpen: SessionListItem?
    /// Home shows worktrees; false hides Show sessions on Home.
    var homeShowsWorktrees = true

    var worktreeCount: Int { groups.reduce(0) { $0 + $1.worktrees.count } }
    var projectCount: Int { groups.count }

    @ObservationIgnored private let feed: HomeWorktreesFeed
    @ObservationIgnored private let repository: any WorktreeRepository
    @ObservationIgnored private let changeCount: @Sendable (String) async -> Int?
    /// The connected server's protocol, which decides the form's branch and base rows.
    @ObservationIgnored private let serverProtocol: () -> ServerProtocol
    /// The Connection Profile the app is on; a create belongs to the one it started on.
    @ObservationIgnored private let profileID: () -> String?
    @ObservationIgnored private var changeCounts: [String: Int?] = [:]
    /// One load per worktree Home lists.
    @ObservationIgnored private var changeLoads: [String: Task<Void, Never>] = [:]
    @ObservationIgnored private var removing: Set<String> = []
    /// Removed here; hidden until Home's list no longer has them.
    @ObservationIgnored private var removed: Set<String> = []
    @ObservationIgnored private var snapshot = HomeWorktreesSnapshot()

    init(
        feed: HomeWorktreesFeed,
        repository: any WorktreeRepository,
        changeCount: @escaping @Sendable (String) async -> Int?,
        serverProtocol: @escaping () -> ServerProtocol = { .v1 },
        profileID: @escaping () -> String? = { nil },
        createForm: WorktreeCreateModel? = nil
    ) {
        self.feed = feed
        self.repository = repository
        self.changeCount = changeCount
        self.serverProtocol = serverProtocol
        self.profileID = profileID
        self.createForm = createForm ?? WorktreeCreateModel(repository: repository)
    }

    /// Reads Home's latest projects and sessions and loads change counts not asked for yet. The
    /// view calls it on appear and whenever the feed changes.
    func sync() {
        // Another server or a disconnect: an open form does not apply.
        if feed.snapshot.projects.isEmpty { createForm.dismiss() }
        snapshot = feed.snapshot
        loadChangeCounts()
        publish()
    }

    func openActions(directory: String) {
        guard let (project, worktree) = find(directory) else { return }
        actions = WorktreeActionsItem(
            projectKey: project.key,
            directory: worktree.directory,
            name: worktree.folderName,
            projectName: project.displayName,
            canShowOnHome: homeShowsWorktrees
        )
    }

    func dismissActions() {
        actions = nil
    }

    func openAbout() {
        aboutVisible = true
    }

    func dismissAbout() {
        aboutVisible = false
    }

    /// "New worktree…" of project `projectKey`: the form, made from the project's main checkout.
    func openCreate(projectKey: String) {
        guard let project = snapshot.projects.first(where: { $0.key == projectKey }),
              newWorktreeAvailability(project).enabled
        else {
            DiagnosticLog.info(.session, "worktree create skipped reason=unavailable")
            return
        }
        let source = project.mainCheckoutDirectory
        createForm.open(
            origin: .worktrees(projectKey: project.key),
            serverProtocol: serverProtocol(),
            projectID: project.projectID,
            sourceDirectory: source,
            sourceBranch: project.worktree(at: source)?.branch
        )
    }

    /// Creates the worktree and closes the form; a failed create keeps it open with the reason.
    func submitCreate() async {
        guard let form = createForm.state, form.canSubmit else {
            // An invalid name: the form shows why.
            _ = await createForm.submit()
            return
        }
        let project = form.projectID ?? ""
        let startedOn = profileID()
        DiagnosticLog.info(.session, "worktree create start project=\(project)")
        switch await createForm.submitOutcome() {
        case .notSubmitted:
            break
        case .created:
            DiagnosticLog.info(.session, "worktree create success project=\(project)")
            createForm.dismiss()
            askHomeToList(form, startedOn: startedOn)
        case let .failed(error):
            DiagnosticLog.warning(.session, "worktree create failed project=\(project) cause=\(WorktreeCreateError.logCause(error))")
            // A v1 server without the worktree route now disables every "New worktree…" row.
            publish()
        case .closed(failure: nil):
            // The sheet closed first, but the worktree exists: Home still lists the project again.
            DiagnosticLog.info(.session, "worktree create success project=\(project)")
            askHomeToList(form, startedOn: startedOn)
        case let .closed(failure: error?):
            DiagnosticLog.warning(.session, "worktree create failed project=\(project) cause=\(WorktreeCreateError.logCause(error))")
            publish()
        }
    }

    /// After a server switch Home shows another server, which does not have the new worktree.
    private func askHomeToList(_ form: WorktreeCreateFormState, startedOn: String?) {
        guard profileID() == startedOn else { return }
        feed.send(.created(directory: form.sourceDirectory))
    }

    /// The sheet closed. A create in flight still finishes on the server.
    func dismissCreate() {
        createForm.dismiss()
    }

    func showOnHome(directory: String) {
        guard let (project, worktree) = find(directory) else { return }
        actions = nil
        feed.send(.showSessions(projectKey: project.key, directory: worktree.directory))
        closeToken += 1
    }

    func newSessionHere(directory: String) {
        guard let (_, worktree) = find(directory) else { return }
        actions = nil
        feed.send(.newSession(directory: worktree.directory))
        closeToken += 1
    }

    /// Remove worktree…: a running session blocks it; otherwise confirm.
    func requestRemove(directory: String) {
        guard let (_, worktree) = find(directory) else { return }
        actions = nil
        let sessions = snapshot.sessions(in: worktree.directory)
        if let running = sessions.first(where: \.isRunning) {
            dialog = .blocked(
                name: worktree.folderName,
                session: SessionListItem(id: running.id, title: running.title, worktree: running.directory)
            )
            return
        }
        dialog = .confirm(
            directory: worktree.directory,
            name: worktree.folderName,
            changeCount: changeCounts[worktree.directory] ?? nil,
            changesUnknown: false,
            hasSessions: !sessions.isEmpty,
            // Still loading or failed. v1 removes with force, so say it rather than act clean.
            changesUnchecked: (changeCounts[worktree.directory] ?? nil) == nil
        )
    }

    func dismissDialog() {
        dialog = nil
    }

    func confirmRemove() async {
        guard let dialog, case let .confirm(directory, _, _, _, _, _) = dialog else { return }
        self.dialog = nil
        await remove(directory: directory, force: dialog.losesChanges)
    }

    func showRunningSession() {
        guard case let .blocked(_, session)? = dialog else { return }
        dialog = nil
        sessionToOpen = session
    }

    func consumeSessionToOpen() {
        sessionToOpen = nil
    }

    /// Retry from the failure snackbar: the same remove, after the same confirmation.
    func retry(directory: String) {
        snackbar = nil
        requestRemove(directory: directory)
    }

    func snackbarShown() {
        snackbar = nil
    }

    private func remove(directory: String, force: Bool) async {
        guard let (project, worktree) = find(directory), !removing.contains(worktree.directory) else { return }
        removing.insert(worktree.directory)
        publish()
        let request = RemoveWorktreeRequest(
            projectID: project.projectID,
            projectDirectory: project.mainCheckoutDirectory,
            directory: worktree.directory,
            force: force
        )
        var failure: WorktreeRemoveError?
        do {
            try await repository.remove(request)
        } catch let error as WorktreeRemoveError {
            failure = error
        } catch {
            failure = .failed(message: error.localizedDescription, cause: WorktreeCreateError.logCause(error))
        }
        removing.remove(worktree.directory)
        switch failure {
        case nil:
            removed.insert(worktree.directory)
            feed.send(.removed(projectKey: project.key, directory: worktree.directory))
            snackbar = .removed(name: worktree.folderName)
        case .forceRequired?:
            // The count was unknown or stale: say changes will be lost, then force.
            let count = changeCounts[worktree.directory] ?? nil
            changeCounts[worktree.directory] = .some(nil)
            dialog = .confirm(
                directory: worktree.directory,
                name: worktree.folderName,
                changeCount: count.flatMap { $0 > 0 ? $0 : nil },
                changesUnknown: true,
                hasSessions: !snapshot.sessions(in: worktree.directory).isEmpty
            )
        case let error?:
            DiagnosticLog.warning(.session, "worktree remove failed project=\(project.projectID ?? "") cause=\(error.logCause)")
            let message: String? = if case .unreachable = error { nil } else { error.message }
            snackbar = .failed(name: worktree.folderName, directory: worktree.directory, message: message)
        }
        publish()
    }

    private func loadChangeCounts() {
        let listed = snapshot.projects
            .flatMap { snapshot.removableWorktrees($0) }
            .map(\.directory)
        // A worktree that left the list takes its count along: a later one at its path is new.
        for directory in Set(changeLoads.keys).subtracting(listed) {
            changeLoads.removeValue(forKey: directory)?.cancel()
            changeCounts.removeValue(forKey: directory)
        }
        for directory in listed where changeLoads[directory] == nil {
            changeLoads[directory] = Task { [weak self, changeCount] in
                let count = await changeCount(directory)
                guard let self, !Task.isCancelled else { return }
                self.changeCounts[directory] = count
                self.publish()
            }
        }
    }

    private func newWorktreeAvailability(_ project: HomeProject) -> NewWorktreeAvailability {
        .worktrees(
            isRepository: project.isRepository,
            projectID: project.projectID,
            serverCanCreate: repository.canCreateWorktrees
        )
    }

    private func find(_ directory: String) -> (HomeProject, HomeWorktree)? {
        let key = worktreePathKey(directory)
        for project in snapshot.projects {
            if let worktree = snapshot.removableWorktrees(project).first(where: { worktreePathKey($0.directory) == key }) {
                return (project, worktree)
            }
        }
        return nil
    }

    private func publish() {
        // Home lists the project again after a remove; until then the row stays hidden here.
        removed = removed.filter { find($0) != nil }
        let next = snapshot.projects.filter(\.isRepository).map { project in
            WorktreesGroupItem(
                projectKey: project.key,
                displayName: project.displayName,
                primaryPath: project.primaryPath,
                mainCheckout: project.mainCheckoutDirectory,
                worktrees: snapshot.removableWorktrees(project)
                    .filter { !removed.contains($0.directory) }
                    .map { worktree in
                        let sessions = snapshot.sessions(in: worktree.directory)
                        return WorktreeRowItem(
                            projectKey: project.key,
                            directory: worktree.directory,
                            name: worktree.folderName,
                            isRunning: sessions.contains(where: \.isRunning),
                            changeCount: changeCounts[worktree.directory] ?? nil,
                            isRemoving: removing.contains(worktree.directory)
                        )
                    },
                newWorktree: newWorktreeAvailability(project)
            )
        }
        if next != groups { groups = next }
    }
}
