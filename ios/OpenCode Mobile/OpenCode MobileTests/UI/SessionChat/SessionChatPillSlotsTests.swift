import Foundation
import Testing
@testable import OpenCode_Mobile

struct SessionChatPillSlotsTests {
    @Test func mergedPillStillSpeaksTheTurnStatus() {
        #expect(SessionChatActivitySlotView.withMergedTurn(turnLabel: "Working", label: "1 shell") == "Working. 1 shell")
        #expect(SessionChatActivitySlotView.withMergedTurn(turnLabel: nil, label: "1 shell") == "1 shell")
    }

    @Test func mergingTurnPillLeavesItsRoomToTheActivityLabel() {
        let widths = SessionChatPillRowWidths(available: 200, turn: 100, secondary: 170, spacing: 8)

        #expect(
            SessionChatPillSlots.pillRowFold(widths: widths, turnCanFold: true, turnMergesWhenCompact: true)
                == SessionChatPillRowFold(turnCompact: true)
        )
        #expect(
            SessionChatPillSlots.pillRowFold(widths: widths, turnCanFold: true)
                == SessionChatPillRowFold(turnCompact: true, secondaryCompact: true)
        )
    }

    @Test func foldedWorkingPillMergesOnlyIntoARunningActivityPill() {
        let working = SessionChatTurnStatusSlot(phase: .working(label: "Working"), compact: true, leaving: false)
        let done = SessionChatTurnStatusSlot(phase: .done, compact: true, leaving: false)
        let running = SessionChatActivityItem.sideQuestionsRunning(count: 1)

        #expect(SessionChatPillSlots.turnMergesIntoActivity(turnStatus: working, turnCompact: true, primary: running))
        #expect(!SessionChatPillSlots.turnMergesIntoActivity(turnStatus: working, turnCompact: false, primary: running))
        #expect(!SessionChatPillSlots.turnMergesIntoActivity(turnStatus: done, turnCompact: true, primary: running))
        #expect(!SessionChatPillSlots.turnMergesIntoActivity(turnStatus: working, turnCompact: true, primary: .queued(count: 1)))
        #expect(!SessionChatPillSlots.turnMergesIntoActivity(turnStatus: working, turnCompact: true, primary: nil))
    }

    // MARK: Activity priority and overflow

    @Test func priorityOrderPicksTheMostUrgentSecondaryAndStacksTheRest() {
        let slot = SessionChatPillSlots.activity(
            items: [
                .queued(count: 3),
                .sideQuestionsRunning(count: 1),
                .sideQuestionsReady(count: 1),
                .sideQuestionsFailed(count: 1),
                .requestFailed(rowID: "m1", blockID: "m1:failure"),
                .reviewPermission,
            ],
            keyboardVisible: false
        )

        #expect(slot.primary == .sideQuestionsFailed(count: 1))
        #expect(slot.overflow == [.sideQuestionsReady(count: 1), .sideQuestionsRunning(count: 1), .queued(count: 3)])
        #expect(slot.showsOverflowButton)
        #expect(!slot.primaryCompact)
    }

    @Test func priorityRanksMatchTheSpec() {
        let ranks: [SessionChatActivityPriority] = [.needsInput, .error, .answerReady, .running, .queued, .suggestion]
        #expect(ranks == ranks.sorted())
        #expect(SessionChatActivityItem.answerQuestion.priority == .needsInput)
        #expect(SessionChatActivityItem.sideQuestionsFailed(count: 1).priority == .error)
        #expect(SessionChatActivityItem.sideQuestionsRunning(count: 1).priority == .running)
    }

    // MARK: Screen activity items

    @Test func screenActivityItemsListCollapsedRequestsWorkSideQuestionsAndQueueInOrder() {
        var state = SessionChatUiState.initial(sessionID: "ses-1", sessionTitle: "Session")
        state.permissionDockHidden = true
        state.questionDockHidden = true
        state.backgroundWorkPill = runningSubagents
        state.sideQuestions.failedCount = 1
        state.sideQuestions.readyCount = 2
        state.sideQuestions.pendingCount = 3
        state.pendingPrompts = [PendingPrompt(id: "msg-1", text: "Next", delivery: .queue)]

        #expect(
            SessionChatPillSlots.screenActivityItems(uiState: state, composerKind: .prompt) == [
                .reviewPermission,
                .answerQuestion,
                .subagents(runningSubagents),
                .sideQuestionsFailed(count: 1),
                .sideQuestionsReady(count: 2),
                .sideQuestionsRunning(count: 3),
                .queued(count: 1),
            ]
        )
    }

    @Test func screenActivityItemsShowTheDictationPillBesideThePromptButNotOverADictationCard() {
        var state = SessionChatUiState.initial(sessionID: "ses-1", sessionTitle: "Session")
        let pill = SessionChatDictationPill.downloading(label: "Speech model 26%", fraction: 0.26)
        #expect(SessionChatPillSlots.screenActivityItems(uiState: state, composerKind: .prompt, dictation: pill) == [.dictation(pill)])
        #expect(SessionChatPillSlots.screenActivityItems(uiState: state, composerKind: .question, dictation: pill).isEmpty)
        state.dictation = ComposerDictationUiState(phase: .recording)
        #expect(SessionChatPillSlots.screenActivityItems(uiState: state, composerKind: .prompt, dictation: pill).isEmpty)
        #expect(SessionChatActivityItem.dictation(pill).priority == .running)
        #expect(SessionChatActivityItem.dictation(.failed).priority == .error)
        #expect(SessionChatActivityItem.dictation(.ready(label: "Dictation ready")).priority == .answerReady)
    }

    @Test func screenActivityItemsShowQueuedPromptsOnlyBesideThePromptComposer() {
        var state = SessionChatUiState.initial(sessionID: "ses-1", sessionTitle: "Session")
        state.pendingPrompts = [PendingPrompt(id: "msg-1", text: "Next", delivery: .steer)]

        #expect(SessionChatPillSlots.screenActivityItems(uiState: state, composerKind: .prompt) == [.queued(count: 1)])
        for kind in [SessionChatComposerKind.permission, .question, .childLockout] {
            #expect(SessionChatPillSlots.screenActivityItems(uiState: state, composerKind: kind).isEmpty)
        }
    }

    @Test func composerKindFromStateTreatsACollapsedRequestAsAbsent() {
        var state = SessionChatUiState.initial(sessionID: "ses-1", sessionTitle: "Session")
        state.permissionRequest = PermissionRequest(
            id: "per-1",
            sessionID: "ses-1",
            permission: "bash",
            patterns: ["git status"],
            metadata: [:],
            always: [],
            toolMessageID: nil,
            toolCallID: nil
        )
        #expect(SessionChatComposerKind.resolve(isChildSession: false, uiState: state) == .permission)

        state.permissionDockHidden = true
        #expect(SessionChatComposerKind.resolve(isChildSession: false, uiState: state) == .prompt)
        #expect(SessionChatComposerKind.resolve(isChildSession: true, uiState: state) == .childLockout)
    }

    // MARK: Background work (subagents)

    private let runningSubagents = SessionChatBackgroundWorkPill(
        label: "3 subagents", needsInput: false, accessibilityLabel: "3 subagents running"
    )
    private let waitingSubagent = SessionChatBackgroundWorkPill(
        label: "general needs input · 2 running",
        needsInput: true,
        accessibilityLabel: "general needs input, 2 subagents running"
    )

    @Test func runningSubagentsRankAsRunningWork() {
        let slot = SessionChatPillSlots.activity(
            items: [.queued(count: 1), .subagents(runningSubagents), .sideQuestionsReady(count: 1)],
            keyboardVisible: false
        )

        #expect(SessionChatActivityItem.subagents(runningSubagents).priority == .running)
        #expect(slot.primary == .sideQuestionsReady(count: 1))
        #expect(slot.overflow == [.subagents(runningSubagents), .queued(count: 1)])
    }

    @Test func subagentsPillUsesTheCounterWithThePulsingDotWhileWaiting() {
        #expect(SessionChatActivitySlotView.layout(.subagents(runningSubagents)) == .counter(label: "3 subagents", waiting: false))
        #expect(SessionChatActivitySlotView.state(.subagents(runningSubagents)) == .live)
        #expect(
            SessionChatActivitySlotView.layout(.subagents(waitingSubagent))
                == .counter(label: "general needs input · 2 running", waiting: true)
        )
        #expect(SessionChatActivitySlotView.state(.subagents(waitingSubagent)) == .needsAttention)
        #expect(
            OpenCodeFloatingPillStyle.leading(
                layout: SessionChatActivitySlotView.layout(.subagents(waitingSubagent)),
                state: SessionChatActivitySlotView.state(.subagents(waitingSubagent))
            ) == .pulsingDot
        )
        #expect(SessionChatActivitySlotView.isTappable(.subagents(runningSubagents)))
        #expect(!SessionChatActivitySlotView.isClosable(.subagents(runningSubagents)))
        #expect(
            SessionChatActivitySlotView.accessibilityLabel(.subagents(waitingSubagent))
                == "general needs input, 2 subagents running. Open request"
        )
    }

    @Test func equalPrioritiesKeepTheCallersOrder() {
        let slot = SessionChatPillSlots.activity(
            items: [.sideQuestionsRunning(count: 2), .subagents(runningSubagents)],
            keyboardVisible: false
        )

        #expect(slot.primary == .sideQuestionsRunning(count: 2))
        #expect(slot.overflow == [.subagents(runningSubagents)])
    }

    @Test func singleItemHasNoOverflowButton() {
        let slot = SessionChatPillSlots.activity(items: [.queued(count: 1)], keyboardVisible: false)

        #expect(slot.primary == .queued(count: 1))
        #expect(slot.overflow.isEmpty)
        #expect(!slot.showsOverflowButton)
    }

    @Test func noItemsIsEmpty() {
        #expect(SessionChatPillSlots.activity(items: [], keyboardVisible: true) == .empty)
    }

    // MARK: Keyboard

    @Test func keyboardCompactsThePillAndHidesOverflow() {
        let slot = SessionChatPillSlots.activity(
            items: [.queued(count: 2), .sideQuestionsReady(count: 1)],
            keyboardVisible: true
        )

        #expect(slot.primary == .sideQuestionsReady(count: 1))
        #expect(slot.primaryCompact)
        #expect(slot.overflow.isEmpty)
        #expect(!slot.showsOverflowButton)
    }

    @Test func keyboardHidesContextAndNavigation() {
        let branch = SessionChatBranchPillUiState(summary: OpenCodeSessionBranchSummary(
            branch: "main",
            files: [OpenCodeSessionBranchChangedFile(path: "a.kt", additions: 1, deletions: 2)]
        ))
        #expect(!SessionChatPillSlots.showsContext(keyboardVisible: true))
        #expect(SessionChatPillSlots.showsContext(keyboardVisible: false))
        // The items stay, so the top row keeps its measured inset while hidden.
        #expect(SessionChatPillSlots.context(todos: (1, 3), branch: branch).count == 2)
        #expect(SessionChatPillSlots.navigation(awayFromEnd: true, newCount: 2, keyboardVisible: true) == nil)
    }

    // MARK: Finished fade

    // MARK: Context

    @Test func contextShowsBranchInTheCornerThenTodosAtMostThree() {
        let branch = SessionChatBranchPillUiState(summary: OpenCodeSessionBranchSummary(
            branch: "main",
            files: [OpenCodeSessionBranchChangedFile(path: "a.kt", additions: 1, deletions: 2)]
        ))

        #expect(SessionChatPillSlots.context(todos: (2, 5), branch: branch) == [
            .branch(branch),
            .todos(completed: 2, total: 5),
        ])
        #expect(SessionChatPillSlots.context(todos: (0, 0), branch: branch) == [.branch(branch)])
        #expect(SessionChatPillSlots.context(todos: nil, branch: nil).isEmpty)
        // Goal (#1007) joins branch and todos, first in the row.
        #expect(SessionChatPillSlots.maxContextPills == 3)
    }

    // MARK: Navigation

    @Test func navigationIsEmptyAtTheEnd() {
        #expect(SessionChatPillSlots.navigation(awayFromEnd: false, newCount: 3, keyboardVisible: false) == nil)
        #expect(SessionChatPillSlots.navigation(awayFromEnd: true, newCount: 0, keyboardVisible: false) == .scrollToEnd(newCount: 0))
        #expect(SessionChatPillSlots.navigation(awayFromEnd: true, newCount: 3, keyboardVisible: false) == .scrollToEnd(newCount: 3))
    }

    @Test func navigationAlwaysCarriesALabel() {
        #expect(SessionChatNavigationPill.scrollToEnd(newCount: 0).label == "Scroll to end")
        #expect(SessionChatNavigationPill.scrollToEnd(newCount: 3).label == "3 new")
        #expect(SessionChatNavigationPill.scrollToEnd(newCount: 0).accessibilityLabel == "Scroll to end")
        #expect(SessionChatNavigationPill.scrollToEnd(newCount: 1).accessibilityLabel == "Scroll to end, 1 new message")
        #expect(SessionChatNavigationPill.scrollToEnd(newCount: 2).accessibilityLabel == "Scroll to end, 2 new messages")
    }

    // MARK: Away from the end

    @Test func awayFromTheEndFoldsTheSecondariesIntoOneRoundPill() {
        let items: [SessionChatActivityItem] = [.queued(count: 1), .reviewPermission, .sideQuestionsRunning(count: 1)]
        let slot = SessionChatPillSlots.activity(items: items, keyboardVisible: false, awayFromEnd: true)

        #expect(slot.isCollapsed)
        #expect(slot.primary == .sideQuestionsRunning(count: 1))
        #expect(!slot.showsOverflowButton)
        // The stack lists every secondary, primary first; the request is on the turn pill.
        #expect(slot.allItems == [.sideQuestionsRunning(count: 1), .queued(count: 1)])
    }

    @Test func atTheEndTheSlotIsNotCollapsed() {
        let slot = SessionChatPillSlots.activity(
            items: [.queued(count: 1), .sideQuestionsReady(count: 1)], keyboardVisible: false, awayFromEnd: false
        )
        #expect(!slot.isCollapsed)
        #expect(slot.showsOverflowButton)
    }

    @Test func keyboardKeepsTheKeyboardRulesInsteadOfCollapsing() {
        #expect(!SessionChatPillSlots.collapsesActivity(awayFromEnd: true, keyboardVisible: true))
        #expect(SessionChatPillSlots.collapsesActivity(awayFromEnd: true, keyboardVisible: false))
        #expect(!SessionChatPillSlots.collapsesActivity(awayFromEnd: false, keyboardVisible: false))
        let slot = SessionChatPillSlots.activity(
            items: [.queued(count: 1), .sideQuestionsReady(count: 1)], keyboardVisible: true, awayFromEnd: true
        )
        #expect(!slot.isCollapsed)
        #expect(slot.primaryCompact)
        #expect(slot.overflow.isEmpty)
    }

    @Test func nothingToShowNeverCollapses() {
        #expect(SessionChatPillSlots.activity(items: [], keyboardVisible: false, awayFromEnd: true) == .empty)
    }

    // MARK: Syncing

    @Test func syncingShrinksToTheRoundMarkAwayFromTheEndOrWithTheKeyboard() {
        #expect(!SessionChatPillSlots.syncingIsCompact(awayFromEnd: false, keyboardVisible: false))
        #expect(SessionChatPillSlots.syncingIsCompact(awayFromEnd: true, keyboardVisible: false))
        #expect(SessionChatPillSlots.syncingIsCompact(awayFromEnd: false, keyboardVisible: true))
    }

    // MARK: Reserve

    @Test func reserveIsThePillRowAloneAndNothingElseReservesRoom() {
        #expect(SessionChatCornerSlotsLayout.reservedHeight(hasActivity: true) == OpenCodeFloatingPill.minHeight)
        #expect(SessionChatCornerSlotsLayout.reservedHeight(hasActivity: false) == 0)
        // Composer, gap, pill, gap, last message: the resting end-pin gap (overhang less the
        // composer gap) plus the reserve leaves exactly one gap above the pill.
        let gapAbovePill = OpenCodeBottomFade.overhang - SessionChatCornerSlotsLayout.gapAboveComposer
            + SessionChatCornerSlotsLayout.reservedHeight(hasActivity: true) - OpenCodeFloatingPill.minHeight
        #expect(gapAbovePill == SessionChatActivitySlotView.spacing)
    }

    @Test func newMessagesCountOnlyRowsAfterTheBaseline() {
        #expect(SessionChatPillSlots.newMessageCount(rowIDs: ["a", "b", "c", "d"], baselineLastID: "b") == 2)
        // Older history prepended above does not count.
        #expect(SessionChatPillSlots.newMessageCount(rowIDs: ["x", "a", "b"], baselineLastID: "b") == 0)
        #expect(SessionChatPillSlots.newMessageCount(rowIDs: ["a"], baselineLastID: nil) == 0)
        #expect(SessionChatPillSlots.newMessageCount(rowIDs: ["a"], baselineLastID: "gone") == 0)
    }

    // MARK: Request failed

    @Test func latestFailureIsTheLastTurnsFailure() {
        let rows = [user("u1"), assistant("a1", failure: failure("a1:failure"))]

        let found = SessionChatPillSlots.latestFailure(in: rows, isRetrying: false)
        #expect(found?.rowID == "a1")
        #expect(found?.blockID == "a1:failure")
    }

    @Test func noFailurePillAfterANewPromptWhileRetryingOrForNeutralMarks() {
        let failed = assistant("a1", failure: failure("a1:failure"))

        #expect(SessionChatPillSlots.latestFailure(in: [failed, user("u2")], isRetrying: false) == nil)
        #expect(SessionChatPillSlots.latestFailure(in: [failed], isRetrying: true) == nil)
        #expect(SessionChatPillSlots.latestFailure(
            in: [assistant("a2", failure: failure("a2:failure", neutral: true))],
            isRetrying: false
        ) == nil)
    }

    @Test func activityPillTextComesFromTheStringCatalog() {
        #expect(SessionChatActivitySlotView.layout(.sideQuestionsFailed(count: 2)) == .closable(label: "/btw failed ×2 · Retry"))
        #expect(SessionChatActivitySlotView.layout(.sideQuestionsFailed(count: 1)) == .closable(label: "/btw failed · Retry"))
        #expect(SessionChatActivitySlotView.accessibilityLabel(.sideQuestionsFailed(count: 2)) == "2 side questions failed. Retry")
        #expect(SessionChatActivitySlotView.accessibilityLabel(.queued(count: 1)) == "1 queued prompt. Open Up next")
        #expect(
            SessionChatActivitySlotView.collapsedAccessibilityLabel(.reviewPermission, count: 2, stackOpen: false)
                == "Review permission request. Show 2 activities"
        )
        #expect(
            SessionChatActivitySlotView.collapsedAccessibilityLabel(.reviewPermission, count: 2, stackOpen: true)
                == "Review permission request. Hide 2 activities"
        )
        #expect(
            SessionChatActivitySlotView.collapsedAccessibilityLabel(.reviewPermission, count: 1, stackOpen: false)
                == "Review permission request. Show 1 activity"
        )
    }

    private func user(_ id: String) -> SessionChatRow {
        SessionChatRow(id: id, role: .user, text: "Hi", metadataLabel: "")
    }

    private func assistant(_ id: String, failure: SessionChatTimelineBlock) -> SessionChatRow {
        SessionChatRow(id: id, role: .assistant, text: "", metadataLabel: "", blocks: [failure])
    }

    private func failure(_ blockID: String, neutral: Bool = false) -> SessionChatTimelineBlock {
        .failureLine(
            blockID: blockID,
            text: .verbatim("HTTP 500 · Server error"),
            providerBody: nil,
            isNeutral: neutral,
            action: nil,
            actionLabel: nil,
            coveredByLiveRetry: false
        )
    }

    // MARK: Try dictation

    @Test func tryDictationWaitsForAnEmptyComposerAndNoTurn() {
        var state = SessionChatUiState.initial(sessionID: "ses-1", sessionTitle: "Session")
        func items() -> [SessionChatActivityItem] {
            SessionChatPillSlots.screenActivityItems(uiState: state, composerKind: .prompt, dictation: .invite)
        }
        #expect(items() == [.dictation(.invite)])
        state.composer.text = "Fix the test"
        #expect(items().isEmpty)
    }

    @Test func tryDictationShowsOnlyAloneAtTheEndWithTheKeyboardDown() {
        let invite = SessionChatActivityItem.dictation(.invite)
        #expect(SessionChatPillSlots.activity(items: [invite], keyboardVisible: false).primary == invite)
        #expect(SessionChatPillSlots.activity(items: [invite], keyboardVisible: true) == .empty)
        #expect(SessionChatPillSlots.activity(items: [invite], keyboardVisible: false, awayFromEnd: true) == .empty)
        let beside = SessionChatPillSlots.activity(items: [invite, .queued(count: 1)], keyboardVisible: false)
        #expect(beside.allItems == [.queued(count: 1)])
    }

    @Test func tryDictationIsAClosableMicPill() {
        let invite = SessionChatActivityItem.dictation(.invite)
        #expect(SessionChatActivitySlotView.layout(invite) == .closable(label: "Try dictation", icon: .mic))
        #expect(SessionChatActivitySlotView.isClosable(invite))
        #expect(SessionChatActivitySlotView.accessibilityLabel(invite) == "Try dictation. Open")
        #expect(SessionChatActivitySlotView.status(invite) == "Try dictation")
    }
}
