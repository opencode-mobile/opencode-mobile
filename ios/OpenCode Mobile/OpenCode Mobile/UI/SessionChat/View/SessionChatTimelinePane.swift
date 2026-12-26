import SwiftUI
import UIKit

/// Session Chat's timeline with its corner pills, fed from the Screen Model.
///
/// A view of its own, not a property of `SessionChatView`: SwiftUI runs this body in its own
/// pass, after Session Chat's body has returned, so the timeline's props and state reads never
/// sit on the main thread's stack under the whole screen's body (#1224, #1222). It reads the
/// Screen Model's state once per pass.
struct SessionChatTimelinePane: View {
    /// What the screen around the timeline decides: insets, the keyboard and its own sheets.
    struct Layout {
        /// Composer, a shown snackbar, the home indicator lift and the keyboard, plus the end-pin gap.
        var bottomOverlayInset: CGFloat
        var bottomOverlayCurve: MessageListTimelineInsetCurve?
        /// Nil when the composer style has no scrim.
        var composerScrimHeight: CGFloat?
        var keyboardVisible: Bool
        /// The todos pill holds briefly after the last todo finishes.
        var holdingFinishedTodos: Bool
        /// A screen sheet (todos, background work) covers the floating pills.
        var sheetHidesFloatStack: Bool
        /// A speech model downloading, failed or ready (#1347).
        var dictationPill: SessionChatDictationPill? = nil
    }

    /// Taps that open screens or sheets the chat screen owns.
    struct Actions {
        var onActivityTap: (SessionChatActivityItem) -> Void
        var onActivityClose: (SessionChatActivityItem) -> Void
        var onSessionBranchTap: () -> Void
        var onSessionTodosTap: () -> Void
        var onMessageActionsTap: (SessionChatMessageActionsTarget) -> Void
        var onToolDetailTap: (SessionChatToolDetailTarget) -> Void
        var onToolGroupTap: (SessionChatToolGroupTarget) -> Void
        var onChildSessionTap: (String, String) -> Void
        var onChangesReviewTap: (String, String?) -> Void
        var onNewGoal: () -> Void
    }

    let viewModel: SessionChatViewModel
    let isChildSession: Bool
    let layout: Layout
    let actions: Actions

    var body: some View {
        SessionChatTimelineView(props: props(viewModel.uiState))
            .openCodeTextScale(.sessionChat)
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .ignoresSafeArea(edges: .bottom)
    }

    private func props(_ state: SessionChatUiState) -> SessionChatTimelineViewProps {
        let viewModel = viewModel
        return SessionChatTimelineViewProps(
            timeline: state.timeline,
            messages: state.messages,
            timelineFrame: state.timelineFrame,
            isRefreshing: state.isRefreshing,
            hasOlder: state.hasOlder,
            isLoadingOlder: state.isLoadingOlder,
            errorMessage: state.errorMessage,
            sessionBranchPill: state.sessionBranchPill,
            syncingIndicatorLabel: state.syncingIndicatorLabel,
            workingIndicatorLabel: state.workingIndicatorLabel,
            workingIndicatorFading: state.workingIndicatorFading,
            isThinking: state.liveThoughtPartID != nil,
            isTurnWorking: state.isTurnWorking,
            isTurnActive: state.sessionStatusLabel != nil,
            isAwaitingUser: state.permissionRequest != nil || state.questionRequest != nil,
            sessionTodosVisible: state.sessionTodosVisible || layout.holdingFinishedTodos,
            sessionTodoCompletedCount: state.sessionTodoCompletedCount,
            sessionTodoTotalCount: state.sessionTodoTotalCount,
            sessionTodoActivePreview: state.sessionTodoActivePreview?.content,
            hideFloatStack: layout.sheetHidesFloatStack || state.shellOutput != nil,
            hideLiveRetryFailures: state.retryCard != nil,
            hideRetryCountdown: state.isRetrying,
            // Composer (+ shown snackbar) + 16 end-pin gap; Scroll to end
            // uses this as-is (no extra scrollToEndPillBottomPadding).
            bottomOverlayInset: layout.bottomOverlayInset,
            bottomOverlayCurve: layout.bottomOverlayCurve,
            // Same origin as `bottomOverlayInset`, which counts the keyboard.
            composerScrimHeight: layout.composerScrimHeight,
            activityItems: SessionChatPillSlots.screenActivityItems(
                uiState: state,
                composerKind: SessionChatComposerKind.resolve(isChildSession: isChildSession, uiState: state),
                dictation: layout.dictationPill
            ),
            keyboardVisible: layout.keyboardVisible,
            onActivityTap: actions.onActivityTap,
            onActivityClose: actions.onActivityClose,
            onRefresh: { await viewModel.refreshMessages() },
            onRetry: { await viewModel.retryFailedTimeline() },
            onLoadOlder: { Task { await viewModel.loadOlderMessages() } },
            onSessionBranchTap: actions.onSessionBranchTap,
            onSessionBranchCopied: { viewModel.branchNameCopied() },
            onSessionTodosTap: actions.onSessionTodosTap,
            onMessageActionsTap: actions.onMessageActionsTap,
            onToolDetailTap: actions.onToolDetailTap,
            onToolGroupTap: actions.onToolGroupTap,
            onChildSessionTap: actions.onChildSessionTap,
            onChangesReviewTap: actions.onChangesReviewTap,
            onUserScrollDismissKeyboard: {
                // Composer UITextView is outside the timeline collection
                // view; keyboardDismissMode alone does not resign it.
                UIApplication.shared.sendAction(
                    #selector(UIResponder.resignFirstResponder),
                    to: nil,
                    from: nil,
                    for: nil
                )
            },
            supportsSessionMessageDiff: state.supportsSessionMessageDiff,
            unfoldedStepRails: state.unfoldedStepRails,
            onToggleStepRailFold: { railID in viewModel.toggleStepRailFold(railID) },
            presentedActivityCard: state.presentedActivityCard,
            activityCardDetailStepId: state.activityCardDetailStepId,
            childActivities: state.childActivities,
            activityCardFooters: state.activityCardFooters,
            debouncedStepIDs: state.debouncedStepIDs,
            onOpenActivityCard: { cardID in viewModel.openActivityCard(cardID) },
            onDismissActivityCard: { viewModel.dismissActivityCard() },
            onOpenActivityCardStep: { stepID in viewModel.openActivityCardStep(stepID) },
            onCloseActivityCardStep: { viewModel.closeActivityCardStep() },
            noticeModelNames: TimelineNoticeModelNames(options: state.composer.modelOptions),
            // A goal belongs to one session: a subagent session shows none.
            goal: SessionChatGoalTimelineContext(
                state: isChildSession ? nil : state.goal,
                onOpen: { viewModel.openGoalSheet() },
                onAction: { viewModel.performGoalAction($0) },
                onNewGoal: actions.onNewGoal
            )
        )
    }
}
