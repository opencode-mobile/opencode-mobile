#if DEBUG
import SwiftUI

extension ComponentCaptureRegistry {
    static var sessionScreenEntries: [ComponentCaptureEntry] {
        [
            sessionListEntry, sessionListSkeletonEntry, sessionListDockEntry, dictationCardEntry, speechModelsEntry,
            dropOverlayEntry, sessionBranchPillEntry, sessionStatusBarEntry, backgroundWorkPillEntry, sessionTodoItemEntry,
        ]
    }
}

private let captureSessionNowMs = Int64(Date().timeIntervalSince1970 * 1000)
private let mobileWorktree = "/Users/example/opencode-mobile"

// MARK: - Session list, skeleton, dock

private extension ComponentCaptureRegistry {
    static func sessionList(
        rowStyle: HomeSessionRowStyle = .compact,
        selected: String = SessionListFilterTab.allId,
        load: SessionListScopeLoad? = nil,
        samples: [SessionListSession] = sessionListGallerySamples,
        mode: SessionListMode = .timeLadder
    ) -> some View {
        let tabs = sessionListGalleryFilterTabs.map { tab in
            guard let load, tab.id == selected else { return tab }
            return SessionListFilterTab.project(worktree: tab.id, title: tab.title, load: load)
        }
        let sessions = selected == SessionListFilterTab.allId ? samples : samples.filter { $0.worktree == selected }
        return SessionList(
            sessions: load == nil ? sessions : [],
            filterTabs: tabs,
            selectedFilterId: selected,
            onSessionSelected: { _ in },
            onAddProject: {},
            onNewSession: {},
            onRetryScopeLoad: { _ in },
            rowStyle: rowStyle,
            mode: mode,
            onRemoveFromRecents: { _ in },
            onMarkAsRead: { _ in },
            onShowAllSessions: {},
            onChangeRecentWindow: {}
        )
    }

    static func recents(removals: [String: RecentsRemoval] = [:]) -> SessionListMode {
        .recents(removals: removals, clockEpochMs: captureSessionNowMs)
    }

    /// Every one of `sessions` still in the Recent window, as if the user hid each of them.
    static func recentRemovals(of sessions: [SessionListSession]) -> [String: RecentsRemoval] {
        let cutoff = RecentWindow.cutoffEpochMs(windowHours: RecentWindow.defaultHours, nowEpochMs: captureSessionNowMs)
        var removals: [String: RecentsRemoval] = [:]
        for session in sessions where (session.updatedAtEpochMs ?? Int64.min) >= cutoff {
            removals[session.id] = RecentsRemoval(
                sessionId: session.id,
                updatedAtMs: session.updatedAtEpochMs,
                removedAtMs: captureSessionNowMs
            )
        }
        return removals
    }

    static func projectPicker(isEditing: Bool = false) -> some View {
        let projectName = "opencode-mobile"
        func worktree(_ title: String, _ path: String) -> HomeProjectPickerRow {
            .worktree(SessionListFilterTab(id: path, title: title, subtitle: path, isWorktree: true, parentId: mobileWorktree))
        }
        let pill = HomeProjectPickerPill(
            title: HomeProjectCopy.worktreeCount(2),
            isExpanded: !isEditing,
            enabled: !isEditing,
            accessibilityLabel: isEditing
                ? HomeProjectCopy.showWorktrees(of: projectName)
                : HomeProjectCopy.hideWorktrees(of: projectName)
        )
        var rows: [HomeProjectPickerRow] = isEditing ? [.note] : []
        for tab in sessionListGalleryFilterTabs {
            if tab.isAll {
                rows.append(.all(tab))
            } else if tab.id == mobileWorktree {
                rows.append(.project(tab, pill: pill))
                if !isEditing {
                    rows.append(worktree("main", "~/opencode-mobile"))
                    rows.append(worktree("feature/compact-rows", "~/opencode-mobile-803"))
                }
            } else {
                rows.append(.project(tab, pill: nil))
            }
        }
        return SessionListProjectPickerRows(
            rows: rows,
            isEditing: isEditing,
            onSelect: { _ in },
            onEditProjectIcon: { _ in },
            onReorderProjects: { _ in }
        )
    }

    static var sessionListEntry: ComponentCaptureEntry {
        let swipeReason = "The swipe offset is private gesture state, so a still capture cannot hold the row open"
        return ComponentCaptureEntry(
            componentID: "session-list",
            states: [
                ComponentCaptureState("compact", height: 560) { sessionList() },
                ComponentCaptureState("classic", height: 560) { sessionList(rowStyle: .classic) },
                ComponentCaptureState("project-filter", height: 560) { sessionList(selected: mobileWorktree) },
                ComponentCaptureState("loading", height: 560) {
                    sessionList(selected: mobileWorktree, load: .loading(isSlow: false))
                },
                ComponentCaptureState("load-failed", height: 560) {
                    sessionList(selected: mobileWorktree, load: .failed(message: "Couldn\u{2019}t load sessions"))
                },
                ComponentCaptureState("empty", height: 560) { sessionList(selected: mobileWorktree, samples: []) },
                ComponentCaptureState("recents", height: 560) { sessionList(mode: recents()) },
                ComponentCaptureState("recents-one-project", height: 560) {
                    sessionList(selected: "/Users/example/playground", mode: recents())
                },
                ComponentCaptureState("recents-all-clear", height: 560) {
                    let idle = sessionListGalleryIdleSamples
                    sessionList(samples: idle, mode: recents(removals: recentRemovals(of: idle)))
                },
                ComponentCaptureState("recents-quiet", height: 560) {
                    sessionList(samples: sessionListGalleryQuietSamples, mode: recents())
                },
                ComponentCaptureState("all-sessions", height: 560) {
                    let hidden = sessionListGallerySamples.filter { $0.id == "session-2" }
                    sessionList(mode: .allSessions(
                        removals: recentRemovals(of: hidden),
                        clockEpochMs: captureSessionNowMs
                    ))
                },
                ComponentCaptureState("project-picker") { projectPicker() },
                ComponentCaptureState("project-picker-edit") { projectPicker(isEditing: true) },
            ],
            skipped: [
                ComponentCaptureSkip(id: "swipe-mark-as-read", reason: swipeReason),
                ComponentCaptureSkip(id: "swipe-hide", reason: swipeReason),
                ComponentCaptureSkip(id: "swipe-blocked", reason: swipeReason),
            ]
        )
    }

    static var sessionListSkeletonEntry: ComponentCaptureEntry {
        ComponentCaptureEntry(componentID: "session-list-skeleton", states: [
            ComponentCaptureState("list") { OpenCodeSessionListSkeleton(rowCount: 6, accent: .cyan) },
            ComponentCaptureState("row") { OpenCodeSessionRowSkeleton(accent: .violet) },
            ComponentCaptureState("3-rows") { OpenCodeSessionListSkeleton(rowCount: 3, accent: .cyan) },
            ComponentCaptureState("neutral") { OpenCodeSessionListSkeleton(rowCount: 6, accent: nil) },
            ComponentCaptureState("slow-caption") {
                OpenCodeSessionListSkeleton(rowCount: 3, accent: .cyan, caption: SessionListScopeLoad.slowListCaption)
            },
        ])
    }

    static func dock(
        tabs: [SessionListFilterTab] = sessionListDockGalleryFilterTabs,
        selected: String = SessionListFilterTab.allId,
        load: SessionListScopeLoad? = nil,
        createError: Bool = false
    ) -> some View {
        let tabs = tabs.map { tab in
            guard let load, tab.id == selected else { return tab }
            return SessionListFilterTab.project(worktree: tab.id, title: tab.title, load: load)
        }
        return OpenCodeSessionListDock(
            filterTabs: tabs,
            selectedFilterId: selected,
            createError: createError ? "Could not create session. Try again." : nil,
            onOpenProjectPicker: {},
            onFilterSelected: { _ in },
            onAddProject: {},
            onNewSession: {},
            onNewSessionLongPress: tabs.count > 1 ? {} : nil
        )
    }

    static var sessionListDockEntry: ComponentCaptureEntry {
        let api = "/Users/example/api-client"
        return ComponentCaptureEntry(componentID: "session-list-dock", states: [
            ComponentCaptureState("all-projects") { dock() },
            ComponentCaptureState("project") { dock(selected: mobileWorktree) },
            ComponentCaptureState("one-project") {
                dock(tabs: sessionListDockGalleryOneProjectFilterTabs, selected: mobileWorktree)
            },
            ComponentCaptureState("no-projects") { dock(tabs: [], selected: SessionListFilterTab.allId) },
            ComponentCaptureState("loading") { dock(selected: api, load: .loading(isSlow: false)) },
            ComponentCaptureState("slow") { dock(selected: api, load: .loading(isSlow: true)) },
            ComponentCaptureState("load-failed") { dock(selected: api, load: .failed(message: "Couldn\u{2019}t load sessions")) },
            ComponentCaptureState("create-error") { dock(createError: true) },
        ])
    }
}

// MARK: - Dictation, drop overlay, pills, status bar, todo

private extension ComponentCaptureRegistry {
    static func dictation(_ sample: DictationCardGalleryView.Sample) -> some View {
        dictation(sample.state(level: sample.defaultLevel, startedAt: Date().addingTimeInterval(-12)))
    }

    static func dictation(_ state: OpenCodeDictationCardState) -> some View {
        OpenCodeDictationCard(state: state, onAction: { _ in })
            // The card lives in the composer, so it follows Session Chat's text size.
            .openCodeTextScale(.sessionChat)
    }

    static var dictationCardEntry: ComponentCaptureEntry {
        let samples: [(String, DictationCardGalleryView.Sample)] = [
            ("recording-quiet", .recordingQuiet),
            ("recording-loud", .recordingLoud),
            ("recording-no-text-yet", .recordingNoText),
            ("draft-no-text-yet", .draftNoText),
            ("draft-recording", .draftRecording),
            ("draft-review", .draftReview),
            ("re-recording", .rerecording),
            ("transcribing", .transcribing),
            ("review-1", .reviewOne),
            ("review-4", .reviewFour),
            ("review-many", .reviewMany),
            ("selected", .selected),
            ("permission-denied", .permissionDenied),
            ("model-not-installed", .modelNotInstalled),
            ("downloading", .modelDownloading),
            ("download-starting", .modelDownloadStarting),
            ("download-failed", .modelDownloadFailed),
            ("recognizer-error", .recognizerError),
        ]
        return ComponentCaptureEntry(
            componentID: "dictation-card",
            states: samples.map { id, sample in
                ComponentCaptureState(
                    id,
                    note: id.contains("recording") ? "The field and the clock run live, so both differ between captures" : nil
                ) { dictation(sample) }
            },
            skipped: [
                ComponentCaptureSkip(id: "queued-android", reason: "Android only"),
            ]
        )
    }

    /// The dictation model's card for `scenario`; docked, it sits on the composer's surface as in the gallery.
    @ViewBuilder
    static func speechModelCard(_ scenario: GallerySpeechModelScenario, docked: Bool = false) -> some View {
        let card = SpeechModelsViewModel.card(scenario.makeStore(engine: GallerySpeechModelEngine()))
        if docked {
            SpeechModelCardView(card: card, docked: true) { _ in }
                .padding(12)
                .background(OpenCodeColors.surfaceRaisedBase, in: RoundedRectangle(cornerRadius: 24))
        } else {
            SpeechModelCardView(card: card) { _ in }
        }
    }

    static var speechModelPills: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack(spacing: 8) {
                OpenCodeFloatingPill(layout: .progress(label: "Speech model 26%", fraction: 0.26), state: .live)
                OpenCodeFloatingPill(layout: .progress(label: "Setting up…", fraction: nil), state: .live)
            }
            HStack(spacing: 8) {
                OpenCodeFloatingPill(layout: .label("Download interrupted"), state: .error)
                OpenCodeFloatingPill(layout: .iconLabel(icon: .check, label: "Parakeet V2 is ready"), state: .ready)
            }
        }
    }

    static var speechModelsEntry: ComponentCaptureEntry {
        ComponentCaptureEntry(
            componentID: "speech-models",
            states: [
                ComponentCaptureState("offer") { speechModelCard(.notDownloaded) },
                ComponentCaptureState("downloading") { speechModelCard(.downloading) },
                ComponentCaptureState("waiting-for-wi-fi") { speechModelCard(.waitingForWiFi) },
                ComponentCaptureState("setting-up-ios") { speechModelCard(.settingUp) },
                ComponentCaptureState("failed") { speechModelCard(.failed) },
                ComponentCaptureState("ready") { speechModelCard(.ready) },
                ComponentCaptureState("no-model") { speechModelCard(.noModelForLanguage) },
                ComponentCaptureState("setup-card") { speechModelCard(.notDownloaded, docked: true) },
                ComponentCaptureState("setup-downloading") { speechModelCard(.downloading, docked: true) },
                ComponentCaptureState("setup-failed") { speechModelCard(.failed, docked: true) },
                ComponentCaptureState("pills") { speechModelPills },
                ComponentCaptureState("try-it") {
                    dictation(OpenCodeDictationCardState(
                        phase: .review,
                        recordings: Array(DictationCardGalleryView.Sample.recordings.prefix(1)),
                        tryOutTag: "Trying Parakeet V2 · English"
                    ))
                },
            ],
            skipped: [
                ComponentCaptureSkip(id: "using-until-ready-android", reason: "Android only"),
            ]
        )
    }

    static var dropOverlayEntry: ComponentCaptureEntry {
        ComponentCaptureEntry(componentID: "drop-overlay", states: [
            ComponentCaptureState("accept-images", height: 320) { DropOverlayGalleryView.acceptImages() },
            ComponentCaptureState("accept-mixed", height: 320) { DropOverlayGalleryView.acceptMixed() },
            ComponentCaptureState("reject", height: 320) { DropOverlayGalleryView.reject() },
        ])
    }

    static func branchPill(_ sample: SessionBranchPillPreviewCase) -> some View {
        OpenCodeSessionBranchPill(summary: sample.summary, onViewAllChanges: {})
    }

    static var sessionBranchPillEntry: ComponentCaptureEntry {
        ComponentCaptureEntry(componentID: "session-branch-pill", states: [
            ComponentCaptureState("changes") { branchPill(.changes) },
            ComponentCaptureState("no-changes") { branchPill(.noChanges) },
            ComponentCaptureState("worktree") { branchPill(.worktree) },
            ComponentCaptureState("many-files") { branchPill(.manyFiles) },
            ComponentCaptureState("popover", note: "The pill above its popover card, drawn in place") {
                VStack(alignment: .leading, spacing: OpenCodeAnchoredCardLayout.gap) {
                    branchPill(.changes)
                    SessionBranchPillGalleryView.popover(summary: SessionBranchPillPreviewCase.changes.summary)
                }
            },
        ])
    }

    static var sessionStatusBarEntry: ComponentCaptureEntry {
        func bar(_ fraction: Double?) -> some View {
            OpenCodeSessionStatusBar(contextUsageFraction: fraction, onContextClick: {})
        }
        return ComponentCaptureEntry(componentID: "session-status-bar", states: [
            ComponentCaptureState("0") { bar(0) },
            ComponentCaptureState("50") { bar(0.5) },
            ComponentCaptureState("70-warning") { bar(0.7) },
            ComponentCaptureState("85-error") { bar(0.85) },
            ComponentCaptureState("unavailable") { bar(nil) },
        ])
    }

    static func subagent(_ id: String, _ agent: String, _ title: String, _ status: SessionChatSubagentStatus) -> SessionChatSubagent {
        BackgroundWorkPillGalleryView.row(id, agent, title, status, startedAgoMs: 42_000, now: captureSessionNowMs)
    }

    static func workPill(waiting: Int, running: Int, shells: Bool, compact: Bool = false) -> some View {
        let titles = ["Find the session store", "Map the settings screens", "Run the test suite", "Review the diff"]
        let waitingRows = (0 ..< waiting).map { subagent("wait-\($0)", "general", titles[$0], .waitingForInput) }
        let runningRows = (0 ..< running).map { subagent("run-\($0)", "explore", titles[$0], .running) }
        let shellRows = shells ? BackgroundWorkPillGalleryView.sampleShells(openedAtMs: captureSessionNowMs) : []
        return Group {
            if let pill = SessionChatBackgroundWork.pill(for: waitingRows + runningRows, shells: shellRows) {
                SessionChatBackgroundWorkPillView(pill: pill, compact: compact) {}
            }
        }
    }

    static var backgroundWorkPillEntry: ComponentCaptureEntry {
        ComponentCaptureEntry(componentID: "background-work-pill", alignment: .center, states: [
            ComponentCaptureState("subagents") { workPill(waiting: 0, running: 3, shells: false) },
            ComponentCaptureState("subagents-shells") { workPill(waiting: 0, running: 3, shells: true) },
            ComponentCaptureState("shells") { workPill(waiting: 0, running: 0, shells: true) },
            ComponentCaptureState("needs-input") { workPill(waiting: 1, running: 0, shells: false) },
            ComponentCaptureState("needs-input-running") { workPill(waiting: 1, running: 2, shells: true) },
            ComponentCaptureState("several-need-input") { workPill(waiting: 2, running: 3, shells: false) },
            ComponentCaptureState("compact") { workPill(waiting: 0, running: 3, shells: false, compact: true) },
            ComponentCaptureState("compact-needs-input") { workPill(waiting: 1, running: 0, shells: false, compact: true) },
        ])
    }

    static func todo(_ status: OpenCodeSessionTodoItemStatus, content: String? = nil) -> some View {
        OpenCodeSessionTodoItem(content: content ?? status.galleryContent, status: status)
            .background(OpenCodeColors.surfaceRaisedBase, in: RoundedRectangle(cornerRadius: 12))
    }

    static var sessionTodoItemEntry: ComponentCaptureEntry {
        ComponentCaptureEntry(componentID: "session-todo-item", states: [
            ComponentCaptureState("pending") { todo(.pending) },
            ComponentCaptureState("in-progress") { todo(.inProgress) },
            ComponentCaptureState("completed") { todo(.completed) },
            ComponentCaptureState("cancelled") { todo(.cancelled) },
            ComponentCaptureState("long") {
                todo(
                    .inProgress,
                    content: "Trace every caller of the session store and list the ones that still read the legacy cache before the migration runs"
                )
            },
        ])
    }
}
#endif
