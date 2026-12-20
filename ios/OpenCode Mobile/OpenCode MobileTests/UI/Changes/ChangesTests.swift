import Foundation
import Testing
@testable import OpenCode_Mobile

struct OpenCodeTextInputTests {
    @Test func accessibilityLabelPrefersExplicitValueThenHint() {
        #expect(OpenCodeTextInput.resolveAccessibilityLabel(hint: "Filter", accessibilityLabel: "Filter changed files") == "Filter changed files")
        #expect(OpenCodeTextInput.resolveAccessibilityLabel(hint: "Server URL", accessibilityLabel: nil) == "Server URL")
        #expect(OpenCodeTextInput.resolveAccessibilityLabel(hint: "Visible hint", accessibilityLabel: "Explicit") == "Explicit")
    }

    @Test func blankHintAndAccessibilityLabelFailContract() {
        #expect(OpenCodeTextInput.resolveAccessibilityLabel(hint: nil, accessibilityLabel: nil) == nil)
        #expect(OpenCodeTextInput.resolveAccessibilityLabel(hint: "  ", accessibilityLabel: "\n") == nil)
        #expect(OpenCodeTextInput.resolveAccessibilityLabel(hint: "", accessibilityLabel: nil) == nil)
    }
}

@MainActor struct FileDiffAdapterTests {
    @Test func decodesServerShapeAndSynthesizesDomainPatchAndStatus() throws {
        let data = Data(#"{"file":"Sources/App.swift","before":"old","after":"new","additions":1,"deletions":1}"#.utf8)
        let diff = SessionDomainAdapter().fileDiff(from: try JSONDecoder().decode(FileDiffDTO.self, from: data))

        #expect(diff.path == "Sources/App.swift")
        #expect(diff.status == .modified)
        #expect(diff.patch == "@@ -1,1 +1,1 @@\n-old\n+new")
        #expect(diff.additions == 1)
        #expect(diff.deletions == 1)
    }

    @Test func synthesizesAddedAndDeletedFilesWithoutPhantomBlankLines() throws {
        let added = try JSONDecoder().decode(FileDiffDTO.self, from: Data(#"{"file":"new.txt","before":"","after":"hello","additions":1}"#.utf8))
        let deleted = try JSONDecoder().decode(FileDiffDTO.self, from: Data(#"{"file":"old.txt","before":"goodbye","after":"","deletions":1}"#.utf8))
        #expect(SessionDomainAdapter().fileDiff(from: added).patch == "@@ -0,0 +1,1 @@\n+hello")
        #expect(SessionDomainAdapter().fileDiff(from: deleted).patch == "@@ -1,1 +0,0 @@\n-goodbye")
    }
}

struct UnifiedDiffParserTests {
    @Test func parsesHunksAndAdvancesLineNumbers() {
        let document = UnifiedDiffParser.parse("@@ -2,3 +2,3 @@\n same\n-old\n+new\n next\n@@ -20 +20 @@\n-before\n+after")
        #expect(document.hunks.count == 2)
        #expect(document.rows[1].oldLine == 2 && document.rows[1].newLine == 2)
        #expect(document.rows[2].oldLine == 3 && document.rows[2].newLine == nil)
        #expect(document.rows[3].oldLine == nil && document.rows[3].newLine == 3)
    }

    @Test func collapsedProjectionKeepsThreeContextLinesAroundChanges() {
        let before = (1...8).map { " before \($0)" }.joined(separator: "\n")
        let after = (1...8).map { " after \($0)" }.joined(separator: "\n")
        let document = UnifiedDiffParser.parse("@@ -1,17 +1,17 @@\n\(before)\n-old\n+new\n\(after)")
        #expect(document.visibleRows(contextMode: .expanded).count == 19)
        #expect(document.visibleRows(contextMode: .collapsed).count == 9)
    }

    @Test func emptyBinaryAndMalformedPatchesHaveNoHunks() {
        #expect(UnifiedDiffParser.parse("").hunks.isEmpty)
        #expect(UnifiedDiffParser.parse("Binary files differ").hunks.isEmpty)
        #expect(UnifiedDiffParser.parse("@@ -1,2 +1,2 @@\n-old\n+new").hunks.isEmpty)
    }
}

@MainActor
struct ChangesViewModelTests {
    @Test func exposesTwoSourcesWithDesktopCopy() {
        #expect(ChangeSource.workingTree.displayName.resolved == "Git changes")
        #expect(ChangeSource.lastTurn.displayName.resolved == "Last turn changes")
        #expect(ChangeSource.allCases == [.workingTree, .lastTurn])
    }

    @Test func accessibilityLabelsReadCountsAndPosition() {
        let added = Self.file("src/A.swift", additions: 1, deletions: 0, status: .added)
        let content = ChangesContentState(files: [added, Self.file("src/B.swift", additions: 2, deletions: 3)])

        #expect(content.aggregateAccessibilityLabel == "2 changed files, 3 additions, 3 deletions")
        #expect(content.fileAccessibilityLabel(added) == "src/A.swift, Added, file 1 of 2, 1 addition, 0 deletions")
    }

    @Test func loadsSortedSnapshotAndFilteredTotals() async {
        let repository = ChangesSessionRepository(results: [.success([
            Self.file("B.swift", additions: 3, deletions: 2),
            Self.file("A.swift", additions: 2, deletions: 1),
        ])])
        let viewModel = ChangesViewModel(sessionID: "s", worktree: "/repo", messageID: "m", repository: repository)
        await viewModel.load()

        #expect(viewModel.content?.files.map(\.path) == ["A.swift", "B.swift"])
        #expect(viewModel.content?.summary == "2 changed files")
        #expect(viewModel.content?.additions == 5)
        #expect(repository.requests == [.init(sessionID: "s", messageID: "m", directory: "/repo")])

        viewModel.updateFilter("B")
        #expect(viewModel.content?.filteredFiles.map(\.path) == ["B.swift"])
        #expect(viewModel.content?.summary == "1 changed file")
        #expect(viewModel.content?.additions == 3)
        #expect(viewModel.content?.deletions == 2)
        viewModel.updateFilter("missing")
        #expect(viewModel.content?.summary == "0 changed files")
        #expect(viewModel.content?.additions == 0 && viewModel.content?.deletions == 0)
    }

    @Test func lastTurnRefetchesWhenItsSessionGoesIdle() async throws {
        let repository = ChangesSessionRepository(results: [
            .success([Self.file("A.swift", additions: 1, deletions: 0)]),
            .success([Self.file("A.swift", additions: 1, deletions: 0), Self.file("B.swift", additions: 1, deletions: 0)]),
        ])
        let events = FakeForegroundEventStream()
        let viewModel = ChangesViewModel(
            sessionID: "s",
            worktree: "/repo",
            messageID: "m",
            repository: repository,
            capabilities: .forProtocol(.v2, v2Features: V2ServerFeatures(sessionTurnDiff: true)),
            foregroundEventStream: events
        )
        await viewModel.load()
        events.emit(OpencodeEvent(type: "session.idle", sessionID: "other"))
        events.emit(OpencodeEvent(type: "session.status", sessionID: "s"))
        events.emit(OpencodeEvent(type: "session.idle", sessionID: "s"))

        let observer = Task { await viewModel.observeSessionIdle() }
        defer { observer.cancel() }
        let deadline = ContinuousClock.now + TestWait.backstop
        while viewModel.content?.files.count != 2, ContinuousClock.now < deadline {
            try await Task.sleep(for: .milliseconds(10))
        }

        #expect(viewModel.content?.files.map(\.path) == ["A.swift", "B.swift"])
        #expect(repository.requests == [
            .init(sessionID: "s", messageID: "m", directory: "/repo"),
            .init(sessionID: "s", messageID: "m", directory: "/repo"),
        ])
    }

    @Test func v2WithTurnDiffShowsLastTurn() async {
        let repository = ChangesSessionRepository(results: [.success([Self.file("A.swift", additions: 1, deletions: 0)])])
        let viewModel = ChangesViewModel(
            sessionID: "s",
            worktree: "/repo",
            messageID: "m",
            repository: repository,
            capabilities: .forProtocol(.v2, v2Features: V2ServerFeatures(sessionTurnDiff: true))
        )
        await viewModel.load()

        #expect(viewModel.state.selectedSource == .lastTurn)
        #expect(viewModel.state.availableSources == [.lastTurn])
        #expect(repository.requests == [.init(sessionID: "s", messageID: "m", directory: "/repo")])
    }

    @Test func refreshPreservesFilterUntilReplacementSnapshotArrives() async {
        let repository = ChangesSessionRepository(results: [
            .success([Self.file("keep.swift"), Self.file("other.swift")]),
            .success([Self.file("keep-new.swift")]),
        ])
        let viewModel = ChangesViewModel(sessionID: "s", worktree: "/w", messageID: "m", repository: repository)
        await viewModel.load()
        viewModel.updateFilter("keep")
        await viewModel.refresh()
        #expect(viewModel.content?.filter == "keep")
        #expect(viewModel.content?.filteredFiles.map(\.path) == ["keep-new.swift"])
        #expect(!viewModel.state.isRefreshing)
    }

    @Test func refreshFailureKeepsSnapshotAndExposesRetry() async {
        let repository = ChangesSessionRepository(results: [
            .success([Self.file("keep.swift")]),
            .failure(SessionError.transport("offline")),
        ])
        let viewModel = ChangesViewModel(sessionID: "s", worktree: "/w", messageID: "m", repository: repository)
        await viewModel.load()
        viewModel.updateFilter("keep")
        let refresh = Task { await viewModel.refresh() }
        viewModel.updateFilter("latest")
        await refresh.value

        #expect(viewModel.content?.files.map(\.path) == ["keep.swift"])
        #expect(viewModel.content?.filter == "latest")
        #expect(viewModel.state.refreshError == "offline")
        #expect(!viewModel.state.isRefreshing)
    }

    @Test func gitEntryUsesFixedSourceOrderAndWorktreeDiff() async {
        let repository = ChangesSessionRepository(
            results: [],
            vcsInfoResults: [.success(VcsInfo(currentBranch: "feature", defaultBranch: "main"))],
            vcsDiffResults: [.success([Self.file("git.swift")])]
        )
        let viewModel = ChangesViewModel(
            sessionID: "s",
            worktree: "/w",
            messageID: "m",
            initialSource: .workingTree,
            repository: repository
        )
        await viewModel.load()
        #expect(viewModel.state.availableSources == [.workingTree, .lastTurn])
        #expect(viewModel.state.selectedSource == .workingTree)
        #expect(repository.vcsRequests == [.init(mode: .workingTree, directory: "/w", context: 12)])
    }

    private static let turnDiffV2 = ServerCapabilities.forProtocol(.v2, v2Features: V2ServerFeatures(sessionTurnDiff: true))
    private static let cold = VcsInfo(currentBranch: nil, defaultBranch: nil, isSettled: false)

    private static func status(_ path: String) -> VcsFileStatus {
        VcsFileStatus(path: path, status: .modified, additions: 1, deletions: 1)
    }

    @Test func coldVcsAnswerKeepsGitChanges() async {
        let repository = ChangesSessionRepository(
            results: [],
            vcsInfoResults: [.success(Self.cold), .success(VcsInfo(currentBranch: "main", defaultBranch: "main"))],
            vcsDiffResults: [.success([Self.file("git.swift")])]
        )
        let viewModel = ChangesViewModel(
            sessionID: "s", worktree: "/w", messageID: "m", initialSource: .workingTree,
            repository: repository, capabilities: Self.turnDiffV2, vcsSettleDelay: .zero
        )
        await viewModel.load()
        #expect(repository.vcsInfoRequests == 2)
        #expect(viewModel.state.availableSources == [.workingTree, .lastTurn])
        #expect(viewModel.state.selectedSource == .workingTree)
        #expect(repository.vcsRequests == [.init(mode: .workingTree, directory: "/w", context: 12)])
    }

    @Test func folderThatNeverSettlesFallsBackToLastTurn() async {
        let repository = ChangesSessionRepository(
            results: [.success([Self.file("last.swift")])],
            vcsInfoResults: Array(repeating: .success(Self.cold), count: 5)
        )
        let viewModel = ChangesViewModel(
            sessionID: "s", worktree: "/w", messageID: "m", initialSource: .workingTree,
            repository: repository, capabilities: Self.turnDiffV2, vcsSettleDelay: .zero
        )
        await viewModel.load()
        #expect(repository.vcsInfoRequests == 5)
        #expect(viewModel.state.availableSources == [.lastTurn])
        #expect(viewModel.state.selectedSource == .lastTurn)
    }

    @Test func emptyLastTurnPointsToGitChanges() async {
        let repository = ChangesSessionRepository(
            results: [.success([])],
            vcsInfoResults: [.success(VcsInfo(currentBranch: "main", defaultBranch: "main"))],
            vcsStatusResults: [.success((0..<3).map { Self.status("f\($0).swift") })]
        )
        let viewModel = ChangesViewModel(
            sessionID: "s", worktree: "/w", messageID: "m", repository: repository, capabilities: Self.turnDiffV2
        )
        await viewModel.load()
        #expect(viewModel.state.phase == .noChanges)
        #expect(viewModel.state.otherSourceHint == ChangesOtherSourceHint(source: .workingTree, fileCount: 3))
        #expect(viewModel.state.otherSourceHint?.message.resolved == "Git changes has 3 changed files.")
        #expect(viewModel.state.otherSourceHint?.actionTitle.resolved == "Show Git changes")
    }

    @Test func emptyGitChangesPointsToLastTurn() async {
        let repository = ChangesSessionRepository(
            results: [.success([Self.file("format.swift")])],
            vcsInfoResults: [.success(VcsInfo(currentBranch: "main", defaultBranch: "main"))],
            vcsDiffResults: [.success([])]
        )
        let viewModel = ChangesViewModel(
            sessionID: "s", worktree: "/w", messageID: "m", initialSource: .workingTree,
            repository: repository, capabilities: Self.turnDiffV2
        )
        await viewModel.load()
        #expect(viewModel.state.otherSourceHint == ChangesOtherSourceHint(source: .lastTurn, fileCount: 1))
        #expect(viewModel.state.otherSourceHint?.message.resolved == "The last turn changed 1 file.")
        #expect(repository.requests == [.init(sessionID: "s", messageID: "m", directory: "/w")])
    }

    @Test func emptyGitChangesReadsTheLastTurnCountFromItsSummaryWithoutFetchingTheDiff() async {
        let store = LastTurnReviewChangesStore()
        store.publish(
            sessionID: "s",
            messageID: "m",
            summary: ReviewChangesSummary(fileCount: 60, additions: 620_000, deletions: 0, messageID: "m")
        )
        let repository = ChangesSessionRepository(
            results: [.success([Self.file("format.swift")])],
            vcsInfoResults: [.success(VcsInfo(currentBranch: "main", defaultBranch: "main"))],
            vcsDiffResults: [.success([])]
        )
        let viewModel = ChangesViewModel(
            sessionID: "s", worktree: "/w", messageID: "m", initialSource: .workingTree,
            repository: repository, capabilities: Self.turnDiffV2, lastTurnReviewChangesStore: store
        )
        await viewModel.load()
        #expect(viewModel.state.otherSourceHint == ChangesOtherSourceHint(source: .lastTurn, fileCount: 60))
        #expect(repository.requests.isEmpty)
    }

    @Test func fileViewerStateParsesItsPatchOnlyWhenReadAndOnce() {
        var parses = 0
        let memo = UnifiedDiffDocumentMemo { patch, truncated in
            parses += 1
            return UnifiedDiffParser.parse(patch, truncated: truncated)
        }
        let file = FileDiff(path: "A.swift", patch: "@@ -1 +1 @@\n-old\n+new\n@@ -5 +5 @@\n-a\n+b", additions: 2, deletions: 2, status: .modified)
        // A view rebuilds its initial state on every render; unread states never parse.
        for _ in 0..<10 { _ = FileViewerState(file: file, memo: memo) }
        #expect(parses == 0)
        var state = FileViewerState(file: file, memo: memo)
        #expect(state.hasPreview)
        state.selectNextHunk()
        #expect(state.canSelectPreviousHunk)
        _ = state.document
        #expect(parses == 1)
    }

    @Test func noHintWhenBothSourcesAreEmptyOrTheLookupFails() async {
        let bothEmpty = ChangesSessionRepository(
            results: [.success([])],
            vcsInfoResults: [.success(VcsInfo(currentBranch: "main", defaultBranch: "main"))],
            vcsStatusResults: [.success([])]
        )
        let empty = ChangesViewModel(
            sessionID: "s", worktree: "/w", messageID: "m", repository: bothEmpty, capabilities: Self.turnDiffV2
        )
        await empty.load()
        #expect(empty.state.phase == .noChanges)
        #expect(empty.state.otherSourceHint == nil)

        let failing = ChangesSessionRepository(
            results: [.success([])],
            vcsInfoResults: [.success(VcsInfo(currentBranch: "main", defaultBranch: "main"))]
        )
        let failed = ChangesViewModel(
            sessionID: "s", worktree: "/w", messageID: "m", repository: failing, capabilities: Self.turnDiffV2
        )
        await failed.load()
        #expect(failed.state.phase == .noChanges)
        #expect(failed.state.otherSourceHint == nil)
    }

    @Test func unsupportedGitFallsBackButTransientFailureIsRetryable() async {
        let unsupported = ChangesSessionRepository(
            results: [.success([Self.file("last.swift")])],
            vcsInfoResults: [.success(VcsInfo(currentBranch: nil, defaultBranch: nil))]
        )
        let fallback = ChangesViewModel(
            sessionID: "s", worktree: "/w", messageID: "m", initialSource: .workingTree, repository: unsupported
        )
        await fallback.load()
        #expect(fallback.state.selectedSource == .lastTurn)
        #expect(fallback.state.availableSources == [.lastTurn])

        let transient = ChangesSessionRepository(
            results: [],
            vcsInfoResults: [.failure(SessionError.transport("offline"))]
        )
        let retryable = ChangesViewModel(
            sessionID: "s", worktree: "/w", messageID: "m", initialSource: .workingTree, repository: transient
        )
        await retryable.load()
        guard case .error = retryable.state.phase else {
            Issue.record("Expected retryable error")
            return
        }
    }

    @Test func missingGitDiffEndpointFallsBackToLastTurn() async {
        let repository = ChangesSessionRepository(
            results: [.success([Self.file("last.swift")])],
            vcsInfoResults: [.success(VcsInfo(currentBranch: "feature", defaultBranch: "main"))],
            vcsDiffResults: [.failure(SessionError.http(statusCode: 404, message: "missing"))]
        )
        let viewModel = ChangesViewModel(
            sessionID: "s", worktree: "/w", messageID: "m", initialSource: .workingTree, repository: repository
        )
        await viewModel.load()
        #expect(viewModel.state.selectedSource == .lastTurn)
        #expect(viewModel.content?.files.first?.path == "last.swift")
    }

    @Test func v2HidesLastTurnAndKeepsWorkingTree() async {
        let repository = ChangesSessionRepository(
            results: [],
            vcsInfoResults: [.success(VcsInfo(currentBranch: "feature", defaultBranch: "main"))],
            vcsDiffResults: [.success([Self.file("git.swift")])]
        )
        let viewModel = ChangesViewModel(
            sessionID: "s",
            worktree: "/w",
            messageID: "m",
            initialSource: .lastTurn,
            repository: repository,
            capabilities: .forProtocol(.v2)
        )
        await viewModel.load()
        #expect(viewModel.state.availableSources == [.workingTree])
        #expect(viewModel.state.selectedSource == .workingTree)
        #expect(repository.requests.isEmpty)
        #expect(repository.vcsRequests == [.init(mode: .workingTree, directory: "/w", context: 12)])
    }

    @Test func v2DoesNotExposeLastTurnBeforeProbe() async {
        let repository = ChangesSessionRepository(results: [])
        let viewModel = ChangesViewModel(
            sessionID: "s",
            worktree: "/w",
            messageID: "m",
            initialSource: .lastTurn,
            repository: repository,
            capabilities: .forProtocol(.v2)
        )
        #expect(viewModel.state.availableSources == [.workingTree])
        #expect(viewModel.state.selectedSource == .workingTree)
        await viewModel.selectSource(.lastTurn)
        #expect(viewModel.state.selectedSource == .workingTree)
        #expect(repository.requests.isEmpty)
    }

    @Test func loadUsesLiveCapabilitiesAfterProtocolDetection() async {
        var serverProtocol = ServerProtocol.v1
        let repository = ChangesSessionRepository(
            results: [],
            vcsInfoResults: [.success(VcsInfo(currentBranch: "feature", defaultBranch: "main"))],
            vcsDiffResults: [.success([Self.file("git.swift")])]
        )
        let viewModel = ChangesViewModel(
            sessionID: "s",
            worktree: "/w",
            messageID: "m",
            initialSource: .lastTurn,
            repository: repository,
            capabilitiesProvider: { .forProtocol(serverProtocol) }
        )
        serverProtocol = .v2
        await viewModel.load()
        #expect(viewModel.state.availableSources == [.workingTree])
        #expect(viewModel.state.selectedSource == .workingTree)
        #expect(repository.requests.isEmpty)
        #expect(repository.vcsRequests == [.init(mode: .workingTree, directory: "/w", context: 12)])
    }

    @Test func v2WithoutGitShowsEmptyChanges() async {
        let repository = ChangesSessionRepository(
            results: [],
            vcsInfoResults: [.success(VcsInfo(currentBranch: nil, defaultBranch: nil))]
        )
        let viewModel = ChangesViewModel(
            sessionID: "s",
            worktree: "/w",
            messageID: "m",
            initialSource: .lastTurn,
            repository: repository,
            capabilities: .forProtocol(.v2)
        )
        await viewModel.load()
        #expect(viewModel.state.availableSources.isEmpty)
        guard case .noChanges = viewModel.state.phase else {
            Issue.record("Expected empty changes on v2 without git")
            return
        }
        #expect(repository.requests.isEmpty)
    }

    @Test func viewerStartsCollapsedNavigatesHunksAndDisablesUnavailableActions() {
        let twoHunks = FileDiff(
            path: "A.swift",
            patch: "@@ -1 +1 @@\n-old\n+new\n@@ -5 +5 @@\n-before\n+after",
            additions: 2,
            deletions: 2,
            status: .modified
        )
        var viewer = FileViewerState(file: twoHunks)
        #expect(viewer.hasPreview)
        #expect(!viewer.canSelectPreviousHunk)
        #expect(viewer.canSelectNextHunk)
        #expect(!viewer.canExpandContext)
        viewer.selectNextHunk()
        #expect(viewer.canSelectPreviousHunk)
        #expect(!viewer.canSelectNextHunk)

        let before = (1...8).map { " before \($0)" }.joined(separator: "\n")
        let after = (1...8).map { " after \($0)" }.joined(separator: "\n")
        var expandable = FileViewerState(file: FileDiff(
            path: "B.swift",
            patch: "@@ -1,17 +1,17 @@\n\(before)\n-old\n+new\n\(after)",
            additions: 1,
            deletions: 1,
            status: .modified
        ))
        #expect(expandable.canExpandContext)
        expandable.toggleContextMode()
        #expect(expandable.contextMode == .expanded)
        #expect(FileViewerState(file: FileDiff(path: "image.png", patch: nil, additions: 0, deletions: 0, status: .modified)).hasPreview == false)
    }

    @Test func lastTurnLoadPublishesReviewChangesSummary() async {
        let store = LastTurnReviewChangesStore()
        let repository = ChangesSessionRepository(results: [.success([Self.file("A.swift", additions: 2, deletions: 1)])])
        let viewModel = ChangesViewModel(
            sessionID: "s",
            worktree: "/repo",
            messageID: "user-1",
            repository: repository,
            lastTurnReviewChangesStore: store
        )
        await viewModel.load()

        let snapshot = store.snapshot(sessionID: "s")
        #expect(snapshot?.messageID == "user-1")
        #expect(snapshot?.summary == ReviewChangesSummary(fileCount: 1, additions: 2, deletions: 1, messageID: "user-1"))
    }

    @Test func emptyOrFailedLastTurnKeepsSummaryHidden() async {
        let emptyStore = LastTurnReviewChangesStore()
        let empty = ChangesViewModel(
            sessionID: "s",
            worktree: "/repo",
            messageID: "user-1",
            repository: ChangesSessionRepository(results: [.success([])]),
            lastTurnReviewChangesStore: emptyStore
        )
        await empty.load()
        #expect(emptyStore.snapshot(sessionID: "s")?.messageID == "user-1")
        #expect(emptyStore.snapshot(sessionID: "s")?.summary == nil)

        let failedStore = LastTurnReviewChangesStore()
        let failed = ChangesViewModel(
            sessionID: "s",
            worktree: "/repo",
            messageID: "user-1",
            repository: ChangesSessionRepository(results: [.failure(SessionError.transport("offline"))]),
            lastTurnReviewChangesStore: failedStore
        )
        await failed.load()
        #expect(failedStore.snapshot(sessionID: "s")?.summary == nil)
    }

    @Test func workingTreeLoadDoesNotPublishLastTurnSummary() async {
        let store = LastTurnReviewChangesStore()
        let repository = ChangesSessionRepository(
            results: [],
            vcsInfoResults: [.success(VcsInfo(currentBranch: "feature", defaultBranch: "main"))],
            vcsDiffResults: [.success([Self.file("git.swift")])]
        )
        let viewModel = ChangesViewModel(
            sessionID: "s",
            worktree: "/repo",
            messageID: "user-1",
            initialSource: .workingTree,
            repository: repository,
            lastTurnReviewChangesStore: store
        )
        await viewModel.load()
        #expect(store.snapshot(sessionID: "s") == nil)
        #expect(viewModel.state.selectedSource == .workingTree)
    }

    @Test func workingTreeOverflowWorksWithoutLastTurnPill() {
        var state = SessionChatUiState.initial(sessionID: "s", sessionTitle: "Session")
        state.timeline = .ready
        state.messages = [row("user", .user), row("assistant", .assistant)]
        #expect(state.changesNavigationTarget(worktree: "/repo").initialSource == .workingTree)
        #expect(state.reviewChangesNavigationTarget(worktree: "/repo") == nil)
        #expect(!ReviewChangesPillVisibility.shouldShow(summary: state.reviewChangesSummary))
    }

    @Test func entryPointsChooseGitAndLastTurn() {
        var state = SessionChatUiState.initial(sessionID: "s", sessionTitle: "Session")
        state.timeline = .ready
        state.messages = [row("user", .user), row("assistant", .assistant)]
        state.reviewChangesMessageID = "user"
        state.reviewChangesSummary = ReviewChangesSummary(fileCount: 1, additions: 1, deletions: 0)
        #expect(state.changesNavigationTarget(worktree: "/repo").initialSource == .workingTree)
        #expect(state.reviewChangesNavigationTarget(worktree: "/repo")?.initialSource == .lastTurn)
    }

    @Test func v2HidesLastTurnNavigationTargets() {
        var state = SessionChatUiState.initial(sessionID: "s", sessionTitle: "Session")
        state.timeline = .ready
        state.messages = [row("user", .user), row("assistant", .assistant)]
        state.reviewChangesMessageID = "user"
        state.reviewChangesSummary = ReviewChangesSummary(fileCount: 1, additions: 1, deletions: 0)
        state.supportsSessionMessageDiff = false
        #expect(state.reviewChangesNavigationTarget(worktree: "/repo") == nil)
        #expect(
            state.fileChangeNavigationTarget(
                worktree: "/repo",
                assistantMessageID: "assistant",
                initialFilePath: "src/Main.kt"
            ) == nil
        )
    }

    @Test func fileChangeNavigationUsesOwningTurnAndOptionalPath() {
        var state = SessionChatUiState.initial(sessionID: "s", sessionTitle: "Session")
        state.timeline = .ready
        state.messages = [
            row("user-1", .user),
            row("assistant-1", .assistant),
            row("user-2", .user),
            row("assistant-2", .assistant),
        ]
        let single = state.fileChangeNavigationTarget(
            worktree: "/repo",
            assistantMessageID: "assistant-1",
            initialFilePath: "src/Main.kt"
        )
        #expect(single?.messageID == "user-1")
        #expect(single?.initialSource == .lastTurn)
        #expect(single?.initialFilePath == "src/Main.kt")

        let multi = state.fileChangeNavigationTarget(
            worktree: "/repo",
            assistantMessageID: "assistant-2",
            initialFilePath: nil
        )
        #expect(multi?.messageID == "user-2")
        #expect(multi?.initialFilePath == nil)
    }

    @Test func lastTurnSpansLocationChangeWhenAMoveSitsBetweenAssistantSteps() {
        var state = SessionChatUiState.initial(sessionID: "s", sessionTitle: "Session")
        state.timeline = .ready
        state.messages = [
            row("user", .user),
            row("before", .assistant),
            moved("moved", "/repo/wt"),
            row("after", .assistant),
            row("later-user", .user),
            row("later", .assistant),
        ]
        #expect(state.lastTurnSpansLocationChange(messageID: "user"))
        #expect(!state.lastTurnSpansLocationChange(messageID: "later-user"))
    }

    @Test func moveBeforeAnyAssistantDoesNotBlockTheTurn() {
        var state = SessionChatUiState.initial(sessionID: "s", sessionTitle: "Session")
        state.timeline = .ready
        state.messages = [
            row("user", .user),
            moved("moved", "/repo/wt"),
            row("after", .assistant),
        ]
        #expect(!state.lastTurnSpansLocationChange(messageID: "user"))
    }

    @Test func locationChangeRejectionUsesAPlainSentence() async {
        let repository = ChangesSessionRepository(
            results: [.failure(SessionError.http(
                statusCode: 400,
                message: #"{"_tag":"InvalidRequestError","message":"Turn range spans a location change","field":"to"}"#
            ))],
            vcsInfoResults: [.success(VcsInfo(currentBranch: "feature", defaultBranch: "main"))]
        )
        let viewModel = ChangesViewModel(
            sessionID: "s",
            worktree: "/w",
            messageID: "user",
            initialSource: .lastTurn,
            repository: repository
        )
        await viewModel.load()
        #expect(viewModel.state.phase == .error(TurnDiffUnavailable.message))
    }

    private static func file(
        _ path: String,
        additions: Int = 1,
        deletions: Int = 1,
        status: FileDiffStatus = .modified
    ) -> FileDiff {
        FileDiff(path: path, patch: "@@ -1 +1 @@\n-old\n+new", additions: additions, deletions: deletions, status: status)
    }

    private func row(_ id: String, _ role: MessageRole) -> SessionChatRow {
        SessionChatRow(
            id: id,
            role: role,
            text: "",
            metadataLabel: "",
            isPending: false,
            isStreaming: false,
            renderedMarkdown: nil,
            modelProviderID: nil,
            modelID: nil,
            contextInputTokens: nil
        )
    }

    private func moved(_ id: String, _ directory: String) -> SessionChatRow {
        SessionChatRow(
            id: id,
            role: .notice,
            text: "",
            metadataLabel: "",
            blocks: [
                .notice(
                    blockID: id,
                    notice: TimelineNotice(id: id, kind: .moved(directory: directory))
                ),
            ]
        )
    }
}

struct ChangedFileGroupsTests {
    @Test func stripsSharedPrefixIntoRelativeFolders() {
        let groups = groupChangedFiles([
            file("android/app/src/main/java/dev/opencode/mobile/ui/changes/ChangesScreen.kt"),
            file("android/app/src/main/java/dev/opencode/mobile/ui/changes/ChangesViewModel.kt"),
            file("android/app/src/main/java/dev/opencode/mobile/ui/sessionchat/SessionChatScreen.kt"),
        ])
        #expect(groups.map(\.directory) == ["changes", "sessionchat"])
        #expect(groups[0].files.map { changedFileName($0.path) } == ["ChangesScreen.kt", "ChangesViewModel.kt"])
        #expect(groups[1].files.map { changedFileName($0.path) } == ["SessionChatScreen.kt"])
    }

    @Test func keepsDotGroupForFilesInTheSharedDirectory() {
        let groups = groupChangedFiles([
            file("android/app/src/main/java/dev/opencode/mobile/OpenCodeApplication.kt"),
            file("android/app/src/main/java/dev/opencode/mobile/ui/changes/ChangesScreen.kt"),
        ])
        #expect(groups.map(\.directory) == [".", "ui/changes"])
        #expect(changedFileName(groups[0].files[0].path) == "OpenCodeApplication.kt")
        #expect(changedFileName(groups[1].files[0].path) == "ChangesScreen.kt")
    }

    @Test func usesFullFolderWhenEveryFileSharesOneParent() {
        let groups = groupChangedFiles([
            file("Sources/App.swift"),
            file("Sources/New.swift"),
            file("Sources/Removed.swift"),
        ])
        #expect(groups.map(\.directory) == ["Sources"])
        #expect(groups[0].files.map { changedFileName($0.path) } == ["App.swift", "New.swift", "Removed.swift"])
    }

    @Test func groupsMixedRootsWithoutASharedPrefix() {
        let groups = groupChangedFiles([
            file("android/Foo.kt"),
            file("docs/list-item.md"),
            file("ios/Bar.swift"),
        ])
        #expect(groups.map(\.directory) == ["android", "docs", "ios"])
    }

    @Test func groupsRootLevelFiles() {
        let groups = groupChangedFiles([file("README.md"), file("LICENSE")])
        #expect(groups.map(\.directory) == ["."])
        #expect(groups[0].files.map { changedFileName($0.path) } == ["README.md", "LICENSE"])
    }

    @Test func fileGroupsFollowTheFilter() {
        let content = ChangesContentState(
            files: [
                file("android/app/src/main/java/dev/opencode/mobile/ui/changes/ChangesScreen.kt"),
                file("android/app/src/main/java/dev/opencode/mobile/ui/sessionchat/SessionChatScreen.kt"),
            ],
            filter: "changes"
        )
        #expect(content.fileGroups.map(\.directory) == ["changes"])
        #expect(changedFileName(content.fileGroups[0].files[0].path) == "ChangesScreen.kt")
    }

    @Test func filterKeepsUnfilteredPrefix() {
        let content = ChangesContentState(
            files: [
                file("android/app/src/main/java/dev/opencode/mobile/OpenCodeApplication.kt"),
                file("android/app/src/main/java/dev/opencode/mobile/ui/changes/ChangesScreen.kt"),
            ],
            filter: "ChangesScreen"
        )
        #expect(content.fileGroups.map(\.directory) == ["ui/changes"])
    }

    @Test func emptyFilesYieldNoGroups() {
        #expect(groupChangedFiles([]).isEmpty)
    }

    private func file(_ path: String) -> FileDiff {
        FileDiff(path: path, patch: nil, additions: 1, deletions: 0, status: .modified)
    }
}

struct ReviewChangesPillVisibilityTests {
    @Test func showsWhenLatestTurnChangedFiles() {
        let summary = ReviewChangesSummary(fileCount: 2, additions: 4, deletions: 1)
        #expect(ReviewChangesPillVisibility.shouldShow(summary: summary))
    }

    @Test func hidesWhenSummaryMissingOrEmpty() {
        #expect(!ReviewChangesPillVisibility.shouldShow(summary: nil))
        #expect(!ReviewChangesPillVisibility.shouldShow(
            summary: ReviewChangesSummary(fileCount: 0, additions: 0, deletions: 0)
        ))
    }
}

private final class ChangesSessionRepository: SessionRepository, @unchecked Sendable {
    struct Request: Equatable { let sessionID: String; let messageID: String?; let directory: String? }
    struct VcsRequest: Equatable { let mode: VcsDiffMode; let directory: String?; let context: Int }
    var requests: [Request] = []
    var vcsRequests: [VcsRequest] = []
    private var results: [Result<[FileDiff], Error>]
    private var vcsInfoResults: [Result<VcsInfo, Error>]
    private var vcsDiffResults: [Result<[FileDiff], Error>]
    private var vcsStatusResults: [Result<[VcsFileStatus], Error>]
    var vcsInfoRequests = 0

    init(
        results: [Result<[FileDiff], Error>],
        vcsInfoResults: [Result<VcsInfo, Error>] = [],
        vcsDiffResults: [Result<[FileDiff], Error>] = [],
        vcsStatusResults: [Result<[VcsFileStatus], Error>] = []
    ) {
        self.results = results
        self.vcsInfoResults = vcsInfoResults
        self.vcsDiffResults = vcsDiffResults
        self.vcsStatusResults = vcsStatusResults
    }

    func getVcsStatus(directory: String?) async throws -> [VcsFileStatus] {
        guard !vcsStatusResults.isEmpty else { throw SessionError.http(statusCode: 404, message: "unsupported") }
        return try vcsStatusResults.removeFirst().get()
    }

    func getSessionDiff(id: String, messageID: String?, directory: String?) async throws -> [FileDiff] {
        requests.append(.init(sessionID: id, messageID: messageID, directory: directory))
        return try results.removeFirst().get()
    }
    func getVcsInfo(directory: String?) async throws -> VcsInfo {
        vcsInfoRequests += 1
        guard !vcsInfoResults.isEmpty else { throw SessionError.http(statusCode: 404, message: "unsupported") }
        return try vcsInfoResults.removeFirst().get()
    }
    func getVcsDiff(mode: VcsDiffMode, directory: String?, context: Int) async throws -> [FileDiff] {
        vcsRequests.append(.init(mode: mode, directory: directory, context: context))
        return try vcsDiffResults.removeFirst().get()
    }
    func listPendingPermissions(directory: String?) async throws -> [PermissionRequest] { [] }
    func listSessions(directory: String?) async throws -> [Session] { [] }
    func createSession(parentID: String?, title: String?, directory: String?) async throws -> Session { fatalError() }
    func getAllSessionStatuses(directory: String?) async throws -> [SessionStatus] { [] }
    func getSession(id: String, directory: String?) async throws -> Session { fatalError() }
    func updateSession(id: String, title: String?, directory: String?) async throws -> Session { fatalError() }
    func archiveSession(id: String, directory: String?) async throws -> Session { fatalError() }
    func deleteSession(id: String, directory: String?) async throws -> Bool { false }
    func listChildSessions(id: String) async throws -> [Session] { [] }
    func listSessionTodos(id: String, directory: String?) async throws -> [SessionTodo] { [] }
    func initializeSessionAgents(id: String, messageID: String, providerID: String, modelID: String) async throws -> Bool { false }
    func forkSession(id: String, atMessageID: String?) async throws -> Session { fatalError() }
    func abortSession(id: String, directory: String?) async throws -> Bool { false }
    func shareSession(id: String) async throws -> Session { fatalError() }
    func unshareSession(id: String) async throws -> Session { fatalError() }
    func summarizeSession(id: String, providerID: String, modelID: String) async throws -> Bool { false }
    func revertSession(id: String, messageID: String, partID: String?) async throws -> Bool { false }
    func unrevertSession(id: String) async throws -> Bool { false }
    func respondToPermission(sessionID: String, permissionID: String, decision: PermissionDecision, directory: String?, message: String?) async throws -> Bool { false }
}

struct UnifiedDiffVisibilityTests {
    /// The original projection: every context row checked against every changed row.
    private func quadraticCollapsedRows(_ rows: [UnifiedDiffRow], contextLines: Int) -> [UnifiedDiffRow] {
        let changed = rows.indices.filter { rows[$0].kind == .addition || rows[$0].kind == .deletion }
        return rows.enumerated().compactMap { index, row in
            guard row.kind == .context else { return row }
            return changed.contains { abs(index - $0) <= contextLines } ? row : nil
        }
    }

    /// One hunk of `lines` rows with a change every 50 rows.
    private func sparsePatch(_ lines: Int) -> String {
        var body = ""
        var old = 0
        var new = 0
        for index in 0..<lines {
            if index % 50 == 25 {
                body += "-gone \(index)\n"; old += 1
            } else if index % 50 == 26 {
                body += "+added \(index)\n"; new += 1
            } else {
                body += " line \(index)\n"; old += 1; new += 1
            }
        }
        return "@@ -1,\(old) +1,\(new) @@\n" + body
    }

    private var fixtures: [(String, String)] {
        let context = (1...7).map { " c\($0)" }.joined(separator: "\n")
        return [
            ("existing two hunks", "@@ -2,3 +2,3 @@\n same\n-old\n+new\n next\n@@ -20 +20 @@\n-before\n+after"),
            ("existing collapse", "@@ -1,17 +1,17 @@\n" + (1...8).map { " before \($0)" }.joined(separator: "\n")
                + "\n-old\n+new\n" + (1...8).map { " after \($0)" }.joined(separator: "\n")),
            ("change at start", "@@ -1,8 +1,8 @@\n-a\n+b\n" + context),
            ("change at end", "@@ -1,8 +1,8 @@\n" + context + "\n-a\n+b"),
            ("adjacent hunks", "@@ -1,3 +1,3 @@\n c1\n-a\n+b\n c2\n@@ -5,3 +5,3 @@\n c3\n-d\n+e\n c4"),
            ("no context", "@@ -1,2 +1,2 @@\n-a\n-b\n+c\n+d"),
            ("context only", "@@ -1,3 +1,3 @@\n a\n b\n c"),
            ("sparse", sparsePatch(400)),
        ]
    }

    @Test func collapsedRowsMatchTheQuadraticDefinitionOnEveryFixture() {
        for (name, patch) in fixtures {
            let document = UnifiedDiffParser.parse(patch)
            for contextLines in [0, 1, 3, 5] {
                #expect(
                    document.visibleRows(contextMode: .collapsed, contextLines: contextLines)
                        == quadraticCollapsedRows(document.rows, contextLines: contextLines),
                    "\(name), context \(contextLines)"
                )
            }
            #expect(document.visibleRows(contextMode: .expanded) == document.rows, "\(name)")
        }
    }

    @Test func collapsedRowsTakeLinearWorkInTheRowCount() {
        for lines in [10_000, 40_000] {
            let rows = UnifiedDiffParser.parse(sparsePatch(lines)).rows
            var steps = 0
            _ = UnifiedDiffVisibility.collapsedRows(rows, contextLines: 3) { steps += 1 }
            #expect(steps == 2 * rows.count)
        }
    }

    @Test func memoParsesAPatchOncePerPatchValue() {
        var parses = 0
        let memo = UnifiedDiffDocumentMemo { patch, truncated in
            parses += 1
            return UnifiedDiffParser.parse(patch, truncated: truncated)
        }
        let patch = sparsePatch(500)
        let first = memo.document(for: patch)
        for _ in 0..<10 { #expect(memo.document(for: patch) == first) }
        #expect(parses == 1)
        _ = memo.document(for: "@@ -1 +1 @@\n-a\n+b")
        #expect(parses == 2)
    }

    @Test func truncatedPatchKeepsItsCutLastHunk() {
        let cut = "@@ -1 +1 @@\n-a\n+b\n@@ -10,5 +10,5 @@\n same\n-old"
        #expect(UnifiedDiffParser.parse(cut).hunks.isEmpty)
        let document = UnifiedDiffParser.parse(cut, truncated: true)
        #expect(document.hunks.count == 2)
        #expect(document.hunks[1].rows.map(\.text) == ["same", "old"])
        #expect(UnifiedDiffParser.parse("@@ -1,2 +1 @@\n-a\n+b\n@@ -10 +10 @@\n-c\n+d", truncated: true).hunks.isEmpty)
    }

    @Test func widestRowsPickTheRowsWithMostColumns() {
        let rows = UnifiedDiffParser.parse(sparsePatch(200)).rows
        let wide = UnifiedDiffParser.parse("@@ -0,0 +1,2 @@\n+" + String(repeating: "x", count: 300) + "\n+" + String(repeating: "界", count: 200)).rows
        let widest = UnifiedDiffVisibility.widestRows(rows + wide, limit: 2)
        #expect(Set(widest.map(\.text)) == [String(repeating: "x", count: 300), String(repeating: "界", count: 200)])
        #expect(UnifiedDiffVisibility.displayColumns(String(repeating: "界", count: 200)) == 400)
    }

    @Test func lineNumberColumnsAreSizedForTheLargestLineNumber() {
        #expect(UnifiedDiffVisibility.lineNumberDigits(UnifiedDiffParser.parse("@@ -1,1 +1,1 @@\n-a\n+b").rows) == 1)
        // New line numbers reach 10000, five digits; one shared row height must never cut them.
        let long = UnifiedDiffParser.parse("@@ -9998,2 +9998,3 @@\n a\n-b\n+c\n+d").rows
        #expect(UnifiedDiffVisibility.lineNumberDigits(long) == 5)
        #expect(UnifiedDiffVisibility.lineNumberDigits([]) == 1)
    }

    @Test func rowWindowCoversTheShownRowsPlusOverscanInBlocks() {
        let window = UnifiedDiffRowWindow.rows(shownTop: 2_000, shownBottom: 3_000, rowHeight: 20, overscan: 1_000, rowCount: 10_000)
        #expect(window.lowerBound == 32)
        #expect(window.upperBound >= 200)
        #expect(window.upperBound % UnifiedDiffRowWindow.blockRows == 0)
        #expect(UnifiedDiffRowWindow.rows(shownTop: 0, shownBottom: 0, rowHeight: 20, overscan: 1_000, rowCount: 10) == 0..<10)
    }
}

struct UnifiedPatchTests {
    /// The original builder: split both files and join prefixed lines.
    private func splitAndJoin(_ before: String, _ after: String) -> String {
        let oldLines = before.isEmpty ? [] : before.split(separator: "\n", omittingEmptySubsequences: false).map(String.init)
        let newLines = after.isEmpty ? [] : after.split(separator: "\n", omittingEmptySubsequences: false).map(String.init)
        var rows = ["@@ -\(oldLines.isEmpty ? 0 : 1),\(oldLines.count) +\(newLines.isEmpty ? 0 : 1),\(newLines.count) @@"]
        rows.append(contentsOf: oldLines.map { "-" + $0 })
        rows.append(contentsOf: newLines.map { "+" + $0 })
        return rows.joined(separator: "\n")
    }

    @Test func buildsTheSamePatchAsSplittingAndJoiningBothFiles() {
        let cases = [("old", "new"), ("", "hello"), ("goodbye", ""), ("a\nb\n", "a\nc\n"), ("one\r\ntwo", "one\r\nthree\n\n"), ("\n", "x"), ("a\r\n\nb", "c")]
        for (before, after) in cases {
            let preview = UnifiedPatch.fromContents(before: before, after: after)
            #expect(preview?.text == splitAndJoin(before, after), "\(before) -> \(after)")
            #expect(preview?.isTruncated == false)
        }
        #expect(UnifiedPatch.fromContents(before: "same", after: "same") == nil)
        #expect(UnifiedPatch.fromContents(before: nil, after: "x") == nil)
    }

    @Test func readsEachInputByteABoundedNumberOfTimes() {
        let text = (1...20_000).map { "line \($0)" }.joined(separator: "\n")
        let reads = ReadCounter()
        let before = CountingBytes(bytes: Array(text.utf8), counter: reads)
        let after = CountingBytes(bytes: Array(text.replacingOccurrences(of: "line 7", with: "LINE 7").utf8), counter: reads)
        let preview = UnifiedPatch.build(before: before, after: after, limit: .max)
        // Count lines, then copy: two reads per byte.
        #expect(reads.count <= 2 * (before.count + after.count))
        #expect(preview.text == splitAndJoin(text, text.replacingOccurrences(of: "line 7", with: "LINE 7")))
    }

    @Test func stopsAtTheLimitOnALineEnd() {
        let before = (1...1_000).map { "old line \($0)" }.joined(separator: "\n")
        let after = (1...1_000).map { "new line \($0)" }.joined(separator: "\n")
        let preview = UnifiedPatch.fromContents(before: before, after: after, limit: 5_000)!
        #expect(preview.isTruncated)
        #expect(preview.text.utf8.count <= 5_000)
        #expect(splitAndJoin(before, after).hasPrefix(preview.text + "\n"))
    }

    @Test func cutsALongServerPatchAtItsLastLineEnd() {
        let patch = "@@ -1,3 +1,3 @@\n-aaaa\n+bbbb\n cccc"
        #expect(UnifiedPatch.preview(patch, limit: patch.utf8.count) == .init(text: patch, isTruncated: false))
        #expect(UnifiedPatch.preview(patch, limit: 24) == .init(text: "@@ -1,3 +1,3 @@\n-aaaa", isTruncated: true))
    }
}

private final class ReadCounter {
    var count = 0
}

private struct CountingBytes: BidirectionalCollection {
    let bytes: [UInt8]
    let counter: ReadCounter
    var startIndex: Int { bytes.startIndex }
    var endIndex: Int { bytes.endIndex }
    func index(after index: Int) -> Int { index + 1 }
    func index(before index: Int) -> Int { index - 1 }
    subscript(position: Int) -> UInt8 {
        counter.count += 1
        return bytes[position]
    }
}
