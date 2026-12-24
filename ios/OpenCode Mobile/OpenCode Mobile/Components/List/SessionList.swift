import SwiftUI

private let sessionListFallbackBottomSpacer: CGFloat = 168

enum SessionListStatus: Hashable {
    case idle
    /// A permission or question waits on the user (#1217). Wins over every other status.
    case needsInput
    case running
    case retrying(attempt: Int?)
    /// v1: a run finished while this device was away (local, per device).
    case ready
    /// v2: the latest run succeeded and nobody has viewed it yet (server unread).
    case done
    /// v2: the latest run failed and nobody has viewed it yet.
    case failed
    /// v2: the latest run was interrupted and nobody has viewed it yet.
    case stopped

    var isAttention: Bool {
        switch self {
        case .needsInput, .running, .retrying, .ready, .done, .failed, .stopped: true
        case .idle: false
        }
    }

    /// Running or Retrying.
    var isBusy: Bool {
        switch self {
        case .running, .retrying: true
        default: false
        }
    }

    /// A finished run the user has not seen yet: Ready (v1) or Done / Failed / Stopped (v2).
    var isReady: Bool {
        switch self {
        case .ready, .done, .failed, .stopped: true
        case .idle, .needsInput, .running, .retrying: false
        }
    }

    func listItemStatus(isStale: Bool = false) -> OpenCodeListItemStatus {
        let base: OpenCodeListItemStatus
        switch self {
        case .idle:
            base = OpenCodeListItemStatus(text: "session_list.status.idle", tone: .info)
        case .needsInput:
            base = OpenCodeListItemStatus(text: "session_list.status.needs_input", tone: .warning)
        case .running:
            base = OpenCodeListItemStatus(text: "session_list.status.running", tone: .interactive)
        case let .retrying(attempt):
            let text: OpenCodeText
            if let attempt {
                text = OpenCodeText(LocalizedStringResource(
                    "session_list.status.retrying_attempt",
                    defaultValue: "Retrying · \(attempt)"
                ))
            } else {
                text = "session_list.status.retrying"
            }
            base = OpenCodeListItemStatus(text: text, tone: .warning)
        case .ready:
            base = OpenCodeListItemStatus(text: "session_list.status.ready", tone: .success)
        case .done:
            base = OpenCodeListItemStatus(text: "session_list.status.done", tone: .success)
        case .failed:
            base = OpenCodeListItemStatus(text: "session_list.status.failed", tone: .error)
        case .stopped:
            base = OpenCodeListItemStatus(text: "session_list.status.stopped", tone: .warning)
        }
        if isStale {
            return OpenCodeListItemStatus(text: base.text, tone: .stale)
        }
        return base
    }
}

struct SessionListSession: Identifiable, Hashable {
    let id: String
    let title: String
    let worktree: String
    /// Resolved while drawing, so a changed icon shows at once.
    let badge: BadgeSubject
    var letter: BadgeGlyph { badge.identity.glyph }
    var letterAccent: LetterAccent { badge.identity.accent }
    let subtitle: String
    let status: SessionListStatus
    let statusIsStale: Bool
    let caption: String
    let updatedAtEpochMs: Int64?
    /// Directory the session runs in. `worktree` is the Home project key for filters and counts.
    let directory: String
    /// Worktree scope this row belongs to, when its project lists more than one worktree.
    let worktreeScopeID: String?
    /// Worktree line of a git project row (branch · folder). Nil keeps the `subtitle` path.
    let location: HomeRowLocation?
    /// Project name shown on the line above `location`.
    let projectName: String?
    /// Worktree part of a compact row: the shortened branch, or the folder on a detached HEAD.
    /// Nil on the main checkout, for non-git projects, and while worktrees are off.
    let worktreeLabel: String?
    /// `worktreeLabel` was removed from the server.
    let worktreeRemoved: Bool
    /// When an unseen run finished, where the server says (v2). Recent's return rules read it.
    let finishedAtEpochMs: Int64?

    init(
        id: String,
        title: String,
        worktree: String,
        badge: BadgeSubject,
        subtitle: String,
        status: SessionListStatus,
        statusIsStale: Bool = false,
        caption: String,
        updatedAtEpochMs: Int64? = nil,
        directory: String? = nil,
        worktreeScopeID: String? = nil,
        location: HomeRowLocation? = nil,
        projectName: String? = nil,
        worktreeLabel: String? = nil,
        worktreeRemoved: Bool = false,
        finishedAtEpochMs: Int64? = nil
    ) {
        self.id = id
        self.title = title
        self.worktree = worktree
        self.badge = badge
        self.subtitle = subtitle
        self.status = status
        self.statusIsStale = statusIsStale
        self.caption = caption
        self.updatedAtEpochMs = updatedAtEpochMs
        self.directory = directory ?? worktree
        self.worktreeScopeID = worktreeScopeID
        self.location = location
        self.projectName = projectName
        self.worktreeLabel = worktreeLabel
        self.worktreeRemoved = worktreeRemoved
        self.finishedAtEpochMs = finishedAtEpochMs
    }

    /// The row as Recent membership reads it.
    var recentsCandidate: RecentsCandidate {
        RecentsCandidate(
            id: id,
            updatedAtEpochMs: updatedAtEpochMs,
            isBusy: status.isBusy,
            isUnseen: status.isReady,
            needsInput: status == .needsInput,
            finishedAtEpochMs: finishedAtEpochMs
        )
    }

    /// Whether Mark as read applies: finished and not yet seen, and not active (an active
    /// session's swipe is blocked). Matches Android.
    var canMarkAsRead: Bool {
        let candidate = recentsCandidate
        return candidate.isUnseen && candidate.activeReason == nil
    }
}

/// Which of Home's lists a ``SessionList`` draws (#1217).
enum SessionListMode: Hashable {
    /// Time-ladder Home: Recent, then days and weeks.
    case timeLadder
    /// Recents Home: only Recent, minus sessions removed from it, then Show all sessions.
    /// `clockEpochMs` is the Screen Model's Recents clock; membership never reads the wall clock.
    case recents(removals: [String: RecentsRemoval], clockEpochMs: Int64)
    /// All sessions: days and weeks without Recent. A removed session still in the window is
    /// labeled Removed from Recents, by the same clock as Recent.
    case allSessions(removals: [String: RecentsRemoval], clockEpochMs: Int64)

    var removals: [String: RecentsRemoval] {
        switch self {
        case .timeLadder: [:]
        case let .recents(removals, _), let .allSessions(removals, _): removals
        }
    }

    /// The Recents clock; nil on the time ladder, which has no removals.
    var clockEpochMs: Int64? {
        switch self {
        case .timeLadder: nil
        case let .recents(_, clock), let .allSessions(_, clock): clock
        }
    }

    /// Same for every removal set, so the list keeps its order while removals change.
    var kindID: String {
        switch self {
        case .timeLadder: "ladder"
        case .recents: "recents"
        case .allSessions: "all"
        }
    }

    var isRecents: Bool {
        if case .recents = self { return true }
        return false
    }

    /// All sessions is its own screen: it filters with chips and has no dock (Add project, New
    /// session).
    var showsDock: Bool {
        if case .allSessions = self { return false }
        return true
    }
}

enum SessionListRecentsCopy {
    static let allSessions: OpenCodeText = "recents.all_sessions_title"
    static let recentTitle: OpenCodeText = "session_list.section.recent"
    static let allSessionsSubtitle: OpenCodeText = "recents.all_sessions_subtitle"
    static let earlier: OpenCodeText = "recents.earlier"
    static let widenWindow: OpenCodeText = "recents.widen_window"
    static let changeWindow: OpenCodeText = "recents.change_window"
    /// Hide from Recents: the session sheet's entry and the accessibility action.
    static let remove: OpenCodeText = "recents.remove"
    /// Hide: the label a long swipe reveals.
    static let hideSwipe: OpenCodeText = "recents.hide_swipe"
    static let markAsRead: OpenCodeText = "recents.mark_as_read"
    static let markAllAsRead: OpenCodeText = "recents.mark_all_as_read"
    static let removedLabel: OpenCodeText = "recents.removed_label"
    /// All sessions' mark on a session hidden from Recents, read as "Hidden from Recents".
    static let removedMark = OpenCodeListItemCaptionMark(icon: .eyeOff, accessibilityLabel: removedLabel)

    /// The short reason a Recent row's blocked swipe shows: the status that keeps it in Recents.
    static func swipeBlockedReason(_ reason: RecentsActiveReason) -> OpenCodeText {
        switch reason {
        case .running: "session_list.status.running"
        case .needsInput: "session_list.status.needs_input"
        }
    }

    /// Why Remove from Recents is disabled in the session sheet, as its second line.
    static func staysInRecents(_ reason: RecentsActiveReason) -> OpenCodeText {
        switch reason {
        case .running: "recents.stays_running"
        case .needsInput: "recents.stays_needs_input"
        }
    }

    /// "Recent, Recent window: 24 hours": what VoiceOver reads for RECENT · 24h.
    static func windowAccessibilityLabel(hours: Int) -> OpenCodeText {
        let recent = OpenCodeText(stringLiteral: "session_list.section.recent").resolved
        let window = OpenCodeText(stringLiteral: "settings.recent_window.title").resolved
        let value = RecentWindowLabel.long(hours).resolved
        return .verbatim("\(recent), \(window): \(value)")
    }

    static let clearedTitle: OpenCodeText = "recents.cleared_title"

    /// "4 cleared · New work shows up here": the All clear row's subtitle.
    static func clearedSubtitle(count: Int) -> OpenCodeText {
        OpenCodeText(LocalizedStringResource(
            "recents.cleared_subtitle",
            defaultValue: "\(count) cleared · New work shows up here",
            comment: "Subtitle of the All clear row. The argument is how many sessions the user removed from Recents inside the Recent window."
        ))
    }

    /// "Nothing in the last 24 hours": the placeholder row of an empty Recent.
    static func nothingRecent(windowHours: Int) -> OpenCodeText {
        let window = RecentWindowLabel.long(windowHours).resolved
        return OpenCodeText(LocalizedStringResource(
            "recents.nothing_recent",
            defaultValue: "Nothing in the last \(window)",
            comment: "Placeholder row when Recent is empty. The argument is the Recent window, such as \"24 hours\" or \"3 days\"."
        ))
    }
}

/// When the RECENT header also links to All sessions (#1217).
enum SessionListRecentsLink {
    /// The All sessions row at the end of Recent would sit behind the dock with the list at its
    /// top: its bottom in list content (nil when it is not laid out, far down a long list) is
    /// below the space above the dock. False until the list has a height.
    static func showsHeaderLink(endRowMaxY: CGFloat?, viewportHeight: CGFloat, dockHeight: CGFloat) -> Bool {
        guard viewportHeight > 0 else { return false }
        guard let endRowMaxY else { return true }
        return endRowMaxY > viewportHeight - dockHeight
    }
}

/// Where the All sessions row ends, and which copy of the row measured it. While a filter or
/// mode change crossfades the list, the old and new rows both exist; the old one disappears
/// last, so it may clear only its own measurement, never the new row's.
struct SessionListRecentsEndRowMeasure: Equatable {
    private var owner: UUID?
    private(set) var maxY: CGFloat?

    mutating func report(_ maxY: CGFloat, from owner: UUID) {
        self.owner = owner
        self.maxY = maxY
    }

    mutating func clear(from owner: UUID) {
        guard self.owner == owner else { return }
        self.owner = nil
        maxY = nil
    }
}

/// When Home's list asks for older sessions (#981).
enum SessionListPaging {
    /// What the list samples to decide on a load more. A change in any field samples again, so a
    /// load that ends or a window that gains more while near the end asks once more.
    struct Trigger: Equatable {
        let nearEnd: Bool
        let rowCount: Int
        let canLoadMore: Bool
        let loadingMore: Bool

        var loadsMore: Bool { nearEnd && canLoadMore && !loadingMore }
    }
}

/// Reports where its row ends in list content, as one copy with its own identity. A pushed screen
/// makes the row disappear, and `onGeometryChange` stays silent when it comes back in the same
/// place, so the row keeps its last position and reports it again when it appears.
struct SessionListRecentsEndRowReporter<Content: View>: View {
    @Binding var measure: SessionListRecentsEndRowMeasure
    @ViewBuilder let content: () -> Content
    @State private var owner = UUID()
    @State private var lastMaxY: CGFloat?

    var body: some View {
        content()
            .onGeometryChange(for: CGFloat.self, of: { $0.frame(in: .named(sessionListContentSpace)).maxY }) { maxY in
                lastMaxY = maxY
                measure.report(maxY, from: owner)
            }
            .onAppear {
                if let lastMaxY { measure.report(lastMaxY, from: owner) }
            }
            .onDisappear { measure.clear(from: owner) }
    }
}

/// A near-end row on screen under one filter.
private struct SessionListNearEndRow: Hashable {
    let filterId: String
    let sessionId: String
}

/// Rows on screen, by filter id and session id. A plain holder rather than view state, so a
/// scroll that brings rows in and out does not re-render the list; it reports the selected
/// filter's rows once they settle (#1124).
@MainActor
final class SessionListVisibleRows {
    nonisolated static let settleDelay: Duration = .milliseconds(150)

    private var rows: [String: [String: SessionListSession]] = [:]
    private var reported: Set<String>?
    private var task: Task<Void, Never>?

    func appeared(_ session: SessionListSession, filterId: String) {
        rows[filterId, default: [:]][session.id] = session
    }

    func disappeared(_ session: SessionListSession, filterId: String) {
        rows[filterId]?[session.id] = nil
    }

    /// Reports `filterId`'s rows to `report` after they settle, when they changed.
    func schedule(filterId: String, report: (([SessionListSession]) -> Void)?) {
        guard let report else { return }
        task?.cancel()
        task = Task { @MainActor [weak self] in
            try? await Task.sleep(for: Self.settleDelay)
            guard !Task.isCancelled, let self else { return }
            let visible = Array(self.rows[filterId, default: [:]].values)
            let ids = Set(visible.map(\.id))
            guard ids != self.reported else { return }
            self.reported = ids
            report(visible)
        }
    }

    /// The list left the screen: nothing is on it.
    func clear(report: (([SessionListSession]) -> Void)?) {
        task?.cancel()
        rows.removeAll()
        reported = []
        report?([])
    }
}

/// A project scope whose first server load has not landed yet.
enum SessionListScopeLoad: Hashable {
    case loading(isSlow: Bool)
    case failed(message: String)

    static var loadingSubtitle: String {
        String(localized: "session_list.scope_load.loading", defaultValue: "Loading sessions\u{2026}")
    }

    static var slowSubtitle: String {
        String(localized: "session_list.scope_load.slow", defaultValue: "Still loading\u{2026}")
    }

    static var slowListCaption: String {
        String(
            localized: "session_list.scope_load.slow_caption",
            defaultValue: "Still loading \u{2014} large projects can take a moment"
        )
    }

    static let failedListMessage: OpenCodeText = "session_list.scope_load.failed_message"
    static let retryTitle: OpenCodeText = "common.retry"

    /// Dock subtitle in place of the project path.
    var subtitle: String {
        switch self {
        case let .loading(isSlow): isSlow ? Self.slowSubtitle : Self.loadingSubtitle
        case let .failed(message): message
        }
    }

    var isLoading: Bool {
        if case .loading = self { return true }
        return false
    }

    static func failedListTitle(projectTitle: String) -> OpenCodeText {
        OpenCodeText(LocalizedStringResource(
            "session_list.scope_load.failed_title",
            defaultValue: "Couldn't load \(projectTitle)"
        ))
    }
}

struct SessionListFilterTab: Identifiable, Hashable {
    static let allId = "all"
    static let allTitle = "All"
    static let pickerAllTitle = "All projects"

    let id: String
    let title: String
    let subtitle: String
    /// Nil for All. Resolved while drawing, so a changed icon shows at once.
    let badge: BadgeSubject?
    var letter: BadgeGlyph? { badge?.identity.glyph }
    var accent: LetterAccent? { badge?.identity.accent }
    /// Set while this project's sessions are still loading or failed to load.
    let load: SessionListScopeLoad?
    /// One worktree of a multi-worktree project: an indented branch row in the picker.
    let isWorktree: Bool
    /// The tab a worktree scope sits inside (its project), for the dock swipe.
    let parentId: String?
    /// Picker row text when it differs from the dock (worktree rows, project worktree counts).
    let pickerTitleOverride: String?
    let pickerSubtitleOverride: String?

    var isAll: Bool { id == Self.allId }
    var pickerTitle: String { pickerTitleOverride ?? (isAll ? Self.pickerAllTitle : title) }
    var pickerSubtitle: String { pickerSubtitleOverride ?? subtitle }
    /// The dock keeps the project identity on a worktree scope; the picker names the worktree.
    var dockTitle: String { isWorktree ? title : pickerTitle }

    init(
        id: String,
        title: String,
        subtitle: String = "",
        badge: BadgeSubject? = nil,
        load: SessionListScopeLoad? = nil,
        isWorktree: Bool = false,
        parentId: String? = nil,
        pickerTitle: String? = nil,
        pickerSubtitle: String? = nil
    ) {
        self.id = id
        self.title = title
        self.subtitle = subtitle
        self.badge = badge
        self.load = load
        self.isWorktree = isWorktree
        self.parentId = parentId
        self.pickerTitleOverride = pickerTitle
        self.pickerSubtitleOverride = pickerSubtitle
    }

    /// `load` is loading while any project's first list is outstanding (a server switch).
    static func all(projectCount: Int, load: SessionListScopeLoad? = nil) -> SessionListFilterTab {
        SessionListFilterTab(
            id: allId,
            title: allTitle,
            subtitle: projectCount == 1 ? "1 project" : "\(projectCount) projects",
            load: load
        )
    }

    /// A Home project. The dock reads "All N worktrees" while worktrees are shown and the
    /// project has several, else the path; the picker row reads the path (its worktree pill
    /// carries the worktree count).
    static func homeProject(
        _ project: HomeProject,
        load: SessionListScopeLoad? = nil,
        worktreesEnabled: Bool = true
    ) -> SessionListFilterTab {
        let many = worktreesEnabled && project.hasManyWorktrees
        return SessionListFilterTab(
            id: HomeScope.project(project.key).id,
            title: project.displayName,
            subtitle: many ? HomeProjectCopy.allWorktrees(project.worktrees.count) : project.primaryPath,
            badge: .project(path: project.primaryPath, name: project.displayName),
            load: load,
            pickerSubtitle: project.primaryPath
        )
    }

    /// One worktree of a multi-worktree project. The dock keeps the project identity and reads
    /// "branch · folder" ("branch" for the main checkout, the folder when the branch is unknown).
    static func homeWorktree(
        _ worktree: HomeWorktree,
        of project: HomeProject
    ) -> SessionListFilterTab {
        let dockSubtitle: String
        if let branch = worktree.branch {
            dockSubtitle = worktree.isMain ? branch : branch + HomeRowLocation.separator + worktree.folderName
        } else {
            dockSubtitle = worktree.folderName
        }
        return SessionListFilterTab(
            id: HomeScope.worktree(projectKey: project.key, directory: worktree.directory).id,
            title: project.displayName,
            subtitle: dockSubtitle,
            badge: .project(path: project.primaryPath, name: project.displayName),
            isWorktree: true,
            parentId: HomeScope.project(project.key).id,
            pickerTitle: worktree.title,
            pickerSubtitle: worktree.subtitle
        )
    }

    static func project(
        worktree: String,
        title: String,
        load: SessionListScopeLoad? = nil
    ) -> SessionListFilterTab {
        SessionListFilterTab(
            id: worktree,
            title: title,
            subtitle: worktree,
            badge: .project(path: worktree, name: title),
            load: load
        )
    }

    /// Broader scope to offer when this worktree filter has no sessions. Nil while the
    /// project is still loading or failed, and for any scope that is not a worktree.
    /// Prefers the project when another worktree has sessions, otherwise All when another
    /// project does, otherwise the project so the empty worktree is not a dead end.
    /// `scopeHasSessions` says whether a scope id lists any loaded session.
    func worktreeFilterClear(
        broaderTabs: [SessionListFilterTab],
        visibleIsEmpty: Bool,
        scopeHasSessions: (String) -> Bool
    ) -> WorktreeFilterClear? {
        guard isWorktree, visibleIsEmpty, load == nil else { return nil }
        let parent = parentId.flatMap { id in broaderTabs.first { $0.id == id } }
        if parent?.load != nil { return nil }
        let all = broaderTabs.first { $0.isAll }
        if let parent, scopeHasSessions(parent.id) {
            return WorktreeFilterClear(filterId: parent.id, message: SessionListWorktreeEmptyCopy.otherWorktrees)
        }
        if let all, scopeHasSessions(all.id) {
            return WorktreeFilterClear(filterId: all.id, message: SessionListWorktreeEmptyCopy.otherProjects)
        }
        if let parent {
            return WorktreeFilterClear(filterId: parent.id, message: SessionListWorktreeEmptyCopy.everyWorktree)
        }
        if let parentId {
            return WorktreeFilterClear(filterId: parentId, message: SessionListWorktreeEmptyCopy.everyWorktree)
        }
        if let all {
            return WorktreeFilterClear(filterId: all.id, message: SessionListWorktreeEmptyCopy.everyProject)
        }
        return nil
    }
}

/// Scope a "Clear filter" action selects, and the line that explains why.
struct WorktreeFilterClear: Equatable {
    let filterId: String
    let message: OpenCodeText
}

enum SessionListWorktreeEmptyCopy {
    static let title: OpenCodeText = "session_list.worktree_empty.title"
    static let action: OpenCodeText = "session_list.worktree_empty.action"
    static let otherWorktrees: OpenCodeText = "session_list.worktree_empty.other_worktrees"
    static let otherProjects: OpenCodeText = "session_list.worktree_empty.other_projects"
    static let everyWorktree: OpenCodeText = "session_list.worktree_empty.every_worktree"
    static let everyProject: OpenCodeText = "session_list.worktree_empty.every_project"
}

struct SessionList<EmptyContent: View>: View {
    let sessions: [SessionListSession]
    let filterTabs: [SessionListFilterTab]
    let selectedFilterId: String
    /// Dock tab of a selection that is not one of `filterTabs` (a worktree scope).
    let selectedScopeTab: SessionListFilterTab?
    /// Session highlighted as the open trailing pane on tablets; nil on phones.
    let selectedSessionId: String?
    let createError: String?
    let onOpenProjectPicker: () -> Void
    let onFilterSelected: (String) -> Void
    let onSessionSelected: (SessionListSession) -> Void
    let onSessionLongPress: ((SessionListSession) -> Void)?
    let onAddProject: () -> Void
    let onNewSession: () -> Void
    let onNewSessionLongPress: (() -> Void)?
    /// Retry for a project scope whose load failed; receives the project worktree.
    let onRetryScopeLoad: ((String) -> Void)?
    let onRefresh: (() async -> Void)?
    let revealNewestToken: Int
    /// Change to scroll `selectedSessionId` into view (keyboard session navigation).
    let revealSelectedSessionToken: Int
    /// Rendered sessions under the selected filter, top to bottom, whenever the
    /// rendered order changes. Empty while nothing is rendered.
    let onDisplayedSessionsChange: (([SessionListSession]) -> Void)?
    /// Rows of the selected filter on screen now, once a scroll settles; again whenever that set
    /// changes, and empty when the list leaves the screen.
    let onVisibleSessionsChange: (([SessionListSession]) -> Void)?
    /// A row within ``nearEndRowCount`` of the end of the list appeared, or the list shows no
    /// rows, while `canLoadMore`: load older sessions.
    let onNearEnd: (() -> Void)?
    /// Older sessions are loading: a skeleton row closes the list.
    let showsLoadingFooter: Bool
    /// The selected filter has older sessions to load. A filter with no rows yet shows its
    /// loading placeholder and keeps loading (#981).
    let canLoadMore: Bool
    let showsEmptyContent: Bool
    /// Row style override, such as in the gallery. Nil follows the Session rows setting.
    let rowStyle: HomeSessionRowStyle?
    let mode: SessionListMode
    /// Swipe left on a Recent row (Recents mode).
    let onRemoveFromRecents: ((SessionListSession) -> Void)?
    /// Short swipe left on an unread finished Recent row (Recents mode); nil offers only Hide.
    let onMarkAsRead: ((SessionListSession) -> Void)?
    let onSwipeCancelled: ((String) -> Void)?
    /// The list applied a held reorder (Recents and All sessions): the Recents clock should move.
    let onRecentsReorderTick: (() -> Void)?
    /// The All sessions row at the end of Recent, and in its empty state (Recents mode).
    let onShowAllSessions: (() -> Void)?
    /// The placeholder row of an empty Recent opens the Recent window picker (Recents mode).
    let onChangeRecentWindow: (() -> Void)?
    let emptyContent: EmptyContent

    /// Rows from the end of the list whose appearance calls `onNearEnd`.
    static var nearEndRowCount: Int { 10 }

    @State private var bottomSafeAreaInset: CGFloat = 0
    @State private var dockHeight: CGFloat = 0
    @State private var homeDisplayPreferences = HomeDisplayPreferences.shared
    @State private var followingTop = true
    @State private var incomingFilterId: String
    /// Worktree scope of the incoming layer, held so the outgoing fade keeps it after the selection moves on.
    @State private var incomingScopeTab: SessionListFilterTab?
    @State private var feedLayers: [SessionListFeedLayer]
    @State private var incomingOpacity: CGFloat = 1
    @State private var outgoingOpacity: CGFloat = 0
    @State private var listCrossfadeTask: Task<Void, Never>?
    /// Near-end rows on screen, by filter id and session id.
    @State private var shownNearEndRows: Set<SessionListNearEndRow> = []
    @State private var visibleRows = SessionListVisibleRows()
    /// List height, and where the All sessions row ends in list content (#1217).
    @State private var listHeight: CGFloat = 0
    @State private var recentsEndRowMeasure = SessionListRecentsEndRowMeasure()
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    init(
        sessions: [SessionListSession],
        filterTabs: [SessionListFilterTab],
        selectedFilterId: String,
        selectedScopeTab: SessionListFilterTab? = nil,
        selectedSessionId: String? = nil,
        createError: String? = nil,
        onOpenProjectPicker: @escaping () -> Void = {},
        onFilterSelected: @escaping (String) -> Void = { _ in },
        onSessionSelected: @escaping (SessionListSession) -> Void,
        onSessionLongPress: ((SessionListSession) -> Void)? = nil,
        onAddProject: @escaping () -> Void,
        onNewSession: @escaping () -> Void,
        onNewSessionLongPress: (() -> Void)? = nil,
        onRetryScopeLoad: ((String) -> Void)? = nil,
        onRefresh: (() async -> Void)? = nil,
        revealNewestToken: Int = 0,
        revealSelectedSessionToken: Int = 0,
        onDisplayedSessionsChange: (([SessionListSession]) -> Void)? = nil,
        onVisibleSessionsChange: (([SessionListSession]) -> Void)? = nil,
        onNearEnd: (() -> Void)? = nil,
        showsLoadingFooter: Bool = false,
        canLoadMore: Bool = false,
        showsEmptyContent: Bool = false,
        rowStyle: HomeSessionRowStyle? = nil,
        mode: SessionListMode = .timeLadder,
        onRemoveFromRecents: ((SessionListSession) -> Void)? = nil,
        onMarkAsRead: ((SessionListSession) -> Void)? = nil,
        onSwipeCancelled: ((String) -> Void)? = nil,
        onRecentsReorderTick: (() -> Void)? = nil,
        onShowAllSessions: (() -> Void)? = nil,
        onChangeRecentWindow: (() -> Void)? = nil,
        @ViewBuilder emptyContent: () -> EmptyContent = { EmptyView() }
    ) {
        self.sessions = sessions
        self.filterTabs = filterTabs
        self.selectedFilterId = selectedFilterId
        self.selectedScopeTab = selectedScopeTab
        self.selectedSessionId = selectedSessionId
        self.createError = createError
        self.onOpenProjectPicker = onOpenProjectPicker
        self.onFilterSelected = onFilterSelected
        self.onSessionSelected = onSessionSelected
        self.onSessionLongPress = onSessionLongPress
        self.onAddProject = onAddProject
        self.onNewSession = onNewSession
        self.onNewSessionLongPress = onNewSessionLongPress
        self.onRetryScopeLoad = onRetryScopeLoad
        self.onRefresh = onRefresh
        self.revealNewestToken = revealNewestToken
        self.revealSelectedSessionToken = revealSelectedSessionToken
        self.onDisplayedSessionsChange = onDisplayedSessionsChange
        self.onVisibleSessionsChange = onVisibleSessionsChange
        self.onNearEnd = onNearEnd
        self.showsLoadingFooter = showsLoadingFooter
        self.canLoadMore = canLoadMore
        self.showsEmptyContent = showsEmptyContent
        self.rowStyle = rowStyle
        self.mode = mode
        self.onRemoveFromRecents = onRemoveFromRecents
        self.onMarkAsRead = onMarkAsRead
        self.onSwipeCancelled = onSwipeCancelled
        self.onRecentsReorderTick = onRecentsReorderTick
        self.onShowAllSessions = onShowAllSessions
        self.onChangeRecentWindow = onChangeRecentWindow
        self.emptyContent = emptyContent()
        _incomingFilterId = State(initialValue: selectedFilterId)
        _incomingScopeTab = State(initialValue: selectedScopeTab?.id == selectedFilterId ? selectedScopeTab : nil)
        _feedLayers = State(initialValue: [SessionListFeedLayer(id: selectedFilterId, isOutgoing: false)])
    }

    var body: some View {
        ZStack(alignment: .bottom) {
            ZStack {
                ForEach(feedLayers) { layer in
                    listBody(layer: layer)
                        .background(OpenCodeColors.backgroundBase)
                        .opacity(layer.isOutgoing ? outgoingOpacity : incomingOpacity)
                        .allowsHitTesting(!layer.isOutgoing)
                        .zIndex(layer.isOutgoing ? 1 : 0)
                }
            }
            .onChange(of: selectedFilterId) { _, newId in
                scheduleListCrossfade(to: newId)
            }
            .onChange(of: selectedScopeTab) { _, tab in
                guard let tab, tab.id == incomingFilterId else { return }
                incomingScopeTab = tab
            }

            if mode.showsDock {
                OpenCodeBottomFade(
                    height: max(dockHeight + OpenCodeBottomFade.overhang, OpenCodeBottomFade.overhang)
                        + bottomSafeAreaInset
                )
                .offset(y: bottomSafeAreaInset)
                .ignoresSafeArea(edges: .bottom)

                OpenCodeSessionListDock(
                    filterTabs: filterTabs,
                    selectedFilterId: selectedFilterId,
                    selectedScopeTab: selectedScopeTab,
                    createError: createError,
                    onOpenProjectPicker: onOpenProjectPicker,
                    onFilterSelected: onFilterSelected,
                    onAddProject: onAddProject,
                    onNewSession: onNewSession,
                    onNewSessionLongPress: onNewSessionLongPress
                )
                .background {
                    GeometryReader { geometry in
                        Color.clear
                            .onAppear { dockHeight = geometry.size.height }
                            .onChange(of: geometry.size.height) { _, height in
                                guard abs(dockHeight - height) > 0.5 else { return }
                                dockHeight = height
                            }
                    }
                }
                .onDisappear { dockHeight = 0 }
            }
        }
        .openCodeReadableColumn()
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(OpenCodeColors.backgroundBase)
        .preference(key: SessionListDockHeightKey.self, value: dockHeight)
        .onGeometryChange(for: CGFloat.self, of: { $0.size.height }) { listHeight = $0 }
        .accessibilityIdentifier("homeContent")
        .onDisappear {
            onDisplayedSessionsChange?([])
            visibleRows.clear(report: onVisibleSessionsChange)
        }
        .onChange(of: incomingFilterId) { _, filterId in
            visibleRows.schedule(filterId: filterId, report: onVisibleSessionsChange)
        }
        .background {
            GeometryReader { geometry in
                Color.clear
                    .onAppear { bottomSafeAreaInset = geometry.safeAreaInsets.bottom }
                    .onChange(of: geometry.safeAreaInsets.bottom) { _, inset in
                        bottomSafeAreaInset = inset
                    }
            }
        }
    }

    @ViewBuilder
    private func listBody(layer: SessionListFeedLayer) -> some View {
        let filterId = layer.id
        let isCurrent = !layer.isOutgoing
        let visible = sessions.visibleForFilter(filterId)
        // Worktree tabs are not in `filterTabs`. The outgoing layer keeps the tab it was
        // showing, since `selectedScopeTab` has already moved with the selection.
        let scopeTab = filterTabs.first { $0.id == filterId }
            ?? layer.scopeTab
            ?? (selectedScopeTab?.id == filterId ? selectedScopeTab : nil)
        // A filter with no rows yet but older sessions to load is still loading.
        let pagingLoad: SessionListScopeLoad? = isCurrent && canLoadMore && onNearEnd != nil ? .loading(isSlow: false) : nil
        let placeholderLoad = visible.isEmpty ? scopeTab?.load ?? pagingLoad : nil
        let loadingTab = placeholderLoad == nil ? nil : scopeTab
        let worktreeClear = scopeTab?.worktreeFilterClear(
            broaderTabs: filterTabs,
            visibleIsEmpty: visible.isEmpty,
            scopeHasSessions: { !sessions.visibleForFilter($0).isEmpty }
        )
        Group {
            if let loadingTab, let load = placeholderLoad {
                ScrollView {
                    scopeLoadContent(tab: loadingTab, load: load)
                        .padding(.bottom, bottomClearance)
                }
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .background(OpenCodeColors.backgroundBase)
                .modifier(SessionListRefreshableModifier(onRefresh: isCurrent ? onRefresh : nil))
                .onAppear {
                    if isCurrent { onDisplayedSessionsChange?([]) }
                }
                .transition(.opacity)
            } else if let worktreeClear {
                ScrollView {
                    OpenCodeEmptyState(
                        title: SessionListWorktreeEmptyCopy.title,
                        message: worktreeClear.message,
                        icon: .callSplit,
                        primaryAction: OpenCodeEmptyStateAction(title: SessionListWorktreeEmptyCopy.action) {
                            onFilterSelected(worktreeClear.filterId)
                        }
                    )
                    .frame(maxWidth: .infinity, minHeight: 420)
                    .padding(.bottom, bottomClearance)
                    .accessibilityIdentifier("sessionListWorktreeEmpty")
                }
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .background(OpenCodeColors.backgroundBase)
                .modifier(SessionListRefreshableModifier(onRefresh: isCurrent ? onRefresh : nil))
                .onAppear {
                    if isCurrent { onDisplayedSessionsChange?([]) }
                }
            } else if visible.isEmpty, showsEmptyContent {
                ScrollView {
                    emptyContent
                        .frame(maxWidth: .infinity, minHeight: 420)
                        .padding(.bottom, bottomClearance)
                }
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .background(OpenCodeColors.backgroundBase)
                .modifier(SessionListRefreshableModifier(onRefresh: isCurrent ? onRefresh : nil))
                .onAppear {
                    if isCurrent { onDisplayedSessionsChange?([]) }
                }
            } else {
                let nearEnd = isCurrent && onNearEnd != nil
                    ? Set(visible.suffix(Self.nearEndRowCount).map(\.id))
                    : []
                SessionListStabilizedScrollView(
                    visible: visible,
                    mode: mode,
                    recentWindowHours: homeDisplayPreferences.recentWindowHours,
                    revealNewestToken: isCurrent ? revealNewestToken : 0,
                    revealSessionToken: isCurrent ? revealSelectedSessionToken : 0,
                    revealSessionID: selectedSessionId,
                    bottomObscuredHeight: dockHeight,
                    followingTop: isCurrent ? $followingTop : .constant(true),
                    onRefresh: isCurrent ? onRefresh : nil,
                    onDisplayedSessionsChange: isCurrent ? onDisplayedSessionsChange : nil,
                    onReorderTick: isCurrent ? onRecentsReorderTick : nil,
                    showsLoadingFooter: isCurrent && showsLoadingFooter
                ) { section in
                    switch section.kind {
                    case .recent:
                        recentStack(section, filterId: filterId, nearEnd: nearEnd)
                    case .day, .week:
                        dayOrWeekSection(section, filterId: filterId, nearEnd: nearEnd)
                    }
                } trailingContent: { sectionsAreEmpty in
                    // Recents ends in All sessions, and an empty Recent draws its rows just above
                    // it in the same list, so the last swipe animates like any other: the header
                    // holds, the row leaves, All sessions slides up and All clear comes in.
                    if mode.isRecents {
                        if sectionsAreEmpty {
                            recentsEmptyContent(visible, filterId: filterId)
                        }
                        recentsEndRow
                    }
                }
                // A new mode starts its own order: Recent and All sessions share no sections.
                .id(filterId + "|" + mode.kindID)
                .transition(.opacity)
            }
        }
        .animation(.easeInOut(duration: 0.25), value: placeholderLoad)
        .task(id: isCurrent ? nearEndTrigger(filterId: filterId, visible: visible) : nil) {
            // Again when a load ends or the window gains more while still near the end, which
            // row appearance alone misses.
            if isCurrent, nearEndTrigger(filterId: filterId, visible: visible).loadsMore { onNearEnd?() }
        }
    }

    /// Space under placeholder and empty content: clear of the dock, or a small margin without one.
    private var bottomClearance: CGFloat {
        mode.showsDock ? max(dockHeight, sessionListFallbackBottomSpacer) : 24
    }

    private func nearEndTrigger(filterId: String, visible: [SessionListSession]) -> SessionListPaging.Trigger {
        let nearEndIDs = visible.suffix(Self.nearEndRowCount).map(\.id)
        return SessionListPaging.Trigger(
            nearEnd: visible.isEmpty || nearEndIDs.contains { shownNearEndRows.contains(SessionListNearEndRow(filterId: filterId, sessionId: $0)) },
            rowCount: visible.count,
            canLoadMore: canLoadMore && onNearEnd != nil,
            loadingMore: showsLoadingFooter
        )
    }

    @ViewBuilder
    private func scopeLoadContent(tab: SessionListFilterTab, load: SessionListScopeLoad) -> some View {
        switch load {
        case let .loading(isSlow):
            VStack(alignment: .leading, spacing: 0) {
                OpenCodeSectionHeader(title: .verbatim(tab.title))
                OpenCodeSessionListSkeleton(
                    accent: tab.accent,
                    caption: isSlow ? SessionListScopeLoad.slowListCaption : nil
                )
            }
        case .failed:
            OpenCodeEmptyState(
                title: SessionListScopeLoad.failedListTitle(projectTitle: tab.title),
                message: SessionListScopeLoad.failedListMessage,
                fillsAvailableSpace: false,
                primaryAction: onRetryScopeLoad.map { retry in
                    OpenCodeEmptyStateAction(title: SessionListScopeLoad.retryTitle) { retry(tab.id) }
                }
            )
            .padding(.top, 64)
            .accessibilityIdentifier("sessionListScopeLoadFailed")
        }
    }

    @ViewBuilder
    private func recentStack(_ section: HomeSessionLadderSection<SessionListSession>, filterId: String, nearEnd: Set<String>) -> some View {
        OpenCodeSectionHeader(
            title: .localized(section.title),
            value: mode.isRecents ? recentWindowValue : nil,
            trailing: recentHeaderTrailing
        )
        // The empty Recent draws the same header in the same place: swap it without a fade.
        .transition(.identity)

        ForEach(section.items, id: \.id) { session in
            sessionRow(session, showStatusDot: true, filterId: filterId, nearEnd: nearEnd)
                .openCodeSwipeAction(
                    SessionListRecentsCopy.hideSwipe,
                    icon: .close,
                    // An active session stays in Recents: the swipe gives a little and names why.
                    blockedReason: session.recentsCandidate.activeReason.map(SessionListRecentsCopy.swipeBlockedReason),
                    // An unread finished row: a short swipe marks it read, a long one hides it.
                    shortAction: markAsReadSwipe(session),
                    onSwipeCancelled: { onSwipeCancelled?(session.id) },
                    action: mode.isRecents ? onRemoveFromRecents.map { remove in { remove(session) } } : nil
                )
        }
    }

    private func markAsReadSwipe(_ session: SessionListSession) -> OpenCodeSwipeShortAction? {
        guard mode.isRecents, let onMarkAsRead, session.canMarkAsRead else { return nil }
        return OpenCodeSwipeShortAction(title: SessionListRecentsCopy.markAsRead, icon: .check) { onMarkAsRead(session) }
    }

    /// The All sessions row that ends Recent, empty or not. It reports where it ends, for the
    /// RECENT header's All sessions link.
    private var recentsEndRow: some View {
        SessionListRecentsEndRowReporter(measure: $recentsEndRowMeasure) {
            allSessionsRow
        }
    }

    /// All clear grows in with a light spring as the last row leaves; it only fades under
    /// Reduce Motion. A transition, so it plays only when the user clears rows, not on launch.
    private var recentsClearedTransition: AnyTransition {
        let insertion: AnyTransition = reduceMotion
            ? .opacity
            : .opacity.combined(with: .scale(scale: 0.9, anchor: .leading))
                .animation(.spring(response: 0.4, dampingFraction: 0.6))
        return .asymmetric(insertion: insertion, removal: .opacity)
    }

    /// RECENT's window, "· 24h", which opens the Recent window picker (Recents mode).
    private var recentWindowValue: OpenCodeSectionHeaderValue? {
        guard let onChangeRecentWindow else { return nil }
        let hours = homeDisplayPreferences.recentWindowHours
        return OpenCodeSectionHeaderValue(
            text: RecentWindowLabel.short(hours),
            accessibilityLabel: SessionListRecentsCopy.windowAccessibilityLabel(hours: hours),
            action: onChangeRecentWindow
        )
    }

    /// RECENT's "All sessions" link, while the All sessions row would sit behind the dock.
    private var recentHeaderTrailing: OpenCodeSectionHeaderTrailing? {
        guard mode.isRecents, let onShowAllSessions,
              SessionListRecentsLink.showsHeaderLink(
                  endRowMaxY: recentsEndRowMeasure.maxY,
                  viewportHeight: listHeight,
                  dockHeight: dockHeight
              )
        else { return nil }
        return .action(SessionListRecentsCopy.allSessions, onShowAllSessions)
    }

    /// Ends Recent, and the empty Recent: opens All sessions.
    @ViewBuilder
    private var allSessionsRow: some View {
        if let onShowAllSessions {
            OpenCodeListItem(
                title: SessionListRecentsCopy.allSessions,
                subtitle: SessionListRecentsCopy.allSessionsSubtitle,
                startDecorator: .iconCircle(.list),
                accessory: .disclosure,
                action: onShowAllSessions
            )
            .padding(.top, 8)
            .accessibilityIdentifier("sessionListShowAllSessions")
        }
    }

    /// An empty Recent (#1217): RECENT with a placeholder row that opens the Recent window
    /// picker and the newest older sessions under EARLIER; All sessions follows. A Recent the
    /// user cleared by removing its sessions shows an All clear row and no EARLIER instead.
    @ViewBuilder
    private func recentsEmptyContent(_ visible: [SessionListSession], filterId: String) -> some View {
        let windowHours = homeDisplayPreferences.recentWindowHours
        let widest = windowHours >= (RecentWindow.optionsHours.last ?? windowHours)
        let clearedCount = mode.clockEpochMs.map { clock in
            RecentsMembership.clearedCount(
                visible,
                candidate: \.recentsCandidate,
                removals: mode.removals,
                windowHours: windowHours,
                nowEpochMs: clock
            )
        } ?? 0
        let earlier: [SessionListSession] = clearedCount > 0 ? [] : mode.clockEpochMs.map { clock in
            RecentsMembership.earlier(
                visible,
                candidate: \.recentsCandidate,
                windowHours: windowHours,
                nowEpochMs: clock
            )
        } ?? []
        OpenCodeSectionHeader(title: SessionListRecentsCopy.recentTitle, value: recentWindowValue)
            .transition(.identity)
            .accessibilityIdentifier("sessionListRecentsEmpty")
        if clearedCount > 0 {
            OpenCodeListItem(
                title: SessionListRecentsCopy.clearedTitle,
                subtitle: SessionListRecentsCopy.clearedSubtitle(count: clearedCount),
                startDecorator: .iconCircle(.check, tone: .success)
            )
            .transition(recentsClearedTransition)
            .accessibilityIdentifier("sessionListRecentsCleared")
        } else {
            OpenCodeListItem(
                title: SessionListRecentsCopy.nothingRecent(windowHours: windowHours),
                subtitle: widest ? SessionListRecentsCopy.changeWindow : SessionListRecentsCopy.widenWindow,
                startDecorator: .iconCircle(.clock),
                action: onChangeRecentWindow
            )
            .transition(.opacity)
            .accessibilityIdentifier("sessionListRecentsNothing")
        }
        if !earlier.isEmpty {
            OpenCodeSectionHeader(title: SessionListRecentsCopy.earlier)
                .transition(.opacity)
            ForEach(earlier, id: \.id) { session in
                sessionRow(session, showStatusDot: false, filterId: filterId, nearEnd: [])
                    .transition(.opacity)
            }
        }
    }

    @ViewBuilder
    private func dayOrWeekSection(_ section: HomeSessionLadderSection<SessionListSession>, filterId: String, nearEnd: Set<String>) -> some View {
        OpenCodeSectionHeader(title: .localized(section.title))

        ForEach(section.items, id: \.id) { session in
            sessionRow(session, showStatusDot: false, filterId: filterId, nearEnd: nearEnd)
        }
    }

    /// All sessions marks a removed session that is still inside the Recent window.
    private func showsRemovedLabel(_ session: SessionListSession) -> Bool {
        guard case let .allSessions(removals, clock) = mode else { return false }
        let cutoff = RecentWindow.cutoffEpochMs(
            windowHours: homeDisplayPreferences.recentWindowHours,
            nowEpochMs: clock
        )
        return RecentsMembership.showsRemovedLabel(
            session.recentsCandidate,
            removal: removals[session.id],
            cutoffEpochMs: cutoff
        )
    }

    private var effectiveRowStyle: HomeSessionRowStyle {
        rowStyle ?? homeDisplayPreferences.sessionRowStyle
    }

    @ViewBuilder
    private func sessionRow(_ session: SessionListSession, showStatusDot: Bool, filterId: String, nearEnd: Set<String>) -> some View {
        SessionListRow(
            session: session,
            rowStyle: effectiveRowStyle,
            showStatusDot: showStatusDot,
            selected: selectedSessionId == session.id,
            // A muted mark before the time; the status stays free for Running, Needs input and the rest.
            captionMark: showsRemovedLabel(session) ? SessionListRecentsCopy.removedMark : nil,
            action: { onSessionSelected(session) },
            onLongPress: onSessionLongPress.map { handler in { handler(session) } }
        )
        .onAppear {
            visibleRows.appeared(session, filterId: filterId)
            visibleRows.schedule(filterId: incomingFilterId, report: onVisibleSessionsChange)
            guard nearEnd.contains(session.id) else { return }
            shownNearEndRows.insert(SessionListNearEndRow(filterId: filterId, sessionId: session.id))
            if canLoadMore { onNearEnd?() }
        }
        .onDisappear {
            visibleRows.disappeared(session, filterId: filterId)
            visibleRows.schedule(filterId: incomingFilterId, report: onVisibleSessionsChange)
            shownNearEndRows.remove(SessionListNearEndRow(filterId: filterId, sessionId: session.id))
        }
        .background {
            if selectedSessionId == session.id {
                GeometryReader { geometry in
                    Color.clear.preference(
                        key: SessionListSelectedRowFrameKey.self,
                        value: geometry.frame(in: .named(sessionListViewportSpace))
                    )
                }
            }
        }
    }

    private func scheduleListCrossfade(to newId: String) {
        guard incomingFilterId != newId else { return }
        followingTop = true
        listCrossfadeTask?.cancel()
        var snap = Transaction()
        snap.disablesAnimations = true
        withTransaction(snap) {
            outgoingOpacity = max(incomingOpacity, 0.001)
            incomingOpacity = 0
            feedLayers = [
                SessionListFeedLayer(id: newId, isOutgoing: false),
                SessionListFeedLayer(id: incomingFilterId, isOutgoing: true, scopeTab: incomingScopeTab),
            ]
            incomingFilterId = newId
            incomingScopeTab = selectedScopeTab?.id == newId ? selectedScopeTab : nil
        }
        listCrossfadeTask = Task { @MainActor in
            try? await Task.sleep(for: .milliseconds(16))
            guard !Task.isCancelled else { return }
            var fade = Transaction(
                animation: .timingCurve(
                    0.42,
                    0.0,
                    0.58,
                    1.0,
                    duration: SessionListScopePaging.listCrossfadeDuration
                )
            )
            fade.disablesAnimations = false
            withTransaction(fade) {
                incomingOpacity = 1
                outgoingOpacity = 0
            }
            try? await Task.sleep(for: .seconds(SessionListScopePaging.listCrossfadeDuration))
            guard !Task.isCancelled else { return }
            feedLayers = [SessionListFeedLayer(id: newId, isOutgoing: false)]
            outgoingOpacity = 0
        }
    }
}

/// Height of the list's floating dock (Add project, New session), so a screen can keep its
/// snackbar above it. 0 while no list is shown.
struct SessionListDockHeightKey: PreferenceKey {
    static let defaultValue: CGFloat = 0

    static func reduce(value: inout CGFloat, nextValue: () -> CGFloat) {
        value = max(value, nextValue())
    }
}

private struct SessionListFeedLayer: Identifiable, Equatable {
    let id: String
    let isOutgoing: Bool
    /// Worktree scope the layer shows, captured when it became the outgoing fade.
    var scopeTab: SessionListFilterTab? = nil
}

private let sessionListTopAnchorID = "session-list-top"
private let sessionListViewportSpace = "session-list-viewport"
/// The list's scrolled content, so a row's place in it does not move with the scroll.
let sessionListContentSpace = "session-list-content"

/// Frame of the selected row in the list viewport; nil while it is not laid out.
private struct SessionListSelectedRowFrameKey: PreferenceKey {
    static let defaultValue: CGRect? = nil

    static func reduce(value: inout CGRect?, nextValue: () -> CGRect?) {
        value = nextValue() ?? value
    }
}

/// Scrolling a keyboard-selected row into view without jumping when it is
/// already visible.
nonisolated enum SessionListReveal {
    /// `scrollTo` anchor for the selected row, or nil when it is fully visible above
    /// the bottom dock. A row above the viewport aligns to the top; one below (or
    /// under the dock) lands just above the dock; one not laid out yet is centered.
    static func anchor(rowFrame: CGRect?, viewportHeight: CGFloat, bottomObscuredHeight: CGFloat) -> UnitPoint? {
        guard viewportHeight > 0 else { return nil }
        guard let rowFrame else { return .center }
        let visibleBottom = viewportHeight - max(0, bottomObscuredHeight)
        if rowFrame.minY < 0 {
            return .top
        }
        guard rowFrame.maxY > visibleBottom else { return nil }
        // `scrollTo` lines up the same unit point of row and viewport. Pick the
        // point that puts the row's bottom edge on `visibleBottom`.
        let travel = viewportHeight - rowFrame.height
        guard travel > 0 else { return .top }
        let y = (visibleBottom - rowFrame.height) / travel
        return UnitPoint(x: 0.5, y: min(1, max(0, y)))
    }
}

enum SessionListStabilizedOrder {
    struct Snapshot: Equatable {
        var sections: [HomeSessionLadderSection<SessionListSession>]
        var lastAppliedAtEpochMs: Int64?
        var nextApplyAtEpochMs: Int64?
        var newcomerId: String?
        var seenIds: Set<String>
    }

    static func apply(
        visible: [SessionListSession],
        mode: SessionListMode = .timeLadder,
        recentWindowHours: Int,
        previousSections: [HomeSessionLadderSection<SessionListSession>],
        previousLastAppliedAtEpochMs: Int64?,
        previousSeenIds: Set<String>,
        nowEpochMs: Int64
    ) -> Snapshot {
        let desired = sections(visible: visible, mode: mode, recentWindowHours: recentWindowHours, nowEpochMs: nowEpochMs)
        let result = HomeSessionOrderStabilizer.stabilize(
            previousSections: previousSections,
            previousLastAppliedAtEpochMs: previousLastAppliedAtEpochMs,
            desired: desired,
            itemId: \.id,
            isAttention: \.status.isAttention,
            isReady: \.status.isReady,
            needsInput: { $0.status == .needsInput },
            nowEpochMs: nowEpochMs
        )
        let displayedIds = result.sections.flatMap { $0.items.map(\.id) }
        var seenIds = previousSeenIds
        let newcomerId = displayedIds.first { !seenIds.contains($0) }
        seenIds.formUnion(displayedIds)
        return Snapshot(
            sections: result.sections,
            lastAppliedAtEpochMs: result.lastAppliedAtEpochMs,
            nextApplyAtEpochMs: result.nextApplyAtEpochMs,
            newcomerId: newcomerId,
            seenIds: seenIds
        )
    }

    /// The sections `mode` wants before the stabilizer holds the order.
    static func sections(
        visible: [SessionListSession],
        mode: SessionListMode,
        recentWindowHours: Int,
        nowEpochMs: Int64
    ) -> [HomeSessionLadderSection<SessionListSession>] {
        switch mode {
        case .timeLadder, .allSessions:
            return HomeSessionLadder.group(
                sessions: visible,
                updatedAtEpochMs: \.updatedAtEpochMs,
                isAttention: \.status.isAttention,
                recentWindowHours: recentWindowHours,
                nowEpochMs: nowEpochMs,
                includesRecent: mode == .timeLadder
            )
        case let .recents(removals, clock):
            // The hold timing reads `nowEpochMs`; membership reads the Screen Model's clock.
            let members = RecentsMembership.members(
                visible,
                candidate: \.recentsCandidate,
                removals: removals,
                windowHours: recentWindowHours,
                nowEpochMs: clock
            )
            guard !members.isEmpty else { return [] }
            return [
                HomeSessionLadderSection(
                    id: "recent",
                    kind: .recent,
                    title: String(localized: "recents.title", defaultValue: "Recent"),
                    items: members
                ),
            ]
        }
    }
}

private struct SessionListFlushTaskID: Hashable {
    let deadlineEpochMs: Int64
    let visible: [SessionListSession]
    let mode: SessionListMode
    let recentWindowHours: Int
}

/// How the Recents list animates a change in the rows it shows (#1239). Matches Android's
/// `animateItem()` on Recent rows: only the Recents Home style, and only when rows leave, come
/// back or move. Other styles and All sessions change without animation, as before.
enum SessionListRecentsMotion {
    static let rowChange: Animation = .easeInOut(duration: 0.25)

    static func animation(
        mode: SessionListMode,
        from old: [HomeSessionLadderSection<SessionListSession>],
        to new: [HomeSessionLadderSection<SessionListSession>]
    ) -> Animation? {
        guard mode.isRecents, !old.isEmpty else { return nil }
        let rowIDs = { (sections: [HomeSessionLadderSection<SessionListSession>]) in
            sections.flatMap { $0.items.map(\.id) }
        }
        return rowIDs(old) == rowIDs(new) ? nil : rowChange
    }
}

private struct SessionListStabilizedScrollView<SectionContent: View, TrailingContent: View>: View {
    let visible: [SessionListSession]
    let mode: SessionListMode
    let recentWindowHours: Int
    let revealNewestToken: Int
    let revealSessionToken: Int
    let revealSessionID: String?
    let bottomObscuredHeight: CGFloat
    @Binding var followingTop: Bool
    let onRefresh: (() async -> Void)?
    let onDisplayedSessionsChange: (([SessionListSession]) -> Void)?
    /// A held reorder came due; the next ingest follows the Recents clock it moves.
    let onReorderTick: (() -> Void)?
    let showsLoadingFooter: Bool
    let sectionContent: (HomeSessionLadderSection<SessionListSession>) -> SectionContent
    /// After the sections; told whether there are none, as shown now.
    let trailingContent: (Bool) -> TrailingContent

    @State private var previousSections: [HomeSessionLadderSection<SessionListSession>]
    @State private var lastAppliedAtEpochMs: Int64?
    @State private var displayedSections: [HomeSessionLadderSection<SessionListSession>]
    @State private var nextApplyAtEpochMs: Int64?
    @State private var newcomerId: String?
    @State private var seenIds: Set<String>

    init(
        visible: [SessionListSession],
        mode: SessionListMode,
        recentWindowHours: Int,
        revealNewestToken: Int,
        revealSessionToken: Int,
        revealSessionID: String?,
        bottomObscuredHeight: CGFloat,
        followingTop: Binding<Bool>,
        onRefresh: (() async -> Void)?,
        onDisplayedSessionsChange: (([SessionListSession]) -> Void)?,
        onReorderTick: (() -> Void)?,
        showsLoadingFooter: Bool,
        @ViewBuilder sectionContent: @escaping (HomeSessionLadderSection<SessionListSession>) -> SectionContent,
        @ViewBuilder trailingContent: @escaping (Bool) -> TrailingContent
    ) {
        self.visible = visible
        self.mode = mode
        self.recentWindowHours = recentWindowHours
        self.revealNewestToken = revealNewestToken
        self.revealSessionToken = revealSessionToken
        self.revealSessionID = revealSessionID
        self.bottomObscuredHeight = bottomObscuredHeight
        _followingTop = followingTop
        self.onRefresh = onRefresh
        self.onDisplayedSessionsChange = onDisplayedSessionsChange
        self.onReorderTick = onReorderTick
        self.showsLoadingFooter = showsLoadingFooter
        self.sectionContent = sectionContent
        self.trailingContent = trailingContent
        let seeded = SessionListStabilizedOrder.apply(
            visible: visible,
            mode: mode,
            recentWindowHours: recentWindowHours,
            previousSections: [],
            previousLastAppliedAtEpochMs: nil,
            previousSeenIds: [],
            nowEpochMs: Int64(Date().timeIntervalSince1970 * 1000)
        )
        _displayedSections = State(initialValue: seeded.sections)
        _previousSections = State(initialValue: seeded.sections)
        _lastAppliedAtEpochMs = State(initialValue: seeded.lastAppliedAtEpochMs)
        _nextApplyAtEpochMs = State(initialValue: seeded.nextApplyAtEpochMs)
        _newcomerId = State(initialValue: seeded.newcomerId)
        _seenIds = State(initialValue: seeded.seenIds)
    }

    var body: some View {
        SessionListScrollView(
            ladderSections: displayedSections,
            newestSessionId: newcomerId,
            revealNewestToken: revealNewestToken,
            revealSessionToken: revealSessionToken,
            revealSessionID: revealSessionID,
            bottomObscuredHeight: bottomObscuredHeight,
            bottomSpacer: mode.showsDock ? sessionListFallbackBottomSpacer : 24,
            followingTop: $followingTop,
            onRefresh: onRefresh,
            showsLoadingFooter: showsLoadingFooter,
            sectionContent: sectionContent,
            trailingContent: trailingContent
        )
        .onAppear { ingest() }
        .onChange(of: visible) { _, _ in ingest() }
        .onChange(of: recentWindowHours) { _, _ in ingest() }
        .onChange(of: mode) { _, _ in ingest() }
        .task(id: SessionListFlushTaskID(
            deadlineEpochMs: nextApplyAtEpochMs ?? 0,
            visible: visible,
            mode: mode,
            recentWindowHours: recentWindowHours
        )) {
            guard let nextApplyAtEpochMs else { return }
            let wait = nextApplyAtEpochMs - Int64(Date().timeIntervalSince1970 * 1000)
            if wait > 0 {
                try? await Task.sleep(nanoseconds: UInt64(wait) * 1_000_000)
            }
            guard !Task.isCancelled else { return }
            ingest()
            if mode.clockEpochMs != nil { onReorderTick?() }
        }
    }

    private func ingest() {
        let snapshot = SessionListStabilizedOrder.apply(
            visible: visible,
            mode: mode,
            recentWindowHours: recentWindowHours,
            previousSections: previousSections,
            previousLastAppliedAtEpochMs: lastAppliedAtEpochMs,
            previousSeenIds: seenIds,
            nowEpochMs: Int64(Date().timeIntervalSince1970 * 1000)
        )
        // Recent rows that leave, come back or move animate there, as on Android: the rows
        // below close up after Remove from Recents and open again on Undo.
        if let motion = SessionListRecentsMotion.animation(mode: mode, from: displayedSections, to: snapshot.sections) {
            withAnimation(motion) { displayedSections = snapshot.sections }
        } else {
            displayedSections = snapshot.sections
        }
        previousSections = snapshot.sections
        lastAppliedAtEpochMs = snapshot.lastAppliedAtEpochMs
        nextApplyAtEpochMs = snapshot.nextApplyAtEpochMs
        newcomerId = snapshot.newcomerId
        seenIds = snapshot.seenIds
        onDisplayedSessionsChange?(snapshot.sections.flatMap(\.items))
    }
}

private struct SessionListScrollView<SectionContent: View, TrailingContent: View>: View {
    let ladderSections: [HomeSessionLadderSection<SessionListSession>]
    let newestSessionId: String?
    let revealNewestToken: Int
    let revealSessionToken: Int
    let revealSessionID: String?
    let bottomObscuredHeight: CGFloat
    /// Empty space after the last row, so it can scroll clear of the dock.
    let bottomSpacer: CGFloat
    @Binding var followingTop: Bool
    let onRefresh: (() async -> Void)?
    let showsLoadingFooter: Bool
    let sectionContent: (HomeSessionLadderSection<SessionListSession>) -> SectionContent
    /// After the sections, in the same stack; told whether there are none.
    let trailingContent: (Bool) -> TrailingContent

    @State private var viewportHeight: CGFloat = 0
    @State private var selectedRowFrame: CGRect?

    init(
        ladderSections: [HomeSessionLadderSection<SessionListSession>],
        newestSessionId: String?,
        revealNewestToken: Int,
        revealSessionToken: Int,
        revealSessionID: String?,
        bottomObscuredHeight: CGFloat,
        bottomSpacer: CGFloat,
        followingTop: Binding<Bool>,
        onRefresh: (() async -> Void)?,
        showsLoadingFooter: Bool,
        sectionContent: @escaping (HomeSessionLadderSection<SessionListSession>) -> SectionContent,
        trailingContent: @escaping (Bool) -> TrailingContent
    ) {
        self.ladderSections = ladderSections
        self.newestSessionId = newestSessionId
        self.revealNewestToken = revealNewestToken
        self.revealSessionToken = revealSessionToken
        self.revealSessionID = revealSessionID
        self.bottomObscuredHeight = bottomObscuredHeight
        self.bottomSpacer = bottomSpacer
        _followingTop = followingTop
        self.onRefresh = onRefresh
        self.showsLoadingFooter = showsLoadingFooter
        self.sectionContent = sectionContent
        self.trailingContent = trailingContent
    }

    var body: some View {
        ScrollViewReader { proxy in
            ScrollView {
                LazyVStack(spacing: 0, pinnedViews: []) {
                    Color.clear
                        .frame(height: 0)
                        .id(sessionListTopAnchorID)
                    ForEach(ladderSections, id: \.id) { section in
                        sectionContent(section)
                    }
                    trailingContent(ladderSections.isEmpty)
                    if showsLoadingFooter {
                        OpenCodeSessionListSkeleton(rowCount: 1)
                            .accessibilityIdentifier("sessionListLoadingMore")
                            .transition(.opacity)
                    }
                }
                .openCodeFocusGroup(.vertical)
                .coordinateSpace(name: sessionListContentSpace)
                Color.clear.frame(height: bottomSpacer)
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .coordinateSpace(name: sessionListViewportSpace)
            .onPreferenceChange(SessionListSelectedRowFrameKey.self) { frame in
                selectedRowFrame = frame
            }
            .onGeometryChange(for: CGFloat.self, of: { $0.size.height }) { height in
                viewportHeight = height
            }
            .background(OpenCodeColors.backgroundBase)
            .overlay {
                SessionListScrollOffsetReader { offsetFromTop, isUserScrolling in
                    let next = SessionListScrollPin.followingTop(
                        currentlyFollowing: followingTop,
                        isUserScrolling: isUserScrolling,
                        isAtTop: SessionListScrollPin.isAtTop(offsetFromTop: offsetFromTop)
                    )
                    if next != followingTop {
                        followingTop = next
                    }
                }
                .frame(width: 0, height: 0)
                .allowsHitTesting(false)
            }
            .modifier(SessionListRefreshableModifier(onRefresh: onRefresh))
            .onChange(of: newestSessionId) { _, _ in
                pinToTopIfNeeded(
                    proxy: proxy,
                    newestIdentityChanged: true,
                    forceRevealNewest: false
                )
            }
            .onChange(of: revealNewestToken) { _, token in
                guard token > 0 else { return }
                followingTop = true
                pinToTopIfNeeded(
                    proxy: proxy,
                    newestIdentityChanged: false,
                    forceRevealNewest: true
                )
            }
            .onChange(of: revealSessionToken) { _, token in
                guard token > 0, let revealSessionID else { return }
                // Away from the top, stop following it so a newcomer does not scroll
                // the selected row back out of view.
                if ladderSections.first?.items.first?.id != revealSessionID {
                    followingTop = false
                }
                // Let the newly selected row report its frame first.
                Task { @MainActor in
                    await Task.yield()
                    guard let anchor = SessionListReveal.anchor(
                        rowFrame: selectedRowFrame,
                        viewportHeight: viewportHeight,
                        bottomObscuredHeight: bottomObscuredHeight
                    ) else { return }
                    withAnimation(.easeOut(duration: 0.2)) {
                        proxy.scrollTo(revealSessionID, anchor: anchor)
                    }
                }
            }
        }
    }

    private func pinToTopIfNeeded(
        proxy: ScrollViewProxy,
        newestIdentityChanged: Bool,
        forceRevealNewest: Bool
    ) {
        guard SessionListScrollPin.shouldScrollToTrueTop(
            followingTop: followingTop,
            newestIdentityChanged: newestIdentityChanged,
            forceRevealNewest: forceRevealNewest
        ) else { return }
        proxy.scrollTo(sessionListTopAnchorID, anchor: .top)
    }
}

func compactHomePath(_ path: String, hideUserDirectoryPrefix: Bool) -> String {
    let home = NSHomeDirectory()
    if path == home { return "~" }
    if path.hasPrefix(home + "/") {
        return "~" + path.dropFirst(home.count)
    }
    guard hideUserDirectoryPrefix else { return path }
    if let remoteHome = remoteUnixHomePrefix(path) {
        if path == remoteHome { return "~" }
        if path.hasPrefix(remoteHome + "/") {
            return "~" + path.dropFirst(remoteHome.count)
        }
    }
    return path
}

/// `/Users/<name>` or `/home/<name>` prefix when the path is a remote server worktree.
private func remoteUnixHomePrefix(_ path: String) -> String? {
    let parts = path.split(separator: "/", maxSplits: 3, omittingEmptySubsequences: false)
    guard parts.count >= 3, parts[0].isEmpty else { return nil }
    let root = parts[1]
    guard root == "Users" || root == "home" else { return nil }
    let user = parts[2]
    guard !user.isEmpty else { return nil }
    return "/\(root)/\(user)"
}

/// Row lines of a session on Home.
struct SessionListLocationLines: Equatable {
    let subtitle: [OpenCodeListItemSubtitleSegment]
    let detail: [OpenCodeListItemSubtitleSegment]?
}

extension SessionListSession {
    /// Git project rows: the project name (folder icon) on the subtitle line, and the worktree
    /// (branch icon, then folder) on the detail line under it, in every scope. Each line cuts on
    /// its own, so a long project name never hides the branch. Nil keeps the path subtitle.
    var locationLines: SessionListLocationLines? {
        guard let location else { return nil }
        guard let projectName, !projectName.isEmpty else {
            return SessionListLocationLines(subtitle: location.listItemSegments(tone: .secondary), detail: nil)
        }
        let worktree = location.listItemSegments(tone: .tertiary)
        return SessionListLocationLines(
            subtitle: [OpenCodeListItemSubtitleSegment(text: projectName, tone: .secondary, icon: .folder)],
            detail: worktree.isEmpty ? nil : worktree
        )
    }
}

/// Home's session row in either row style. Other session lists (Archived sessions, search) reuse
/// it; `showsStatus` false drops the status, `trailing` adds a control after the row's text, and
/// `titleHighlight` marks the part of the title a search matched (#929).
struct SessionListRow<Trailing: View>: View {
    let session: SessionListSession
    let rowStyle: HomeSessionRowStyle
    var showStatusDot: Bool = false
    var showsStatus: Bool = true
    var selected: Bool = false
    var titleHighlight: Range<String.Index>?
    /// Small muted mark before the time, such as Removed from Recents. The title gives way to it.
    var captionMark: OpenCodeListItemCaptionMark?
    let action: () -> Void
    var onLongPress: (() -> Void)?
    @ViewBuilder var trailing: () -> Trailing
    @State private var homeDisplayPreferences = HomeDisplayPreferences.shared

    init(
        session: SessionListSession,
        rowStyle: HomeSessionRowStyle,
        showStatusDot: Bool = false,
        showsStatus: Bool = true,
        selected: Bool = false,
        titleHighlight: Range<String.Index>? = nil,
        captionMark: OpenCodeListItemCaptionMark? = nil,
        action: @escaping () -> Void,
        onLongPress: (() -> Void)? = nil,
        @ViewBuilder trailing: @escaping () -> Trailing = { EmptyView() }
    ) {
        self.session = session
        self.rowStyle = rowStyle
        self.showStatusDot = showStatusDot
        self.showsStatus = showsStatus
        self.selected = selected
        self.titleHighlight = titleHighlight
        self.captionMark = captionMark
        self.action = action
        self.onLongPress = onLongPress
        self.trailing = trailing
    }

    var body: some View {
        switch rowStyle {
        case .compact: compactRow
        case .classic: classicRow
        }
    }

    private var compactRow: some View {
        let row = session.compactRow
        let status = showsStatus ? row.status : nil
        return OpenCodeListItem(
            variant: .compact,
            title: .verbatim(session.title),
            titleHighlight: titleHighlight,
            emphasized: row.emphasized,
            path: row.path,
            status: status,
            caption: .localized(ifPresent: session.caption.isEmpty ? nil : session.caption),
            captionMark: captionMark,
            selected: selected,
            startDecorator: .compactLetter(
                session.letter,
                session.letterAccent,
                statusDot: status?.tone,
                pulsing: showsStatus && row.pulsing
            ),
            action: action,
            onLongPress: onLongPress,
            trailing: trailing
        )
    }

    private var classicRow: some View {
        let lines = session.locationLines
        let status = session.status.listItemStatus(isStale: session.statusIsStale)
        return OpenCodeListItem(
            title: .verbatim(session.title),
            titleHighlight: titleHighlight,
            subtitle: .verbatim(ifPresent: lines == nil
                ? compactHomePath(
                    session.subtitle,
                    hideUserDirectoryPrefix: homeDisplayPreferences.hideUserDirectoryPrefix
                )
                : nil),
            subtitleSegments: lines?.subtitle,
            detailSegments: lines?.detail,
            status: showsStatus ? status : nil,
            caption: .localized(ifPresent: session.caption.isEmpty ? nil : session.caption),
            captionMark: captionMark,
            selected: selected,
            startDecorator: .letter(
                session.letter,
                session.letterAccent,
                statusDot: showStatusDot && showsStatus ? status.tone : nil
            ),
            action: action,
            onLongPress: onLongPress,
            trailing: trailing
        )
    }
}

/// What a compact Home row shows beyond the title and time (#803).
struct SessionListCompactRow: Equatable {
    let path: OpenCodeListItemPath
    /// Nil while Idle: no status and no dot.
    let status: OpenCodeListItemStatus?
    /// Bold title for an unread finish.
    let emphasized: Bool
    /// The dot fades slowly while Running.
    let pulsing: Bool
}

extension SessionListSession {
    /// `project / worktree`, the project always shown; the status unless Idle.
    var compactRow: SessionListCompactRow {
        let project = projectName.flatMap { $0.isEmpty ? nil : $0 } ?? ServerPathPolicy.name(subtitle)
        return SessionListCompactRow(
            path: OpenCodeListItemPath(
                primary: project,
                secondary: worktreeLabel,
                secondaryRemovedNote: worktreeRemoved ? HomeRowLocation.removedNote : nil
            ),
            status: status == .idle ? nil : status.listItemStatus(isStale: statusIsStale),
            emphasized: status.isReady,
            pulsing: status == .running && !statusIsStale
        )
    }
}

extension HomeRowLocation {
    static var removedNote: String {
        String(localized: "session_list.worktree_removed", defaultValue: "worktree removed")
    }

    /// Branch (with the branch icon) and folder, joined with " · ". A removed worktree's folder
    /// is struck through and followed by "worktree removed".
    func listItemSegments(tone: OpenCodeListItemSubtitleTone) -> [OpenCodeListItemSubtitleSegment] {
        var segments: [OpenCodeListItemSubtitleSegment] = []
        for (index, part) in parts.enumerated() {
            let prefix = index == 0 ? "" : Self.separator
            switch part {
            case let .text(text):
                segments.append(OpenCodeListItemSubtitleSegment(text: prefix + text, tone: tone))
            case let .branch(branch):
                if !prefix.isEmpty {
                    segments.append(OpenCodeListItemSubtitleSegment(text: prefix, tone: tone))
                }
                segments.append(OpenCodeListItemSubtitleSegment(text: branch, tone: tone, icon: .callSplit))
            case let .removed(folder):
                if !prefix.isEmpty {
                    segments.append(OpenCodeListItemSubtitleSegment(text: prefix, tone: tone))
                }
                segments.append(OpenCodeListItemSubtitleSegment(text: folder, tone: .removed))
                segments.append(OpenCodeListItemSubtitleSegment(text: Self.separator + Self.removedNote, tone: tone))
            }
        }
        return segments
    }
}

extension Array where Element == SessionListSession {
    func visibleForFilter(_ selectedFilterId: String) -> [SessionListSession] {
        if selectedFilterId == SessionListFilterTab.allId {
            return self
        }
        return filter { $0.worktree == selectedFilterId || $0.worktreeScopeID == selectedFilterId }
    }
}

private struct SessionListRefreshableModifier: ViewModifier {
    let onRefresh: (() async -> Void)?

    func body(content: Content) -> some View {
        if let onRefresh {
            content.refreshable { await onRefresh() }
        } else {
            content
        }
    }
}

#if DEBUG
#Preview {
    SessionList(
        sessions: [
            SessionListSession(
                id: "1",
                title: "Refactor Navigation",
                worktree: "/Users/example/opencode-mobile",
                badge: .fixed("O", .violet),
                subtitle: "/Users/example/opencode-mobile",
                status: .running,
                caption: "now",
                updatedAtEpochMs: Int64(Date().timeIntervalSince1970 * 1000)
            ),
            SessionListSession(
                id: "2",
                title: "Bug: Header Clipping",
                worktree: "/Users/example/playground",
                badge: .fixed("P", .cyan),
                subtitle: "/Users/example/playground",
                status: .idle,
                caption: "14m ago",
                updatedAtEpochMs: Int64(Date().timeIntervalSince1970 * 1000) - 14 * 60_000
            ),
        ],
        filterTabs: [
            .all(projectCount: 2),
            .project(worktree: "/Users/example/opencode-mobile", title: "opencode-mobile"),
            .project(worktree: "/Users/example/playground", title: "playground"),
        ],
        selectedFilterId: SessionListFilterTab.allId,
        onSessionSelected: { _ in },
        onAddProject: {},
        onNewSession: {}
    )
    .openCodeTheme()
}
#endif
