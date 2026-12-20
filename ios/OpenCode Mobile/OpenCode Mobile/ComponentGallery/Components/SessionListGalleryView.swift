import SwiftUI

struct SessionListGalleryView: View {
    @State private var selectedFilterId = SessionListFilterTab.allId
    @State private var oneProject = false
    @State private var rowStyle: HomeSessionRowStyle = .compact
    @State private var showProjectPicker = false
    @State private var load: SessionListDockGalleryLoad = .none
    /// Home style and screen the list draws (#1217).
    @State private var listMode: SessionListGalleryMode = .timeLadder
    /// Sessions swiped out of Recents in this gallery.
    @State private var removals: [String: RecentsRemoval] = [:]
    /// Unread finished samples a short swipe marked read here.
    @State private var readIDs: Set<String> = []
    /// Every sample is days old and idle, so Recent is empty (#1217).
    @State private var quiet = false
    /// Every sample idle and every recent one removed, so Recent says All clear.
    @State private var cleared = false
    @State private var showRecentWindowPicker = false
    /// The gallery's Recents clock; a swipe moves it, as a publish does on Home.
    @State private var clockEpochMs = Int64(Date().timeIntervalSince1970 * 1000)

    private var mode: SessionListMode {
        switch listMode {
        case .timeLadder: .timeLadder
        case .recents: .recents(removals: shownRemovals, clockEpochMs: clockEpochMs)
        case .allSessions: .allSessions(removals: shownRemovals, clockEpochMs: clockEpochMs)
        }
    }

    private var samples: [SessionListSession] {
        if quiet { return sessionListGalleryQuietSamples }
        if cleared { return sessionListGalleryIdleSamples }
        guard !readIDs.isEmpty else { return sessionListGallerySamples }
        // A sample marked read shows idle.
        return sessionListGallerySamples.map { sample in
            guard readIDs.contains(sample.id), sample.canMarkAsRead else { return sample }
            return sessionListGalleryIdleSamples.first { $0.id == sample.id } ?? sample
        }
    }

    /// The swiped removals, plus every recent sample while Cleared is on.
    private var shownRemovals: [String: RecentsRemoval] {
        guard cleared else { return removals }
        let cutoff = RecentWindow.cutoffEpochMs(
            windowHours: RecentWindow.defaultHours,
            nowEpochMs: clockEpochMs
        )
        var shown = removals
        for sample in samples where (sample.updatedAtEpochMs ?? Int64.min) >= cutoff {
            shown[sample.id] = RecentsRemoval(sessionId: sample.id, updatedAtMs: sample.updatedAtEpochMs, removedAtMs: clockEpochMs)
        }
        return shown
    }

    /// The loading project stands in for one just added: it has no sessions yet.
    private static let loadingWorktree = "/Users/example/opencode"

    private var filterTabs: [SessionListFilterTab] {
        let tabs = oneProject ? sessionListGalleryOneProjectFilterTabs : sessionListGalleryFilterTabs
        guard let scopeLoad = load.scopeLoad else { return tabs }
        return tabs + [.project(worktree: Self.loadingWorktree, title: "opencode", load: scopeLoad)]
    }

    var body: some View {
        ZStack(alignment: .topLeading) {
            SessionList(
                sessions: samples,
                filterTabs: filterTabs,
                selectedFilterId: selectedFilterId,
                onOpenProjectPicker: { showProjectPicker = true },
                onFilterSelected: { selectedFilterId = $0 },
                onSessionSelected: { _ in },
                onAddProject: {},
                onNewSession: {},
                onRetryScopeLoad: { _ in load = .loading },
                rowStyle: rowStyle,
                mode: mode,
                // Swipe a Recent row left to hide it; on an unread finished row a short swipe marks it
                // read first. Running and Needs input rows show the blocked swipe: they give a
                // little, name why, and spring back.
                onRemoveFromRecents: { session in
                    clockEpochMs = Int64(Date().timeIntervalSince1970 * 1000)
                    removals[session.id] = RecentsRemoval(
                        sessionId: session.id,
                        updatedAtMs: session.updatedAtEpochMs,
                        removedAtMs: clockEpochMs
                    )
                },
                onMarkAsRead: { session in readIDs.insert(session.id) },
                onRecentsReorderTick: { clockEpochMs = Int64(Date().timeIntervalSince1970 * 1000) },
                onShowAllSessions: { listMode = .allSessions },
                onChangeRecentWindow: { showRecentWindowPicker = true }
            )
            .openCodeRecentWindowPicker(isPresented: $showRecentWindowPicker)
            VStack(alignment: .leading, spacing: 8) {
                HStack(spacing: 8) {
                    OpenCodeChoiceBadge(
                        label: "1 project",
                        selected: oneProject,
                        action: {
                            oneProject.toggle()
                            selectedFilterId = oneProject
                                ? sessionListGalleryOneProjectFilterTabs[0].id
                                : SessionListFilterTab.allId
                        }
                    )
                    ForEach(HomeSessionRowStyle.allCases, id: \.self) { style in
                        OpenCodeChoiceBadge(
                            label: .verbatim(style.title),
                            selected: rowStyle == style,
                            action: { rowStyle = style }
                        )
                    }
                }
                HStack(spacing: 8) {
                    ForEach(SessionListGalleryMode.allCases, id: \.self) { option in
                        OpenCodeChoiceBadge(
                            label: .verbatim(option.label),
                            selected: listMode == option,
                            action: { listMode = option }
                        )
                    }
                    OpenCodeChoiceBadge(label: .verbatim("Quiet"), selected: quiet, action: {
                        quiet.toggle()
                        cleared = false
                    })
                    OpenCodeChoiceBadge(label: .verbatim("Cleared"), selected: cleared, action: {
                        cleared.toggle()
                        quiet = false
                        clockEpochMs = Int64(Date().timeIntervalSince1970 * 1000)
                    })
                    if !removals.isEmpty {
                        OpenCodeChoiceBadge(label: .verbatim("Reset"), selected: false, action: { removals = [:] })
                    }
                }
                HStack(spacing: 8) {
                    ForEach(SessionListDockGalleryLoad.allCases, id: \.self) { option in
                        OpenCodeChoiceBadge(
                            label: .verbatim(option.label),
                            selected: load == option,
                            action: {
                                load = option
                                selectedFilterId = option == .none
                                    ? (oneProject ? sessionListGalleryOneProjectFilterTabs[0].id : SessionListFilterTab.allId)
                                    : Self.loadingWorktree
                            }
                        )
                    }
                }
            }
            .padding(.horizontal, 16)
            .padding(.top, 8)
        }
        .openCodeBottomSheet(
            isPresented: $showProjectPicker,
            title: "Filter by project",
            // Matches the app's Filter by project sheet; .dismiss is tracked in #680.
            height: .half,
            keyboard: .keep
        ) {
            SessionListProjectPickerRows(
                tabs: filterTabs,
                onSelect: { id in
                    selectedFilterId = id
                    showProjectPicker = false
                },
                onRemoveProject: nil
            )
        }
    }
}

private enum SessionListGalleryMode: CaseIterable {
    case timeLadder
    case recents
    case allSessions

    var label: String {
        switch self {
        case .timeLadder: "Ladder"
        case .recents: "Recents"
        case .allSessions: "All sessions"
        }
    }
}

private let sessionListGallerySamples: [SessionListSession] = {
    let now = Int64(Date().timeIntervalSince1970 * 1000)
    return [
        SessionListSession(
            id: "session-needs-input",
            title: "Approve Migration Script",
            worktree: "/Users/example/api-client",
            badge: .fixed("A", .amber),
            subtitle: "/Users/example/api-client",
            status: .needsInput,
            caption: "2m ago",
            updatedAtEpochMs: now - 2 * 60_000,
            projectName: "api-client"
        ),
        SessionListSession(
            id: "session-1",
            title: "Refactor Navigation",
            worktree: "/Users/example/opencode-mobile",
            badge: .fixed("O", .violet),
            subtitle: "/Users/example/opencode-mobile",
            status: .running,
            caption: "now",
            updatedAtEpochMs: now,
            projectName: "opencode-mobile",
            worktreeLabel: "803-compact-home-session-rows-with-a-classic-option"
        ),
        SessionListSession(
            id: "session-stale",
            title: "Resume Cached Chat",
            worktree: "/Users/example/opencode-mobile",
            badge: .fixed("O", .violet),
            subtitle: "/Users/example/opencode-mobile",
            status: .running,
            statusIsStale: true,
            caption: "14m ago",
            updatedAtEpochMs: now - 14 * 60_000,
            projectName: "opencode-mobile"
        ),
        SessionListSession(
            id: "session-2",
            title: "Bug: Header Clipping",
            worktree: "/Users/example/playground",
            badge: .fixed("P", .cyan),
            subtitle: "/Users/example/playground",
            status: .idle,
            caption: "14m ago",
            updatedAtEpochMs: now - 14 * 60_000
        ),
        SessionListSession(
            id: "session-3",
            title: "Add Dark Mode Assets",
            worktree: "/Users/example/opencode-mobile",
            badge: .fixed("O", .violet),
            subtitle: "/Users/example/opencode-mobile",
            status: .ready,
            caption: "3h ago",
            updatedAtEpochMs: now - 3 * 3_600_000,
            projectName: "opencode-mobile",
            worktreeLabel: "opencode-mobile-779"
        ),
        SessionListSession(
            id: "session-4",
            title: "Review Session List",
            worktree: "/Users/example/api-client",
            badge: .fixed("A", .amber),
            subtitle: "/Users/example/api-client",
            status: .retrying(attempt: 2),
            caption: "2d ago",
            updatedAtEpochMs: now - 2 * 86_400_000,
            projectName: "api-client-for-the-enterprise-billing-platform",
            worktreeLabel: "ope-1042-retry"
        ),
    ]
}()

private let sessionListGalleryFilterTabs: [SessionListFilterTab] = [
    .all(projectCount: 3),
    .project(worktree: "/Users/example/opencode-mobile", title: "opencode-mobile"),
    .project(worktree: "/Users/example/playground", title: "playground"),
    .project(worktree: "/Users/example/api-client", title: "api-client"),
]

private let sessionListGalleryOneProjectFilterTabs: [SessionListFilterTab] = [
    .project(worktree: "/Users/example/opencode-mobile", title: "opencode-mobile"),
]

#Preview {
    SessionListGalleryView()
        .openCodeTheme()
}

/// The samples idle at their own times: every recent one can be removed from Recents.
private let sessionListGalleryIdleSamples: [SessionListSession] = sessionListGallerySamples.map { sample in
    SessionListSession(
        id: sample.id,
        title: sample.title,
        worktree: sample.worktree,
        badge: sample.badge,
        subtitle: sample.subtitle,
        status: .idle,
        caption: sample.caption,
        updatedAtEpochMs: sample.updatedAtEpochMs,
        projectName: sample.projectName
    )
}

/// The samples days old and idle: nothing is recent.
private let sessionListGalleryQuietSamples: [SessionListSession] = {
    let now = Int64(Date().timeIntervalSince1970 * 1000)
    return sessionListGallerySamples.enumerated().map { index, sample in
        SessionListSession(
            id: sample.id,
            title: sample.title,
            worktree: sample.worktree,
            badge: sample.badge,
            subtitle: sample.subtitle,
            status: .idle,
            caption: "\(index + 3)d ago",
            updatedAtEpochMs: now - Int64(index + 3) * 86_400_000,
            projectName: sample.projectName
        )
    }
}()
